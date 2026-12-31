package app.yomu.data.di

import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkClients
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.audio.AudiobookDownloader
import app.yomu.data.audio.AudioSubscriptionRepository
import app.yomu.data.audio.AudiobookStore
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.backup.BackupManager
import app.yomu.data.backup.MihonExporter
import app.yomu.data.backup.MihonImporter
import app.yomu.data.backup.SyncManager
import app.yomu.data.book.pdf.PdfAnnotationStore
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.catalog.MetadataRepository
import app.yomu.data.dictionary.DictionaryRepository
import app.yomu.data.download.DownloadOverview
import app.yomu.data.download.DownloadRepository
import app.yomu.data.glossary.GlossaryRepository
import app.yomu.data.index.FulltextIndexRepository
import app.yomu.data.library.CoverStore
import app.yomu.data.library.ImportService
import app.yomu.data.library.LibraryTabs
import app.yomu.data.ocr.OcrService
import app.yomu.data.repository.AnnotationRepositoryImpl
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.data.repository.ReadingHistoryRepository
import app.yomu.data.repository.StatsRepositoryImpl
import app.yomu.data.repository.WordRepositoryImpl
import app.yomu.data.source.CatalogPackManager
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.SourceHealthTracker
import app.yomu.data.source.SourceManager
import app.yomu.data.source.audiobookshelf.AudiobookshelfSync
import app.yomu.data.source.lnreader.LnDomBridge
import app.yomu.data.source.lnreader.LnHttpBridge
import app.yomu.data.source.lnreader.LnJsHost
import app.yomu.data.source.lnreader.LnPageRenderer
import app.yomu.data.source.lnreader.LnPluginManager
import app.yomu.data.source.lnreader.QuickJsLnEvaluator
import app.yomu.data.tracking.TrackerManager
import app.yomu.data.tracking.TrackerStore
import app.yomu.data.translation.BookTranslator
import app.yomu.data.translation.MlKitEngine
import app.yomu.data.translation.TranslationService
import app.yomu.data.work.WorkScheduler
import app.yomu.domain.repository.AnnotationRepository
import app.yomu.domain.repository.BookRepository
import app.yomu.domain.repository.StatsRepository
import app.yomu.domain.repository.WordRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import okhttp3.OkHttpClient
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

