package app.yomu.feature.catalog

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalReduceMotion
import kotlin.math.abs

private class TabSwipe(val managing: Boolean, val switch: () -> Unit)
private val LocalTabSwipe = compositionLocalOf<TabSwipe?> { null }

@Composable
internal fun CatalogGestureBox(
    modifier: Modifier,
    managing: Boolean,
    enabled: Boolean,
    onSwitch: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val currentSwitch by rememberUpdatedState(onSwitch)
    val swipe = remember(managing) { TabSwipe(managing) { currentSwitch() } }
    CompositionLocalProvider(LocalTabSwipe provides swipe.takeIf { enabled }) {
        Box(
            if (enabled) modifier.catalogTabSwipe(managing, swipe.switch) else modifier,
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
    showTabs: Boolean,
    swipeEnabled: Boolean,
    onSwitch: () -> Unit,
    inlineActions: Boolean = false,
    controls: @Composable () -> Unit,
) {
    val gestures = if (swipeEnabled) Modifier.catalogTabSwipe(managing, onSwitch, allowConsumed = true) else Modifier
    if (showTabs && inlineActions) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Box(Modifier.weight(1f).then(gestures)) { CatalogTabs(managing, updates, onSwitch) }
            controls()
        }
    } else {
        Column(Modifier.fillMaxWidth()) {
            if (showTabs) Box(gestures) { CatalogTabs(managing, updates, onSwitch) }
            Box(Modifier.fillMaxWidth().padding(start = 16.dp)) { controls() }
        }
    }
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
