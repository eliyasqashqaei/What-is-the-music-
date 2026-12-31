package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.audio.AudioRecorderManager
import com.example.audio.AudioSegmentExtractor
import com.example.audio.SegmentExtractionResult
import com.example.data.AudDRecognitionClient
import com.example.data.RecognitionApiOutcome
import com.example.data.SecureApiKeyStore
import com.example.model.AppTab
import com.example.model.FileScanProgress
import com.example.model.RecognitionFailure
import com.example.model.RecognitionResultState
import com.example.model.RecognitionSource
import com.example.model.SegmentPlanner
import com.example.model.SelectedMediaFile
import com.example.model.VideoPlatform
import com.example.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class MainUiState(
    val selectedTab: AppTab = AppTab.MICROPHONE,
    val hasApiKey: Boolean = false,
    val apiKeyLoaded: Boolean = false,
    val maskedApiKey: String = "",
    val showSettingsSheet: Boolean = false,
    val resultState: RecognitionResultState = RecognitionResultState.Idle,

    // Microphone
    val micDurationSec: Int = 12,
    val isRecording: Boolean = false,
    val isMicAnalyzing: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val waveformLevels: List<Float> = List(WAVEFORM_BAR_COUNT) { 0.10f },

    // File
    val selectedFile: SelectedMediaFile? = null,
    val isInspectingFile: Boolean = false,
    val isFileScanning: Boolean = false,
    val fileScanProgress: FileScanProgress? = null,
    val manualStartSec: Float = 0f,
    val showManualSegmentPicker: Boolean = false,

    // Link
    val linkInput: String = "",
    val detectedPlatform: VideoPlatform? = null,
    val isLinkAnalyzing: Boolean = false,

    // One-shot feedback
    val messageRes: Int? = null,
) {
    val isBusy: Boolean
        get() = isRecording || isMicAnalyzing || isFileScanning || isLinkAnalyzing || isInspectingFile

    companion object {
        const val WAVEFORM_BAR_COUNT = 26
    }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val apiKeyStore = SecureApiKeyStore(application.applicationContext)
    private val recognitionClient = AudDRecognitionClient()
    private val recorderManager = AudioRecorderManager(application.applicationContext)
    private val segmentExtractor = AudioSegmentExtractor(application.applicationContext)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var cachedApiKey: String? = null
    private var micJob: Job? = null
    private var fileJob: Job? = null
    private var linkJob: Job? = null

    init {
        viewModelScope.launch {
            apiKeyStore.apiKeyFlow.collect { key ->
                cachedApiKey = key
                _uiState.update {
                    it.copy(
                        hasApiKey = !key.isNullOrBlank(),
                        apiKeyLoaded = true,
                        maskedApiKey = if (key.isNullOrBlank()) "" else Formatters.maskKey(key),
                    )
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { current ->
            if (current.selectedTab == tab) current
            else current.copy(selectedTab = tab)
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettingsSheet = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettingsSheet = false) }
    }

    fun clearResult() {
        _uiState.update { it.copy(resultState = RecognitionResultState.Idle) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(messageRes = null) }
    }

    fun saveApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(messageRes = R.string.settings_key_empty_error) }
            return
        }
        viewModelScope.launch {
            apiKeyStore.saveApiKey(trimmed)
            _uiState.update {
                it.copy(
                    messageRes = R.string.settings_key_saved_toast,
                    showSettingsSheet = false,
                )
            }
        }
    }

    fun deleteApiKey() {
        viewModelScope.launch {
            apiKeyStore.clearApiKey()
            _uiState.update { it.copy(messageRes = R.string.settings_key_deleted_toast) }
        }
    }

    // -------------------------------------------------------------------------
    // Microphone Flow
    // -------------------------------------------------------------------------

    fun setMicDurationSec(seconds: Int) {
        if (_uiState.value.isRecording || _uiState.value.isMicAnalyzing) return
        _uiState.update { it.copy(micDurationSec = seconds.coerceIn(6, 20)) }
    }

    fun startMicrophoneRecognition() {
        if (_uiState.value.isBusy) return
        val apiKey = resolveKeyOrPrompt() ?: return
        if (!hasInternetConnection()) {
            _uiState.update { it.copy(resultState = RecognitionResultState.Failed(RecognitionFailure.NoInternet)) }
            return
        }

        val targetMs = _uiState.value.micDurationSec * 1000L
        val startRes = recorderManager.startRecording()
        if (startRes.isFailure) {
            _uiState.update {
                it.copy(resultState = RecognitionResultState.Failed(RecognitionFailure.RecordingFailed))
            }
            return
        }

        _uiState.update {
            it.copy(
                isRecording = true,
                isMicAnalyzing = false,
                recordingElapsedMs = 0L,
                resultState = RecognitionResultState.Idle,
                waveformLevels = List(MainUiState.WAVEFORM_BAR_COUNT) { 0.12f },
            )
        }

        micJob = viewModelScope.launch {
            try {
                while (recorderManager.getElapsedMs() < targetMs) {
                    val elapsed = recorderManager.getElapsedMs()
                    val level = recorderManager.getNormalizedAmplitude()
                    _uiState.update { state ->
                        val nextWave = state.waveformLevels.drop(1) + level
                        state.copy(
                            recordingElapsedMs = elapsed,
                            waveformLevels = nextWave,
                        )
                    }
                    delay(85L)
                }
                finishRecordingAndRecognize(apiKey)
            } catch (_: CancellationException) {
                recorderManager.stopAndDelete()
                _uiState.update {
                    it.copy(
                        isRecording = false,
                        isMicAnalyzing = false,
                        recordingElapsedMs = 0L,
                        waveformLevels = List(MainUiState.WAVEFORM_BAR_COUNT) { 0.10f },
                    )
                }
            }
        }
    }

    fun stopMicrophoneEarlyAndRecognize() {
        if (!_uiState.value.isRecording) return
        val apiKey = cachedApiKey?.takeIf { it.isNotBlank() } ?: run {
            cancelMicrophone()
            openSettings()
            return
        }
        val elapsed = recorderManager.getElapsedMs()
        micJob?.cancel()
        if (elapsed < 3500L) {
            recorderManager.stopAndDelete()
            _uiState.update {
                it.copy(
                    isRecording = false,
                    isMicAnalyzing = false,
                    recordingElapsedMs = 0L,
                    resultState = RecognitionResultState.Failed(RecognitionFailure.RecordingTooShort),
                )
            }
            return
        }
        micJob = viewModelScope.launch {
            finishRecordingAndRecognize(apiKey)
        }
    }

    fun cancelMicrophone() {
        micJob?.cancel()
        micJob = null
        recorderManager.stopAndDelete()
        _uiState.update {
            it.copy(
                isRecording = false,
                isMicAnalyzing = false,
                recordingElapsedMs = 0L,
                waveformLevels = List(MainUiState.WAVEFORM_BAR_COUNT) { 0.10f },
            )
        }
    }

    private suspend fun finishRecordingAndRecognize(apiKey: String) {
        val capturedFile: File? = recorderManager.stopAndGetFile()
        if (capturedFile == null) {
            _uiState.update {
                it.copy(
                    isRecording = false,
                    isMicAnalyzing = false,
                    recordingElapsedMs = 0L,
                    resultState = RecognitionResultState.Failed(RecognitionFailure.RecordingFailed),
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isRecording = false,
                isMicAnalyzing = true,
            )
        }

        try {
            val outcome = recognitionClient.recognizeAudioFile(
                file = capturedFile,
                mimeType = "audio/mp4",
                apiKey = apiKey,
                source = RecognitionSource.MICROPHONE,
                segmentLabel = null,
            )
            applyOutcome(outcome)
        } finally {
            capturedFile.delete()
            _uiState.update {
                it.copy(
                    isMicAnalyzing = false,
                    recordingElapsedMs = 0L,
                    waveformLevels = List(MainUiState.WAVEFORM_BAR_COUNT) { 0.10f },
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // File Flow (Automatic multi-segment scanning + manual segment retry)
    // -------------------------------------------------------------------------

    fun onFilePicked(uri: Uri) {
        if (_uiState.value.isFileScanning) return
        _uiState.update {
            it.copy(
                isInspectingFile = true,
                resultState = RecognitionResultState.Idle,
                showManualSegmentPicker = false,
                manualStartSec = 0f,
            )
        }
        viewModelScope.launch {
            val inspected = segmentExtractor.inspectMediaFile(uri)
            if (inspected == null) {
                _uiState.update {
                    it.copy(
                        isInspectingFile = false,
                        resultState = RecognitionResultState.Failed(RecognitionFailure.FileReadError),
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isInspectingFile = false,
                        selectedFile = inspected,
                        manualStartSec = 0f,
                    )
                }
            }
        }
    }

    fun updateManualStartSec(seconds: Float) {
        _uiState.update { it.copy(manualStartSec = seconds.coerceAtLeast(0f)) }
    }

    fun toggleManualSegmentPicker(visible: Boolean) {
        _uiState.update { it.copy(showManualSegmentPicker = visible) }
    }

    fun startAutoFileRecognition() {
        val media = _uiState.value.selectedFile ?: return
        if (_uiState.value.isBusy) return
        val apiKey = resolveKeyOrPrompt() ?: return
        if (!hasInternetConnection()) {
            _uiState.update { it.copy(resultState = RecognitionResultState.Failed(RecognitionFailure.NoInternet)) }
            return
        }

        val windows = SegmentPlanner.planAutoSegments(media.durationMs)
        runFileWindows(media, windows, apiKey)
    }

    fun startManualSegmentRecognition() {
        val media = _uiState.value.selectedFile ?: return
        if (_uiState.value.isBusy) return
        val apiKey = resolveKeyOrPrompt() ?: return
        if (!hasInternetConnection()) {
            _uiState.update { it.copy(resultState = RecognitionResultState.Failed(RecognitionFailure.NoInternet)) }
            return
        }

        val startMs = (_uiState.value.manualStartSec * 1000f).toLong()
        val window = SegmentPlanner.planSingleSegment(startMs, media.durationMs)
        runFileWindows(media, listOf(window), apiKey)
    }

    fun cancelFileRecognition() {
        fileJob?.cancel()
        fileJob = null
        _uiState.update {
            it.copy(
                isFileScanning = false,
                fileScanProgress = null,
            )
        }
    }

    private fun runFileWindows(
        media: SelectedMediaFile,
        windows: List<com.example.model.AudioSegmentWindow>,
        apiKey: String,
    ) {
        _uiState.update {
            it.copy(
                isFileScanning = true,
                resultState = RecognitionResultState.Idle,
            )
        }

        fileJob = viewModelScope.launch {
            try {
                var lastFailure: RecognitionFailure = RecognitionFailure.NoMatch(RecognitionSource.FILE)
                var found = false
                for (window in windows) {
                    _uiState.update {
                        it.copy(
                            fileScanProgress = FileScanProgress(
                                currentSegment = window.index,
                                totalSegments = window.total,
                                startMs = window.startMs,
                                endMs = window.endMs,
                                isExtracting = true,
                            )
                        )
                    }

                    val extraction = segmentExtractor.extractSegment(media, window)
                    when (extraction) {
                        is SegmentExtractionResult.NoAudioTrack -> {
                            lastFailure = RecognitionFailure.NoAudioTrack
                            break
                        }
                        is SegmentExtractionResult.TooLarge -> {
                            lastFailure = RecognitionFailure.FileTooLarge
                            break
                        }
                        is SegmentExtractionResult.ReadError -> {
                            lastFailure = RecognitionFailure.FileReadError
                            continue
                        }
                        is SegmentExtractionResult.Success -> {
                            val segment = extraction.segment
                            try {
                                _uiState.update {
                                    it.copy(
                                        fileScanProgress = FileScanProgress(
                                            currentSegment = window.index,
                                            totalSegments = window.total,
                                            startMs = window.startMs,
                                            endMs = window.endMs,
                                            isExtracting = false,
                                        )
                                    )
                                }
                                val segmentLabel = "${Formatters.formatDurationMs(window.startMs)} تا ${Formatters.formatDurationMs(window.endMs)}"
                                val outcome = recognitionClient.recognizeAudioFile(
                                    file = segment.file,
                                    mimeType = segment.mimeType,
                                    apiKey = apiKey,
                                    source = RecognitionSource.FILE,
                                    segmentLabel = segmentLabel,
                                )
                                when (outcome) {
                                    is RecognitionApiOutcome.Success -> {
                                        found = true
                                        _uiState.update {
                                            it.copy(resultState = RecognitionResultState.Found(outcome.track))
                                        }
                                        break
                                    }
                                    is RecognitionApiOutcome.Failure -> {
                                        lastFailure = outcome.failure
                                        // Only keep trying next segments if this slice simply had no match.
                                        if (outcome.failure !is RecognitionFailure.NoMatch) {
                                            break
                                        }
                                    }
                                }
                            } finally {
                                segment.file.delete()
                            }
                        }
                    }
                }

                if (!found) {
                    _uiState.update {
                        it.copy(
                            resultState = RecognitionResultState.Failed(lastFailure),
                            showManualSegmentPicker = lastFailure is RecognitionFailure.NoMatch && media.durationMs > 14_000L,
                        )
                    }
                }
            } catch (_: CancellationException) {
                // Clean cancellation.
            } finally {
                _uiState.update {
                    it.copy(
                        isFileScanning = false,
                        fileScanProgress = null,
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Link Flow
    // -------------------------------------------------------------------------

    fun onLinkChanged(newLink: String) {
        _uiState.update {
            it.copy(
                linkInput = newLink,
                detectedPlatform = Formatters.detectPlatform(newLink),
            )
        }
    }

    fun clearLink() {
        _uiState.update {
            it.copy(
                linkInput = "",
                detectedPlatform = null,
                resultState = RecognitionResultState.Idle,
            )
        }
    }

    fun startLinkRecognition() {
        if (_uiState.value.isBusy) return
        val rawUrl = _uiState.value.linkInput.trim()
        if (!Formatters.isValidHttpUrl(rawUrl)) {
            _uiState.update {
                it.copy(resultState = RecognitionResultState.Failed(RecognitionFailure.InvalidUrl))
            }
            return
        }
        val apiKey = resolveKeyOrPrompt() ?: return
        if (!hasInternetConnection()) {
            _uiState.update {
                it.copy(resultState = RecognitionResultState.Failed(RecognitionFailure.NoInternet))
            }
            return
        }

        _uiState.update {
            it.copy(
                isLinkAnalyzing = true,
                resultState = RecognitionResultState.Idle,
            )
        }

        linkJob = viewModelScope.launch {
            try {
                val outcome = recognitionClient.recognizeMediaUrl(rawUrl, apiKey)
                applyOutcome(outcome)
            } catch (_: CancellationException) {
                // Cancelled cleanly.
            } finally {
                _uiState.update { it.copy(isLinkAnalyzing = false) }
            }
        }
    }

    fun cancelLinkRecognition() {
        linkJob?.cancel()
        linkJob = null
        _uiState.update { it.copy(isLinkAnalyzing = false) }
    }

    fun switchToFileTabFromLinkError() {
        _uiState.update {
            it.copy(
                selectedTab = AppTab.FILE,
                resultState = RecognitionResultState.Idle,
            )
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun applyOutcome(outcome: RecognitionApiOutcome) {
        when (outcome) {
            is RecognitionApiOutcome.Success -> {
                _uiState.update {
                    it.copy(resultState = RecognitionResultState.Found(outcome.track))
                }
            }
            is RecognitionApiOutcome.Failure -> {
                _uiState.update {
                    it.copy(resultState = RecognitionResultState.Failed(outcome.failure))
                }
            }
        }
    }

    private fun resolveKeyOrPrompt(): String? {
        val current = cachedApiKey?.takeIf { it.isNotBlank() }
        if (current != null) return current
        _uiState.update {
            it.copy(
                resultState = RecognitionResultState.Failed(RecognitionFailure.MissingApiKey),
                messageRes = R.string.error_missing_api_key,
            )
        }
        return null
    }

    private fun hasInternetConnection(): Boolean {
        val cm = getApplication<Application>()
            .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override fun onCleared() {
        micJob?.cancel()
        fileJob?.cancel()
        linkJob?.cancel()
        recorderManager.stopAndDelete()
        super.onCleared()
    }
}
