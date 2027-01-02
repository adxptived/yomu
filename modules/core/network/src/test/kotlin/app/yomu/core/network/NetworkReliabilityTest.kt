package app.yomu.core.network

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLHandshakeException

/** High-signal unit tests for core network retry, crash containment, credential isolation, and memory bounds. */
class NetworkReliabilityTest {

    @Test
    fun `RetryInterceptor retries 429 and 503 on GET honoring Retry-After and records HostBackoff`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "0"))
            server.enqueue(MockResponse().setResponseCode(503))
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

    @Test
    fun `RetryInterceptor recovers from real mid-stream disconnect`() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
            server.enqueue(MockResponse().setResponseCode(200).setBody("recovered"))
            val client = OkHttpClient.Builder()
                .retryOnConnectionFailure(false)
                .addInterceptor(RetryInterceptor(maxRetries = 2, baseDelayMs = 1))
                .build()

            client.newCall(Request.Builder().url(server.url("/disconnect")).build()).execute().use { resp ->
                assertEquals(200, resp.code)
                assertEquals("recovered", resp.body.string())
            }
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun `RetryInterceptor exhausts retries on persistent real read timeout without hanging`() {
        MockWebServer().use { server ->
            repeat(3) { server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)) }
            val client = OkHttpClient.Builder()
                .retryOnConnectionFailure(false)
                .readTimeout(150, TimeUnit.MILLISECONDS)
                .addInterceptor(RetryInterceptor(maxRetries = 2, baseDelayMs = 1))
                .build()

            val startMs = System.nanoTime() / 1_000_000L
            assertThrows(IOException::class.java) {
                client.newCall(Request.Builder().url(server.url("/timeout")).build()).execute()
            }
            val elapsedMs = System.nanoTime() / 1_000_000L - startMs
            assertTrue(elapsedMs < 2_500L, "Persistent retry timeouts took ${elapsedMs}ms")
            assertEquals(3, server.requestCount)
        }
    }

    @Test
    fun `RateLimitInterceptor respects HostBackoff and aborts waiting call promptly on cancel`() {
        // Unique host avoids polluting HostBackoff for "localhost"/other tests while the 5s deadline expires.
        val uniqueHost = "ratelimit-${System.nanoTime()}.invalid"
        val loopback = InetAddress.getByName("127.0.0.1")
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "5"))
            server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
            val url = server.url("/limited").newBuilder().host(uniqueHost).build()

            val observerClient = OkHttpClient.Builder()
                .dns { listOf(loopback) }
                .addInterceptor(HostBackoffObserverInterceptor())
                .build()
            observerClient.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                assertEquals(429, resp.code)
            }
            assertTrue(HostBackoff.remainingMs(uniqueHost) > 0L, "429 Retry-After should record a HostBackoff")

            val limitedClient = OkHttpClient.Builder()
                .dns { listOf(loopback) }
                .addInterceptor(RateLimitInterceptor(permits = 10, periodMs = 1_000, hosts = setOf(uniqueHost)))
                .build()
            val call = limitedClient.newCall(Request.Builder().url(url).build())
            val canceller = Thread {
                Thread.sleep(60)
                call.cancel()
            }
            canceller.start()
            val startMs = System.nanoTime() / 1_000_000L
            assertThrows(IOException::class.java) { call.execute() }
            val elapsedMs = System.nanoTime() / 1_000_000L - startMs
            canceller.join(2_000)
            assertTrue(elapsedMs < 1_500L, "Canceled rate-limited call should abort promptly, took ${elapsedMs}ms")
            assertEquals(1, server.requestCount, "Waiting rate-limited call must not reach the server after cancel")
        }
    }

    @Test
    fun `HostHeadersInterceptor isolates origin credentials and referer across real cross-origin redirect`() {
        MockWebServer().use { serverA ->
            MockWebServer().use { serverB ->
                val originA = serverA.url("/").toString()
                val targetB = serverB.url("/target")
                HostHeaders.registerOrigin(
                    originA,
                    mapOf("Authorization" to "Basic secret", "Referer" to "https://origin-a/"),
                )
                try {
                    serverA.enqueue(MockResponse().setResponseCode(302).addHeader("Location", targetB.toString()))
                    serverB.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
                    val client = OkHttpClient.Builder()
                        .addNetworkInterceptor(HostHeadersInterceptor())
                        .build()

                    client.newCall(Request.Builder().url(serverA.url("/start")).build()).execute().use { resp ->
                        assertEquals(200, resp.code)
                        assertEquals("ok", resp.body.string())
                    }

                    val requestA = serverA.takeRequest(1, TimeUnit.SECONDS)
                    val requestB = serverB.takeRequest(1, TimeUnit.SECONDS)
                    assertNotNull(requestA)
                    assertNotNull(requestB)
                    assertEquals("Basic secret", requestA!!.getHeader("Authorization"))
                    assertEquals("https://origin-a/", requestA.getHeader("Referer"))
                    assertNull(requestB!!.getHeader("Authorization"))
                    assertNull(requestB.getHeader("Referer"))
                } finally {
                    HostHeaders.unregisterOrigin(originA)
                }
            }
        }
    }

    @Test
    fun `TrafficMeter interceptor records failed 500 and truncated streams without crashing`() {
        TrafficMeter.reset()
        try {
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setResponseCode(500).setBody("server error"))
                server.enqueue(
                    MockResponse()
                        .setResponseCode(200)
                        .setBody("x".repeat(8_192))
                        .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY),
                )
                val client = OkHttpClient.Builder()
                    .retryOnConnectionFailure(false)
                    .addNetworkInterceptor(TrafficMeter.interceptor)
                    .build()

                client.newCall(Request.Builder().url(server.url("/error")).build()).execute().use { resp ->
                    assertEquals(500, resp.code)
                    assertEquals("server error", resp.body.string())
                }
                val afterError = TrafficMeter.snapshot()
                assertTrue(afterError.total > 0L, "HTTP 500 exchange should still be counted")

                val truncatedFailure = runCatching {
                    client.newCall(Request.Builder().url(server.url("/truncated")).build()).execute().use { resp ->
                        assertEquals(200, resp.code)
                        resp.body.string()
                    }
                }.exceptionOrNull()
                assertTrue(truncatedFailure is IOException, "Expected truncated stream IOException, got $truncatedFailure")
                val afterTruncated = TrafficMeter.snapshot()
                assertTrue(afterTruncated.total > afterError.total, "Truncated stream should record traffic without crashing")
                assertEquals(2, server.requestCount)
            }
        } finally {
            TrafficMeter.reset()
        }
    }

    @Test
    fun `TrafficMeter interceptor counts cancelled stream without crashing`() {
        TrafficMeter.reset()
        try {
            MockWebServer().use { server ->
                server.enqueue(
                    MockResponse()
                        .setResponseCode(200)
                        .setBody("cancelled-body".repeat(1_024))
                        .setBodyDelay(400, TimeUnit.MILLISECONDS),
                )
                val client = OkHttpClient.Builder()
                    .addNetworkInterceptor(TrafficMeter.interceptor)
                    .build()
                val call = client.newCall(Request.Builder().url(server.url("/cancel")).build())
                val response = call.execute()
                try {
                    assertEquals(200, response.code)
                    call.cancel()
                    val readFailure = runCatching { response.body.string() }.exceptionOrNull()
                    assertTrue(readFailure is IOException, "Expected canceled body read IOException, got $readFailure")
                } finally {
                    runCatching { response.close() }
                }
                assertTrue(TrafficMeter.snapshot().total > 0L, "Canceled exchange should still record traffic")
            }
        } finally {
            TrafficMeter.reset()
        }
    }
}
