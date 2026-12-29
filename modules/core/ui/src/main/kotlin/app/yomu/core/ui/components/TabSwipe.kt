package app.yomu.core.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Zero-allocation horizontal tab-swipe controller.
 *
 * - Mutates a single [MutableFloatState] directly during pointer moves (no coroutine launches per frame).
 * - Read [offsetPx] only inside [tabSwipeOffset] (`graphicsLayer { translationX }`) for pure render-layer transforms.
 * - Integrates with both [NestedScrollConnection] (overscroll at the edge of inner `LazyRow`s) and
 *   [pointerInput] (non-scrollable cards, headers, and empty areas) while yielding to children that consume
 *   horizontal touch slop first (such as chapter row swipe actions).
 */
@Stable
class TabSwipeState internal constructor(
    private val scope: CoroutineScope,
    private val haptic: Haptic,
    internal var thresholdPx: Float,
    internal var maxDragPx: Float,
    internal var slideInPx: Float,
) {
    var offsetPx: Float by mutableFloatStateOf(0f)
        private set

    var contentAlpha: Float by mutableFloatStateOf(1f)
        private set

    internal var tabIndex: Int = 0
    internal var tabCount: Int = 1
    internal var enabled: Boolean = true
    internal var rtl: Boolean = false
    internal var reduceMotion: Boolean = false
    internal var onSelect: (Int) -> Unit = {}
    internal var onCustomSwitch: ((targetIndex: Int, forward: Boolean, offsetPx: Float) -> Unit)? = null

    private var settleJob: Job? = null

    fun resetNow() {
        settleJob?.cancel()
        if (offsetPx != 0f) offsetPx = 0f
        if (contentAlpha != 1f) contentAlpha = 1f
    }

    val canPrev: Boolean get() = tabIndex > 0
    val canNext: Boolean get() = tabIndex < tabCount - 1

    /** Logical direction of a raw horizontal drag delta: +1 = next tab, -1 = previous tab. */
    internal fun logicalDir(rawDx: Float): Int {
        if (rawDx == 0f) return 0
        return if (rtl) (if (rawDx > 0f) 1 else -1) else (if (rawDx < 0f) 1 else -1)
    }

    internal fun canDragIn(rawDx: Float): Boolean {
        if (!enabled || tabCount <= 1) return false
        val dir = logicalDir(rawDx)
        return (dir > 0 && canNext) || (dir < 0 && canPrev)
    }

    internal fun applyDragDelta(rawDx: Float) {
        if (!enabled || tabCount <= 1 || rawDx == 0f) return
        settleJob?.cancel()
        val damped = rawDx * 0.55f
        val minAllowed = if ((rtl && canPrev) || (!rtl && canNext)) -maxDragPx else 0f
        val maxAllowed = if ((rtl && canNext) || (!rtl && canPrev)) maxDragPx else 0f
        offsetPx = (offsetPx + damped).coerceIn(minAllowed, maxAllowed)
        contentAlpha = if (reduceMotion || maxDragPx <= 0f) 1f else {
            1f - 0.14f * (kotlin.math.abs(offsetPx) / maxDragPx).coerceIn(0f, 1f)
        }
    }

    /** Programmatic tab switch (e.g. tapping a tab pill) with a subtle directional slide-in and fade. */
    fun switchTo(targetIndex: Int) {
        val clamped = targetIndex.coerceIn(0, (tabCount - 1).coerceAtLeast(0))
        if (clamped == tabIndex) {
            springBack()
            return
        }
        val forward = clamped > tabIndex
        val custom = onCustomSwitch
        if (custom != null) {
            val startOffset = offsetPx
            resetNow()
            custom(clamped, forward, startOffset)
            return
        }
        onSelect(clamped)
        settleJob?.cancel()
        if (reduceMotion) {
            offsetPx = 0f
            contentAlpha = 1f
            return
        }
        val startX = if (forward) (if (rtl) -slideInPx else slideInPx) else (if (rtl) slideInPx else -slideInPx)
        offsetPx = startX
        contentAlpha = 0.25f
        settleJob = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.90f, stiffness = Spring.StiffnessMediumLow),
            ) { value, _ ->
                offsetPx = startX * (1f - value)
                contentAlpha = (0.25f + 0.75f * value).coerceIn(0f, 1f)
            }
            offsetPx = 0f
            contentAlpha = 1f
        }
    }

    internal fun settle(velocityX: Float = 0f) {
        val dx = offsetPx
        if (dx == 0f) return
        val dir = logicalDir(dx)
        val absDx = kotlin.math.abs(dx)
        val vDir = logicalDir(velocityX)
        val fastFling = absDx > thresholdPx * 0.28f && vDir == dir && kotlin.math.abs(velocityX) > 420f
        val target = when {
            dir > 0 && canNext && (absDx >= thresholdPx || fastFling) -> tabIndex + 1
            dir < 0 && canPrev && (absDx >= thresholdPx || fastFling) -> tabIndex - 1
            else -> tabIndex
        }
        if (target != tabIndex) {
            haptic.tick()
            switchTo(target)
        } else {
            springBack()
        }
    }

    private fun springBack() {
        settleJob?.cancel()
        val from = offsetPx
        val fromAlpha = contentAlpha
        if (from == 0f && fromAlpha == 1f) return
        if (reduceMotion) {
            offsetPx = 0f
            contentAlpha = 1f
            return
        }
        settleJob = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium),
            ) { value, _ ->
                offsetPx = from * (1f - value)
                contentAlpha = (fromAlpha + (1f - fromAlpha) * value).coerceIn(0f, 1f)
            }
            offsetPx = 0f
            contentAlpha = 1f
        }
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (!enabled || tabCount <= 1 || source != NestedScrollSource.UserInput || available.x == 0f) {
                return Offset.Zero
            }
            if (!canDragIn(available.x) && offsetPx == 0f) return Offset.Zero
            applyDragDelta(available.x)
            return Offset(available.x, 0f)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (offsetPx != 0f) {
                if (enabled) settle(available.x) else springBack()
                return Velocity(available.x, 0f)
            }
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            if (offsetPx != 0f) {
                if (enabled) settle(available.x) else springBack()
            }
            return Velocity.Zero
        }
    }
}

