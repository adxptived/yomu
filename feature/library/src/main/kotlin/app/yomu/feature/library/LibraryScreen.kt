package app.yomu.feature.library

import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import app.yomu.core.ui.components.rememberActionMotion
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.clipToBounds
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.UpdateTopBarBadge
import app.yomu.core.ui.components.YomuStar
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import app.yomu.core.common.TimeFormat
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.BookGridItem
import app.yomu.core.ui.components.BookListItem
import app.yomu.core.ui.components.CancelableSearchField
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.FastScroller
import app.yomu.core.ui.components.FloatingNavBarDefaults
import app.yomu.core.ui.components.GlassActionRow
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.FilterActionOverlay
import app.yomu.core.ui.components.PreferenceSwitch
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.core.ui.components.YomuRadioButton
import app.yomu.core.ui.components.YomuOptions
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassPill
import dev.chrisbanes.haze.hazeSource
import app.yomu.core.ui.components.HideNavBarWhile
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.LocalSettingsStyle
import app.yomu.core.ui.components.LocalSheetDismiss
import app.yomu.core.ui.components.OneTimeHint
import app.yomu.core.ui.components.PillTab
import app.yomu.core.ui.components.PillTabRow
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.ReadingGlyph
import app.yomu.core.ui.components.RemovableChip
import app.yomu.core.ui.components.SearchTransition
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetAction
import app.yomu.core.ui.components.SheetListCard
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetSectionHeader
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonGrid
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.SwipeAction
import app.yomu.core.ui.components.SwipeActionsBox
import app.yomu.core.ui.components.TabActionsSheet
import app.yomu.core.ui.components.TabOption
import app.yomu.core.ui.components.TabsPickerSheet
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.animateMotionFloat
import app.yomu.core.ui.components.asFastScrollTarget
import app.yomu.core.ui.components.barBackdrop
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassSelection
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.components.sharedCover
import app.yomu.core.ui.components.tabState
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.components.yomuCardBorder
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.download.DownloadSummary
import app.yomu.data.library.LibraryProjectionKey
import app.yomu.domain.library.LibraryItemKey
import app.yomu.domain.model.Book
import app.yomu.domain.model.BookCollection
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.EngineType
import app.yomu.domain.model.LibraryFilter
import app.yomu.domain.model.LibrarySort
import app.yomu.domain.model.Locator
import app.yomu.domain.model.ReadingStatus
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.io.File
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
private fun rememberCoverFile(path: String?): Any? = remember(path) { path?.let(::File) }

/**
 * The online library pane, provided by the app: the library's "Online" tab (given the snackbar host and the search
 * text) shows every title added with the heart in the catalog, with the catalog's own sort and filters. The same
 * titles also sit on a shelf in "All" and in the user's tabs.
 */
class OnlineLibrary(val pane: @Composable (SnackbarHostState, String, Dp, LazyGridState) -> Unit)

