package app.yomu.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

const val CollapsibleSearchMs = 420

/**
 * Scroll-driven header state that collapses a search bar into a compact icon button on downward
 * scroll and restores it Telegram-style on comfortable upward scroll, brisk upward flick, or top pull.
 */
@Stable
class CollapsibleSearchHeaderState(
    private val collapseThreshold: Float,
    private val expandThreshold: Float = collapseThreshold * 2.6f,
    private val topPullThreshold: Float = collapseThreshold * 0.65f,
    private val flingExpandVelocity: Float = Float.POSITIVE_INFINITY,
) : NestedScrollConnection {
    var compact by mutableStateOf(false)
        private set
    private var distance = 0f
    private var topPull = 0f

    fun expand() {
        compact = false
        distance = 0f
        topPull = 0f
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (available.y > 0f) {
            distance = 0f
            topPull += available.y
            if (compact && topPull >= topPullThreshold) {
                expand()
            }
        } else if (consumed.y != 0f) {
            topPull = 0f
            distance = if (distance * consumed.y < 0f) consumed.y else distance + consumed.y
            if (!compact && distance <= -collapseThreshold) {
                compact = true
                distance = 0f
            } else if (compact && distance >= expandThreshold) {
                expand()
            }
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (compact && available.y >= flingExpandVelocity) {
            expand()
        } else {
            distance = 0f
            topPull = 0f
        }
        return Velocity.Zero
    }
}

@Composable
fun rememberCollapsibleSearchHeader(key: Any?): CollapsibleSearchHeaderState {
    val density = LocalDensity.current
    val collapseThreshold = with(density) { 32.dp.toPx() }
    val expandThreshold = with(density) { 84.dp.toPx() }
    val topPullThreshold = with(density) { 20.dp.toPx() }
    val flingExpandVelocity = with(density) { 1100.dp.toPx() }
    return remember(key, collapseThreshold, expandThreshold, topPullThreshold, flingExpandVelocity) {
        CollapsibleSearchHeaderState(collapseThreshold, expandThreshold, topPullThreshold, flingExpandVelocity)
    }
}

/**
 * Shared two-row header that narrows the search field and lifts it inline beside [title] as [compact]
 * flips true. Reads animation progress during layout so typing state and menus don't recompose per frame.
 */
@Composable
fun CollapsibleSearchHeaderRows(
    compact: Boolean,
    collapsedButtonsWidth: Dp,
    rowOffset: Dp = 46.dp,
    title: @Composable () -> Unit,
    controls: @Composable (collapsed: Boolean, hintModifier: Modifier) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val progress = animateFloatAsState(
        targetValue = if (compact) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(CollapsibleSearchMs, easing = LinearEasing),
        label = "collapsible-search-header",
    )
    val collapsed by remember(progress) { derivedStateOf { progress.value >= 0.7f } }
    val buttonsWidth by animateDpAsState(
        targetValue = collapsedButtonsWidth,
        animationSpec = motionSpec(tween(YomuMotion.TAB_SWITCH_MS, easing = GlassEase)),
        label = "collapsible-search-buttons-width",
    )
    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier.layout { measurable, constraints ->
                val space = (buttonsWidth.toPx() * smoothStep(progress.value / 0.7f)).roundToInt()
                val width = (constraints.maxWidth - space).coerceAtLeast(0)
                val child = measurable.measure(constraints.copy(minWidth = 0, maxWidth = width))
                layout(child.width, child.height) { child.placeRelative(0, 0) }
            },
        ) {
            title()
        }
        Box(
            Modifier.layout { measurable, constraints ->
                val t = progress.value
                val lift = smoothStep((t - 0.38f) / 0.62f)
                val top = (rowOffset.toPx() * (1f - lift)).roundToInt()
                val start = 16.dp.roundToPx().coerceAtMost(constraints.maxWidth)
                val inset = start + ((constraints.maxWidth - start - buttonsWidth.roundToPx()).coerceAtLeast(0) *
                    smoothStep(t / 0.7f)).roundToInt()
                val child = measurable.measure(
                    constraints.copy(minWidth = 0, maxWidth = (constraints.maxWidth - inset).coerceAtLeast(0)),
                )
                layout(constraints.maxWidth, child.height + top) { child.placeRelative(inset, top) }
            },
        ) {
            controls(
                collapsed,
                Modifier.graphicsLayer {
                    alpha = 1f - smoothStep(progress.value / 0.36f)
                },
            )
        }
    }
}

private fun smoothStep(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
