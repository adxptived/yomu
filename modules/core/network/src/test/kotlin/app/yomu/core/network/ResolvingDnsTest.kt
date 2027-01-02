package app.yomu.core.network

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** S06: a private or literal name is never sent to a public resolver. */
class ResolvingDnsTest {
    private val dns = ResolvingDns({ DohProvider.CLOUDFLARE }, { error("not used") })

    @Test
    fun publicHostnamesUseTheChosenResolver() {
        assertTrue(dns.isPublicName("example.org"))
        assertTrue(dns.isPublicName("mangadex.org"))
        assertTrue(dns.isPublicName("a.b.c.example.co.uk"))
    }

    @Test
    fun localNamesStayOnTheSystemResolver() {
        listOf("nas.local", "printer.lan", "server.home", "router.home.arpa", "files.internal", "share.intranet").forEach {
            assertFalse(dns.isPublicName(it), it)
        }
    }

    @Test
    fun literalsAndBareNamesAreNotPublic() {
        listOf("192.168.1.10", "10.0.0.1", "127.0.0.1", "fe80::1", "mypc", "").forEach {
            assertFalse(dns.isPublicName(it), it)
        }
    }

    @Test
    fun theProviderSelectionIsTolerant() {
        assertEquals(DohProvider.OFF, DohProvider.of(null))
        assertEquals(DohProvider.OFF, DohProvider.of("GONE"))
        assertEquals(DohProvider.GOOGLE, DohProvider.of("GOOGLE"))
    }

    @Test
    fun nxdomainDoesNotTripGlobalCooldownAndValidLookupIsCached() {
        var dohCalls = 0
        var systemCalls = 0
        val addr = InetAddress.getByAddress("example.org", byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
        val fakeDoh = Dns { host ->
            dohCalls++
            if (host == "missing.example.org") throw UnknownHostException(host)
            listOf(addr)
        }
        val fakeSystem = Dns { host ->
            systemCalls++
            throw UnknownHostException(host)
        }
        val resolving = ResolvingDns(
            provider = { DohProvider.CLOUDFLARE },
            client = { error("not used") },
            dohFactory = { fakeDoh },
            systemDns = fakeSystem,
        )

        // Clean NXDOMAIN falls back to system, must NOT trip the global 60s DoH cooldown.
        runCatching { resolving.lookup("missing.example.org") }
        assertEquals(1, dohCalls)
        assertEquals(1, systemCalls)

        // Next public lookup still uses DoH, then is served from the in-memory TTL cache.
        assertEquals(listOf(addr), resolving.lookup("example.org"))
        assertEquals(listOf(addr), resolving.lookup("example.org"))
        assertEquals(2, dohCalls)
        assertEquals(1, systemCalls)

        // Clearing cache forces a fresh DoH lookup.
        resolving.clearCache()
        assertEquals(listOf(addr), resolving.lookup("example.org"))
        assertEquals(3, dohCalls)
    }

    @Test
    fun dohOffRescuesSystemDnsFailureWithFallbackDohAndCachesResult() {
        var systemCalls = 0
        var dohCalls = 0
        val ipv6 = InetAddress.getByName("2606:4700:4700::1111")
        val ipv4 = InetAddress.getByAddress("gutendex.com", byteArrayOf(104, 21, 55, 1))
        val fakeSystem = Dns { host ->
            systemCalls++
            throw UnknownHostException("Unable to resolve host \"$host\": No address associated with hostname")
        }
        val fakeDoh = Dns { _ ->
            dohCalls++
            listOf(ipv6, ipv4)
        }
        val resolving = ResolvingDns(
            provider = { DohProvider.OFF },
            client = { error("not used") },
            dohFactory = { fakeDoh },
            systemDns = fakeSystem,
        )

        val resolved = resolving.lookup("gutendex.com")
        // IPv4 is sorted ahead of IPv6 when both are present.
        assertEquals(listOf(ipv4, ipv6), resolved)
        assertEquals(1, systemCalls)
        assertEquals(1, dohCalls)

        // Subsequent lookup while system DNS is still failing hits the rescue cache instead of repeating DoH.
        assertEquals(listOf(ipv4, ipv6), resolving.lookup("gutendex.com"))
        assertEquals(2, systemCalls)
        assertEquals(1, dohCalls)
    }

    @Test
    fun dohTransportFailureFailsOverToSecondaryProvider() {
        val addr = InetAddress.getByAddress("example.org", byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
        val tried = mutableListOf<DohProvider>()
        val resolving = ResolvingDns(
            provider = { DohProvider.CLOUDFLARE },
            client = { error("not used") },
            dohFactory = { p ->
                Dns { _ ->
                    tried += p
                    if (p == DohProvider.CLOUDFLARE) {
                        throw UnknownHostException("connect failed").apply {
                            initCause(java.io.IOException("TLS handshake failed"))
                        }
                    }
                    listOf(addr)
                }
            },
            systemDns = Dns { throw UnknownHostException(it) },
        )

        assertEquals(listOf(addr), resolving.lookup("example.org"))
        assertEquals(listOf(DohProvider.CLOUDFLARE, DohProvider.GOOGLE), tried)
    }

    @Test
    fun realDohHttp503TripsPrimaryCooldownFailsOverAndSkipsPrimaryUntilCacheCleared() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503))
            server.enqueue(MockResponse().setResponseCode(503))
            val fallback = InetAddress.getByAddress("fallback.example", byteArrayOf(1, 2, 3, 4))
            val calls = ConcurrentHashMap<DohProvider, AtomicInteger>()
            val resolving = realDohResolving(
                server = server,
                primary = DohProvider.CLOUDFLARE,
                fallbackAddress = fallback,
                calls = calls,
            )

