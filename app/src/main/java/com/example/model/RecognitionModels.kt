package com.example.model

enum class AppTab {
    MICROPHONE,
    FILE,
    LINK,
}

enum class RecognitionSource {
    MICROPHONE,
    FILE,
    LINK,
}

enum class VideoPlatform {
    YOUTUBE,
    INSTAGRAM,
    TIKTOK,
    DIRECT,
}

data class AudioSegmentWindow(
    val index: Int,
    val total: Int,
    val startMs: Long,
    val endMs: Long,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

/**
 * Pure planner that always inspects the first 12 seconds first, then automatically
 * picks additional 12-second windows distributed across the audio/video file.
 */
object SegmentPlanner {
    const val DEFAULT_SEGMENT_MS = 12_000L
    const val MIN_REMAINING_SEGMENT_MS = 4_000L
    private const val MAX_AUTO_SEGMENTS = 4

    fun planAutoSegments(
        durationMs: Long,
        segmentLengthMs: Long = DEFAULT_SEGMENT_MS,
    ): List<AudioSegmentWindow> {
        if (durationMs <= 0L) {
            return listOf(
                AudioSegmentWindow(
                    index = 1,
                    total = 1,
                    startMs = 0L,
                    endMs = segmentLengthMs,
                )
            )
        }
        if (durationMs <= segmentLengthMs + MIN_REMAINING_SEGMENT_MS) {
            return listOf(
                AudioSegmentWindow(
                    index = 1,
                    total = 1,
                    startMs = 0L,
                    endMs = durationMs,
                )
            )
        }

        val maxStart = (durationMs - segmentLengthMs).coerceAtLeast(0L)
        val candidates = linkedSetOf<Long>()
        // Always start with the first 12 seconds as requested.
        candidates.add(0L)

        val fractions = listOf(0.28, 0.55, 0.80)
        for (fraction in fractions) {
            val start = (durationMs * fraction).toLong().coerceIn(0L, maxStart)
            // Keep segments spaced at least half a segment apart to avoid redundant calls.
            if (candidates.none { kotlin.math.abs(it - start) < segmentLengthMs / 2 }) {
                candidates.add(start)
            }
            if (candidates.size >= MAX_AUTO_SEGMENTS) break
        }

        // For medium tracks where fraction rounding skipped a valid tail slice, add maxStart.
        if (candidates.size == 1 && maxStart >= MIN_REMAINING_SEGMENT_MS) {
            candidates.add(maxStart)
        }

        val starts = candidates.toList()
        return starts.mapIndexed { idx, start ->
            AudioSegmentWindow(
                index = idx + 1,
                total = starts.size,
                startMs = start,
                endMs = (start + segmentLengthMs).coerceAtMost(durationMs),
            )
        }
    }

    fun planSingleSegment(
        startMs: Long,
        durationMs: Long,
        segmentLengthMs: Long = DEFAULT_SEGMENT_MS,
    ): AudioSegmentWindow {
        val safeMaxStart = if (durationMs > MIN_REMAINING_SEGMENT_MS) {
            (durationMs - MIN_REMAINING_SEGMENT_MS).coerceAtLeast(0L)
        } else {
            0L
        }
        val clampedStart = startMs.coerceIn(0L, safeMaxStart)
        val end = if (durationMs > 0L) {
            (clampedStart + segmentLengthMs).coerceAtMost(durationMs)
        } else {
            clampedStart + segmentLengthMs
        }
        return AudioSegmentWindow(
            index = 1,
            total = 1,
            startMs = clampedStart,
            endMs = end,
        )
    }
}

data class SelectedMediaFile(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long,
)

data class RecognizedTrack(
    val title: String,
    val artist: String,
    val album: String? = null,
    val releaseDate: String? = null,
    val label: String? = null,
    val timecode: String? = null,
    val artworkUrl: String? = null,
    val songLink: String? = null,
    val spotifyUrl: String? = null,
    val appleMusicUrl: String? = null,
    val youtubeMusicUrl: String? = null,
    val deezerUrl: String? = null,
    val soundCloudUrl: String? = null,
    val source: RecognitionSource,
    val matchedSegmentLabel: String? = null,
    val engineName: String? = null,
)

sealed interface RecognitionFailure {
    data object MissingApiKey : RecognitionFailure
    data object NoInternet : RecognitionFailure
    data object InvalidApiKey : RecognitionFailure
    data object RateLimitExceeded : RecognitionFailure
    data object Timeout : RecognitionFailure
    data class NoMatch(val source: RecognitionSource) : RecognitionFailure
    data object LinkAudioUnreadable : RecognitionFailure
    data object InvalidUrl : RecognitionFailure
    data object FileReadError : RecognitionFailure
    data object NoAudioTrack : RecognitionFailure
    data object FileTooLarge : RecognitionFailure
    data object RecordingFailed : RecognitionFailure
    data object RecordingTooShort : RecognitionFailure
    data class ServerError(val code: String) : RecognitionFailure
}

sealed interface RecognitionResultState {
    data object Idle : RecognitionResultState
    data class Found(val track: RecognizedTrack) : RecognitionResultState
    data class Failed(val failure: RecognitionFailure) : RecognitionResultState
}

data class FileScanProgress(
    val currentSegment: Int,
    val totalSegments: Int,
    val startMs: Long,
    val endMs: Long,
    val isExtracting: Boolean,
)