private const val TAB_ALL = "all"
private const val TAB_ONLINE = "online"

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenBook: (Book) -> Unit,
    onOpenDetails: (Book) -> Unit,
    onFindBooksOnline: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTitle: (Long) -> Unit = {},
    onReadChapter: (Long) -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    /** The connection wizard: a catalogue, a feed or a folder, explained and checked before it is saved (S01). */
    onAddSource: () -> Unit = {},
    /** The extension/source manager: install catalogs of online sources and configure them. */
    onOpenSources: () -> Unit = {},
    online: OnlineLibrary? = null,
    /** The book whose details are open in the pane beside the list (a wide window): its tile is marked. */
    highlightBookId: Long? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val items = viewModel.paged.collectAsLazyPagingItems()
    val continueItems by viewModel.continueItems.collectAsStateWithLifecycle()
    val continuePositions by viewModel.continuePositions.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val filter by viewModel.filterState.collectAsStateWithLifecycle()
    val types by viewModel.typeFilter.collectAsStateWithLifecycle()
    val showBooks by viewModel.showBooks.collectAsStateWithLifecycle()
    val activeFilters by viewModel.activeFilters.collectAsStateWithLifecycle()
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val search by viewModel.searchText.collectAsStateWithLifecycle()
    val grid by viewModel.grid.collectAsStateWithLifecycle()
    val columns by viewModel.columns.collectAsStateWithLifecycle()
    val showContinue by viewModel.showContinue.collectAsStateWithLifecycle()
    val unified by viewModel.unified.collectAsStateWithLifecycle()
    val shelfHidden by viewModel.shelfHidden.collectAsStateWithLifecycle()
    val shelfBelow by viewModel.shelfBelow.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val typedSelection by viewModel.typedSelection.collectAsStateWithLifecycle()
    val progress by viewModel.importProgress.collectAsStateWithLifecycle()
    val total by viewModel.total.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val ascending by viewModel.ascending.collectAsStateWithLifecycle()
    val onlineCount by viewModel.onlineCount.collectAsStateWithLifecycle()
    val onlineResults by viewModel.onlineResults.collectAsStateWithLifecycle()
    val onlineShown = onlineResults?.titles.orEmpty()
    // The count the "All" tab shows: the books that are visible now (a deletion pending its undo is still in the
    // database, but not on the screen) — the tab must not claim a book the list does not show.
    val visibleTotal by viewModel.visibleTotal.collectAsStateWithLifecycle()
    val tabPick by viewModel.tabPick.collectAsStateWithLifecycle()
    val incognito by viewModel.incognito.collectAsStateWithLifecycle()
    val isIncognito = LocalIncognito.current || incognito
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val audioSearch by viewModel.audioSearch.collectAsStateWithLifecycle()
    val importReport by viewModel.importReport.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    var searching by rememberSaveable { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    // A search field that appears without the keyboard looks like nothing happened.
    // Back leaves the search instead of the library, as in the settings search.
    BackHandler(enabled = searching) {
        searching = false
        viewModel.setSearch("")
    }
    var showImport by rememberSaveable { mutableStateOf(false) }
    var showAudioLink by rememberSaveable { mutableStateOf(false) }
    var showSaveShelf by rememberSaveable { mutableStateOf(false) }
    var showDisplay by rememberSaveable { mutableStateOf(false) }
    var showMenu by rememberSaveable { mutableStateOf(false) }
    var newTab by remember { mutableStateOf(false) }
    var tabActions by remember { mutableStateOf<BookCollection?>(null) }
    var bulkSelect by remember { mutableStateOf(false) }
    var ratingRequest by remember { mutableStateOf<Set<Long>?>(null) }
    var ratingTitle by remember { mutableStateOf("") }
    var ratingCurrent by remember { mutableStateOf(0) }
    var statusBook by remember { mutableStateOf<Book?>(null) }
    // The long-press wheel controller handles press capture and drag-steering on PointerEventPass.Initial.
    val wheel = rememberRadialWheelController()
    var bulkStatus by remember { mutableStateOf(false) }
    var bulkMenu by remember { mutableStateOf(false) }
    var tagDialog by remember { mutableStateOf<Set<Long>?>(null) }
    var swipeDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var swipeDeleteTitle by rememberSaveable { mutableStateOf("") }
    var deleteFilesDialog by remember { mutableStateOf<Set<Long>?>(null) }
    // The "Online" tab: every title added with the heart in the catalog.
    var onlineTab by rememberSaveable { mutableStateOf(false) }
    val inOnline = online != null && onlineTab
    val onlineShownTab = online != null && (onlineCount > 0 || onlineTab)
    val onlineTotal = onlineCount.coerceAtLeast(0)
    // Labels of the wheel are resolved here, once: the actions are built inside gesture callbacks.
    val wheelListen = stringResource(R.string.details_listen)
    val wheelRead = stringResource(R.string.library_read_book)
    val wheelContinue = stringResource(R.string.details_continue)
    val wheelOpen = stringResource(R.string.library_open_title)
    val wheelDetails = stringResource(R.string.library_details)
    val wheelRate = stringResource(R.string.library_action_rate)
    val wheelFavorite = stringResource(R.string.details_favorite)
    val wheelFavoriteShort = stringResource(R.string.library_favorite_short)
    val wheelUnfavorite = stringResource(R.string.details_unfavorite)
    val wheelUnfavoriteShort = stringResource(R.string.library_unfavorite_short)
    val wheelStatus = stringResource(R.string.library_status)
    val wheelSelect = stringResource(R.string.library_select_mode)
    val wheelSelectShort = stringResource(R.string.library_select_action)
    val wheelTabs = stringResource(R.string.library_tabs_action)
    val wheelTabsShort = stringResource(R.string.library_tabs_short)
    val wheelRemove = stringResource(R.string.library_remove_book)
    val wheelRemoveShort = stringResource(R.string.library_remove_short)

    fun wheelActions(book: Book): List<RadialAction> = listOf(
        if (book.format.isAudio) RadialAction(Icons.Default.Headphones, wheelListen, shortLabel = wheelListen) { onOpenBook(book) }
        else RadialAction(ReadingGlyph, wheelRead, shortLabel = wheelRead) { onOpenBook(book) },
        RadialAction(Icons.Outlined.Info, wheelDetails, shortLabel = wheelDetails) { onOpenDetails(book) },
        RadialAction(YomuStar, wheelRate, shortLabel = wheelRate) {
            ratingTitle = book.title
            ratingCurrent = book.rating
            ratingRequest = setOf(book.id)
        },
        RadialAction(
            if (book.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            if (book.favorite) wheelUnfavorite else wheelFavorite,
            shortLabel = if (book.favorite) wheelUnfavoriteShort else wheelFavoriteShort,
        ) { viewModel.setFavorite(setOf(book.id), !book.favorite) },
        RadialAction(Icons.Outlined.CheckCircle, wheelStatus, shortLabel = wheelStatus) { statusBook = book },
        RadialAction(Icons.Outlined.Checklist, wheelSelect, shortLabel = wheelSelectShort) {
            haptic.perform()
            bulkSelect = true
            viewModel.toggleSelect(book.id)
        },
        RadialAction(ActionIcons.Delete, wheelRemove, destructive = true, shortLabel = wheelRemoveShort) {
            haptic.confirm()
            viewModel.requestDelete(setOf(book.id))
        },
    )

    fun onlineWheelActions(entry: CatalogEntry, canContinue: Boolean = false): List<RadialAction> = buildList {
        if (canContinue) {
            add(
                RadialAction(Icons.Default.PlayArrow, wheelContinue, shortLabel = wheelContinue) {
                    viewModel.continueOnline(entry.id)
                },
            )
        }
        add(
            RadialAction(Icons.Outlined.Info, wheelOpen, shortLabel = wheelOpen) {
                onOpenTitle(entry.id)
            },
        )
        add(
            RadialAction(Icons.Default.Bookmarks, wheelTabs, shortLabel = wheelTabsShort) {
                viewModel.pickTabsForOnline(entry.id, entry.title)
            },
        )
        add(
            RadialAction(Icons.Outlined.Checklist, wheelSelect, shortLabel = wheelSelectShort) {
                haptic.perform()
                bulkSelect = true
                viewModel.toggleSelectOnline(entry.id)
            },
        )
        add(
            RadialAction(ActionIcons.Delete, wheelRemove, destructive = true, shortLabel = wheelRemoveShort) {
                haptic.confirm()
                viewModel.removeOnline(entry.id)
            },
        )
    }

    fun openWheel(book: Book) {
        haptic.perform()
        wheel.open(wheelActions(book), book.title)
    }

    fun openOnlineWheel(entry: CatalogEntry, canContinue: Boolean = false) {
        haptic.perform()
        wheel.open(onlineWheelActions(entry, canContinue), entry.title)
    }

    val openDocs =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { viewModel.import(it) }
    val openFolderBook =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(viewModel::importFolderAsBook) }
    val openScanFolder =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(viewModel::addScanFolder) }

    var importedSummary by remember { mutableStateOf<String?>(null) }
    val strImported = stringResource(R.string.library_import_result)
    val strFailed = stringResource(R.string.library_import_failed)
    val strUndo = stringResource(CoreR.string.undo)
    val currentInOnline by rememberUpdatedState(inOnline)
    LaunchedEffect(Unit) {
        viewModel.events.collect { e ->
            when (e) {
                is LibraryEvent.Imported -> {
                    val msg = if (e.added == 0 && e.duplicates == 0 && e.failed > 0) {
                        strFailed.format(e.firstError?.let { errorMessage(context, it) } ?: "")
                    } else {
                        strImported.format(e.added, e.duplicates, e.failed)
                    }
                    if (e.added > 0 && e.failed == 0) {
                        importedSummary = msg
                    } else {
                        importedSummary = null
                        scope.launch { snackbar.showSnackbar(msg, withDismissAction = true) }
                    }
                }
                // A partial bulk result names both numbers: the user must not read "done" over a half-finished set.
                is LibraryEvent.BulkPartial -> scope.launch {
                    snackbar.showSnackbar(resources.getString(R.string.library_bulk_partial, e.succeeded, e.succeeded + e.failed + e.unsupported))
                }
                is LibraryEvent.Message -> if (!(currentInOnline && e.text == R.string.library_no_scan_folders)) {
                    scope.launch { snackbar.showSnackbar(resources.getString(e.text)) }
                }
                is LibraryEvent.OpenBook -> onOpenBook(e.book)
                is LibraryEvent.ReadChapter -> onReadChapter(e.chapterId)
                is LibraryEvent.OpenTitle -> onOpenTitle(e.itemId)
            }
        }
    }
    LaunchedEffect(progress.running) {
        if (progress.running) importedSummary = null
    }
    LaunchedEffect(importedSummary) {
        if (importedSummary != null) {
            kotlinx.coroutines.delay(4000)
            importedSummary = null
        }
    }
    // Deletions are owned by the ViewModel: if the screen was left while the undo prompt was showing, the prompt
    // comes back instead of the deletion silently completing (or silently waiting forever).
    LaunchedEffect(viewModel) {
        viewModel.pendingDeletions.collectLatest { pending ->
            if (pending.isEmpty()) return@collectLatest
            // The prompt waits for an answer (Undo or the ✕): a timeout used to commit the deletion after ten
            // seconds, so an Undo tapped a moment too late deleted the book for good with no warning.
            val r = snackbar.showSnackbar(
                resources.getQuantityString(R.plurals.library_deleted, pending.size, pending.size),
                actionLabel = strUndo, withDismissAction = true, duration = SnackbarDuration.Indefinite,
            )
            if (r == SnackbarResult.ActionPerformed) viewModel.undoDelete(pending) else viewModel.commitDelete(pending)
        }
    }

    val selecting = bulkSelect || selection.isNotEmpty() || typedSelection.isActive
    val selectionCount = typedSelection.count
    val selectionPhase = animateFloatAsState(
        if (selecting) 1f else 0f, motionSpec(tween(if (selecting) 240 else 150, easing = GlassEase)),
        label = "library-bulk",
    )
    val exitSelection: () -> Unit = { bulkSelect = false; viewModel.clearSelection() }
    BackHandler(enabled = selecting) { exitSelection() }
    val filtered = search.isNotBlank() || activeFilters > 0
    val booksLoading = items.loadState.refresh is LoadState.Loading && items.itemCount == 0
    val noBooksAtAll = total == 0
    val onlineLoaded = onlineCount >= 0
    val inTab = filter.collectionId != null
    // "From the catalog": shown as a horizontal shelf when local books exist; when empty or hidden, online titles
    // stay in the main grid once so there is never a duplicate section and every title beyond 30 remains reachable.
    val shelfShown = !unified && !inOnline && !inTab && !filtered && !selecting && !noBooksAtAll && onlineShown.isNotEmpty() && !shelfHidden
    val shelf = shelfShown && !shelfBelow
    val shelfBottom = shelfShown && shelfBelow
    val onlineTiles = if (inOnline || shelfShown) emptyList() else onlineShown
    val bookCount = if (showBooks) items.itemCount else 0
    // During debounce Paging can still present the previous query, even when it was complete.
    val previousPage = remember(search, filter, types) { items.itemSnapshotList }
    val results = onlineResults
    val states = items.loadState
    val localReady = !showBooks || (items.itemSnapshotList !== previousPage &&
        states.refresh is LoadState.NotLoading && states.prepend.endOfPaginationReached &&
        states.append.endOfPaginationReached)
    val resultCount = if (!inOnline && search.isNotBlank() && localReady &&
        results?.search == search && results.filter == filter && results.types == types
    ) bookCount + results.titles.size else null
    // "All" without books: a compact card offers the import instead of the full-screen empty state.
    val noBooksCard = !inOnline && !inTab && !filtered && total == 0 && onlineLoaded && onlineCount > 0
    val fullEmpty = !inOnline && !inTab && !filtered && total == 0 && onlineLoaded && onlineCount == 0
    // Decoupled loading: show local books immediately once Paging has data; keep loading for online-only or empty pending states.
    val loading = (booksLoading && showBooks) ||
        (!showBooks && !onlineLoaded) ||
        (bookCount == 0 && (total < 0 || !onlineLoaded))
    val emptyResults = bookCount == 0 && onlineLoaded && onlineTiles.isEmpty() && !shelf && !noBooksCard
    val drawBehindTopBar = !selecting && (inOnline || (!loading && !fullEmpty && !emptyResults))
    val toolbarBackdrop = rememberHazeState()
    val onlineGrid = rememberLazyGridState()
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val continueRow = showContinue && !isIncognito && !inTab && !filtered && !selecting && continueItems.isNotEmpty()
    val reduce = LocalReduceMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val refreshState = rememberPullToRefreshState()
    // The actions for the selected books take the place of the floating navigation bar.
    HideNavBarWhile(selecting)

    Scaffold(
        modifier = Modifier.radialHost(wheel, enabled = !selecting),
        contentWindowInsets = topLevelContentInsets(),
        topBar = {
            val backdrop = if (drawBehindTopBar) {
                Modifier.barBackdrop(toolbarBackdrop).pointerInput(Unit) {
                    // The toolbar owns touches in its gaps as well as on its controls.
                    awaitPointerEventScope { while (true) awaitPointerEvent() }
                }
            } else {
                Modifier.background(MaterialTheme.colorScheme.background)
            }
            Column(Modifier.fillMaxWidth().then(backdrop)) {
                AnimatedContent(
                    targetState = selecting,
                    contentAlignment = Alignment.TopStart,
                    transitionSpec = {
                        if (reduce) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            (fadeIn(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase)) togetherWith
                                fadeOut(tween(YomuMotion.CONTENT_EXIT_MS, easing = GlassEase)))
                                .using(SizeTransform(clip = false) { _, _ -> tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase) })
                        }
                    },
                    label = "library-top-bar",
                ) { isSelecting ->
                    val barModifier = if (isSelecting == selecting) Modifier else Modifier.clearAndSetSemantics {}
                    if (isSelecting) {
                        TopAppBar(
                            modifier = barModifier,
                            colors = glassTopBarColors(),
                            // Local books and online entries are counted together: they share one selection.
                            title = {
                                Box(Modifier.widthIn(min = 64.dp).clipToBounds().graphicsLayer {
                                    alpha = selectionPhase.value
                                    translationX = -8.dp.toPx() * (1f - alpha)
                                }) {
                                    TopBarTitle(pluralStringResource(R.plurals.library_selected, selectionCount, selectionCount))
                                }
                            },
                            navigationIcon = {
                                GlassIconButton(onClick = exitSelection) { Icon(ActionIcons.Close, stringResource(CoreR.string.close)) }
                            },
                            actions = {
                                Row(Modifier.graphicsLayer {
                                    alpha = ((selectionPhase.value - .35f) / .65f).coerceIn(0f, 1f)
                                }) {
                                GlassIconButton(onClick = { ratingCurrent = 0; ratingTitle = ""; ratingRequest = selection }) {
                                    Icon(YomuStar, stringResource(R.string.library_action_rate))
                                }
                                GlassIconButton(onClick = { haptic.confirm(); viewModel.requestDelete(selection) }) {
                                    Icon(ActionIcons.Delete, stringResource(R.string.library_remove_book))
                                }
                                GlassIconButton(onClick = { viewModel.openBatchEdit(selection) }) { Icon(ActionIcons.Edit, stringResource(R.string.library_edit_metadata)) }
                                GlassIconButton(onClick = { haptic.tick(); viewModel.selectAll() }) { Icon(Icons.Default.SelectAll, stringResource(CoreR.string.select_all)) }
                                }
                            },
                        )
                    } else {
                        Column(barModifier.fillMaxWidth().statusBarsPadding().padding(top = Dimens.xs)) {
                            SearchTransition(searching, searchFocus) { active ->
                                if (active) {
                                    val recentLibrarySearches by viewModel.recentSearches.collectAsStateWithLifecycle()
                                    Column {
                                        CancelableSearchField(
                                            modifier = Modifier.padding(start = Dimens.l, end = Dimens.m),
                                            query = search,
                                            onQueryChange = viewModel::setSearch,
                                            placeholder = stringResource(R.string.library_search_hint),
                                            focusRequester = searchFocus,
                                            glass = if (drawBehindTopBar) GlassBackdrop.AlreadyBlurred else GlassBackdrop.Solid,
                                            onCancel = {
                                                if (search.isNotBlank()) viewModel.recordSearch(search)
                                                searching = false
                                                viewModel.setSearch("")
                                            },
                                        )
                                        if (search.isBlank() && recentLibrarySearches.isNotEmpty()) {
                                            androidx.compose.foundation.layout.FlowRow(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = Dimens.l, vertical = Dimens.xxs),
                                                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                                            ) {
                                                recentLibrarySearches.take(6).forEach { term ->
                                                    app.yomu.core.ui.components.YomuAssistChip(
                                                        onClick = { viewModel.setSearch(term) },
                                                        label = { Text(term, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                    )
                                                }
                                                app.yomu.core.ui.components.YomuAssistChip(
                                                    onClick = viewModel::clearRecentSearches,
                                                    label = { Text(stringResource(CoreR.string.clear)) },
                                                )
                                            }
                                        }
                                    }
                                } else LibraryHeader(
                                    onDisplay = if (inOnline) null else ({ showDisplay = true }),
                                    activeFilters = activeFilters,
                                    onSearch = { searching = true },
                                    downloads = viewModel.downloadSummary,
                                    onDownloads = onOpenDownloads,
                                ) {
                                    Box {
                                        GlassIconButton(onClick = { showMenu = true }) { Icon(ActionIcons.More, stringResource(CoreR.string.more)) }
                                        YomuDropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                            YomuMenuItem(
                                                text = stringResource(R.string.library_import),
                                                icon = Icons.Default.LibraryAdd,
                                                onClick = { showMenu = false; showImport = true },
                                            )
                                            YomuMenuItem(
                                                text = stringResource(R.string.library_sources),
                                                icon = Icons.Default.TravelExplore,
                                                onClick = { showMenu = false; onOpenSources() },
                                            )
                                            HorizontalDivider()
                                            YomuMenuItem(
                                                text = stringResource(R.string.library_select_mode),
                                                icon = Icons.Outlined.Checklist,
                                                onClick = { showMenu = false; haptic.tick(); bulkSelect = true },
                                            )
                                            YomuMenuItem(
                                                text = stringResource(R.string.library_downloads),
                                                icon = ActionIcons.Download,
                                                onClick = { showMenu = false; onOpenDownloads() },
                                            )
                                            YomuMenuItem(
                                                text = stringResource(R.string.library_new_collection),
                                                icon = Icons.Default.CreateNewFolder,
                                                onClick = { showMenu = false; newTab = true },
                                            )
                                            YomuMenuItem(
                                                text = stringResource(R.string.library_rescan),
                                                icon = ActionIcons.Refresh,
                                                onClick = { showMenu = false; viewModel.rescan() },
                                            )
                                            HorizontalDivider()
                                            YomuMenuItem(
                                                text = stringResource(CoreR.string.incognito_mode),
                                                icon = Icons.Outlined.VisibilityOff,
                                                selected = incognito,
                                                onClick = { showMenu = false; viewModel.setIncognito(!incognito) },
                                            )
                                            YomuMenuItem(
                                                text = stringResource(CoreR.string.settings),
                                                icon = Icons.Default.Settings,
                                                onClick = { showMenu = false; onOpenSettings() },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                val selectedKey = when {
                    inOnline -> TAB_ONLINE
                    else -> filter.collectionId?.toString() ?: TAB_ALL
                }
                val allTabLabel = stringResource(R.string.library_all)
                val onlineTabLabel = stringResource(R.string.library_online)
                val newCollectionLabel = stringResource(R.string.library_new_collection)
                val tabs = remember(visibleTotal, onlineCount, onlineShownTab, onlineTotal, collections, allTabLabel, onlineTabLabel) {
                    buildList {
                        // Shelf totals are independent of the search, type and current tab.
                        val allCount = if (visibleTotal < 0 || onlineCount < 0) null else visibleTotal + onlineCount
                        add(PillTab(TAB_ALL, allTabLabel, allCount))
                        if (onlineShownTab) add(PillTab(TAB_ONLINE, onlineTabLabel, onlineTotal, Icons.Outlined.Public))
                        collections.forEach { add(PillTab(it.id.toString(), it.name, it.count)) }
                    }
                }
                val onSelectTab: (String) -> Unit = remember(viewModel) {
                    { key ->
                        when (key) {
                            TAB_ALL -> { onlineTab = false; viewModel.setCollection(null) }
                            TAB_ONLINE -> { bulkSelect = false; viewModel.clearSelection(); onlineTab = true }
                            else -> { onlineTab = false; viewModel.setCollection(key.toLong()) }
                        }
                    }
                }
                val onLongPressTab: (String) -> Unit = remember(collections) {
                    { key -> key.toLongOrNull()?.let { id -> tabActions = collections.firstOrNull { it.id == id } } }
                }
                val onAddTab: () -> Unit = remember { { newTab = true } }
                val pillTabModifier = remember { Modifier.padding(bottom = Dimens.xs).libraryTabEdges() }
                PillTabRow(
                    tabs = tabs,
                    selected = selectedKey,
                    onSelect = onSelectTab,
                    onLongPress = onLongPressTab,
                    addLabel = newCollectionLabel,
                    onAdd = onAddTab,
                    modifier = pillTabModifier,
                )
                ExpandVisibility(searching && !selecting) {
                    LibrarySearchTools(
                        query = search,
                        resultCount = resultCount,
                        onInsertToken = { token ->
                            val next = when {
                                search.isBlank() -> token
                                search.endsWith(" ") || search.endsWith("(") -> search + token
                                else -> "$search $token"
                            }
                            viewModel.setSearch(next)
                        },
                    )
                }
                ExpandVisibility(!inOnline && !selecting && activeFilters > 0) {
                    ActiveFilters(filter, types, viewModel)
                }
                if (!inOnline && !selecting && !searching) {
                    if (shelves.isNotEmpty() || activeFilters > 0 || search.isNotBlank()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = Dimens.l),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                        ) {
                            items(shelves, key = { it.id }) { shelf ->
                                ShelfChip(
                                    name = shelf.name,
                                    removeLabel = stringResource(R.string.library_shelf_delete),
                                    onApply = { onlineTab = false; viewModel.applyShelf(shelf) },
                                    onRemove = { viewModel.deleteShelf(shelf.id) },
                                )
                            }
                            item(key = "save-shelf") {
                                ShelfChip(
                                    name = stringResource(R.string.library_save_shelf),
                                    removeLabel = stringResource(R.string.library_save_shelf),
                                    onApply = { showSaveShelf = true },
                                    onRemove = null,
                                )
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().animateContentSize(motionSpec(tween(360)))) {
                    if (progress.running) {
                        LinearProgressIndicator(
                            progress = { if (progress.total == 0) 0f else progress.done.toFloat() / progress.total },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            stringResource(R.string.library_importing, progress.done, progress.total, progress.current.orEmpty()),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                            maxLines = 1,
                        )
                    } else importedSummary?.let { summary ->
                        Text(
                            summary, style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs)
                                .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                        )
                    }
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(
                selecting,
                enter = if (reduce) {
                    EnterTransition.None
                } else {
                    slideInVertically(tween(YomuMotion.NAV_BAR_ENTER_MS, easing = YomuMotion.EmphasizedDecelerate)) { it } +
                        fadeIn(tween(200, easing = GlassEase))
                },
                exit = if (reduce) {
                    ExitTransition.None
                } else {
                    slideOutVertically(tween(YomuMotion.NAV_BAR_EXIT_MS, easing = YomuMotion.EmphasizedAccelerate)) { it } +
                        fadeOut(tween(150, easing = GlassEase))
                },
            ) {
                // Three signed actions instead of seven icons: what changes the selection most often stays in front,
                // the rarer ones (favorite, tag, metadata, both kinds of deletion) live in "More".
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = Dimens.l, vertical = Dimens.m),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.widthIn(max = FloatingNavBarDefaults.maxWidth).fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .glassFinish(GlassFinishRole.Dock, CircleShape, GlassBackdrop.Capture(toolbarBackdrop))
                                .padding(horizontal = Dimens.s, vertical = Dimens.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BulkActionLabeled(Icons.Default.Bookmarks, stringResource(R.string.library_to_collection), Modifier.weight(1f)) {
                                viewModel.pickTabsForBooks(selection)
                            }
                            BulkActionLabeled(Icons.Default.DoneAll, stringResource(R.string.library_status), Modifier.weight(1f)) { bulkStatus = true }
                            Box(Modifier.weight(1f)) {
                                BulkActionLabeled(ActionIcons.More, stringResource(CoreR.string.more), Modifier.fillMaxWidth()) { bulkMenu = true }
                                YomuDropdownMenu(expanded = bulkMenu, onDismissRequest = { bulkMenu = false }) {
                                    YomuMenuItem(
                                        text = stringResource(R.string.library_add_favorite),
                                        icon = YomuStar,
                                        onClick = { bulkMenu = false; viewModel.setFavorite(selection, true) },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.library_add_tag),
                                        icon = Icons.AutoMirrored.Filled.Label,
                                        onClick = { bulkMenu = false; tagDialog = selection },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.library_edit_metadata),
                                        icon = ActionIcons.Edit,
                                        onClick = { bulkMenu = false; viewModel.openBatchEdit(selection) },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.library_action_rate),
                                        icon = YomuStar,
                                        onClick = { bulkMenu = false; ratingCurrent = 0; ratingTitle = ""; ratingRequest = selection },
                                    )
                                    HorizontalDivider()
                                    YomuMenuItem(
                                        text = stringResource(R.string.library_remove_book),
                                        icon = ActionIcons.Delete,
                                        destructive = true,
                                        onClick = { bulkMenu = false; viewModel.requestDelete(selection) },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.library_delete_files),
                                        icon = Icons.Default.DeleteForever,
                                        destructive = true,
                                        onClick = { bulkMenu = false; deleteFilesDialog = selection },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { YomuSnackbarHost(snackbar) },
    ) { padding ->
        val topInset = if (drawBehindTopBar) padding.calculateTopPadding() else 0.dp
        TopLevelBody(padding, Modifier.fillMaxSize(), drawBehindTopBar = drawBehindTopBar) {
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { if (!selecting) viewModel.refresh() },
                state = refreshState,
                modifier = Modifier.fillMaxSize().then(if (drawBehindTopBar || selecting) Modifier.hazeSource(toolbarBackdrop) else Modifier),
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = refreshState,
                        isRefreshing = refreshing,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = topInset),
                    )
                },
            ) {
                val emptyPane = Modifier.fillMaxSize().padding(bottom = navBarBottomPadding())
                AnimatedContent(
                    targetState = inOnline,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        if (reduce) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn(tween(YomuMotion.TAB_FADE_MS, easing = YomuMotion.ScreenEase)) togetherWith
                                fadeOut(tween(YomuMotion.TAB_FADE_MS, easing = YomuMotion.ScreenEase))
                        }
                    },
                    label = "library-pane-switch",
                ) { paneOnline ->
                    val paneModifier = if (paneOnline == inOnline) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxSize().clearAndSetSemantics {}.pointerInput(paneOnline) {
                            awaitPointerEventScope {
                                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                            }
                        }
                    }
                    Box(paneModifier) {
                        when {
                            paneOnline && online != null -> online.pane(snackbar, search, topInset, onlineGrid)
                            loading -> if (grid) SkeletonGrid() else SkeletonList()
                            fullEmpty -> EmptyState(
                                title = stringResource(R.string.library_empty_title),
                                modifier = emptyPane.verticalScroll(rememberScrollState()),
                                message = stringResource(R.string.library_empty_text),
                                icon = Icons.Outlined.AutoStories,
                                // Both ways the text promises are visible: importing and the catalog.
                                actionLabel = stringResource(R.string.library_import),
                                onAction = { showImport = true },
                                secondaryActionLabel = stringResource(R.string.library_find_online),
                                onSecondaryAction = onFindBooksOnline,
                            )
                            emptyResults -> when {
                                filtered -> EmptyState(
                                    title = stringResource(R.string.library_nothing_found),
                                    modifier = emptyPane.verticalScroll(rememberScrollState()),
                                    icon = ActionIcons.Search,
                                    actionLabel = stringResource(
                                        when {
                                            search.isBlank() -> R.string.library_clear_filters
                                            activeFilters == 0 -> R.string.library_clear_search
                                            else -> R.string.library_clear_search_filters
                                        },
                                    ),
                                    onAction = {
                                        viewModel.setSearch("")
                                        if (activeFilters > 0) viewModel.clearFilters()
                                    },
                                )
                                else -> EmptyState(
                                    title = stringResource(R.string.library_tab_empty_title),
                                    modifier = emptyPane.verticalScroll(rememberScrollState()),
                                    message = stringResource(R.string.library_tab_empty_text),
                                    icon = Icons.Outlined.Bookmarks,
                                    actionLabel = stringResource(R.string.library_tab_add_books),
                                    onAction = {
                                        viewModel.setCollection(null)
                                        if (total > 0) bulkSelect = true else showImport = true
                                    },
                                )
                            }
                            else -> {
                                LibraryGrid(
                                    gridState = gridState,
                                    listState = listState,
                                    books = items,
                                    showBooks = showBooks,
                                    // Newest-first inserts otherwise keep restarting placement animations.
                                    batchImport = progress.running && progress.total > 1,
                                    grid = grid,
                                    columns = columns,
                                    topInset = topInset,
                                    selection = selection,
                                    selectionMode = selecting,
                                    highlightBookId = highlightBookId,
                                    onlineSelection = remember(typedSelection) {
                                        typedSelection.keys.filterIsInstance<LibraryItemKey.OnlineEntry>().mapTo(mutableSetOf()) { it.id }
                                    },
                                    onlineTiles = onlineTiles,
                                    header = {
                                        if (continueRow) {
                                            ContinueReading(
                                                items = continueItems,
                                                positions = continuePositions,
                                                onOpenBook = onOpenBook,
                                                onContinueTitle = viewModel::continueOnline,
                                                onLongClickBook = ::openWheel,
                                                onLongClickOnline = { openOnlineWheel(it, canContinue = true) },
                                            )
                                        }
                                        if (shelf) {
                                            OnlineShelf(
                                                onlineShown, onlineTotal, onOpenTitle, onLongPress = { openOnlineWheel(it) }, onShowAll = { onlineTab = true },
                                                below = false,
                                                onHide = { viewModel.setShelfHidden(true); viewModel.message(R.string.library_shelf_hidden) },
                                                onMove = { viewModel.setShelfBelow(true) },
                                            )
                                        }
                                        if (noBooksCard) NoBooksCard(onImport = { showImport = true })
                                    },
                                    footer = {
                                        if (shelfBottom) {
                                            OnlineShelf(
                                                onlineShown, onlineTotal, onOpenTitle, onLongPress = { openOnlineWheel(it) }, onShowAll = { onlineTab = true },
                                                below = true,
                                                onHide = { viewModel.setShelfHidden(true); viewModel.message(R.string.library_shelf_hidden) },
                                                onMove = { viewModel.setShelfBelow(false) },
                                            )
                                        }
                                    },
                                    sectionLabels = !unified && (onlineTiles.isNotEmpty() || shelfShown) && bookCount > 0,
                                    // While selecting, an online tile toggles its own key: the same controller serves local
                                    // books and online entries, so both can be selected at once.
                                    onOpenTitle = { id -> if (selecting) { haptic.tick(); viewModel.toggleSelectOnline(id) } else onOpenTitle(id) },
                                    onOnlineLongPress = { entry ->
                                        if (selecting) {
                                            haptic.tick()
                                            viewModel.toggleSelectOnline(entry.id)
                                        } else {
                                            openOnlineWheel(entry)
                                        }
                                    },
                                    // A tile tap opens the card, like the online tiles: the reader is reached by the explicit
                                    // read action (the wheel, the card's main button or a swipe), so one tap never starts
                                    // reading a book the user only meant to look at.
                                    onClick = { book -> if (selecting) { haptic.tick(); viewModel.toggleSelect(book.id) } else onOpenDetails(book) },
                                    onLongClick = { book ->
                                        if (selecting) {
                                            onOpenDetails(book)
                                        } else {
                                            openWheel(book)
                                        }
                                    },
                                    onInfoClick = { book -> if (selecting) { haptic.tick(); viewModel.toggleSelect(book.id) } else onOpenDetails(book) },
                                    onDetails = onOpenDetails,
                                    sort = sort,
                                    swipeEnabled = !selecting,
                                    onToggleRead = { book ->
                                        haptic.confirm()
                                        viewModel.setStatus(setOf(book.id), if (book.status == ReadingStatus.FINISHED) ReadingStatus.NEW else ReadingStatus.FINISHED)
                                    },
                                    onRemove = { book ->
                                        swipeDeleteTitle = book.title
                                        swipeDeleteId = book.id
                                    },
                                )
                            }
                        }
                    }
                }
                if (bookCount > 0 && !selecting && !inOnline) {
                    OneTimeHint(
                        "library_select", stringResource(R.string.hint_library_select),
                        Modifier.align(Alignment.BottomCenter).padding(bottom = navBarBottomPadding(64.dp)).widthIn(max = 480.dp),
                    )
                }
                // The multi-select gesture is explained where it is first used, not in the general hint.
                if (selecting && selection.isNotEmpty()) {
                    OneTimeHint(
                        "library_selection", stringResource(R.string.hint_library_selection),
                        Modifier.align(Alignment.BottomCenter).padding(bottom = navBarBottomPadding(64.dp)).widthIn(max = 480.dp),
                        after = "library_select",
                    )
                }
            }
        }
    }

    if (showImport) {
        YomuSheet(onDismiss = { showImport = false }) {
            val dismissImport = LocalSheetDismiss.current ?: { showImport = false }
            CompositionLocalProvider(LocalSettingsStyle provides true) {
                SheetTitle(
                    text = stringResource(R.string.library_import),
                    subtitle = stringResource(R.string.library_import_subtitle),
                    trailing = {
                        GlassIconButton(onClick = dismissImport) {
                            Icon(ActionIcons.Close, stringResource(CoreR.string.close))
                        }
                    },
                )
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = Dimens.s),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    SheetSectionHeader(stringResource(R.string.library_import_device), Modifier.padding(top = Dimens.xs))
                    SettingsGroup {
                        SheetAction(
                            icon = Icons.Default.UploadFile,
                            label = stringResource(R.string.library_import_files_title),
                            subtitle = stringResource(R.string.library_import_files_desc),
                            showChevron = true,
                        ) {
                            showImport = false
                            openDocs.launch(arrayOf("*/*"))
                        }
                        SheetRowDivider()
                        SheetAction(
                            icon = Icons.Default.FolderOpen,
                            label = stringResource(R.string.library_import_folder_book_title),
                            subtitle = stringResource(R.string.library_import_folder_book_desc),
                            showChevron = true,
                        ) {
                            showImport = false
                            openFolderBook.launch(null)
                        }
                        SheetRowDivider()
                        SheetAction(
                            icon = Icons.Default.LibraryAdd,
                            label = stringResource(R.string.library_import_scan_folder_title),
                            subtitle = stringResource(R.string.library_import_scan_folder_desc),
                            showChevron = true,
                        ) {
                            showImport = false
                            openScanFolder.launch(null)
                        }
                        SheetRowDivider()
                        SheetAction(
                            icon = Icons.Default.Headphones,
                            label = stringResource(R.string.library_audio_link),
                            subtitle = stringResource(R.string.library_import_audio_link_desc),
                            showChevron = true,
                        ) {
                            showImport = false
                            showAudioLink = true
                        }
                    }
                    SheetSectionHeader(stringResource(R.string.library_import_online), Modifier.padding(top = Dimens.s))
                    SettingsGroup {
                        SheetAction(
                            icon = ActionIcons.Add,
                            label = stringResource(R.string.library_add_source),
                            subtitle = stringResource(R.string.library_import_add_source_desc),
                            showChevron = true,
                        ) {
                            showImport = false
                            onAddSource()
                        }
                        SheetRowDivider()
                        SheetAction(
                            icon = Icons.Default.TravelExplore,
                            label = stringResource(R.string.library_find_online),
                            subtitle = stringResource(R.string.library_import_find_online_desc),
                            showChevron = true,
                        ) {
                            showImport = false
                            onFindBooksOnline()
                        }
                    }
                }
            }
        }
    }
    if (showAudioLink) {
        TextInputDialog(
            title = stringResource(R.string.library_audio_link),
            label = stringResource(R.string.library_audio_link_hint),
            onConfirm = { viewModel.addAudioLink(it) },
            onDismiss = { showAudioLink = false },
        )
    }
    if (showSaveShelf) {
        TextInputDialog(
            title = stringResource(R.string.library_shelf_title),
            label = stringResource(R.string.library_shelf_name),
            onConfirm = { viewModel.saveShelf(it); showSaveShelf = false },
            onDismiss = { showSaveShelf = false },
        )
    }
    // The batch report stays available after a restart: the files that failed are named, and the ones whose cause can
    // change are offered for a retry that imports only them.
    var showReport by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(importReport?.id) { if (importReport != null) showReport = true }
    if (showReport && importReport != null) {
        ImportReportSheet(
            report = importReport!!,
            onRetry = viewModel::retryFailedImport,
            onChooseAgain = { showReport = false; openDocs.launch(arrayOf("*/*")) },
            onOpenBook = { id -> showReport = false; viewModel.dismissImportReport(); onOpenTitle(id) },
            onDismiss = { showReport = false; viewModel.dismissImportReport() },
        )
    }
    audioSearch?.let { state ->
        AudioSearchSheet(
            state = state,
            onPick = viewModel::addYouTubeResult,
            onRetry = { viewModel.searchYouTube(state.query) },
            onDismiss = viewModel::closeAudioSearch,
        )
    }
    if (showDisplay) {
        DisplaySheet(
            viewModel = viewModel,
            sort = sort,
            ascending = ascending,
            grid = grid,
            columns = columns,
            activeFilters = activeFilters,
            onDismiss = { showDisplay = false },
        )
    }
    tabPick?.let { pick ->
        val subtitle = pick.title ?: pluralStringResource(R.plurals.library_selected, pick.size, pick.size)
        TabsPickerSheet(
            title = stringResource(R.string.library_tabs_title),
            subtitle = subtitle,
            tabs = collections.map { TabOption(it.id, it.name, tabState(pick.counts[it.id] ?: 0, pick.size)) },
            onToggle = viewModel::togglePickTab,
            onCreate = viewModel::createTabInPick,
            onDismiss = viewModel::closeTabPick,
        )
    }
    if (newTab) {
        TextInputDialog(
            title = stringResource(R.string.library_new_collection),
            label = stringResource(R.string.library_collection_name),
            onConfirm = { viewModel.createCollection(it) },
            onDismiss = { newTab = false },
        )
    }
    tabActions?.let { t ->
        val index = collections.indexOfFirst { it.id == t.id }
        TabActionsSheet(
            name = t.name,
            canMoveLeft = index > 0,
            canMoveRight = index in 0 until collections.lastIndex,
            onRename = { viewModel.renameCollection(t.id, it) },
            onMove = { viewModel.moveCollection(t.id, it) },
            onDelete = { viewModel.deleteCollection(t.id) },
            onDismiss = { tabActions = null },
        )
    }
    wheel.state?.let { w ->
        // The long-press wheel: a game-wheel ring under the finger, or (in the old style) one tap per action.
        RadialMenu(state = w, dragSelect = wheel.dragSelect, onDismiss = wheel::dismiss)
    }
    ratingRequest?.let { ids ->
        RatingDialog(
            title = ratingTitle.ifBlank { pluralStringResource(R.plurals.library_selected, ids.size, ids.size) },
            current = ratingCurrent,
            onRate = { viewModel.setRating(ids, it); ratingRequest = null },
            onDismiss = { ratingRequest = null },
        )
    }
    statusBook?.let { book ->
        YomuSheet(onDismiss = { statusBook = null }) {
            val dismissStatus = LocalSheetDismiss.current ?: { statusBook = null }
            CompositionLocalProvider(LocalSettingsStyle provides true) {
                SheetTitle(
                    text = stringResource(R.string.library_status),
                    subtitle = book.title,
                    trailing = {
                        GlassIconButton(onClick = dismissStatus) {
                            Icon(ActionIcons.Close, stringResource(CoreR.string.close))
                        }
                    },
                )
                SettingsGroup {
                    ReadingStatus.entries.forEachIndexed { index, s ->
                        if (index > 0) SheetRowDivider()
                        val current = book.status == s
                        PreferenceItem(
                            title = stringResource(s.label()),
                            icon = s.statusIcon(),
                            onClick = {
                                viewModel.setStatus(setOf(book.id), s)
                                statusBook = null
                            },
                            trailing = { YomuRadioButton(current, onClick = null) },
                        )
                    }
                }
            }
        }
    }
    if (bulkStatus) {
        YomuSheet(onDismiss = { bulkStatus = false }) {
            val dismissBulk = LocalSheetDismiss.current ?: { bulkStatus = false }
            CompositionLocalProvider(LocalSettingsStyle provides true) {
                SheetTitle(
                    text = stringResource(R.string.library_status),
                    subtitle = pluralStringResource(R.plurals.library_selected, selection.size, selection.size),
                    trailing = {
                        GlassIconButton(onClick = dismissBulk) {
                            Icon(ActionIcons.Close, stringResource(CoreR.string.close))
                        }
                    },
                )
                SettingsGroup {
                    ReadingStatus.entries.forEachIndexed { index, s ->
                        if (index > 0) SheetRowDivider()
                        SheetAction(s.statusIcon(), stringResource(s.label()), showChevron = true) {
                            viewModel.setStatus(selection, s)
                            bulkStatus = false
                        }
                    }
                }
            }
        }
    }
    val batch by viewModel.batch.collectAsStateWithLifecycle()
    batch?.let { list ->
        BatchMetadataDialog(books = list, onDismiss = viewModel::closeBatchEdit, onApply = viewModel::applyBatchEdit)
    }
    tagDialog?.let { ids ->
        TextInputDialog(
            title = stringResource(R.string.library_add_tag),
            label = stringResource(R.string.library_tag),
            onConfirm = { viewModel.addTag(ids, it) },
            onDismiss = { tagDialog = null },
        )
    }
    swipeDeleteId?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.details_delete_title),
            text = swipeDeleteTitle,
            confirmLabel = stringResource(R.string.library_remove_book),
            onConfirm = { haptic.confirm(); viewModel.requestDelete(setOf(id)) },
            onDismiss = { swipeDeleteId = null },
            destructive = true,
        )
    }
    deleteFilesDialog?.let { ids ->
        ConfirmDialog(
            title = stringResource(R.string.library_delete_files),
            text = stringResource(R.string.library_delete_files_text),
            confirmLabel = stringResource(CoreR.string.delete),
            onConfirm = { haptic.confirm(); viewModel.commitDelete(ids, deleteFiles = true) },
            onDismiss = { deleteFilesDialog = null },
            destructive = true,
        )
    }
}

