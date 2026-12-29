package app.yomu.core.common

import android.os.Build
import android.os.Trace
import java.util.concurrent.atomic.AtomicInteger

private val cookies = AtomicInteger()

inline fun <T> traceSection(name: String, block: () -> T): T {
    if (Build.VERSION.SDK_INT < 29 || !Trace.isEnabled()) return block()
    Trace.beginSection(name)
    return try {
        block()
    } finally {
        Trace.endSection()
    }
}

/** Work can resume on another thread. Use fixed operation names without user data. */
suspend fun <T> traceWork(name: String, block: suspend () -> T): T {
    if (Build.VERSION.SDK_INT < 29 || !Trace.isEnabled()) return block()
    val cookie = cookies.incrementAndGet()
    Trace.beginAsyncSection(name, cookie)
    return try {
        block()
    } finally {
        Trace.endAsyncSection(name, cookie)
    }
}
