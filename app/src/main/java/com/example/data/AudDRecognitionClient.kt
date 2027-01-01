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
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

sealed interface RecognitionApiOutcome {
    data class Success(val track: RecognizedTrack) : RecognitionApiOutcome
    data class Failure(val failure: RecognitionFailure) : RecognitionApiOutcome
}

@JsonClass(generateAdapter = true)
internal data class AudDEnvelope(
    val status: String? = null,
    val result: AudDResultPayload? = null,
    val error: AudDErrorPayload? = null,
)

@JsonClass(generateAdapter = true)
internal data class AudDErrorPayload(
    @Json(name = "error_code") val errorCode: Int? = null,
    @Json(name = "error_message") val errorMessage: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class AudDResultPayload(
    val artist: String? = null,
    val title: String? = null,
    val album: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    val label: String? = null,
    val timecode: String? = null,
    @Json(name = "song_link") val songLink: String? = null,
    val spotify: AudDSpotifyPayload? = null,
    @Json(name = "apple_music") val appleMusic: AudDAppleMusicPayload? = null,
    val deezer: AudDDeezerPayload? = null,
)

@JsonClass(generateAdapter = true)
internal data class AudDSpotifyPayload(
    @Json(name = "external_urls") val externalUrls: AudDExternalUrls? = null,
    val album: AudDSpotifyAlbum? = null,
)

@JsonClass(generateAdapter = true)
internal data class AudDExternalUrls(
    val spotify: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class AudDSpotifyAlbum(
    val name: String? = null,
    val images: List<AudDImage>? = null,
)

@JsonClass(generateAdapter = true)
internal data class AudDImage(
    val url: String? = null,
    val width: Int? = null,
)

@JsonClass(generateAdapter = true)
internal data class AudDAppleMusicPayload(
    val url: String? = null,
    @Json(name = "albumName") val albumName: String? = null,
    val artwork: AudDAppleArtwork? = null,
)

@JsonClass(generateAdapter = true)
internal data class AudDAppleArtwork(
    val url: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class AudDDeezerPayload(
    val link: String? = null,
    val album: AudDDeezerAlbum? = null,
)

@JsonClass(generateAdapter = true)
internal data class AudDDeezerAlbum(
    val title: String? = null,
    @Json(name = "cover_xl") val coverXl: String? = null,
    @Json(name = "cover_big") val coverBig: String? = null,
    @Json(name = "cover_medium") val coverMedium: String? = null,
)

class AudDRecognitionClient(
    private val baseUrl: String = DEFAULT_ENDPOINT,
    private val client: OkHttpClient = defaultHttpClient(),
    private val moshi: Moshi = Moshi.Builder().build(),
) {
    private val adapter = moshi.adapter(AudDEnvelope::class.java)

    suspend fun recognizeAudioFile(
        file: File,
        mimeType: String,
        apiKey: String,
        source: RecognitionSource,
        segmentLabel: String? = null,
    ): RecognitionApiOutcome = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext RecognitionApiOutcome.Failure(RecognitionFailure.MissingApiKey)
        }
        val mediaType = mimeType.ifBlank { "audio/mp4" }.toMediaType()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("api_token", cleanKey)
            .addFormDataPart("return", RETURN_FIELDS)
            .addFormDataPart("file", file.name, file.asRequestBody(mediaType))
            .build()

        val request = Request.Builder()
            .url(baseUrl)
            .post(body)
            .build()

        executeRequest(request, source, segmentLabel)
    }

    suspend fun recognizeMediaUrl(
        mediaUrl: String,
        apiKey: String,
    ): RecognitionApiOutcome = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext RecognitionApiOutcome.Failure(RecognitionFailure.MissingApiKey)
        }
        val cleanUrl = mediaUrl.trim()
        if (!Formatters.isValidHttpUrl(cleanUrl)) {
            return@withContext RecognitionApiOutcome.Failure(RecognitionFailure.InvalidUrl)
        }

        val formBody = FormBody.Builder()
            .add("api_token", cleanKey)
            .add("url", cleanUrl)
            .add("return", RETURN_FIELDS)
            .build()

        val request = Request.Builder()
            .url(baseUrl)
            .post(formBody)
            .build()

        executeRequest(request, RecognitionSource.LINK, null)
    }

    private fun executeRequest(
        request: Request,
        source: RecognitionSource,
        segmentLabel: String?,
    ): RecognitionApiOutcome {
        return try {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    if (source == RecognitionSource.LINK && (response.code == 400 || response.code == 422)) {
                        return RecognitionApiOutcome.Failure(RecognitionFailure.LinkAudioUnreadable)
                    }
                    return RecognitionApiOutcome.Failure(
                        RecognitionFailure.ServerError(response.code.toString())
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
            RecognitionApiOutcome.Failure(RecognitionFailure.ServerError("ERR"))
        }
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
        } ?: return RecognitionApiOutcome.Failure(RecognitionFailure.ServerError("PARSE"))

        if (envelope.status.equals("error", ignoreCase = true)) {
            val code = envelope.error?.errorCode
            val msg = envelope.error?.errorMessage.orEmpty().lowercase()
            return RecognitionApiOutcome.Failure(mapApiError(code, msg, source))
        }

        val payload = envelope.result
        if (payload == null || (payload.title.isNullOrBlank() && payload.artist.isNullOrBlank())) {
            return RecognitionApiOutcome.Failure(RecognitionFailure.NoMatch(source))
        }

        val title = payload.title?.trim().orEmpty().ifEmpty { "عنوان نامشخص" }
        val artist = payload.artist?.trim().orEmpty().ifEmpty { "خواننده نامشخص" }
        val searchQuery = "$artist $title"

        val album = payload.album?.takeIf { it.isNotBlank() }
            ?: payload.spotify?.album?.name?.takeIf { it.isNotBlank() }
            ?: payload.appleMusic?.albumName?.takeIf { it.isNotBlank() }
            ?: payload.deezer?.album?.title?.takeIf { it.isNotBlank() }

        val artworkUrl = resolveArtworkUrl(payload)

        val spotifyUrl = Formatters.sanitizeExternalUrl(payload.spotify?.externalUrls?.spotify)
            ?: Formatters.buildQueryUrl("https://open.spotify.com/search/", searchQuery)

        val appleMusicUrl = Formatters.sanitizeExternalUrl(payload.appleMusic?.url)
            ?: Formatters.buildQueryUrl("https://music.apple.com/search?term=", searchQuery)

        val deezerUrl = Formatters.sanitizeExternalUrl(payload.deezer?.link)

        val youtubeMusicUrl = Formatters.buildQueryUrl("https://music.youtube.com/search?q=", searchQuery)
        val soundCloudUrl = Formatters.buildQueryUrl("https://soundcloud.com/search/sounds?q=", searchQuery)

        val track = RecognizedTrack(
            title = title,
            artist = artist,
            album = album,
            releaseDate = payload.releaseDate?.takeIf { it.isNotBlank() },
            label = payload.label?.takeIf { it.isNotBlank() },
            timecode = payload.timecode?.takeIf { it.isNotBlank() },
            artworkUrl = artworkUrl,
            songLink = Formatters.sanitizeExternalUrl(payload.songLink),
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

    private fun resolveArtworkUrl(payload: AudDResultPayload): String? {
        val spotifyImg = payload.spotify?.album?.images
            ?.sortedByDescending { it.width ?: 0 }
            ?.firstOrNull { !it.url.isNullOrBlank() }
            ?.url
        val deezerImg = payload.deezer?.album?.coverXl
            ?: payload.deezer?.album?.coverBig
            ?: payload.deezer?.album?.coverMedium
        val appleImg = payload.appleMusic?.artwork?.url
            ?.replace("{w}", "600")
            ?.replace("{h}", "600")

        return listOf(spotifyImg, deezerImg, appleImg)
            .firstNotNullOfOrNull { Formatters.sanitizeExternalUrl(it) }
    }

    private fun mapApiError(
        code: Int?,
        lowerMsg: String,
        source: RecognitionSource,
    ): RecognitionFailure {
        return when (code) {
            900 -> RecognitionFailure.InvalidApiKey
            901 -> RecognitionFailure.RateLimitExceeded
            300, 400, 500, 700 -> {
                if (source == RecognitionSource.LINK) {
                    RecognitionFailure.LinkAudioUnreadable
                } else {
                    RecognitionFailure.ServerError(code.toString())
                }
            }
            else -> {
                when {
                    lowerMsg.contains("api_token") || lowerMsg.contains("authorization") ->
                        RecognitionFailure.InvalidApiKey
                    lowerMsg.contains("limit") ->
                        RecognitionFailure.RateLimitExceeded
                    source == RecognitionSource.LINK && (
                        lowerMsg.contains("download") ||
                            lowerMsg.contains("url") ||
                            lowerMsg.contains("youtube") ||
                            lowerMsg.contains("audio") ||
                            lowerMsg.contains("file")
                        ) -> RecognitionFailure.LinkAudioUnreadable
                    else -> RecognitionFailure.ServerError(code?.toString() ?: "API")
                }
            }
        }
    }

    companion object {
        const val ENGINE_NAME = "AudD"
        const val DEFAULT_ENDPOINT = "https://api.audd.io/"
        private const val RETURN_FIELDS = "apple_music,spotify,deezer"

        fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(40, TimeUnit.SECONDS)
                .writeTimeout(40, TimeUnit.SECONDS)
                .build()
        }
    }
}
