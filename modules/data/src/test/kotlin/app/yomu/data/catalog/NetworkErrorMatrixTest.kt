package app.yomu.data.catalog

import app.yomu.core.common.AppError
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceHealthTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.Executors

/**
 * Verifies the §4.3 network & source error matrix against a local loopback HTTP server
 * and [SourceHealthTracker], without depending on external third-party catalogs.
 */
class NetworkErrorMatrixTest {

    @Test
    fun offline404AndWebViewDoNotPoisonSourceHealth() {
        var now = 10_000L
        val tracker = SourceHealthTracker(clock = { now })
        val src = 101L

        tracker.failure(src, AppError.NoNetwork())
        tracker.failure(src, AppError.Http(404))
        tracker.failure(src, AppError.NeedsWebView("https://example.invalid/check"))

        val health = tracker[src]
        assertEquals(0, health.failures)
        assertFalse(health.unstable)
        assertFalse(tracker.isCircuitOpen(src))
    }

    @Test
    fun failingSourceOpensCircuitWithoutAffectingHealthyPeers() {
        var now = 100_000L
        val tracker = SourceHealthTracker(clock = { now })
        val badSource = 1L
        val fastA = 2L
        val fastB = 3L

        // Two healthy peers respond quickly.
        tracker.success(fastA, latencyMs = 120L)
        tracker.success(fastB, latencyMs = 180L)

        // Third source hits 503 repeatedly and opens its circuit breaker.
        repeat(SourceHealth.CIRCUIT_OPEN_AFTER) {
            tracker.failure(badSource, AppError.Http(503))
        }
        assertTrue(tracker[badSource].unstable)
        assertTrue(tracker.isCircuitOpen(badSource))

        // Fast peers remain completely unaffected.
        assertFalse(tracker[fastA].unstable)
        assertFalse(tracker.isCircuitOpen(fastA))
        assertFalse(tracker[fastB].unstable)
        assertFalse(tracker.isCircuitOpen(fastB))

        // After cooldown elapses, half-open probe is allowed and success resets failures.
        now += SourceHealth.BASE_COOLDOWN_MS + 1L
        assertFalse(tracker.isCircuitOpen(badSource))
        tracker.success(badSource, latencyMs = 200L)
        assertEquals(0, tracker[badSource].failures)
    }

    @Test
    fun localHttpServerMatrixCovers429RetryAfter404503AndMalformedBody() {
        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val pool = Executors.newSingleThreadExecutor()
        val task = pool.submit {
            while (!server.isClosed) {
                val sock = runCatching { server.accept() }.getOrNull() ?: break
                sock.use { s ->
                    val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                    val reqLine = reader.readLine().orEmpty()
                    while (reader.readLine().orEmpty().isNotEmpty()) { /* drain headers */ }
                    val path = reqLine.split(" ").getOrNull(1).orEmpty()
                    val response = when (path) {
                        "/rate-limited" -> "HTTP/1.1 429 Too Many Requests\r\nRetry-After: 60\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        "/missing-chapter" -> "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        "/server-error" -> "HTTP/1.1 503 Service Unavailable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        else -> {
                            val body = "<html><body><div>Unexpected structure</div></body></html>"
                            "HTTP/1.1 200 OK\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                        }
                    }
                    s.getOutputStream().write(response.toByteArray(Charsets.UTF_8))
                    s.getOutputStream().flush()
                }
            }
        }
        try {
            val base = "http://127.0.0.1:${server.localPort}"

            val c429 = URL("$base/rate-limited").openConnection() as HttpURLConnection
            assertEquals(429, c429.responseCode)
            assertEquals("60", c429.getHeaderField("Retry-After"))
            c429.disconnect()

            val c404 = URL("$base/missing-chapter").openConnection() as HttpURLConnection
            assertEquals(404, c404.responseCode)
            c404.disconnect()

            val c503 = URL("$base/server-error").openConnection() as HttpURLConnection
            assertEquals(503, c503.responseCode)
            c503.disconnect()

            val c200 = URL("$base/changed-layout").openConnection() as HttpURLConnection
            assertEquals(200, c200.responseCode)
            val html = c200.inputStream.bufferedReader().readText()
            assertTrue(html.contains("Unexpected structure"))
            c200.disconnect()
        } finally {
            server.close()
            task.cancel(true)
            pool.shutdownNow()
        }
    }
}
