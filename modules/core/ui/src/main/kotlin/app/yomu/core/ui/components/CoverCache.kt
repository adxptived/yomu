package app.yomu.core.ui.components

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Size
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Covers seen once stay in Coil's disk cache, so the library and the catalog open from the device instead of the
 * network — the pull to refresh is what asks for the pictures again when a source has new artwork.
 *
 * [warm] fills the cache for titles that are not on screen yet (the rest of a shelf, the next pages of a catalog), and
 * [refresh] drops the pictures a screen has just reloaded and bumps [revision] so the covers in composition fetch them
 * anew.
 */
object CoverCache {
    internal val failures = CoverFailureWindow()

    /** Increases in [refresh]; [CoverImage] reads it, so a remote cover on screen is requested again. */
    var revision by mutableIntStateOf(0)
        private set

    /** Increases in [notifyHeadersChanged]; failed remote covers in composition retry immediately. */
    var headersRevision by mutableIntStateOf(0)
        private set

    private val headersNotifyPending = AtomicBoolean(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Notifies composed [CoverImage]s that source request headers changed; safe from any thread and coalesces bursts. */
    fun notifyHeadersChanged() {
        val mainLooper = runCatching { Looper.getMainLooper() }.getOrNull()
        if (mainLooper == null || Looper.myLooper() == mainLooper) {
            headersNotifyPending.set(false)
            failures.clear()
            headersRevision++
        } else if (headersNotifyPending.compareAndSet(false, true)) {
            val posted = runCatching {
                Handler(mainLooper).post {
                    headersNotifyPending.set(false)
                    failures.clear()
                    headersRevision++
                }
            }.getOrDefault(false)
            if (!posted) headersNotifyPending.set(false)
        }
    }

    // A whole shelf at once would be a burst of requests: a few are fetched at a time.
    private val permits = Semaphore(4)

    // Covers warmed in this process (or being fetched now): bounded LRU so long sessions never grow unboundedly.
    private val warmed = Collections.synchronizedSet(
        Collections.newSetFromMap(
            object : LinkedHashMap<String, Boolean>(64, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
                    size > MAX_WARMED_TRACKED
            },
        ),
    )

    /** Hook provided by the app layer to gate background cover warming on data-saver / metered networks. */
    @Volatile
    var allowWarming: () -> Boolean = { true }

    /**
     * Loads [models] into the cache for later: the next visit shows them without asking the network. Remote covers
     * only — local files are already on the device. The data saver blocks the downloads by itself (the request then
     * fails and is retried next time).
     */
    fun warm(context: Context, models: Iterable<Any?>, size: Size = THUMBNAIL) {
        if (!allowWarming()) return
        val urls = warmCandidates(models)
        if (urls.isEmpty()) return
        val loader = SingletonImageLoader.get(context)
        urls.forEach { url ->
            if (failures.blocked(url) || !warmed.add(url)) return@forEach
            scope.launch {
                permits.withPermit {
                    if (loader.diskCache?.openSnapshot(url)?.use { true } == true) return@withPermit
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .size(size)
                        // The cache on disk is the point; keeping a second copy in memory would only push out
                        // the covers actually on screen.
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .build()
                    val result = try {
                        loader.execute(request)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        null
                    }
                    // Offline, blocked or a broken link: try the cover again on a later pass.
                    if (result !is SuccessResult) warmed.remove(url)
                }
            }
        }
    }

    /**
     * Refreshes the pictures of [urls] after their titles were reloaded: downloads the replacement with
     * [CachePolicy.WRITE_ONLY] first and only invalidates memory/UI state after the fetch succeeds, so offline
     * refreshes never wipe existing cached covers. Local covers are files and are left alone.
     */
    fun refresh(context: Context, urls: Iterable<String?>) {
        val list = urls.mapNotNull(::remoteCoverUrl).distinct()
        if (list.isEmpty()) return
        val loader = SingletonImageLoader.get(context)
        scope.launch {
            val succeeded = mutableSetOf<String>()
            for (url in list) {
                permits.withPermit {
                    val req = ImageRequest.Builder(context)
                        .data(url)
                        .size(THUMBNAIL)
                        .diskCachePolicy(CachePolicy.WRITE_ONLY)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .build()
                    val result = try {
                        loader.execute(req)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    }
                    if (result is SuccessResult) {
                        succeeded += url
                    }
                }
            }
            if (succeeded.isEmpty()) return@launch
            warmed.removeAll(succeeded)
            // State for the covers on screen: written on the main thread, like every other view state.
            withContext(Dispatchers.Main) {
                succeeded.forEach(failures::remove)
                loader.memoryCache?.let { memory ->
                    memory.keys.filter { it.key in succeeded }.forEach { memory.remove(it) }
                }
                revision++
            }
        }
    }

    /** Drops cached failure backoffs (e.g., when switching from blocked mobile data back to Wi-Fi). */
    fun clearFailures() {
        failures.clear()
        scope.launch(Dispatchers.Main) { revision++ }
    }

    /** Stop reading a paged list once the warm-up budget is full, including on subsequent page loads. */
    internal fun warmCandidates(models: Iterable<Any?>): List<String> =
        models.asSequence().mapNotNull(::remoteCoverUrl).distinct().take(MAX_WARMED).toList()

    /** The address of a remote cover in [model], or null for a local file, a drawable or no cover at all. */
    internal fun remoteCoverUrl(model: Any?): String? = when (model) {
        is String -> model.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        is coil3.Uri -> model.toString().takeIf { model.scheme == "http" || model.scheme == "https" }
        else -> null
    }

    /** Big enough for a grid tile on a high-density screen; the disk keeps the original file either way. */
    private val THUMBNAIL = Size(300, 450)

    private const val MAX_WARMED = 80
    private const val MAX_WARMED_TRACKED = 512
}

/**
 * Bounded thread-safe cache of measured cover aspect ratios (`width / height`), used to preserve aspect across
 * recomposition and detect sources whose covers are predominantly landscape.
 */
object CoverAspectCache {
    private const val MAX_URLS = 512
    private const val MAX_SOURCES = 128
    private const val MAX_SOURCE_SAMPLES = 32
    private const val MIN_WIDE_SAMPLES = 3
    private const val WIDE_RATIO_THRESHOLD = 1.15f

