package app.yomu.feature.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.AppError
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.UiState
import app.yomu.core.datastore.AppSettings
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.catalog.MetadataRepository
import app.yomu.data.source.AvailableExtension
import app.yomu.data.source.ExtensionManager
import app.yomu.data.tracking.TrackerManager
import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.catalog.DiscoverFilters
import app.yomu.domain.catalog.DiscoverOrder
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.Locale

/** Identifiable sections in the Discover tab whose visibility can be customized in Settings. */
enum class DiscoverSection(val id: String) {
    HERO("HERO"),
    TRENDING("TRENDING"),
    POPULAR("POPULAR"),
    NEW("NEW"),
    RECOMMENDED_EXTENSIONS("RECOMMENDED_EXTENSIONS"),
}

/** Tri-state tag filter on Discover items: excluded, required, or neutral. */
enum class TagFilterMode { INCLUDE, EXCLUDE }

data class DiscoverUiState(
    val order: DiscoverOrder = DiscoverOrder.TRENDING,
    val sections: Map<DiscoverOrder, UiState<List<TrackSearchResult>>> =
        DiscoverOrder.entries.associateWith { UiState.Loading },
    val availableGenres: List<String> = emptyList(),
    val includeTags: Set<String> = emptySet(),
    val excludeTags: Set<String> = emptySet(),
    val hideAdult: Boolean = true,
    val bannerStyle: String = "CARD",
    val autoRotate: Boolean = false,
    val hideAllCarousels: Boolean = false,
    val disabledCarousels: Set<String> = emptySet(),
    val recommendedExtensions: List<AvailableExtension> = emptyList(),
    val installingPkgs: Set<String> = emptySet(),
    val hasExtensionStores: Boolean = false,
    val surprising: Boolean = false,
    val refreshing: Boolean = false,
    val hasMore: Map<DiscoverOrder, Boolean> = emptyMap(),
    val loadingMore: Set<DiscoverOrder> = emptySet(),
    val loadMoreErrors: Map<DiscoverOrder, AppError> = emptyMap(),
    val fallbackCatalogItems: List<CatalogEntry> = emptyList(),
) {
    val activeSectionState: UiState<List<TrackSearchResult>>
        get() = sections[order] ?: UiState.Loading

    val activeFallbackService: TrackService?
        get() = filtered(order).firstOrNull()?.service?.takeIf { it != TrackService.ANILIST }

    val activeHasMore: Boolean
        get() = hasMore[order] == true

    val activeLoadingMore: Boolean
        get() = order in loadingMore

    val activeLoadMoreError: AppError?
        get() = loadMoreErrors[order]

    fun filtered(sectionOrder: DiscoverOrder): List<TrackSearchResult> =
        (sections[sectionOrder] as? UiState.Data)?.value.orEmpty()

    fun isSectionVisible(section: DiscoverSection): Boolean =
        !hideAllCarousels && section.id !in disabledCarousels
}

sealed interface DiscoverEvent {
    data class OpenTrackerTitle(val remoteId: Long, val service: TrackService = TrackService.ANILIST) : DiscoverEvent
    data class OpenCatalogTitle(val entryId: Long) : DiscoverEvent
    data class OpenGlobalSearch(val query: String) : DiscoverEvent
    data class Message(val error: AppError) : DiscoverEvent
}

/**
 * Coordinates the Discover tab: multi-carousel loading states, tri-state tag/adult filters,
 * full "Surprise me" local-or-tracker navigation, banner preferences, and recommended extensions.
 */
