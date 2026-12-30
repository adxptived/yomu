package app.yomu

import android.app.Application
import android.content.Intent
import androidx.appcompat.app.AppCompatDelegate
import app.yomu.compat.tachiyomi.TachiyomiCompat
import app.yomu.core.common.AppError
import app.yomu.core.common.ErrorLog
import app.yomu.core.common.ImageCache
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.DataSaver
import app.yomu.core.network.DataSaverCoverPolicy
import app.yomu.core.network.DataSaverMode
import app.yomu.core.network.DataSaverPreloadPolicy
import app.yomu.core.network.DataSaverPreset
import app.yomu.core.network.HostHeaders
import app.yomu.core.network.NetworkClients
import app.yomu.core.network.NetworkMonitor
import app.yomu.core.network.TrafficCategory
import app.yomu.core.network.TrafficCategoryInterceptor
import app.yomu.core.network.TrafficMeter
import app.yomu.core.ui.components.CoverCache
import app.yomu.data.audio.YouTubeAuth
import app.yomu.data.book.pdf.PdfAnnotationStore
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.di.dataModule
import app.yomu.data.source.SourceImageRegistry
import app.yomu.data.source.SourceManager
import app.yomu.data.work.Notifications
import app.yomu.data.work.WorkScheduler
import app.yomu.feature.annotations.annotationsModule
import app.yomu.feature.audio.audioModule
import app.yomu.feature.catalog.catalogModule
import app.yomu.feature.dictionary.dictionaryModule
import app.yomu.feature.downloads.downloadsModule
import app.yomu.feature.editor.editorModule
import app.yomu.feature.library.libraryModule
import app.yomu.feature.reader.readerModule
import app.yomu.feature.settings.settingsModule
import app.yomu.feature.translator.translatorModule
import app.yomu.source.HttpStatusException
import app.yomu.source.SourceException
import app.yomu.source.SourceNetwork
import app.yomu.source.WebViewRequiredException
import app.yomu.widget.ContinueWidgets
import app.yomu.widget.AudioWidgetProvider
import app.yomu.feature.audio.AudioWidgetContract
import app.yomu.widget.FlashcardWidgets
import app.yomu.widget.NewChaptersWidgets
import app.yomu.widget.QuickActionsWidgets
import app.yomu.widget.ShelfWidgets
import app.yomu.widget.StreakWidgets
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.ImageResult
import coil3.request.crossfade
import coil3.request.transitionFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import timber.log.Timber

/** Koin modules of the whole app (also used by the DI verification test). */
val yomuModules = listOf(
    dataModule, libraryModule, annotationsModule, dictionaryModule, translatorModule, readerModule,
    catalogModule, downloadsModule, settingsModule, editorModule, audioModule, appModule,
)