    private class SourceAspectStats {
        private val samples = object : LinkedHashMap<String, Float>(16, 0.75f, false) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float>?): Boolean =
                size > MAX_SOURCE_SAMPLES
        }

        fun record(key: String, ratio: Float) {
            samples[key] = ratio
        }

        fun isPredominantlyWide(): Boolean {
            if (samples.size < MIN_WIDE_SAMPLES) return false
            val wideCount = samples.values.count { it > WIDE_RATIO_THRESHOLD }
            return wideCount * 5 >= samples.size * 3
        }
    }

    private val lock = Any()

    private val urlRatios = object : LinkedHashMap<String, Float>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float>?): Boolean =
            size > MAX_URLS
    }

    private val sourceStats = object : LinkedHashMap<Long, SourceAspectStats>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, SourceAspectStats>?): Boolean =
            size > MAX_SOURCES
    }

    fun record(url: String?, ratio: Float, sourceId: Long? = null) {
        if (!ratio.isFinite() || ratio <= 0f) return
        val key = url?.takeIf { it.isNotBlank() } ?: return
        synchronized(lock) {
            urlRatios[key] = ratio
            if (sourceId != null) {
                sourceStats.getOrPut(sourceId) { SourceAspectStats() }.record(key, ratio)
            }
        }
    }

    fun ratioOf(url: String?): Float? {
        val key = url?.takeIf { it.isNotBlank() } ?: return null
        return synchronized(lock) { urlRatios[key] }
    }

    fun isPredominantlyWide(sourceId: Long?): Boolean {
        if (sourceId == null) return false
        return synchronized(lock) { sourceStats[sourceId]?.isPredominantlyWide() == true }
    }

    fun clear() {
        synchronized(lock) {
            urlRatios.clear()
            sourceStats.clear()
        }
    }
}

// Lazy grids dispose offscreen items. Keep a short, bounded retry window across those disposals.
internal class CoverFailureWindow(private val clock: () -> Long = { android.os.SystemClock.elapsedRealtime() }) {
    private val failedAt = object : LinkedHashMap<String, Long>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 512
    }

    @Synchronized fun record(url: String) { failedAt[url] = clock() }
    @Synchronized fun remove(url: String) { failedAt.remove(url) }
    @Synchronized fun clear() { failedAt.clear() }

    @Synchronized
    fun blocked(url: String): Boolean {
        val start = failedAt[url] ?: return false
        if (clock() - start < 60_000L) return true
        failedAt.remove(url)
        return false
    }
}
