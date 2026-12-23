package app.yomu.feature.catalog

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.CollapsibleSearchHeaderState
import app.yomu.core.ui.components.CollapsibleSearchMs
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.rememberCollapsibleSearchHeader
import kotlin.math.abs
import kotlin.math.roundToInt

internal typealias CatalogHeaderState = CollapsibleSearchHeaderState

@Composable
internal fun rememberCatalogHeader(key: Any?): CatalogHeaderState = rememberCollapsibleSearchHeader(key)

private class TabSwipe(val managing: Boolean, val switch: () -> Unit)
private val LocalTabSwipe = compositionLocalOf<TabSwipe?> { null }

@Composable
internal fun CatalogGestureBox(
    modifier: Modifier,
    header: CatalogHeaderState,
    managing: Boolean,
    enabled: Boolean,
    onSwitch: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val currentSwitch by rememberUpdatedState(onSwitch)
    val swipe = remember(managing) { TabSwipe(managing) { currentSwitch() } }
    CompositionLocalProvider(LocalTabSwipe provides swipe.takeIf { enabled }) {
        val base = modifier.nestedScroll(header)
        Box(
            if (enabled) base.catalogTabSwipe(managing, swipe.switch) else base,
            content = content,
        )
    }
}

// Place inside the card's clickable so nested buttons get the down event first.
// A plain cover with no child controls can also opt in outside its own clickable.
@Composable
internal fun Modifier.catalogCardSwipe(
    shelf: ScrollableState? = null,
    plainCover: Boolean = false,
): Modifier {
    val swipe = LocalTabSwipe.current ?: return this
    return catalogTabSwipe(swipe.managing, swipe.switch, allowConsumed = plainCover, card = true, shelf = shelf)
}

@Composable
private fun Modifier.catalogTabSwipe(
    managing: Boolean,
    onSwitch: () -> Unit,
    allowConsumed: Boolean = false,
    card: Boolean = false,
    shelf: ScrollableState? = null,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val switch by rememberUpdatedState(onSwitch)
    val direction = if (managing != rtl) 1f else -1f
    return pointerInput(direction, allowConsumed, card, shelf) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val canSwitch = allowConsumed || !down.isConsumed
            if (card && !canSwitch) return@awaitEachGesture
            // A shelf owns the entire gesture when it can still scroll at touch-down.
            if (shelf != null && (if (managing) shelf.canScrollBackward else shelf.canScrollForward)) {
                return@awaitEachGesture
            }
            var end: Offset
            while (true) {
                val change = awaitPointerEvent().changes.singleOrNull() ?: return@awaitEachGesture
                if (change.id != down.id || !change.pressed || change.isConsumed) return@awaitEachGesture
                val delta = change.position - down.position
                if (delta.getDistance() < viewConfiguration.touchSlop) continue
                if (abs(delta.x) <= abs(delta.y)) return@awaitEachGesture
                if (shelf != null && delta.x * direction <= 0f) return@awaitEachGesture
                // Cancel the pending click even on a button, without switching tabs.
                change.consume()
                end = change.position
                break
            }
            val completed = horizontalDrag(down.id) { change ->
                end = change.position
                change.consume()
            }
            val travel = end - down.position
            val directed = travel.x * direction
            if (canSwitch && completed && directed > 60.dp.toPx() && directed > abs(travel.y) * 1.4f) switch()
        }
    }
}

@Composable
internal fun CatalogHeaderRows(
    managing: Boolean,
    updates: Int,
    compact: Boolean,
    showTabs: Boolean,
    searchPhase: () -> Float = { 0f },
    swipeEnabled: Boolean,
    collapsedButtonsWidth: Dp,
    onSwitch: () -> Unit,
    controls: @Composable (collapsed: Boolean, hintModifier: Modifier) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val progress = animateFloatAsState(
        if (compact && showTabs) 1f else 0f,
        animationSpec = if (reduceMotion || !showTabs) snap()
        else tween(CatalogCollapseMs, easing = LinearEasing),
        label = "catalog-header",
    )
    val collapsed by remember(progress) { derivedStateOf { progress.value >= 0.7f } }
    val buttonsWidth by animateDpAsState(
        targetValue = collapsedButtonsWidth,
        animationSpec = motionSpec(tween(YomuMotion.TAB_SWITCH_MS, easing = GlassEase)),
        label = "catalog-buttons-width",
    )
    // Narrow the field before lifting it past the tab labels. Read the animation
    // during layout so typing state and menus aren't recomposed on every frame.
    Box(Modifier.fillMaxWidth()) {
        if (showTabs) {
            val tabGestures = if (swipeEnabled) Modifier.catalogTabSwipe(managing, onSwitch, allowConsumed = true) else Modifier
            Box(tabGestures.graphicsLayer {
                val fade = (searchPhase() * 3.2f).coerceIn(0f, 1f)
                alpha = 1f - fade
                translationY = -6.dp.toPx() * fade
            }.layout { measurable, constraints ->
                val space = (buttonsWidth.toPx() * smoothStep(progress.value / 0.7f)).roundToInt()
                val width = (constraints.maxWidth - space).coerceAtLeast(0)
                val child = measurable.measure(constraints.copy(minWidth = 0, maxWidth = width))
                layout(child.width, child.height) { child.placeRelative(0, 0) }
            }) {
                CatalogTabs(managing, updates, onSwitch)
            }
        }
        Box(Modifier.graphicsLayer {
            alpha = 1f - smoothStep((searchPhase() - .06f) / .09f)
        }.layout { measurable, constraints ->
            val t = progress.value
            val lift = smoothStep((t - 0.38f) / 0.62f)
            val top = if (showTabs) (46.dp.toPx() * (1f - lift)).roundToInt() else 0
            val start = 16.dp.roundToPx().coerceAtMost(constraints.maxWidth)
            val inset = start + ((constraints.maxWidth - start - buttonsWidth.roundToPx()).coerceAtLeast(0) *
                smoothStep(t / 0.7f)).roundToInt()
            val child = measurable.measure(constraints.copy(minWidth = 0, maxWidth = (constraints.maxWidth - inset).coerceAtLeast(0)))
            layout(constraints.maxWidth, child.height + top) { child.placeRelative(inset, top) }
        }) {
            controls(
                collapsed,
                Modifier.graphicsLayer {
                    alpha = 1f - smoothStep(progress.value / 0.36f)
                },
            )
        }
    }
}

internal const val CatalogCollapseMs = CollapsibleSearchMs

private fun smoothStep(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@Composable
internal fun CatalogTabTransition(
    managingSources: Boolean,
    sources: @Composable () -> Unit,
    discover: @Composable () -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduceMotion = LocalReduceMotion.current
    AnimatedContent(
        targetState = managingSources,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (reduceMotion) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val direction = if (targetState != rtl) 1 else -1
                slideInHorizontally(tween(360, easing = GlassEase)) { it * direction } togetherWith
                    slideOutHorizontally(tween(360, easing = GlassEase)) { -it * direction }
            }
        },
        label = "catalog-tabs",
    ) { sourcesTab ->
        val page = if (sourcesTab == managingSources) Modifier else Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
        }
        Box(page.fillMaxSize()) {
            if (sourcesTab) sources() else discover()
        }
    }
}
