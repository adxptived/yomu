package app.yomu.feature.catalog

import androidx.compose.material.icons.filled.PushPin
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.outlined.Save
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyListState
import app.yomu.core.ui.components.GlassActionRail
import app.yomu.core.ui.components.GlassActionRailItem
import app.yomu.core.ui.components.Haptic
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.rememberActionMotion
import androidx.compose.ui.graphics.graphicsLayer
import app.yomu.core.ui.components.turnOnChange
import app.yomu.domain.model.ReadingStatus
import app.yomu.data.source.SourceInfo
import app.yomu.core.ui.components.FilterSheetBody
import app.yomu.core.ui.components.RatingStars
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.foundation.text.selection.SelectionContainer
import app.yomu.core.ui.components.asFastScrollTarget
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.ExtensionOff
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FiberNew
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Schedule
import app.yomu.core.ui.components.DroppedGlyph
import app.yomu.core.ui.components.ReadingGlyph
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material.icons.outlined.UnfoldMore
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.CoverPlaceholderStyle
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.rememberTabSwipeState
import app.yomu.core.ui.components.tabSwipeContainer
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import androidx.compose.material3.Badge
import app.yomu.core.ui.components.AnimatedCountLabel
import app.yomu.core.ui.components.BookmarkAnimatedIcon
import app.yomu.core.ui.components.ConnectedActionButtons
import app.yomu.core.ui.components.DownloadIconState
import app.yomu.core.ui.components.DownloadStateIcon
import app.yomu.core.ui.components.ExpandChevronIcon
import app.yomu.core.ui.components.ExpandableText
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.FilterAdjustIcon
import app.yomu.core.ui.components.HeartFillAnimatedIcon
import app.yomu.core.ui.components.SearchCloseMorphIcon
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SortDirectionIcon
import app.yomu.core.ui.components.TargetConvergeIcon
import app.yomu.core.ui.components.YomuBadge
import app.yomu.core.ui.components.YomuCircularProgress
import app.yomu.core.ui.components.YomuListItem
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuPullToRefresh
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.yomuAnimateContentSize
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import app.yomu.core.ui.components.YomuCheckbox
import androidx.compose.material3.ExperimentalMaterial3Api
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.ToolbarPill
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import app.yomu.core.ui.components.YomuRadioButton
import app.yomu.core.ui.components.YomuSwitch
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.AppError
import app.yomu.core.common.Files
import app.yomu.core.common.Share
import app.yomu.core.network.TrafficMeter
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.CoverAspectCache
import app.yomu.core.ui.components.CoverCache
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.CoverTheme
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.MetaItem
import app.yomu.core.ui.components.MetaLine
import app.yomu.core.ui.components.MotionContent
import app.yomu.core.ui.components.PopIcon
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetSectionHeader
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.SwipeAction
import app.yomu.core.ui.components.TabOption
import app.yomu.core.ui.components.TabsPickerSheet
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.animateMotionFloat
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.pressPulse
import app.yomu.feature.translator.TitleActions
import app.yomu.core.ui.components.coverTint
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.FloatingNavBarDefaults
import app.yomu.core.ui.components.LocalNavActionDiameter
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.rememberCoverColor
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor
import app.yomu.data.catalog.MetadataRepository
import app.yomu.domain.catalog.ChapterDisplay
import app.yomu.domain.catalog.ChapterSortMode
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ChapterInfo
import app.yomu.domain.model.ContentType
import app.yomu.domain.model.DownloadItem
import app.yomu.domain.model.DownloadStatus
import app.yomu.domain.model.TrackerSection
import app.yomu.source.SBookLink
import app.yomu.source.Status
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import app.yomu.core.ui.R as CoreR

/**
 * Title page of a manga, web novel or catalog book: details, chapters, downloads.
 * [inPane]: shown beside a list on a wide window; the back arrow becomes "close" and the side next to the list takes no insets.
 */
