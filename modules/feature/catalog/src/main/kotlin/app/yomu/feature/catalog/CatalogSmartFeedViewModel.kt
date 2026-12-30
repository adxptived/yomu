package app.yomu.feature.catalog

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.cachedIn
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.runCatchingApp
import app.yomu.core.datastore.CatalogSearchPreset
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.stateIn
import app.yomu.core.network.DataSaver
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.catalog.CatalogRepository.BrowseMode
import app.yomu.data.catalog.GlobalSearchResult
import app.yomu.data.catalog.HistoryEntry
import app.yomu.data.catalog.HubFeedCache
import app.yomu.data.catalog.HubShelfKey
import app.yomu.data.catalog.HubShowcaseKey
import app.yomu.data.catalog.MetadataRepository
import app.yomu.data.catalog.SearchTagItem
import app.yomu.data.catalog.SearchTagSnapshot
import app.yomu.data.download.DownloadRepository
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.ExtensionStatus
import app.yomu.data.source.RemoveSourceResult
import app.yomu.data.source.RemovedBuiltInSource
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.SourceManager
import app.yomu.data.work.UpdateWorker
import app.yomu.domain.catalog.CatalogSearchScope
import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.catalog.NaturalOrder
import app.yomu.domain.catalog.SearchTagsLayout
import app.yomu.domain.catalog.SourceGroupInput
import app.yomu.domain.catalog.SourceGrouping
import app.yomu.domain.catalog.SourceListFilter
import app.yomu.domain.catalog.SourceSortMode
import app.yomu.domain.catalog.SourceViewLayout
import app.yomu.domain.catalog.SourcesListLayout
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ContentType
import app.yomu.source.CatalogSource
import app.yomu.source.FilterList
import app.yomu.source.HttpSource
import app.yomu.source.ItemsPage
import app.yomu.source.ProbeResult
import app.yomu.source.SItem
import app.yomu.source.SourceCapabilities
import app.yomu.source.SourceContent
import app.yomu.source.Status
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Collections
import java.util.Locale
import java.util.Random
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/** Deduplicated source group binding [SourceInfo] instances for UI rendering and language switching. */
data class GroupedSource(
    val groupKey: String,
    val title: String,
    val active: SourceInfo,
    val variants: List<SourceInfo>,
    val pinned: Boolean,
    val isNsfw: Boolean,
    val lastUsedAt: Long,
)

/** Top-level mode of the unified catalog hub. */
sealed interface CatalogMode {
    data object Discover : CatalogMode
    data class SourceScope(
        val groupKey: String,
        val sourceId: Long,
        val activeLanguage: String,
    ) : CatalogMode
}

/** Modal sheet currently presented over [CatalogSmartFeedScreen]. */
sealed interface CatalogSheet {
    data object None : CatalogSheet
    data object SourcesManager : CatalogSheet
    data object SourceFilters : CatalogSheet
    data object RecentHistory : CatalogSheet
    data object Updates : CatalogSheet
}

/** One-shot UI side effects specific to Smart Feed navigation/pickers. */
sealed interface SmartFeedSideEffect {
    data object PickLocalFolder : SmartFeedSideEffect
}

/** Paging stream holder with a stable emission key for Compose `key(slot.key)`. */
data class SourceFeedSlot(
    val key: Int,
    val sourceId: Long,
    val flow: Flow<PagingData<SItem>>,
    val locallyFiltered: Boolean = false,
)

/** One enabled source feed preview rendered on the Source Hub tab. */
data class SourceFeedSection(
    val group: GroupedSource,
    val source: SourceInfo,
    val browseTab: BrowseTab,
    val items: List<SItem>,
    val loading: Boolean,
    val error: Throwable? = null,
    val fromCache: Boolean = false,
)

/** Optional background metadata enrichment attached to a Hero Carousel item. */
data class HeroEnrichment(
    val year: Int? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
)

/** Featured carousel slide built strictly from active [CatalogSource] items. */
data class HeroSlide(
    val source: SourceInfo,
    val group: GroupedSource,
    val item: SItem,
    val enrichment: HeroEnrichment? = null,
    val browseTab: BrowseTab = BrowseTab.POPULAR,
)

private data class ShelfKey(val sourceId: Long, val tab: BrowseTab)

private fun GroupedSource.shelfKeys() = buildList {
    if (active.capabilities.popular) add(ShelfKey(active.id, BrowseTab.POPULAR))
    if (active.capabilities.latest) add(ShelfKey(active.id, BrowseTab.LATEST))
}

private data class HubCacheEntry(
    val items: List<SItem>,
    val browseTab: BrowseTab,
    val fetchedAtMs: Long,
    val error: Throwable? = null,
    val fromCache: Boolean = false,
)

private data class SubmittedGlobalSearch(
    val query: String = "",
    val genres: Set<String> = emptySet(),
    val nonce: Int = 0,
)

private data class SearchExecutionSpec(
    val enabled: Boolean,
    val query: String,
    val genres: List<String>,
    val languages: Set<String>,
    val formats: SearchFormats,
    val nonce: Int,
)

/** Unified immutable UI state of the Smart Feed + Source Scope catalog hub. */
data class CatalogSmartFeedUiState(
    val mode: CatalogMode = CatalogMode.Discover,
    val ready: Boolean = false,
    val searchQuery: String = "",
    val searchScope: CatalogSearchScope = CatalogSearchScope.GLOBAL,
    val searchActive: Boolean = false,
    val searchGenres: Set<String> = emptySet(),
    val recentQueries: List<String> = emptyList(),
    val railSources: List<GroupedSource> = emptyList(),
    val allGroups: List<GroupedSource> = emptyList(),
    val excludedGroupsCount: Int = 0,
    val showingExcludedGroups: Boolean = false,
    val hideNsfwInFeed: Boolean = false,
    val allowAdultSearch: Boolean = false,
    val continueItem: HistoryEntry? = null,
    val unreadUpdatesCount: Int = 0,
    val isCheckingUpdates: Boolean = false,
    val activeSource: SourceInfo? = null,
    val activeGroup: GroupedSource? = null,
    val sourceBrowseMode: BrowseTab = BrowseTab.POPULAR,
    val sourceCapabilities: SourceCapabilities? = null,
    val sourceSchema: SourceFilterSchema? = null,
    val filtersLoading: Boolean = false,
    val filtersPausedForSearch: Boolean = false,
    val draftVersion: Int = 0,
    val draftEpoch: Int = 0,
    val filterTemplates: List<FilterTemplate> = emptyList(),
    val viewLayout: SourceViewLayout = SourceViewLayout.GRID_3,
    val activeSheet: CatalogSheet = CatalogSheet.None,
    val isIncognito: Boolean = false,
    val isOnlineLibraryEmpty: Boolean = false,
    val isOnline: Boolean = true,
    val extensionUpdates: Int = 0,
    val initialScrollIndex: Int = 0,
    val initialScrollOffset: Int = 0,
)

/** Every cached paging stream keeps its own filters, even after another source opens. */
internal class SourcePagerFilters {
    var applied = FilterList()
    var defaults = FilterList()
    val ready = CompletableDeferred<Unit>()

    fun forQuery(query: String, caps: SourceCapabilities): FilterList =
        if (!caps.combinedSearchAndFilters && query.isNotBlank()) defaults.deepCopy() else applied.deepCopy()
}

