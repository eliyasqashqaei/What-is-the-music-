package com.example

import com.example.data.AcrCloudRecognitionClient
import com.example.data.AudDRecognitionClient
import com.example.data.RecognitionApiOutcome
import com.example.model.RecognitionFailure
import com.example.model.RecognitionSource
import com.example.model.SegmentPlanner
import com.example.model.VideoPlatform
import com.example.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun segmentPlanner_shortFile_usesSingleWindow() {
        val windows = SegmentPlanner.planAutoSegments(durationMs = 10_000L)
        assertEquals(1, windows.size)
        assertEquals(0L, windows[0].startMs)
        assertEquals(10_000L, windows[0].endMs)
    }

    @Test
    fun segmentPlanner_longFile_startsWithFirst12SecondsAndAddsMore() {
        val windows = SegmentPlanner.planAutoSegments(durationMs = 180_000L)
        assertEquals(4, windows.size)
        assertEquals(0L, windows[0].startMs)
        assertEquals(12_000L, windows[0].endMs)
        assertTrue(windows[1].startMs > windows[0].startMs)
        assertTrue(windows[2].startMs > windows[1].startMs)
        assertTrue(windows[3].startMs > windows[2].startMs)
        assertEquals(4, windows[0].total)
        assertEquals(4, windows[3].index)
    }

    @Test
    fun segmentPlanner_unknownDuration_defaultsToFirst12Seconds() {
        val windows = SegmentPlanner.planAutoSegments(durationMs = 0L)
        assertEquals(1, windows.size)
        assertEquals(0L, windows[0].startMs)
        assertEquals(12_000L, windows[0].endMs)
    }

    @Test
    fun formatters_persianDigitsAndDuration() {
        assertEquals("۰۱:۲۵", Formatters.formatDurationMs(85_000L))
        assertEquals("۰۰:۱۲", Formatters.formatDurationMs(12_000L))
        assertEquals("۱۲۳۴۵۶۷۸۹۰", Formatters.toPersianDigits("1234567890"))
    }

    @Test
    fun formatters_urlValidationAndPlatformDetection() {
        assertTrue(Formatters.isValidHttpUrl("https://www.youtube.com/watch?v=abc123"))
        assertFalse(Formatters.isValidHttpUrl("not a url"))
        assertFalse(Formatters.isValidHttpUrl("javascript:alert(1)"))

        assertEquals(VideoPlatform.YOUTUBE, Formatters.detectPlatform("https://youtu.be/xyz"))
        assertEquals(VideoPlatform.INSTAGRAM, Formatters.detectPlatform("https://www.instagram.com/reel/abc/"))
        assertEquals(VideoPlatform.TIKTOK, Formatters.detectPlatform("https://vm.tiktok.com/ZM123/"))
        assertEquals(VideoPlatform.DIRECT, Formatters.detectPlatform("https://example.com/song.mp3"))
    }

    @Test
    fun formatters_maskKeyHidesMiddleCharacters() {
        assertEquals("abcd••••••••wxyz", Formatters.maskKey("abcd12345678wxyz"))
        assertEquals("••••••••", Formatters.maskKey("short"))
    }

    @Test
    fun auddClient_parsesTrackMetadataAndArtwork() {
        val json = """
            {
              "status": "success",
              "result": {
                "artist": "Shajarian",
                "title": "Baroon",
                "album": "Persian Classics",
                "release_date": "2020-01-10",
                "timecode": "00:34",
                "song_link": "https://lis.tn/baroon",
                "spotify": {
                  "external_urls": {"spotify": "https://open.spotify.com/track/123"},
                  "album": {
                    "name": "Persian Classics",
                    "images": [{"url": "https://img.example/640.jpg", "width": 640}]
                  }
                },
                "apple_music": {
                  "url": "https://music.apple.com/album/456",
                  "artwork": {"url": "https://apple.example/{w}x{h}.jpg"}
                }
              }
            }
        """.trimIndent()

        val client = AudDRecognitionClient()
        val outcome = client.parseResponse(json, RecognitionSource.FILE, "۰۰:۰۰ تا ۰۰:۱۲")
        assertTrue(outcome is RecognitionApiOutcome.Success)
        val track = (outcome as RecognitionApiOutcome.Success).track
        assertEquals("Baroon", track.title)
        assertEquals("Shajarian", track.artist)
        assertEquals("Persian Classics", track.album)
        assertEquals("https://img.example/640.jpg", track.artworkUrl)
        assertEquals("https://open.spotify.com/track/123", track.spotifyUrl)
        assertEquals("https://music.apple.com/album/456", track.appleMusicUrl)
        assertTrue(track.youtubeMusicUrl!!.contains("music.youtube.com/search"))
        assertTrue(track.soundCloudUrl!!.contains("soundcloud.com/search"))
    }

    @Test
    fun auddClient_mapsNullResultToNoMatch() {
        val client = AudDRecognitionClient()
        val outcome = client.parseResponse("""{"status":"success","result":null}""", RecognitionSource.MICROPHONE)
        assertTrue(outcome is RecognitionApiOutcome.Failure)
        val failure = (outcome as RecognitionApiOutcome.Failure).failure
        assertEquals(RecognitionFailure.NoMatch(RecognitionSource.MICROPHONE), failure)
    }

    @Test
    fun auddClient_mapsApiErrorCodesCorrectly() {
        val client = AudDRecognitionClient()
        val invalidKey = client.parseResponse(
            """{"status":"error","error":{"error_code":900,"error_message":"Wrong api_token"}}""",
            RecognitionSource.MICROPHONE,
        )
        assertEquals(RecognitionFailure.InvalidApiKey, (invalidKey as RecognitionApiOutcome.Failure).failure)

        val linkFail = client.parseResponse(
            """{"status":"error","error":{"error_code":300,"error_message":"Could not download file"}}""",
            RecognitionSource.LINK,
        )
        assertEquals(RecognitionFailure.LinkAudioUnreadable, (linkFail as RecognitionApiOutcome.Failure).failure)
    }

    @Test
    fun acrClient_signatureAndHostNormalization() {
        val client = AcrCloudRecognitionClient()
        assertEquals(
            "identify-eu-west-1.acrcloud.com",
            client.normalizeHost("https://identify-eu-west-1.acrcloud.com/v1/identify"),
        )
        val sig1 = client.computeSignature("key123", "secret456", "1700000000")
        val sig2 = client.computeSignature("key123", "secret456", "1700000000")
        val sig3 = client.computeSignature("key123", "secret456", "1700000001")
        assertTrue(sig1.isNotBlank())
        assertEquals(sig1, sig2)
        assertFalse(sig1 == sig3)
    }

    @Test
    fun acrClient_parsesMatchAndErrors() {
        val client = AcrCloudRecognitionClient()
        val matchJson = """
            {
              "status": {"code": 0, "msg": "Success"},
              "metadata": {
                "music": [
                  {
                    "title": "Niloofar",
                    "artists": [{"name": "Homayoun Shajarian"}],
                    "album": {"name": "Iranian Night"},
                    "release_date": "2022-05-01",
                    "play_offset_ms": 42000,
                    "external_metadata": {
                      "spotify": {"track": {"id": "sp123"}},
                      "deezer": {"track": {"id": "998877"}},
                      "youtube": {"vid": "yt456"}
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        val ok = client.parseResponse(matchJson, RecognitionSource.FILE, "۰۰:۰۰ تا ۰۰:۱۲")
        assertTrue(ok is RecognitionApiOutcome.Success)
        val track = (ok as RecognitionApiOutcome.Success).track
        assertEquals("Niloofar", track.title)
        assertEquals("Homayoun Shajarian", track.artist)
        assertEquals("Iranian Night", track.album)
        assertEquals("ACRCloud", track.engineName)
        assertEquals("https://open.spotify.com/track/sp123", track.spotifyUrl)
        assertEquals("https://www.deezer.com/track/998877", track.deezerUrl)
        assertEquals("https://music.youtube.com/watch?v=yt456", track.youtubeMusicUrl)
        assertEquals("۰۰:۴۲", track.timecode)

        val noMatch = client.parseResponse(
            """{"status":{"code":1001,"msg":"No result"}}""",
            RecognitionSource.FILE,
        )
        assertEquals(RecognitionFailure.NoMatch(RecognitionSource.FILE), (noMatch as RecognitionApiOutcome.Failure).failure)

        val badKey = client.parseResponse(
            """{"status":{"code":3014,"msg":"Invalid signature"}}""",
            RecognitionSource.FILE,
        )
        assertEquals(RecognitionFailure.InvalidApiKey, (badKey as RecognitionApiOutcome.Failure).failure)

        val rateLimit = client.parseResponse(
            """{"status":{"code":3003,"msg":"Limit exceeded"}}""",
            RecognitionSource.FILE,
        )
        assertEquals(RecognitionFailure.RateLimitExceeded, (rateLimit as RecognitionApiOutcome.Failure).failure)
    }
}
