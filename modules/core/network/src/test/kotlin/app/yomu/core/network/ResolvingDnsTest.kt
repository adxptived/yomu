package app.yomu.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
            assertFalse(it, dns.isPublicName(it))
        }
    }

    @Test
    fun literalsAndBareNamesAreNotPublic() {
        listOf("192.168.1.10", "10.0.0.1", "127.0.0.1", "fe80::1", "mypc", "").forEach {
            assertFalse(it, dns.isPublicName(it))
        }
    }

    @Test
    fun theProviderSelectionIsTolerant() {
        assertTrue(DohProvider.of(null) == DohProvider.OFF)
        assertTrue(DohProvider.of("GONE") == DohProvider.OFF)
        assertTrue(DohProvider.of("GOOGLE") == DohProvider.GOOGLE)
    }

    @Test
    fun nxdomainDoesNotTripGlobalCooldownAndValidLookupIsCached() {
        var dohCalls = 0
        var systemCalls = 0
        val addr = java.net.InetAddress.getByAddress("example.org", byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
        val fakeDoh = okhttp3.Dns { host ->
            dohCalls++
            if (host == "missing.example.org") throw java.net.UnknownHostException(host)
            listOf(addr)
        }
        val fakeSystem = okhttp3.Dns { host ->
            systemCalls++
            throw java.net.UnknownHostException(host)
        }
        val resolving = ResolvingDns(
            provider = { DohProvider.CLOUDFLARE },
            client = { error("not used") },
            dohFactory = { fakeDoh },
            systemDns = fakeSystem,
        )

        // Clean NXDOMAIN falls back to system, must NOT trip the global 60s DoH cooldown.
        runCatching { resolving.lookup("missing.example.org") }
        org.junit.Assert.assertEquals(1, dohCalls)
        org.junit.Assert.assertEquals(1, systemCalls)

        // Next public lookup still uses DoH, then is served from the in-memory TTL cache.
        org.junit.Assert.assertEquals(listOf(addr), resolving.lookup("example.org"))
        org.junit.Assert.assertEquals(listOf(addr), resolving.lookup("example.org"))
        org.junit.Assert.assertEquals(2, dohCalls)
        org.junit.Assert.assertEquals(1, systemCalls)

        // Clearing cache forces a fresh DoH lookup.
        resolving.clearCache()
        org.junit.Assert.assertEquals(listOf(addr), resolving.lookup("example.org"))
        org.junit.Assert.assertEquals(3, dohCalls)
    }

    @Test
    fun dohOffRescuesSystemDnsFailureWithFallbackDohAndCachesResult() {
        var systemCalls = 0
        var dohCalls = 0
        val ipv6 = java.net.InetAddress.getByName("2606:4700:4700::1111")
        val ipv4 = java.net.InetAddress.getByAddress("gutendex.com", byteArrayOf(104, 21, 55, 1))
        val fakeSystem = okhttp3.Dns { host ->
            systemCalls++
            throw java.net.UnknownHostException("Unable to resolve host \"$host\": No address associated with hostname")
        }
        val fakeDoh = okhttp3.Dns { _ ->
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
        org.junit.Assert.assertEquals(listOf(ipv4, ipv6), resolved)
        org.junit.Assert.assertEquals(1, systemCalls)
        org.junit.Assert.assertEquals(1, dohCalls)

        // Subsequent lookup while system DNS is still failing hits the rescue cache instead of repeating DoH.
        org.junit.Assert.assertEquals(listOf(ipv4, ipv6), resolving.lookup("gutendex.com"))
        org.junit.Assert.assertEquals(2, systemCalls)
        org.junit.Assert.assertEquals(1, dohCalls)
    }

    @Test
    fun dohTransportFailureFailsOverToSecondaryProvider() {
        val addr = java.net.InetAddress.getByAddress("example.org", byteArrayOf(93, 184.toByte(), 216.toByte(), 34))
        val tried = mutableListOf<DohProvider>()
        val resolving = ResolvingDns(
            provider = { DohProvider.CLOUDFLARE },
            client = { error("not used") },
            dohFactory = { p ->
                okhttp3.Dns { _ ->
                    tried += p
                    if (p == DohProvider.CLOUDFLARE) {
                        throw java.net.UnknownHostException("connect failed").apply {
                            initCause(java.io.IOException("TLS handshake failed"))
                        }
                    }
                    listOf(addr)
                }
            },
            systemDns = okhttp3.Dns { throw java.net.UnknownHostException(it) },
        )

        org.junit.Assert.assertEquals(listOf(addr), resolving.lookup("example.org"))
        org.junit.Assert.assertEquals(listOf(DohProvider.CLOUDFLARE, DohProvider.GOOGLE), tried)
    }
}