@Composable
fun TitleScreen(
    viewModel: TitleViewModel,
    onBack: () -> Unit,
    onReadChapter: (Long) -> Unit,
    onMigrate: (entryId: Long, title: String) -> Unit,
    onOpenWebView: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    inPane: Boolean = false,
    onOpenBook: (Long) -> Unit = {},
    onPreviewChapter: ((Long) -> Unit)? = null,
    onOpenSavedEdition: ((Long) -> Unit)? = null,
    onReplaceSavedEdition: ((Long, Long) -> Unit)? = null,
    /** C3: opens the tracking service's own page for a linked title. */
    onOpenTrackerPage: ((app.yomu.domain.tracking.TrackService, Long) -> Unit)? = null,
    onOpenSource: ((Long) -> Unit)? = null,
    onFindInSources: ((String) -> Unit)? = null,
    onSearchTags: ((Set<String>) -> Unit)? = null,
    onOpenMetadataMatch: (() -> Unit)? = null,
) {
    val cover by viewModel.entry.collectAsStateWithLifecycle()
    val external by viewModel.externalMetadata.collectAsStateWithLifecycle()
    CoverTheme(rememberCoverColor(external?.coverUrl ?: cover?.coverUrl)) {
        TitleContent(
            viewModel = viewModel,
            onBack = onBack,
            onReadChapter = onReadChapter,
            onMigrate = onMigrate,
            onOpenWebView = onOpenWebView,
            onOpenDownloads = onOpenDownloads,
            inPane = inPane,
            onOpenBook = onOpenBook,
            onPreviewChapter = onPreviewChapter,
            onOpenSavedEdition = onOpenSavedEdition,
            onReplaceSavedEdition = onReplaceSavedEdition,
            onOpenTrackerPage = onOpenTrackerPage,
            onOpenSource = onOpenSource,
            onFindInSources = onFindInSources,
            onSearchTags = onSearchTags,
            onOpenMetadataMatch = onOpenMetadataMatch,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TitleContent(
    viewModel: TitleViewModel,
    onBack: () -> Unit,
    onReadChapter: (Long) -> Unit,
    onMigrate: (entryId: Long, title: String) -> Unit,
    onOpenWebView: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    inPane: Boolean,
    onOpenBook: (Long) -> Unit,
    onPreviewChapter: ((Long) -> Unit)?,
    onOpenSavedEdition: ((Long) -> Unit)?,
    onReplaceSavedEdition: ((Long, Long) -> Unit)?,
    onOpenTrackerPage: ((app.yomu.domain.tracking.TrackService, Long) -> Unit)? = null,
    onOpenSource: ((Long) -> Unit)? = null,
    onFindInSources: ((String) -> Unit)? = null,
    onSearchTags: ((Set<String>) -> Unit)? = null,
    onOpenMetadataMatch: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val incognito = LocalIncognito.current
    val entry by viewModel.entry.collectAsStateWithLifecycle()
    val favoriteTags by viewModel.tagFavorites.tags.collectAsStateWithLifecycle()
    val externalMetadata by viewModel.externalMetadata.collectAsStateWithLifecycle()
    val related by viewModel.related.collectAsStateWithLifecycle()
    val loadedDetails by viewModel.trackerDetails.collectAsStateWithLifecycle()
    val expectedTrackerService = MetadataRepository.trackServiceOf(externalMetadata?.providerKind)
    val trackerDetails = loadedDetails?.takeIf {
        it.id == externalMetadata?.id && (expectedTrackerService == null || it.service == expectedTrackerService)
    }
    val trackerCharacters by viewModel.trackerCharacters.collectAsStateWithLifecycle()
    val trackerStaff by viewModel.trackerStaff.collectAsStateWithLifecycle()
    val trackerRecommendations by viewModel.trackerRecommendations.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val entryTabs by viewModel.entryTabs.collectAsStateWithLifecycle()
    val emptyConfirmed by viewModel.emptyChaptersConfirmed.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val loadError by viewModel.loadError.collectAsStateWithLifecycle()
    val sourceHealth by viewModel.sourceHealth.collectAsStateWithLifecycle()
    val links by viewModel.links.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val display by viewModel.display.collectAsStateWithLifecycle()
    val total by viewModel.totalChapters.collectAsStateWithLifecycle()
    // One target for the button and the label, computed off the main thread and seeded on frame 0.
    val continueAt by viewModel.continueChapter.collectAsStateWithLifecycle()
    val missing by viewModel.missingChapters.collectAsStateWithLifecycle()
    val scanlators by viewModel.scanlators.collectAsStateWithLifecycle()
    val sourceInfo by viewModel.sourceInfo.collectAsStateWithLifecycle()
    val sourceName by viewModel.sourceName.collectAsStateWithLifecycle()
    val sourceMissing by viewModel.sourceMissing.collectAsStateWithLifecycle()
    val pending by viewModel.downloadStates.collectAsStateWithLifecycle()
    val bookDownload by viewModel.bookDownload.collectAsStateWithLifecycle()
    val bookDownloadsByUrl by viewModel.bookDownloadsByUrl.collectAsStateWithLifecycle()
    val bookOnlineInfo by viewModel.bookOnlineInfo.collectAsStateWithLifecycle()
    val downloadedBookId by viewModel.downloadedBookId.collectAsStateWithLifecycle()
    val stats by viewModel.chapterStats.collectAsStateWithLifecycle()
    val warnMobile by viewModel.warnMobileReading.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val duplicateCheckFailed = stringResource(R.string.title_duplicate_check_failed)
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val barInsets = if (inPane) WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End) else TopAppBarDefaults.windowInsets
    val scaffoldInsets = if (inPane) WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End) else topLevelContentInsets()
    val listState = rememberLazyListState()
    val refreshState = rememberPullToRefreshState()
    val topBarBackdrop = rememberHazeState()
    val compactTitle by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    var mobileAsk by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showDownloadMenu by remember { mutableStateOf(false) }
    var showSelectMenu by remember { mutableStateOf(false) }
    var showDisplay by remember { mutableStateOf(false) }
    var askCount by remember { mutableStateOf(false) }
    var confirmDeleteAll by remember { mutableStateOf(false) }
    var pickTabs by remember { mutableStateOf(false) }
    var comparingEditions by remember { mutableStateOf(false) }
    var editionComparison by remember { mutableStateOf<TitleViewModel.EditionComparison?>(null) }
    var editTabs by remember { mutableStateOf(false) }
    var updateSchedule by remember { mutableStateOf(false) }
    var showTracking by remember { mutableStateOf(false) }
    var showChapterSearch by rememberSaveable { mutableStateOf(false) }
    var chapterQuery by rememberSaveable { mutableStateOf("") }
    var showJumpChapter by rememberSaveable { mutableStateOf(false) }
    var jumpInput by rememberSaveable { mutableStateOf("") }
    var expandedSection by remember { mutableStateOf<TrackerSection?>(null) }
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val trackPromptState by viewModel.trackPromptState.collectAsStateWithLifecycle()
    val trackerVersion by viewModel.trackerVersion.collectAsStateWithLifecycle()
    val trackPromptEligible by viewModel.trackPromptEligible.collectAsStateWithLifecycle()
    val anyTrackerSignedIn = remember(trackerVersion) {
        app.yomu.domain.tracking.TrackService.entries.any { viewModel.trackerSignedIn(it) }
    }

    CatalogEventsEffect(viewModel.events, snackbar, onOpenWebView = onOpenWebView, onOpenBook = onOpenBook)
    val numberWidth = rememberNumberWidth(chapters, stats.total)

    val e = entry
    val libraryPins by viewModel.libraryPins.collectAsStateWithLifecycle()
    val exportNovelEpub = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/epub+zip"),
    ) { uri ->
        if (uri != null) viewModel.exportNovelEpub(context, uri)
    }
    LaunchedEffect(e?.type) {
        if (e?.type == ContentType.NOVEL) app.yomu.core.ui.components.WebViewWarmup.schedule(context)
    }
    // Keep the source's own cover consistent with the catalog/library tile; fall back to tracker artwork only when missing.
    val displayCover = e?.coverUrl?.takeIf { it.isNotBlank() }
        ?: externalMetadata?.coverUrl?.takeIf { it.isNotBlank() }
        ?: trackerDetails?.coverUrl?.takeIf { it.isNotBlank() }
    val displayDescription =
        trackerDetails?.description?.takeIf { it.isNotBlank() }
            ?: externalMetadata?.description?.takeIf { it.isNotBlank() }
            ?: e?.description
    val isBook = e?.type == ContentType.BOOK || e?.type == ContentType.AUDIO
    // A refresh re-reads the title and asks for its cover again: a source may have replaced the picture.
    val refreshTitle: () -> Unit = {
        CoverCache.refresh(context, listOf(displayCover))
        viewModel.refresh()
    }
    val selecting = selection.isNotEmpty()
    BackHandler(enabled = selecting, onBack = viewModel::clearSelection)
    var wasSelecting by rememberSaveable { mutableStateOf(selecting) }
    LaunchedEffect(selecting) {
        if (selecting && !wasSelecting) haptic.perform()
        wasSelecting = selecting
    }
    // "Ask before reading online on mobile data": chapters that are not downloaded would be loaded over it.
    fun openChapter(id: Long, preview: Boolean) {
        if (preview) onPreviewChapter?.invoke(id) else onReadChapter(id)
    }
    fun read(ch: ChapterInfo, preview: Boolean = false) {
        if (warnMobile && !ch.downloaded && TrafficMeter.isMetered()) mobileAsk = ch.id to preview
        else openChapter(ch.id, preview)
    }

    fun addEdition() {
        if (tabs.isNotEmpty()) pickTabs = true else viewModel.setFavorite(true)
    }

    fun toggleFavorite(item: CatalogEntry) {
        if (comparingEditions) return
        haptic.toggle(!item.favorite)
        if (item.favorite) {
            viewModel.setFavorite(false)
        } else if (item.type == ContentType.MANGA || item.type == ContentType.NOVEL) {
            comparingEditions = true
            scope.launch {
                try {
                    viewModel.editionComparison()
                        .onSuccess { comparison ->
                            if (comparison == null) addEdition() else editionComparison = comparison
                        }
                        .onFailure { snackbar.showSnackbar(duplicateCheckFailed) }
                } finally {
                    comparingEditions = false
                }
            }
        } else {
            addEdition()
        }
    }

    Scaffold(
        contentWindowInsets = scaffoldInsets,
        topBar = {
            GlassTopBarBackground(topBarBackdrop) {
            if (selecting) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    windowInsets = barInsets,
                    title = {
                        AnimatedCountLabel(
                            count = selection.size,
                            formatted = stringResource(R.string.selected_count, selection.size),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                    },
                    navigationIcon = { GlassIconButton(onClick = viewModel::clearSelection) { Icon(ActionIcons.Close, stringResource(CoreR.string.close)) } },
                    actions = {
                        GlassIconButton(onClick = viewModel::selectAll) { Icon(Icons.Filled.SelectAll, stringResource(CoreR.string.select_all)) }
                        GlassIconButton(onClick = viewModel::invertSelection) { Icon(Icons.Filled.FlipToBack, stringResource(R.string.select_invert)) }
                        Box {
                            GlassIconButton(onClick = { showSelectMenu = true }) {
                                MoreActionIcon(expanded = showSelectMenu, contentDescription = stringResource(CoreR.string.more))
                            }
                            YomuDropdownMenu(showSelectMenu, onDismissRequest = { showSelectMenu = false }) {
                                YomuMenuItem(
                                    text = stringResource(R.string.select_range),
                                    icon = Icons.Outlined.UnfoldMore,
                                    enabled = selection.size >= 2,
                                    onClick = { showSelectMenu = false; viewModel.selectRange() },
                                )
                                YomuMenuItem(
                                    text = stringResource(R.string.select_unread),
                                    icon = Icons.Filled.RemoveDone,
                                    onClick = { showSelectMenu = false; viewModel.selectUnread() },
                                )
                                if (selection.size == 1) {
                                    chapters.orEmpty().firstOrNull { it.id in selection }?.let { chapter ->
                                        YomuMenuItem(
                                            text = stringResource(R.string.mark_previous_read),
                                            icon = Icons.Filled.DoneAll,
                                            onClick = {
                                                showSelectMenu = false
                                                haptic.confirm()
                                                viewModel.markPreviousRead(chapter)
                                                viewModel.clearSelection()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
            } else {
                TopAppBar(
                    colors = glassTopBarColors(),
                    windowInsets = barInsets,
                    title = {
                        if (compactTitle) {
                            Text(
                                e?.title.orEmpty(),
                                modifier = Modifier.glassFinish(GlassFinishRole.Search, CircleShape, GlassBackdrop.AlreadyBlurred)
                                    .padding(horizontal = Dimens.m, vertical = Dimens.xs),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        GlassIconButton(onClick = onBack) {
                            if (inPane) Icon(ActionIcons.Close, stringResource(CoreR.string.close))
                            else Icon(ActionIcons.Back, stringResource(CoreR.string.back))
                        }
                    },
                    actions = {
                        if (e != null && compactTitle) {
                            GlassIconButton(onClick = {
                                toggleFavorite(e)
                            }) {
                                HeartFillAnimatedIcon(
                                    filled = e.favorite,
                                    contentDescription = stringResource(if (e.favorite) R.string.title_remove_from_library else R.string.title_add_to_library),
                                    tint = if (e.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (!isBook) {
                            Box {
                                GlassIconButton(onClick = { showDownloadMenu = true }) { Icon(ActionIcons.Download, stringResource(R.string.download)) }
                                YomuDropdownMenu(showDownloadMenu, onDismissRequest = { showDownloadMenu = false }) {
                                    listOf(1, 5, 10, 25).forEach { n ->
                                        YomuMenuItem(
                                            text = pluralStringResource(R.plurals.download_next, n, n),
                                            icon = if (n == 1) ActionIcons.Download else Icons.Outlined.FastForward,
                                            onClick = { showDownloadMenu = false; haptic.confirm(); viewModel.downloadNext(n) },
                                        )
                                    }
                                    YomuMenuItem(
                                        text = stringResource(R.string.download_custom),
                                        icon = ActionIcons.Edit,
                                        onClick = { showDownloadMenu = false; askCount = true },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.download_unread),
                                        icon = Icons.Filled.RemoveDone,
                                        onClick = { showDownloadMenu = false; haptic.confirm(); viewModel.downloadUnread() },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.download_all),
                                        icon = Icons.Outlined.CloudDownload,
                                        onClick = { showDownloadMenu = false; haptic.confirm(); viewModel.downloadAll() },
                                    )
                                    if (entry?.type == ContentType.NOVEL) {
                                        val suggestedEpubName = remember(entry?.title) {
                                            app.yomu.core.common.Files.sanitize(entry?.title.orEmpty().ifBlank { "novel" }) + ".epub"
                                        }
                                        YomuMenuItem(
                                            text = stringResource(R.string.title_export_epub),
                                            icon = Icons.Outlined.Save,
                                            onClick = { showDownloadMenu = false; exportNovelEpub.launch(suggestedEpubName) },
                                        )
                                    }
                                    HorizontalDivider()
                                    YomuMenuItem(
                                        text = stringResource(R.string.download_delete_read),
                                        icon = Icons.Filled.DeleteSweep,
                                        destructive = true,
                                        onClick = { showDownloadMenu = false; viewModel.previewReadDeletion() },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.download_delete_all),
                                        icon = ActionIcons.Delete,
                                        destructive = true,
                                        onClick = { showDownloadMenu = false; confirmDeleteAll = true },
                                    )
                                    HorizontalDivider()
                                    YomuMenuItem(
                                        text = stringResource(R.string.catalog_downloads),
                                        icon = Icons.Filled.Downloading,
                                        onClick = { showDownloadMenu = false; onOpenDownloads() },
                                    )
                                }
                            }
                        }
                        Box {
                            GlassIconButton(onClick = { showMenu = true }) {
                                MoreActionIcon(expanded = showMenu, contentDescription = stringResource(CoreR.string.more))
                            }
                            YomuDropdownMenu(showMenu, onDismissRequest = { showMenu = false }) {
                                if (e?.favorite == true) {
                                    val key = "online:${e.id}"
                                    val pinned = key in libraryPins
                                    YomuMenuItem(
                                        text = stringResource(if (pinned) R.string.lib_unpin else R.string.lib_pin),
                                        icon = Icons.Default.PushPin,
                                        onClick = {
                                            showMenu = false
                                            viewModel.togglePin(key)
                                        },
                                    )
                                }
                                YomuMenuItem(
                                    text = stringResource(R.string.title_refresh),
                                    icon = ActionIcons.Refresh,
                                    onClick = { showMenu = false; refreshTitle() },
                                )
                                viewModel.webUrl()?.let { url ->
                                    YomuMenuItem(
                                        text = stringResource(CoreR.string.open_webview),
                                        icon = Icons.Filled.Public,
                                        onClick = { showMenu = false; onOpenWebView(url) },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.title_open_browser),
                                        icon = Icons.Filled.OpenInBrowser,
                                        onClick = { showMenu = false; Share.openUrl(context, url) },
                                    )
                                    if (!incognito) {
                                        YomuMenuItem(
                                            text = stringResource(CoreR.string.share),
                                            icon = Icons.Filled.Share,
                                            onClick = { showMenu = false; Share.shareText(context, "${e?.title.orEmpty()}\n$url") },
                                        )
                                    }
                                }
                                if (e?.favorite == true) {
                                    YomuMenuItem(
                                        text = stringResource(R.string.title_update_schedule),
                                        icon = ActionIcons.Refresh,
                                        onClick = { showMenu = false; updateSchedule = true },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.tabs_action),
                                        icon = Icons.Filled.Bookmarks,
                                        onClick = { showMenu = false; editTabs = true },
                                    )
                                }
                                if (e != null && !isBook) {
                                    YomuMenuItem(
                                        text = stringResource(CoreR.string.offline_check_action),
                                        icon = Icons.Outlined.TaskAlt,
                                        onClick = { showMenu = false; viewModel.checkOfflineReadiness() },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.migrate),
                                        icon = Icons.Filled.SwapHoriz,
                                        onClick = { showMenu = false; onMigrate(e.id, e.title) },
                                    )
                                }
                            }
                        }
                    },
                )
            }
            }
        },
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = topBarBackdrop) },
    ) { padding ->
        if (e == null) {
            SkeletonList(Modifier.padding(padding).fillMaxSize())
            return@Scaffold
        }
        // The list runs on under the floating bar: only the sides and the top are inset, the bottom is list padding.
        val direction = LocalLayoutDirection.current
        val density = LocalDensity.current
        val reduceMotion = LocalReduceMotion.current
        val hasExtendedDetails = externalMetadata != null ||
            (!isBook && onOpenMetadataMatch != null) ||
            trackerCharacters != null ||
            trackerStaff != null ||
            related.isNotEmpty() ||
            trackerRecommendations != null
        var contentTab by rememberSaveable(e.id) { mutableStateOf(if (externalMetadata != null) "details" else "chapters") }
        val activeTab = if (hasExtendedDetails) contentTab else "chapters"
        val displayedChapters = remember(chapters, chapterQuery) {
            val rawList = chapters
            if (chapterQuery.isBlank() || rawList == null) rawList
            else {
                val q = chapterQuery.trim()
                rawList.filter { ch ->
                    ch.name.contains(q, ignoreCase = true) ||
                        (ch.scanlator?.contains(q, ignoreCase = true) == true) ||
                        (ch.number?.let { n ->
                            val formatted = if (n % 1f == 0f) n.toInt().toString() else n.toString()
                            formatted.contains(q)
                        } == true)
                }
            }
        }
        var outgoingTab by remember(e.id) { mutableStateOf<OutgoingTabSnapshot?>(null) }
        val crossfadeProgress = remember(e.id) { Animatable(1f) }
        var crossfadeJob by remember(e.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
        var lastTabsIndex by remember(e.id) { mutableIntStateOf(-1) }
        val topInsetPx = with(density) { padding.calculateTopPadding().toPx() }
        val slideDistPx = with(density) { 24.dp.toPx() }

        LaunchedEffect(listState, hasExtendedDetails) {
            if (!hasExtendedDetails) return@LaunchedEffect
            snapshotFlow {
                listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "content-tabs" }?.index
            }.collect { idx ->
                if (idx != null) lastTabsIndex = idx
            }
        }
        LaunchedEffect(listState.isScrollInProgress) {
            if (listState.isScrollInProgress && outgoingTab != null) {
                crossfadeJob?.cancel()
                outgoingTab = null
                crossfadeProgress.snapTo(1f)
            }
        }
        val tabSwipeState = rememberTabSwipeState(
            tabIndex = if (activeTab == "details") 0 else 1,
            tabCount = if (hasExtendedDetails) 2 else 1,
            enabled = hasExtendedDetails && !selecting,
            onCustomSwitch = { idx, forward, startOffset ->
                val target = if (idx == 0) "details" else "chapters"
                if (target != contentTab) {
                    val info = listState.layoutInfo
                    val visible = info.visibleItemsInfo
                    val tabsItem = visible.firstOrNull { it.key == "content-tabs" }
                    val clipTop = if (tabsItem != null) {
                        (tabsItem.offset + tabsItem.size + info.viewportStartOffset).toFloat().coerceAtLeast(0f)
                    } else {
                        0f
                    }
                    val snap: OutgoingTabSnapshot? = if (reduceMotion || visible.isEmpty()) {
                        null
                    } else if (contentTab == "details") {
                        val detailItems = visible.filter { it.key in DETAILS_SECTION_KEYS }
                        val firstDetail = detailItems.firstOrNull()
                        if (firstDetail != null) {
                            OutgoingTabSnapshot.Details(
                                clipTopPx = clipTop,
                                forward = forward,
                                startOffsetPx = startOffset,
                                contentTopPx = (firstDetail.offset + info.viewportStartOffset).toFloat(),
                                visibleKeys = detailItems.mapNotNull { it.key as? String },
                            )
                        } else null
                    } else if (!isBook) {
                        val headerItem = visible.firstOrNull { it.key == "chapters-title" }
                        val visibleChapterItems = visible.filter { it.key is Long }
                        val firstTop = headerItem ?: visibleChapterItems.firstOrNull()
                        val byId = displayedChapters.orEmpty().associateBy { it.id }
                        val rows = visibleChapterItems.mapNotNull { byId[it.key as Long] }.take(8)
                        if (firstTop != null && (headerItem != null || rows.isNotEmpty())) {
                            OutgoingTabSnapshot.Chapters(
                                clipTopPx = clipTop,
                                forward = forward,
                                startOffsetPx = startOffset,
                                contentTopPx = (firstTop.offset + info.viewportStartOffset).toFloat(),
                                showHeader = headerItem != null,
                                visibleChapters = rows,
                            )
                        } else null
                    } else null

                    crossfadeJob?.cancel()
                    contentTab = target
                    if (snap != null) {
                        outgoingTab = snap
                        crossfadeJob = scope.launch {
                            crossfadeProgress.snapTo(0f)
                            if (lastTabsIndex >= 0 && listState.firstVisibleItemIndex > lastTabsIndex) {
                                listState.scrollToItem(lastTabsIndex, -topInsetPx.roundToInt())
                            }
                            try {
                                crossfadeProgress.animateTo(
                                    1f,
                                    tween(YomuMotion.TAB_SWITCH_MS, easing = YomuMotion.ScreenEase),
                                )
                            } finally {
                                if (outgoingTab === snap) outgoingTab = null
                            }
                        }
                    } else {
                        outgoingTab = null
                        scope.launch {
                            crossfadeProgress.snapTo(1f)
                            if (lastTabsIndex >= 0 && listState.firstVisibleItemIndex > lastTabsIndex) {
                                listState.scrollToItem(lastTabsIndex, -topInsetPx.roundToInt())
                            }
                        }
                    }
                }
            },
            onSelectTab = { idx -> contentTab = if (idx == 0) "details" else "chapters" },
        )
        val tabBodyModifier = Modifier.graphicsLayer {
            val snap = outgoingTab
            if (snap != null) {
                val p = crossfadeProgress.value
                val dir = if (direction == LayoutDirection.Rtl) -1f else 1f
                val inSign = if (snap.forward) 1f else -1f
                translationX = inSign * dir * slideDistPx * (1f - p)
                alpha = (p * 1.45f).coerceIn(0f, 1f)
            } else {
                translationX = tabSwipeState.offsetPx
                alpha = tabSwipeState.contentAlpha
            }
        }
        val renderDetailsSection: @Composable (String, Modifier) -> Unit = { key, sectionModifier ->
            when (key) {
                "metadata" -> externalMetadata?.let { meta ->
                    Box(sectionModifier) {
                        val trackerService = MetadataRepository.trackServiceOf(meta.providerKind)
                        val openTrackerPage = trackerService?.let { svc ->
                            onOpenTrackerPage?.let { open -> { open(svc, meta.id) } }
                        }
                        val ctx = LocalContext.current
                        MetadataSummaryCard(
                            meta = meta,
                            consumeLink = viewModel::consumeConfirmedLink,
                            details = trackerDetails,
                            onChange = onOpenMetadataMatch,
                            onReset = { viewModel.linkMetadata(null) },
                            onOpenTrackerPage = openTrackerPage ?: meta.url?.takeIf { it.startsWith("https://") }?.let { url ->
                                { Share.openUrl(ctx, url) }
                            },
                        )
                    }
                }
                "tracker-characters" -> if (trackerCharacters != null) {
                    Box(sectionModifier) {
                        TitlePeopleSection(
                            title = stringResource(R.string.tracker_page_characters),
                            state = trackerCharacters,
                            onMore = { expandedSection = TrackerSection.CHARACTERS },
                            onRetry = { viewModel.retryTrackerSection(TrackerSection.CHARACTERS) },
                            onLoadMore = { viewModel.loadMoreTrackerSection(TrackerSection.CHARACTERS) },
                            onFindInSources = onFindInSources,
                        )
                    }
                }
                "tracker-staff" -> if (trackerStaff != null) {
                    Box(sectionModifier) {
                        TitlePeopleSection(
                            title = stringResource(R.string.tracker_page_staff),
                            state = trackerStaff,
                            isStaff = true,
                            onMore = { expandedSection = TrackerSection.STAFF },
                            onRetry = { viewModel.retryTrackerSection(TrackerSection.STAFF) },
                            onLoadMore = { viewModel.loadMoreTrackerSection(TrackerSection.STAFF) },
                            onFindInSources = onFindInSources,
                        )
                    }
                }
                "related" -> if (related.isNotEmpty()) {
                    Box(sectionModifier) {
                        TitleRelatedSection(
                            related = related,
                            onFindInSources = { item ->
                                if (onFindInSources != null) onFindInSources(item.title) else onOpenWebView(item.url)
                            },
                        )
                    }
                }
                "tracker-recommendations" -> if (trackerRecommendations != null) {
                    Box(sectionModifier) {
                        TitleRecommendationsSection(
                            state = trackerRecommendations,
                            onFindInSources = { rec ->
                                if (onFindInSources != null) {
                                    onFindInSources(rec.title)
                                } else {
                                    val svc = MetadataRepository.trackServiceOf(externalMetadata?.providerKind)
                                    if (svc != null && onOpenTrackerPage != null) {
                                        onOpenTrackerPage(svc, rec.id)
                                    } else {
                                        onOpenWebView(rec.url)
                                    }
                                }
                            },
                            onMore = { expandedSection = TrackerSection.RECOMMENDATIONS },
                            onRetry = { viewModel.retryTrackerSection(TrackerSection.RECOMMENDATIONS) },
                            onLoadMore = { viewModel.loadMoreTrackerSection(TrackerSection.RECOMMENDATIONS) },
                        )
                    }
                }
            }
        }
        val renderChaptersHeader: @Composable (Modifier) -> Unit = { headerModifier ->
            val list = displayedChapters
            val shownCount = remember(list, stats) {
                when {
                    list == null -> null
                    list.size == stats.positions.size && stats.total > 0 -> stats.total
                    else -> list.mapTo(HashSet(list.size)) { stats.positions[it.id]?.toLong() ?: -it.id }.size
                }
            }
            TitleActionRow(
                modifier = headerModifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.s, top = Dimens.s),
                details = {
                    Text(
                        when {
                            shownCount == null -> stringResource(R.string.chapters)
                            shownCount != total -> stringResource(R.string.chapters_shown_of, shownCount, total)
                            else -> pluralStringResource(R.plurals.chapters_count, shownCount, shownCount)
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        sortLabel(display),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    // What the main button will open, computed by the same function that opens it.
                    val target = continueAt
                    if (target != null) {
                        Text(
                            stringResource(
                                if (e.type != ContentType.NOVEL && target.lastPageRead > 0) R.string.title_continue_at_page else R.string.title_continue_at,
                                target.name,
                                target.lastPageRead + 1,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { read(target) },
                        )
                    }
                },
            ) {
                if (!selecting && total > 6) {
                    GlassIconButton(onClick = {
                        showChapterSearch = !showChapterSearch
                        if (!showChapterSearch) chapterQuery = ""
                    }) {
                        SearchCloseMorphIcon(
                            isClose = showChapterSearch,
                            contentDescription = stringResource(if (showChapterSearch) CoreR.string.close else CoreR.string.search),
                            tint = if (showChapterSearch || chapterQuery.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!selecting && total > 20) {
                    GlassIconButton(onClick = {
                        jumpInput = ""
                        showJumpChapter = true
                    }) {
                        Icon(
                            Icons.Filled.FormatListNumbered,
                            stringResource(CoreR.string.jump_to_chapter),
                        )
                    }
                }
                // Only offer a jump when the current sort/filter actually contains the target.
                val targetIndex = remember(list, continueAt?.id) {
                    list?.indexOfFirst { it.id == continueAt?.id } ?: -1
                }
                if (!selecting && targetIndex >= 0 && (list?.size ?: 0) > 8) {
                    val reduce = LocalReduceMotion.current
                    val inset = padding.calculateTopPadding() + Dimens.s
                    val offset = with(androidx.compose.ui.platform.LocalDensity.current) { inset.roundToPx() }
                    var locateTrigger by remember { mutableStateOf(0) }
                    GlassIconButton(onClick = {
                        locateTrigger += 1
                        val heading = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "chapters-title" }
                        if (heading != null) scope.launch {
                            val extraRows = (if (showChapterSearch && !selecting) 1 else 0) + (if (missing.isNullOrEmpty()) 0 else 1)
                            val first = heading.index + 1 + extraRows
                            if (reduce) listState.scrollToItem(first + targetIndex, -offset)
                            else listState.animateScrollToItem(first + targetIndex, -offset)
                        }
                    }) {
                        TargetConvergeIcon(
                            trigger = locateTrigger,
                            contentDescription = stringResource(R.string.title_jump_to_current),
                        )
                    }
                }
                GlassIconButton(onClick = { viewModel.updateDisplay { it.copy(descending = !it.descending) } }) {
                    SortDirectionIcon(
                        ascending = !display.descending,
                        contentDescription = stringResource(if (display.descending) R.string.sort_newest_first else R.string.sort_oldest_first),
                    )
                }
                GlassIconButton(onClick = { showDisplay = true }) {
                    Box {
                        FilterAdjustIcon(
                            active = display.isFiltered,
                            contentDescription = stringResource(R.string.sort_and_filter),
                            tint = if (display.isFiltered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        YomuBadge("", visible = display.isFiltered, modifier = Modifier.align(Alignment.TopEnd))
                    }
                }
            }
        }
        val topAutoScrollZonePx = with(density) { (padding.calculateTopPadding() + 56.dp).toPx() }
        val bottomAutoScrollZonePx = with(density) { navBarBottomPadding(56.dp).toPx() }
        YomuPullToRefresh(
            isRefreshing = refreshing,
            onRefresh = refreshTitle,
            state = refreshState,
            indicatorTopPadding = padding.calculateTopPadding(),
            backdrop = topBarBackdrop,
            modifier = Modifier
                .padding(
                    start = padding.calculateStartPadding(direction),
                    end = padding.calculateEndPadding(direction),
                )
                .fillMaxSize(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .tabSwipeContainer(tabSwipeState),
            ) {
                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .hazeSource(topBarBackdrop)
                        .chapterDragSelect(
                            enabled = !isBook && activeTab == "chapters" && !displayedChapters.isNullOrEmpty(),
                            listState = listState,
                            chapters = displayedChapters.orEmpty(),
                            selection = selection,
                            onSelectionChange = viewModel::setSelection,
                            topAutoScrollZonePx = topAutoScrollZonePx,
                            bottomAutoScrollZonePx = bottomAutoScrollZonePx,
                            haptic = haptic,
                        ),
                    state = listState,
                    // The header background extends behind the controls. Only the foreground needs the top inset.
                    contentPadding = PaddingValues(bottom = navBarBottomPadding(96.dp)),
                ) {
                item(key = "header") {
                    TitleHeader(
                        e,
                        sourceName ?: if (sourceMissing) stringResource(R.string.source_not_installed) else null,
                        inPane = inPane,
                        coverUrl = displayCover,
                        sourceCoverUrl = e.coverUrl,
                        trackerCoverUrl = trackerDetails?.coverUrl ?: externalMetadata?.coverUrl,
                        topInset = padding.calculateTopPadding(),
                        sourceInfo = sourceInfo,
                        onOpenSource = if (sourceMissing) null else onOpenSource,
                        onAuthor = onFindInSources,
                    )
                }
                if (!selecting) {
                    item(key = "primary") {
                        val target = continueAt
                        val first = links?.firstOrNull()
                        val awaitingChapters = loadError == null && !sourceMissing &&
                            (chapters == null || refreshing || !emptyConfirmed)
                        if (isBook && (downloadedBookId != null || first != null || links == null)) {
                            val activeBookDl = bookDownload?.takeIf {
                                it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.PAUSED
                            }
                            val readyBookId = downloadedBookId
                            val label = when {
                                readyBookId != null -> stringResource(
                                    if (e.type == ContentType.AUDIO) CoreR.string.book_listen_now else CoreR.string.book_read_now,
                                )
                                activeBookDl != null -> {
                                    val pct = (activeBookDl.progress * 100f).toInt().coerceIn(0, 100)
                                    if (activeBookDl.bytesTotal > 0L && pct > 0) {
                                        stringResource(CoreR.string.book_downloading_percent, pct)
                                    } else {
                                        stringResource(CoreR.string.book_downloading)
                                    }
                                }
                                first?.isAudioStream == true -> stringResource(R.string.title_listen_online)
                                else -> stringResource(R.string.download)
                            }
                            TitlePrimaryAction(
                                target = null,
                                started = false,
                                stats = stats,
                                onRead = {
                                    when {
                                        readyBookId != null -> onOpenBook?.invoke(readyBookId)
                                        activeBookDl != null -> onOpenDownloads()
                                        else -> first?.let { viewModel.downloadBook(it) }
                                    }
                                },
                                bookLabel = label,
                                pending = readyBookId == null && activeBookDl == null && first == null,
                            )
                        } else if (!isBook && (target != null || awaitingChapters)) {
                            TitlePrimaryAction(
                                target = target,
                                hasPages = e.type != ContentType.NOVEL,
                                started = stats.read > 0 || (target != null && target.lastPageRead > 0),
                                stats = stats,
                                onRead = { target?.let { read(it) } },
                                pending = target == null,
                            )
                        }
                    }
                }
                if (sourceMissing) item(key = "missing") { MissingSourceCard(onMigrate = { onMigrate(e.id, e.title) }) }
                if (!selecting) {
                    item(key = "personal-mark") { TitleMarkRow(e, viewModel) }
                    item(key = "actions") {
                        ConnectedActionButtons(
                            Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                            ) {
                                ToolbarPill(
                                    icon = Icons.Filled.FavoriteBorder,
                                    leading = {
                                        HeartFillAnimatedIcon(
                                            filled = e.favorite,
                                            modifier = Modifier.size(18.dp),
                                            tint = if (e.favorite) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                        )
                                    },
                                    label = stringResource(if (e.favorite) R.string.in_library else R.string.title_add_to_library),
                                    onClick = { toggleFavorite(e) },
                                    modifier = Modifier.weight(1f),
                                )
                                if (!isBook) GlassIconButton(onClick = { showTracking = true }) {
                                    Icon(
                                        Icons.Outlined.TrackChanges,
                                        if (tracks.isEmpty()) stringResource(R.string.track_button) else stringResource(R.string.track_button_n, tracks.size),
                                    )
                                }
                                viewModel.webUrl()?.let { url ->
                                    GlassIconButton(onClick = { onOpenWebView(url) }) {
                                        Icon(Icons.Filled.Public, stringResource(R.string.title_open_webview))
                                    }
                                }
                                if (!isBook && onOpenMetadataMatch != null) {
                                    GlassIconButton(onClick = onOpenMetadataMatch) {
                                        Icon(ActionIcons.Search, stringResource(R.string.metadata_find))
                                    }
                                }
                            }
                        }
                    }
                }
                val displayGenres = trackerDetails?.tags.orEmpty().ifEmpty { externalMetadata?.tags.orEmpty() }.ifEmpty { e.genres }
                if (displayGenres.isNotEmpty()) {
                    item(key = "genres") {
                        TitleTags(
                            tags = displayGenres,
                            onTagClick = onFindInSources,
                            favorites = favoriteTags,
                            onFavorite = viewModel.tagFavorites::toggle,
                            onSearchTags = onSearchTags,
                        )
                    }
                }
                if (!displayDescription.isNullOrBlank()) item(key = "description") { Description(displayDescription) }

                // C2: one quiet hint after the first read chapter of a title with no tracker, only while a service is
                // signed in. "Later" waits a week, "Never" keeps it away for this title.
                if (!isBook && e.favorite && trackPromptEligible && stats.read > 0 && tracks.isEmpty() && anyTrackerSignedIn &&
                    !app.yomu.domain.tracking.TrackPrompt.hidden(trackPromptState, e.id, System.currentTimeMillis())
                ) {
                    item(key = "track-prompt") {
                        TrackPromptCard(
                            onLink = { showTracking = true; viewModel.openSuggestedTrack() },
                            onLater = { viewModel.snoozeTrackPrompt(forever = false) },
                            onNever = { viewModel.snoozeTrackPrompt(forever = true) },
                        )
                    }
                }
                if (hasExtendedDetails) {
                    item(key = "content-tabs") {
                        val primaryLabel = if (isBook) {
                            stringResource(R.string.title_files)
                        } else if (total > 0) {
                            "${stringResource(R.string.chapters)} ($total)"
                        } else {
                            stringResource(R.string.chapters)
                        }
                        val detailsLabel = externalMetadata?.provider ?: stringResource(R.string.metadata_find)
                        YomuSegmentedTabs(
                            tabs = listOf(
                                YomuSegmentedTab("details", detailsLabel),
                                YomuSegmentedTab("chapters", primaryLabel),
                            ),
                            selectedKey = activeTab,
                            onSelect = { tabSwipeState.switchTo(if (it == "details") 0 else 1) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.l, vertical = Dimens.s),
                            contentPadding = PaddingValues(0.dp),
                        )
                    }
                }
                if (activeTab == "details") {
                    if (externalMetadata != null) {
                        item(key = "metadata") { renderDetailsSection("metadata", tabBodyModifier) }
                    } else if (!isBook && onOpenMetadataMatch != null) {
                        item(key = "metadata-empty") {
                            YomuCard(
                                modifier = tabBodyModifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Dimens.l, vertical = Dimens.xs),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onOpenMetadataMatch)
                                        .padding(horizontal = Dimens.l, vertical = Dimens.m),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                                ) {
                                    Icon(ActionIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            stringResource(R.string.metadata_find),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            stringResource(R.string.metadata_match_title),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Icon(ActionIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (trackerCharacters != null) {
                        item(key = "tracker-characters") { renderDetailsSection("tracker-characters", tabBodyModifier) }
                    }
                    if (trackerStaff != null) {
                        item(key = "tracker-staff") { renderDetailsSection("tracker-staff", tabBodyModifier) }
                    }
                    if (related.isNotEmpty()) {
                        item(key = "related") { renderDetailsSection("related", tabBodyModifier) }
                    }
                    if (trackerRecommendations != null) {
                        item(key = "tracker-recommendations") { renderDetailsSection("tracker-recommendations", tabBodyModifier) }
                    }
                } else {
                    if (!hasExtendedDetails) {
                        item(key = "divider") { HorizontalDivider(Modifier.padding(top = Dimens.s)) }
                    }

                loadError?.let { err ->
                    item(key = "error") {
                        val app = AppError.from(err)
                        ErrorState(
                            error = app,
                            modifier = tabBodyModifier.fillMaxWidth().padding(vertical = Dimens.l),
                            onRetry = viewModel::refresh,
                            secondaryLabel = if (app is AppError.NeedsWebView) stringResource(CoreR.string.open_webview) else null,
                            onSecondary = if (app is AppError.NeedsWebView) ({ onOpenWebView(app.url) }) else null,
                        )
                        if (!sourceMissing && app !is AppError.NoNetwork && app !is AppError.NeedsWebView &&
                            (sourceHealth[e.sourceId]?.unstable == true || app is AppError.Incompatible ||
                                app is AppError.Http && app.code in listOf(404, 410))
                        ) {
                            YomuTextButton(onClick = { onMigrate(e.id, e.title) }, modifier = tabBodyModifier.padding(horizontal = Dimens.l)) {
                                Text(stringResource(R.string.title_find_replacement))
                            }
                        }
                    }
                }

                if (isBook) {
                    val l = links
                    if (!(l != null && l.isEmpty() && loadError != null && !refreshing)) {
                        item(key = "links-title") {
                            Text(
                                stringResource(R.string.title_files),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = tabBodyModifier.padding(horizontal = Dimens.l, vertical = Dimens.m),
                            )
                        }
                    }
                    when {
                        l == null -> item(key = "links-loading") {
                            Box(tabBodyModifier.fillMaxWidth().padding(Dimens.l), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
                        }
                        l.isEmpty() && loadError == null && !refreshing -> item(key = "links-empty") {
                            Text(stringResource(R.string.title_no_files), modifier = tabBodyModifier.padding(horizontal = Dimens.l), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else -> items(l, key = { "${it.mimeType}:${it.url}" }) { link ->
                            val task = bookDownloadsByUrl[link.url]
                            val isDownloaded = !link.isAudioStream && (task?.status == DownloadStatus.DONE || (l.size == 1 && downloadedBookId != null))
                            val rowState = if (link.isAudioStream) RowDownload.NONE else chapterDownloadState(isDownloaded, task?.status)
                            val readyBookId = if (isDownloaded) downloadedBookId else null
                            val openLabel = stringResource(if (e.type == ContentType.AUDIO) CoreR.string.book_listen_now else CoreR.string.book_read_now)
                            val dlLabel = stringResource(if (rowState == RowDownload.FAILED) CoreR.string.retry else R.string.download)
                            ChapterActions(
                                deleting = false,
                                enabled = !link.isAudioStream && rowState != RowDownload.RUNNING && rowState != RowDownload.QUEUED,
                                modifier = motionItem().then(tabBodyModifier),
                                start = if (readyBookId != null) {
                                    SwipeAction.neutral(
                                        if (e.type == ContentType.AUDIO) Icons.Outlined.Headphones else ActionIcons.Book,
                                        openLabel,
                                    ) {
                                        haptic.confirm()
                                        onOpenBook(readyBookId)
                                    }
                                } else null,
                                end = if (rowState == RowDownload.NONE || rowState == RowDownload.FAILED) {
                                    SwipeAction.neutral(ActionIcons.Download, dlLabel) {
                                        haptic.confirm()
                                        viewModel.downloadBook(link)
                                    }
                                } else null,
                            ) { swipingEnd ->
                                LinkRow(
                                    link = link,
                                    task = task,
                                    downloadState = rowState,
                                    downloadedBookId = readyBookId,
                                    showTrailing = !swipingEnd,
                                    onDownload = { viewModel.downloadBook(link) },
                                    onOpenBook = onOpenBook,
                                )
                            }
                        }
                    }
                    // Placed below Files so download targets never jump under the user's thumb when metadata arrives,
                    // and revealed smoothly with expandVertically + fadeIn.
                    item(key = "book-online-info") {
                        val bInfo = bookOnlineInfo
                        val reduce = LocalReduceMotion.current
                        var lastInfo by remember { mutableStateOf(bInfo) }
                        if (bInfo != null) lastInfo = bInfo
                        AnimatedVisibility(
                            visible = !incognito && bInfo != null,
                            enter = if (reduce) androidx.compose.animation.EnterTransition.None
                            else androidx.compose.animation.expandVertically(tween(260, easing = GlassEase)) +
                                androidx.compose.animation.fadeIn(tween(220, easing = GlassEase)),
                            exit = if (reduce) androidx.compose.animation.ExitTransition.None
                            else androidx.compose.animation.shrinkVertically(tween(200, easing = GlassEase)) +
                                androidx.compose.animation.fadeOut(tween(160)),
                        ) {
                            lastInfo?.let { info ->
                                CatalogBookOnlineInfoCard(
                                    info = info,
                                    onOpenUrl = { url -> app.yomu.core.common.Share.openUrl(context, url) },
                                    modifier = tabBodyModifier.padding(horizontal = Dimens.l, vertical = Dimens.m),
                                )
                            }
                        }
                    }
                } else {
                    val list = displayedChapters
                    item(key = "chapters-title") { renderChaptersHeader(tabBodyModifier) }
                    if (showChapterSearch && !selecting) {
                        item(key = "chapters-search") {
                            SearchField(
                                query = chapterQuery,
                                onQueryChange = { chapterQuery = it },
                                placeholder = stringResource(CoreR.string.chapter_search_hint),
                                modifier = tabBodyModifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Dimens.l, vertical = Dimens.xs),
                            )
                        }
                    }
                    // A gap is named only when the numbering can be trusted; a restarted volume would make this a lie.
                    val gaps = missing
                    if (!gaps.isNullOrEmpty()) item(key = "chapters-missing") {
                        val sample = gaps.take(8).joinToString(", ") { n -> if (n % 1f == 0f) n.toInt().toString() else n.toString() }
                        val listed = if (gaps.size > 8) stringResource(R.string.chapters_missing_more, sample, gaps.size - 8) else sample
                        Text(
                            stringResource(R.string.chapters_missing, gaps.size, listed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = tabBodyModifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                        )
                    }
                    when {
                        list == null -> item(key = "chapters-loading") { SkeletonList(tabBodyModifier.fillMaxWidth().height(300.dp)) }
                        list.isEmpty() && total > 0 -> item(key = "chapters-filtered") {
                            Column(tabBodyModifier.fillMaxWidth().padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                Text(stringResource(R.string.chapters_filtered_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                YomuSecondaryButton(onClick = viewModel::resetFilters) { Text(stringResource(R.string.chapter_filters_reset)) }
                            }
                        }
                        list.isEmpty() && loadError == null && !refreshing -> item(key = "chapters-empty") {
                            Text(stringResource(R.string.chapters_empty), modifier = tabBodyModifier.padding(Dimens.l), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else -> itemsIndexed(list, key = { _, chapter -> chapter.id }) { index, ch ->
                            val task = pending[ch.id]
                            val downloadState = chapterDownloadState(ch.downloaded, task?.status)
                            val markLabel = stringResource(if (ch.read) R.string.mark_unread else R.string.mark_read)
                            val deleteLabel = stringResource(R.string.delete_download)
                            val deletedText = stringResource(R.string.title_downloads_deleted)
                            val undoLabel = stringResource(CoreR.string.undo)
                            val scheme = MaterialTheme.colorScheme
                            val rowMotion = if (outgoingTab != null) Modifier else motionItem()
                            ChapterActions(
                                deleting = downloadState == RowDownload.DONE,
                                modifier = rowMotion.then(tabBodyModifier),
                                enabled = !selecting,
                                start = SwipeAction.neutral(if (ch.read) Icons.Filled.RemoveDone else Icons.Filled.DoneAll, markLabel) {
                                    haptic.confirm()
                                    viewModel.setRead(listOf(ch.id), !ch.read)
                                },
                                end = when (downloadState) {
                                    RowDownload.DONE -> SwipeAction(ActionIcons.Delete, deleteLabel, scheme.errorContainer, scheme.onErrorContainer) {
                                        // Files go once the snackbar closes without "Undo", or if the user leaves the screen.
                                        haptic.confirm()
                                        scope.launch {
                                            val undone = try {
                                                snackbar.showSnackbar(deletedText, undoLabel, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed
                                            } catch (e: kotlinx.coroutines.CancellationException) {
                                                viewModel.deleteDownloads(listOf(ch.id), notify = false)
                                                throw e
                                            }
                                            if (!undone) viewModel.deleteDownloads(listOf(ch.id), notify = false)
                                        }
                                    }
                                    RowDownload.NONE, RowDownload.FAILED -> SwipeAction.neutral(
                                        ActionIcons.Download,
                                        stringResource(if (downloadState == RowDownload.FAILED) CoreR.string.retry else R.string.download),
                                    ) {
                                        haptic.confirm()
                                        viewModel.download(listOf(ch.id))
                                    }
                                    RowDownload.RUNNING, RowDownload.QUEUED -> null
                                },
                            ) { swipingEnd ->
                                ChapterRow(
                                    hasPages = e.type != ContentType.NOVEL,
                                    chapter = ch,
                                    number = ch.numberLabel(),
                                    numberWidth = numberWidth,
                                    pending = task,
                                    downloadState = downloadState,
                                    showDownload = !swipingEnd && !selecting,
                                    joinAbove = list.getOrNull(index - 1)?.id in selection,
                                    joinBelow = list.getOrNull(index + 1)?.id in selection,
                                    selected = ch.id in selection,
                                    onClick = { if (selecting) viewModel.toggleSelect(ch.id) else read(ch) },
                                    onLongClick = { viewModel.toggleSelect(ch.id) },
                                    onDownload = { viewModel.download(listOf(ch.id)) },
                                    onDelete = { viewModel.deleteDownloads(listOf(ch.id)) },
                                )
                            }
                        }
                    }
                }
                }
            }
                outgoingTab?.let { snap ->
                    Box(
                        Modifier
                            .matchParentSize()
                            .clearAndSetSemantics {}
                            .drawWithContent {
                                clipRect(top = snap.clipTopPx) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            .graphicsLayer {
                                val p = crossfadeProgress.value
                                val dir = if (direction == LayoutDirection.Rtl) -1f else 1f
                                val outSign = if (snap.forward) -1f else 1f
                                translationX = snap.startOffsetPx + outSign * dir * slideDistPx * p
                                alpha = (1f - p).coerceIn(0f, 1f)
                            },
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer { translationY = snap.contentTopPx },
                        ) {
                            when (snap) {
                                is OutgoingTabSnapshot.Details -> {
                                    snap.visibleKeys.forEach { key -> renderDetailsSection(key, Modifier) }
                                }
                                is OutgoingTabSnapshot.Chapters -> {
                                    if (snap.showHeader) renderChaptersHeader(Modifier)
                                    snap.visibleChapters.forEach { ch ->
                                        val task = pending[ch.id]
                                        val dlState = chapterDownloadState(ch.downloaded, task?.status)
                                        ChapterRow(
                                            hasPages = e.type != ContentType.NOVEL,
                                            chapter = ch,
                                            number = ch.numberLabel(),
                                            numberWidth = numberWidth,
                                            pending = task,
                                            downloadState = dlState,
                                            showDownload = !selecting,
                                            joinAbove = false,
                                            joinBelow = false,
                                            selected = ch.id in selection,
                                            interactive = false,
                                            onClick = {},
                                            onLongClick = {},
                                            onDownload = {},
                                            onDelete = {},
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            app.yomu.core.ui.components.FastScroller(
                target = listState.asFastScrollTarget(),
                contentDescription = stringResource(R.string.chapters),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(top = padding.calculateTopPadding(), bottom = navBarBottomPadding(96.dp)),
                label = { idx ->
                    if (isBook || (hasExtendedDetails && activeTab == "details")) return@FastScroller null
                    val offset = (listState.layoutInfo.totalItemsCount - (chapters?.size ?: 0)).coerceAtLeast(0)
                    chapters?.getOrNull(idx - offset)?.numberLabel()
                },
            )
            BoxWithConstraints(Modifier.matchParentSize()) {
                val panelWidth = Dimens.touch + Dimens.xs * 2
                val margin = FloatingNavBarDefaults.sideMargin(maxWidth, hasRoundAction = true)
                val selected = chapters.orEmpty().filter { it.id in selection }
                var lastSelected by remember { mutableStateOf(selected) }
                if (selected.isNotEmpty()) lastSelected = selected
                AnimatedVisibility(
                    visible = selecting,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            top = padding.calculateTopPadding(),
                            end = margin + (LocalNavActionDiameter.current - panelWidth) / 2,
                            bottom = maxOf(navBarBottomPadding(), padding.calculateBottomPadding()) + Dimens.xs,
                        ),
                    enter = if (reduceMotion) {
                        EnterTransition.None
                    } else {
                        fadeIn(tween(180, easing = GlassEase)) +
                            scaleIn(
                                tween(220, easing = GlassEase),
                                initialScale = 0.88f,
                                transformOrigin = TransformOrigin(0.5f, 1f),
                            )
                    },
                    exit = if (reduceMotion) {
                        ExitTransition.None
                    } else {
                        fadeOut(tween(140, easing = GlassEase)) +
                            scaleOut(
                                tween(160, easing = GlassEase),
                                targetScale = 0.88f,
                                transformOrigin = TransformOrigin(0.5f, 1f),
                            )
                    },
                ) {
                    val activeSelected = selected.ifEmpty { lastSelected }
                    GlassActionRail(backdrop = GlassBackdrop.Capture(topBarBackdrop)) {
                        val allRead = activeSelected.all { it.read }
                        GlassActionRailItem(
                            onClick = {
                                if (selection.isNotEmpty()) {
                                    haptic.confirm()
                                    viewModel.setRead(selection, !allRead)
                                }
                            },
                            contentDescription = stringResource(if (allRead) R.string.mark_unread else R.string.mark_read),
                            enabled = selecting,
                        ) {
                            Icon(if (allRead) Icons.Filled.RemoveDone else Icons.Filled.DoneAll, null)
                        }
                        val allBookmarked = activeSelected.all { it.bookmarked }
                        GlassActionRailItem(
                            onClick = {
                                if (selection.isNotEmpty()) {
                                    haptic.confirm()
                                    viewModel.setBookmarked(selection, !allBookmarked)
                                }
                            },
                            contentDescription = stringResource(if (allBookmarked) R.string.unbookmark else R.string.bookmark),
                            enabled = selecting,
                        ) {
                            BookmarkAnimatedIcon(
                                bookmarked = allBookmarked,
                                contentDescription = null,
                            )
                        }
                        GlassActionRailItem(
                            onClick = {
                                if (selection.isNotEmpty()) {
                                    haptic.confirm()
                                    viewModel.download(selection)
                                }
                            },
                            contentDescription = stringResource(R.string.download),
                            enabled = selecting,
                        ) {
                            Icon(ActionIcons.Download, null)
                        }
                        if (activeSelected.any { it.downloaded }) {
                            GlassActionRailItem(
                                onClick = {
                                    if (selection.isNotEmpty()) {
                                        haptic.confirm()
                                        viewModel.deleteDownloads(activeSelected.filter { it.downloaded }.map { it.id })
                                    }
                                },
                                contentDescription = stringResource(R.string.delete_download),
                                enabled = selecting,
                                destructive = true,
                            ) {
                                Icon(ActionIcons.Delete, null)
                            }
                        }
                        if (activeSelected.size == 1 && onPreviewChapter != null) {
                            GlassActionRailItem(
                                onClick = {
                                    if (selection.size == 1) {
                                        val target = activeSelected.first()
                                        viewModel.clearSelection()
                                        read(target, preview = true)
                                    }
                                },
                                contentDescription = stringResource(R.string.chapter_preview_action),
                                enabled = selecting,
                            ) {
                                Icon(Icons.Outlined.Visibility, null)
                            }
                        }
                    }
                }
            }
            val showScrollButtons by remember(selecting) {
                derivedStateOf {
                    !selecting && listState.layoutInfo.totalItemsCount > 24 && listState.firstVisibleItemIndex > 4
                }
            }
            AnimatedVisibility(
                visible = showScrollButtons,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navBarBottomPadding(Dimens.m)),
            ) {
                val reduce = LocalReduceMotion.current
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    GlassIconButton(onClick = {
                        scope.launch {
                            if (reduce) listState.scrollToItem(0)
                            else listState.animateScrollToItem(0)
                        }
                    }) {
                        Icon(Icons.Filled.ArrowUpward, stringResource(CoreR.string.scroll_to_top))
                    }
                    if (listState.canScrollForward) GlassIconButton(onClick = {
                        scope.launch {
                            val last = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                            if (reduce) listState.scrollToItem(last)
                            else listState.animateScrollToItem(last)
                        }
                    }) {
                        Icon(Icons.Filled.ArrowDownward, stringResource(CoreR.string.scroll_to_bottom))
                    }
                }
            }
        }
    }

    if (showJumpChapter) {
        val notFoundMsg = stringResource(CoreR.string.chapter_not_found)
        val reduce = LocalReduceMotion.current
        YomuDialog(
            onDismissRequest = { showJumpChapter = false },
            title = { Text(stringResource(CoreR.string.jump_to_chapter)) },
            text = {
                app.yomu.core.ui.components.GlassTextField(
                    value = jumpInput,
                    onValueChange = { raw -> jumpInput = raw.filter { it.isDigit() || it == '.' || it == ',' } },
                    label = { Text(stringResource(CoreR.string.chapter_number_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                GlassButton(
                    accent = true,
                    enabled = jumpInput.isNotBlank(),
                    onClick = {
                        val number = jumpInput.replace(',', '.').toFloatOrNull()
                        val list = chapters
                        showJumpChapter = false
                        if (number != null && !list.isNullOrEmpty()) {
                            val idx = list.indexOfFirst { ch -> ch.number != null && kotlin.math.abs(ch.number!! - number) < 0.01f }
                                .takeIf { it >= 0 }
                                ?: list.indexOfFirst { ch -> ch.name.contains(jumpInput.trim(), ignoreCase = true) }
                            if (idx >= 0) {
                                val headerOffset = (listState.layoutInfo.totalItemsCount - list.size).coerceAtLeast(0)
                                val targetPos = (headerOffset + idx).coerceIn(0, (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0))
                                scope.launch {
                                    if (reduce) listState.scrollToItem(targetPos)
                                    else listState.animateScrollToItem(targetPos)
                                }
                            } else {
                                scope.launch { snackbar.showSnackbar(notFoundMsg) }
                            }
                        } else {
                            scope.launch { snackbar.showSnackbar(notFoundMsg) }
                        }
                    },
                ) { Text(stringResource(CoreR.string.go)) }
            },
            dismissButton = {
                YomuSecondaryButton(onClick = { showJumpChapter = false }) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }

    editionComparison?.let { comparison ->
        EditionComparisonDialog(
            comparison = comparison,
            tabNames = tabs.associate { it.id to it.name },
            onDismiss = { editionComparison = null },
            onAddSeparately = { editionComparison = null; addEdition() },
            onOpenSaved = onOpenSavedEdition?.let { open -> { id -> editionComparison = null; open(id) } },
            onReplace = onReplaceSavedEdition?.let { replace ->
                { id -> editionComparison = null; replace(id, comparison.incoming.entry.id) }
            },
        )
    }
    expandedSection?.let { section ->
        val sectionTitle = when (section) {
            TrackerSection.CHARACTERS -> stringResource(R.string.tracker_page_characters)
            TrackerSection.STAFF -> stringResource(R.string.tracker_page_staff)
            TrackerSection.RECOMMENDATIONS -> stringResource(R.string.tracker_page_recommendations)
        }
        val svc = MetadataRepository.trackServiceOf(externalMetadata?.providerKind)
        TrackerSectionSheet(
            section = section,
            title = sectionTitle,
            characters = trackerCharacters ?: TrackerSectionState.Loading,
            staff = trackerStaff ?: TrackerSectionState.Loading,
            recommendations = trackerRecommendations ?: TrackerSectionState.Loading,
            onLoadMore = { viewModel.loadMoreTrackerSection(section) },
            onRetry = { viewModel.retryTrackerSection(section) },
            onOpenRecommendation = { id ->
                expandedSection = null
                if (svc != null && onOpenTrackerPage != null) onOpenTrackerPage(svc, id)
            },
            onOpenRecommendationItem = { rec ->
                expandedSection = null
                if (onFindInSources != null) {
                    onFindInSources(rec.title)
                } else if (svc != null && onOpenTrackerPage != null) {
                    onOpenTrackerPage(svc, rec.id)
                } else {
                    onOpenWebView(rec.url)
                }
            },
            onFindInSources = onFindInSources,
            onDismiss = { expandedSection = null },
        )
    }
    if (pickTabs) {
        // Hearting a title when tabs exist: pick its tabs first (none is fine).
        var chosen by remember { mutableStateOf(emptySet<Long>()) }
        TabsPickerSheet(
            title = stringResource(R.string.title_add_to_library),
            subtitle = stringResource(R.string.tabs_pick_hint),
            tabs = tabs.map { TabOption(it.id, it.name, if (it.id in chosen) ToggleableState.On else ToggleableState.Off) },
            onToggle = { id -> chosen = if (id in chosen) chosen - id else chosen + id },
            onCreate = { name -> viewModel.createTab(name) { id -> chosen = chosen + id } },
            onDismiss = { pickTabs = false },
            confirmLabel = stringResource(CoreR.string.add),
            onConfirm = { viewModel.setFavorite(true, chosen); pickTabs = false },
        )
    }
    if (editTabs) {
        TabsPickerSheet(
            title = stringResource(R.string.tabs_pick_title),
            subtitle = e?.title,
            tabs = tabs.map { TabOption(it.id, it.name, if (it.id in entryTabs) ToggleableState.On else ToggleableState.Off) },
            onToggle = { id -> viewModel.setTab(id, id !in entryTabs) },
            onCreate = { name -> viewModel.createTab(name) { id -> viewModel.setTab(id, true) } },
            onDismiss = { editTabs = false },
        )
    }
    if (updateSchedule && e != null) {
        // Per-title schedule: the app-wide interval, a title-specific one, or no automatic check at all.
        val title = e
        var interval by remember(title.id, title.updateIntervalHours) { mutableStateOf(title.updateIntervalHours) }
        var excluded by remember(title.id, title.updateExcluded) { mutableStateOf(title.updateExcluded) }
        YomuDialog(
            onDismissRequest = { updateSchedule = false },
            title = { Text(stringResource(R.string.update_schedule_title)) },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        YomuSwitch(checked = !excluded, onCheckedChange = { excluded = !it })
                        Text(stringResource(R.string.update_schedule_auto), Modifier.padding(start = Dimens.s))
                    }
                    if (!excluded) {
                        Text(
                            stringResource(R.string.update_schedule_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = Dimens.s),
                        )
                        listOf<Int?>(null, 3, 6, 12, 24, 48, 168).forEach { option ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = Dimens.touch)
                                    .selectable(selected = interval == option, role = Role.RadioButton, onClick = { interval = option }),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                YomuRadioButton(selected = interval == option, onClick = null)
                                Text(
                                    if (option == null) stringResource(R.string.update_schedule_default)
                                    else stringResource(R.string.update_schedule_hours, option),
                                    Modifier.padding(start = Dimens.s),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                GlassButton(accent = true, onClick = {
                    viewModel.setUpdateExcluded(excluded)
                    viewModel.setUpdateInterval(if (excluded) title.updateIntervalHours else interval)
                    updateSchedule = false
                }) { Text(stringResource(CoreR.string.save)) }
            },
            dismissButton = { YomuSecondaryButton(onClick = { updateSchedule = false }) { Text(stringResource(CoreR.string.cancel)) } },
        )
    }
    if (showTracking) TrackingSheet(viewModel, onDismiss = { showTracking = false }, onOpenTrackerPage = onOpenTrackerPage)
    if (showDisplay) {
        ChapterDisplaySheet(
            display = display,
            scanlators = scanlators,
            onSort = viewModel::setSort,
            onChange = { transform -> viewModel.updateDisplay(transform) },
            onToggleScanlator = viewModel::toggleScanlator,
            onReset = viewModel::resetFilters,
            onUseForAll = { viewModel.useDisplayForAll(); showDisplay = false },
            onDismiss = { showDisplay = false },
        )
    }
    if (askCount) {
        TextInputDialog(
            title = stringResource(R.string.download_custom_title),
            label = stringResource(R.string.download_custom_label),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            onConfirm = { text -> text.toIntOrNull()?.takeIf { it > 0 }?.let { viewModel.downloadNext(it.coerceAtMost(MAX_CUSTOM_DOWNLOAD)) } },
            onDismiss = { askCount = false },
        )
    }
    val readDeletion by viewModel.readDeletionPreview.collectAsStateWithLifecycle()
    readDeletion?.let { preview ->
        ConfirmDialog(
            title = stringResource(R.string.download_delete_read),
            text = stringResource(R.string.download_delete_read_confirm, preview.delete.size, Files.humanSize(preview.plan.bytesFreed)),
            confirmLabel = stringResource(CoreR.string.delete),
            onConfirm = { haptic.confirm(); viewModel.deleteReadDownloads(preview.delete.map { it.chapterId }) },
            onDismiss = viewModel::dismissReadDeletion,
            destructive = true,
        )
    }
    if (confirmDeleteAll) {
        ConfirmDialog(
            title = stringResource(R.string.download_delete_all),
            text = stringResource(R.string.download_delete_all_confirm),
            confirmLabel = stringResource(CoreR.string.delete),
            onConfirm = { haptic.confirm(); viewModel.deleteAllDownloads() },
            onDismiss = { confirmDeleteAll = false },
            destructive = true,
        )
    }
    val offlineReport by viewModel.offlineReport.collectAsStateWithLifecycle()
    offlineReport?.let { report ->
        YomuDialog(
            onDismissRequest = viewModel::dismissOfflineReport,
            title = { Text(stringResource(CoreR.string.offline_check_title)) },
            text = {
                Text(
                    when {
                        report.downloadedChapters == 0 -> stringResource(CoreR.string.offline_check_none)
                        report.brokenChapterIds.isEmpty() -> stringResource(
                            CoreR.string.offline_check_ok,
                            report.healthyChapters,
                            report.totalChapters,
                            Files.humanSize(report.totalBytes),
                        )
                        else -> stringResource(
                            CoreR.string.offline_check_broken,
                            report.brokenChapterIds.size,
                            report.downloadedChapters,
                            Files.humanSize(report.totalBytes),
                        )
                    },
                )
            },
            confirmButton = {
                if (report.brokenChapterIds.isNotEmpty()) {
                    GlassButton(accent = true, onClick = viewModel::repairBrokenDownloads) {
                        Text(stringResource(CoreR.string.offline_check_repair, report.brokenChapterIds.size))
                    }
                } else {
                    YomuSecondaryButton(onClick = viewModel::dismissOfflineReport) { Text(stringResource(CoreR.string.close)) }
                }
            },
            dismissButton = if (report.brokenChapterIds.isNotEmpty()) {
                { YomuTextButton(onClick = viewModel::dismissOfflineReport) { Text(stringResource(CoreR.string.close)) } }
            } else null,
        )
    }
    mobileAsk?.let { (id, preview) ->
        YomuDialog(
            onDismissRequest = { mobileAsk = null },
            equalActions = false,
            icon = { Icon(Icons.Outlined.SignalCellularAlt, null) },
            title = { Text(stringResource(R.string.mobile_read_title)) },
            text = { Text(stringResource(R.string.mobile_read_text)) },
            confirmButton = { GlassButton(accent = true, onClick = { mobileAsk = null; openChapter(id, preview) }) { Text(stringResource(R.string.mobile_read_anyway)) } },
            dismissButton = {
                YomuSecondaryButton(onClick = { mobileAsk = null; viewModel.download(listOf(id)) }) { Text(stringResource(R.string.download)) }
                YomuSecondaryButton(onClick = { mobileAsk = null }) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }
}

/** Width of the chapter number badges: the widest real number of the list, so that the titles line up. */
@Composable
private fun rememberNumberWidth(chapters: List<ChapterInfo>?, total: Int): Dp {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val sample = remember(chapters, total) {
        chapters.orEmpty().mapNotNull { it.numberLabel() }.maxByOrNull { it.length }
            ?: "8".repeat(total.coerceAtLeast(1).toString().length.coerceAtLeast(2))
    }
    return remember(sample, style, density) {
        with(density) { measurer.measure(sample, style).size.width.toDp() } + 14.dp
    }
}

/** "Read 12 of 368 · Downloaded 5" with a progress bar, above the chapter list. */
@Composable
private fun ChapterProgress(stats: ChapterStats, page: Int? = null) {
    val fraction by animateMotionFloat(if (stats.total > 0) stats.read.toFloat() / stats.total else 0f, label = "read-progress")
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        YomuProgressBar(progress = fraction, modifier = Modifier.fillMaxWidth())
        MetaLine(
            listOfNotNull(
                page?.let { MetaItem(Icons.Filled.PlayArrow, stringResource(R.string.title_saved_page, it)) },
                MetaItem(Icons.Outlined.TaskAlt, stringResource(R.string.chapters_read_of, stats.read, stats.total)),
                stats.downloaded.takeIf { it > 0 }?.let { MetaItem(Icons.Filled.DownloadDone, stringResource(R.string.chapters_downloaded_n, it)) },
            ),
            maxLines = if (LocalDensity.current.fontScale >= 1.3f) 3 else 1,
        )
    }
}

private const val MAX_CUSTOM_DOWNLOAD = 1000

@Composable
private fun sortLabel(display: ChapterDisplay): String = stringResource(
    when (display.sort) {
        ChapterSortMode.NUMBER -> R.string.chapter_sort_number
        ChapterSortMode.SOURCE -> R.string.chapter_sort_source
        ChapterSortMode.UPLOAD_DATE -> R.string.chapter_sort_date
    },
)

/** Sort, filters and groups of the chapter list. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChapterDisplaySheet(
    display: ChapterDisplay,
    scanlators: List<String>,
    onSort: (ChapterSortMode) -> Unit,
    onChange: ((ChapterDisplay) -> ChapterDisplay) -> Unit,
    onToggleScanlator: (String) -> Unit,
    onReset: () -> Unit,
    onUseForAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    YomuSheet(onDismiss = onDismiss) {
        FilterSheetBody(stringResource(R.string.chapter_display_for_all), onUseForAll) {
            SheetTitle(stringResource(R.string.sort_and_filter), trailing = {
                YomuTextButton(onClick = onReset, enabled = display.isFiltered) {
                    Text(stringResource(R.string.filters_reset))
                }
            })
            SheetSectionHeader(stringResource(R.string.chapter_sort))
            SettingsGroup {
                ChapterSortMode.entries.forEachIndexed { idx, mode ->
                    if (idx > 0) SheetRowDivider()
                    val selected = display.sort == mode
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Dimens.touch)
                            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                            .selectable(selected = selected, role = Role.RadioButton, onClick = { onSort(mode) })
                            .padding(horizontal = Dimens.l, vertical = Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YomuRadioButton(selected = selected, onClick = null)
                        Text(
                            sortLabel(display.copy(sort = mode)),
                            Modifier.weight(1f).padding(start = Dimens.m),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        if (selected) {
                            Icon(
                                Icons.Filled.ArrowUpward,
                                stringResource(if (display.descending) R.string.sort_newest_first else R.string.sort_oldest_first),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            SheetSectionHeader(stringResource(R.string.chapter_filter), Modifier.padding(top = Dimens.s))
            SettingsGroup {
                FilterRow(stringResource(R.string.chapter_filter_unread), display.unreadOnly) { v -> onChange { it.copy(unreadOnly = v) } }
                SheetRowDivider()
                FilterRow(stringResource(R.string.chapter_filter_downloaded), display.downloadedOnly) { v -> onChange { it.copy(downloadedOnly = v) } }
                SheetRowDivider()
                FilterRow(stringResource(R.string.chapter_filter_bookmarked), display.bookmarkedOnly) { v -> onChange { it.copy(bookmarkedOnly = v) } }
                SheetRowDivider()
                FilterRow(stringResource(R.string.chapter_filter_duplicates), display.hideDuplicates, stringResource(R.string.chapter_filter_duplicates_sum)) { v ->
                    onChange { it.copy(hideDuplicates = v) }
                }
            }
            if (scanlators.size > 1) {
                SheetSectionHeader(stringResource(R.string.chapter_groups), Modifier.padding(top = Dimens.s))
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = Dimens.xl),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    scanlators.forEach { name ->
                        val included = name !in display.excludedScanlators
                        GlassPill(
                            selected = included,
                            onClick = { onToggleScanlator(name) },
                            modifier = Modifier.semantics { selected = included },
                        ) {
                            Row(
                                Modifier.padding(horizontal = Dimens.m, vertical = Dimens.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                            ) {
                                if (included) Icon(ActionIcons.Check, null, Modifier.size(16.dp))
                                Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Text(
                    stringResource(R.string.chapter_groups_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.xl, vertical = Dimens.xs),
                )
            }
        }
    }
}

@Composable
private fun FilterRow(label: String, checked: Boolean, summary: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.touch).toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = Dimens.l, vertical = Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Dimens.m)) {
            Text(label)
            if (summary != null) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        YomuCheckbox(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun TitleMarkRow(entry: CatalogEntry, viewModel: TitleViewModel) {
    val mark by viewModel.mark.collectAsStateWithLifecycle()
    var status by remember(entry.id) { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Dimens.l)) {
        val narrow = maxWidth < 350.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
        val stars: @Composable () -> Unit = {
            app.yomu.core.ui.components.AdaptiveWorkRating(
                workKey = "title:${entry.id}",
                bookId = null,
                catalogItemId = entry.id,
                title = entry.title,
                fallbackStars5 = mark.rating,
                onFallbackStars5 = { score -> viewModel.updateMark { it.copy(rating = score) } },
                compact = true,
            )
        }
        val picker: @Composable () -> Unit = {
            Box {
                YomuTextButton(onClick = { status = true }) {
                    Text(stringResource(mark.status?.markLabel() ?: R.string.title_my_status))
                    Icon(Icons.Outlined.UnfoldMore, null, Modifier.size(18.dp).turnOnChange(status, duration = 180))
                }
                YomuDropdownMenu(expanded = status, onDismissRequest = { status = false }) {
                    (ReadingStatus.entries + listOf<ReadingStatus?>(null)).forEach { option ->
                        YomuMenuItem(
                            text = stringResource(option?.markLabel() ?: R.string.title_auto_status),
                            icon = option.markIcon(),
                            selected = mark.status == option,
                            onClick = {
                                viewModel.updateMark { it.copy(status = option) }
                                status = false
                            },
                        )
                    }
                }
            }
        }
        if (narrow) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                stars()
                picker()
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                stars()
                picker()
            }
        }
    }
}

private fun ReadingStatus?.markIcon() = when (this) {
    null -> Icons.Filled.AutoAwesome
    ReadingStatus.NEW -> Icons.Filled.FiberNew
    ReadingStatus.READING -> ReadingGlyph
    ReadingStatus.FINISHED -> Icons.Filled.CheckCircle
    ReadingStatus.ON_HOLD -> Icons.Filled.PauseCircle
    ReadingStatus.DROPPED -> DroppedGlyph
    ReadingStatus.PLAN_TO_READ -> Icons.Filled.Schedule
}

private fun ReadingStatus.markLabel() = when (this) {
    ReadingStatus.NEW -> CoreR.string.status_new
    ReadingStatus.READING -> CoreR.string.status_reading
    ReadingStatus.FINISHED -> CoreR.string.status_finished
    ReadingStatus.ON_HOLD -> CoreR.string.status_on_hold
    ReadingStatus.DROPPED -> CoreR.string.status_dropped
    ReadingStatus.PLAN_TO_READ -> CoreR.string.status_planned
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TitleHeader(
    e: CatalogEntry,
    sourceName: String?,
    inPane: Boolean,
    coverUrl: String?,
    sourceCoverUrl: String? = null,
    trackerCoverUrl: String? = null,
    topInset: Dp,
    sourceInfo: SourceInfo?,
    onOpenSource: ((Long) -> Unit)?,
    onAuthor: ((String) -> Unit)?,
) {
    val context = LocalContext.current
    val haptic = app.yomu.core.ui.components.rememberHaptic()
    var showCoverViewer by rememberSaveable(e.id, coverUrl) { mutableStateOf(false) }
    val sourceLabel = stringResource(app.yomu.core.ui.R.string.image_cover_source)
    val trackerLabel = stringResource(app.yomu.core.ui.R.string.image_cover_tracker)
    val copiedMsg = stringResource(app.yomu.core.ui.R.string.copied)
    val copyActionLabel = stringResource(app.yomu.core.ui.R.string.copy)
    val viewCoverLabel = stringResource(app.yomu.core.ui.R.string.image_view_full)
    val viewerItems = remember(sourceCoverUrl, trackerCoverUrl, coverUrl, sourceLabel, trackerLabel, e.title) {
        val src = sourceCoverUrl?.takeIf { it.isNotBlank() }
        val trk = trackerCoverUrl?.takeIf { it.isNotBlank() }
        when {
            src != null && trk != null && src != trk -> listOf(
                app.yomu.core.ui.components.ImageViewerItem(src, label = sourceLabel, title = e.title),
                app.yomu.core.ui.components.ImageViewerItem(trk, label = trackerLabel, title = e.title),
            )
            coverUrl != null -> listOf(app.yomu.core.ui.components.ImageViewerItem(coverUrl, title = e.title))
            else -> emptyList()
        }
    }
    if (showCoverViewer && viewerItems.isNotEmpty()) {
        val initialIdx = if (viewerItems.size > 1 && coverUrl == trackerCoverUrl) 1 else 0
        app.yomu.core.ui.components.FullscreenImageViewer(
            model = coverUrl,
            contentDescription = e.title,
            items = viewerItems,
            initialIndex = initialIdx,
            onDismiss = { showCoverViewer = false },
        )
    }
    val tint = app.yomu.core.ui.components.rememberCoverColor(coverUrl, app.yomu.core.ui.components.coverPlaceholderColor(e.title))
    Box(Modifier.fillMaxWidth()) {
        if (coverUrl != null && !app.yomu.core.ui.components.LocalHideCovers.current) {
            val ctx = LocalContext.current
            val backdropModel = remember(ctx, coverUrl) {
                coil3.request.ImageRequest.Builder(ctx).data(coverUrl).size(160, 240).build()
            }
            AsyncImage(
                model = backdropModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().blur(24.dp).alpha(0.35f),
            )
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.surface)),
            ),
        )
        Box(Modifier.matchParentSize().coverTint(tint))
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = topInset).padding(Dimens.l)) {
            // The same card as a book's details: a poster on a phone, the cover beside the text on a wide pane.
            val poster = !inPane && maxWidth < 480.dp
            var measuredRatio by remember(coverUrl) { mutableStateOf(CoverAspectCache.ratioOf(coverUrl)) }
            val isWideCover = (measuredRatio ?: 0f) > 1.15f
            val targetCoverWidth = when {
                poster && isWideCover -> (maxWidth * 0.82f).coerceAtMost(296.dp)
                poster -> (maxWidth * 0.46f).coerceAtMost(176.dp)
                else -> 112.dp
            }
            val reduceMotion = LocalReduceMotion.current
            val coverWidth by animateDpAsState(
                targetValue = targetCoverWidth,
                animationSpec = if (reduceMotion) snap() else tween(220),
                label = "title-cover-width",
            )
            val details: @Composable () -> Unit = {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = if (poster) Alignment.CenterHorizontally else Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TitleActions(e.title) { actions ->
                        Text(
                            e.title,
                            textAlign = if (poster) TextAlign.Center else TextAlign.Start,
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = actions,
                        )
                    }
                    val people = listOfNotNull(e.author, e.artist).map { it.trim().trimEnd(',', ';').trim() }
                        .filter { it.isNotBlank() }.distinctBy { it.lowercase() }
                    FlowRow(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s, if (poster) Alignment.CenterHorizontally else Alignment.Start),
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    ) {
                        people.forEach { person ->
                            Row(
                                Modifier
                                    .combinedClickable(
                                        enabled = true,
                                        onClick = { onAuthor?.invoke(person) },
                                        onLongClick = {
                                            haptic.perform()
                                            app.yomu.core.ui.components.copyText(context, person, person)
                                        },
                                        onLongClickLabel = copyActionLabel,
                                    )
                                    .heightIn(min = 28.dp)
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MetaLine(listOf(MetaItem(Icons.Outlined.Person, person)), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            }
                        }
                        if (sourceName != null) {
                            Row(
                                Modifier
                                    .clickable(enabled = onOpenSource != null) { onOpenSource?.invoke(e.sourceId) }
                                    .heightIn(min = 28.dp)
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (sourceInfo != null) SourceIcon(sourceInfo, size = 18.dp)
                                else Icon(Icons.Outlined.Extension, null, Modifier.size(16.dp))
                                Text(sourceName, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (onOpenSource != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(16.dp))
                            }
                        }
                        Row(
                            Modifier
                                .heightIn(min = 28.dp)
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MetaLine(
                                listOfNotNull(
                                    statusLabel(context, e.status)?.let { MetaItem(statusIcon(e.status), it) },
                                    MetaItem(typeIcon(e.type), contentLabel(context, e.type)),
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            val heroPlaceholder = when (e.type) {
                ContentType.MANGA -> CoverPlaceholderStyle.MANGA
                ContentType.AUDIO -> CoverPlaceholderStyle.AUDIO
                else -> CoverPlaceholderStyle.BOOK
            }
            if (poster) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    CoverImage(
                        model = coverUrl,
                        title = e.title,
                        placeholderStyle = heroPlaceholder,
                        shape = MaterialTheme.shapes.extraLarge,
                        modifier = Modifier
                            .width(coverWidth)
                            .clip(MaterialTheme.shapes.extraLarge)
                            .clickable(
                                enabled = viewerItems.isNotEmpty(),
                                onClickLabel = viewCoverLabel,
                                onClick = {
                                    haptic.perform()
                                    showCoverViewer = true
                                },
                            ),
                        adaptiveAspect = true,
                        minAspect = 2f / 3f,
                        maxAspect = 16f / 10f,
                        sourceId = e.sourceId,
                        onAspectMeasured = { measuredRatio = it },
                    )
                    Box(Modifier.fillMaxWidth()) { details() }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.l), verticalAlignment = Alignment.CenterVertically) {
                    CoverImage(
                        model = coverUrl,
                        title = e.title,
                        placeholderStyle = heroPlaceholder,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .width(coverWidth)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(
                                enabled = viewerItems.isNotEmpty(),
                                onClickLabel = viewCoverLabel,
                                onClick = {
                                    haptic.perform()
                                    showCoverViewer = true
                                },
                            ),
                        adaptiveAspect = true,
                        minAspect = 2f / 3f,
                        maxAspect = 16f / 10f,
                        sourceId = e.sourceId,
                        onAspectMeasured = { measuredRatio = it },
                    )
                    Box(Modifier.weight(1f)) { details() }
                }
            }
        }
    }
}

/** The main action of a title card, in the same place and shape as "Read" on a book's details. */
@Composable
private fun TitlePrimaryAction(
    target: ChapterInfo?,
    started: Boolean,
    stats: ChapterStats,
    onRead: () -> Unit,
    bookLabel: String? = null,
    hasPages: Boolean = false,
    pending: Boolean = false,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
        verticalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        val interaction = remember { MutableInteractionSource() }
        val forward = rememberActionMotion()
        GlassButton(
            accent = true,
            enabled = !pending,
            onClick = { forward.play(); onRead() },
            interactionSource = interaction,
            modifier = Modifier.fillMaxWidth().clip(CircleShape).pressPulse(interaction, scaleOnPress = true),
        ) {
            Icon(Icons.Filled.PlayArrow, null, Modifier.graphicsLayer {
                translationX = 2.dp.toPx() * forward.progress
            })
            val stacked = bookLabel == null && LocalDensity.current.fontScale >= 1.3f
            val chapterLabel = when {
                bookLabel != null -> bookLabel
                pending || stacked -> stringResource(if (started) R.string.title_continue else R.string.title_start)
                else -> stringResource(
                    if (started) R.string.title_primary_continue else R.string.title_primary_start,
                    target?.name.orEmpty(),
                )
            }
            Column(Modifier.padding(start = Dimens.s), horizontalAlignment = Alignment.CenterHorizontally) {
                MotionContent(chapterLabel, label = "continue-chapter") { text ->
                    Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (stacked) {
                    Text(
                        target?.name.orEmpty(), style = MaterialTheme.typography.labelSmall,
                        minLines = 1, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (bookLabel == null) {
            // Measure the real progress row even before the independent totals flow emits.
            val page = target?.lastPageRead?.takeIf { hasPages && it > 0 }?.plus(1)
            Box(if (stats.total > 0) Modifier else Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics {}) {
                ChapterProgress(stats, page)
            }
        }
    }
}

/** Keep a readable text column beside up to five actions, or give each group its own line. */
@Composable
private fun TitleActionRow(
    modifier: Modifier,
    details: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier) {
        if (maxWidth < Dimens.touch * 5 + 128.dp * LocalDensity.current.fontScale) {
            Column(Modifier.fillMaxWidth()) {
                details()
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { actions() }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { details() }
                actions()
            }
        }
    }
}

/** The title's extension is gone: downloaded chapters still open, new ones need another source. */
@Composable
private fun MissingSourceCard(onMigrate: () -> Unit) {
    Surface(
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
    ) {
        TitleActionRow(
            modifier = Modifier.fillMaxWidth()
                .glassFinish(GlassFinishRole.Dock, MaterialTheme.shapes.medium, GlassBackdrop.AlreadyBlurred)
                .padding(start = Dimens.l, top = Dimens.s, bottom = Dimens.s, end = Dimens.xs),
            details = {
                Row(Modifier.padding(end = Dimens.m), horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                    Icon(Icons.Outlined.ExtensionOff, null, tint = MaterialTheme.colorScheme.error)
                    Text(stringResource(R.string.title_source_missing), style = MaterialTheme.typography.bodyMedium)
                }
            },
        ) {
            YomuTextButton(onClick = onMigrate) { Text(stringResource(R.string.title_find_replacement)) }
        }
    }
}

@Composable
private fun Description(text: String) {
    ExpandableText(
        text = text.trim(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Dimens.l, end = Dimens.l, top = Dimens.m, bottom = Dimens.xs),
        collapsedMaxLines = 3,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        expandLabel = stringResource(R.string.show_more),
        collapseLabel = stringResource(R.string.show_less),
        selectableWhenExpanded = true,
        header = {
            Text(stringResource(R.string.title_about_heading), style = MaterialTheme.typography.titleMedium)
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogBookOnlineInfoCard(
    info: app.yomu.data.catalog.BookOnlineInfo,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    YomuCard(shape = MaterialTheme.shapes.medium, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(CoreR.string.book_info_card_title, info.provider),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                info.rating?.let { r ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        contentColor = MaterialTheme.colorScheme.primary,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Dimens.s, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(app.yomu.core.ui.components.YomuStar, null, Modifier.size(13.dp))
                            val ratingLabel = buildString {
                                append(String.format(java.util.Locale.US, "%.1f", r))
                                info.ratingsCount?.takeIf { it > 0 }?.let { c ->
                                    append(" (")
                                    append(if (c >= 1000) String.format(java.util.Locale.US, "%.1fK", c / 1000f) else c.toString())
                                    append(')')
                                }
                            }
                            Text(
                                ratingLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                info.infoUrl?.let { url ->
                    GlassIconButton(onClick = { onOpenUrl(url) }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, stringResource(CoreR.string.book_info_open), Modifier.size(18.dp))
                    }
                }
            }
            info.series?.takeIf { it.isNotBlank() }?.let { seriesName ->
                Text(
                    seriesName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val metaLine = listOfNotNull(
                info.year?.toString(),
                info.pages?.let { stringResource(CoreR.string.book_info_pages, it) },
                info.publisher,
                info.language?.uppercase(),
            ).joinToString(" · ")
            if (metaLine.isNotBlank()) {
                Text(
                    metaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            info.description?.takeIf { it.isNotBlank() }?.let { desc ->
                ExpandableText(
                    text = desc,
                    collapsedMaxLines = 3,
                    color = MaterialTheme.colorScheme.onSurface,
                    expandLabel = stringResource(R.string.show_more),
                    collapseLabel = stringResource(R.string.show_less),
                )
            }
            if (info.subjects.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    info.subjects.take(5).forEach { subject ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                subject,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkRow(
    link: SBookLink,
    task: DownloadItem?,
    downloadState: RowDownload,
    downloadedBookId: Long?,
    showTrailing: Boolean,
    onDownload: () -> Unit,
    onOpenBook: (Long) -> Unit,
) {
    val isReadyToOpen = !link.isAudioStream && downloadState == RowDownload.DONE && downloadedBookId != null
    val rowClick: () -> Unit = {
        if (isReadyToOpen && downloadedBookId != null) onOpenBook(downloadedBookId) else onDownload()
    }
    val pct = ((task?.progress ?: 0f) * 100f).toInt().coerceIn(0, 99)
    val failure = task?.takeIf { it.status == DownloadStatus.FAILED }?.let {
        it.error?.takeIf { err -> err.isNotBlank() } ?: stringResource(R.string.download_failed)
    }
    YomuListItem(
        headlineContent = {
            Text(
                if (link.isAudioStream) stringResource(R.string.title_listen_online)
                else link.title?.takeIf { it.isNotBlank() } ?: link.formatLabel,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    val info = listOfNotNull(
                        if (link.isAudioStream) stringResource(R.string.title_listen_online_hint) else link.formatLabel,
                        link.size?.takeIf { it > 0 }?.let { Files.humanSize(it) },
                    ).joinToString(" · ")
                    Text(
                        info,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    when (downloadState) {
                        RowDownload.DONE -> Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            contentColor = MaterialTheme.colorScheme.primary,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(Icons.Filled.DownloadDone, null, Modifier.size(12.dp))
                                Text(
                                    stringResource(R.string.hist_filter_downloaded),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                        RowDownload.RUNNING -> Text(
                            stringResource(CoreR.string.book_downloading_percent, pct),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                        RowDownload.QUEUED -> Text(
                            stringResource(R.string.download),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        else -> Unit
                    }
                }
                if (failure != null) {
                    Text(
                        failure,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        leadingContent = {
            Icon(
                if (link.isAudioStream) Icons.Outlined.Headphones else Icons.Outlined.Description,
                null,
                tint = if (downloadState == RowDownload.DONE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            if (!showTrailing) {
                Spacer(Modifier.size(Dimens.touch))
            } else if (link.isAudioStream) {
                GlassIconButton(onClick = onDownload) {
                    Icon(Icons.Outlined.Headphones, stringResource(R.string.title_listen), tint = MaterialTheme.colorScheme.primary)
                }
            } else {
                MotionContent(downloadState, label = "book-link-download") { st ->
                    when (st) {
                        RowDownload.FAILED -> GlassIconButton(onClick = onDownload) {
                            Icon(Icons.Filled.ErrorOutline, stringResource(CoreR.string.retry), tint = MaterialTheme.colorScheme.error)
                        }
                        RowDownload.RUNNING -> Box(Modifier.size(Dimens.touch), contentAlignment = Alignment.Center) {
                            val progress by animateMotionFloat(task?.progress ?: 0f, label = "book-link-progress")
                            DownloadStateIcon(
                                state = DownloadIconState.Downloading,
                                progress = progress,
                                contentDescription = stringResource(R.string.download),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        RowDownload.QUEUED -> Box(Modifier.size(Dimens.touch), contentAlignment = Alignment.Center) {
                            DownloadStateIcon(
                                state = DownloadIconState.Downloading,
                                progress = null,
                                contentDescription = stringResource(R.string.download),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        RowDownload.DONE -> GlassIconButton(onClick = rowClick) {
                            DownloadStateIcon(
                                state = DownloadIconState.Done,
                                contentDescription = stringResource(R.string.hist_filter_downloaded),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        RowDownload.NONE -> GlassIconButton(onClick = onDownload) {
                            DownloadStateIcon(
                                state = DownloadIconState.Idle,
                                contentDescription = stringResource(R.string.download),
                            )
                        }
                    }
                }
            }
        },
        modifier = Modifier.clickable(onClick = rowClick),
    )
}

/** Download state of a chapter row, for animating between its icons. */
internal enum class RowDownload { FAILED, RUNNING, QUEUED, DONE, NONE }

internal fun chapterDownloadState(downloaded: Boolean, status: DownloadStatus?): RowDownload = when (status) {
    DownloadStatus.FAILED, DownloadStatus.NEEDS_SOLVE -> RowDownload.FAILED
    DownloadStatus.RUNNING -> RowDownload.RUNNING
    DownloadStatus.PAUSED, DownloadStatus.QUEUED -> RowDownload.QUEUED
    DownloadStatus.DONE, DownloadStatus.CANCELLED, null -> if (downloaded) RowDownload.DONE else RowDownload.NONE
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterRow(
    hasPages: Boolean,
    chapter: ChapterInfo,
    number: String?,
    numberWidth: Dp,
    pending: DownloadItem?,
    downloadState: RowDownload,
    showDownload: Boolean,
    joinAbove: Boolean,
    joinBelow: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
) {
    val date = remember(chapter.uploadDate) {
        if (chapter.uploadDate > 0) DateFormat.getDateInstance(DateFormat.SHORT).format(Date(chapter.uploadDate)) else null
    }
    val container by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        motionSpec(tween(200, easing = GlassEase)),
        label = "row-container",
    )
    val top = if (selected && joinAbove) 0.dp else Dimens.m
    val bottom = if (selected && joinBelow) 0.dp else Dimens.m
    YomuListItem(
        shape = RoundedCornerShape(top, top, bottom, bottom),
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                if (chapter.bookmarked) Icon(Icons.Outlined.Bookmarks, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                if (chapter.isNew) Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall))
                Text(chapter.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        },
        supportingContent = {
            val parts = listOfNotNull(
                date?.let { MetaItem(Icons.Outlined.CalendarToday, it) },
                chapter.scanlator?.takeIf { it.isNotBlank() }?.let { MetaItem(Icons.Outlined.Groups, it) },
                if (hasPages && !chapter.read && chapter.lastPageRead > 0) MetaItem(Icons.Outlined.AutoStories, stringResource(R.string.chapter_page, chapter.lastPageRead + 1)) else null,
            )
            val failure = pending?.takeIf { it.status == DownloadStatus.FAILED }?.let { it.error?.takeIf { e -> e.isNotBlank() } ?: stringResource(R.string.download_failed) }
            if (parts.isNotEmpty() || failure != null) {
                Column {
                    if (LocalDensity.current.fontScale >= 1.3f) {
                        parts.forEach { part ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                            ) {
                                Icon(part.icon, null, Modifier.size(16.dp))
                                Text(part.text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else if (parts.isNotEmpty()) {
                        MetaLine(parts, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (failure != null) {
                        Text(failure, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        trailingContent = {
            if (!showDownload) Spacer(Modifier.size(Dimens.touch)) else MotionContent(downloadState, label = "chapter-download") { st ->
                when (st) {
                    RowDownload.FAILED -> GlassIconButton(onClick = onDownload) {
                        Icon(Icons.Filled.ErrorOutline, stringResource(CoreR.string.retry), tint = MaterialTheme.colorScheme.error)
                    }
                    RowDownload.RUNNING -> Box(Modifier.size(Dimens.touch), contentAlignment = Alignment.Center) {
                        val progress by animateMotionFloat(pending?.progress ?: 0f, label = "chapter-progress")
                        DownloadStateIcon(
                            state = DownloadIconState.Downloading,
                            progress = progress,
                            contentDescription = stringResource(R.string.download),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    RowDownload.QUEUED -> Box(Modifier.size(Dimens.touch), contentAlignment = Alignment.Center) {
                        DownloadStateIcon(
                            state = DownloadIconState.Downloading,
                            progress = null,
                            contentDescription = stringResource(R.string.download_queued),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    RowDownload.DONE -> {
                        // MotionContent mounts a new icon. Only draw the check on an actual transition.
                        val reduced = LocalReduceMotion.current
                        val drawn by transition.animateFloat(
                            transitionSpec = { tween(if (reduced) 0 else YomuMotion.TAB_SWITCH_MS, easing = YomuMotion.IconEase) },
                            label = "chapter-completed",
                        ) { if (it == EnterExitState.PreEnter && !reduced) 0f else 1f }
                        GlassIconButton(onClick = onDelete) {
                            DownloadStateIcon(
                                state = DownloadIconState.Done,
                                completionFraction = drawn,
                                contentDescription = stringResource(R.string.delete_download),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    RowDownload.NONE -> GlassIconButton(onClick = onDownload) {
                        DownloadStateIcon(
                            state = DownloadIconState.Idle,
                            contentDescription = stringResource(R.string.download),
                        )
                    }
                }
            }
        },
        leadingContent = { ChapterNumber(number, selected, chapter.isNew && !chapter.read, numberWidth) },
        containerColor = container,
        modifier = modifier
            .then(
                if (interactive) {
                    Modifier
                        .semantics {
                            this.selected = selected
                            onLongClick(label = null) {
                                onLongClick()
                                true
                            }
                        }
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .alpha(if (chapter.read && !selected) 0.55f else 1f),
    )
}

private val DETAILS_SECTION_KEYS = setOf(
    "metadata",
    "tracker-characters",
    "tracker-staff",
    "related",
    "tracker-recommendations",
)

private sealed interface OutgoingTabSnapshot {
    val clipTopPx: Float
    val forward: Boolean
    val startOffsetPx: Float
    val contentTopPx: Float

    data class Details(
        override val clipTopPx: Float,
        override val forward: Boolean,
        override val startOffsetPx: Float,
        override val contentTopPx: Float,
        val visibleKeys: List<String>,
    ) : OutgoingTabSnapshot

    data class Chapters(
        override val clipTopPx: Float,
        override val forward: Boolean,
        override val startOffsetPx: Float,
        override val contentTopPx: Float,
        val showHeader: Boolean,
        val visibleChapters: List<ChapterInfo>,
    ) : OutgoingTabSnapshot
}

private class DragSelectSession(
    val anchorIndex: Int,
    val selectingTarget: Boolean,
    val initialSelection: Set<Long>,
    var lastIndex: Int,
)

/**
 * Long-press any chapter row and drag vertically to select or deselect a contiguous range of chapters,
 * reversing smoothly if the finger moves back and auto-scrolling near the top and bottom edges.
 */
@Composable
private fun Modifier.chapterDragSelect(
    enabled: Boolean,
    listState: LazyListState,
    chapters: List<ChapterInfo>,
    selection: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
    topAutoScrollZonePx: Float,
    bottomAutoScrollZonePx: Float,
    haptic: Haptic,
): Modifier {
    val currentEnabled by rememberUpdatedState(enabled)
    val currentChapters by rememberUpdatedState(chapters)
    val currentSelection by rememberUpdatedState(selection)
    val currentOnSelectionChange by rememberUpdatedState(onSelectionChange)
    val currentTopZone by rememberUpdatedState(topAutoScrollZonePx)
    val currentBottomZone by rememberUpdatedState(bottomAutoScrollZonePx)

    var dragActive by remember(listState) { mutableStateOf(false) }
    var autoScrollPxPerSec by remember(listState) { mutableFloatStateOf(0f) }
    val pointerYRef = remember(listState) { FloatArray(1) { Float.NaN } }
    val sessionRef = remember(listState) { arrayOfNulls<DragSelectSession>(1) }

    fun chapterIndexAtY(y: Float, exactOnly: Boolean): Int? {
        val info = listState.layoutInfo
        val visible = info.visibleItemsInfo
        if (visible.isEmpty()) return null
        val viewportY = y - info.viewportStartOffset
        val exact = visible.firstOrNull { item ->
            item.key is Long && viewportY >= item.offset && viewportY <= item.offset + item.size
        }
        val hitId = (exact?.key as? Long) ?: if (exactOnly) {
            null
        } else {
            val chapterItems = visible.filter { it.key is Long }
            when {
                chapterItems.isEmpty() -> null
                viewportY < chapterItems.first().offset -> chapterItems.first().key as Long
                viewportY > chapterItems.last().offset + chapterItems.last().size -> chapterItems.last().key as Long
                else -> chapterItems.minByOrNull { kotlin.math.abs((it.offset + it.size / 2f) - viewportY) }?.key as? Long
            }
        } ?: return null
        return currentChapters.indexOfFirst { it.id == hitId }.takeIf { it >= 0 }
    }

    fun applyRange(session: DragSelectSession, targetIndex: Int) {
        if (targetIndex == session.lastIndex) return
        val list = currentChapters
        if (list.isEmpty()) return
        session.lastIndex = targetIndex
        val start = minOf(session.anchorIndex, targetIndex).coerceIn(0, list.lastIndex)
        val end = maxOf(session.anchorIndex, targetIndex).coerceIn(0, list.lastIndex)
        val rangeIds = list.subList(start, end + 1).map { it.id }
        val next = if (session.selectingTarget) {
            session.initialSelection + rangeIds
        } else {
            session.initialSelection - rangeIds.toSet()
        }
        currentOnSelectionChange(next)
        haptic.tick()
    }

    LaunchedEffect(dragActive, listState) {
        if (!dragActive) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (dragActive) {
            val now = withFrameNanos { it }
            val dtSec = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = now
            val speed = autoScrollPxPerSec
            if (speed != 0f) {
                val consumed = listState.scrollBy(speed * dtSec)
                if (consumed != 0f) {
                    val session = sessionRef[0]
                    val y = pointerYRef[0]
                    if (session != null && !y.isNaN()) {
                        chapterIndexAtY(y, exactOnly = false)?.let { idx -> applyRange(session, idx) }
                    }
                }
            }
        }
    }

    return pointerInput(listState) {
        val slop = viewConfiguration.touchSlop
        val maxSpeedPx = with(this) { 960.dp.toPx() }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!currentEnabled) return@awaitEachGesture
            val startIdx = chapterIndexAtY(down.position.y, exactOnly = true) ?: return@awaitEachGesture
            val holdTimeout = if (currentSelection.isNotEmpty()) 260L else viewConfiguration.longPressTimeoutMillis
            val cancelled = withTimeoutOrNull(holdTimeout) {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                    if (!ch.pressed) return@withTimeoutOrNull true
                    if ((ch.position - down.position).getDistance() >= slop) return@withTimeoutOrNull true
                }
            }
            if (cancelled != null) return@awaitEachGesture
            val list = currentChapters
            val anchorChapter = list.getOrNull(startIdx) ?: return@awaitEachGesture
            val initial = currentSelection
            val selectingTarget = anchorChapter.id !in initial
            val session = DragSelectSession(
                anchorIndex = startIdx,
                selectingTarget = selectingTarget,
                initialSelection = initial,
                lastIndex = startIdx,
            )
            currentOnSelectionChange(
                if (selectingTarget) initial + anchorChapter.id else initial - anchorChapter.id,
            )
            haptic.perform()
            sessionRef[0] = session
            pointerYRef[0] = down.position.y
            dragActive = true
            try {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    ch.consume()
                    if (!ch.pressed) break
                    val y = ch.position.y
                    pointerYRef[0] = y
                    chapterIndexAtY(y, exactOnly = false)?.let { idx -> applyRange(session, idx) }
                    val h = size.height.toFloat()
                    val topZone = currentTopZone.coerceAtMost(h * 0.30f)
                    val bottomZone = currentBottomZone.coerceAtMost(h * 0.35f)
                    autoScrollPxPerSec = when {
                        y < topZone && topZone > 0f -> -maxSpeedPx * ((topZone - y) / topZone).coerceIn(0f, 1f)
                        y > h - bottomZone && bottomZone > 0f -> maxSpeedPx * ((y - (h - bottomZone)) / bottomZone).coerceIn(0f, 1f)
                        else -> 0f
                    }
                }
            } finally {
                dragActive = false
                autoScrollPxPerSec = 0f
                sessionRef[0] = null
                pointerYRef[0] = Float.NaN
            }
        }
    }
}

/** The chapter's own number as the source reports it; a check mark while the row is selected. */
@Composable
private fun ChapterNumber(number: String?, selected: Boolean, fresh: Boolean, width: Dp) {
    val scheme = MaterialTheme.colorScheme
    val accentBg = yomuAccentContainerColor()
    val accentFg = yomuAccentContentColor()
    val background by animateColorAsState(
        when {
            selected -> accentBg
            fresh -> scheme.primaryContainer
            else -> scheme.surfaceVariant
        },
        motionSpec(tween(200, easing = GlassEase)),
        label = "number-bg",
    )
    val content = when {
        selected -> accentFg
        fresh -> scheme.onPrimaryContainer
        else -> scheme.onSurfaceVariant
    }
    Box(
        Modifier.widthIn(min = width).heightIn(min = 32.dp).clip(MaterialTheme.shapes.small).background(background).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        MotionContent(selected, label = "number") { sel ->
            if (sel) {
                Icon(ActionIcons.Check, null, Modifier.size(18.dp), tint = content)
            } else {
                Text(number ?: "–", style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
            }
        }
    }
}

/** Icon of a publication status. */
private fun statusIcon(status: Int): ImageVector = when (status) {
    Status.COMPLETED -> Icons.Outlined.TaskAlt
    Status.HIATUS -> Icons.Outlined.PauseCircle
    Status.CANCELLED -> Icons.Outlined.Cancel
    else -> Icons.Outlined.Timelapse
}

/** Icon of a content type. */
private fun typeIcon(type: ContentType): ImageVector = when (type) {
    ContentType.MANGA -> ActionIcons.Manga
    ContentType.NOVEL -> ActionIcons.Book
    ContentType.BOOK -> ActionIcons.Book
    ContentType.AUDIO -> Icons.Outlined.Headphones
}
