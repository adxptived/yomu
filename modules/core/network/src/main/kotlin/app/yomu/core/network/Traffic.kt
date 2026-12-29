package app.yomu.core.network

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.buffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Coarse traffic buckets shown in Settings -> Network and data. */
enum class TrafficCategory {
    PAGES,
    COVERS,
    CATALOG,
    AUDIO,
    DOWNLOADS,
    SYNC,
    OTHER,
}

/**
 * Bytes the app sent and received since [since] (epoch millis), over mobile data and over Wi-Fi or other unmetered
 * networks, plus current-session totals, per-category breakdown, top hosts, and cache-hit savings.
 */
data class TrafficStats(
    val mobile: Long = 0,
    val wifi: Long = 0,
    val since: Long = 0,
    val sessionMobile: Long = 0,
    val sessionWifi: Long = 0,
    val byCategory: Map<TrafficCategory, Long> = emptyMap(),
    val byHost: Map<String, Long> = emptyMap(),
    val cacheHits: Long = 0,
) {
    val total: Long get() = mobile + wifi
    val sessionTotal: Long get() = sessionMobile + sessionWifi
}

/**
 * Counter of the app's own network traffic (catalog, covers, pages, downloads, extensions), split by mobile data,
 * Wi-Fi, category and host. Fed by [interceptor] (a network interceptor: answers from the HTTP cache are not counted)
 * and kept across restarts. WebView pages are not included, so the numbers are a close estimate rather than the
 * system's figures.
 */
object TrafficMeter {
    private const val PREFS = "traffic"
    private const val PUBLISH_MS = 1_000L
    private const val PERSIST_MS = 10_000L
    private const val PERSIST_BYTES = 1L shl 20
    private const val MAX_TRACKED_HOSTS = 64

    private val mobile = AtomicLong()
    private val wifi = AtomicLong()
    private val sessionMobile = AtomicLong()
    private val sessionWifi = AtomicLong()
    private val cacheHits = AtomicLong()
    private val since = AtomicLong(System.currentTimeMillis())
    private val lastPublish = AtomicLong()
    private val lastPersist = AtomicLong()
    private val unsaved = AtomicLong()

    private val categoryBytes = ConcurrentHashMap<TrafficCategory, AtomicLong>()
    private val hostBytes = ConcurrentHashMap<String, AtomicLong>()

    @Volatile private var prefs: SharedPreferences? = null

    /** Whether the active network is metered (mobile data, a hotspot); set by the app at start. */
    @Volatile
    var isMetered: () -> Boolean = { false }

    private val _stats = MutableStateFlow(TrafficStats(since = since.get()))
    val stats: StateFlow<TrafficStats> = _stats.asStateFlow()

