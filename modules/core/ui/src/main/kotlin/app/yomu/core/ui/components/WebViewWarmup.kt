package app.yomu.core.ui.components

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebSettings
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One-shot idle warm-up for Android's Chromium WebView provider.
 *
 * Loading the WebView APK and initializing Chromium's native library normally happens synchronously on the main
 * thread the first time the user opens an EPUB/FB2/novel (~250–450 ms stall). Scheduling this once on the main
 * looper's idle queue after startup moves that one-time cost out of the first reader open without holding any
 * View or Activity reference.
 */
object WebViewWarmup {
    private val scheduled = AtomicBoolean(false)
    private val warmedFlag = AtomicBoolean(false)
    val warmed: Boolean get() = warmedFlag.get()

    fun schedule(context: Context) {
        if (Build.FINGERPRINT == "robolectric") return
        if (!scheduled.compareAndSet(false, true)) return
        val app = context.applicationContext
        Handler(Looper.getMainLooper()).post {
            Looper.myQueue().addIdleHandler {
                warmNow(app)
                false
            }
        }
    }

    /** Executes the lightweight Chromium provider load immediately; safe to call on main thread or tests. */
    fun warmNow(context: Context) {
        if (Build.FINGERPRINT == "robolectric") return
        if (!warmedFlag.compareAndSet(false, true)) return
        val app = context.applicationContext
        val ok = runCatching {
            WebSettings.getDefaultUserAgent(app)
            CookieManager.getInstance()
            WebViewLocaleFix.restoreIfReset(app)
            true
        }.getOrDefault(false)
        if (!ok) warmedFlag.set(false)
    }
}
