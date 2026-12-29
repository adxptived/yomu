package app.yomu.feature.catalog

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.core.animate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.SwipeAction
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.glassAccent
import app.yomu.core.ui.components.glassAccentContentColor
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.theme.Dimens
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Measure actual finger travel after touch slop. Velocity never completes a short drag. */
internal fun chapterSwipeThreshold(width: Float, density: Float, deleting: Boolean): Float =
    if (deleting) (width * 0.55f).coerceIn(152f * density, 232f * density)
    else (width * 0.42f).coerceIn(120f * density, 180f * density)

@Composable
internal fun ChapterActions(
    deleting: Boolean,
    enabled: Boolean,
    start: SwipeAction?,
    end: SwipeAction?,
    modifier: Modifier = Modifier,
    content: @Composable (swipingEnd: Boolean) -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduce = LocalReduceMotion.current
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val currentStart by rememberUpdatedState(start)
    val currentEnd by rememberUpdatedState(end)
    val currentDeleting by rememberUpdatedState(deleting)
    var offset by remember(enabled) { mutableFloatStateOf(0f) }
    var progress by remember(enabled) { mutableFloatStateOf(0f) }

    // A committed download can enter the queue before the capsule has closed.
    var closingAction by remember(enabled) { mutableStateOf<SwipeAction?>(null) }
    var returning by remember(enabled) { mutableStateOf<Job?>(null) }

    Box(
        modifier.fillMaxWidth().clipToBounds()
            .pointerInput(enabled, start?.label, end?.label, rtl, reduce) {
                if (!enabled || (start == null && end == null)) return@pointerInput
                var travel = 0f
                fun settle() {
                    closingAction = if (offset > 0f) currentStart else currentEnd
                    val from = offset
                    val fraction = progress
                    if (reduce) {
                        offset = 0f
                        progress = 0f
                        closingAction = null
                    } else {
                        returning = scope.launch {
                            animate(1f, 0f, animationSpec = YomuMotion.effectsTween(YomuMotion.TAB_SWITCH_MS)) { value, _ ->
                                offset = from * value
                                progress = fraction * value
                            }
                            closingAction = null
                        }
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var overSlop = 0f
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        val logical = if (rtl) -over else over
                        val allowed = (logical > 0f && currentStart != null) || (logical < 0f && currentEnd != null)
                        if (allowed) {
                            change.consume()
                            overSlop = over
                        }
                    }
                    if (drag == null) return@awaitEachGesture
                    val logicalFirst = if (rtl) -overSlop else overSlop
                    if ((logicalFirst > 0f && currentStart == null) || (logicalFirst < 0f && currentEnd == null)) {
                        return@awaitEachGesture
                    }
                    returning?.cancel()
                    closingAction = null
                    travel = offset
                    fun applyDelta(delta: Float) {
                        travel += if (rtl) -delta else delta
                        if (currentStart == null) travel = travel.coerceAtMost(0f)
                        if (currentEnd == null) travel = travel.coerceAtLeast(0f)
                        val threshold = chapterSwipeThreshold(size.width.toFloat(), density, travel < 0f && currentDeleting)
                        val distance = abs(travel)
                        val fraction = (distance / threshold).coerceAtMost(1f)
                        if (fraction == 1f && progress < 1f) haptic.tick()
                        progress = fraction
                        // Resist over-travel so the chapter remains identifiable even on a long swipe.
                        val shift = distance.coerceAtMost(threshold) +
                            ((distance - threshold).coerceAtLeast(0f) * 0.16f).coerceAtMost(28.dp.toPx())
                        offset = if (travel < 0f) -shift else shift
                    }
                    applyDelta(overSlop)
                    var settled = false
                    try {
                        val completed = horizontalDrag(drag.id) { change ->
                            val delta = change.position.x - change.previousPosition.x
                            change.consume()
                            applyDelta(delta)
                        }
                        if (completed) {
                            val action = if (travel > 0f) currentStart else currentEnd
                            val committed = progress >= 1f
                            settled = true
                            settle()
                            if (committed) action?.onTrigger()
                        } else {
                            settled = true
                            settle()
                        }
                    } finally {
                        if (!settled) {
                            offset = 0f
                            progress = 0f
                        }
                    }
                }
            },
    ) {
        val fromStart = offset > 0f
        val action = closingAction ?: if (fromStart) start else end
        // Match the 40 dp glass inside the 48 dp target and the list row's end padding.
        val diameter = 40.dp
        val inset = Dimens.l + (Dimens.touch - diameter) / 2
        val travel = with(LocalDensity.current) { abs(offset).toDp() }
        if (offset != 0f && action != null) {
            val width = if (fromStart) travel else diameter + travel
            ChapterSwipeHint(
                action = action,
                progress = progress,
                destructive = !fromStart && deleting,
                expandingDownload = !fromStart,
                labelAlpha = when {
                    LocalDensity.current.fontScale > 1.3f -> 0f
                    fromStart -> if (width >= 128.dp) 1f else 0f
                    else -> ((width - 112.dp) / 32.dp).coerceIn(0f, 1f)
                },
                modifier = Modifier.align(if (fromStart) Alignment.CenterStart else Alignment.CenterEnd)
                    .then(if (fromStart) Modifier.width(width).padding(horizontal = Dimens.s)
                        else Modifier.padding(end = inset).width(width).height(diameter)),
            )
        }
        // On the download side only the trailing control travels the full distance.
        // Keep chapter identity in view and fade long text before it reaches the glass.
        val background = MaterialTheme.colorScheme.surface
        Box(
            Modifier.drawWithContent {
                if (offset >= 0f) {
                    drawContent()
                } else {
                    val edge = ((inset + diameter).toPx() - offset).coerceAtMost(size.width)
                    val left = if (rtl) edge else 0f
                    val right = if (rtl) size.width else size.width - edge
                    clipRect(left = left, right = right) { this@drawWithContent.drawContent() }
                    val boundary = if (rtl) left else right
                    val inside = boundary + (if (rtl) 1 else -1) * 16.dp.toPx()
                    drawRect(
                        Brush.horizontalGradient(
                            if (rtl) listOf(background, background.copy(alpha = 0f))
                            else listOf(background.copy(alpha = 0f), background),
                            startX = minOf(inside, boundary), endX = maxOf(inside, boundary),
                        ),
                        topLeft = Offset(minOf(inside, boundary), 0f),
                        size = size.copy(width = 16.dp.toPx()),
                    )
                }
            }.offset {
                val shift = if (offset < 0f) -8.dp.toPx() * progress else offset
                IntOffset(shift.roundToInt(), 0)
            },
        ) { content(offset < 0f) }
    }
}

