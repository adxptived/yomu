package eu.kanade.tachiyomi.network.interceptor

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import androidx.core.content.ContextCompat
import app.yomu.compat.tachiyomi.R
import app.yomu.compat.tachiyomi.internal.isOutdated
import app.yomu.compat.tachiyomi.internal.toWebViewHeaders
import eu.kanade.tachiyomi.network.AndroidCookieJar
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Solves non-interactive Cloudflare challenges in an invisible WebView and retries the request with the
 * resulting `cf_clearance` cookie. Interactive challenges (captcha) must be solved by the user in WebView.
 */
class CloudflareInterceptor(
    private val context: Context,
    private val cookieManager: AndroidCookieJar,
    defaultUserAgentProvider: () -> String,
) : WebViewInterceptor(context, defaultUserAgentProvider) {

    private val executor = ContextCompat.getMainExecutor(context)

    // Only the challenge-solve phase is serialized per host; normal requests proceed concurrently without holding locks.
    private class HostState(val lock: ReentrantLock = ReentrantLock(), val waiters: AtomicInteger = AtomicInteger(0))
    private val hostLocks = ConcurrentHashMap<String, HostState>()
    private val failedUntil = ConcurrentHashMap<String, Long>()

    private val listenerScript = """
        addEventListener("message", ({data}) => {
            if (data?.source === "cloudflare-challenge") {
                window.yomuCf?.postMessage(data.event);
            }
        })
    """.trimIndent()

    override fun shouldIntercept(response: Response): Boolean {
        // The cf-mitigated header is the official way to detect a Cloudflare challenge:
        // https://developers.cloudflare.com/cloudflare-challenges/challenge-types/challenge-pages/detect-response/
        return response.header("cf-mitigated") == "challenge" && response.header("Server") in SERVER_CHECK
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        if (!shouldIntercept(response)) return response

        val host = request.url.host
        val clearance = clearance(request.url)
        val cooldown = failedUntil[host] ?: 0L
        if (cooldown > System.currentTimeMillis()) {
            return response
        }

        val call = chain.call()
        val state = hostLocks.compute(host) { _, existing ->
            (existing ?: HostState()).also { it.waiters.incrementAndGet() }
        }!!
        try {
            state.lock.withLock {
                // Another request may have solved the challenge while this one waited
                if (isCleared(request.url, clearance)) {
                    response.close()
                } else {
                    val afterCooldown = failedUntil[host] ?: 0L
                    if (afterCooldown > System.currentTimeMillis()) return response
                    if (!prepareWebView()) return response
                    try {
                        solve(call, request, response, clearance)
                        failedUntil.remove(host)
                    } catch (e: IOException) {
                        if (!call.isCanceled()) {
                            val now = System.currentTimeMillis()
                            if (failedUntil.size >= 256) failedUntil.entries.removeIf { it.value <= now }
                            failedUntil[host] = now + FAILURE_COOLDOWN_MS
                        }
                        throw e
                    }
                }
            }
            return chain.proceed(request)
        } finally {
            hostLocks.computeIfPresent(host) { _, current ->
                if (current === state && current.waiters.decrementAndGet() == 0) null else current
            }
        }
    }

    override fun intercept(chain: Interceptor.Chain, request: Request, response: Response): Response {
        solve(chain.call(), request, response, clearance(request.url))
        return chain.proceed(request)
    }

    private fun clearance(url: HttpUrl): String? {
        return cookieManager.get(url).firstOrNull { it.name == "cf_clearance" }?.value
    }

    private fun isCleared(url: HttpUrl, previousClearance: String?): Boolean {
        val clearance = clearance(url)
        return !clearance.isNullOrBlank() && clearance != previousClearance
    }

    private fun solve(call: Call, request: Request, response: Response, clearance: String?) {
        try {
            response.close()
            if (call.isCanceled()) throw IOException("Canceled")
            cookieManager.remove(request.url, COOKIE_NAMES, 0)
            resolveWithWebView(call, request, clearance)
        }
        // OkHttp's enqueue only handles IOExceptions: wrap so the app doesn't crash
        catch (e: CloudflareBypassException) {
            throw IOException(context.getString(R.string.compat_cloudflare_failed), e)
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException(e)
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private fun resolveWithWebView(call: Call, originalRequest: Request, originalClearance: String?) {
        // OkHttp doesn't support asynchronous interceptors: block this thread until the WebView is done.
        val latch = CountDownLatch(1)

        var webview: WebView? = null
        val challengeFound = AtomicBoolean(false)
        val cloudflareBypassed = AtomicBoolean(false)
        val challengeFailed = AtomicBoolean(false)
        val isWebViewOutdated = AtomicBoolean(false)
        val isRenderProcessGone = AtomicBoolean(false)
        val createError = AtomicReference<Throwable?>(null)

        val origRequestUrl = originalRequest.url.toString()
        // A WebView can only load a page with GET; the clearance covers the whole site, so earn it on the root page.
        val challengeUrl = if (originalRequest.method == "GET") {
            origRequestUrl
        } else {
            originalRequest.url.newBuilder().encodedPath("/").query(null).fragment(null).build().toString()
        }
        val headers = originalRequest.headers.toWebViewHeaders()

        executor.execute {
            try {
                val view = createWebView(originalRequest)
                // Only scripts and Cloudflare challenge resources are needed to earn cf_clearance; blocking images
                // prevents downloading megabytes of target-page media on mobile data.
                view.settings.loadsImagesAutomatically = false
                view.settings.blockNetworkImage = true
                webview = view

                fun onChallengeEvent(event: String) {
                    when (event) {
                        // The challenge cannot be solved non-interactively, abort.
                        "interactiveBegin" -> latch.countDown()
                        "fail" -> {
                            challengeFailed.set(true)
                            latch.countDown()
                        }
                    }
                }

                view.addJavascriptInterface(
                    object {
                        @Suppress("unused")
                        @JavascriptInterface
                        fun postMessage(event: String) = onChallengeEvent(event)
                    },
                    "yomuCf",
                )

                val targetHost = originalRequest.url.host
                view.webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        if (!challengeFailed.get() && isCleared(originalRequest.url, originalClearance)) {
                            cloudflareBypassed.set(true)
                            view.stopLoading()
                            latch.countDown()
                        }
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? {
                        val req = request ?: return null
                        if (req.isForMainFrame) return null
                        val uri = req.url ?: return null
                        val host = uri.host.orEmpty().lowercase()
                        val path = uri.path.orEmpty().lowercase()
                        // Always allow Cloudflare challenge endpoints and scripts.
                        if (path.startsWith("/cdn-cgi/") ||
                            host == "challenges.cloudflare.com" ||
                            host.endsWith(".cloudflare.com") ||
                            host.endsWith(".cloudflareinsights.com")
                        ) {
                            return null
                        }
                        // Block target-page images, styles, fonts, media, and third-party trackers/ads.
                        val isTargetHost = host == targetHost.lowercase() || host.endsWith(".${targetHost.lowercase()}")
                        if (!isTargetHost || BLOCKED_EXTENSIONS.any { path.endsWith(it) }) {
                            return WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                        }
                        return null
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        if (!challengeFailed.get() && isCleared(originalRequest.url, originalClearance)) {
                            cloudflareBypassed.set(true)
                            view.stopLoading()
                            latch.countDown()
                        }
                        if (url == challengeUrl || url.startsWith(challengeUrl.substringBefore('?'))) {
                            if (!challengeFound.get()) {
                                // The first request didn't return the challenge, abort.
                                latch.countDown()
                            } else {
                                view.evaluateJavascript(listenerScript, null)
                            }
                        }
                    }

                    override fun onReceivedHttpError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        errorResponse: WebResourceResponse?,
                    ) {
                        if (request?.isForMainFrame == true) {
                            val mitigated = errorResponse?.responseHeaders?.entries
                                ?.firstOrNull { it.key.equals("cf-mitigated", ignoreCase = true) }?.value
                            if (mitigated == "challenge") {
                                challengeFound.set(true)
                            } else {
                                latch.countDown()
                            }
                        }
                    }

                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        // Not handling it kills the app, failing the bypass is enough
                        Timber.e("WebView renderer gone during Cloudflare bypass: crashed=%s, url=%s", detail.didCrash(), origRequestUrl)
                        isRenderProcessGone.set(true)
                        latch.countDown()
                        return true
                    }
                }

                view.loadUrl(challengeUrl, headers)
            } catch (t: Throwable) {
                Timber.e(t, "Failed to create WebView for Cloudflare bypass")
                createError.set(t)
                latch.countDown()
            }
        }

        val deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
        while (true) {
            if (call.isCanceled()) break
            val remainingNanos = deadlineNanos - System.nanoTime()
            if (remainingNanos <= 0L) break
            if (latch.await(minOf(remainingNanos, TimeUnit.MILLISECONDS.toNanos(250)), TimeUnit.NANOSECONDS)) break
        }

        val cleanupLatch = CountDownLatch(1)
        executor.execute {
            try {
                if (!cloudflareBypassed.get() && !isRenderProcessGone.get()) {
                    isWebViewOutdated.set(webview?.isOutdated() == true)
                }
                webview?.run {
                    if (!isRenderProcessGone.get()) {
                        removeJavascriptInterface("yomuCf")
                        stopLoading()
                    }
                    destroy()
                }
            } catch (t: Throwable) {
                Timber.w(t, "Failed to clean up Cloudflare WebView")
            } finally {
                cleanupLatch.countDown()
            }
        }
        runCatching { cleanupLatch.await(2, java.util.concurrent.TimeUnit.SECONDS) }

        if (!cloudflareBypassed.get()) {
            // A clearance from a failed challenge would only be rejected again
            cookieManager.remove(originalRequest.url, COOKIE_NAMES, 0)
            if (call.isCanceled()) throw IOException("Canceled")
            if (isWebViewOutdated.get()) toast(R.string.compat_webview_outdated)
            createError.get()?.let { Timber.w(it, "Cloudflare WebView creation failed") }
            throw CloudflareBypassException()
        }
    }
}

private val SERVER_CHECK = arrayOf("cloudflare-nginx", "cloudflare")
private val COOKIE_NAMES = listOf("cf_clearance")
private val BLOCKED_EXTENSIONS = arrayOf(
    ".png", ".jpg", ".jpeg", ".gif", ".webp", ".avif", ".svg", ".ico", ".bmp",
    ".css", ".woff", ".woff2", ".ttf", ".otf", ".eot",
    ".mp4", ".webm", ".m4v", ".mp3", ".ogg", ".wav", ".m3u8", ".ts",
)
private const val FAILURE_COOLDOWN_MS = 45_000L

private class CloudflareBypassException : Exception()
