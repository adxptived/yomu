package app.yomu.core.network

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class TrafficMeterTest {
    private lateinit var server: MockWebServer
    private val client = OkHttpClient.Builder()
        .addInterceptor(SaveDataInterceptor())
        .addInterceptor(TrafficMeter.cacheHitInterceptor)
        .addNetworkInterceptor(TrafficMeter.interceptor)
        .build()

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        TrafficMeter.reset()
        DataSaver.resetForTests()
    }

    @AfterEach
    fun tearDown() {
        runCatching { server.close() }
        TrafficMeter.isMetered = { false }
        DataSaver.resetForTests()
    }

    private fun get(path: String, c: OkHttpClient = client): String {
        val request = Request.Builder().url(server.url(path)).build()
        return c.newCall(request).execute().use { it.body.string() }
    }

    @Test
    fun `response bodies are counted by the kind of network`() {
        val body = "x".repeat(20_000)
        server.enqueue(MockResponse.Builder().body(body).build())
        server.enqueue(MockResponse.Builder().body(body).build())

        TrafficMeter.isMetered = { true }
        assertEquals(body, get("/mobile"))
        val mobile = TrafficMeter.snapshot()
        assertTrue(mobile.mobile >= 20_000, "mobile: ${mobile.mobile}")
        assertEquals(0L, mobile.wifi)
        assertTrue(mobile.sessionMobile >= 20_000)

        TrafficMeter.isMetered = { false }
        assertEquals(body, get("/wifi"))
        val both = TrafficMeter.snapshot()
        assertEquals(mobile.mobile, both.mobile)
        assertTrue(both.wifi >= 20_000, "wifi: ${both.wifi}")
        assertEquals(both.mobile + both.wifi, both.total)
        assertEquals(both.total, both.sessionTotal)
    }

    @Test
    fun `reset starts from zero`() {
        TrafficMeter.record(5_000, metered = true, category = TrafficCategory.PAGES, host = "cdn.example.com")
        TrafficMeter.record(7_000, metered = false, category = TrafficCategory.COVERS, host = "img.example.com")
        val snap = TrafficMeter.snapshot()
        assertEquals(12_000L, snap.total)
        assertEquals(5_000L, snap.byCategory[TrafficCategory.PAGES])
        assertEquals(7_000L, snap.byCategory[TrafficCategory.COVERS])
        assertEquals(7_000L, snap.byHost["img.example.com"])

        TrafficMeter.reset()
        val after = TrafficMeter.snapshot()
        assertEquals(0L, after.total)
        assertTrue(after.byCategory.isEmpty())
        assertTrue(after.byHost.isEmpty())
        TrafficMeter.refresh()
        assertEquals(0L, TrafficMeter.stats.value.total)
    }

    @Test
    fun `data saver applies only on metered networks in legacy mobile mode`() {
        DataSaver.enabled = true
        TrafficMeter.isMetered = { false }
        assertFalse(DataSaver.active)
        TrafficMeter.isMetered = { true }
        assertTrue(DataSaver.active)
        assertFalse(DataSaver.blockCovers)
        DataSaver.coversOnMobile = false
        assertTrue(DataSaver.blockCovers)
        TrafficMeter.isMetered = { false }
        assertFalse(DataSaver.blockCovers)
    }

    @Test
    fun `always mode applies on wifi and strict policies take effect`() {
        TrafficMeter.isMetered = { false }
        DataSaver.update(
            mode = DataSaverMode.ALWAYS,
            preset = DataSaverPreset.STRICT,
            coverPolicy = DataSaverCoverPolicy.CACHE_ONLY,
            preloadPolicy = DataSaverPreloadPolicy.OFF,
            lowQualityImages = true,
            pauseBackground = true,
            coversOnMobile = false,
        )
        assertTrue(DataSaver.active)
        assertTrue(DataSaver.blockCovers)
        assertEquals(0, DataSaver.effectivePreloadPages)
        assertTrue(DataSaver.allowLowQuality)
        assertTrue(DataSaver.pauseBackgroundWork)
        assertTrue(DataSaver.state.value.active)

        DataSaver.preloadPolicy = DataSaverPreloadPolicy.STANDARD
        assertNull(DataSaver.effectivePreloadPages)
    }

    @Test
    fun `save data interceptor sends header only when low quality data saver is active`() {
        server.enqueue(MockResponse.Builder().body("ok").build())
        server.enqueue(MockResponse.Builder().body("ok").build())

        DataSaver.mode = DataSaverMode.OFF
        assertEquals("ok", get("/normal"))
        assertNull(server.takeRequest().headers["Save-Data"])

        DataSaver.mode = DataSaverMode.ALWAYS
        DataSaver.lowQualityImages = true
        assertEquals("ok", get("/saver"))
        assertEquals("on", server.takeRequest().headers["Save-Data"])
    }

    @Test
    fun `traffic categories and cache hits are recorded`(@TempDir dir: File) {
        val cache = Cache(dir, 1024 * 1024)
        val cachedClient = OkHttpClient.Builder()
            .cache(cache)
            .addInterceptor(TrafficMeter.cacheHitInterceptor)
            .addNetworkInterceptor(TrafficMeter.interceptor)
            .build()
        try {
            server.enqueue(
                MockResponse.Builder()
                    .addHeader("Cache-Control", "public, max-age=60")
                    .addHeader("Content-Type", "image/webp")
                    .body("imgdata".repeat(200))
                    .build(),
            )

            get("/covers/123.webp", cachedClient)
            val first = TrafficMeter.snapshot()
            assertTrue((first.byCategory[TrafficCategory.COVERS] ?: 0L) > 0L)
            assertEquals(0L, first.cacheHits)

            // Second request served purely from cache -> zero extra network bytes, +1 cache hit
            get("/covers/123.webp", cachedClient)
            val second = TrafficMeter.snapshot()
            assertEquals(first.total, second.total)
            assertEquals(1L, second.cacheHits)
        } finally {
            cache.close()
        }
    }
}