    /** Classifies a request into a [TrafficCategory] using explicit tag first, then URL/content hints. */
    fun classify(request: Request, contentType: MediaType? = null): TrafficCategory {
        request.tag(TrafficCategory::class.java)?.let { return it }
        val host = request.url.host.lowercase()
        val path = request.url.encodedPath.lowercase()
        val mimeType = contentType?.type?.lowercase()
        val mimeSub = contentType?.subtype?.lowercase()

        if (host.contains("googlevideo.com") || host.contains("youtubei.googleapis.com") ||
            host.contains("librivox.org") || path.contains("/api/items/") && path.contains("/play") ||
            mimeType == "audio" || mimeType == "video"
        ) {
            return TrafficCategory.AUDIO
        }
        val isTrackerHost = host.contains("anilist.co") || host.contains("shikimori.") ||
            host.contains("myanimelist.net") || host.contains("kitsu.") || host.contains("mangaupdates.com")
        if (!isTrackerHost && (
                host == "api.github.com" || host.contains("dropboxapi.com") ||
                    host.contains("graph.microsoft.com") || host.contains("webdav") ||
                    request.method in setOf("PROPFIND", "MKCOL", "PUT")
                )
        ) {
            return TrafficCategory.SYNC
        }
        if (path.contains("/covers/") || path.contains("cover") || path.contains("thumb") ||
            host == "uploads.mangadex.org" && path.startsWith("/covers")
        ) {
            return TrafficCategory.COVERS
        }
        if (mimeType == "image" ||
            path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".png") ||
            path.endsWith(".webp") || path.endsWith(".avif") || path.endsWith(".gif")
        ) {
            return TrafficCategory.PAGES
        }
        if (mimeSub == "json" || mimeSub == "html" || mimeSub == "xml" ||
            host.startsWith("api.") || host.contains("anilist.co") || host.contains("shikimori.") ||
            host.contains("myanimelist.net") || host.contains("kitsu.") || host.contains("mangaupdates.com") ||
            path.contains("/graphql") || path.contains("/api/")
        ) {
            return TrafficCategory.CATALOG
        }
        return TrafficCategory.OTHER
    }

    /** Network interceptor that counts request and response sizes (as sent over the wire, before decompression). */
    val interceptor: Interceptor = Interceptor { chain ->
        val request = chain.request()
        val metered = runCatching { isMetered() }.getOrDefault(false)
        val host = normalizeHost(request.url.host)
        val reqCategory = classify(request)
        val bodyLen = runCatching { request.body?.contentLength() ?: 0L }.getOrDefault(0L).coerceAtLeast(0L)
        record(request.headers.byteCount() + bodyLen, metered, reqCategory, host)
        val response = chain.proceed(request)
        val respCategory = classify(request, response.body.contentType())
        record(response.headers.byteCount(), metered, respCategory, host)
        response.newBuilder().body(CountingBody(response.body, metered, respCategory, host)).build()
    }

    /** Application-level interceptor that counts responses served purely from HTTP cache (zero network bytes). */
    val cacheHitInterceptor: Interceptor = Interceptor { chain ->
        val response = chain.proceed(chain.request())
        if (response.networkResponse == null && response.cacheResponse != null) {
            cacheHits.incrementAndGet()
        }
        response
    }

    /** Records an image/disk cache hit outside OkHttp (e.g. Coil memory/disk cache). */
    fun recordCacheHit() {
        cacheHits.incrementAndGet()
    }

    /** Loads the stored counters; call once at start. */
    fun init(context: Context, metered: () -> Boolean) {
        isMetered = metered
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        mobile.addAndGet(p.getLong("mobile", 0))
        wifi.addAndGet(p.getLong("wifi", 0))
        cacheHits.addAndGet(p.getLong("cache_hits", 0))
        TrafficCategory.entries.forEach { cat ->
            val v = p.getLong("cat_${cat.name}", 0L)
            if (v > 0L) categoryBytes.computeIfAbsent(cat) { AtomicLong() }.addAndGet(v)
        }
        parseHosts(p.getString("hosts", null)).forEach { (host, bytes) ->
            if (bytes > 0L) hostBytes.computeIfAbsent(host) { AtomicLong() }.addAndGet(bytes)
        }
        val stored = p.getLong("since", 0)
        if (stored > 0) since.set(stored) else p.edit().putLong("since", since.get()).apply()
        publish()
    }

    fun record(bytes: Long, metered: Boolean) {
        record(bytes, metered, TrafficCategory.OTHER, host = null)
    }

    fun record(bytes: Long, metered: Boolean, category: TrafficCategory, host: String? = null) {
        if (bytes <= 0) return
        if (metered) {
            mobile.addAndGet(bytes)
            sessionMobile.addAndGet(bytes)
        } else {
            wifi.addAndGet(bytes)
            sessionWifi.addAndGet(bytes)
        }
        categoryBytes.computeIfAbsent(category) { AtomicLong() }.addAndGet(bytes)
        if (!host.isNullOrBlank()) {
            val counter = hostBytes[host]
            if (counter != null) {
                counter.addAndGet(bytes)
            } else if (hostBytes.size < MAX_TRACKED_HOSTS) {
                hostBytes.computeIfAbsent(host) { AtomicLong() }.addAndGet(bytes)
            } else {
                // Keep memory bounded: replace the smallest host if needed or drop low-volume noise.
                trimHosts()
                hostBytes.computeIfAbsent(host) { AtomicLong() }.addAndGet(bytes)
            }
        }
        val now = System.currentTimeMillis()
        val last = lastPublish.get()
        if (now - last >= PUBLISH_MS && lastPublish.compareAndSet(last, now)) publish()
        val pending = unsaved.addAndGet(bytes)
        val saved = lastPersist.get()
        if ((pending >= PERSIST_BYTES || now - saved >= PERSIST_MS) && lastPersist.compareAndSet(saved, now)) persist()
    }

    /** Current numbers, including bytes not published to [stats] yet. */
    fun snapshot(): TrafficStats {
        val cats = buildMap<TrafficCategory, Long> {
            categoryBytes.forEach { (k, v) ->
                val value = v.get()
                if (value > 0L) put(k, value)
            }
        }
        val hosts = hostBytes.entries
            .mapNotNull { (k, v) -> v.get().takeIf { it > 0L }?.let { k to it } }
            .sortedByDescending { it.second }
            .take(12)
            .toMap()
        return TrafficStats(
            mobile = mobile.get(),
            wifi = wifi.get(),
            since = since.get(),
            sessionMobile = sessionMobile.get(),
            sessionWifi = sessionWifi.get(),
            byCategory = cats,
            byHost = hosts,
            cacheHits = cacheHits.get(),
        )
    }

    /** Starts counting from zero. */
    fun reset() {
        mobile.set(0)
        wifi.set(0)
        sessionMobile.set(0)
        sessionWifi.set(0)
        cacheHits.set(0)
        categoryBytes.clear()
        hostBytes.clear()
        since.set(System.currentTimeMillis())
        persist(clearAll = true)
        publish()
    }

    /** Publishes the bytes counted since the last update of [stats]. */
    fun refresh() = publish()

    /** Writes the counters now (when the app goes to the background). */
    fun flush() {
        persist()
        publish()
    }

    private fun publish() {
        _stats.value = snapshot()
    }

    private fun persist(clearAll: Boolean = false) {
        unsaved.set(0)
        val editor = prefs?.edit() ?: return
        if (clearAll) editor.clear()
        editor.putLong("mobile", mobile.get())
        editor.putLong("wifi", wifi.get())
        editor.putLong("since", since.get())
        editor.putLong("cache_hits", cacheHits.get())
        TrafficCategory.entries.forEach { cat ->
            val v = categoryBytes[cat]?.get() ?: 0L
            if (v > 0L) editor.putLong("cat_${cat.name}", v) else editor.remove("cat_${cat.name}")
        }
        val topHosts = hostBytes.entries
            .mapNotNull { (k, v) -> v.get().takeIf { it > 0L }?.let { k to it } }
            .sortedByDescending { it.second }
            .take(24)
            .joinToString("\n") { "${it.first}=${it.second}" }
        editor.putString("hosts", topHosts)
        editor.apply()
    }

    private fun trimHosts() {
        if (hostBytes.size < MAX_TRACKED_HOSTS) return
        val smallest = hostBytes.entries.sortedBy { it.value.get() }.take(16)
        smallest.forEach { hostBytes.remove(it.key) }
    }

    private fun normalizeHost(raw: String): String =
        raw.trim().lowercase().removePrefix("www.")

    private fun parseHosts(raw: String?): List<Pair<String, Long>> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val idx = line.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val host = line.substring(0, idx).trim()
            val bytes = line.substring(idx + 1).trim().toLongOrNull() ?: return@mapNotNull null
            if (host.isNotEmpty() && bytes > 0L) host to bytes else null
        }.toList()
    }

    private class CountingBody(
        private val body: ResponseBody,
        private val metered: Boolean,
        private val category: TrafficCategory,
        private val host: String?,
    ) : ResponseBody() {
        private val counted: BufferedSource by lazy { CountingSource(body.source(), metered, category, host).buffer() }
        override fun contentType(): MediaType? = body.contentType()
        override fun contentLength(): Long = body.contentLength()
        override fun source(): BufferedSource = counted
    }

    private class CountingSource(
        delegate: Source,
        private val metered: Boolean,
        private val category: TrafficCategory,
        private val host: String?,
    ) : ForwardingSource(delegate) {
        override fun read(sink: Buffer, byteCount: Long): Long {
            val n = super.read(sink, byteCount)
            if (n > 0) record(n, metered, category, host)
            return n
        }
    }
}