@Composable
private fun LibrarySearchTools(
    query: String,
    resultCount: Int?,
    onInsertToken: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Dimens.l, vertical = Dimens.xs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (resultCount != null) {
                Text(stringResource(R.string.library_matches, resultCount), style = MaterialTheme.typography.labelMedium)
            }
            SEARCH_QUICK_TOKENS.forEach { token ->
                GlassPill(onClick = { onInsertToken(token) }) {
                    Text(
                        text = token,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = Dimens.m, vertical = Dimens.xs),
                    )
                }
            }
        }
        if (query.isNotBlank()) LibrarySearchHint()
    }
}

private val SEARCH_QUICK_TOKENS = listOf("genre:", "author:", "source:", "unread>0", "-tag")

@Composable
private fun LibrarySearchHint() {
    Text(
        stringResource(R.string.library_search_syntax_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
    )
}

// The fade fits inside the row's end padding, so only tabs crossing the viewport edge fade.
private fun Modifier.libraryTabEdges(): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val edge = (Dimens.l.toPx() / size.width.coerceAtLeast(1f)).coerceAtMost(0.5f)
            val mask = Brush.horizontalGradient(
                0f to Color.Transparent, edge to Color.Black,
                (1f - edge) to Color.Black, 1f to Color.Transparent,
            )
            onDrawWithContent {
                drawContent()
                drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }

@Composable
private fun LibraryHeader(
    onDisplay: (() -> Unit)?,
    activeFilters: Int,
    onSearch: () -> Unit,
    downloads: StateFlow<DownloadSummary>,
    onDownloads: () -> Unit,
    menu: @Composable () -> Unit,
) {
    // Collected here, not in the screen: the progress changes every second and used to recompose the whole library.
    val summary by downloads.collectAsStateWithLifecycle()
    Column {
        Row(
            Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.library_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            UpdateTopBarBadge()
            if (summary.visible) DownloadsButton(summary, onDownloads)
            if (onDisplay != null) {
                BadgedBox(badge = { if (activeFilters > 0) Badge() }) {
                    val adjust = rememberActionMotion()
                    GlassIconButton(onClick = { adjust.play(); onDisplay() }) {
                        val ink = LocalContentColor.current
                        val description = stringResource(R.string.library_view_options)
                        Canvas(Modifier.size(24.dp).semantics { contentDescription = description }) {
                            val u = size.width / 24f
                            repeat(2) { row ->
                                val y = (7.5f + 9f * row) * u
                                val x = (8.5f + 7f * row + (1 - 2 * row) * 3f * adjust.progress) * u
                                drawLine(ink, Offset(3f * u, y), Offset(x - 2.5f * u, y), 1.8f * u, StrokeCap.Round)
                                drawCircle(ink, 2.5f * u, Offset(x, y), style = Stroke(1.8f * u))
                                drawLine(ink, Offset(x + 2.5f * u, y), Offset(21f * u, y), 1.8f * u, StrokeCap.Round)
                            }
                        }
                    }
                }
            }
            GlassIconButton(onClick = onSearch) { Icon(ActionIcons.Search, stringResource(CoreR.string.search)) }
            menu()
        }
        // A thin strip stays visible under the title while data is flowing, also when the button is out of sight.
        if (summary.active) {
            val fraction = summary.fraction?.let { animatedFraction(it) }
            if (fraction != null) {
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(2.dp))
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
            }
        }
    }
}

