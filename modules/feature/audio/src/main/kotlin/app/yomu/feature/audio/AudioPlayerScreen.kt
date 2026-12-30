package app.yomu.feature.audio

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.CountedIcon
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.TextureView
import android.view.Window
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Videocam
import app.yomu.core.ui.components.AnimatedCheckIcon
import app.yomu.core.ui.components.AnimatedCountLabel
import app.yomu.core.ui.components.AudioWaveIcon
import app.yomu.core.ui.components.BookmarkAnimatedIcon
import app.yomu.core.ui.components.DeleteLidIcon
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.MotionContent
import app.yomu.core.ui.components.PlayPauseMorphIcon
import app.yomu.core.ui.components.RefreshSpinIcon
import app.yomu.core.ui.components.SpeedometerAnimatedIcon
import app.yomu.core.ui.components.TocSpreadIcon
import app.yomu.core.ui.components.UndoRedoArrowIcon
import app.yomu.core.ui.components.actionChevronPress
import app.yomu.core.ui.components.actionIconPress
import app.yomu.core.ui.components.pressPulse
import app.yomu.core.ui.components.rememberActionMotion
import app.yomu.core.ui.components.selectionLift
import app.yomu.core.ui.components.yomuAnimateContentSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.YomuProgressBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import app.yomu.core.ui.components.barBackdrop
import app.yomu.core.ui.components.navEdgeBackdrop
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.yomu.core.ui.components.GlassDialogWindow
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.yomu.core.common.Files
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.CoverTheme
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.topBarCorner
import app.yomu.core.ui.components.topBarRow
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.LocalCoverAccentEnabled
import app.yomu.core.ui.components.LocalGlassPillInteraction
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.LocalSettingsStyle
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetEmptyState
import app.yomu.core.ui.components.SheetListCard
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetSectionHeader
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.coverPlaceholderColor
import app.yomu.core.ui.components.glassBarControl
import app.yomu.core.ui.components.glassIndication
import app.yomu.core.ui.components.glassAccentContentColor
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassPress
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberCoverAmbientColors
import app.yomu.core.ui.components.rememberCoverColor
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.isDarkScheme
import app.yomu.data.audio.AudioDownloadProgress
import app.yomu.data.audio.AudioDownloadState
import app.yomu.data.audio.AudioOfflineEstimate
import app.yomu.data.audio.AudioTrackState
import app.yomu.data.audio.YouTubeAuth
import app.yomu.domain.audio.AudioOffline
import app.yomu.domain.audio.AudioOfflinePlan
import app.yomu.domain.model.AudioNavEntry
import app.yomu.domain.model.AudioOrigin
import app.yomu.domain.model.AudioPositions
import coil3.compose.AsyncImage
import java.io.File
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage

private val SPEEDS = listOf(0.75f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)
private const val SPEED_STEP = 0.05f
private val SLEEP_MINUTES = listOf(5, 10, 15, 30, 45, 60, 90)
private const val SLEEP_EXTRA_MIN = 5
private const val MAX_SLEEP_MIN = 24 * 60
private const val VIDEO_CONTROLS_TIMEOUT_MS = 3_000L
private const val VIDEO_DOUBLE_TAP_SEEK_MS = 10_000L
private const val VIDEO_SEEK_FEEDBACK_MS = 700L
private const val VIDEO_MODE_KEY = "video"
private const val AUDIO_MODE_KEY = "audio"
private val DEFAULT_VIDEO_HEIGHTS = listOf(1080, 720, 480, 360)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
    viewModel: AudioPlayerViewModel,
    onBack: () -> Unit,
    onYouTubeSignIn: (() -> Unit)? = null,
    onOpenLinked: (Long) -> Unit = {},
) {
    val book by viewModel.book.collectAsStateWithLifecycle()
    val player by viewModel.player.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val chapterLengths by viewModel.chapterLengths.collectAsStateWithLifecycle()
    val settings by viewModel.audioSettings.collectAsStateWithLifecycle()
    val origin by viewModel.origin.collectAsStateWithLifecycle()
    val loadError by viewModel.loadError.collectAsStateWithLifecycle()
    val offline by viewModel.offline.collectAsStateWithLifecycle()
    val offlineTracks by viewModel.offlineTracks.collectAsStateWithLifecycle()
    val offlineFree by viewModel.offlineFree.collectAsStateWithLifecycle()
    val offlineEstimate by viewModel.offlineEstimate.collectAsStateWithLifecycle()
    val offlinePlan by viewModel.offlinePlan.collectAsStateWithLifecycle()
    val linkedEdition by viewModel.linkedEditionId.collectAsStateWithLifecycle()
    val linkCandidates by viewModel.linkCandidates.collectAsStateWithLifecycle()
    val download by viewModel.download.collectAsStateWithLifecycle()
    val isYouTube by viewModel.isYouTube.collectAsStateWithLifecycle()
    val currentTrackIsYouTube by viewModel.currentTrackIsYouTube.collectAsStateWithLifecycle()
    val videoMode by viewModel.videoMode.collectAsStateWithLifecycle()
    val videoSize by viewModel.videoSize.collectAsStateWithLifecycle()
    val firstFrameRendered by viewModel.firstFrameRendered.collectAsStateWithLifecycle()
    val videoMaxHeight by viewModel.videoMaxHeight.collectAsStateWithLifecycle()
    val availableVideoHeights by viewModel.availableVideoHeights.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    // Captured when the bookmark button is pressed: typing a note never moves the saved spot. Saved as primitives so a
    // rotation or a killed process keeps the anchor and the bookmark being edited.
    var bookmarkTrack by rememberSaveable { mutableIntStateOf(-1) }
    var bookmarkPos by rememberSaveable { mutableLongStateOf(-1L) }
    var editingAt by rememberSaveable { mutableStateOf<Long?>(null) }
    val bookmarkAt = if (bookmarkTrack >= 0 && bookmarkPos >= 0) bookmarkTrack to bookmarkPos else null
    val editingBookmark = editingAt?.let { at -> settings.bookmarks.firstOrNull { it.createdAt == at } }
    val playing = player?.isPlaying == true
    var more by remember { mutableStateOf(false) }
    val wheel = rememberRadialWheelController()
    val output = rememberAudioOutputState()
    var coverViewer by rememberSaveable { mutableStateOf(false) }
    var fullscreenVideo by rememberSaveable { mutableStateOf(false) }
    val canStreamVideo = isYouTube && currentTrackIsYouTube
    val showVideoViewport = canStreamVideo && videoMode
    LaunchedEffect(canStreamVideo) {
        if (!canStreamVideo) fullscreenVideo = false
    }
    // The bookmark anchor is taken when the action is pressed, so typing a note never moves the saved spot.
    val addBookmark: () -> Unit = {
        val point = viewModel.bookmarkPoint()
        editingAt = null
        if (point != null) {
            bookmarkTrack = point.first
            bookmarkPos = point.second
            dialog = "bookmark"
        }
    }
    // The same wheel as the library: full cover, offline download, bookmark, chapters, sleep timer, speed, sound.
    val fullCoverLabel = stringResource(R.string.audio_full_cover)
    val fullCoverShort = stringResource(R.string.audio_cover_short)
    val offlineLabel = stringResource(R.string.audio_offline)
    val bookmarkLabel = stringResource(R.string.audio_bookmark_add)
    val bookmarkShort = stringResource(R.string.audio_bookmarks_short)
    val chaptersLabel = stringResource(R.string.audio_chapters)
    val chaptersShort = stringResource(R.string.audio_chapters_short)
    val sleepLabelText = stringResource(R.string.audio_sleep)
    val sleepShort = stringResource(R.string.audio_timer_short)
    val speedLabelText = stringResource(R.string.audio_speed)
    val speedShort = stringResource(R.string.audio_speed_short)
    val soundLabelText = stringResource(R.string.audio_output)
    val soundShort = stringResource(R.string.audio_sound_short)
    val hasChapterNavigation = chapters.size > 1 || (player?.trackCount ?: 0) > 1
    val coverActions = listOfNotNull(
        RadialAction(Icons.Default.Fullscreen, fullCoverLabel, shortLabel = fullCoverShort) { coverViewer = true },
        offline?.let { RadialAction(ActionIcons.Download, offlineLabel, shortLabel = offlineLabel) { sheet = "offline" } },
        RadialAction(Icons.Default.BookmarkAdd, bookmarkLabel, shortLabel = bookmarkShort) { addBookmark() },
        if (hasChapterNavigation) {
            RadialAction(Icons.AutoMirrored.Filled.FormatListBulleted, chaptersLabel, shortLabel = chaptersShort) { sheet = "chapters" }
        } else {
            null
        },
        RadialAction(Icons.Default.Bedtime, sleepLabelText, shortLabel = sleepShort) { sheet = "sleep" },
        RadialAction(Icons.Default.Speed, speedLabelText, shortLabel = speedShort) { sheet = "speed" },
        RadialAction(Icons.Default.GraphicEq, soundLabelText, shortLabel = soundShort) { sheet = "output" },
    )
    // Paused, the position only moves on seeks, which are player events: no need to poll.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(playing, lifecycle) { if (playing) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.tickWhilePlaying() } }
    // Back from the YouTube sign-in page: a video that only needed an account starts again on its own.
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val error = viewModel.player.value?.error
                if (error != null && needsSignIn(error) && YouTubeAuth.isSignedIn()) viewModel.retryPlayback()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    val cover = book?.coverPath?.let(::File)
    val coverFallback = book?.title?.let(::coverPlaceholderColor)
    val (ambientPrimaryRaw, ambientSecondaryRaw) = rememberCoverAmbientColors(cover, fallback = coverFallback)
    val tint = ambientPrimaryRaw ?: coverFallback
    CoverTheme(tint) {
        val dismissOffset = remember { Animatable(0f) }
        val dismissScope = rememberCoroutineScope()
        val haptic = rememberHaptic()
        val reduce = LocalReduceMotion.current
        val dismissThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
        val latestOnBack by rememberUpdatedState(onBack)

        val useCoverAccent = LocalCoverAccentEnabled.current
        val hideCovers = LocalHideCovers.current
        val dark = isDarkScheme()
        val bgColor = MaterialTheme.colorScheme.background
        val amoled = dark && bgColor == Color.Black
        val targetAmbientPrimary = if (hideCovers) {
            MaterialTheme.colorScheme.primary
        } else {
            ambientPrimaryRaw ?: MaterialTheme.colorScheme.primary
        }
        val targetAmbientSecondary = if (hideCovers) {
            MaterialTheme.colorScheme.tertiary
        } else {
            ambientSecondaryRaw ?: targetAmbientPrimary
        }
        val ambientPrimary by animateColorAsState(
            targetValue = targetAmbientPrimary,
            animationSpec = motionSpec(tween(520, easing = GlassEase)),
            label = "player-ambient-primary",
        )
        val ambientSecondary by animateColorAsState(
            targetValue = targetAmbientSecondary,
            animationSpec = motionSpec(tween(640, easing = GlassEase)),
            label = "player-ambient-secondary",
        )
        val playbackGlow by animateFloatAsState(
            targetValue = if (playing) 1f else 0.72f,
            animationSpec = motionSpec(tween(420, easing = GlassEase)),
            label = "player-ambient-playback",
        )
        val ambientPhase = if (!reduce && playing) {
            val infinite = rememberInfiniteTransition(label = "player-ambient-breathe")
            infinite.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(7600, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "player-ambient-phase",
            )
        } else {
            remember { mutableStateOf(0.5f) }
        }
        val backdropAccent = if (useCoverAccent) ambientPrimary else MaterialTheme.colorScheme.primary
        val backdropWeight = when {
            amoled -> if (useCoverAccent) 0.22f else 0.14f
            useCoverAccent -> 0.34f
            else -> 0.18f
        }

        // Keep the three shaders across playback ticks. Only a resize or palette change rebuilds them.
        val ambientBackground = remember(
            bgColor, backdropAccent, backdropWeight, ambientPrimary, ambientSecondary, dark, amoled, ambientPhase,
        ) {
            Modifier.drawWithCache {
                val wash = Brush.verticalGradient(
                    0f to lerp(bgColor, backdropAccent, backdropWeight),
                    0.55f to bgColor.copy(alpha = 0f),
                    1f to bgColor.copy(alpha = 0f),
                )
                // Store peak opacity in the stops so drawRect's alpha always stays within 0..1.
                val primaryAlpha = when {
                    !dark -> 0.20f
                    amoled -> 0.24f
                    else -> 0.30f
                } * 1.06f
                val primary = Brush.radialGradient(
                    0f to ambientPrimary.copy(alpha = primaryAlpha),
                    0.48f to ambientPrimary.copy(alpha = primaryAlpha * 0.42f),
                    1f to Color.Transparent,
                    center = Offset(size.width * 0.46f, size.height * 0.31f),
                    radius = (size.minDimension * 0.88f).coerceAtLeast(1f),
                )
                val secondaryAlpha = when {
                    !dark -> 0.13f
                    amoled -> 0.16f
                    else -> 0.20f
                } * 1.06f
                val secondary = Brush.radialGradient(
                    0f to ambientSecondary.copy(alpha = secondaryAlpha),
                    0.55f to ambientSecondary.copy(alpha = secondaryAlpha * 0.32f),
                    1f to Color.Transparent,
                    center = Offset(size.width * 0.68f, size.height * 0.42f),
                    radius = (size.minDimension * 0.72f).coerceAtLeast(1f),
                )
                onDrawBehind {
                    val phase = ambientPhase.value
                    val intensity = playbackGlow * (0.92f + 0.14f * phase) / 1.06f
                    drawRect(wash)
                    // Translate the shader and compensate the bounds, keeping every edge covered.
                    val first = Offset(size.width * 0.08f, -size.height * 0.025f) * phase
                    translate(first.x, first.y) {
                        drawRect(primary, topLeft = -first, size = size, alpha = intensity)
                    }
                    val second = Offset(-size.width * 0.10f, size.height * 0.03f) * phase
                    translate(second.x, second.y) {
                        drawRect(secondary, topLeft = -second, size = size, alpha = intensity)
                    }
                }
            }
        }

        val portraitScrollState = rememberScrollState()
        val wideScrollState = rememberScrollState()
        val backdrop = rememberHazeState()
        val showTopTitle by remember {
            androidx.compose.runtime.derivedStateOf { portraitScrollState.value > 220 || wideScrollState.value > 120 }
        }
        val currentChapterIndex = player?.let { AudioPositions.current(chapters, it.track, it.positionMs) } ?: -1
        val currentChapterTitle = chapters.getOrNull(currentChapterIndex)?.title ?: player?.trackTitle.orEmpty()
        val hasNearbyBookmark = remember(player?.track, player?.positionMs, settings.bookmarks) {
            val sNow = player ?: return@remember false
            settings.bookmarks.any { it.track == sNow.track && kotlin.math.abs(it.positionMs - sNow.positionMs) <= 15_000L }
        }
        val dismissMotion = rememberActionMotion()

        Scaffold(
            modifier = Modifier
                .radialHost(wheel)
                .graphicsLayer { translationY = dismissOffset.value }
                .background(bgColor),
            containerColor = Color.Transparent,
            topBar = {
                Column(
                    Modifier.barBackdrop(backdrop, dim = false)
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            var rawY = 0f
                            val tracker = VelocityTracker()
                            detectVerticalDragGestures(
                                onDragStart = {
                                    rawY = 0f
                                    tracker.resetTracking()
                                },
                                onDragCancel = {
                                    rawY = 0f
                                    dismissScope.launch {
                                        if (reduce) dismissOffset.snapTo(0f) else dismissOffset.animateTo(0f, YomuMotion.fastSpatialSpring())
                                    }
                                },
                                onDragEnd = {
                                    val vy = tracker.calculateVelocity().y
                                    if (rawY > dismissThresholdPx || vy > 650f) {
                                        haptic.perform()
                                        latestOnBack()
                                    } else {
                                        dismissScope.launch {
                                            if (reduce) dismissOffset.snapTo(0f) else dismissOffset.animateTo(0f, YomuMotion.fastSpatialSpring())
                                        }
                                    }
                                    rawY = 0f
                                },
                            ) { change, dragAmount ->
                                val next = (rawY + dragAmount).coerceAtLeast(0f)
                                rawY = next
                                tracker.addPosition(change.uptimeMillis, change.position)
                                if (next > 0f) {
                                    change.consume()
                                    dismissScope.launch { dismissOffset.snapTo(next * 0.65f) }
                                }
                            }
                        },
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .topBarRow(),
                    ) {
                        GlassIconButton(
                            onClick = { dismissMotion.play(); onBack() },
                            modifier = Modifier.align(Alignment.CenterStart),
                        ) {
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                stringResource(CoreR.string.back),
                                Modifier
                                    .size(28.dp)
                                    .graphicsLayer {
                                        translationY = 2.5.dp.toPx() * dismissMotion.progress + (dismissOffset.value * 0.08f).coerceIn(0f, 6f)
                                    },
                            )
                        }
                        Column(
                            Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 100.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier
                                    .padding(bottom = 4.dp)
                                    .size(width = 34.dp, height = 3.5.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)),
                            )
                            MotionContent(targetState = showTopTitle, label = "audio-top-bar-title") { scrolled ->
                                if (scrolled) {
                                    Column(
                                        modifier = Modifier
                                            .glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred)
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text(
                                            book?.title.orEmpty(),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val compactSub = currentChapterTitle.takeUnless {
                                            it.isBlank() || it.equals(book?.title, ignoreCase = true)
                                        } ?: book?.authorsText.orEmpty()
                                        if (compactSub.isNotBlank()) {
                                            Text(
                                                compactSub,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                } else {
                                    val headerCaption = settings.metadata.series?.takeIf { it.isNotBlank() }
                                        ?: stringResource(
                                            R.string.audio_playing_from,
                                            originLabel(origin) ?: stringResource(R.string.audio_local_files),
                                        )
                                    Text(
                                        headerCaption,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Row(
                            Modifier.align(Alignment.CenterEnd),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassIconButton(onClick = addBookmark, enabled = player != null) {
                                val bookmarkTint by animateColorAsState(
                                    targetValue = if (hasNearbyBookmark) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                    animationSpec = motionSpec(tween(220, easing = GlassEase)),
                                    label = "audio-top-bookmark-tint",
                                )
                                BookmarkAnimatedIcon(
                                    bookmarked = hasNearbyBookmark,
                                    contentDescription = stringResource(R.string.audio_bookmark_add),
                                    tint = bookmarkTint,
                                )
                            }
                            Box {
                                GlassIconButton(onClick = { more = true }, enabled = player != null) {
                                    MoreActionIcon(expanded = more, contentDescription = stringResource(R.string.audio_more))
                                }
                                YomuDropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                                    YomuMenuItem(
                                        text = stringResource(R.string.audio_bookmark_add),
                                        icon = Icons.Default.BookmarkAdd,
                                        onClick = { more = false; addBookmark() },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.audio_history),
                                        icon = Icons.Default.History,
                                        onClick = { more = false; sheet = "history" },
                                    )
                                    if (hasChapterNavigation) {
                                        YomuMenuItem(
                                            text = stringResource(R.string.audio_chapters),
                                            icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                                            onClick = { more = false; sheet = "chapters" },
                                        )
                                    }
                                    YomuMenuItem(
                                        text = stringResource(R.string.audio_skip_intervals),
                                        icon = ActionIcons.Adjust,
                                        onClick = { more = false; sheet = "skip" },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(if (isNonBookOrigin(origin)) R.string.audio_metadata_media else R.string.audio_metadata),
                                        icon = ActionIcons.Edit,
                                        onClick = { more = false; sheet = "metadata" },
                                    )
                                    linkedEdition?.let { id ->
                                        YomuMenuItem(
                                            text = stringResource(R.string.audio_linked_open),
                                            icon = Icons.AutoMirrored.Filled.MenuBook,
                                            onClick = { more = false; onOpenLinked(id) },
                                        )
                                    }
                                    YomuMenuItem(
                                        text = stringResource(if (linkedEdition != null) R.string.audio_linked_change else R.string.audio_linked_link),
                                        icon = Icons.AutoMirrored.Filled.MenuBook,
                                        onClick = { more = false; sheet = "link" },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.audio_skip_silence),
                                        icon = Icons.Default.GraphicEq,
                                        selected = player?.skipSilence == true,
                                        onClick = { more = false; viewModel.toggleSkipSilence() },
                                    )
                                    if (offline != null) {
                                        YomuMenuItem(
                                            text = stringResource(R.string.audio_offline),
                                            icon = ActionIcons.Download,
                                            onClick = { more = false; sheet = "offline" },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            bottomBar = {
                if (loadError == null) {
                    Box(
                        Modifier.fillMaxWidth().navEdgeBackdrop(backdrop).navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.widthIn(max = 520.dp)) {
                            PlayerUtilityBar(
                                output = output,
                                soundEffectsActive = player?.skipSilence == true || settings.gainEnabled,
                                bookmarkCount = settings.bookmarks.size,
                                linkedEdition = linkedEdition,
                                onOpenLinked = onOpenLinked,
                                onSheet = { sheet = it },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            val error = loadError
            if (error != null) {
                ErrorState(
                    error,
                    Modifier.padding(padding).fillMaxSize(),
                    onRetry = viewModel::retryPlayback,
                    retryLabel = stringResource(R.string.audio_retry_now),
                    secondaryLabel = stringResource(CoreR.string.back),
                    onSecondary = onBack,
                )
                return@Scaffold
            }
            val s = player
            BoxWithConstraints(Modifier.fillMaxSize().hazeSource(backdrop).background(bgColor).then(ambientBackground)) {
                val availableHeight = maxHeight - padding.calculateTopPadding() - padding.calculateBottomPadding()
                val wide = maxWidth >= 560.dp && maxWidth > availableHeight
                val chapterIndex = s?.let { AudioPositions.current(chapters, it.track, it.positionMs) } ?: -1
                val chapterTitle = chapters.getOrNull(chapterIndex)?.title ?: s?.trackTitle.orEmpty()
                val controls: @Composable () -> Unit = {
                    val authorLine = listOfNotNull(
                        book?.authorsText?.takeIf { it.isNotBlank() },
                        settings.metadata.narrator?.takeIf { it.isNotBlank() && !it.equals(book?.authorsText, ignoreCase = true) },
                    ).joinToString(" · ")
                    PlayerControls(
                        viewModel = viewModel,
                        s = s,
                        bookTitle = book?.title.orEmpty(),
                        bookSubtitle = authorLine,
                        origin = origin,
                        settings = settings,
                        chapters = chapters,
                        chapterIndex = chapterIndex,
                        chapterTitle = chapterTitle.takeUnless { it.equals(book?.title, ignoreCase = true) }.orEmpty(),
                        speedSheetOpen = sheet == "speed",
                        onSheet = { sheet = it },
                        onYouTubeSignIn = onYouTubeSignIn,
                    )
                }
                val artwork: @Composable (Modifier) -> Unit = { modifier ->
                    if (showVideoViewport) {
                        VideoViewport(
                            cover = cover,
                            title = book?.title.orEmpty(),
                            s = s,
                            playing = playing,
                            videoSize = videoSize,
                            firstFrameRendered = firstFrameRendered,
                            fullscreenActive = fullscreenVideo,
                            videoMaxHeight = videoMaxHeight,
                            availableVideoHeights = availableVideoHeights,
                            onAttachVideoView = viewModel::attachVideoView,
                            onDetachVideoView = viewModel::detachVideoView,
                            onTogglePlay = { if (s?.error != null) viewModel.retryNow() else viewModel.playPause() },
                            onSeekBy = { deltaMs ->
                                val pos = ((s?.positionMs ?: 0L) + deltaMs).coerceAtLeast(0L)
                                val bounded = s?.durationMs?.takeIf { it > 0 }?.let { pos.coerceAtMost(it) } ?: pos
                                viewModel.seekTo(bounded)
                            },
                            onSelectMaxHeight = viewModel::setVideoMaxHeight,
                            onEnterFullscreen = { fullscreenVideo = true },
                            modifier = modifier,
                        )
                    } else {
                        PlayerCover(
                            model = cover,
                            title = book?.title.orEmpty(),
                            playing = playing,
                            ambientColor = ambientPrimary,
                            modifier = modifier,
                            onOpen = { coverViewer = true },
                            onLongPress = {
                                haptic.perform()
                                wheel.open(coverActions, book?.title)
                            },
                        )
                    }
                }
                val modeToggle: @Composable (Modifier) -> Unit = { modifier ->
                    if (canStreamVideo) {
                        VideoAudioModeToggle(
                            videoMode = videoMode,
                            onSelectVideoMode = viewModel::setVideoMode,
                            modifier = modifier,
                        )
                    }
                }
                if (wide) {
                    val side = minOf(maxWidth * 0.38f, availableHeight * 0.82f)
                    val videoRatio = videoAspectRatio(videoSize)
                    val mediaModifier = if (showVideoViewport) {
                        Modifier.width(minOf(maxWidth * 0.48f, availableHeight * 0.72f * videoRatio)).aspectRatio(videoRatio)
                    } else {
                        Modifier.size(side)
                    }
                    Row(
                        Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            modeToggle(Modifier.widthIn(max = 260.dp))
                            artwork(mediaModifier)
                        }
                        Column(Modifier.weight(1f).verticalScroll(wideScrollState), horizontalAlignment = Alignment.CenterHorizontally) {
                            controls()
                            BelowFoldSections(
                                origin = origin,
                                chapters = chapters,
                                chapterLengths = chapterLengths,
                                chapterIndex = chapterIndex,
                                bookmarks = settings.bookmarks,
                                linkedEdition = linkedEdition,
                                offline = offline,
                                onSelectChapter = viewModel::jump,
                                onSelectBookmark = viewModel::jump,
                                onAddBookmark = addBookmark,
                                onSheet = { sheet = it },
                                onOpenLinked = onOpenLinked,
                            )
                        }
                    }
                } else {
                    val side = minOf(maxWidth - 64.dp, (availableHeight - 342.dp).coerceAtLeast(136.dp), (availableHeight * 0.42f).coerceAtLeast(136.dp))
                    val mediaModifier = if (showVideoViewport) {
                        Modifier.widthIn(max = 520.dp).fillMaxWidth().aspectRatio(videoAspectRatio(videoSize))
                    } else {
                        Modifier.size(side)
                    }
                    Column(
                        Modifier.fillMaxSize().verticalScroll(portraitScrollState).padding(padding)
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (canStreamVideo) {
                            modeToggle(Modifier.widthIn(max = 320.dp).padding(bottom = 12.dp))
                        } else {
                            Spacer(Modifier.height(4.dp))
                        }
                        artwork(mediaModifier)
                        Spacer(Modifier.height(16.dp))
                        controls()
                        BelowFoldSections(
                            origin = origin,
                            chapters = chapters,
                            chapterLengths = chapterLengths,
                            chapterIndex = chapterIndex,
                            bookmarks = settings.bookmarks,
                            linkedEdition = linkedEdition,
                            offline = offline,
                            onSelectChapter = viewModel::jump,
                            onSelectBookmark = viewModel::jump,
                            onAddBookmark = addBookmark,
                            onSheet = { sheet = it },
                            onOpenLinked = onOpenLinked,
                        )
                    }
                }
            }
        }

        when (sheet) {
            "output" -> AudioOutputSheet(
                output = output,
                skipSilence = player?.skipSilence == true,
                gainEnabled = settings.gainEnabled,
                onToggleSkipSilence = viewModel::toggleSkipSilence,
                onToggleGain = { viewModel.setGain(!settings.gainEnabled) },
                onDismiss = { sheet = null },
            )
            "chapters" -> YomuSheet(onDismiss = { sheet = null }) {
                val total = chapterLengths.sum()
                SheetTitle(
                    stringResource(R.string.audio_chapters),
                    subtitle = if (total > 0) stringResource(R.string.audio_total_duration, time(total)) else null,
                )
                val current = player?.let { AudioPositions.current(chapters, it.track, it.positionMs) } ?: -1
                val state = rememberLazyListState(initialFirstVisibleItemIndex = (current - 2).coerceAtLeast(0))
                SheetListCard(Modifier.heightIn(max = 520.dp)) {
                    LazyColumn(state = state) {
                        itemsIndexed(chapters) { i, entry ->
                            if (i > 0) SheetRowDivider()
                            ChapterRow(i, entry, chapterLengths.getOrElse(i) { 0 }, i == current) {
                                viewModel.jump(entry)
                                sheet = null
                            }
                        }
                    }
                }
            }
            "speed" -> YomuSheet(onDismiss = { sheet = null }) {
                val current = player?.speed ?: 1f
                SheetTitle(stringResource(R.string.audio_speed), subtitle = speedLabel(current))
                SettingsGroup {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Dimens.m, vertical = Dimens.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton(
                            onClick = { viewModel.setSpeed(current - SPEED_STEP) },
                            enabled = current > AudioSettings.MIN_SPEED + 0.001f,
                        ) {
                            Icon(ActionIcons.Minus, stringResource(R.string.audio_speed_down))
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .clickable(enabled = kotlin.math.abs(current - 1f) > 0.01f, role = Role.Button) {
                                    viewModel.setSpeed(1f)
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            MotionContent(targetState = speedLabel(current), label = "audio-speed-sheet-readout") { text ->
                                Text(
                                    text,
                                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        GlassIconButton(
                            onClick = { viewModel.setSpeed(current + SPEED_STEP) },
                            enabled = current < AudioSettings.MAX_SPEED - 0.001f,
                        ) {
                            Icon(ActionIcons.Add, stringResource(R.string.audio_speed_up))
                        }
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SPEEDS.forEach { v ->
                        YomuFilterChip(
                            selected = kotlin.math.abs(current - v) < 0.01f,
                            onClick = { viewModel.setSpeed(v); sheet = null },
                            label = { Text(speedLabel(v)) },
                        )
                    }
                }
            }
            "sleep" -> YomuSheet(onDismiss = { sheet = null }) {
                SheetTitle(stringResource(R.string.audio_sleep), subtitle = sleepTimerStatus(player))
                val timerOn = (player?.sleepAt ?: 0L) > 0
                SettingsGroup {
                    if (timerOn) {
                        OptionRow(stringResource(R.string.audio_sleep_extend), selected = false) {
                            viewModel.extendSleep(SLEEP_EXTRA_MIN)
                            sheet = null
                        }
                        SheetRowDivider()
                    }
                    OptionRow(
                        stringResource(R.string.audio_sleep_off),
                        selected = player?.let { it.sleepAt == 0L && !it.sleepEndOfChapter } ?: true,
                    ) {
                        viewModel.sleep(0)
                        sheet = null
                    }
                    SheetRowDivider()
                    OptionRow(stringResource(R.string.audio_sleep_chapter), selected = player?.sleepEndOfChapter == true) {
                        viewModel.sleep(AudioPlaybackService.SLEEP_END_OF_CHAPTER)
                        sheet = null
                    }
                    SheetRowDivider()
                    OptionRow(stringResource(R.string.audio_sleep_custom), selected = false) {
                        sheet = null
                        dialog = "sleep"
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SLEEP_MINUTES.forEach { m ->
                        YomuFilterChip(
                            selected = false,
                            onClick = { viewModel.sleep(m); sheet = null },
                            label = { Text(stringResource(R.string.audio_sleep_minutes, m)) },
                        )
                    }
                }
            }
            "bookmarks" -> YomuSheet(onDismiss = { sheet = null }) {
                SheetTitle(stringResource(R.string.audio_bookmarks))
                GlassButton(
                    accent = true,
                    onClick = {
                        val point = viewModel.bookmarkPoint()
                        editingAt = null
                        if (point != null) {
                            bookmarkTrack = point.first
                            bookmarkPos = point.second
                            sheet = null
                            dialog = "bookmark"
                        }
                    },
                    enabled = player != null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs).heightIn(min = Dimens.touch),
                ) {
                    Icon(Icons.Default.BookmarkAdd, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.audio_bookmark_add))
                }
                if (settings.bookmarks.isEmpty()) {
                    SheetEmptyState(
                        icon = Icons.Default.Bookmarks,
                        message = stringResource(R.string.audio_bookmarks_empty),
                        modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                    )
                } else {
                    SheetListCard(Modifier.heightIn(max = 460.dp)) {
                        LazyColumn {
                            itemsIndexed(settings.bookmarks) { i, mark ->
                                if (i > 0) SheetRowDivider()
                                BookmarkRow(
                                    mark, chapters,
                                    onClick = { viewModel.jump(mark); sheet = null },
                                    onEdit = {
                                        bookmarkTrack = mark.track
                                        bookmarkPos = mark.positionMs
                                        editingAt = mark.createdAt
                                        sheet = null
                                        dialog = "bookmark"
                                    },
                                    onDelete = { viewModel.removeBookmark(mark) },
                                )
                            }
                        }
                    }
                }
            }
            "history" -> YomuSheet(onDismiss = { sheet = null }) {
                val events = player?.history.orEmpty().asReversed()
                SheetTitle(
                    stringResource(R.string.audio_history),
                    trailing = if (events.isNotEmpty()) {
                        {
                            YomuSecondaryButton(onClick = { viewModel.clearHistory(); sheet = null }) {
                                Text(stringResource(R.string.audio_history_clear))
                            }
                        }
                    } else {
                        null
                    },
                )
                if (events.isEmpty()) {
                    SheetEmptyState(
                        icon = Icons.Default.History,
                        message = stringResource(R.string.audio_history_empty),
                        modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                    )
                } else {
                    SheetListCard(Modifier.heightIn(max = 480.dp)) {
                        LazyColumn {
                            itemsIndexed(events) { i, e ->
                                if (i > 0) SheetRowDivider()
                                HistoryRow(e, chapters) { viewModel.jumpTo(e.fromTrack, e.fromMs); sheet = null }
                            }
                        }
                    }
                }
            }
            "skip" -> YomuSheet(onDismiss = { sheet = null }) {
                SheetTitle(stringResource(R.string.audio_skip_intervals))
                SettingsGroup {
                    SkipChoices(stringResource(R.string.audio_skip_back_title), AudioSettings.SKIP_BACK_OPTIONS, settings.skipBackSec) {
                        viewModel.setSkipIntervals(it, settings.skipForwardSec)
                    }
                    SheetRowDivider()
                    SkipChoices(stringResource(R.string.audio_skip_forward_title), AudioSettings.SKIP_FORWARD_OPTIONS, settings.skipForwardSec) {
                        viewModel.setSkipIntervals(settings.skipBackSec, it)
                    }
                }
                SettingsGroup {
                    RewindChoices(
                        settings.rewindMode,
                        settings.rewindSeconds,
                        onMode = { viewModel.setRewind(it, settings.rewindSeconds) },
                        onSeconds = { viewModel.setRewind(settings.rewindMode, it) },
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            "metadata" -> YomuSheet(onDismiss = { sheet = null }) {
                SheetTitle(stringResource(if (isNonBookOrigin(origin)) R.string.audio_metadata_media else R.string.audio_metadata))
                MetadataPanel(settings.metadata, settings.gainEnabled, onGain = viewModel::setGain) {
                    viewModel.updateMetadata(it)
                    sheet = null
                }
            }
            "link" -> YomuSheet(onDismiss = { sheet = null }) {
                SheetTitle(
                    stringResource(R.string.audio_linked_title),
                    trailing = if (linkedEdition != null) {
                        {
                            YomuSecondaryButton(onClick = { viewModel.unlinkEdition(); sheet = null }) {
                                Text(stringResource(R.string.audio_linked_unlink))
                            }
                        }
                    } else {
                        null
                    },
                )
                if (linkCandidates.isEmpty()) {
                    SheetEmptyState(
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        message = stringResource(R.string.audio_linked_empty),
                        modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                    )
                } else {
                    SheetListCard(Modifier.heightIn(max = 420.dp)) {
                        LazyColumn {
                            itemsIndexed(linkCandidates, key = { _, b -> b.id }) { i, candidate ->
                                if (i > 0) SheetRowDivider()
                                OptionRow(
                                    listOfNotNull(candidate.title, candidate.authorsText.takeIf { it.isNotBlank() }).joinToString(" · "),
                                    selected = candidate.id == linkedEdition,
                                ) {
                                    viewModel.linkEdition(candidate.id)
                                    sheet = null
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            "offline" -> YomuSheet(onDismiss = { sheet = null }) {
                SheetTitle(stringResource(R.string.audio_offline))
                OfflinePanel(
                    origin = origin,
                    state = offline,
                    download = download,
                    tracks = offlineTracks,
                    freeBytes = offlineFree,
                    estimate = offlineEstimate,
                    plan = offlinePlan,
                    onPlan = viewModel::setOfflinePlan,
                    onToggleTrack = viewModel::toggleOfflineTrack,
                    onEstimate = viewModel::estimateDownload,
                    onDownload = viewModel::startDownload,
                    onCancel = viewModel::cancelDownload,
                    onRemove = { viewModel.removeDownload(); sheet = null },
                )
            }
        }

        when (dialog) {
            "bookmark" -> {
                val at = bookmarkAt
                val editing = editingBookmark
                var note by rememberSaveable(bookmarkTrack, bookmarkPos, editingAt) { mutableStateOf(editing?.note.orEmpty()) }
                val close = {
                    dialog = null
                    bookmarkTrack = -1
                    bookmarkPos = -1L
                    editingAt = null
                }
                YomuDialog(
                    onDismissRequest = close,
                    title = { Text(stringResource(R.string.audio_bookmark_here, time(at?.second ?: 0))) },
                    text = {
                        GlassTextField(
                            value = note,
                            onValueChange = { note = it.take(200) },
                            label = { Text(stringResource(R.string.audio_bookmark_note)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    confirmButton = {
                        GlassButton(
                            accent = true,
                            onClick = {
                                if (bookmarkTrack >= 0 && bookmarkPos >= 0) {
                                    if (editing != null) viewModel.updateBookmark(editing, note)
                                    else viewModel.addBookmark(bookmarkTrack, bookmarkPos, note)
                                }
                                close()
                            },
                        ) { Text(stringResource(R.string.audio_bookmark_save)) }
                    },
                    dismissButton = { YomuSecondaryButton(onClick = close) { Text(stringResource(CoreR.string.cancel)) } },
                )
            }
            "sleep" -> {
                var minutes by rememberSaveable { mutableStateOf("") }
                val value = minutes.toIntOrNull()?.takeIf { it in 1..MAX_SLEEP_MIN }
                YomuDialog(
                    onDismissRequest = { dialog = null },
                    title = { Text(stringResource(R.string.audio_sleep_custom_title)) },
                    text = {
                        GlassTextField(
                            value = minutes,
                            onValueChange = { minutes = it.filter(Char::isDigit).take(4) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            label = { Text(stringResource(R.string.audio_minutes_label)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    confirmButton = {
                        GlassButton(accent = true, onClick = { value?.let(viewModel::sleep); dialog = null }, enabled = value != null) {
                            Text(stringResource(R.string.audio_start))
                        }
                    },
                    dismissButton = { YomuSecondaryButton(onClick = { dialog = null }) { Text(stringResource(CoreR.string.cancel)) } },
                )
            }
        }

        wheel.state?.let { w -> RadialMenu(state = w, dragSelect = wheel.dragSelect, onDismiss = wheel::dismiss) }
        if (coverViewer) CoverViewerDialog(cover, book?.title.orEmpty()) { coverViewer = false }
        if (fullscreenVideo && showVideoViewport) {
            val s = player
            val chapterIndex = s?.let { AudioPositions.current(chapters, it.track, it.positionMs) } ?: -1
            val span = PlayerMath.span(chapters, chapterIndex, s?.durationMs ?: 0)
            FullscreenVideoDialog(
                title = chapters.getOrNull(chapterIndex)?.title?.takeIf { it.isNotBlank() } ?: book?.title.orEmpty(),
                s = s,
                span = span,
                playing = playing,
                videoSize = videoSize,
                firstFrameRendered = firstFrameRendered,
                cover = cover,
                videoMaxHeight = videoMaxHeight,
                availableVideoHeights = availableVideoHeights,
                hasChapterNavigation = hasChapterNavigation,
                skipBackSec = settings.skipBackSec,
                skipForwardSec = settings.skipForwardSec,
                onAttachVideoView = viewModel::attachVideoView,
                onDetachVideoView = viewModel::detachVideoView,
                onTogglePlay = { if (s?.error != null) viewModel.retryNow() else viewModel.playPause() },
                onSeekTo = viewModel::seekTo,
                onSeekBy = { deltaMs ->
                    val pos = ((s?.positionMs ?: 0L) + deltaMs).coerceAtLeast(0L)
                    val bounded = s?.durationMs?.takeIf { it > 0 }?.let { pos.coerceAtMost(it) } ?: pos
                    viewModel.seekTo(bounded)
                },
                onPrevious = viewModel::previous,
                onNext = viewModel::next,
                onBackSkip = viewModel::back,
                onForwardSkip = viewModel::forward,
                onSelectMaxHeight = viewModel::setVideoMaxHeight,
                onOpenSpeed = { sheet = "speed" },
                onDismiss = { fullscreenVideo = false },
            )
        }
    }
}

/** Show uncropped artwork with an ambient blurred edge-fill frame; tap to zoom or hold for the action wheel. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerCover(
    model: File?,
    title: String,
    playing: Boolean,
    ambientColor: Color,
    modifier: Modifier,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pulse by animateFloatAsState(
        if (playing) 1f else 0.94f,
        motionSpec(YomuMotion.spatialSpring()),
        label = "cover-playback",
    )
    val shadowElevation by animateDpAsState(
        targetValue = if (playing) 28.dp else 12.dp,
        animationSpec = motionSpec(tween(380, easing = GlassEase)),
        label = "cover-shadow",
    )
    val haloAlpha by animateFloatAsState(
        if (playing) 1f else 0.42f,
        motionSpec(tween(380, easing = GlassEase)),
        label = "cover-ambient-halo",
    )
    val hideCovers = LocalHideCovers.current
    val dark = isDarkScheme()
    val artworkShape = RoundedCornerShape(22.dp)
    val rimBrush = remember(dark) {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (dark) 0.24f else 0.55f),
            0.35f to Color.White.copy(alpha = if (dark) 0.08f else 0.18f),
            1f to Color.White.copy(alpha = if (dark) 0.04f else 0.10f),
        )
    }
    Box(
        modifier
            .drawBehind {
                // Soft localized ambient light halo escaping past the rounded artwork edges
                val glowRadius = (size.maxDimension * 0.80f).coerceAtLeast(1f)
                val peak = (if (dark) 0.42f else 0.26f) * haloAlpha
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to ambientColor.copy(alpha = peak),
                        0.55f to ambientColor.copy(alpha = peak * 0.45f),
                        1f to Color.Transparent,
                        center = Offset(size.width / 2f, size.height * 0.54f),
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = Offset(size.width / 2f, size.height * 0.54f),
                )
            }
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
            .pressPulse(interaction)
            .shadow(shadowElevation, artworkShape)
            .clip(artworkShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = glassIndication(),
                onClick = onOpen,
                onLongClick = onLongPress,
            ),
    ) {
        if (model != null && !hideCovers) {
            val coverCtx = LocalContext.current
            val lowResBackdrop = remember(coverCtx, model) {
                coil3.request.ImageRequest.Builder(coverCtx).data(model).size(96, 96).build()
            }
            AsyncImage(
                model = lowResBackdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.45f),
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
            AsyncImage(
                model = model,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            CoverImage(null, title, Modifier.fillMaxSize(), aspect = 1f)
        }
        Box(Modifier.fillMaxSize().border(1.dp, rimBrush, artworkShape))
        val label = stringResource(R.string.audio_full_cover)
        val zoomInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .size(48.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = zoomInteraction,
                    indication = glassIndication(),
                    role = Role.Button,
                    onClick = onOpen,
                )
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred)
                    .background(Color.Black.copy(alpha = 0.34f), CircleShape)
                    .actionIconPress(zoomInteraction),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Fullscreen, null, Modifier.size(18.dp), tint = Color.White)
            }
        }
    }
}

/** The whole artwork, uncropped and zoomable: for covers whose interesting part is not in the middle. */
@Composable
private fun CoverViewerDialog(model: File?, title: String, onDismiss: () -> Unit) {
    app.yomu.core.ui.components.FullscreenImageViewer(
        model = model,
        contentDescription = title,
        onDismiss = onDismiss,
    )
}

@Composable
private fun PlayerControls(
    viewModel: AudioPlayerViewModel,
    s: PlayerSnapshot?,
    bookTitle: String,
    bookSubtitle: String,
    origin: AudioOrigin,
    settings: AudioSettings,
    chapters: List<AudioNavEntry>,
    chapterIndex: Int,
    chapterTitle: String,
    speedSheetOpen: Boolean,
    onSheet: (String) -> Unit,
    onYouTubeSignIn: (() -> Unit)?,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
        val span = PlayerMath.span(chapters, chapterIndex, s?.durationMs ?: 0)
        val progress = s?.let(viewModel::bookProgress)
        val left = s?.let(viewModel::timeLeftMs)
        val hasChapterNavigation = chapters.size > 1 || (s?.trackCount ?: 0) > 1
        val chapter = chapterTitle.ifBlank {
            when {
                chapters.size > 1 && chapterIndex >= 0 -> stringResource(R.string.audio_chapter_of, chapterIndex + 1, chapters.size)
                s != null && s.trackCount > 1 -> stringResource(R.string.audio_track_of, s.track + 1, s.trackCount)
                else -> originLabel(origin) ?: stringResource(R.string.audio_single_track)
            }
        }
        val bookmarkFractions = remember(s?.track, span, settings.bookmarks) {
            val track = s?.track ?: return@remember emptyList()
            if (span.lengthMs <= 0L) return@remember emptyList()
            settings.bookmarks
                .filter { it.track == track && it.positionMs in span.startMs..span.endMs }
                .map { span.progress(it.positionMs) }
        }
        val prevMotion = rememberActionMotion()
        val nextMotion = rememberActionMotion()
        var tocTrigger by remember { mutableIntStateOf(0) }
        var retryTrigger by remember { mutableIntStateOf(0) }

        // Hero identity: book title & author/narrator right below the cover
        if (bookTitle.isNotBlank()) {
            Text(
                text = bookTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
        }
        if (bookSubtitle.isNotBlank()) {
            Text(
                text = bookSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, start = 8.dp, end = 8.dp),
            )
        }
        val leftLabelRes = if (isNonBookOrigin(origin)) R.string.audio_time_left else R.string.audio_book_left
        // Reserve the same line while the player resolves the duration.
        if (progress == null && left == null) {
            val line = MaterialTheme.typography.labelMedium.lineHeight
            Spacer(Modifier.height(8.dp + with(LocalDensity.current) { line.toDp() }))
        } else {
            val pct = progress?.let { (it * 100).toInt().coerceIn(0, 100) }
            val leftText = left?.let { stringResource(leftLabelRes, duration(it)) }
            Row(
                Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (pct != null) {
                    AnimatedCountLabel(
                        count = pct,
                        formatted = stringResource(R.string.audio_progress_percent, pct),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (progress != null && hasChapterNavigation) {
                    YomuProgressBar(
                        progress = progress.coerceIn(0f, 1f),
                        modifier = Modifier.width(68.dp).height(4.dp),
                    )
                }
                if (leftText != null) {
                    Text(
                        text = leftText,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(
                onClick = { prevMotion.play(); viewModel.previous() },
                enabled = s != null && hasChapterNavigation,
            ) {
                Icon(
                    Icons.Default.SkipPrevious,
                    stringResource(R.string.audio_previous),
                    Modifier
                        .size(20.dp)
                        .alpha(if (hasChapterNavigation) 1f else 0.38f)
                        .graphicsLayer { translationX = (-3).dp.toPx() * prevMotion.progress },
                )
            }
            if (hasChapterNavigation) {
                GlassPill(
                    onClick = { tocTrigger++; onSheet("chapters") },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TocSpreadIcon(
                            trigger = tocTrigger,
                            contentDescription = stringResource(R.string.audio_chapters),
                            modifier = Modifier.size(18.dp),
                        )
                        MotionContent(
                            targetState = chapter,
                            modifier = Modifier.weight(1f, fill = false),
                            label = "audio-chapter-title",
                        ) { titleText ->
                            Text(
                                titleText,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (chapters.size > 1 && chapterIndex >= 0) {
                            Text(
                                "${chapterIndex + 1}/${chapters.size}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .heightIn(min = 36.dp)
                        .glassFinish(GlassFinishRole.Search, CircleShape, GlassBackdrop.AlreadyBlurred),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        chapter,
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            GlassIconButton(
                onClick = { nextMotion.play(); viewModel.next() },
                enabled = s != null && hasChapterNavigation,
            ) {
                Icon(
                    Icons.Default.SkipNext,
                    stringResource(R.string.audio_next),
                    Modifier
                        .size(20.dp)
                        .alpha(if (hasChapterNavigation) 1f else 0.38f)
                        .graphicsLayer { translationX = 3.dp.toPx() * nextMotion.progress },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        AudioTimeline(s, span, onSeek = viewModel::seekTo, bookmarkFractions = bookmarkFractions)
        Spacer(Modifier.height(10.dp))
        val timer = rememberSleepTimer(s)
        val sleepStatus = timer?.label
        val arc = animateFloatAsState(
            timer?.fraction ?: 0f, motionSpec(tween(460)), label = "remaining-sleep",
        )
        val arcInk = MaterialTheme.colorScheme.primary
        val sleepTint by animateColorAsState(
            targetValue = if (sleepStatus != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            animationSpec = motionSpec(tween(240, easing = GlassEase)),
            label = "sleep-icon-tint",
        )
        SpeedControls(
            moreOpen = speedSheetOpen,
            current = s?.speed ?: 1f,
            onSet = { viewModel.setSpeed(it) },
            onMore = { onSheet("speed") },
        ) {
            SkipButton(
                seconds = settings.skipBackSec,
                forward = false,
                enabled = s != null,
                onClick = viewModel::back,
                onLongClick = { onSheet("skip") },
            )
            PlaybackButton(s, compact = false, retryTrigger = retryTrigger) {
                if (s?.error != null) {
                    retryTrigger++
                    viewModel.retryNow()
                } else {
                    viewModel.playPause()
                }
            }
            SkipButton(
                seconds = settings.skipForwardSec,
                forward = true,
                enabled = s != null,
                onClick = viewModel::forward,
                onLongClick = { onSheet("skip") },
            )
            GlassIconButton(onClick = { onSheet("sleep") }) {
                Icon(
                    Icons.Default.Bedtime,
                    stringResource(R.string.audio_sleep),
                    Modifier
                        .size(26.dp)
                        .selectionLift(sleepStatus != null)
                        .semantics { if (sleepStatus != null) stateDescription = sleepStatus }
                        .drawWithContent {
                            drawContent()
                            if (arc.value > 0f) drawArc(
                                arcInk, -90f, arc.value * 360f, false,
                                style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                        .padding(2.dp),
                    tint = sleepTint,
                )
            }
        }
        Box(Modifier.yomuAnimateContentSize(440)) {
            sleepStatus?.let { label ->
                GlassPill(
                    onClick = { onSheet("sleep") },
                    selected = true,
                    contentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 10.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Default.Bedtime, null, Modifier.size(15.dp))
                        MotionContent(targetState = label, label = "sleep-status-pill") { text ->
                            Text(
                                text,
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            s?.history?.lastOrNull()?.takeIf { it.isJump }?.let { e ->
                HistoryChip(e) { viewModel.jumpTo(e.fromTrack, e.fromMs) }
            }
        }
        s?.error?.let {
            Text(
                stringResource(R.string.audio_play_error, it), color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 4.dp),
            )
            // A retry that does not replay the whole book: the same position, prepared again.
            GlassButton(accent = true, onClick = viewModel::retryNow) { Text(stringResource(R.string.audio_retry_now)) }
            // The hint is only useful without a session: with one, "sign in" in the message comes from another
            // client's bot check, and asking again would be a loop.
            if (needsSignIn(it) && !YouTubeAuth.isSignedIn()) {
                Text(
                    stringResource(R.string.audio_sign_in_hint), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                )
                if (onYouTubeSignIn != null) {
                    YomuTextButton(onClick = onYouTubeSignIn, modifier = Modifier.padding(bottom = 4.dp)) {
                        Text(stringResource(R.string.audio_sign_in))
                    }
                }
            }
        }
        if (s?.isBuffering == true && s.playWhenReady && s.error == null) {
            Text(
                stringResource(R.string.audio_reconnecting),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun SpeedControls(
    moreOpen: Boolean,
    current: Float,
    onSet: (Float) -> Unit,
    onMore: () -> Unit,
    transport: @Composable () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        val inline = maxWidth >= 320.dp && LocalDensity.current.fontScale < 1.4f
        LaunchedEffect(inline) { if (!inline) expanded = false }
        BackHandler(expanded) { expanded = false }
        val phase by animateFloatAsState(
            if (expanded) 1f else 0f, motionSpec(tween(if (expanded) 380 else 260, easing = GlassEase)),
            label = "player-speed",
        )
        val label = speedLabel(current)
        // The transport row reserves its height even while the strip is open.
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            val description = stringResource(R.string.audio_speed)
            GlassPill(
                onClick = { if (inline) expanded = !expanded else onMore() },
                selected = current != 1f,
                modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp)
                    .semantics { stateDescription = label },
            ) {
                if (expanded || phase > 0f) {
                    SpeedometerAnimatedIcon(expanded = expanded, contentDescription = description)
                } else {
                    MotionContent(targetState = label, label = "audio-speed-pill") { speedText ->
                        Text(
                            speedText,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                }
            }
            if (expanded || phase > 0f) {
                Spacer(Modifier.width(6.dp * phase))
                val available = (this@BoxWithConstraints.maxWidth - 62.dp).coerceAtLeast(0.dp)
                Box(Modifier.weight(1f).clipToBounds().then(if (expanded) Modifier else Modifier.clearAndSetSemantics {})) {
                    Row(
                        Modifier.width(available * phase).clipToBounds(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val scrollState = rememberScrollState()
                        val request = remember { BringIntoViewRequester() }
                        val nearest = SPEEDS.minBy { kotlin.math.abs(it - current) }
                        LaunchedEffect(phase == 1f) { if (phase == 1f) request.bringIntoView() }
                        Row(
                            Modifier
                                .weight(1f)
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    val fadePx = 22.dp.toPx().coerceAtMost(size.width * 0.25f)
                                    if (fadePx > 0f && size.width > 0f) {
                                        if (scrollState.canScrollBackward) {
                                            drawRect(
                                                brush = Brush.horizontalGradient(
                                                    colors = listOf(Color.Transparent, Color.Black),
                                                    startX = 0f,
                                                    endX = fadePx,
                                                ),
                                                blendMode = BlendMode.DstIn,
                                            )
                                        }
                                        if (scrollState.canScrollForward) {
                                            drawRect(
                                                brush = Brush.horizontalGradient(
                                                    colors = listOf(Color.Black, Color.Transparent),
                                                    startX = size.width - fadePx,
                                                    endX = size.width,
                                                ),
                                                blendMode = BlendMode.DstIn,
                                            )
                                        }
                                    }
                                }
                                .clipToBounds()
                                .horizontalScroll(scrollState),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SPEEDS.forEach { speed ->
                                GlassPill(
                                    onClick = { if (expanded) { expanded = false; onSet(speed) } },
                                    selected = kotlin.math.abs(current - speed) < .01f,
                                    modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 52.dp)
                                        .semantics { selected = kotlin.math.abs(current - speed) < .01f }
                                        .then(if (speed == nearest) Modifier.bringIntoViewRequester(request) else Modifier),
                                ) {
                                    Text(
                                        speedLabel(speed),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                        modifier = Modifier.padding(horizontal = 8.dp),
                                    )
                                }
                            }
                        }
                        GlassPill(
                            onClick = { if (expanded) { expanded = false; onMore() } },
                            modifier = Modifier.size(48.dp),
                        ) {
                            val moreInteraction = LocalGlassPillInteraction.current
                            MoreActionIcon(
                                expanded = moreOpen,
                                contentDescription = stringResource(CoreR.string.more),
                                modifier = if (moreInteraction != null) Modifier.actionIconPress(moreInteraction) else Modifier,
                            )
                        }
                    }
                }
            } else transport()
        }
    }
}

@Composable
private fun PlayerUtilityBar(
    output: AudioOutputState,
    soundEffectsActive: Boolean,
    bookmarkCount: Int,
    linkedEdition: Long?,
    onOpenLinked: (Long) -> Unit,
    onSheet: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        AudioOutputPill(
            output = output,
            soundEffectsActive = soundEffectsActive,
            onClick = { onSheet("output") },
            modifier = Modifier.weight(1f, fill = false),
        )
        if (linkedEdition != null) {
            GlassIconButton(onClick = { onOpenLinked(linkedEdition) }) {
                Icon(ActionIcons.Book, stringResource(R.string.audio_read_edition), Modifier.size(20.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            CountedIcon(bookmarkCount) {
                GlassIconButton(onClick = { onSheet("bookmarks") }) {
                    BookmarkAnimatedIcon(
                        bookmarked = bookmarkCount > 0,
                        contentDescription = stringResource(R.string.audio_bookmarks),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            GlassIconButton(onClick = { onSheet("history") }) {
                Icon(Icons.Default.History, stringResource(R.string.audio_history), Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun BelowFoldSections(
    origin: AudioOrigin,
    chapters: List<AudioNavEntry>,
    chapterLengths: List<Long>,
    chapterIndex: Int,
    bookmarks: List<Bookmark>,
    linkedEdition: Long?,
    offline: AudioDownloadState?,
    onSelectChapter: (AudioNavEntry) -> Unit,
    onSelectBookmark: (Bookmark) -> Unit,
    onAddBookmark: () -> Unit,
    onSheet: (String) -> Unit,
    onOpenLinked: (Long) -> Unit,
) {
    Column(
        Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        if (chapters.size > 1) {
            val startIdx = (chapterIndex + 1).coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
            val preview = chapters.subList(startIdx, minOf(chapters.size, startIdx + 4))
            var upNextTocTrigger by remember { mutableIntStateOf(0) }
            YomuCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TocSpreadIcon(
                        trigger = upNextTocTrigger,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        stringResource(R.string.audio_up_next),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    GlassPill(
                        onClick = { upNextTocTrigger++; onSheet("chapters") },
                        contentColor = MaterialTheme.colorScheme.primary,
                    ) {
                        val pillInteraction = LocalGlassPillInteraction.current
                        Row(
                            Modifier.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                stringResource(R.string.audio_view_all),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Icon(
                                ActionIcons.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(16.dp)
                                    .then(if (pillInteraction != null) Modifier.actionChevronPress(pillInteraction) else Modifier),
                            )
                        }
                    }
                }
                preview.forEachIndexed { offset, entry ->
                    if (offset > 0) SheetRowDivider()
                    val globalIdx = startIdx + offset
                    ChapterRow(globalIdx, entry, chapterLengths.getOrElse(globalIdx) { 0 }, globalIdx == chapterIndex) {
                        onSelectChapter(entry)
                    }
                }
            }
        }

        YomuCard(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.l, vertical = if (bookmarks.isEmpty()) Dimens.m else Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BookmarkAnimatedIcon(
                    bookmarked = bookmarks.isNotEmpty(),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    stringResource(R.string.audio_bookmarks),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                GlassPill(
                    onClick = onAddBookmark,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        stringResource(R.string.audio_bookmark_add),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            if (bookmarks.isNotEmpty()) {
                bookmarks.take(3).forEachIndexed { index, mark ->
                    if (index > 0) SheetRowDivider()
                    BookmarkRow(
                        mark = mark,
                        chapters = chapters,
                        onClick = { onSelectBookmark(mark) },
                        onEdit = { onSheet("bookmarks") },
                        onDelete = null,
                    )
                }
                if (bookmarks.size > 3) {
                    SheetRowDivider()
                    YomuTextButton(
                        onClick = { onSheet("bookmarks") },
                        modifier = Modifier.align(Alignment.End).padding(horizontal = Dimens.s),
                    ) {
                        Text(stringResource(R.string.audio_view_all))
                    }
                }
            }
        }

        YomuCard(Modifier.fillMaxWidth()) {
            SheetSectionHeader(
                stringResource(if (isNonBookOrigin(origin)) R.string.audio_details_section_media else R.string.audio_details_section),
                Modifier.padding(top = Dimens.s),
            )
            CompositionLocalProvider(LocalSettingsStyle provides true) {
                if (linkedEdition != null) {
                    PreferenceItem(
                        title = stringResource(R.string.audio_linked_open),
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        onClick = { onOpenLinked(linkedEdition) },
                    )
                } else {
                    PreferenceItem(
                        title = stringResource(R.string.audio_linked_link),
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        onClick = { onSheet("link") },
                    )
                }
                if (offline != null) {
                    SheetRowDivider()
                    val subtitle = if (offline.complete) {
                        stringResource(R.string.audio_offline_complete, Files.humanSize(offline.bytes))
                    } else if (offline.downloaded > 0) {
                        stringResource(R.string.audio_offline_state, offline.downloaded, offline.total, Files.humanSize(offline.bytes))
                    } else {
                        stringResource(R.string.audio_offline_hint)
                    }
                    PreferenceItem(
                        title = stringResource(R.string.audio_offline),
                        summary = subtitle,
                        icon = ActionIcons.Download,
                        onClick = { onSheet("offline") },
                    )
                }
                SheetRowDivider()
                PreferenceItem(
                    title = stringResource(R.string.audio_skip_intervals),
                    icon = ActionIcons.Adjust,
                    onClick = { onSheet("skip") },
                )
            }
        }
    }
}

@Composable
private fun PlaybackGlyph(playing: Boolean, modifier: Modifier) {
    val label = stringResource(if (playing) R.string.audio_pause else R.string.audio_play)
    PlayPauseMorphIcon(
        playing = playing,
        modifier = modifier,
        contentDescription = label,
    )
}

@Composable
internal fun PlaybackButton(
    s: PlayerSnapshot?,
    compact: Boolean,
    enabled: Boolean = true,
    retryTrigger: Int = 0,
    onClick: () -> Unit,
) {
    val iconSize = if (compact) 26.dp else 36.dp
    val interaction = remember { MutableInteractionSource() }
    val playing = s?.isPlaying == true
    val glowAlpha by animateFloatAsState(
        targetValue = if (!compact && playing) 1f else 0f,
        animationSpec = motionSpec(tween(360, easing = GlassEase)),
        label = "playback-btn-glow",
    )
    val accentColor = MaterialTheme.colorScheme.primary
    val drawGlyph: @Composable () -> Unit = {
        when {
            !compact && s?.error != null -> RefreshSpinIcon(
                spinning = false,
                trigger = retryTrigger,
                contentDescription = stringResource(R.string.audio_retry_now),
                modifier = Modifier.size(iconSize),
            )
            s == null || s.isBuffering && s.playWhenReady -> {
                val label = stringResource(if (s == null) R.string.audio_reconnecting else R.string.audio_pause)
                ExpressiveLoadingIndicator(
                    Modifier.size(if (compact) 22.dp else 28.dp).semantics { contentDescription = label },
                )
            }
            else -> PlaybackGlyph(s.playWhenReady, Modifier.size(iconSize))
        }
    }
    if (compact) {
        GlassIconButton(
            onClick = onClick,
            enabled = s != null && enabled,
            modifier = Modifier.size(48.dp),
        ) { drawGlyph() }
    } else {
        Box(
            modifier = Modifier
                .size(72.dp)
                .drawBehind {
                    if (glowAlpha > 0.01f) {
                        val r = size.maxDimension * 0.78f
                        drawCircle(
                            brush = Brush.radialGradient(
                                0f to accentColor.copy(alpha = 0.28f * glowAlpha),
                                0.6f to accentColor.copy(alpha = 0.09f * glowAlpha),
                                1f to Color.Transparent,
                                center = center,
                                radius = r,
                            ),
                            radius = r,
                            center = center,
                        )
                    }
                }
                .glassBarControl(interaction, GlassFinishRole.Tool, accent = true, enabled = s != null && enabled)
                .alpha(if (s != null && enabled) 1f else 0.5f)
                .clickable(
                    interactionSource = interaction,
                    indication = glassIndication(),
                    enabled = s != null && enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides glassAccentContentColor()) {
                Box(Modifier.actionIconPress(interaction), contentAlignment = Alignment.Center) {
                    drawGlyph()
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SkipButton(
    seconds: Int,
    forward: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val label = stringResource(if (forward) R.string.audio_forward_n else R.string.audio_back_n, seconds)
    val interaction = remember { MutableInteractionSource() }
    val reduce = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val kick = remember { Animatable(0f) }
    val haptic = rememberHaptic()
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .glassBarControl(interaction, GlassFinishRole.Tool, enabled = enabled)
            .alpha(if (enabled) 1f else 0.4f)
            .combinedClickable(
                interactionSource = interaction,
                indication = glassIndication(),
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    if (!reduce) {
                        scope.launch {
                            kick.snapTo(0f)
                            kick.animateTo(1f, tween(95, easing = FastOutSlowInEasing))
                            kick.animateTo(0f, YomuMotion.fastSpatialSpring())
                        }
                    }
                    onClick()
                },
                onLongClick = onLongClick?.let { longAction ->
                    {
                        haptic.tick()
                        longAction()
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.actionIconPress(interaction), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.Replay,
                label,
                Modifier
                    .size(26.dp)
                    .graphicsLayer {
                        scaleX = if (forward) -1f else 1f
                        rotationZ = (if (forward) 36f else -36f) * kick.value
                    },
            )
            Text(
                seconds.toString(),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .graphicsLayer {
                        val s = 1f + 0.16f * kick.value
                        scaleX = s
                        scaleY = s
                    },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkipChoices(title: String, options: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = Dimens.m, vertical = Dimens.s), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { sec ->
                YomuFilterChip(selected = sec == selected, onClick = { onSelect(sec) }, label = { Text(stringResource(R.string.audio_seconds_short, sec)) })
            }
        }
    }
}

@Composable
private fun RewindChoices(mode: RewindMode, seconds: Int, onMode: (RewindMode) -> Unit, onSeconds: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = Dimens.m, vertical = Dimens.s), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.audio_rewind_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RewindMode.entries.forEach { m ->
                val label = when (m) {
                    RewindMode.OFF -> stringResource(R.string.audio_rewind_off)
                    RewindMode.ADAPTIVE -> stringResource(R.string.audio_rewind_adaptive)
                    RewindMode.CUSTOM -> stringResource(R.string.audio_rewind_custom)
                }
                YomuFilterChip(selected = mode == m, onClick = { onMode(m) }, label = { Text(label) })
            }
        }
        if (mode == RewindMode.CUSTOM) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioSettings.REWIND_OPTIONS.forEach { sec ->
                    YomuFilterChip(selected = sec == seconds, onClick = { onSeconds(sec) }, label = { Text(stringResource(R.string.audio_seconds_short, sec)) })
                }
            }
        }
        if (mode == RewindMode.ADAPTIVE) {
            Text(stringResource(R.string.audio_rewind_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MetadataPanel(meta: AudioMetadata, gainEnabled: Boolean, onGain: (Boolean) -> Unit, onSave: (AudioMetadata) -> Unit) {
    var narrator by rememberSaveable(meta) { mutableStateOf(meta.narrator.orEmpty()) }
    var series by rememberSaveable(meta) { mutableStateOf(meta.series.orEmpty()) }
    var language by rememberSaveable(meta) { mutableStateOf(meta.language.orEmpty()) }
    var description by rememberSaveable(meta) { mutableStateOf(meta.description.orEmpty()) }
    Column(
        Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(horizontal = Dimens.l),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlassTextField(narrator, { narrator = it }, onClear = { narrator = "" }, label = { Text(stringResource(R.string.audio_metadata_narrator)) }, modifier = Modifier.fillMaxWidth())
        GlassTextField(series, { series = it }, onClear = { series = "" }, label = { Text(stringResource(R.string.audio_metadata_series)) }, modifier = Modifier.fillMaxWidth())
        GlassTextField(language, { language = it }, onClear = { language = "" }, label = { Text(stringResource(R.string.audio_metadata_language)) }, modifier = Modifier.fillMaxWidth())
        GlassTextField(
            description,
            { description = it },
            singleLine = false,
            label = { Text(stringResource(R.string.audio_metadata_description)) },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.audio_metadata_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YomuFilterChip(selected = gainEnabled, onClick = { onGain(!gainEnabled) }, label = { Text(stringResource(R.string.audio_gain)) })
        }
        Text(stringResource(R.string.audio_gain_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        GlassButton(
            accent = true,
            onClick = {
                onSave(
                    AudioMetadata(
                        narrator = narrator.trim().takeIf { it.isNotEmpty() },
                        series = series.trim().takeIf { it.isNotEmpty() },
                        language = language.trim().takeIf { it.isNotEmpty() },
                        description = description.trim().takeIf { it.isNotEmpty() },
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.audio_save_details))
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ChapterRow(index: Int, entry: AudioNavEntry, lengthMs: Long, current: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (current) colors.primary.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = motionSpec(tween(220, easing = GlassEase)),
        label = "chapter-row-bg",
    )
    val badgeBg by animateColorAsState(
        targetValue = if (current) colors.primary.copy(alpha = 0.18f) else colors.onSurface.copy(alpha = 0.08f),
        animationSpec = motionSpec(tween(220, easing = GlassEase)),
        label = "chapter-badge-bg",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .pressPulse(interaction)
            .heightIn(min = 52.dp)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = Dimens.l, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            if (current) {
                AudioWaveIcon(active = true, modifier = Modifier.size(18.dp), tint = colors.primary)
            } else {
                Text(
                    (index + 1).toString(),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Text(
            entry.title,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = if (current) colors.primary else colors.onSurface,
            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
        )
        val label = if (lengthMs > 0) time(lengthMs) else if (entry.isMark) time(entry.startMs) else null
        if (label != null) Text(label, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = colors.onSurfaceVariant)
    }
}

/** "Back to 0:42:18" for the last manual jump; the full journal is in the History sheet. */
@Composable
private fun HistoryChip(e: AudioPositionEvent, onBack: () -> Unit) {
    var undoTrigger by remember { mutableIntStateOf(0) }
    GlassPill(
        onClick = { undoTrigger++; onBack() },
        modifier = Modifier.padding(top = 10.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            UndoRedoArrowIcon(redo = false, trigger = undoTrigger, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.audio_back_to, duration(e.fromMs)), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun HistoryRow(e: AudioPositionEvent, chapters: List<AudioNavEntry>, onBack: () -> Unit) {
    val chapter = chapters.getOrNull(AudioPositions.current(chapters, e.fromTrack, e.fromMs))?.title.orEmpty()
    val interaction = remember { MutableInteractionSource() }
    val reason = stringResource(
        when (e.reason) {
            AudioHistory.BACK -> R.string.audio_reason_back
            AudioHistory.FORWARD -> R.string.audio_reason_forward
            AudioHistory.CHAPTER -> R.string.audio_reason_chapter
            AudioHistory.RETURN -> R.string.audio_reason_return
            AudioHistory.BOOKMARK -> R.string.audio_reason_bookmark
            else -> R.string.audio_reason_seek
        },
    )
    Row(
        Modifier
            .fillMaxWidth()
            .pressPulse(interaction)
            .heightIn(min = 56.dp)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onBack)
            .padding(horizontal = Dimens.l, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(36.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.History, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f)) {
            Text("${duration(e.fromMs)} → ${duration(e.toMs)}", maxLines = 1, style = MaterialTheme.typography.bodyLarge)
            val where = listOf(reason, chapter).filter { it.isNotBlank() }.joinToString(" · ")
            Text(
                where,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BookmarkRow(mark: Bookmark, chapters: List<AudioNavEntry>, onClick: () -> Unit, onEdit: () -> Unit, onDelete: (() -> Unit)?) {
    val chapter = chapters.getOrNull(AudioPositions.current(chapters, mark.track, mark.positionMs))?.title.orEmpty()
    val rowInteraction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .pressPulse(rowInteraction)
            .heightIn(min = 56.dp)
            .clickable(interactionSource = rowInteraction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(start = Dimens.l, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(36.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(ActionIcons.BookmarkFilled, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(mark.note.ifBlank { chapter }, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val where = listOf(chapter, time(mark.positionMs)).filter { it.isNotBlank() && it != mark.note }.joinToString(" · ")
            Text(where, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        GlassIconButton(onClick = onEdit) { Icon(ActionIcons.Edit, stringResource(R.string.audio_bookmark_edit)) }
        if (onDelete != null) {
            val deleteInteraction = remember { MutableInteractionSource() }
            val deletePressed by deleteInteraction.collectIsPressedAsState()
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .glassBarControl(deleteInteraction, GlassFinishRole.Tool)
                    .clickable(
                        interactionSource = deleteInteraction,
                        indication = glassIndication(),
                        role = Role.Button,
                        onClick = onDelete,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                DeleteLidIcon(
                    open = deletePressed,
                    contentDescription = stringResource(R.string.audio_bookmark_delete),
                    modifier = Modifier.actionIconPress(deleteInteraction),
                )
            }
        }
    }
}

@Composable
private fun OfflinePanel(
    origin: AudioOrigin,
    state: AudioDownloadState?,
    download: AudioDownloadProgress?,
    tracks: List<AudioTrackState>,
    freeBytes: Long,
    estimate: AudioOfflineEstimate?,
    plan: AudioOfflinePlan,
    onPlan: (AudioOfflinePlan) -> Unit,
    onToggleTrack: (Int) -> Unit,
    onEstimate: () -> Unit,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
) {
    // The estimate depends on the plan and on what is already downloaded; the sheet measures when the plan changes.
    LaunchedEffect(plan) { onEstimate() }
    val active = download?.takeIf { it.running }
    val running = active != null
    val downloaded = tracks.count { it.downloaded }
    val selected = (plan as? AudioOfflinePlan.Selected)?.tracks.orEmpty()
    val missing = tracks.count { !it.available }
    val canDownload = !running && when (plan) {
        AudioOfflinePlan.All -> missing > 0
        is AudioOfflinePlan.Next -> tracks.any { it.remote }
        is AudioOfflinePlan.Selected -> selected.isNotEmpty()
    }
    val allLabel = when {
        origin == AudioOrigin.YOUTUBE && tracks.size <= 1 -> stringResource(R.string.audio_offline_plan_video)
        isNonBookOrigin(origin) -> stringResource(R.string.audio_offline_plan_all_tracks)
        else -> stringResource(R.string.audio_offline_plan_all)
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Dimens.l, vertical = Dimens.s), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YomuFilterChip(selected = plan is AudioOfflinePlan.All, onClick = { onPlan(AudioOfflinePlan.All) }, label = { Text(allLabel) })
            YomuFilterChip(
                selected = plan is AudioOfflinePlan.Next,
                onClick = { onPlan(AudioOffline.next((plan as? AudioOfflinePlan.Next)?.count ?: AudioOffline.NEXT_DEFAULT)) },
                label = { Text(stringResource(R.string.audio_offline_plan_next)) },
            )
            YomuFilterChip(
                selected = plan is AudioOfflinePlan.Selected,
                onClick = { onPlan(AudioOfflinePlan.Selected(selected)) },
                label = { Text(stringResource(R.string.audio_offline_plan_selected)) },
            )
        }
        if (plan is AudioOfflinePlan.Next) {
            val options = (listOf(3, 5, 10) + plan.count).distinct().sorted()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { count ->
                    YomuFilterChip(
                        selected = plan.count == count,
                        onClick = { onPlan(AudioOffline.next(count)) },
                        label = { Text(stringResource(R.string.audio_offline_next_count, count)) },
                    )
                }
            }
        }
        if (plan is AudioOfflinePlan.Selected) {
            Text(
                stringResource(R.string.audio_offline_selected_count, selected.size),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                itemsIndexed(tracks, key = { _, track -> track.index }) { idx, track ->
                    if (idx > 0) SheetRowDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onToggleTrack(track.index) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YomuCheckbox(checked = track.index in selected, onCheckedChange = null)
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val meta = when {
                                !track.remote -> stringResource(R.string.audio_offline_track_local)
                                track.downloaded -> listOfNotNull(
                                    stringResource(R.string.audio_offline_track_saved),
                                    track.bytes.takeIf { it > 0 }?.let { Files.humanSize(it) },
                                ).joinToString(" · ")
                                track.bytes > 0 -> Files.humanSize(track.bytes)
                                else -> ""
                            }
                            if (meta.isNotBlank()) {
                                Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        val status = when {
            active != null && active.total > 0 -> stringResource(R.string.audio_offline_running, active.track + 1, active.total)
            running -> stringResource(R.string.audio_offline_waiting)
            state == null -> stringResource(R.string.audio_offline_hint)
            state.complete -> stringResource(R.string.audio_offline_complete, Files.humanSize(state.bytes))
            state.downloaded > 0 -> stringResource(R.string.audio_offline_state, state.downloaded, state.total, Files.humanSize(state.bytes))
            else -> stringResource(R.string.audio_offline_hint)
        }
        Text(status, style = MaterialTheme.typography.bodyMedium)
        // A truthful cost: known bytes are summed, tracks whose server reports no length are counted, never guessed.
        estimate?.takeIf { it.total > 0 }?.let { e ->
            val text = when {
                e.known == 0 -> stringResource(R.string.audio_offline_estimate_unknown)
                e.unknown > 0 -> stringResource(R.string.audio_offline_estimate_partial, Files.humanSize(e.bytes), e.unknown)
                else -> stringResource(R.string.audio_offline_estimate, Files.humanSize(e.bytes))
            }
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (freeBytes > 0) {
            Text(
                stringResource(R.string.audio_offline_free, Files.humanSize(freeBytes)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (active != null) YomuProgressBar(progress = active.fraction, modifier = Modifier.fillMaxWidth())
        download?.error?.takeIf { !running }?.let {
            Text(stringResource(R.string.audio_offline_failed, it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                running -> YomuSecondaryButton(onClick = onCancel) { Text(stringResource(R.string.audio_download_cancel)) }
                canDownload -> GlassButton(accent = true, onClick = onDownload) {
                    Text(stringResource(if (downloaded > 0) R.string.audio_download_rest else R.string.audio_download))
                }
            }
            if (!running && downloaded > 0) {
                YomuSecondaryButton(onClick = onRemove) {
                    Text(stringResource(if (plan is AudioOfflinePlan.All) R.string.audio_download_remove else R.string.audio_download_remove_selected))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) colors.primary.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = motionSpec(tween(220, easing = GlassEase)),
        label = "option-row-bg",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .pressPulse(interaction)
            .heightIn(min = 48.dp)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .semantics { stateDescription = if (selected) label else "" }
            .padding(horizontal = Dimens.l, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            label,
            color = if (selected) colors.primary else colors.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        AnimatedCheckIcon(visible = selected, tint = colors.primary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun originLabel(origin: AudioOrigin): String? = when (origin) {
    AudioOrigin.FILES -> null
    AudioOrigin.CATALOG -> stringResource(R.string.audio_origin_catalog)
    AudioOrigin.YOUTUBE -> "YouTube"
    AudioOrigin.PODCAST -> stringResource(R.string.audio_origin_podcast)
    AudioOrigin.NOTEBOOKLM -> "NotebookLM"
    AudioOrigin.URL -> stringResource(R.string.audio_origin_link)
}

private fun isNonBookOrigin(origin: AudioOrigin): Boolean = when (origin) {
    AudioOrigin.YOUTUBE,
    AudioOrigin.PODCAST,
    AudioOrigin.NOTEBOOKLM,
    AudioOrigin.URL,
    -> true
    AudioOrigin.FILES,
    AudioOrigin.CATALOG,
    -> false
}

private fun videoAspectRatio(videoSize: Pair<Int, Int>): Float {
    val (w, h) = videoSize
    return if (w > 0 && h > 0) (w.toFloat() / h.toFloat()).coerceIn(4f / 3f, 16f / 9f) else 16f / 9f
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun VideoAudioModeToggle(
    videoMode: Boolean,
    onSelectVideoMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(
        YomuSegmentedTab(VIDEO_MODE_KEY, stringResource(R.string.audio_mode_video), icon = Icons.Default.Videocam),
        YomuSegmentedTab(AUDIO_MODE_KEY, stringResource(R.string.audio_mode_audio), icon = Icons.Default.Headphones),
    )
    YomuSegmentedTabs(
        tabs = tabs,
        selectedKey = if (videoMode) VIDEO_MODE_KEY else AUDIO_MODE_KEY,
        onSelect = { onSelectVideoMode(it == VIDEO_MODE_KEY) },
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
    )
}

@Composable
private fun VideoViewport(
    cover: File?,
    title: String,
    s: PlayerSnapshot?,
    playing: Boolean,
    videoSize: Pair<Int, Int>,
    firstFrameRendered: Boolean,
    fullscreenActive: Boolean,
    videoMaxHeight: Int,
    availableVideoHeights: List<Int>,
    onAttachVideoView: (TextureView) -> Unit,
    onDetachVideoView: (TextureView) -> Unit,
    onTogglePlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSelectMaxHeight: (Int) -> Unit,
    onEnterFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val hideCovers = LocalHideCovers.current
    var controlsVisible by remember { mutableStateOf(true) }
    var qualityExpanded by remember { mutableStateOf(false) }
    var seekFeedback by remember { mutableStateOf<Long?>(null) }
    var seekFeedbackTick by remember { mutableIntStateOf(0) }
    val latestPlaying by rememberUpdatedState(playing)
    val latestSeekBy by rememberUpdatedState(onSeekBy)
    val latestToggleControls by rememberUpdatedState({ controlsVisible = !controlsVisible })

    LaunchedEffect(controlsVisible, playing, qualityExpanded) {
        if (controlsVisible && playing && !qualityExpanded) {
            delay(VIDEO_CONTROLS_TIMEOUT_MS)
            if (latestPlaying && !qualityExpanded) controlsVisible = false
        }
    }
    LaunchedEffect(seekFeedbackTick) {
        if (seekFeedbackTick > 0) {
            delay(VIDEO_SEEK_FEEDBACK_MS)
            seekFeedback = null
        }
    }

    Box(
        modifier
            .shadow(24.dp, shape)
            .clip(shape)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (!fullscreenActive) {
            VideoTextureSurface(
                videoSize = videoSize,
                onAttach = onAttachVideoView,
                onDetach = onDetachVideoView,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (!firstFrameRendered) {
            if (cover != null && !hideCovers) {
                AsyncImage(
                    model = cover,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                CoverImage(null, title, Modifier.fillMaxSize(), aspect = 16f / 9f)
            }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
            if (s == null || s.isBuffering || s.playWhenReady) {
                ExpressiveLoadingIndicator(modifier = Modifier.size(32.dp))
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { latestToggleControls() },
                        onDoubleTap = { offset ->
                            val delta = if (offset.x < size.width / 2f) -VIDEO_DOUBLE_TAP_SEEK_MS else VIDEO_DOUBLE_TAP_SEEK_MS
                            latestSeekBy(delta)
                            seekFeedback = delta
                            seekFeedbackTick++
                        },
                    )
                },
        )
        AnimatedVisibility(
            visible = seekFeedback != null,
            enter = fadeIn(motionSpec(tween(140))),
            exit = fadeOut(motionSpec(tween(180))),
            modifier = Modifier
                .align(if ((seekFeedback ?: 0L) < 0L) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 24.dp),
        ) {
            val delta = seekFeedback ?: 0L
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(if (delta < 0L) R.string.audio_seek_back_10s else R.string.audio_seek_forward_10s),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        AnimatedVisibility(
            visible = controlsVisible || !playing,
            enter = fadeIn(motionSpec(tween(180))),
            exit = fadeOut(motionSpec(tween(220))),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.24f))) {
                GlassIconButton(
                    onClick = onTogglePlay,
                    enabled = s != null,
                    modifier = Modifier.align(Alignment.Center).size(56.dp),
                ) {
                    if (s?.error != null) {
                        Icon(
                            imageVector = Icons.Default.Replay,
                            contentDescription = stringResource(R.string.audio_retry_now),
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    } else {
                        PlayPauseMorphIcon(
                            playing = playing,
                            contentDescription = stringResource(if (playing) R.string.audio_pause else R.string.audio_play),
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VideoQualityButton(
                        videoMaxHeight = videoMaxHeight,
                        availableVideoHeights = availableVideoHeights,
                        expanded = qualityExpanded,
                        onExpandedChange = { qualityExpanded = it },
                        onSelectMaxHeight = onSelectMaxHeight,
                    )
                    GlassIconButton(onClick = onEnterFullscreen) {
                        Icon(Icons.Default.Fullscreen, stringResource(R.string.audio_fullscreen), tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoTextureSurface(
    videoSize: Pair<Int, Int>,
    onAttach: (TextureView) -> Unit,
    onDetach: (TextureView) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ratio = videoSize.takeIf { it.first > 0 && it.second > 0 }?.let { it.first.toFloat() / it.second.toFloat() }
    val latestAttach by rememberUpdatedState(onAttach)
    val latestDetach by rememberUpdatedState(onDetach)
    var viewRef by remember { mutableStateOf<TextureView?>(null) }
    DisposableEffect(viewRef) {
        val current = viewRef
        if (current != null) latestAttach(current)
        onDispose { if (current != null) latestDetach(current) }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx -> TextureView(ctx).also { viewRef = it } },
            modifier = if (ratio != null) Modifier.fillMaxSize().aspectRatio(ratio) else Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun VideoQualityButton(
    videoMaxHeight: Int,
    availableVideoHeights: List<Int>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectMaxHeight: (Int) -> Unit,
) {
    val options = remember(availableVideoHeights, videoMaxHeight) {
        val heights = (availableVideoHeights.ifEmpty { DEFAULT_VIDEO_HEIGHTS } + listOfNotNull(videoMaxHeight.takeIf { it > 0 }))
            .distinct()
            .sortedDescending()
        listOf(0) + heights
    }
    val label = if (videoMaxHeight <= 0) {
        stringResource(R.string.audio_quality_auto)
    } else {
        stringResource(R.string.audio_quality_p, videoMaxHeight)
    }
    Box {
        GlassPill(
            onClick = { onExpandedChange(true) },
            contentColor = Color.White,
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Default.HighQuality, stringResource(R.string.audio_quality), Modifier.size(16.dp), tint = Color.White)
                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
        YomuDropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            options.forEach { height ->
                val text = if (height <= 0) {
                    stringResource(R.string.audio_quality_auto)
                } else {
                    stringResource(R.string.audio_quality_p, height)
                }
                YomuMenuItem(
                    text = text,
                    selected = height == videoMaxHeight,
                    onClick = {
                        onExpandedChange(false)
                        onSelectMaxHeight(height)
                    },
                )
            }
        }
    }
}

@Composable
private fun FullscreenVideoDialog(
    title: String,
    s: PlayerSnapshot?,
    span: ChapterSpan,
    playing: Boolean,
    videoSize: Pair<Int, Int>,
    firstFrameRendered: Boolean,
    cover: File?,
    videoMaxHeight: Int,
    availableVideoHeights: List<Int>,
    hasChapterNavigation: Boolean,
    skipBackSec: Int,
    skipForwardSec: Int,
    onAttachVideoView: (TextureView) -> Unit,
    onDetachVideoView: (TextureView) -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onBackSkip: () -> Unit,
    onForwardSkip: () -> Unit,
    onSelectMaxHeight: (Int) -> Unit,
    onOpenSpeed: () -> Unit,
    onDismiss: () -> Unit,
) {
    GlassDialogWindow(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val context = LocalContext.current
        val view = LocalView.current
        val dialogWindow: Window? = (view.parent as? DialogWindowProvider)?.window
        val hideCovers = LocalHideCovers.current
        var controlsVisible by remember { mutableStateOf(true) }
        var qualityExpanded by remember { mutableStateOf(false) }
        var seekFeedback by remember { mutableStateOf<Long?>(null) }
        var seekFeedbackTick by remember { mutableIntStateOf(0) }
        val latestPlaying by rememberUpdatedState(playing)
        val latestSeekBy by rememberUpdatedState(onSeekBy)
        val latestToggleControls by rememberUpdatedState({ controlsVisible = !controlsVisible })

        DisposableEffect(context, dialogWindow) {
            val activity = context.findActivity()
            val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            val activityWindow = activity?.window
            val activityController = activityWindow?.let { WindowCompat.getInsetsController(it, it.decorView) }
            val dialogController = dialogWindow?.let { WindowCompat.getInsetsController(it, view) }
            listOfNotNull(activityController, dialogController).forEach { controller ->
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                listOfNotNull(activityController, dialogController).forEach { controller ->
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
                activity?.requestedOrientation = prevOrientation
            }
        }
        LaunchedEffect(controlsVisible, playing, qualityExpanded) {
            if (controlsVisible && playing && !qualityExpanded) {
                delay(VIDEO_CONTROLS_TIMEOUT_MS)
                if (latestPlaying && !qualityExpanded) controlsVisible = false
            }
        }
        LaunchedEffect(seekFeedbackTick) {
            if (seekFeedbackTick > 0) {
                delay(VIDEO_SEEK_FEEDBACK_MS)
                seekFeedback = null
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            VideoTextureSurface(
                videoSize = videoSize,
                onAttach = onAttachVideoView,
                onDetach = onDetachVideoView,
                modifier = Modifier.fillMaxSize(),
            )
            if (!firstFrameRendered) {
                if (cover != null && !hideCovers) {
                    AsyncImage(
                        model = cover,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (s == null || s.isBuffering || s.playWhenReady) {
                    ExpressiveLoadingIndicator(modifier = Modifier.size(36.dp))
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { latestToggleControls() },
                            onDoubleTap = { offset ->
                                val delta = if (offset.x < size.width / 2f) -VIDEO_DOUBLE_TAP_SEEK_MS else VIDEO_DOUBLE_TAP_SEEK_MS
                                latestSeekBy(delta)
                                seekFeedback = delta
                                seekFeedbackTick++
                            },
                        )
                    },
            )
            AnimatedVisibility(
                visible = seekFeedback != null,
                enter = fadeIn(motionSpec(tween(140))),
                exit = fadeOut(motionSpec(tween(180))),
                modifier = Modifier
                    .align(if ((seekFeedback ?: 0L) < 0L) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 36.dp),
            ) {
                val delta = seekFeedback ?: 0L
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = stringResource(if (delta < 0L) R.string.audio_seek_back_10s else R.string.audio_seek_forward_10s),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            AnimatedVisibility(
                visible = controlsVisible || !playing,
                enter = fadeIn(motionSpec(tween(180))),
                exit = fadeOut(motionSpec(tween(220))),
                modifier = Modifier.fillMaxSize(),
            ) {
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.34f))) {
                        Row(
                            Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .topBarRow(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GlassIconButton(onClick = onDismiss) {
                                Icon(Icons.Default.FullscreenExit, stringResource(R.string.audio_fullscreen_exit), tint = Color.White)
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            VideoQualityButton(
                                videoMaxHeight = videoMaxHeight,
                                availableVideoHeights = availableVideoHeights,
                                expanded = qualityExpanded,
                                onExpandedChange = { qualityExpanded = it },
                                onSelectMaxHeight = onSelectMaxHeight,
                            )
                            GlassPill(
                                onClick = onOpenSpeed,
                                contentColor = Color.White,
                                modifier = Modifier.heightIn(min = Dimens.touch),
                            ) {
                                Text(
                                    speedLabel(s?.speed ?: 1f),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                )
                            }
                        }
                        Row(
                            Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            SkipButton(skipBackSec, forward = false, enabled = s != null, onClick = onBackSkip)
                            PlaybackButton(s, compact = false, onClick = onTogglePlay)
                            SkipButton(skipForwardSec, forward = true, enabled = s != null, onClick = onForwardSkip)
                        }
                        Column(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            AudioTimeline(s, span, onSeek = onSeekTo)
                            if (hasChapterNavigation) {
                                Row(
                                    Modifier.fillMaxWidth().padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val prevMotion = app.yomu.core.ui.components.rememberActionMotion()
                                    val nextMotion = app.yomu.core.ui.components.rememberActionMotion()
                                    GlassIconButton(onClick = { prevMotion.play(); onPrevious() }, enabled = s != null) {
                                        Icon(
                                            Icons.Default.SkipPrevious,
                                            stringResource(R.string.audio_previous),
                                            tint = Color.White,
                                            modifier = Modifier.graphicsLayer { translationX = (-3).dp.toPx() * prevMotion.progress },
                                        )
                                    }
                                    GlassIconButton(onClick = { nextMotion.play(); onNext() }, enabled = s != null) {
                                        Icon(
                                            Icons.Default.SkipNext,
                                            stringResource(R.string.audio_next),
                                            tint = Color.White,
                                            modifier = Modifier.graphicsLayer { translationX = 3.dp.toPx() * nextMotion.progress },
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
}

@Composable
internal fun sleepTimerStatus(s: PlayerSnapshot?): String? = rememberSleepTimer(s)?.label

private data class SleepTimer(val label: String, val fraction: Float)

@Composable
private fun rememberSleepTimer(s: PlayerSnapshot?): SleepTimer? {
    if (s == null) return null
    if (s.sleepEndOfChapter) return SleepTimer(stringResource(R.string.audio_sleep_chapter), 0f)
    val deadline = s.sleepAt
    if (deadline <= 0) return null

    var remaining by remember(deadline) { mutableLongStateOf(deadline - System.currentTimeMillis()) }
    LaunchedEffect(deadline) {
        remaining = deadline - System.currentTimeMillis()
        while (remaining > 0) {
            // The service's timer also runs while playback is paused, when positions stop updating.
            delay((remaining - 1) % 60_000L + 1)
            remaining = deadline - System.currentTimeMillis()
        }
    }
    if (remaining <= 0) return null
    return SleepTimer(
        stringResource(R.string.audio_sleep_left, ((remaining - 1) / 60_000L + 1).toInt()),
        PlayerMath.sleepFraction(remaining, s.sleepDurationMs),
    )
}

private fun needsSignIn(message: String): Boolean =
    message.contains("sign in", ignoreCase = true) ||
        message.contains("login", ignoreCase = true) ||
        message.contains("войти", ignoreCase = true) ||
        message.contains("войдите", ignoreCase = true) ||
        message.contains("confirm you", ignoreCase = true) ||
        message.contains("подтвердите", ignoreCase = true) ||
        message.contains("not a bot", ignoreCase = true) ||
        message.contains("не бот", ignoreCase = true)

private fun speedLabel(speed: Float): String {
    val rounded = Math.round(speed * 100) / 100f
    return String.format(Locale.ROOT, if (Math.round(rounded * 100) % 10 == 0) "%.1f×" else "%.2f×", rounded)
}

/** "3 h 05 min" style length for the time left. */
@Composable
private fun duration(ms: Long): String {
    val minutes = (ms + 59_999) / 60_000
    val h = (minutes / 60).toInt()
    val m = (minutes % 60).toInt()
    return if (h > 0) stringResource(R.string.audio_hours_minutes, h, m) else stringResource(R.string.audio_sleep_minutes, m)
}

internal fun time(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = total % 3600 / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%d:%02d", m, s)
}
