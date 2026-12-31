package app.yomu.source

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resumeWithException

/** Network shared by the host app with all sources, including external extensions. */
object SourceNetwork {
    @Volatile
    var client: OkHttpClient = OkHttpClient()

    /** Host app version, used by sources that must identify themselves (API clients). */
    @Volatile
    var appVersion: String = "1.1"

    const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Mobile Safari/537.36"

    @Volatile
    var userAgent: String = DEFAULT_USER_AGENT

    val json = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false; coerceInputValues = true }
}

suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = cont.resume(response) { _, value, _ -> value.close() }
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }
    })
    cont.invokeOnCancellation { runCatching { cancel() } }
}

/**
 * Executes [this] call and consumes its response body inside the same cancellable coroutine boundary:
 * if the caller's coroutine or `withTimeout` is cancelled while the body is still streaming, [Call.cancel]
 * aborts the socket immediately instead of blocking until the server closes the connection.
 */
suspend fun <T> Call.awaitUse(block: (Response) -> T): T = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { runCatching { cancel() } }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) {
            try {
                val result = response.use(block)
                if (cont.isActive) cont.resume(result) { _, _, _ -> }
            } catch (e: Throwable) {
                if (cont.isActive) cont.resumeWithException(e)
            }
        }

        override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
        }
    })
}

/** Base class for HTTP based sources. */
abstract class HttpSource : CatalogSource {
    abstract val baseUrl: String
    override val homeUrl: String? get() = baseUrl
    open val versionId: Int = 1
    override val id: Long by lazy { SourceIds.generate(name, lang, versionId) }

    open val client: OkHttpClient get() = SourceNetwork.client
    protected val json: Json get() = SourceNetwork.json

    open fun headersBuilder(): Headers.Builder = Headers.Builder().add("User-Agent", SourceNetwork.userAgent)
    val headers: Headers by lazy { headersBuilder().build() }

    private fun checkSuccess(url: String, response: Response) {
        if (!response.isSuccessful) {
            val code = response.code
            val server = response.header("Server").orEmpty()
            val retryAfter = app.yomu.source.RetryAfter.parse(response.header("Retry-After"), System.currentTimeMillis())
            if ((code == 403 || code == 503) && server.contains("cloudflare", ignoreCase = true)) throw WebViewRequiredException(url)
            throw HttpStatusException(code, url, retryAfter)
        }
    }

    protected suspend fun get(url: String, headers: Headers = this.headers): Response {
        val response = client.newCall(Request.Builder().url(url).headers(headers).build()).await()
        if (!response.isSuccessful) {
            val code = response.code
            val server = response.header("Server").orEmpty()
            val retryAfter = app.yomu.source.RetryAfter.parse(response.header("Retry-After"), System.currentTimeMillis())
            response.close()
            if ((code == 403 || code == 503) && server.contains("cloudflare", ignoreCase = true)) throw WebViewRequiredException(url)
            throw HttpStatusException(code, url, retryAfter)
        }
        return response
    }

    protected suspend fun getText(url: String, headers: Headers = this.headers): String =
        client.newCall(Request.Builder().url(url).headers(headers).build()).awaitUse { r ->
            checkSuccess(url, r)
            r.body.boundedText()
        }

    /**
     * Like [getText] for JSON APIs: an HTML answer (anti-bot or maintenance page) becomes a clear
     * [WebViewRequiredException] instead of a cryptic JSON parsing error.
     */
    protected suspend fun getJsonText(url: String, headers: Headers = this.headers): String =
        client.newCall(Request.Builder().url(url).headers(headers).build()).awaitUse { r ->
            checkSuccess(url, r)
            val type = r.header("Content-Type").orEmpty()
            val body = r.body.boundedText()
            if (type.contains("html", ignoreCase = true) || body.trimStart().startsWith("<")) {
                throw WebViewRequiredException(r.request.url.toString())
            }
            body
        }

    override fun toString(): String = "$name ($lang)"
}
