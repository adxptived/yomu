package app.yomu.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.webkit.CookieManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Cache
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

const val DEFAULT_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Mobile Safari/537.36"

/** Shares cookies between OkHttp and WebView so that a solved Cloudflare challenge is reused by HTTP requests. */
class WebViewCookieJar(private val ledger: CookieLedger = CookieLedger()) : CookieJar {
    @Volatile private var cachedManager: CookieManager? = null
    private val flushScheduled = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun manager(): CookieManager? = cachedManager ?: runCatching {
        CookieManager.getInstance().also { cachedManager = it }
    }.getOrNull()

    private fun scheduleFlush() {
        if (!flushScheduled.compareAndSet(false, true)) return
        flushExecutor.schedule({
            flushScheduled.set(false)
            runCatching { manager()?.flush() }
        }, 3_000L, TimeUnit.MILLISECONDS)
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val mgr = manager()
        cookies.forEach { cookie ->
            // The ledger keeps host, path and name only: enough to expire the exact cookie later, never its value.
            ledger.record(cookie.domain, cookie.path, cookie.name)
            runCatching { mgr?.setCookie(url.toString(), cookie.toString()) }
        }
        if (mgr != null) scheduleFlush()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val raw = runCatching { manager()?.getCookie(url.toString()) }.getOrNull() ?: return emptyList()
        return raw.split(";").mapNotNull { Cookie.parse(url, it.trim()) }
    }

    /** Remembers a page a WebView opened, so cookies it set on a nested path can be expired with the site. */
    fun visited(url: String) {
        ledger.recordUrl(url)
    }

    /** Records an extension cookie into the ledger so per-site clearing removes it too. */
    fun recordExternal(domain: String, path: String, name: String) {
        ledger.record(domain, path, name)
    }

    /** Removes every cookie of [host], on every known path; other sites keep their sign-ins. */
    fun clearHost(host: String): SiteClearResult = SiteDataClearer(WebViewCookieStore(manager()), ledger).clear(host)

    /** Removes every cookie the app holds and forgets the index. */
    fun clearAll() {
        runCatching {
            val mgr = manager()
            mgr?.removeAllCookies(null)
            mgr?.flush()
        }
        ledger.clear()
    }

    /**
     * Cookies of [url] as (host, name) pairs; the value is dropped immediately, so a preview never keeps a secret.
     * WebView exposes a cookie only as its `Set-Cookie`-like text, so the host comes from the query and the name from
     * the first field.
     */
    fun names(url: String): List<Pair<String, String>> {
        val raw = runCatching { manager()?.getCookie(url) }.getOrNull() ?: return emptyList()
        val host = runCatching { java.net.URI(url).host }.getOrNull().orEmpty().removePrefix("www.")
        return raw.split(";").mapNotNull { part ->
            part.trim().substringBefore('=').takeIf { it.isNotBlank() }?.let { host to it }
        }
    }

    private companion object {
        val flushExecutor: java.util.concurrent.ScheduledExecutorService =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r ->
                Thread(r, "yomu-cookie-flush").apply { isDaemon = true }
            }
    }
}

/**
 * First interceptor of the client: an unexpected exception further down the chain (a bug in an interceptor, a broken
 * cookie store, a malformed answer) fails only that request with an [IOException]. For enqueued calls OkHttp would
 * otherwise rethrow it on its own thread and crash the app.
 */
class UncaughtErrorInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response = try {
        chain.proceed(chain.request())
    } catch (e: IOException) {
        throw e
    } catch (e: Exception) {
        throw IOException(e.message ?: e.javaClass.simpleName, e)
    } catch (e: StackOverflowError) {
        throw IOException("Stack overflow while handling the request", e)
    }
}

/** Shared host-level Retry-After deadlines so sibling requests respect server 429/503 backoffs too. */
object HostBackoff {
    private val untilMs = ConcurrentHashMap<String, Long>()

    fun record(host: String, delayMs: Long) {
        if (delayMs <= 0L) return
        val target = System.nanoTime() / 1_000_000L + delayMs
        untilMs.compute(host.lowercase()) { _, cur -> if (cur == null || target > cur) target else cur }
    }