private data class CachedPaging(
    val key: Int,
    val flow: Flow<PagingData<SItem>>,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class CatalogSmartFeedViewModel(
    private val context: Context,
    private val sources: SourceManager,
    private val catalog: CatalogRepository,
    private val metadata: MetadataRepository,
    private val settings: AppSettings,
    private val downloads: DownloadRepository,
    private val extensions: ExtensionManager,
    private val network: NetworkMonitor,
    private val clockMs: () -> Long = System::currentTimeMillis,
    private val hubFeedCache: HubFeedCache? = null,
    private val startInSourceScope: Boolean = false,
    prepareFromDisk: Boolean = false,
) : ViewModel() {
    private val firstHubVisit = CompletableDeferred<Unit>().apply {
        if (!prepareFromDisk) complete(Unit)
    }


    private val _events = Channel<CatalogEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private val _sideEffects = Channel<SmartFeedSideEffect>(Channel.BUFFERED)
    val sideEffects = _sideEffects.receiveAsFlow()

    private val _mode = MutableStateFlow<CatalogMode>(CatalogMode.Discover)
    private val _searchQuery = MutableStateFlow("")
    private val _searchScope = MutableStateFlow(CatalogSearchScope.GLOBAL)
    private val _searchActive = MutableStateFlow(false)
    private val _searchGenres = MutableStateFlow<Set<String>>(emptySet())
    private val _activeSheet = MutableStateFlow<CatalogSheet>(CatalogSheet.None)
    private val _isCheckingUpdates = MutableStateFlow(false)

    private val _sourceBrowseMode = MutableStateFlow(BrowseTab.POPULAR)
    private val _sourceCapabilities = MutableStateFlow<SourceCapabilities?>(null)
    private val _sourceSchema = MutableStateFlow<SourceFilterSchema?>(null)
    private val _filtersLoading = MutableStateFlow(false)
    private val _filtersPausedForSearch = MutableStateFlow(false)
    private val _draftFilters = MutableStateFlow(FilterList())
    val draftFilters: StateFlow<FilterList> = _draftFilters.asStateFlow()
    private val _draftVersion = MutableStateFlow(0)
    private val _draftEpoch = MutableStateFlow(0)
    private val _filterTemplates = MutableStateFlow<List<FilterTemplate>>(emptyList())
    private val _initialScroll = MutableStateFlow(0 to 0)

    private val _activeSourceFeed = MutableStateFlow<SourceFeedSlot?>(null)
    val sourceFeed: StateFlow<SourceFeedSlot?> = _activeSourceFeed.asStateFlow()

    private val contextCache = SourceContextCache<CachedPaging>(SourceContextCache.DEFAULT_MAX_ENTRIES)
    private val fileWrites = Dispatchers.IO.limitedParallelism(1)
    private var pagerFilters = SourcePagerFilters().apply { ready.complete(Unit) }
    private var appliedFilters: FilterList
        get() = pagerFilters.applied
        set(value) { pagerFilters.applied = value }
    private var filterDefaults: FilterList
        get() = pagerFilters.defaults
        set(value) { pagerFilters.defaults = value }
    private val filtersReady get() = pagerFilters.ready
    private var filterJob: Job? = null
    private var filterRun = 0
    private var feedCounter = 0
    private var committedSourceSearch = ""

    /** Source list management state for [SourcesManagerContent]. */
    val sourceQuery = MutableStateFlow("")
    private val includeExcludedSources = MutableStateFlow(false)
    private val _refreshingSources = MutableStateFlow(false)
    val refreshingSources: StateFlow<Boolean> = _refreshingSources.asStateFlow()
    private val _checkingSources = MutableStateFlow<Set<Long>>(emptySet())
    val checkingSources: StateFlow<Set<Long>> = _checkingSources.asStateFlow()

    val sourceFilter: StateFlow<SourceListFilter> = settings.catalogSourceFilter.stateIn(viewModelScope)
    val sourceSort: StateFlow<SourceSortMode> = settings.sourceSort.stateIn(viewModelScope)
    val sourceGrid: StateFlow<Boolean> = settings.catalogSourcesGrid.stateIn(viewModelScope)
    val sourcesLayout: StateFlow<SourcesListLayout> = settings.catalogSourcesLayout.stateIn(viewModelScope)
    internal val tagFavorites = TagFavorites(settings, viewModelScope)
    val searchTagsLayout: StateFlow<SearchTagsLayout> = settings.catalogSearchTagsLayout.stateIn(viewModelScope)
    val health: StateFlow<Map<Long, SourceHealth>> = catalog.health

    private val catalogLanguagesFlow = combine(
        settings.catalogLanguages.flow,
        sources.infos,
    ) { stored, list ->
        SourceManager.effectiveLanguages(stored, list.map { it.lang })
    }
    val languages: StateFlow<Set<String>> = catalogLanguagesFlow
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, setOf(SourceManager.ALL_LANGUAGES))

    val allLanguages: StateFlow<List<String>> = sources.infos
        .map { infos ->
            val device = Locale.getDefault().language
            infos.map { it.lang }
                .distinct()
                .filter { it.isNotBlank() && it != "all" }
                .sortedWith(
                    compareBy<String>(
                        { l ->
                            when {
                                l == device || l.startsWith("$device-") -> 0
                                l == "en" -> 1
                                l == "multi" -> 3
                                else -> 2
                            }
                        },
                        { l -> languageName(l).lowercase() },
                    ),
                )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val languageCounts: StateFlow<Map<String, Int>> = sources.infos
        .map { infos -> infos.groupingBy { it.lang }.eachCount() }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyMap())

    val installedAdultSourcesHidden: StateFlow<Boolean> = combine(
        settings.contentPreference.flow,
        extensions.installed,
    ) { preference, installed ->
        !preference.allows(adult = true) && installed.any { it.status == ExtensionStatus.LOADED && it.isNsfw }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, false)

    val updates: StateFlow<List<HistoryEntry>> = catalog.observeUpdates()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val history: StateFlow<List<HistoryEntry>> = catalog.observeHistory()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val favorites: StateFlow<List<CatalogEntry>> = catalog.homeFavorites
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val knownEntriesById: StateFlow<Map<Long, CatalogEntry>> = combine(
        favorites,
        catalog.observeRecentItems(HISTORY_ENTRY_LOOKUP_LIMIT).onStart { emit(emptyList()) },
    ) { favs, recent ->
        buildMap {
            recent.forEach { put(it.id, it) }
            favs.forEach { put(it.id, it) }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val searchSources = sources.infos
    val concealAdultTags = settings.concealAdultSearchTags.flow
    fun setConcealAdultTags(value: Boolean) = viewModelScope.launch(ScreenErrors) {
        settings.concealAdultSearchTags.set(value)
    }

    val localKnownGenres = combine(knownEntriesById, sources.infos) { entries, infos ->
        val generalIds = infos.filterNot { it.isNsfw }.mapTo(hashSetOf()) { it.id }
        entries.values.flatMap { entry ->
            entry.genres.map { SearchTagItem(it, adult = entry.sourceId !in generalIds) }
        }.distinct()
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    private val newCount: StateFlow<Int> = catalog.observeNewCount()
        .stateIn(viewModelScope, SharingStarted.Lazily, 0)
    internal val extensionStores = extensions.stores
    internal val pendingExtensions = extensions.updates
        .map { updates -> updates.filter { it.installed.status != ExtensionStatus.UNTRUSTED } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    private val extensionUpdatesFlow: StateFlow<Int> = pendingExtensions
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.Lazily, 0)

    private val sourceListLoaded = MutableStateFlow(false)
    val localConfigured: Boolean get() = sources.local.isConfigured

    private val unstableIds = catalog.health
        .map { map -> map.filterValues { it.unstable }.keys }
        .distinctUntilChanged()

    private val snapshotSources = MutableStateFlow<List<SourceInfo>>(emptyList())
    private val allUnfilteredGroups: StateFlow<List<GroupedSource>> = combine(
        sources.infos,
        snapshotSources,
        settings.catalogGroupLanguages.flow,
    ) { liveInfos, cachedInfos, preferredLangs ->
        val effective = liveInfos.ifEmpty { cachedInfos }
        groupSourceInfos(effective, preferredLangs)
    }
        .onEach { if (sources.infos.value.isNotEmpty() || snapshotSources.value.isNotEmpty()) sourceListLoaded.value = true }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private data class ManagerQuerySpec(
        val query: String,
        val includeExcluded: Boolean,
        val filter: SourceListFilter,
        val sort: SourceSortMode,
        val unstable: Set<Long>,
    )

    private val managerQuerySpec = combine(
        sourceQuery.debounce { if (it.isEmpty()) 0L else 150L },
        includeExcludedSources,
        settings.catalogSourceFilter.flow,
        settings.sourceSort.flow,
        unstableIds,
    ) { q, include, filter, sort, unstable ->
        ManagerQuerySpec(q, include, filter, sort, unstable)
    }

    private data class ManagerGroupListing(
        val groups: List<GroupedSource> = emptyList(),
        val excludedCount: Int = 0,
        val showingExcluded: Boolean = false,
    )

    private val managerListing: StateFlow<ManagerGroupListing> = combine(
        sources.infos,
        catalogLanguagesFlow,
        settings.catalogGroupLanguages.flow,
        managerQuerySpec,
    ) { infos, langs, preferredLangs, spec ->
        val tokens = spec.query.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
        val matches = if (tokens.isEmpty()) {
            infos
        } else {
            infos.filter { s ->
                tokens.all { word ->
                    s.name.contains(word, ignoreCase = true) ||
                        s.extensionName?.contains(word, ignoreCase = true) == true ||
                        s.webUrl?.contains(word, ignoreCase = true) == true ||
                        s.lang.equals(word, ignoreCase = true) ||
                        languageName(s.lang).contains(word, ignoreCase = true)
                }
            }
        }
        val visible = matches.filter { s ->
            sources.isShown(s, langs) &&
                spec.filter.matches(
                    s.content.name,
                    s.kind.name,
                    s.pinned,
                    s.enabled,
                    s.isNsfw,
                    s.id in spec.unstable,
                    s.hidden,
                )
        }
        val matchedGroups = groupSourceInfos(matches, preferredLangs)
        val visibleGroups = groupSourceInfos(visible, preferredLangs)
        val comparator = groupedSourceComparator(spec.sort)
        val chosen = (if (spec.includeExcluded) matchedGroups else visibleGroups).sortedWith(comparator)
        ManagerGroupListing(
            groups = chosen,
            excludedCount = (matchedGroups.size - visibleGroups.size).coerceAtLeast(0),
            showingExcluded = spec.includeExcluded,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, ManagerGroupListing())

    private data class PreferencesSnapshot(
        val contentPreference: ContentPreference = ContentPreference.SAFE,
        val hideNsfwInFeed: Boolean = false,
        val isIncognito: Boolean = false,
        val recentQueries: List<String> = emptyList(),
        val viewLayout: SourceViewLayout = SourceViewLayout.GRID_3,
    )

    private val prefsSnapshot = combine(
        settings.contentPreference.flow,
        settings.hideNsfwInCatalogFeed.flow,
        settings.incognito.flow,
        settings.sourceSearchHistory.flow,
        settings.catalogSourceViewLayout.flow,
    ) { contentPref, hideNsfw, incognito, recent, layout ->
        PreferencesSnapshot(contentPref, hideNsfw, incognito, recent, layout)
    }

    private val railSourcesFlow: StateFlow<List<GroupedSource>> = combine(
        allUnfilteredGroups,
        catalogLanguagesFlow,
        prefsSnapshot,
        _mode,
    ) { groups, langs, prefs, mode ->
        val hideNsfw = prefs.contentPreference == ContentPreference.SAFE || prefs.hideNsfwInFeed
        val eligible = groups.filter { group ->
            val s = group.active
            s.enabled && !s.hidden && (!hideNsfw || !group.isNsfw) &&
                (s.kind != SourceInfo.Kind.LOCAL || sources.local.isConfigured)
        }
        val pinned = eligible.filter { it.pinned }
        val baseRail = if (pinned.isNotEmpty()) {
            pinned.sortedWith(
                compareByDescending<GroupedSource> { it.lastUsedAt }
                    .thenBy(NaturalOrder) { it.title },
            )
        } else {
            eligible.filter { group -> sources.isShown(group.active, langs) }
                .sortedWith(
                    compareByDescending<GroupedSource> { it.lastUsedAt }
                        .thenBy(NaturalOrder) { it.title },
                )
                .take(FALLBACK_RAIL_LIMIT)
        }
        val activeKey = (mode as? CatalogMode.SourceScope)?.groupKey
        val activeGroup = activeKey?.let { key -> groups.firstOrNull { it.groupKey == key } }
        if (activeGroup != null && baseRail.none { it.groupKey == activeGroup.groupKey }) {
            listOf(activeGroup) + baseRail
        } else {
            baseRail
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private data class FeedHeaderSnapshot(
        val ready: Boolean = false,
        val rail: List<GroupedSource> = emptyList(),
        val listing: ManagerGroupListing = ManagerGroupListing(),
        val continueItem: HistoryEntry? = null,
        val unreadUpdates: Int = 0,
        val checkingUpdates: Boolean = false,
        val onlineLibraryEmpty: Boolean = true,
        val extUpdates: Int = 0,
    )

    private val feedHeaderPart1 = combine(
        combine(sources.ready, sourceListLoaded) { r, l -> r && l },
        railSourcesFlow,
        managerListing,
        history,
    ) { ready, rail, listing, hist ->
        Triple(ready, rail to listing, hist.firstOrNull())
    }

    private val feedHeaderPart2 = combine(
        newCount,
        _isCheckingUpdates,
        favorites,
        extensionUpdatesFlow,
    ) { unread, checking, favs, extUp ->
        Triple(unread to checking, favs.isEmpty(), extUp)
    }

    private val feedHeaderSnapshot = combine(feedHeaderPart1, feedHeaderPart2) { p1, p2 ->
        FeedHeaderSnapshot(
            ready = p1.first,
            rail = p1.second.first,
            listing = p1.second.second,
            continueItem = p1.third,
            unreadUpdates = p2.first.first,
            checkingUpdates = p2.first.second,
            onlineLibraryEmpty = p2.second,
            extUpdates = p2.third,
        )
    }

    private data class SearchUiSlice(
        val query: String = "",
        val scope: CatalogSearchScope = CatalogSearchScope.GLOBAL,
        val active: Boolean = false,
        val genres: Set<String> = emptySet(),
    )

    private val searchUiSlice = combine(_searchQuery, _searchScope, _searchActive, _searchGenres) { q, scope, active, genres ->
        SearchUiSlice(q, scope, active, genres)
    }

    private data class ScopeUiSlice(
        val browseMode: BrowseTab = BrowseTab.POPULAR,
        val capabilities: SourceCapabilities? = null,
        val schema: SourceFilterSchema? = null,
        val filtersLoading: Boolean = false,
        val pausedForSearch: Boolean = false,
        val draftVersion: Int = 0,
        val draftEpoch: Int = 0,
        val templates: List<FilterTemplate> = emptyList(),
        val scroll: Pair<Int, Int> = 0 to 0,
    )

    private val scopeUiPart1 = combine(
        _sourceBrowseMode,
        _sourceCapabilities,
        _sourceSchema,
        _filtersLoading,
        _filtersPausedForSearch,
    ) { browse, caps, schema, loading, paused ->
        Triple(browse to caps, schema, loading to paused)
    }

    private val scopeUiPart2 = combine(
        _draftVersion,
        _draftEpoch,
        _filterTemplates,
        _initialScroll,
    ) { ver, ep, tmpl, scroll ->
        Triple(ver to ep, tmpl, scroll)
    }

    private val scopeUiSlice = combine(scopeUiPart1, scopeUiPart2) { p1, p2 ->
        ScopeUiSlice(
            browseMode = p1.first.first,
            capabilities = p1.first.second,
            schema = p1.second,
            filtersLoading = p1.third.first,
            pausedForSearch = p1.third.second,
            draftVersion = p2.first.first,
            draftEpoch = p2.first.second,
            templates = p2.second,
            scroll = p2.third,
        )
    }

    private val systemSlice = combine(
        _mode,
        searchUiSlice,
        prefsSnapshot,
        _activeSheet,
        network.online,
    ) { mode, search, prefs, sheet, online ->
        Triple(mode to search, prefs, sheet to online)
    }

    val uiState: StateFlow<CatalogSmartFeedUiState> = combine(
        systemSlice,
        feedHeaderSnapshot,
        scopeUiSlice,
        allUnfilteredGroups,
    ) { sys, header, scope, unfilteredGroups ->
        val mode = sys.first.first
        val search = sys.first.second
        val prefs = sys.second
        val sheet = sys.third.first
        val online = sys.third.second
        val sourceScope = mode as? CatalogMode.SourceScope
        val activeGroup = sourceScope?.let { s -> unfilteredGroups.firstOrNull { it.groupKey == s.groupKey } }
        val activeSource = sourceScope?.let { s ->
            activeGroup?.variants?.firstOrNull { it.id == s.sourceId } ?: activeGroup?.active
        }
        val hideNsfwEffective = prefs.contentPreference == ContentPreference.SAFE || prefs.hideNsfwInFeed

        CatalogSmartFeedUiState(
            mode = mode,
            ready = header.ready,
            searchQuery = search.query,
            searchScope = search.scope,
            searchActive = search.active,
            searchGenres = search.genres,
            recentQueries = if (prefs.isIncognito) emptyList() else prefs.recentQueries,
            railSources = header.rail,
            allGroups = header.listing.groups,
            excludedGroupsCount = header.listing.excludedCount,
            showingExcludedGroups = header.listing.showingExcluded,
            hideNsfwInFeed = hideNsfwEffective,
            allowAdultSearch = prefs.contentPreference != ContentPreference.SAFE,
            continueItem = if (prefs.isIncognito) null else header.continueItem,
            unreadUpdatesCount = header.unreadUpdates,
            isCheckingUpdates = header.checkingUpdates,
            activeSource = activeSource,
            activeGroup = activeGroup,
            sourceBrowseMode = scope.browseMode,
            sourceCapabilities = scope.capabilities,
            sourceSchema = scope.schema,
            filtersLoading = scope.filtersLoading,
            filtersPausedForSearch = scope.pausedForSearch,
            draftVersion = scope.draftVersion,
            draftEpoch = scope.draftEpoch,
            filterTemplates = scope.templates,
            viewLayout = prefs.viewLayout,
            activeSheet = sheet,
            isIncognito = prefs.isIncognito,
            isOnlineLibraryEmpty = header.onlineLibraryEmpty,
            isOnline = online,
            extensionUpdates = header.extUpdates,
            initialScrollIndex = scope.scroll.first,
            initialScrollOffset = scope.scroll.second,
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, CatalogSmartFeedUiState())

    /** Favorite item URLs in the currently active source (for badge toggle state). */
    val inLibraryForActiveSource: StateFlow<Set<String>> = combine(favorites, _mode) { favs, mode ->
        val sourceId = (mode as? CatalogMode.SourceScope)?.sourceId ?: return@combine emptySet()
        favs.filter { it.sourceId == sourceId }.map { it.url }.toSet()
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptySet())

    /** Cached entries previously saved/visited for the active source (offline/error fallback). */
    val cachedForActiveSource: StateFlow<List<CatalogEntry>> = _mode
        .flatMapLatest { mode ->
            when (mode) {
                CatalogMode.Discover -> flowOf(emptyList())
                is CatalogMode.SourceScope -> catalog.observeBySource(mode.sourceId, MAX_CACHED_SOURCE_ITEMS)
                    .onStart { emit(emptyList()) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Favorite entry URLs grouped by source ID for cards and radial menu actions. */
    val favoriteUrlsBySource: StateFlow<Map<Long, Set<String>>> = favorites
        .map { favs -> favs.groupBy({ it.sourceId }, { it.url }).mapValues { (_, urls) -> urls.toSet() } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyMap())

    // region Source Hub + Omnisearch

    private val _hubContentFilter = MutableStateFlow<SourceContent?>(null)
    val hubContentFilter: StateFlow<SourceContent?> = _hubContentFilter.asStateFlow()
    private val _hubRefreshing = MutableStateFlow(false)
    val hubRefreshing: StateFlow<Boolean> = _hubRefreshing.asStateFlow()
    private data class HubReloadRequest(val nonce: Int = 0, val force: Boolean = false)

    private val hubSectionCache = ConcurrentHashMap<ShelfKey, HubCacheEntry>()
    private val hubSectionCacheVersion = MutableStateFlow(0)
    private val hubReloadNonce = MutableStateFlow(HubReloadRequest())
    private val hubLoadSemaphore = Semaphore(HUB_LOAD_CONCURRENCY)
    private val hubLoadJobs = ConcurrentHashMap<ShelfKey, Job>()

    private val heroEnrichmentCache = ConcurrentHashMap<String, HeroEnrichment>()
    private val heroEnrichmentAttempted = ConcurrentHashMap.newKeySet<String>()
    private val heroEnrichmentVersion = MutableStateFlow(0)
    private val heroEnrichSemaphore = Semaphore(2)
    private val heroRotationSeed = MutableStateFlow(clockMs() / HERO_ROTATION_WINDOW_MS)
    internal val showcaseGeneration get() = heroRotationSeed.value
    @Volatile
    private var lastRotationBucket = clockMs() / HERO_ROTATION_WINDOW_MS
    private val recentlyShownHeroKeys = AtomicReference<List<String>>(emptyList())
    private val persistedHeroKeys = AtomicReference<List<String>>(emptyList())

    private val eligibleHubGroups: StateFlow<List<GroupedSource>> = combine(
        allUnfilteredGroups,
        catalogLanguagesFlow,
        prefsSnapshot,
        settings.preferredContentTypes.flow,
    ) { groups, langs, prefs, preferredTypes ->
        val hideNsfw = prefs.contentPreference == ContentPreference.SAFE || prefs.hideNsfwInFeed
        groups.filter { group ->
            val s = group.active
            s.enabled && !s.hidden &&
                !sources.isTemporarilyHiddenFromHub(s.id) &&
                (!hideNsfw || !group.isNsfw) &&
                (s.kind != SourceInfo.Kind.LOCAL || sources.local.isConfigured) &&
                (s.pinned || sources.isShown(s, langs)) &&
                (s.capabilities.popular || s.capabilities.latest)
        }.sortedWith(hubGroupComparator(preferredTypes))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val availableHubTypes: StateFlow<List<SourceContent>> = eligibleHubGroups
        .map { groups ->
            val present = groups.mapTo(HashSet()) { it.active.content }
            SourceContent.entries.filter { it in present }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val hubTargetGroups: StateFlow<List<GroupedSource>> = combine(
        eligibleHubGroups,
        _hubContentFilter,
        availableHubTypes,
    ) { groups, filter, available ->
        val effectiveFilter = filter?.takeIf { it in available }
        groups.filter { effectiveFilter == null || it.active.content == effectiveFilter }
            .take(HUB_MAX_SECTIONS)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val sourceHubSections: StateFlow<List<SourceFeedSection>> = combine(
        hubTargetGroups,
        hubSectionCacheVersion.debounce { if (it <= 1) 0L else HUB_SECTION_DEBOUNCE_MS },
    ) { targets, _ ->
        targets.flatMap { group ->
            group.shelfKeys().map { key ->
                val cached = hubSectionCache[key]
                SourceFeedSection(
                    group = group,
                    source = group.active,
                    browseTab = key.tab,
                    items = cached?.items.orEmpty(),
                    loading = cached == null,
                    error = cached?.error,
                    fromCache = cached?.fromCache == true,
                )
            }.distinctBy { section ->
                // Some sources implement both feeds with the same list; show that shelf only once.
                if (section.items.isEmpty()) section.browseTab else section.items.map { it.url }
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private data class HubShowcase(
        val hero: List<HeroSlide> = emptyList(),
        val fresh: List<HeroSlide> = emptyList(),
    )

    private var lastShowcaseSeed: Long = Long.MIN_VALUE
    private var stableShelves: Map<ShelfKey, List<SItem>> = emptyMap()
    @Volatile
    private var stableHero: List<HeroSlide> = emptyList()
    private var stableFresh: List<HeroSlide> = emptyList()

    private val hubShowcase: StateFlow<HubShowcase> = combine(
        sourceHubSections,
        favoriteUrlsBySource,
        heroRotationSeed,
    ) { sections, favs, seed ->
        // Late sources may change the selection. Preserve the opening card until an
        // explicit shuffle/refresh, and drop it immediately if its source or item disappears.
        val populated = sections.filter { it.items.isNotEmpty() }
        val shelves = populated.associate { ShelfKey(it.source.id, it.browseTab) to it.items }
        val rebuild = seed != lastShowcaseSeed || shelves != stableShelves
        val hero = if (rebuild || stableHero.isEmpty()) {
            val first = stableHero.firstOrNull()?.takeIf { seed == lastShowcaseSeed }
            val anchor = first?.let { previous ->
                populated.firstNotNullOfOrNull { section ->
                    if (section.source.id != previous.source.id) return@firstNotNullOfOrNull null
                    section.items.firstOrNull { it.url == previous.item.url }?.let {
                        HeroSlide(section.source, section.group, it, browseTab = section.browseTab)
                    }
                }
            }
            stableShelves = shelves
            lastShowcaseSeed = seed
            val picks = app.yomu.core.common.traceWork("Yomu.catalog.hero") {
                buildHeroSlides(sections, favs, seed, recentlyShownHeroKeys.get().toSet())
            }
            stableHero = if (anchor == null) picks else {
                val rest = picks.filterNot { it.source.id == anchor.source.id && it.item.url == anchor.item.url }
                listOf(anchor) + rest.take(HERO_MAX_SLIDES - 1)
            }
            stableHero
        } else {
            stableHero
        }
        val fresh = if (rebuild || stableFresh.isEmpty()) {
            val built = app.yomu.core.common.traceWork("Yomu.catalog.fresh") { buildFreshReleases(sections, hero) }
            stableFresh = built
            built
        } else if (stableFresh.size == FRESH_SHELF_LIMIT) {
            // Appending and truncating to 14 cannot change a full, stable shelf.
            stableFresh
        } else {
            // Keep existing cards in place and only append genuinely new items at the end (no jumping/reshuffling).
            val latest = buildFreshReleases(sections, hero)
            val seen = stableFresh.mapTo(HashSet()) { heroKey(it.source.id, it.item.url) }
            val appended = latest.filter { heroKey(it.source.id, it.item.url) !in seen }
            if (appended.isNotEmpty()) {
                stableFresh = (stableFresh + appended).take(FRESH_SHELF_LIMIT)
            }
            stableFresh
        }
        HubShowcase(hero, fresh)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, HubShowcase())

    private val heroSlidesBase: Flow<List<HeroSlide>> = hubShowcase.map { it.hero }.distinctUntilChanged()

    val heroSlides: StateFlow<List<HeroSlide>> = combine(
        heroSlidesBase,
        heroEnrichmentVersion,
    ) { slides, _ ->
        slides.map { slide ->
            val enrichment = heroEnrichmentCache[heroKey(slide.source.id, slide.item.url)]
            slide.copy(enrichment = enrichment)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Fresh items from LATEST source feeds, excluding items already featured in [heroSlides]. */
    val freshReleases: StateFlow<List<HeroSlide>> = hubShowcase
        .map { it.fresh }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val debouncedQuery = _searchQuery
        .map { it.trim() }
        .debounce { if (it.isEmpty()) 0L else SEARCH_DEBOUNCE_MS }
        .distinctUntilChanged()

    private val _submittedGlobalSpec = MutableStateFlow(SubmittedGlobalSearch())
    private val _submittedGlobalQuery = MutableStateFlow("")
    val submittedGlobalQuery: StateFlow<String> = _submittedGlobalQuery.asStateFlow()
    private val _submittedGlobalGenres = MutableStateFlow<Set<String>>(emptySet())
    val submittedGlobalGenres: StateFlow<Set<String>> = _submittedGlobalGenres.asStateFlow()
    private val _searchContentFilter = MutableStateFlow(SearchFormats())
    internal val searchContentFilter = _searchContentFilter.asStateFlow()

    private val _enrichedItems = MutableStateFlow<Map<String, SItem>>(emptyMap())
    val enrichedItems: StateFlow<Map<String, SItem>> = _enrichedItems.asStateFlow()
    private val detailEnrichSemaphore = Semaphore(2)
    private val detailEnrichAttempted = Collections.synchronizedSet(HashSet<String>())

    private val globalRetries = MutableStateFlow<Map<Long, GlobalSearchResult>>(emptyMap())
    private val globalRetryJobs = mutableListOf<Job>()

    val instantSourceMatches: StateFlow<List<GroupedSource>> = combine(
        _searchQuery,
        eligibleHubGroups,
        allUnfilteredGroups,
        prefsSnapshot,
        _searchContentFilter,
    ) { q, _, all, prefs, contentFilter ->
        val needle = q.trim()
        if (needle.isEmpty()) return@combine emptyList()
        val hideNsfw = prefs.contentPreference == ContentPreference.SAFE || prefs.hideNsfwInFeed
        all.filter { group ->
            val s = group.active
            s.enabled && !s.hidden &&
                (!hideNsfw || !group.isNsfw) &&
                contentFilter.accepts(s.content) && contentFilter.pins.accepts(group.pinned) &&
                group.matchesSourceQuery(needle)
        }.sortedWith(compareByDescending<GroupedSource> { it.pinned }.thenBy(NaturalOrder) { it.title })
            .take(INSTANT_SOURCE_LIMIT)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    internal fun instantLocalTitleMatches(covers: SearchRule, order: SearchRule): Flow<List<CatalogEntry>> = combine(
        _searchQuery,
        favorites,
        _searchContentFilter,
        _searchGenres,
        searchSources,
    ) { q, favs, contentFilter, genres, infos ->
        val needle = q.trim()
        val genreList = genres.toList()
        val selection = GenreMatcher.Selection(genreList)
        if (needle.isEmpty() && genreList.isEmpty()) return@combine emptyList()
        val pinnedIds = if (contentFilter.pins == SearchRule.OFF) emptySet()
            else infos.filter { it.pinned }.mapTo(hashSetOf()) { it.id }
        val matches = favs.asSequence().filter { entry ->
            covers.accepts(!entry.coverUrl.isNullOrBlank()) &&
                contentFilter.pins.accepts(entry.sourceId in pinnedIds) &&
                contentFilter.accepts(SourceContent.valueOf(entry.type.name)) &&
                (needle.isEmpty() ||
                    entry.title.contains(needle, ignoreCase = true) ||
                    entry.author?.contains(needle, ignoreCase = true) == true) &&
                (genreList.isEmpty() || selection.matches(entry.genres))
        }
        when (order) {
            SearchRule.ON -> matches.sortedBy { it.title.lowercase() }
            SearchRule.INVERSE -> matches.sortedByDescending { it.title.lowercase() }
            SearchRule.OFF -> matches
        }.take(INSTANT_TITLE_LIMIT).toList()
    }.flowOn(Dispatchers.Default)

    val globalSearchResults: StateFlow<List<GlobalSearchResult>> = combine(
        _mode,
        _submittedGlobalSpec,
        _searchScope,
        catalogLanguagesFlow,
        _searchContentFilter,
    ) { mode, submitted, scope, langs, opts ->
        SearchExecutionSpec(
            enabled = mode is CatalogMode.Discover &&
                scope == CatalogSearchScope.GLOBAL &&
                (submitted.query.isNotBlank() || submitted.genres.isNotEmpty()),
            query = submitted.query,
            genres = submitted.genres.toList(),
            languages = langs,
            formats = opts,
            nonce = submitted.nonce,
        )
    }.distinctUntilChanged().flatMapLatest { spec ->
        clearGlobalRetries()
        if (!spec.enabled) {
            flowOf(emptyList())
        } else {
            catalog.globalSearch(
                query = spec.query,
                formats = spec.formats.allowed,
                unpinnedOnly = spec.formats.pins == SearchRule.INVERSE,
                languages = spec.languages,
                pinnedOnly = spec.formats.pins == SearchRule.ON,
                concurrency = GLOBAL_SEARCH_CONCURRENCY,
                fast = true,
                timeoutMs = FAST_SEARCH_TIMEOUT_MS,
                genres = spec.genres,
            )
        }
    }.let { base ->
        combine(base, globalRetries) { list, overrides ->
            list.map { overrides[it.sourceId] ?: it }
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val localHistorySearchResults: StateFlow<List<HistoryEntry>> = combine(
        _mode,
        _searchQuery,
        _searchScope,
        history,
        combine(_searchGenres, knownEntriesById) { g, e -> g to e },
    ) { mode, q, scope, hist, (genres, entriesById) ->
        if (mode !is CatalogMode.Discover || scope != CatalogSearchScope.HISTORY_LIBRARY) return@combine emptyList()
        val needle = q.trim()
        val genreList = genres.toList()
        val selection = GenreMatcher.Selection(genreList)
        hist.filter { item ->
            val entry = entriesById[item.chapter.entryId]
            val textOk = needle.isEmpty() ||
                item.entryTitle.contains(needle, ignoreCase = true) ||
                item.chapter.name.contains(needle, ignoreCase = true) ||
                entry?.author?.contains(needle, ignoreCase = true) == true ||
                entry?.description?.contains(needle, ignoreCase = true) == true ||
                entry?.genres?.any { g -> g.contains(needle, ignoreCase = true) } == true
            val genreOk = genreList.isEmpty() || (entry != null && selection.matches(entry.genres))
            textOk && genreOk
        }.take(HISTORY_SEARCH_LIMIT)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val localLibrarySearchResults: StateFlow<List<CatalogEntry>> = combine(
        _mode,
        _searchQuery,
        _searchScope,
        favorites,
        _searchGenres,
    ) { mode, q, scope, favs, genres ->
        if (mode !is CatalogMode.Discover || scope != CatalogSearchScope.HISTORY_LIBRARY) return@combine emptyList()
        val needle = q.trim()
        val genreList = genres.toList()
        val selection = GenreMatcher.Selection(genreList)
        favs.filter { entry ->
            val textOk = needle.isEmpty() ||
                entry.title.contains(needle, ignoreCase = true) ||
                entry.author?.contains(needle, ignoreCase = true) == true ||
                entry.description?.contains(needle, ignoreCase = true) == true ||
                entry.genres.any { g -> g.contains(needle, ignoreCase = true) }
            val genreOk = genreList.isEmpty() || selection.matches(entry.genres)
            textOk && genreOk
        }.take(HISTORY_SEARCH_LIMIT)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        viewModelScope.launch {
            val incog = runCatching { settings.incognito.get() }.getOrDefault(false)
            if (!incog) {
                val stored = runCatching { settings.catalogHeroRecentKeys.get() }.getOrDefault(emptySet()).toList()
                if (stored.isNotEmpty()) {
                    persistedHeroKeys.set(stored.takeLast(HERO_RECENT_LIMIT))
                    recentlyShownHeroKeys.updateAndGet { cur ->
                        (stored + cur).distinct().takeLast(HERO_RECENT_LIMIT)
                    }
                    // Only bump seed before the first hero snapshot is locked, to avoid a visible post-load jump.
                    if (stableHero.isEmpty()) heroRotationSeed.update { it + 1L }
                }
            }
        }
        viewModelScope.launch {
            firstHubVisit.await()
            var wasOffline = !network.online.value
            network.online.collect { connected ->
                if (connected && wasOffline) {
                    // Retain successful shelves, search and scroll position. Do not
                    // reset the hub or automatically retry authentication errors.
                    hubTargetGroups.value.flatMap { it.shelfKeys() }.forEach { key ->
                        if (hubSectionCache[key]?.error.isConnectivityFailure()) scheduleHubSectionLoad(key)
                    }
                }
                wasOffline = !connected
            }
        }
        if (!startInSourceScope) {
            // Instant frame-1 hydration: load source snapshot and persisted Room shelves in parallel.
            viewModelScope.launch {
                val cache = hubFeedCache ?: return@launch
                val cachedSources = coroutineScope {
                    val snapDeferred = async(Dispatchers.IO) { cache.loadSourceSnapshot() }
                    val hydrateDeferred = async(Dispatchers.IO) { cache.hydrateFromDisk() }
                    val loadedSources = snapDeferred.await()
                    if (loadedSources.isNotEmpty() && sources.infos.value.isEmpty()) {
                        snapshotSources.value = loadedSources
                    }
                    hydrateDeferred.await()
                    loadedSources
                }
                val effectiveSources = sources.infos.value.ifEmpty { cachedSources }
                var hydratedAny = false
                for (info in effectiveSources) {
                    for (tab in listOf(BrowseTab.POPULAR, BrowseTab.LATEST)) {
                        val diskKey = HubShelfKey(info.id, tab.name)
                        val mem = cache.getMemory(diskKey) ?: continue
                        val shelfKey = ShelfKey(info.id, tab)
                        if (hubSectionCache.putIfAbsent(
                                shelfKey,
                                HubCacheEntry(mem.items, tab, mem.fetchedAtMs, error = null, fromCache = mem.fromCache),
                            ) == null
                        ) {
                            hydratedAny = true
                        }
                    }
                }
                if (hydratedAny) hubSectionCacheVersion.update { it + 1 }
            }
            viewModelScope.launch {
                firstHubVisit.await()
                combine(
                    sources.infos,
                    prefsSnapshot,
                    catalogLanguagesFlow,
                    _hubContentFilter,
                ) { infos, prefs, langs, filter ->
                    val hideNsfw = prefs.contentPreference == ContentPreference.SAFE || prefs.hideNsfwInFeed
                    Triple(
                        infos,
                        prefs.isIncognito,
                        HubShowcaseKey(
                            contentPreference = prefs.contentPreference.name,
                            hideNsfwEffective = hideNsfw,
                            languages = langs.sorted(),
                            hubContentFilter = filter?.name,
                        ),
                    )
                }.collect { (infos, incognito, key) ->
                    if (infos.isNotEmpty() && !incognito) {
                        hubFeedCache?.saveSourceSnapshot(key, infos, clockMs(), incognito = false)
                    }
                }
            }
            viewModelScope.launch {
                firstHubVisit.await()
                sources.ready.first { it }
                var lastConsumedForceNonce = -1
                combine(
                    hubTargetGroups.map { list ->
                        list.flatMap { it.shelfKeys() }.sortedBy { if (it.tab == BrowseTab.POPULAR) 0 else 1 }
                    }.distinctUntilChanged(),
                    hubReloadNonce,
                ) { targets, request -> targets to request }
                    .collectLatest { (targets, request) ->
                        val now = clockMs()
                        val effectiveForce = request.force && request.nonce != lastConsumedForceNonce
                        if (effectiveForce) lastConsumedForceNonce = request.nonce
                        val effectiveTtl = if (DataSaver.active || network.isMetered) HUB_CACHE_TTL_MS * 3 else HUB_CACHE_TTL_MS
                        val jobs = targets.mapNotNull { key ->
                            val cached = hubSectionCache[key]
                            val fresh = !effectiveForce &&
                                cached != null && cached.error == null && now - cached.fetchedAtMs < effectiveTtl
                            if (fresh) null else scheduleHubSectionLoad(key, force = effectiveForce)
                        }
                        try {
                            if (jobs.isNotEmpty()) {
                                kotlinx.coroutines.withTimeoutOrNull(1_100L) {
                                    jobs.forEach { it.join() }
                                }
                            }
                        } finally {
                            if (hubReloadNonce.value.nonce == request.nonce) _hubRefreshing.value = false
                        }
                    }
            }
        }
        viewModelScope.launch {
            firstHubVisit.await()
            heroSlidesBase.collect { slides ->
                if (slides.isEmpty()) return@collect
                val incog = runCatching { settings.incognito.get() }.getOrDefault(false)
                if (incog) return@collect
                val keys = slides.map { heroKey(it.source.id, it.item.url) }
                val updated = persistedHeroKeys.updateAndGet { prev ->
                    (prev.filterNot { it in keys } + keys).takeLast(HERO_RECENT_LIMIT)
                }
                runCatching { settings.catalogHeroRecentKeys.set(updated.toSet()) }
            }
        }
        viewModelScope.launch {
            firstHubVisit.await()
            combine(
                heroSlidesBase,
                prefsSnapshot.map { it.isIncognito }.distinctUntilChanged(),
                network.online,
            ) { slides, incognito, online ->
                Triple(slides, incognito, online)
            }.collect { (slides, incognito, online) ->
                if (incognito || !online || DataSaver.active || slides.isEmpty()) return@collect
                slides.forEach { slide ->
                    val key = heroKey(slide.source.id, slide.item.url)
                    if (slide.source.content != SourceContent.MANGA && slide.source.content != SourceContent.NOVEL) return@forEach
                    if (!heroEnrichmentAttempted.add(key)) return@forEach
                    launch(Dispatchers.IO) {
                        val contentType = if (slide.source.content == SourceContent.NOVEL) ContentType.NOVEL else ContentType.MANGA
                        val enrichment = heroEnrichSemaphore.withPermit {
                            fetchHeroEnrichment(slide.item.title, contentType)
                        }
                        if (enrichment != null) {
                            heroEnrichmentCache[key] = enrichment
                            heroEnrichmentVersion.update { it + 1 }
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            debouncedQuery.collect { q ->
                val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return@collect
                if (q != committedSourceSearch) {
                    committedSourceSearch = q
                    rebuildActiveSourcePager(scopeMode.sourceId, q)
                }
            }
        }
    }

    // endregion

    // region Mode & Source Scope switching

    fun selectSource(
        group: GroupedSource,
        overrideSourceId: Long? = null,
        initialQuery: String? = null,
        initialTab: BrowseTab? = null,
    ) {
        val targetInfo = overrideSourceId?.let { id -> group.variants.firstOrNull { it.id == id } } ?: group.active
        if (targetInfo.kind == SourceInfo.Kind.LOCAL && !sources.local.isConfigured) {
            _sideEffects.trySend(SmartFeedSideEffect.PickLocalFolder)
            return
        }
        saveCurrentScopeToCache()
        _activeSheet.value = CatalogSheet.None

        val cached = if (initialQuery == null && initialTab == null) contextCache.get(targetInfo.id) else null
        val source = sources.get(targetInfo.id)
        val caps = source?.let(sources::capabilitiesOf) ?: SourceCapabilities()
        val restoredQuery = initialQuery ?: cached?.searchQuery.orEmpty()
        val restoredBrowse = initialTab ?: cached?.browseMode ?: defaultBrowseMode(caps)
        val scroll = if (cached != null) cached.scrollIndex to cached.scrollOffset else 0 to 0

        committedSourceSearch = restoredQuery.trim()
        _searchQuery.value = restoredQuery
        _searchActive.value = false
        _sourceBrowseMode.value = restoredBrowse
        _sourceCapabilities.value = caps
        _initialScroll.value = scroll
        _mode.value = CatalogMode.SourceScope(group.groupKey, targetInfo.id, targetInfo.lang)

        loadSourceFiltersAndTemplates(targetInfo.id, cached?.savedFiltersJson, restoreSaved = initialTab == null)

        val cachedPaging = cached?.pagingFlow
        if (cachedPaging != null && cached.pagingScope?.isActive == true) {
            _filtersPausedForSearch.value =
                !caps.combinedSearchAndFilters && committedSourceSearch.isNotBlank() && (_sourceSchema.value?.activeCount ?: 0) > 0
            _activeSourceFeed.value = SourceFeedSlot(cachedPaging.key, targetInfo.id, cachedPaging.flow)
        } else {
            rebuildActiveSourcePager(targetInfo.id, committedSourceSearch)
        }
    }

    /** A title or extension can open this screen before the catalog has any subscribers. */
    fun openSourceRoute(sourceId: Long, query: String?, tab: String?): Boolean {
        if (_mode.value is CatalogMode.SourceScope) return true
        hubLoadJobs.values.forEach { it.cancel() }
        hubLoadJobs.clear()
        val info = sources.infos.value.firstOrNull { it.id == sourceId } ?: return false
        if (info.kind == SourceInfo.Kind.LOCAL && !localConfigured) return false
        val group = groupSourceInfos(listOf(info), emptyMap()).firstOrNull() ?: return false
        selectSource(group, sourceId, query, BrowseTab.entries.firstOrNull { it.name == tab })
        return true
    }

    fun selectSourceById(sourceId: Long, initialQuery: String? = null) {
        val group = allUnfilteredGroups.value.firstOrNull { g ->
            g.active.id == sourceId || g.variants.any { it.id == sourceId }
        } ?: return
        selectSource(group, overrideSourceId = sourceId, initialQuery = initialQuery)
    }

    fun returnToDiscover() {
        saveCurrentScopeToCache()
        filterJob?.cancel()
        committedSourceSearch = ""
        _searchQuery.value = ""
        _searchActive.value = false
        _filtersPausedForSearch.value = false
        _sourceSchema.value = null
        _mode.value = CatalogMode.Discover
    }

    fun switchGroupLanguage(groupKey: String, variant: SourceInfo) {
        viewModelScope.launch(ScreenErrors) {
            settings.catalogGroupLanguages.update { it + (groupKey to variant.lang) }
            val currentScope = _mode.value as? CatalogMode.SourceScope ?: return@launch
            if (currentScope.groupKey == groupKey && currentScope.sourceId != variant.id) {
                carryAppliedFiltersTo(variant.id)
                if (_mode.value != currentScope) return@launch
                val group = allUnfilteredGroups.value.firstOrNull { it.groupKey == groupKey } ?: return@launch
                selectSource(group, overrideSourceId = variant.id, initialQuery = _searchQuery.value.takeIf { it.isNotBlank() })
            }
        }
    }

    fun setBrowseMode(tab: BrowseTab) {
        val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return
        if (tab == _sourceBrowseMode.value) return
        _sourceBrowseMode.value = tab
        rebuildActiveSourcePager(scopeMode.sourceId, committedSourceSearch)
    }

    fun setViewLayout(layout: SourceViewLayout) = viewModelScope.launch(ScreenErrors) {
        settings.catalogSourceViewLayout.set(layout)
    }

    fun onSourceScroll(sourceId: Long, index: Int, offset: Int) {
        contextCache.updateScroll(sourceId, index, offset)
    }

    // endregion

    // region Filters & Templates

    fun openFilterSheet() {
        if (_mode.value !is CatalogMode.SourceScope) return
        _draftFilters.value = appliedFilters.deepCopy()
        _draftEpoch.value++
        _draftVersion.value++
        _activeSheet.value = CatalogSheet.SourceFilters
    }

    fun onDraftFilterChanged() {
        _draftVersion.value++
    }

    fun resetDraftFilters() {
        val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return
        filterTask {
            val fresh = freshFilters(scopeMode.sourceId) ?: FilterList()
            filterDefaults = fresh.deepCopy()
            _draftFilters.value = fresh
            _draftEpoch.value++
            _draftVersion.value++
            awaitLoadedFilters(scopeMode.sourceId, fresh, updateApplied = false)
        }
    }

    fun reloadDraftFilters() {
        val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return
        filterTask {
            val next = freshFilters(scopeMode.sourceId) ?: return@filterTask
            val fresh = next.deepCopy()
            val chosen = _draftFilters.value.saveState()
            withContext(Dispatchers.Default) { runCatching { next.restoreState(chosen) } }
            filterDefaults = fresh
            _draftFilters.value = next
            _draftEpoch.value++
            _draftVersion.value++
            awaitLoadedFilters(scopeMode.sourceId, next, updateApplied = false)
        }
    }

    fun applyDraftFilters() {
        val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return
        appliedFilters = _draftFilters.value.deepCopy()
        refreshSchemaAndPersist(scopeMode.sourceId)
        _activeSheet.value = CatalogSheet.None
        rebuildActiveSourcePager(scopeMode.sourceId, committedSourceSearch)
    }

    fun cycleQuickTag(path: List<Int>) {
        val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return
        if (!SourceFilterSchemaMapper.cycleQuickTag(appliedFilters, path)) return
        refreshSchemaAndPersist(scopeMode.sourceId)
        rebuildActiveSourcePager(scopeMode.sourceId, committedSourceSearch)
    }

    fun removeActiveFilter(path: List<Int>) {
        val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return
        if (!SourceFilterState.reset(appliedFilters, filterDefaults, path)) return
        refreshSchemaAndPersist(scopeMode.sourceId)
        rebuildActiveSourcePager(scopeMode.sourceId, committedSourceSearch)
    }

    fun resetAllAppliedFilters() {
        val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return
        appliedFilters = filterDefaults.deepCopy()
        _draftFilters.value = appliedFilters.deepCopy()
        _draftEpoch.value++
        _draftVersion.value++
        viewModelScope.launch(fileWrites) { runCatching { filtersFile(scopeMode.sourceId).delete() } }
        refreshSchema(scopeMode.sourceId)
        rebuildActiveSourcePager(scopeMode.sourceId, committedSourceSearch)
    }

    fun selectFilterSort(path: List<Int>, index: Int, ascending: Boolean) {
        val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return
        if (!SourceFilterSchemaMapper.selectSort(appliedFilters, path, index, ascending)) return
        refreshSchemaAndPersist(scopeMode.sourceId)
        rebuildActiveSourcePager(scopeMode.sourceId, committedSourceSearch)
    }

    fun saveFilterTemplate(name: String) {
        val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return
        val clean = name.trim().take(MAX_TEMPLATE_NAME)
        if (clean.isEmpty()) return
        val sourceList = if (_activeSheet.value is CatalogSheet.SourceFilters) _draftFilters.value else appliedFilters
        val stateJson = runCatching { sourceList.saveState().toString() }.getOrNull() ?: return
        val next = _filterTemplates.value.filterNot { it.name.equals(clean, ignoreCase = true) } + FilterTemplate(clean, stateJson)
        _filterTemplates.value = next
        writeFilterTemplates(scopeMode.sourceId, next)
    }

    fun applyFilterTemplate(name: String) {
        val template = _filterTemplates.value.firstOrNull { it.name == name } ?: return
        viewModelScope.launch(ScreenErrors) {
            val applied = withContext(Dispatchers.Default) {
                runCatching { _draftFilters.value.restoreState(Json.parseToJsonElement(template.state)) }
            }
            if (applied.isSuccess) {
                _draftEpoch.value++
                _draftVersion.value++
            } else {
                _events.send(CatalogEvent.Message(R.string.filter_template_failed))
            }
        }
    }

    fun deleteFilterTemplate(name: String) {
        val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return
        val next = _filterTemplates.value.filterNot { it.name == name }
        _filterTemplates.value = next
        writeFilterTemplates(scopeMode.sourceId, next)
    }

    // endregion

    // region Source Hub Actions & Omnisearch Actions

    fun setHubContentFilter(content: SourceContent?) {
        _hubContentFilter.value = content
    }

    fun retryHubSection(section: SourceFeedSection) {
        val key = ShelfKey(section.source.id, section.browseTab)
        // Keep existing cached items visible while retrying instead of flashing a skeleton.
        scheduleHubSectionLoad(key, force = true)
    }

    fun onHubVisible() {
        firstHubVisit.complete(Unit)
        val now = clockMs()
        val bucket = now / HERO_ROTATION_WINDOW_MS
        if (bucket != lastRotationBucket) {
            lastRotationBucket = bucket
            recordCurrentHeroAsShown()
            heroRotationSeed.update { it + 1L }
        }
        val activeKeys = hubTargetGroups.value.flatMap { it.shelfKeys() }
        val hasStale = activeKeys.any { key ->
            val cached = hubSectionCache[key]
            cached != null && now - cached.fetchedAtMs >= HUB_CACHE_TTL_MS
        }
        if (hasStale) {
            hubReloadNonce.update { HubReloadRequest(it.nonce + 1, force = false) }
        }
    }

    private fun recordCurrentHeroAsShown() {
        val current = heroSlides.value.map { heroKey(it.source.id, it.item.url) }
        if (current.isNotEmpty()) {
            recentlyShownHeroKeys.updateAndGet { prev ->
                (prev.filterNot { it in current } + current).takeLast(HERO_RECENT_LIMIT)
            }
        }
    }

    fun shuffleHeroSlides() {
        recordCurrentHeroAsShown()
        heroRotationSeed.update { it + 1L }
    }

    fun refreshHub() {
        recordCurrentHeroAsShown()
        heroRotationSeed.update { it + 1L }
        _hubRefreshing.value = true
        hubLoadJobs.values.forEach { it.cancel() }
        hubLoadJobs.clear()
        // Keep existing cached items on screen while fetching fresh data.
        hubReloadNonce.update { HubReloadRequest(it.nonce + 1, force = true) }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        if (query.isBlank() && _searchGenres.value.isEmpty() && _mode.value is CatalogMode.Discover) {
            _submittedGlobalQuery.value = ""
            _submittedGlobalGenres.value = emptySet()
            _submittedGlobalSpec.update { SubmittedGlobalSearch("", emptySet(), it.nonce) }
        }
    }

    fun setSearchScope(scope: CatalogSearchScope) {
        _searchScope.value = scope
    }

    fun setSearchActive(active: Boolean) {
        _searchActive.value = active
    }

    fun toggleSearchGenre(genreKey: String) {
        val resolved = GenreMatcher.findGenre(genreKey)?.key ?: genreKey.trim()
        if (resolved.isEmpty()) return
        var next: Set<String> = emptySet()
        _searchGenres.update { current ->
            (if (resolved in current) current - resolved else current + resolved).also { next = it }
        }
        if (next.isEmpty() && _searchQuery.value.isBlank() && _mode.value is CatalogMode.Discover) {
            _submittedGlobalQuery.value = ""
            _submittedGlobalGenres.value = emptySet()
            _submittedGlobalSpec.update { SubmittedGlobalSearch("", emptySet(), it.nonce) }
            clearGlobalRetries()
        }
    }

    val searchPresets = settings.catalogSearchPresets.flow

    internal fun observeSuggestedTags(type: SearchFormats, langs: Set<String>, hideAdult: Boolean): Flow<SearchTagSnapshot> =
        catalog.observeSearchTagSuggestions(null, langs, type.pins == SearchRule.ON, hideAdult, type.allowed, type.pins == SearchRule.INVERSE)

    suspend fun suggestedTags(type: SourceContent?, langs: Set<String>, pinned: Boolean, hideAdult: Boolean) =
        catalog.searchTagSuggestions(type, langs, pinned, hideAdult)

    fun saveSearchPreset(preset: CatalogSearchPreset) {
        if (preset.name.isBlank()) return
        viewModelScope.launch(ScreenErrors) {
            if (settings.incognito.get()) return@launch
            settings.catalogSearchPresets.update { old ->
                listOf(preset) + old.filterNot { it.name.equals(preset.name, true) }
            }
        }
    }

    fun deleteSearchPreset(name: String) {
        viewModelScope.launch(ScreenErrors) {
            settings.catalogSearchPresets.update { list -> list.filterNot { it.name == name } }
        }
    }

    fun setSearchGenres(keys: Set<String>) {
        if (keys.isEmpty()) clearSearchGenres() else _searchGenres.value = keys
    }

    fun clearSearchGenres() {
        _searchGenres.value = emptySet()
        if (_searchQuery.value.isBlank() && _mode.value is CatalogMode.Discover) {
            _submittedGlobalQuery.value = ""
            _submittedGlobalGenres.value = emptySet()
            _submittedGlobalSpec.update { SubmittedGlobalSearch("", emptySet(), it.nonce) }
            clearGlobalRetries()
        }
    }

    fun searchByGenre(genreKey: String) {
        val resolved = GenreMatcher.findGenre(genreKey)?.key ?: genreKey.trim()
        if (resolved.isEmpty()) return
        if (_mode.value !is CatalogMode.Discover) returnToDiscover()
        _searchQuery.value = ""
        _searchScope.value = CatalogSearchScope.GLOBAL
        _searchGenres.value = setOf(resolved)
        _searchActive.value = true
        submitGlobalSearch("")
    }

    internal fun setSearchContentFilter(content: SearchFormats) {
        _searchContentFilter.value = content
    }

    fun clearSearch() {
        _searchQuery.value = ""
        _searchGenres.value = emptySet()
        _submittedGlobalQuery.value = ""
        _submittedGlobalGenres.value = emptySet()
        _submittedGlobalSpec.update { SubmittedGlobalSearch("", emptySet(), it.nonce) }
        _searchActive.value = false
        clearGlobalRetries()
        val scopeMode = _mode.value as? CatalogMode.SourceScope ?: return
        if (committedSourceSearch.isNotEmpty()) {
            committedSourceSearch = ""
            rebuildActiveSourcePager(scopeMode.sourceId, "")
        }
    }

    fun submitSearch() {
        val trimmed = _searchQuery.value.trim()
        val scopeMode = _mode.value as? CatalogMode.SourceScope
        if (scopeMode != null) {
            if (trimmed.isNotEmpty()) rememberSearch(trimmed)
            if (trimmed != committedSourceSearch) {
                committedSourceSearch = trimmed
                rebuildActiveSourcePager(scopeMode.sourceId, trimmed)
            }
        } else {
            _searchActive.value = true
            val genres = _searchGenres.value
            if (trimmed.isNotEmpty() || genres.isNotEmpty()) {
                if (trimmed.isNotEmpty()) rememberSearch(trimmed)
                _submittedGlobalQuery.value = trimmed
                _submittedGlobalGenres.value = genres
                _submittedGlobalSpec.update { SubmittedGlobalSearch(trimmed, genres, it.nonce + 1) }
            }
        }
    }

    fun submitGlobalSearch(query: String? = null) {
        val targetQuery = (query ?: _searchQuery.value).trim()
        if (_mode.value !is CatalogMode.Discover) returnToDiscover()
        _searchScope.value = CatalogSearchScope.GLOBAL
        _searchQuery.value = targetQuery
        _searchActive.value = true
        val genres = _searchGenres.value
        if (targetQuery.isNotEmpty() || genres.isNotEmpty()) {
            if (targetQuery.isNotEmpty()) rememberSearch(targetQuery)
            _submittedGlobalQuery.value = targetQuery
            _submittedGlobalGenres.value = genres
            _submittedGlobalSpec.update { SubmittedGlobalSearch(targetQuery, genres, it.nonce + 1) }
        }
    }

    fun cancelGlobalSearch() {
        _submittedGlobalQuery.value = ""
        _submittedGlobalGenres.value = emptySet()
        _submittedGlobalSpec.update { SubmittedGlobalSearch("", emptySet(), it.nonce) }
        clearGlobalRetries()
    }

    fun searchFromHistory(q: String) {
        _searchQuery.value = q
        submitSearch()
    }

    fun removeSearchQuery(query: String) {
        viewModelScope.launch(ScreenErrors) {
            settings.sourceSearchHistory.update { list -> list.filterNot { it.equals(query, ignoreCase = true) } }
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch(ScreenErrors) { settings.sourceSearchHistory.set(emptyList()) }
    }

    fun retryGlobalSearchSource(sourceId: Long) {
        val request = _submittedGlobalSpec.value
        val row = globalSearchResults.value.firstOrNull { it.sourceId == sourceId } ?: return
        if ((request.query.isBlank() && request.genres.isEmpty()) || row.loading || globalRetries.value[sourceId]?.loading == true) return
        globalRetryJobs.removeAll { it.isCompleted }
        globalRetryJobs += viewModelScope.launch(ScreenErrors) {
            globalRetries.update { it + (sourceId to row.copy(items = emptyList(), error = null, loading = true)) }
            val result = try {
                Result.success(catalog.retrySourceSearch(sourceId, request.query, request.genres.toList(), true, FAST_SEARCH_TIMEOUT_MS))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
            if (!isActive || request != _submittedGlobalSpec.value) return@launch
            globalRetries.update {
                it + (sourceId to row.copy(items = result.getOrNull().orEmpty(), error = result.exceptionOrNull(), loading = false))
            }
        }
    }

    fun openGlobalResult(sourceId: Long, item: SItem) {
        viewModelScope.launch(ScreenErrors) {
            runCatchingApp { catalog.upsert(sourceId, item) }
                .onSuccess { _events.send(CatalogEvent.OpenTitle(it)) }
                .onFailure { _events.send(CatalogEvent.Failure(it)) }
        }
    }

    private fun clearGlobalRetries() {
        globalRetryJobs.forEach { it.cancel() }
        globalRetryJobs.clear()
        globalRetries.value = emptyMap()
    }

    private fun rememberSearch(q: String) = viewModelScope.launch(ScreenErrors) {
        if (settings.incognito.get()) return@launch
        settings.sourceSearchHistory.update { old ->
            (listOf(q) + old.filterNot { it.equals(q, ignoreCase = true) }).take(SEARCH_HISTORY_MAX)
        }
    }

    // endregion

    // region Sheets & Item Actions

    fun openSheet(sheet: CatalogSheet) {
        if (sheet is CatalogSheet.SourceFilters) {
            openFilterSheet()
        } else {
            _activeSheet.value = sheet
        }
    }

    fun closeSheet() {
        _activeSheet.value = CatalogSheet.None
    }

    fun openItem(item: SItem, overrideSourceId: Long? = null) {
        val sourceId = overrideSourceId ?: (_mode.value as? CatalogMode.SourceScope)?.sourceId ?: return
        viewModelScope.launch(ScreenErrors) {
            runCatchingApp { catalog.upsert(sourceId, item) }
                .onSuccess {
                    _events.send(CatalogEvent.OpenTitle(it))
                }
                .onFailure { _events.send(CatalogEvent.Failure(it)) }
        }
    }

    private val detailEnrichJobs = java.util.LinkedHashMap<String, Job>()

    /** Lazily fetches full item details (synopsis & genres) for rich list views, cancelling scrolled-past rows. */
    fun requestDetailPreview(sourceId: Long, item: SItem) {
        if (item.isNavigation) return
        if (item.initialized && !item.description.isNullOrBlank() && item.genres.isNotEmpty()) return
        if (DataSaver.active || uiState.value.isIncognito) return
        val key = detailPreviewKey(sourceId, item.url)
        if (key in _enrichedItems.value) return
        val added = synchronized(detailEnrichAttempted) {
            if (detailEnrichAttempted.size >= MAX_DETAIL_ENRICH_CACHE) {
                detailEnrichAttempted.clear()
            }
            detailEnrichAttempted.add(key)
        }
        if (!added) return
        val job = viewModelScope.launch(Dispatchers.IO) {
            if ((_mode.value as? CatalogMode.SourceScope)?.sourceId != sourceId) {
                detailEnrichAttempted.remove(key)
                return@launch
            }
            val cached = runCatching { catalog.findCachedItem(sourceId, item.url) }.getOrNull()
            if (cached != null && !cached.description.isNullOrBlank() && cached.genres.isNotEmpty()) {
                return@launch
            }
            if (!network.online.value || DataSaver.active || settings.incognito.get()) {
                detailEnrichAttempted.remove(key)
                return@launch
            }
            val src = sources.get(sourceId) ?: return@launch
            val details = detailEnrichSemaphore.withPermit {
                if ((_mode.value as? CatalogMode.SourceScope)?.sourceId != sourceId ||
                    DataSaver.active ||
                    settings.incognito.get()
                ) {
                    detailEnrichAttempted.remove(key)
                    return@withPermit null
                }
                try {
                    catalog.sourceCall(sourceId, timeoutMs = FAST_SEARCH_TIMEOUT_MS, attempts = 1) {
                        src.getDetails(item)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    timber.log.Timber.w(e, "Detail enrich failed for %s:%s", sourceId, item.url)
                    null
                }
            }
            if (details != null) {
                val merged = item.copy(
                    title = details.title.ifBlank { item.title },
                    author = details.author?.takeIf { it.isNotBlank() } ?: item.author,
                    artist = details.artist?.takeIf { it.isNotBlank() } ?: item.artist,
                    description = details.description?.takeIf { it.isNotBlank() } ?: item.description,
                    genres = details.genres.ifEmpty { item.genres },
                    status = if (details.status != Status.UNKNOWN) details.status else item.status,
                    thumbnailUrl = details.thumbnailUrl?.takeIf { it.isNotBlank() } ?: item.thumbnailUrl,
                    initialized = true,
                )
                runCatching { catalog.upsert(sourceId, merged) }
                _enrichedItems.update { current ->
                    val base = if (current.size >= MAX_DETAIL_ENRICH_CACHE) {
                        current.entries.drop(current.size - MAX_DETAIL_ENRICH_CACHE + 1).associate { it.key to it.value }
                    } else {
                        current
                    }
                    base + (key to merged)
                }
            }
        }
        synchronized(detailEnrichJobs) {
            detailEnrichJobs.remove(key)?.cancel()
            detailEnrichJobs[key] = job
            while (detailEnrichJobs.size > MAX_CONCURRENT_DETAIL_ENRICH_QUEUE) {
                val eldest = detailEnrichJobs.entries.iterator().next()
                detailEnrichJobs.remove(eldest.key)
                detailEnrichAttempted.remove(eldest.key)
                eldest.value.cancel()
            }
        }
        job.invokeOnCompletion {
            synchronized(detailEnrichJobs) {
                if (detailEnrichJobs[key] === job) detailEnrichJobs.remove(key)
            }
        }
    }

    fun toggleLibrary(item: SItem, overrideSourceId: Long? = null) {
        val sourceId = overrideSourceId ?: (_mode.value as? CatalogMode.SourceScope)?.sourceId ?: return
        viewModelScope.launch(ScreenErrors) {
            runCatchingApp {
                val id = catalog.upsert(sourceId, item)
                val currentlyInLibrary = item.url in favoriteUrlsBySource.value[sourceId].orEmpty()
                catalog.setFavorite(id, !currentlyInLibrary)
                !currentlyInLibrary
            }.onSuccess { added ->
                _events.send(CatalogEvent.Message(if (added) R.string.title_added else R.string.title_removed))
            }.onFailure { _events.send(CatalogEvent.Failure(it)) }
        }
    }

    fun itemWebUrl(sourceId: Long, item: SItem): String? {
        val source = sources.get(sourceId)
        source?.let { s ->
            runCatching { s.webUrl(item) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        if (item.url.startsWith("http://") || item.url.startsWith("https://")) return item.url
        val base = source?.homeUrl ?: (source as? HttpSource)?.baseUrl ?: return null
        return base.trimEnd('/') + "/" + item.url.trimStart('/')
    }

    // endregion

    // region Sources Manager, History, Updates & System Actions

    fun setHideNsfwInFeed(hide: Boolean) = viewModelScope.launch(ScreenErrors) {
        settings.hideNsfwInCatalogFeed.set(hide)
    }

    fun showInstalledAdultSources() = viewModelScope.launch(ScreenErrors) {
        settings.contentPreference.update { if (it == ContentPreference.SAFE) ContentPreference.MIXED else it }
    }

    fun setSourceGrid(grid: Boolean) = viewModelScope.launch(ScreenErrors) {
        settings.setCatalogSourcesLayout(if (grid) SourcesListLayout.GRID else SourcesListLayout.LIST)
    }

    fun setSourcesLayout(layout: SourcesListLayout) = viewModelScope.launch(ScreenErrors) {
        settings.setCatalogSourcesLayout(layout)
    }

    fun setSearchTagsLayout(layout: SearchTagsLayout) = viewModelScope.launch(ScreenErrors) {
        settings.catalogSearchTagsLayout.set(layout)
    }
    fun showExcludedSources(show: Boolean) { includeExcludedSources.value = show }
    fun setSourceSort(mode: SourceSortMode) = viewModelScope.launch(ScreenErrors) { settings.sourceSort.set(mode) }

    fun refreshSources() = viewModelScope.launch(ScreenErrors) {
        if (!_refreshingSources.compareAndSet(expect = false, update = true)) return@launch
        try {
            runCatchingApp {
                sources.refreshExtensions()
                extensions.refreshStores()
                val stores = extensions.stores.value
                val active = stores.filterNot { it.paused }
                val message = when {
                    stores.isEmpty() -> R.string.source_updates_no_repos
                    active.isEmpty() -> R.string.source_updates_paused
                    active.any { it.error != null } -> R.string.source_updates_incomplete
                    extensions.updates.value.any { it.installed.status != ExtensionStatus.UNTRUSTED } -> R.string.ext_updates_header
                    else -> R.string.source_updates_current
                }
                _events.send(CatalogEvent.Message(message))
            }
                .onFailure { _events.send(CatalogEvent.Failure(it)) }
        } finally {
            _refreshingSources.value = false
        }
    }

    fun checkSourceAvailability(source: SourceInfo) = viewModelScope.launch(ScreenErrors) {
        if (source.id in _checkingSources.value) return@launch
        _checkingSources.update { it + source.id }
        try {
            runCatchingApp { catalog.checkSourceAvailability(source.id) }
                .onSuccess { _events.send(CatalogEvent.Message(R.string.source_check_success, source.name)) }
                .onFailure { _events.send(CatalogEvent.Failure(it)) }
        } finally {
            _checkingSources.update { it - source.id }
        }
    }

    fun toggleLanguage(lang: String) = viewModelScope.launch(ScreenErrors) {
        settings.catalogLanguages.update { stored ->
            val base = stored - SourceManager.ALL_LANGUAGES
            (if (lang in base) base - lang else base + lang).ifEmpty { setOf(SourceManager.ALL_LANGUAGES) }
        }
    }

    fun clearLanguages() = viewModelScope.launch(ScreenErrors) { settings.catalogLanguages.set(setOf(SourceManager.ALL_LANGUAGES)) }

    fun defaultLanguages() = viewModelScope.launch(ScreenErrors) {
        settings.catalogLanguages.set(SourceManager.effectiveLanguages(emptySet(), allLanguages.value))
    }

    fun updateSourceFilter(transform: (SourceListFilter) -> SourceListFilter) = viewModelScope.launch(ScreenErrors) {
        settings.catalogSourceFilter.update(transform)
    }

    fun resetSourceFilters() = viewModelScope.launch(ScreenErrors) {
        showExcludedSources(false)
        settings.catalogSourceFilter.set(SourceListFilter())
        settings.catalogLanguages.set(setOf(SourceManager.ALL_LANGUAGES))
    }

    fun setPinned(id: Long, pinned: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setPinned(id, pinned) }
    fun setPinned(ids: Collection<Long>, pinned: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setPinned(ids, pinned) }
    fun setEnabled(id: Long, enabled: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setEnabled(id, enabled) }
    fun setEnabled(ids: Collection<Long>, enabled: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setEnabled(ids, enabled) }
    fun setHidden(id: Long, hidden: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setHidden(id, hidden) }
    fun setHidden(ids: Collection<Long>, hidden: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setHidden(ids, hidden) }
    fun setExtensionHidden(pkg: String, hidden: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setExtensionHidden(pkg, hidden) }
    fun setExtensionsHidden(packages: Set<String>, hidden: Boolean) = viewModelScope.launch(ScreenErrors) {
        sources.setExtensionsHidden(packages, hidden)
    }
    fun unhideAllSources() = viewModelScope.launch(ScreenErrors) { sources.unhideAll() }
    fun setIncognito(value: Boolean) = viewModelScope.launch(ScreenErrors) { settings.incognito.set(value) }
    fun setDataSaverMode(mode: String) = viewModelScope.launch(ScreenErrors) { settings.setDataSaverMode(mode) }
    fun applyDataSaverPreset(preset: String) = viewModelScope.launch(ScreenErrors) { settings.applyDataSaverPreset(preset) }
    val removedBuiltIns: StateFlow<List<RemovedBuiltInSource>> = sources.removedBuiltIns

    fun removeOpds(id: Long) = removeSource(id)

    fun removeSource(id: Long) = viewModelScope.launch(ScreenErrors) {
        when (val result = sources.removeSource(id)) {
            RemoveSourceResult.Removed -> _events.send(CatalogEvent.Message(R.string.source_removed))
            is RemoveSourceResult.BlockedByLibraryTitles ->
                _events.send(CatalogEvent.Count(R.plurals.source_remove_blocked_titles, result.count))
            RemoveSourceResult.NotRemovable -> Unit
        }
    }

    fun restoreBuiltInSource(id: Long) = viewModelScope.launch(ScreenErrors) {
        sources.restoreBuiltInSource(id)
        _events.send(CatalogEvent.Message(R.string.source_restored))
    }

    fun restoreAllBuiltInSources() = viewModelScope.launch(ScreenErrors) {
        sources.restoreAllBuiltInSources()
        _events.send(CatalogEvent.Message(R.string.source_restored))
    }

    fun configureLocal(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        runCatchingApp { sources.configureLocal(uri.toString()) }
            .onSuccess { _events.send(CatalogEvent.Message(R.string.catalog_local_configured)) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun checkUpdates(showMessage: Boolean = true) {
        runCatching { UpdateWorker.runNow(context) }
        if (showMessage) _events.trySend(CatalogEvent.Message(R.string.catalog_updates_started))
        viewModelScope.launch {
            _isCheckingUpdates.value = true
            delay(CHECK_INDICATOR_MS)
            _isCheckingUpdates.value = false
        }
    }

    fun removeHistory(chapterId: Long) = viewModelScope.launch(ScreenErrors) { catalog.removeHistory(chapterId) }
    fun removeHistory(ids: Collection<Long>) = viewModelScope.launch(ScreenErrors) {
        ids.forEach { catalog.removeHistory(it) }
    }
    fun clearHistory() = viewModelScope.launch(ScreenErrors) { catalog.clearHistory() }
    fun setChaptersRead(ids: Collection<Long>, read: Boolean) = viewModelScope.launch(ScreenErrors) {
        if (ids.isNotEmpty()) catalog.setRead(ids, read)
    }
    fun downloadChapters(ids: Collection<Long>) = viewModelScope.launch(ScreenErrors) {
        val chapters = ids.mapNotNull { catalog.chapter(it) }
        chapters.groupBy { it.entryId }.forEach { (entryId, list) -> downloads.enqueueChapters(entryId, list.map { it.id }) }
    }

    fun addOpds(name: String, url: String, user: String?, password: String?) = viewModelScope.launch(ScreenErrors) {
        val probe = catalog.probeConnection(url = url.trim(), username = user?.ifBlank { null }, password = password?.ifBlank { null })
        if (probe !is ProbeResult.Recognised) {
            _events.send(CatalogEvent.Message(probe.message(), (probe as? ProbeResult.HttpFailure)?.status?.toString()))
            return@launch
        }
        runCatchingApp {
            sources.addOpds(
                name.trim().ifBlank { url.substringAfter("://").substringBefore('/') },
                url.trim(),
                user?.ifBlank { null },
                password?.ifBlank { null },
            )
        }
            .onSuccess { _events.send(CatalogEvent.Message(R.string.catalog_opds_added)) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    // endregion

    // region Internal Helpers

    private fun groupSourceInfos(infos: List<SourceInfo>, preferredLangs: Map<String, String>): List<GroupedSource> {
        if (infos.isEmpty()) return emptyList()
        val byId = infos.associateBy { it.id }
        val inputs = infos.map { info ->
            SourceGroupInput(
                id = info.id,
                name = info.name,
                lang = info.lang,
                contentName = info.content.name,
                kindName = info.kind.name,
                extensionPkg = info.extensionPkg,
                pinned = info.pinned,
                enabled = info.enabled,
                isNsfw = info.isNsfw,
                hidden = info.hidden,
                lastUsedAt = info.lastUsedAt,
            )
        }
        val grouped = SourceGrouping.group(inputs, preferredLangs, Locale.getDefault().language)
        return grouped.mapNotNull { g ->
            val active = byId[g.activeVariant.sourceId] ?: return@mapNotNull null
            val variants = g.variants.mapNotNull { byId[it.sourceId] }
            GroupedSource(
                groupKey = g.groupKey,
                title = g.title,
                active = active,
                variants = variants.ifEmpty { listOf(active) },
                pinned = g.pinned,
                isNsfw = g.isNsfw,
                lastUsedAt = g.lastUsedAt,
            )
        }
    }

    private fun groupedSourceComparator(
        sort: SourceSortMode,
        deviceLanguage: String = Locale.getDefault().language,
    ): Comparator<GroupedSource> {
        val byName = compareBy(NaturalOrder) { g: GroupedSource -> g.title }
        val main: Comparator<GroupedSource> = when (sort) {
            SourceSortMode.RECENT -> compareByDescending { it.lastUsedAt }
            SourceSortMode.NAME -> byName
            SourceSortMode.LANGUAGE -> compareBy<GroupedSource> { g ->
                val lang = g.active.lang
                if (lang == deviceLanguage || lang.startsWith("$deviceLanguage-")) 0 else 1
            }.thenBy { languageName(it.active.lang).lowercase() }
        }
        return compareByDescending<GroupedSource> { it.pinned }.then(main).then(byName)
    }

    private fun defaultBrowseMode(caps: SourceCapabilities): BrowseTab = when {
        caps.popular -> BrowseTab.POPULAR
        caps.latest -> BrowseTab.LATEST
        else -> BrowseTab.POPULAR
    }

    private fun filtersFile(sourceId: Long): File = File(context.filesDir, "filters/$sourceId.json")
    private fun templatesFile(sourceId: Long): File = File(context.filesDir, "filters/${sourceId}_templates.json")

    private suspend fun freshFilters(sourceId: Long): FilterList? {
        val source = sources.get(sourceId) ?: return null
        return withContext(Dispatchers.Default) {
            runCatching { source.getFilterList().deepCopy() }.getOrNull()
        }
    }

    private fun loadSourceFiltersAndTemplates(sourceId: Long, cachedSavedJson: String?, restoreSaved: Boolean = true) {
        pagerFilters = SourcePagerFilters()
        val ready = pagerFilters.ready
        _draftFilters.value = FilterList()
        _filterTemplates.value = emptyList()
        _sourceSchema.value = null
        filterTask {
            try {
                // Fast path: if there are no saved filters to restore, unblock page 1 network fetch immediately
                // so browsing a source never stalls behind extension getFilterList() / schema building.
                val restoredJson = if (!restoreSaved) null else cachedSavedJson ?: withContext(Dispatchers.IO) {
                    val file = filtersFile(sourceId)
                    runCatching { if (file.isFile) file.readText() else null }.getOrNull()
                }
                if (restoredJson.isNullOrBlank()) {
                    ready.complete(Unit)
                }
                val list = freshFilters(sourceId) ?: FilterList()
                val defaults = list.deepCopy()
                if (!restoredJson.isNullOrBlank()) {
                    withContext(Dispatchers.Default) {
                        runCatching { list.restoreState(Json.parseToJsonElement(restoredJson)) }
                    }
                }
                filterDefaults = defaults
                appliedFilters = list
                _draftFilters.value = list.deepCopy()
                _draftEpoch.value++
                _draftVersion.value++
                refreshSchema(sourceId)
                ready.complete(Unit)

                val templates = withContext(Dispatchers.IO) {
                    val file = templatesFile(sourceId)
                    runCatching { if (file.isFile) FilterTemplateCodec.decode(file.readText()) else emptyList() }
                        .getOrDefault(emptyList())
                }
                _filterTemplates.value = templates
                awaitLoadedFilters(sourceId, list, updateApplied = true)
            } finally {
                ready.complete(Unit)
            }
        }
    }

    private fun filterTask(block: suspend () -> Unit) {
        filterJob?.cancel()
        val run = ++filterRun
        _filtersLoading.value = true
        filterJob = viewModelScope.launch(ScreenErrors) {
            try {
                block()
            } finally {
                if (run == filterRun) _filtersLoading.value = false
            }
        }
    }

    private suspend fun awaitLoadedFilters(sourceId: Long, start: FilterList, updateApplied: Boolean) {
        if (!SourceFilterState.hasReloadHint(start)) return
        var current = SourceFilterState.signature(start)
        var done = false
        for (wait in RELOAD_DELAYS_MS) {
            if (done) break
            delay(wait)
            val stillInSource = (_mode.value as? CatalogMode.SourceScope)?.sourceId == sourceId
            val next = if (stillInSource) freshFilters(sourceId) else null
            val signature = next?.let(SourceFilterState::signature)
            if (!stillInSource) {
                done = true
            } else if (next != null && signature != null && signature != current) {
                current = signature
                adoptLoadedFilters(sourceId, next, updateApplied)
                if (!SourceFilterState.hasReloadHint(next)) done = true
            }
        }
    }

    private suspend fun adoptLoadedFilters(sourceId: Long, next: FilterList, updateApplied: Boolean) {
        val fresh = next.deepCopy()
        val chosen = (if (updateApplied) appliedFilters else _draftFilters.value).saveState()
        withContext(Dispatchers.Default) { runCatching { next.restoreState(chosen) } }
        filterDefaults = fresh
        if (updateApplied) {
            // A delayed tag response can arrive while the sheet has uncommitted edits.
            val draft = next.deepCopy()
            if (_activeSheet.value == CatalogSheet.SourceFilters) {
                runCatching { draft.restoreState(_draftFilters.value.saveState()) }
            }
            appliedFilters = next
            _draftFilters.value = draft
            refreshSchema(sourceId)
        } else {
            _draftFilters.value = next
        }
        _draftEpoch.value++
        _draftVersion.value++
    }

    private fun refreshSchema(sourceId: Long) {
        val schema = SourceFilterSchemaMapper.build(appliedFilters, filterDefaults)
        _sourceSchema.value = schema
        val caps = _sourceCapabilities.value ?: sources.get(sourceId)?.let(sources::capabilitiesOf) ?: SourceCapabilities()
        _filtersPausedForSearch.value =
            !caps.combinedSearchAndFilters && committedSourceSearch.isNotBlank() && schema.activeCount > 0
    }

    private fun refreshSchemaAndPersist(sourceId: Long) {
        refreshSchema(sourceId)
        val json = runCatching { appliedFilters.saveState().toString() }.getOrNull() ?: return
        viewModelScope.launch(fileWrites) {
            runCatching {
                filtersFile(sourceId).apply { parentFile?.mkdirs() }.writeText(json)
            }
        }
    }

    private suspend fun carryAppliedFiltersTo(targetId: Long) {
        if (!filtersReady.isCompleted) return
        val activeCount = _sourceSchema.value?.activeCount ?: 0
        if (activeCount == 0) return
        val json = runCatching { appliedFilters.saveState().toString() }.getOrNull() ?: return
        withContext(fileWrites) {
            runCatching {
                filtersFile(targetId).apply { parentFile?.mkdirs() }.writeText(json)
            }
        }
    }

    private fun writeFilterTemplates(sourceId: Long, templates: List<FilterTemplate>) {
        viewModelScope.launch(fileWrites) {
            runCatching {
                templatesFile(sourceId).apply { parentFile?.mkdirs() }.writeText(FilterTemplateCodec.encode(templates))
            }
        }
    }

    private fun saveCurrentScopeToCache() {
        val current = _mode.value as? CatalogMode.SourceScope ?: return
        val existing = contextCache.get(current.sourceId)
        val savedJson = if (filtersReady.isCompleted) {
            runCatching { appliedFilters.saveState().toString() }.getOrNull()
        } else {
            existing?.savedFiltersJson
        }
        // An unfinished pager would resume with empty filters after its initialization job is cancelled.
        val reuse = filtersReady.isCompleted && committedSourceSearch == _searchQuery.value.trim()
        val entry = CachedSourceContext(
            sourceId = current.sourceId,
            browseMode = _sourceBrowseMode.value,
            savedFiltersJson = savedJson,
            searchQuery = _searchQuery.value.trim(),
            scrollIndex = existing?.scrollIndex ?: _initialScroll.value.first,
            scrollOffset = existing?.scrollOffset ?: _initialScroll.value.second,
            pagingFlow = existing?.pagingFlow.takeIf { reuse },
            pagingScope = existing?.pagingScope.takeIf { reuse },
        )
        contextCache.put(entry)
    }

    internal fun effectiveFiltersForQuery(query: String, caps: SourceCapabilities): FilterList =
        pagerFilters.forQuery(query, caps)

    private fun rebuildActiveSourcePager(sourceId: Long, query: String) {
        val caps = _sourceCapabilities.value ?: sources.get(sourceId)?.let(sources::capabilitiesOf) ?: SourceCapabilities()
        val activeCount = _sourceSchema.value?.activeCount ?: 0
        val paused = !caps.combinedSearchAndFilters && query.isNotBlank() && activeCount > 0
        _filtersPausedForSearch.value = paused

        val browseMode = _sourceBrowseMode.value
        val session = pagerFilters
        val key = ++feedCounter
        val scope =
            CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]))
        val flow = Pager(PagingConfig(pageSize = 20, prefetchDistance = 10, enablePlaceholders = false)) {
            SourcePagingSource { page ->
                session.ready.await()
                val currentActive = SourceFilterState.active(session.applied, session.defaults).size
                val useSearch = query.isNotBlank() || currentActive > 0
                when {
                    useSearch -> {
                        val filters = session.forQuery(query, caps)
                        catalog.browse(sourceId, BrowseMode.SEARCH, page, query, filters)
                    }
                    browseMode == BrowseTab.LATEST && caps.latest -> catalog.browse(sourceId, BrowseMode.LATEST, page)
                    caps.popular -> catalog.browse(sourceId, BrowseMode.POPULAR, page)
                    caps.latest -> catalog.browse(sourceId, BrowseMode.LATEST, page)
                    else -> ItemsPage(emptyList(), hasNextPage = false)
                }
            }
        }.flow.cachedIn(scope)

        val existing = contextCache.get(sourceId)
        val savedJson = if (filtersReady.isCompleted) runCatching { appliedFilters.saveState().toString() }.getOrNull() else existing?.savedFiltersJson
        contextCache.put(
            CachedSourceContext(
                sourceId = sourceId,
                browseMode = browseMode,
                savedFiltersJson = savedJson,
                searchQuery = query,
                scrollIndex = 0,
                scrollOffset = 0,
                pagingFlow = CachedPaging(key, flow),
                pagingScope = scope,
            ),
        )
        _initialScroll.value = 0 to 0
        _activeSourceFeed.value = SourceFeedSlot(key, sourceId, flow)
    }

    // endregion

    private fun scheduleHubSectionLoad(key: ShelfKey, force: Boolean = false): Job? {
        val (sourceId, browseTab) = key
        if (!force && hubLoadJobs[key]?.isActive == true) return hubLoadJobs[key]
        if (force) hubLoadJobs[key]?.cancel()
        val existing = hubSectionCache[key]
        val healthState = catalog.health.value[sourceId]
        val nowMs = clockMs()
        if (!force && healthState != null && healthState.isCircuitOpen(nowMs)) {
            if (existing?.items.isNullOrEmpty()) {
                hubSectionCache[key] = HubCacheEntry(
                    items = emptyList(),
                    browseTab = browseTab,
                    fetchedAtMs = nowMs,
                    error = healthState.lastError,
                    fromCache = false,
                )
                hubSectionCacheVersion.update { it + 1 }
            }
            return null
        }
        val job = viewModelScope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            val browseMode = if (browseTab == BrowseTab.LATEST) BrowseMode.LATEST else BrowseMode.POPULAR
            val result = hubLoadSemaphore.withPermit {
                if (force) catalog.invalidateBrowseCache(sourceId, browseMode)
                runCatching { catalog.browsePreview(sourceId, browseMode) }
            }
            val now = clockMs()
            val entry = result.fold(
                onSuccess = { page ->
                    val items = page.items.distinctBy { it.url }.take(HUB_SECTION_ITEMS)
                    val incognito = runCatching { settings.incognito.get() }.getOrDefault(false)
                    hubFeedCache?.persistShelf(
                        key = HubShelfKey(sourceId, browseTab.name),
                        items = items,
                        fetchedAtMs = now,
                        incognito = incognito,
                    )
                    HubCacheEntry(items = items, browseTab = browseTab, fetchedAtMs = now, error = null, fromCache = false)
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    // Preserve existing cached items on refresh failure instead of replacing with an error or DB fallback.
                    val prior = existing?.takeIf { it.items.isNotEmpty() }
                    if (prior != null) {
                        prior.copy(fetchedAtMs = now)
                    } else {
                        val cachedDb = runCatching { catalog.observeBySource(sourceId, HUB_SECTION_ITEMS).first() }
                            .getOrDefault(emptyList())
                            .map { it.toHubSItem() }
                        if (cachedDb.isNotEmpty()) {
                            HubCacheEntry(items = cachedDb, browseTab = browseTab, fetchedAtMs = now, error = null, fromCache = true)
                        } else {
                            HubCacheEntry(items = emptyList(), browseTab = browseTab, fetchedAtMs = now, error = err, fromCache = false)
                        }
                    }
                },
            )
            // Serialize publication with refreshHub. A cancelled provider may still deliver a response.
            withContext(Dispatchers.Main.immediate) {
                hubSectionCache[key] = entry
                hubSectionCacheVersion.update { it + 1 }
            }
        }
        hubLoadJobs[key] = job
        job.start()
        return job
    }

    private fun buildFreshReleases(sections: List<SourceFeedSection>, hero: List<HeroSlide>): List<HeroSlide> {
        val heroKeys = hero.mapTo(HashSet()) { heroKey(it.source.id, it.item.url) }
        val latest = sections.filter { it.browseTab == BrowseTab.LATEST && it.items.isNotEmpty() }
        if (latest.isEmpty()) return emptyList()
        val seen = HashSet<String>(heroKeys)
        val out = mutableListOf<HeroSlide>()
        val maxDepth = latest.maxOf { it.items.size }
        for (depth in 0 until maxDepth) {
            for (section in latest) {
                val item = section.items.getOrNull(depth) ?: continue
                val key = heroKey(section.source.id, item.url)
                if (!seen.add(key)) continue
                out += HeroSlide(section.source, section.group, item, browseTab = BrowseTab.LATEST)
                if (out.size >= FRESH_SHELF_LIMIT) return out
            }
        }
        return out
    }

    private fun buildHeroSlides(
        sections: List<SourceFeedSection>,
        favoriteUrls: Map<Long, Set<String>>,
        seed: Long,
        recentlyShown: Set<String>,
    ): List<HeroSlide> {
        val populated = sections.filter { it.items.isNotEmpty() }
        if (populated.isEmpty()) return emptyList()
        val rng = Random(seed)
        val latestSections = populated.filter { it.browseTab == BrowseTab.LATEST }.toMutableList()
        val popularSections = populated.filter { it.browseTab != BrowseTab.LATEST }.toMutableList()
        Collections.shuffle(latestSections, rng)
        Collections.shuffle(popularSections, rng)
        fun shuffled(list: List<SourceFeedSection>) = list.map { section ->
            section.items.toMutableList().also { Collections.shuffle(it, rng) }
        }
        val latestShuffled = shuffled(latestSections)
        val popularShuffled = shuffled(popularSections)

        val withCovers = mutableListOf<HeroSlide>()
        val fallback = mutableListOf<HeroSlide>()
        val seenKeys = HashSet<String>()
        val seenCoverSources = HashSet<Long>()

        fun addForTier(
            tier: List<SourceFeedSection>,
            rotatedItems: List<List<SItem>>,
            bucket: Int,
            onePerSource: Boolean,
            requireCover: Boolean,
        ) {
            if (tier.isEmpty()) return
            val maxDepth = rotatedItems.maxOf { it.size }
            for (depth in 0 until maxDepth) {
                for (i in tier.indices) {
                    val section = tier[i]
                    if (onePerSource && requireCover && section.source.id in seenCoverSources) continue
                    val item = rotatedItems[i].getOrNull(depth) ?: continue
                    val hasCover = !item.thumbnailUrl.isNullOrBlank()
                    if (hasCover != requireCover) continue
                    val key = heroKey(section.source.id, item.url)
                    if (key in seenKeys) continue
                    val inFav = item.url in favoriteUrls[section.source.id].orEmpty()
                    val itemBucket = when {
                        inFav -> 2
                        key in recentlyShown -> 1
                        else -> 0
                    }
                    if (itemBucket != bucket) continue
                    seenKeys += key
                    val slide = HeroSlide(section.source, section.group, item, browseTab = section.browseTab)
                    if (requireCover) {
                        seenCoverSources += section.source.id
                        withCovers += slide
                        if (withCovers.size >= HERO_MAX_SLIDES) return
                    } else {
                        fallback += slide
                        if (withCovers.size + fallback.size >= HERO_MAX_SLIDES) return
                    }
                }
            }
        }

        // Fresh LATEST items first inside each bucket, diversifying across sources before taking extras.
        for (bucket in 0..2) {
            addForTier(latestSections, latestShuffled, bucket, onePerSource = true, requireCover = true)
            if (withCovers.size >= HERO_MAX_SLIDES) return withCovers
            addForTier(popularSections, popularShuffled, bucket, onePerSource = true, requireCover = true)
            if (withCovers.size >= HERO_MAX_SLIDES) return withCovers
            addForTier(latestSections, latestShuffled, bucket, onePerSource = false, requireCover = true)
            if (withCovers.size >= HERO_MAX_SLIDES) return withCovers
            addForTier(popularSections, popularShuffled, bucket, onePerSource = false, requireCover = true)
            if (withCovers.size >= HERO_MAX_SLIDES) return withCovers
        }
        for (bucket in 0..2) {
            addForTier(latestSections, latestShuffled, bucket, onePerSource = false, requireCover = false)
            if (withCovers.size + fallback.size >= HERO_MAX_SLIDES) break
            addForTier(popularSections, popularShuffled, bucket, onePerSource = false, requireCover = false)
            if (withCovers.size + fallback.size >= HERO_MAX_SLIDES) break
        }
        return (withCovers + fallback).take(HERO_MAX_SLIDES)
    }

    private suspend fun fetchHeroEnrichment(title: String, type: ContentType): HeroEnrichment? {
        val best = runCatching { metadata.autoMatch(title, type) }.getOrNull() ?: return null
        if (best.year == null && best.description.isNullOrBlank() && best.tags.isEmpty()) return null
        return HeroEnrichment(year = best.year, description = best.description, genres = best.tags.take(3))
    }

    private fun heroKey(sourceId: Long, url: String) = "$sourceId:$url"

    /** Avoid draining the remote pager looking for a handful of saved titles. */
    internal fun savedSourceFeed(sourceId: Long, rules: CatalogResultFilters): SourceFeedSlot {
        val end = LoadState.NotLoading(endOfPaginationReached = true)
        val states = LoadStates(LoadState.NotLoading(false), end, end)
        val pages = favorites.map { entries ->
            val saved = entries.filter { it.sourceId == sourceId }
            val urls = saved.mapTo(hashSetOf()) { it.url }
            val items = saved.filter { rules.accepts(it.url, it.coverUrl, urls) }.map { it.toHubSItem() }
            PagingData.from(items, states)
        }.flowOn(Dispatchers.Default)
        return SourceFeedSlot(-1, sourceId, pages, locallyFiltered = true)
    }

    private fun CatalogEntry.toHubSItem() = SItem(
        url = url,
        title = title,
        author = author,
        artist = artist,
        description = description,
        genres = genres,
        status = status,
        thumbnailUrl = coverUrl,
        type = when (type) {
            ContentType.MANGA -> SourceContent.MANGA
            ContentType.NOVEL -> SourceContent.NOVEL
            ContentType.BOOK -> SourceContent.BOOK
            ContentType.AUDIO -> SourceContent.AUDIO
        },
    )

    internal suspend fun clearAndAwaitForTest() {
        onCleared()
        viewModelScope.coroutineContext[Job]?.cancelAndJoin()
    }

    override fun onCleared() {
        filterJob?.cancel()
        hubLoadJobs.values.forEach { it.cancel() }
        hubLoadJobs.clear()
        clearGlobalRetries()
        contextCache.clear()
        super.onCleared()
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 200L
        private const val FAST_SEARCH_TIMEOUT_MS = 12_000L
        private const val GLOBAL_SEARCH_CONCURRENCY = 12
        private const val INSTANT_SOURCE_LIMIT = 6
        private const val INSTANT_TITLE_LIMIT = 8
        private const val HUB_MAX_SECTIONS = 8
        private const val HUB_SECTION_ITEMS = 20
        private const val HUB_LOAD_CONCURRENCY = 4
        private const val HUB_SECTION_DEBOUNCE_MS = 80L
        private const val HUB_CACHE_TTL_MS = 300_000L
        private const val HERO_MAX_SLIDES = 6
        private const val HERO_ROTATION_WINDOW_MS = 2L * 3_600_000L
        private const val HERO_RECENT_LIMIT = 24
        private const val FRESH_SHELF_LIMIT = 14
        private const val FALLBACK_RAIL_LIMIT = 6
        private const val SEARCH_HISTORY_MAX = 10
        private const val MAX_TEMPLATE_NAME = 40
        private const val HISTORY_SEARCH_LIMIT = 30
        private const val HISTORY_ENTRY_LOOKUP_LIMIT = 300
        private const val MAX_DETAIL_ENRICH_CACHE = 256
        private const val MAX_CONCURRENT_DETAIL_ENRICH_QUEUE = 10
        private const val CHECK_INDICATOR_MS = 1_500L
        private const val MAX_CACHED_SOURCE_ITEMS = 30
        private val RELOAD_DELAYS_MS = longArrayOf(1_500, 3_000, 5_000, 8_000, 12_000)
    }
}

internal fun detailPreviewKey(sourceId: Long, url: String): String = "$sourceId:$url"

/**
 * Ordering for the Discover hub shelves: pinned and recently used sources always come first (preserving existing
 * users' order), then sources matching [preferredTypes] (defaulting to books and audiobooks on fresh installs),
 * then natural alphabetical order.
 */
internal fun hubGroupComparator(preferredTypes: Set<String>): Comparator<GroupedSource> {
    val effective = preferredTypes.ifEmpty { setOf(SourceContent.BOOK.name, SourceContent.AUDIO.name) }
    return compareByDescending<GroupedSource> { it.pinned }
        .thenByDescending { it.lastUsedAt }
        .thenBy { if (it.active.content.name in effective) 0 else 1 }
        .thenBy(NaturalOrder) { it.title }
}

internal fun GroupedSource.matchesSourceQuery(query: String): Boolean {
    val names = listOf(title) + variants.flatMap { source ->
        listOfNotNull(source.name, source.lang, languageName(source.lang), source.extensionName, source.webUrl)
    }
    return query.trim().split(Regex("""\s+""")).all { word ->
        names.any { it.contains(word, ignoreCase = true) }
    }
}
