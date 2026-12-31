package app.yomu.feature.catalog

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.paging.cachedIn
import app.yomu.core.common.AppError
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.UiState
import app.yomu.core.common.runCatchingApp
import app.yomu.core.database.TrackEntity
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.stateIn
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.audio.AudiobookStore
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.catalog.CatalogRepository.BrowseMode
import app.yomu.data.catalog.GlobalSearchResult
import app.yomu.data.catalog.HistoryEntry
import app.yomu.data.catalog.MetadataRepository
import app.yomu.data.catalog.SearchTagSnapshot
import app.yomu.data.download.DownloadRepository
import app.yomu.data.library.ImportOutcome
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.ExtensionStatus
import app.yomu.data.source.SourceHealth
import app.yomu.domain.model.PersonalMark
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.SourceManager
import app.yomu.data.tracking.TrackerManager
import app.yomu.data.work.UpdateWorker
import app.yomu.data.work.WorkScheduler
import app.yomu.domain.catalog.ChapterDisplay
import app.yomu.domain.catalog.ChapterNavigation
import app.yomu.domain.catalog.ChapterOrder
import app.yomu.domain.catalog.ChapterSortMode
import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.catalog.DiscoverFilters
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.catalog.LibraryDisplay
import app.yomu.domain.catalog.LibrarySortMode
import app.yomu.domain.catalog.NaturalOrder
import app.yomu.domain.catalog.SearchTagsLayout
import app.yomu.domain.catalog.SourceListFilter
import app.yomu.domain.catalog.SourceSortMode
import app.yomu.domain.model.BookCollection
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ChapterInfo
import app.yomu.domain.model.ContentType
import app.yomu.domain.model.MetadataAvailability
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.model.MetadataProviderState
import app.yomu.domain.model.MetadataUnavailableException
import app.yomu.domain.model.DownloadItem
import app.yomu.domain.model.DownloadStatus
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.RelatedTitle
import app.yomu.domain.model.TrackerPage
import app.yomu.domain.model.TrackerPerson
import app.yomu.domain.model.TrackerRecommendation
import app.yomu.domain.model.TrackerSection
import app.yomu.domain.model.TrackerTitleDetails
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackMatcher
import app.yomu.domain.tracking.TrackPrompt
import app.yomu.domain.tracking.TrackQuery
import app.yomu.domain.tracking.TrackQueryType
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import app.yomu.source.CatalogSource
import app.yomu.source.FilterList
import app.yomu.source.HttpSource
import app.yomu.source.ItemsPage
import app.yomu.source.ProbeResult
import app.yomu.source.SBookLink
import app.yomu.source.SItem
import app.yomu.source.SourceCapabilities
import app.yomu.source.SourceContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.io.File

/**
 * A screen state from [this] flow. The mapping, filtering and sorting run on a background thread (1.8.0): they ran on
 * the main thread before, so opening the catalog with thousands of sources froze the app for a moment.
 */