@Composable
private fun ChapterSwipeHint(
    action: SwipeAction,
    progress: Float,
    destructive: Boolean,
    expandingDownload: Boolean,
    labelAlpha: Float,
    modifier: Modifier,
) {
    val armed = progress >= 1f
    val colors = MaterialTheme.colorScheme
    val ink = when {
        armed && destructive -> colors.onErrorContainer
        armed -> glassAccentContentColor()
        destructive -> colors.error
        else -> colors.primary
    }
    val surface = when {
        armed && destructive -> Modifier.background(colors.errorContainer, CircleShape)
        armed -> Modifier.glassAccent()
        else -> Modifier.glassFinish(GlassFinishRole.Tool, CircleShape)
    }
    val showLabel = labelAlpha > 0f
    Row(
        modifier.height(Dimens.touch).then(surface).padding(horizontal = if (expandingDownload) Dimens.xs else Dimens.s),
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs, if (expandingDownload) Alignment.Start else Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            val reveal = if (expandingDownload) (progress * 4f).coerceAtMost(1f) else 1f
            Canvas(Modifier.size(30.dp).alpha(reveal)) {
                val ring = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(ink.copy(alpha = 0.16f), style = ring)
                drawArc(ink, -90f, 360f * progress, useCenter = false, style = ring)
            }
            Icon(action.icon, if (showLabel) null else action.label, Modifier.size(24.dp - 6.dp * reveal),
                tint = lerp(colors.onSurface, ink, reveal),
            )
        }
        if (showLabel) {
            Text(
                action.label,
                modifier = if (expandingDownload) Modifier.weight(1f).padding(end = Dimens.s).alpha(labelAlpha) else Modifier,
                color = ink, style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