    fun remainingMs(host: String): Long {
        val key = host.lowercase()
        val deadline = untilMs[key] ?: return 0L
        val left = deadline - System.nanoTime() / 1_000_000L
        if (left <= 0L) {
            untilMs.remove(key, deadline)
            return 0L
        }
        return left
    }
}

/** Retries idempotent requests on IO errors and on 429/5xx with exponential backoff. */
class RetryInterceptor(private val maxRetries: Int = 2, private val baseDelayMs: Long = 600) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method != "GET" && request.method != "HEAD") return chain.proceed(request)
        var attempt = 0
        var lastError: IOException? = null
        while (attempt <= maxRetries) {
            try {
                val response = chain.proceed(request)
                val retryable = response.code == 429 || response.code in 502..504
                if (!retryable || attempt == maxRetries || chain.call().isCanceled()) return response
                val retryAfterMs = parseRetryAfterMs(response.header("Retry-After"))?.coerceAtMost(30_000L)
                if (retryAfterMs != null) HostBackoff.record(request.url.host, retryAfterMs)
                response.close()
                sleepCancellable(chain, retryAfterMs ?: jitteredDelay(baseDelayMs shl attempt))
            } catch (e: java.net.UnknownHostException) {
                throw e
            } catch (e: javax.net.ssl.SSLHandshakeException) {
                throw e
            } catch (e: IOException) {
                lastError = e
                if (attempt == maxRetries || chain.call().isCanceled()) throw e
                sleepCancellable(chain, jitteredDelay(baseDelayMs shl attempt))
            }
            attempt++
        }
        throw lastError ?: IOException("Retry failed")
    }

    private fun jitteredDelay(base: Long): Long =
        base + kotlin.random.Random.nextLong(0L, (base / 4).coerceAtLeast(1L))

    private fun sleepCancellable(chain: Interceptor.Chain, totalMs: Long) {
        var remaining = totalMs
        while (remaining > 0L) {
            if (chain.call().isCanceled()) throw IOException("Canceled")
            val slice = remaining.coerceAtMost(100L)
            try {
                Thread.sleep(slice)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Interrupted", e)
            }
            remaining -= slice
        }
    }
}

/**
 * Simple per-host rate limiter: at most [permits] requests per [periodMs] for hosts matching [hosts] (all when empty;
 * subdomains match too) except [except].
 */
class RateLimitInterceptor(
    private val permits: Int,
    private val periodMs: Long,
    private val hosts: Set<String> = emptySet(),
    private val except: Set<String> = emptySet(),
    private val pathPrefix: String? = null,
) : Interceptor {
    private val history = ConcurrentHashMap<String, ArrayDeque<Long>>()

    private fun Set<String>.matches(host: String) = any { host == it || host.endsWith(".$it") }

    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        val host = url.host
        if ((hosts.isNotEmpty() && !hosts.matches(host)) || except.matches(host)) return chain.proceed(chain.request())
        if (pathPrefix != null && !url.encodedPath.startsWith(pathPrefix)) return chain.proceed(chain.request())
        val bucketKey = if (pathPrefix != null) "$host|$pathPrefix" else host
        val queue = history.getOrPut(bucketKey) { ArrayDeque() }
        while (true) {
            if (chain.call().isCanceled()) throw IOException("Canceled")
            val backoffWait = HostBackoff.remainingMs(host)
            val permitWait: Long = if (backoffWait > 0L) {
                backoffWait
            } else {
                synchronized(queue) {
                    val now = System.nanoTime() / 1_000_000L
                    while (queue.isNotEmpty() && now - queue.first() > periodMs) queue.removeFirst()
                    if (queue.size < permits) {
                        queue.addLast(now)
                        0L
                    } else {
                        periodMs - (now - queue.first())
                    }
                }
            }
            if (permitWait <= 0L) break
            try {
                Thread.sleep(permitWait.coerceIn(25L, 250L))
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Interrupted", e)
            }
        }
        return chain.proceed(chain.request())
    }
}

