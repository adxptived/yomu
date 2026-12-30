package app.yomu.feature.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.AnimatedCountLabel
import app.yomu.core.ui.components.AudioWaveIcon
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.MotionContent
import app.yomu.core.ui.components.PlayPauseMorphIcon
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.YomuFab
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.rememberActionMotion
import app.yomu.core.ui.components.rememberHaptic
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Floating transport for an active reading queue, with a compact alternative that leaves the page visible. */
@Composable
fun TtsMiniPlayerOverlay(
    playing: Boolean,
    collapsed: Boolean,
    chapterTitle: String,
    progress: Pair<Int, Int>,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onSettings: () -> Unit,
    speed: Float,
    onSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier,
    sleepRemainingMs: Long? = null,
    onSleepAddFive: (() -> Unit)? = null,
    onSleepOff: (() -> Unit)? = null,
    onPickSentence: (() -> Unit)? = null,
) {
    val reduce = LocalReduceMotion.current
    val haptic = rememberHaptic()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val latestExpand by rememberUpdatedState(onExpand)
    val latestCollapse by rememberUpdatedState(onCollapse)
    val latestSettings by rememberUpdatedState(onSettings)

    if (collapsed) {
        val upThresholdPx = with(density) { 36.dp.toPx() }
        val ttsLabel = stringResource(R.string.reader_tts)
        YomuFab(
            text = ttsLabel,
            icon = Icons.Default.Headphones,
            onClick = onExpand,
            expanded = false,
            modifier = modifier
                .padding(12.dp)
                .pointerInput(Unit) {
                    var dragY = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragY = 0f },
                        onDragCancel = { dragY = 0f },
                        onDragEnd = {
                            if (dragY < -upThresholdPx) {
                                haptic.perform()
                                latestExpand()
                            }
                            dragY = 0f
                        },
                    ) { change, dragAmount ->
                        dragY += dragAmount
                        if (dragY < -12f) change.consume()
                    }
                },
            iconContent = {
                MotionContent(targetState = playing, label = "tts-fab-icon") { isPlaying ->
                    if (isPlaying) {
                        AudioWaveIcon(active = true, contentDescription = ttsLabel)
                    } else {
                        Icon(
                            Icons.Default.Headphones,
                            contentDescription = ttsLabel,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
        )
        return
    }
    val dragOffset = remember { Animatable(0f) }
    var isDraggingY by remember { mutableStateOf(false) }
    var draggingY by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val swipeThresholdPx = with(density) { 48.dp.toPx() }
    fun springBack(fromY: Float) {
        settleJob?.cancel()
        settleJob = scope.launch {
            dragOffset.snapTo(fromY)
            isDraggingY = false
            if (reduce) dragOffset.snapTo(0f) else dragOffset.animateTo(0f, YomuMotion.fastSpatialSpring())
        }
    }
    Surface(
        modifier
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .pointerInput(Unit) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var axis = 0
                    var startDragY = 0f
                    var anchorY = 0f
                    var thresholdHit = false
                    var completed = false
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (axis == 2) {
                                    change.consume()
                                    val vy = tracker.calculateVelocity().y
                                    val rawY = change.position.y - down.position.y
                                    val startY = draggingY
                                    val collapsing = (rawY > swipeThresholdPx && vy >= -250f) || (vy > 550f && rawY > slop)
                                    val openingSettings = (rawY < -swipeThresholdPx && vy <= 250f) || (vy < -550f && rawY < -slop)
                                    when {
                                        collapsing -> {
                                            haptic.perform()
                                            latestCollapse()
                                        }
                                        openingSettings -> {
                                            haptic.perform()
                                            latestSettings()
                                            springBack(startY)
                                        }
                                        else -> springBack(startY)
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
                                        startDragY = dragOffset.value
                                        anchorY = change.position.y
                                        draggingY = startDragY
                                        isDraggingY = true
                                    } else {
                                        break
                                    }
                                }
                            }
                            if (axis == 2) {
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                val rawY = change.position.y - down.position.y
                                val candidateY = startDragY + (change.position.y - anchorY) * 0.55f
                                draggingY = candidateY.coerceIn(-swipeThresholdPx, swipeThresholdPx)
                                val past = rawY > swipeThresholdPx || rawY < -swipeThresholdPx
                                if (past && !thresholdHit) {
                                    thresholdHit = true
                                    haptic.tick()
                                } else if (!past) {
                                    thresholdHit = false
                                }
                            }
                        }
                    } finally {
                        if (!completed && isDraggingY) springBack(draggingY)
                    }
                }
            }
            .graphicsLayer {
                val y = if (isDraggingY) draggingY else dragOffset.value
                translationY = y
                alpha = if (y > 0f) (1f - (y / (swipeThresholdPx * 2f)).coerceIn(0f, 0.7f)) else 1f
            },
        shape = MaterialTheme.shapes.extraLarge,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 0.dp,
    ) {
        Column(Modifier.glassFinish(GlassFinishRole.Dock, MaterialTheme.shapes.extraLarge, GlassBackdrop.AlreadyBlurred).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(chapterTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (progress.second > 0) {
                        AnimatedCountLabel(
                            count = progress.first,
                            formatted = stringResource(R.string.tts_sentence_progress, progress.first, progress.second),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                if (onPickSentence != null) {
                    GlassIconButton(onClick = onPickSentence) {
                        Icon(Icons.Default.TouchApp, stringResource(R.string.tts_pick_sentence))
                    }
                }
                GlassIconButton(onClick = onSettings) { Icon(Icons.Default.Headphones, stringResource(R.string.reader_tts)) }
                GlassIconButton(onClick = onCollapse) { Icon(Icons.Default.UnfoldLess, stringResource(R.string.tts_collapse)) }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                    YomuFilterChip(selected = speed == value, onClick = { onSpeed(value) }, label = { Text("${value}x") })
                }
                if (sleepRemainingMs != null && sleepRemainingMs > 0L) {
                    val mins = ((sleepRemainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                    YomuFilterChip(
                        selected = true,
                        onClick = { onSleepOff?.invoke() },
                        label = { Text(stringResource(app.yomu.core.ui.R.string.tts_sleep_chip, mins)) },
                    )
                    if (onSleepAddFive != null) {
                        YomuFilterChip(
                            selected = false,
                            onClick = onSleepAddFive,
                            label = { Text(stringResource(app.yomu.core.ui.R.string.tts_sleep_plus5)) },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                val prevMotion = rememberActionMotion()
                val nextMotion = rememberActionMotion()
                GlassIconButton(onClick = { prevMotion.play(); onPrevious() }, enabled = progress.first > 1) {
                    Icon(
                        Icons.Default.SkipPrevious,
                        stringResource(R.string.tts_previous_sentence),
                        Modifier.graphicsLayer { translationX = (-3).dp.toPx() * prevMotion.progress },
                    )
                }
                GlassIconButton(onClick = onPlayPause) {
                    PlayPauseMorphIcon(
                        playing = playing,
                        contentDescription = stringResource(if (playing) R.string.tts_pause else R.string.tts_play),
                    )
                }
                GlassIconButton(onClick = { nextMotion.play(); onNext() }, enabled = progress.first in 1 until progress.second) {
                    Icon(
                        Icons.Default.SkipNext,
                        stringResource(R.string.tts_next_sentence),
                        Modifier.graphicsLayer { translationX = 3.dp.toPx() * nextMotion.progress },
                    )
                }
                GlassIconButton(onClick = onStop) { Icon(Icons.Default.Stop, stringResource(R.string.tts_stop)) }
            }
        }
    }
}
