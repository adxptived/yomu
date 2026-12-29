package app.yomu.core.common

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Owner-registered hooks for clearing derived caches without pulling files out from under
 * live DiskLruCache / SimpleCache instances.
 */
object CacheHooks {
    /** Clears inactive entries of the audio stream SimpleCache (preserving active and preloaded keys). */
    @Volatile
    var clearAudioStreamCache: (() -> Long)? = null

    /** Evicts HTTP disk caches for owners that are already initialized (never forces lazy init). */
    private val httpEvictors = CopyOnWriteArrayList<() -> Unit>()

    fun registerHttpEvictor(evictor: () -> Unit) {
        httpEvictors.addIfAbsent(evictor)
    }

    fun evictHttpCaches() {
        for (evictor in httpEvictors) {
            runCatching { evictor() }
        }
    }
}