/** When Data Saver applies. */
enum class DataSaverMode {
    OFF,
    MOBILE_ONLY,
    ALWAYS,
    ;

    companion object {
        fun of(raw: String?, legacyEnabled: Boolean = false): DataSaverMode = when (raw?.uppercase()) {
            "OFF" -> OFF
            "MOBILE_ONLY" -> MOBILE_ONLY
            "ALWAYS" -> ALWAYS
            else -> if (legacyEnabled) MOBILE_ONLY else OFF
        }
    }
}

/** Telegram-style presets for Data Saver; editing any individual toggle switches to [CUSTOM]. */
enum class DataSaverPreset {
    BALANCED,
    STRICT,
    CUSTOM,
    ;

    companion object {
        fun of(raw: String?): DataSaverPreset = entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

/** Cover loading policy while Data Saver is active (or on mobile data). */
enum class DataSaverCoverPolicy {
    ALWAYS,
    WIFI_ONLY,
    CACHE_ONLY,
    ;

    companion object {
        fun of(raw: String?, legacyCoversOnMobile: Boolean = true): DataSaverCoverPolicy = when (raw?.uppercase()) {
            "ALWAYS" -> ALWAYS
            "WIFI_ONLY" -> WIFI_ONLY
            "CACHE_ONLY" -> CACHE_ONLY
            else -> if (legacyCoversOnMobile) ALWAYS else WIFI_ONLY
        }
    }
}

/** Reader page preloading cap while Data Saver is active. */
enum class DataSaverPreloadPolicy {
    STANDARD,
    ONE_PAGE,
    OFF,
    ;

    companion object {
        fun of(raw: String?): DataSaverPreloadPolicy = entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ONE_PAGE
    }
}

/** Immutable snapshot exposed via [DataSaver.state] for reactive UI (badges, quick sheet, reader). */
data class DataSaverSnapshot(
    val mode: DataSaverMode = DataSaverMode.OFF,
    val preset: DataSaverPreset = DataSaverPreset.BALANCED,
    val coverPolicy: DataSaverCoverPolicy = DataSaverCoverPolicy.ALWAYS,
    val preloadPolicy: DataSaverPreloadPolicy = DataSaverPreloadPolicy.ONE_PAGE,
    val lowQualityImages: Boolean = true,
    val pauseBackground: Boolean = true,
    val active: Boolean = false,
    val metered: Boolean = false,
    val systemActive: Boolean = false,
    val blockCovers: Boolean = false,
)

/**
 * Traffic limits mirrored from the settings by the app so that the network, reader and image layers can
 * read them without suspending, plus a reactive [state] flow for UI indicators and instant toggles.
 */
object DataSaver {
    /** Pages preloaded by the manga reader while balanced data saver applies. */
    const val PRELOAD_PAGES = 1

    @Volatile private var _mode: DataSaverMode = DataSaverMode.OFF
    @Volatile private var _preset: DataSaverPreset = DataSaverPreset.BALANCED
    @Volatile private var _coverPolicy: DataSaverCoverPolicy = DataSaverCoverPolicy.ALWAYS
    @Volatile private var _preloadPolicy: DataSaverPreloadPolicy = DataSaverPreloadPolicy.ONE_PAGE
    @Volatile private var _lowQualityImages: Boolean = true
    @Volatile private var _pauseBackground: Boolean = true
    @Volatile private var _coversOnMobile: Boolean = true

    /** Legacy mobile-only switch; kept compatible with existing callers and tests. */
    var enabled: Boolean
        get() = _mode != DataSaverMode.OFF
        set(value) {
            _mode = if (value) {
                if (_mode == DataSaverMode.ALWAYS) DataSaverMode.ALWAYS else DataSaverMode.MOBILE_ONLY
            } else {
                DataSaverMode.OFF
            }
            publish()
        }

    /** Legacy covers-on-mobile flag; kept compatible with existing callers and tests. */
    var coversOnMobile: Boolean
        get() = _coversOnMobile
        set(value) {
            _coversOnMobile = value
            if (!value && _coverPolicy == DataSaverCoverPolicy.ALWAYS) {
                _coverPolicy = DataSaverCoverPolicy.WIFI_ONLY
            } else if (value && _coverPolicy == DataSaverCoverPolicy.WIFI_ONLY) {
                _coverPolicy = DataSaverCoverPolicy.ALWAYS
            }
            publish()
        }

    var mode: DataSaverMode
        get() = _mode
        set(value) {
            _mode = value
            publish()
        }

    var preset: DataSaverPreset
        get() = _preset
        set(value) {
            _preset = value
            publish()
        }

    var coverPolicy: DataSaverCoverPolicy
        get() = _coverPolicy
        set(value) {
            _coverPolicy = value
            publish()
        }

    var preloadPolicy: DataSaverPreloadPolicy
        get() = _preloadPolicy
        set(value) {
            _preloadPolicy = value
            publish()
        }

    var lowQualityImages: Boolean
        get() = _lowQualityImages
        set(value) {
            _lowQualityImages = value
            publish()
        }

    var pauseBackground: Boolean
        get() = _pauseBackground
        set(value) {
            _pauseBackground = value
            publish()
        }

    /** Whether Android's system-wide Data Saver is active for this app; wired by YomuApp. */
    @Volatile var systemDataSaver: () -> Boolean = { false }

    private val _state = MutableStateFlow(snapshot())
    val state: StateFlow<DataSaverSnapshot> = _state.asStateFlow()

    /** Atomically updates all fields from persisted settings and publishes once. */
    fun update(
        mode: DataSaverMode,
        preset: DataSaverPreset,
        coverPolicy: DataSaverCoverPolicy,
        preloadPolicy: DataSaverPreloadPolicy,
        lowQualityImages: Boolean,
        pauseBackground: Boolean,
        coversOnMobile: Boolean,
    ) {
        _mode = mode
        _preset = preset
        _coverPolicy = coverPolicy
        _preloadPolicy = preloadPolicy
        _lowQualityImages = lowQualityImages
        _pauseBackground = pauseBackground
        _coversOnMobile = coversOnMobile
        publish()
    }

    /** Re-evaluates [state] after a network transition (Wi-Fi <-> cellular). */
    fun notifyNetworkChanged() = publish()

    /** True while the data saver applies (ALWAYS, or MOBILE_ONLY / system Data Saver on a metered network). */
    val active: Boolean
        get() {
            val metered = runCatching { TrafficMeter.isMetered() }.getOrDefault(false)
            return when (_mode) {
                DataSaverMode.ALWAYS -> true
                DataSaverMode.MOBILE_ONLY -> metered
                DataSaverMode.OFF -> metered && runCatching { systemDataSaver() }.getOrDefault(false)
            }
        }

    /** True when covers must not be loaded from the network now. */
    val blockCovers: Boolean
        get() {
            val metered = runCatching { TrafficMeter.isMetered() }.getOrDefault(false)
            if (!_coversOnMobile && metered) return true
            if (!active) return false
            return when (_coverPolicy) {
                DataSaverCoverPolicy.ALWAYS -> false
                DataSaverCoverPolicy.WIFI_ONLY -> metered
                DataSaverCoverPolicy.CACHE_ONLY -> true
            }
        }

    /** Maximum pages preloaded ahead in the manga reader while [active], or null for user's default. */
    val effectivePreloadPages: Int?
        get() {
            if (!active) return null
            return when (_preloadPolicy) {
                DataSaverPreloadPolicy.STANDARD -> null
                DataSaverPreloadPolicy.ONE_PAGE -> PRELOAD_PAGES
                DataSaverPreloadPolicy.OFF -> 0
            }
        }

    /** True when the reader/sources should prefer compressed data-saver images and send `Save-Data: on`. */
    val allowLowQuality: Boolean get() = active && _lowQualityImages

    /** True when automatic background downloads, auto-matching and warmups should pause. */
    val pauseBackgroundWork: Boolean get() = active && _pauseBackground

    /** Resets every knob to defaults (for unit/instrumentation tests). */
    fun resetForTests() {
        _mode = DataSaverMode.OFF
        _preset = DataSaverPreset.BALANCED
        _coverPolicy = DataSaverCoverPolicy.ALWAYS
        _preloadPolicy = DataSaverPreloadPolicy.ONE_PAGE
        _lowQualityImages = true
        _pauseBackground = true
        _coversOnMobile = true
        systemDataSaver = { false }
        publish()
    }

    private fun snapshot(): DataSaverSnapshot {
        val metered = runCatching { TrafficMeter.isMetered() }.getOrDefault(false)
        val sys = runCatching { systemDataSaver() }.getOrDefault(false)
        return DataSaverSnapshot(
            mode = _mode,
            preset = _preset,
            coverPolicy = _coverPolicy,
            preloadPolicy = _preloadPolicy,
            lowQualityImages = _lowQualityImages,
            pauseBackground = _pauseBackground,
            active = active,
            metered = metered,
            systemActive = sys,
            blockCovers = blockCovers,
        )
    }

    private fun publish() {
        _state.value = snapshot()
    }
}

/** Adds the standard W3C `Save-Data: on` client hint when low-quality Data Saver is active. */
class SaveDataInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!DataSaver.allowLowQuality || request.header("Save-Data") != null) {
            return chain.proceed(request)
        }
        return chain.proceed(request.newBuilder().header("Save-Data", "on").build())
    }
}

/** Tags requests with a [TrafficCategory] when none is attached yet (e.g., download client, image loader). */
class TrafficCategoryInterceptor(private val category: TrafficCategory) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.tag(TrafficCategory::class.java) != null) return chain.proceed(request)
        return chain.proceed(request.newBuilder().tag(TrafficCategory::class.java, category).build())
    }
}
