package com.example.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.AudioSegmentWindow
import com.example.model.SelectedMediaFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.math.min

data class ExtractedAudioSegment(
    val file: File,
    val mimeType: String,
)

sealed interface SegmentExtractionResult {
    data class Success(val segment: ExtractedAudioSegment) : SegmentExtractionResult
    data object NoAudioTrack : SegmentExtractionResult
    data object ReadError : SegmentExtractionResult
    data object TooLarge : SegmentExtractionResult
}

/**
 * Reads metadata and extracts real 12-second audio segments from user-picked audio or video URIs
 * via ContentResolver (zero storage permissions). Always delete returned temp files after upload.
 */
class AudioSegmentExtractor(private val context: Context) {

    suspend fun inspectMediaFile(uri: Uri): SelectedMediaFile? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "فایل رسانه‌ای"
        var sizeBytes = 0L

        try {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        } catch (_: Exception) {
            return@withContext null
        }

        val mimeType = resolver.getType(uri) ?: guessMimeFromName(displayName)
        var durationMs = 0L
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            durationMs = durStr?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            // Leave durationMs = 0L; extractor fallback will handle gracefully.
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        SelectedMediaFile(
            uriString = uri.toString(),
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            durationMs = durationMs,
        )
    }

    suspend fun extractSegment(
        media: SelectedMediaFile,
        window: AudioSegmentWindow,
    ): SegmentExtractionResult = withContext(Dispatchers.IO) {
        val uri = Uri.parse(media.uriString)

        // Strategy 1: Lossless remux using MediaExtractor + MediaMuxer (fast, works for video MP4/MOV/MKV & M4A/AAC/Opus).
        val remuxResult = tryRemuxSegment(uri, window)
        if (remuxResult is SegmentExtractionResult.Success) {
            return@withContext remuxResult
        }
        if (remuxResult is SegmentExtractionResult.NoAudioTrack) {
            return@withContext remuxResult
        }

        // Strategy 2: Smart ID3-aware byte slice for MP3 streams.
        if (isMp3(media.mimeType, media.displayName) && media.durationMs > 0L) {
            val mp3Result = trySliceMp3Segment(uri, media, window)
            if (mp3Result is SegmentExtractionResult.Success) {
                return@withContext mp3Result
            }
        }

        // Strategy 3: Safe full-file copy fallback if the file is small enough for direct upload.
        if (media.sizeBytes in 1L..MAX_FALLBACK_UPLOAD_BYTES) {
            return@withContext copyFullFileToCache(uri, media)
        }

        if (media.sizeBytes > MAX_FALLBACK_UPLOAD_BYTES) {
            SegmentExtractionResult.TooLarge
        } else {
            // Unknown size: copy with hard cap to avoid exhausting memory/cache.
            copyFullFileToCache(uri, media)
        }
    }

    private fun tryRemuxSegment(
        uri: Uri,
        window: AudioSegmentWindow,
    ): SegmentExtractionResult {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var tempFile: File? = null
        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) {
                return SegmentExtractionResult.NoAudioTrack
            }

            val trackMime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            val (muxerFormat, extension, outputMime) = when (trackMime) {
                MediaFormat.MIMETYPE_AUDIO_AAC -> Triple(
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
                    "m4a",
                    "audio/mp4",
                )
                MediaFormat.MIMETYPE_AUDIO_OPUS, MediaFormat.MIMETYPE_AUDIO_VORBIS -> Triple(
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM,
                    "webm",
                    "audio/webm",
                )
                else -> return SegmentExtractionResult.ReadError
            }

            tempFile = File(context.cacheDir, "seg_${System.currentTimeMillis()}_${window.index}.$extension")
            muxer = MediaMuxer(tempFile.absolutePath, muxerFormat)
            val muxerTrackIndex = muxer.addTrack(audioFormat)
            muxer.start()

            extractor.selectTrack(audioTrackIndex)
            val startUs = window.startMs * 1000L
            val endUs = window.endMs * 1000L
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val bufferSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceIn(16 * 1024, 512 * 1024)
            } else {
                256 * 1024
            }
            val buffer = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()
            var firstSampleUs = -1L
            var wroteSamples = 0

            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs < 0) break
                if (sampleTimeUs > endUs) break

                if (firstSampleUs < 0L) {
                    firstSampleUs = sampleTimeUs
                }
                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = (sampleTimeUs - firstSampleUs).coerceAtLeast(0L)
                bufferInfo.flags = extractor.sampleFlags
                muxer.writeSampleData(muxerTrackIndex, buffer, bufferInfo)
                wroteSamples++
                extractor.advance()
            }

            muxer.stop()
            muxer.release()
            muxer = null

            if (wroteSamples == 0 || !tempFile.exists() || tempFile.length() < 1024L) {
                tempFile.delete()
                SegmentExtractionResult.ReadError
            } else {
                SegmentExtractionResult.Success(ExtractedAudioSegment(tempFile, outputMime))
            }
        } catch (_: Exception) {
            tempFile?.delete()
            SegmentExtractionResult.ReadError
        } finally {
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun trySliceMp3Segment(
        uri: Uri,
        media: SelectedMediaFile,
        window: AudioSegmentWindow,
    ): SegmentExtractionResult {
        val tempFile = File(context.cacheDir, "seg_${System.currentTimeMillis()}_${window.index}.mp3")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val totalBytes = if (media.sizeBytes > 0L) media.sizeBytes else return SegmentExtractionResult.ReadError
                // Read optional 10-byte ID3v2 header to skip metadata/album art accurately.
                val header = ByteArray(10)
                val headerRead = input.read(header)
                val audioOffset = if (
                    headerRead == 10 &&
                    header[0] == 'I'.code.toByte() &&
                    header[1] == 'D'.code.toByte() &&
                    header[2] == '3'.code.toByte()
                ) {
                    val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
                        ((header[7].toInt() and 0x7F) shl 14) or
                        ((header[8].toInt() and 0x7F) shl 7) or
                        (header[9].toInt() and 0x7F)
                    (10L + tagSize).coerceAtMost(totalBytes / 2)
                } else {
                    0L
                }

                val audioBytes = (totalBytes - audioOffset).coerceAtLeast(1L)
                val startRatio = (window.startMs.toDouble() / media.durationMs.toDouble()).coerceIn(0.0, 0.99)
                val endRatio = (window.endMs.toDouble() / media.durationMs.toDouble()).coerceIn(startRatio, 1.0)
                val sliceStart = audioOffset + (audioBytes * startRatio).toLong()
                val sliceLength = ((audioBytes * (endRatio - startRatio)).toLong())
                    .coerceIn(16_384L, MAX_FALLBACK_UPLOAD_BYTES)

                val alreadyRead = if (headerRead > 0) headerRead.toLong() else 0L
                val bytesToSkip = (sliceStart - alreadyRead).coerceAtLeast(0L)
                if (sliceStart < alreadyRead) {
                    // Start falls inside first 10 bytes — reopen stream cleanly from zero.
                    return@use sliceMp3FromStart(uri, tempFile, sliceStart, sliceLength)
                }
                skipFully(input, bytesToSkip)
                FileOutputStream(tempFile).use { out ->
                    copyLimited(input, out, sliceLength)
                }
                if (tempFile.exists() && tempFile.length() > 4096L) {
                    SegmentExtractionResult.Success(ExtractedAudioSegment(tempFile, "audio/mpeg"))
                } else {
                    tempFile.delete()
                    SegmentExtractionResult.ReadError
                }
            } ?: SegmentExtractionResult.ReadError
        } catch (_: Exception) {
            tempFile.delete()
            SegmentExtractionResult.ReadError
        }
    }

    private fun sliceMp3FromStart(
        uri: Uri,
        tempFile: File,
        sliceStart: Long,
        sliceLength: Long,
    ): SegmentExtractionResult {
        return context.contentResolver.openInputStream(uri)?.use { fresh ->
            skipFully(fresh, sliceStart)
            FileOutputStream(tempFile).use { out ->
                copyLimited(fresh, out, sliceLength)
            }
            if (tempFile.exists() && tempFile.length() > 4096L) {
                SegmentExtractionResult.Success(ExtractedAudioSegment(tempFile, "audio/mpeg"))
            } else {
                tempFile.delete()
                SegmentExtractionResult.ReadError
            }
        } ?: SegmentExtractionResult.ReadError
    }

    private fun copyFullFileToCache(
        uri: Uri,
        media: SelectedMediaFile,
    ): SegmentExtractionResult {
        val ext = guessExtension(media.mimeType, media.displayName)
        val tempFile = File(context.cacheDir, "full_${System.currentTimeMillis()}.$ext")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                var copied = 0L
                val buf = ByteArray(16 * 1024)
                FileOutputStream(tempFile).use { out ->
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        copied += read
                        if (copied > MAX_FALLBACK_UPLOAD_BYTES) {
                            tempFile.delete()
                            return SegmentExtractionResult.TooLarge
                        }
                        out.write(buf, 0, read)
                    }
                }
                if (copied > 1024L) {
                    SegmentExtractionResult.Success(ExtractedAudioSegment(tempFile, media.mimeType))
                } else {
                    tempFile.delete()
                    SegmentExtractionResult.ReadError
                }
            } ?: SegmentExtractionResult.ReadError
        } catch (_: Exception) {
            tempFile.delete()
            SegmentExtractionResult.ReadError
        }
    }

    private fun skipFully(input: java.io.InputStream, bytes: Long) {
        var remaining = bytes
        val discard = ByteArray(8192)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = input.read(discard, 0, min(remaining, discard.size.toLong()).toInt())
                if (read < 0) break
                remaining -= read
            }
        }
    }

    private fun copyLimited(
        input: java.io.InputStream,
        out: FileOutputStream,
        maxBytes: Long,
    ) {
        var remaining = maxBytes
        val buf = ByteArray(16 * 1024)
        while (remaining > 0L) {
            val toRead = min(remaining, buf.size.toLong()).toInt()
            val read = input.read(buf, 0, toRead)
            if (read < 0) break
            out.write(buf, 0, read)
            remaining -= read
        }
    }

    private fun isMp3(mimeType: String, name: String): Boolean {
        return mimeType.equals("audio/mpeg", ignoreCase = true) ||
            mimeType.equals("audio/mp3", ignoreCase = true) ||
            name.endsWith(".mp3", ignoreCase = true)
    }

    private fun guessMimeFromName(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".m4a") -> "audio/mp4"
            lower.endsWith(".aac") -> "audio/aac"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".ogg") -> "audio/ogg"
            lower.endsWith(".flac") -> "audio/flac"
            lower.endsWith(".webm") -> "audio/webm"
            lower.endsWith(".mp4") -> "video/mp4"
            lower.endsWith(".mov") -> "video/quicktime"
            lower.endsWith(".mkv") -> "video/x-matroska"
            else -> "application/octet-stream"
        }
    }

    private fun guessExtension(mimeType: String, name: String): String {
        val fromName = name.substringAfterLast('.', "").lowercase()
        if (fromName.length in 2..4 && fromName.all { it.isLetterOrDigit() }) {
            return fromName
        }
        return when (mimeType.lowercase()) {
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/mp4", "audio/x-m4a" -> "m4a"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/ogg" -> "ogg"
            "audio/flac" -> "flac"
            "video/mp4" -> "mp4"
            "audio/webm", "video/webm" -> "webm"
            else -> "bin"
        }
    }

    private companion object {
        const val MAX_FALLBACK_UPLOAD_BYTES = 18L * 1024L * 1024L
    }
}
