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

    private var built: Dns? = null
    private var builtFor: DohProvider? = null
    @Volatile private var failedProvider: DohProvider? = null
    @Volatile private var failedUntilMs: Long = 0L

    private data class CachedEntry(val addresses: List<InetAddress>, val expiresAtMs: Long)
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, CachedEntry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEntry>?): Boolean = size > MAX_CACHE_ENTRIES
    }
    private val inFlight = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.CompletableFuture<List<InetAddress>>>()

    /** Clears cached DNS entries and failure cooldowns (e.g., after Wi-Fi/cellular network change). */
    fun clearCache() {
        synchronized(cacheLock) { cache.clear() }
        failedProvider = null
        failedUntilMs = 0L
    }

    override fun lookup(hostname: String): List<InetAddress> {
        val chosen = provider()
        if (chosen == DohProvider.OFF || !isPublicName(hostname)) return systemDns.lookup(hostname)
        val nowMs = System.nanoTime() / 1_000_000L
        val key = "${chosen.name}:${hostname.lowercase()}"
        synchronized(cacheLock) {
            cache[key]?.takeIf { it.expiresAtMs > nowMs }?.let { return it.addresses }
        }
        if (chosen == failedProvider && nowMs < failedUntilMs) {
            return systemDns.lookup(hostname)
        }
        // Deduplicate concurrent cold DoH lookups for the same host (e.g., 12 parallel cover requests).
        val fresh = java.util.concurrent.CompletableFuture<List<InetAddress>>()
        val existing = inFlight.putIfAbsent(key, fresh)
        if (existing != null) {
            return try {
                existing.get(10, java.util.concurrent.TimeUnit.SECONDS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw java.net.UnknownHostException("DNS lookup interrupted for $hostname")
            } catch (_: Exception) {
                systemDns.lookup(hostname)
            }
        }
        return try {
            val result = runCatching { dnsFor(chosen).lookup(hostname) }
                .onSuccess { list ->
                    if (list.isNotEmpty()) {
                        synchronized(cacheLock) { cache[key] = CachedEntry(list, System.nanoTime() / 1_000_000L + CACHE_TTL_MS) }
                    }
                }
                .onFailure { err ->
                    // Only trip the global 60s DoH cooldown on transport/HTTP errors reaching the resolver,
                    // NOT on a clean NXDOMAIN UnknownHostException for one dead domain.
                    val isTransportFailure = err !is java.net.UnknownHostException ||
                        (err.cause != null && err.cause !is java.net.UnknownHostException)
                    if (isTransportFailure) {
                        failedProvider = chosen
                        failedUntilMs = System.nanoTime() / 1_000_000L + FAILURE_COOLDOWN_MS
                    }
                }
                .getOrElse { systemDns.lookup(hostname) }
            fresh.complete(result)
            result
        } catch (t: Throwable) {
            fresh.completeExceptionally(t)
            throw t
        } finally {
            inFlight.remove(key, fresh)
        }
    }

    @Synchronized
    private fun dnsFor(chosen: DohProvider): Dns {
        built?.takeIf { builtFor == chosen }?.let { return it }
        dohFactory?.let { factory ->
            val custom = factory(chosen)
            built = custom
            builtFor = chosen
            return custom
        }
        val bootstrap = bootstrapAddresses(chosen)
        val dns = DnsOverHttps.Builder()
            .client(client())
            .url(chosen.url.toHttpUrl())
            .apply { if (bootstrap.isNotEmpty()) bootstrapDnsHosts(bootstrap) }
            .build()
        built = dns
        builtFor = chosen
        return dns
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
        const val FAILURE_COOLDOWN_MS = 60_000L
        const val CACHE_TTL_MS = 60_000L
        const val MAX_CACHE_ENTRIES = 256
    }
}