@Composable
private fun animatedFraction(target: Float): Float = animateMotionFloat(target, label = "downloads").value

/** Progress ring around a download icon with the number of items left; red with a warning icon when only failures remain. */
@Composable
private fun DownloadsButton(s: DownloadSummary, onClick: () -> Unit) {
    val failedOnly = !s.active && s.remaining == 0
    val count = if (s.remaining > 0) s.remaining else s.failed
    val label = if (s.remaining > 0) pluralStringResource(R.plurals.library_downloads_left, s.remaining, s.remaining) else stringResource(R.string.library_downloads_failed)
    val content = if (failedOnly) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Box {
        GlassIconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
            Box(contentAlignment = Alignment.Center) {
                if (s.active) {
                    val ring = Modifier.size(30.dp)
                    val fraction = s.fraction?.let { animatedFraction(it) }
                    if (fraction != null) {
                        CircularProgressIndicator(progress = { fraction }, modifier = ring, strokeWidth = 2.dp, trackColor = content.copy(alpha = 0.18f))
                    } else {
                        CircularProgressIndicator(modifier = ring, strokeWidth = 2.dp, trackColor = content.copy(alpha = 0.18f))
                    }
                }
                Icon(if (failedOnly) Icons.Outlined.ErrorOutline else ActionIcons.Download, null, Modifier.size(20.dp), tint = content)
            }
        }
        Badge(Modifier.align(Alignment.TopEnd)) { Text(if (count > 99) "99+" else count.toString()) }
    }
}

