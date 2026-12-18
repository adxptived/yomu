package app.yomu.data.source.lnreader

import app.yomu.data.importing.readBounded
import app.yomu.source.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Network capability exposed to plugins: inherits proxy/DNS/User-Agent from [baseClient]
 * while keeping cookies strictly isolated, enforcing HTTPS-only + safe redirects, and
 * bounding response size, concurrency, and request spacing.
 */
class LnHttpBridge(
    private val baseClient: () -> OkHttpClient,
    private val delayMsProvider: () -> Long = { DEFAULT_DELAY_MS },
    private val concurrencyProvider: () -> Int = { DEFAULT_CONCURRENCY },
    private val cookieJar: CookieJar = IsolatedInMemoryCookieJar(),
    private val maxResponseBytes: Long = MAX_RESPONSE_BYTES,
) {
    constructor(client: OkHttpClient, delayMs: Long = DEFAULT_DELAY_MS) : this(
        baseClient = { client },
        delayMsProvider = { delayMs },
    )

    private val pluginClient: OkHttpClient by lazy {
        baseClient().newBuilder()
            .cookieJar(cookieJar)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val rateMutex = Mutex()
    private val concurrencyMutex = Mutex()
    private val inFlight = MutableStateFlow(0)
    private var nextSlotAt = 0L

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchText(url: String, optionsJson: String? = null): String {
        val result = executeValidated(url, optionsJson)
        if (!result.ok) throw IOException("LN request failed: ${result.status}")
        return result.body
    }

    suspend fun fetchApi(url: String, optionsJson: String? = null): String {
        val result = executeValidated(url, optionsJson)
        return buildJsonObject {
            put("ok", result.ok)
            put("status", result.status)
            put("url", result.finalUrl)
            put("body", result.body)
        }.toString()
    }

    internal suspend fun fetchBytes(url: String, maxBytes: Long = maxResponseBytes): ByteArray =
        withPermitAndDelay {
            var currentUrl = validateUrl(url)
            var redirects = 0
            while (true) {
                val request = Request.Builder().url(currentUrl).get().build()
                var nextRedirect: HttpUrl? = null
                var downloaded: ByteArray? = null
                pluginClient.newCall(request).await().use { response ->
                    val location = response.header("Location")
                    if (response.code in REDIRECT_CODES && !location.isNullOrBlank()) {
                        if (++redirects > MAX_REDIRECTS) throw IOException("Too many redirects")
                        val resolved = currentUrl.resolve(location) ?: throw IOException("Invalid redirect URL")
                        nextRedirect = validateUrl(resolved.toString())
                    } else {
                        if (!response.isSuccessful) throw IOException("LN request failed: ${response.code}")
                        downloaded = readResponseBytes(response, maxBytes)
                    }
                }
                if (downloaded != null) return@withPermitAndDelay downloaded
                currentUrl = nextRedirect ?: throw IOException("Missing redirect target")
            }
            @Suppress("UNREACHABLE_CODE")
            ByteArray(0)
        }

    private data class HttpResult(
        val ok: Boolean,
        val status: Int,
        val finalUrl: String,
        val body: String,
    )

    private suspend fun executeValidated(url: String, optionsJson: String?): HttpResult =
        withPermitAndDelay {
            val options = parseOptions(optionsJson)
            var currentUrl = validateUrl(url)
            var method = options.method
            var headers = options.headers
            var body = options.body
            var redirects = 0
            while (true) {
                val request = buildRequest(currentUrl, method, headers, body)
                var nextRedirect: HttpUrl? = null
                var finished: HttpResult? = null
                pluginClient.newCall(request).await().use { response ->
                    val location = response.header("Location")
                    if (response.code in REDIRECT_CODES && !location.isNullOrBlank()) {
                        if (++redirects > MAX_REDIRECTS) throw IOException("Too many redirects")
                        val resolved = currentUrl.resolve(location) ?: throw IOException("Invalid redirect URL")
                        val validated = validateUrl(resolved.toString())
                        if (validated.scheme != currentUrl.scheme || validated.host != currentUrl.host || validated.port != currentUrl.port) {
                            headers = headers.filterKeys { k ->
                                !k.equals("Authorization", true) && !k.equals("Cookie", true) && !k.equals("Proxy-Authorization", true)
                            }
                        }
                        nextRedirect = validated
                        if (response.code == 303 || ((response.code == 301 || response.code == 302) && method !in SAFE_REDIRECT_METHODS)) {
                            method = "GET"
                            body = null
                        }
                    } else {
                        val responseBytes = if (method == "HEAD") ByteArray(0) else readResponseBytes(response, maxBytes = maxResponseBytes)
                        val charset = runCatching { response.body.contentType()?.charset(Charsets.UTF_8) }.getOrNull() ?: Charsets.UTF_8
                        finished = HttpResult(
                            ok = response.isSuccessful,
                            status = response.code,
                            finalUrl = response.request.url.toString(),
                            body = String(responseBytes, charset),
                        )
                    }
                }
                if (finished != null) return@withPermitAndDelay finished
                currentUrl = nextRedirect ?: throw IOException("Missing redirect target")
            }
            @Suppress("UNREACHABLE_CODE")
            HttpResult(false, 0, "", "")
        }

    private suspend fun <T> withPermitAndDelay(block: suspend () -> T): T {
        concurrencyMutex.withLock {
            val limit = concurrencyProvider().coerceIn(MIN_CONCURRENCY, MAX_CONCURRENCY)
            if (inFlight.value >= limit) {
                inFlight.first { it < concurrencyProvider().coerceIn(MIN_CONCURRENCY, MAX_CONCURRENCY) }
            }
            inFlight.value = inFlight.value + 1
        }
        return try {
            val wait = rateMutex.withLock {
                val spacing = delayMsProvider().coerceIn(0L, MAX_DELAY_MS)
                val now = System.currentTimeMillis()
                val slot = maxOf(now, nextSlotAt)
                nextSlotAt = slot + spacing
                slot - now
            }
            if (wait > 0) delay(wait)
            block()
        } finally {
            inFlight.update { (it - 1).coerceAtLeast(0) }
        }
    }

    private data class RequestOptions(
        val method: String = "GET",
        val headers: Map<String, String> = emptyMap(),
        val body: String? = null,
    )

    private fun parseOptions(optionsJson: String?): RequestOptions {
        val raw = optionsJson?.trim()?.takeIf { it.isNotEmpty() && it != "null" && it != "{}" } ?: return RequestOptions()
        val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return RequestOptions()
        val method = obj["method"]?.jsonPrimitive?.contentOrNull?.uppercase()?.takeIf { it in ALLOWED_METHODS } ?: "GET"
        val body = obj["body"]?.jsonPrimitive?.contentOrNull
        val headersObj = obj["headers"] as? JsonObject
        val headers = LinkedHashMap<String, String>()
        headersObj?.forEach { (k, v) ->
            val value = (v as? JsonPrimitive)?.contentOrNull ?: return@forEach
            if (k.isNotBlank() && !k.equals("Host", true) && !k.equals("Content-Length", true) && !k.equals("Accept-Encoding", true)) {
                headers[k] = value
            }
        }
        return RequestOptions(method = method, headers = headers, body = body)
    }

    private fun buildRequest(url: HttpUrl, method: String, headers: Map<String, String>, body: String?): Request {
        val builder = Request.Builder().url(url)
        headers.forEach { (k, v) -> builder.header(k, v) }
        val mediaType = headers.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value?.toMediaTypeOrNull()
        val requestBody = when {
            method in BODY_METHODS -> (body ?: "").toRequestBody(mediaType)
            else -> null
        }
        return builder.method(method, requestBody).build()
    }

    private fun readResponseBytes(response: Response, maxBytes: Long): ByteArray {
        val responseBody = response.body
        val length = responseBody.contentLength()
        if (length > maxBytes) throw IOException("LN response exceeds $maxBytes bytes")
        return responseBody.byteStream().use { it.readBounded(maxBytes) }
    }

    private class IsolatedInMemoryCookieJar : CookieJar {
        private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val host = url.host
            val list = store.getOrPut(host) { mutableListOf() }
            synchronized(list) {
                val now = System.currentTimeMillis()
                cookies.forEach { incoming ->
                    list.removeAll { it.name == incoming.name && it.domain == incoming.domain && it.path == incoming.path }
                    if (incoming.expiresAt > now) list += incoming
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            val out = ArrayList<Cookie>()
            store.values.forEach { list ->
                synchronized(list) {
                    list.removeAll { it.expiresAt <= now }
                    list.filterTo(out) { it.matches(url) }
                }
            }
            return out
        }
    }

    companion object {
        const val DEFAULT_DELAY_MS = 250L
        const val DEFAULT_CONCURRENCY = 2
        const val MAX_RESPONSE_BYTES = 4L * 1024 * 1024
        private const val MIN_CONCURRENCY = 1
        private const val MAX_CONCURRENCY = 8
        private const val MAX_DELAY_MS = 5_000L
        private const val MAX_REDIRECTS = 5
        private val ALLOWED_METHODS = setOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD")
        private val BODY_METHODS = setOf("POST", "PUT", "PATCH", "DELETE")
        private val SAFE_REDIRECT_METHODS = setOf("GET", "HEAD")
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

        fun isSafeUrl(url: String): Boolean = runCatching { validateUrl(url) }.isSuccess

        fun validateUrl(url: String): HttpUrl {
            val parsed = url.trim().toHttpUrlOrNull() ?: throw IllegalArgumentException("Invalid LN URL: $url")
            val host = parsed.host.lowercase()
            val isLocal = host == "localhost" || host == "::1" || host.endsWith(".local") || host.startsWith("127.")
            val allowed = parsed.scheme == "https" || (parsed.scheme == "http" && isLocal)
            require(allowed) { "Disallowed LN URL scheme or host: ${parsed.scheme}://$host" }
            return parsed
        }
    }
}