open class YomuApp : Application(), SingletonImageLoader.Factory {
    private val processStartMs = System.currentTimeMillis()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + app.yomu.core.common.AntiCrash.backgroundHandler)

    protected open fun applicationModules(): List<Module> = yomuModules

    override fun onCreate() {
        if (android.os.Build.FINGERPRINT == "robolectric") {
            warmUpRobolectricNativeGraphics()
        }
        super.onCreate()
        if (BuildConfig.DEBUG) {
            android.os.StrictMode.setThreadPolicy(
                android.os.StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .detectNetwork()
                    .penaltyLog()
                    .build(),
            )
            android.os.StrictMode.setVmPolicy(
                android.os.StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .detectLeakedSqlLiteObjects()
                    .penaltyLog()
                    .build(),
            )
        }
        ErrorLog.install(this, BuildConfig.VERSION_NAME)
        val safeMode = app.yomu.core.common.AntiCrash.init(this)
        if (safeMode) {
            Timber.w("AntiCrash Safe Mode active after repeated startup crashes")
        } else {
            appScope.launch {
                delay(5_000L)
                app.yomu.core.common.AntiCrash.markHealthy()
            }
        }
        if (BuildConfig.DEBUG && Timber.forest().none { it is Timber.DebugTree }) Timber.plant(Timber.DebugTree())
        // Pictures moved out of the cache directory (they are kept across starts now): the old copy is dead weight.
        appScope.launch(Dispatchers.IO) {
            runCatching { cacheDir.resolve("images").deleteRecursively() }
                .onFailure { Timber.w(it, "Old image cache cleanup failed") }
        }

        HostHeaders.onUpdated = { CoverCache.notifyHeadersChanged() }
        SourceImageRegistry.onUpdated = { CoverCache.notifyHeadersChanged() }

        // Host objects for Mihon/Tachiyomi extensions (Injekt) must exist before any extension class is loaded.
        TachiyomiCompat.init(
            this,
            BuildConfig.VERSION_CODE,
            BuildConfig.VERSION_NAME.substringBefore('-'),
            clientCustomizer = { builder ->
                builder.addNetworkInterceptor(TrafficMeter.interceptor)
                val net = org.koin.core.context.GlobalContext.getOrNull()?.getOrNull<NetworkClients>()
                if (net != null) {
                    builder.connectionPool(net.sharedPool)
                    builder.dispatcher(net.sharedDispatcher)
                    builder.dns(net.resolvingDns)
                }
            },
        )

        // One process, one Koin. Robolectric creates several application instances in one JVM; a previous test can
        // leave its Koin running, and starting a second one throws and fails every later test, so a leftover
        // container is closed first. In the app itself this is the first and only start.
        if (org.koin.core.context.GlobalContext.getOrNull() != null) org.koin.core.context.stopKoin()
        app.yomu.core.common.traceSection("Yomu.init.koin") {
            startKoin {
                androidContext(this@YomuApp)
                modules(applicationModules())
            }
        }

        // Settings → Storage clears the pictures through the image loader, so its own files are not pulled apart
        // while it is still using them.
        ImageCache.clear = {
            SingletonImageLoader.get(this).apply {
                diskCache?.clear()
                memoryCache?.clear()
            }
        }
        app.yomu.core.common.CacheHooks.clearAudioStreamCache = {
            app.yomu.feature.audio.AudioPlaybackService.clearInactiveStreamCache(applicationContext)
        }

        val monitor = get<NetworkMonitor>()
        TrafficMeter.isMetered = { monitor.isMetered }
        appScope.launch(Dispatchers.IO) {
            YouTubeAuth.init(this@YomuApp)
            TrafficMeter.init(this@YomuApp) { monitor.isMetered }
            Notifications.createChannels(this@YomuApp)
        }
        DataSaver.systemDataSaver = { monitor.isSystemDataSaverActive }
        CoverCache.allowWarming = { !DataSaver.active && !DataSaver.blockCovers && !monitor.isMetered }
        val clients = get<NetworkClients>()
        val youtubeClient = get<app.yomu.data.audio.YouTubeClient>()
        YouTubeAuth.onAuthChanged = { youtubeClient.clearCache() }
        monitor.onNetworkChanged = {
            clients.resolvingDns.clearCache()
            clients.sharedPool.evictAll()
            youtubeClient.onNetworkChanged()
            app.yomu.feature.audio.AudioPlaybackService.onNetworkChanged()
            DataSaver.notifyNetworkChanged()
            if (monitor.isUnmetered) CoverCache.clearFailures()
        }
        SourceNetwork.client = clients.client
        SourceNetwork.appVersion = BuildConfig.VERSION_NAME.substringBefore('-')
        AppError.mapper = ::mapError
        AppError.isOnlineProvider = { monitor.isOnline }
        AppError.networkSummaryProvider = {
            val netKind = when {
                !monitor.isOnline -> "Offline"
                monitor.isMetered -> "Mobile (metered)"
                else -> "Wi-Fi / Unmetered"
            }
            val doh = clients.dnsProvider.name
            val ds = DataSaver.state.value
            val dsLabel = if (ds.active) "${ds.mode.name}/${ds.preset.name}" else ds.mode.name
            "$netKind · DoH: $doh · DataSaver: $dsLabel"
        }
        Notifications.launchIntentFactory = { ctx ->
            Intent(ctx, YomuActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val appLock = get<AppLockController>()
        appLock.start()
        val launcherIcons = get<AppLauncherIcons>()
        launcherIcons.start()
        appScope.launch(Dispatchers.IO) { launcherIcons.apply() }
        // Defer background observers and widget startups past the first frame so Application.onCreate() stays lean.
        appScope.launch(Dispatchers.IO) {
            delay(DEFERRED_INIT_DELAY_MS)
            Notifications.watch(appScope, get())
            val autoSync = get<AutoSync>()
            kotlinx.coroutines.withContext(Dispatchers.Main) { autoSync.start() }
            get<PdfAnnotationStore>().start(appScope)
            ContinueWidgets.start(this@YomuApp)
            NewChaptersWidgets.start(this@YomuApp)
            StreakWidgets.start(this@YomuApp)
            ShelfWidgets.start(this@YomuApp)
            FlashcardWidgets.start(this@YomuApp)
            QuickActionsWidgets.start(this@YomuApp)
        }

        val settings = get<AppSettings>()
        val externalControlsAllowed = kotlinx.coroutines.flow.MutableStateFlow(false)
        val externalControlsReady = kotlinx.coroutines.CompletableDeferred<Unit>()
        val canUseExternalControls = { appLock.locked.value == false && externalControlsAllowed.value }
        AudioWidgetContract.canExposePlayback = canUseExternalControls
        AudioWidgetContract.awaitReady = { externalControlsReady.await() }
        app.yomu.data.work.DownloadActionReceiver.canControlDownloads = canUseExternalControls
        app.yomu.data.work.DownloadActionReceiver.awaitReady = { externalControlsReady.await() }
        appScope.launch(Dispatchers.IO) {
            combine(
                settings.incognito.flow,
                appLock.locked,
                app.yomu.widget.WidgetThemes.observe(this@YomuApp, settings),
                settings.hideCovers.flow,
            ) { incognito, locked, theme, hide -> Triple(incognito, locked, theme to hide) }.collect { (incognito, locked, appearance) ->
                externalControlsAllowed.value = !incognito
                if (locked != null && !externalControlsReady.isCompleted) {
                    externalControlsReady.complete(Unit)
                }
                if (AudioWidgetProvider.hasWidgets(this@YomuApp)) {
                    AudioWidgetProvider().renderWith(
                        this@YomuApp,
                        hideCovers = appearance.second,
                        theme = appearance.first,
                    )
                }
            }
        }
        // Resume any pending download tasks when the user brings the app back to the foreground.
        registerActivityLifecycleCallbacks(object : android.app.Application.ActivityLifecycleCallbacks {
            private var startedActivities = 0
            override fun onActivityStarted(activity: android.app.Activity) {
                if (startedActivities++ == 0) {
                    appScope.launch(Dispatchers.IO) {
                        runCatching {
                            app.yomu.core.common.traceWork("Yomu.queue.foreground") {
                                get<app.yomu.data.download.DownloadRepository>().resumePending()
                            }
                        }
                    }
                }
            }
            override fun onActivityStopped(activity: android.app.Activity) {
                startedActivities = (startedActivities - 1).coerceAtLeast(0)
            }
            override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) = Unit
            override fun onActivityResumed(a: android.app.Activity) = Unit
            override fun onActivityPaused(a: android.app.Activity) = Unit
            override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) = Unit
            override fun onActivityDestroyed(a: android.app.Activity) = Unit
        })
        appScope.launch { runCatching { settings.migrate() }.onFailure { Timber.w(it, "Settings migration failed") } }
        // Clean leftover crash temp files/dirs on cold start before readers or imports open.
        app.yomu.core.common.CacheHooks.registerHttpEvictor { TachiyomiCompat.evictCacheIfInitialized() }
        // Defer non-critical cold-start housekeeping so it never competes with first-frame DataStore/Room reads.
        appScope.launch(Dispatchers.IO) {
            delay(DEFERRED_INIT_DELAY_MS)
            runCatching { get<app.yomu.feature.settings.AppUpdates>().cleanupStaleApks() }
            runCatching { get<app.yomu.data.dictionary.DictionaryRepository>().removeUnfinished(processStartMs) }
            runCatching { get<app.yomu.data.download.DownloadRepository>().sweepStaleTempOnColdStart(processStartMs) }
            runCatching {
                app.yomu.core.common.traceWork("Yomu.queue.deferred") {
                    get<app.yomu.data.download.DownloadRepository>().resumePending()
                }
            }.onFailure { Timber.w(it, "Restoring the download queue failed") }
        }
        // The network and image layers read the traffic limits without suspending.
        appScope.launch {
            val modeAndPreset = combine(
                settings.dataSaverMode.flow,
                settings.dataSaver.flow,
                settings.dataSaverPreset.flow,
            ) { modeRaw, legacySaver, presetRaw ->
                Triple(DataSaverMode.of(modeRaw, legacyEnabled = legacySaver), DataSaverPreset.of(presetRaw), legacySaver)
            }
            val policies = combine(
                settings.dataSaverCovers.flow,
                settings.coversOnMobile.flow,
                settings.dataSaverPreload.flow,
                settings.dataSaverLowQuality.flow,
                settings.dataSaverPauseBackground.flow,
            ) { coversRaw, legacyCovers, preloadRaw, lowQ, pauseBg ->
                listOf(
                    DataSaverCoverPolicy.of(coversRaw, legacyCoversOnMobile = legacyCovers),
                    legacyCovers,
                    DataSaverPreloadPolicy.of(preloadRaw),
                    lowQ,
                    pauseBg,
                )
            }
            combine(modeAndPreset, policies) { (mode, preset, _), pol ->
                DataSaver.update(
                    mode = mode,
                    preset = preset,
                    coverPolicy = pol[0] as DataSaverCoverPolicy,
                    coversOnMobile = pol[1] as Boolean,
                    preloadPolicy = pol[2] as DataSaverPreloadPolicy,
                    lowQualityImages = pol[3] as Boolean,
                    pauseBackground = pol[4] as Boolean,
                )
            }.collect {}
        }
        // Views outside Compose (WebView, extension settings screens) follow the app theme instead of the system one.
        appScope.launch(Dispatchers.Main) {
            settings.themeMode.flow.distinctUntilChanged().collect { mode ->
                AppCompatDelegate.setDefaultNightMode(
                    when (mode) {
                        "LIGHT" -> AppCompatDelegate.MODE_NIGHT_NO
                        "DARK" -> AppCompatDelegate.MODE_NIGHT_YES
                        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                    },
                )
            }
        }
        appScope.launch(Dispatchers.IO) {
            delay(DEFERRED_INIT_DELAY_MS)
            runCatching { settings.migrateContentPreference() }.onFailure { Timber.w(it, "Content preference migration failed") }
            runCatching { get<WorkScheduler>().scheduleAll(updateExisting = false) }.onFailure { Timber.w(it, "Scheduling background work failed") }
            if (!BuildConfig.DEBUG && settings.verboseLogging.flow.first()) Timber.plant(Timber.DebugTree())
        }
        // One client serves search, downloads, covers and the connection probe; the User-Agent it sends follows the
        // setting without rebuilding it.
        appScope.launch {
            settings.userAgent.flow.collect { value ->
                val resolved = value.ifBlank { app.yomu.core.network.DEFAULT_USER_AGENT }
                clients.userAgent = resolved
                SourceNetwork.userAgent = resolved
                TachiyomiCompat.currentUserAgent = resolved
            }
        }
        // The same for DNS-over-HTTPS: the resolver is read per lookup, and a private name never leaves the device.
        appScope.launch {
            settings.dnsProvider.flow.collect { value -> clients.dnsProvider = app.yomu.core.network.DohProvider.of(value) }
        }
        // Share one lightweight URL query between header registration and the delayed disk warm-up.
        val favoriteCovers = appScope.async(Dispatchers.IO) {
            delay(DEFERRED_INIT_DELAY_MS)
            runCatching {
                val catalog = get<CatalogRepository>()
                val sourceManager = get<SourceManager>()
                sourceManager.ready.first { it }
                catalog.registerFavoriteCovers()
            }.getOrElse {
                Timber.w(it, "Registering favorite cover headers failed")
                emptyList()
            }
        }
        // Invalidate persisted Discover hub shelves whenever a source is uninstalled or removed after startup.
        appScope.launch(Dispatchers.IO) {
            delay(DEFERRED_INIT_DELAY_MS)
            runCatching {
                val sourceManager = get<SourceManager>()
                val hubCache = get<app.yomu.data.catalog.HubFeedCache>()
                sourceManager.ready.first { it }
                var previousIds: Set<Long>? = null
                sourceManager.sources
                    .map { list -> list.mapTo(HashSet(list.size)) { it.id } }
                    .distinctUntilChanged()
                    .collect { currentIds ->
                        val prev = previousIds
                        if (prev != null) {
                            (prev - currentIds).forEach { removedId -> hubCache.invalidateSource(removedId) }
                        }
                        previousIds = currentIds
                    }
            }.onFailure { Timber.w(it, "Hub cache invalidation watcher failed") }
        }
        // Warm up the Chromium WebView provider once on main-looper idle only when the user actually has books
        // in the library (avoiding ~40-70 MB Chromium PSS on empty/fresh installs; details screens also trigger warmup).
        if (!safeMode) {
            appScope.launch(Dispatchers.IO) {
                delay(WEBVIEW_WARMUP_DELAY_MS)
                val hasBooks = runCatching { get<app.yomu.data.repository.BookRepositoryImpl>().observeCount().first() > 0 }.getOrDefault(false)
                if (hasBooks) app.yomu.core.ui.components.WebViewWarmup.schedule(this@YomuApp)
            }
            // Covers of the online shelf are fetched once the first screen has settled, so a later entry loads them from
            // the device (and they are there offline). Hidden covers are not fetched at all.
            appScope.launch {
                delay(COVER_WARMUP_DELAY_MS)
                runCatching {
                    if (DataSaver.active || DataSaver.blockCovers || monitor.isMetered) return@runCatching
                    val covers = favoriteCovers.await()
                    if (settings.hideCovers.flow.first()) return@runCatching
                    CoverCache.warm(this@YomuApp, covers)
                }.onFailure { Timber.w(it, "Warming covers failed") }
            }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val clients = get<NetworkClients>()
        // Avoid double disk caching (Coil 256 MB + OkHttp 64 MB / 24 MB ext cache) for all image requests.
        val imageHttpClient = clients.client.newBuilder()
            .addInterceptor(TrafficCategoryInterceptor(TrafficCategory.COVERS))
            .cache(null)
            .build()
        val extNoCacheClients = java.util.concurrent.ConcurrentHashMap<okhttp3.Call.Factory, okhttp3.Call.Factory>()
        val delegatingFactory = okhttp3.Call.Factory { request ->
            val url = request.url.toString()
            val extFactory = SourceImageRegistry.clientFor(request.url.host)
            if (extFactory == null) {
                // Shared client already runs HostHeadersInterceptor.
                imageHttpClient.newCall(request)
            } else {
                val targetFactory = extNoCacheClients.computeIfAbsent(extFactory) { f ->
                    if (f is okhttp3.OkHttpClient) f.newBuilder().cache(null).build() else f
                }
                val extra = HostHeaders.forUrl(url)
                val enriched = if (extra.isNullOrEmpty()) {
                    request
                } else {
                    request.newBuilder().apply {
                        extra.forEach { (k, v) -> if (request.header(k) == null) header(k, v) }
                    }.build()
                }
                targetFactory.newCall(enriched)
            }
        }
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { delegatingFactory }))
                add(CoverTrafficInterceptor)
            }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.20).build() }
            // A cover seen once is there on the next start and offline: the folder is the app's own, not a cache the
            // system may empty.
            .diskCache { DiskCache.Builder().directory(ImageCache.dir(context)).maxSizeBytes(256L * 1024 * 1024).build() }
            // Only fade images that just arrived from the network; cached disk/memory covers render immediately without flashing.
            .transitionFactory(
                coil3.transition.Transition.Factory { target, result ->
                    if (result is coil3.request.SuccessResult && result.dataSource == coil3.decode.DataSource.NETWORK) {
                        coil3.transition.CrossfadeTransition.Factory(180).create(target, result)
                    } else {
                        coil3.transition.Transition.Factory.NONE.create(target, result)
                    }
                },
            )
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // The app went to the background (or memory is low): store the traffic counters and release caches/native models.
        TrafficMeter.flush()
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            app.yomu.core.ui.components.clearCoverColorCache()
            app.yomu.core.ui.components.CoverAspectCache.clear()
        }
        if (level >= TRIM_MEMORY_BACKGROUND) {
            runCatching { SingletonImageLoader.get(this).memoryCache?.clear() }
            runCatching { get<app.yomu.data.ocr.OcrService>().close() }
        }
    }

    override fun onTerminate() {
        ContinueWidgets.stop()
        NewChaptersWidgets.stop()
        StreakWidgets.stop()
        ShelfWidgets.stop()
        FlashcardWidgets.stop()
        QuickActionsWidgets.stop()
        appScope.cancel()
        super.onTerminate()
    }

    private fun mapError(t: Throwable): AppError? = when (t) {
        is app.yomu.domain.export.ImportLimitExceeded -> AppError.ImportTooLarge(AppError.ImportTooLarge.Kind.BYTES, t.bytes.toLong())
        is app.yomu.domain.export.InvalidCsv -> AppError.CorruptedFile(cause = t)
        is WebViewRequiredException -> AppError.NeedsWebView(t.url)
        is HttpStatusException -> AppError.Http(
            code = t.code,
            message = t.message,
            url = t.url.takeIf { it.startsWith("http") },
            retryAfterSec = t.retryAfterMs?.takeIf { it > 0L }?.let { ((it + 999L) / 1000L).toInt() },
        )
        is SourceException -> t.cause?.let(AppError::from)
        else -> null
    }
}