/**
 * Extra request headers per host, registered by the catalog layer: covers and pages of extension sources often need
 * the source's Referer or User-Agent even when they are loaded by the shared client (for example by the image loader).
 */
object HostHeaders {
    private val byHost = ConcurrentHashMap<String, Map<String, String>>()
    private val byOrigin = ConcurrentHashMap<String, Map<String, String>>()

    @Volatile
    var onUpdated: (() -> Unit)? = null

    fun register(host: String, headers: Map<String, String>) {
        val normalized = host.trim().lowercase()
        if (normalized.isBlank() || headers.isEmpty()) return
        val clean = headers.filterKeys {
            it.isNotBlank() &&
                !it.equals("Host", true) &&
                !it.equals("Content-Length", true) &&
                !it.equals("Accept-Encoding", true) &&
                !it.equals("Authorization", true) &&
                !it.equals("Cookie", true)
        }
        if (clean.isNotEmpty() && byHost.put(normalized, clean) != clean) {
            onUpdated?.invoke()
        }
    }

    /**
     * Registers headers scoped strictly to the exact `(scheme, host, port)` origin of [url].
     * Unlike host-level headers, origin-scoped entries may carry `Authorization` so credentials never leak to
     * another service on the same host with a different port or scheme.
     */
    fun registerOrigin(url: String?, headers: Map<String, String>) {
        val origin = originKey(url) ?: return
        if (headers.isEmpty()) return
        val clean = headers.filterKeys {
            it.isNotBlank() &&
                !it.equals("Host", true) &&
                !it.equals("Content-Length", true) &&
                !it.equals("Accept-Encoding", true) &&
                !it.equals("Cookie", true)
        }
        if (clean.isNotEmpty() && byOrigin.put(origin, clean) != clean) {
            onUpdated?.invoke()
        }
    }

    /** Removes origin-scoped headers (including credentials) when a source is removed. */
    fun unregisterOrigin(url: String?) {
        val origin = originKey(url) ?: return
        if (byOrigin.remove(origin) != null) {
            onUpdated?.invoke()
        }
    }

    /** Registers the host of [url] (a cover or page address). */
    fun registerUrl(url: String?, headers: Map<String, String>) {
        register(hostOf(url), headers)
    }

    fun forUrl(url: okhttp3.HttpUrl): Map<String, String>? {
        val hostMap = byHost[url.host.lowercase()]
        val originMap = byOrigin[originKey(url)]
        return when {
            originMap == null -> hostMap
            hostMap == null -> originMap
            else -> hostMap + originMap
        }
    }

    fun forUrl(url: String?): Map<String, String>? {
        val parsed = url?.trim()?.toHttpUrlOrNull()
        if (parsed != null) return forUrl(parsed)
        val host = hostOf(url)
        return if (host.isEmpty()) null else byHost[host]
    }

    operator fun get(host: String): Map<String, String>? = byHost[host.trim().lowercase()]

    private fun originKey(url: okhttp3.HttpUrl): String =
        "${url.scheme.lowercase()}://${url.host.lowercase()}:${url.port}"

    private fun originKey(url: String?): String? =
        url?.trim()?.toHttpUrlOrNull()?.let(::originKey)

    private fun hostOf(url: String?): String {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return ""
        return raw.toHttpUrlOrNull()?.host?.lowercase()
            ?: raw.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':').trim().lowercase()
    }
}

internal class HostHeadersInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val extra = HostHeaders.forUrl(request.url) ?: return chain.proceed(request)
        val builder = request.newBuilder()
        extra.forEach { (k, v) -> if (request.header(k) == null) builder.header(k, v) }
        return chain.proceed(builder.build())
    }
}

private class UserAgentInterceptor(private val userAgent: () -> String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.header("User-Agent") != null) return chain.proceed(request)
        return chain.proceed(request.newBuilder().header("User-Agent", userAgent()).build())
    }
}

/** Owner of the shared OkHttp client. */
class NetworkClients(context: Context) {
    val cookieJar = WebViewCookieJar(CookieLedger(File(context.filesDir, "cookie-scope.tsv")))

