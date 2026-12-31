package app.yomu.feature.library

import app.yomu.core.ui.components.layoutChangeMotion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import app.yomu.core.ui.components.glassAccent
import app.yomu.core.ui.components.glassAccentContentColor
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.rememberActionMotion
import app.yomu.core.ui.components.yomuAnimateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.material.icons.filled.History
import app.yomu.core.datastore.LibraryHeaderStyle
import app.yomu.core.datastore.LibraryLayout
import app.yomu.core.ui.components.CoverBadgeLabel
import app.yomu.core.ui.components.glassCardPress
import app.yomu.core.ui.components.pressPulse
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyItemScope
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EditNote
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
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.Badge
import app.yomu.core.ui.components.AnimatedCountLabel
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.FilterAdjustIcon
import app.yomu.core.ui.components.YomuBadge
import app.yomu.core.ui.components.YomuCircularProgress
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuPullToRefresh
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import app.yomu.core.datastore.LibraryCoverBadge
import app.yomu.core.ui.components.CoverBadge
import app.yomu.domain.model.AudiobookManifest
import app.yomu.domain.model.BookFormat
import app.yomu.domain.model.ContentType
import app.yomu.core.ui.components.BookGridItem
import app.yomu.core.ui.components.BookListItem
import app.yomu.core.ui.components.CancelableSearchField
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.CoverPlaceholderStyle
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.FastScroller
import app.yomu.core.ui.components.FloatingNavBarDefaults
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.PreferenceSwitch
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.core.ui.components.YomuRadioButton
import app.yomu.core.ui.components.YomuOptions
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.HideNavBarWhile
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.OneTimeHint
import app.yomu.core.ui.components.PillTab
import app.yomu.core.ui.components.PillTabRow
import app.yomu.core.ui.components.rememberTabSwipeState
import app.yomu.core.ui.components.tabSwipeContainer
import app.yomu.core.ui.components.tabSwipeOffset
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
import app.yomu.core.ui.components.tabState
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.components.yomuCardBorder
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.download.DownloadSummary
import app.yomu.data.library.LibraryProjectionKey
import app.yomu.data.library.LibraryProjectionItem
import app.yomu.data.library.LibraryProjection
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.runtime.derivedStateOf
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

@Composable
private fun ImportStatusBanner(
    progressFlow: StateFlow<app.yomu.data.library.ImportProgress>,
    importedSummary: String?,
) {
    // Collected here, not in LibraryScreen: each imported file updates progress and would otherwise
    // recompose the entire library screen during batch import.
    val progress by progressFlow.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().yomuAnimateContentSize(360)) {
        if (progress.running) {
            YomuProgressBar(
                progress = if (progress.total == 0) 0f else progress.done.toFloat() / progress.total,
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
                summary,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs)
                    .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
            )
        }
    }
}

/**
 * The online library pane, provided by the app: the library's "Online" tab (given the snackbar host and the search
 * text) shows every title added with the heart in the catalog, with the catalog's own sort and filters. The same
 * titles also sit on a shelf in "All" and in the user's tabs.
 */
class OnlineLibrary(val pane: @Composable (SnackbarHostState, String, Dp, LazyGridState) -> Unit)

/** Prime the same cached Paging stream when another destination is the startup tab. */
@Composable
fun PrepareLibraryData(viewModel: LibraryViewModel) {
    viewModel.paged.collectAsLazyPagingItems()
    viewModel.onlineResults.collectAsStateWithLifecycle()
    viewModel.continueItems.collectAsStateWithLifecycle()
}