/**
 * The single entry to display options: filters, sorting, the view and the grid columns.
 *
 * The chosen sort shows its direction (an arrow) and, tapped again, flips it; the view and the columns stay visible so
 * options can be compared without reopening the sheet. Nothing here closes the sheet but "Filter" (which opens the
 * filter sheet) and the ✕ — before, sort rows closed the sheet and the view toggle did not.
 */
@Composable
private fun DisplaySheet(
    viewModel: LibraryViewModel,
    sort: LibrarySort,
    ascending: Boolean,
    grid: Boolean,
    columns: Int,
    activeFilters: Int,
    onDismiss: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(0) }
    val reduce = LocalReduceMotion.current
    val unified by viewModel.unified.collectAsStateWithLifecycle()
    val shelfHidden by viewModel.shelfHidden.collectAsStateWithLifecycle()
    val showContinue by viewModel.showContinue.collectAsStateWithLifecycle()
    val filter by viewModel.filterState.collectAsStateWithLifecycle()
    YomuSheet(onDismiss = onDismiss) {
        val dismiss = LocalSheetDismiss.current ?: onDismiss
        CompositionLocalProvider(LocalSettingsStyle provides true) {
            SheetTitle(
                text = stringResource(R.string.library_layout),
                subtitle = stringResource(R.string.library_layout_subtitle),
                trailing = {
                    GlassIconButton(onClick = dismiss) {
                        Icon(ActionIcons.Close, stringResource(CoreR.string.close))
                    }
                },
            )
            val filters = stringResource(R.string.library_filter)
            YomuOptions(
                labels = listOf(
                    stringResource(R.string.library_view),
                    stringResource(R.string.library_sort),
                    if (activeFilters > 0) "$filters · $activeFilters" else filters,
                ),
                selectedIndex = page,
                onSelect = { page = it },
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                glass = true,
            )
            FilterActionOverlay(
                modifier = Modifier.weight(1f, fill = false),
                action = { backdrop ->
                    if (activeFilters > 0) {
                        GlassActionRow(
                            secondary = {
                                GlassButton(onClick = viewModel::clearFilters, backdrop = backdrop) {
                                    Text(stringResource(R.string.library_reset_all))
                                }
                            },
                            primary = {
                                GlassButton(onClick = dismiss, accent = true, backdrop = backdrop) {
                                    Text(stringResource(CoreR.string.done))
                                }
                            },
                        )
                    } else {
                        GlassButton(onClick = dismiss, accent = true, backdrop = backdrop, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(CoreR.string.done))
                        }
                    }
                },
            ) { bottomInset, backdrop ->
                AnimatedContent(
                    targetState = page,
                    modifier = Modifier
                        .fillMaxWidth()
                        .hazeSource(backdrop)
                        .then(
                            if (reduce) Modifier
                            else Modifier.animateContentSize(YomuMotion.spatialSpring()),
                        ),
                    transitionSpec = {
                        if (reduce) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn(tween(YomuMotion.TAB_FADE_MS, easing = YomuMotion.ScreenEase)) togetherWith
                                fadeOut(tween(YomuMotion.TAB_FADE_MS, easing = YomuMotion.ScreenEase))
                        }
                    },
                    label = "display-sheet-tab",
                ) { activePage ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 580.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(top = Dimens.xs, bottom = bottomInset),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        when (activePage) {
                            0 -> {
                                SheetSectionHeader(stringResource(R.string.library_format_view))
                                YomuSegmentedTabs(
                                    tabs = listOf(
                                        YomuSegmentedTab("grid", stringResource(R.string.library_grid_mode), icon = Icons.Default.GridView),
                                        YomuSegmentedTab("list", stringResource(R.string.library_list_mode), icon = Icons.AutoMirrored.Filled.ViewList),
                                    ),
                                    selectedKey = if (grid) "grid" else "list",
                                    onSelect = { viewModel.setGrid(it == "grid") },
                                    glass = true,
                                )
                                ExpandVisibility(visible = grid) {
                                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                        SheetSectionHeader(stringResource(R.string.library_columns))
                                        val autoLabel = stringResource(R.string.library_columns_auto)
                                        YomuSegmentedTabs(
                                            tabs = listOf(0, 2, 3, 4, 5, 6).map { count ->
                                                YomuSegmentedTab(count.toString(), if (count == 0) autoLabel else count.toString())
                                            },
                                            selectedKey = columns.toString(),
                                            onSelect = { viewModel.setColumns(it.toInt()) },
                                            glass = true,
                                        )
                                    }
                                }
                                SheetSectionHeader(stringResource(R.string.library_grouping), Modifier.padding(top = Dimens.xs))
                                SettingsGroup {
                                    val modes = listOf(
                                        R.string.library_sections to Icons.Outlined.ViewAgenda,
                                        R.string.library_unified to Icons.Default.GridView,
                                        R.string.library_carousel to Icons.Outlined.ViewCarousel,
                                    )
                                    val current = if (unified) 1 else if (shelfHidden) 0 else 2
                                    modes.forEachIndexed { index, (label, icon) ->
                                        if (index > 0) SheetRowDivider()
                                        PreferenceItem(
                                            title = stringResource(label),
                                            icon = icon,
                                            onClick = {
                                                viewModel.setUnified(index == 1)
                                                if (index != 1) viewModel.setShelfHidden(index == 0)
                                            },
                                            trailing = { YomuRadioButton(current == index, onClick = null) },
                                        )
                                    }
                                }
                                SettingsGroup {
                                    PreferenceSwitch(
                                        title = stringResource(R.string.library_continue),
                                        summary = stringResource(R.string.library_continue_desc),
                                        icon = Icons.Outlined.AutoStories,
                                        checked = showContinue,
                                        onCheckedChange = { viewModel.setContinue(it) },
                                    )
                                    SheetRowDivider()
                                    PreferenceSwitch(
                                        title = stringResource(R.string.library_hide_finished),
                                        summary = stringResource(R.string.library_hide_finished_desc),
                                        icon = Icons.Outlined.VisibilityOff,
                                        checked = filter.statuses == unfinishedStatuses,
                                        onCheckedChange = { viewModel.toggleHideFinished() },
                                    )
                                }
                            }
                            1 -> {
                                FilterSection(stringResource(R.string.library_sort_by)) {
                                    LibrarySort.entries.forEach { option ->
                                        Choice(
                                            label = stringResource(option.label()),
                                            selected = option == sort,
                                            icon = option.icon(),
                                        ) { viewModel.chooseSort(option) }
                                    }
                                }
                                SheetSectionHeader(stringResource(R.string.library_sort_direction), Modifier.padding(top = Dimens.xs))
                                SettingsGroup {
                                    listOf(true, false).forEach { up ->
                                        if (!up) SheetRowDivider()
                                        PreferenceItem(
                                            title = stringResource(if (up) R.string.library_sort_ascending else R.string.library_sort_descending),
                                            icon = if (up) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                            onClick = { viewModel.setAscending(up) },
                                            trailing = { YomuRadioButton(ascending == up, onClick = null) },
                                        )
                                    }
                                }
                            }
                            else -> {
                                LibraryFilterChoices(viewModel)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The active filters as removable chips, and "Reset all". */
@Composable
private fun ActiveFilters(filter: LibraryFilter, types: Set<FormatGroup>, viewModel: LibraryViewModel) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = Dimens.l, end = Dimens.l, bottom = Dimens.s),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FormatGroup.entries.filter { it in types }.forEach { g -> RemovableChip(stringResource(g.label()), onRemove = { viewModel.toggleGroup(g) }) }
        if (filter.favoritesOnly) RemovableChip(stringResource(R.string.library_favorites_only), onRemove = viewModel::toggleFavorites)
        if (filter.statuses == unfinishedStatuses) {
            RemovableChip(stringResource(R.string.library_hide_finished), onRemove = viewModel::toggleHideFinished)
        } else ReadingStatus.entries.filter { it in filter.statuses }.forEach { s -> RemovableChip(stringResource(s.label()), onRemove = { viewModel.toggleStatus(s) }) }
        filter.tag?.let { RemovableChip("#$it", onRemove = { viewModel.setTag(null) }) }
        filter.language?.let { RemovableChip(it.uppercase(), onRemove = { viewModel.setLanguage(null) }) }
        TextButton(onClick = viewModel::clearFilters) { Text(stringResource(R.string.library_reset_all)) }
    }
}