    /**
     * The User-Agent every request without its own gets. Read per request, so a change in the settings applies to the
     * next request without rebuilding the client — search, downloads, images and the probe all share one client.
     */
    @Volatile var userAgent: String = DEFAULT_USER_AGENT

    /** The chosen DNS-over-HTTPS resolver; read per lookup, so a settings change needs no new client. */
    @Volatile var dnsProvider: app.yomu.core.network.DohProvider = app.yomu.core.network.DohProvider.OFF

    val resolvingDns = ResolvingDns({ dnsProvider }, { dnsClient })

    /**
     * Used by [resolvingDns] only: a plain client with a short timeout and small RFC 8484 HTTP cache so DoH
     * lookups reuse cached answers instead of making 2 HTTPS round-trips per connection.
     */
    private val dnsClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cache(Cache(File(context.cacheDir, "doh"), 2L * 1024 * 1024))
            .connectionPool(okhttp3.ConnectionPool(2, 5, TimeUnit.MINUTES))
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    val sharedPool = okhttp3.ConnectionPool(16, 5, TimeUnit.MINUTES)
    val sharedDispatcher = Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = MAX_REQUESTS_PER_HOST }

    val client: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "http"), 64L * 1024 * 1024))
        .connectionPool(sharedPool)
        .cookieJar(cookieJar)
        .dns(resolvingDns)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        // Covers of a grid load in parallel: OkHttp allows only 5 requests per host by default.
        .dispatcher(sharedDispatcher)
        .addInterceptor(UncaughtErrorInterceptor())
        .addInterceptor(UserAgentInterceptor { userAgent })
        .addInterceptor(SaveDataInterceptor())
        .addInterceptor(TrafficMeter.cacheHitInterceptor)
        .addInterceptor(okhttp3.brotli.BrotliInterceptor)
        // Retries are owned by SourceCalls.retrying() / Tracker (single retry layer) so retries never multiply or bypass RateLimit.
        // Observe 429/503 Retry-After headers across all requests so HostBackoff coordinates sibling calls on the same host.
        .addInterceptor(HostBackoffObserverInterceptor())
        // MangaDex /at-home/server has a stricter 40 req/min limit than the 5 req/s general API limit.
        .addInterceptor(RateLimitInterceptor(permits = 38, periodMs = 60_000, hosts = setOf("api.mangadex.org"), pathPrefix = "/at-home/server/"))
        // The MangaDex API allows about 5 requests per second; its image server (covers) is not held to that limit.
        .addInterceptor(RateLimitInterceptor(permits = 5, periodMs = 1000, hosts = setOf("mangadex.org"), except = setOf(MANGADEX_UPLOADS)))
        .addInterceptor(RateLimitInterceptor(permits = 25, periodMs = 1000, hosts = setOf(MANGADEX_UPLOADS)))
        // Client-side rate limiters for tracker APIs with strict upstream quotas.
        .addInterceptor(RateLimitInterceptor(permits = 85, periodMs = 60_000, hosts = setOf("graphql.anilist.co")))
        .addInterceptor(RateLimitInterceptor(permits = 4, periodMs = 1000, hosts = setOf("shikimori.io", "shikimori.one")))
        .addInterceptor(RateLimitInterceptor(permits = 5, periodMs = 1000, hosts = setOf("api.myanimelist.net")))
        .addInterceptor(RateLimitInterceptor(permits = 5, periodMs = 1000, hosts = setOf("kitsu.io", "kitsu.app")))
        .addInterceptor(RateLimitInterceptor(permits = 4, periodMs = 1000, hosts = setOf("api.mangaupdates.com")))
        // HostHeaders runs as a network interceptor so cross-host redirects never leak Host A's Referer to Host B.
        .addNetworkInterceptor(HostHeadersInterceptor())
        .addNetworkInterceptor(TrafficMeter.interceptor)
        .build()
        .also { created ->
            app.yomu.core.common.CacheHooks.registerHttpEvictor { created.cache?.evictAll() }
        }

    /** Client without cache and without callTimeout for large downloads (which manage their own retries). */
    val downloadClient: OkHttpClient = client.newBuilder()
        .addInterceptor(TrafficCategoryInterceptor(TrafficCategory.DOWNLOADS))
        .cache(null)
        .callTimeout(0, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private companion object {
        const val MAX_REQUESTS_PER_HOST = 12
        const val MANGADEX_UPLOADS = "uploads.mangadex.org"
    }
}