            assertEquals(listOf(fallback), resolving.lookup("first.example.org"))
            assertEquals(1, calls.count(DohProvider.CLOUDFLARE))
            assertEquals(1, calls.count(DohProvider.GOOGLE))
            assertEquals(0, calls.count(DohProvider.ADGUARD))

            // While the primary is in cooldown, a different host must not touch it again.
            assertEquals(listOf(fallback), resolving.lookup("second.example.org"))
            assertEquals(1, calls.count(DohProvider.CLOUDFLARE), "Primary should stay in cooldown")
            assertEquals(2, calls.count(DohProvider.GOOGLE))

            // clearCache() also clears the cooldown so the primary is retried.
            resolving.clearCache()
            assertEquals(listOf(fallback), resolving.lookup("first.example.org"))
            assertEquals(2, calls.count(DohProvider.CLOUDFLARE))
            assertEquals(3, calls.count(DohProvider.GOOGLE))
            assertEquals(2, server.requestCount)
        }
    }

    @Test
    fun realDohReadTimeoutTripsPrimaryCooldownAndFallsBackPromptly() {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setHeadersDelay(600, TimeUnit.MILLISECONDS)
                    .setResponseCode(503),
            )
            val fallback = InetAddress.getByAddress("fallback.example", byteArrayOf(1, 2, 3, 4))
            val calls = ConcurrentHashMap<DohProvider, AtomicInteger>()
            val resolving = realDohResolving(
                server = server,
                primary = DohProvider.CLOUDFLARE,
                fallbackAddress = fallback,
                calls = calls,
                readTimeoutMs = 150L,
            )

            val startMs = System.nanoTime() / 1_000_000L
            assertEquals(listOf(fallback), resolving.lookup("timeout.example.org"))
            val elapsedMs = System.nanoTime() / 1_000_000L - startMs
            assertTrue(elapsedMs >= 100L, "Expected real read timeout delay, got ${elapsedMs}ms")
            assertTrue(elapsedMs < 2_000L, "DoH read timeout fallback took ${elapsedMs}ms")
            assertEquals(1, calls.count(DohProvider.CLOUDFLARE))
            assertEquals(1, server.requestCount)

            // Primary is now in cooldown: another host skips it entirely.
            assertEquals(listOf(fallback), resolving.lookup("another-timeout.example.org"))
            assertEquals(1, calls.count(DohProvider.CLOUDFLARE), "Primary should stay in cooldown")
            assertEquals(2, calls.count(DohProvider.GOOGLE))
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun realDohMalformedBodyFailsOverWithoutThrowing() {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "application/dns-message")
                    .setBody("not-a-dns-packet"),
            )
            val fallback = InetAddress.getByAddress("fallback.example", byteArrayOf(1, 2, 3, 4))
            val calls = ConcurrentHashMap<DohProvider, AtomicInteger>()
            val resolving = realDohResolving(
                server = server,
                primary = DohProvider.CLOUDFLARE,
                fallbackAddress = fallback,
                calls = calls,
            )

            assertEquals(listOf(fallback), resolving.lookup("malformed.example.org"))
            assertEquals(1, calls.count(DohProvider.CLOUDFLARE))
            assertEquals(1, calls.count(DohProvider.GOOGLE))
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun concurrentLookupsForSameHostDeduplicateToSingleDohCall() {
        val addr = InetAddress.getByAddress("example.org", byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val dohCalls = AtomicInteger(0)
        val systemCalls = AtomicInteger(0)
        val resolving = ResolvingDns(
            provider = { DohProvider.CLOUDFLARE },
            client = { error("not used") },
            dohFactory = {
                Dns { _ ->
                    dohCalls.incrementAndGet()
                    entered.countDown()
                    release.await(2, TimeUnit.SECONDS)
                    listOf(addr)
                }
            },
            systemDns = Dns {
                systemCalls.incrementAndGet()
                listOf(addr)
            },
        )

        val results = arrayOfNulls<List<InetAddress>>(2)
        val failures = arrayOfNulls<Throwable>(2)
        val first = Thread {
            try {
                results[0] = resolving.lookup("concurrent.example.org")
            } catch (t: Throwable) {
                failures[0] = t
            }
        }
        val second = Thread {
            try {
                results[1] = resolving.lookup("concurrent.example.org")
            } catch (t: Throwable) {
                failures[1] = t
            }
        }

        first.start()
        assertTrue(entered.await(2, TimeUnit.SECONDS), "First DoH lookup should start")
        second.start()
        awaitBlocked(second)
        release.countDown()
        first.join(2_000)
        second.join(2_000)

        assertFalse(first.isAlive, "First lookup thread did not finish")
        assertFalse(second.isAlive, "Second lookup thread did not finish")
        assertNull(failures[0])
        assertNull(failures[1])
        assertEquals(listOf(addr), results[0])
        assertEquals(listOf(addr), results[1])
        assertEquals(1, dohCalls.get(), "Concurrent lookup must invoke the DoH resolver once")
        assertEquals(0, systemCalls.get())
    }

    @Test
    fun concurrentLookupFailureCleansInFlightSoLaterLookupRetriesCleanly() {
        val addr = InetAddress.getByAddress("example.org", byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
        val fallback = InetAddress.getByAddress("fallback.example", byteArrayOf(1, 2, 3, 4))
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val dohCalls = AtomicInteger(0)
        val systemCalls = AtomicInteger(0)
        val resolving = ResolvingDns(
            provider = { DohProvider.CLOUDFLARE },
            client = { error("not used") },
            dohFactory = {
                Dns { host ->
                    if (dohCalls.incrementAndGet() == 1) {
                        entered.countDown()
                        release.await(2, TimeUnit.SECONDS)
                        // Clean NXDOMAIN-style failure: must not trip the transport cooldown.
                        throw UnknownHostException(host)
                    }
                    listOf(addr)
                }
            },
            systemDns = Dns {
                systemCalls.incrementAndGet()
                listOf(fallback)
            },
        )

        val results = arrayOfNulls<List<InetAddress>>(2)
        val failures = arrayOfNulls<Throwable>(2)
        val first = Thread {
            try {
                results[0] = resolving.lookup("concurrent-failure.example.org")
            } catch (t: Throwable) {
                failures[0] = t
            }
        }
        val second = Thread {
            try {
                results[1] = resolving.lookup("concurrent-failure.example.org")
            } catch (t: Throwable) {
                failures[1] = t
            }
        }

        first.start()
        assertTrue(entered.await(2, TimeUnit.SECONDS), "First DoH lookup should start")
        second.start()
        awaitBlocked(second)
        release.countDown()
        first.join(2_000)
        second.join(2_000)

        assertFalse(first.isAlive, "First lookup thread did not finish")
        assertFalse(second.isAlive, "Second lookup thread did not finish")
        assertNull(failures[0])
        assertNull(failures[1])
        assertEquals(listOf(fallback), results[0])
        assertEquals(listOf(fallback), results[1])
        assertEquals(1, dohCalls.get())
        assertEquals(1, systemCalls.get())

        // The failed in-flight entry is removed, so a new lookup retries DoH instead of reusing a stale result.
        assertEquals(listOf(addr), resolving.lookup("concurrent-failure.example.org"))
        assertEquals(2, dohCalls.get())
        assertEquals(1, systemCalls.get())
    }

    private fun realDohResolving(
        server: MockWebServer,
        primary: DohProvider,
        fallbackAddress: InetAddress,
        calls: ConcurrentHashMap<DohProvider, AtomicInteger>,
        readTimeoutMs: Long = 2_000L,
        systemDns: Dns = Dns { host -> throw UnknownHostException(host) },
    ): ResolvingDns = ResolvingDns(
        provider = { primary },
        client = { error("not used") },
        dohFactory = { provider ->
            if (provider == primary) {
                val real = DnsOverHttps.Builder()
                    .client(
                        OkHttpClient.Builder()
                            .retryOnConnectionFailure(false)
                            .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
                            .build(),
                    )
                    .url(server.url("/dns-query"))
                    .bootstrapDnsHosts(InetAddress.getByName("127.0.0.1"))
                    .includeIPv6(false)
                    .resolvePrivateAddresses(true)
                    .resolvePublicAddresses(true)
                    .build()
                Dns { host ->
                    calls.computeIfAbsent(provider) { AtomicInteger() }.incrementAndGet()
                    real.lookup(host)
                }
            } else {
                Dns { _ ->
                    calls.computeIfAbsent(provider) { AtomicInteger() }.incrementAndGet()
                    listOf(fallbackAddress)
                }
            }
        },
        systemDns = systemDns,
    )

    private fun awaitBlocked(thread: Thread, timeoutMs: Long = 2_000L) {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (thread.state != Thread.State.WAITING && thread.state != Thread.State.TIMED_WAITING) {
            if (System.nanoTime() >= deadline) return
            Thread.sleep(5)
        }
    }

    private fun Map<DohProvider, AtomicInteger>.count(provider: DohProvider): Int =
        this[provider]?.get() ?: 0
}
