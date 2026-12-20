package app.yomu.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.FloatingNavBar
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.NavItem
import app.yomu.core.ui.components.NavResumeAction
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuNavRail
import app.yomu.core.ui.components.navEdgeBackdrop
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

private const val BAR_ENTER_MS = YomuMotion.NAV_BAR_ENTER_MS
private const val BAR_EXIT_MS = YomuMotion.NAV_BAR_EXIT_MS

/**
 * App shell: the content and, depending on [type], a floating navigation bar below it or a rail beside it. Both slots
 * keep their place in the composition when the bar hides (detail screens) or the window changes size, so the
 * navigation host below is never recreated. The content consumes the insets the bar or the rail already covers.
 *
 * The bar itself slides and fades on its own graphics layer: the screens below are measured once per change instead
 * of on every frame of the animation (that relayout of the whole navigation host was what made the old expand/shrink
 * animation stutter).
 *
 * The floating bar reserves no strip of its own on any screen: the content takes the whole height and the bar is drawn
 * over it, so the page shows through around the pill. Screens leave room for it in their lists, FABs and snackbars
 * through [app.yomu.core.ui.components.LocalNavBarInset]. A rail still takes its width beside the content.
 */
@Composable
fun NavShell(
    type: NavigationSuiteType,
    visible: Boolean,
    items: List<NavItem>,
    selected: () -> Int,
    showLabels: Boolean,
    onSelect: (Int) -> Unit,
    onPress: (Int) -> Unit = {},
    resume: NavResumeAction? = null,
    captureContent: Boolean = true,
    backdrop: HazeState = rememberHazeState(),
    content: @Composable () -> Unit,
) {
    val horizontal = type == NavigationSuiteType.NavigationRail || type == NavigationSuiteType.NavigationDrawer
    val reduce = LocalReduceMotion.current
    val shown = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible, reduce) {
        val target = if (visible) 1f else 0f
        when {
            reduce -> shown.snapTo(target)
            visible -> shown.animateTo(target, tween(BAR_ENTER_MS, delayMillis = 40, easing = YomuMotion.EmphasizedDecelerate))
            else -> shown.animateTo(target, tween(BAR_EXIT_MS, easing = YomuMotion.EmphasizedAccelerate))
        }
    }
    // Composed while visible or still sliding away.
    val onScreen by remember { derivedStateOf { shown.value > 0f } }
    val slide = Modifier.graphicsLayer {
        val p = shown.value
        alpha = p
        if (horizontal) translationX = -(1f - p) * size.width * 0.6f else translationY = (1f - p) * size.height
    }
    val bar: @Composable () -> Unit = {
        if (visible || onScreen) {
            if (horizontal) {
                YomuNavRail(items, selected(), onSelect, slide, onPress = onPress, resume = resume)
            } else if (type == NavigationSuiteType.NavigationBar) {
                // No scrim and no reserved strip: the pill floats over the page, exactly like on the tabs.
                FloatingNavBar(
                    items,
                    selected(),
                    showLabels,
                    onSelect,
                    slide,
                    onPress = onPress,
                    backdrop = backdrop.takeIf { captureContent },
                    resume = resume,
                    translucentFallback = !captureContent,
                )
            }
        }
    }
    val consumed = when {
        !visible -> WindowInsets(0, 0, 0, 0)
        horizontal -> WindowInsets.safeDrawing.only(WindowInsetsSides.Start)
        type == NavigationSuiteType.NavigationBar -> WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
        else -> WindowInsets(0, 0, 0, 0)
    }
    Layout(
        contents = listOf(bar, {
            val capture = if (captureContent && type == NavigationSuiteType.NavigationBar && (visible || onScreen)) Modifier.hazeSource(backdrop) else Modifier
            Box(Modifier.consumeWindowInsets(consumed).then(capture)) { content() }
        }, {
            if (captureContent && type == NavigationSuiteType.NavigationBar && (visible || onScreen)) {
                Box(Modifier.graphicsLayer { alpha = shown.value }.navEdgeBackdrop(backdrop))
            }
        }),
        modifier = Modifier.background(MaterialTheme.colorScheme.background),
    ) { (barMeasurables, contentMeasurables, edgeMeasurables), constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val barPlaceables = barMeasurables.map { it.measure(loose) }
        if (horizontal) {
            val reserved = if (visible) barPlaceables.maxOfOrNull { it.width } ?: 0 else 0
            val contentPlaceables = contentMeasurables.map { it.measure(Constraints.fixed((width - reserved).coerceAtLeast(0), height)) }
            layout(width, height) {
                contentPlaceables.forEach { it.place(reserved, 0) }
                barPlaceables.forEach { it.place(0, 0) }
            }
        } else {
            // Every screen takes the whole height: the bar floats over it and the screens leave room in their lists.
            val contentPlaceables = contentMeasurables.map { it.measure(Constraints.fixed(width, height)) }
            val edgeHeight = ((barPlaceables.maxOfOrNull { it.height } ?: 0) + 24.dp.roundToPx()).coerceAtMost(height)
            val edges = edgeMeasurables.map { it.measure(Constraints.fixed(width, edgeHeight)) }
            layout(width, height) {
                contentPlaceables.forEach { it.place(0, 0) }
                edges.forEach { it.place(0, height - it.height) }
                barPlaceables.forEach { it.place(0, height - it.height) }
            }
        }
    }
}