/** Resume the latest item from its card, or switch to another book from the row below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueReading(
    items: List<ContinueItem>,
    positions: Map<Long, Locator>,
    onOpenBook: (Book) -> Unit,
    onContinueTitle: (Long) -> Unit,
    onLongClickBook: (Book) -> Unit,
    onLongClickOnline: (CatalogEntry) -> Unit,
) {
    val first = items.firstOrNull() ?: return
    val isAudio = when (first) {
        is ContinueItem.BookItem -> first.book.format.isAudio
        is ContinueItem.OnlineItem -> first.entry.type == app.yomu.domain.model.ContentType.AUDIO
    }
    val resumeLabel = stringResource(if (isAudio) R.string.details_continue_listening else R.string.library_continue)
    val resumeMotion = rememberActionMotion()
    val open: (ContinueItem) -> Unit = { item ->
        when (item) {
            is ContinueItem.BookItem -> onOpenBook(item.book)
            is ContinueItem.OnlineItem -> onContinueTitle(item.entry.id)
        }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = Dimens.s)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = yomuCardBorder(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.s, vertical = Dimens.xs)
                .clip(MaterialTheme.shapes.large)
                .combinedClickable(
                    onClick = { resumeMotion.play(); open(first) },
                    onClickLabel = resumeLabel,
                    onLongClickLabel = stringResource(
                        when (first) {
                            is ContinueItem.BookItem -> R.string.library_details
                            is ContinueItem.OnlineItem -> R.string.library_open_title
                        },
                    ),
                    onLongClick = {
                        when (first) {
                            is ContinueItem.BookItem -> onLongClickBook(first.book)
                            is ContinueItem.OnlineItem -> onLongClickOnline(first.entry)
                        }
                    },
                ),
        ) {
            Row(Modifier.padding(Dimens.m), horizontalArrangement = Arrangement.spacedBy(Dimens.m), verticalAlignment = Alignment.CenterVertically) {
                val (title, cover) = when (first) {
                    is ContinueItem.BookItem -> first.book.title to rememberCoverFile(first.book.coverPath)
                    is ContinueItem.OnlineItem -> first.entry.title to first.entry.coverUrl
                }
                CoverImage(cover, title, Modifier.width(56.dp).clearAndSetSemantics {})
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val (detail, fraction) = when (first) {
                        is ContinueItem.BookItem -> {
                            val place = positions[first.book.id]?.let { continuePlace(first.book, it) }
                            (place ?: first.book.authorsText.ifBlank { null }) to first.book.progress
                        }
                        is ContinueItem.OnlineItem -> pluralStringResource(R.plurals.library_unread_chapters, first.entry.unread, first.entry.unread) to first.entry.readFraction()
                    }
                    detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        val id = when (first) {
                            is ContinueItem.BookItem -> first.book.id
                            is ContinueItem.OnlineItem -> first.entry.id
                        }
                        val displayed = androidx.compose.runtime.key(first is ContinueItem.BookItem, id) {
                            animateFloatAsState(fraction.coerceIn(0f, 1f), motionSpec(tween(180)), label = "continue-progress")
                        }
                        LinearProgressIndicator(
                            progress = { displayed.value },
                            color = MaterialTheme.colorScheme.primary,
                            strokeCap = StrokeCap.Round,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                            modifier = Modifier.weight(1f).height(6.dp),
                        )
                        Text("${(displayed.value * 100).toInt()}%", Modifier.widthIn(min = 40.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.clearAndSetSemantics {},
                    ) {
                        Row(
                            Modifier.padding(horizontal = Dimens.m, vertical = Dimens.xs),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (isAudio) Icons.Default.PlayArrow else Icons.Outlined.AutoStories, null,
                                Modifier.size(16.dp).drawWithContent {
                                    if (isAudio || resumeMotion.progress == 0f) {
                                        drawContent()
                                    } else {
                                        clipRect(right = center.x) { this@drawWithContent.drawContent() }
                                        clipRect(left = center.x) {
                                            scale(1f - .3f * resumeMotion.progress, 1f, center) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                    }
                                },
                            )
                            Text(resumeLabel, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
        val rest = if (items.size > 4) items.drop(1) else emptyList()
        if (rest.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Dimens.s),
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                modifier = Modifier.padding(top = Dimens.s),
            ) {
                items(rest, key = { if (it is ContinueItem.BookItem) "cb${it.book.id}" else "co${(it as ContinueItem.OnlineItem).entry.id}" }) { item ->
                    when (item) {
                        is ContinueItem.BookItem -> BookGridItem(
                            title = item.book.title,
                            subtitle = "${(item.book.progress * 100).toInt()}%",
                            cover = rememberCoverFile(item.book.coverPath),
                            progress = item.book.progress,
                            modifier = Modifier.width(Dimens.coverWidth - 14.dp),
                            onClick = { onOpenBook(item.book) },
                            onLongClick = { onLongClickBook(item.book) },
                        )
                        is ContinueItem.OnlineItem -> BookGridItem(
                            title = item.entry.title,
                            subtitle = stringResource(R.string.library_unread_short, item.entry.unread),
                            cover = item.entry.coverUrl,
                            progress = item.entry.readFraction(),
                            modifier = Modifier.width(Dimens.coverWidth - 14.dp),
                            onClick = { onContinueTitle(item.entry.id) },
                            onLongClick = { onLongClickOnline(item.entry) },
                        )
                    }
                }
            }
        }
    }
}

/** The saved chapter or page shown alongside the progress indicator. */
@Composable
internal fun continuePlace(book: Book, locator: Locator): String {
    val title = locator.chapterTitle?.takeIf { it.isNotBlank() }
    return when (book.engine) {
        EngineType.TEXT, EngineType.AUDIO -> title ?: stringResource(R.string.library_continue_chapter, locator.chapter + 1)
        else -> stringResource(R.string.library_continue_page, locator.chapter + 1)
    }
}

