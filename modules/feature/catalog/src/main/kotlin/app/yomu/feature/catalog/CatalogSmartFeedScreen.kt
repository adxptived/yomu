package app.yomu.feature.catalog

import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.material3.LocalContentColor
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.graphics.graphicsLayer
import app.yomu.core.ui.components.ExpandChevronIcon
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.motionSpec
import kotlinx.coroutines.flow.first
import androidx.compose.material.icons.filled.Stop
import app.yomu.core.ui.components.AnimatedCounter
import app.yomu.core.ui.components.FilterAdjustIcon
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.YomuCircularProgress
import app.yomu.core.ui.components.YomuListItem
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.SearchTransition
import app.yomu.core.ui.components.ActionIcons
import org.koin.androidx.compose.koinViewModel
import app.yomu.core.ui.components.CountedIcon
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import app.yomu.core.ui.components.RefreshSpinIcon
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.datastore.CatalogSearchPreset
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.BookGridItem
import app.yomu.core.ui.components.CancelableSearchField
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.AnimatedCounter
import app.yomu.core.ui.components.FilterAdjustIcon
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.UpdateTopBarBadge
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.OnTabReselect
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.TabCrossfade
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCompactCard
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassBarControl
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.components.yomuCardBorder
import app.yomu.core.ui.components.yomuPopEnter
import app.yomu.core.ui.components.yomuPopExit
import app.yomu.core.ui.components.yomuPushEnter
import app.yomu.core.ui.components.yomuPushExit
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.catalog.GlobalSearchResult
import app.yomu.data.catalog.HistoryEntry
import app.yomu.data.catalog.SearchTagItem
import app.yomu.data.catalog.SearchTagSnapshot
import app.yomu.domain.catalog.CatalogSearchScope
import app.yomu.domain.catalog.SourceViewLayout
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.tracking.TrackService
import app.yomu.source.SItem
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.roundToInt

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
    onOpenDownloads: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenWebView: (String) -> Unit = {},
    onOpenSourceSettings: (Long) -> Unit = {},
    onAddSource: () -> Unit = {},
    onExitSource: (() -> Unit)? = null,
    onConnect: (String?, ConnectionMethod?) -> Unit = { _, _ -> onAddSource() },
    onOpenUpdatesPlan: () -> Unit = {},
    onOpenBook: (Long) -> Unit = {},
    onOpenRecommendationsSettings: () -> Unit = {},
    updateBanner: (@Composable () -> Unit)? = null,
    tabSelected: Boolean = true,
    openUpdatesTab: Boolean = false,
    onUpdatesTabOpened: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onOpenDiscoverTitle: (Long) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onOpenTrackerTitle: (TrackService, Long) -> Unit = { _, _ -> },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reduceMotion = LocalReduceMotion.current
    val feedSlot by viewModel.sourceFeed.collectAsStateWithLifecycle()
    val inLibrary by viewModel.inLibraryForActiveSource.collectAsStateWithLifecycle()
    val scopeId = (state.mode as? CatalogMode.SourceScope)?.sourceId
    var libraryRule by rememberSaveable(scopeId) { mutableStateOf(SearchRule.OFF) }
    var coverRule by rememberSaveable(scopeId) { mutableStateOf(SearchRule.OFF) }
    val resultRules = CatalogResultFilters(libraryRule, coverRule, SearchRule.OFF, false)
    val savedOnly = resultRules.libraryOnly && state.searchQuery.isBlank() &&
        (state.sourceSchema?.activeCount ?: 0) == 0
    val savedFeed = remember(scopeId, savedOnly, resultRules) {
        if (savedOnly && scopeId != null) viewModel.savedSourceFeed(scopeId, resultRules) else null
    }
    fun clearScopeFilters() {
        libraryRule = SearchRule.OFF
        coverRule = SearchRule.OFF
        viewModel.resetAllAppliedFilters()
    }
    val cachedForSource by viewModel.cachedForActiveSource.collectAsStateWithLifecycle()
    val enrichedItems by viewModel.enrichedItems.collectAsStateWithLifecycle()
    val favsBySource by viewModel.favoriteUrlsBySource.collectAsStateWithLifecycle()
    val draftFilters by viewModel.draftFilters.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val updates by viewModel.updates.collectAsStateWithLifecycle()
    val searchLanguages by viewModel.languages.collectAsStateWithLifecycle()
    val allSearchLanguages by viewModel.allLanguages.collectAsStateWithLifecycle()
    val searchLanguageCounts by viewModel.languageCounts.collectAsStateWithLifecycle()

    val availableHubTypes by viewModel.availableHubTypes.collectAsStateWithLifecycle()
    val hubContentFilter by viewModel.hubContentFilter.collectAsStateWithLifecycle()
    val sourceHubSections by viewModel.sourceHubSections.collectAsStateWithLifecycle()
    val heroSlides by viewModel.heroSlides.collectAsStateWithLifecycle()
    val freshReleases by viewModel.freshReleases.collectAsStateWithLifecycle()
    val hubRefreshing by viewModel.hubRefreshing.collectAsStateWithLifecycle()

    val globalResults by viewModel.globalSearchResults.collectAsStateWithLifecycle()
    val submittedGlobalQuery by viewModel.submittedGlobalQuery.collectAsStateWithLifecycle()
    val submittedGlobalGenres by viewModel.submittedGlobalGenres.collectAsStateWithLifecycle()
    val searchContentFilter by viewModel.searchContentFilter.collectAsStateWithLifecycle()
    val instantSources by viewModel.instantSourceMatches.collectAsStateWithLifecycle()
    val localHistoryResults by viewModel.localHistorySearchResults.collectAsStateWithLifecycle()
    val localLibraryResults by viewModel.localLibrarySearchResults.collectAsStateWithLifecycle()
    val conceal by viewModel.concealAdultTags.collectAsStateWithLifecycle(initialValue = true)
    val localKnownGenres by viewModel.localKnownGenres.collectAsStateWithLifecycle()
    val favoriteTags by viewModel.tagFavorites.tags.collectAsStateWithLifecycle()
    val searchTagsLayout by viewModel.searchTagsLayout.collectAsStateWithLifecycle()
    val sourceQuery by viewModel.sourceQuery.collectAsStateWithLifecycle()
    val sourceFilter by viewModel.sourceFilter.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var showMenu by remember { mutableStateOf(false) }
    var showDataSaverQuick by remember { mutableStateOf(false) }
    var sourcesEditing by rememberSaveable { mutableStateOf(false) }
    var sourcesSelected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var sourcesShowBulk by remember { mutableStateOf(false) }
    var sourcesShowFilters by remember { mutableStateOf(false) }
    var sourcesShowLanguages by remember { mutableStateOf(false) }
    var sourcePane by rememberSaveable { mutableStateOf(SourcePane.MINE) }
    var connectedRepo by remember { mutableStateOf<String?>(null) }
    var importing by rememberSaveable { mutableStateOf(false) }
    var importAddress by remember { mutableStateOf("") }
    var importKind by rememberSaveable { mutableStateOf("auto") }
    var showSourcesGuide by rememberSaveable { mutableStateOf(false) }
    val sourceVisibleIds = remember(state.allGroups) { state.allGroups.mapTo(HashSet()) { it.active.id } }
    val sourcesSelectedVisible = remember(sourcesSelected, sourceVisibleIds) { sourcesSelected.intersect(sourceVisibleIds) }
    LaunchedEffect(sourceVisibleIds) {
        sourcesSelected = sourcesSelected.intersect(sourceVisibleIds)
        if (sourcesSelected.isEmpty()) sourcesShowBulk = false
    }
    LaunchedEffect(sourcesEditing) {
        if (!sourcesEditing) {
            sourcesSelected = emptySet()
            sourcesShowBulk = false
        }
    }
    var showSearchLanguages by remember { mutableStateOf(false) }
    var hideLibrary by rememberSaveable { mutableStateOf(SearchRule.OFF) }
    var coversOnly by rememberSaveable { mutableStateOf(SearchRule.OFF) }
    var alphabetical by rememberSaveable { mutableStateOf(SearchRule.OFF) }
    var strictTags by rememberSaveable { mutableStateOf(false) }
    val resultFilters = CatalogResultFilters(hideLibrary, coversOnly, alphabetical, strictTags)
    val instantLocalTitles by remember(viewModel, coversOnly, alphabetical) {
        viewModel.instantLocalTitleMatches(coversOnly, alphabetical)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val sourceFilterCount = searchContentFilter.count
    val filterCount = when (state.searchScope) {
        CatalogSearchScope.GLOBAL -> sourceFilterCount + state.searchGenres.size + resultFilters.count
        CatalogSearchScope.SOURCES -> sourceFilterCount
        CatalogSearchScope.HISTORY_LIBRARY -> state.searchGenres.size
    }
    var openOptions by remember { mutableStateOf(false) }
    var showAllGenres by remember { mutableStateOf(false) }
    var sourceScrollResetTick by remember { mutableIntStateOf(0) }
    val discoverListState = rememberLazyListState()
    val sourceRailState = rememberLazyListState()
    val wheel = rememberRadialWheelController()
    val haptic = rememberHaptic()
    val wheelOpen = stringResource(R.string.title_open)
    val wheelOpenShort = stringResource(R.string.library_open_short)
    val wheelAdd = stringResource(R.string.title_add_to_library)
    val wheelSaveShort = stringResource(R.string.catalog_wheel_save_short)
    val wheelRemove = stringResource(R.string.title_remove_from_library)
    val wheelRemoveShort = stringResource(R.string.library_remove_short)
    val wheelFindInSources = stringResource(R.string.global_search_find_in_sources)
    val wheelSearchShort = stringResource(R.string.catalog_wheel_search_short)
    val wheelOpenSource = stringResource(R.string.catalog_wheel_source)
    val wheelSourceShort = stringResource(R.string.catalog_wheel_source_short)
    val wheelBrowser = stringResource(R.string.title_open_browser)
    val wheelBrowserShort = stringResource(R.string.catalog_wheel_browser_short)
    val wheelPin = stringResource(R.string.source_pin)
    val wheelPinShort = stringResource(R.string.catalog_wheel_pin_short)
    val wheelUnpin = stringResource(R.string.source_unpin)
    val wheelUnpinShort = stringResource(R.string.catalog_wheel_unpin_short)
    val wheelSettings = stringResource(R.string.source_settings)
    val wheelSettingsShort = stringResource(R.string.catalog_wheel_settings_short)
    val wheelManageSources = stringResource(R.string.catalog_sources_manage_title)
    val wheelContinue = stringResource(R.string.title_continue)
    val wheelRemoveHistory = stringResource(R.string.feed_remove_history)

    fun catalogItemWheelActions(
        sourceId: Long,
        item: SItem,
        showOpenSource: Boolean,
        onAfterAction: () -> Unit = {},
    ): List<RadialAction> {
        val inLib = item.url in favsBySource[sourceId].orEmpty()
        val webUrl = viewModel.itemWebUrl(sourceId, item)
        return buildList {
            add(
                RadialAction(Icons.AutoMirrored.Outlined.MenuBook, wheelOpen, shortLabel = wheelOpenShort) {
                    onAfterAction()
                    viewModel.openItem(item, overrideSourceId = sourceId)
                },
            )
            add(
                RadialAction(
                    if (inLib) Icons.Outlined.BookmarkAdded else ActionIcons.Bookmark,
                    if (inLib) wheelRemove else wheelAdd,
                    destructive = inLib,
                    shortLabel = if (inLib) wheelRemoveShort else wheelSaveShort,
                ) { viewModel.toggleLibrary(item, overrideSourceId = sourceId) },
            )
            add(
                RadialAction(ActionIcons.Search, wheelFindInSources, shortLabel = wheelSearchShort) {
                    onAfterAction()
                    viewModel.submitGlobalSearch(item.title)
                },
            )
            if (showOpenSource) {
                add(
                    RadialAction(Icons.Outlined.Public, wheelOpenSource, shortLabel = wheelSourceShort) {
                        onAfterAction()
                        viewModel.selectSourceById(sourceId)
                    },
                )
            }
            if (webUrl != null) {
                add(
                    RadialAction(Icons.Filled.OpenInBrowser, wheelBrowser, shortLabel = wheelBrowserShort) {
                        onAfterAction()
                        onOpenWebView(webUrl)
                    },
                )
            }
        }
    }

    fun openCatalogItemWheel(sourceId: Long, item: SItem, showOpenSource: Boolean) {
        haptic.perform()
        wheel.open(catalogItemWheelActions(sourceId, item, showOpenSource), item.title)
    }

    fun openSourceGroupWheel(group: GroupedSource) {
        haptic.perform()
        val s = group.active
        val actions = buildList {
            add(
                RadialAction(Icons.Outlined.Public, wheelOpenSource, shortLabel = wheelSourceShort) {
                    viewModel.selectSource(group)
                },
            )
            add(
                RadialAction(
                    if (group.pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                    if (group.pinned) wheelUnpin else wheelPin,
                    shortLabel = if (group.pinned) wheelUnpinShort else wheelPinShort,
                ) { viewModel.setPinned(s.id, !group.pinned) },
            )
            if (s.hasSettings) {
                add(
                    RadialAction(ActionIcons.Adjust, wheelSettings, shortLabel = wheelSettingsShort) {
                        onOpenSourceSettings(s.id)
                    },
                )
            }
            s.webUrl?.takeIf { it.isNotBlank() }?.let { url ->
                add(
                    RadialAction(Icons.Filled.OpenInBrowser, wheelBrowser, shortLabel = wheelBrowserShort) {
                        onOpenWebView(url)
                    },
                )
            }
            add(
                RadialAction(Icons.Filled.Apps, wheelManageSources, shortLabel = wheelManageSources) {
                    viewModel.openSheet(CatalogSheet.SourcesManager)
                },
            )
        }
        wheel.open(actions, group.title)
    }

    fun openContinueWheel(entry: HistoryEntry) {
        haptic.perform()
        val actions = listOf(
            RadialAction(Icons.Filled.PlayArrow, wheelContinue, shortLabel = wheelContinue) {
                onReadChapter(entry.chapter.id)
            },
            RadialAction(Icons.Outlined.Info, wheelOpen, shortLabel = wheelOpenShort) {
                onOpenTitle(entry.chapter.entryId)
            },
            RadialAction(ActionIcons.Delete, wheelRemoveHistory, destructive = true, shortLabel = wheelRemoveShort) {
                haptic.confirm()
                viewModel.removeHistory(entry.chapter.id)
            },
        )
        wheel.open(actions, entry.entryTitle)
    }

    fun openLibraryEntryWheel(entry: CatalogEntry) {
        haptic.perform()
        val actions = listOf(
            RadialAction(Icons.AutoMirrored.Outlined.MenuBook, wheelOpen, shortLabel = wheelOpenShort) {
                onOpenTitle(entry.id)
            },
            RadialAction(ActionIcons.Search, wheelFindInSources, shortLabel = wheelSearchShort) {
                viewModel.submitGlobalSearch(entry.title)
            },
            RadialAction(ActionIcons.Delete, wheelRemove, destructive = true, shortLabel = wheelRemoveShort) {
                haptic.confirm()
                viewModel.toggleLibrary(SItem(url = entry.url, title = entry.title), overrideSourceId = entry.sourceId)
            },
        )
        wheel.open(actions, entry.title)
    }

    fun openCachedEntryWheel(entry: CatalogEntry) {
        haptic.perform()
        val inLib = entry.favorite || entry.url in favsBySource[entry.sourceId].orEmpty()
        val actions = listOf(
            RadialAction(Icons.AutoMirrored.Outlined.MenuBook, wheelOpen, shortLabel = wheelOpenShort) {
                onOpenTitle(entry.id)
            },
            RadialAction(
                if (inLib) Icons.Outlined.BookmarkAdded else ActionIcons.Bookmark,
                if (inLib) wheelRemove else wheelAdd,
                destructive = inLib,
                shortLabel = if (inLib) wheelRemoveShort else wheelSaveShort,
            ) {
                viewModel.toggleLibrary(SItem(url = entry.url, title = entry.title), overrideSourceId = entry.sourceId)
            },
            RadialAction(ActionIcons.Search, wheelFindInSources, shortLabel = wheelSearchShort) {
                viewModel.submitGlobalSearch(entry.title)
            },
        )
        wheel.open(actions, entry.title)
    }
    // Tabs stay composed off screen. Only a tab switch starts a fresh visit, not returning from a title.
    var wasSelected by rememberSaveable { mutableStateOf(tabSelected) }
    LaunchedEffect(tabSelected) {
        if (tabSelected) {
            if (!wasSelected && state.mode == CatalogMode.Discover && !state.searchActive) {
                discoverListState.requestScrollToItem(0)
            }
            viewModel.onHubVisible()
        }
        wasSelected = tabSelected
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, tabSelected, state.mode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && tabSelected && state.mode == CatalogMode.Discover) {
                viewModel.onHubVisible()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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

    val hasActiveSearch = state.searchActive || state.searchQuery.isNotBlank() || state.searchGenres.isNotEmpty()
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val managingSources = state.activeSheet == CatalogSheet.SourcesManager
    var recommendationsSelected by rememberSaveable { mutableStateOf(false) }
    var recShowSourcePicker by rememberSaveable { mutableStateOf(false) }
    var recShowGenresEditor by rememberSaveable { mutableStateOf(false) }
    var recShowStream by rememberSaveable { mutableStateOf(false) }
    val activeTab = when {
        managingSources -> CatalogTab.SOURCES
        recommendationsSelected -> CatalogTab.RECOMMENDATIONS
        else -> CatalogTab.DISCOVER
    }
    val selectCatalogTab: (CatalogTab) -> Unit = { tab ->
        when (tab) {
            CatalogTab.DISCOVER -> {
                recommendationsSelected = false
                if (managingSources) viewModel.closeSheet()
            }
            CatalogTab.SOURCES -> {
                recommendationsSelected = false
                if (!managingSources) viewModel.openSheet(CatalogSheet.SourcesManager)
            }
            CatalogTab.RECOMMENDATIONS -> {
                if (managingSources) viewModel.closeSheet()
                recommendationsSelected = true
            }
        }
    }
    val recViewModel: RecommendationsViewModel = koinViewModel()
    val recState by recViewModel.uiState.collectAsStateWithLifecycle()
    val recListState = rememberLazyListState()
    val imeInsets = WindowInsets.ime
    val imeOpen by remember(density, imeInsets) {
        androidx.compose.runtime.derivedStateOf { imeInsets.getBottom(density) > 0 }
    }
    val sourcesSearching = managingSources && (imeOpen || (sourcePane.showsSources && sourceQuery.isNotBlank()))
    val compactAllowed = density.fontScale < 1.5f && configuration.screenWidthDp >= 340
    val header = rememberCatalogHeader(
        when (activeTab) {
            CatalogTab.SOURCES -> "sources"
            CatalogTab.RECOMMENDATIONS -> "recommendations"
            CatalogTab.DISCOVER -> state.mode
        },
    )
    val headerCompact = !managingSources && compactAllowed && header.compact && !hasActiveSearch && !sourcesEditing && !sourcesSearching &&
        !recShowSourcePicker && !recShowStream &&
        !(state.mode is CatalogMode.SourceScope && state.searchActive)
    val scopeSearchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var focusScopeSearch by remember { mutableStateOf(false) }
    var discoverExpandedPx by remember(density, state.isIncognito) { mutableIntStateOf(0) }
    var sourceScopeExpandedPx by remember(density, state.isIncognito) { mutableIntStateOf(0) }
    var sourcesExpandedPx by remember(density, state.isIncognito) { mutableIntStateOf(0) }
    var recExpandedPx by remember(density, state.isIncognito) { mutableIntStateOf(0) }
    var lastHeaderHeightPx by remember { mutableIntStateOf(0) }
    var wasHeaderCompact by remember { mutableStateOf(headerCompact) }
    var headerSettling by remember { mutableStateOf(false) }
    LaunchedEffect(headerCompact) {
        if (headerCompact != wasHeaderCompact) {
            wasHeaderCompact = headerCompact
            headerSettling = true
            delay(CatalogCollapseMs + 60L)
            headerSettling = false
        }
    }
    LaunchedEffect(lastHeaderHeightPx, headerCompact, headerSettling, activeTab, state.mode) {
        if (!headerCompact && lastHeaderHeightPx > 0) {
            when {
                activeTab == CatalogTab.SOURCES -> sourcesExpandedPx = if (headerSettling) maxOf(sourcesExpandedPx, lastHeaderHeightPx) else lastHeaderHeightPx
                activeTab == CatalogTab.RECOMMENDATIONS -> recExpandedPx = if (headerSettling) maxOf(recExpandedPx, lastHeaderHeightPx) else lastHeaderHeightPx
                state.mode is CatalogMode.SourceScope -> sourceScopeExpandedPx = if (headerSettling) maxOf(sourceScopeExpandedPx, lastHeaderHeightPx) else lastHeaderHeightPx
                else -> discoverExpandedPx = if (headerSettling) maxOf(discoverExpandedPx, lastHeaderHeightPx) else lastHeaderHeightPx
            }
        }
    }
    LaunchedEffect(hasActiveSearch, sourcesEditing, sourcesSearching, tabSelected, compactAllowed) {
        if (hasActiveSearch || sourcesEditing || sourcesSearching || !tabSelected || !compactAllowed) {
            header.expand()
        }
    }
    LaunchedEffect(discoverListState, recListState, activeTab, state.mode) {
        when {
            activeTab == CatalogTab.DISCOVER && state.mode is CatalogMode.Discover -> {
                snapshotFlow { discoverListState.firstVisibleItemIndex == 0 && discoverListState.firstVisibleItemScrollOffset == 0 }
                    .distinctUntilChanged()
                    .collect { atTop -> if (atTop) header.expand() }
            }
            activeTab == CatalogTab.RECOMMENDATIONS -> {
                snapshotFlow { recListState.firstVisibleItemIndex == 0 && recListState.firstVisibleItemScrollOffset == 0 }
                    .distinctUntilChanged()
                    .collect { atTop -> if (atTop) header.expand() }
            }
        }
    }

    BackHandler(
        enabled = wheel.state == null &&
            (recommendationsSelected || state.activeSheet !is CatalogSheet.None || hasActiveSearch || state.mode is CatalogMode.SourceScope),
    ) {
        when {
            recommendationsSelected -> recommendationsSelected = false
            managingSources && sourcesEditing && !sourcesShowBulk -> {
                sourcesEditing = false
                sourcesSelected = emptySet()
            }
            managingSources && sourcePane != SourcePane.MINE -> sourcePane = SourcePane.MINE
            state.activeSheet !is CatalogSheet.None -> viewModel.closeSheet()
            hasActiveSearch -> {
                focusManager.clearFocus()
                keyboard?.hide()
                viewModel.clearSearch()
            }
            state.mode is CatalogMode.SourceScope -> onExitSource?.invoke() ?: viewModel.returnToDiscover()
        }
    }

    OnTabReselect { reduced ->
        header.expand()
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


    var tools by rememberSaveable(managingSources) { mutableStateOf<String?>(null) }
    if (managingSources && importing) {
        SourceImportSheet(
            kind = importKind, onKind = { importKind = it },
            address = importAddress, onAddress = { importAddress = it },
            onDismiss = { importing = false },
            onConnect = { address, method -> importing = false; onConnect(address, method) },
            onFolder = { importing = false; pickFolder.launch(null) },
            onFile = { importing = false; tools = "file" },
            onGuide = { importing = false; showSourcesGuide = true },
            onConnected = { url ->
                importing = false
                sourcePane = SourcePane.ADD
                connectedRepo = url
            },
        )
    }
    if (managingSources && tools != null) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { tools = null },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            app.yomu.core.ui.components.GlassOverlayHost {
                ExtensionsScreen(
                    viewModel = koinViewModel(key = "source-tools"),
                    embedded = true,
                    openInstalled = tools == "installed",
                    openAvailable = tools == "available",
                    openRepositories = tools == "repositories",
                    installFile = tools == "file",
                    onBack = { tools = null },
                    onAddSource = {
                        tools = null
                        sourcesEditing = false
                        viewModel.sourceQuery.value = ""
                        header.expand()
                        importKind = "repo"
                        importing = true
                    },
                    onOpenSourceSettings = { id -> tools = null; onOpenSourceSettings(id) },
                    onOpenSource = { id -> tools = null; viewModel.selectSourceById(id) },
                )
            }
        }
    }
    var reviewUpdates by rememberSaveable { mutableStateOf(false) }
    var updatePackage by rememberSaveable { mutableStateOf<String?>(null) }
    if (managingSources && reviewUpdates) {
        val pending by viewModel.pendingExtensions.collectAsStateWithLifecycle()
        ExtensionUpdateDialog(
            batches = org.koin.compose.koinInject(),
            visibleUpdates = pending.filter { updatePackage == null || it.installed.pkg == updatePackage },
            onDismiss = { reviewUpdates = false },
        )
    }
    val discoverSearch = !managingSources && state.mode == CatalogMode.Discover && hasActiveSearch
    val searchPhase = animateFloatAsState(
        if (discoverSearch) 1f else 0f,
        motionSpec(tween(if (discoverSearch) 500 else 420, easing = LinearEasing)), label = "discover-lift",
    )
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val canSwipe = if (managingSources) {
        !sourcesEditing && !sourcesSearching && !importing && tools == null && !sourcesShowFilters && !sourcesShowLanguages
    } else {
        !hasActiveSearch && !showMenu && state.activeSheet == CatalogSheet.None
    }
    Box(Modifier.fillMaxSize().radialHost(wheel)) {
    AnimatedContent(
        targetState = discoverSearch,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (reduceMotion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                // Transfer the field at the same height before moving it. The outgoing
                // pane stays underneath during a reversal to avoid flashing the background.
                (fadeIn(tween(if (targetState) 65 else 200, easing = GlassEase)) togetherWith
                    fadeOut(tween(if (targetState) 500 else 420))).apply {
                    targetContentZIndex = if (targetState) 1f else 0f
                }
            }
        },
        label = "catalog-discover-search",
    ) { inSearch ->
        val paneModifier = if (inSearch == discoverSearch) {
            Modifier.fillMaxSize()
        } else {
            Modifier.fillMaxSize().clearAndSetSemantics {}.pointerInput(inSearch) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }
        Box(paneModifier) {
            if (inSearch) {
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                val searchBackdrop = rememberHazeState()
                Scaffold(
                    contentWindowInsets = topLevelContentInsets(),
                    snackbarHost = { YomuSnackbarHost(snackbar, backdrop = searchBackdrop) },
                    topBar = {
                        GlassTopBarBackground(searchBackdrop) {
                            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(bottom = Dimens.m)) {
                                CancelableSearchField(
                                    query = state.searchQuery,
                                    onQueryChange = viewModel::setSearchQuery,
                                    placeholder = stringResource(
                                        if (state.searchScope == CatalogSearchScope.SOURCES) R.string.sources_search_hint
                                        else R.string.catalog_find_title_author,
                                    ),
                                    focusRequester = focus,
                                    onSearch = { keyboard?.hide(); viewModel.submitSearch() },
                                    onCancel = {
                                        focusManager.clearFocus()
                                        keyboard?.hide()
                                        viewModel.clearSearch()
                                    },
                                    modifier = Modifier.padding(horizontal = Dimens.l).graphicsLayer {
                                        val lift = ((searchPhase.value - .125f) / .8125f).coerceIn(0f, 1f)
                                        translationY = 46.dp.toPx() * (1f - GlassEase.transform(lift))
                                        alpha = (searchPhase.value * 8f).coerceIn(0f, 1f)
                                    },
                                )
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = Dimens.l).graphicsLayer {
                                        val reveal = GlassEase.transform(((searchPhase.value - .30f) / .7f).coerceIn(0f, 1f))
                                        alpha = reveal
                                        translationY = 46.dp.toPx() * (1f - reveal)
                                    },
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    YomuSegmentedTabs(
                                        tabs = CatalogSearchScope.entries.map { YomuSegmentedTab(it.name, stringResource(it.labelRes())) },
                                        selectedKey = state.searchScope.name,
                                        onSelect = { viewModel.setSearchScope(CatalogSearchScope.valueOf(it)) },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(0.dp),
                                        glass = true,
                                    )
                                    CatalogFilterButton(filterCount) {
                                        focusManager.clearFocus()
                                        keyboard?.hide()
                                        openOptions = false; showAllGenres = true
                                    }
                                }
                                if (filterCount > 0) {
                                    GenreFilterRow(
                                        leadingFilter = {
                                            if (state.searchScope != CatalogSearchScope.HISTORY_LIBRARY) {
                                                ActiveSearchFilters(
                                                    searchContentFilter,
                                                    if (state.searchScope == CatalogSearchScope.GLOBAL) resultFilters else CatalogResultFilters(),
                                                ) {
                                                    focusManager.clearFocus()
                                                    keyboard?.hide()
                                                    openOptions = true
                                                    showAllGenres = true
                                                }
                                            }
                                        },
                                        favorites = favoriteTags,
                                        onFavorite = viewModel.tagFavorites::toggle,
                                        selectedGenres = if (state.searchScope == CatalogSearchScope.SOURCES) emptySet() else state.searchGenres.visibleSearchTags(!state.allowAdultSearch || (state.hideNsfwInFeed && conceal)),
                                        onToggleGenre = {
                                            keyboard?.hide()
                                            viewModel.setSearchGenres(state.searchGenres - it)
                                            if (state.searchScope == CatalogSearchScope.GLOBAL) viewModel.submitGlobalSearch()
                                        },
                                        onExclude = {
                                            viewModel.setSearchGenres(toggleNormalizedTag(it, state.searchGenres, true))
                                            if (state.searchScope == CatalogSearchScope.GLOBAL) viewModel.submitGlobalSearch()
                                        },
                                    )
                                }
                            }
                        }
                    },
                ) { padding ->
                    TopLevelBody(
                        padding,
                        Modifier.fillMaxSize().hazeSource(searchBackdrop),
                        drawBehindTopBar = true,
                    ) {
                        val visibleResults = resultFilters.rememberResults(globalResults, favsBySource, submittedGlobalGenres)
                        val matchingGroups = remember(state.allGroups, searchContentFilter) {
                            state.allGroups.filter {
                                searchContentFilter.pins.accepts(it.pinned) && searchContentFilter.accepts(it.active.content)
                            }
                        }
                        DiscoverOmnisearchBody(
                            query = state.searchQuery,
                            submittedGlobalQuery = submittedGlobalQuery,
                            selectedGenres = state.searchGenres,
                            submittedGlobalGenres = submittedGlobalGenres,
                            scope = state.searchScope,
                            topInset = padding.calculateTopPadding(),
                            recentQueries = state.recentQueries,
                            instantSources = instantSources,
                            instantLocalTitles = if (hideLibrary == SearchRule.ON) emptyList() else instantLocalTitles,
                            globalResults = visibleResults,
                            sourceGroups = matchingGroups,
                            historyResults = localHistoryResults,
                            libraryResults = localLibraryResults,
                            onSubmitGlobalSearch = {
                                focusManager.clearFocus()
                                keyboard?.hide()
                                viewModel.submitGlobalSearch()
                            },
                            onCancelGlobalSearch = viewModel::cancelGlobalSearch,
                            onPickHistory = { q ->
                                focusManager.clearFocus()
                                keyboard?.hide()
                                viewModel.submitGlobalSearch(q)
                            },
                            onClearHistory = viewModel::clearSearchHistory,
                            onRemoveHistory = viewModel::removeSearchQuery,
                            onOpenSourceById = { id ->
                                val q = state.searchQuery.trim().takeIf { it.isNotEmpty() }
                                viewModel.selectSourceById(id, initialQuery = q)
                            },
                            onOpenGroup = { group -> viewModel.selectSource(group) },
                            onOpenGlobalItem = viewModel::openGlobalResult,
                            onLongClickGlobalItem = { sourceId, _, item ->
                                openCatalogItemWheel(sourceId, item, showOpenSource = true)
                            },
                            onRetryGlobalSource = viewModel::retryGlobalSearchSource,
                            onReadChapter = onReadChapter,
                            onLongClickContinue = ::openContinueWheel,
                            onOpenTitle = onOpenTitle,
                            onLongClickLibraryEntry = ::openLibraryEntryWheel,
                            onLongClickSource = ::openSourceGroupWheel,
                        )
                    }
                }
                LaunchedEffect(discoverSearch) {
                    if (discoverSearch && state.searchQuery.isEmpty() && state.searchGenres.isEmpty()) {
                        snapshotFlow { searchPhase.value }.first { it >= .9f }
                        focus.requestFocus()
                        keyboard?.show()
                    }
                }
            } else {
                val topBarBackdrop = rememberHazeState()
                Scaffold(
                    contentWindowInsets = topLevelContentInsets(),
                    snackbarHost = { YomuSnackbarHost(snackbar, backdrop = topBarBackdrop) },
                ) { padding ->
                    val discoverTopInset = with(density) { discoverExpandedPx.toDp() }
                    val sourceScopeTopInset = with(density) { sourceScopeExpandedPx.toDp() }
                    val sourcesTopInset = with(density) { sourcesExpandedPx.toDp() }
                    val recTopInset = with(density) { recExpandedPx.toDp() }
                    CatalogGestureBox(
                        modifier = Modifier.fillMaxSize(),
                        header = header,
                        activeTab = activeTab,
                        enabled = canSwipe && !recShowSourcePicker && !recShowStream,
                        onSelectTab = selectCatalogTab,
                    ) {
                        TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(topBarBackdrop), drawBehindTopBar = true) {
                            CatalogTabTransition(
                                activeTab = activeTab,
                                recommendations = {
                                    RecommendationsTabContent(
                                        viewModel = recViewModel,
                                        listState = recListState,
                                        topInset = recTopInset,
                                        snackbar = snackbar,
                                        showSourcePicker = recShowSourcePicker,
                                        onDismissSourcePicker = { recShowSourcePicker = false },
                                        showGenresEditor = recShowGenresEditor,
                                        onOpenGenresEditor = { recShowGenresEditor = true },
                                        onDismissGenresEditor = { recShowGenresEditor = false },
                                        showStream = recShowStream,
                                        onOpenStream = { recShowStream = true },
                                        onDismissStream = { recShowStream = false },
                                        onOpenDiscoverTab = { selectCatalogTab(CatalogTab.DISCOVER) },
                                        onOpenSourcesTab = { selectCatalogTab(CatalogTab.SOURCES) },
                                        onOpenTitle = onOpenTitle,
                                        onOpenBook = onOpenBook,
                                        onOpenSettings = onOpenRecommendationsSettings,
                                    )
                                },
                                sources = {
                                    when (sourcePane) {
                                        SourcePane.ADD -> if (tools == null) {
                                            ExtensionsScreen(
                                                viewModel = koinViewModel(key = "source-tools"),
                                                embedded = true, openAvailable = true,
                                                inlineTop = sourcesTopInset,
                                                connectedRepo = connectedRepo,
                                                onRepoConsumed = { connectedRepo = null },
                                                onBack = { sourcePane = SourcePane.MINE },
                                                onImport = { address ->
                                                    importKind = "auto"
                                                    importAddress = address
                                                    importing = true
                                                },
                                                onRepositories = { tools = "repositories" },
                                                onGuide = { showSourcesGuide = true },
                                                onOpenSourceSettings = onOpenSourceSettings,
                                                onOpenSource = viewModel::selectSourceById,
                                            )
                                        }
                                        SourcePane.UPDATES -> SourceUpdatesPane(
                                            viewModel, sourcesTopInset,
                                            onInstalled = { tools = "installed" },
                                            onRepositories = { tools = "repositories" },
                                            onReview = { pkg -> updatePackage = pkg; reviewUpdates = true },
                                        )
                                        else -> SourcesManagerContent(
                                            state = state,
                                            viewModel = viewModel,
                                            topInset = sourcesTopInset,
                                            editing = sourcesEditing,
                                            selected = sourcesSelected,
                                            showBulk = sourcesShowBulk,
                                            showFilters = sourcesShowFilters,
                                            showLanguages = sourcesShowLanguages,
                                            onToggleSelect = { id ->
                                                sourcesSelected = if (id in sourcesSelected) sourcesSelected - id else sourcesSelected + id
                                            },
                                            onClearSelection = { sourcesSelected = emptySet() },
                                            onShowBulk = { sourcesShowBulk = it },
                                            onShowFilters = { sourcesShowFilters = it },
                                            onShowLanguages = { sourcesShowLanguages = it },
                                            onAtTopChanged = { atTop -> if (atTop && managingSources) header.expand() },
                                            onSelectGroup = viewModel::selectSource,
                                            onPickFolder = { pickFolder.launch(null) },
                                            onReviewUpdates = { pkg ->
                                                updatePackage = pkg
                                                reviewUpdates = true
                                            },
                                            manage = sourcePane == SourcePane.MANAGE,
                                            onOpenExtensions = { sourcePane = SourcePane.ADD },
                                            onOpenWebView = onOpenWebView,
                                            onOpenSourceSettings = onOpenSourceSettings,
                                            onDismiss = viewModel::closeSheet,
                                        )
                                    }
                                },
                                discover = {
                                    AnimatedContent(
                                        targetState = state.mode,
                                        contentKey = { mode ->
                                            when (mode) {
                                                is CatalogMode.Discover -> "discover"
                                                is CatalogMode.SourceScope -> "source:${mode.groupKey}"
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                        transitionSpec = {
                                            if (reduceMotion) {
                                                EnterTransition.None togetherWith ExitTransition.None
                                            } else {
                                                fadeIn(tween(YomuMotion.TAB_FADE_MS, easing = YomuMotion.ScreenEase)) togetherWith
                                                    fadeOut(tween(YomuMotion.TAB_FADE_MS, easing = YomuMotion.ScreenEase))
                                            }
                                        },
                                        label = "catalog-mode",
                                    ) { activeMode ->
                                        val modeCurrent = when {
                                            activeMode is CatalogMode.Discover && state.mode is CatalogMode.Discover -> true
                                            activeMode is CatalogMode.SourceScope && state.mode is CatalogMode.SourceScope ->
                                                activeMode.groupKey == (state.mode as CatalogMode.SourceScope).groupKey
                                            else -> false
                                        }
                                        val modeModifier = if (modeCurrent) {
                                            Modifier.fillMaxSize()
                                        } else {
                                            Modifier.fillMaxSize().clearAndSetSemantics {}.pointerInput(activeMode) {
                                                awaitPointerEventScope {
                                                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                                }
                                            }
                                        }
                                        Box(modeModifier) {
                                            when (activeMode) {
                                                is CatalogMode.Discover -> {
                                                    SourceHubFeed(
                                                        ready = state.ready,
                                                        offline = !state.isOnline,
                                                        onOpenDownloads = onOpenDownloads,
                                                        heroSlides = heroSlides,
                                                        freshReleases = freshReleases,
                                                        sections = sourceHubSections,
                                                        availableTypes = availableHubTypes,
                                                        selectedType = hubContentFilter,
                                                        refreshing = hubRefreshing,
                                                        topInset = discoverTopInset,
                                                        listState = discoverListState,
                                                        favoriteUrlsBySource = favsBySource,
                                                        continueItem = state.continueItem,
                                                        unreadUpdatesCount = state.unreadUpdatesCount,
                                                        onRefresh = viewModel::refreshHub,
                                                        onShuffleHero = viewModel::shuffleHeroSlides,
                                                        onSelectType = viewModel::setHubContentFilter,
                                                        onOpenHeroSlide = { slide -> viewModel.openItem(slide.item, overrideSourceId = slide.source.id) },
                                                        onLongClickHeroSlide = { slide ->
                                                            openCatalogItemWheel(
                                                                sourceId = slide.source.id,
                                                                item = slide.item,
                                                                showOpenSource = true,
                                                            )
                                                        },
                                                        onToggleLibraryHeroSlide = { slide ->
                                                            viewModel.toggleLibrary(slide.item, overrideSourceId = slide.source.id)
                                                        },
                                                        onGenreClick = { genre -> viewModel.searchByGenre(genre) },
                                                        onOpenSource = { shelf ->
                                                            viewModel.selectSource(shelf.group, overrideSourceId = shelf.source.id, initialTab = shelf.browseTab)
                                                        },
                                                        onOpenItem = { sourceId, item -> viewModel.openItem(item, overrideSourceId = sourceId) },
                                                        onLongClickItem = { source, item ->
                                                            openCatalogItemWheel(
                                                                sourceId = source.id,
                                                                item = item,
                                                                showOpenSource = true,
                                                            )
                                                        },
                                                        buildItemWheelActions = { source, item, after ->
                                                            catalogItemWheelActions(
                                                                sourceId = source.id,
                                                                item = item,
                                                                showOpenSource = true,
                                                                onAfterAction = after,
                                                            )
                                                        },
                                                        onReadContinue = { entry -> onReadChapter(entry.chapter.id) },
                                                        onLongClickContinue = ::openContinueWheel,
                                                        onOpenUpdates = { viewModel.openSheet(CatalogSheet.Updates) },
                                                        onRetrySection = viewModel::retryHubSection,
                                                        onOpenSources = { viewModel.openSheet(CatalogSheet.SourcesManager) },
                                                        onAddSource = onAddSource,
                                                        headerItems = {
                                                            if (updateBanner != null) {
                                                                item(key = "update-banner") { updateBanner() }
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
                                                is CatalogMode.SourceScope -> {
                                                    val scopeName = state.activeSource?.name ?: state.activeGroup?.title.orEmpty()
                                                    SourceScopeContent(
                                                        state = state,
                                                        feedSlot = savedFeed ?: feedSlot,
                                                        inLibrary = inLibrary,
                                                        resultRules = resultRules,
                                                        topInset = sourceScopeTopInset,
                                                        resetScrollTrigger = sourceScrollResetTick,
                                                        cachedItems = cachedForSource,
                                                        enrichedItems = enrichedItems,
                                                        sourceWebUrl = state.activeSource?.webUrl,
                                                        sourceName = scopeName,
                                                        onResetAllFilters = ::clearScopeFilters,
                                                        onClearSearch = {
                                                            focusManager.clearFocus()
                                                            keyboard?.hide()
                                                            viewModel.clearSearch()
                                                        },
                                                        onScrollSettled = viewModel::onSourceScroll,
                                                        onAtTopChanged = { atTop -> if (atTop && !managingSources) header.expand() },
                                                        onRequestDetailPreview = viewModel::requestDetailPreview,
                                                        onOpenItem = { item -> viewModel.openItem(item) },
                                                        onLongClickItem = { item ->
                                                            val srcId = state.activeSource?.id ?: return@SourceScopeContent
                                                            openCatalogItemWheel(
                                                                sourceId = srcId,
                                                                item = item,
                                                                showOpenSource = false,
                                                            )
                                                        },
                                                        onOpenNavigation = onOpenNavigation,
                                                        onOpenWebView = onOpenWebView,
                                                        onOpenCachedEntry = onOpenTitle,
                                                        onLongClickCachedEntry = ::openCachedEntryWheel,
                                                        onOpenSourcesManager = { viewModel.openSheet(CatalogSheet.SourcesManager) },
                                                        onSearchOtherSources = {
                                                            viewModel.submitGlobalSearch(state.searchQuery)
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                            )
                        }

                        GlassTopBarBackground(topBarBackdrop, Modifier.align(Alignment.TopCenter)) {
                            val activeSourceFilterCount = remember(state.sourceSchema) {
                                val schema = state.sourceSchema
                                schema?.activeFilters.orEmpty().toolbarFilters(schema?.primarySort?.path).size
                            }
                            val hasSourceFilters = state.mode is CatalogMode.SourceScope
                            val showFilterInCollapsed = managingSources || hasSourceFilters
                            val collapsedButtonsWidth = if (showFilterInCollapsed) 144.dp else 100.dp
                            val filterActionVisible = managingSources || (hasSourceFilters && headerCompact)
                            Column(
                                Modifier.fillMaxWidth()
                                    .onSizeChanged { lastHeaderHeightPx = it.height }
                                    // Extend the blur fade below the last row of controls.
                                    .padding(bottom = if (managingSources) Dimens.xs else 12.dp),
                            ) {
                                val placeholder = when {
                                    managingSources -> stringResource(R.string.sources_search_hint)
                                    state.mode is CatalogMode.SourceScope -> {
                                        val name = state.activeSource?.name ?: state.activeGroup?.title ?: ""
                                        if (name.isNotBlank()) stringResource(R.string.search_in_source, name)
                                        else stringResource(R.string.catalog_search_hint)
                                    }
                                    else -> stringResource(R.string.catalog_search_hint)
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .statusBarsPadding()
                                        .padding(bottom = if (!managingSources && state.isIncognito) Dimens.xxs else 2.dp),
                                ) {
                                    CatalogHeaderRows(
                                        activeTab = activeTab,
                                        updates = if (managingSources) 0 else state.extensionUpdates,
                                        compact = headerCompact,
                                        showTabs = !recShowSourcePicker && !recShowStream &&
                                            (activeTab != CatalogTab.DISCOVER || state.mode == CatalogMode.Discover || !hasActiveSearch),
                                        searchPhase = { searchPhase.value },
                                        swipeEnabled = canSwipe && !recShowSourcePicker && !recShowStream,
                                        collapsedButtonsWidth = collapsedButtonsWidth,
                                        onSelectTab = selectCatalogTab,
                                    ) { collapsed, hintModifier ->
                                        if (managingSources) {
                                            SourcePaneHeader(
                                                pane = sourcePane, updates = state.extensionUpdates,
                                                onPane = {
                                                    focusManager.clearFocus()
                                                    keyboard?.hide()
                                                    sourcesEditing = false
                                                    sourcesSelected = emptySet()
                                                    sourcesShowBulk = false
                                                    sourcePane = it
                                                    header.expand()
                                                },
                                                query = sourceQuery,
                                                onQuery = { viewModel.sourceQuery.value = it },
                                                onFilters = { sourcesShowFilters = true },
                                                editing = sourcesEditing,
                                                onEdit = {
                                                    sourcesSelected = emptySet()
                                                    sourcesEditing = !sourcesEditing
                                                },
                                                onInstalled = { tools = "installed" },
                                                onRepositories = { tools = "repositories" },
                                            )
                                        } else if (activeTab == CatalogTab.RECOMMENDATIONS && !recShowSourcePicker && !recShowStream) {
                                            val totalSources = recState.sourcePickerEntries.size
                                            val selectedCount = if (recState.profileSummary.manualSourceSelectionActive) {
                                                recState.profileSummary.selectedSourceIds.size +
                                                    if (recState.profileSummary.includeLocalLibrary) 1 else 0
                                            } else {
                                                totalSources
                                            }
                                            RecommendationsTopControls(
                                                collapsed = collapsed,
                                                selectedSourcesCount = selectedCount,
                                                activeGenresCount = recState.profileSummary.likedCount + recState.profileSummary.excludedCount,
                                                streamAvailable = recState.enabled && !recState.incognito && recState.streamQueue.isNotEmpty(),
                                                onOpenSourcePicker = { recShowSourcePicker = true },
                                                onOpenGenresEditor = { recShowGenresEditor = true },
                                                onOpenStream = { recShowStream = true },
                                                onOpenSettings = onOpenRecommendationsSettings,
                                            )
                                        } else {
                                            LaunchedEffect(focusScopeSearch, collapsed, managingSources) {
                                                if (focusScopeSearch && !collapsed && !managingSources && state.mode is CatalogMode.SourceScope) {
                                                    scopeSearchFocus.requestFocus()
                                                    focusScopeSearch = false
                                                }
                                            }
                                            CatalogCompactTopBar(
                                            collapsed = collapsed,
                                            hintModifier = hintModifier,
                                            query = state.searchQuery,
                                            placeholder = placeholder,
                                            searchActive = !managingSources && state.searchActive,
                                            launchSearch = !managingSources && state.mode == CatalogMode.Discover,
                                            searchFocusRequester = scopeSearchFocus,
                                            showFilterButton = filterActionVisible,
                                            filterCount = activeSourceFilterCount + resultRules.count,
                                            onFilterClick = { viewModel.openFilterSheet() },
                                            isIncognito = state.isIncognito,
                                            showMenu = showMenu,
                                            onToggleMenu = { showMenu = it },
                                            onQueryChange = { viewModel.setSearchQuery(it) },
                                            onFocusSearch = {
                                                when {
                                                    state.mode is CatalogMode.SourceScope -> {
                                                        if (collapsed) {
                                                            header.expand()
                                                            focusScopeSearch = true
                                                        }
                                                        viewModel.setSearchActive(true)
                                                    }
                                                    else -> {
                                                        header.expand()
                                                        viewModel.setSearchActive(true)
                                                    }
                                                }
                                            },
                                            onSubmitSearch = {
                                                focusManager.clearFocus()
                                                keyboard?.hide()
                                                viewModel.submitSearch()
                                            },
                                            onClearQuery = { viewModel.setSearchQuery("") },
                                            onCloseSearch = {
                                                focusManager.clearFocus()
                                                keyboard?.hide()
                                                viewModel.clearSearch()
                                            },
                                            onToggleIncognito = { showMenu = false; viewModel.setIncognito(!state.isIncognito) },
                                            onOpenDataSaver = { showMenu = false; showDataSaverQuick = true },
                                            onOpenLibrary = { showMenu = false; onOpenLibrary() },
                                            onOpenDownloads = { showMenu = false; onOpenDownloads() },
                                            onPickLocalFolder = { showMenu = false; pickFolder.launch(null) },
                                            onOpenHistory = { showMenu = false; viewModel.openSheet(CatalogSheet.RecentHistory) },
                                            onOpenUpdates = { showMenu = false; viewModel.openSheet(CatalogSheet.Updates) },
                                            onCheckUpdates = { showMenu = false; viewModel.checkUpdates() },
                                            onOpenUpdatesPlan = { showMenu = false; onOpenUpdatesPlan() },
                                        )
                                        }
                                    }

                                    if (activeTab == CatalogTab.DISCOVER) {
                                        AnimatedVisibility(
                                            visible = state.mode is CatalogMode.SourceScope &&
                                                state.searchActive &&
                                                state.searchQuery.isBlank() &&
                                                state.recentQueries.isNotEmpty(),
                                            enter = if (reduceMotion) {
                                                EnterTransition.None
                                            } else {
                                                expandVertically(tween(YomuMotion.EXPAND_MS, easing = GlassEase), expandFrom = Alignment.Top) +
                                                    fadeIn(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase))
                                            },
                                            exit = if (reduceMotion) {
                                                ExitTransition.None
                                            } else {
                                                shrinkVertically(tween(YomuMotion.COLLAPSE_MS, easing = GlassEase), shrinkTowards = Alignment.Top) +
                                                    fadeOut(tween(YomuMotion.CONTENT_EXIT_MS, easing = GlassEase))
                                            },
                                        ) {
                                            SearchHistoryRow(
                                                history = state.recentQueries,
                                                onPick = {
                                                    focusManager.clearFocus()
                                                    keyboard?.hide()
                                                    viewModel.searchFromHistory(it)
                                                },
                                                onClear = viewModel::clearSearchHistory,
                                                onRemove = viewModel::removeSearchQuery,
                                                modifier = Modifier.padding(vertical = Dimens.xs),
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = !hasActiveSearch,
                                            enter = if (reduceMotion) {
                                                EnterTransition.None
                                            } else {
                                                expandVertically(tween(CatalogCollapseMs, easing = GlassEase), expandFrom = Alignment.Top) +
                                                    fadeIn(tween(CatalogCollapseMs, easing = GlassEase))
                                            },
                                            exit = if (reduceMotion) {
                                                ExitTransition.None
                                            } else {
                                                shrinkVertically(tween(CatalogCollapseMs, easing = GlassEase), shrinkTowards = Alignment.Top) +
                                                    fadeOut(tween(CatalogCollapseMs / 2, easing = GlassEase))
                                            },
                                        ) {
                                            PinnedSourcesRail(
                                                modifier = Modifier.graphicsLayer {
                                                    val leave = (searchPhase.value / .52f).coerceIn(0f, 1f)
                                                    alpha = 1f - leave
                                                    translationY = -12.dp.toPx() * GlassEase.transform(leave)
                                                },
                                                listState = sourceRailState,
                                                mode = state.mode,
                                                railSources = state.railSources,
                                                onSelectAll = {
                                                    discoverListState.requestScrollToItem(0)
                                                    viewModel.returnToDiscover()
                                                },
                                                onSelectSource = viewModel::selectSource,
                                                onAddSource = onAddSource,
                                                onLongClickSource = ::openSourceGroupWheel,
                                            )
                                        }
                                    }
                                }
                                if (!managingSources && state.mode is CatalogMode.SourceScope) {
                                    AnimatedVisibility(
                                        visible = !headerCompact || hasActiveSearch,
                                        enter = if (reduceMotion) {
                                            EnterTransition.None
                                        } else {
                                            expandVertically(tween(CatalogCollapseMs, easing = GlassEase), expandFrom = Alignment.Top) +
                                                fadeIn(tween(CatalogCollapseMs, easing = GlassEase))
                                        },
                                        exit = if (reduceMotion) {
                                            ExitTransition.None
                                        } else {
                                            shrinkVertically(tween(CatalogCollapseMs, easing = GlassEase), shrinkTowards = Alignment.Top) +
                                                fadeOut(tween(CatalogCollapseMs / 2, easing = GlassEase))
                                        },
                                    ) {
                                        Column(Modifier.fillMaxWidth()) {
                                            SourceScopeToolbar(
                                                state = state,
                                                onOpenFilters = viewModel::openFilterSheet,
                                                resultCount = resultRules.count,
                                                onRemoveActiveFilter = viewModel::removeActiveFilter,
                                                onResetAllFilters = ::clearScopeFilters,
                                                onSelectSortMode = viewModel::setBrowseMode,
                                                onSelectFilterSort = viewModel::selectFilterSort,
                                                onSwitchLanguage = viewModel::switchGroupLanguage,
                                                onCycleViewLayout = {
                                                    val next = when (state.viewLayout) {
                                                        SourceViewLayout.GRID_3 -> SourceViewLayout.GRID_2
                                                        SourceViewLayout.GRID_2 -> SourceViewLayout.DETAILED_LIST
                                                        SourceViewLayout.DETAILED_LIST -> SourceViewLayout.LIST
                                                        SourceViewLayout.LIST -> SourceViewLayout.GRID_3
                                                    }
                                                    viewModel.setViewLayout(next)
                                                },
                                                onClearSearch = {
                                                    focusManager.clearFocus()
                                                    keyboard?.hide()
                                                    viewModel.clearSearch()
                                                },
                                                onSearchOtherSources = {
                                                    focusManager.clearFocus()
                                                    keyboard?.hide()
                                                    viewModel.submitGlobalSearch(state.searchQuery)
                                                },
                                            )
                                        }
                                    }
                                }
                                if (managingSources && sourcePane.showsSources) {
                                    SourceActiveFilterChips(
                                        filter = sourceFilter,
                                        showingExcluded = state.showingExcludedGroups,
                                        includeContent = true,
                                        onUpdate = { viewModel.updateSourceFilter(it) },
                                    )
                                    if (sourcesEditing && state.allGroups.isNotEmpty()) {
                                        SourceBulkBar(
                                            selected = sourcesSelectedVisible.size,
                                            onSelectAll = { sourcesSelected = sourceVisibleIds },
                                            onClear = { sourcesSelected = emptySet() },
                                            onActions = { sourcesShowBulk = true },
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
    wheel.state?.let { w ->
        RadialMenu(state = w, dragSelect = wheel.dragSelect, onDismiss = wheel::dismiss)
    }
    }
    when (val sheet = state.activeSheet) {
        CatalogSheet.None -> Unit
        CatalogSheet.SourcesManager -> Unit
        CatalogSheet.SourceFilters -> SourceScopeFilterSheet(
            draftFilters = draftFilters,
            draftVersion = state.draftVersion,
            draftEpoch = state.draftEpoch,
            filtersLoading = state.filtersLoading,
            templates = state.filterTemplates,
            onDraftChanged = viewModel::onDraftFilterChanged,
            onResetDraft = viewModel::resetDraftFilters,
            onReloadDraft = viewModel::reloadDraftFilters,
            libraryRule = libraryRule,
            coverRule = coverRule,
            onApply = { library, covers ->
                libraryRule = library
                coverRule = covers
                if (draftFilters.isEmpty()) viewModel.closeSheet() else viewModel.applyDraftFilters()
            },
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
    }

    if (showDataSaverQuick) {
        val ds by app.yomu.core.network.DataSaver.state.collectAsStateWithLifecycle()
        val traffic by app.yomu.core.network.TrafficMeter.stats.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { app.yomu.core.network.TrafficMeter.refresh() }
        app.yomu.core.ui.components.DataSaverQuickDialog(
            mode = ds.mode.name,
            preset = ds.preset.name,
            sessionBytes = traffic.sessionTotal,
            onSelectMode = viewModel::setDataSaverMode,
            onSelectPreset = viewModel::applyDataSaverPreset,
            onDismiss = { showDataSaverQuick = false },
        )
    }
    if (showSourcesGuide) {
        SourcesGuideSheet(
            onDismiss = { showSourcesGuide = false },
            onPickFolder = { pickFolder.launch(null) },
            onOpenOpds = { onConnect(null, ConnectionMethod.OPDS) },
            onOpenAudiobookshelf = { onConnect(null, ConnectionMethod.AUDIOBOOKSHELF) },
            onOpenAudio = { onConnect(null, ConnectionMethod.AUDIO_LINK) },
            onOpenRepositories = { tools = "repositories" },
            onOpenAvailable = { sourcePane = SourcePane.ADD },
        )
    }

    if (showAllGenres) {
        val global = state.searchScope == CatalogSearchScope.GLOBAL
        val sources = state.searchScope == CatalogSearchScope.SOURCES
        var type by remember { mutableStateOf(searchContentFilter) }
        var hide by remember { mutableStateOf(hideLibrary) }
        var covers by remember { mutableStateOf(coversOnly) }
        var sort by remember { mutableStateOf(alphabetical) }
        var strict by remember { mutableStateOf(strictTags) }
        val presets by viewModel.searchPresets.collectAsStateWithLifecycle(initialValue = emptyList())
        val hideAdult = !state.allowAdultSearch
        val infos by viewModel.searchSources.collectAsStateWithLifecycle()
        var tagSnapshot by remember(type, searchLanguages, global, hideAdult) {
            mutableStateOf(SearchTagSnapshot())
        }
        LaunchedEffect(type, searchLanguages, global, hideAdult) {
            if (global) {
                viewModel.observeSuggestedTags(type, searchLanguages, hideAdult)
                    .collect { tagSnapshot = it }
            } else {
                tagSnapshot = SearchTagSnapshot()
            }
        }
        val extraLabels = remember(
            global,
            globalResults,
            infos,
            sourceHubSections,
            heroSlides,
            freshReleases,
            localKnownGenres,
            type,
            hideAdult,
        ) {
            if (global) {
                buildList {
                    val eligible = infos.filter { type.accepts(it.content) && type.pins.accepts(it.pinned) }.associateBy { it.id }
                    fun addTags(labels: List<String>, adult: Boolean) {
                        labels.forEach { add(SearchTagItem(it, adult = adult)) }
                    }
                    globalResults.forEach { row ->
                        val info = eligible[row.sourceId] ?: return@forEach
                        row.items.forEach { addTags(it.genres, info.isNsfw) }
                    }
                    sourceHubSections.forEach { sec ->
                        val info = sec.source
                        if ((!hideAdult || !info.isNsfw) &&
                            type.accepts(info.content) &&
                            type.pins.accepts(info.pinned)
                        ) {
                            sec.items.forEach { addTags(it.genres, info.isNsfw) }
                        }
                    }
                    heroSlides.forEach { slide ->
                        val info = slide.source
                        if ((!hideAdult || !info.isNsfw) &&
                            type.accepts(info.content) &&
                            type.pins.accepts(info.pinned)
                        ) {
                            addTags(slide.item.genres, info.isNsfw)
                            slide.enrichment?.genres?.let { addTags(it, info.isNsfw) }
                        }
                    }
                    freshReleases.forEach { slide ->
                        val info = slide.source
                        if ((!hideAdult || !info.isNsfw) &&
                            type.accepts(info.content) &&
                            type.pins.accepts(info.pinned)
                        ) {
                            addTags(slide.item.genres, info.isNsfw)
                            slide.enrichment?.genres?.let { addTags(it, info.isNsfw) }
                        }
                    }
                }
            } else {
                localKnownGenres
            }
        }
        CatalogFiltersSheet(
            startWithOptions = openOptions,
            selected = state.searchGenres,
            hideAdult = hideAdult,
            concealAdult = state.hideNsfwInFeed && conceal,
            tagItems = tagSnapshot.tags + extraLabels,
            tagsLoading = global && tagSnapshot.loading,
            favorites = favoriteTags,
            onFavorite = viewModel.tagFavorites::toggle,
            tagsLayout = searchTagsLayout,
            onSelectTagsLayout = viewModel::setSearchTagsLayout,
            showGenres = !sources,
            showOptions = global || sources,
            presets = if (global && !state.isIncognito) presets else emptyList(),
            allowPresets = global && !state.isIncognito,
            onSave = { name, keys ->
                viewModel.saveSearchPreset(CatalogSearchPreset(
                    name = name, tags = keys, format = type.included.singleOrNull()?.name,
                    formats = type.included.mapTo(mutableSetOf()) { it.name },
                    excludedFormats = type.excluded.mapTo(mutableSetOf()) { it.name },
                    pinned = type.pins == SearchRule.ON, unpinnedOnly = type.pins == SearchRule.INVERSE,
                    hideLibrary = hide == SearchRule.ON, libraryOnly = hide == SearchRule.INVERSE,
                    withCover = covers == SearchRule.ON, withoutCover = covers == SearchRule.INVERSE,
                    alphabetical = sort == SearchRule.ON, descending = sort == SearchRule.INVERSE, strictTags = strict,
                ))
            },
            onLoad = { preset ->
                type = SearchFormats.from(preset)
                hide = SearchRule.of(preset.hideLibrary, preset.libraryOnly)
                covers = SearchRule.of(preset.withCover, preset.withoutCover)
                sort = SearchRule.of(preset.alphabetical, preset.descending)
                strict = preset.strictTags
            },
            onDelete = viewModel::deleteSearchPreset,
            optionCount = (if (global || sources) type.count else 0) +
                (if (global) CatalogResultFilters(hide, covers, sort, strict).count else 0),
            onClear = {
                type = SearchFormats()
                hide = SearchRule.OFF
                covers = SearchRule.OFF
                sort = SearchRule.OFF
                strict = false
            },
            onDismiss = { showAllGenres = false },
            onApply = { genres ->
                showAllGenres = false
                if (!sources) viewModel.setSearchGenres(genres)
                if (global || sources) {
                    viewModel.setSearchContentFilter(type)
                }
                if (global) {
                    hideLibrary = hide
                    coversOnly = covers
                    alphabetical = sort
                    strictTags = strict
                    if (genres != submittedGlobalGenres || state.searchQuery.trim() != submittedGlobalQuery) {
                        viewModel.submitGlobalSearch()
                    }
                }
            },
            options = {
                SearchTypeOptions(type) { type = it }
                SearchGroup(R.string.search_sources_group) {
                    SearchRuleTabs(R.string.search_pin_group, R.string.catalog_all, R.string.catalog_search_pinned_only,
                        R.string.search_unpinned, type.pins) { type = type.copy(pins = it) }
                    if (global) SearchLanguages(languagesSummary(searchLanguages)) { showSearchLanguages = true }
                }
                if (global) {
                    SearchGroup(R.string.search_results_group) {
                        StrictTagOption(strict) { strict = it }
                        SearchRuleTabs(R.string.search_library_group, R.string.catalog_all, R.string.search_hide, R.string.search_only, hide) { hide = it }
                        SearchRuleTabs(R.string.search_cover_group, R.string.catalog_all, R.string.search_with, R.string.search_without, covers) { covers = it }
                        SearchRuleTabs(R.string.search_sort_group, R.string.search_default, R.string.search_az, R.string.search_za, sort) { sort = it }
                    }
                }
            },
        )
    }
    if (showSearchLanguages) {
        SourceLanguagesSheet(
            all = allSearchLanguages,
            counts = searchLanguageCounts,
            selected = searchLanguages,
            onToggle = viewModel::toggleLanguage,
            onAll = viewModel::clearLanguages,
            onDefault = viewModel::defaultLanguages,
            onDismiss = { showSearchLanguages = false },
        )
    }
}

@Composable
private fun EmptyOnlineLibraryBanner(
    onOpenSources: () -> Unit,
    onOpenLibrary: () -> Unit,
) {
    YomuCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = yomuCardBorder(),
                ) {
                    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.CollectionsBookmark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.catalog_online_empty_banner_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.catalog_online_empty_banner_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                GlassButton(accent = true, onClick = onOpenSources) {
                    Text(stringResource(R.string.catalog_tab_sources))
                }
                YomuSecondaryButton(onClick = onOpenLibrary) {
                    Text(stringResource(R.string.catalog_tab_library))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DiscoverOmnisearchBody(
    query: String,
    submittedGlobalQuery: String,
    selectedGenres: Set<String>,
    submittedGlobalGenres: Set<String>,
    scope: CatalogSearchScope,
    topInset: androidx.compose.ui.unit.Dp,
    recentQueries: List<String>,
    instantSources: List<GroupedSource>,
    instantLocalTitles: List<CatalogEntry>,
    globalResults: List<GlobalSearchResult>,
    sourceGroups: List<GroupedSource>,
    historyResults: List<HistoryEntry>,
    libraryResults: List<CatalogEntry>,
    onSubmitGlobalSearch: () -> Unit,
    onCancelGlobalSearch: () -> Unit,
    onRemoveHistory: (String) -> Unit,
    onPickHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenSourceById: (Long) -> Unit,
    onOpenGroup: (GroupedSource) -> Unit,
    onOpenGlobalItem: (Long, SItem) -> Unit,
    onLongClickGlobalItem: (Long, String, SItem) -> Unit,
    onRetryGlobalSource: (Long) -> Unit,
    onReadChapter: (Long) -> Unit,
    onLongClickContinue: (HistoryEntry) -> Unit,
    onOpenTitle: (Long) -> Unit,
    onLongClickLibraryEntry: (CatalogEntry) -> Unit,
    onLongClickSource: (GroupedSource) -> Unit,
) {
    val clean = query.trim()
    val hasSearchCriteria = clean.isNotEmpty() || selectedGenres.isNotEmpty()
    val isSubmittedCurrent = submittedGlobalQuery == clean && submittedGlobalGenres == selectedGenres
    TabCrossfade(scope.ordinal) { pane ->
        when (CatalogSearchScope.entries[pane]) {
            CatalogSearchScope.GLOBAL -> {
            var showOtherSources by rememberSaveable(submittedGlobalQuery, submittedGlobalGenres.sorted().joinToString(",")) {
                mutableStateOf(false)
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = topInset + Dimens.s, bottom = navBarBottomPadding(Dimens.xl)),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                if (!hasSearchCriteria) {
                    if (recentQueries.isEmpty()) {
                        item("hint") {
                            Text(
                                stringResource(R.string.catalog_search_prompt),
                                Modifier.padding(Dimens.l),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    queryHistory(recentQueries, onPickHistory, onRemoveHistory, onClearHistory)
                } else {
                    val loadingCount = globalResults.count { it.loading }
                    val finishedCount = globalResults.size - loadingCount
                    if (isSubmittedCurrent && loadingCount > 0) {
                        item(key = "search-progress") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = Dimens.l)
                                    .glassFinish(GlassFinishRole.Search, CircleShape, GlassBackdrop.AlreadyBlurred)
                                    .padding(start = Dimens.l, end = Dimens.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                            ) {
                                YomuCircularProgress(
                                    progress = finishedCount.toFloat() / globalResults.size.coerceAtLeast(1),
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                                )
                                Text(
                                    stringResource(R.string.catalog_search_progress, finishedCount, globalResults.size),
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                GlassIconButton(onClick = onCancelGlobalSearch) {
                                    Icon(Icons.Filled.Stop, stringResource(R.string.catalog_search_cancel), Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                    if (instantSources.isNotEmpty()) {
                        item(key = "instant-sources-hdr") {
                            YomuSectionHeader(title = stringResource(R.string.catalog_tab_sources))
                        }
                        item(key = "instant-sources") {
                            LazyRow(
                                state = rememberSaveable(instantSources.first().groupKey, saver = LazyListState.Saver) { LazyListState() },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = Dimens.l),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                            ) {
                                items(instantSources, key = { "inst-${it.groupKey}" }) { group ->
                                    GlassPill(
                                        onClick = { onOpenGroup(group) },
                                        onLongClick = { onLongClickSource(group) },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, top = 6.dp, end = Dimens.m, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            SourceIcon(group.active, size = 20.dp)
                                            Text(group.title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (instantLocalTitles.isNotEmpty()) {
                        item(key = "instant-lib") {
                            YomuSectionHeader(
                                title = stringResource(R.string.catalog_search_library_section),
                                count = instantLocalTitles.size,
                            )
                            LazyRow(
                                state = rememberSaveable(instantLocalTitles.first().id, saver = LazyListState.Saver) { LazyListState() },
                                contentPadding = PaddingValues(horizontal = Dimens.l),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                            ) {
                                items(instantLocalTitles, key = { it.id }) { entry ->
                                    YomuCompactCard(Modifier.width(244.dp).combinedClickable(
                                        onClick = { onOpenTitle(entry.id) },
                                        onLongClick = { onLongClickLibraryEntry(entry) },
                                    )) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(Dimens.s),
                                            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            CoverImage(
                                                entry.coverUrl, entry.title,
                                                Modifier.size(width = 38.dp, height = 56.dp).clip(RoundedCornerShape(8.dp)),
                                                contentScale = ContentScale.Crop,
                                            )
                                            Column(Modifier.weight(1f)) {
                                                Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                entry.author?.let {
                                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!isSubmittedCurrent) {
                        item(key = "global-submit-cta") {
                            YomuCard(
                                onClick = onSubmitGlobalSearch,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                border = null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Dimens.l, vertical = Dimens.s),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = Dimens.touch)
                                        .padding(horizontal = Dimens.l, vertical = Dimens.m),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                                ) {
                                    Icon(ActionIcons.Search, contentDescription = null)
                                    Text(
                                        text = if (clean.isNotEmpty()) {
                                            stringResource(R.string.catalog_search_run_global, clean)
                                        } else {
                                            stringResource(R.string.catalog_search_run_global_genres)
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Icon(ActionIcons.ChevronRight, contentDescription = null)
                                }
                            }
                        }
                        queryHistory(
                            recentQueries.filter { it.contains(clean, ignoreCase = true) },
                            onPickHistory, onRemoveHistory, onClearHistory,
                        )
                    } else {
                        val matchedRows = globalResults.filter { it.items.isNotEmpty() }
                        val emptyOrErrorRows = globalResults.filter { !it.loading && it.items.isEmpty() }

                        if (globalResults.isEmpty()) {
                            item(key = "no-sources") {
                                EmptyState(title = stringResource(R.string.sources_empty), modifier = Modifier.fillParentMaxWidth())
                            }
                        }

                        items(matchedRows, key = { "gs-${it.sourceId}" }) { row ->
                            Column(Modifier.fillMaxWidth().padding(vertical = Dimens.xs)) {
                                YomuSectionHeader(
                                    title = row.sourceName,
                                    count = row.items.size,
                                    actionLabel = stringResource(R.string.catalog_all),
                                    onAction = { onOpenSourceById(row.sourceId) },
                                )
                                LazyRow(
                                    state = rememberSaveable(row.items.firstOrNull()?.url, saver = LazyListState.Saver) { LazyListState() },
                                    contentPadding = PaddingValues(horizontal = Dimens.l),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                                ) {
                                    items(row.items, key = { "${row.sourceId}:${it.url}" }) { item ->
                                        Box(Modifier.width(112.dp)) {
                                            BookGridItem(
                                                title = item.title,
                                                subtitle = item.author,
                                                cover = item.thumbnailUrl,
                                                progress = 0f,
                                                onClick = { onOpenGlobalItem(row.sourceId, item) },
                                                onLongClick = { onLongClickGlobalItem(row.sourceId, row.sourceName, item) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (loadingCount == 0 && matchedRows.isEmpty() && globalResults.isNotEmpty()) {
                            item(key = "no-global-matches") {
                                EmptyState(
                                    title = stringResource(R.string.catalog_search_no_matches_global),
                                    icon = ActionIcons.Search,
                                    modifier = Modifier.fillParentMaxWidth(),
                                )
                            }
                        }

                        if (emptyOrErrorRows.isNotEmpty()) {
                            item(key = "other-sources-footer") {
                                YomuCompactCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Dimens.l, vertical = Dimens.xs),
                                ) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = Dimens.touch)
                                                .clickable { showOtherSources = !showOtherSources }
                                                .padding(horizontal = Dimens.m, vertical = Dimens.s),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.catalog_search_other_empty_failed, emptyOrErrorRows.size),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f),
                                            )
                                            ExpandChevronIcon(
                                                expanded = showOtherSources,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (showOtherSources) {
                                            emptyOrErrorRows.forEach { row ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = Dimens.m, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.xs),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(row.sourceName, style = MaterialTheme.typography.titleSmall)
                                                        Text(
                                                            text = row.error?.let { errorMessage(it) } ?: stringResource(R.string.browse_nothing),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = if (row.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                    if (row.error != null) {
                                                        var retryTrigger by remember { mutableIntStateOf(0) }
                                                        GlassIconButton(onClick = { retryTrigger++; onRetryGlobalSource(row.sourceId) }) {
                                                            RefreshSpinIcon(spinning = false, trigger = retryTrigger, contentDescription = stringResource(CoreR.string.retry))
                                                        }
                                                    }
                                                    GlassIconButton(onClick = { onOpenSourceById(row.sourceId) }) {
                                                        Icon(ActionIcons.ChevronRight, stringResource(R.string.global_search_open_source))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        CatalogSearchScope.SOURCES -> {
            val matching = remember(sourceGroups, clean) {
                if (clean.isEmpty()) sourceGroups
                else sourceGroups.filter { g ->
                    g.matchesSourceQuery(clean)
                }
            }
            if (matching.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.sources_not_found, clean),
                    icon = ActionIcons.Search,
                    modifier = Modifier.fillMaxSize().padding(top = topInset),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = topInset + Dimens.s, bottom = navBarBottomPadding(Dimens.xl)),
                ) {
                    items(matching, key = { it.groupKey }) { group ->
                        YomuListItem(
                                                        leadingContent = { SourceIcon(group.active) },
                            headlineContent = { Text(group.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                    SourceContentBadge(group.active)
                                    SourceKindBadge(group.active.kind)
                                    if (group.isNsfw) {
                                        SourceBadge(
                                            stringResource(R.string.ext_nsfw),
                                            MaterialTheme.colorScheme.errorContainer,
                                            MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .padding(horizontal = Dimens.xs)
                                .clip(RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClick = { onOpenGroup(group) },
                                    onLongClick = { onLongClickSource(group) },
                                ),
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
                            Row(
                                Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.s),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    stringResource(R.string.catalog_search_history_section),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                if (recentQueries.isNotEmpty()) {
                                    YomuTextButton(onClick = onClearHistory) {
                                        Text(stringResource(R.string.search_history_clear))
                                    }
                                }
                            }
                        }
                        items(historyResults, key = { "h-${it.chapter.id}-${it.readAt}" }) { entry ->
                            YomuListItem(
                                                                leadingContent = {
                                    CoverImage(
                                        entry.coverUrl,
                                        entry.entryTitle,
                                        Modifier.size(width = 36.dp, height = 50.dp).clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                },
                                headlineContent = { Text(entry.entryTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text(entry.chapter.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .padding(horizontal = Dimens.xs)
                                    .clip(RoundedCornerShape(16.dp))
                                    .combinedClickable(
                                        onClick = { onReadChapter(entry.chapter.id) },
                                        onLongClick = { onLongClickContinue(entry) },
                                    ),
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
                            YomuListItem(
                                                                leadingContent = {
                                    CoverImage(
                                        entry.coverUrl,
                                        entry.title,
                                        Modifier.size(width = 36.dp, height = 50.dp).clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Crop,
                                    )
                                },
                                headlineContent = { Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = entry.author?.let { a -> { Text(a, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                                modifier = Modifier
                                    .padding(horizontal = Dimens.xs)
                                    .clip(RoundedCornerShape(16.dp))
                                    .combinedClickable(
                                        onClick = { onOpenTitle(entry.id) },
                                        onLongClick = { onLongClickLibraryEntry(entry) },
                                    ),
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
internal fun CatalogFilterButton(count: Int, onClick: () -> Unit) {
    val config = LocalConfiguration.current
    val compact = config.screenWidthDp < 390 || config.fontScale > 1.15f
    val label = stringResource(R.string.source_filters)
    val semantics = Modifier.semantics {
        contentDescription = label
        if (count > 0) stateDescription = count.toString()
    }
    var tapCount by remember { mutableStateOf(0) }
    val click = { tapCount += 1; onClick() }
    val lines: @Composable () -> Unit = {
        FilterAdjustIcon(
            active = count > 0,
            trigger = tapCount,
            modifier = Modifier.size(22.dp),
        )
    }
    if (compact) {
        CountedIcon(count) {
            GlassIconButton(onClick = click, modifier = semantics) { lines() }
        }
        return
    }
    var previous by remember { mutableStateOf(count) }
    if (count > 0 && count != previous) previous = count
    val expansion = animateFloatAsState(
        if (count > 0) 1f else 0f, motionSpec(tween(260, easing = YomuMotion.IconEase)), label = "applied-filters",
    )
    if (count == 0 && expansion.value == 0f) {
        GlassIconButton(onClick = click, modifier = semantics) { lines() }
        return
    }
    GlassPill(
        onClick = click, selected = count > 0,
        modifier = semantics.height(48.dp).width(48.dp + 32.dp * expansion.value),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            lines()
            if (expansion.value > 0f) {
                if (previous > 99) {
                    Text(
                        "99+",
                        modifier = Modifier.clearAndSetSemantics {}.graphicsLayer {
                            alpha = ((expansion.value - .55f) / .45f).coerceIn(0f, 1f)
                        }.padding(start = 4.dp),
                        style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    )
                } else {
                    AnimatedCounter(
                        count = previous,
                        modifier = Modifier.clearAndSetSemantics {}.graphicsLayer {
                            alpha = ((expansion.value - .55f) / .45f).coerceIn(0f, 1f)
                        }.padding(start = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

private fun CatalogSearchScope.labelRes(): Int = when (this) {
    CatalogSearchScope.GLOBAL -> R.string.catalog_search_scope_global
    CatalogSearchScope.SOURCES -> R.string.catalog_search_scope_sources
    CatalogSearchScope.HISTORY_LIBRARY -> R.string.catalog_search_scope_history
}

@Composable
private fun CatalogCompactTopBar(
    collapsed: Boolean,
    hintModifier: Modifier,
    query: String,
    placeholder: String,
    searchActive: Boolean,
    launchSearch: Boolean,
    searchFocusRequester: androidx.compose.ui.focus.FocusRequester,
    showFilterButton: Boolean,
    filterCount: Int,
    onFilterClick: () -> Unit,
    isIncognito: Boolean,
    showMenu: Boolean,
    onToggleMenu: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onFocusSearch: () -> Unit,
    onSubmitSearch: () -> Unit,
    onClearQuery: () -> Unit,
    onCloseSearch: () -> Unit,
    onToggleIncognito: () -> Unit,
    onOpenDataSaver: () -> Unit = {},
    onOpenLibrary: () -> Unit,
    onOpenDownloads: () -> Unit,
    onPickLocalFolder: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenUpdates: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenUpdatesPlan: () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = Dimens.m, top = 2.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        if (collapsed) {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                GlassIconButton(onClick = onFocusSearch) {
                    Icon(ActionIcons.Search, placeholder)
                }
            }
        } else Surface(
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier
                .weight(1f)
                .glassBarControl()
                .then(if (launchSearch) Modifier.clickable(onClick = onFocusSearch) else Modifier)
                .heightIn(min = 40.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = ActionIcons.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        AnimatedContent(
                            targetState = placeholder,
                            transitionSpec = {
                                if (reduceMotion) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    fadeIn(tween(180, easing = GlassEase)) togetherWith fadeOut(tween(120, easing = GlassEase))
                                }
                            },
                            label = "catalog-search-placeholder",
                        ) { currentPlaceholder ->
                            Text(
                                text = currentPlaceholder,
                                modifier = hintModifier,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!launchSearch) BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocusRequester)
                            .onFocusChanged { if (it.isFocused) onFocusSearch() },
                    )
                }
                if (query.isNotEmpty()) {
                    InlineFieldIconButton(
                        onClick = onClearQuery,
                        contentDescription = stringResource(CoreR.string.clear),
                        icon = Icons.AutoMirrored.Filled.Backspace,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showFilterButton,
            enter = if (reduceMotion) {
                EnterTransition.None
            } else {
                expandHorizontally(tween(260, easing = GlassEase)) +
                    fadeIn(tween(220, easing = GlassEase)) +
                    scaleIn(tween(260, easing = GlassEase), initialScale = 0.82f)
            },
            exit = if (reduceMotion) {
                ExitTransition.None
            } else {
                shrinkHorizontally(tween(220, easing = GlassEase)) +
                    fadeOut(tween(180, easing = GlassEase)) +
                    scaleOut(tween(220, easing = GlassEase), targetScale = 0.82f)
            },
        ) {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                CatalogFilterButton(filterCount, onFilterClick)
            }
        }

        val trailingMode = when {
            (searchActive || query.isNotEmpty()) -> "close"
            else -> "discover_more"
        }
        if (!searchActive && !collapsed) {
            UpdateTopBarBadge()
        }
        Box {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                AnimatedContent(
                    targetState = trailingMode,
                    transitionSpec = {
                        if (reduceMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            (fadeIn(tween(200, easing = GlassEase)) + scaleIn(tween(220, easing = GlassEase), initialScale = 0.82f)) togetherWith
                                (fadeOut(tween(140, easing = GlassEase)) + scaleOut(tween(140, easing = GlassEase), targetScale = 0.82f))
                        }
                    },
                    label = "catalog-trailing-action",
                ) { mode ->
                    when (mode) {
                        "close" -> GlassIconButton(onClick = onCloseSearch) {
                            Icon(
                                ActionIcons.Close, stringResource(CoreR.string.close), Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        else -> GlassIconButton(onClick = { onToggleMenu(true) }) {
                            MoreActionIcon(expanded = showMenu, contentDescription = stringResource(CoreR.string.more))
                        }
                    }
                }
            }
            YomuDropdownMenu(expanded = showMenu, onDismissRequest = { onToggleMenu(false) }) {
                YomuMenuItem(
                    text = stringResource(R.string.catalog_tab_history),
                    icon = Icons.Outlined.History,
                    onClick = onOpenHistory,
                )
                YomuMenuItem(
                    text = stringResource(R.string.catalog_tab_updates),
                    icon = Icons.Outlined.NewReleases,
                    onClick = onOpenUpdates,
                )
                YomuMenuItem(
                    text = stringResource(CoreR.string.incognito_mode),
                    icon = if (isIncognito) Icons.Filled.VisibilityOff else Icons.Outlined.Visibility,
                    selected = isIncognito,
                    onClick = onToggleIncognito,
                )
                val dsActive = app.yomu.core.network.DataSaver.state.collectAsStateWithLifecycle().value.active
                YomuMenuItem(
                    text = stringResource(CoreR.string.data_saver_badge),
                    icon = Icons.Outlined.DataUsage,
                    selected = dsActive,
                    onClick = onOpenDataSaver,
                )
                YomuMenuItem(
                    text = stringResource(R.string.catalog_tab_library),
                    icon = Icons.Outlined.CollectionsBookmark,
                    onClick = onOpenLibrary,
                )
                YomuMenuItem(
                    text = stringResource(R.string.catalog_downloads),
                    icon = ActionIcons.Download,
                    onClick = onOpenDownloads,
                )
                YomuMenuItem(
                    text = stringResource(R.string.catalog_local_folder),
                    icon = Icons.Filled.FolderOpen,
                    onClick = onPickLocalFolder,
                )
                YomuMenuItem(
                    text = stringResource(R.string.catalog_check_updates),
                    icon = ActionIcons.Refresh,
                    onClick = onCheckUpdates,
                )
                YomuMenuItem(
                    text = stringResource(R.string.upcoming_title),
                    icon = Icons.Outlined.Schedule,
                    onClick = onOpenUpdatesPlan,
                )
            }

        }
    }
}

@Composable
internal fun isRussianLocale(): Boolean {
    val configuration = LocalConfiguration.current
    val lang = ConfigurationCompat.getLocales(configuration)[0]?.language
        ?: java.util.Locale.getDefault().language
    return lang.equals("ru", ignoreCase = true)
}

@Composable
internal fun CatalogTabs(activeTab: CatalogTab, updates: Int, onSelectTab: (CatalogTab) -> Unit) {
    val scrollState = rememberScrollState()
    val reduce = LocalReduceMotion.current
    val overflow = scrollState.maxValue
    val tabsScrollable = overflow in 1 until Int.MAX_VALUE
    // Wait for measurement and re-align after a font, window or update-count change.
    LaunchedEffect(activeTab, overflow, reduce) {
        if (!tabsScrollable) return@LaunchedEffect
        val target = when (activeTab) {
            CatalogTab.DISCOVER -> 0
            CatalogTab.SOURCES -> overflow / 2
            CatalogTab.RECOMMENDATIONS -> overflow
        }
        if (reduce) scrollState.scrollTo(target) else scrollState.animateScrollTo(target)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .selectableGroup()
            .horizontalScroll(scrollState, enabled = tabsScrollable)
            .padding(start = Dimens.m, end = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        val tabs = CatalogTab.entries
        tabs.forEachIndexed { index, tab ->
            val selected = tab == activeTab
            val label = stringResource(
                when (tab) {
                    CatalogTab.DISCOVER -> R.string.catalog_tab_discover
                    CatalogTab.SOURCES -> R.string.catalog_tab_sources
                    CatalogTab.RECOMMENDATIONS -> R.string.catalog_tab_recommendations
                },
            )
            val cd = stringResource(R.string.catalog_tab_position_cd, label, index + 1, tabs.size)
            Box(
                Modifier
                    .heightIn(min = Dimens.touch)
                    .clip(CircleShape)
                    .selectable(selected, role = Role.Tab, onClick = { if (!selected) onSelectTab(tab) })
                    .padding(horizontal = Dimens.xs)
                    .semantics { contentDescription = cd },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    if (tab == CatalogTab.SOURCES && updates > 0) "$label · $updates" else label,
                    style = MaterialTheme.typography.titleLarge.copy(
                        shadow = androidx.compose.ui.graphics.Shadow(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.9f),
                            blurRadius = with(LocalDensity.current) { 3.dp.toPx() },
                        ),
                    ),
                    color = androidx.compose.animation.animateColorAsState(
                        if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = app.yomu.core.ui.components.motionSpec(),
                        label = "catalog-tab-ink",
                    ).value,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                )
            }
        }
    }
}
