package app.yomu.data.source.lnreader

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request

/** Network capability exposed to plugins; it has no filesystem, cookie-store or secret access. */
class LnHttpBridge(
    private val client: OkHttpClient,
    private val delayMs: Long = 250,
) {
    private val mutex = Mutex()
    private var lastRequestAt = 0L

    suspend fun fetchText(url: String): String = request(url).use { response ->
        if (!response.isSuccessful) error("LN request failed: ${response.code}")
        response.body.string()
    }

    suspend fun fetchApi(url: String): String = fetchText(url)

    private suspend fun request(url: String) = mutex.withLock {
        require(url.startsWith("https://") || url.startsWith("http://")) { "Unsupported URL scheme" }
        val wait = delayMs - (System.currentTimeMillis() - lastRequestAt)
        if (wait > 0) delay(wait)
        lastRequestAt = System.currentTimeMillis()
        client.newCall(Request.Builder().url(url).get().build()).execute()
    }
}