/** A row of the online titles in "All" ("From the catalog · 12 · All →"), hideable and movable from its own menu. */
@Composable
private fun OnlineShelf(
    entries: List<CatalogEntry>,
    count: Int,
    onOpen: (Long) -> Unit,
    onLongPress: (CatalogEntry) -> Unit,
    onShowAll: () -> Unit,
    below: Boolean,
    onHide: () -> Unit,
    onMove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = Dimens.s)) {
        YomuSectionHeader(
            title = stringResource(R.string.library_section_online),
            icon = Icons.Outlined.Public,
            count = count,
            actionLabel = stringResource(R.string.library_all),
            onAction = onShowAll,
            contentPadding = PaddingValues(start = Dimens.l, end = Dimens.xs),
            trailing = {
                Box {
                    GlassIconButton(onClick = { menu = true }) {
                        Icon(ActionIcons.More, stringResource(CoreR.string.more), Modifier.size(20.dp))
                    }
                    YomuDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        YomuMenuItem(
                            text = stringResource(if (below) R.string.library_shelf_above else R.string.library_shelf_below),
                            icon = Icons.Default.SwapVert,
                            onClick = { menu = false; onMove() },
                        )
                        YomuMenuItem(
                            text = stringResource(R.string.library_shelf_hide),
                            icon = Icons.Outlined.VisibilityOff,
                            onClick = { menu = false; onHide() },
                        )
                    }
                }
            },
        )
        LazyRow(contentPadding = PaddingValues(horizontal = Dimens.s), horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            items(entries.take(SHELF_MAX), key = { LibraryProjectionKey.Online(it.id).key }) { e ->
                OnlineTile(e, Modifier.width(Dimens.coverWidth), onOpen, onLongPress)
            }
        }
    }
}

@Composable
private fun OnlineTile(
    e: CatalogEntry,
    modifier: Modifier,
    onOpen: (Long) -> Unit,
    onLongPress: (CatalogEntry) -> Unit,
    selected: Boolean = false,
    selectionMode: Boolean = false,
) {
    BookGridItem(
        title = e.title,
        subtitle = e.author,
        cover = e.coverUrl,
        progress = e.readFraction().takeIf { e.lastReadAt > 0 } ?: 0f,
        finished = e.readingState == ReadingStatus.FINISHED,
        badge = if (e.readingState != ReadingStatus.FINISHED && e.unread > 0) e.unread.toString() else null,
        selected = selected,
        selectionMode = selectionMode,
        modifier = modifier,
        onClick = { onOpen(e.id) },
        onLongClick = { onLongPress(e) },
    )
}

@Composable
private fun NoBooksCard(onImport: () -> Unit) {
    YomuCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.s, vertical = Dimens.s),
    ) {
        Row(Modifier.padding(Dimens.l), horizontalArrangement = Arrangement.spacedBy(Dimens.l), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.AutoStories, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.library_no_books_title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.library_no_books_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                GlassButton(accent = true, onClick = onImport, modifier = Modifier.padding(top = Dimens.s).heightIn(min = 40.dp)) {
                    Icon(ActionIcons.Add, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.library_import), Modifier.padding(start = Dimens.xs))
                }
            }
        }
    }
}

@Composable
private fun BulkActionLabeled(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptic = rememberHaptic()
    Column(
        modifier.heightIn(min = Dimens.touch).clip(CircleShape).clickable { haptic.confirm(); onClick() }
            .padding(horizontal = Dimens.xs, vertical = Dimens.xs)
            .semantics(mergeDescendants = true) { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A saved shelf: tapping the chip applies the shelf, the ✕ (a full 48 dp target inside) deletes it. Both actions are
 * too different to sit under one tap, and a [FilterChip]'s trailing icon is too small to be a usable delete button.
 */
@Composable
private fun ShelfChip(name: String, removeLabel: String, onApply: () -> Unit, onRemove: (() -> Unit)?) {
    GlassPill(onClick = onApply) {
        Row(
            Modifier.padding(start = Dimens.l, end = if (onRemove != null) Dimens.xs else Dimens.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (onRemove != null) {
                Box(
                    Modifier.minimumInteractiveComponentSize().clip(CircleShape)
                        .clickable(onClickLabel = removeLabel) { onRemove() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(ActionIcons.Close, removeLabel, Modifier.size(18.dp))
                }
            }
        }
    }
}

private fun LibrarySort.label(): Int = when (this) {
    LibrarySort.TITLE -> R.string.sort_title
    LibrarySort.AUTHOR -> R.string.sort_author
    LibrarySort.ADDED -> R.string.sort_added
    LibrarySort.LAST_READ -> R.string.sort_last_read
    LibrarySort.GENRE -> R.string.sort_genre
    LibrarySort.STATUS -> R.string.library_status
    LibrarySort.RATING -> R.string.sort_rating
    LibrarySort.PROGRESS -> R.string.sort_progress
}

private fun LibrarySort.icon(): ImageVector = when (this) {
    LibrarySort.TITLE -> Icons.Outlined.SortByAlpha
    LibrarySort.AUTHOR -> Icons.Outlined.Person
    LibrarySort.ADDED -> Icons.Outlined.Schedule
    LibrarySort.LAST_READ -> Icons.Outlined.History
    LibrarySort.GENRE -> Icons.AutoMirrored.Filled.Label
    LibrarySort.STATUS -> Icons.Outlined.Flag
    LibrarySort.RATING -> Icons.Outlined.StarOutline
    LibrarySort.PROGRESS -> Icons.AutoMirrored.Outlined.TrendingUp
}

private fun FormatGroup.label(): Int = when (this) {
    FormatGroup.BOOKS -> R.string.format_books
    FormatGroup.PDF -> R.string.format_pdf
    FormatGroup.COMICS -> R.string.format_comics
    FormatGroup.AUDIO -> R.string.format_audio
    FormatGroup.ONLINE -> R.string.format_online
}

private fun FormatGroup.icon(): ImageVector = when (this) {
    FormatGroup.BOOKS -> Icons.AutoMirrored.Outlined.MenuBook
    FormatGroup.PDF -> Icons.Outlined.PictureAsPdf
    FormatGroup.COMICS -> Icons.Outlined.Collections
    FormatGroup.AUDIO -> Icons.Default.Headphones
    FormatGroup.ONLINE -> Icons.Outlined.Public
}

/**
 * A stable key of row [index] that never throws: Paging can swap its snapshot for an empty one between building the
 * range and measuring a row (returning to the tab, a filter, a refresh), and both `itemKey` and `peek` index the
 * snapshot without a bounds check.
 */
private fun LazyPagingItems<Book>.stableKey(index: Int): Any =
    if (index in 0 until itemCount) peek(index)?.let { LibraryProjectionKey.Book(it.id).key } ?: "empty-$index" else "empty-$index"

/** Books (paged) after the [header] and the online titles of the tab, as a grid or a list. */
@Composable
private fun LibraryGrid(
    gridState: LazyGridState,
    listState: LazyListState,
    books: LazyPagingItems<Book>,
    showBooks: Boolean,
    batchImport: Boolean,
    grid: Boolean,
    columns: Int,
    topInset: Dp,
    selection: Set<Long>,
    selectionMode: Boolean,
    /** The book open in the details pane of a wide window: its tile keeps the outline. */
    highlightBookId: Long? = null,
    /** Selected online entries; a separate key space from [selection], which holds local book ids. */
    onlineSelection: Set<Long> = emptySet(),
    onlineTiles: List<CatalogEntry>,
    header: @Composable () -> Unit,
    footer: @Composable () -> Unit = {},
    sectionLabels: Boolean,
    onOpenTitle: (Long) -> Unit,
    onOnlineLongPress: (CatalogEntry) -> Unit,
    onClick: (Book) -> Unit,
    onLongClick: (Book) -> Unit,
    onInfoClick: (Book) -> Unit,
    onDetails: (Book) -> Unit,
    sort: LibrarySort,
    swipeEnabled: Boolean,
    onToggleRead: (Book) -> Unit,
    onRemove: (Book) -> Unit,
    /** Drag-after-long-press gesture that opens and steers the wheel, per book. */
    bookDrag: @Composable (Book) -> Modifier = { Modifier },
) {
    val bookCount = if (showBooks) books.itemCount else 0
    val leading = 1 + (if (onlineTiles.isNotEmpty()) onlineTiles.size + (if (sectionLabels) 1 else 0) else 0) + (if (sectionLabels && bookCount > 0) 1 else 0)
    val dateFormat = rememberMonthFormat()
    val resources = LocalResources.current
    // The fast scroller asks for a label while the paging snapshot may already be empty: peek() throws on an index
    // outside it, so the live count is checked first.
    val label: (Int) -> String? = { i ->
        val index = i - leading
        if (index >= 0 && index < books.itemCount) books.peek(index)?.fastScrollLabel(sort, dateFormat, resources) else null
    }
    val scrollDescription = stringResource(R.string.library_fast_scroll)
    // Both layouts use the same sequence of header, section labels and book keys.
    val previousGrid = remember { booleanArrayOf(grid) }
    LaunchedEffect(grid) {
        if (previousGrid[0] != grid) {
            previousGrid[0] = grid
            if (grid) gridState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
            else listState.requestScrollToItem(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)
        }
    }
    if (grid) {
        app.yomu.core.ui.components.OnTabReselect { reduced ->
            if (reduced) gridState.scrollToItem(0) else gridState.animateScrollToItem(0)
        }
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                state = gridState,
                columns = if (columns <= 0) GridCells.Adaptive(Dimens.gridMin) else GridCells.Fixed(columns),
                contentPadding = PaddingValues(start = Dimens.s, top = topInset, end = Dimens.s, bottom = navBarBottomPadding(96.dp)),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { Column { header() } }
                if (onlineTiles.isNotEmpty()) {
                    if (sectionLabels || bookCount == 0) {
                        item(key = "online-label", span = { GridItemSpan(maxLineSpan) }) {
                            YomuSectionHeader(
                                title = stringResource(R.string.library_section_online),
                                icon = Icons.Outlined.Public,
                                count = onlineTiles.size,
                            )
                        }
                    }
                    items(onlineTiles.size, key = { onlineTiles.getOrNull(it)?.let { e -> LibraryProjectionKey.Online(e.id).key } ?: "empty-online-$it" }, contentType = { "online" }) { i ->
                        val item = onlineTiles.getOrNull(i) ?: return@items
                        OnlineTile(
                            item, motionItem(), onOpenTitle, onOnlineLongPress,
                            selected = selectionMode && item.id in onlineSelection,
                            selectionMode = selectionMode,
                        )
                    }
                }
                if (sectionLabels && bookCount > 0) {
                    item(key = "books-label", span = { GridItemSpan(maxLineSpan) }) {
                        YomuSectionHeader(
                            title = stringResource(R.string.library_section_books),
                            icon = Icons.Outlined.AutoStories,
                        )
                    }
                }
                items(bookCount, key = { index -> books.stableKey(index) }, contentType = { "book" }) { index ->
                    // The index is checked against the live count (it can drop to zero between building this range and
                    // composing a row after a refresh or filter change), then items[index] is used: unlike peek() it
                    // reports the access to Paging, which is what asks for the next page.
                    val book = if (index in 0 until books.itemCount) books[index] else null
                    if (book == null) return@items
                    BookGridItem(
                        title = book.title,
                        subtitle = book.authorsText,
                        cover = rememberCoverFile(book.coverPath),
                        progress = book.progress,
                        badge = book.format.name.takeIf { it != "EPUB" },
                        selected = book.id in selection,
                        selectionMode = selectionMode,
                        highlighted = book.id == highlightBookId,
                        finished = book.status == ReadingStatus.FINISHED,
                        coverModifier = Modifier.sharedCover("book-${book.id}"),
                        onClick = { onClick(book) },
                        onLongClick = { onLongClick(book) },
                        onInfoClick = { onInfoClick(book) },
                        // Both targets open the card: the a11y label must not promise the reader ("Read") that
                        // neither tap reaches.
                        readLabel = stringResource(R.string.library_details),
                        infoLabel = stringResource(R.string.library_details),
                        modifier = (if (batchImport) Modifier else motionItem()).then(bookDrag(book)),
                    )
                }
                item(key = "footer", span = { GridItemSpan(maxLineSpan) }, contentType = "footer") { Column { footer() } }
            }
            FastScroller(gridState.asFastScrollTarget(), scrollDescription, Modifier.align(Alignment.CenterEnd).padding(top = topInset, bottom = navBarBottomPadding(96.dp)), label)
        }
    } else {
        app.yomu.core.ui.components.OnTabReselect { reduced ->
            if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(state = listState, contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(96.dp)), modifier = Modifier.fillMaxSize()) {
                item(key = "header", contentType = "header") { Column { header() } }
                if (onlineTiles.isNotEmpty()) {
                    if (sectionLabels || bookCount == 0) {
                        item(key = "online-label") {
                            YomuSectionHeader(
                                title = stringResource(R.string.library_section_online),
                                icon = Icons.Outlined.Public,
                                count = onlineTiles.size,
                            )
                        }
                    }
                    items(onlineTiles, key = { LibraryProjectionKey.Online(it.id).key }, contentType = { "online" }) { e ->
                        BookListItem(
                            title = e.title,
                            subtitle = e.author,
                            cover = e.coverUrl,
                            progress = e.readFraction().takeIf { e.lastReadAt > 0 } ?: 0f,
                            meta = e.personal.status?.let { stringResource(it.label()) }
                                ?: if (e.unread > 0) pluralStringResource(R.plurals.library_unread_chapters, e.unread, e.unread) else null,
                            selected = selectionMode && e.id in onlineSelection,
                            selectionMode = selectionMode,
                            onClick = { onOpenTitle(e.id) },
                            onLongClick = { onOnlineLongPress(e) },
                            modifier = motionItem(),
                            trailing = { Icon(Icons.Outlined.Public, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = Dimens.s)) },
                        )
                    }
                }
                if (sectionLabels && bookCount > 0) {
                    item(key = "books-label") {
                        YomuSectionHeader(
                            title = stringResource(R.string.library_section_books),
                            icon = Icons.Outlined.AutoStories,
                        )
                    }
                }
                items(bookCount, key = { index -> books.stableKey(index) }, contentType = { "book" }) { index ->
                    // items[index] (not peek) reports the access to Paging so the next page is requested; the index is
                    // checked against the live count because the list can shrink between building this range and drawing.
                    val book = if (index in 0 until books.itemCount) books[index] else null
                    if (book == null) return@items
                    val finished = book.status == ReadingStatus.FINISHED
                    SwipeActionsBox(
                        modifier = (if (batchImport) Modifier else motionItem()).then(bookDrag(book)),
                        enabled = swipeEnabled,
                        start = SwipeAction.neutral(
                            if (finished) Icons.Outlined.AutoStories else Icons.Default.DoneAll,
                            stringResource(if (finished) R.string.library_mark_unread else R.string.library_mark_read),
                        ) { onToggleRead(book) },
                        end = SwipeAction(
                            icon = ActionIcons.Delete,
                            label = stringResource(R.string.library_remove_book),
                            container = MaterialTheme.colorScheme.errorContainer,
                            onContainer = MaterialTheme.colorScheme.onErrorContainer,
                        ) { onRemove(book) },
                    ) {
                        BookListItem(
                            title = book.title,
                            subtitle = book.authorsText,
                            cover = rememberCoverFile(book.coverPath),
                            progress = book.progress,
                            meta = listOfNotNull(book.format.name, book.series, book.language?.uppercase()).joinToString(" · "),
                            selected = book.id in selection,
                            selectionMode = selectionMode,
                            highlighted = book.id == highlightBookId,
                            coverModifier = Modifier.sharedCover("book-${book.id}"),
                            onClick = { onClick(book) },
                            onLongClick = { onLongClick(book) },
                            onInfoClick = { onInfoClick(book) },
                            readLabel = stringResource(R.string.library_details),
                            infoLabel = stringResource(R.string.library_details),
                            trailing = {
                                GlassIconButton(onClick = { onDetails(book) }) {
                                    Icon(if (book.id in selection) ActionIcons.Check else Icons.Outlined.Info, stringResource(R.string.library_details))
                                }
                            },
                        )
                    }
                }
                item(key = "footer", contentType = "footer") { Column { footer() } }
            }
            FastScroller(listState.asFastScrollTarget(), scrollDescription, Modifier.align(Alignment.CenterEnd).padding(top = topInset, bottom = navBarBottomPadding(96.dp)), label)
        }
    }
}

/** The batch report: every file by name, the retry of the ones that can succeed, and a way to choose again. */
@Composable
private fun ImportReportSheet(
    report: app.yomu.domain.library.ImportReport,
    onRetry: () -> Unit,
    onChooseAgain: () -> Unit,
    onOpenBook: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    YomuSheet(onDismiss = onDismiss) {
        val dismissReport = LocalSheetDismiss.current ?: onDismiss
        SheetTitle(
            text = stringResource(R.string.import_report_title),
            subtitle = stringResource(R.string.import_report_summary, report.added, report.duplicates, report.failed),
            trailing = {
                GlassIconButton(onClick = dismissReport) {
                    Icon(ActionIcons.Close, stringResource(CoreR.string.close))
                }
            },
        )
        SheetListCard {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                report.entries.forEachIndexed { index, entry ->
                    if (index > 0) SheetRowDivider()
                    Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(entry.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                when (entry.result) {
                                    app.yomu.domain.library.ImportEntryResult.ADDED -> stringResource(R.string.import_report_added)
                                    app.yomu.domain.library.ImportEntryResult.DUPLICATE -> stringResource(R.string.import_report_duplicate)
                                    app.yomu.domain.library.ImportEntryResult.FAILED -> importFailureLabel(entry.failure)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = when (entry.result) {
                                    app.yomu.domain.library.ImportEntryResult.FAILED -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        val bookId = entry.bookId
                        if (entry.result == app.yomu.domain.library.ImportEntryResult.DUPLICATE && bookId != null) {
                            TextButton(onClick = { onOpenBook(bookId) }) { Text(stringResource(R.string.import_report_open)) }
                        }
                    }
                }
            }
        }
        if (report.retryable.isNotEmpty()) {
            GlassButton(
                accent = true,
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s).heightIn(min = Dimens.touch),
            ) {
                Text(stringResource(R.string.import_report_retry, report.retryable.size))
            }
        }
        SettingsGroup {
            SheetAction(Icons.Default.UploadFile, stringResource(R.string.import_report_choose_again)) { onChooseAgain() }
        }
        YomuSecondaryButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs)) {
            Text(stringResource(CoreR.string.done))
        }
    }
}

