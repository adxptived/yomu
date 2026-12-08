package app.yomu.feature.catalog

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.UiState
import app.yomu.core.ui.components.BookGridItem
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.OnTabReselect
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.catalog.GlobalSearchResult
import app.yomu.data.catalog.HistoryEntry
import app.yomu.domain.catalog.CatalogSearchScope
import app.yomu.domain.catalog.SourceViewLayout
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.tracking.TrackService
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import app.yomu.core.ui.R as CoreR

/**
 * Unified Smart Feed + Source Scope catalog hub:
 * - Always opens in Global Discover (`All`)
 * - Sticky context-aware Omnisearch + Pinned Sources Rail
 * - Seamless transition into Source Scope with dynamic Inline Filter Bar and LRU context cache
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogSmartFeedScreen(
    viewModel: CatalogSmartFeedViewModel,
    onOpenNavigation: (sourceId: Long, url: String, title: String) -> Unit,
    onOpenTitle: (Long) -> Unit,
    onReadChapter: (Long) -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenWebView: (String) -> Unit = {},
    onOpenSourceSettings: (Long) -> Unit = {},
    onAddSource: () -> Unit = {},
    onOpenUpdatesPlan: () -> Unit = {},
    updateBanner: (@Composable () -> Unit)? = null,
    openUpdatesTab: Boolean = false,
    onUpdatesTabOpened: () -> Unit = {},
    onOpenDiscoverTitle: (Long) -> Unit = {},
    onOpenTrackerTitle: (TrackService, Long) -> Unit = { _, id -> onOpenDiscoverTitle(id) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val feedSlot by viewModel.sourceFeed.collectAsStateWithLifecycle()
    val inLibrary by viewModel.inLibraryForActiveSource.collectAsStateWithLifecycle()
    val favsBySource by viewModel.favoriteUrlsBySource.collectAsStateWithLifecycle()
    val draftFilters by viewModel.draftFilters.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val updates by viewModel.updates.collectAsStateWithLifecycle()

    val globalResults by viewModel.globalSearchResults.collectAsStateWithLifecycle()
    val discoverResults by viewModel.discoverSearchResults.collectAsStateWithLifecycle()
    val localHistoryResults by viewModel.localHistorySearchResults.collectAsStateWithLifecycle()
    val localLibraryResults by viewModel.localLibrarySearchResults.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    val snackbarScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var showMenu by remember { mutableStateOf(false) }
    var sourceScrollResetTick by remember { mutableIntStateOf(0) }
    val discoverListState = rememberLazyListState()

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::configureLocal)
    }

    CatalogEventsEffect(viewModel.events, snackbar, onOpenTitle, onOpenWebView = onOpenWebView)

    LaunchedEffect(viewModel) {
        viewModel.sideEffects.collect { effect ->
            when (effect) {
                SmartFeedSideEffect.PickLocalFolder -> pickFolder.launch(null)
            }
        }
    }

    LaunchedEffect(openUpdatesTab) {
        if (openUpdatesTab) {
            viewModel.openSheet(CatalogSheet.Updates)
            onUpdatesTabOpened()
        }
    }

    val hasActiveSearch = state.searchActive || state.searchQuery.isNotBlank()
    BackHandler(enabled = state.activeSheet !is CatalogSheet.None || hasActiveSearch || state.mode is CatalogMode.SourceScope) {
        when {
            state.activeSheet !is CatalogSheet.None -> viewModel.closeSheet()
            hasActiveSearch -> {
                focusManager.clearFocus()
                keyboard?.hide()
                viewModel.clearSearch()
            }
            state.mode is CatalogMode.SourceScope -> viewModel.returnToDiscover()
        }
    }

    OnTabReselect { reduced ->
        if (state.mode is CatalogMode.SourceScope) {
            if (state.initialScrollIndex == 0 && sourceScrollResetTick > 0) {
                viewModel.returnToDiscover()
            } else {
                sourceScrollResetTick++
            }
        } else {
            if (reduced) discoverListState.scrollToItem(0) else discoverListState.animateScrollToItem(0)
        }
    }

    val topBarBackdrop = rememberHazeState()
    Scaffold(
        contentWindowInsets = topLevelContentInsets(),
        topBar = {
            GlassTopBarBackground(topBarBackdrop) {
                Column(
                    modifier = if (state.isIncognito) {
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = Dimens.xxs)
                    } else {
                        Modifier.fillMaxWidth()
                    },
                ) {
                    TopAppBar(
                        colors = glassTopBarColors(),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                            ) {
                                Text(
                                    text = stringResource(R.string.catalog_title),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (state.isIncognito) {
                                    Surface(
                                        onClick = { viewModel.setIncognito(false) },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = Dimens.s, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Filled.VisibilityOff, null, Modifier.size(14.dp))
                                            Text(
                                                stringResource(R.string.catalog_incognito_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = { viewModel.openSheet(CatalogSheet.SourcesManager) }) {
                                BadgedBox(
                                    badge = {
                                        if (state.extensionUpdates > 0) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                            ) {
                                                Text(state.extensionUpdates.coerceAtMost(99).toString())
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        Icons.Filled.Apps,
                                        contentDescription = stringResource(R.string.catalog_sources_manage_title),
                                    )
                                }
                            }
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(Icons.Filled.MoreVert, stringResource(CoreR.string.more))
                                }
                                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(CoreR.string.incognito_mode)) },
                                        leadingIcon = {
                                            Icon(
                                                if (state.isIncognito) Icons.Filled.VisibilityOff else Icons.Outlined.Visibility,
                                                null,
                                            )
                                        },
                                        trailingIcon = {
                                            Switch(checked = state.isIncognito, onCheckedChange = null)
                                        },
                                        onClick = { showMenu = false; viewModel.setIncognito(!state.isIncognito) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.catalog_tab_library)) },
                                        leadingIcon = { Icon(Icons.Outlined.CollectionsBookmark, null) },
                                        onClick = { showMenu = false; onOpenLibrary() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.catalog_downloads)) },
                                        leadingIcon = { Icon(Icons.Filled.Download, null) },
                                        onClick = { showMenu = false; onOpenDownloads() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.catalog_local_folder)) },
                                        leadingIcon = { Icon(Icons.Filled.FolderOpen, null) },
                                        onClick = { showMenu = false; pickFolder.launch(null) },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.catalog_check_updates)) },
                                        leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                                        onClick = { showMenu = false; viewModel.checkUpdates() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.upcoming_title)) },
                                        leadingIcon = { Icon(Icons.Outlined.NewReleases, null) },
                                        onClick = { showMenu = false; onOpenUpdatesPlan() },
                                    )
                                }
                            }
                        },
                    )

                    val placeholder = when (val m = state.mode) {
                        CatalogMode.Discover -> stringResource(R.string.catalog_search_hint)
                        is CatalogMode.SourceScope -> {
                            val name = state.activeSource?.name ?: state.activeGroup?.title ?: ""
                            if (name.isNotBlank()) stringResource(R.string.search_in_source, name)
                            else stringResource(R.string.catalog_search_hint)
                        }
                    }

                    SearchField(
                        query = state.searchQuery,
                        onQueryChange = viewModel::setSearchQuery,
                        placeholder = placeholder,
                        onSearch = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            viewModel.submitSearch()
                        },
                        modifier = Modifier
                            .padding(horizontal = Dimens.l, vertical = Dimens.xs)
                            .onFocusChanged { if (it.isFocused) viewModel.setSearchActive(true) },
                        trailing = if (state.searchActive) {
                            {
                                IconButton(
                                    onClick = {
                                        focusManager.clearFocus()
                                        keyboard?.hide()
                                        viewModel.clearSearch()
                                    },
                                ) {
                                    Icon(Icons.Filled.Close, stringResource(CoreR.string.close))
                                }
                            }
                        } else {
                            null
                        },
                    )

                    AnimatedVisibility(visible = state.mode is CatalogMode.Discover && hasActiveSearch) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = Dimens.l, vertical = Dimens.xs),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            items(CatalogSearchScope.entries, key = { it.name }) { scope ->
                                FilterChip(
                                    selected = state.searchScope == scope,
                                    onClick = { viewModel.setSearchScope(scope) },
                                    label = { Text(stringResource(scope.labelRes())) },
                                    shape = CircleShape,
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = state.mode is CatalogMode.SourceScope &&
                            state.searchActive &&
                            state.searchQuery.isBlank() &&
                            state.recentQueries.isNotEmpty(),
                    ) {
                        SearchHistoryRow(
                            history = state.recentQueries,
                            onPick = {
                                focusManager.clearFocus()
                                keyboard?.hide()
                                viewModel.searchFromHistory(it)
                            },
                            onClear = viewModel::clearSearchHistory,
                            modifier = Modifier.padding(vertical = Dimens.xs),
                        )
                    }

                    PinnedSourcesRail(
                        mode = state.mode,
                        railSources = state.railSources,
                        extensionUpdates = state.extensionUpdates,
                        onSelectAll = viewModel::returnToDiscover,
                        onSelectSource = viewModel::selectSource,
                        onOpenSourcesManager = { viewModel.openSheet(CatalogSheet.SourcesManager) },
                        onAddSource = onAddSource,
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(topBarBackdrop), drawBehindTopBar = true) {
            val topInset = padding.calculateTopPadding()
            when (state.mode) {
                is CatalogMode.Discover -> {
                    if (hasActiveSearch) {
                        DiscoverOmnisearchBody(
                            query = state.searchQuery,
                            scope = state.searchScope,
                            topInset = topInset,
                            globalResults = globalResults,
                            discoverResults = discoverResults,
                            sourceGroups = state.allGroups,
                            historyResults = localHistoryResults,
                            libraryResults = localLibraryResults,
                            onOpenSourceById = { id ->
                                val q = state.searchQuery.trim().takeIf { it.isNotEmpty() }
                                viewModel.selectSourceById(id, initialQuery = q)
                            },
                            onOpenGroup = { group -> viewModel.selectSource(group) },
                            onOpenGlobalItem = viewModel::openGlobalResult,
                            onRetryGlobalSource = viewModel::retryGlobalSearchSource,
                            onOpenDiscoverMeta = { meta ->
                                val service = when (meta.providerKind) {
                                    MetadataProvider.ANILIST -> TrackService.ANILIST
                                    MetadataProvider.MYANIMELIST -> TrackService.MYANIMELIST
                                    else -> null
                                }
                                if (service != null) {
                                    onOpenTrackerTitle(service, meta.id)
                                } else {
                                    viewModel.setSearchScope(CatalogSearchScope.GLOBAL)
                                    viewModel.setSearchQuery(meta.title)
                                }
                            },
                            onFindInGlobalSources = { title ->
                                viewModel.setSearchScope(CatalogSearchScope.GLOBAL)
                                viewModel.setSearchQuery(title)
                            },
                            onRetryDiscover = viewModel::retryDiscoverSearch,
                            onReadChapter = onReadChapter,
                            onOpenTitle = onOpenTitle,
                        )
                    } else {
                        DiscoverTab(
                            topInset = topInset,
                            onUpdates = { viewModel.openSheet(CatalogSheet.Updates) },
                            onOpenTitle = onOpenDiscoverTitle,
                            onOpenCatalogTitle = onOpenTitle,
                            onFindInSources = { q ->
                                viewModel.setSearchScope(CatalogSearchScope.GLOBAL)
                                viewModel.setSearchQuery(q)
                                viewModel.setSearchActive(true)
                            },
                            onOpenExtensions = onOpenExtensions,
                            onShowMessage = { msg -> snackbarScope.launch { snackbar.showSnackbar(msg) } },
                            showUpdatesButton = false,
                            listState = discoverListState,
                            onRefreshExtra = {
                                if (!state.isOnlineLibraryEmpty && state.isOnline) {
                                    viewModel.checkUpdates(showMessage = false)
                                }
                            },
                            headerItems = {
                                if (updateBanner != null) {
                                    item(key = "update-banner") { updateBanner() }
                                }
                                item(key = "activity-strip") {
                                    ContinueAndUpdatesStrip(
                                        continueItem = state.continueItem,
                                        unreadUpdatesCount = state.unreadUpdatesCount,
                                        isCheckingUpdates = state.isCheckingUpdates,
                                        isIncognito = state.isIncognito,
                                        onContinue = { entry -> onReadChapter(entry.chapter.id) },
                                        onOpenHistory = { viewModel.openSheet(CatalogSheet.RecentHistory) },
                                        onOpenUpdates = { viewModel.openSheet(CatalogSheet.Updates) },
                                    )
                                }
                                if (state.isOnlineLibraryEmpty) {
                                    item(key = "online-library-onboarding") {
                                        EmptyOnlineLibraryBanner(
                                            onOpenSources = { viewModel.openSheet(CatalogSheet.SourcesManager) },
                                            onOpenLibrary = onOpenLibrary,
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
                is CatalogMode.SourceScope -> {
                    SourceScopeContent(
                        state = state,
                        feedSlot = feedSlot,
                        inLibrary = inLibrary,
                        topInset = topInset,
                        resetScrollTrigger = sourceScrollResetTick,
                        onOpenFilters = viewModel::openFilterSheet,
                        onCycleQuickTag = viewModel::cycleQuickTag,
                        onRemoveActiveFilter = viewModel::removeActiveFilter,
                        onResetAllFilters = viewModel::resetAllAppliedFilters,
                        onSelectSortMode = viewModel::setBrowseMode,
                        onSelectFilterSort = viewModel::selectFilterSort,
                        onSwitchLanguage = viewModel::switchGroupLanguage,
                        onCycleViewLayout = {
                            val next = when (state.viewLayout) {
                                SourceViewLayout.GRID_3 -> SourceViewLayout.GRID_2
                                SourceViewLayout.GRID_2 -> SourceViewLayout.LIST
                                SourceViewLayout.LIST -> SourceViewLayout.GRID_3
                            }
                            viewModel.setViewLayout(next)
                        },
                        onClearSearch = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            viewModel.clearSearch()
                        },
                        onScrollSettled = viewModel::onSourceScroll,
                        onOpenItem = { item -> viewModel.openItem(item) },
                        onQuickPreview = { item -> viewModel.openQuickPreview(item) },
                        onOpenNavigation = onOpenNavigation,
                        onOpenWebView = onOpenWebView,
                    )
                }
            }
        }
    }

    when (val sheet = state.activeSheet) {
        CatalogSheet.None -> Unit
        CatalogSheet.SourcesManager -> SourcesManagerSheet(
            state = state,
            viewModel = viewModel,
            onSelectGroup = viewModel::selectSource,
            onAddSource = onAddSource,
            onPickFolder = { pickFolder.launch(null) },
            onOpenExtensions = onOpenExtensions,
            onOpenWebView = onOpenWebView,
            onOpenSourceSettings = onOpenSourceSettings,
            onDismiss = viewModel::closeSheet,
        )
        CatalogSheet.SourceFilters -> SourceScopeFilterSheet(
            schema = state.sourceSchema,
            draftFilters = draftFilters,
            draftVersion = state.draftVersion,
            draftEpoch = state.draftEpoch,
            filtersLoading = state.filtersLoading,
            templates = state.filterTemplates,
            onDraftChanged = viewModel::onDraftFilterChanged,
            onResetDraft = viewModel::resetDraftFilters,
            onReloadDraft = viewModel::reloadDraftFilters,
            onApply = viewModel::applyDraftFilters,
            onSaveTemplate = viewModel::saveFilterTemplate,
            onApplyTemplate = viewModel::applyFilterTemplate,
            onDeleteTemplate = viewModel::deleteFilterTemplate,
            onDismiss = viewModel::closeSheet,
        )
        CatalogSheet.RecentHistory -> RecentHistorySheet(
            history = history,
            onReadChapter = onReadChapter,
            onOpenTitle = onOpenTitle,
            onRemove = viewModel::removeHistory,
            onRemoveSelected = viewModel::removeHistory,
            onMarkRead = viewModel::setChaptersRead,
            onDownload = viewModel::downloadChapters,
            onClearAll = viewModel::clearHistory,
            onDismiss = viewModel::closeSheet,
        )
        CatalogSheet.Updates -> UpdatesSheet(
            updates = updates,
            isChecking = state.isCheckingUpdates,
            onCheckUpdates = { viewModel.checkUpdates() },
            onReadChapter = onReadChapter,
            onOpenTitle = onOpenTitle,
            onMarkRead = viewModel::setChaptersRead,
            onDownload = viewModel::downloadChapters,
            onDismiss = viewModel::closeSheet,
        )
        is CatalogSheet.QuickPreview -> {
            val isInLib = sheet.item.url in favsBySource[sheet.sourceId].orEmpty() ||
                sheet.cached?.favorite == true
            QuickPreviewSheet(
                preview = sheet,
                inLibrary = isInLib,
                onToggleLibrary = { viewModel.toggleLibrary(sheet.item, sheet.sourceId) },
                onOpen = { viewModel.openItem(sheet.item, sheet.sourceId) },
                onDismiss = viewModel::closeSheet,
            )
        }
    }
}

@Composable
private fun ContinueAndUpdatesStrip(
    continueItem: HistoryEntry?,
    unreadUpdatesCount: Int,
    isCheckingUpdates: Boolean,
    isIncognito: Boolean,
    onContinue: (HistoryEntry) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenUpdates: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.m, vertical = Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            if (!isIncognito && continueItem != null) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onContinue(continueItem) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    CoverImage(continueItem.coverUrl, continueItem.entryTitle, Modifier.width(36.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.catalog_continue_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = continueItem.entryTitle,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = continueItem.chapter.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.title_continue),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onOpenHistory) {
                    Icon(Icons.Outlined.History, contentDescription = stringResource(R.string.catalog_all_history))
                }
            } else {
                TextButton(onClick = onOpenHistory, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.History, null, Modifier.size(18.dp))
                    Text(
                        text = stringResource(R.string.catalog_all_history),
                        modifier = Modifier.padding(start = Dimens.xs),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Surface(
                onClick = onOpenUpdates,
                shape = CircleShape,
                color = if (unreadUpdatesCount > 0) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (unreadUpdatesCount > 0) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Dimens.m, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isCheckingUpdates) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        BadgedBox(
                            badge = {
                                if (unreadUpdatesCount > 0) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ) {
                                        Text(unreadUpdatesCount.coerceAtMost(99).toString())
                                    }
                                }
                            },
                        ) {
                            Icon(Icons.Outlined.NewReleases, null, Modifier.size(18.dp))
                        }
                    }
                    Text(
                        text = when {
                            isCheckingUpdates -> stringResource(R.string.catalog_updates_checking)
                            unreadUpdatesCount > 0 -> pluralStringResource(
                                R.plurals.catalog_updates_badge,
                                unreadUpdatesCount,
                                unreadUpdatesCount,
                            )
                            else -> stringResource(R.string.catalog_tab_updates)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyOnlineLibraryBanner(
    onOpenSources: () -> Unit,
    onOpenLibrary: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Dimens.m),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Text(
                text = stringResource(R.string.catalog_online_empty_banner_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(R.string.catalog_online_empty_banner_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                OutlinedButton(onClick = onOpenSources) {
                    Text(stringResource(R.string.catalog_tab_sources))
                }
                TextButton(onClick = onOpenLibrary) {
                    Text(stringResource(R.string.catalog_tab_library))
                }
            }
        }
    }
}

@Composable
private fun DiscoverOmnisearchBody(
    query: String,
    scope: CatalogSearchScope,
    topInset: androidx.compose.ui.unit.Dp,
    globalResults: List<GlobalSearchResult>,
    discoverResults: UiState<List<ExternalMetadata>>?,
    sourceGroups: List<GroupedSource>,
    historyResults: List<HistoryEntry>,
    libraryResults: List<CatalogEntry>,
    onOpenSourceById: (Long) -> Unit,
    onOpenGroup: (GroupedSource) -> Unit,
    onOpenGlobalItem: (Long, app.yomu.source.SItem) -> Unit,
    onRetryGlobalSource: (Long) -> Unit,
    onOpenDiscoverMeta: (ExternalMetadata) -> Unit,
    onFindInGlobalSources: (String) -> Unit,
    onRetryDiscover: () -> Unit,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
) {
    val clean = query.trim()
    when (scope) {
        CatalogSearchScope.GLOBAL -> {
            if (clean.isBlank()) {
                EmptyState(
                    title = stringResource(R.string.catalog_search_prompt),
                    icon = Icons.Outlined.TravelExplore,
                    modifier = Modifier.fillMaxSize().padding(top = topInset),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = topInset + Dimens.s, bottom = navBarBottomPadding(Dimens.xl)),
                ) {
                    if (globalResults.isEmpty()) {
                        item(key = "no-sources") {
                            EmptyState(title = stringResource(R.string.sources_empty), modifier = Modifier.fillMaxWidth())
                        }
                    }
                    items(globalResults, key = { it.sourceId }) { row ->
                        Column(Modifier.fillMaxWidth().padding(vertical = Dimens.s)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = Dimens.l),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(row.sourceName, style = MaterialTheme.typography.titleSmall)
                                    val statusText = when {
                                        row.loading -> stringResource(R.string.global_search_loading)
                                        row.error != null -> errorMessage(row.error!!)
                                        row.items.isEmpty() -> stringResource(R.string.browse_nothing)
                                        else -> stringResource(R.string.global_search_found, row.items.size)
                                    }
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (row.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (row.loading) CircularProgressIndicator(Modifier.size(20.dp).padding(end = Dimens.s), strokeWidth = 2.dp)
                                if (!row.loading && row.error != null) {
                                    IconButton(onClick = { onRetryGlobalSource(row.sourceId) }) {
                                        Icon(Icons.Filled.Refresh, stringResource(CoreR.string.retry))
                                    }
                                }
                                IconButton(onClick = { onOpenSourceById(row.sourceId) }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.global_search_open_source))
                                }
                            }
                            if (row.items.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = Dimens.l),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                                ) {
                                    items(row.items, key = { it.url }) { item ->
                                        Box(Modifier.width(112.dp)) {
                                            BookGridItem(
                                                title = item.title,
                                                subtitle = item.author,
                                                cover = item.thumbnailUrl,
                                                progress = 0f,
                                                onClick = { onOpenGlobalItem(row.sourceId, item) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        CatalogSearchScope.DISCOVER -> {
            when (val dState = discoverResults) {
                null -> EmptyState(
                    title = stringResource(R.string.global_search_discover_hint),
                    icon = Icons.Outlined.TravelExplore,
                    modifier = Modifier.fillMaxSize().padding(top = topInset),
                )
                is UiState.Loading -> Box(
                    modifier = Modifier.fillMaxSize().padding(top = topInset),
                    contentAlignment = Alignment.Center,
                ) { ExpressiveLoadingIndicator() }
                is UiState.Error -> ErrorState(
                    error = dState.error,
                    modifier = Modifier.fillMaxSize().padding(top = topInset),
                    onRetry = onRetryDiscover,
                )
                is UiState.Empty -> EmptyState(
                    title = stringResource(R.string.global_search_discover_empty),
                    icon = Icons.Outlined.TravelExplore,
                    modifier = Modifier.fillMaxSize().padding(top = topInset),
                )
                is UiState.Data -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Dimens.l,
                        end = Dimens.l,
                        top = topInset + Dimens.s,
                        bottom = navBarBottomPadding(Dimens.xl),
                    ),
                    verticalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    items(dState.value, key = { "${it.provider}:${it.id}" }) { item ->
                        Card(onClick = { onOpenDiscoverMeta(item) }, modifier = Modifier.fillMaxWidth()) {
                            ListItem(
                                leadingContent = {
                                    if (!LocalHideCovers.current && !item.coverUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = item.coverUrl,
                                            contentDescription = null,
                                            modifier = Modifier.size(width = 44.dp, height = 62.dp),
                                            contentScale = ContentScale.Crop,
                                        )
                                    }
                                },
                                headlineContent = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                supportingContent = {
                                    val sub = listOfNotNull(
                                        item.subtitle.takeIf { it.isNotBlank() },
                                        item.tags.take(3).joinToString(" · ").takeIf { it.isNotBlank() },
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) Text(sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                },
                                trailingContent = {
                                    IconButton(onClick = { onFindInGlobalSources(item.title) }) {
                                        Icon(Icons.Filled.Search, stringResource(R.string.global_search_find_in_sources))
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        CatalogSearchScope.SOURCES -> {
            val matching = remember(sourceGroups, clean) {
                if (clean.isEmpty()) sourceGroups
                else sourceGroups.filter { g ->
                    g.title.contains(clean, ignoreCase = true) ||
                        g.variants.any { languageName(it.lang).contains(clean, ignoreCase = true) }
                }
            }
            if (matching.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.sources_not_found, clean),
                    icon = Icons.Filled.Search,
                    modifier = Modifier.fillMaxSize().padding(top = topInset),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = topInset + Dimens.s, bottom = navBarBottomPadding(Dimens.xl)),
                ) {
                    items(matching, key = { it.groupKey }) { group ->
                        ListItem(
                            leadingContent = { SourceIcon(group.active) },
                            headlineContent = { Text(group.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                    SourceContentBadge(group.active)
                                    SourceKindBadge(group.active.kind)
                                }
                            },
                            modifier = Modifier.clickable { onOpenGroup(group) },
                        )
                    }
                }
            }
        }
        CatalogSearchScope.HISTORY_LIBRARY -> {
            if (historyResults.isEmpty() && libraryResults.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.catalog_search_history_empty),
                    icon = Icons.Outlined.History,
                    modifier = Modifier.fillMaxSize().padding(top = topInset),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = topInset + Dimens.s, bottom = navBarBottomPadding(Dimens.xl)),
                ) {
                    if (historyResults.isNotEmpty()) {
                        item(key = "hist-hdr") {
                            Text(
                                stringResource(R.string.catalog_search_history_section),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                            )
                        }
                        items(historyResults, key = { "h-${it.chapter.id}-${it.readAt}" }) { entry ->
                            ListItem(
                                leadingContent = { CoverImage(entry.coverUrl, entry.entryTitle, Modifier.width(36.dp)) },
                                headlineContent = { Text(entry.entryTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text(entry.chapter.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.clickable { onReadChapter(entry.chapter.id) },
                            )
                        }
                    }
                    if (libraryResults.isNotEmpty()) {
                        item(key = "lib-hdr") {
                            Text(
                                stringResource(R.string.catalog_search_library_section),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                            )
                        }
                        items(libraryResults, key = { "lib-${it.id}" }) { entry ->
                            ListItem(
                                leadingContent = { CoverImage(entry.coverUrl, entry.title, Modifier.width(36.dp)) },
                                headlineContent = { Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = entry.author?.let { a -> { Text(a, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                                modifier = Modifier.clickable { onOpenTitle(entry.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun CatalogSearchScope.labelRes(): Int = when (this) {
    CatalogSearchScope.GLOBAL -> R.string.catalog_search_scope_global
    CatalogSearchScope.DISCOVER -> R.string.catalog_search_scope_discover
    CatalogSearchScope.SOURCES -> R.string.catalog_search_scope_sources
    CatalogSearchScope.HISTORY_LIBRARY -> R.string.catalog_search_scope_history
}
