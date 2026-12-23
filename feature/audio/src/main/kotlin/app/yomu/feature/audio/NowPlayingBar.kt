package app.yomu.feature.audio

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.AudioWaveIcon
import app.yomu.core.ui.components.GlassIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.ExpressiveSlider
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.LocalCoverAccentEnabled
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.coverPlaceholderColor
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.rememberCoverColor
import app.yomu.core.ui.components.rememberHaptic
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The mini player above the navigation bar while an audiobook is loaded: cover, title, chapter, play/pause, stop and
 * a progress line that can be scrubbed horizontally. Vertical swipes open the full player (up) or close playback (down).
 */
@Composable
fun NowPlayingBar(
    state: PlayerSnapshot,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onStop: () -> Unit,
    onSeek: (Long) -> Unit,
    onSwipeUp: () -> Unit = onOpen,
    onSwipeDown: () -> Unit = onStop,
    modifier: Modifier = Modifier,
) {
    val artwork = remember(state.artworkUri) {
        state.artworkUri?.let { Uri.parse(it).path }?.takeIf { it.isNotBlank() }?.let(::File)
    }
    val tint = rememberCoverColor(artwork) ?: coverPlaceholderColor(state.bookTitle)
    val useCoverAccent = LocalCoverAccentEnabled.current
    val duration = state.durationMs
    val span = ChapterSpan(0, duration)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var scrub by remember(state.bookId, state.track, duration) { mutableStateOf<Float?>(null) }
    val fraction = scrub ?: span.progress(state.positionMs)
    val seekLabel = stringResource(R.string.audio_seek)
    val position = stringResource(R.string.audio_seek_position, time(span.positionAt(fraction)), time(duration))
    val ink = MaterialTheme.colorScheme.onSurface
    val secondary = sleepTimerStatus(state) ?: state.trackTitle.takeIf {
        it.isNotBlank() && !it.equals(state.bookTitle, ignoreCase = true)
    } ?: if (duration > 0) position else stringResource(R.string.audio_open_player)

    val settleY = remember { Animatable(0f) }
    var isDraggingY by remember { mutableStateOf(false) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var dismissing by remember(state.bookId) { mutableStateOf(false) }
    var barHeightPx by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val reduce = LocalReduceMotion.current
    val density = LocalDensity.current
    val latestSwipeUp by rememberUpdatedState(onSwipeUp)
    val latestSwipeDown by rememberUpdatedState(onSwipeDown)
    val latestSeek by rememberUpdatedState(onSeek)
    val latestDuration by rememberUpdatedState(duration)
    val latestRtl by rememberUpdatedState(rtl)
    val upThresholdPx = with(density) { 44.dp.toPx() }
    val downThresholdPx = with(density) { 44.dp.toPx() }
    val maxUpPx = with(density) { 72.dp.toPx() }
    val minDismissPx = with(density) { 76.dp.toPx() }
    val maxDismissPx = with(density) { 108.dp.toPx() }

    LaunchedEffect(state.bookId) {
        dismissing = false
        isDraggingY = false
        settleJob?.cancel()
        settleY.snapTo(0f)
    }

    fun dismissDistancePx(): Float =
        (barHeightPx.takeIf { it > 0 }?.toFloat() ?: maxDismissPx).coerceIn(minDismissPx, maxDismissPx)

    fun springBack(fromY: Float) {
        settleJob?.cancel()
        settleJob = scope.launch {
            settleY.snapTo(fromY)
            isDraggingY = false
            if (reduce) settleY.snapTo(0f) else settleY.animateTo(0f, YomuMotion.fastSpatialSpring())
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .onSizeChanged { barHeightPx = it.height }
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .pointerInput(state.bookId) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (dismissing) return@awaitEachGesture
                    var axis = 0
                    var dragStartOffset = 0f
                    var dragAnchorY = 0f
                    var thresholdHit = false
                    var completed = false
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    try {
                        while (true) {
                            if (dismissing) break
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (axis == 2) {
                                    change.consume()
                                    val vy = tracker.calculateVelocity().y
                                    val rawY = change.position.y - down.position.y
                                    val startY = draggingOffsetY
                                    val dismissDist = dismissDistancePx()
                                    val swipedUp = (rawY < -upThresholdPx && vy <= 250f) || (vy < -550f && rawY < -slop)
                                    val swipedDown = (rawY > downThresholdPx && vy >= -250f) || (vy > 550f && rawY > slop)
                                    when {
                                        swipedUp -> {
                                            haptic.perform()
                                            latestSwipeUp()
                                            springBack(startY)
                                        }
                                        swipedDown -> {
                                            haptic.perform()
                                            dismissing = true
                                            settleJob?.cancel()
                                            val rem = ((dismissDist - startY) / dismissDist).coerceIn(0f, 1f)
                                            val rawDur = (rem * 165f).roundToInt().coerceIn(50, 165)
                                            val dur = if (vy > 1_000f) rawDur.coerceAtMost(110) else rawDur
                                            settleJob = scope.launch {
                                                settleY.snapTo(startY)
                                                isDraggingY = false
                                                if (!reduce && rem > 0.01f) {
                                                    settleY.animateTo(dismissDist, tween(dur, easing = GlassEase))
                                                } else {
                                                    settleY.snapTo(dismissDist)
                                                }
                                                latestSwipeDown()
                                            }
                                        }
                                        else -> springBack(startY)
                                    }
                                    completed = true
                                } else if (axis == 1) {
                                    change.consume()
                                    val target = scrub
                                    scrub = null
                                    if (target != null && latestDuration > 0) {
                                        latestSeek(ChapterSpan(0, latestDuration).positionAt(target))
                                    }
                                    completed = true
                                }
                                break
                            }
                            if (axis == 0) {
                                val dx = change.position.x - down.position.x
                                val dy = change.position.y - down.position.y
                                if (abs(dx) >= slop || abs(dy) >= slop) {
                                    if (abs(dy) >= abs(dx)) {
                                        axis = 2
                                        settleJob?.cancel()
                                        dragStartOffset = settleY.value
                                        dragAnchorY = change.position.y
                                        draggingOffsetY = dragStartOffset
                                        isDraggingY = true
                                    } else if (latestDuration > 0) {
                                        axis = 1
                                    } else {
                                        break
                                    }
                                }
                            }
                            if (axis == 2) {
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                val dismissDist = dismissDistancePx()
                                val candidateY = dragStartOffset + (change.position.y - dragAnchorY)
                                draggingOffsetY = if (candidateY < 0f) {
                                    -((-candidateY).coerceAtMost(maxUpPx) * 0.65f)
                                } else {
                                    candidateY.coerceAtMost(dismissDist)
                                }
                                val rawY = change.position.y - down.position.y
                                val past = rawY < -upThresholdPx || rawY > downThresholdPx
                                if (past && !thresholdHit) {
                                    thresholdHit = true
                                    haptic.tick()
                                } else if (!past) {
                                    thresholdHit = false
                                }
                            } else if (axis == 1) {
                                change.consume()
                                val x = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                                scrub = if (latestRtl) 1f - x else x
                            }
                        }
                    } finally {
                        if (!completed) {
                            scrub = null
                            if (isDraggingY && !dismissing) springBack(draggingOffsetY)
                        }
                    }
                }
            },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val y = if (isDraggingY) draggingOffsetY else settleY.value
                    translationY = y
                    if (y > 0f) {
                        val dismissDist = dismissDistancePx()
                        val f = (y / dismissDist).coerceIn(0f, 1f)
                        alpha = (1f - f).coerceIn(0f, 1f)
                        val s = 1f - f * 0.06f
                        scaleX = s
                        scaleY = s
                    } else if (y < 0f) {
                        val f = (-y / (maxUpPx * 0.65f)).coerceIn(0f, 1f)
                        val s = 1f + f * 0.025f
                        scaleX = s
                        scaleY = s
                    }
                }
                .glassFinish(GlassFinishRole.Dock, RoundedCornerShape(20.dp), GlassBackdrop.AlreadyBlurred)
                .then(if (useCoverAccent) Modifier.background(tint.copy(alpha = 0.17f)) else Modifier)
                .drawBehind {
                    val width = size.width * fraction
                    drawRect(ink.copy(alpha = 0.075f), Offset(if (rtl) size.width - width else 0f, 0f), Size(width, size.height))
                },
        ) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp)
                    .size(width = 28.dp, height = 3.dp)
                    .clip(CircleShape)
                    .background(ink.copy(alpha = 0.22f)),
            )
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            enabled = !dismissing, role = Role.Button, onClickLabel = stringResource(R.string.audio_open_player), onClick = onOpen,
                        )
                        .padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoverImage(artwork, state.bookTitle, Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)), aspect = 1f)
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (state.playWhenReady && !state.isBuffering) {
                                AudioWaveIcon(active = true, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                state.bookTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            if (scrub == null) secondary else position, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                GlassIconButton(onClick = onStop, enabled = !dismissing) { Icon(ActionIcons.Close, stringResource(R.string.audio_stop), Modifier.size(21.dp)) }
                PlaybackButton(state, compact = true, onClick = onToggle, enabled = !dismissing)
            }
            if (duration > 0) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp)
                        .height(if (scrub != null) 4.dp else 2.dp).background(ink.copy(alpha = 0.18f), CircleShape)
                        .semantics {
                            contentDescription = seekLabel
                            stateDescription = position
                            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                            setProgress { onSeek(span.positionAt(it)); true }
                        },
                ) {
                    Box(Modifier.fillMaxWidth(fraction).height(if (scrub != null) 4.dp else 2.dp).background(ink, CircleShape))
                }
            }
        }
    }
}

