package app.yomu.feature.library

import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import app.yomu.core.ui.components.ConnectedActionButtons
import app.yomu.core.ui.components.CoverPlaceholderStyle
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.HeartFillAnimatedIcon
import app.yomu.core.ui.components.MetaItem
import app.yomu.core.ui.components.MetaLine
import app.yomu.core.ui.components.YomuBadge
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.pressPulse
import app.yomu.core.ui.components.rememberActionMotion
import app.yomu.core.ui.components.rememberTabSwipeState
import app.yomu.core.ui.components.tabSwipeContainer
import app.yomu.core.ui.components.tabSwipeOffset
import app.yomu.core.ui.components.turnOnChange
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.LocalSettingsStyle
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.core.ui.components.YomuStar
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import app.yomu.core.ui.components.ExpandChevronIcon
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.yomuAnimateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FiberNew
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import app.yomu.core.ui.components.YomuProgressBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.Files
import app.yomu.core.common.ScreenErrors
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.ChapterPickerDialog
import app.yomu.core.ui.components.CoverAspectCache
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.CoverTheme
import app.yomu.core.ui.components.DroppedGlyph
import app.yomu.core.ui.components.ExpressiveMenu
import app.yomu.core.ui.components.ExpressiveMenuItem
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.ReadingGlyph
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.ToolbarPill
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuInputChip
import app.yomu.core.ui.components.YomuRadioButton
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.barBackdrop
import app.yomu.core.ui.components.coverTint
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberCoverColor
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.components.animateMotionFloat
import app.yomu.feature.translator.TitleActions
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.translation.BookTranslator
import app.yomu.domain.model.Book
import app.yomu.domain.model.ReadingStatus
import app.yomu.domain.translation.CommonLanguages
import app.yomu.feature.catalog.TrackingSheet
import app.yomu.feature.translator.CloudTranslationConsentDialog
import coil3.compose.AsyncImage
import coil3.request.allowRgb565
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.io.File
import java.util.Locale
import kotlinx.coroutines.launch

/** The book page, tinted with the cover's colours (the app's scheme without a cover). */
@Composable
fun BookDetailsScreen(
    viewModel: BookDetailsViewModel,
    onBack: () -> Unit,
    onRead: (Book) -> Unit,
    onOpenEditor: (Book) -> Unit,
    onOpenAnnotations: (Book) -> Unit,
    onOpenPageLayout: ((Book) -> Unit)? = null,
    inPane: Boolean = false,
    onOpenTrackerPage: ((app.yomu.domain.tracking.TrackService, Long) -> Unit)? = null,
) {
    val book by viewModel.book.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(book?.format) {
        if (book?.format?.isText == true) {
            kotlinx.coroutines.delay(320)
            app.yomu.core.ui.components.WebViewWarmup.schedule(context)
        }
    }
    val hideCovers = app.yomu.core.ui.components.LocalHideCovers.current
    val coverModel = remember(book?.coverPath, hideCovers) {
        book?.coverPath?.takeIf { !hideCovers }?.let(::File)
    }
    val coverSeed = rememberCoverColor(coverModel)
    CoverTheme(coverSeed) {
        BookDetailsContent(viewModel, onBack, onRead, onOpenEditor, onOpenAnnotations, onOpenPageLayout, inPane, onOpenTrackerPage, coverSeed)
    }
}