/** Let the first screen draw before non-critical background housekeeping touches Room/WorkManager/PackageManager. */
private const val DEFERRED_INIT_DELAY_MS = 450L

/**
 * Warm up Robolectric's native graphics / libnativeruntime JNI class cache on the main thread
 * before any background coroutine (Dispatchers.IO / Coil) triggers lazy JniConstants::FindClass
 * for java.nio buffers off the main thread, which otherwise aborts the test JVM with SIGABRT (134).
 */
private fun warmUpRobolectricNativeGraphics() {
    runCatching {
        val bmp = android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).drawColor(0xFF000000.toInt())
        bmp.copyPixelsToBuffer(java.nio.ByteBuffer.allocate(16))
        bmp.copyPixelsToBuffer(java.nio.IntBuffer.allocate(4))
        bmp.copyPixelsToBuffer(java.nio.ShortBuffer.allocate(8))
        bmp.copyPixelsToBuffer(java.nio.FloatBuffer.allocate(4))
        val out = java.io.ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        val bytes = out.toByteArray()
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.recycle()
        bmp.recycle()
    }
}

/** The first screen composes first; fetching every shelf cover at the same moment would only compete with it. */
private const val COVER_WARMUP_DELAY_MS = 3_000L
private const val WEBVIEW_WARMUP_DELAY_MS = 1_800L

/** With covers blocked by Data Saver, images from the internet come only from the cache; also counts cache hits. */
private object CoverTrafficInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val data = request.data
        val remote = when (data) {
            is String -> data.startsWith("http://") || data.startsWith("https://")
            is coil3.Uri -> data.scheme == "http" || data.scheme == "https"
            else -> data.toString().startsWith("http")
        }
        val result = if (!remote || !DataSaver.blockCovers) {
            chain.proceed()
        } else {
            chain.withRequest(request.newBuilder().networkCachePolicy(CachePolicy.DISABLED).build()).proceed()
        }
        if (remote && result is coil3.request.SuccessResult && result.dataSource != coil3.decode.DataSource.NETWORK) {
            TrafficMeter.recordCacheHit()
        }
        return result
    }
}