/** Parses an HTTP `Retry-After` header (delta-seconds or RFC 1123 HTTP-date) into milliseconds to wait. */
fun parseRetryAfterMs(header: String?): Long? {
    val raw = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    raw.toLongOrNull()?.let { secs -> return (secs * 1000L).coerceAtLeast(0L) }
    return runCatching {
        val instant = java.time.ZonedDateTime.parse(raw, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
        (instant.toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0L)
    }.getOrNull()
}

/** Records 429/503 Retry-After headers into [HostBackoff] so sibling requests share the server's cooldown window. */
internal class HostBackoffObserverInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        if (response.code == 429 || response.code == 503) {
            val waitMs = parseRetryAfterMs(response.header("Retry-After"))
                ?: if (response.code == 429) 5_000L else null
            if (waitMs != null && waitMs > 0L) {
                HostBackoff.record(request.url.host, waitMs)
            }
        }
        return response
    }
}

/** Observes connectivity; [isOnline] and [isUnmetered] are kept up to date. */
class NetworkMonitor(context: Context) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)
    private val activeNetworks = ConcurrentHashMap.newKeySet<Network>()
    private fun NetworkCapabilities?.isUsableOnline(): Boolean =
        this != null &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            !hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)

    private val _online = MutableStateFlow(current().isUsableOnline())
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private val _metered = MutableStateFlow(readMetered())
    val metered: StateFlow<Boolean> = _metered.asStateFlow()

    @Volatile var onNetworkChanged: (() -> Unit)? = null

    init {
        runCatching {
            cm.registerNetworkCallback(
                NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
                        if (caps.isUsableOnline()) activeNetworks.add(network)
                        refreshState()
                        onNetworkChanged?.invoke()
                    }

                    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                        if (networkCapabilities.isUsableOnline()) {
                            activeNetworks.add(network)
                        } else {
                            activeNetworks.remove(network)
                        }
                        refreshState()
                    }

                    override fun onLost(network: Network) {
                        activeNetworks.remove(network)
                        refreshState()
                        onNetworkChanged?.invoke()
                    }
                },
            )
        }.onFailure { Timber.w(it, "Network callback not registered") }
    }

    private fun refreshState() {
        meteredAt = Long.MIN_VALUE / 2
        _online.value = activeNetworks.isNotEmpty() || current().isUsableOnline()
        val m = readMetered()
        meteredValue = m
        meteredAt = android.os.SystemClock.elapsedRealtime()
        _metered.value = m
    }

    private fun readMetered(): Boolean =
        runCatching { current()?.let { !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) } }
            .getOrNull() ?: false

    private fun current(): NetworkCapabilities? = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }

    val isOnline: Boolean get() = current().isUsableOnline() || activeNetworks.isNotEmpty()
    val isUnmetered: Boolean get() = current()?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true

    /** True when Android's system-wide Data Saver restricts background data on the active metered network. */
    val isSystemDataSaverActive: Boolean
        get() = runCatching {
            cm != null && cm.isActiveNetworkMetered &&
                cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        }.getOrDefault(false)

    @Volatile private var meteredAt = Long.MIN_VALUE / 2

    @Volatile private var meteredValue = false

    /**
     * True on mobile data or another metered network (false offline). Re-read from the system at most every
     * [METERED_TTL_MS] and invalidated immediately on network callbacks.
     */
    val isMetered: Boolean
        get() {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - meteredAt >= METERED_TTL_MS) {
                meteredValue = readMetered()
                meteredAt = now
                _metered.value = meteredValue
            }
            return meteredValue
        }

    private companion object {
        const val METERED_TTL_MS = 2_000L
    }
}