/** Koin graph of the data layer. */
val dataModule = module {
    single { YomuDatabase.build(androidContext()) }
    single { AppSettings(androidContext()) }
    single { NetworkClients(androidContext()) }
    single { NetworkMonitor(androidContext()) }
    single<() -> OkHttpClient> { val clients = get<NetworkClients>(); { clients.client } }
    single { CoverStore(androidContext()) }
    single { app.yomu.data.backup.TrashStore(androidContext()) }
    single { app.yomu.data.library.LibraryIntegrityChecker(androidContext(), get()) }
    single { BookRepositoryImpl(androidContext(), get(), get(), get()) } bind BookRepository::class
    single { AnnotationRepositoryImpl(get(), get()) } bind AnnotationRepository::class
    single { WordRepositoryImpl(get()) } bind WordRepository::class
    single { GlossaryRepository(get()) }
    single { FulltextIndexRepository(get()) }
    single { StatsRepositoryImpl(get(), get()) } bind StatsRepository::class
    single { ReadingHistoryRepository(get(), get()) }
    single {
        app.yomu.data.catalog.BookInfoLookup(
            client = { get<NetworkClients>().client },
            cacheFile = java.io.File(androidContext().filesDir, "book_meta_cache.json"),
        )
    }
    single { YouTubeClient { get<NetworkClients>().client } }
    single { AudiobookStore(androidContext(), get(), { get<NetworkClients>().client }, get()) }
    single {
        AudioSubscriptionRepository(
            db = get(),
            books = get(),
            audiobooks = get(),
            client = { get<NetworkClients>().client },
            onSubscriptionsChanged = { runCatching { get<WorkScheduler>().scheduleSubscriptions() } },
        )
    }
    single {
        AudiobookDownloader(
            context = androidContext(),
            store = get(),
            client = { get<NetworkClients>().downloadClient },
            authHeadersForUrl = { url -> get<SourceManager>().authHeadersForUrl(url) },
        )
    }
    single { ImportService(androidContext(), get(), get(), get(), get()) }
    single { app.yomu.data.library.ImportReportStore(androidContext()) }
    single { app.yomu.data.library.ScanReportStore(get()) }
    single { app.yomu.data.work.UpdateRunStore(get()) }
    single { MlKitEngine(androidContext()) }
    single { app.yomu.data.translation.TranslationConsentStore(androidContext()) }
    single { TranslationService(get(), get(), get(), get(), get(), get()) }
    single { BookTranslator(androidContext(), get(), get(), get(), get()) }
    single { DictionaryRepository(androidContext(), get(), get(), get(), get()) }
    single { ExtensionManager(androidContext(), get(), get(), get()) }
    single { LnDomBridge() }
    single {
        val settings = get<AppSettings>()
        val clients = get<NetworkClients>()
        val delayMs = AtomicLong(LnHttpBridge.DEFAULT_DELAY_MS)
        val concurrency = AtomicInteger(LnHttpBridge.DEFAULT_CONCURRENCY)
        val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + app.yomu.core.common.AntiCrash.backgroundHandler)
        bridgeScope.launch { settings.lnReaderDelayMs.flow.collect { delayMs.set(it) } }
        bridgeScope.launch { settings.lnReaderConcurrency.flow.collect { concurrency.set(it) } }
        LnHttpBridge(
            baseClient = { clients.client },
            delayMsProvider = { delayMs.get() },
            concurrencyProvider = { concurrency.get() },
            cfCookieReader = { url -> runCatching { android.webkit.CookieManager.getInstance().getCookie(url) }.getOrNull() },
        )
    }
    single {
        val context = androidContext()
        val bridge = get<LnHttpBridge>()
        val dom = get<LnDomBridge>()
        val pageRenderer by lazy { LnPageRenderer(context) }
        val libsScript by lazy {
            runCatching { context.assets.open("lnreader-libs.js").bufferedReader().use { it.readText() } }.getOrDefault("")
        }
        val hostScript by lazy {
            runCatching { context.assets.open("lnreader-host.js").bufferedReader().use { it.readText() } }.getOrDefault("")
        }
        val evaluator by lazy {
            QuickJsLnEvaluator(
                bridge = bridge,
                domBridge = dom,
                webViewRenderer = { url, opts -> pageRenderer.render(url, opts) },
                libsScriptProvider = { libsScript },
                hostScriptProvider = { hostScript },
            )
        }
        LnJsHost(evaluate = { script, call, args, pluginSettings, plugin ->
            if (plugin == null) {
                evaluator(script, call, args, pluginSettings)
            } else {
                val manager = get<LnPluginManager>()
                val id = plugin.manifest.id
                evaluator(script, call, args, pluginSettings, manager.stateStorage(id), manager.webStorage(id)) { ns, op, key, value ->
                    manager.mutateStorage(plugin, ns, op, key, value)
                }
            }
        })
    }
    single { LnPluginManager(androidContext(), validator = { script -> get<LnJsHost>().validate(script) }, httpBridge = get()) }
    single { SourceManager(androidContext(), get(), get(), get(), get(), getOrNull(), getOrNull(), get()) }
    single { CatalogPackManager(get(), get(), get(), get()) }
    single { AudiobookshelfSync(get(), get()) }
    single { SourceHealthTracker() }
    single { LibraryTabs(get()) }
    single {
        CatalogRepository(androidContext(), get(), get(), get(), get(), get(), get(), downloadClient = { get<NetworkClients>().downloadClient }).also { catalog ->
            catalog.chaptersReadListeners += { event -> get<TrackerManager>().onChaptersRead(event.itemId) }
            // Retention and "download ahead" share the same event; they run off the caller's thread.
            catalog.chaptersReadListeners += { event -> get<DownloadRepository>().onChaptersReadAsync(event) }
            catalog.onItemsObserved = { sourceId, items, initialized ->
                val info = get<SourceManager>().infos.value.firstOrNull { it.id == sourceId }
                if (info != null) {
                    get<app.yomu.data.recommendations.CandidatePoolIngestor>().ingest(
                        source = info,
                        items = items,
                        origin = if (initialized) {
                            app.yomu.data.recommendations.CandidatePoolIngestor.ORIGIN_ENRICH
                        } else {
                            app.yomu.data.recommendations.CandidatePoolIngestor.ORIGIN_BROWSE
                        },
                    )
                }
            }
        }
    }
    single {
        app.yomu.data.catalog.HubFeedCache(
            context = androidContext(),
            db = get(),
            onShelfPersisted = { key, items, fetchedAtMs ->
                val info = get<SourceManager>().infos.value.firstOrNull { it.id == key.sourceId }
                if (info != null) {
                    get<app.yomu.data.recommendations.CandidatePoolIngestor>().ingest(
                        source = info,
                        items = items,
                        origin = app.yomu.data.recommendations.CandidatePoolIngestor.ORIGIN_HUB,
                        contextId = key.configFingerprint,
                        nowMs = fetchedAtMs,
                    )
                }
            },
        )
    }
    single { app.yomu.data.recommendations.CandidatePoolIngestor(get(), get()) }
    single<app.yomu.domain.recommendations.DescriptionEmbedder> {
        app.yomu.domain.recommendations.NoOpDescriptionEmbedder
    }
    single {
        app.yomu.data.recommendations.RecommendationsRepositoryImpl(
            db = get(),
            settings = get(),
            sources = get(),
            catalog = get(),
            network = getOrNull(),
            ingestor = get(),
            embedder = get(),
        )
    } bind app.yomu.domain.recommendations.RecommendationsRepository::class
    single { MetadataRepository(get(), get(), { get<NetworkClients>().client }, db = get()) } bind app.yomu.data.catalog.TrackerPageSource::class
    single { DownloadRepository(androidContext(), get(), get(), get(), get(), get(), get()) }
    single { DownloadOverview(get(), get(), get(), get(), get()) }
    single<Mutex>(named("backupPublication")) { Mutex() }
    single { BackupManager(androidContext(), get(), get(), get(named("backupPublication"))) { get() } }
    single {
        val sources = get<SourceManager>()
        app.yomu.data.backup.KotatsuImporter(
            db = get(),
            resolveSource = { name, url -> app.yomu.data.backup.resolveKotatsuSourceId(sources, name, url) },
            contentOf = { id -> sources.get(id)?.content },
        )
    }
    single {
        val sources = get<SourceManager>()
        app.yomu.data.backup.KotatsuExporter(get(), sourceNameOf = { id -> sources.get(id)?.name })
    }
    single {
        app.yomu.data.backup.AppFolderOAuth(get(), { get<NetworkClients>().client }, getOrNull() ?: app.yomu.data.backup.AppFolderOAuthConfig())
    }
    single { SyncManager(androidContext(), get(), get(), get(), get(), get(named("backupPublication")), get()) }
    single {
        val sources = get<SourceManager>()
        MihonImporter(get(), installedSource = { id -> sources.get(id)?.name }, contentOf = { id -> sources.get(id)?.content })
    }
    single { MihonExporter(get(), get()) }
    single { TrackerStore(androidContext()) }
    // TrackerKeys come from the app module (its BuildConfig). Created lazily; reading a chapter attaches via CatalogRepository.
    single {
        TrackerManager(androidContext(), get(), get(), get(), get(), get())
    }
    single { app.yomu.data.tracking.TrackerSynchronizer(get(), get()) }
    single { OcrService(get()) }
    single { PdfAnnotationStore(androidContext(), get(), get()) }
    single { WorkScheduler(androidContext(), get(), get()) }
}