private const val TAB_ALL = "all"
private const val TAB_ONLINE = "online"

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenBook: (Book) -> Unit,
    onOpenDetails: (Book) -> Unit,
    onOpenEditor: ((Book) -> Unit)? = null,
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
    val layout by viewModel.layout.collectAsStateWithLifecycle()
    val grid = layout.isGrid
    val badgeMode by viewModel.coverBadge.collectAsStateWithLifecycle()
    val columns by viewModel.columns.collectAsStateWithLifecycle()
    val showAuthor by viewModel.showAuthor.collectAsStateWithLifecycle()
    val showProgress by viewModel.showProgress.collectAsStateWithLifecycle()
    val showUnreadBadge by viewModel.showUnreadBadge.collectAsStateWithLifecycle()
    val showContinue by viewModel.showContinue.collectAsStateWithLifecycle()
    val headerStyle by viewModel.headerStyle.collectAsStateWithLifecycle()
    val recentRow by viewModel.recentRow.collectAsStateWithLifecycle()
    val compactPins by viewModel.compactPins.collectAsStateWithLifecycle()
    val movingControls by viewModel.movingControls.collectAsStateWithLifecycle()
    val unified by viewModel.unified.collectAsStateWithLifecycle()
    val shelfHidden by viewModel.shelfHidden.collectAsStateWithLifecycle()
    val shelfBelow by viewModel.shelfBelow.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val typedSelection by viewModel.typedSelection.collectAsStateWithLifecycle()
    val importRunning by viewModel.importRunning.collectAsStateWithLifecycle()
    val batchImport by viewModel.batchImport.collectAsStateWithLifecycle()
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
    var showSubscriptions by rememberSaveable { mutableStateOf(false) }
    var showSaveShelf by rememberSaveable { mutableStateOf(false) }
    var displayPage by rememberSaveable { mutableStateOf(0) }
    val pins by viewModel.pins.collectAsStateWithLifecycle()
    val pinnedBooks by viewModel.pinnedBooks.collectAsStateWithLifecycle()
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
    val askDeleteFiles by viewModel.askDeleteFiles.collectAsStateWithLifecycle()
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
    val wheelEdit = stringResource(R.string.details_open_editor)
    val wheelEditShort = stringResource(R.string.library_edit_short)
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

    val pinLabel = stringResource(R.string.lib_pin)
    val unpinLabel = stringResource(R.string.lib_unpin)
    fun pinAction(key: String): RadialAction {
        val pinned = key in pins
        return RadialAction(Icons.Default.PushPin, if (pinned) unpinLabel else pinLabel) { viewModel.pin(key, !pinned) }
    }

    fun wheelActions(book: Book): List<RadialAction> = buildList {
        add(
            if (book.format.isAudio) RadialAction(Icons.Default.Headphones, wheelListen, shortLabel = wheelListen) { onOpenBook(book) }
            else RadialAction(ReadingGlyph, wheelRead, shortLabel = wheelRead) { onOpenBook(book) },
        )
        add(RadialAction(Icons.Outlined.Info, wheelDetails, shortLabel = wheelDetails) { onOpenDetails(book) })
        add(pinAction(LibraryProjectionKey.Book(book.id).key))
        if (onOpenEditor != null && (book.format.isText || book.format.isComic)) {
            add(RadialAction(Icons.Default.EditNote, wheelEdit, shortLabel = wheelEditShort) { onOpenEditor(book) })
        }
        add(
            RadialAction(YomuStar, wheelRate, shortLabel = wheelRate) {
                ratingTitle = book.title
                ratingCurrent = book.rating
                ratingRequest = setOf(book.id)
            },
        )
        add(
            RadialAction(
                if (book.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                if (book.favorite) wheelUnfavorite else wheelFavorite,
                shortLabel = if (book.favorite) wheelUnfavoriteShort else wheelFavoriteShort,
            ) { viewModel.setFavorite(setOf(book.id), !book.favorite) },
        )
        add(RadialAction(Icons.Outlined.CheckCircle, wheelStatus, shortLabel = wheelStatus) { statusBook = book })
        add(
            RadialAction(Icons.Outlined.Checklist, wheelSelect, shortLabel = wheelSelectShort) {
                haptic.perform()
                bulkSelect = true
                viewModel.toggleSelect(book.id)
            },
        )
        add(
            RadialAction(ActionIcons.Delete, wheelRemove, destructive = true, shortLabel = wheelRemoveShort) {
                haptic.confirm()
                viewModel.requestDelete(setOf(book.id))
            },
        )
    }

    fun onlineWheelActions(entry: CatalogEntry, canContinue: Boolean = false): List<RadialAction> = buildList {
        add(pinAction(LibraryProjectionKey.Online(entry.id).key))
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
    LaunchedEffect(importRunning) {
        if (importRunning) importedSummary = null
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
    val activePins = if (!selecting && !filtered && !inTab && !inOnline) pins else emptySet()
    val (pinnedOnline, remainingOnline) = remember(onlineShown, activePins) {
        onlineShown.partition { LibraryProjectionKey.Online(it.id).key in activePins }
    }
    val shelfShown = !unified && !inOnline && !inTab && !filtered && !selecting && !noBooksAtAll && remainingOnline.isNotEmpty() && !shelfHidden
    val shelf = shelfShown && !shelfBelow
    val shelfBottom = shelfShown && shelfBelow
    val onlineTiles = if (inOnline || shelfShown) emptyList() else remainingOnline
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
    val noBooksCard = !unified && !inOnline && !inTab && !filtered && total == 0 && onlineLoaded && onlineCount > 0
    val fullEmpty = !inOnline && !inTab && !filtered && total == 0 && onlineLoaded && onlineCount == 0
    // Keep LibraryGrid mounted across brief Paging refreshes (e.g. returning from the reader after
    // saving progress) so gridState/listState keep their exact scroll offset without flashing a skeleton.
    var hadLocalBooks by rememberSaveable { mutableStateOf(false) }
    if (bookCount > 0) hadLocalBooks = true
    if (total == 0) hadLocalBooks = false
    // Decoupled loading: show local books immediately once Paging has data; keep loading for online-only or empty pending states.
    val loading = (booksLoading && showBooks && !hadLocalBooks) ||
        (!showBooks && !onlineLoaded) ||
        (bookCount == 0 && !hadLocalBooks && (total < 0 || !onlineLoaded))
    if (app.yomu.core.ui.components.LocalReportLibraryFrame.current &&
        androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsStateWithLifecycle().value == androidx.lifecycle.Lifecycle.State.RESUMED
    ) {
        app.yomu.core.ui.components.StartupFrame(
            when {
                states.refresh is LoadState.Error -> "pagingError"
                loading -> null
                fullEmpty -> "empty"
                bookCount > 0 -> "books"
                onlineTiles.isNotEmpty() || shelf -> "online"
                else -> null
            },
        )
    }
    val emptyResults = !booksLoading && bookCount == 0 && onlineLoaded && onlineTiles.isEmpty() && pinnedOnline.isEmpty() && !shelf && !noBooksCard
    val drawBehindTopBar = inOnline || (!loading && !fullEmpty && !emptyResults)
    val toolbarBackdrop = rememberHazeState()
    val onlineGrid = rememberLazyGridState()
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val controlsEnabled = !inOnline && !selecting && !searching && (bookCount > 0 || onlineTiles.isNotEmpty())
    val docked by remember(grid, movingControls, controlsEnabled) {
        derivedStateOf {
            controlsEnabled && movingControls &&
                if (grid) {
                    gridState.layoutInfo.visibleItemsInfo.firstOrNull()?.let {
                        it.index > 0 || it.offset.y + it.size.height <= 0
                    } == true
                } else {
                    listState.layoutInfo.visibleItemsInfo.firstOrNull()?.let {
                        it.index > 0 || it.offset + it.size <= 0
                    } == true
                }
        }
    }
    val openSort = { displayPage = 1; showDisplay = true }
    val openView = { displayPage = 0; showDisplay = true }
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
                Modifier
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
                                    AnimatedCountLabel(
                                        count = selectionCount,
                                        formatted = pluralStringResource(R.plurals.library_selected, selectionCount, selectionCount),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                    )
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
                                        ExpandVisibility(searching && search.isBlank() && recentLibrarySearches.isNotEmpty()) {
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
                                    docked = docked, layout = layout, ascending = ascending, onSort = openSort,
                                    onDisplay = if (inOnline) null else openView,
                                    activeFilters = activeFilters,
                                    onSearch = { searching = true },
                                    downloads = viewModel.downloadSummary,
                                    onDownloads = onOpenDownloads,
                                ) {
                                    Box {
                                        GlassIconButton(onClick = { showMenu = true }) { MoreActionIcon(expanded = showMenu, contentDescription = stringResource(CoreR.string.more)) }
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
                val pillTabModifier = remember(searching) {
                    Modifier.padding(bottom = if (searching) 0.dp else Dimens.xs).libraryTabEdges()
                }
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
                        viewModel = viewModel,
                        filter = filter,
                        types = types,
                        activeFilters = activeFilters,
                        query = search,
                        resultCount = resultCount,
                        onOpenDisplay = if (inOnline) null else openView,
                    )
                }
                ExpandVisibility(!inOnline && !selecting && !searching && activeFilters > 0) {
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
                ImportStatusBanner(
                    progressFlow = viewModel.importProgress,
                    importedSummary = importedSummary,
                )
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
                            BulkActionLabeled({ Icon(Icons.Default.Bookmarks, null, it) }, stringResource(R.string.library_to_collection), Modifier.weight(1f)) {
                                viewModel.pickTabsForBooks(selection)
                            }
                            BulkActionLabeled({ Icon(Icons.Default.DoneAll, null, it) }, stringResource(R.string.library_status), Modifier.weight(1f)) { bulkStatus = true }
                            Box(Modifier.weight(1f)) {
                                BulkActionLabeled(
                                    icon = { MoreActionIcon(bulkMenu, null, it) },
                                    label = stringResource(CoreR.string.more),
                                    modifier = Modifier.fillMaxWidth(),
                                ) { bulkMenu = true }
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
                                        onClick = {
                                            bulkMenu = false
                                            if (askDeleteFiles) {
                                                deleteFilesDialog = selection
                                            } else {
                                                haptic.confirm()
                                                viewModel.commitDelete(selection, deleteFiles = true)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = toolbarBackdrop.takeIf { drawBehindTopBar }) },
    ) { padding ->
        val topInset = if (drawBehindTopBar) padding.calculateTopPadding() else 0.dp
        val swipeSelectedKey = when {
            inOnline -> TAB_ONLINE
            else -> filter.collectionId?.toString() ?: TAB_ALL
        }
        val swipeTabKeys = remember(onlineShownTab, collections) {
            buildList {
                add(TAB_ALL)
                if (onlineShownTab) add(TAB_ONLINE)
                collections.forEach { add(it.id.toString()) }
            }
        }
        val activeTabIdx = remember(swipeTabKeys, swipeSelectedKey) {
            swipeTabKeys.indexOf(swipeSelectedKey).coerceAtLeast(0)
        }
        val libraryTabSwipe = rememberTabSwipeState(
            tabIndex = activeTabIdx,
            tabCount = swipeTabKeys.size,
            enabled = !selecting && !searching && swipeTabKeys.size > 1,
            onSelectTab = { idx ->
                val targetKey = swipeTabKeys.getOrNull(idx) ?: return@rememberTabSwipeState
                when (targetKey) {
                    TAB_ALL -> { onlineTab = false; viewModel.setCollection(null) }
                    TAB_ONLINE -> { bulkSelect = false; viewModel.clearSelection(); onlineTab = true }
                    else -> { onlineTab = false; viewModel.setCollection(targetKey.toLong()) }
                }
            },
        )
        TopLevelBody(
            padding,
            Modifier.fillMaxSize().tabSwipeContainer(libraryTabSwipe),
            drawBehindTopBar = drawBehindTopBar,
        ) {
            YomuPullToRefresh(
                isRefreshing = refreshing,
                onRefresh = { if (!selecting) viewModel.refresh() },
                state = refreshState,
                indicatorTopPadding = topInset,
                modifier = Modifier
                    .fillMaxSize()
                    .tabSwipeOffset(libraryTabSwipe)
                    .then(if (drawBehindTopBar) Modifier.hazeSource(toolbarBackdrop) else Modifier),
            ) {
                val emptyPane = Modifier.fillMaxSize().padding(bottom = navBarBottomPadding())
                Box(Modifier.fillMaxSize()) {
                        when {
                            onlineTab && online != null -> online.pane(snackbar, search, topInset, onlineGrid)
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
                            hadLocalBooks && showBooks && bookCount == 0 && !filtered && !inTab && !inOnline -> {
                                // Wait 1 frame for cachedIn(viewModelScope) PagingData to reattach so
                                // LazyGridState/LazyListState is not clamped to index 0 by a transient
                                // 0-item layout pass when returning from BookDetails or Reader.
                                Box(Modifier.fillMaxSize())
                            }
                            else -> {
                                LibraryGrid(
                                    badgeMode,
                                    gridState = gridState,
                                    listState = listState,
                                    books = items,
                                    showBooks = showBooks,
                                    // Newest-first inserts otherwise keep restarting placement animations.
                                    batchImport = batchImport,
                                    layout = layout,
                                    headerStyle = headerStyle,
                                    focusContinueItems = if (continueRow) continueItems else emptyList(),
                                    focusPositions = continuePositions,
                                    focusRecentEnabled = recentRow,
                                    onFocusContinueOnline = viewModel::continueOnline,
                                    columns = columns,
                                    showAuthor = showAuthor,
                                    showProgress = showProgress,
                                    showUnreadBadge = showUnreadBadge,
                                    topInset = topInset,
                                    selection = selection,
                                    selectionMode = selecting,
                                    highlightBookId = highlightBookId,
                                    onlineSelection = remember(typedSelection) {
                                        typedSelection.keys.filterIsInstance<LibraryItemKey.OnlineEntry>().mapTo(mutableSetOf()) { it.id }
                                    },
                                    onlineTiles = onlineTiles,
                                    unified = unified,
                                    ascending = ascending,
                                    pins = activePins,
                                    pinnedOnline = pinnedOnline,
                                    pinnedBooks = pinnedBooks,
                                    compactPins = compactPins,
                                    controlsEnabled = controlsEnabled,
                                    openSort = openSort,
                                    openView = openView,
                                    header = {
                                        if (continueRow && headerStyle == LibraryHeaderStyle.SEPARATE) {
                                            ContinueReading(
                                                badgeMode,
                                                items = if (recentRow) continueItems else continueItems.take(1),
                                                positions = continuePositions,
                                                showProgress = showProgress,
                                                showAuthor = showAuthor,
                                                showUnreadBadge = showUnreadBadge,
                                                onOpenBook = onOpenBook,
                                                onContinueTitle = viewModel::continueOnline,
                                                onBookDetails = onOpenDetails,
                                                onTitleDetails = onOpenTitle,
                                                onLongClickBook = ::openWheel,
                                                onLongClickOnline = { openOnlineWheel(it, canContinue = true) },
                                            )
                                        }
                                        if (shelf) {
                                            OnlineShelf(
                                                badgeMode,
                                                remainingOnline, remainingOnline.size, showAuthor, showProgress, showUnreadBadge,
                                                onOpenTitle, viewModel::continueOnline, onLongPress = { openOnlineWheel(it) }, onShowAll = { onlineTab = true },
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
                                                badgeMode,
                                                remainingOnline, remainingOnline.size, showAuthor, showProgress, showUnreadBadge,
                                                onOpenTitle, viewModel::continueOnline, onLongPress = { openOnlineWheel(it) }, onShowAll = { onlineTab = true },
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
                                    onQuickOpen = { book -> if (selecting) { haptic.tick(); viewModel.toggleSelect(book.id) } else onOpenBook(book) },
                                    onLongClick = { book ->
                                        if (selecting) {
                                            onOpenDetails(book)
                                        } else {
                                            openWheel(book)
                                        }
                                    },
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
                if (bookCount > 0 && !selecting && !inOnline) {
                    OneTimeHint(
                        "library_select", stringResource(R.string.hint_library_select),
                        Modifier.align(Alignment.BottomCenter).padding(bottom = navBarBottomPadding()).widthIn(max = 480.dp),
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
            SheetTitle(stringResource(R.string.library_import))
            SettingsGroup {
                SheetAction(Icons.Default.UploadFile, stringResource(R.string.library_import_files)) {
                    showImport = false
                    openDocs.launch(arrayOf("*/*"))
                }
                SheetAction(Icons.Default.FolderOpen, stringResource(R.string.library_import_folder_book)) {
                    showImport = false
                    openFolderBook.launch(null)
                }
                SheetAction(Icons.Default.LibraryAdd, stringResource(R.string.library_add_scan_folder)) {
                    showImport = false
                    openScanFolder.launch(null)
                }
                SheetAction(Icons.Default.Headphones, stringResource(R.string.library_audio_link)) {
                    showImport = false
                    showAudioLink = true
                }
            }
            SettingsGroup {
                SheetAction(ActionIcons.Add, stringResource(R.string.library_add_source)) {
                    showImport = false
                    onAddSource()
                }
                SheetAction(Icons.Default.RssFeed, stringResource(R.string.subscriptions_title)) {
                    showImport = false
                    showSubscriptions = true
                }
                SheetAction(Icons.Default.TravelExplore, stringResource(R.string.library_find_online)) {
                    showImport = false
                    onFindBooksOnline()
                }
            }
        }
    }
    if (showSubscriptions) {
        val audioSubscriptions by viewModel.audioSubscriptions.collectAsStateWithLifecycle()
        val refreshingSubscriptions by viewModel.refreshingSubscriptions.collectAsStateWithLifecycle()
        PodcastSubscriptionsSheet(
            subscriptions = audioSubscriptions,
            refreshingIds = refreshingSubscriptions,
            onOpenBook = { bookId -> viewModel.openBookById(bookId) },
            onToggleEnabled = { id, enabled -> viewModel.toggleSubscription(id, enabled) },
            onRefresh = { id -> viewModel.refreshSubscription(id) },
            onRefreshAll = { viewModel.refreshAllSubscriptions() },
            onRemove = { id -> viewModel.removeSubscription(id) },
            onAddFeed = onAddSource,
            onDismiss = { showSubscriptions = false },
        )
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
            initialPage = displayPage,
            viewModel = viewModel,
            sort = sort,
            ascending = ascending,
            layout = layout,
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
        val singleId = ids.singleOrNull()
        app.yomu.core.ui.components.RatingDialog(
            title = ratingTitle.ifBlank { pluralStringResource(R.plurals.library_selected, ids.size, ids.size) },
            current = ratingCurrent,
            onRate = { viewModel.setRating(ids, it) },
            onDismiss = { ratingRequest = null },
            workKey = singleId?.let { "book:$it" },
            bookId = singleId,
        )
    }
    statusBook?.let { book ->
        YomuSheet(onDismiss = { statusBook = null }) {
            SheetTitle(stringResource(R.string.library_status))
            SettingsGroup {
                ReadingStatus.entries.forEachIndexed { index, s ->
                    if (index > 0) SheetRowDivider()
                    val current = book.status == s
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (current) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                            .heightIn(min = Dimens.touch)
                            .clickable {
                                viewModel.setStatus(setOf(book.id), s)
                                statusBook = null
                            }
                            .padding(horizontal = Dimens.l, vertical = Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                    ) {
                        Icon(
                            s.statusIcon(),
                            null,
                            Modifier.size(20.dp),
                            tint = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(s.label()),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (current) FontWeight.Medium else FontWeight.Normal,
                            color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (current) Icon(ActionIcons.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
    if (bulkStatus) {
        YomuSheet(onDismiss = { bulkStatus = false }) {
            SheetTitle(stringResource(R.string.library_status))
            SettingsGroup {
                ReadingStatus.entries.forEachIndexed { index, s ->
                    if (index > 0) SheetRowDivider()
                    SheetAction(s.statusIcon(), stringResource(s.label())) {
                        viewModel.setStatus(selection, s)
                        bulkStatus = false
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
    viewModel: LibraryViewModel,
    filter: LibraryFilter,
    types: Set<FormatGroup>,
    activeFilters: Int,
    query: String,
    resultCount: Int?,
    onOpenDisplay: (() -> Unit)?,
) {
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val haptic = rememberHaptic()
    var typeMenu by remember { mutableStateOf(false) }
    var statusMenu by remember { mutableStateOf(false) }
    var tagMenu by remember { mutableStateOf(false) }

    val hideFinishedActive = filter.statuses == unfinishedStatuses
    val explicitStatuses = if (hideFinishedActive) emptySet() else filter.statuses
    val typeLabel = when {
        types.isEmpty() -> stringResource(R.string.library_type)
        types.size == 1 -> stringResource(types.first().label())
        else -> "${stringResource(R.string.library_type)} (${types.size})"
    }
    val statusLabel = when {
        explicitStatuses.isEmpty() -> stringResource(R.string.library_status)
        explicitStatuses.size == 1 -> stringResource(explicitStatuses.first().label())
        else -> "${stringResource(R.string.library_status)} (${explicitStatuses.size})"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val tuck = 8.dp.roundToPx()
                layout(placeable.width, (placeable.height - tuck).coerceAtLeast(0)) {
                    placeable.placeRelative(0, -tuck)
                }
            }
            .horizontalScroll(rememberScrollState())
            .padding(start = Dimens.l, end = Dimens.l, bottom = Dimens.xxs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (resultCount != null && (query.isNotBlank() || activeFilters > 0)) {
            AnimatedCountLabel(
                count = resultCount,
                formatted = stringResource(R.string.library_matches, resultCount),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = Dimens.xs),
            )
        }
        if (onOpenDisplay != null) {
            YomuFilterChip(
                selected = activeFilters > 0,
                onClick = { haptic.tick(); onOpenDisplay() },
                leadingIcon = { Icon(ActionIcons.Adjust, null, Modifier.size(16.dp)) },
                label = {
                    Text(
                        if (activeFilters > 0) "${stringResource(R.string.library_filter)} ($activeFilters)"
                        else stringResource(R.string.library_filter),
                        maxLines = 1,
                    )
                },
            )
        }
        Box {
            YomuFilterChip(
                selected = types.isNotEmpty(),
                onClick = { haptic.tick(); typeMenu = true },
                leadingIcon = { Icon(Icons.Outlined.Category, null, Modifier.size(16.dp)) },
                trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(16.dp)) },
                label = { Text(typeLabel, maxLines = 1) },
            )
            YomuDropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                FormatGroup.entries.forEach { group ->
                    val chosen = group in types
                    YomuMenuItem(
                        text = stringResource(group.label()),
                        icon = group.formatIcon(),
                        selected = chosen,
                        onClick = {
                            haptic.tick()
                            viewModel.toggleGroup(group)
                            typeMenu = false
                        },
                    )
                }
            }
        }
        Box {
            YomuFilterChip(
                selected = explicitStatuses.isNotEmpty(),
                onClick = { haptic.tick(); statusMenu = true },
                leadingIcon = { Icon(Icons.Outlined.Flag, null, Modifier.size(16.dp)) },
                trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(16.dp)) },
                label = { Text(statusLabel, maxLines = 1) },
            )
            YomuDropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                ReadingStatus.entries.forEach { st ->
                    val chosen = st in explicitStatuses
                    YomuMenuItem(
                        text = stringResource(st.label()),
                        icon = st.statusIcon(),
                        selected = chosen,
                        onClick = {
                            haptic.tick()
                            viewModel.toggleStatus(st)
                            statusMenu = false
                        },
                    )
                }
            }
        }
        if (tags.isNotEmpty()) {
            Box {
                YomuFilterChip(
                    selected = filter.tag != null,
                    onClick = { haptic.tick(); tagMenu = true },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Label, null, Modifier.size(16.dp)) },
                    trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(16.dp)) },
                    label = { Text(filter.tag?.let { "#$it" } ?: stringResource(R.string.library_tags), maxLines = 1) },
                )
                YomuDropdownMenu(expanded = tagMenu, onDismissRequest = { tagMenu = false }) {
                    if (filter.tag != null) {
                        YomuMenuItem(
                            text = stringResource(R.string.library_clear_filters),
                            icon = ActionIcons.Close,
                            onClick = { viewModel.setTag(null); tagMenu = false },
                        )
                    }
                    tags.forEach { tag ->
                        val chosen = filter.tag == tag
                        YomuMenuItem(
                            text = "#$tag",
                            selected = chosen,
                            onClick = {
                                haptic.tick()
                                viewModel.setTag(if (chosen) null else tag)
                                tagMenu = false
                            },
                        )
                    }
                }
            }
        }
        if (activeFilters > 0) {
            YomuFilterChip(
                selected = false,
                onClick = { haptic.tick(); viewModel.clearFilters() },
                leadingIcon = { Icon(ActionIcons.Close, null, Modifier.size(16.dp)) },
                label = { Text(stringResource(CoreR.string.clear), maxLines = 1) },
            )
        }
    }
}

@Composable
private fun Book.coverBadge(mode: LibraryCoverBadge): CoverBadge? {
    if (mode == LibraryCoverBadge.NONE || format == BookFormat.UNKNOWN) return null
    val group = when (engine) {
        EngineType.AUDIO -> FormatGroup.AUDIO
        EngineType.MANGA -> FormatGroup.COMICS
        EngineType.PDF, EngineType.TEXT -> FormatGroup.BOOKS
    }
    val type = when (engine) {
        EngineType.AUDIO -> stringResource(R.string.badge_audio)
        EngineType.MANGA -> stringResource(R.string.badge_manga)
        EngineType.PDF, EngineType.TEXT -> stringResource(R.string.badge_book)
    }
    val file = when {
        mode != LibraryCoverBadge.FORMAT && mode != LibraryCoverBadge.ICON_FORMAT -> null
        format == BookFormat.FOLDER -> stringResource(R.string.badge_folder)
        else -> remember(uri, format) { fileLabel() }
    }
    return mode.badge(group, type, file)
}

// A provider may supply an opaque document ID. Only trust suffixes recognised by the importer.
internal fun Book.fileLabel(): String {
    val suffix = uri.substringBefore('?').substringBefore('#').substringAfterLast('/').substringAfterLast('.', "").lowercase()
    return if (suffix in format.extensions && suffix != AudiobookManifest.EXTENSION) suffix.uppercase() else format.name
}

@Composable
private fun CatalogEntry.coverBadge(mode: LibraryCoverBadge): CoverBadge? {
    if (mode == LibraryCoverBadge.NONE || mode == LibraryCoverBadge.FORMAT) return null
    val typeLabel = when (type) {
        ContentType.MANGA -> R.string.badge_manga
        ContentType.NOVEL -> R.string.badge_novel
        ContentType.BOOK -> R.string.badge_book
        ContentType.AUDIO -> R.string.badge_audio
    }
    return mode.badge(type.formatGroup(), stringResource(typeLabel), null)
}

private fun LibraryCoverBadge.badge(group: FormatGroup, type: String, file: String?): CoverBadge? = when (this) {
    LibraryCoverBadge.ICON -> CoverBadge(group.formatIcon(), null, type)
    LibraryCoverBadge.TYPE -> CoverBadge(null, type, type)
    LibraryCoverBadge.FORMAT -> file?.let { CoverBadge(null, it, it) }
    LibraryCoverBadge.ICON_FORMAT -> CoverBadge(group.formatIcon(), file, listOfNotNull(type, file).joinToString(", "))
    LibraryCoverBadge.NONE -> null
}

private fun FormatGroup.formatIcon(): ImageVector = when (this) {
    FormatGroup.BOOKS -> ActionIcons.Book
    FormatGroup.PDF -> Icons.Outlined.PictureAsPdf
    FormatGroup.COMICS -> ActionIcons.Manga
    FormatGroup.AUDIO -> Icons.Filled.Headphones
    FormatGroup.ONLINE -> Icons.Outlined.Public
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

private fun LibraryLayout.icon(): ImageVector = when (this) {
    LibraryLayout.GRID -> Icons.Default.GridView
    LibraryLayout.COMPACT_GRID -> Icons.Default.ViewModule
    LibraryLayout.DETAILED_LIST -> Icons.Outlined.ViewAgenda
    LibraryLayout.LIST -> Icons.AutoMirrored.Filled.ViewList
}

private fun LibraryLayout.label(): Int = when (this) {
    LibraryLayout.GRID -> R.string.library_grid_mode
    LibraryLayout.COMPACT_GRID -> R.string.library_layout_cover_grid
    LibraryLayout.DETAILED_LIST -> R.string.library_layout_detailed_list
    LibraryLayout.LIST -> R.string.library_list_mode
}

private fun LibraryCoverBadge.label(): Int = when (this) {
    LibraryCoverBadge.ICON -> R.string.library_badge_icon
    LibraryCoverBadge.TYPE -> R.string.library_badge_type
    LibraryCoverBadge.FORMAT -> R.string.library_badge_format
    LibraryCoverBadge.ICON_FORMAT -> R.string.library_badge_both
    LibraryCoverBadge.NONE -> R.string.library_badge_none
}

@Composable
private fun LibraryHeader(
    docked: Boolean,
    layout: LibraryLayout,
    ascending: Boolean,
    onSort: () -> Unit,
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
            androidx.compose.animation.AnimatedVisibility(
                visible = docked,
                enter = fadeIn(motionSpec(tween(160))) + androidx.compose.animation.expandHorizontally(motionSpec(tween(160))),
                exit = fadeOut(motionSpec(tween(120))) + androidx.compose.animation.shrinkHorizontally(motionSpec(tween(120))),
            ) {
                GlassIconButton(onClick = onSort) {
                    Icon(if (ascending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward, stringResource(R.string.library_sort))
                }
            }
            if (onDisplay != null) {
                var filterTrigger by remember { mutableStateOf(0) }
                Box {
                    GlassIconButton(onClick = { filterTrigger += 1; onDisplay() }) {
                        if (docked) {
                            Icon(layout.icon(), stringResource(R.string.library_view_options))
                        } else FilterAdjustIcon(
                            active = activeFilters > 0,
                            trigger = filterTrigger,
                            contentDescription = stringResource(R.string.library_view_options),
                        )
                    }
                    YomuBadge(activeFilters.toString(), visible = activeFilters > 0, modifier = Modifier.align(Alignment.TopEnd))
                }
            }
            GlassIconButton(onClick = onSearch) { Icon(ActionIcons.Search, stringResource(CoreR.string.search)) }
            menu()
        }
        // A thin strip stays visible under the title while data is flowing, also when the button is out of sight.
        if (summary.active) {
            val fraction = summary.fraction?.let { animatedFraction(it) }
            if (fraction != null) {
                YomuProgressBar(progress = fraction, modifier = Modifier.fillMaxWidth(), height = 2.dp)
            } else {
                YomuProgressBar(Modifier.fillMaxWidth(), height = 2.dp)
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
                        YomuCircularProgress(progress = fraction, modifier = ring, strokeWidth = 2.dp, trackColor = content.copy(alpha = 0.18f))
                    } else {
                        ExpressiveLoadingIndicator(modifier = ring)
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
    initialPage: Int,
    viewModel: LibraryViewModel,
    sort: LibrarySort,
    ascending: Boolean,
    layout: LibraryLayout,
    columns: Int,
    activeFilters: Int,
    onDismiss: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(initialPage) }
    val visited = remember { mutableStateListOf(page) }
    val reduce = LocalReduceMotion.current
    val unified by viewModel.unified.collectAsStateWithLifecycle()
    val shelfHidden by viewModel.shelfHidden.collectAsStateWithLifecycle()
    val showContinue by viewModel.showContinue.collectAsStateWithLifecycle()
    val headerStyle by viewModel.headerStyle.collectAsStateWithLifecycle()
    val recentRow by viewModel.recentRow.collectAsStateWithLifecycle()
    val compactPins by viewModel.compactPins.collectAsStateWithLifecycle()
    val movingControls by viewModel.movingControls.collectAsStateWithLifecycle()
    val coverBadge by viewModel.coverBadge.collectAsStateWithLifecycle()
    val showAuthor by viewModel.showAuthor.collectAsStateWithLifecycle()
    val showProgress by viewModel.showProgress.collectAsStateWithLifecycle()
    val showUnreadBadge by viewModel.showUnreadBadge.collectAsStateWithLifecycle()
    val filter by viewModel.filterState.collectAsStateWithLifecycle()
    YomuSheet(onDismiss = onDismiss) {
        // Sleek 1-row header matching CatalogSearchFilters: glass segmented tabs + close button.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            YomuSegmentedTabs(
                tabs = listOf(
                    YomuSegmentedTab("0", stringResource(R.string.library_view)),
                    YomuSegmentedTab("1", stringResource(R.string.library_sort)),
                    YomuSegmentedTab("2", stringResource(R.string.library_filter), count = activeFilters.takeIf { it > 0 }),
                ),
                selectedKey = page.toString(),
                onSelect = { key ->
                    val next = key.toInt()
                    if (next !in visited) visited.add(next)
                    page = next
                },
                glass = true,
                contentPadding = PaddingValues(vertical = Dimens.xs),
                modifier = Modifier.weight(1f),
            )
            GlassIconButton(onClick = onDismiss) {
                Icon(ActionIcons.Close, stringResource(CoreR.string.close))
            }
        }
        // Soft top-edge dissolve mask: scrolled items fade cleanly below the header without
        // an opaque bar or double-text overlap over the frosted YomuSheet surface.
        val topFadeMask = Modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val fadePx = 16.dp.toPx().coerceAtMost(size.height * 0.25f)
                val brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    (fadePx / size.height.coerceAtLeast(1f)) to Color.Black,
                    1f to Color.Black,
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(brush = brush, blendMode = BlendMode.DstIn)
                }
            }
        Box(Modifier.fillMaxWidth().height(540.dp).then(topFadeMask)) {
            visited.forEachIndexed { index, pane ->
                val active = page == pane
                val opacity = remember { Animatable(if (index == 0 || reduce) 1f else 0f) }
                LaunchedEffect(active, reduce) {
                    val target = if (active) 1f else 0f
                    if (reduce) opacity.snapTo(target)
                    else opacity.animateTo(target, tween(YomuMotion.TAB_FADE_MS, easing = YomuMotion.ScreenEase))
                }
                Column(
                    Modifier.fillMaxSize()
                        .zIndex(if (active) 1f else 0f)
                        .then(if (active) Modifier else Modifier.clearAndSetSemantics {})
                        .layout { measurable, constraints ->
                            val child = measurable.measure(constraints)
                            layout(child.width, child.height) {
                                if (active || (!reduce && opacity.value > 0f)) {
                                    child.placeWithLayer(0, 0) { alpha = if (reduce) 1f else opacity.value }
                                }
                            }
                        }
                        .verticalScroll(rememberScrollState())
                        .padding(top = Dimens.m, bottom = Dimens.m),
                    verticalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                        when (pane) {
                            0 -> {
                                FilterSection(stringResource(R.string.library_format_view)) {
                                    LibraryLayout.entries.forEach { mode ->
                                        YomuFilterChip(
                                            selected = layout == mode,
                                            onClick = { viewModel.setLayout(mode) },
                                            label = { Text(stringResource(mode.label())) },
                                            leadingIcon = { Icon(mode.icon(), null, Modifier.size(18.dp)) },
                                            shape = MaterialTheme.shapes.small,
                                        )
                                    }
                                }
                                ExpandVisibility(layout.isGrid) {
                                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                        SheetSectionHeader(stringResource(R.string.library_columns))
                                        val columnChoices = listOf(0, 2, 3, 4, 5, 6)
                                        YomuOptions(
                                            revealSelection = false,
                                            labels = columnChoices.map { count ->
                                                if (count == 0) stringResource(R.string.library_columns_auto) else count.toString()
                                            },
                                            selectedIndex = columnChoices.indexOf(columns).coerceAtLeast(0),
                                            onSelect = { viewModel.setColumns(columnChoices[it]) },
                                            modifier = Modifier.padding(horizontal = Dimens.l),
                                        )
                                    }
                                }
                                FilterSection(stringResource(R.string.library_cover_badge)) {
                                    LibraryCoverBadge.entries.forEach { mode ->
                                        Choice(stringResource(mode.label()), coverBadge == mode) { viewModel.setCoverBadge(mode) }
                                    }
                                }
                                SheetSectionHeader(stringResource(R.string.library_grouping))
                                SettingsGroup {
                                    val modes = listOf(R.string.library_sections, R.string.library_unified, R.string.library_carousel)
                                    val current = if (unified) 1 else if (shelfHidden) 0 else 2
                                    modes.forEachIndexed { idx, label ->
                                        if (idx > 0) SheetRowDivider()
                                        PreferenceItem(
                                            title = stringResource(label),
                                            onClick = {
                                                viewModel.setUnified(idx == 1)
                                                if (idx != 1) viewModel.setShelfHidden(idx == 0)
                                            },
                                            trailing = { YomuRadioButton(current == idx, onClick = null) },
                                        )
                                    }
                                }
                                SheetSectionHeader(stringResource(R.string.library_header_style))
                                YomuOptions(
                                    revealSelection = false,
                                    labels = listOf(
                                        stringResource(R.string.library_header_focus),
                                        stringResource(R.string.library_header_separate),
                                    ),
                                    selectedIndex = if (headerStyle == LibraryHeaderStyle.FOCUS) 0 else 1,
                                    onSelect = {
                                        viewModel.setHeaderStyle(
                                            if (it == 0) LibraryHeaderStyle.FOCUS else LibraryHeaderStyle.SEPARATE,
                                        )
                                    },
                                    modifier = Modifier.padding(horizontal = Dimens.l),
                                )
                                SheetSectionHeader(stringResource(R.string.library_sections_section))
                                SettingsGroup {
                                    PreferenceSwitch(stringResource(R.string.library_continue), showContinue, { viewModel.setContinue(it) })
                                    SheetRowDivider()
                                    if (showContinue) {
                                        PreferenceSwitch(stringResource(R.string.lib_recent), recentRow, { viewModel.setRecentRow(it) })
                                        SheetRowDivider()
                                    }
                                    if (headerStyle == LibraryHeaderStyle.SEPARATE) {
                                        PreferenceSwitch(stringResource(R.string.lib_compact), compactPins, { viewModel.setCompactPins(it) })
                                        SheetRowDivider()
                                    }
                                    PreferenceSwitch(stringResource(R.string.lib_move), movingControls, { viewModel.setMovingControls(it) })
                                    SheetRowDivider()
                                    PreferenceSwitch(stringResource(R.string.library_hide_finished), filter.statuses == unfinishedStatuses, { viewModel.toggleHideFinished() })
                                }
                                SheetSectionHeader(stringResource(R.string.library_card_details))
                                SettingsGroup {
                                    PreferenceSwitch(stringResource(R.string.library_show_author), showAuthor, { viewModel.setShowAuthor(it) })
                                    SheetRowDivider()
                                    PreferenceSwitch(stringResource(R.string.library_show_progress), showProgress, { viewModel.setShowProgress(it) })
                                    SheetRowDivider()
                                    PreferenceSwitch(stringResource(R.string.library_show_unread_badge), showUnreadBadge, { viewModel.setShowUnreadBadge(it) })
                                }
                            }
                            1 -> {
                                FilterSection(stringResource(R.string.library_sort_by)) {
                                    LibrarySort.entries.forEach { option ->
                                        Choice(stringResource(option.label()), option == sort) { viewModel.chooseSort(option) }
                                    }
                                }
                                SheetSectionHeader(stringResource(R.string.library_sort_direction))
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
                                if (activeFilters > 0) {
                                    YomuTextButton(onClick = viewModel::clearFilters, modifier = Modifier.align(Alignment.End).padding(end = Dimens.l)) {
                                        Text(stringResource(R.string.library_reset_all))
                                    }
                                }
                                LibraryFilterChoices(viewModel)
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
        YomuTextButton(onClick = viewModel::clearFilters) { Text(stringResource(R.string.library_reset_all)) }
    }
}

/** Resume the latest item from its card, or switch to another book from the row below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ContinueReading(
    badgeMode: LibraryCoverBadge,
    items: List<ContinueItem>,
    positions: Map<Long, Locator>,
    showProgress: Boolean,
    showAuthor: Boolean = true,
    showUnreadBadge: Boolean = true,
    onOpenBook: (Book) -> Unit,
    onContinueTitle: (Long) -> Unit,
    onBookDetails: (Book) -> Unit,
    onTitleDetails: (Long) -> Unit,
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
    val cardInteraction = remember { MutableInteractionSource() }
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
                .glassCardPress(cardInteraction)
                .clip(MaterialTheme.shapes.large)
                .combinedClickable(
                    interactionSource = cardInteraction,
                    indication = LocalIndication.current,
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
                            (place ?: first.book.authorsText.takeIf { showAuthor && it.isNotBlank() }) to first.book.progress
                        }
                        is ContinueItem.OnlineItem -> (if (showUnreadBadge) pluralStringResource(R.plurals.library_unread_chapters, first.entry.unread, first.entry.unread) else null) to first.entry.readFraction()
                    }
                    detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    if (showProgress) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                            val id = when (first) {
                                is ContinueItem.BookItem -> first.book.id
                                is ContinueItem.OnlineItem -> first.entry.id
                            }
                            val displayed = androidx.compose.runtime.key(first is ContinueItem.BookItem, id) {
                                animateFloatAsState(fraction.coerceIn(0f, 1f), motionSpec(tween(180)), label = "continue-progress")
                            }
                            YomuProgressBar(
                                progress = displayed.value,
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                height = 6.dp,
                                modifier = Modifier.weight(1f),
                            )
                            Text("${(displayed.value * 100).toInt()}%", Modifier.widthIn(min = 40.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.Solid)
                            .padding(horizontal = Dimens.m, vertical = Dimens.xs),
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
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(resumeLabel, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        val rest = items.drop(1)
        if (rest.isNotEmpty()) {
            YomuSectionHeader(
                title = stringResource(R.string.library_focus_recent),
                icon = Icons.Default.History,
                count = rest.size,
                accentBadge = true,
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = Dimens.s),
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                modifier = Modifier.padding(top = Dimens.s),
            ) {
                items(rest, key = { if (it is ContinueItem.BookItem) "cb${it.book.id}" else "co${(it as ContinueItem.OnlineItem).entry.id}" }) { item ->
                    when (item) {
                        is ContinueItem.BookItem -> BookGridItem(
                            title = item.book.title,
                            coverBadge = item.book.coverBadge(badgeMode),
                            subtitle = if (showProgress) "${(item.book.progress * 100).toInt()}%" else null,
                            cover = rememberCoverFile(item.book.coverPath),
                            progress = if (showProgress) item.book.progress else 0f,
                            modifier = Modifier.width(Dimens.coverWidth - 14.dp),
                            onClick = { onBookDetails(item.book) },
                            onDoubleClick = { onOpenBook(item.book) },
                            onLongClick = { onLongClickBook(item.book) },
                        )
                        is ContinueItem.OnlineItem -> BookGridItem(
                            title = item.entry.title,
                            coverBadge = item.entry.coverBadge(badgeMode),
                            subtitle = if (showUnreadBadge) stringResource(R.string.library_unread_short, item.entry.unread) else null,
                            cover = item.entry.coverUrl,
                            progress = if (showProgress) item.entry.readFraction() else 0f,
                            modifier = Modifier.width(Dimens.coverWidth - 14.dp),
                            onClick = { onTitleDetails(item.entry.id) },
                            onDoubleClick = { onContinueTitle(item.entry.id) },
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
internal fun OnlineShelf(
    badgeMode: LibraryCoverBadge,
    entries: List<CatalogEntry>,
    count: Int,
    showAuthor: Boolean,
    showProgress: Boolean,
    showUnreadBadge: Boolean,
    onOpen: (Long) -> Unit,
    onRead: (Long) -> Unit,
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
                        MoreActionIcon(expanded = menu, contentDescription = stringResource(CoreR.string.more), modifier = Modifier.size(20.dp))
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
                OnlineTile(
                    badgeMode, e, motionItem().width(Dimens.coverWidth), onOpen, onRead, onLongPress,
                    showAuthor = showAuthor, showProgress = showProgress, showUnreadBadge = showUnreadBadge,
                )
            }
        }
    }
}

@Composable
private fun OnlineTile(
    badgeMode: LibraryCoverBadge,
    e: CatalogEntry,
    modifier: Modifier,
    onOpen: (Long) -> Unit,
    onRead: (Long) -> Unit,
    onLongPress: (CatalogEntry) -> Unit,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    compact: Boolean = false,
    showAuthor: Boolean = true,
    showProgress: Boolean = true,
    showUnreadBadge: Boolean = true,
) {
    val tileProgress = if (showProgress) (e.readFraction().takeIf { e.lastReadAt > 0 } ?: 0f) else 0f
    val tileBadge = if (showUnreadBadge && e.readingState != ReadingStatus.FINISHED && e.unread > 0) e.unread.toString() else null
    val tileSubtitle = if (showAuthor) e.author else null
    if (compact) {
        LibraryCoverGridItem(
            title = e.title,
            coverBadge = e.coverBadge(badgeMode),
            subtitle = tileSubtitle,
            cover = e.coverUrl,
            progress = tileProgress,
            finished = e.readingState == ReadingStatus.FINISHED,
            badge = tileBadge,
            selected = selected,
            selectionMode = selectionMode,
            modifier = modifier,
            onClick = { onOpen(e.id) },
            onDoubleClick = { onRead(e.id) },
            onLongClick = { onLongPress(e) },
        )
    } else {
        BookGridItem(
            title = e.title,
            coverBadge = e.coverBadge(badgeMode),
            subtitle = tileSubtitle,
            cover = e.coverUrl,
            progress = tileProgress,
            finished = e.readingState == ReadingStatus.FINISHED,
            badge = tileBadge,
            selected = selected,
            selectionMode = selectionMode,
            modifier = modifier,
            onClick = { onOpen(e.id) },
            onDoubleClick = { onRead(e.id) },
            onLongClick = { onLongPress(e) },
        )
    }
}

@Composable
private fun NoBooksCard(onImport: () -> Unit) {
    YomuCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.s, vertical = Dimens.s),
    ) {
        Row(Modifier.padding(Dimens.l), horizontalArrangement = Arrangement.spacedBy(Dimens.l), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).glassFinish(GlassFinishRole.Tool, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.AutoStories, null, tint = MaterialTheme.colorScheme.primary)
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
private fun BulkActionLabeled(icon: @Composable (Modifier) -> Unit, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptic = rememberHaptic()
    Column(
        modifier.heightIn(min = Dimens.touch).clip(CircleShape).clickable { haptic.confirm(); onClick() }
            .padding(horizontal = Dimens.xs, vertical = Dimens.xs)
            .semantics(mergeDescendants = true) { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon(Modifier.size(22.dp))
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

private fun FormatGroup.label(): Int = when (this) {
    FormatGroup.BOOKS -> R.string.format_books
    FormatGroup.PDF -> R.string.format_pdf
    FormatGroup.COMICS -> R.string.format_comics
    FormatGroup.AUDIO -> R.string.format_audio
    FormatGroup.ONLINE -> R.string.format_online
}

/** Geometric placeholder matching [BookGridItem] dimensions so Paging placeholders never collapse scroll offsets. */
@Composable
private fun BookGridPlaceholder() {
    Column(Modifier.padding(Dimens.xs)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainer),
        )
        Spacer(Modifier.height(62.dp))
    }
}

/** Geometric placeholder matching [BookListItem] row height while a Paging window reloads. */
@Composable
private fun BookListPlaceholder() {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.touch)
            .padding(horizontal = Dimens.l, vertical = Dimens.s),
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(56.dp)
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceContainer),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.fillMaxWidth(0.7f).height(16.dp).clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.surfaceContainer))
            Box(Modifier.fillMaxWidth(0.45f).height(12.dp).clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.surfaceContainerLow))
        }
    }
}

/** An immutable mapping from visible keys back to their original Paging indices. */
internal class LibraryWindow(
    local: List<Book>,
    online: List<CatalogEntry>,
    sort: LibrarySort,
    ascending: Boolean,
    unified: Boolean,
    pins: Set<String>,
    private val before: Int,
    total: Int,
    pinnedBooks: List<Book> = emptyList(),
) {
    private val positions = local.withIndex().associate { it.value.id to before + it.index }
    private val projected = if (unified && online.isNotEmpty()) LibraryProjection.order(local, online, sort, ascending)
        else local.map { LibraryProjectionItem.Local(it) }
    val pinned = projected.filter { it.identity.key in pins } + pinnedBooks
        .filter { it.id !in positions && LibraryProjectionKey.Book(it.id).key in pins }
        .map { LibraryProjectionItem.Local(it) }
    private val rows = if (pinned.isEmpty()) projected else projected.filterNot { it.identity.key in pins }
    val size = total - local.size + rows.size
    private fun row(position: Int) = rows.getOrNull(position - before)
    fun key(position: Int): String = row(position)?.identity?.key ?: "empty-$position"
    fun type(position: Int): String = when (row(position)) {
        is LibraryProjectionItem.Local -> "book"
        is LibraryProjectionItem.Online -> "online"
        null -> "book-placeholder"
    }
    fun online(position: Int) = (row(position) as? LibraryProjectionItem.Online)?.entry
    fun localIndex(position: Int): Int = when (val item = row(position)) {
        is LibraryProjectionItem.Local -> positions.getValue(item.book.id)
        is LibraryProjectionItem.Online -> -1
        null -> if (position < before) position else position - rows.size + positions.size
    }
}

@Composable
private fun LibraryControls(
    count: Int,
    sort: LibrarySort,
    ascending: Boolean,
    layout: LibraryLayout,
    onSort: () -> Unit,
    onView: () -> Unit,
) {
    val title = stringResource(R.string.lib_main)
    val sortLabel = stringResource(sort.label())
    val typography = MaterialTheme.typography
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Reserve room for the count, both icons, their padding and the row gaps.
        val textWidth = measurer.measure(title, typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)).size.width +
            measurer.measure(count.toString(), typography.labelMedium).size.width +
            measurer.measure(sortLabel, typography.labelLarge).size.width
        val compactSort = with(LocalDensity.current) { textWidth.toDp() + 136.dp > maxWidth }
        Row(
            Modifier.fillMaxWidth().padding(start = Dimens.s, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Text(
                    title,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        count.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Dimens.s, vertical = 2.dp),
                    )
                }
            }
            if (compactSort) {
                GlassIconButton(onClick = onSort) {
                    Icon(
                        if (ascending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                        "${stringResource(R.string.library_sort)}, $sortLabel",
                    )
                }
            } else {
                GlassPill(onClick = onSort) {
                    Row(
                        Modifier.padding(horizontal = Dimens.m, vertical = Dimens.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        Icon(
                            if (ascending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                            stringResource(R.string.library_sort),
                            Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            sortLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            GlassIconButton(onClick = onView) {
                Icon(layout.icon(), stringResource(R.string.library_layout))
            }
        }
    }
}

@Composable
private fun LibraryPins(
    pins: List<LibraryProjectionItem>,
    badgeMode: LibraryCoverBadge,
    showProgress: Boolean,
    showAuthor: Boolean,
    showUnreadBadge: Boolean,
    compact: Boolean,
    onBook: (Book) -> Unit,
    bookWheel: (Book) -> Unit,
    onTitle: (Long) -> Unit,
    titleWheel: (CatalogEntry) -> Unit,
    onRead: (Book) -> Unit,
    onReadOnline: (Long) -> Unit,
) {
    YomuSectionHeader(title = stringResource(R.string.lib_pins), icon = Icons.Default.PushPin, count = pins.size, accentBadge = true)
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(if (compact) 0.dp else Dimens.s),
        contentPadding = PaddingValues(horizontal = if (compact) Dimens.s - Dimens.xs else Dimens.s),
    ) {
        items(pins, key = { it.identity.key }) { item ->
            val local = (item as? LibraryProjectionItem.Local)?.book
            val online = (item as? LibraryProjectionItem.Online)?.entry
            val cover = if (local != null) rememberCoverFile(local.coverPath) else online?.coverUrl
            val open = { if (local != null) onBook(local) else onTitle(requireNotNull(online).id) }
            val read = { if (local != null) onRead(local) else onReadOnline(requireNotNull(online).id) }
            val wheel = { if (local != null) bookWheel(local) else titleWheel(requireNotNull(online)) }
            val progress = item.progress.coerceIn(0f, 1f)
            val unread = if (showUnreadBadge && online != null && online.unread > 0) {
                pluralStringResource(R.plurals.library_unread_chapters, online.unread, online.unread)
            } else null
            if (compact) {
                FocusMiniTile(
                    count = pins.size,
                    title = item.title,
                    detail = unread ?: item.authors.takeIf { showAuthor && pins.size == 1 },
                    progress = progress.takeIf { showProgress && unread == null },
                    cover = cover,
                    onClick = open,
                    onDoubleClick = read,
                    onLongClick = wheel,
                )
            } else {
                BookGridItem(
                    title = item.title,
                    subtitle = unread ?: if (showProgress) "${(progress * 100).toInt()}%" else null,
                    cover = cover,
                    progress = if (showProgress) progress else 0f,
                    coverBadge = local?.coverBadge(badgeMode) ?: online?.coverBadge(badgeMode),
                    onClick = open,
                    onDoubleClick = read,
                    onLongClick = wheel,
                    modifier = Modifier.width(110.dp),
                )
            }
        }
    }
}

/** Cover-overlay grid tile (compact grid) with gradient scrim so titles remain legible over any cover. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryCoverGridItem(
    title: String,
    subtitle: String?,
    cover: Any?,
    progress: Float,
    modifier: Modifier = Modifier,
    badge: String? = null,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    highlighted: Boolean = false,
    finished: Boolean = false,
    coverBadge: CoverBadge? = null,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val borderWidth by animateDpAsState(
        targetValue = if (selected || highlighted) 3.dp else 0.dp,
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_MARK_MS, easing = YomuMotion.IconEase)),
        label = "cover-grid-border",
    )
    val border = if (borderWidth > 0.dp) Modifier.border(borderWidth, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small) else Modifier
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .padding(Dimens.xs)
            .clip(MaterialTheme.shapes.small)
            .then(border)
            .pressPulse(interaction, scaleOnPress = onLongClick != null || selectionMode, pulseShape = MaterialTheme.shapes.small)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onDoubleClick = if (selectionMode) null else onDoubleClick,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(title, subtitle?.takeIf { it.isNotBlank() }, badge, coverBadge?.description).joinToString(", ")
                this.selected = selected
            },
    ) {
        CoverImage(cover, title, Modifier.fillMaxWidth(), placeholderStyle = CoverPlaceholderStyle.BOOK_BACKGROUND)
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.48f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.84f),
                    ),
                ),
        )
        if (badge != null) {
            Text(
                badge,
                style = MaterialTheme.typography.labelSmall,
                color = yomuAccentContentColor(),
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                    .background(yomuAccentContainerColor(), RoundedCornerShape(50))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        val markScale by animateFloatAsState(
            targetValue = if (selectionMode || finished) 1f else 0f,
            animationSpec = motionSpec(tween(YomuMotion.SELECTION_MARK_MS, easing = YomuMotion.IconEase)),
            label = "cover-grid-mark",
        )
        if (markScale > 0.01f) {
            val checked = if (selectionMode) selected else finished
            val markTint by animateColorAsState(
                targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
                label = "cover-grid-mark-tint",
            )
            Icon(
                if (checked) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = null,
                tint = markTint,
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                    .graphicsLayer { alpha = markScale; scaleX = markScale; scaleY = markScale }
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(50)).size(22.dp),
            )
        } else if (coverBadge != null) {
            CoverBadgeLabel(coverBadge, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, bottom = if (progress > 0f && progress < 1f) 9.dp else 8.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (progress > 0f && progress < 1f) {
            YomuProgressBar(
                progress = progress,
                trackColor = Color.White.copy(alpha = 0.25f),
                height = 3.dp,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            )
        }
    }
}

/** Detailed card list item with clean cover, inline format-icon pill, metadata chips, and quick action. */
@OptIn(ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LibraryDetailedListItem(
    title: String,
    subtitle: String?,
    cover: Any?,
    progress: Float,
    modifier: Modifier = Modifier,
    formatIcon: ImageVector? = null,
    formatLabel: String? = null,
    chips: List<String> = emptyList(),
    tags: List<String> = emptyList(),
    badge: String? = null,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val bg by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            highlighted -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "detailed-list-bg",
    )
    val interaction = remember { MutableInteractionSource() }
    val extraPills = remember(chips, tags, formatLabel) {
        (chips + tags.take(2).map { "#$it" })
            .filter { it.isNotBlank() && !it.equals(formatLabel, ignoreCase = true) }
            .distinct()
            .take(3)
    }
    YomuCard(
        color = bg,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l, vertical = Dimens.xs)
            .glassCardPress(interaction)
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onDoubleClick = if (selectionMode) null else onDoubleClick,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(
                    title,
                    subtitle?.takeIf { it.isNotBlank() },
                    formatLabel?.takeIf { it.isNotBlank() },
                    extraPills.joinToString(", ").ifBlank { null },
                    badge,
                ).joinToString(", ")
                this.selected = selected
            },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Dimens.m),
            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                val markTint by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
                    label = "detailed-mark-tint",
                )
                Icon(
                    if (selected) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = markTint,
                    modifier = Modifier.size(24.dp),
                )
            }
            Box(Modifier.width(72.dp).clip(RoundedCornerShape(12.dp))) {
                CoverImage(cover, title, Modifier.fillMaxWidth())
                if (badge != null) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = yomuAccentContentColor(),
                        modifier = Modifier.align(Alignment.TopStart).padding(5.dp)
                            .background(yomuAccentContainerColor(), CircleShape)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (formatIcon != null || !formatLabel.isNullOrBlank() || extraPills.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        if (formatIcon != null || !formatLabel.isNullOrBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    formatIcon?.let {
                                        Icon(it, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                                    }
                                    formatLabel?.takeIf { it.isNotBlank() }?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                        extraPills.forEach { pill ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    pill,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
                if (progress > 0f) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        YomuProgressBar(
                            progress = progress.coerceIn(0f, 1f),
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            height = 4.dp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}


/** Unified Focus Hub card: compact Continue reading + switchable Pinned / Recent mini-rail in one clean container. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryFocusHub(
    continueItems: List<ContinueItem>,
    positions: Map<Long, Locator>,
    recentEnabled: Boolean,
    pins: List<LibraryProjectionItem>,
    showProgress: Boolean,
    showAuthor: Boolean = true,
    showUnreadBadge: Boolean = true,
    onOpenBook: (Book) -> Unit,
    onBookDetails: (Book) -> Unit,
    onContinueOnline: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    onLongClickBook: (Book) -> Unit,
    onLongClickOnline: (CatalogEntry) -> Unit,
) {
    val first = continueItems.firstOrNull()
    val recentRest = remember(continueItems, recentEnabled) {
        if (recentEnabled) continueItems.drop(1) else emptyList()
    }
    val hasPins = pins.isNotEmpty()
    val hasRecent = recentRest.isNotEmpty()
    if (first == null && !hasPins && !hasRecent) return

    var selectedShelf by rememberSaveable { mutableStateOf(0) }
    val activeTab = when {
        !hasPins -> 1
        !hasRecent -> 0
        else -> selectedShelf
    }
    val shelfSwipe = rememberTabSwipeState(
        tabIndex = activeTab,
        tabCount = 2,
        enabled = hasPins && hasRecent,
        onSelectTab = { selectedShelf = it },
    )
    val pinnedScroll = rememberLazyListState()
    val recentScroll = rememberLazyListState()
    val colors = MaterialTheme.colorScheme

    Surface(
        shape = MaterialTheme.shapes.large,
        color = lerp(colors.surfaceContainer, colors.surfaceContainerHigh, 0.5f),
        contentColor = colors.onSurface,
        border = yomuCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.s, vertical = Dimens.xs),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().tabSwipeContainer(shelfSwipe)
                .padding(top = if (first == null) Dimens.s else 0.dp, bottom = Dimens.m),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            if (first != null) {
                val isAudio = when (first) {
                    is ContinueItem.BookItem -> first.book.format.isAudio
                    is ContinueItem.OnlineItem -> first.entry.type == ContentType.AUDIO
                }
                val resumeLabel = stringResource(if (isAudio) R.string.details_continue_listening else R.string.library_continue)
                val (title, cover) = when (first) {
                    is ContinueItem.BookItem -> first.book.title to rememberCoverFile(first.book.coverPath)
                    is ContinueItem.OnlineItem -> first.entry.title to first.entry.coverUrl
                }
                val (detail, fraction) = when (first) {
                    is ContinueItem.BookItem -> {
                        val place = positions[first.book.id]?.let { continuePlace(first.book, it) }
                        (place ?: first.book.authorsText.takeIf { showAuthor && it.isNotBlank() }) to first.book.progress
                    }
                    is ContinueItem.OnlineItem -> (if (showUnreadBadge) pluralStringResource(R.plurals.library_unread_chapters, first.entry.unread, first.entry.unread) else null) to first.entry.readFraction()
                }
                val openFirst = {
                    when (first) {
                        is ContinueItem.BookItem -> onOpenBook(first.book)
                        is ContinueItem.OnlineItem -> onContinueOnline(first.entry.id)
                    }
                }
                val rowInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            interactionSource = rowInteraction,
                            indication = LocalIndication.current,
                            onClickLabel = resumeLabel,
                            onClick = openFirst,
                            onLongClick = {
                                when (first) {
                                    is ContinueItem.BookItem -> onLongClickBook(first.book)
                                    is ContinueItem.OnlineItem -> onLongClickOnline(first.entry)
                                }
                            },
                        )
                        .padding(start = Dimens.m, top = Dimens.m, end = Dimens.m),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(52.dp)) {
                        CoverImage(
                            cover,
                            title,
                            Modifier.fillMaxWidth().clearAndSetSemantics {},
                            compactFallback = true,
                            shape = FocusCoverShape,
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            resumeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (showProgress) {
                            val id = when (first) {
                                is ContinueItem.BookItem -> first.book.id
                                is ContinueItem.OnlineItem -> first.entry.id
                            }
                            val displayed = androidx.compose.runtime.key(first is ContinueItem.BookItem, id) {
                                animateFloatAsState(fraction.coerceIn(0f, 1f), motionSpec(tween(180)), label = "focus-progress")
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                            ) {
                                YomuProgressBar(
                                    progress = displayed.value,
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    height = 4.dp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "${(displayed.value * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else if (!detail.isNullOrBlank()) {
                            Text(
                                detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            if (hasPins || hasRecent) {
                FocusShelfTabs(
                    pinnedCount = pins.size,
                    recentCount = recentRest.size,
                    activeTab = activeTab,
                    onSelect = shelfSwipe::switchTo,
                    modifier = Modifier.padding(horizontal = Dimens.m),
                )
                LazyRow(
                    state = if (activeTab == 0) pinnedScroll else recentScroll,
                    // Each cell contributes half the gap to the outside inset as well.
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.m - Dimens.xs)
                        .clipToBounds().tabSwipeOffset(shelfSwipe),
                ) {
                    if (activeTab == 0 && hasPins) {
                        items(pins, key = { "fp-${it.identity.key}" }) { item ->
                            val local = (item as? LibraryProjectionItem.Local)?.book
                            val online = (item as? LibraryProjectionItem.Online)?.entry
                            val cover = if (local != null) rememberCoverFile(local.coverPath) else online?.coverUrl
                            val progress = item.progress.coerceIn(0f, 1f)
                            val unread = if (showUnreadBadge && online != null && online.unread > 0) {
                                pluralStringResource(R.plurals.library_unread_chapters, online.unread, online.unread)
                            } else null
                            FocusMiniTile(
                                count = pins.size,
                                title = item.title,
                                detail = unread ?: item.authors.takeIf { showAuthor && pins.size == 1 },
                                progress = progress.takeIf { showProgress && unread == null },
                                cover = cover,
                                onClick = { if (local != null) onBookDetails(local) else onOpenTitle(requireNotNull(online).id) },
                                onDoubleClick = { if (local != null) onOpenBook(local) else onContinueOnline(requireNotNull(online).id) },
                                onLongClick = { if (local != null) onLongClickBook(local) else onLongClickOnline(requireNotNull(online)) },
                            )
                        }
                    } else if (hasRecent) {
                        items(
                            recentRest,
                            key = { if (it is ContinueItem.BookItem) "frb-${it.book.id}" else "fro-${(it as ContinueItem.OnlineItem).entry.id}" },
                        ) { item ->
                            when (item) {
                                is ContinueItem.BookItem -> FocusMiniTile(
                                    count = recentRest.size,
                                    title = item.book.title,
                                    detail = item.book.authorsText.takeIf { showAuthor && recentRest.size == 1 },
                                    progress = item.book.progress.takeIf { showProgress },
                                    cover = rememberCoverFile(item.book.coverPath),
                                    onClick = { onBookDetails(item.book) },
                                    onDoubleClick = { onOpenBook(item.book) },
                                    onLongClick = { onLongClickBook(item.book) },
                                )
                                is ContinueItem.OnlineItem -> FocusMiniTile(
                                    count = recentRest.size,
                                    title = item.entry.title,
                                    detail = if (showUnreadBadge) stringResource(R.string.library_unread_short, item.entry.unread) else null,
                                    progress = null,
                                    cover = item.entry.coverUrl,
                                    onClick = { onOpenTitle(item.entry.id) },
                                    onDoubleClick = { onContinueOnline(item.entry.id) },
                                    onLongClick = { onLongClickOnline(item.entry) },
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
private fun FocusShelfTabs(
    pinnedCount: Int,
    recentCount: Int,
    activeTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (pinnedCount == 0 || recentCount == 0) {
        val pinned = pinnedCount > 0
        YomuSectionHeader(
            title = stringResource(if (pinned) R.string.lib_pins else R.string.library_focus_recent),
            icon = if (pinned) Icons.Default.PushPin else Icons.Default.History,
            count = if (pinned) pinnedCount else recentCount,
            accentBadge = true,
            modifier = modifier.semantics(mergeDescendants = true) { heading() },
            contentPadding = PaddingValues(0.dp),
        )
        return
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val position = animateFloatAsState(
        targetValue = activeTab.toFloat(),
        animationSpec = motionSpec(YomuMotion.segmentedSpring()),
        label = "focus-shelf",
    )
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Keep both counts visible without breaking long translated words in half.
        val compactLabels = maxWidth < 240.dp * LocalDensity.current.fontScale
        Box(
            Modifier.matchParentSize()
                .padding(vertical = Dimens.xs)
                .glassFinish(GlassFinishRole.Search, CircleShape, GlassBackdrop.Solid)
                .padding(Dimens.xxs),
        ) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(0.5f)
                    .graphicsLayer {
                        val direction = if (rtl) -1f else 1f
                        translationX = direction * size.width * position.value.coerceIn(0f, 1f)
                    }
                    .glassAccent(),
            )
        }
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (index in 0..1) {
                val count = if (index == 0) pinnedCount else recentCount
                val label = stringResource(if (index == 0) R.string.lib_pins else R.string.library_focus_recent)
                val selected = index == activeTab
                val tint = if (selected) glassAccentContentColor() else MaterialTheme.colorScheme.onSurfaceVariant
                Row(
                    modifier = Modifier.weight(1f).heightIn(min = Dimens.touch)
                        .clip(CircleShape).selectable(
                            selected = selected, role = Role.Tab, onClick = { onSelect(index) },
                        )
                        .padding(horizontal = Dimens.s, vertical = Dimens.m),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (index == 0) Icons.Default.PushPin else Icons.Default.History,
                        if (compactLabels) label else null,
                        Modifier.size(if (compactLabels) Dimens.xl else 16.dp),
                        tint,
                    )
                    Text(
                        if (compactLabels) count.toString() else "$label $count",
                        color = tint,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

private val FocusCoverShape = RoundedCornerShape(Dimens.s)
private val FocusTileShape = RoundedCornerShape(Dimens.s + Dimens.xxs)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LazyItemScope.FocusMiniTile(
    count: Int,
    title: String,
    detail: String?,
    progress: Float?,
    cover: Any?,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val single = count == 1
    val fraction = progress?.coerceIn(0f, 1f)
    val largeText = LocalDensity.current.fontScale > 1.25f
    Surface(
        shape = FocusTileShape,
        color = lerp(colors.surfaceContainerLow, colors.surfaceContainer, 0.75f),
        contentColor = colors.onSurface,
        border = yomuCardBorder(),
        modifier = Modifier
            // Show the leading edge of the next cover only when the shelf scrolls.
            .fillParentMaxWidth(when (count) {
                1 -> 1f
                2 -> 0.5f
                else -> if (largeText) 0.82f else 0.45f
            })
            .padding(horizontal = Dimens.xs)
            .glassCardPress(interaction)
            .clip(FocusTileShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onDoubleClick = onDoubleClick,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(start = Dimens.xxs, end = Dimens.s, top = Dimens.xxs, bottom = Dimens.xxs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(40.dp)) {
                CoverImage(
                    cover,
                    title,
                    Modifier.fillMaxWidth().clearAndSetSemantics {},
                    compactFallback = true,
                    shape = FocusCoverShape,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = if (single) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (single) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!single && fraction != null && detail.isNullOrBlank()) {
                    FocusProgress(fraction, compact = true)
                } else if (!detail.isNullOrBlank()) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (single && fraction != null) {
                FocusProgress(fraction, compact = false, modifier = Modifier.padding(end = Dimens.xs))
            }
        }
    }
}

@Composable
private fun FocusProgress(fraction: Float, compact: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (LocalDensity.current.fontScale <= 1.25f) {
            if (fraction >= 1f) {
                Icon(Icons.Filled.CheckCircle, null, Modifier.size(if (compact) 16.dp else 20.dp), colors.primary)
            } else {
                YomuCircularProgress(
                    progress = fraction,
                    modifier = Modifier.size(if (compact) 14.dp else 18.dp).clearAndSetSemantics {},
                    strokeWidth = if (compact) 1.5.dp else Dimens.xxs,
                )
            }
        }
        Text(
            "${(fraction * 100).toInt()}%",
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** Upgraded compact List row: clean cover, inline format-icon pill, trailing unread badge or %, no redundant (i) button. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryCompactListItem(
    title: String,
    subtitle: String?,
    cover: Any?,
    progress: Float,
    modifier: Modifier = Modifier,
    formatIcon: ImageVector? = null,
    formatLabel: String? = null,
    badge: String? = null,
    showProgress: Boolean = true,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val bg by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.secondaryContainer
            highlighted -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> Color.Transparent
        },
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "compact-list-bg",
    )
    val interaction = remember { MutableInteractionSource() }
    Column(modifier.fillMaxWidth().background(bg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressPulse(interaction, scaleOnPress = false)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onDoubleClick = if (selectionMode) null else onDoubleClick,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = listOfNotNull(title, subtitle?.takeIf { it.isNotBlank() }, formatLabel, badge).joinToString(", ")
                    this.selected = selected
                }
                .heightIn(min = Dimens.touch)
                .padding(horizontal = Dimens.l, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                val markTint by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
                    label = "compact-list-mark-tint",
                )
                Icon(
                    if (selected) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = markTint,
                    modifier = Modifier.size(22.dp),
                )
            }
            Box(Modifier.width(46.dp)) {
                CoverImage(
                    cover,
                    title,
                    Modifier.fillMaxWidth(),
                    compactFallback = true,
                    shape = RoundedCornerShape(8.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (badge != null) {
                        Text(
                            badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = yomuAccentContentColor(),
                            modifier = Modifier
                                .background(yomuAccentContainerColor(), CircleShape)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    } else if (showProgress && progress > 0f) {
                        Text(
                            "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (formatIcon != null || !formatLabel.isNullOrBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                formatIcon?.let {
                                    Icon(it, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                                formatLabel?.takeIf { it.isNotBlank() }?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    subtitle?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (showProgress && progress > 0f && progress < 1f) {
                    YomuProgressBar(
                        progress = progress.coerceIn(0f, 1f),
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        height = 3.dp,
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    )
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = Dimens.l + 46.dp + Dimens.m, end = Dimens.l),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f),
        )
    }
}

@Composable
internal fun LibraryGrid(
    badgeMode: LibraryCoverBadge,
    gridState: LazyGridState,
    listState: LazyListState,
    books: LazyPagingItems<Book>,
    showBooks: Boolean,
    batchImport: Boolean,
    layout: LibraryLayout,
    headerStyle: LibraryHeaderStyle,
    focusContinueItems: List<ContinueItem>,
    focusPositions: Map<Long, Locator>,
    focusRecentEnabled: Boolean,
    onFocusContinueOnline: (Long) -> Unit,
    columns: Int,
    showAuthor: Boolean,
    showProgress: Boolean,
    showUnreadBadge: Boolean,
    topInset: Dp,
    selection: Set<Long>,
    selectionMode: Boolean,
    /** The book open in the details pane of a wide window: its tile keeps the outline. */
    highlightBookId: Long? = null,
    /** Selected online entries; a separate key space from [selection], which holds local book ids. */
    onlineSelection: Set<Long> = emptySet(),
    onlineTiles: List<CatalogEntry>,
    unified: Boolean,
    ascending: Boolean,
    pins: Set<String>,
    pinnedOnline: List<CatalogEntry>,
    pinnedBooks: List<Book>,
    compactPins: Boolean,
    controlsEnabled: Boolean,
    openSort: () -> Unit,
    openView: () -> Unit,
    header: @Composable () -> Unit,
    footer: @Composable () -> Unit = {},
    sectionLabels: Boolean,
    onOpenTitle: (Long) -> Unit,
    onOnlineLongPress: (CatalogEntry) -> Unit,
    onClick: (Book) -> Unit,
    onQuickOpen: (Book) -> Unit,
    onLongClick: (Book) -> Unit,
    sort: LibrarySort,
    swipeEnabled: Boolean,
    onToggleRead: (Book) -> Unit,
    onRemove: (Book) -> Unit,
    /** Drag-after-long-press gesture that opens and steers the wheel, per book. */
    bookDrag: @Composable (Book) -> Modifier = { Modifier },
) {
    val grid = layout.isGrid
    val bookCount = if (showBooks) books.itemCount else 0
    val snapshot = books.itemSnapshotList
    // Project only loaded rows. Keep the original Paging indices for access hints and placeholders.
    val window = remember(snapshot, onlineTiles, sort, ascending, unified, pins, showBooks, pinnedBooks) {
        LibraryWindow(
            if (showBooks) snapshot.items else emptyList(), onlineTiles, sort, ascending, unified, pins,
            if (showBooks) snapshot.placeholdersBefore else 0, bookCount, pinnedBooks,
        )
    }
    val pinnedRows = remember(window, pinnedOnline, sort, ascending) {
        (window.pinned + pinnedOnline.map { LibraryProjectionItem.Online(it) })
            .sortedWith(LibraryProjection.comparator(sort, ascending))
    }
    val separateOnline = !unified && onlineTiles.isNotEmpty()
    val leading = 1 + (if (separateOnline) onlineTiles.size + (if (sectionLabels || bookCount == 0) 1 else 0) else 0) +
        (if (sectionLabels && bookCount > 0) 1 else 0)
    val heading: @Composable () -> Unit = {
        Column {
            if (headerStyle == LibraryHeaderStyle.FOCUS) {
                LibraryFocusHub(
                    continueItems = focusContinueItems,
                    positions = focusPositions,
                    recentEnabled = focusRecentEnabled,
                    pins = pinnedRows,
                    showProgress = showProgress,
                    showAuthor = showAuthor,
                    showUnreadBadge = showUnreadBadge,
                    onOpenBook = onQuickOpen,
                    onBookDetails = onClick,
                    onContinueOnline = onFocusContinueOnline,
                    onOpenTitle = onOpenTitle,
                    onLongClickBook = onLongClick,
                    onLongClickOnline = onOnlineLongPress,
                )
            }
            header()
            if (headerStyle == LibraryHeaderStyle.SEPARATE && pinnedRows.isNotEmpty()) {
                LibraryPins(pinnedRows, badgeMode, showProgress, showAuthor, showUnreadBadge, compactPins, onClick, onLongClick, onOpenTitle, onOnlineLongPress, onQuickOpen, onFocusContinueOnline)
            }
            if (controlsEnabled && (window.size > 0 || separateOnline)) {
                LibraryControls(window.size + if (separateOnline) onlineTiles.size else 0, sort, ascending, layout, openSort, openView)
            }
        }
    }
    val dateFormat = rememberMonthFormat()
    val resources = LocalResources.current
    // The fast scroller asks for a label while the paging snapshot may already be empty: peek() throws on an index
    // outside it, so the live count is checked first.
    val label: (Int) -> String? = { i ->
        val index = window.localIndex(i - leading)
        if (index >= 0 && index < books.itemCount) books.peek(index)?.fastScrollLabel(sort, dateFormat, resources) else null
    }
    val scrollDescription = stringResource(R.string.library_fast_scroll)
    // Both layouts use the same sequence of header, section labels and book keys.
    val layoutModifier = Modifier.fillMaxSize().layoutChangeMotion(layout)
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
        Box(layoutModifier) {
            LazyVerticalGrid(
                state = gridState,
                columns = if (columns <= 0) GridCells.Adaptive(Dimens.gridMin) else GridCells.Fixed(columns),
                contentPadding = PaddingValues(start = Dimens.s, top = topInset, end = Dimens.s, bottom = navBarBottomPadding(96.dp)),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { heading() }
                if (separateOnline) {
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
                            badgeMode,
                            item, motionItem(), onOpenTitle, onFocusContinueOnline, onOnlineLongPress,
                            selected = selectionMode && item.id in onlineSelection,
                            selectionMode = selectionMode,
                            compact = layout == LibraryLayout.COMPACT_GRID,
                            showAuthor = showAuthor,
                            showProgress = showProgress,
                            showUnreadBadge = showUnreadBadge,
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
                items(window.size, key = window::key, contentType = window::type) { position ->
                    val e = window.online(position)
                    if (e != null) {
                        OnlineTile(
                            badgeMode, e, motionItem(), onOpenTitle, onFocusContinueOnline, onOnlineLongPress,
                            selected = selectionMode && e.id in onlineSelection,
                            selectionMode = selectionMode,
                            compact = layout == LibraryLayout.COMPACT_GRID,
                            showAuthor = showAuthor,
                            showProgress = showProgress,
                            showUnreadBadge = showUnreadBadge,
                        )
                        return@items
                    }
                    val index = window.localIndex(position)
                    val book = if (index in 0 until books.itemCount) books[index] else null
                    if (book == null) {
                        BookGridPlaceholder()
                        return@items
                    }
                    val tileMod = (if (batchImport) Modifier else motionItem()).then(bookDrag(book))
                    val tileSubtitle = if (showAuthor) book.authorsText else null
                    val tileProgress = if (showProgress) book.progress else 0f
                    if (layout == LibraryLayout.COMPACT_GRID) {
                        LibraryCoverGridItem(
                            title = book.title,
                            subtitle = tileSubtitle,
                            cover = rememberCoverFile(book.coverPath),
                            progress = tileProgress,
                            coverBadge = book.coverBadge(badgeMode),
                            selected = book.id in selection,
                            selectionMode = selectionMode,
                            highlighted = book.id == highlightBookId,
                            finished = book.status == ReadingStatus.FINISHED,
                            onClick = { onClick(book) },
                            onDoubleClick = { onQuickOpen(book) },
                            onLongClick = { onLongClick(book) },
                            modifier = tileMod,
                        )
                    } else {
                        BookGridItem(
                            title = book.title,
                            subtitle = tileSubtitle,
                            cover = rememberCoverFile(book.coverPath),
                            progress = tileProgress,
                            coverBadge = book.coverBadge(badgeMode),
                            selected = book.id in selection,
                            selectionMode = selectionMode,
                            highlighted = book.id == highlightBookId,
                            finished = book.status == ReadingStatus.FINISHED,
                            onClick = { onClick(book) },
                            onDoubleClick = { onQuickOpen(book) },
                            onLongClick = { onLongClick(book) },
                            readLabel = stringResource(R.string.library_details),
                            modifier = tileMod,
                        )
                    }
                }
                item(key = "footer", span = { GridItemSpan(maxLineSpan) }, contentType = "footer") { Column { footer() } }
            }
            FastScroller(gridState.asFastScrollTarget(), scrollDescription, Modifier.align(Alignment.CenterEnd).padding(top = topInset, bottom = navBarBottomPadding(96.dp)), label)
        }
    } else {
        app.yomu.core.ui.components.OnTabReselect { reduced ->
            if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        }
        val detailed = layout == LibraryLayout.DETAILED_LIST
        Box(layoutModifier) {
            LazyColumn(state = listState, contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(96.dp)), modifier = Modifier.fillMaxSize()) {
                item(key = "header", contentType = "header") { heading() }
                if (separateOnline) {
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
                        val onlineProgress = if (showProgress) (e.readFraction().takeIf { e.lastReadAt > 0 } ?: 0f) else 0f
                        val onlineMeta = e.personal.status?.let { stringResource(it.label()) }
                            ?: if (e.unread > 0) pluralStringResource(R.plurals.library_unread_chapters, e.unread, e.unread) else null
                        if (detailed) {
                            LibraryDetailedListItem(
                                title = e.title,
                                subtitle = if (showAuthor) e.author else null,
                                cover = e.coverUrl,
                                progress = onlineProgress,
                                formatIcon = e.type.formatGroup().formatIcon(),
                                formatLabel = stringResource(R.string.library_online),
                                chips = listOfNotNull(onlineMeta),
                                badge = if (showUnreadBadge && e.readingState != ReadingStatus.FINISHED && e.unread > 0) e.unread.toString() else null,
                                selected = selectionMode && e.id in onlineSelection,
                                selectionMode = selectionMode,
                                onClick = { onOpenTitle(e.id) },
                                onDoubleClick = { onFocusContinueOnline(e.id) },
                                onLongClick = { onOnlineLongPress(e) },
                                modifier = motionItem(),
                            )
                        } else {
                            LibraryCompactListItem(
                                title = e.title,
                                subtitle = if (showAuthor) (e.author ?: onlineMeta) else onlineMeta,
                                cover = e.coverUrl,
                                progress = onlineProgress,
                                formatIcon = e.type.formatGroup().formatIcon(),
                                formatLabel = stringResource(R.string.library_online),
                                badge = if (showUnreadBadge && e.readingState != ReadingStatus.FINISHED && e.unread > 0) e.unread.toString() else null,
                                showProgress = showProgress,
                                selected = selectionMode && e.id in onlineSelection,
                                selectionMode = selectionMode,
                                onClick = { onOpenTitle(e.id) },
                                onDoubleClick = { onFocusContinueOnline(e.id) },
                                onLongClick = { onOnlineLongPress(e) },
                                modifier = motionItem(),
                            )
                        }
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
                items(window.size, key = window::key, contentType = window::type) { position ->
                    val e = window.online(position)
                    if (e != null) {
                        val onlineProgress = if (showProgress) (e.readFraction().takeIf { e.lastReadAt > 0 } ?: 0f) else 0f
                        val onlineMeta = e.personal.status?.let { stringResource(it.label()) }
                            ?: if (e.unread > 0) pluralStringResource(R.plurals.library_unread_chapters, e.unread, e.unread) else null
                        if (detailed) {
                            LibraryDetailedListItem(
                                title = e.title,
                                subtitle = if (showAuthor) e.author else null,
                                cover = e.coverUrl,
                                progress = onlineProgress,
                                formatIcon = e.type.formatGroup().formatIcon(),
                                formatLabel = stringResource(R.string.library_online),
                                chips = listOfNotNull(onlineMeta),
                                badge = if (showUnreadBadge && e.readingState != ReadingStatus.FINISHED && e.unread > 0) e.unread.toString() else null,
                                selected = selectionMode && e.id in onlineSelection,
                                selectionMode = selectionMode,
                                onClick = { onOpenTitle(e.id) },
                                onDoubleClick = { onFocusContinueOnline(e.id) },
                                onLongClick = { onOnlineLongPress(e) },
                                modifier = motionItem(),
                            )
                        } else {
                            LibraryCompactListItem(
                                title = e.title,
                                subtitle = if (showAuthor) (e.author ?: onlineMeta) else onlineMeta,
                                cover = e.coverUrl,
                                progress = onlineProgress,
                                formatIcon = e.type.formatGroup().formatIcon(),
                                formatLabel = stringResource(R.string.library_online),
                                badge = if (showUnreadBadge && e.readingState != ReadingStatus.FINISHED && e.unread > 0) e.unread.toString() else null,
                                showProgress = showProgress,
                                selected = selectionMode && e.id in onlineSelection,
                                selectionMode = selectionMode,
                                onClick = { onOpenTitle(e.id) },
                                onDoubleClick = { onFocusContinueOnline(e.id) },
                                onLongClick = { onOnlineLongPress(e) },
                                modifier = motionItem(),
                            )
                        }
                        return@items
                    }
                    val index = window.localIndex(position)
                    val book = if (index in 0 until books.itemCount) books[index] else null
                    if (book == null) {
                        BookListPlaceholder()
                        return@items
                    }
                    val finished = book.status == ReadingStatus.FINISHED
                    val metaText = listOfNotNull(book.format.name, book.series, book.language?.uppercase()).joinToString(" · ")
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
                        if (detailed) {
                            val formatIcon = when (book.engine) {
                                EngineType.AUDIO -> FormatGroup.AUDIO.formatIcon()
                                EngineType.MANGA -> FormatGroup.COMICS.formatIcon()
                                EngineType.PDF -> FormatGroup.PDF.formatIcon()
                                EngineType.TEXT -> FormatGroup.BOOKS.formatIcon()
                            }
                            LibraryDetailedListItem(
                                title = book.title,
                                subtitle = if (showAuthor) book.authorsText else null,
                                cover = rememberCoverFile(book.coverPath),
                                progress = if (showProgress) book.progress else 0f,
                                formatIcon = formatIcon,
                                formatLabel = book.format.name,
                                chips = listOfNotNull(
                                    stringResource(book.status.label()),
                                    book.language?.uppercase(),
                                    if (book.rating > 0) "★ ${book.rating}" else null,
                                ),
                                tags = book.tags,
                                selected = book.id in selection,
                                selectionMode = selectionMode,
                                highlighted = book.id == highlightBookId,
                                onClick = { onClick(book) },
                                onDoubleClick = { onQuickOpen(book) },
                                onLongClick = { onLongClick(book) },
                            )
                        } else {
                            val formatIcon = when (book.engine) {
                                EngineType.AUDIO -> FormatGroup.AUDIO.formatIcon()
                                EngineType.MANGA -> FormatGroup.COMICS.formatIcon()
                                EngineType.PDF -> FormatGroup.PDF.formatIcon()
                                EngineType.TEXT -> FormatGroup.BOOKS.formatIcon()
                            }
                            LibraryCompactListItem(
                                title = book.title,
                                subtitle = listOfNotNull(
                                    if (showAuthor) book.authorsText.takeIf { it.isNotBlank() } else null,
                                    stringResource(book.status.label()),
                                ).joinToString(" · "),
                                cover = rememberCoverFile(book.coverPath),
                                progress = if (showProgress) book.progress else 0f,
                                formatIcon = formatIcon,
                                formatLabel = book.format.name,
                                showProgress = showProgress,
                                selected = book.id in selection,
                                selectionMode = selectionMode,
                                highlighted = book.id == highlightBookId,
                                onClick = { onClick(book) },
                                onDoubleClick = { onQuickOpen(book) },
                                onLongClick = { onLongClick(book) },
                            )
                        }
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
        val scheme = MaterialTheme.colorScheme
        SheetTitle(
            text = stringResource(R.string.import_report_title),
            subtitle = stringResource(R.string.import_report_summary, report.added, report.duplicates, report.failed),
        )
        SheetListCard {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                report.entries.forEachIndexed { index, entry ->
                    if (index > 0) SheetRowDivider()
                    val statusIcon = when (entry.result) {
                        app.yomu.domain.library.ImportEntryResult.ADDED -> Icons.Outlined.CheckCircle
                        app.yomu.domain.library.ImportEntryResult.DUPLICATE -> Icons.Outlined.Info
                        app.yomu.domain.library.ImportEntryResult.FAILED -> Icons.Outlined.ErrorOutline
                    }
                    val statusTint = when (entry.result) {
                        app.yomu.domain.library.ImportEntryResult.ADDED -> scheme.primary
                        app.yomu.domain.library.ImportEntryResult.DUPLICATE -> scheme.onSurfaceVariant
                        app.yomu.domain.library.ImportEntryResult.FAILED -> scheme.error
                    }
                    val statusBg = when (entry.result) {
                        app.yomu.domain.library.ImportEntryResult.ADDED -> scheme.primaryContainer.copy(alpha = 0.50f)
                        app.yomu.domain.library.ImportEntryResult.DUPLICATE -> scheme.onSurface.copy(alpha = 0.08f)
                        app.yomu.domain.library.ImportEntryResult.FAILED -> scheme.errorContainer.copy(alpha = 0.55f)
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.m, vertical = Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .background(statusBg, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(statusIcon, contentDescription = null, tint = statusTint, modifier = Modifier.size(18.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                entry.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                when (entry.result) {
                                    app.yomu.domain.library.ImportEntryResult.ADDED -> stringResource(R.string.import_report_added)
                                    app.yomu.domain.library.ImportEntryResult.DUPLICATE -> stringResource(R.string.import_report_duplicate)
                                    app.yomu.domain.library.ImportEntryResult.FAILED -> importFailureLabel(entry.failure)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = statusTint,
                            )
                        }
                        val bookId = entry.bookId
                        if ((entry.result == app.yomu.domain.library.ImportEntryResult.ADDED ||
                                entry.result == app.yomu.domain.library.ImportEntryResult.DUPLICATE) &&
                            bookId != null
                        ) {
                            YomuTextButton(onClick = { onOpenBook(bookId) }) { Text(stringResource(R.string.import_report_open)) }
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
        GlassButton(
            accent = report.retryable.isEmpty(),
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.l, vertical = Dimens.xs)
                .heightIn(min = Dimens.touch),
        ) {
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
        FormatGroup.entries.forEach { g -> Choice(stringResource(g.label()), g in types) { viewModel.toggleGroup(g) } }
    }
    FilterSection(stringResource(R.string.library_status)) {
        ReadingStatus.entries.forEach { s -> Choice(stringResource(s.label()), s in filter.statuses) { viewModel.toggleStatus(s) } }
    }
    FilterSection(stringResource(R.string.library_favorites)) {
        Choice(stringResource(R.string.library_favorites_only), filter.favoritesOnly) { viewModel.toggleFavorites() }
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
    SheetSectionHeader(title)
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) { content() }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    YomuFilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = { Icon(ActionIcons.Check, null, Modifier.size(18.dp)) },
        showLeadingIconOnlyWhenSelected = true,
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