@Composable
internal fun AudioTimeline(state: PlayerSnapshot?, span: ChapterSpan, onSeek: (Long) -> Unit) {
    val length = span.lengthMs
    val position = state?.positionMs ?: 0L
    var drag by remember(state?.bookId, state?.track, span) { mutableStateOf<Float?>(null) }
    val interaction = remember { MutableInteractionSource() }
    LaunchedEffect(interaction) {
        interaction.interactions.collect { if (it is DragInteraction.Cancel) drag = null }
    }
    val value = drag ?: span.progress(position)
    val elapsed = ((drag?.let(span::positionAt) ?: position) - span.startMs).coerceIn(0L, if (length > 0) length else Long.MAX_VALUE)
    val label = stringResource(R.string.audio_seek)
    val description = if (length > 0) stringResource(R.string.audio_seek_position, time(elapsed), time(length)) else time(elapsed)
    val style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    ExpressiveSlider(
        value = value,
        onValueChange = { drag = it },
        onValueChangeFinished = {
            val target = drag
            drag = null
            if (length > 0 && target != null) onSeek(span.positionAt(target))
        },
        interactionSource = interaction,
        enabled = length > 0,
        valueRange = 0f..1f,
        valueLabel = { description },
        showValueBadge = false,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        compact = true,
    )
    Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(time(elapsed), style = style)
        if (length > 0) Text("−${time(length - elapsed)}", style = style)
    }
}
