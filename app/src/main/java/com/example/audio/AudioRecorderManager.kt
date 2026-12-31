package com.example.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File
import kotlin.math.sqrt

/**
 * Manages temporary AAC/M4A microphone recordings in cacheDir with automatic cleanup.
 */
class AudioRecorderManager(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startedAtMs: Long = 0L

    fun startRecording(): Result<File> {
        stopAndDelete()
        val outputFile = File(context.cacheDir, "mic_capture_${System.currentTimeMillis()}.m4a")
        return try {
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96_000)
                setAudioSamplingRate(44_100)
                setOutputFile(outputFile.absolutePath)
                prepare()
                start()
            }
            recorder = mediaRecorder
            currentFile = outputFile
            startedAtMs = System.currentTimeMillis()
            Result.success(outputFile)
        } catch (e: Exception) {
            releaseRecorder()
            outputFile.delete()
            currentFile = null
            Result.failure(e)
        }
    }

    fun getElapsedMs(): Long {
        return if (startedAtMs > 0L) (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L) else 0L
    }

    /**
     * Returns a smooth normalized amplitude in [0f, 1f] driven by real microphone energy.
     */
    fun getNormalizedAmplitude(): Float {
        val activeRecorder = recorder ?: return 0f
        return try {
            val raw = activeRecorder.maxAmplitude.coerceAtLeast(0)
            val linear = (raw / 32767f).coerceIn(0f, 1f)
            // Square-root curve keeps quiet vocals visible without clipping loud music.
            sqrt(linear.toDouble()).toFloat().coerceIn(0.05f, 1f)
        } catch (_: Exception) {
            0.08f
        }
    }

    fun stopAndGetFile(): File? {
        val file = currentFile
        val activeRecorder = recorder
        recorder = null
        currentFile = null
        startedAtMs = 0L

        if (activeRecorder == null || file == null) {
            file?.delete()
            return null
        }

        return try {
            activeRecorder.stop()
            file.takeIf { it.exists() && it.length() > 1024L } ?: run {
                file.delete()
                null
            }
        } catch (_: Exception) {
            file.delete()
            null
        } finally {
            try {
                activeRecorder.reset()
                activeRecorder.release()
            } catch (_: Exception) {
            }
        }
    }

    fun stopAndDelete() {
        val file = stopAndGetFile()
        file?.delete()
    }

    private fun releaseRecorder() {
        val activeRecorder = recorder
        recorder = null
        startedAtMs = 0L
        if (activeRecorder != null) {
            try {
                activeRecorder.reset()
                activeRecorder.release()
            } catch (_: Exception) {
            }
        }
    }
}
