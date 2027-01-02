package app.yomu.core.network

import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress

/** A DNS-over-HTTPS endpoint the user may pick; [url] is the JSON API of a resolver that supports it. */
enum class DohProvider(val url: String) {
    OFF(""),
    CLOUDFLARE("https://cloudflare-dns.com/dns-query"),
    GOOGLE("https://dns.google/dns-query"),
    ADGUARD("https://dns.adguard-dns.com/dns-query"),
    ;

    companion object {
        fun of(name: String?): DohProvider = entries.firstOrNull { it.name == name } ?: OFF
    }
}

/**
 * A [Dns] that resolves through the chosen [DohProvider] while it is on.
 *
 * Three things keep this from breaking a working app:
 * - the choice is read per lookup, so switching the setting needs no new client (the user-agent does the same);
 * - names that are not public — an address literal, a bare host name, `.local`/`.lan`/an internal suffix — go to the
 *   system resolver, because a public resolver cannot know them and a server on the LAN must keep working;
 * - when the endpoint itself fails, the system resolver answers instead of failing the request.
 */
class ResolvingDns internal constructor(
    private val provider: () -> DohProvider,
    private val client: () -> OkHttpClient,
    private val dohFactory: ((DohProvider) -> Dns)? = null,
    private val systemDns: Dns = Dns.SYSTEM,
) : Dns {
    constructor(
        provider: () -> DohProvider,
        client: () -> OkHttpClient,
    ) : this(provider, client, dohFactory = null, systemDns = Dns.SYSTEM)

    private val builtLock = Any()
    private val builtResolvers = mutableMapOf<DohProvider, Dns>()
    private val failedProviders = java.util.concurrent.ConcurrentHashMap<DohProvider, Long>()

    private data class CachedEntry(val addresses: List<InetAddress>, val expiresAtMs: Long)
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, CachedEntry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEntry>?): Boolean = size > MAX_CACHE_ENTRIES
    }
    private val inFlight = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.CompletableFuture<List<InetAddress>>>()

    /** Clears cached DNS entries and failure cooldowns (e.g., after Wi-Fi/cellular network change). */
    fun clearCache() {
        synchronized(cacheLock) { cache.clear() }
        failedProviders.clear()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val chosen = provider()
        if (!isPublicName(hostname)) return systemDns.lookup(hostname)
        if (chosen == DohProvider.OFF) {
            return lookupSystemWithDohRescue(hostname)
        }
        return lookupWithDoh(chosen, hostname)
    }

    /**
     * Default mode (`DohProvider.OFF`): tries the system resolver first so local/VPN split-DNS works as configured.
     * If system DNS fails with [java.net.UnknownHostException] (for instance `GaiException: EAI_NODATA` under a VPN
     * or ISP DNS filtering), transparently rescues the lookup through public DoH resolvers before failing.
     */
    private fun lookupSystemWithDohRescue(hostname: String): List<InetAddress> {
        val systemError = try {
            val result = systemDns.lookup(hostname)
            if (result.isNotEmpty()) return preferIpv4First(result)
            java.net.UnknownHostException("System DNS returned no addresses for $hostname")
        } catch (e: java.net.UnknownHostException) {
            e
        }
        val key = "RESCUE:${hostname.lowercase()}"
        val nowMs = System.nanoTime() / 1_000_000L
        synchronized(cacheLock) {
            cache[key]?.takeIf { it.expiresAtMs > nowMs }?.let { return it.addresses }
        }
        return deduplicatedLookup(key, hostname, fallback = { throw systemError }) {
            for (candidate in FALLBACK_PROVIDERS) {
                if (isInCooldown(candidate, System.nanoTime() / 1_000_000L)) continue
                val res = tryDohProvider(candidate, hostname)
                if (res != null && res.isNotEmpty()) {
                    val ordered = preferIpv4First(res)
                    synchronized(cacheLock) {
                        cache[key] = CachedEntry(ordered, System.nanoTime() / 1_000_000L + CACHE_TTL_MS)
                    }
                    return@deduplicatedLookup ordered
                }
            }
            throw systemError
        }
    }

    private fun lookupWithDoh(chosen: DohProvider, hostname: String): List<InetAddress> {
        val nowMs = System.nanoTime() / 1_000_000L
        val key = "${chosen.name}:${hostname.lowercase()}"
        synchronized(cacheLock) {
            cache[key]?.takeIf { it.expiresAtMs > nowMs }?.let { return it.addresses }
        }
        if (isInCooldown(chosen, nowMs)) {
            // Chosen DoH resolver is temporarily unreachable: try secondary DoH providers before system DNS.
            for (secondary in FALLBACK_PROVIDERS) {
                if (secondary == chosen || isInCooldown(secondary, nowMs)) continue
                val rescued = tryDohProvider(secondary, hostname)
                if (rescued != null && rescued.isNotEmpty()) {
                    val ordered = preferIpv4First(rescued)
                    synchronized(cacheLock) {
                        cache[key] = CachedEntry(ordered, System.nanoTime() / 1_000_000L + CACHE_TTL_MS)
                    }
                    return ordered
                }
            }
            return preferIpv4First(systemDns.lookup(hostname))
        }
        return deduplicatedLookup(key, hostname, fallback = { preferIpv4First(systemDns.lookup(hostname)) }) {
            var transportFailure = false
            val primaryResult = runCatching { dnsFor(chosen).lookup(hostname) }
                .onSuccess { list ->
                    if (list.isNotEmpty()) {
                        val ordered = preferIpv4First(list)
                        synchronized(cacheLock) {
                            cache[key] = CachedEntry(ordered, System.nanoTime() / 1_000_000L + CACHE_TTL_MS)
                        }
                    }
                }
                .onFailure { err ->
                    // Only trip the 60s DoH cooldown on transport/HTTP errors reaching the resolver,
                    // NOT on a clean NXDOMAIN UnknownHostException for one dead domain.
                    transportFailure = isTransportFailure(err)
                    if (transportFailure) {
                        failedProviders[chosen] = System.nanoTime() / 1_000_000L + FAILURE_COOLDOWN_MS
                    }
                }
                .getOrNull()
            if (primaryResult != null && primaryResult.isNotEmpty()) {
                return@deduplicatedLookup preferIpv4First(primaryResult)
            }
            if (transportFailure) {
                val now = System.nanoTime() / 1_000_000L
                for (secondary in FALLBACK_PROVIDERS) {
                    if (secondary == chosen || isInCooldown(secondary, now)) continue
                    val rescued = tryDohProvider(secondary, hostname)
                    if (rescued != null && rescued.isNotEmpty()) {
                        val ordered = preferIpv4First(rescued)
                        synchronized(cacheLock) {
                            cache[key] = CachedEntry(ordered, System.nanoTime() / 1_000_000L + CACHE_TTL_MS)
                        }
                        return@deduplicatedLookup ordered
                    }
                }
            }
            preferIpv4First(systemDns.lookup(hostname))
        }
    }

    private fun tryDohProvider(candidate: DohProvider, hostname: String): List<InetAddress>? =
        runCatching { dnsFor(candidate).lookup(hostname) }
            .onFailure { err ->
                if (isTransportFailure(err)) {
                    failedProviders[candidate] = System.nanoTime() / 1_000_000L + FAILURE_COOLDOWN_MS
                }
            }
            .getOrNull()

    private fun isTransportFailure(err: Throwable): Boolean {
        if (err !is java.net.UnknownHostException) return true
        if (err.cause != null && err.cause !is java.net.UnknownHostException) return true
        // DnsOverHttps can attach additional failed exchange errors as suppressed exceptions.
        return err.suppressed.any { it !is java.net.UnknownHostException }
    }

    private fun isInCooldown(provider: DohProvider, nowMs: Long): Boolean {
        val until = failedProviders[provider] ?: return false
        return nowMs < until
    }

    private inline fun deduplicatedLookup(
        key: String,
        hostname: String,
        fallback: () -> List<InetAddress>,
        work: () -> List<InetAddress>,
    ): List<InetAddress> {
        val fresh = java.util.concurrent.CompletableFuture<List<InetAddress>>()
        val existing = inFlight.putIfAbsent(key, fresh)
        if (existing != null) {
            return try {
                existing.get(10, java.util.concurrent.TimeUnit.SECONDS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw java.net.UnknownHostException("DNS lookup interrupted for $hostname")
            } catch (_: Exception) {
                fallback()
            }
        }
        return try {
            val result = work()
            fresh.complete(result)
            result
        } catch (t: Throwable) {
            fresh.completeExceptionally(t)
            throw t
        } finally {
            inFlight.remove(key, fresh)
        }
    }

    /**
     * Keeps IPv4 addresses ahead of IPv6 when both families are available. Dual-stack mobile/VPN links often
     * route API calls and media CDN calls over different address families, causing IP-bound URLs (like YouTube's
     * `googlevideo.com`) to fail with HTTP 403 while IPv6-only networks continue to work unaffected.
     */
    private fun preferIpv4First(addresses: List<InetAddress>): List<InetAddress> {
        if (addresses.size <= 1) return addresses
        var hasV4 = false
        var hasV6 = false
        for (a in addresses) {
            if (a is java.net.Inet6Address) hasV6 = true else hasV4 = true
            if (hasV4 && hasV6) break
        }
        return if (hasV4 && hasV6) addresses.sortedBy { it is java.net.Inet6Address } else addresses
    }

    private fun dnsFor(chosen: DohProvider): Dns = synchronized(builtLock) {
        builtResolvers[chosen]?.let { return it }
        val dns = dohFactory?.invoke(chosen) ?: run {
            val bootstrap = bootstrapAddresses(chosen)
            DnsOverHttps.Builder()
                .client(client())
                .url(chosen.url.toHttpUrl())
                .apply { if (bootstrap.isNotEmpty()) bootstrapDnsHosts(bootstrap) }
                .build()
        }
        builtResolvers[chosen] = dns
        dns
    }

    private fun bootstrapAddresses(chosen: DohProvider): List<InetAddress> = when (chosen) {
        DohProvider.CLOUDFLARE -> listOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001")
        DohProvider.GOOGLE -> listOf("8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844")
        DohProvider.ADGUARD -> listOf("94.140.14.14", "94.140.15.15", "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff")
        DohProvider.OFF -> emptyList()
    }.mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }

    /**
     * True only for public DNS names. An address literal, a single-label host name and anything under a private
     * suffix (a NAS, a printer, an intranet) are the user's own network: resolved locally, never sent to a third party.
     */
    fun isPublicName(hostname: String): Boolean {
        val name = hostname.trim().trimEnd('.').lowercase()
        if (name.isEmpty() || name.contains(':')) return false
        if (IPV4_REGEX.matches(name)) return false
        if (!name.contains('.')) return false
        if (name.endsWith(".ts.net")) return false
        val tld = name.substringAfterLast('.')
        return tld !in PRIVATE_SUFFIXES
    }

    private companion object {
        val IPV4_REGEX = Regex("""\d{1,3}(\.\d{1,3}){3}""")
        val PRIVATE_SUFFIXES = setOf("local", "lan", "home", "internal", "intranet", "corp", "localdomain", "arpa", "tailscale", "wireguard")
        val FALLBACK_PROVIDERS = listOf(DohProvider.CLOUDFLARE, DohProvider.GOOGLE, DohProvider.ADGUARD)
        const val FAILURE_COOLDOWN_MS = 60_000L
        const val CACHE_TTL_MS = 60_000L
        const val MAX_CACHE_ENTRIES = 256
    }
}
