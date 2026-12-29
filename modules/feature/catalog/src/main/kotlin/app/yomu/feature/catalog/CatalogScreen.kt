package app.yomu.feature.catalog

import app.yomu.core.ui.components.layoutChangeMotion
import app.yomu.core.ui.components.sharedCover
import app.yomu.core.ui.components.PinTiltIcon
import app.yomu.core.ui.components.RefreshSpinIcon
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.turnOnChange
import app.yomu.core.ui.components.FilterSheetBody
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.CountedIcon
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.activity.compose.BackHandler
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.GridListMorphIcon
import app.yomu.core.ui.components.YomuBadge
import app.yomu.core.ui.components.YomuListItem
import app.yomu.core.ui.components.YomuPullToRefresh
import app.yomu.core.ui.components.YomuTextButton

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Badge
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.YomuCheckbox
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.SelectAll
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassDockCapsule
import app.yomu.core.ui.components.LocalInsideSheet
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuSecondaryButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import app.yomu.core.ui.components.YomuSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.components.BookGridItem
import app.yomu.core.ui.components.BookListItem
import app.yomu.core.ui.components.CircleIconButton
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.PillTab
import app.yomu.core.ui.components.PillTabRow
import app.yomu.core.ui.components.PulseClickable
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.RemovableChip
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetAction
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetSectionHeader
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.TabActionsSheet
import app.yomu.core.ui.components.TabOption
import app.yomu.core.ui.components.TabsPickerSheet
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.GlassPill
import androidx.compose.foundation.layout.FlowRow
import app.yomu.core.ui.components.ToolbarPill
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.YomuTab
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.catalog.HistoryEntry
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceInfo
import app.yomu.domain.catalog.LibraryDisplay
import app.yomu.domain.catalog.LibrarySortMode
import app.yomu.domain.catalog.SourceListFilter
import app.yomu.domain.catalog.SourceSortMode
import app.yomu.domain.model.BookCollection
import app.yomu.domain.model.CatalogEntry
import app.yomu.source.SourceContent
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.yomu.core.ui.R as CoreR

private enum class HomeTab { SOURCES, LIBRARY, UPDATES, HISTORY, DISCOVER }