class DiscoverViewModel(
    private val metadata: MetadataRepository,
    private val settings: AppSettings,
    private val trackers: TrackerManager,
    private val extensions: ExtensionManager,
    private val catalog: CatalogRepository,
) : ViewModel() {
    private val selectedOrder = MutableStateFlow(DiscoverOrder.TRENDING)
    private val includeTags = MutableStateFlow<Set<String>>(emptySet())
    private val excludeTags = MutableStateFlow<Set<String>>(emptySet())
    private val rawSections = MutableStateFlow<Map<DiscoverOrder, UiState<List<TrackSearchResult>>>>(
        DiscoverOrder.entries.associateWith { UiState.Loading },
    )
    private val surprising = MutableStateFlow(false)
    private val refreshing = MutableStateFlow(false)
    private val sectionPages = MutableStateFlow<Map<DiscoverOrder, Int>>(emptyMap())
    private val sectionHasMore = MutableStateFlow<Map<DiscoverOrder, Boolean>>(emptyMap())
    private val loadingMoreOrders = MutableStateFlow<Set<DiscoverOrder>>(emptySet())
    private val loadMoreErrors = MutableStateFlow<Map<DiscoverOrder, AppError>>(emptyMap())
    private val loadJobs = HashMap<DiscoverOrder, Job>()
    private val loadMoreJobs = HashMap<DiscoverOrder, Job>()
    private var lastSurpriseRemoteId: Long? = null

    private val _events = Channel<DiscoverEvent>(Channel.BUFFERED)
    val events: Flow<DiscoverEvent> = _events.receiveAsFlow()

    private data class PrefSnapshot(
        val hideAdult: Boolean,
        val bannerStyle: String,
        val autoRotate: Boolean,
        val hideAllCarousels: Boolean,
        val disabledCarousels: Set<String>,
    )

    private val allowAdultFlow = combine(
        settings.contentPreference.flow,
        settings.hideNsfwInCatalogFeed.flow,
    ) { contentPref, hideNsfwInFeed ->
        contentPref != ContentPreference.SAFE && !hideNsfwInFeed
    }

    private suspend fun isAdultAllowed(): Boolean =
        settings.contentPreference.get() != ContentPreference.SAFE && !settings.hideNsfwInCatalogFeed.get()

    private val prefsFlow = combine(
        allowAdultFlow,
        settings.discoverBannerStyle.flow,
        settings.discoverBannerAutoRotate.flow,
        settings.discoverHiddenCarousels.flow,
        settings.discoverDisabledCarousels.flow,
    ) { allowAdult, style, rotate, hideAll, disabled ->
        PrefSnapshot(
            hideAdult = !allowAdult,
            bannerStyle = style,
            autoRotate = rotate,
            hideAllCarousels = hideAll,
            disabledCarousels = disabled,
        )
    }

    private data class ExtensionSnapshot(
        val recommended: List<AvailableExtension>,
        val installing: Set<String>,
        val hasStores: Boolean,
    )

    private val recommendedFlow = combine(
        extensions.available,
        extensions.installed,
        extensions.installing,
        extensions.stores,
        combine(allowAdultFlow, settings.extensionLanguages.flow) { allow, l -> allow to l },
    ) { available, installed, installing, stores, (allowNsfw, langs) ->
        val installedPkgs = installed.map { it.pkg }.toSet()
        val deviceLang = Locale.getDefault().language.lowercase()
        val preferred = langs.ifEmpty { setOfNotNull(deviceLang, "en") }.map { it.lowercase() }.toSet()

        val ranked = available
            .asSequence()
            .filter { it.isSupported && it.pkg !in installedPkgs }
            .filter { allowNsfw || !it.isNsfw }
            .sortedWith(
                compareByDescending<AvailableExtension> { ext ->
                    val extLangs = ext.languages.map { it.lowercase() }
                    when {
                        extLangs.any { it in preferred } -> 2
                        "all" in extLangs || "en" in extLangs -> 1
                        else -> 0
                    }
                }.thenBy { it.name.lowercase() },
            )
            .take(MAX_RECOMMENDED_EXTENSIONS)
            .toList()

        ExtensionSnapshot(
            recommended = ranked,
            installing = installing.keys,
            hasStores = stores.isNotEmpty(),
        )
    }

    private data class FilterSnapshot(
        val order: DiscoverOrder,
        val include: Set<String>,
        val exclude: Set<String>,
        val sections: Map<DiscoverOrder, UiState<List<TrackSearchResult>>>,
    )

    private val filterSnapshotFlow = combine(selectedOrder, includeTags, excludeTags, rawSections) { order, inc, exc, raw ->
        FilterSnapshot(order, inc, exc, raw)
    }

    private data class PaginationSnapshot(
        val refreshing: Boolean,
        val hasMore: Map<DiscoverOrder, Boolean>,
        val loadingMore: Set<DiscoverOrder>,
        val errors: Map<DiscoverOrder, AppError>,
        val surprising: Boolean,
    )

    private val paginationFlow = combine(
        refreshing,
        sectionHasMore,
        loadingMoreOrders,
        loadMoreErrors,
        surprising,
    ) { isRefreshing, hasMore, loadingMore, errors, isSurprising ->
        PaginationSnapshot(isRefreshing, hasMore, loadingMore, errors, isSurprising)
    }

    private val localFallbackFlow: Flow<List<CatalogEntry>> = combine(
        catalog.observeRecentItems(MAX_LOCAL_FALLBACK).onStart { emit(emptyList()) },
        catalog.observeFavorites().onStart { emit(emptyList()) },
    ) { recent, favs ->
        (recent + favs).distinctBy { it.id }.take(MAX_LOCAL_FALLBACK)
    }.onStart { emit(emptyList()) }

    val state: StateFlow<DiscoverUiState> = combine(filterSnapshotFlow, prefsFlow, recommendedFlow) { snap, prefs, ext ->
        val filters = DiscoverFilters(snap.include, snap.exclude, prefs.hideAdult)
        val filteredSections = LinkedHashMap<DiscoverOrder, UiState<List<TrackSearchResult>>>()
        val genres = LinkedHashSet<String>()

        DiscoverOrder.entries.forEach { order ->
            when (val raw = snap.sections[order] ?: UiState.Loading) {
                is UiState.Loading -> filteredSections[order] = UiState.Loading
                is UiState.Error -> filteredSections[order] = raw
                is UiState.Empty -> filteredSections[order] = UiState.Empty
                is UiState.Data -> {
                    raw.value.forEach { item -> genres.addAll(item.tags) }
                    val matches = raw.value.filter { filters.accepts(it.tags.toSet()) }
                    filteredSections[order] = if (matches.isEmpty()) UiState.Empty else UiState.Data(matches)
                }
            }
        }
        genres.addAll(snap.include)
        genres.addAll(snap.exclude)

        DiscoverUiState(
            order = snap.order,
            sections = filteredSections,
            availableGenres = genres.sorted(),
            includeTags = snap.include,
            excludeTags = snap.exclude,
            hideAdult = prefs.hideAdult,
            bannerStyle = prefs.bannerStyle,
            autoRotate = prefs.autoRotate,
            hideAllCarousels = prefs.hideAllCarousels,
            disabledCarousels = prefs.disabledCarousels,
            recommendedExtensions = ext.recommended,
            installingPkgs = ext.installing,
            hasExtensionStores = ext.hasStores,
            surprising = false,
        )
    }.combine(paginationFlow) { ui, page ->
        ui.copy(
            surprising = page.surprising,
            refreshing = page.refreshing,
            hasMore = page.hasMore,
            loadingMore = page.loadingMore,
            loadMoreErrors = page.errors,
        )
    }.combine(localFallbackFlow) { ui, localFallback ->
        ui.copy(fallbackCatalogItems = localFallback)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverUiState())

    init {
        viewModelScope.launch {
            allowAdultFlow
                .distinctUntilChanged()
                .collect { allowAdult ->
                    // Under Data Saver load only the visible tab eagerly and secondary tabs on selection;
                    // otherwise populate all Discover carousels in parallel.
                    rawSections.value = emptyMap()
                    if (app.yomu.core.network.DataSaver.active) {
                        loadSection(selectedOrder.value, allowAdult)
                    } else {
                        DiscoverOrder.entries.forEach { loadSection(it, allowAdult) }
                    }
                }
        }
    }

    fun setOrder(order: DiscoverOrder) {
        selectedOrder.value = order
        val state = rawSections.value[order]
        if (state == null || state is UiState.Error) retry(order)
    }

    /** Cycles a tag filter: neutral -> include -> exclude -> neutral. */
    fun cycleTag(tag: String) {
        val inc = includeTags.value
        val exc = excludeTags.value
        when {
            tag in inc -> {
                includeTags.value = inc - tag
                excludeTags.value = exc + tag
            }
            tag in exc -> {
                excludeTags.value = exc - tag
            }
            else -> {
                includeTags.value = inc + tag
            }
        }
    }

    fun setTagMode(tag: String, mode: TagFilterMode?) {
        includeTags.update { if (mode == TagFilterMode.INCLUDE) it + tag else it - tag }
        excludeTags.update { if (mode == TagFilterMode.EXCLUDE) it + tag else it - tag }
    }

    fun clearTagFilters() {
        includeTags.value = emptySet()
        excludeTags.value = emptySet()
    }

    fun retry(order: DiscoverOrder = selectedOrder.value) {
        viewModelScope.launch {
            loadSection(order, isAdultAllowed())
        }
    }

    fun retryAll() {
        viewModelScope.launch {
            val allowAdult = isAdultAllowed()
            DiscoverOrder.entries.forEach { loadSection(it, allowAdult) }
        }
    }

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                val allowAdult = isAdultAllowed()
                DiscoverOrder.entries.forEach { loadSection(it, allowAdult, keepExistingOnRefresh = true) }
                kotlinx.coroutines.withTimeoutOrNull(1_200L) {
                    loadJobs[selectedOrder.value]?.join()
                }
            } finally {
                refreshing.value = false
            }
        }
    }

    fun loadMore(order: DiscoverOrder = selectedOrder.value) {
        if (loadJobs[order]?.isActive == true || order in loadingMoreOrders.value) return
        if (sectionHasMore.value[order] != true) return
        val existing = (rawSections.value[order] as? UiState.Data)?.value ?: return
        val nextPage = (sectionPages.value[order] ?: 1) + 1
        loadMoreJobs[order]?.cancel()
        loadingMoreOrders.update { it + order }
        loadMoreErrors.update { it - order }
        loadMoreJobs[order] = viewModelScope.launch(ScreenErrors) {
            try {
                val page = metadata.browseDiscoverPage(order, isAdultAllowed(), nextPage)
                ensureActive()
                val merged = (existing + page.items).distinctBy { it.remoteId }
                val hasMore = page.hasMore && merged.size > existing.size
                sectionPages.update { it + (order to nextPage) }
                sectionHasMore.update { it + (order to hasMore) }
                rawSections.update { it + (order to UiState.Data(merged)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadMoreErrors.update { it + (order to AppError.from(e)) }
            } finally {
                loadingMoreOrders.update { it - order }
            }
        }
    }

    fun installExtension(ext: AvailableExtension) {
        viewModelScope.launch(ScreenErrors) {
            runCatching { extensions.install(ext) }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    _events.send(DiscoverEvent.Message(AppError.from(e)))
                }
        }
    }

    /**
     * Picks a random title respecting active tag/adult filters; opens its local catalog entry if linked,
     * otherwise its tracker title page, falling back to local library or global search when offline.
     */
    fun surpriseMe() {
        if (surprising.value) return
        viewModelScope.launch(ScreenErrors) {
            surprising.value = true
            try {
                val snap = state.value
                var pool = snap.filtered(snap.order)
                if (pool.isEmpty()) {
                    pool = DiscoverOrder.entries.flatMap { snap.filtered(it) }.distinctBy { it.remoteId }
                }
                if (pool.isEmpty()) {
                    val allowAdult = !snap.hideAdult
                    val fetched = try {
                        metadata.browseDiscover(snap.order, allowAdult)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        emptyList()
                    }
                    val filters = DiscoverFilters(snap.includeTags, snap.excludeTags, snap.hideAdult)
                    pool = fetched.filter { filters.accepts(it.tags.toSet()) }
                }

                if (pool.isNotEmpty()) {
                    val selectable = if (pool.size > 1 && lastSurpriseRemoteId != null) {
                        pool.filter { it.remoteId != lastSurpriseRemoteId }.ifEmpty { pool }
                    } else pool
                    val picked = selectable.random()
                    lastSurpriseRemoteId = picked.remoteId
                    val localId = trackers.localItemId(picked.service, picked.remoteId)
                    if (localId != null) {
                        _events.send(DiscoverEvent.OpenCatalogTitle(localId))
                    } else {
                        _events.send(DiscoverEvent.OpenTrackerTitle(picked.remoteId, picked.service))
                    }
                    return@launch
                }

                val localFallback = catalog.observeFavorites().firstOrNull().orEmpty()
                if (localFallback.isNotEmpty()) {
                    _events.send(DiscoverEvent.OpenCatalogTitle(localFallback.random().id))
                    return@launch
                }

                val err = (snap.activeSectionState as? UiState.Error)?.error
                    ?: AppError.from(IllegalStateException("No titles available"))
                _events.send(DiscoverEvent.Message(err))
            } finally {
                surprising.value = false
            }
        }
    }

    private fun loadSection(order: DiscoverOrder, allowAdult: Boolean, keepExistingOnRefresh: Boolean = false) {
        loadJobs[order]?.cancel()
        loadMoreJobs[order]?.cancel()
        loadingMoreOrders.update { it - order }
        loadMoreErrors.update { it - order }
        val keepExisting = keepExistingOnRefresh && rawSections.value[order] is UiState.Data
        if (!keepExisting) {
            rawSections.update { it + (order to UiState.Loading) }
            sectionHasMore.update { it - order }
        }
        loadJobs[order] = viewModelScope.launch(ScreenErrors) {
            try {
                val response = metadata.browseDiscover(order, allowAdult)
                ensureActive()
                val items = response.distinctBy { it.remoteId }
                sectionPages.update { it + (order to 1) }
                sectionHasMore.update { it + (order to (response.size >= PAGE_SIZE)) }
                rawSections.update {
                    it + (order to if (items.isEmpty()) UiState.Empty else UiState.Data(items))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!keepExisting) {
                    rawSections.update { it + (order to UiState.Error(AppError.from(e))) }
                } else {
                    _events.send(DiscoverEvent.Message(AppError.from(e)))
                }
            }
        }
    }

    companion object {
        private const val MAX_RECOMMENDED_EXTENSIONS = 8
        private const val PAGE_SIZE = 30
        private const val MAX_LOCAL_FALLBACK = 20
    }
}
