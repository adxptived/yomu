package app.yomu.data.source.lnreader

import app.yomu.source.WebViewRequiredException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Failure behaviour of [LnHttpBridge] against a real HTTP server: retries, timeouts, cancellation while streaming,
 * redirect safety, Cloudflare challenges and bounded response bodies.
 */
class LnHttpBridgeFailureTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After
    fun tearDown() {
        runCatching { server.shutdown() }
    }

    private fun url(path: String = "/page"): String =
        server.url(path).toString().replace("127.0.0.1", "localhost")

    @Test
    fun `read timeout retries once and then throws SocketTimeoutException`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
        }
        val client = OkHttpClient.Builder()
            .readTimeout(150, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
        val bridge = LnHttpBridge(client, delayMs = 0L)

        val started = System.nanoTime()
        val failure = runCatching { withTimeout(5_000) { bridge.fetchText(url()) } }.exceptionOrNull()
        val elapsedMs = (System.nanoTime() - started) / 1_000_000

        assertTrue("Expected SocketTimeoutException, got $failure", failure is SocketTimeoutException)
        assertEquals(2, server.requestCount)
        assertTrue("Read timeout retries took ${elapsedMs}ms", elapsedMs < 2_000)
    }

    @Test
    fun `cancelling during a stalled body aborts promptly`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                started.complete(Unit)
                return MockResponse()
                    .setResponseCode(200)
                    .setBody("x".repeat(10_000))
                    .setBodyDelay(5, TimeUnit.SECONDS)
            }
        }
        val client = OkHttpClient.Builder().readTimeout(10, TimeUnit.SECONDS).build()
        val bridge = LnHttpBridge(client, delayMs = 0L)

        val job = launch(Dispatchers.IO) {
            try {
                bridge.fetchText(url())
            } catch (_: Throwable) {
                // Cancellation or the aborted socket read is expected.
            }
        }
        withTimeout(2_000) { started.await() }
        delay(80)

        val begin = System.nanoTime()
        job.cancelAndJoin()
        val elapsedMs = (System.nanoTime() - begin) / 1_000_000

        assertTrue("Cancellation took ${elapsedMs}ms", elapsedMs < 1_500)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `a transient 503 retries once and succeeds`() = runBlocking {
        val calls = AtomicInteger(0)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (calls.incrementAndGet() == 1) {
                    MockResponse().setResponseCode(503).setBody("busy")
                } else {
                    MockResponse().setResponseCode(200).setBody("ok")
                }
        }
        val bridge = LnHttpBridge(OkHttpClient(), delayMs = 0L)

        val body = withTimeout(5_000) { bridge.fetchText(url()) }

        assertEquals("ok", body)
        assertEquals(2, calls.get())
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `a Cloudflare 403 challenge does not retry and requires WebView`() = runBlocking {
        val bridge = LnHttpBridge(OkHttpClient(), delayMs = 0L)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse()
                    .setResponseCode(403)
                    .setHeader("Server", "cloudflare")
                    .setHeader("cf-mitigated", "challenge")
                    .setBody("<html><head><title>Just a moment...</title></head><body>cf-browser-verification</body></html>")
        }

        val failure = runCatching { withTimeout(5_000) { bridge.fetchText(url()) } }.exceptionOrNull()

        assertTrue("Expected WebViewRequiredException, got $failure", failure is WebViewRequiredException)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `an infinite redirect loop stops at the redirect limit`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse().setResponseCode(302).setHeader("Location", "/loop")
        }
        val bridge = LnHttpBridge(OkHttpClient(), delayMs = 0L)

        val failure = runCatching { withTimeout(5_000) { bridge.fetchText(url("/loop")) } }.exceptionOrNull()

        assertTrue("Expected IOException, got $failure", failure is IOException)
        assertTrue("Message was ${failure?.message}", failure?.message?.contains("Too many redirects") == true)
        assertEquals(6, server.requestCount)
    }

    @Test
    fun `a cross-origin redirect strips credentials and proxy authorization`() = runBlocking {
        val other = MockWebServer()
        other.start()
        try {
            val target = other.url("/target").toString().replace("127.0.0.1", "localhost")
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    MockResponse().setResponseCode(302).setHeader("Location", target)
            }
            other.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    MockResponse().setResponseCode(200).setBody("ok")
            }
            val bridge = LnHttpBridge(OkHttpClient(), delayMs = 0L)
            val options = """{"headers":{"Authorization":"Bearer secret","Cookie":"sid=1","Proxy-Authorization":"Basic abc","X-Keep":"keep"}}"""

            assertEquals("ok", withTimeout(5_000) { bridge.fetchText(url("/start"), options) })

            val first = server.takeRequest(2, TimeUnit.SECONDS)
            assertNotNull(first)
            assertEquals("Bearer secret", first?.getHeader("Authorization"))
            assertEquals("sid=1", first?.getHeader("Cookie"))
            assertEquals("keep", first?.getHeader("X-Keep"))

            val redirected = other.takeRequest(2, TimeUnit.SECONDS)
            assertNotNull(redirected)
            assertEquals("keep", redirected?.getHeader("X-Keep"))
            assertNull("Authorization leaked across origins", redirected?.getHeader("Authorization"))
            assertNull("Cookie leaked across origins", redirected?.getHeader("Cookie"))
            assertNull("Proxy-Authorization leaked across origins", redirected?.getHeader("Proxy-Authorization"))
        } finally {
            other.shutdown()
        }
    }

    @Test
    fun `a chunked response exceeding the byte cap is rejected without Content-Length`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                MockResponse().setResponseCode(200).setChunkedBody("x".repeat(4096), 256)
        }
        val bridge = LnHttpBridge(
            baseClient = { OkHttpClient() },
            delayMsProvider = { 0L },
            maxResponseBytes = 1024L,
        )

        val failure = runCatching { withTimeout(5_000) { bridge.fetchText(url()) } }.exceptionOrNull()

        assertTrue("Expected IOException, got $failure", failure is IOException)
        assertTrue("Message was ${failure?.message}", failure?.message?.contains("exceeds") == true)
        assertEquals(1, server.requestCount)
    }
}
