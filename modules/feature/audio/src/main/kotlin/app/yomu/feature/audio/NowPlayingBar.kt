package app.yomu.feature.audio

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.alpha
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
import app.yomu.core.ui.components.AudioWaveIcon
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.CoverPlaceholderStyle
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.ExpressiveSlider
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassDockCapsule
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.LocalCoverAccentEnabled
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.MotionContent
import app.yomu.core.ui.components.PlayPauseMorphIcon
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.actionIconPress
import app.yomu.core.ui.components.coverPlaceholderColor
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassIndication
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.pressPulse
import app.yomu.core.ui.components.rememberCoverColor
import app.yomu.core.ui.components.rememberHaptic
import dev.chrisbanes.haze.HazeState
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
    backdrop: HazeState? = null,
    translucentFallback: Boolean = false,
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
    val secondary: String? = sleepTimerStatus(state) ?: state.trackTitle.takeIf {
        it.isNotBlank() && !it.equals(state.bookTitle, ignoreCase = true)
    } ?: if (duration > 0) position else null

    val settleY = remember { Animatable(0f) }
    var held by remember(state.bookId) { mutableStateOf(false) }
    var isDraggingY by remember { mutableStateOf(false) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var dismissing by remember(state.bookId) { mutableStateOf(false) }
    var barHeightPx by remember { mutableIntStateOf(0) }
    val glassPressure by animateFloatAsState(
        targetValue = if (held && !dismissing) 1f else 0f,
        animationSpec = motionSpec(
            spring(
                dampingRatio = if (held) 0.81f else YomuMotion.GLASS_RETURN_DAMPING,
                stiffness = if (held) YomuMotion.GLASS_FOLLOW_STIFFNESS else YomuMotion.GLASS_RETURN_STIFFNESS,
                visibilityThreshold = 0.001f,
            ),
        ),
        label = "mini-player-glass-pressure",
    )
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
        held = false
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
            .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 6.dp)
            .pointerInput(state.bookId) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (dismissing) return@awaitEachGesture
                    held = true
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
                        held = false
                        if (!completed) {
                            scrub = null
                            if (isDraggingY && !dismissing) springBack(draggingOffsetY)
                        }
                    }
                }
            },
    ) {
        val barShape = RoundedCornerShape(18.dp)
        val coverShape = RoundedCornerShape(10.dp)
        val glassBackdrop = backdrop?.let { GlassBackdrop.Capture(it) }
            ?: if (translucentFallback) GlassBackdrop.AlreadyBlurred else GlassBackdrop.Solid
        val accent = MaterialTheme.colorScheme.primary
        val playInteraction = remember { MutableInteractionSource() }
        val closeInteraction = remember { MutableInteractionSource() }
        val tintOverlay by animateColorAsState(
            targetValue = if (useCoverAccent) tint.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent,
            animationSpec = motionSpec(tween(360, easing = GlassEase)),
            label = "mini-player-tint",
        )
        val progressHeight by animateDpAsState(
            targetValue = if (scrub != null) 5.dp else 3.dp,
            animationSpec = motionSpec(tween(180, easing = GlassEase)),
            label = "mini-player-progress-height",
        )
        val animatedFraction by animateFloatAsState(
            targetValue = fraction,
            animationSpec = motionSpec(if (scrub != null || reduce) snap() else tween(260, easing = GlassEase)),
            label = "mini-player-progress",
        )
        val displayedFraction = (if (scrub != null) fraction else animatedFraction).coerceIn(0f, 1f)
        val scrubWashAlpha by animateFloatAsState(
            targetValue = if (scrub != null) 0.08f else 0f,
            animationSpec = motionSpec(tween(180, easing = GlassEase)),
            label = "mini-player-scrub-wash",
        )
        val remainingText = if (duration > 0 && secondary != position) {
            "−${time((duration - span.positionAt(fraction)).coerceAtLeast(0L))}"
        } else {
            null
        }
        val currentY = { if (isDraggingY) draggingOffsetY else settleY.value }
        val moving = isDraggingY || held || glassPressure > 0.001f || abs(settleY.value) > 0.5f
        GlassDockCapsule(
            backdrop = glassBackdrop,
            modifier = Modifier.fillMaxWidth(),
            shape = barShape,
            tintOverlay = tintOverlay,
            moving = moving,
            pressure = {
                val y = currentY()
                if (dismissing) {
                    0f
                } else if (y > downThresholdPx) {
                    val dismissDist = dismissDistancePx()
                    val detach = ((y - downThresholdPx) / (dismissDist - downThresholdPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    glassPressure * (1f - detach)
                } else {
                    glassPressure
                }
            },
            translationY = currentY,
            scaleX = {
                val y = currentY()
                val p = glassPressure
                when {
                    y > downThresholdPx -> {
                        val dismissDist = dismissDistancePx()
                        val f = ((y - downThresholdPx) / (dismissDist - downThresholdPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        1f - 0.03f * p - f * 0.05f
                    }
                    y > 0f -> {
                        val f = (y / downThresholdPx).coerceIn(0f, 1f)
                        1f - 0.025f * p - f * 0.025f
                    }
                    y < 0f -> {
                        val f = (-y / (maxUpPx * 0.65f)).coerceIn(0f, 1f)
                        1f + f * 0.025f - 0.015f * p
                    }
                    else -> 1f - 0.02f * p
                }
            },
            scaleY = {
                val y = currentY()
                val p = glassPressure
                when {
                    y > downThresholdPx -> {
                        val dismissDist = dismissDistancePx()
                        val f = ((y - downThresholdPx) / (dismissDist - downThresholdPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
                        1f + 0.045f * (1f - f) - f * 0.06f
                    }
                    y > 0f -> {
                        val f = (y / downThresholdPx).coerceIn(0f, 1f)
                        1f - 0.03f * p + f * 0.065f
                    }
                    y < 0f -> {
                        val f = (-y / (maxUpPx * 0.65f)).coerceIn(0f, 1f)
                        1f + f * 0.035f
                    }
                    else -> 1f - 0.03f * p
                }
            },
            alpha = {
                val y = currentY()
                if (y > downThresholdPx) {
                    val dismissDist = dismissDistancePx()
                    val f = ((y - downThresholdPx) / (dismissDist - downThresholdPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    (1f - f).coerceIn(0f, 1f)
                } else {
                    1f
                }
            },
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(barShape)
                    .drawBehind {
                        if (scrubWashAlpha > 0.001f) {
                            val width = size.width * displayedFraction
                            drawRect(
                                ink.copy(alpha = scrubWashAlpha),
                                Offset(if (rtl) size.width - width else 0f, 0f),
                                Size(width, size.height),
                            )
                        }
                    },
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                enabled = !dismissing,
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.audio_open_player),
                                onClick = onOpen,
                            )
                            .padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(
                            artwork,
                            state.bookTitle,
                            Modifier
                                .size(44.dp)
                                .clip(coverShape)
                                .border(1.dp, ink.copy(alpha = 0.08f), coverShape),
                            aspect = 1f,
                            placeholderStyle = CoverPlaceholderStyle.AUDIO,
                            compactFallback = true,
                        )
                        Column(
                            Modifier.weight(1f).padding(start = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (state.playWhenReady && !state.isBuffering) {
                                    AudioWaveIcon(active = true, modifier = Modifier.size(14.dp), tint = accent)
                                }
                                Text(
                                    state.bookTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            val subtitleValue = when {
                                state.error != null -> state.error
                                scrub != null -> position
                                else -> secondary
                            }
                            if (subtitleValue != null) {
                                MotionContent(
                                    targetState = Triple(scrub != null, state.error != null, subtitleValue),
                                    label = "mini-player-subtitle",
                                ) { (isScrubbing, isError, subtitleText) ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Text(
                                            subtitleText,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFeatureSettings = "tnum",
                                                fontWeight = if (isScrubbing) FontWeight.Medium else FontWeight.Normal,
                                            ),
                                            color = when {
                                                isError -> MaterialTheme.colorScheme.error
                                                isScrubbing -> accent
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        if (!isScrubbing && !isError && remainingText != null) {
                                            Text(
                                                "·",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            )
                                            Text(
                                                remainingText,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .alpha(if (!dismissing) 1f else 0.5f)
                            .pressPulse(playInteraction)
                            .clickable(
                                interactionSource = playInteraction,
                                indication = glassIndication(),
                                enabled = !dismissing,
                                role = Role.Button,
                                onClick = onToggle,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .actionIconPress(playInteraction),
                            contentAlignment = Alignment.Center,
                        ) {
                            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onPrimaryContainer) {
                                if (state.isBuffering && state.playWhenReady) {
                                    val label = stringResource(R.string.audio_pause)
                                    ExpressiveLoadingIndicator(
                                        Modifier.size(18.dp).semantics { contentDescription = label },
                                    )
                                } else {
                                    PlayPauseMorphIcon(
                                        playing = state.playWhenReady,
                                        modifier = Modifier.size(22.dp),
                                        contentDescription = stringResource(if (state.playWhenReady) R.string.audio_pause else R.string.audio_play),
                                    )
                                }
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .alpha(if (!dismissing) 1f else 0.5f)
                            .clickable(
                                interactionSource = closeInteraction,
                                indication = glassIndication(),
                                enabled = !dismissing,
                                role = Role.Button,
                                onClick = onStop,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            ActionIcons.Close,
                            contentDescription = stringResource(R.string.audio_stop),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp).actionIconPress(closeInteraction),
                        )
                    }
                }
                if (duration > 0) {
                    Canvas(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(progressHeight)
                            .semantics {
                                contentDescription = seekLabel
                                stateDescription = position
                                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                                setProgress { onSeek(span.positionAt(it)); true }
                            },
                    ) {
                        drawRect(color = ink.copy(alpha = 0.14f))
                        val w = size.width * displayedFraction
                        if (w > 0f) {
                            drawRect(
                                color = accent,
                                topLeft = Offset(if (rtl) size.width - w else 0f, 0f),
                                size = Size(w, size.height),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AudioTimeline(
    state: PlayerSnapshot?,
    span: ChapterSpan,
    onSeek: (Long) -> Unit,
    bookmarkFractions: List<Float> = emptyList(),
) {
    val length = span.lengthMs
    val position = state?.positionMs ?: 0L
    var drag by remember(state?.bookId, state?.track, span) { mutableStateOf<Float?>(null) }
    val interaction = remember { MutableInteractionSource() }
    LaunchedEffect(interaction) {
        interaction.interactions.collect { if (it is DragInteraction.Cancel) drag = null }
    }
    val scrubbing = drag != null
    // Keep the thumb at release until Media3 acknowledges the seek or the request times out.
    var pending by remember(state?.bookId, state?.track, span) { mutableStateOf<Float?>(null) }
    LaunchedEffect(pending) {
        if (pending != null) {
            kotlinx.coroutines.delay(1200)
            pending = null
        }
    }
    LaunchedEffect(position, pending) {
        val target = pending ?: return@LaunchedEffect
        if (abs(span.positionAt(target) - position) <= 750L) pending = null
    }
    val preview = drag ?: pending
    val value = preview ?: span.progress(position)
    val currentElapsed = (position - span.startMs).coerceIn(0L, if (length > 0) length else Long.MAX_VALUE)
    val elapsed = ((preview?.let(span::positionAt) ?: position) - span.startMs).coerceIn(0L, if (length > 0) length else Long.MAX_VALUE)
    val deltaMs = elapsed - currentElapsed
    val label = stringResource(R.string.audio_seek)
    val description = if (length > 0) stringResource(R.string.audio_seek_position, time(elapsed), time(length)) else time(elapsed)
    val style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    val colors = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val timeColor by animateColorAsState(
        targetValue = if (scrubbing) colors.primary else LocalContentColor.current.copy(alpha = 0.78f),
        animationSpec = motionSpec(tween(180, easing = GlassEase)),
        label = "timeline-time-color",
    )

    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ExpressiveSlider(
                value = value,
                onValueChange = { drag = it },
                onValueChangeFinished = {
                    val target = drag
                    drag = null
                    if (length > 0 && target != null) {
                        pending = target
                        onSeek(span.positionAt(target))
                    }
                },
                interactionSource = interaction,
                enabled = length > 0,
                valueRange = 0f..1f,
                valueLabel = { description },
                showValueBadge = false,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
                compact = true,
            )
            if (bookmarkFractions.isNotEmpty() && length > 0) {
                val markerColor = colors.primary
                val markerRing = colors.surface
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp),
                ) {
                    val radius = 2.6.dp.toPx()
                    val cy = size.height * 0.5f
                    bookmarkFractions.forEach { rawFraction ->
                        val f = rawFraction.coerceIn(0f, 1f)
                        val x = size.width * if (rtl) 1f - f else f
                        drawCircle(color = markerRing, radius = radius + 1.dp.toPx(), center = Offset(x, cy))
                        drawCircle(color = markerColor, radius = radius, center = Offset(x, cy))
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(time(elapsed), Modifier.padding(vertical = 2.dp), style = style, color = timeColor)
            AnimatedVisibility(
                visible = scrubbing && abs(deltaMs) >= 1_000L,
                enter = fadeIn(motionSpec(tween(140))) + scaleIn(motionSpec(tween(180, easing = GlassEase)), initialScale = 0.88f),
                exit = fadeOut(motionSpec(tween(140))) + scaleOut(motionSpec(tween(140)), targetScale = 0.92f),
            ) {
                val sign = if (deltaMs >= 0L) "+" else "−"
                Box(
                    Modifier
                        .glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred)
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "$sign${time(abs(deltaMs))}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary,
                    )
                }
            }
            if (length > 0) Text("−${time(length - elapsed)}", style = style, color = timeColor)
        }
    }
}