@Composable
fun rememberTabSwipeState(
    tabIndex: Int,
    tabCount: Int,
    enabled: Boolean = true,
    onCustomSwitch: ((targetIndex: Int, forward: Boolean, offsetPx: Float) -> Unit)? = null,
    onSelectTab: (Int) -> Unit,
): TabSwipeState {
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduceMotion = LocalReduceMotion.current
    val currentOnSelect by rememberUpdatedState(onSelectTab)
    val currentOnCustomSwitch by rememberUpdatedState(onCustomSwitch)
    val thresholdPx = with(density) { 52.dp.toPx() }
    val maxDragPx = with(density) { 112.dp.toPx() }
    val slideInPx = with(density) { 28.dp.toPx() }

    val state = remember(scope, haptic) {
        TabSwipeState(scope, haptic, thresholdPx, maxDragPx, slideInPx)
    }
    SideEffect {
        val wasEnabled = state.enabled
        state.tabIndex = tabIndex
        state.tabCount = tabCount
        state.enabled = enabled
        state.rtl = rtl
        state.reduceMotion = reduceMotion
        state.thresholdPx = thresholdPx
        state.maxDragPx = maxDragPx
        state.slideInPx = slideInPx
        state.onSelect = currentOnSelect
        state.onCustomSwitch = currentOnCustomSwitch
        if ((wasEnabled && !enabled) || tabCount <= 1) {
            state.resetNow()
        }
    }
    return state
}

/**
 * Attaches full-surface horizontal tab-swipe recognition (nested scroll overscroll + direct drag).
 * Children that consume horizontal touch slop (e.g. chapter swipe actions or scrollable `LazyRow`s) take priority.
 */
fun Modifier.tabSwipeContainer(state: TabSwipeState): Modifier = this
    .nestedScroll(state.nestedScrollConnection)
    .pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!state.enabled || state.tabCount <= 1) return@awaitEachGesture
            var initialOver = 0f
            val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                if (state.canDragIn(over)) {
                    change.consume()
                    initialOver = over
                }
            } ?: return@awaitEachGesture
            if (!state.canDragIn(initialOver)) return@awaitEachGesture

            val tracker = VelocityTracker()
            state.applyDragDelta(initialOver)
            tracker.addPosition(drag.uptimeMillis, drag.position)
            var prevX = drag.position.x
            var completed = false
            var settled = false
            try {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val ch = ev.changes.firstOrNull { it.id == drag.id } ?: break
                    if (!ch.pressed) {
                        ch.consume()
                        completed = true
                        break
                    }
                    val dx = ch.position.x - prevX
                    prevX = ch.position.x
                    ch.consume()
                    tracker.addPosition(ch.uptimeMillis, ch.position)
                    state.applyDragDelta(dx)
                }
                val vx = if (completed) runCatching { tracker.calculateVelocity().x }.getOrDefault(0f) else 0f
                settled = true
                state.settle(vx)
            } finally {
                if (!settled) state.resetNow()
            }
        }
    }

/** Applies the live drag / spring-in horizontal translation and fade in the graphics layer (zero recomposition). */
fun Modifier.tabSwipeOffset(state: TabSwipeState): Modifier = this.graphicsLayer {
    translationX = state.offsetPx
    alpha = state.contentAlpha
}
