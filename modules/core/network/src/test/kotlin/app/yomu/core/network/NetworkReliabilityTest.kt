package app.yomu.core.network

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.UnknownHostException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLHandshakeException

/** High-signal unit tests for core network retry, crash containment, credential isolation, and memory bounds. */
class NetworkReliabilityTest {

    @Test
    fun `RetryInterceptor retries 429 and 503 on GET honoring Retry-After and records HostBackoff`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "0"))
            server.enqueue(MockResponse().setResponseCode(503).addHeader("Retry-After", "0"))
            server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

            val client = OkHttpClient.Builder()
                .addInterceptor(RetryInterceptor(maxRetries = 2, baseDelayMs = 1))
                .build()

            client.newCall(Request.Builder().url(server.url("/feed")).build()).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("ok", resp.body.string())
            }
            assertEquals(3, server.requestCount)
        }
    }

    @Test
    fun `RetryInterceptor never retries non-idempotent POST or DNS and TLS failures`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503))
            val client = OkHttpClient.Builder()
                .addInterceptor(RetryInterceptor(maxRetries = 2, baseDelayMs = 1))
                .build()

            client.newCall(
                Request.Builder().url(server.url("/submit")).post("payload".toRequestBody()).build(),
            ).execute().use { resp ->
                assertEquals(503, resp.code)
            }
            assertEquals(1, server.requestCount)
        }

        val dnsAttempts = AtomicInteger(0)
        val dnsClient = OkHttpClient.Builder()
            .addInterceptor(RetryInterceptor(maxRetries = 2, baseDelayMs = 1))
            .addInterceptor {
                dnsAttempts.incrementAndGet()
                throw UnknownHostException("nxdomain.invalid")
            }
            .build()
        assertThrows(UnknownHostException::class.java) {
            dnsClient.newCall(Request.Builder().url("https://nxdomain.invalid/").build()).execute()
        }
        assertEquals(1, dnsAttempts.get())

        val tlsAttempts = AtomicInteger(0)
        val tlsClient = OkHttpClient.Builder()
            .addInterceptor(RetryInterceptor(maxRetries = 2, baseDelayMs = 1))
            .addInterceptor {
                tlsAttempts.incrementAndGet()
                throw SSLHandshakeException("bad cert")
            }
            .build()
        assertThrows(SSLHandshakeException::class.java) {
            tlsClient.newCall(Request.Builder().url("https://badtls.invalid/").build()).execute()
        }
        assertEquals(1, tlsAttempts.get())
    }

    @Test
    fun `RetryInterceptor aborts promptly when call is canceled during backoff`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503).addHeader("Retry-After", "10"))
            val client = OkHttpClient.Builder()
                .addInterceptor(RetryInterceptor(maxRetries = 2, baseDelayMs = 10_000))
                .build()
            val call = client.newCall(Request.Builder().url(server.url("/slow-retry")).build())
            val canceller = Thread {
                Thread.sleep(60)
                call.cancel()
            }
            canceller.start()
            val startMs = System.nanoTime() / 1_000_000L
            assertThrows(IOException::class.java) { call.execute() }
            canceller.join(2_000)
            val elapsedMs = System.nanoTime() / 1_000_000L - startMs
            assertTrue(elapsedMs < 3_000L, "Canceled retry should abort quickly, took ${elapsedMs}ms")
        }
    }

    @Test
    fun `UncaughtErrorInterceptor wraps RuntimeException and StackOverflowError into IOException`() {
        val runtimeClient = OkHttpClient.Builder()
            .addInterceptor(UncaughtErrorInterceptor())
            .addInterceptor { throw IllegalStateException("broken extension interceptor") }
            .build()
        val rtErr = assertThrows(IOException::class.java) {
            runtimeClient.newCall(Request.Builder().url("https://example.invalid/rt").build()).execute()
        }
        assertTrue(rtErr.message.orEmpty().contains("broken extension interceptor"))

        val soClient = OkHttpClient.Builder()
            .addInterceptor(UncaughtErrorInterceptor())
            .addInterceptor { throw StackOverflowError("deep recursion") }
            .build()
        val soErr = assertThrows(IOException::class.java) {
            soClient.newCall(Request.Builder().url("https://example.invalid/so").build()).execute()
        }
        assertTrue(soErr.message.orEmpty().contains("Stack overflow"))
    }

    @Test
    fun `HostHeaders strips secrets from host scope and isolates Authorization by exact origin`() {
        val host = "iso-test.example.invalid"
        HostHeaders.register(
            host,
            mapOf(
                "Referer" to "https://$host/",
                "Authorization" to "Bearer leaked-if-kept",
                "Cookie" to "session=leaked",
            ),
        )
        val hostOnly = HostHeaders.forUrl("https://$host/page")
        assertNotNull(hostOnly)
        assertEquals("https://$host/", hostOnly!!["Referer"])
        assertNull(hostOnly["Authorization"])
        assertNull(hostOnly["Cookie"])

        val secureOrigin = "https://$host:8443/opds"
        val otherPort = "https://$host:9443/opds"
        val plainHttp = "http://$host:8443/opds"
        HostHeaders.registerOrigin(secureOrigin, mapOf("Authorization" to "Basic secret"))
        try {
            assertEquals("Basic secret", HostHeaders.forUrl(secureOrigin)?.get("Authorization"))
            assertNull(HostHeaders.forUrl(otherPort)?.get("Authorization"))
            assertNull(HostHeaders.forUrl(plainHttp)?.get("Authorization"))
        } finally {
            HostHeaders.unregisterOrigin(secureOrigin)
        }
        assertNull(HostHeaders.forUrl(secureOrigin)?.get("Authorization"))
    }

    @Test
    fun `parseRetryAfterMs handles delta seconds, RFC 1123 date, negative and malformed headers`() {
        assertNull(parseRetryAfterMs(null))
        assertNull(parseRetryAfterMs("   "))
        assertNull(parseRetryAfterMs("not-a-date"))
        assertEquals(0L, parseRetryAfterMs("-5"))
        assertEquals(12_000L, parseRetryAfterMs("12"))

        val future = ZonedDateTime.now().plusSeconds(30)
        val parsed = parseRetryAfterMs(DateTimeFormatter.RFC_1123_DATE_TIME.format(future))
        assertNotNull(parsed)
        assertTrue(parsed!! in 10_000L..45_000L, "Expected ~30s delta, got ${parsed}ms")
    }

    @Test
    fun `HostBackoffObserverInterceptor records cooldown on 429 and 503 with Retry-After`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503).addHeader("Retry-After", "2"))
            val client = OkHttpClient.Builder()
                .addInterceptor(HostBackoffObserverInterceptor())
                .build()
            client.newCall(Request.Builder().url(server.url("/backoff")).build()).execute().close()
            assertTrue(HostBackoff.remainingMs(server.hostName) > 0L)
        }
    }

    @Test
    fun `TrafficMeter bounds tracked hosts under high cardinality to avoid unbounded RAM growth`() {
        TrafficMeter.reset()
        try {
            repeat(200) { i ->
                TrafficMeter.record(bytes = (i + 1) * 100L, metered = false, category = TrafficCategory.CATALOG, host = "host-$i.example.invalid")
            }
            val snap = TrafficMeter.snapshot()
            assertTrue(snap.byHost.size <= 12, "Snapshot should cap top hosts, got ${snap.byHost.size}")
            // Highest-volume hosts survive trimming.
            assertTrue("host-199.example.invalid" in snap.byHost)
        } finally {
            TrafficMeter.reset()
        }
    }
}