@Composable
private fun BookDetailsContent(
    viewModel: BookDetailsViewModel,
    onBack: () -> Unit,
    onRead: (Book) -> Unit,
    onOpenEditor: (Book) -> Unit,
    onOpenAnnotations: (Book) -> Unit,
    onOpenPageLayout: ((Book) -> Unit)?,
    inPane: Boolean,
    onOpenTrackerPage: ((app.yomu.domain.tracking.TrackService, Long) -> Unit)?,
    coverSeed: Color?,
) {
    val book by viewModel.book.collectAsStateWithLifecycle()
    val extras by viewModel.extras.collectAsStateWithLifecycle()
    val savedPosition by viewModel.savedPosition.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val subscription by viewModel.subscription.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg -> snackbar.showSnackbar(msg, withDismissAction = true) }
    }
    var menu by rememberSaveable { mutableStateOf(false) }
    var showCoverViewer by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var tagDialog by rememberSaveable { mutableStateOf(false) }
    var deleteDialog by rememberSaveable { mutableStateOf(false) }
    var translateDialog by rememberSaveable { mutableStateOf(false) }
    var showTracking by rememberSaveable { mutableStateOf(false) }
    var descriptionExpanded by rememberSaveable { mutableStateOf(false) }
    var showRating by rememberSaveable { mutableStateOf(false) }
    var showOrganization by rememberSaveable { mutableStateOf(false) }
    var statusMenu by remember { mutableStateOf(false) }
    val pickCover =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(viewModel::setCover) }

    val current = book
    val pinned by viewModel.pinned.collectAsStateWithLifecycle()
    val incognito = LocalIncognito.current
    val editable = current?.format?.let { it.isText || it.isComic } == true
    val toolbarBackdrop = rememberHazeState()
    val haptic = rememberHaptic()
    val wheel = rememberRadialWheelController()
    val wheelRead = stringResource(R.string.details_read)
    val wheelListen = stringResource(R.string.details_listen)
    val wheelFavorite = stringResource(R.string.details_favorite)
    val wheelFavoriteShort = stringResource(R.string.library_favorite_short)
    val wheelEdit = stringResource(R.string.details_open_editor)
    val wheelEditShort = stringResource(R.string.library_edit_short)
    val wheelUnfavorite = stringResource(R.string.details_unfavorite)
    val wheelUnfavoriteShort = stringResource(R.string.library_unfavorite_short)
    val wheelRate = stringResource(R.string.library_action_rate)
    val wheelCover = stringResource(R.string.details_change_cover)
    val wheelCoverShort = stringResource(R.string.details_cover_short)
    val wheelViewCover = stringResource(app.yomu.core.ui.R.string.image_view_full)
    val wheelShare = stringResource(app.yomu.core.ui.R.string.share)
    val wheelDelete = stringResource(app.yomu.core.ui.R.string.delete)
    val resetCoverDone = stringResource(app.yomu.core.ui.R.string.image_cover_reset_done)
    val resetCoverNone = stringResource(app.yomu.core.ui.R.string.image_cover_reset_none)
    val coverMenuLabel = stringResource(app.yomu.core.ui.R.string.image_cover_menu_label)
    val hideCovers = app.yomu.core.ui.components.LocalHideCovers.current

    if (showCoverViewer && current != null && current.id > 0) {
        val viewerModel = current.coverPath?.takeIf { !hideCovers }?.let { File(it) }
        app.yomu.core.ui.components.FullscreenImageViewer(
            model = viewerModel,
            contentDescription = current.title,
            onDismiss = { showCoverViewer = false },
        )
    }

    fun openCoverWheel(target: Book) {
        haptic.perform()
        wheel.open(
            actions = buildList {
                add(
                    if (target.format.isAudio) {
                        RadialAction(Icons.Default.Headphones, wheelListen, shortLabel = wheelListen) { onRead(target) }
                    } else {
                        RadialAction(ReadingGlyph, wheelRead, shortLabel = wheelRead) { onRead(target) }
                    },
                )
                if (target.format.isText || target.format.isComic) {
                    add(RadialAction(Icons.Default.EditNote, wheelEdit, shortLabel = wheelEditShort) { onOpenEditor(target) })
                }
                if (!target.coverPath.isNullOrBlank() && !hideCovers) {
                    add(
                        RadialAction(Icons.Filled.Fullscreen, wheelViewCover, shortLabel = wheelCoverShort) {
                            showCoverViewer = true
                        },
                    )
                }
                add(
                    RadialAction(
                        if (target.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        if (target.favorite) wheelUnfavorite else wheelFavorite,
                        shortLabel = if (target.favorite) wheelUnfavoriteShort else wheelFavoriteShort,
                    ) { viewModel.setFavorite(!target.favorite) },
                )
                add(RadialAction(YomuStar, wheelRate, shortLabel = wheelRate) { showRating = true })
                add(
                    RadialAction(Icons.Default.Image, wheelCover, shortLabel = wheelCoverShort) {
                        pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                )
                if (!incognito) {
                    add(
                        RadialAction(Icons.Default.Share, wheelShare, shortLabel = wheelShare) {
                            scope.launch(ScreenErrors) {
                                viewModel.shareIntent()?.let {
                                    runCatching { context.startActivity(android.content.Intent.createChooser(it, target.title)) }
                                }
                            }
                        },
                    )
                }
                add(
                    RadialAction(ActionIcons.Delete, wheelDelete, destructive = true, shortLabel = wheelDelete) {
                        haptic.confirm()
                        deleteDialog = true
                    },
                )
            },
            title = target.title,
        )
    }

    val scrollState = rememberScrollState()
    val compactTitle by remember { derivedStateOf { scrollState.value > 260 } }
    var detailsTab by rememberSaveable(current?.id) { mutableStateOf("details") }
    val tabSwipeState = rememberTabSwipeState(
        tabIndex = if (detailsTab == "details") 0 else 1,
        tabCount = 2,
        enabled = true,
        onSelectTab = { detailsTab = if (it == 0) "details" else "notes" },
    )

    LaunchedEffect(current) { if (current === BookDetailsViewModel.MISSING) onBack() }
    Scaffold(
        modifier = Modifier.radialHost(wheel),
        contentWindowInsets = topLevelContentInsets(),
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = toolbarBackdrop) },
        topBar = {
            TopAppBar(
                modifier = Modifier.barBackdrop(toolbarBackdrop),
                title = {
                    if (compactTitle && current != null && current.id > 0) {
                        Text(
                            current.title,
                            modifier = Modifier
                                .glassFinish(GlassFinishRole.Search, CircleShape, GlassBackdrop.AlreadyBlurred)
                                .padding(horizontal = Dimens.m, vertical = Dimens.xs),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    GlassIconButton(onClick = onBack) {
                        if (inPane) Icon(ActionIcons.Close, stringResource(app.yomu.core.ui.R.string.close))
                        else Icon(ActionIcons.Back, stringResource(app.yomu.core.ui.R.string.back))
                    }
                },
                colors = glassTopBarColors(),
                actions = {
                    if (current != null && current.id > 0) {
                        if (compactTitle) {
                            GlassIconButton(onClick = { viewModel.setFavorite(!current.favorite) }) {
                                HeartFillAnimatedIcon(
                                    filled = current.favorite,
                                    contentDescription = stringResource(if (current.favorite) R.string.details_unfavorite else R.string.details_favorite),
                                    tint = if (current.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        GlassIconButton(onClick = { editing = true }) { Icon(ActionIcons.Edit, stringResource(R.string.details_edit_metadata)) }
                        Box {
                            GlassIconButton(onClick = { menu = true }) { MoreActionIcon(expanded = menu, contentDescription = stringResource(app.yomu.core.ui.R.string.more)) }
                            ExpressiveMenu(
                                expanded = menu,
                                onDismissRequest = { menu = false },
                                items = buildList {
                                    add(
                                        ExpressiveMenuItem(
                                            label = stringResource(if (pinned) R.string.lib_unpin else R.string.lib_pin),
                                            icon = Icons.Default.PushPin,
                                        ) {
                                            viewModel.togglePin()
                                        },
                                    )
                                    add(
                                        ExpressiveMenuItem(
                                            label = stringResource(R.string.details_change_cover),
                                            icon = Icons.Default.Image,
                                        ) {
                                            pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                    )
                                    if (!current.coverPath.isNullOrBlank() && !hideCovers) {
                                        add(
                                            ExpressiveMenuItem(
                                                label = wheelViewCover,
                                                icon = Icons.Filled.Fullscreen,
                                            ) {
                                                showCoverViewer = true
                                            },
                                        )
                                    }
                                    if (editable && !current.format.isAudio) {
                                        add(
                                            ExpressiveMenuItem(
                                                label = stringResource(app.yomu.core.ui.R.string.image_reset_cover),
                                                icon = ActionIcons.Refresh,
                                            ) {
                                                viewModel.resetCover { ok ->
                                                    android.widget.Toast.makeText(context, if (ok) resetCoverDone else resetCoverNone, android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                        )
                                    }
                                    if (!incognito) {
                                        add(
                                            ExpressiveMenuItem(
                                                label = stringResource(app.yomu.core.ui.R.string.share),
                                                icon = Icons.Default.Share,
                                            ) {
                                                scope.launch(ScreenErrors) {
                                                    viewModel.shareIntent()?.let {
                                                        runCatching { context.startActivity(android.content.Intent.createChooser(it, current.title)) }
                                                    }
                                                }
                                            },
                                        )
                                    }
                                    if (onOpenPageLayout != null && current.format == app.yomu.domain.model.BookFormat.DOCX) {
                                        add(
                                            ExpressiveMenuItem(
                                                label = stringResource(R.string.details_page_layout),
                                                icon = Icons.Default.Description,
                                            ) { onOpenPageLayout(current) },
                                        )
                                    }
                                    if (editable) {
                                        add(
                                            ExpressiveMenuItem(
                                                label = stringResource(R.string.details_open_editor),
                                                icon = Icons.Default.EditNote,
                                            ) { onOpenEditor(current) },
                                        )
                                    }
                                    if (current.format.isText) {
                                        add(
                                            ExpressiveMenuItem(
                                                label = stringResource(R.string.details_translate_book),
                                                icon = Icons.Default.Translate,
                                            ) { translateDialog = true },
                                        )
                                    }
                                    if (!current.format.isComic) {
                                        add(
                                            ExpressiveMenuItem(
                                                label = stringResource(R.string.details_read_as_manga),
                                                icon = Icons.Default.PhotoLibrary,
                                                selected = current.isManga,
                                            ) { viewModel.setManga(!current.isManga) },
                                        )
                                    }
                                    add(
                                        ExpressiveMenuItem(
                                            label = stringResource(app.yomu.core.ui.R.string.delete),
                                            icon = ActionIcons.Delete,
                                            destructive = true,
                                        ) { deleteDialog = true },
                                    )
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (current == null || current.id <= 0) {
            // Avoid a 1-2 frame skeleton flash while Room emits the cached book row.
            var showSkeleton by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(180)
                showSkeleton = true
            }
            if (showSkeleton) SkeletonList(Modifier.padding(padding)) else Box(Modifier.fillMaxSize())
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().hazeSource(toolbarBackdrop).tabSwipeContainer(tabSwipeState).verticalScroll(scrollState)
                .padding(bottom = navBarBottomPadding(Dimens.xl)),
        ) {
            Box(Modifier.fillMaxWidth()) {
                val hideCoversNow = app.yomu.core.ui.components.LocalHideCovers.current
                val cover = remember(current.coverPath, hideCoversNow) {
                    current.coverPath?.takeIf { !hideCoversNow }?.let(::File)
                }
                val tint = coverSeed ?: app.yomu.core.ui.components.coverPlaceholderColor(current.title)
                if (cover != null) {
                    val ctx = LocalContext.current
                    val backdropModel = remember(ctx, cover) {
                        coil3.request.ImageRequest.Builder(ctx).data(cover).size(160, 240).allowRgb565(true).build()
                    }
                    AsyncImage(
                        model = backdropModel, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize().then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(24.dp) else Modifier.alpha(0.35f)),
                    )
                }
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surface.copy(alpha = 0.3f), MaterialTheme.colorScheme.surface)),
                    ),
                )
                // Over the scrim, or it would wash the colour out.
                Box(Modifier.matchParentSize().coverTint(tint))
                BoxWithConstraints(
                    Modifier.fillMaxWidth().padding(top = padding.calculateTopPadding()).padding(Dimens.l),
                ) {
                    val coverUrl = cover?.absolutePath
                    var measuredRatio by remember(coverUrl) {
                        mutableStateOf(coverUrl?.let { CoverAspectCache.ratioOf(it) })
                    }
                    // Unified with TitleHeader (online manga): centered poster on phones for books, audiobooks, and comics alike.
                    val poster = !inPane && maxWidth < 480.dp
                    val isWide = (measuredRatio ?: 0f) > 1.15f
                    val targetCoverWidth = when {
                        poster && isWide -> (maxWidth * 0.82f).coerceAtMost(296.dp)
                        poster -> (maxWidth * 0.46f).coerceAtMost(176.dp)
                        else -> 112.dp
                    }
                    val reduceMotion = app.yomu.core.ui.components.LocalReduceMotion.current
                    val coverWidth by animateDpAsState(
                        targetValue = targetCoverWidth,
                        animationSpec = if (reduceMotion) snap() else tween(220),
                        label = "book-cover-width",
                    )
                    val heroPlaceholder = when {
                        current.format.isAudio -> CoverPlaceholderStyle.AUDIO
                        current.format.isComic || current.isManga -> CoverPlaceholderStyle.MANGA
                        else -> CoverPlaceholderStyle.BOOK
                    }
                    val coverShape = if (poster) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.medium
                    val showCover: @Composable () -> Unit = {
                        val readActionLabel = stringResource(if (current.format.isAudio) R.string.details_listen else R.string.details_read)
                        Box(
                            Modifier
                                .clip(coverShape)
                                .combinedClickable(
                                    onClick = {
                                        if (cover != null) showCoverViewer = true else onRead(current)
                                    },
                                    onClickLabel = if (cover != null) wheelViewCover else readActionLabel,
                                    onLongClick = { openCoverWheel(current) },
                                    onLongClickLabel = coverMenuLabel,
                                ),
                        ) {
                            CoverImage(
                                cover, current.title,
                                Modifier.width(coverWidth).clearAndSetSemantics {},
                                placeholderStyle = heroPlaceholder,
                                shape = coverShape,
                                adaptiveAspect = cover != null,
                                minAspect = 2f / 3f,
                                maxAspect = 16f / 10f,
                                onAspectMeasured = { measuredRatio = it },
                            )
                        }
                    }
                    if (poster) {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Dimens.m),
                        ) {
                            showCover()
                            BookHeaderText(current, extras, centered = true)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.l), verticalAlignment = Alignment.CenterVertically) {
                            showCover()
                            Box(Modifier.weight(1f)) {
                                BookHeaderText(current, extras, centered = false)
                            }
                        }
                    }
                }
            }
            Column(Modifier.padding(horizontal = Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                // 1:1 with TitlePrimaryAction + ChapterProgress in TitleScreen.
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    val primaryInteraction = remember { MutableInteractionSource() }
                    val forward = rememberActionMotion()
                    val baseAction = stringResource(
                        when {
                            current.format.isAudio -> if (current.progress > 0f) R.string.details_continue_listening else R.string.details_listen
                            current.progress > 0f -> R.string.details_continue
                            else -> R.string.details_read
                        },
                    )
                    val placeText = savedPosition?.let { continuePlace(current, it) }
                    val primaryLabel = if (!placeText.isNullOrBlank() && placeText != current.title) {
                        "$baseAction · $placeText"
                    } else {
                        baseAction
                    }
                    GlassButton(
                        accent = true,
                        onClick = { forward.play(); onRead(current) },
                        interactionSource = primaryInteraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .pressPulse(primaryInteraction, scaleOnPress = true),
                    ) {
                        Icon(
                            if (current.format.isAudio) Icons.Default.Headphones else Icons.Filled.PlayArrow,
                            null,
                            Modifier.graphicsLayer { translationX = 2.dp.toPx() * forward.progress },
                        )
                        Text(
                            primaryLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = Dimens.s),
                        )
                    }
                    val progress = current.progress.coerceIn(0f, 1f)
                    val displayed = animateMotionFloat(progress, "details-progress")
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = Dimens.xs),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        YomuProgressBar(progress = displayed.value, modifier = Modifier.fillMaxWidth())
                        MetaLine(
                            listOfNotNull(
                                placeText?.let { MetaItem(Icons.Filled.PlayArrow, it) },
                                MetaItem(Icons.Outlined.TaskAlt, "${(progress * 100).toInt()}%"),
                                extras.readingMs.takeIf { it > 0 }?.let { MetaItem(Icons.Default.Schedule, formatDuration(it)) },
                            ),
                            maxLines = if (LocalDensity.current.fontScale >= 1.3f) 3 else 1,
                        )
                    }
                }
                // 1:1 with TitleMarkRow in TitleScreen: compact inline rating stars on the left, status picker on the right.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val narrow = maxWidth < 330.dp || LocalDensity.current.fontScale > 1.2f
                    val stars: @Composable () -> Unit = {
                        app.yomu.core.ui.components.AdaptiveWorkRating(
                            workKey = "book:${current.id}",
                            bookId = current.id,
                            catalogItemId = null,
                            title = current.title,
                            fallbackStars5 = current.rating,
                            onFallbackStars5 = viewModel::setRating,
                            compact = true,
                        )
                    }
                    val statusPicker: @Composable () -> Unit = {
                        Box {
                            YomuTextButton(onClick = { statusMenu = true }) {
                                Text(stringResource(current.status.label()))
                                Icon(Icons.Outlined.UnfoldMore, null, Modifier.size(18.dp).turnOnChange(statusMenu, duration = 180))
                            }
                            YomuDropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                                ReadingStatus.entries.forEach { option ->
                                    YomuMenuItem(
                                        text = stringResource(option.label()),
                                        icon = option.statusIcon(),
                                        selected = current.status == option,
                                        onClick = {
                                            viewModel.setStatus(option)
                                            statusMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (narrow) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            stars()
                            statusPicker()
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            stars()
                            statusPicker()
                        }
                    }
                }
                // 1:1 with ConnectedActionButtons in TitleScreen: Heart favorite + Tracking + Annotations + Editor/Share.
                val annotationCount = extras.highlights + extras.notes + extras.bookmarks
                ConnectedActionButtons(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        ToolbarPill(
                            icon = Icons.Filled.FavoriteBorder,
                            leading = {
                                HeartFillAnimatedIcon(
                                    filled = current.favorite,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (current.favorite) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                )
                            },
                            label = stringResource(if (current.favorite) R.string.details_unfavorite else R.string.details_favorite),
                            onClick = { viewModel.setFavorite(!current.favorite) },
                            modifier = Modifier.weight(1f),
                        )
                        Box {
                            GlassIconButton(onClick = { showTracking = true }) {
                                Icon(
                                    Icons.Outlined.TrackChanges,
                                    if (tracks.isEmpty()) stringResource(app.yomu.feature.catalog.R.string.track_button)
                                    else stringResource(app.yomu.feature.catalog.R.string.track_button_n, tracks.size),
                                    tint = if (tracks.isNotEmpty()) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                )
                            }
                            YomuBadge(tracks.size.toString(), visible = tracks.isNotEmpty(), modifier = Modifier.align(Alignment.TopEnd))
                        }
                        Box {
                            GlassIconButton(onClick = { onOpenAnnotations(current) }) {
                                Icon(
                                    Icons.Outlined.Bookmarks,
                                    stringResource(R.string.details_annotations),
                                    tint = if (annotationCount > 0) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                )
                            }
                            YomuBadge(annotationCount.toString(), visible = annotationCount > 0, modifier = Modifier.align(Alignment.TopEnd))
                        }
                        if (editable || !incognito) {
                            GlassIconButton(
                                onClick = {
                                    if (!editable) {
                                        scope.launch(ScreenErrors) {
                                            viewModel.shareIntent()?.let {
                                                runCatching { context.startActivity(android.content.Intent.createChooser(it, current.title)) }
                                            }
                                        }
                                    } else {
                                        onOpenEditor(current)
                                    }
                                },
                            ) {
                                Icon(
                                    if (!editable) Icons.Default.Share else Icons.Default.EditNote,
                                    stringResource(if (!editable) app.yomu.core.ui.R.string.share else R.string.details_open_editor),
                                )
                            }
                        }
                    }
                }
                // 1:1 with TitleTags -> Description -> Segmented Tabs in TitleScreen.
                val assignedCollections = remember(collections, extras.collections) {
                    collections.filter { it.id in extras.collections }
                }
                val labels = remember(assignedCollections, current.tags) {
                    assignedCollections.map { it.name } + current.tags.map { "#$it" }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    assignedCollections.forEach { collection ->
                        YomuFilterChip(
                            selected = true,
                            onClick = { showOrganization = true },
                            leadingIcon = { Icon(Icons.Outlined.Collections, null, Modifier.size(16.dp)) },
                            label = { Text(collection.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                    current.tags.forEach { tag ->
                        YomuAssistChip(
                            onClick = { showOrganization = true },
                            label = { Text("#$tag", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                    YomuAssistChip(
                        onClick = { showOrganization = true },
                        leadingIcon = { Icon(ActionIcons.Add, null, Modifier.size(16.dp)) },
                        label = { Text(stringResource(R.string.library_add_tag)) },
                    )
                }
                // A description that is null, blank or HTML without text is no description: the section stays out
                // instead of showing an empty gap. The text keeps its paragraphs and is never fetched on open.
                val cleanDesc = remember(current.description) { plainDescription(current.description) }
                cleanDesc?.let { d ->
                    var overflows by remember(d) { mutableStateOf(false) }
                    val descBody: @Composable () -> Unit = {
                        Text(
                            d,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (descriptionExpanded) Int.MAX_VALUE else DESCRIPTION_COLLAPSED_LINES,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { overflows = it.hasVisualOverflow || descriptionExpanded },
                        )
                    }
                    // Keep the size animation alive when the selection container enters or leaves.
                    Box(Modifier.yomuAnimateContentSize(YomuMotion.ICON_MORPH_MS)) {
                        if (descriptionExpanded) {
                            androidx.compose.foundation.text.selection.SelectionContainer { descBody() }
                        } else {
                            descBody()
                        }
                    }
                    if (overflows || descriptionExpanded) {
                        YomuTextButton(onClick = { descriptionExpanded = !descriptionExpanded }) {
                            Text(stringResource(if (descriptionExpanded) R.string.details_description_collapse else R.string.details_description_expand))
                            ExpandChevronIcon(expanded = descriptionExpanded, modifier = Modifier.padding(start = Dimens.xxs).size(18.dp))
                        }
                    }
                }
                val onlineInfo by viewModel.onlineInfo.collectAsStateWithLifecycle()
                val onlineInfoLoading by viewModel.onlineInfoLoading.collectAsStateWithLifecycle()
                LaunchedEffect(current.id, incognito) {
                    if (!incognito) {
                        kotlinx.coroutines.delay(260)
                        viewModel.ensureOnlineInfoLoaded(incognito = false)
                    }
                }
                val detailsTabLabel = onlineInfo?.provider ?: stringResource(R.string.library_details)
                YomuSegmentedTabs(
                    tabs = listOf(
                        YomuSegmentedTab("details", detailsTabLabel),
                        YomuSegmentedTab(
                            "notes",
                            stringResource(R.string.details_notes_tab),
                            count = annotationCount.takeIf { it > 0 },
                        ),
                    ),
                    selectedKey = detailsTab,
                    onSelect = { tabSwipeState.switchTo(if (it == "details") 0 else 1) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.xs),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                )
                val tabBodyModifier = Modifier.tabSwipeOffset(tabSwipeState)
                if (detailsTab == "notes") {
                    YomuCard(tabBodyModifier.fillMaxWidth()) {
                        CompositionLocalProvider(LocalSettingsStyle provides true) {
                            PreferenceItem(
                                title = stringResource(R.string.details_annotations),
                                summary = stringResource(R.string.details_annotations_summary, extras.highlights, extras.notes, extras.bookmarks),
                                icon = Icons.Outlined.Bookmarks,
                                onClick = { onOpenAnnotations(current) },
                            )
                        }
                    }
                } else {
                    Column(tabBodyModifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                    // A feed subscription is a property of the book, not a second library: it says where new episodes come
                    // from and offers the two actions that belong to it.
                    subscription?.let { sub ->
                        YomuCard(
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                Text(stringResource(R.string.details_subscription), style = MaterialTheme.typography.titleSmall)
                                Text(
                                    sub.feedUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                    YomuTextButton(onClick = viewModel::refreshSubscription) { Text(stringResource(R.string.details_subscription_check)) }
                                    YomuTextButton(onClick = viewModel::unsubscribe) { Text(stringResource(R.string.details_subscription_stop)) }
                                }
                            }
                        }
                    }
                    if (!incognito) {
                        val info = onlineInfo
                        val reduce = app.yomu.core.ui.components.LocalReduceMotion.current
                        var lastInfo by remember { mutableStateOf(info) }
                        if (info != null) lastInfo = info
                        androidx.compose.animation.AnimatedVisibility(
                            visible = info != null,
                            enter = if (reduce) androidx.compose.animation.EnterTransition.None
                            else androidx.compose.animation.expandVertically(
                                androidx.compose.animation.core.tween(260, easing = app.yomu.core.ui.components.GlassEase),
                            ) + androidx.compose.animation.fadeIn(
                                androidx.compose.animation.core.tween(220, easing = app.yomu.core.ui.components.GlassEase),
                            ),
                            exit = if (reduce) androidx.compose.animation.ExitTransition.None
                            else androidx.compose.animation.shrinkVertically(
                                androidx.compose.animation.core.tween(200, easing = app.yomu.core.ui.components.GlassEase),
                            ) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)),
                        ) {
                            val shown = lastInfo ?: return@AnimatedVisibility
                            YomuCard(shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            stringResource(app.yomu.core.ui.R.string.book_info_card_title, shown.provider),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        shown.rating?.let { r ->
                                            Surface(
                                                shape = androidx.compose.foundation.shape.CircleShape,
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
                                                        append(String.format(Locale.US, "%.1f", r))
                                                        shown.ratingsCount?.takeIf { it > 0 }?.let { c ->
                                                            append(" (")
                                                            append(if (c >= 1000) String.format(Locale.US, "%.1fK", c / 1000f) else c.toString())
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
                                        GlassIconButton(
                                            onClick = { viewModel.lookupOnlineInfo(forceRefresh = true) },
                                            enabled = !onlineInfoLoading,
                                        ) {
                                            Icon(ActionIcons.Refresh, stringResource(app.yomu.core.ui.R.string.book_info_lookup), Modifier.size(18.dp))
                                        }
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (!shown.coverUrl.isNullOrBlank()) {
                                            CoverImage(
                                                model = shown.coverUrl,
                                                title = shown.title,
                                                modifier = Modifier.width(46.dp),
                                            )
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                shown.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (shown.authors.isNotEmpty()) {
                                                Text(
                                                    shown.authors.joinToString(", "),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            shown.series?.takeIf { it.isNotBlank() }?.let { seriesName ->
                                                Text(
                                                    seriesName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            val metaLine = listOfNotNull(
                                                shown.year?.toString(),
                                                shown.pages?.let { stringResource(app.yomu.core.ui.R.string.book_info_pages, it) },
                                                shown.publisher,
                                                shown.language?.uppercase(),
                                            ).joinToString(" · ")
                                            if (metaLine.isNotBlank()) {
                                                Text(
                                                    metaLine,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    shown.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                        Text(
                                            desc.take(320),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (shown.subjects.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                                        ) {
                                            shown.subjects.take(5).forEach { subject ->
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
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        YomuTextButton(onClick = viewModel::applyOnlineInfo) {
                                            Icon(ActionIcons.Check, null, Modifier.size(16.dp).padding(end = 2.dp))
                                            Text(stringResource(app.yomu.core.ui.R.string.book_info_apply))
                                        }
                                        shown.infoUrl?.let { url ->
                                            YomuTextButton(onClick = { app.yomu.core.common.Share.openUrl(context, url) }) {
                                                Text(stringResource(app.yomu.core.ui.R.string.book_info_open))
                                                Icon(
                                                    Icons.AutoMirrored.Outlined.OpenInNew,
                                                    null,
                                                    Modifier.size(15.dp).padding(start = 3.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (info == null && !onlineInfoLoading) {
                            YomuTextButton(
                                onClick = { viewModel.lookupOnlineInfo(forceRefresh = true) },
                            ) {
                                Text(stringResource(app.yomu.core.ui.R.string.book_info_lookup))
                            }
                        }
                    }
                    BookFileInfoCard(current)
                    }
                }
            }
        }
    }

    wheel.state?.let { w ->
        RadialMenu(state = w, dragSelect = wheel.dragSelect, onDismiss = wheel::dismiss)
    }

    if (showRating && current != null) {
        app.yomu.core.ui.components.RatingDialog(
            title = current.title,
            current = current.rating,
            onRate = viewModel::setRating,
            onDismiss = { showRating = false },
            workKey = "book:${current.id}",
            bookId = current.id,
        )
    }
    if (showOrganization && current != null) {
        YomuSheet(onDismiss = { showOrganization = false }) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.details_organize),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                GlassIconButton(onClick = { showOrganization = false }) {
                    Icon(ActionIcons.Close, stringResource(CoreR.string.close))
                }
            }
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(horizontal = Dimens.l, vertical = Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                YomuCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                        ) {
                            Box(
                                Modifier.size(36.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.Bookmarks, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                            }
                            Text(stringResource(R.string.library_tags), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                            current.tags.forEach { tag ->
                                GlassPill(onClick = { viewModel.setTags(current.tags - tag) }) {
                                    Row(
                                        Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                    ) {
                                        Text("#$tag", style = MaterialTheme.typography.labelLarge)
                                        Icon(ActionIcons.Close, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            GlassPill(
                                onClick = { tagDialog = true },
                                selected = true,
                                contentColor = MaterialTheme.colorScheme.primary,
                            ) {
                                Row(
                                    Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                ) {
                                    Icon(ActionIcons.Add, null, Modifier.size(16.dp))
                                    Text(stringResource(R.string.library_add_tag), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                if (collections.isNotEmpty()) {
                    YomuCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                            ) {
                                Box(
                                    Modifier.size(36.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Outlined.Collections, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
                                }
                                Text(stringResource(R.string.details_collections), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                collections.forEach { collection ->
                                    val member = collection.id in extras.collections
                                    GlassPill(
                                        selected = member,
                                        onClick = { viewModel.toggleCollection(collection.id, member) },
                                        contentColor = if (member) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                        ) {
                                            if (member) {
                                                Icon(ActionIcons.Check, null, Modifier.size(16.dp))
                                            }
                                            Text(collection.name, style = MaterialTheme.typography.labelLarge)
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
    if (showTracking) TrackingSheet(viewModel, onDismiss = { showTracking = false }, onOpenTrackerPage = onOpenTrackerPage)
    if (editing && current != null) {
        MetadataDialog(current, onDismiss = { editing = false }, onSave = { viewModel.save(it); editing = false })
    }
    if (tagDialog && current != null) {
        TextInputDialog(title = stringResource(R.string.library_add_tag), label = stringResource(R.string.library_tag), onConfirm = { viewModel.setTags((current.tags + it.split(',').map(String::trim)).filter(String::isNotBlank).distinct()) }, onDismiss = { tagDialog = false })
    }
    if (deleteDialog && current != null) {
        var withFiles by remember { mutableStateOf(false) }
        YomuDialog(
            onDismissRequest = { deleteDialog = false },
            title = { Text(stringResource(R.string.details_delete_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(stringResource(R.string.details_delete_text))
                    if (current.isLinked) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                            modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.touch).clickable(role = Role.Button) { withFiles = !withFiles },
                        ) {
                            YomuCheckbox(checked = withFiles, onCheckedChange = { withFiles = it })
                            Text(stringResource(R.string.library_delete_files))
                        }
                    }
                }
            },
            confirmButton = {
                GlassButton(destructive = true, onClick = { viewModel.delete(withFiles); deleteDialog = false }) {
                    Text(stringResource(app.yomu.core.ui.R.string.delete))
                }
            },
            dismissButton = { YomuSecondaryButton(onClick = { deleteDialog = false }) { Text(stringResource(app.yomu.core.ui.R.string.cancel)) } },
        )
    }
    if (translateDialog) {
        TranslateBookDialog(viewModel, onDismiss = { translateDialog = false })
    }
    val pendingConsent by viewModel.pendingConsent.collectAsStateWithLifecycle()
    pendingConsent?.let { request ->
        CloudTranslationConsentDialog(
            request = request,
            onApprove = { viewModel.approveConsent(request, it) },
            onDismiss = viewModel::dismissConsent,
        )
    }
}

@Composable
private fun BookFileInfoCard(book: Book) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val dateFormat = remember { android.text.format.DateFormat.getMediumDateFormat(context) }
    val fileName = remember(book.uri) {
        val parsed = android.net.Uri.parse(book.uri)
        parsed.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: book.uri
    }
    YomuCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Text(
                stringResource(CoreR.string.file_info_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            FileInfoRow(
                label = stringResource(CoreR.string.file_info_name),
                value = fileName,
                onClick = {
                    haptic.perform()
                    app.yomu.core.ui.components.copyText(context, fileName, fileName)
                },
            )
            if (book.fileSize > 0) {
                FileInfoRow(
                    label = stringResource(CoreR.string.file_info_size),
                    value = "${Files.humanSize(book.fileSize)} · ${book.format.name}",
                )
            }
            if (book.addedAt > 0) {
                FileInfoRow(
                    label = stringResource(CoreR.string.file_info_added),
                    value = dateFormat.format(java.util.Date(book.addedAt)),
                )
            }
            book.lastReadAt?.takeIf { it > 0 }?.let { last ->
                FileInfoRow(
                    label = stringResource(CoreR.string.file_info_last_read),
                    value = dateFormat.format(java.util.Date(last)),
                )
            }
            FileInfoRow(
                label = stringResource(CoreR.string.file_info_source),
                value = book.uri,
                onClick = {
                    haptic.perform()
                    app.yomu.core.ui.components.copyText(context, book.uri, book.uri)
                },
            )
        }
    }
}

@Composable
private fun FileInfoRow(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(120.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BookHeaderText(book: Book, extras: BookExtras, centered: Boolean) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val copyLabel = stringResource(CoreR.string.copy)
    val formatIcon = when {
        book.format.isAudio -> Icons.Default.Headphones
        book.format.isComic || book.isManga -> ActionIcons.Manga
        else -> ActionIcons.Book
    }
    val formatSummary = buildList {
        add(book.format.name)
        if (book.format.isAudio) {
            if (extras.audioDurationMs > 0) add(formatDuration(extras.audioDurationMs))
            extras.audioTracks.takeIf { it > 1 }?.let { add(pluralStringResource(R.plurals.details_tracks, it, it)) }
        } else {
            Files.humanSize(book.fileSize).takeIf { book.fileSize > 0 }?.let(::add)
        }
        book.language?.uppercase()?.let(::add)
    }.joinToString(" · ")

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TitleActions(book.title) { actions ->
            Text(
                book.title,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = actions,
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s, if (centered) Alignment.CenterHorizontally else Alignment.Start),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            if (book.authors.isNotEmpty()) {
                Row(
                    Modifier.combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptic.perform()
                            app.yomu.core.ui.components.copyText(context, book.authorsText, book.authorsText)
                        },
                        onLongClickLabel = copyLabel,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MetaLine(listOf(MetaItem(Icons.Outlined.Person, book.authorsText)), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                }
            }
            MetaLine(
                listOfNotNull(
                    MetaItem(book.status.statusIcon(), stringResource(book.status.label())),
                    MetaItem(formatIcon, formatSummary),
                    extras.readingMs.takeIf { it > 0 }?.let {
                        MetaItem(Icons.Default.Schedule, formatDuration(it))
                    },
                ),
                maxLines = 1,
            )
        }
        book.series?.let { series ->
            val index = book.seriesIndex?.toString()?.removeSuffix(".0")
            val seriesText = if (index == null) series else "$series #$index"
            Text(
                seriesText,
                textAlign = if (centered) TextAlign.Center else TextAlign.Start,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.combinedClickable(
                    onClick = {},
                    onLongClick = {
                        haptic.perform()
                        app.yomu.core.ui.components.copyText(context, series, series)
                    },
                    onLongClickLabel = copyLabel,
                ),
            )
        }
    }
}

@Composable
private fun TranslateBookDialog(viewModel: BookDetailsViewModel, onDismiss: () -> Unit) {
    var target by remember { mutableStateOf("") }
    var bilingual by remember { mutableStateOf(true) }
    var chapters by remember { mutableStateOf<List<BookTranslator.Chapter>?>(null) }

    /** null = the whole book. */
    var chosen by remember { mutableStateOf<Set<Int>?>(null) }
    var picking by remember { mutableStateOf(false) }
    var engineId by remember { mutableStateOf<String?>(null) }
    var langMenu by remember { mutableStateOf(false) }
    var estimateChars by remember { mutableStateOf<Long?>(null) }
    val engines = remember { viewModel.translationEngines() }
    LaunchedEffect(Unit) {
        target = viewModel.defaultTarget()
        chapters = viewModel.translationChapters()
    }
    LaunchedEffect(chosen) {
        estimateChars = viewModel.translationEstimate(chosen).characters.takeIf { it > 0 }
    }
    if (picking) {
        ChapterPickerDialog(
            title = stringResource(R.string.details_translate_pick),
            chapters = chapters.orEmpty().map { it.index to it.title },
            selected = chosen.orEmpty(),
            onConfirm = { chosen = it },
            onDismiss = { picking = false },
        )
        return
    }
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.details_translate_book)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(stringResource(R.string.details_translate_hint), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.details_translate_target), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Box {
                    app.yomu.core.ui.components.YomuAssistChip(
                        onClick = { langMenu = true },
                        label = {
                            val display = Locale.forLanguageTag(target).getDisplayLanguage(Locale.getDefault())
                                .replaceFirstChar { it.titlecase(Locale.getDefault()) }.ifBlank { target }
                            Text(display)
                        },
                    )
                    app.yomu.core.ui.components.YomuDropdownMenu(
                        expanded = langMenu,
                        onDismissRequest = { langMenu = false },
                        modifier = Modifier.heightIn(max = 320.dp),
                    ) {
                        CommonLanguages.forEach { l ->
                            val display = Locale.forLanguageTag(l).getDisplayLanguage(Locale.getDefault())
                                .replaceFirstChar { it.titlecase(Locale.getDefault()) }.ifBlank { l }
                            app.yomu.core.ui.components.YomuMenuItem(
                                text = display,
                                selected = target == l,
                                onClick = { target = l; langMenu = false },
                            )
                        }
                    }
                }
                Text(stringResource(R.string.details_translate_engine), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    YomuFilterChip(
                        selected = engineId == null,
                        onClick = { engineId = null },
                        label = { Text(stringResource(R.string.details_translate_engine_auto)) },
                    )
                    engines.forEach { (id, name) ->
                        YomuFilterChip(selected = engineId == id, onClick = { engineId = id }, label = { Text(name) })
                    }
                }
                val retainHonorifics by viewModel.retainHonorifics.collectAsStateWithLifecycle()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    Text(stringResource(R.string.details_bilingual), modifier = Modifier.weight(1f))
                    YomuSwitch(checked = bilingual, onCheckedChange = { bilingual = it })
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Dimens.touch),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    Text(stringResource(R.string.details_retain_honorifics), modifier = Modifier.weight(1f))
                    YomuSwitch(checked = retainHonorifics, onCheckedChange = viewModel::setRetainHonorifics)
                }
                val list = chapters
                if (list != null && list.size > 1) {
                    Text(stringResource(R.string.details_translate_what), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Dimens.touch).selectable(selected = chosen == null, role = Role.RadioButton) { chosen = null },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YomuRadioButton(selected = chosen == null, onClick = null)
                        Text(pluralStringResource(R.plurals.details_translate_all, list.size, list.size), Modifier.padding(start = Dimens.s))
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Dimens.touch).selectable(selected = chosen != null, role = Role.RadioButton) { picking = true },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YomuRadioButton(selected = chosen != null, onClick = null)
                        Column(Modifier.padding(start = Dimens.s)) {
                            Text(stringResource(R.string.details_translate_some))
                            chosen?.let { set ->
                                Text(
                                    pluralStringResource(R.plurals.details_translate_chosen, set.size, set.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                estimateChars?.let { chars ->
                    Text(
                        stringResource(R.string.details_translate_estimate, chars),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            GlassButton(
                accent = true,
                enabled = target.isNotBlank() && chosen?.isEmpty() != true,
                onClick = { viewModel.translateBook(target, bilingual, chosen, engineId); onDismiss() },
            ) {
                Text(stringResource(R.string.details_start))
            }
        },
        dismissButton = { YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(app.yomu.core.ui.R.string.cancel)) } },
    )
}

@Composable
private fun MetadataDialog(book: Book, onDismiss: () -> Unit, onSave: (Book) -> Unit) {
    var title by rememberSaveable { mutableStateOf(book.title) }
    var authors by rememberSaveable { mutableStateOf(book.authors.joinToString(", ")) }
    var series by rememberSaveable { mutableStateOf(book.series.orEmpty()) }
    var index by rememberSaveable { mutableStateOf(book.seriesIndex?.toString()?.removeSuffix(".0").orEmpty()) }
    var language by rememberSaveable { mutableStateOf(book.language.orEmpty()) }
    var publisher by rememberSaveable { mutableStateOf(book.publisher.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(book.description.orEmpty()) }
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.details_edit_metadata)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                GlassTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.meta_title)) },
                    onClear = { title = "" },
                    keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                GlassTextField(
                    value = authors,
                    onValueChange = { authors = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.meta_authors)) },
                    onClear = { authors = "" },
                    keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    GlassTextField(
                        value = series,
                        onValueChange = { series = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.meta_series)) },
                        onClear = { series = "" },
                        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                        modifier = Modifier.weight(2.2f),
                    )
                    GlassTextField(
                        value = index,
                        onValueChange = { index = it },
                        singleLine = true,
                        label = { Text("#") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Next,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    GlassTextField(
                        value = language,
                        onValueChange = { language = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.meta_language)) },
                        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                        modifier = Modifier.weight(1f),
                    )
                    GlassTextField(
                        value = publisher,
                        onValueChange = { publisher = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.meta_publisher)) },
                        onClear = { publisher = "" },
                        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                        modifier = Modifier.weight(2.2f),
                    )
                }
                GlassTextField(
                    value = description,
                    onValueChange = { description = it },
                    singleLine = false,
                    label = { Text(stringResource(R.string.meta_description)) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            GlassButton(modifier = Modifier.fillMaxWidth(), accent = true, enabled = title.isNotBlank(), onClick = {
                onSave(
                    book.copy(
                        title = title.trim(),
                        authors = authors.split(',', ';', '&').map { it.trim() }.filter { it.isNotEmpty() },
                        series = series.trim().ifBlank { null },
                        seriesIndex = index.replace(',', '.').toFloatOrNull(),
                        language = language.trim().lowercase().ifBlank { null },
                        publisher = publisher.trim().ifBlank { null },
                        description = description.trim().ifBlank { null },
                    ),
                )
            }) { Text(stringResource(app.yomu.core.ui.R.string.save)) }
        },
        dismissButton = {
            GlassButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(app.yomu.core.ui.R.string.cancel)) }
        },
        equalActions = true,
    )
}

internal fun ReadingStatus.statusIcon() = when (this) {
    ReadingStatus.NEW -> Icons.Filled.FiberNew
    ReadingStatus.READING -> ReadingGlyph
    ReadingStatus.FINISHED -> Icons.Filled.CheckCircle
    ReadingStatus.ON_HOLD -> Icons.Filled.PauseCircle
    ReadingStatus.DROPPED -> DroppedGlyph
    ReadingStatus.PLAN_TO_READ -> Icons.Filled.Schedule
}

internal fun ReadingStatus.label(): Int = when (this) {
    ReadingStatus.NEW -> R.string.status_new
    ReadingStatus.READING -> R.string.status_reading
    ReadingStatus.FINISHED -> R.string.status_finished
    ReadingStatus.ON_HOLD -> R.string.status_on_hold
    ReadingStatus.DROPPED -> R.string.status_dropped
    ReadingStatus.PLAN_TO_READ -> R.string.status_planned
}

@Composable
internal fun formatDuration(ms: Long): String {
    val minutes = (ms / 60_000).toInt()
    return if (minutes >= 60) stringResource(R.string.duration_hm, minutes / 60, minutes % 60) else stringResource(R.string.duration_m, minutes)
}

/** Lines of a description shown before it is expanded. */
internal const val DESCRIPTION_COLLAPSED_LINES = 5

/**
 * The readable text of a book description, or null when there is nothing to show.
 *
 * Sources send plain text or HTML. HTML is converted with its block elements kept as line breaks, so paragraphs
 * survive; markup that contains no text at all (`<p></p>`, `&nbsp;`) counts as no description, which keeps an empty
 * section off the details screen.
 */
internal fun plainDescription(raw: String?): String? {
    val source = raw?.trim().orEmpty()
    if (source.isEmpty()) return null
    val text = if (source.contains('<') || source.contains("&")) {
        // The platform parser turns blocks into line breaks. A platform that cannot parse markup returns null,
        // and raw markup must not be shown as text: the tags and entities are stripped in that case.
        runCatching { android.text.Html.fromHtml(source, android.text.Html.FROM_HTML_MODE_COMPACT)?.toString() }.getOrNull()
            ?: stripMarkup(source)
    } else {
        source
    }
    return normalizeDescription(text)
}

/** Removes tags and the common entities without a parser; block ends become line breaks so paragraphs survive. */
internal fun stripMarkup(source: String): String =
    source.replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</(p|div|h[1-6]|li|tr|blockquote)\\s*>"), "\n\n")
        .replace(Regex("<[^>]{1,500}>"), "")
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&amp;", "&")

/**
 * Collapses runs of spaces and blank lines while keeping the paragraph breaks. Pure text, so it is testable without
 * the platform and is the single rule applied to every description that reaches the screen.
 */
internal fun normalizeDescription(text: String): String? =
    text.replace(Regex("[ \\t\\u00A0]+"), " ")
        .split('\n')
        .joinToString("\n") { it.trim() }
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
        .takeIf { it.isNotEmpty() }
