package app.yomu.feature.catalog

import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Parameters of [SourceBrowseViewModel]; [tab] is a [BrowseTab] name to open with. */
data class BrowseArgs(val sourceId: Long, val query: String? = null, val navUrl: String? = null, val navTitle: String? = null, val tab: String? = null)

/** Parameters of [GlobalSearchViewModel]; [migrateFrom] switches it to migration mode. */
data class SearchArgs(val query: String? = null, val migrateFrom: Long? = null, val tags: List<String> = emptyList())

/** Resolve the home tab model without contacting sources until the tab is opened. */
object PrepareCatalogFromDisk

val catalogModule = module {
    viewModel { CatalogHomeViewModel(androidContext(), get(), get(), get(), get(), get()) }
    viewModel { UpdatesViewModel(androidContext(), get(), get()) }
    viewModel { params ->
        CatalogSmartFeedViewModel(
            androidContext(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            hubFeedCache = getOrNull(),
            startInSourceScope = params.getOrNull<Boolean>() ?: false,
            prepareFromDisk = params.getOrNull<PrepareCatalogFromDisk>() != null,
        )
    }
    viewModel { DiscoverViewModel(get(), get(), get(), get(), get()) }
    viewModel { RecommendationsViewModel(get(), get(), get(), getOrNull()) }
    viewModel { (args: BrowseArgs) -> SourceBrowseViewModel(args.sourceId, args.query, args.navUrl, args.navTitle, args.tab, androidContext(), get(), get(), get()) }
    viewModel { (args: SearchArgs) -> GlobalSearchViewModel(args.query, args.migrateFrom, get(), get(), get(), get(), args.tags) }
    viewModel { (entryId: Long) -> TitleViewModel(entryId, get(), get(), get(), get(), get(), get(), get(), get(), get(), getOrNull(), getOrNull()) }
    // C3: the public page of a tracker title; the route passes the service id and the tracker's own title id.
    viewModel { (service: Int, remoteId: Long) ->
        TrackerTitleViewModel(
            app.yomu.domain.tracking.TrackService.of(service) ?: app.yomu.domain.tracking.TrackService.ANILIST,
            remoteId,
            get(),
        )
    }
    single { ExtensionUpdates(get(), get()) }
    viewModel { ExtensionsViewModel(androidContext(), get(), get(), get(), getOrNull(), get(), getOrNull()) }
    viewModel { SourceConnectionViewModel(androidContext(), get(), get(), get(), get(), get(), get()) }
    viewModel { UpcomingViewModel(androidContext(), get(), get()) }
}
