package com.example.data

import android.content.Context
import com.example.model.RecognitionFailure
import com.example.model.RecognitionSource
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Bot-style multi-engine recognition pipeline:
 * - For audio files/mic clips: tries ACRCloud first (if configured), then falls back to AudD.
 * - For video links (YouTube/Instagram/TikTok): if the user configured an optional audio extractor
 *   endpoint (e.g. a lightweight yt-dlp proxy), downloads the extracted audio and runs it through
 *   ACRCloud -> AudD; otherwise falls back to AudD direct URL recognition.
 */
class MultiEngineRecognizer(
    private val context: Context,
    private val acrClient: AcrCloudRecognitionClient = AcrCloudRecognitionClient(),
    private val auddClient: AudDRecognitionClient = AudDRecognitionClient(),
    private val extractorHttpClient: OkHttpClient = defaultExtractorClient(),
) {

    suspend fun recognizeAudioFile(
        file: File,
        mimeType: String,
        credentials: ApiCredentials,
        source: RecognitionSource,
        segmentLabel: String? = null,
    ): RecognitionApiOutcome {
        if (!credentials.hasAnyRecognitionEngine) {
            return RecognitionApiOutcome.Failure(RecognitionFailure.MissingApiKey)
        }

        var lastFailure: RecognitionFailure = RecognitionFailure.NoMatch(source)

        // Engine 1: ACRCloud (widely used by Telegram music recognition bots)
        if (credentials.hasAcrCloud) {
            val outcome = acrClient.recognizeAudioFile(
                file = file,
                mimeType = mimeType,
                host = credentials.acrHost.orEmpty(),
                accessKey = credentials.acrAccessKey.orEmpty(),
                accessSecret = credentials.acrAccessSecret.orEmpty(),
                source = source,
                segmentLabel = segmentLabel,
            )
            when (outcome) {
                is RecognitionApiOutcome.Success -> return outcome
                is RecognitionApiOutcome.Failure -> {
                    lastFailure = outcome.failure
                    // If offline, don't waste time waiting on a second network call.
                    if (outcome.failure is RecognitionFailure.NoInternet) {
                        return outcome
                    }
                }
            }
        }

        // Engine 2: AudD fallback (or primary if ACRCloud is not configured)
        if (credentials.hasAudd) {
            val outcome = auddClient.recognizeAudioFile(
                file = file,
                mimeType = mimeType,
                apiKey = credentials.auddApiToken.orEmpty(),
                source = source,
                segmentLabel = segmentLabel,
            )
            when (outcome) {
                is RecognitionApiOutcome.Success -> return outcome
                is RecognitionApiOutcome.Failure -> {
                    // Prefer reporting NoMatch over a secondary engine config error if the first ran cleanly.
                    if (outcome.failure !is RecognitionFailure.NoMatch || lastFailure !is RecognitionFailure.NoMatch) {
                        lastFailure = outcome.failure
                    }
                }
            }
        }

        return RecognitionApiOutcome.Failure(lastFailure)
    }

    suspend fun recognizeMediaUrl(
        mediaUrl: String,
        credentials: ApiCredentials,
    ): RecognitionApiOutcome {
        val cleanUrl = mediaUrl.trim()
        if (!Formatters.isValidHttpUrl(cleanUrl)) {
            return RecognitionApiOutcome.Failure(RecognitionFailure.InvalidUrl)
        }
        if (!credentials.hasAnyRecognitionEngine) {
            return RecognitionApiOutcome.Failure(RecognitionFailure.MissingApiKey)
        }

        // Step 1: Optional user-provided bot-style link audio extractor (e.g. yt-dlp HTTPS endpoint)
        val extractorBase = Formatters.sanitizeExternalUrl(credentials.linkExtractorUrl)
        if (extractorBase != null) {
            val extractedFile = downloadViaExtractor(extractorBase, cleanUrl)
            if (extractedFile != null) {
                return try {
                    recognizeAudioFile(
                        file = extractedFile.first,
                        mimeType = extractedFile.second,
                        credentials = credentials,
                        source = RecognitionSource.LINK,
                        segmentLabel = null,
                    )
                } finally {
                    extractedFile.first.delete()
                }
            }
        }

        // Step 2: Direct URL recognition via AudD (if configured)
        if (credentials.hasAudd) {
            return auddClient.recognizeMediaUrl(
                mediaUrl = cleanUrl,
                apiKey = credentials.auddApiToken.orEmpty(),
            )
        }

        // If user only set ACRCloud without an extractor endpoint, explain clearly to use File or set Extractor.
        return RecognitionApiOutcome.Failure(RecognitionFailure.LinkAudioUnreadable)
    }

    /**
     * Supports two common lightweight extractor endpoint formats:
     * 1) Returns raw audio bytes directly (POST JSON {"url": "..."} or GET ?url=...).
     * 2) Returns JSON containing {"audioUrl": "..."} or {"url": "..."} pointing to a downloadable audio file.
     */
    private suspend fun downloadViaExtractor(
        extractorEndpoint: String,
        targetMediaUrl: String,
    ): Pair<File, String>? = withContext(Dispatchers.IO) {
        val postBody = JSONObject().put("url", targetMediaUrl).toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())

        val postRequest = Request.Builder()
            .url(extractorEndpoint)
            .post(postBody)
            .build()

        val directAttempt = executeExtractorRequest(postRequest)
        if (directAttempt != null) return@withContext directAttempt

        val encoded = URLEncoder.encode(targetMediaUrl, StandardCharsets.UTF_8.name())
        val separator = if (extractorEndpoint.contains('?')) "&" else "?"
        val getRequest = Request.Builder()
            .url("${extractorEndpoint}${separator}url=$encoded")
            .get()
            .build()
        executeExtractorRequest(getRequest)
    }

    private fun executeExtractorRequest(request: Request): Pair<File, String>? {
        return try {
            extractorHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val body = response.body ?: return null

                if (contentType.startsWith("audio/") || contentType.contains("octet-stream")) {
                    val mime = if (contentType.startsWith("audio/")) {
                        contentType.substringBefore(';').trim()
                    } else {
                        "audio/mpeg"
                    }
                    val file = writeStreamToTempFile(body.byteStream(), mime) ?: return null
                    return file to mime
                }

                val text = body.string()
                val json = try {
                    JSONObject(text)
                } catch (_: Exception) {
                    return null
                }
                val resolvedAudioUrl = Formatters.sanitizeExternalUrl(
                    json.optString("audioUrl").ifBlank { json.optString("url") }
                ) ?: return null

                downloadDirectAudioUrl(resolvedAudioUrl)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadDirectAudioUrl(audioUrl: String): Pair<File, String>? {
        return try {
            val req = Request.Builder().url(audioUrl).get().build()
            extractorHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()
                    ?.takeIf { it.startsWith("audio/") || it.startsWith("video/") }
                    ?: "audio/mpeg"
                val file = writeStreamToTempFile(resp.body?.byteStream() ?: return null, mime)
                    ?: return null
                file to mime
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun writeStreamToTempFile(
        input: java.io.InputStream,
        mimeType: String,
    ): File? {
        val ext = when {
            mimeType.contains("mp4") || mimeType.contains("m4a") || mimeType.contains("aac") -> "m4a"
            mimeType.contains("webm") || mimeType.contains("opus") -> "webm"
            mimeType.contains("wav") -> "wav"
            else -> "mp3"
        }
        val tempFile = File(context.cacheDir, "link_audio_${System.currentTimeMillis()}.$ext")
        return try {
            var total = 0L
            val buf = ByteArray(16 * 1024)
            FileOutputStream(tempFile).use { out ->
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) break
                    total += read
                    if (total > MAX_EXTRACTED_BYTES) {
                        tempFile.delete()
                        return null
                    }
                    out.write(buf, 0, read)
                }
            }
            if (total > 2048L) tempFile else {
                tempFile.delete()
                null
            }
        } catch (_: Exception) {
            tempFile.delete()
            null
        }
    }

    private companion object {
        const val MAX_EXTRACTED_BYTES = 18L * 1024L * 1024L

        fun defaultExtractorClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .build()
        }
    }
}
