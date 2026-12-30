package app.yomu.data.audio

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class YouTubeVideoStreamTest {
    private val sampleHeaders = mapOf("User-Agent" to "YomuTest/1.0")

    private fun samplePlayerResponse() = buildJsonObject {
        putJsonObject("streamingData") {
            put("hlsManifestUrl", "https://video.example/master.m3u8")
            putJsonArray("formats") {
                add(
                    buildJsonObject {
                        put("itag", 18)
                        put("url", "https://video.example/muxed360.mp4")
                        put("mimeType", "video/mp4")
                        put("height", 360)
                    },
                )
                add(
                    buildJsonObject {
                        put("itag", 22)
                        put("url", "https://video.example/muxed720.mp4")
                        put("mimeType", "video/mp4")
                        put("height", 720)
                    },
                )
            }
            putJsonArray("adaptiveFormats") {
                add(
                    buildJsonObject {
                        put("itag", 140)
                        put("url", "https://video.example/audio.m4a")
                        put("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"")
                        put("bitrate", 128_000)
                        put("contentLength", "102400")
                    },
                )
                add(
                    buildJsonObject {
                        put("itag", 251)
                        put("url", "https://video.example/audio.webm")
                        put("mimeType", "audio/webm; codecs=\"opus\"")
                        put("bitrate", 160_000)
                    },
                )
                add(
                    buildJsonObject {
                        put("itag", 399)
                        put("url", "https://video.example/video1080-av01.mp4")
                        put("mimeType", "video/mp4; codecs=\"av01.0.08M.08\"")
                        put("height", 1080)
                        put("bitrate", 1_500_000)
                    },
                )
                add(
                    buildJsonObject {
                        put("itag", 136)
                        put("url", "https://video.example/video720-avc1.mp4")
                        put("mimeType", "video/mp4; codecs=\"avc1.4d401f\"")
                        put("height", 720)
                        put("bitrate", 900_000)
                    },
                )
                add(
                    buildJsonObject {
                        put("itag", 137)
                        put("url", "https://video.example/video1080-avc1.mp4")
                        put("mimeType", "video/mp4; codecs=\"avc1.640028\"")
                        put("height", 1080)
                        put("bitrate", 2_200_000)
                    },
                )
                add(
                    buildJsonObject {
                        put("itag", 401)
                        put("url", "https://video.example/video2160.mp4")
                        put("mimeType", "video/mp4; codecs=\"avc1.640033\"")
                        put("height", 2160)
                        put("bitrate", 6_000_000)
                    },
                )
            }
        }
    }

    @Test
    fun audioModePrioritizesAudioOnlyMp4ThenOpusAndSkipsItag22() {
        val candidates = YouTubeClient.candidates(samplePlayerResponse(), sampleHeaders, preferVideo = false)

        assertEquals(4, candidates.size)
        assertTrue(candidates[0].audioOnly)
        assertEquals("audio/mp4", candidates[0].mimeType)
        assertNull(candidates[0].videoUrl)

        assertTrue(candidates[1].audioOnly)
        assertEquals("audio/webm", candidates[1].mimeType)

        assertEquals("https://video.example/muxed360.mp4", candidates[2].url)
        assertTrue(candidates[3].isHls)
    }

    @Test
    fun dataSaverPrefersLowerBitrateOpusAndExcludesMuxedVideo() {
        val response = buildJsonObject {
            putJsonObject("streamingData") {
                put("hlsManifestUrl", "https://video.example/master.m3u8")
                putJsonArray("formats") {
                    add(
                        buildJsonObject {
                            put("itag", 18)
                            put("url", "https://video.example/muxed360.mp4")
                            put("mimeType", "video/mp4")
                            put("height", 360)
                        },
                    )
                }
                putJsonArray("adaptiveFormats") {
                    add(
                        buildJsonObject {
                            put("itag", 140)
                            put("url", "https://video.example/audio128.m4a")
                            put("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"")
                            put("bitrate", 128_000)
                        },
                    )
                    add(
                        buildJsonObject {
                            put("itag", 249)
                            put("url", "https://video.example/audio48.webm")
                            put("mimeType", "audio/webm; codecs=\"opus\"")
                            put("bitrate", 48_000)
                        },
                    )
                    add(
                        buildJsonObject {
                            put("itag", 251)
                            put("url", "https://video.example/audio160.webm")
                            put("mimeType", "audio/webm; codecs=\"opus\"")
                            put("bitrate", 160_000)
                        },
                    )
                }
            }
        }
        val candidates = YouTubeClient.candidates(response, sampleHeaders, preferVideo = false, dataSaver = true)
        assertTrue(candidates.all { it.audioOnly })
        assertEquals("https://video.example/audio48.webm", candidates.first().url)
    }

    @Test
    fun videoModeReturnsHlsAndPairedAvc1StreamsUpTo1080p() {
        val candidates = YouTubeClient.candidates(samplePlayerResponse(), sampleHeaders, preferVideo = true)

        val hls = candidates.first()
        assertTrue(hls.isHls)
        assertTrue(hls.hasVideo)

        val paired = candidates.filter { it.videoUrl != null }
        assertEquals(2, paired.size)
        assertEquals(720, paired[0].videoHeight)
        assertEquals("https://video.example/video720-avc1.mp4", paired[0].videoUrl)
        assertEquals("https://video.example/audio.m4a", paired[0].url)
        assertEquals(1080, paired[1].videoHeight)
        assertEquals("https://video.example/video1080-avc1.mp4", paired[1].videoUrl)
        assertFalse(paired.any { (it.videoHeight ?: 0) > 1080 })
        assertFalse(paired.any { it.videoUrl?.contains("av01") == true })

        val muxed = candidates.filter { !it.isHls && it.videoUrl == null && it.hasVideo }
        assertEquals(listOf(720, 360), muxed.mapNotNull { it.videoHeight })
        assertNotNull(candidates.lastOrNull { it.audioOnly })
    }

    @Test
    fun pinnedContinuationRoundTripsClientNameAndToken() {
        val encoded = YouTubeClient.encodePinnedContinuation("VISIONOS", "4qmFsgI2Egd2aWRlb3Ma")
        val (client, token) = YouTubeClient.decodePinnedContinuation(encoded)
        assertEquals("VISIONOS", client)
        assertEquals("4qmFsgI2Egd2aWRlb3Ma", token)

        val (legacyClient, legacyToken) = YouTubeClient.decodePinnedContinuation("rawTokenWithoutPrefix")
        assertNull(legacyClient)
        assertEquals("rawTokenWithoutPrefix", legacyToken)
    }
}