/** Catalog home: sources, the online library (favourites), updates feed and reading history. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    viewModel: CatalogHomeViewModel,
    onOpenSource: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    onReadChapter: (Long) -> Unit,
    onGlobalSearch: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenWebView: (String) -> Unit = {},
    onOpenSourceSettings: (Long) -> Unit = {},
    /** The connection wizard: what "Add" leads to (S01). */
    onAddSource: () -> Unit = {},
    /** The plan of the next automatic checks (U02). */
    onOpenUpdatesPlan: () -> Unit = {},
    /** A newer app release: the compact banner under the search (A1). */
    updateBanner: (@Composable () -> Unit)? = null,
    /** A widget or a notification asked for the updates feed: the catalog opens on that tab once. */
    openUpdatesTab: Boolean = false,
    onUpdatesTabOpened: () -> Unit = {},
    onOpenDiscoverTitle: (Long) -> Unit = {},
    onSearchDiscoverQuery: (String) -> Unit = { onGlobalSearch() },
) {
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    val sourceListing by viewModel.sourceListing.collectAsStateWithLifecycle()
    val langs by viewModel.languages.collectAsStateWithLifecycle()
    val allLangs by viewModel.allLanguages.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val libraryTotal by viewModel.libraryTotal.collectAsStateWithLifecycle()
    val libraryDisplay by viewModel.libraryDisplay.collectAsStateWithLifecycle()
    val sourceQuery by viewModel.sourceQuery.collectAsStateWithLifecycle()
    val sourceSort by viewModel.sourceSort.collectAsStateWithLifecycle()
    val sourceFilter by viewModel.sourceFilter.collectAsStateWithLifecycle()
    val languageCounts by viewModel.languageCounts.collectAsStateWithLifecycle()
    val health by viewModel.health.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val tabMembers by viewModel.tabMembers.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val newCount by viewModel.newCount.collectAsStateWithLifecycle()
    val extensionUpdates by viewModel.extensionUpdates.collectAsStateWithLifecycle()
    val incognito by viewModel.incognito.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    // Pencil of the Sources tab: pick many sources and pin, enable or hide them at once.
    var editingSources by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(tab) { if (HomeTab.entries[tab] != HomeTab.SOURCES) editingSources = false }
    LaunchedEffect(openUpdatesTab) {
        if (openUpdatesTab) {
            tab = HomeTab.UPDATES.ordinal
            onUpdatesTabOpened()
        }
    }
    val pickFolder =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(viewModel::configureLocal) }

    CatalogEventsEffect(viewModel.events, snackbar, onOpenTitle, onOpenWebView = onOpenWebView)

    val topBarBackdrop = rememberHazeState()
    Scaffold(
        contentWindowInsets = topLevelContentInsets(),
        topBar = {
            GlassTopBarBackground(topBarBackdrop) { Column {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = { TopBarTitle(stringResource(R.string.catalog_title)) },
                    actions = {
                        GlassIconButton(onClick = onGlobalSearch) {
                            Icon(ActionIcons.Search, stringResource(R.string.global_search))
                        }
                        Box {
                            GlassIconButton(onClick = { showMenu = true }) { MoreActionIcon(expanded = showMenu, contentDescription = stringResource(CoreR.string.more)) }
                            YomuDropdownMenu(showMenu, onDismissRequest = { showMenu = false }) {
                                YomuMenuItem(
                                    text = stringResource(CoreR.string.incognito_mode),
                                    icon = if (incognito) Icons.Filled.VisibilityOff else Icons.Outlined.Visibility,
                                    selected = incognito,
                                    onClick = { showMenu = false; viewModel.setIncognito(!incognito) },
                                )
                                YomuMenuItem(
                                    text = stringResource(R.string.catalog_downloads),
                                    icon = ActionIcons.Download,
                                    onClick = { showMenu = false; onOpenDownloads() },
                                )
                                YomuMenuItem(
                                    text = stringResource(R.string.catalog_local_folder),
                                    icon = Icons.Filled.FolderOpen,
                                    onClick = { showMenu = false; pickFolder.launch(null) },
                                )
                                YomuMenuItem(
                                    text = stringResource(R.string.catalog_check_updates),
                                    icon = ActionIcons.Refresh,
                                    onClick = { showMenu = false; viewModel.checkUpdates() },
                                )
                                YomuMenuItem(
                                    text = stringResource(R.string.upcoming_title),
                                    icon = Icons.Outlined.Schedule,
                                    onClick = { showMenu = false; onOpenUpdatesPlan() },
                                )
                            }
                        }
                    },
                )
                // A scrollable row keeps long labels whole; a fixed row clipped them into "Ис…" at large fonts.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState(), overscrollEffect = null)
                        .padding(horizontal = Dimens.l),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HomeTab.entries.forEachIndexed { i, t ->
                        YomuTab(
                            selected = tab == i,
                            onClick = { tab = i },
                            text = {
                                when (t) {
                                    HomeTab.DISCOVER -> Text(stringResource(R.string.catalog_tab_discover), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    HomeTab.SOURCES -> Text(stringResource(R.string.catalog_tab_sources), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    HomeTab.LIBRARY -> Text(stringResource(R.string.catalog_tab_library), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    HomeTab.UPDATES -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(stringResource(R.string.catalog_tab_updates), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                        if (newCount > 0) YomuBadge(newCount.coerceAtMost(99).toString())
                                    }
                                    HomeTab.HISTORY -> Text(stringResource(R.string.catalog_tab_history), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            },
                        )
                    }
                }
            } }
        },
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = topBarBackdrop) },
    ) { padding ->
        TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(topBarBackdrop), drawBehindTopBar = true) {
            when (HomeTab.entries[tab]) {
                HomeTab.DISCOVER -> DiscoverTab(
                    topInset = padding.calculateTopPadding(),
                    onUpdates = { tab = HomeTab.UPDATES.ordinal },
                    onOpenTitle = onOpenDiscoverTitle,
                    onOpenCatalogTitle = onOpenTitle,
                    onFindInSources = onSearchDiscoverQuery,
                    onOpenExtensions = onOpenExtensions,
                    onShowMessage = { msg -> snackbarScope.launch { snackbar.showSnackbar(msg) } },
                )
                HomeTab.SOURCES -> SourcesTab(
                    topInset = padding.calculateTopPadding(),
                    ready = ready,
                    listing = sourceListing,
                    query = sourceQuery,
                    sort = sourceSort,
                    health = health,
                    langs = langs,
                    allLangs = allLangs,
                    filter = sourceFilter,
                    languageCounts = languageCounts,
                    viewModel = viewModel,
                    onOpenSource = { s ->
                        if (s.kind == SourceInfo.Kind.LOCAL && !viewModel.localConfigured) pickFolder.launch(null) else onOpenSource(s.id)
                    },
                    onAddSource = onAddSource,
                    onPickFolder = { pickFolder.launch(null) },
                    onOpenExtensions = onOpenExtensions,
                    onOpenWebView = onOpenWebView,
                    onOpenSourceSettings = onOpenSourceSettings,
                    editing = editingSources,
                    onToggleEditing = { editingSources = !editingSources },
                    extensionUpdates = extensionUpdates,
                    updateBanner = updateBanner,
                )
                HomeTab.LIBRARY -> LibraryTab(favorites, libraryTotal, libraryDisplay, tabs, tabMembers, viewModel, onOpenTitle, onBrowse = { tab = 0 }, topInset = padding.calculateTopPadding())
                HomeTab.UPDATES -> UpdatesFeedPane(viewModel, onReadChapter, onOpenTitle, padding.calculateTopPadding())
                HomeTab.HISTORY -> {
                    var confirmClear by remember { mutableStateOf(false) }
                    var filter by remember { mutableStateOf(app.yomu.domain.catalog.HistoryFilter()) }
                    val shown = remember(history, filter) { history.filter { filter.matches(it.toViewItem()) } }
                    FeedTab(
                        entries = shown,
                        emptyTitle = stringResource(R.string.history_empty),
                        emptyIcon = Icons.Outlined.History,
                        topInset = padding.calculateTopPadding(),
                        header = { hasEntries ->
                            if (history.isNotEmpty()) {
                                YomuTextButton(onClick = { confirmClear = true }, modifier = Modifier.padding(horizontal = Dimens.s)) {
                                    Icon(Icons.Filled.DeleteSweep, null)
                                    Text(stringResource(R.string.history_clear), Modifier.padding(start = Dimens.s))
                                }
                            }
                            if (hasEntries) HistoryFilterRow(filter) { filter = it }
                        },
                        onClick = { onReadChapter(it.chapter.id) },
                        onOpenTitle = { onOpenTitle(it.chapter.entryId) },
                        onRemove = { viewModel.removeHistory(it.chapter.id) },
                        onMarkRead = viewModel::setChaptersRead,
                        onDownload = viewModel::downloadChapters,
                        onRemoveSelected = viewModel::removeHistory,
                    )
                    if (confirmClear) {
                        ConfirmDialog(
                            title = stringResource(R.string.history_clear),
                            text = stringResource(R.string.history_clear_confirm),
                            confirmLabel = stringResource(CoreR.string.clear),
                            onConfirm = viewModel::clearHistory,
                            onDismiss = { confirmClear = false },
                            destructive = true,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SourcesTab(
    topInset: androidx.compose.ui.unit.Dp,
    ready: Boolean,
    listing: CatalogSourceListing,
    query: String,
    sort: SourceSortMode,
    health: Map<Long, SourceHealth>,
    langs: Set<String>,
    allLangs: List<String>,
    filter: SourceListFilter,
    languageCounts: Map<String, Int>,
    viewModel: CatalogHomeViewModel,
    onOpenSource: (SourceInfo) -> Unit,
    onAddSource: () -> Unit,
    onPickFolder: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenWebView: (String) -> Unit,
    onOpenSourceSettings: (Long) -> Unit,
    editing: Boolean,
    onToggleEditing: () -> Unit,
    extensionUpdates: Int,
    updateBanner: (@Composable () -> Unit)? = null,
) {
    val sources = listing.sources
    var menuFor by remember { mutableStateOf<SourceInfo?>(null) }
    var removeFor by remember { mutableStateOf<SourceInfo?>(null) }
    var showFilters by remember { mutableStateOf(false) }
    var showLanguages by remember { mutableStateOf(false) }
    var universalOpen by rememberSaveable { mutableStateOf(true) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulk by remember { mutableStateOf(false) }
    val refreshing by viewModel.refreshingSources.collectAsStateWithLifecycle()
    val checkingSources by viewModel.checkingSources.collectAsStateWithLifecycle()
    val installedAdultSourcesHidden by viewModel.installedAdultSourcesHidden.collectAsStateWithLifecycle()
    val grid by viewModel.sourceGrid.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val fontScale = LocalDensity.current.fontScale
    // Four tiles on an ordinary phone (B1); a narrow screen or a large font leaves room for two or three.
    val columns = remember(configuration.screenWidthDp, fontScale) {
        val width = configuration.screenWidthDp
        when {
            fontScale >= 1.6f -> 2
            fontScale >= 1.25f -> if (width >= 500) 3 else 2
            width >= 600 -> 5
            width >= 400 -> 4
            width >= 330 -> 3
            else -> 2
        }
    }
    val visibleIds = remember(sources) { sources.mapTo(HashSet()) { it.id } }
    val selectedVisible = remember(selected, visibleIds) { selected.intersect(visibleIds) }
    BackHandler(enabled = editing && !showBulk) { onToggleEditing() }
    LaunchedEffect(visibleIds) {
        selected = selected.intersect(visibleIds)
        if (selected.isEmpty()) showBulk = false
    }
    LaunchedEffect(editing) { if (!editing) { selected = emptySet(); showBulk = false } }
    fun toggle(id: Long) { selected = if (id in selected) selected - id else selected + id }
    if (!ready || !listing.loaded) {
        SkeletonList(Modifier.fillMaxSize())
        return
    }
    // Split once per list, not on every recomposition of the tab.
    val (external, remaining) = remember(sources, editing, query) {
        if (editing || query.isNotBlank()) emptyList<SourceInfo>() to sources
        else sources.partition { it.externalExtension }
    }
    val (pinned, others) = remember(remaining) { remaining.partition { it.pinned } }
    val filtered = !listing.showingExcluded && listing.excludedCount > 0
    // One section per language while the list mixes many of them (an extension ships a source per language, and a
    // flat multilingual list reads as random duplicates); a search and the bulk editor stay flat.
    val universalLabel = stringResource(R.string.catalog_section_universal)
    val otherLabel = stringResource(R.string.catalog_section_other)
    val grouping = !editing && query.isEmpty() && !filter.isActive &&
        others.map { it.lang }.distinct().size > 1
    val hasLeadingSection = pinned.isNotEmpty() || external.isNotEmpty()
    val sections: List<Triple<String, String?, List<SourceInfo>>> = remember(others, grouping, allLangs, universalLabel, otherLabel, hasLeadingSection) {
        if (!grouping) {
            val flatHeader = if (hasLeadingSection && others.isNotEmpty()) otherLabel else null
            listOf(Triple("all", flatHeader, others))
        } else {
            val universal = others.filter { SourceVariants.isMultiLang(it.lang) || it.kind == SourceInfo.Kind.LOCAL || it.kind == SourceInfo.Kind.OPDS }
            val byLang = (others - universal.toSet()).groupBy { it.lang }
            val ordered = byLang.entries
                .sortedBy { (lang, _) -> allLangs.indexOf(lang).takeIf { it >= 0 } ?: Int.MAX_VALUE }
                .map { (lang, list) -> Triple(lang, languageName(lang), list) }
            buildList {
                if (universal.isNotEmpty()) add(Triple("universal", universalLabel, universal))
                addAll(ordered)
            }
        }
    }
    YomuPullToRefresh(
        isRefreshing = refreshing,
        onRefresh = { if (!editing) viewModel.refreshSources() },
        modifier = Modifier.fillMaxSize(),
    ) {
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        app.yomu.core.ui.components.OnTabReselect { reduced ->
            if (reduced) list.scrollToItem(0) else list.animateScrollToItem(0)
        }
        val wideSourceAction = fontScale >= 1.35f || configuration.screenWidthDp < 340
        val bulkBackdrop = rememberHazeState()
        val showActions = editing && sources.isNotEmpty()
        LazyColumn(
            Modifier.fillMaxSize().layoutChangeMotion(grid).hazeSource(bulkBackdrop),
            state = list,
            contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(if (showActions) 76.dp else Dimens.xl)),
        ) {
            if (!editing && wideSourceAction) item(key = "source-add") {
                YomuSecondaryButton(
                    onClick = onAddSource,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                ) {
                    Icon(ActionIcons.Add, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.connection_title), Modifier.padding(start = Dimens.xs))
                }
            }
            item(key = "source-actions") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!editing) {
                        if (wideSourceAction) Spacer(Modifier.weight(1f))
                        else YomuSecondaryButton(onClick = onAddSource, modifier = Modifier.weight(1f)) {
                            Icon(ActionIcons.Add, null, Modifier.size(18.dp))
                            Text(
                                stringResource(R.string.connection_title),
                                Modifier.padding(start = Dimens.xs),
                            )
                        }
                        // "Manage": the installed extensions and their repositories, with the update count on the icon.
                        CountedIcon(extensionUpdates) {
                            GlassIconButton(onClick = onOpenExtensions) {
                                Icon(Icons.Filled.Extension, stringResource(R.string.ext_title))
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (editing || sources.isNotEmpty()) {
                        // The bulk editor as a tonal circle: the same look as the other header buttons, so a bare icon
                        // does not hide a mode switch among two labelled buttons.
                        CircleIconButton(
                            if (editing) ActionIcons.Check else ActionIcons.Edit,
                            stringResource(if (editing) R.string.source_bulk_done else R.string.source_bulk_edit),
                            onToggleEditing,
                        )
                    }
                    if (!editing && sources.isNotEmpty()) {
                        GlassIconButton(onClick = { viewModel.setSourceGrid(!grid) }) {
                            GridListMorphIcon(
                                isGrid = grid,
                                contentDescription = stringResource(if (grid) R.string.sources_show_list else R.string.sources_show_grid),
                            )
                        }
                    }
                }
            }
            if (sources.isNotEmpty() || filtered || query.isNotEmpty() || listing.showingExcluded) {
                item(key = "tools") {
                    Column(Modifier.fillMaxWidth().padding(bottom = Dimens.xs)) {
                        SearchField(
                            query = query,
                            onQueryChange = { viewModel.sourceQuery.value = it },
                            placeholder = stringResource(R.string.sources_search_hint),
                            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                        )
                        // A newer Yomu sits right under the search field: one line, one action, and a cross that
                        // hides it for this version (the dot on Settings and the manual check stay).
                        if (!editing && query.isBlank()) updateBanner?.invoke()
                        SourceFilterBar(
                            filter = filter,
                            langs = langs,
                            listing = listing,
                            searching = query.isNotBlank(),
                            onToggleExcluded = { viewModel.showExcludedSources(!listing.showingExcluded) },
                            onOpenFilters = { viewModel.showExcludedSources(false); showFilters = true },
                            onOpenLanguages = { viewModel.showExcludedSources(false); showLanguages = true },
                            onUpdate = { viewModel.updateSourceFilter(it) },
                            modifier = Modifier.padding(top = Dimens.xs),
                        )
                    }
                }
            }
            if (!editing && installedAdultSourcesHidden) {
                item(key = "safe-content") {
                    YomuTextButton(
                        onClick = { viewModel.showInstalledAdultSources() },
                        modifier = Modifier.padding(horizontal = Dimens.l),
                    ) {
                        Text(stringResource(R.string.catalog_show_installed_adult))
                    }
                }
            }
            if (sources.isEmpty() && query.isNotEmpty()) {
                item(key = "not-found") {
                    EmptyState(
                        title = stringResource(R.string.sources_not_found, query),
                        icon = ActionIcons.Search,
                        actionLabel = stringResource(CoreR.string.clear),
                        onAction = { viewModel.sourceQuery.value = "" },
                        message = if (filtered) stringResource(R.string.source_filter_empty) else null,
                        modifier = Modifier.fillMaxWidth().padding(top = Dimens.xl),
                    )
                }
            } else if (sources.isEmpty() && filtered) {
                item(key = "filtered-empty") {
                    EmptyState(
                        title = stringResource(R.string.source_filter_empty),
                        icon = Icons.Filled.FilterList,
                        modifier = Modifier.fillMaxWidth().padding(top = Dimens.xl),
                    )
                }
            } else if (sources.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = stringResource(R.string.sources_empty),
                        message = stringResource(R.string.sources_empty_hint),
                        icon = Icons.Outlined.Public,
                        actionLabel = stringResource(R.string.ext_title),
                        onAction = onOpenExtensions,
                    )
                }
            }
            val row: @Composable LazyItemScope.(SourceInfo) -> Unit = { s ->
                SourceRow(
                    s = s,
                    health = health[s.id],
                    checking = s.id in checkingSources,
                    editing = editing,
                    selected = s.id in selectedVisible,
                    onOpen = { if (editing) toggle(s.id) else onOpenSource(s) },
                    menuExpanded = menuFor?.id == s.id,
                    onMenu = { menuFor = s },
                    onPin = { viewModel.setPinned(s.id, !s.pinned) },
                    modifier = motionItem(),
                )
            }

            // One section is either rows or a grid of large icons; the headers, search and pinning stay the same.
            fun LazyListScope.sourceEntries(sectionKey: String, list: List<SourceInfo>) {
                if (!grid) {
                    items(list, key = { it.id }) { row(it) }
                    return
                }
                list.chunked(columns).forEachIndexed { index, chunk ->
                    item(key = "g-$sectionKey-$index") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Dimens.m),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            chunk.forEach { s ->
                                SourceTile(
                                    s = s,
                                    health = health[s.id],
                                    checking = s.id in checkingSources,
                                    editing = editing,
                                    selected = s.id in selectedVisible,
                                    onOpen = { if (editing) toggle(s.id) else onOpenSource(s) },
                                    onMenu = { menuFor = s },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            if (external.isNotEmpty()) {
                item(key = "h-external") { ListHeader(stringResource(R.string.catalog_section_external), motionItem()) }
                sourceEntries("external", external)
            }
            if (pinned.isNotEmpty()) {
                item(key = "h-pinned") { ListHeader(stringResource(R.string.catalog_section_pinned), motionItem()) }
                sourceEntries("pinned", pinned)
            }
            sections.forEach { (key, label, list) ->
                if (label != null && list.isNotEmpty()) {
                    if (key == "universal") {
                        item(key = "h-$key") {
                            CollapsibleHeader("$label · ${list.size}", open = universalOpen) { universalOpen = !universalOpen }
                        }
                    } else {
                        item(key = "h-$key") { ListHeader("$label · ${list.size}", motionItem()) }
                    }
                }
                if (key != "universal" || universalOpen) sourceEntries(key, list)
            }
        }
        if (showActions) {
            CatalogSelectionBar(
                GlassBackdrop.Capture(bulkBackdrop),
                Modifier.align(Alignment.BottomCenter).padding(bottom = navBarBottomPadding(Dimens.xs)),
            ) {
                IconButton(onClick = { selected = emptySet() }, enabled = selectedVisible.isNotEmpty()) {
                    Icon(ActionIcons.Close, stringResource(R.string.source_bulk_clear))
                }
                Text(stringResource(R.string.source_bulk_selected, selectedVisible.size), style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { selected = visibleIds }) {
                    Icon(Icons.Filled.SelectAll, stringResource(R.string.source_bulk_select_all))
                }
                IconButton(onClick = { showBulk = true }, enabled = selectedVisible.isNotEmpty()) {
                    MoreActionIcon(showBulk, stringResource(R.string.source_bulk_actions))
                }
            }
        }
    }

    if (showFilters) {
        SourceFilterSheet(
            filter = filter,
            sort = sort,
            onSort = { viewModel.setSourceSort(it) },
            onUpdate = { viewModel.updateSourceFilter(it) },
            onReset = {
                viewModel.resetSourceFilters()
                showFilters = false
            },
            onUnhideAll = {
                viewModel.unhideAllSources()
                showFilters = false
            },
            onDismiss = { showFilters = false },
        )
    }
    if (showLanguages) {
        SourceLanguagesSheet(
            all = allLangs,
            counts = languageCounts,
            selected = langs,
            onToggle = { viewModel.toggleLanguage(it) },
            onAll = { viewModel.clearLanguages() },
            onDefault = { viewModel.defaultLanguages() },
            onDismiss = { showLanguages = false },
        )
    }
    menuFor?.let { s ->
        YomuSheet(onDismiss = { menuFor = null }) {
            SheetTitle(s.name)
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                val actions = buildList<@Composable () -> Unit> {
                    if (s.kind != SourceInfo.Kind.LOCAL && (s.capabilities.popular || s.capabilities.latest) && s.id !in checkingSources) {
                        add {
                            SheetAction(ActionIcons.Refresh, stringResource(R.string.source_check_availability)) {
                                menuFor = null
                                viewModel.checkSourceAvailability(s)
                            }
                        }
                    }
                    s.webUrl?.let { url ->
                        add {
                            SheetAction(Icons.Filled.OpenInBrowser, stringResource(R.string.source_open_browser)) {
                                menuFor = null
                                onOpenWebView(url)
                            }
                        }
                    }
                    if (s.hasSettings) {
                        add {
                            SheetAction(ActionIcons.Adjust, stringResource(R.string.source_settings)) {
                                menuFor = null
                                onOpenSourceSettings(s.id)
                            }
                        }
                    }
                    add {
                        SheetAction(if (s.pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin, stringResource(if (s.pinned) R.string.source_unpin else R.string.source_pin)) {
                            viewModel.setPinned(s.id, !s.pinned); menuFor = null
                        }
                    }
                    add {
                        SheetAction(if (s.enabled) Icons.Outlined.Block else Icons.Outlined.CheckCircle, stringResource(if (s.enabled) R.string.source_disable else R.string.source_enable)) {
                            viewModel.setEnabled(s.id, !s.enabled); menuFor = null
                        }
                    }
                    if (!s.extensionHidden || s.individuallyHidden) {
                        add {
                            SheetAction(
                                if (s.individuallyHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                stringResource(if (s.individuallyHidden) R.string.source_unhide else R.string.source_hide),
                            ) {
                                viewModel.setHidden(s.id, !s.individuallyHidden)
                                menuFor = null
                            }
                        }
                    }
                    s.extensionPkg?.let { pkg ->
                        add {
                            SheetAction(
                                if (s.extensionHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                stringResource(
                                    if (s.extensionHidden) R.string.source_unhide_extension else R.string.source_hide_extension,
                                    s.extensionName ?: pkg,
                                ),
                            ) {
                                viewModel.setExtensionHidden(pkg, !s.extensionHidden)
                                menuFor = null
                            }
                        }
                    }
                    if (s.kind == SourceInfo.Kind.LOCAL) {
                        add {
                            SheetAction(Icons.Filled.Folder, stringResource(R.string.catalog_local_folder)) { menuFor = null; onPickFolder() }
                        }
                    }
                }
                SettingsGroup {
                    actions.forEachIndexed { idx, row ->
                        if (idx > 0) SheetRowDivider()
                        row()
                    }
                }
                if (s.removable) {
                    SettingsGroup {
                        SheetAction(ActionIcons.Delete, stringResource(R.string.source_remove), destructive = true) { removeFor = s; menuFor = null }
                    }
                }
            }
        }
    }
    removeFor?.let { s ->
        val messageRes = if (s.kind == SourceInfo.Kind.BUILT_IN) {
            R.string.source_remove_builtin_confirm
        } else {
            R.string.source_remove_confirm
        }
        ConfirmDialog(
            title = stringResource(R.string.source_remove),
            text = stringResource(messageRes, s.name),
            confirmLabel = stringResource(CoreR.string.delete),
            onConfirm = { viewModel.removeOpds(s.id) },
            onDismiss = { removeFor = null },
            destructive = true,
        )
    }
    if (showBulk && selectedVisible.isNotEmpty()) {
        YomuSheet(onDismiss = { showBulk = false }) {
            SheetTitle(stringResource(R.string.source_bulk_title, selectedVisible.size))
            fun applyToSelection(block: (Set<Long>) -> Unit) { block(selectedVisible); selected = emptySet(); showBulk = false }
            val bulkRows = buildList<@Composable () -> Unit> {
                add { SheetAction(Icons.Filled.PushPin, stringResource(R.string.source_bulk_pin)) { applyToSelection { viewModel.setPinned(it, true) } } }
                add { SheetAction(Icons.Outlined.PushPin, stringResource(R.string.source_bulk_unpin)) { applyToSelection { viewModel.setPinned(it, false) } } }
                add { SheetAction(Icons.Outlined.CheckCircle, stringResource(R.string.source_bulk_enable)) { applyToSelection { viewModel.setEnabled(it, true) } } }
                add { SheetAction(Icons.Outlined.Block, stringResource(R.string.source_bulk_disable)) { applyToSelection { viewModel.setEnabled(it, false) } } }
                add { SheetAction(Icons.Outlined.VisibilityOff, stringResource(R.string.source_bulk_hide)) { applyToSelection { viewModel.setHidden(it, true) } } }
                val selectedSources = sources.filter { it.id in selectedVisible }
                val individuallyHidden = selectedSources.filter { it.individuallyHidden }.map { it.id }
                if (individuallyHidden.isNotEmpty()) {
                    add { SheetAction(Icons.Outlined.Visibility, stringResource(R.string.source_bulk_show)) { applyToSelection { viewModel.setHidden(individuallyHidden, false) } } }
                }
                val hiddenPackages = selectedSources.filter { it.extensionHidden }.mapNotNull { it.extensionPkg }.toSet()
                if (hiddenPackages.isNotEmpty()) {
                    add {
                        SheetAction(Icons.Outlined.Visibility, stringResource(R.string.source_bulk_show_extensions)) {
                            applyToSelection { viewModel.setExtensionsHidden(hiddenPackages, false) }
                        }
                    }
                }
                val extensionsToHide = selectedSources.filterNot { it.extensionHidden }.mapNotNull { it.extensionPkg }.toSet()
                if (extensionsToHide.isNotEmpty()) {
                    add {
                        SheetAction(Icons.Outlined.VisibilityOff, stringResource(R.string.source_bulk_hide_extensions)) {
                            applyToSelection { viewModel.setExtensionsHidden(extensionsToHide, true) }
                        }
                    }
                }
            }
            SettingsGroup {
                bulkRows.forEachIndexed { idx, row ->
                    if (idx > 0) SheetRowDivider()
                    row()
                }
            }
        }
    }
}

/** "Select all / Actions" row of the source bulk editor. */
@Composable
internal fun SourceBulkBar(selected: Int, onSelectAll: () -> Unit, onClear: () -> Unit, onActions: () -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        Text(
            stringResource(R.string.source_bulk_selected, selected),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        GlassPill(onClick = onSelectAll) {
            Text(
                stringResource(R.string.source_bulk_select_all),
                Modifier.padding(horizontal = Dimens.m),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (selected > 0) {
            GlassIconButton(onClick = onClear) {
                Icon(ActionIcons.Close, stringResource(R.string.source_bulk_clear))
            }
            GlassPill(onClick = onActions, selected = true) {
                Text(
                    stringResource(R.string.source_bulk_actions),
                    Modifier.padding(horizontal = Dimens.m),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SourceRow(
    s: SourceInfo,
    health: SourceHealth?,
    checking: Boolean,
    editing: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    menuExpanded: Boolean,
    onMenu: () -> Unit,
    onPin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val details = listOfNotNull(
        s.lang.takeIf { it.isNotBlank() && s.kind != SourceInfo.Kind.LOCAL }?.let { langLabel(it, single = true) },
        if (!s.enabled) stringResource(R.string.source_disabled) else null,
        if (s.hidden) stringResource(R.string.source_hidden) else null,
    )
    val lastError = health?.lastError
    val warning = when {
        checking -> null
        lastError != null -> errorMessage(lastError)
        health?.slow == true -> stringResource(R.string.source_slow)
        else -> null
    }
    val availability = when {
        checking -> stringResource(R.string.source_check_running)
        s.kind != SourceInfo.Kind.LOCAL && warning == null && (health?.lastSuccessAt ?: 0L) > 0L -> stringResource(R.string.source_responding)
        else -> null
    }
    val subtitle = (details + listOfNotNull(availability)).joinToString(" · ")
    val errorColor = MaterialTheme.colorScheme.error
    YomuListItem(
        containerColor = if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
        else MaterialTheme.colorScheme.surfaceContainer,
        headlineContent = {
            Text(s.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        },
        supportingContent = {
            Column(Modifier.padding(top = Dimens.xs), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    SourceContentBadge(s)
                    SourceKindBadge(s.kind)
                    if (s.isNsfw) {
                        SourceBadge(stringResource(R.string.ext_nsfw), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
                if (subtitle.isNotEmpty() || warning != null) {
                    Text(
                        buildAnnotatedString {
                            append(subtitle)
                            if (warning != null) {
                                if (subtitle.isNotEmpty()) append(" · ")
                                withStyle(SpanStyle(color = errorColor)) { append(warning) }
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        // Language, kind and the availability of long names wrap instead of hiding behind an ellipsis.
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        leadingContent = { SourceIcon(s) },
        trailingContent = {
            if (editing) {
                YomuCheckbox(checked = selected, onCheckedChange = null)
            } else {
                val actions: @Composable () -> Unit = {
                    GlassIconButton(onClick = onPin) {
                        PinTiltIcon(
                            pinned = s.pinned,
                            contentDescription = stringResource(if (s.pinned) R.string.source_unpin else R.string.source_pin),
                            tint = if (s.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    GlassIconButton(onClick = onMenu) { MoreActionIcon(expanded = menuExpanded, contentDescription = stringResource(CoreR.string.more)) }
                }
                if (LocalDensity.current.fontScale >= 1.35f) {
                    Column { actions() }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) { actions() }
                }
            }
        },
        modifier = modifier
            .padding(horizontal = Dimens.m, vertical = Dimens.xxs)
            .clip(MaterialTheme.shapes.large)
            .alpha(if (s.enabled && !s.hidden) 1f else 0.55f)
            .combinedClickable(onClick = onOpen, onLongClick = if (editing) onOpen else onMenu),
    )
}

/**
 * A source as a big icon with a two-line name (B1). Long press opens the same menu as a row, which is also how TalkBack
 * reaches pin, settings and the other actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SourceTile(
    s: SourceInfo,
    health: SourceHealth?,
    checking: Boolean,
    editing: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unavailable = !s.enabled || s.hidden
    val language = if (s.kind == SourceInfo.Kind.LOCAL) null else langLabel(s.lang, single = true)
    val badge = when {
        language == null -> null
        s.lang in setOf("", "all", "multi") -> "ML"
        s.lang == "other" -> "??"
        else -> s.lang.replace('_', '-').substringBefore('-').take(2).uppercase(java.util.Locale.ROOT)
    }
    // A square chip that keeps its physical size at any font scale: the language is spoken by the tile itself
    // ("name, full language"), so the visual code stays a small 2-3 letter mark on the icon.
    val badgeFontSize = with(LocalDensity.current) { 8.dp.toSp() }
    val badgeRowWidth = if (LocalConfiguration.current.fontScale >= 1.25f) 108.dp else 80.dp
    val openLabel = stringResource(R.string.ext_open_source)
    PulseClickable(
        onClick = onOpen,
        onLongClick = if (editing) onOpen else onMenu,
        onClickLabel = openLabel,
        onLongClickLabel = stringResource(CoreR.string.more),
        shape = MaterialTheme.shapes.large,
        scaleOnPress = true,
        modifier = modifier
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f) else Color.Transparent)
            .alpha(if (unavailable) 0.55f else 1f)
            .semantics { if (language != null) contentDescription = "${s.name}, $language" },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = Dimens.s, horizontal = Dimens.xxs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                Box(Modifier.align(Alignment.BottomCenter)) {
                    SourceIcon(s, size = 56.dp)
                    when {
                        checking -> ExpressiveLoadingIndicator(Modifier.align(Alignment.BottomEnd).size(14.dp))
                        health?.slow == true -> Icon(
                            Icons.Outlined.HourglassEmpty,
                            stringResource(R.string.source_slow),
                            Modifier.align(Alignment.BottomEnd).size(16.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(2.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (badge != null) {
                        Box(
                            Modifier.align(Alignment.TopEnd)
                                .offset(x = 3.dp, y = 1.dp)
                                .size(19.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clearAndSetSemantics {},
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                badge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = badgeFontSize,
                                    lineHeight = badgeFontSize,
                                    letterSpacing = 0.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
                Row(
                    Modifier.align(Alignment.TopCenter).widthIn(max = badgeRowWidth).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    when {
                        editing -> YomuCheckbox(checked = selected, onCheckedChange = null)
                        s.pinned -> Icon(
                            Icons.Filled.PushPin,
                            stringResource(R.string.catalog_section_pinned),
                            Modifier.size(16.dp).clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(2.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        else -> Spacer(Modifier.size(16.dp))
                    }
                }
            }
            Text(
                s.name,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
            )
        }
    }
}

/** A language section that folds away; the multilingual one starts open and remembers its state. */
@Composable
private fun CollapsibleHeader(text: String, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(start = Dimens.l, end = Dimens.l, top = Dimens.l, bottom = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        Icon(
            Icons.Filled.ExpandMore,
            null, Modifier.turnOnChange(open),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/** "Manga" / "Novels" / "Books" / "Audiobooks" in a colour of its own: the kind of a source is seen at once. */
@Composable
internal fun SourceContentBadge(s: SourceInfo) {
    val (label, icon) = when {
        s.audio -> stringResource(R.string.content_audiobooks) to Icons.Filled.Headphones
        s.content == SourceContent.MANGA -> contentLabel(LocalContext.current, s.content) to Icons.Outlined.AutoStories
        s.content == SourceContent.NOVEL -> contentLabel(LocalContext.current, s.content) to Icons.AutoMirrored.Outlined.Article
        else -> contentLabel(LocalContext.current, s.content) to Icons.AutoMirrored.Outlined.MenuBook
    }
    SourceBadge(label, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface, icon)
}

@Composable
internal fun SourceKindBadge(kind: SourceInfo.Kind) {
    val label = when (kind) {
        SourceInfo.Kind.BUILT_IN -> stringResource(R.string.source_kind_builtin)
        SourceInfo.Kind.EXTENSION -> stringResource(R.string.source_kind_extension)
        SourceInfo.Kind.OPDS -> "OPDS"
        SourceInfo.Kind.SERVER -> stringResource(R.string.source_kind_server)
        SourceInfo.Kind.LOCAL -> stringResource(R.string.source_kind_local)
    }
    SourceBadge(label, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun SourceBadge(text: String, container: Color, content: Color, icon: ImageVector? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(container)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(12.dp), tint = content)
        Text(text, style = MaterialTheme.typography.labelSmall, color = content, maxLines = 1)
    }
}

@Composable
private fun ListHeader(text: String, modifier: Modifier = Modifier) {
    SheetSectionHeader(text, modifier.padding(top = Dimens.s))
}

@Composable
internal fun LibraryTab(
    favorites: List<CatalogEntry>,
    total: Int,
    display: LibraryDisplay,
    tabs: List<BookCollection>,
    tabMembers: Map<Long, Set<Long>>,
    viewModel: CatalogHomeViewModel,
    onOpenTitle: (Long) -> Unit,
    onBrowse: () -> Unit,
    query: String = "",
    showTabs: Boolean = true,
    gridState: LazyGridState = rememberLazyGridState(),
    topInset: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f),
) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val wheel = rememberRadialWheelController()
    var tab by rememberSaveable { mutableStateOf<Long?>(null) }
    var tabsFor by remember { mutableStateOf<CatalogEntry?>(null) }
    var createTab by remember { mutableStateOf(false) }
    var editTab by remember { mutableStateOf<BookCollection?>(null) }
    var showFilters by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    // A deleted tab falls back to "All".
    if (tab != null && tabs.none { it.id == tab }) tab = null

    if (total == 0) {
        EmptyState(
            title = stringResource(R.string.online_library_empty),
            message = stringResource(R.string.online_library_empty_hint),
            icon = Icons.Outlined.CollectionsBookmark,
            actionLabel = stringResource(R.string.catalog_tab_sources),
            onAction = onBrowse,
            modifier = Modifier.fillMaxSize().padding(top = topInset),
        )
        return
    }
    val openLabel = stringResource(R.string.library_open_short)
    val tabsLabel = stringResource(R.string.tabs_action)
    val tabsShort = stringResource(R.string.library_tabs_short)
    val downloadLabel = stringResource(R.string.library_download_unread)
    val downloadShort = stringResource(R.string.library_download_short)
    val removeLabel = stringResource(R.string.title_remove_from_library)
    val removeShort = stringResource(R.string.library_remove_short)

    fun openEntryWheel(e: CatalogEntry) {
        haptic.perform()
        val actions = buildList {
            add(RadialAction(Icons.Outlined.Info, openLabel, shortLabel = openLabel) { onOpenTitle(e.id) })
            add(RadialAction(Icons.Filled.Bookmarks, tabsLabel, shortLabel = tabsShort) { tabsFor = e })
            if (e.unread > 0) {
                add(
                    RadialAction(ActionIcons.Download, downloadLabel, shortLabel = downloadShort) {
                        viewModel.downloadUnread(listOf(e.id))
                    },
                )
            }
            add(
                RadialAction(ActionIcons.Delete, removeLabel, destructive = true, shortLabel = removeShort) {
                    haptic.confirm()
                    viewModel.removeFromLibrary(listOf(e.id))
                },
            )
        }
        wheel.open(actions, e.title)
    }

    val q = query.trim()
    val activeTab = tab.takeIf { showTabs }
    val shown = remember(favorites, activeTab, tabMembers, q) {
        favorites.filter { e ->
            (activeTab == null || tabMembers[e.id]?.contains(activeTab) == true) &&
                (q.isEmpty() || e.title.contains(q, ignoreCase = true) || e.author?.contains(q, ignoreCase = true) == true)
        }
    }
    val resetOnlineFilters: () -> Unit = {
        viewModel.updateLibraryDisplay { it.copy(unreadOnly = false, downloadedOnly = false, completedOnly = false) }
    }
    val controls: @Composable () -> Unit = {
        if (showTabs) {
            PillTabRow(
                tabs = listOf(PillTab("all", stringResource(R.string.category_all), total)) +
                    tabs.map { t -> PillTab(t.id.toString(), t.name, tabMembers.values.count { t.id in it }) },
                selected = activeTab?.toString() ?: "all",
                onSelect = { key -> tab = key.toLongOrNull() },
                onLongPress = { key -> key.toLongOrNull()?.let { id -> editTab = tabs.firstOrNull { it.id == id } } },
                addLabel = stringResource(CoreR.string.tabs_new),
                onAdd = { createTab = true },
                modifier = Modifier.padding(top = Dimens.s),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = if (shown.isEmpty()) Dimens.l else Dimens.xs, vertical = Dimens.s),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val active = listOf(display.unreadOnly, display.downloadedOnly, display.completedOnly).count { it }
            ToolbarPill(Icons.Filled.FilterList, stringResource(R.string.library_filter_short), onClick = { showFilters = true }, badge = active)
            Box {
                ToolbarPill(
                    if (display.descending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                    librarySortLabel(display.sort),
                    onClick = { showSortMenu = true },
                )
                YomuDropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    LibrarySortMode.entries.forEach { mode ->
                        val selected = display.sort == mode
                        YomuMenuItem(
                            text = librarySortLabel(mode),
                            icon = if (selected) (if (display.descending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward) else null,
                            selected = selected,
                            onClick = {
                                showSortMenu = false
                                viewModel.setLibrarySort(mode)
                            },
                        )
                    }
                }
            }
        }
        if (display.isFiltered) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = if (shown.isEmpty()) Dimens.l else Dimens.xs)
                    .padding(bottom = Dimens.s),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (display.unreadOnly) {
                    RemovableChip(
                        label = stringResource(R.string.library_filter_unread_short),
                        onRemove = { viewModel.updateLibraryDisplay { it.copy(unreadOnly = false) } },
                    )
                }
                if (display.downloadedOnly) {
                    RemovableChip(
                        label = stringResource(R.string.library_filter_downloaded_short),
                        onRemove = { viewModel.updateLibraryDisplay { it.copy(downloadedOnly = false) } },
                    )
                }
                if (display.completedOnly) {
                    RemovableChip(
                        label = stringResource(R.string.library_filter_completed),
                        onRemove = { viewModel.updateLibraryDisplay { it.copy(completedOnly = false) } },
                    )
                }
                YomuTextButton(onClick = resetOnlineFilters) {
                    Text(stringResource(R.string.filters_reset_all))
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().radialHost(wheel)) {
        if (shown.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(top = topInset)) {
                controls()
                if (display.isFiltered) {
                    EmptyState(
                        title = stringResource(R.string.library_filtered_empty),
                        actionLabel = stringResource(R.string.chapter_filters_reset),
                        onAction = resetOnlineFilters,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (q.isNotEmpty()) {
                    EmptyState(title = stringResource(R.string.online_library_nothing_found), icon = ActionIcons.Search, modifier = Modifier.fillMaxSize())
                } else {
                    EmptyState(
                        title = stringResource(R.string.tab_empty_online),
                        message = stringResource(R.string.tab_empty_online_hint),
                        icon = Icons.Outlined.CollectionsBookmark,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(Dimens.gridMin),
                contentPadding = PaddingValues(start = Dimens.m, end = Dimens.m, top = topInset, bottom = navBarBottomPadding(96.dp)),
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "library-tools", span = { GridItemSpan(maxLineSpan) }) { Column { controls() } }
                items(shown, key = { it.id }) { e ->
                    BookGridItem(
                        title = e.title,
                        subtitle = e.author ?: contentLabel(context, e.type),
                        cover = e.coverUrl,
                        coverModifier = Modifier.sharedCover("title-${e.id}"),
                        progress = 0f,
                        badge = if (e.unread > 0) e.unread.toString() else null,
                        modifier = motionItem(),
                        onClick = { onOpenTitle(e.id) },
                        onLongClick = { openEntryWheel(e) },
                    )
                }
            }
        }
    }

    if (showFilters) {
        OnlineLibraryFilterSheet(display, viewModel, onDismiss = { showFilters = false })
    }
    wheel.state?.let { w ->
        RadialMenu(state = w, dragSelect = wheel.dragSelect, onDismiss = wheel::dismiss)
    }
    tabsFor?.let { e ->
        val member = tabMembers[e.id].orEmpty()
        TabsPickerSheet(
            title = stringResource(R.string.tabs_pick_title),
            subtitle = e.title,
            tabs = tabs.map { TabOption(it.id, it.name, if (it.id in member) ToggleableState.On else ToggleableState.Off) },
            onToggle = { id -> viewModel.setTab(listOf(e.id), id, id !in member) },
            onCreate = { name -> viewModel.createTab(name, listOf(e.id)) },
            onDismiss = { tabsFor = null },
        )
    }
    if (createTab) {
        TextInputDialog(
            title = stringResource(CoreR.string.tabs_new),
            label = stringResource(CoreR.string.tabs_name),
            onConfirm = { viewModel.createTab(it) },
            onDismiss = { createTab = false },
        )
    }
    editTab?.let { t ->
        val index = tabs.indexOfFirst { it.id == t.id }
        TabActionsSheet(
            name = t.name,
            canMoveLeft = index > 0,
            canMoveRight = index in 0 until tabs.lastIndex,
            onRename = { viewModel.renameTab(t.id, it) },
            onMove = { viewModel.moveTab(t.id, it) },
            onDelete = { viewModel.deleteTab(t.id); if (tab == t.id) tab = null },
            onDismiss = { editTab = null },
        )
    }
}

@Composable
internal fun sourceSortLabel(mode: SourceSortMode): String = stringResource(
    when (mode) {
        SourceSortMode.RECENT -> R.string.source_sort_recent
        SourceSortMode.NAME -> R.string.source_sort_name
        SourceSortMode.LANGUAGE -> R.string.source_sort_language
    },
)

@Composable
private fun librarySortLabel(mode: LibrarySortMode): String = stringResource(
    when (mode) {
        LibrarySortMode.LAST_UPDATE -> R.string.library_sort_last_update
        LibrarySortMode.TITLE -> R.string.library_sort_title
        LibrarySortMode.UNREAD -> R.string.library_sort_unread
        LibrarySortMode.LAST_READ -> R.string.library_sort_last_read
        LibrarySortMode.DATE_ADDED -> R.string.library_sort_date_added
        LibrarySortMode.CHAPTERS -> R.string.library_sort_chapters
    },
)

/** Yomu Glass filter sheet for the online library. */
@Composable
private fun OnlineLibraryFilterSheet(display: LibraryDisplay, viewModel: CatalogHomeViewModel, onDismiss: () -> Unit) {
    val rows: List<Triple<Int, Boolean, (Boolean) -> Unit>> = listOf(
        Triple(R.string.library_filter_unread, display.unreadOnly) { v -> viewModel.updateLibraryDisplay { it.copy(unreadOnly = v) } },
        Triple(R.string.library_filter_downloaded, display.downloadedOnly) { v -> viewModel.updateLibraryDisplay { it.copy(downloadedOnly = v) } },
        Triple(R.string.library_filter_completed, display.completedOnly) { v -> viewModel.updateLibraryDisplay { it.copy(completedOnly = v) } },
    )
    YomuSheet(onDismiss = onDismiss) {
        FilterSheetBody(stringResource(CoreR.string.done), onDismiss) {
            SheetTitle(stringResource(R.string.library_filter_short), trailing = {
                YomuTextButton(onClick = { viewModel.updateLibraryDisplay { it.copy(unreadOnly = false, downloadedOnly = false, completedOnly = false) } }, enabled = display.isFiltered) {
                    Text(stringResource(R.string.filters_reset))
                }
            })
            SettingsGroup {
                rows.forEachIndexed { idx, (label, checked, onChange) ->
                    if (idx > 0) SheetRowDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Dimens.touch)
                            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
                            .padding(horizontal = Dimens.l),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YomuCheckbox(checked = checked, onCheckedChange = null)
                        Text(stringResource(label), Modifier.padding(start = Dimens.m))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FeedTab(
    entries: List<HistoryEntry>,
    emptyTitle: String,
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    /** [hasEntries] lets the header hide its filters over an empty list. */
    header: @Composable (hasEntries: Boolean) -> Unit,
    onClick: (HistoryEntry) -> Unit,
    onOpenTitle: (HistoryEntry) -> Unit,
    onRemove: ((HistoryEntry) -> Unit)?,
    onMarkRead: (Collection<Long>, Boolean) -> Unit,
    onDownload: (Collection<Long>) -> Unit,
    onRemoveSelected: ((Collection<Long>) -> Unit)?,
    topInset: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f),
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    // Chapter ids are the record identity: the same chapter read again is a second history row, one selection.
    var selection by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var grouping by rememberSaveable { mutableStateOf(app.yomu.domain.catalog.HistoryGrouping.DATE) }
    LaunchedEffect(entries) {
        val present = entries.map { it.chapter.id }.toSet()
        selection = selection.intersect(present)
    }
    val selecting = selection.isNotEmpty()
    val sections = remember(entries, grouping) {
        val byId = entries.associateBy { it.chapter.id }
        app.yomu.domain.catalog.HistoryView.group(entries.map { it.toViewItem() }, grouping)
            .map { section -> section.label to section.items.mapNotNull { byId[it.chapterId] } }
    }
    fun toggle(id: Long) {
        selection = if (id in selection) selection - id else selection + id
    }
    if (entries.isEmpty()) {
        Box(
            modifier.padding(top = topInset, bottom = navBarBottomPadding(Dimens.xl)),
        ) {
            Column(Modifier.fillMaxWidth().align(Alignment.TopStart)) {
                header(false)
            }
            EmptyState(
                title = emptyTitle,
                icon = emptyIcon,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        return
    }
    BackHandler(enabled = selecting) { selection = emptySet() }
    val backdrop = rememberHazeState()
    val bottom = if (LocalInsideSheet.current) Dimens.xs else navBarBottomPadding(Dimens.xs)
    Box(modifier) {
        LazyColumn(
            Modifier.fillMaxSize().hazeSource(backdrop),
            contentPadding = PaddingValues(top = topInset, bottom = bottom + if (selecting) 72.dp else Dimens.xl),
        ) {
            item(key = "header") { header(true) }
            // The grouping and the filters mean nothing over an empty list: they only pushed the empty state down.
            if (entries.isNotEmpty()) {
                item(key = "grouping") {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.l, vertical = Dimens.xs),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.hist_group_by), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        app.yomu.domain.catalog.HistoryGrouping.entries.forEach { mode ->
                            YomuFilterChip(
                                selected = grouping == mode,
                                onClick = { grouping = mode },
                                label = { Text(stringResource(if (mode == app.yomu.domain.catalog.HistoryGrouping.DATE) R.string.hist_group_date else R.string.hist_group_title)) },
                            )
                        }
                    }
                }
            }
            sections.forEach { (label, sectionEntries) ->
                item(key = "section-$label") {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                    )
                }
                items(sectionEntries, key = { "${it.chapter.id}-${it.readAt}" }) { h ->
                    BookListItem(
                        title = h.entryTitle,
                        subtitle = h.chapter.name,
                        cover = h.coverUrl,
                        progress = 0f,
                        modifier = motionItem(),
                        selected = h.chapter.id in selection,
                        selectionMode = selecting,
                        meta = listOfNotNull(
                            relativeTime(h.readAt).ifBlank { null },
                            if (h.chapter.downloaded) stringResource(R.string.chapter_downloaded) else null,
                            if (h.chapter.read) stringResource(R.string.chapter_read) else null,
                        ).joinToString(" · "),
                        onClick = { if (selecting) toggle(h.chapter.id) else onClick(h) },
                        onLongClick = { toggle(h.chapter.id) },
                        trailing = if (selecting) null else {
                            {
                                Row {
                                    GlassIconButton(onClick = { onOpenTitle(h) }) { Icon(Icons.Outlined.CollectionsBookmark, stringResource(R.string.title_open)) }
                                    if (onRemove != null) GlassIconButton(onClick = { onRemove(h) }) { Icon(ActionIcons.Delete, stringResource(CoreR.string.delete)) }
                                }
                            }
                        },
                    )
                }
            }
        }
        if (selecting) {
            CatalogSelectionBar(GlassBackdrop.Capture(backdrop), Modifier.align(Alignment.BottomCenter).padding(bottom = bottom)) {
                IconButton(onClick = { selection = emptySet() }) { Icon(ActionIcons.Close, stringResource(CoreR.string.close)) }
                Text(
                    stringResource(R.string.feed_selected, selection.size),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
                IconButton(onClick = { onMarkRead(selection, true); selection = emptySet() }) {
                    Icon(ActionIcons.Check, stringResource(R.string.feed_mark_read))
                }
                IconButton(onClick = { onDownload(selection); selection = emptySet() }) {
                    Icon(ActionIcons.Download, stringResource(R.string.feed_download))
                }
                if (onRemoveSelected != null) {
                    IconButton(onClick = { onRemoveSelected(selection); selection = emptySet() }) {
                        Icon(ActionIcons.Delete, stringResource(R.string.feed_remove_history))
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogSelectionBar(backdrop: GlassBackdrop, modifier: Modifier, actions: @Composable () -> Unit) {
    GlassDockCapsule(backdrop, modifier.padding(horizontal = Dimens.s)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(Dimens.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) { actions() }
    }

}

/** One feed row in the filters' terms: read state, download and bookmark are independent questions. */
internal fun app.yomu.data.catalog.HistoryEntry.toViewItem() = app.yomu.domain.catalog.HistoryViewItem(
    chapterId = chapter.id,
    titleId = chapter.entryId,
    title = entryTitle,
    chapter = chapter.name,
    at = readAt,
    read = chapter.read,
    downloaded = chapter.downloaded,
    bookmarked = chapter.bookmarked,
)

/** Read/unread, downloaded and bookmarked filters of the updates and history feeds. */
@Composable
internal fun HistoryFilterRow(filter: app.yomu.domain.catalog.HistoryFilter, onChange: (app.yomu.domain.catalog.HistoryFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.l, vertical = Dimens.xs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            app.yomu.domain.catalog.HistoryReadFilter.ALL to R.string.hist_filter_all,
            app.yomu.domain.catalog.HistoryReadFilter.READ to R.string.hist_filter_read,
            app.yomu.domain.catalog.HistoryReadFilter.UNREAD to R.string.hist_filter_unread,
        ).forEach { (value, label) ->
            YomuFilterChip(
                selected = filter.read == value,
                onClick = { onChange(filter.copy(read = value)) },
                label = { Text(stringResource(label)) },
            )
        }
        YomuFilterChip(
            selected = filter.downloadedOnly,
            onClick = { onChange(filter.copy(downloadedOnly = !filter.downloadedOnly)) },
            label = { Text(stringResource(R.string.hist_filter_downloaded)) },
        )
        YomuFilterChip(
            selected = filter.bookmarkedOnly,
            onClick = { onChange(filter.copy(bookmarkedOnly = !filter.bookmarkedOnly)) },
            label = { Text(stringResource(R.string.hist_filter_bookmarked)) },
        )
    }
}

@Composable
private fun UpdatesFeedPane(
    viewModel: CatalogHomeViewModel,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    topInset: androidx.compose.ui.unit.Dp,
) {
    val loaded by viewModel.updatesLoaded.collectAsStateWithLifecycle()
    UpdatesFeedContent(
        updates = loaded,
        onCheckUpdates = viewModel::checkUpdates,
        onMarkRead = viewModel::setChaptersRead,
        onDownload = viewModel::downloadChapters,
        onReadChapter = onReadChapter,
        onOpenTitle = onOpenTitle,
        topInset = topInset,
    )
}

@Composable
private fun UpdatesFeedContent(
    updates: List<HistoryEntry>?,
    onCheckUpdates: () -> Unit,
    onMarkRead: (Collection<Long>, Boolean) -> Unit,
    onDownload: (Collection<Long>) -> Unit,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    topInset: androidx.compose.ui.unit.Dp,
) {
    if (updates == null) {
        SkeletonList(Modifier.fillMaxSize().padding(top = topInset))
        return
    }
    var filter by remember { mutableStateOf(app.yomu.domain.catalog.HistoryFilter()) }
    val shown = remember(updates, filter) { updates.filter { filter.matches(it.toViewItem()) } }
    FeedTab(
        entries = shown,
        emptyTitle = stringResource(R.string.updates_empty),
        emptyIcon = Icons.Outlined.NewReleases,
        topInset = topInset,
        header = {
            var checkTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
            YomuSecondaryButton(onClick = { checkTrigger += 1; onCheckUpdates() }, modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s)) {
                RefreshSpinIcon(spinning = false, trigger = checkTrigger, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.catalog_check_updates), Modifier.padding(start = Dimens.s))
            }
            if (updates.isNotEmpty()) HistoryFilterRow(filter) { filter = it }
        },
        onClick = { onReadChapter(it.chapter.id) },
        onOpenTitle = { onOpenTitle(it.chapter.entryId) },
        onRemove = null,
        onMarkRead = onMarkRead,
        onDownload = onDownload,
        onRemoveSelected = null,
    )
}

@Composable
fun ActivityUpdatesPane(
    viewModel: UpdatesViewModel,
    snackbar: SnackbarHostState,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    topInset: androidx.compose.ui.unit.Dp,
) {
    val loaded by viewModel.updatesLoaded.collectAsStateWithLifecycle()
    CatalogEventsEffect(viewModel.events, snackbar, onOpenTitle)
    UpdatesFeedContent(
        updates = loaded,
        onCheckUpdates = viewModel::checkUpdates,
        onMarkRead = viewModel::setChaptersRead,
        onDownload = viewModel::downloadChapters,
        onReadChapter = onReadChapter,
        onOpenTitle = onOpenTitle,
        topInset = topInset,
    )
}
