package app.yomu.feature.audio

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.yomu.core.common.Files
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.CoverTheme
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.LocalCoverAccentEnabled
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
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.coverPlaceholderColor
import app.yomu.core.ui.components.glassAccent
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassPress
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberCoverColor
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.theme.Dimens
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import java.io.File
import java.util.Locale
import app.yomu.core.ui.R as CoreR

private val SPEEDS = listOf(0.75f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)
private const val SPEED_STEP = 0.05f
private val SLEEP_MINUTES = listOf(5, 10, 15, 30, 45, 60, 90)
private const val SLEEP_EXTRA_MIN = 5
private const val MAX_SLEEP_MIN = 24 * 60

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
    val coverActions = listOfNotNull(
        RadialAction(Icons.Default.Fullscreen, fullCoverLabel, shortLabel = fullCoverShort) { coverViewer = true },
        offline?.let { RadialAction(Icons.Outlined.Download, offlineLabel, shortLabel = offlineLabel) { sheet = "offline" } },
        RadialAction(Icons.Default.BookmarkAdd, bookmarkLabel, shortLabel = bookmarkShort) { addBookmark() },
        RadialAction(Icons.AutoMirrored.Filled.FormatListBulleted, chaptersLabel, shortLabel = chaptersShort) { sheet = "chapters" },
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
    val tint = rememberCoverColor(cover) ?: book?.title?.let(::coverPlaceholderColor)
    CoverTheme(tint) {
        val dismissOffset = remember { Animatable(0f) }
        val dismissScope = rememberCoroutineScope()
        val haptic = rememberHaptic()
        val reduce = LocalReduceMotion.current
        val dismissThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }
        val latestOnBack by rememberUpdatedState(onBack)

        val useCoverAccent = LocalCoverAccentEnabled.current
        val backdropAccent = if (useCoverAccent) (tint ?: MaterialTheme.colorScheme.primary) else MaterialTheme.colorScheme.primary
        val backdropWeight = if (useCoverAccent) 0.44f else 0.22f

        Scaffold(
            modifier = Modifier
                .radialHost(wheel)
                .graphicsLayer { translationY = dismissOffset.value }
                .background(
                    Brush.verticalGradient(
                        listOf(
                            lerp(MaterialTheme.colorScheme.background, backdropAccent, backdropWeight),
                            MaterialTheme.colorScheme.background,
                        ),
                    ),
                ),
            containerColor = Color.Transparent,
            topBar = {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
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
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(onClick = onBack) {
                        Icon(Icons.Default.KeyboardArrowDown, stringResource(CoreR.string.back), Modifier.size(28.dp))
                    }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            book?.title.orEmpty(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            book?.authorsText?.takeIf { it.isNotBlank() } ?: stringResource(R.string.audio_playing_from, originLabel(origin) ?: stringResource(R.string.audio_local_files)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    GlassIconButton(onClick = addBookmark, enabled = player != null) {
                        Icon(Icons.Default.BookmarkAdd, stringResource(R.string.audio_bookmark_add))
                    }
                    Box {
                        GlassIconButton(onClick = { more = true }, enabled = player != null) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.audio_more))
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
                            YomuMenuItem(
                                text = stringResource(R.string.audio_chapters),
                                icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                                onClick = { more = false; sheet = "chapters" },
                            )
                            YomuMenuItem(
                                text = stringResource(R.string.audio_skip_intervals),
                                icon = Icons.Default.Tune,
                                onClick = { more = false; sheet = "skip" },
                            )
                            YomuMenuItem(
                                text = stringResource(R.string.audio_metadata),
                                icon = Icons.Default.Edit,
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
                                    icon = Icons.Outlined.Download,
                                    onClick = { more = false; sheet = "offline" },
                                )
                            }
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
            BoxWithConstraints(Modifier.padding(padding).fillMaxSize()) {
                val wide = maxWidth >= 560.dp && maxWidth > maxHeight
                val chapterIndex = s?.let { AudioPositions.current(chapters, it.track, it.positionMs) } ?: -1
                val chapterTitle = chapters.getOrNull(chapterIndex)?.title ?: s?.trackTitle.orEmpty()
                val controls: @Composable () -> Unit = {
                    PlayerControls(
                        viewModel = viewModel,
                        s = s,
                        settings = settings,
                        chapters = chapters,
                        chapterIndex = chapterIndex,
                        chapterTitle = chapterTitle.takeUnless { it.equals(book?.title, ignoreCase = true) }.orEmpty(),
                        output = output,
                        linkedEdition = linkedEdition,
                        onOpenLinked = onOpenLinked,
                        onSheet = { sheet = it },
                        onYouTubeSignIn = onYouTubeSignIn,
                    )
                }
                val artwork: @Composable (Modifier) -> Unit = { modifier ->
                    PlayerCover(
                        model = cover,
                        title = book?.title.orEmpty(),
                        playing = playing,
                        modifier = modifier,
                        onOpen = { coverViewer = true },
                        onLongPress = {
                            haptic.perform()
                            wheel.open(coverActions, book?.title)
                        },
                    )
                }
                if (wide) {
                    val side = minOf(maxWidth * 0.38f, maxHeight * 0.82f)
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        artwork(Modifier.size(side))
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                            controls()
                        }
                    }
                } else {
                    val side = minOf(maxWidth - 48.dp, (maxHeight - 330.dp).coerceAtLeast(136.dp), maxHeight * 0.44f)
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(Modifier.height(6.dp))
                        artwork(Modifier.size(side))
                        Spacer(Modifier.height(18.dp))
                        controls()
                        BelowFoldSections(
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
                            Icon(Icons.Default.Remove, stringResource(R.string.audio_speed_down))
                        }
                        Text(speedLabel(current), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                        GlassIconButton(
                            onClick = { viewModel.setSpeed(current + SPEED_STEP) },
                            enabled = current < AudioSettings.MAX_SPEED - 0.001f,
                        ) {
                            Icon(Icons.Default.Add, stringResource(R.string.audio_speed_up))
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
                SheetTitle(stringResource(R.string.audio_metadata))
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
    }
}

/** Show uncropped artwork with an ambient blurred edge-fill frame; tap to zoom or hold for the action wheel. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerCover(
    model: File?,
    title: String,
    playing: Boolean,
    modifier: Modifier,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
) {
    val pulse by animateFloatAsState(
        if (playing) 1f else 0.96f,
        motionSpec(tween(260, easing = GlassEase)),
        label = "cover-playback",
    )
    val hideCovers = LocalHideCovers.current
    val artworkShape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
            .shadow(24.dp, artworkShape)
            .clip(artworkShape)
            .combinedClickable(
                onClick = onOpen,
                onLongClick = onLongPress,
            ),
    ) {
        if (model != null && !hideCovers) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(28.dp) else Modifier.alpha(0.45f)),
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
            AsyncImage(
                model = model,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            CoverImage(null, title, Modifier.fillMaxSize(), aspect = 1f)
        }
        val label = stringResource(R.string.audio_full_cover)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onOpen)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Fullscreen, null, Modifier.size(18.dp)) }
            }
        }
    }
}

/** The whole artwork, uncropped and zoomable: for covers whose interesting part is not in the middle. */
@Composable
private fun CoverViewerDialog(model: File?, title: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (model != null) {
                ZoomableAsyncImage(
                    model = model,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                CoverImage(null, title, Modifier.fillMaxSize())
            }
            GlassIconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
                Icon(Icons.Default.Close, stringResource(CoreR.string.close), tint = Color.White)
            }
        }
    }
}

@Composable
private fun PlayerControls(
    viewModel: AudioPlayerViewModel,
    s: PlayerSnapshot?,
    settings: AudioSettings,
    chapters: List<AudioNavEntry>,
    chapterIndex: Int,
    chapterTitle: String,
    output: AudioOutputState,
    linkedEdition: Long?,
    onOpenLinked: (Long) -> Unit,
    onSheet: (String) -> Unit,
    onYouTubeSignIn: (() -> Unit)?,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
        val span = PlayerMath.span(chapters, chapterIndex, s?.durationMs ?: 0)
        val progress = s?.let(viewModel::bookProgress)
        val left = s?.let(viewModel::timeLeftMs)
        val chapter = chapterTitle.ifBlank {
            when {
                chapters.size > 1 && chapterIndex >= 0 -> stringResource(R.string.audio_chapter_of, chapterIndex + 1, chapters.size)
                s != null && s.trackCount > 1 -> stringResource(R.string.audio_track_of, s.track + 1, s.trackCount)
                else -> stringResource(R.string.audio_chapters)
            }
        }
        val summary = listOfNotNull(
            progress?.let { stringResource(R.string.audio_progress_percent, (it * 100).toInt()) },
            left?.let { stringResource(R.string.audio_book_left, duration(it)) },
        ).joinToString(" · ")
        if (summary.isNotEmpty()) {
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(onClick = viewModel::previous, enabled = s != null) {
                Icon(Icons.Default.SkipPrevious, stringResource(R.string.audio_previous), Modifier.size(20.dp))
            }
            GlassPill(
                onClick = { if (chapters.isNotEmpty()) onSheet("chapters") },
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.FormatListBulleted, stringResource(R.string.audio_chapters), Modifier.size(18.dp))
                    Text(
                        chapter,
                        Modifier.weight(1f, fill = false).padding(start = 8.dp),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            GlassIconButton(onClick = viewModel::next, enabled = s != null) {
                Icon(Icons.Default.SkipNext, stringResource(R.string.audio_next), Modifier.size(20.dp))
            }
        }
        AudioTimeline(s, span, onSeek = viewModel::seekTo)
        Spacer(Modifier.height(10.dp))
        val sleepStatus = sleepTimerStatus(s)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            val speedModified = (s?.speed ?: 1f) != 1f
            GlassPill(
                onClick = { onSheet("speed") },
                selected = speedModified,
                contentColor = if (speedModified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.heightIn(min = 44.dp),
            ) {
                Text(
                    speedLabel(s?.speed ?: 1f),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            SkipButton(settings.skipBackSec, forward = false, enabled = s != null, onClick = viewModel::back)
            PlaybackButton(s, compact = false) { if (s?.error != null) viewModel.retryNow() else viewModel.playPause() }
            SkipButton(settings.skipForwardSec, forward = true, enabled = s != null, onClick = viewModel::forward)
            GlassIconButton(onClick = { onSheet("sleep") }) {
                Icon(
                    Icons.Default.Bedtime,
                    stringResource(R.string.audio_sleep),
                    Modifier.size(22.dp),
                    tint = if (sleepStatus != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        sleepStatus?.let {
            GlassPill(
                onClick = { onSheet("sleep") },
                selected = true,
                contentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 10.dp),
            ) {
                Text(it, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            }
        }
        s?.history?.lastOrNull()?.takeIf { it.isJump }?.let { e ->
            HistoryChip(e) { viewModel.jumpTo(e.fromTrack, e.fromMs) }
        }
        Spacer(Modifier.height(14.dp))
        PlayerUtilityBar(
            output = output,
            bookmarkCount = settings.bookmarks.size,
            linkedEdition = linkedEdition,
            onOpenLinked = onOpenLinked,
            onSheet = onSheet,
        )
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
                    TextButton(onClick = onYouTubeSignIn, modifier = Modifier.padding(bottom = 4.dp)) {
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
private fun PlayerUtilityBar(
    output: AudioOutputState,
    bookmarkCount: Int,
    linkedEdition: Long?,
    onOpenLinked: (Long) -> Unit,
    onSheet: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AudioOutputPill(output = output, onClick = { onSheet("output") })
        if (linkedEdition != null) {
            Spacer(Modifier.weight(1f))
            GlassPill(onClick = { onOpenLinked(linkedEdition) }) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.audio_read_edition), style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.weight(1f))
        } else {
            Spacer(Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            GlassIconButton(onClick = { onSheet("bookmarks") }) {
                BadgedBox(
                    badge = {
                        if (bookmarkCount > 0) {
                            Badge { Text(bookmarkCount.coerceAtMost(99).toString()) }
                        }
                    },
                ) {
                    Icon(Icons.Default.Bookmarks, stringResource(R.string.audio_bookmarks), Modifier.size(20.dp))
                }
            }
            GlassIconButton(onClick = { onSheet("history") }) {
                Icon(Icons.Default.History, stringResource(R.string.audio_history), Modifier.size(20.dp))
            }
            GlassIconButton(onClick = { onSheet("output") }) {
                Icon(Icons.Default.GraphicEq, stringResource(R.string.audio_sound_options), Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun BelowFoldSections(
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
            YomuCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.audio_up_next),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    GlassPill(
                        onClick = { onSheet("chapters") },
                        contentColor = MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            stringResource(R.string.audio_view_all),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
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
                Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
            if (bookmarks.isEmpty()) {
                Text(
                    stringResource(R.string.audio_bookmarks_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = Dimens.l, end = Dimens.l, bottom = Dimens.l),
                )
            } else {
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
                    TextButton(
                        onClick = { onSheet("bookmarks") },
                        modifier = Modifier.align(Alignment.End).padding(horizontal = Dimens.s),
                    ) {
                        Text(stringResource(R.string.audio_view_all))
                    }
                }
            }
        }

        YomuCard(Modifier.fillMaxWidth()) {
            SheetSectionHeader(stringResource(R.string.audio_details_section), Modifier.padding(top = Dimens.s))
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
                        icon = Icons.Outlined.Download,
                        onClick = { onSheet("offline") },
                    )
                }
                SheetRowDivider()
                PreferenceItem(
                    title = stringResource(R.string.audio_skip_intervals),
                    icon = Icons.Default.Tune,
                    onClick = { onSheet("skip") },
                )
            }
        }
    }
}

@Composable
internal fun PlaybackButton(s: PlayerSnapshot?, compact: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val iconSize = if (compact) 26.dp else 36.dp
    val interaction = remember { MutableInteractionSource() }
    val drawGlyph: @Composable () -> Unit = {
        when {
            !compact && s?.error != null -> Icon(Icons.Default.Replay, stringResource(R.string.audio_retry_now), Modifier.size(iconSize))
            s == null || s.isBuffering && s.playWhenReady -> {
                val label = stringResource(if (s == null) R.string.audio_reconnecting else R.string.audio_pause)
                CircularProgressIndicator(
                    Modifier.size(if (compact) 22.dp else 28.dp).semantics { contentDescription = label },
                    strokeWidth = 2.5.dp,
                    color = LocalContentColor.current,
                )
            }
            s.playWhenReady -> Icon(Icons.Default.Pause, stringResource(R.string.audio_pause), Modifier.size(iconSize))
            else -> Icon(Icons.Default.PlayArrow, stringResource(R.string.audio_play), Modifier.size(iconSize))
        }
    }
    if (compact) {
        IconButton(
            onClick = onClick,
            enabled = s != null && enabled,
            interactionSource = interaction,
            modifier = Modifier.size(48.dp).glassPress(interaction),
            colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        ) { drawGlyph() }
    } else {
        Box(
            modifier = Modifier
                .size(72.dp)
                .glassPress(interaction)
                .glassAccent(CircleShape)
                .alpha(if (s != null && enabled) 1f else 0.5f)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    enabled = s != null && enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onPrimary) {
                drawGlyph()
            }
        }
    }
}

@Composable
private fun SkipButton(seconds: Int, forward: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(if (forward) R.string.audio_forward_n else R.string.audio_back_n, seconds)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .glassPress(interaction)
            .glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Replay, label, Modifier.size(26.dp).graphicsLayer { scaleX = if (forward) -1f else 1f })
        Text(seconds.toString(), fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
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
        GlassTextField(narrator, { narrator = it }, label = { Text(stringResource(R.string.audio_metadata_narrator)) }, modifier = Modifier.fillMaxWidth())
        GlassTextField(series, { series = it }, label = { Text(stringResource(R.string.audio_metadata_series)) }, modifier = Modifier.fillMaxWidth())
        GlassTextField(language, { language = it }, label = { Text(stringResource(R.string.audio_metadata_language)) }, modifier = Modifier.fillMaxWidth())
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
    val bg = if (current) colors.primary.copy(alpha = 0.14f) else Color.Transparent
    Row(
        Modifier
            .fillMaxWidth()
            .background(bg)
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Dimens.l, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (current) colors.primary.copy(alpha = 0.18f) else colors.onSurface.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            if (current) {
                Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp), tint = colors.primary)
            } else {
                Text(
                    (index + 1).toString(),
                    style = MaterialTheme.typography.labelMedium,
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
        if (label != null) Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
    }
}

/** "Back to 0:42:18" for the last manual jump; the full journal is in the History sheet. */
@Composable
private fun HistoryChip(e: AudioPositionEvent, onBack: () -> Unit) {
    GlassPill(onClick = onBack, modifier = Modifier.padding(top = 10.dp)) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Default.History, null, Modifier.size(16.dp))
            Text(stringResource(R.string.audio_back_to, duration(e.fromMs)), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun HistoryRow(e: AudioPositionEvent, chapters: List<AudioNavEntry>, onBack: () -> Unit) {
    val chapter = chapters.getOrNull(AudioPositions.current(chapters, e.fromTrack, e.fromMs))?.title.orEmpty()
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
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onBack)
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
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = Dimens.l, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(36.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Bookmark, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(mark.note.ifBlank { chapter }, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val where = listOf(chapter, time(mark.positionMs)).filter { it.isNotBlank() && it != mark.note }.joinToString(" · ")
            Text(where, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        GlassIconButton(onClick = onEdit) { Icon(Icons.Default.Edit, stringResource(R.string.audio_bookmark_edit)) }
        if (onDelete != null) {
            GlassIconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.audio_bookmark_delete)) }
        }
    }
}

@Composable
private fun OfflinePanel(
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
    Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            YomuFilterChip(selected = plan is AudioOfflinePlan.All, onClick = { onPlan(AudioOfflinePlan.All) }, label = { Text(stringResource(R.string.audio_offline_plan_all)) })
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
        if (active != null) LinearProgressIndicator(progress = { active.fraction }, modifier = Modifier.fillMaxWidth())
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
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) colors.primary.copy(alpha = 0.12f) else Color.Transparent)
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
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
        if (selected) {
            Icon(Icons.Default.Check, null, Modifier.size(20.dp), tint = colors.primary)
        }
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

@Composable
internal fun sleepTimerStatus(s: PlayerSnapshot?): String? {
    if (s == null) return null
    if (s.sleepEndOfChapter) return stringResource(R.string.audio_sleep_chapter)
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
    return if (remaining > 0) stringResource(R.string.audio_sleep_left, ((remaining - 1) / 60_000L + 1).toInt()) else null
}

private fun needsSignIn(message: String): Boolean =
    message.contains("sign in", ignoreCase = true) || message.contains("login", ignoreCase = true)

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