/** Why one file failed, in words that suggest the next step. */
@Composable
private fun importFailureLabel(failure: app.yomu.domain.library.ImportFailure?): String = stringResource(
    when (failure) {
        app.yomu.domain.library.ImportFailure.UNSUPPORTED -> R.string.import_failure_unsupported
        app.yomu.domain.library.ImportFailure.PASSWORD -> R.string.import_failure_password
        app.yomu.domain.library.ImportFailure.CORRUPT -> R.string.import_failure_corrupt
        app.yomu.domain.library.ImportFailure.NO_PERMISSION -> R.string.import_failure_no_permission
        app.yomu.domain.library.ImportFailure.MISSING -> R.string.import_failure_missing
        app.yomu.domain.library.ImportFailure.NO_SPACE -> R.string.import_failure_no_space
        app.yomu.domain.library.ImportFailure.TIMEOUT -> R.string.import_failure_timeout
        app.yomu.domain.library.ImportFailure.NETWORK -> R.string.import_failure_network
        else -> R.string.import_failure_unknown
    },
)

/** Filter tab shared by local books and online titles. */
@Composable
private fun LibraryFilterChoices(viewModel: LibraryViewModel) {
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val languages by viewModel.languages.collectAsStateWithLifecycle()
    val filter by viewModel.filterState.collectAsStateWithLifecycle()
    val types by viewModel.typeFilter.collectAsStateWithLifecycle()
    FilterSection(stringResource(R.string.library_type)) {
        FormatGroup.entries.forEach { g -> Choice(stringResource(g.label()), g in types, icon = g.icon()) { viewModel.toggleGroup(g) } }
    }
    FilterSection(stringResource(R.string.library_status)) {
        ReadingStatus.entries.forEach { s -> Choice(stringResource(s.label()), s in filter.statuses, icon = s.statusIcon()) { viewModel.toggleStatus(s) } }
    }
    SettingsGroup {
        PreferenceSwitch(
            title = stringResource(R.string.library_favorites_only),
            summary = stringResource(R.string.library_favorites_only_desc),
            icon = if (filter.favoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            checked = filter.favoritesOnly,
            onCheckedChange = { viewModel.toggleFavorites() },
        )
    }
    if (tags.isNotEmpty()) {
        FilterSection(stringResource(R.string.library_tags)) {
            tags.forEach { t -> Choice("#$t", filter.tag == t) { viewModel.setTag(if (filter.tag == t) null else t) } }
        }
    }
    if (languages.isNotEmpty()) {
        FilterSection(stringResource(R.string.library_languages)) {
            languages.forEach { l -> Choice(l.uppercase(), filter.language == l) { viewModel.setLanguage(if (filter.language == l) null else l) } }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FilterSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        SheetSectionHeader(title)
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) { content() }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    val lead = if (selected) ActionIcons.Check else icon
    YomuFilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = lead?.let {
            { Icon(it, null, Modifier.size(18.dp)) }
        },
        shape = MaterialTheme.shapes.small,
    )
}

/** Titles on the shelf; the rest are one tap away ("All"). */
private const val SHELF_MAX = 30

@Composable
private fun rememberMonthFormat(): java.text.DateFormat {
    val locale = TimeFormat.localeOf(LocalContext.current)
    return remember(locale) { java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "yMMM"), locale) }
}

/** The bubble text of the fast scroller: what the books are ordered by. */
private fun Book.fastScrollLabel(sort: LibrarySort, months: java.text.DateFormat, resources: android.content.res.Resources): String = when (sort) {
    LibrarySort.TITLE -> initialOf(title)
    LibrarySort.AUTHOR -> initialOf(authors.firstOrNull().orEmpty())
    LibrarySort.ADDED -> months.format(addedAt)
    LibrarySort.LAST_READ -> lastReadAt?.let { months.format(it) } ?: "—"
    LibrarySort.GENRE -> tags.minOrNull().orEmpty()
    LibrarySort.STATUS -> resources.getString(status.label())
    LibrarySort.RATING -> rating.toString()
    LibrarySort.PROGRESS -> "${(progress * 100).toInt()}%"
}

private fun initialOf(text: String): String {
    val c = text.trim().firstOrNull() ?: return "#"
    return if (c.isLetter()) c.uppercaseChar().toString() else "#"
}