private fun <T> Flow<T>.state(vm: ViewModel, initial: T): StateFlow<T> =
    flowOn(Dispatchers.Default).stateIn(vm.viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

/** Waits for a pause in typing before filtering again (no work on every key press); clearing applies at once. */
@OptIn(FlowPreview::class)
private fun Flow<String>.debounceTyping(): Flow<String> = debounce { if (it.isEmpty()) 0L else 150L }

/** One-shot UI events shared by catalog screens. */
sealed interface CatalogEvent {
    data class Message(val res: Int, val arg: String? = null) : CatalogEvent

    /** A plural message with a count ([res] is a plurals resource). */
    data class Count(val res: Int, val count: Int) : CatalogEvent
    data class Failure(val error: Throwable) : CatalogEvent
    data class OpenTitle(val entryId: Long) : CatalogEvent

    /** A library book to open (an audiobook added from a catalog title). */
    data class OpenBook(val bookId: Long) : CatalogEvent
}

// region Catalog home

/** The message shown for a connection check that did not succeed; [ProbeResult.Recognised] never reaches it. */
internal fun ProbeResult.message(): Int = when (this) {
    is ProbeResult.Recognised -> R.string.catalog_opds_probe_ok
    is ProbeResult.Unsupported -> R.string.catalog_opds_probe_unsupported
    ProbeResult.NeedsAuth -> R.string.catalog_opds_probe_auth
    ProbeResult.NeedsBrowser -> R.string.catalog_opds_probe_browser
    is ProbeResult.InvalidUrl -> R.string.opds_url_invalid
    ProbeResult.NetworkError -> R.string.catalog_opds_probe_network
    ProbeResult.NoAudioEpisodes -> R.string.connection_error_no_episodes
    is ProbeResult.HttpFailure -> when (status) {
        403 -> R.string.connection_error_access
        404, 410 -> R.string.connection_error_missing
        429 -> R.string.connection_error_rate
        in 500..599 -> R.string.connection_error_server
        else -> R.string.connection_error_http
    }
    is ProbeResult.TransportFailure -> when (issue) {
        ProbeResult.TransportIssue.TIMEOUT -> R.string.connection_error_timeout
        ProbeResult.TransportIssue.DNS -> R.string.connection_error_dns
        ProbeResult.TransportIssue.CONNECTION -> R.string.connection_error_connect
        ProbeResult.TransportIssue.TLS -> R.string.connection_error_tls
        ProbeResult.TransportIssue.REDIRECT -> R.string.connection_error_redirect
    }
    is ProbeResult.ApiMismatch -> R.string.catalog_opds_probe_unsupported
}

/** Pinned sources first, then by [sort]; ties by name. */
internal fun sourceComparator(sort: SourceSortMode, deviceLanguage: String = java.util.Locale.getDefault().language): Comparator<SourceInfo> {
    val byName = compareBy(NaturalOrder) { s: SourceInfo -> s.name }
    val main: Comparator<SourceInfo> = when (sort) {
        SourceSortMode.RECENT -> compareByDescending { it.lastUsedAt }
        SourceSortMode.NAME -> byName
        SourceSortMode.LANGUAGE -> compareBy<SourceInfo> { s -> if (s.lang == deviceLanguage || s.lang.startsWith("$deviceLanguage-")) 0 else 1 }
            .thenBy { languageName(it.lang).lowercase() }
    }
    return compareByDescending<SourceInfo> { it.pinned }.then(main).then(byName)
}

/** The chapter's own number ("39", "39.1") as the source reports it, never its position in the filtered list. */
fun ChapterInfo.numberLabel(): String? = number.takeIf { it > 0f }?.let { n ->
    if (n % 1f == 0f) n.toInt().toString() else n.toString().trimEnd('0').trimEnd('.')
}

data class CatalogSourceListing(
    val sources: List<SourceInfo> = emptyList(),
    val excludedCount: Int = 0,
    val showingExcluded: Boolean = false,
    val loaded: Boolean = false,
)

class CatalogHomeViewModel(
    private val context: Context,
    private val sources: SourceManager,
    private val catalog: CatalogRepository,
    private val settings: AppSettings,
    private val downloads: DownloadRepository,
    extensions: ExtensionManager,
) : ViewModel() {
    private val _events = Channel<CatalogEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** Shown languages; contains [SourceManager.ALL_LANGUAGES] when every language is shown. */
    private val catalogLanguages = settings.catalogLanguages.flow
        .map { it.ifEmpty { setOf(SourceManager.ALL_LANGUAGES) } }
    val languages: StateFlow<Set<String>> = catalogLanguages.state(this, setOf(SourceManager.ALL_LANGUAGES))

    /** Device language and English first, then the others by name: the chips do not jump around when toggled. */
    val allLanguages: StateFlow<List<String>> = sources.infos
        .map { infos -> infos.map { it.lang }.distinct() }
        .distinctUntilChanged()
        .map { langs ->
            val device = java.util.Locale.getDefault().language
            langs.filter { it.isNotBlank() && it != "all" }.sortedWith(
                compareBy<String> { l -> if (l == device || l.startsWith("$device-")) 0 else if (l == "en") 1 else if (l == "multi") 3 else 2 }
                    .thenBy { l -> languageName(l).lowercase() },
            )
        }
        .state(this, emptyList())

    /** Number of sources per language, for the language list of the filters. */
    val languageCounts: StateFlow<Map<String, Int>> = sources.infos
        .map { infos -> infos.groupingBy { it.lang }.eachCount() }
        .state(this, emptyMap())

    /** Filters of the source list besides the languages: content, kind, pinned, 18+… (kept in the settings). */
    val sourceFilter: StateFlow<SourceListFilter> = settings.catalogSourceFilter.stateIn(viewModelScope)

    /** Order of the source list. */
    val sourceSort: StateFlow<SourceSortMode> = settings.sourceSort.stateIn(viewModelScope)

    /** Sources as a grid of icons (B1). */
    val sourceGrid: StateFlow<Boolean> = settings.catalogSourcesGrid.stateIn(viewModelScope)

    fun setSourceGrid(grid: Boolean) = viewModelScope.launch(ScreenErrors) { settings.catalogSourcesGrid.set(grid) }

    /** Filter of the source list by name. */
    val sourceQuery = MutableStateFlow("")
    private val includeExcludedSources = MutableStateFlow(false)

    fun showExcludedSources(show: Boolean) {
        includeExcludedSources.value = show
    }

    private val _refreshingSources = MutableStateFlow(false)
    val refreshingSources = _refreshingSources.asStateFlow()

    fun refreshSources() = viewModelScope.launch(ScreenErrors) {
        if (!_refreshingSources.compareAndSet(expect = false, update = true)) return@launch
        try {
            runCatchingApp { sources.refreshExtensions() }
                .onFailure { _events.send(CatalogEvent.Failure(it)) }
        } finally {
            _refreshingSources.value = false
        }
    }

    /** Recent failures per source, for the "not responding" hint. */
    val health: StateFlow<Map<Long, SourceHealth>> = catalog.health
    private val _checkingSources = MutableStateFlow<Set<Long>>(emptySet())
    val checkingSources = _checkingSources.asStateFlow()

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

    /** Ids of the sources that do not answer, for "hide sources that don't respond". */
    private val unstableIds = catalog.health.map { h -> h.filterValues { it.unstable }.keys }.distinctUntilChanged()

    val sourceListing: StateFlow<CatalogSourceListing> = combine(
        sources.infos,
        catalogLanguages,
        settings.sourceSort.flow,
        combine(sourceQuery.debounceTyping(), includeExcludedSources) { query, include -> query to include },
        combine(settings.catalogSourceFilter.flow, unstableIds) { f, u -> f to u },
    ) { infos, langs, sort, (q, include), (filter, unstable) ->
        val tokens = q.trim().split(Regex("\\s+")).filter(String::isNotEmpty)
        val matches = if (tokens.isEmpty()) infos else infos.filter { s ->
            tokens.all { word ->
                s.name.contains(word, ignoreCase = true) ||
                    s.extensionName?.contains(word, ignoreCase = true) == true ||
                    s.lang.equals(word, ignoreCase = true) ||
                    languageName(s.lang).contains(word, ignoreCase = true)
            }
        }
        val visible = matches.filter { s ->
            sources.isShown(s, langs) &&
                filter.matches(s.content.name, s.kind.name, s.pinned, s.enabled, s.isNsfw, s.id in unstable, s.hidden)
        }
        CatalogSourceListing(
            sources = (if (include) matches else visible).sortedWith(sourceComparator(sort)),
            excludedCount = matches.size - visible.size,
            showingExcluded = include,
            loaded = true,
        )
    }
        .state(this, CatalogSourceListing())

    /**
     * The screen may draw its content: [SourceManager.ready] and the source list having produced its first value.
     * Derived from [sourceListing] so [ready] can never flip to true before the first loaded listing is in state.
     */
    val ready: StateFlow<Boolean> = combine(sources.ready, sourceListing) { r, listing -> r && listing.loaded }
        .state(this, false)

    /** Sort and filters of the library tab. */
    val libraryDisplay: StateFlow<LibraryDisplay> = settings.libraryDisplay.stateIn(viewModelScope)
    private val allFavorites: StateFlow<List<CatalogEntry>> = catalog.homeFavorites.state(this, emptyList())

    /** Library titles, sorted and filtered by [libraryDisplay]. */
    val favorites: StateFlow<List<CatalogEntry>> = combine(allFavorites, settings.libraryDisplay.flow) { list, d -> d.apply(list) }.state(this, emptyList())

    /** Number of library titles before filtering. */
    val libraryTotal: StateFlow<Int> = allFavorites.map { it.size }.state(this, 0)

    /** The library tabs (shared with the books) and the tabs of each online title. */
    val tabs: StateFlow<List<BookCollection>> = catalog.tabs.observe().state(this, emptyList())
    val tabMembers: StateFlow<Map<Long, Set<Long>>> = catalog.tabs.observeOnline().state(this, emptyMap())
    val updatesLoaded: StateFlow<List<HistoryEntry>?> = catalog.observeUpdates()
        .map<List<HistoryEntry>, List<HistoryEntry>?> { it }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)
    val updates: StateFlow<List<HistoryEntry>> = updatesLoaded.map { it.orEmpty() }.state(this, emptyList())
    val history: StateFlow<List<HistoryEntry>> = catalog.observeHistory().state(this, emptyList())
    val newCount: StateFlow<Int> = catalog.observeNewCount().state(this, 0)
    val incognito: StateFlow<Boolean> = settings.incognito.stateIn(viewModelScope)
    /** Number of installed extensions with a newer version, shown on the Extensions button. */
    val extensionUpdates: StateFlow<Int> = extensions.updates.map { it.size }.state(this, 0)

    val installedAdultSourcesHidden: StateFlow<Boolean> =
        combine(settings.contentPreference.flow, extensions.installed) { preference, installed ->
            !preference.allows(adult = true) && installed.any { it.status == ExtensionStatus.LOADED && it.isNsfw }
        }.state(this, false)

    fun showInstalledAdultSources() = viewModelScope.launch(ScreenErrors) {
        settings.contentPreference.update { if (it == ContentPreference.SAFE) ContentPreference.MIXED else it }
    }

    val localConfigured: Boolean get() = sources.local.isConfigured

    fun toggleLanguage(lang: String) = viewModelScope.launch(ScreenErrors) {
        settings.catalogLanguages.update { stored ->
            val base = stored - SourceManager.ALL_LANGUAGES
            (if (lang in base) base - lang else base + lang).ifEmpty { setOf(SourceManager.ALL_LANGUAGES) }
        }
    }

    /** "All languages". */
    fun clearLanguages() = viewModelScope.launch(ScreenErrors) { settings.catalogLanguages.set(setOf(SourceManager.ALL_LANGUAGES)) }

    /** Shows only the sources in [langs] (an empty set: all languages). */
    fun setLanguages(langs: Set<String>) = viewModelScope.launch(ScreenErrors) {
        settings.catalogLanguages.set(langs.ifEmpty { setOf(SourceManager.ALL_LANGUAGES) })
    }

    /** The device language and English. */
    fun defaultLanguages() = viewModelScope.launch(ScreenErrors) {
        settings.catalogLanguages.set(SourceManager.effectiveLanguages(emptySet(), allLanguages.value))
    }

    fun updateSourceFilter(transform: (SourceListFilter) -> SourceListFilter) = viewModelScope.launch(ScreenErrors) {
        settings.catalogSourceFilter.update(transform)
    }

    /** Every source again: no filters, all languages. */
    fun resetSourceFilters() = viewModelScope.launch(ScreenErrors) {
        showExcludedSources(false)
        settings.catalogSourceFilter.set(SourceListFilter())
        settings.catalogLanguages.set(setOf(SourceManager.ALL_LANGUAGES))
    }
    fun setPinned(id: Long, pinned: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setPinned(id, pinned) }
    fun setEnabled(id: Long, enabled: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setEnabled(id, enabled) }
    fun setHidden(id: Long, hidden: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setHidden(id, hidden) }

    /** Bulk editor: the same change for every selected source. */
    fun setPinned(ids: Collection<Long>, pinned: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setPinned(ids, pinned) }
    fun setEnabled(ids: Collection<Long>, enabled: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setEnabled(ids, enabled) }
    fun setHidden(ids: Collection<Long>, hidden: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setHidden(ids, hidden) }
    fun setExtensionHidden(pkg: String, hidden: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setExtensionHidden(pkg, hidden) }
    fun setExtensionsHidden(packages: Set<String>, hidden: Boolean) = viewModelScope.launch(ScreenErrors) {
        sources.setExtensionsHidden(packages, hidden)
    }
    fun unhideAllSources() = viewModelScope.launch(ScreenErrors) { sources.unhideAll() }
    fun setIncognito(value: Boolean) = viewModelScope.launch(ScreenErrors) { settings.incognito.set(value) }

    fun addOpds(name: String, url: String, user: String?, password: String?) = viewModelScope.launch(ScreenErrors) {
        // The connection is checked before it is saved: a catalogue that answers with an error page used to be added
        // as "installed" and only failed when the user opened it.
        val probe = catalog.probeConnection(
            url = url.trim(),
            username = user?.ifBlank { null },
            password = password?.ifBlank { null },
        )
        if (probe !is ProbeResult.Recognised) {
            _events.send(CatalogEvent.Message(probe.message(), (probe as? ProbeResult.HttpFailure)?.status?.toString()))
            return@launch
        }
        runCatchingApp { sources.addOpds(name.trim().ifBlank { url.substringAfter("://").substringBefore('/') }, url.trim(), user?.ifBlank { null }, password?.ifBlank { null }) }
            .onSuccess { _events.send(CatalogEvent.Message(R.string.catalog_opds_added)) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun removeOpds(id: Long) = viewModelScope.launch(ScreenErrors) {
        when (val result = sources.removeSource(id)) {
            app.yomu.data.source.RemoveSourceResult.Removed -> _events.send(CatalogEvent.Message(R.string.source_removed))
            is app.yomu.data.source.RemoveSourceResult.BlockedByLibraryTitles ->
                _events.send(CatalogEvent.Count(R.plurals.source_remove_blocked_titles, result.count))
            app.yomu.data.source.RemoveSourceResult.NotRemovable -> Unit
        }
    }

    fun configureLocal(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        runCatchingApp { sources.configureLocal(uri.toString()) }
            .onSuccess { _events.send(CatalogEvent.Message(R.string.catalog_local_configured)) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun checkUpdates() {
        UpdateWorker.runNow(context)
        _events.trySend(CatalogEvent.Message(R.string.catalog_updates_started))
    }

    fun removeHistory(chapterId: Long) = viewModelScope.launch(ScreenErrors) { catalog.removeHistory(chapterId) }
    fun clearHistory() = viewModelScope.launch(ScreenErrors) { catalog.clearHistory() }

    /** Feed multi-selection: chapter ids are the identity of a record, the same one the reader uses. */
    fun setChaptersRead(ids: Collection<Long>, read: Boolean) = viewModelScope.launch(ScreenErrors) {
        if (ids.isNotEmpty()) catalog.setRead(ids, read)
    }

    fun downloadChapters(ids: Collection<Long>) = viewModelScope.launch(ScreenErrors) {
        val chapters = ids.mapNotNull { catalog.chapter(it) }
        chapters.groupBy { it.entryId }.forEach { (entryId, list) -> downloads.enqueueChapters(entryId, list.map { it.id }) }
    }

    fun removeHistory(ids: Collection<Long>) = viewModelScope.launch(ScreenErrors) {
        if (ids.isEmpty()) return@launch
        ids.forEach { catalog.removeHistory(it) }
    }

    /** Creates a library tab; [addEntries] join it right away. */
    fun createTab(name: String, addEntries: Collection<Long> = emptyList()) = viewModelScope.launch(ScreenErrors) {
        if (name.isBlank()) return@launch
        val id = catalog.tabs.create(name)
        catalog.tabs.setOnline(addEntries, id, true)
    }
    fun renameTab(id: Long, name: String) = viewModelScope.launch(ScreenErrors) { if (name.isNotBlank()) catalog.tabs.rename(id, name) }
    fun deleteTab(id: Long) = viewModelScope.launch(ScreenErrors) { catalog.tabs.delete(id) }
    fun moveTab(id: Long, delta: Int) = viewModelScope.launch(ScreenErrors) { catalog.tabs.move(id, delta) }

    /** Adds the titles to the tab or takes them out of it. */
    fun setTab(entryIds: Collection<Long>, tabId: Long, member: Boolean) = viewModelScope.launch(ScreenErrors) { catalog.tabs.setOnline(entryIds, tabId, member) }
    fun removeFromLibrary(entryIds: Collection<Long>) = viewModelScope.launch(ScreenErrors) {
        entryIds.forEach { catalog.setFavorite(it, false) }
        val pinKeys = entryIds.map { "online:$it" }.toSet()
        settings.libraryPins.update { it - pinKeys }
    }

    val libraryPins: StateFlow<Set<String>> = settings.libraryPins.stateIn(viewModelScope)

    fun togglePin(key: String) = viewModelScope.launch(ScreenErrors) {
        settings.libraryPins.update { if (key in it) it - key else it + key }
    }

    fun setSourceSort(mode: SourceSortMode) = viewModelScope.launch(ScreenErrors) { settings.sourceSort.set(mode) }

    /** Sorts the library by [mode]; picking the current mode again flips the direction. */
    fun setLibrarySort(mode: LibrarySortMode) = viewModelScope.launch(ScreenErrors) {
        settings.libraryDisplay.update { d -> if (d.sort == mode) d.copy(descending = !d.descending) else d.copy(sort = mode, descending = mode.defaultDescending) }
    }

    fun updateLibraryDisplay(transform: (LibraryDisplay) -> LibraryDisplay) = viewModelScope.launch(ScreenErrors) { settings.libraryDisplay.update(transform) }

    /** Queues the unread chapters of the titles (one release each, hidden groups skipped). */
    fun downloadUnread(entryIds: Collection<Long>) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { entryIds.sumOf { downloads.enqueueUnread(it) } }
            .onSuccess { n ->
                _events.send(if (n > 0) CatalogEvent.Count(R.plurals.title_download_queued_count, n) else CatalogEvent.Message(R.string.title_download_nothing))
            }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }
}

// endregion

// region Source browsing

/**
 * Paging source over a catalog source: pages are numbered from 1. Titles already shown on an earlier page are dropped
 * (sites often shift their lists while you scroll), and paging stops when a site returns a page of repeats only
 * (some ignore the page number and send the first page again).
 */
class SourcePagingSource(private val loader: suspend (Int) -> ItemsPage) : PagingSource<Int, SItem>() {
    private val seen = HashSet<String>()

    override fun getRefreshKey(state: PagingState<Int, SItem>): Int? = null

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, SItem> {
        val page = params.key ?: 1
        return try {
            val result = loader(page)
            val fresh = synchronized(seen) { result.items.filter { seen.add(it.url) } }
            val more = result.hasNextPage && fresh.isNotEmpty()
            LoadResult.Page(fresh, prevKey = null, nextKey = if (more) page + 1 else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Errors too (an extension built for another app version): the list shows them instead of crashing.
            LoadResult.Error(AppError.from(e))
        }
    }
}

enum class BrowseTab { POPULAR, LATEST, SEARCH }

private val NotLoading: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
private val NoVariants: StateFlow<List<SourceVariant>> = MutableStateFlow(emptyList<SourceVariant>()).asStateFlow()
private val NoFilterTemplates: StateFlow<List<FilterTemplate>> = MutableStateFlow(emptyList<FilterTemplate>()).asStateFlow()

/** One language of a source that comes in several (an extension with a source per language). */
data class SourceVariant(val sourceId: Long, val lang: String)

/** The languages of one source (1.9.0): the sources of one extension or the built-in ones with the same name and content. */
internal object SourceVariants {
    fun of(list: List<SourceInfo>, id: Long): List<SourceVariant> {
        val current = list.firstOrNull { it.id == id } ?: return emptyList()
        if (current.kind != SourceInfo.Kind.EXTENSION && current.kind != SourceInfo.Kind.BUILT_IN) return emptyList()
        val same = list.filter {
            it.kind == current.kind && it.extensionPkg == current.extensionPkg && it.content == current.content &&
                it.name.equals(current.name, ignoreCase = true) && (it.enabled || it.id == id)
        }
        // One per language; the open one stands for its language when two share it.
        val perLang = same.groupBy { it.lang.lowercase() }.values.map { group -> group.firstOrNull { it.id == id } ?: group.first() }
        if (perLang.size < 2) return emptyList()
        return perLang
            .sortedWith(compareBy<SourceInfo>({ !isMultiLang(it.lang) }, { languageName(it.lang) }))
            .map { SourceVariant(it.id, it.lang) }
    }

    fun isMultiLang(lang: String): Boolean = lang.isBlank() || lang == "all" || lang == "multi"
}

/** One run of the Search tab: its own list of pages, made when the search was started. */
class SearchResults(val id: Int, val query: String, val items: Flow<PagingData<SItem>>)

/** What the browse screen of a source needs from its view model (the screenshot tests use a fake). */
interface BrowseModel {
    val sourceId: Long
    val exists: Boolean
    val title: String
    val isNavigation: Boolean
    val supportsSearch: Boolean
    val content: SourceContent
    val webUrl: String?

    /** Tabs of the screen in order: popular, latest (when the source has it), search. A navigation list has one. */
    val tabs: List<BrowseTab>
    val initialTab: BrowseTab

    /** Popular titles, or the entries of a navigation list. */
    val popular: Flow<PagingData<SItem>>
    val latest: Flow<PagingData<SItem>>

    /** The last search; null until the first one (the Search tab then shows recent searches and the filters). */
    val results: StateFlow<SearchResults?>
    val query: MutableStateFlow<String>
    val filters: StateFlow<FilterList>

    /** Bumped on every filter edit so that Compose re-reads the mutable filter states. */
    val filterVersion: StateFlow<Int>

    /**
     * Bumped only when the filters are replaced or put back (reset, reload, tags that arrived): the panel then reads
     * every control again. A single edit redraws only its own control (1.8.0).
     */
    val filterEpoch: StateFlow<Int> get() = filterVersion

    /** The source is still building its filters (some extensions load their tags in the background). */
    val filtersLoading: StateFlow<Boolean> get() = NotLoading

    /** Named filter sets of this source, in the order they were saved; empty for a source without filters. */
    val filterTemplates: StateFlow<List<FilterTemplate>> get() = NoFilterTemplates

    /** Filters that differ from the source's defaults (chips above the results, the badge on the filter button). */
    val activeFilters: StateFlow<List<ActiveFilter>>

    /** The same source in its other languages, for the language switch of the top bar (1.9.0); empty for most. */
    val variants: StateFlow<List<SourceVariant>> get() = NoVariants

    /** Saves the chosen filters as those of [targetId], another language of this source, before switching to it. */
    suspend fun carryFiltersTo(targetId: Long) = Unit
    val searchHistory: StateFlow<List<String>>
    val inLibrary: StateFlow<Set<String>>
    val events: Flow<CatalogEvent>
    fun submit()
    fun searchFromHistory(q: String)
    fun clearSearchHistory()
    fun removeSearchQuery(query: String)
    fun onFilterChanged()
    fun resetFilters()

    /** Saves the chosen filters under [name]; a name already used is replaced. */
    fun saveFilterTemplate(name: String) = Unit

    /** Applies a saved set to the panel; the page is not searched again until "Show results". */
    fun applyFilterTemplate(name: String) = Unit

    fun deleteFilterTemplate(name: String) = Unit

    /** Asks the source for its filters again, keeping the choices (for "press reset to load the tags" sources). */
    fun reloadFilters() = Unit
    fun resetFilter(path: List<Int>)
    fun clearFilters()
    fun open(item: SItem)
    fun toggleLibrary(item: SItem)
}

/**
 * Browsing one source. Popular, latest and every search have their own pager (1.6.0): before, one shared list was
 * re-pointed at the chosen tab, so while "Latest" loaded (or failed) the screen kept showing the popular titles and
 * no error, and the tab looked like it did nothing.
 */
class SourceBrowseViewModel(
    override val sourceId: Long,
    initialQuery: String?,
    val navUrl: String?,
    navTitle: String?,
    /** The tab to open with (a [BrowseTab] name): the switch to another language keeps the tab on display. */
    initialTabName: String?,
    private val context: Context,
    private val catalog: CatalogRepository,
    sources: SourceManager,
    private val settings: AppSettings,
) : ViewModel(), BrowseModel {
    private val source = sources.get(sourceId)
    override val exists: Boolean = source != null
    override val title: String = navTitle ?: source?.name.orEmpty()

    /**
     * What the bottom bar and the tabs may offer. A source that reports no search does not get a search tab, rather
     * than a tab that always answers with nothing; an extension that never heard of capabilities keeps exactly the
     * tabs its old flags allowed.
     */
    private val capabilities: SourceCapabilities = source?.let(sources::capabilitiesOf)
        ?: SourceCapabilities(search = false, latest = false, popular = false)
    val supportsLatest: Boolean = capabilities.latest
    override val supportsSearch: Boolean = capabilities.search
    override val isNavigation: Boolean = navUrl != null
    override val content: SourceContent = source?.content ?: SourceContent.MANGA
    override val webUrl: String? = (source as? CatalogSource)?.homeUrl ?: (source as? HttpSource)?.baseUrl

    private val filtersFile = File(context.filesDir, "filters/$sourceId.json")
    private val templatesFile = File(context.filesDir, "filters/${sourceId}_templates.json")

    /** The filters of the panel; empty until the source has built them (off the main thread, see [loadFilters]). */
    override val filters = MutableStateFlow(FilterList())

    /** Named filter sets of this source, loaded from [templatesFile] when the screen opens. */
    override val filterTemplates = MutableStateFlow<List<FilterTemplate>>(emptyList())
    override val filterVersion = MutableStateFlow(0)
    private val epoch = MutableStateFlow(0)
    override val filterEpoch: StateFlow<Int> = epoch.asStateFlow()
    private val loading = MutableStateFlow(source != null)
    override val filtersLoading: StateFlow<Boolean> = loading.asStateFlow()

    /** Done once the first filter list is there: a search started before that (from another screen) waits for it. */
    private val filtersReady = CompletableDeferred<Unit>()
    private var filterJob: Job? = null
    private var filterRun = 0

    /** Writes of the saved filters, one after another. */
    private val fileWrites = Dispatchers.IO.limitedParallelism(1)

    /** A fresh filter list of the source: what "set" is compared with. */
    @Volatile
    private var defaults: FilterList = FilterList()

    override val tabs: List<BrowseTab> = when {
        isNavigation -> listOf(BrowseTab.POPULAR)
        else -> buildList {
            if (capabilities.popular) add(BrowseTab.POPULAR)
            if (capabilities.latest) add(BrowseTab.LATEST)
            // A search tab is offered only when the source can search: the screen used to draw it always and a
            // source without search answered every query with the same empty page.
            if (capabilities.search) add(BrowseTab.SEARCH)
            // An installed source that reports nothing browsable still gets one list instead of an empty bar.
            if (isEmpty()) add(BrowseTab.POPULAR)
        }
    }
    override val initialTab: BrowseTab = tabs.firstOrNull { it.name == initialTabName }
        ?: if (!initialQuery.isNullOrBlank() && BrowseTab.SEARCH in tabs) BrowseTab.SEARCH else tabs.first()

    /** Runs right away when the screen opens: a search from another screen or the one of the language left. */
    private val initialSearch: String? = initialQuery?.trim()?.takeIf { initialTab == BrowseTab.SEARCH }
    override val query = MutableStateFlow(initialQuery.orEmpty())

    override val activeFilters: StateFlow<List<ActiveFilter>> = combine(filters, filterVersion) { list, _ -> SourceFilterState.active(list, defaults) }
        .state(this, emptyList())

    /** Recent searches in sources, newest first (hidden in incognito mode). */
    override val searchHistory: StateFlow<List<String>> = combine(
        settings.sourceSearchHistory.flow,
        settings.incognito.flow,
    ) { history, incognito ->
        if (incognito) emptyList() else history
    }.state(this, emptyList())

    override val inLibrary: StateFlow<Set<String>> = catalog.observeFavorites()
        .map { list -> list.filter { it.sourceId == sourceId }.map { it.url }.toSet() }
        .state(this, emptySet())

    private fun pager(load: suspend (Int) -> ItemsPage): Flow<PagingData<SItem>> =
        Pager(PagingConfig(pageSize = 20, prefetchDistance = 10, enablePlaceholders = false)) { SourcePagingSource(load) }.flow

    override val popular: Flow<PagingData<SItem>> = pager { page ->
        if (navUrl != null) catalog.browse(sourceId, BrowseMode.NAVIGATE, page, url = navUrl) else catalog.browse(sourceId, BrowseMode.POPULAR, page)
    }.cachedIn(viewModelScope)

    override val latest: Flow<PagingData<SItem>> = pager { page -> catalog.browse(sourceId, BrowseMode.LATEST, page) }.cachedIn(viewModelScope)

    private val _results = MutableStateFlow<SearchResults?>(null)
    override val results: StateFlow<SearchResults?> = _results.asStateFlow()

    /** Scope of the current search's cached pages; cancelled when the next search starts. */
    private var searchScope: CoroutineScope? = null
    private var searchCount = 0

    private val _events = Channel<CatalogEvent>(Channel.BUFFERED)
    override val events = _events.receiveAsFlow()

    override val variants: StateFlow<List<SourceVariant>> = if (isNavigation) NoVariants else sources.infos
        .map { SourceVariants.of(it, sourceId) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .state(this, emptyList())

    init {
        loadFilters(restoreSaved = true)
        loadFilterTemplates()
        initialSearch?.let(::startSearch)
    }

    /** Only chosen filters are carried: defaults would overwrite what the other language has saved. */
    override suspend fun carryFiltersTo(targetId: Long) {
        if (targetId == sourceId || !filtersReady.isCompleted) return
        if (SourceFilterState.active(filters.value, defaults).isEmpty()) return
        val json = runCatching { filters.value.saveState().toString() }.getOrNull() ?: return
        withContext(fileWrites) {
            runCatching { File(context.filesDir, "filters/$targetId.json").apply { parentFile?.mkdirs() }.writeText(json) }
        }
    }

    /** The source's filter list, built off the main thread; null when the source failed to build it. */
    private suspend fun freshFilters(): FilterList? {
        val s = source ?: return null
        return withContext(Dispatchers.Default) { runCatching { s.getFilterList() }.getOrNull() }
    }

    /**
     * Builds the filters off the main thread (1.8.0): extensions build them as they like, some slowly or with network
     * calls, which froze the screen when the source opened (or failed: no network on the main thread).
     */
    private fun loadFilters(restoreSaved: Boolean) {
        if (source == null) {
            filtersReady.complete(Unit)
            return
        }
        filterTask {
            try {
                val list = freshFilters() ?: FilterList()
                val fresh = list.deepCopy()
                if (restoreSaved) {
                    withContext(Dispatchers.IO) {
                        runCatching { if (filtersFile.isFile) list.restoreState(Json.parseToJsonElement(filtersFile.readText())) }
                    }
                }
                replaceFilters(list, fresh)
                filtersReady.complete(Unit)
                awaitLoadedFilters(list)
            } finally {
                filtersReady.complete(Unit)
            }
        }
    }

    /** Runs [block] instead of the filter work under way; [filtersLoading] is on until the last one is done. */
    private fun filterTask(block: suspend () -> Unit) {
        filterJob?.cancel()
        val run = ++filterRun
        loading.value = true
        filterJob = viewModelScope.launch(ScreenErrors) {
            try {
                block()
            } finally {
                if (run == filterRun) loading.value = false
            }
        }
    }

    private fun replaceFilters(list: FilterList, fresh: FilterList) {
        defaults = fresh
        filters.value = list
        filterVersion.value++
        epoch.value++
    }

    /**
     * Many extensions load their tags in the background and, until they have them, show "Press 'Reset' to attempt to
     * load tags" instead. Yomu asks them again a few times and takes the new list when it came, keeping what was
     * chosen meanwhile (1.8.0); before, the tags only appeared after Reset, and Reset was greyed out while nothing
     * was chosen.
     */
    private suspend fun awaitLoadedFilters(start: FilterList) {
        if (!SourceFilterState.hasReloadHint(start)) return
        var current = SourceFilterState.signature(start)
        for (wait in RELOAD_DELAYS_MS) {
            delay(wait)
            val next = freshFilters() ?: continue
            val signature = SourceFilterState.signature(next)
            if (signature == current) continue
            current = signature
            adopt(next)
            if (!SourceFilterState.hasReloadHint(next)) return
        }
    }

    /** Switches to [next], a newer list of the source, with the choices of the current one carried over by name. */
    private suspend fun adopt(next: FilterList) {
        val fresh = next.deepCopy()
        val chosen = filters.value.saveState()
        withContext(Dispatchers.Default) { runCatching { next.restoreState(chosen) } }
        replaceFilters(next, fresh)
    }

    override fun reloadFilters() {
        if (source == null) return
        filterTask {
            val next = freshFilters() ?: return@filterTask
            adopt(next)
            awaitLoadedFilters(next)
        }
    }

    private fun saveFilters() {
        // Not before the list is there: an empty list would overwrite the saved choices.
        if (!filtersReady.isCompleted) return
        val json = runCatching { filters.value.saveState().toString() }.getOrNull() ?: return
        viewModelScope.launch(fileWrites) {
            runCatching {
                filtersFile.parentFile?.mkdirs()
                filtersFile.writeText(json)
            }
        }
    }

    private fun loadFilterTemplates() = viewModelScope.launch(ScreenErrors) {
        filterTemplates.value = withContext(Dispatchers.IO) {
            runCatching { if (templatesFile.isFile) FilterTemplateCodec.decode(templatesFile.readText()) else emptyList() }
                .getOrDefault(emptyList())
        }
    }

    override fun saveFilterTemplate(name: String) {
        val clean = name.trim().take(MAX_TEMPLATE_NAME)
        if (clean.isEmpty() || !filtersReady.isCompleted) return
        val state = runCatching { filters.value.saveState().toString() }.getOrNull() ?: return
        val next = filterTemplates.value.filterNot { it.name.equals(clean, ignoreCase = true) } + FilterTemplate(clean, state)
        filterTemplates.value = next
        writeFilterTemplates(next)
    }

    override fun applyFilterTemplate(name: String) {
        val template = filterTemplates.value.firstOrNull { it.name == name } ?: return
        val base = defaults.deepCopy()
        viewModelScope.launch(ScreenErrors) {
            val applied = withContext(Dispatchers.Default) {
                runCatching {
                    base.restoreState(Json.parseToJsonElement(template.state))
                    base
                }
            }
            val next = applied.getOrNull()
            if (next != null) {
                filters.value = next
                filterVersion.value++
                epoch.value++
                saveFilters()
            } else {
                // The source changed since the template was saved: say so instead of doing nothing.
                _events.send(CatalogEvent.Message(R.string.filter_template_failed))
            }
        }
    }

    override fun deleteFilterTemplate(name: String) {
        val next = filterTemplates.value.filterNot { it.name == name }
        filterTemplates.value = next
        writeFilterTemplates(next)
    }

    private fun writeFilterTemplates(templates: List<FilterTemplate>) {
        viewModelScope.launch(fileWrites) {
            runCatching {
                templatesFile.parentFile?.mkdirs()
                templatesFile.writeText(FilterTemplateCodec.encode(templates))
            }
        }
    }

    /** A copy of the filters as they are now: editing the panel later doesn't change the pages of a running search. */
    private fun snapshotFilters(): FilterList = filters.value.deepCopy()

    private fun startSearch(q: String) {
        searchScope?.cancel()
        val scope =
            CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]))
        searchScope = scope
        // Normally the filters are there; a search opened from another screen right away waits for them.
        val snapshot = CompletableDeferred<FilterList>()
        if (filtersReady.isCompleted) snapshot.complete(snapshotFilters()) else scope.launch { filtersReady.await(); snapshot.complete(snapshotFilters()) }
        val items = pager { page -> catalog.browse(sourceId, BrowseMode.SEARCH, page, q, snapshot.await()) }.cachedIn(scope)
        _results.value = SearchResults(++searchCount, q, items)
    }

    /** Searches for the text of the field with the filters of the panel (an empty text searches by filters only). */
    override fun submit() {
        val q = query.value.trim()
        saveFilters()
        startSearch(q)
        if (q.isNotEmpty()) rememberSearch(q)
    }

    override fun searchFromHistory(q: String) {
        query.value = q
        submit()
    }

    override fun removeSearchQuery(query: String) {
        viewModelScope.launch(ScreenErrors) {
            settings.sourceSearchHistory.update { list -> list.filterNot { it.equals(query, ignoreCase = true) } }
        }
    }

    override fun clearSearchHistory() {
        viewModelScope.launch(ScreenErrors) { settings.sourceSearchHistory.set(emptyList()) }
    }

    /** Adds [q] to the top of the recent searches (not in incognito mode). */
    private fun rememberSearch(q: String) = viewModelScope.launch(ScreenErrors) {
        if (settings.incognito.get()) return@launch
        settings.sourceSearchHistory.update { old ->
            (listOf(q) + old.filterNot { it.equals(q, ignoreCase = true) }).take(SEARCH_HISTORY_MAX)
        }
    }

    override fun onFilterChanged() {
        filterVersion.value++
        // Saved as soon as they are chosen: leaving the screen (or a process death) must not lose them.
        saveFilters()
    }

    /** The source's defaults, asked from the source again (which is what makes some extensions load their tags). */
    override fun resetFilters() {
        resetThen(null)
    }

    private fun resetThen(after: (() -> Unit)?) {
        if (source == null) return
        filterTask {
            withContext(fileWrites) { runCatching { filtersFile.delete() } }
            val list = freshFilters() ?: FilterList()
            replaceFilters(list, list.deepCopy())
            after?.invoke()
            awaitLoadedFilters(list)
        }
    }

    /** Puts one filter back to its default (its chip above the results was tapped) and searches again. */
    override fun resetFilter(path: List<Int>) {
        if (SourceFilterState.reset(filters.value, defaults, path)) {
            filterVersion.value++
            epoch.value++
            saveFilters()
            // Re-run the search that is on screen, not whatever is typed in the field meanwhile.
            _results.value?.let { startSearch(it.query) }
        }
    }

    /** "Reset all" above the results: the source's defaults, searched again. */
    override fun clearFilters() {
        resetThen { _results.value?.let { startSearch(it.query) } }
    }

    /** Stores the item and asks the screen to open its title page. */
    override fun open(item: SItem) {
        viewModelScope.launch(ScreenErrors) {
            runCatchingApp { catalog.upsert(sourceId, item) }
                .onSuccess { _events.send(CatalogEvent.OpenTitle(it)) }
                .onFailure { _events.send(CatalogEvent.Failure(it)) }
        }
    }

    override fun toggleLibrary(item: SItem) {
        viewModelScope.launch(ScreenErrors) {
            runCatchingApp {
                val id = catalog.upsert(sourceId, item)
                val fav = item.url in inLibrary.value
                catalog.setFavorite(id, !fav)
                !fav
            }.onSuccess { added -> _events.send(CatalogEvent.Message(if (added) R.string.title_added else R.string.title_removed)) }
                .onFailure { _events.send(CatalogEvent.Failure(it)) }
        }
    }
}

// endregion

/** Recent searches kept for the search field of a source. */
private const val SEARCH_HISTORY_MAX = 10
private const val MAX_TEMPLATE_NAME = 40

/** Pauses before asking a source again for filters it is still loading: about half a minute in all. */
private val RELOAD_DELAYS_MS = longArrayOf(1_500, 3_000, 5_000, 8_000, 12_000)

// region Global search and migration

enum class GlobalSearchMode { SOURCES, DISCOVER }

class GlobalSearchViewModel(
    initialQuery: String?,
    /** When set, picking a result migrates this entry to the picked title instead of just opening it. */
    val migrateFrom: Long?,
    private val catalog: CatalogRepository,
    sources: SourceManager,
    private val settings: AppSettings,
    private val metadata: MetadataRepository? = null,
    initialTags: List<String> = emptyList(),
) : ViewModel() {
    internal val tagFavorites = TagFavorites(settings, viewModelScope)
    /** Source metadata by id, for the logos next to each result row. */
    val sourceInfos: StateFlow<Map<Long, SourceInfo>> = sources.infos.map { list -> list.associateBy { it.id } }.state(this, emptyMap())
    val query = MutableStateFlow(initialQuery.orEmpty())
    internal val content = MutableStateFlow(SearchFormats())
    val selectedGenres = MutableStateFlow(initialTags.toSet())
    val mode = MutableStateFlow(GlobalSearchMode.SOURCES)
    private val discoverRetry = MutableStateFlow(0)
    private data class SearchRequest(
        val query: String,
        val content: SearchFormats,
        val genres: Set<String> = emptySet(),
        val revision: Long = 0,
    )
    private val submitted = MutableStateFlow(SearchRequest(initialQuery.orEmpty().trim(), content.value, selectedGenres.value))
    val activeQuery = submitted.map { it.query }.state(this, submitted.value.query)
    val searchLanguages = sources.languages
    val languageCounts = sources.infos.map { list -> list.groupingBy { it.lang }.eachCount() }.state(this, emptyMap())
    val migrating = MutableStateFlow(false)

    /** A source migration waiting for the reader's confirmation; null when no preview is open. */
    val migrationPlan = MutableStateFlow<app.yomu.data.catalog.MigrationPlan?>(null)

    /** What the preview will carry; the user can drop a category before applying. */
    val migrationCategories = MutableStateFlow(app.yomu.data.catalog.MigrationCategory.entries.toSet())
    private val _events = Channel<CatalogEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** Hide sources that found nothing or failed. */
    val onlyWithResults: StateFlow<Boolean> = settings.globalSearchOnlyResults.stateIn(viewModelScope)
    val searchTagsLayout: StateFlow<SearchTagsLayout> = settings.catalogSearchTagsLayout.stateIn(viewModelScope)
    val concealAdultTags = combine(settings.hideNsfwInCatalogFeed.flow, settings.concealAdultSearchTags.flow) { feed, tags -> feed && tags }
    val hideAdult: StateFlow<Boolean> = settings.contentPreference.flow
        .map { it == ContentPreference.SAFE }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val health: StateFlow<Map<Long, SourceHealth>> = catalog.health
    val recentSearches: StateFlow<List<String>> = settings.recentCatalogSearches.flow.state(this, emptyList())
    val hideInLibrary = MutableStateFlow(false)
    val libraryTitles: StateFlow<Set<String>> = catalog.observeFavorites()
        .map { entries -> entries.mapTo(hashSetOf()) { it.title.trim().lowercase() } }
        .state(this, emptySet())

    fun recordSearch(raw: String) {
        val q = raw.trim()
        if (q.length < 2) return
        viewModelScope.launch(ScreenErrors) {
            if (settings.incognito.get()) return@launch
            val updated = (listOf(q) + settings.recentCatalogSearches.get().filterNot { it.equals(q, ignoreCase = true) }).take(10)
            settings.recentCatalogSearches.set(updated)
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch(ScreenErrors) { settings.recentCatalogSearches.set(emptyList()) }
    }

    /** Rows searched again with "Retry", replacing the rows of the running search. */
    private val retried = MutableStateFlow<Map<Long, GlobalSearchResult>>(emptyMap())
    private val retryJobs = mutableListOf<Job>()

    val results: StateFlow<List<GlobalSearchResult>?> = combine(submitted, searchLanguages, mode) { request, languages, currentMode ->
        Triple(request, languages, currentMode)
    }.flatMapLatest { (request, languages, currentMode) ->
        if ((request.query.isBlank() && request.genres.isEmpty()) || (migrateFrom == null && currentMode != GlobalSearchMode.SOURCES)) {
            flowOf(null)
        } else {
            catalog.globalSearch(
                request.query, languages = languages, formats = request.content.allowed, genres = request.genres.toList(),
            )
        }
    }.let { base -> combine(base, retried) { list, overrides -> list?.map { overrides[it.sourceId] ?: it } } }
        .state(this, null)

    val discoverResults: StateFlow<UiState<List<ExternalMetadata>>?> = combine(
        submitted,
        mode,
        discoverRetry,
        settings.contentPreference.flow,
    ) { request, currentMode, _, contentPref -> Triple(request, currentMode, contentPref) }
        .flatMapLatest { (request, currentMode, contentPref) ->
            if (migrateFrom != null || currentMode != GlobalSearchMode.DISCOVER || (request.query.isBlank() && request.genres.isEmpty()) || metadata == null) {
                flowOf<UiState<List<ExternalMetadata>>?>(null)
            } else {
                flow<UiState<List<ExternalMetadata>>?> {
                    emit(UiState.Loading)
                    val result = try {
                        val searchQuery = request.query.ifBlank {
                            request.genres.firstOrNull { !GenreMatcher.isExcluded(it) }?.let { GenreMatcher.displayName(it, russian = false) }.orEmpty()
                        }
                        val hits = metadata.search(searchQuery, MetadataProvider.ANILIST, limit = 25)
                        val allowAdult = contentPref != ContentPreference.SAFE
                        val genreList = request.genres.toList()
                        val selection = GenreMatcher.Selection(genreList)
                        val filtered = hits.distinctBy { it.provider to it.id }.filter { item ->
                            (allowAdult || DiscoverFilters(hideAdult = true).accepts(item.tags.toSet())) &&
                                (genreList.isEmpty() || selection.matches(item.tags))
                        }
                        if (filtered.isEmpty()) UiState.Empty else UiState.Data(filtered)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        UiState.Error(AppError.from(e))
                    }
                    emit(result)
                }
            }
        }
        .state(this, null)

    fun setMode(target: GlobalSearchMode) {
        if (migrateFrom != null) return
        if (mode.value != target) clearRetries()
        mode.value = target
        val typed = query.value.trim()
        val genres = selectedGenres.value
        if ((typed.isNotBlank() && typed != submitted.value.query) || (genres.isNotEmpty() && genres != submitted.value.genres)) {
            submit()
        }
    }

    fun toggleGenre(genreKey: String) {
        val resolved = GenreMatcher.findGenre(genreKey)?.key ?: genreKey.trim()
        if (resolved.isEmpty()) return
        val cleanName = GenreMatcher.tagName(resolved)
        selectedGenres.update { current ->
            val existing = current.firstOrNull { GenreMatcher.normalize(GenreMatcher.tagName(it)) == GenreMatcher.normalize(cleanName) }
            when {
                existing == resolved -> current - resolved
                existing != null -> (current - existing) + resolved
                else -> current + resolved
            }
        }
        if (query.value.isNotBlank() || selectedGenres.value.isNotEmpty()) {
            submit()
        } else {
            clearRetries()
            submitted.update { SearchRequest("", content.value, emptySet(), it.revision + 1) }
        }
    }

    fun clearGenres() = applyGenres(emptySet())

    fun applyGenres(keys: Set<String>) {
        selectedGenres.value = keys
        if (query.value.isNotBlank() || keys.isNotEmpty()) {
            submit()
        } else {
            clearRetries()
            submitted.update { SearchRequest("", content.value, emptySet(), it.revision + 1) }
        }
    }

    fun retryDiscover() {
        discoverRetry.update { it + 1 }
    }

    fun searchInSources(title: String) {
        query.value = title
        mode.value = GlobalSearchMode.SOURCES
        submit()
    }

    private fun clearRetries() {
        retryJobs.forEach { it.cancel() }
        retryJobs.clear()
        retried.value = emptyMap()
    }

    fun submit() {
        clearRetries()
        submitted.update { SearchRequest(query.value.trim(), content.value, selectedGenres.value, it.revision + 1) }
    }

    fun setSearchLanguages(languages: Set<String>) = viewModelScope.launch(ScreenErrors) {
        clearRetries()
        settings.catalogLanguages.set(languages)
    }

    fun toggleSearchLanguage(language: String) = viewModelScope.launch(ScreenErrors) {
        clearRetries()
        settings.catalogLanguages.update { stored ->
            val chosen = stored.ifEmpty { searchLanguages.value } - SourceManager.ALL_LANGUAGES
            val next = if (language in chosen) chosen - language else chosen + language
            next.ifEmpty { setOf(SourceManager.ALL_LANGUAGES) }
        }
    }

    fun setOnlyWithResults(value: Boolean) = viewModelScope.launch(ScreenErrors) { settings.globalSearchOnlyResults.set(value) }

    fun setSearchTagsLayout(layout: SearchTagsLayout) = viewModelScope.launch(ScreenErrors) {
        settings.catalogSearchTagsLayout.set(layout)
    }

    internal fun observeSuggestedTags(type: SearchFormats, langs: Set<String>, hideAdult: Boolean): Flow<SearchTagSnapshot> =
        catalog.observeSearchTagSuggestions(null, langs, pinnedOnly = false, hideAdult = hideAdult, formats = type.allowed)

    /** Searches one source again (after an error or a timeout). */
    fun retry(sourceId: Long) {
        val request = submitted.value
        val row = results.value?.firstOrNull { it.sourceId == sourceId } ?: return
        if ((request.query.isBlank() && request.genres.isEmpty()) || row.loading || retried.value[sourceId]?.loading == true) return
        retryJobs.removeAll { it.isCompleted }
        retryJobs += viewModelScope.launch(ScreenErrors) {
            retried.update { it + (sourceId to row.copy(items = emptyList(), error = null, loading = true)) }
            val r = try {
                Result.success(catalog.retrySourceSearch(sourceId, request.query, request.genres.toList(), fast = false))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
            if (!isActive || request != submitted.value) return@launch
            retried.update { it + (sourceId to row.copy(items = r.getOrNull().orEmpty(), error = r.exceptionOrNull(), loading = false)) }
        }
    }

    internal fun setContent(c: SearchFormats, genres: Set<String> = selectedGenres.value) {
        content.value = c
        applyGenres(genres)
    }

    fun open(sourceId: Long, item: SItem) = viewModelScope.launch(ScreenErrors) {
        val from = migrateFrom
        if (from != null) {
            // Migration now starts with a preview: the source title is read, nothing is written until the user applies.
            migrating.value = true
            runCatchingApp { catalog.planMigration(from, sourceId, item, migrationCategories.value) }
                .onSuccess { migrationPlan.value = it }
                .onFailure { _events.send(CatalogEvent.Failure(it)) }
            migrating.value = false
            return@launch
        }
        runCatchingApp { catalog.upsert(sourceId, item) }
            .onSuccess { _events.send(CatalogEvent.OpenTitle(it)) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun toggleMigrationCategory(category: app.yomu.data.catalog.MigrationCategory) {
        migrationCategories.value = if (category in migrationCategories.value) {
            migrationCategories.value - category
        } else {
            migrationCategories.value + category
        }
    }

    private var initialMigrationTarget: Long? = null

    fun previewExistingMigrationTarget(entryId: Long) {
        if (migrateFrom == null || migrateFrom == entryId || initialMigrationTarget == entryId) return
        initialMigrationTarget = entryId
        viewModelScope.launch(ScreenErrors) {
            migrating.value = true
            try {
                runCatchingApp {
                    val target = catalog.entry(entryId) ?: error("Target title not found")
                    val item = catalog.sItem(entryId) ?: error("Target title not found")
                    catalog.planMigration(migrateFrom, target.sourceId, item, migrationCategories.value)
                }.onSuccess { migrationPlan.value = it }
                    .onFailure { _events.send(CatalogEvent.Failure(it)) }
            } finally {
                migrating.value = false
            }
        }
    }

    fun applyMigration() {
        val plan = migrationPlan.value ?: return
        viewModelScope.launch(ScreenErrors) {
            migrating.value = true
            runCatchingApp { catalog.applyMigration(plan, migrationCategories.value) }
                .onSuccess {
                    migrationPlan.value = null
                    _events.send(CatalogEvent.Message(R.string.migrate_done))
                    _events.send(CatalogEvent.OpenTitle(it.targetEntryId))
                }
                .onFailure { _events.send(CatalogEvent.Failure(it)) }
            migrating.value = false
        }
    }

    fun cancelMigration() {
        migrationPlan.value = null
    }
}

// endregion

// region Title page

private val ACTIVE = setOf(DownloadStatus.QUEUED, DownloadStatus.RUNNING, DownloadStatus.PAUSED, DownloadStatus.FAILED)

/** Which task to show when a chapter has several: the one that is running, then waiting, paused, failed. */
private fun DownloadStatus.shownRank(): Int = when (this) {
    DownloadStatus.RUNNING -> 0
    DownloadStatus.QUEUED -> 1
    DownloadStatus.PAUSED -> 2
    else -> 3
}

/** Whether the chapter's group is not hidden by the chapter filter. */
private fun ChapterDisplay.allows(c: ChapterInfo): Boolean = c.scanlator.isNullOrBlank() || c.scanlator !in excludedScanlators

/**
 * Numbers of the chapters of a title in reading order ([positions], by chapter id; releases of one chapter share a
 * number) and the progress through it: [total] distinct chapters, of which [read] are read and [downloaded] downloaded.
 */
data class ChapterStats(val positions: Map<Long, Int> = emptyMap(), val total: Int = 0, val read: Int = 0, val downloaded: Int = 0) {
    companion object {
        fun of(chapters: List<ChapterInfo>): ChapterStats = ofOrdered(ChapterOrder.reading(chapters))

        fun ofOrdered(ordered: List<ChapterInfo>): ChapterStats {
            val slots = ChapterOrder.slots(ordered)
            val positions = HashMap<Long, Int>(ordered.size * 2)
            slots.forEachIndexed { i, slot -> slot.forEach { positions[it.id] = i + 1 } }
            return ChapterStats(
                positions = positions,
                total = slots.size,
                read = slots.count { slot -> slot.any { it.read } },
                downloaded = slots.count { slot -> slot.any { it.downloaded } },
            )
        }
    }
}

class TitleViewModel(
    val entryId: Long,
    private val catalog: CatalogRepository,
    private val downloads: DownloadRepository,
    private val sources: SourceManager,
    private val settings: AppSettings,
    private val trackers: TrackerManager,
    private val audiobooks: AudiobookStore,
    /** The global update period must follow a title's own interval shortened below it. */
    private val scheduler: WorkScheduler,
    private val metadata: MetadataRepository,
    private val network: NetworkMonitor,
    private val absSync: app.yomu.data.source.audiobookshelf.AudiobookshelfSync? = null,
    private val bookInfoLookup: app.yomu.data.catalog.BookInfoLookup? = null,
) : ViewModel(), TrackingViewModel {
    internal val tagFavorites = TagFavorites(settings, viewModelScope)
    private val initialEntry: CatalogEntry? = catalog.peekEntry(entryId)
    private val initialChapters: List<ChapterInfo>? = catalog.peekChapters(entryId)
    private val initialDisplay: ChapterDisplay = catalog.peekChapterDisplay(entryId) ?: ChapterDisplay()
    val entry: StateFlow<CatalogEntry?> = catalog.observeEntry(entryId).state(this, initialEntry)
    val sourceHealth = catalog.health

    /** A confirmed provider match, shown over the source's cover and description; null = the source's own fields. */
    val externalMetadata: StateFlow<ExternalMetadata?> = metadata.observeLink(entryId).state(this, null)

    sealed interface MetadataSearchState {
        data object Idle : MetadataSearchState
        data object Loading : MetadataSearchState
        data class Ready(
            val provider: MetadataProvider,
            val results: List<ExternalMetadata>,
            val refreshing: Boolean = false,
            val refreshError: AppError? = null,
        ) : MetadataSearchState
        data class Failed(val provider: MetadataProvider?, val availability: MetadataAvailability, val error: AppError? = null) :
            MetadataSearchState
    }

    sealed interface MetadataWrite {
        data object Idle : MetadataWrite
        data object Saving : MetadataWrite
        data class Failed(val error: AppError) : MetadataWrite
    }

    private val _metadataSearch = MutableStateFlow<MetadataSearchState>(MetadataSearchState.Idle)
    val metadataSearch: StateFlow<MetadataSearchState> = _metadataSearch.asStateFlow()
    private val _metadataProvider = MutableStateFlow<MetadataProvider?>(null)
    val metadataProvider: StateFlow<MetadataProvider?> = _metadataProvider.asStateFlow()
    private val _metadataWrite = MutableStateFlow<MetadataWrite>(MetadataWrite.Idle)
    val metadataWrite: StateFlow<MetadataWrite> = _metadataWrite.asStateFlow()
    private val _metadataApplied = Channel<Unit>(Channel.BUFFERED)
    // Only an explicit, completed write may join the chain. Never replay on a database emission.
    private var confirmedPair: Pair<String, Long>? = null
    internal fun consumeConfirmedLink(provider: String, id: Long): Boolean {
        if (confirmedPair != (provider to id)) return false
        confirmedPair = null
        return true
    }
    val metadataApplied = _metadataApplied.receiveAsFlow()

    val metadataProviders: StateFlow<List<MetadataProviderState>> =
        trackers.store.version.map { metadata.providers() }.state(this, metadata.providers())

    private var metadataSearchJob: Job? = null
    private var metadataSessionOpen = false

    fun openMetadataSearch(query: String) {
        if (metadataSessionOpen) return
        metadataSessionOpen = true
        searchMetadata(query, provider = null)
    }

    // Keep at most one result page per provider, scoped to this visit. Explicit Search refreshes it.
    private val metadataPages = mutableMapOf<MetadataProvider, Pair<String, MetadataSearchState.Ready>>()
    private var pendingQuery: String? = null

    fun switchMetadataProvider(provider: MetadataProvider, query: String) {
        if (_metadataWrite.value == MetadataWrite.Saving || provider == _metadataProvider.value) return
        val page = metadataPages[provider]
        if (page != null && page.first == query.trim() && metadataProviders.value.any { it.provider == provider && it.usable }) {
            editMetadataQuery()
            _metadataProvider.value = provider
            _metadataSearch.value = page.second
        } else {
            searchMetadata(query, provider)
        }
    }

    fun searchMetadata(query: String, provider: MetadataProvider? = _metadataProvider.value) {
        if (_metadataWrite.value == MetadataWrite.Saving) return
        val clean = query.trim()
        if (pendingQuery == clean && provider == _metadataProvider.value) return
        val previous = metadataPages[provider]?.takeIf {
            it.first == clean && provider == _metadataProvider.value && it.second.results.isNotEmpty()
        }?.second
        metadataSearchJob?.cancel()
        pendingQuery = null
        _metadataWrite.value = MetadataWrite.Idle
        _metadataProvider.value = provider
        if (clean.isEmpty()) {
            _metadataSearch.value = MetadataSearchState.Idle
            return
        }
        pendingQuery = clean
        _metadataSearch.value = previous?.copy(refreshing = true) ?: MetadataSearchState.Loading
        metadataSearchJob = viewModelScope.launch(ScreenErrors) {
            val type = entry.value?.type ?: ContentType.MANGA
            val result = try {
                withTimeoutOrNull(15_000L) {
                    val chosen = provider ?: metadata.observeLink(entryId).first()?.providerKind ?: metadata.preferred(type)
                    ensureActive()
                    _metadataProvider.value = chosen
                    metadataPages.remove(chosen)
                    val matches = metadata.search(clean, chosen, type).distinctBy { it.id }
                    MetadataSearchState.Ready(chosen, matches)
                } ?: throw java.net.SocketTimeoutException()
            } catch (e: MetadataUnavailableException) {
                MetadataSearchState.Failed(e.provider, e.availability)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val error = AppError.from(e)
                previous?.copy(refreshError = error)
                    ?: MetadataSearchState.Failed(_metadataProvider.value, MetadataAvailability.READY, error)
            }
            ensureActive()
            pendingQuery = null
            if (result is MetadataSearchState.Ready) {
                metadataPages[result.provider] = clean to result.copy(refreshError = null)
            }
            _metadataSearch.value = result
        }
    }

    fun editMetadataQuery() {
        if (_metadataWrite.value == MetadataWrite.Saving) return
        metadataSearchJob?.cancel()
        pendingQuery = null
        _metadataSearch.value = MetadataSearchState.Idle
        _metadataWrite.value = MetadataWrite.Idle
    }

    fun closeMetadataSearch() {
        metadataPages.clear()
        metadataSessionOpen = false
        editMetadataQuery()
        _metadataProvider.value = null
    }

    fun applyMetadataMatch(found: ExternalMetadata?) {
        if (_metadataWrite.value == MetadataWrite.Saving) return
        val ready = _metadataSearch.value as? MetadataSearchState.Ready
        if (ready?.refreshing == true && found != null) return
        if (found != null && (ready?.provider != _metadataProvider.value || found !in ready?.results.orEmpty())) return
        _metadataWrite.value = MetadataWrite.Saving
        viewModelScope.launch(ScreenErrors) {
            runCatchingApp { saveMetadataLink(found) }.fold(
                onSuccess = {
                    _metadataWrite.value = MetadataWrite.Idle
                    closeMetadataSearch()
                    confirmedPair = found?.let { it.provider to it.id }
                    _metadataApplied.send(Unit)
                },
                onFailure = { _metadataWrite.value = MetadataWrite.Failed(AppError.from(it)) },
            )
        }
    }

    fun linkMetadata(found: ExternalMetadata?) = viewModelScope.launch(ScreenErrors) {
        confirmedPair = null
        runCatchingApp { saveMetadataLink(found) }.onFailure { _events.send(CatalogEvent.Failure(AppError.from(it))) }
    }

    private suspend fun saveMetadataLink(found: ExternalMetadata?) = metadata.setManualLink(entryId, found)

    /** Explicit relations of the confirmed match, loaded when the match appears and cleared with it. */
    private val _related = MutableStateFlow<List<RelatedTitle>>(emptyList())
    val related: StateFlow<List<RelatedTitle>> = _related

    private val _trackerDetails = MutableStateFlow<TrackerTitleDetails?>(null)
    val trackerDetails: StateFlow<TrackerTitleDetails?> = _trackerDetails.asStateFlow()

    private val _trackerCharacters = MutableStateFlow<TrackerSectionState<TrackerPerson>?>(null)
    val trackerCharacters: StateFlow<TrackerSectionState<TrackerPerson>?> = _trackerCharacters.asStateFlow()

    private val _trackerStaff = MutableStateFlow<TrackerSectionState<TrackerPerson>?>(null)
    val trackerStaff: StateFlow<TrackerSectionState<TrackerPerson>?> = _trackerStaff.asStateFlow()

    private val _trackerRecommendations = MutableStateFlow<TrackerSectionState<TrackerRecommendation>?>(null)
    val trackerRecommendations: StateFlow<TrackerSectionState<TrackerRecommendation>?> = _trackerRecommendations.asStateFlow()

    private val trackerSectionJobs = mutableMapOf<TrackerSection, Job>()
    private val metadataReloadTick = MutableStateFlow(0)
    private var autoMatchAttempted = false

    fun loadMoreTrackerSection(section: TrackerSection) {
        val meta = externalMetadata.value ?: return
        val service = MetadataRepository.trackServiceOf(meta.providerKind) ?: return
        fetchTrackerSection(service, meta.id, section, append = true)
    }

    fun retryTrackerSection(section: TrackerSection) {
        val meta = externalMetadata.value ?: return
        val service = MetadataRepository.trackServiceOf(meta.providerKind) ?: return
        fetchTrackerSection(service, meta.id, section, append = false)
    }

    private suspend fun resolveAutoMatch(e: CatalogEntry, trackList: List<TrackEntity>): ExternalMetadata? {
        if (app.yomu.core.network.DataSaver.pauseBackgroundWork) return null
        val supported = listOf(TrackService.ANILIST, TrackService.SHIKIMORI, TrackService.MYANIMELIST)
        for (svc in supported) {
            val linked = trackList.firstOrNull { TrackService.of(it.service) == svc } ?: continue
            val details = runCatchingTracker { metadata.trackerTitle(svc, linked.remoteId) }
            if (details != null) return details.toExternalMetadata()
        }
        return runCatchingTracker { metadata.autoMatch(e.title, e.type) }
    }

    private fun fetchTrackerSection(service: TrackService, remoteId: Long, section: TrackerSection, append: Boolean) {
        when (section) {
            TrackerSection.CHARACTERS ->
                fetchTrackerSectionPage(_trackerCharacters, section, append, { it.id }) { p ->
                    metadata.trackerPeople(service, remoteId, section, p)
                }
            TrackerSection.STAFF ->
                fetchTrackerSectionPage(_trackerStaff, section, append, { it.id }) { p ->
                    metadata.trackerPeople(service, remoteId, section, p)
                }
            TrackerSection.RECOMMENDATIONS ->
                fetchTrackerSectionPage(_trackerRecommendations, section, append, { it.id }) { p ->
                    metadata.trackerRecommendations(service, remoteId, p)
                }
        }
    }

    private fun <T> fetchTrackerSectionPage(
        state: MutableStateFlow<TrackerSectionState<T>?>,
        section: TrackerSection,
        append: Boolean,
        keyOf: (T) -> Long,
        request: suspend (Int) -> TrackerPage<T>,
    ) {
        val shown = if (append) state.value as? TrackerSectionState.Ready ?: return else null
        if (shown != null && (!shown.hasMore || shown.loadingMore)) return
        val page = (shown?.page ?: 0) + 1
        state.value = shown?.copy(loadingMore = true, moreError = null) ?: TrackerSectionState.Loading
        trackerSectionJobs.remove(section)?.cancel()
        trackerSectionJobs[section] = viewModelScope.launch(ScreenErrors) {
            val next = try {
                val result = kotlinx.coroutines.withTimeout(TRACKER_SECTION_TIMEOUT_MS) {
                    request(page)
                }
                ensureActive()
                val existing = shown?.items.orEmpty()
                val merged = (existing + result.items).distinctBy(keyOf)
                val hasMore = result.hasMore && (existing.isEmpty() || merged.size > existing.size)
                TrackerSectionState.Ready(merged, page, hasMore)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                shown?.copy(loadingMore = false, moreError = e) ?: TrackerSectionState.Failed(e)
            }
            ensureActive()
            state.value = next
        }
    }

    private suspend inline fun <T> runCatchingTracker(block: () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun TrackerTitleDetails.toExternalMetadata(): ExternalMetadata {
        val providerName = when (service) {
            TrackService.ANILIST -> MetadataProvider.ANILIST.displayName
            TrackService.SHIKIMORI -> MetadataProvider.SHIKIMORI.displayName
            else -> service.displayName
        }
        return ExternalMetadata(
            provider = providerName,
            id = id,
            title = title,
            altTitle = altTitles.firstOrNull { it.isNotBlank() && it != title },
            coverUrl = coverUrl,
            description = description,
            url = url,
            year = year,
            format = format,
            contentType = format?.lowercase(),
            tags = tags,
            provenance = listOfNotNull(
                "title",
                "cover".takeIf { !coverUrl.isNullOrBlank() },
                "description".takeIf { !description.isNullOrBlank() },
                "year".takeIf { year != null },
                "format".takeIf { !format.isNullOrBlank() },
            ),
        )
    }

    data class EditionComparison(
        val incoming: app.yomu.data.catalog.CatalogEditionSummary,
        val saved: List<app.yomu.data.catalog.CatalogEditionSummary>,
        val sourceNames: Map<Long, String>,
    )

    suspend fun editionComparison(): Result<EditionComparison?> = runCatchingApp {
        val saved = catalog.duplicateEditions(entryId)
        val incoming = if (saved.isEmpty()) null else catalog.editionSummary(entryId)
        incoming?.let { EditionComparison(it, saved, sources.infos.value.associate { info -> info.id to info.name }) }
    }
    private val allChapters: StateFlow<List<ChapterInfo>?> = catalog.observeChapters(entryId).state(this, initialChapters)

    /** Sort and filters of the chapter list (the title's own or the default of all titles). */
    val display: StateFlow<ChapterDisplay> = catalog.observeChapterDisplay(entryId).state(this, initialDisplay)

    private data class ChapterSummary(
        val stats: ChapterStats = ChapterStats(),
        val total: Int = 0,
        val missing: List<Float>? = null,
        val scanlators: List<String> = emptyList(),
    )

    private val initialSummary: ChapterSummary = initialChapters?.let { list ->
        val ordered = ChapterOrder.reading(list)
        val stats = ChapterStats.ofOrdered(ordered)
        ChapterSummary(
            stats = stats,
            total = stats.total,
            missing = ChapterNavigation.missingNumbers(ordered),
            scanlators = ChapterDisplay().scanlatorsOf(list),
        )
    } ?: ChapterSummary()

    private val chapterSummary: StateFlow<ChapterSummary> = allChapters
        .map { list ->
            if (list == null) ChapterSummary()
            else {
                val ordered = ChapterOrder.reading(list)
                val stats = ChapterStats.ofOrdered(ordered)
                ChapterSummary(
                    stats = stats,
                    total = stats.total,
                    missing = ChapterNavigation.missingNumbers(ordered),
                    scanlators = ChapterDisplay().scanlatorsOf(list),
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .state(this, initialSummary)

    /** The title's chapter totals stay stable while presentation filters change. */
    val chapterStats: StateFlow<ChapterStats> = chapterSummary
        .map { it.stats }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialSummary.stats)

    /** "Ask before reading online on mobile data". */
    val warnMobileReading: StateFlow<Boolean> = settings.warnMobileReading.flow.state(this, false)

    /** Chapters as shown, top to bottom (sorted/filtered off the main thread). */
    val chapters: StateFlow<List<ChapterInfo>?> = combine(allChapters, display) { list, d -> list?.let(d::apply) }
        .flowOn(Dispatchers.Default)
        .state(this, initialChapters?.let(initialDisplay::apply))

    /** The chapter the primary Continue/Start button opens, computed off the main thread and seeded immediately. */
    val continueChapter: StateFlow<ChapterInfo?> = combine(allChapters, display) { list, d ->
        computeContinueChapter(list.orEmpty(), d)
    }.flowOn(Dispatchers.Default)
        .state(this, initialChapters?.let { computeContinueChapter(it, initialDisplay) })

    /** Number of chapters before filtering. */
    val totalChapters: StateFlow<Int> = chapterSummary
        .map { it.total }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialSummary.total)

    /**
     * Chapter numbers the source does not list between the first and the last one, when its numbering is reliable;
     * null when a gap cannot be told from a restarted volume or a special chapter. A guess is not shown.
     */
    val missingChapters: StateFlow<List<Float>?> = chapterSummary
        .map { it.missing }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialSummary.missing)

    /** Scanlation groups of the title, most chapters first. */
    val scanlators: StateFlow<List<String>> = chapterSummary
        .map { it.scanlators }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initialSummary.scanlators)

    /** The library tabs and the ones this title is in. */
    val tabs: StateFlow<List<BookCollection>> = catalog.tabs.observe().state(this, emptyList())
    val entryTabs: StateFlow<Set<Long>> = catalog.tabs.observeOnline().map { it[entryId].orEmpty() }.state(this, emptySet())
    // The database emits an empty list before the first network response.
    private val _emptyChaptersConfirmed = MutableStateFlow(false)
    val emptyChaptersConfirmed = _emptyChaptersConfirmed.asStateFlow()
    val refreshing = MutableStateFlow(false)
    val loadError = MutableStateFlow<Throwable?>(null)
    val links = MutableStateFlow<List<SBookLink>?>(catalog.peekBookLinks(entryId))
    val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val _events = Channel<CatalogEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** Download tasks of this title's chapters that are still pending, by chapter id. */
    val downloadStates: StateFlow<Map<Long, DownloadItem>> = downloads.observeActiveForItem(entryId)
        .map { list ->
            list.filter { it.chapterId != null && it.status in ACTIVE }
                .groupBy { it.chapterId!! }
                .mapValues { (_, tasks) -> tasks.minBy { it.status.shownRank() } }
        }
        .state(this, emptyMap())

    /** Active or completed book download task for BOOK/AUDIO catalog titles. */
    val bookDownload: StateFlow<DownloadItem?> = downloads.observeBookDownloadForEntry(entryId).state(this, null)

    /** Per-URL book download tasks so each file row shows its own live progress / downloaded state. */
    val bookDownloadsByUrl: StateFlow<Map<String, DownloadItem>> =
        downloads.observeBookDownloadsByUrl(entryId).state(this, emptyMap())

    private val _bookOnlineInfo = MutableStateFlow<app.yomu.data.catalog.BookOnlineInfo?>(
        initialEntry?.takeIf { it.type == ContentType.BOOK || it.type == ContentType.AUDIO }
            ?.let { bookInfoLookup?.peek(it.title, it.author) },
    )
    val bookOnlineInfo: StateFlow<app.yomu.data.catalog.BookOnlineInfo?> = _bookOnlineInfo.asStateFlow()

    /** Library book ID once this catalog book/audiobook has been downloaded and imported. */
    val downloadedBookId: StateFlow<Long?> = combine(
        entry.map { e ->
            if (e == null || (e.type != ContentType.BOOK && e.type != ContentType.AUDIO)) null
            else e.id to e.title
        }.distinctUntilChanged(),
        bookDownload.map { dl ->
            (dl?.status == DownloadStatus.DONE) to dl?.destPath
        }.distinctUntilChanged(),
    ) { meta, _ ->
        if (meta == null) null
        else downloads.findDownloadedBookId(meta.first, meta.second)
    }.flowOn(Dispatchers.IO).state(this, null)

    // region Tracking (2.0.0)

    /** The title's entries on Shikimori, AniList and MyAnimeList. */
    override val tracks: StateFlow<List<TrackEntity>> = trackers.observe(entryId).state(this, emptyList())

    /** Changes on every sign-in and sign-out, so the sheet shows who is signed in. */
    override val trackerVersion: StateFlow<Int> = trackers.store.version

    /** The open "link a title" search, null when closed. */
    override val trackSearch = MutableStateFlow<TrackSearchState?>(null)
    private var trackSearchJob: Job? = null

    /** Per-title state of the "link a tracker" hint (C2). */
    val trackPromptState: StateFlow<Set<String>> = settings.trackPromptState.stateIn(viewModelScope)
    val trackPromptEligible = combine(settings.trackPromptCompletedTitles.flow, settings.incognito.flow) { completed, incognito ->
        !incognito && entryId.toString() in completed
    }.state(this, false)

    /** "Later" (a week) or "Never" for this title; the hint is offered again only after the first. */
    fun snoozeTrackPrompt(forever: Boolean = false) = viewModelScope.launch(ScreenErrors) {
        settings.trackPromptState.update { records ->
            val pruned = TrackPrompt.prune(records, System.currentTimeMillis())
            if (forever) TrackPrompt.hideForever(pruned, entryId) else TrackPrompt.snooze(pruned, entryId, System.currentTimeMillis())
        }
    }

    override fun trackerSignedIn(service: TrackService): Boolean = trackers.tracker(service).loggedIn()
    override fun trackerAccountName(service: TrackService): String? = trackers.store.userName(service)
    override fun trackerAccountId(service: TrackService): Long = trackers.store.userId(service)

    /** Reads the entries from the services again when the sheet opens (quietly: offline is fine). */
    override fun refreshTracks() = viewModelScope.launch(ScreenErrors) { runCatchingApp { trackers.refresh(entryId) } }

    fun openSuggestedTrack() {
        val provider = externalMetadata.value?.providerKind?.displayName
        val signedIn = TrackService.entries.filter(::trackerSignedIn)
        (signedIn.firstOrNull { it.displayName == provider } ?: signedIn.firstOrNull())?.let(::openTrackSearch)
    }

    override fun openTrackSearch(service: TrackService) {
        val query = entry.value?.title.orEmpty()
        trackSearch.value = TrackSearchState(service, query)
        searchTrack(query)
    }

    override fun closeTrackSearch() {
        trackSearchJob?.cancel()
        trackSearch.value = null
    }

    override fun searchTrack(query: String) {
        val state = trackSearch.value ?: return
        trackSearchJob?.cancel()
        val pending = state.newQuery(query)
        trackSearch.value = pending
        if (!pending.loading) return
        trackSearchJob = viewModelScope.launch(ScreenErrors) {
            val q = trackQuery(state.service)
            val tracker = trackers.tracker(state.service)
            runCatchingApp {
                val confirmed = externalMetadata.value?.takeIf { meta ->
                    query.trim() == q.title && meta.id == q.knownRemoteId
                }
                if (confirmed != null) return@runCatchingApp listOf(
                    TrackSearchResult(
                        remoteId = confirmed.id,
                        title = confirmed.title,
                        altTitle = confirmed.altTitle,
                        coverUrl = confirmed.coverUrl,
                        url = confirmed.url ?: state.service.site,
                        format = confirmed.format,
                        year = confirmed.year,
                        country = confirmed.country,
                    ),
                )
                val found = tracker.search(query.trim())
                val alternative = q.altTitles.firstOrNull { !it.equals(query.trim(), ignoreCase = true) }
                if (query.trim() != q.title || alternative == null || withContext(Dispatchers.Default) { TrackMatcher.match(q, found).automatic }) {
                    found
                } else {
                    val additional = runCatchingApp { tracker.search(alternative) }.getOrDefault(emptyList())
                    (found + additional).distinctBy { it.remoteId }
                }
            }.onSuccess { found ->
                val result = pending.rankedResults(q, found)
                if (isActive) trackSearch.compareAndSet(pending, result)
            }.onFailure { error ->
                if (isActive) trackSearch.compareAndSet(pending, pending.copy(loading = false, error = error))
            }
        }
    }

    /** What Yomu knows about this title for the matcher (C2): names, kind and the source's confirmed tags. */
    private fun trackQuery(service: TrackService): TrackQuery {
        val e = entry.value ?: return TrackQuery("")
        val linked = externalMetadata.value
        return TrackQuery(
            title = e.title,
            altTitles = listOfNotNull(linked?.title, linked?.altTitle).distinct(),
            year = linked?.year,
            country = linked?.country,
            knownRemoteId = linked?.id?.takeIf { linked.providerKind?.displayName == service.displayName },
            type = when (e.type) {
                ContentType.NOVEL -> TrackQueryType.NOVEL
                ContentType.MANGA -> TrackQueryType.MANGA
                else -> TrackQueryType.UNKNOWN
            },
            tags = e.genres.toSet(),
            sourceName = sourceName.value,
        )
    }

    override fun bindTrack(result: TrackSearchResult) = viewModelScope.launch(ScreenErrors) {
        val state = trackSearch.value ?: return@launch
        trackSearch.value = state.copy(loading = true, error = null)
        runCatchingApp { trackers.bind(entryId, state.service, result) }
            .onSuccess {
                trackSearch.value = null
                _events.send(CatalogEvent.Message(R.string.track_linked, state.service.displayName))
            }
            .onFailure { e -> trackSearch.update { it?.copy(loading = false, error = e) } }
    }

    /** Saves an edit of the entry (status, chapters, score) and sends it; offline it is sent later. */
    override fun updateTrack(track: TrackEntity, transform: (TrackEntry) -> TrackEntry) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { trackers.edit(track, transform) }
            .onSuccess { sent -> if (!sent) _events.send(CatalogEvent.Message(R.string.track_pending)) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    override fun unbindTrack(track: TrackEntity, removeRemote: Boolean) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { trackers.unbind(track, removeRemote) }.onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    override fun alignTrackProgress() = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { trackers.alignProgress(entryId) }
            .onSuccess { result ->
                _events.send(
                    CatalogEvent.Message(
                        when {
                            result.failed.isNotEmpty() -> R.string.track_align_failed
                            result.deferredRemote != null -> R.string.track_align_deferred
                            result.changes.isNotEmpty() || result.localApplied != null -> R.string.track_align_done
                            else -> R.string.track_align_none
                        },
                        result.deferredRemote?.takeIf { result.failed.isEmpty() }?.let {
                            java.text.NumberFormat.getNumberInstance().format(it)
                        },
                    ),
                )
            }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    // endregion

    /** Absolute web page of the title, for opening it in WebView. */
    fun webUrl(): String? {
        val e = entry.value ?: return null
        val source = sources.get(e.sourceId)
        // The source knows its own page layout (for example MangaDex API ids map to /title/<id> on the site).
        (source as? CatalogSource)?.let { s ->
            runCatching { s.webUrl(SItem(url = e.url, title = e.title)) }.getOrNull()?.let { return it }
        }
        if (e.url.startsWith("http://") || e.url.startsWith("https://")) return e.url
        val base = (source as? CatalogSource)?.homeUrl ?: (source as? HttpSource)?.baseUrl ?: return null
        return base.trimEnd('/') + "/" + e.url.trimStart('/')
    }

    /** Name of the title's source; null while it is not installed (and for a moment at start, before the sources load). */
    val sourceInfo: StateFlow<SourceInfo?> = combine(sources.infos, entry) { list, e ->
        list.firstOrNull { it.id == e?.sourceId }
    }.state(this, null)

    val mark = combine(settings.personalMarks.flow, entry) { marks, e ->
        e?.let { marks[it.personalKey] } ?: PersonalMark()
    }.state(this, PersonalMark())

    fun updateMark(change: (PersonalMark) -> PersonalMark) {
        val key = entry.value?.personalKey ?: return
        viewModelScope.launch(ScreenErrors) {
            settings.personalMarks.update { marks ->
                val next = change(marks[key] ?: PersonalMark())
                if (next == PersonalMark()) marks - key else marks + (key to next)
            }
        }
    }

    val sourceName: StateFlow<String?> = combine(sources.sources, entry) { list, e ->
        e?.let { list.firstOrNull { s -> s.id == it.sourceId } }?.let { "${it.name} (${it.lang})" }
    }.state(this, null)

    /** True once the sources are loaded and the title's source is not among them (its extension was removed). */
    val sourceMissing: StateFlow<Boolean> = combine(sources.ready, sources.sources, entry) { ready, list, e ->
        ready && e != null && list.none { it.id == e.sourceId }
    }.state(this, false)

    init {
        viewModelScope.launch(ScreenErrors) {
            val e = initialEntry ?: catalog.entry(entryId) ?: entry.first { it != null } ?: return@launch
            if (e.type == ContentType.BOOK || e.type == ContentType.AUDIO) {
                loadLinks()
            } else if (!catalog.hasChapters(entryId)) {
                refresh()
            } else {
                // Defer quiet background refresh & clearNew until the enter transition finishes
                // so Room writes and network I/O never compete with first-frame rendering.
                kotlinx.coroutines.delay(TRANSITION_SETTLE_MS)
                refreshDetailsQuietly()
                catalog.clearNew(entryId)
                return@launch
            }
            catalog.clearNew(entryId)
        }
        viewModelScope.launch(ScreenErrors) {
            combine(
                externalMetadata.distinctUntilChanged { old, new ->
                    old?.providerKind == new?.providerKind && old?.id == new?.id
                },
                metadataReloadTick,
            ) { meta, _ -> meta }.collectLatest { meta ->
                trackerSectionJobs.values.forEach { it.cancel() }
                trackerSectionJobs.clear()
                _related.value = emptyList()
                _trackerDetails.value = null
                _trackerCharacters.value = null
                _trackerStaff.value = null
                _trackerRecommendations.value = null
                if (meta == null) return@collectLatest
                val service = MetadataRepository.trackServiceOf(meta.providerKind)
                // Instant zero-delay hydration when tracker details are already cached in memory
                val cached = if (service != null) metadata.peekTrackerTitle(service, meta.id) else metadata.peekDetailsFor(meta)
                if (cached != null) {
                    _trackerDetails.value = cached
                    cached.initialRelated?.let { _related.value = it.distinctBy { r -> r.relation to r.id } }
                    cached.initialCharacters?.let { _trackerCharacters.value = TrackerSectionState.Ready(it.items, 1, it.hasMore) }
                    cached.initialStaff?.let { _trackerStaff.value = TrackerSectionState.Ready(it.items, 1, it.hasMore) }
                    cached.initialRecommendations?.let { _trackerRecommendations.value = TrackerSectionState.Ready(it.items, 1, it.hasMore) }
                    if (cached.initialCharacters != null && cached.initialStaff != null && cached.initialRecommendations != null) {
                        return@collectLatest
                    }
                }
                val supportsSections = service == TrackService.ANILIST ||
                    service == TrackService.SHIKIMORI ||
                    meta.providerKind == app.yomu.domain.model.MetadataProvider.MANGABAKA
                if (!network.online.value) {
                    if (supportsSections) {
                        val offlineErr = app.yomu.core.common.AppError.NoNetwork()
                        if (_trackerCharacters.value == null) _trackerCharacters.value = TrackerSectionState.Failed(offlineErr)
                        if (_trackerStaff.value == null) _trackerStaff.value = TrackerSectionState.Failed(offlineErr)
                        if (_trackerRecommendations.value == null) _trackerRecommendations.value = TrackerSectionState.Failed(offlineErr)
                    }
                    network.online.first { it }
                }
                if (supportsSections) {
                    if (_trackerCharacters.value == null || _trackerCharacters.value is TrackerSectionState.Failed) {
                        _trackerCharacters.value = TrackerSectionState.Loading
                    }
                    if (_trackerStaff.value == null || _trackerStaff.value is TrackerSectionState.Failed) {
                        _trackerStaff.value = TrackerSectionState.Loading
                    }
                    if (_trackerRecommendations.value == null || _trackerRecommendations.value is TrackerSectionState.Failed) {
                        _trackerRecommendations.value = TrackerSectionState.Loading
                    }
                }
                kotlinx.coroutines.delay(TRANSITION_SETTLE_MS)
                coroutineScope {
                    val detailsResult = try {
                        Result.success(
                            kotlinx.coroutines.withTimeout(TRACKER_SECTION_TIMEOUT_MS) {
                                if (service != null) metadata.trackerTitle(service, meta.id) else metadata.detailsFor(meta)
                            },
                        )
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                    ensureActive()
                    val details = detailsResult.getOrNull()
                    if (details != null) {
                        _trackerDetails.value = details
                        val bundledRelated = details.initialRelated
                        if (bundledRelated != null) {
                            _related.value = bundledRelated.distinctBy { it.relation to it.id }
                        } else {
                            launch {
                                val related = runCatchingTracker {
                                    kotlinx.coroutines.withTimeout(TRACKER_SECTION_TIMEOUT_MS) {
                                        metadata.related(meta)
                                    }
                                }
                                ensureActive()
                                _related.value = related.orEmpty().distinctBy { it.id }
                            }
                        }
                        if (TrackerSection.CHARACTERS in details.sections) {
                            val bundled = details.initialCharacters
                            if (bundled != null) {
                                _trackerCharacters.value = TrackerSectionState.Ready(bundled.items, 1, bundled.hasMore)
                            } else if (service != null) {
                                fetchTrackerSection(service, meta.id, TrackerSection.CHARACTERS, append = false)
                            } else {
                                _trackerCharacters.value = null
                            }
                        } else {
                            _trackerCharacters.value = null
                        }
                        if (TrackerSection.STAFF in details.sections) {
                            val bundled = details.initialStaff
                            if (bundled != null) {
                                _trackerStaff.value = TrackerSectionState.Ready(bundled.items, 1, bundled.hasMore)
                            } else if (service != null) {
                                fetchTrackerSection(service, meta.id, TrackerSection.STAFF, append = false)
                            } else {
                                _trackerStaff.value = null
                            }
                        } else {
                            _trackerStaff.value = null
                        }
                        if (TrackerSection.RECOMMENDATIONS in details.sections) {
                            val bundled = details.initialRecommendations
                            if (bundled != null) {
                                _trackerRecommendations.value = TrackerSectionState.Ready(bundled.items, 1, bundled.hasMore)
                            } else if (service != null) {
                                fetchTrackerSection(service, meta.id, TrackerSection.RECOMMENDATIONS, append = false)
                            } else {
                                _trackerRecommendations.value = null
                            }
                        } else {
                            _trackerRecommendations.value = null
                        }
                    } else {
                        val err = detailsResult.exceptionOrNull() ?: IllegalStateException("Failed to load metadata details")
                        if (supportsSections) {
                            if (_trackerCharacters.value is TrackerSectionState.Loading) {
                                _trackerCharacters.value = TrackerSectionState.Failed(err)
                            }
                            if (_trackerStaff.value is TrackerSectionState.Loading) {
                                _trackerStaff.value = TrackerSectionState.Failed(err)
                            }
                            if (_trackerRecommendations.value is TrackerSectionState.Loading) {
                                _trackerRecommendations.value = TrackerSectionState.Failed(err)
                            }
                        } else {
                            _trackerCharacters.value = null
                            _trackerStaff.value = null
                            _trackerRecommendations.value = null
                        }
                        val related = runCatchingTracker {
                            kotlinx.coroutines.withTimeout(TRACKER_SECTION_TIMEOUT_MS) {
                                metadata.related(meta)
                            }
                        }
                        ensureActive()
                        _related.value = related.orEmpty().distinctBy { it.id }
                    }
                }
            }
        }
        viewModelScope.launch(ScreenErrors) {
            val lookup = bookInfoLookup ?: return@launch
            val e = initialEntry ?: entry.first { it != null } ?: return@launch
            if (e.type != ContentType.BOOK && e.type != ContentType.AUDIO) return@launch
            if (settings.incognito.get()) return@launch
            if (_bookOnlineInfo.value != null) return@launch
            network.online.first { it }
            val info = runCatchingTracker {
                kotlinx.coroutines.withTimeout(TRACKER_SECTION_TIMEOUT_MS) {
                    lookup.lookup(e.title, e.author)
                }
            }
            if (info != null) _bookOnlineInfo.value = info
        }
        viewModelScope.launch(ScreenErrors) {
            combine(
                combine(entry, externalMetadata, tracks) { e, meta, list -> Triple(e, meta, list) },
                combine(
                    settings.incognito.flow,
                    settings.metadataAutoMatchDismissed.flow,
                    network.online,
                ) { incognito, dismissed, online -> Triple(incognito, dismissed, online) },
            ) { (e, meta, trackList), (incognito, dismissed, online) ->
                if (autoMatchAttempted || !online || e == null || meta != null || incognito) return@combine null
                if (entryId.toString() in dismissed) return@combine null
                if (e.type != ContentType.MANGA && e.type != ContentType.NOVEL) return@combine null
                if (e.title.isBlank()) return@combine null
                e to trackList
            }.collect { candidate ->
                val (e, trackList) = candidate ?: return@collect
                if (autoMatchAttempted) return@collect
                if (settings.incognito.get()) return@collect
                if (metadata.getLink(entryId) != null) return@collect
                if (entryId.toString() in settings.metadataAutoMatchDismissed.get()) return@collect
                kotlinx.coroutines.delay(TRANSITION_SETTLE_MS)
                autoMatchAttempted = true
                val matched = resolveAutoMatch(e, trackList) ?: return@collect
                metadata.setAutomaticLink(entryId, matched)
            }
        }
    }

    private suspend fun refreshDetailsQuietly() {
        val now = System.currentTimeMillis()
        val last = titleRefreshStamps[entryId]
        if (last != null && now - last < TITLE_QUIET_REFRESH_TTL_MS) return
        if (runCatching { catalog.refresh(entryId) }.isSuccess) {
            titleRefreshStamps[entryId] = System.currentTimeMillis()
        }
    }

    fun refresh() = viewModelScope.launch(ScreenErrors) {
        refreshing.value = true
        loadError.value = null
        val isBookOrAudio = entry.value?.type == ContentType.BOOK || entry.value?.type == ContentType.AUDIO
        if (isBookOrAudio) {
            loadLinks(forceRefresh = true)
            runCatchingApp { catalog.refresh(entryId) }
                .onSuccess { titleRefreshStamps[entryId] = System.currentTimeMillis() }
                .onFailure { err ->
                    if (loadError.value == null && links.value.isNullOrEmpty()) {
                        loadError.value = err
                    }
                }
        } else {
            runCatchingApp {
                val added = catalog.refresh(entryId)
                // "Added" counts notifications, which exclude the first sync. Room may still be
                // delivering the previous empty snapshot when the transaction returns.
                _emptyChaptersConfirmed.value = added == 0 && allChapters.value.isNullOrEmpty() &&
                    !catalog.hasChapters(entryId)
                added
            }
                .onSuccess { n ->
                    titleRefreshStamps[entryId] = System.currentTimeMillis()
                    if (n > 0) _events.send(CatalogEvent.Message(R.string.title_new_chapters, n.toString()))
                }
                .onFailure { loadError.value = it }
        }
        if (externalMetadata.value != null && (
                _trackerDetails.value == null ||
                _trackerCharacters.value is TrackerSectionState.Failed ||
                _trackerStaff.value is TrackerSectionState.Failed ||
                _trackerRecommendations.value is TrackerSectionState.Failed
            )
        ) {
            metadataReloadTick.value++
        }
        refreshing.value = false
    }

    /** Download links of a catalog book: preferred formats first, duplicates removed. */
    private suspend fun loadLinks(forceRefresh: Boolean = false) {
        if (forceRefresh) catalog.invalidateBookLinks(entryId)
        val previous = links.value
        if (previous.isNullOrEmpty()) {
            links.value = null
        }
        runCatchingApp { catalog.bookLinks(entryId) }
            .onSuccess {
                loadError.value = null
                links.value = it
            }
            .onFailure {
                loadError.value = it
                // Keep previously loaded links usable on transient refresh errors instead of wiping them out.
                links.value = previous?.takeIf { it.isNotEmpty() } ?: emptyList()
            }
    }

    /** Adds the title to a tab or takes it out. */
    fun setTab(tabId: Long, member: Boolean) = viewModelScope.launch(ScreenErrors) { catalog.tabs.setOnline(listOf(entryId), tabId, member) }

    /** Creates a tab and hands its id to [onCreated] (the tab picker ticks it). */
    fun createTab(name: String, onCreated: (Long) -> Unit = {}) = viewModelScope.launch(ScreenErrors) {
        if (name.isNotBlank()) onCreated(catalog.tabs.create(name))
    }

    val libraryPins: StateFlow<Set<String>> = settings.libraryPins.stateIn(viewModelScope)

    fun togglePin(key: String) = viewModelScope.launch(ScreenErrors) {
        settings.libraryPins.update { if (key in it) it - key else it + key }
    }

    fun setFavorite(favorite: Boolean, tabIds: Set<Long> = emptySet()) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { catalog.setFavorite(entryId, favorite, tabIds) }
            .onSuccess {
                if (!favorite) settings.libraryPins.update { it - "online:$entryId" }
                _events.send(CatalogEvent.Message(if (favorite) R.string.title_added else R.string.title_removed))
            }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    // Sort and filters

    fun updateDisplay(transform: (ChapterDisplay) -> ChapterDisplay) = viewModelScope.launch(ScreenErrors) {
        catalog.setChapterDisplay(entryId, transform(catalog.chapterDisplay(entryId)))
    }

    /** Sorts by [mode]; picking the current mode again flips the direction. */
    fun setSort(mode: ChapterSortMode) = updateDisplay { d -> if (d.sort == mode) d.copy(descending = !d.descending) else d.copy(sort = mode) }

    fun toggleScanlator(name: String) = updateDisplay { d ->
        d.copy(excludedScanlators = if (name in d.excludedScanlators) d.excludedScanlators - name else d.excludedScanlators + name)
    }

    fun resetFilters() = updateDisplay { it.copy(unreadOnly = false, downloadedOnly = false, bookmarkedOnly = false, hideDuplicates = false, excludedScanlators = emptySet()) }

    /** Makes the current sort and filters the default of every title. */
    fun useDisplayForAll() = viewModelScope.launch(ScreenErrors) {
        catalog.setChapterDisplayDefault(entryId, catalog.chapterDisplay(entryId))
        _events.send(CatalogEvent.Message(R.string.chapter_display_saved))
    }

    // Selection

    fun toggleSelect(id: Long) { selection.value = selection.value.let { if (id in it) it - id else it + id } }

    fun setSelection(ids: Set<Long>) { selection.value = ids }

    /** Selects every shown chapter. */
    fun selectAll() { selection.value = chapters.value.orEmpty().mapTo(LinkedHashSet()) { it.id } }
    fun selectUnread() { selection.value = chapters.value.orEmpty().filter { !it.read }.mapTo(LinkedHashSet()) { it.id } }

    fun invertSelection() {
        val current = selection.value
        selection.value = chapters.value.orEmpty().map { it.id }.filterNotTo(LinkedHashSet()) { it in current }
    }

    /** Adds every shown chapter between the first and the last selected one. */
    fun selectRange() {
        val shown = chapters.value.orEmpty()
        val current = selection.value
        val first = shown.indexOfFirst { it.id in current }
        val last = shown.indexOfLast { it.id in current }
        if (first < 0 || last <= first) return
        selection.value = current + shown.subList(first, last + 1).map { it.id }
    }

    fun clearSelection() { selection.value = emptySet() }

    fun setRead(ids: Collection<Long>, read: Boolean) = viewModelScope.launch(ScreenErrors) { catalog.setRead(ids, read); clearSelection() }
    fun setBookmarked(ids: Collection<Long>, value: Boolean) = viewModelScope.launch(ScreenErrors) { catalog.setBookmarked(ids, value); clearSelection() }

    /** This title's own check interval; null restores the app-wide setting. */
    fun setUpdateInterval(hours: Int?) = viewModelScope.launch(ScreenErrors) {
        catalog.setUpdateInterval(entryId, hours)
        scheduler.scheduleUpdates()
    }

    /** Leaves the title out of (or back in) automatic checks. The reading history is untouched. */
    fun setUpdateExcluded(excluded: Boolean) = viewModelScope.launch(ScreenErrors) {
        catalog.setUpdateExcluded(entryId, excluded)
        scheduler.scheduleUpdates()
    }

    /** Marks every chapter before [chapter] (in reading order, all groups) as read. */
    fun markPreviousRead(chapter: ChapterInfo) = viewModelScope.launch(ScreenErrors) {
        val slots = ChapterOrder.slots(ChapterOrder.reading(catalog.chapters(entryId)))
        val index = slots.indexOfFirst { s -> s.any { it.id == chapter.id } }
        if (index > 0) catalog.setRead(slots.take(index).flatten().map { it.id }, true)
        clearSelection()
    }

    // Downloads

    /** Chapters in reading order without the groups hidden by the filter. */
    private suspend fun downloadable(): List<ChapterInfo> {
        val d = catalog.chapterDisplay(entryId)
        return ChapterOrder.reading(catalog.chapters(entryId).filter { d.allows(it) })
    }

    /** Runs [queue] and reports how many chapters were queued. */
    private suspend fun reportQueued(queue: suspend () -> Int) {
        runCatchingApp { queue() }
            .onSuccess { n ->
                _events.send(if (n > 0) CatalogEvent.Count(R.plurals.title_download_queued_count, n) else CatalogEvent.Message(R.string.title_download_nothing))
            }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    private suspend fun enqueue(ids: List<Long>) = reportQueued { if (ids.isEmpty()) 0 else downloads.enqueueChapters(entryId, ids) }

    /** Downloads the given chapters (in reading order); failed downloads among them are retried. */
    fun download(ids: Collection<Long>) = viewModelScope.launch(ScreenErrors) {
        val wanted = ids.toHashSet()
        clearSelection()
        enqueue(ChapterOrder.reading(catalog.chapters(entryId)).filter { it.id in wanted }.map { it.id })
    }

    /** The next [n] chapters after the last read one that are not downloaded yet, one release each. */
    fun downloadNext(n: Int) = viewModelScope.launch(ScreenErrors) {
        if (n > 0) enqueue(ChapterOrder.upcoming(downloadable(), afterId = null, count = n).map { it.id })
    }

    /** Every unread chapter, one release each (the group the user reads). */
    fun downloadUnread() = viewModelScope.launch(ScreenErrors) { reportQueued { downloads.enqueueUnread(entryId) } }

    /** Every chapter that is not downloaded, one release each. */
    fun downloadAll() = viewModelScope.launch(ScreenErrors) {
        val reading = downloadable()
        val scanlator = ChapterOrder.preferredScanlator(reading)
        enqueue(ChapterOrder.slots(reading).filter { slot -> slot.none { it.downloaded } }.map { ChapterOrder.pick(it, scanlator).id })
    }

    fun exportNovelEpub(context: android.content.Context, uri: android.net.Uri) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp {
            withContext(Dispatchers.IO) {
                val out = context.contentResolver.openOutputStream(uri)
                    ?: throw java.io.IOException("Cannot open output file")
                out.use { downloads.exportNovelToEpub(entryId, it) }
            }
        }
            .onSuccess { count -> _events.send(CatalogEvent.Message(R.string.title_export_epub_done, count.toString())) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    /** [notify] false: the caller already told the user (the swipe's own "Undo" snackbar). */
    fun deleteDownloads(ids: Collection<Long>, notify: Boolean = true) = viewModelScope.launch(ScreenErrors) {
        downloads.deleteChapterFiles(ids)
        clearSelection()
        if (notify) _events.send(CatalogEvent.Message(R.string.title_downloads_deleted))
    }

    private val readDeletion = MutableStateFlow<app.yomu.data.download.RetentionPreview?>(null)
    val readDeletionPreview = readDeletion.asStateFlow()

    fun previewReadDeletion() = viewModelScope.launch(ScreenErrors) {
        runCatching { downloads.readOnlyPreview(entryId) }
            .onSuccess { if (it.isEmpty) reportDeleted(0) else readDeletion.value = it }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun dismissReadDeletion() { readDeletion.value = null }

    fun deleteReadDownloads(ids: List<Long>) = viewModelScope.launch(ScreenErrors) {
        runCatching { downloads.applyRetention(ids, entryId, readOnly = true) }
            .onSuccess { reportDeleted(it) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    /** Deletes every downloaded chapter of this title and its waiting downloads. */
    fun deleteAllDownloads() = viewModelScope.launch(ScreenErrors) { reportDeleted(downloads.deleteAllDownloads(entryId)) }

    val offlineReport = MutableStateFlow<app.yomu.data.download.DownloadRepository.TitleOfflineReport?>(null)

    fun checkOfflineReadiness() = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { downloads.checkTitleOfflineReadiness(entryId) }
            .onSuccess { offlineReport.value = it }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun repairBrokenDownloads() = viewModelScope.launch(ScreenErrors) {
        val broken = offlineReport.value?.brokenChapterIds.orEmpty()
        offlineReport.value = null
        if (broken.isEmpty()) return@launch
        runCatchingApp { downloads.repairBrokenChapters(entryId, broken) }
            .onSuccess { _events.send(CatalogEvent.Count(R.plurals.title_download_queued_count, broken.size)) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun dismissOfflineReport() {
        offlineReport.value = null
    }

    private suspend fun reportDeleted(n: Int) {
        _events.send(if (n > 0) CatalogEvent.Count(R.plurals.title_downloads_deleted_count, n) else CatalogEvent.Message(R.string.title_downloads_none))
    }

    /** The chapter to continue with (see [ChapterOrder.continueWith]); groups hidden by the filter are skipped. */
    fun continueChapter(): ChapterInfo? = computeContinueChapter(allChapters.value.orEmpty(), display.value)

    private fun computeContinueChapter(all: List<ChapterInfo>, d: ChapterDisplay): ChapterInfo? {
        if (all.isEmpty()) return null
        val allowed = all.filter { d.allows(it) }.ifEmpty { all }
        return ChapterOrder.continueWith(ChapterOrder.reading(allowed))
    }

    fun downloadBook(link: SBookLink) = viewModelScope.launch(ScreenErrors) {
        val e = entry.value ?: return@launch
        if (link.isAudioStream) {
            // Streams are listened to online: the book joins the library and opens in the player.
            _events.send(CatalogEvent.Message(R.string.title_audio_adding))
            runCatchingApp {
                val abs = sources.get(e.sourceId) as? app.yomu.data.source.audiobookshelf.AudiobookshelfSource
                val absItemId = abs?.let {
                    link.url.substringAfterLast("/item/", "").substringBefore('?').takeIf { id -> id.isNotBlank() }
                        ?: e.url.substringAfterLast("/item/", "").substringBefore('?').takeIf { id -> id.isNotBlank() }
                }
                if (abs != null && absItemId != null) {
                    val manifest = abs.buildStreamManifest(absItemId, e.title, e.author, e.coverUrl, e.description)
                    val outcome = audiobooks.add(manifest, coverHeaders = abs.imageHeaders())
                    val bookId = when (outcome) {
                        is ImportOutcome.Added -> outcome.bookId
                        is ImportOutcome.Duplicate -> outcome.bookId
                        is ImportOutcome.Failed -> null
                    }
                    if (bookId != null) absSync?.bind(bookId, e.sourceId, absItemId)
                    outcome
                } else {
                    val headers = runCatching { catalog.bookDownloadHeaders(e.sourceId, link.url) }.getOrDefault(emptyMap())
                    audiobooks.addStream(link.url, e.title, e.author, e.coverUrl, e.description, headers = headers)
                }
            }
                .onSuccess { outcome ->
                    when (outcome) {
                        is ImportOutcome.Added -> _events.send(CatalogEvent.OpenBook(outcome.bookId))
                        is ImportOutcome.Duplicate -> _events.send(CatalogEvent.OpenBook(outcome.bookId))
                        is ImportOutcome.Failed -> _events.send(CatalogEvent.Failure(outcome.error))
                    }
                }
                .onFailure { _events.send(CatalogEvent.Failure(it)) }
            return@launch
        }
        runCatchingApp {
            val headers = runCatching { catalog.bookDownloadHeaders(e.sourceId, link.url) }.getOrDefault(emptyMap())
            downloads.enqueueBook(e.title, link.url, link.mimeType, e.sourceId, headers, entryId = e.id)
        }.onSuccess { _events.send(CatalogEvent.Message(R.string.title_book_queued)) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    internal suspend fun clearAndAwaitForTest() {
        trackerSectionJobs.values.forEach { it.cancel() }
        trackerSectionJobs.clear()
        viewModelScope.coroutineContext[Job]?.cancelAndJoin()
    }

    companion object {
        private const val TITLE_QUIET_REFRESH_TTL_MS = 3 * 60_000L
        private const val TRANSITION_SETTLE_MS = 280L
        private const val TRACKER_SECTION_TIMEOUT_MS = 15_000L
        private val titleRefreshStamps = java.util.concurrent.ConcurrentHashMap<Long, Long>()
    }
}

// endregion

fun TrackSearchState.newQuery(text: String) = TrackSearchState(service, text, loading = text.isNotBlank())

suspend fun TrackSearchState.rankedResults(query: TrackQuery, rows: List<TrackSearchResult>): TrackSearchState =
    withContext(Dispatchers.Default) {
        // The tracker sheet uses the remote ID as its lazy row key.
        val unique = rows.distinctBy { it.remoteId }
        copy(
            loading = false,
            results = TrackMatcher.rank(query, unique).map { it.result },
            match = TrackMatcher.match(query, unique),
        )
    }
