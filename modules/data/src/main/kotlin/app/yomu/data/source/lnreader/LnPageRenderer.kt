package app.yomu.data.source.lnreader

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import app.yomu.source.WebViewRequiredException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Headless WebView page renderer supporting LNReader v3 `fetchViaWebview(url, options)`.
 * Serialized by a mutex so only one hidden WebView runs at a time, enforces [LnHttpBridge.validateUrl],
 * polls for `document.readyState === 'complete'` + optional `waitForSelector`, and surfaces Cloudflare
 * challenge pages via [WebViewRequiredException].
 */
class LnPageRenderer(private val context: Context) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun render(url: String, optionsJson: String? = null): String = mutex.withLock {
        val validated = LnHttpBridge.validateUrl(url).toString()
        val opts = parseOptions(optionsJson)
        val timeoutMs = opts.timeoutMs.coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS)

        withContext(Dispatchers.Main) {
            val webView = WebView(context.applicationContext)
            try {
                webView.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    blockNetworkImage = true
                    loadsImagesAutomatically = false
                }
                val loaded = CompletableDeferred<Unit>()
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                        if (!loaded.isCompleted) loaded.complete(Unit)
                    }
                }
                webView.loadUrl(validated)

                withTimeout(timeoutMs) {
                    loaded.await()
                    val deadline = System.currentTimeMillis() + timeoutMs
                    while (System.currentTimeMillis() < deadline) {
                        val ready = evalJs(webView, "document.readyState === 'complete'")
                        val selectorOk = if (opts.waitForSelector.isNullOrBlank()) {
                            true
                        } else {
                            val sel = Json.encodeToString(opts.waitForSelector)
                            evalJs(webView, "Boolean(document.querySelector($sel)?.textContent?.trim())") == "true"
                        }
                        if (ready == "true" && selectorOk) break
                        delay(POLL_INTERVAL_MS)
                    }
                    if (opts.settleMs > 0L) delay(opts.settleMs.coerceAtMost(MAX_SETTLE_MS))
                }

                val title = decodeJsString(evalJs(webView, "document.title || ''"))
                val finalUrl = decodeJsString(evalJs(webView, "location.href || ''")).ifBlank { validated }
                if (isCloudflareTitle(title)) {
                    throw WebViewRequiredException(finalUrl)
                }
                val html = decodeJsString(evalJs(webView, "document.documentElement ? document.documentElement.outerHTML : ''"))
                buildJsonObject {
                    put("ok", true)
                    put("url", finalUrl)
                    put("title", title)
                    put("html", html)
                }.toString()
            } finally {
                runCatching {
                    webView.stopLoading()
                    webView.loadUrl("about:blank")
                    webView.destroy()
                }
            }
        }
    }

    private suspend fun evalJs(webView: WebView, script: String): String {
        val deferred = CompletableDeferred<String>()
        webView.evaluateJavascript(script) { value ->
            deferred.complete(value ?: "null")
        }
        return deferred.await()
    }

    private fun decodeJsString(raw: String): String {
        if (raw == "null" || raw.isBlank()) return ""
        return runCatching { json.decodeFromString<String>(raw) }.getOrDefault(raw)
    }

    private data class RenderOptions(
        val waitForSelector: String? = null,
        val settleMs: Long = 0L,
        val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    )

    private fun parseOptions(raw: String?): RenderOptions {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() && it != "null" && it != "{}" } ?: return RenderOptions()
        val obj = runCatching { json.parseToJsonElement(trimmed) as? JsonObject }.getOrNull() ?: return RenderOptions()
        return RenderOptions(
            waitForSelector = obj["waitForSelector"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            settleMs = obj["settleMs"]?.jsonPrimitive?.longOrNull ?: 0L,
            timeoutMs = obj["timeoutMs"]?.jsonPrimitive?.longOrNull ?: DEFAULT_TIMEOUT_MS,
        )
    }

    companion object {
        private const val MIN_TIMEOUT_MS = 3_000L
        private const val DEFAULT_TIMEOUT_MS = 15_000L
        private const val MAX_TIMEOUT_MS = 45_000L
        private const val MAX_SETTLE_MS = 5_000L
        private const val POLL_INTERVAL_MS = 150L

        internal fun isCloudflareTitle(title: String): Boolean {
            val lower = title.trim().lowercase()
            return lower == "just a moment..." ||
                lower.contains("attention required! | cloudflare") ||
                lower.contains("ddos-guard")
        }
    }
}
