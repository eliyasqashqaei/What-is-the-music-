package com.example.data

import com.example.model.RecognitionFailure
import com.example.model.RecognitionSource
import com.example.model.RecognizedTrack
import com.example.util.Formatters
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okio.ByteString.Companion.toByteString
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@JsonClass(generateAdapter = true)
internal data class AcrCloudEnvelope(
    val status: AcrStatus? = null,
    val metadata: AcrMetadata? = null,
)

@JsonClass(generateAdapter = true)
internal data class AcrStatus(
    val code: Int? = null,
    val msg: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class AcrMetadata(
    val music: List<AcrMusicItem>? = null,
)

@JsonClass(generateAdapter = true)
internal data class AcrMusicItem(
    val title: String? = null,
    val artists: List<AcrNameRef>? = null,
    val album: AcrNameRef? = null,
    val label: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "play_offset_ms") val playOffsetMs: Long? = null,
    @Json(name = "external_metadata") val externalMetadata: AcrExternalMetadata? = null,
)

@JsonClass(generateAdapter = true)
internal data class AcrNameRef(
    val name: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class AcrExternalMetadata(
    val spotify: AcrSpotifyMeta? = null,
    val deezer: AcrDeezerMeta? = null,
    val youtube: AcrYoutubeMeta? = null,
)

@JsonClass(generateAdapter = true)
internal data class AcrSpotifyMeta(
    val track: AcrIdRef? = null,
    val album: AcrNameRef? = null,
)

@JsonClass(generateAdapter = true)
internal data class AcrDeezerMeta(
    val track: AcrIdRef? = null,
    val album: AcrNameRef? = null,
)

@JsonClass(generateAdapter = true)
internal data class AcrYoutubeMeta(
    val vid: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class AcrIdRef(
    val id: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class DeezerTrackArtworkEnvelope(
    val album: DeezerTrackAlbum? = null,
)

@JsonClass(generateAdapter = true)
internal data class DeezerTrackAlbum(
    @Json(name = "cover_xl") val coverXl: String? = null,
    @Json(name = "cover_big") val coverBig: String? = null,
    @Json(name = "cover_medium") val coverMedium: String? = null,
)

class AcrCloudRecognitionClient(
    private val client: OkHttpClient = defaultHttpClient(),
    private val artworkClient: OkHttpClient = defaultArtworkClient(),
    private val moshi: Moshi = Moshi.Builder().build(),
) {
    private val adapter = moshi.adapter(AcrCloudEnvelope::class.java)
    private val deezerAdapter = moshi.adapter(DeezerTrackArtworkEnvelope::class.java)

    suspend fun recognizeAudioFile(
        file: File,
        mimeType: String,
        host: String,
        accessKey: String,
        accessSecret: String,
        source: RecognitionSource,
        segmentLabel: String? = null,
    ): RecognitionApiOutcome = withContext(Dispatchers.IO) {
        val cleanHost = normalizeHost(host)
        val cleanKey = accessKey.trim()
        val cleanSecret = accessSecret.trim()
        if (cleanHost.isEmpty() || cleanKey.isEmpty() || cleanSecret.isEmpty()) {
            return@withContext RecognitionApiOutcome.Failure(RecognitionFailure.MissingApiKey)
        }

        val timestamp = (System.currentTimeMillis() / 1000L).toString()
        val signature = computeSignature(
            accessKey = cleanKey,
            accessSecret = cleanSecret,
            timestamp = timestamp,
        )

        val mediaType = mimeType.ifBlank { "audio/mp4" }.toMediaType()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("sample", file.name, file.asRequestBody(mediaType))
            .addFormDataPart("access_key", cleanKey)
            .addFormDataPart("data_type", DATA_TYPE)
            .addFormDataPart("signature_version", SIGNATURE_VERSION)
            .addFormDataPart("signature", signature)
            .addFormDataPart("timestamp", timestamp)
            .addFormDataPart("sample_bytes", file.length().toString())
            .build()

        val request = Request.Builder()
            .url("https://$cleanHost$HTTP_URI")
            .post(body)
            .build()

        val outcome = try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext RecognitionApiOutcome.Failure(
                        RecognitionFailure.ServerError("ACR-${response.code}")
                    )
                }
                parseResponse(rawBody, source, segmentLabel)
            }
        } catch (_: SocketTimeoutException) {
            RecognitionApiOutcome.Failure(RecognitionFailure.Timeout)
        } catch (_: InterruptedIOException) {
            RecognitionApiOutcome.Failure(RecognitionFailure.Timeout)
        } catch (_: UnknownHostException) {
            RecognitionApiOutcome.Failure(RecognitionFailure.NoInternet)
        } catch (_: IOException) {
            RecognitionApiOutcome.Failure(RecognitionFailure.NoInternet)
        } catch (_: Exception) {
            RecognitionApiOutcome.Failure(RecognitionFailure.ServerError("ACR"))
        }

        if (outcome is RecognitionApiOutcome.Success && outcome.track.artworkUrl == null) {
            val deezerId = outcome.track.deezerUrl?.substringAfterLast('/')?.takeIf { it.all(Char::isDigit) }
            if (!deezerId.isNullOrBlank()) {
                val cover = fetchDeezerArtworkUrl(deezerId)
                if (cover != null) {
                    return@withContext RecognitionApiOutcome.Success(
                        outcome.track.copy(artworkUrl = cover)
                    )
                }
            }
        }

        outcome
    }

    internal fun computeSignature(
        accessKey: String,
        accessSecret: String,
        timestamp: String,
    ): String {
        val stringToSign = listOf(
            HTTP_METHOD,
            HTTP_URI,
            accessKey,
            DATA_TYPE,
            SIGNATURE_VERSION,
            timestamp,
        ).joinToString("\n")

        val mac = Mac.getInstance("HmacSHA1")
        val secretKey = SecretKeySpec(accessSecret.toByteArray(StandardCharsets.UTF_8), "HmacSHA1")
        mac.init(secretKey)
        val digest = mac.doFinal(stringToSign.toByteArray(StandardCharsets.UTF_8))
        return digest.toByteString().base64()
    }

    internal fun parseResponse(
        json: String,
        source: RecognitionSource,
        segmentLabel: String? = null,
    ): RecognitionApiOutcome {
        val envelope = try {
            adapter.fromJson(json)
        } catch (_: Exception) {
            null
        } ?: return RecognitionApiOutcome.Failure(RecognitionFailure.ServerError("ACR-PARSE"))

        val statusCode = envelope.status?.code ?: -1
        if (statusCode != 0) {
            return RecognitionApiOutcome.Failure(mapStatusCode(statusCode, source))
        }

        val item = envelope.metadata?.music?.firstOrNull()
            ?: return RecognitionApiOutcome.Failure(RecognitionFailure.NoMatch(source))

        val title = item.title?.trim().orEmpty().ifEmpty { "عنوان نامشخص" }
        val artist = item.artists
            ?.mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) }
            ?.joinToString("، ")
            .orEmpty()
            .ifEmpty { "خواننده نامشخص" }
        val searchQuery = "$artist $title"

        val album = item.album?.name?.takeIf { it.isNotBlank() }
            ?: item.externalMetadata?.spotify?.album?.name?.takeIf { it.isNotBlank() }
            ?: item.externalMetadata?.deezer?.album?.name?.takeIf { it.isNotBlank() }

        val spotifyId = item.externalMetadata?.spotify?.track?.id?.takeIf { it.isNotBlank() }
        val deezerId = item.externalMetadata?.deezer?.track?.id?.takeIf { it.isNotBlank() }
        val youtubeVid = item.externalMetadata?.youtube?.vid?.takeIf { it.isNotBlank() }

        val spotifyUrl = spotifyId?.let { "https://open.spotify.com/track/$it" }
            ?: Formatters.buildQueryUrl("https://open.spotify.com/search/", searchQuery)
        val deezerUrl = deezerId?.let { "https://www.deezer.com/track/$it" }
        val youtubeMusicUrl = youtubeVid?.let { "https://music.youtube.com/watch?v=$it" }
            ?: Formatters.buildQueryUrl("https://music.youtube.com/search?q=", searchQuery)
        val appleMusicUrl = Formatters.buildQueryUrl("https://music.apple.com/search?term=", searchQuery)
        val soundCloudUrl = Formatters.buildQueryUrl("https://soundcloud.com/search/sounds?q=", searchQuery)

        val timecode = item.playOffsetMs?.takeIf { it >= 0L }?.let { ms ->
            Formatters.formatDurationMs(ms)
        }

        val track = RecognizedTrack(
            title = title,
            artist = artist,
            album = album,
            releaseDate = item.releaseDate?.takeIf { it.isNotBlank() },
            label = item.label?.takeIf { it.isNotBlank() },
            timecode = timecode,
            artworkUrl = null,
            songLink = spotifyUrl,
            spotifyUrl = spotifyUrl,
            appleMusicUrl = appleMusicUrl,
            youtubeMusicUrl = youtubeMusicUrl,
            deezerUrl = deezerUrl,
            soundCloudUrl = soundCloudUrl,
            source = source,
            matchedSegmentLabel = segmentLabel,
            engineName = ENGINE_NAME,
        )
        return RecognitionApiOutcome.Success(track)
    }

    private fun fetchDeezerArtworkUrl(deezerTrackId: String): String? {
        return try {
            val req = Request.Builder()
                .url("https://api.deezer.com/track/$deezerTrackId")
                .get()
                .build()
            artworkClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val raw = resp.body?.string().orEmpty()
                val parsed = deezerAdapter.fromJson(raw)
                val album = parsed?.album ?: return null
                listOf(album.coverXl, album.coverBig, album.coverMedium)
                    .firstNotNullOfOrNull { Formatters.sanitizeExternalUrl(it) }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun mapStatusCode(code: Int, source: RecognitionSource): RecognitionFailure {
        return when (code) {
            1001 -> RecognitionFailure.NoMatch(source)
            3001, 3006, 3014 -> RecognitionFailure.InvalidApiKey
            3003, 3015 -> RecognitionFailure.RateLimitExceeded
            2000, 2001, 2002, 2004, 2005 -> RecognitionFailure.ServerError("ACR-$code")
            else -> RecognitionFailure.ServerError("ACR-$code")
        }
    }

    internal fun normalizeHost(raw: String): String {
        return raw.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .trim()
    }

    companion object {
        const val ENGINE_NAME = "ACRCloud"
        private const val HTTP_METHOD = "POST"
        private const val HTTP_URI = "/v1/identify"
        private const val DATA_TYPE = "audio"
        private const val SIGNATURE_VERSION = "1"

        fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(35, TimeUnit.SECONDS)
                .writeTimeout(35, TimeUnit.SECONDS)
                .build()
        }

        private fun defaultArtworkClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .build()
        }
    }
}
