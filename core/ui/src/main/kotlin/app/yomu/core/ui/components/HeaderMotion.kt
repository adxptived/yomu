package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first

/** The scaffold keeps the expanded inset while only the visible part of the bar intercepts touches. */
@Stable
class HeaderMotion(
    private val travel: Dp = 44.dp,
    private val scrolledPixels: () -> Int,
) {
    fun reserveInset(): Modifier = Modifier.layout { measurable, constraints ->
        val child = measurable.measure(constraints)
        val hidden = scrolledPixels().coerceIn(0, travel.roundToPx())
        layout(child.width, (child.height + hidden).coerceAtMost(constraints.maxHeight)) { child.place(0, 0) }
    }

    /** Add space under fixed actions. The title settles alongside them as the page moves up. */
    fun actionRow(): Modifier = Modifier.layout { measurable, constraints ->
        val child = measurable.measure(constraints)
        val hidden = scrolledPixels().coerceIn(0, travel.roundToPx())
        val extra = travel.roundToPx() - hidden
        layout(child.width, (child.height + extra).coerceAtMost(constraints.maxHeight)) { child.place(0, 0) }
    }

    @Composable
    fun title(translate: Boolean = true): Modifier {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        return Modifier.graphicsLayer {
            val hidden = scrolledPixels().coerceIn(0, travel.roundToPx())
            val remaining = travel.toPx() - hidden
            translationY = if (translate) remaining else 0f
            scaleX = 1f + 0.20f * remaining / travel.toPx()
            scaleY = scaleX
            transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0.5f)
        }
    }

    /** The search field below this slot stays mounted, retaining its input connection and cursor. */
    fun fadingTitle(): Modifier = Modifier.clipToBounds().layout { measurable, constraints ->
        val child = measurable.measure(constraints)
        val hidden = scrolledPixels().coerceIn(0, travel.roundToPx())
        val fraction = hidden / travel.toPx()
        layout(child.width, (child.height - hidden).coerceAtLeast(0)) {
            if (hidden < child.height) child.placeWithLayer(0, -hidden) { alpha = 1f - fraction }
        }
    }
}

// Keep the input at its final width. Only the glass behind it grows from the search action.
internal val LocalSearchReveal = compositionLocalOf<State<Float>?> { null }

@Composable
fun Modifier.searchRevealContent(): Modifier {
    val reveal = LocalSearchReveal.current ?: return this
    return graphicsLayer {
        alpha = ((reveal.value - YomuMotion.SEARCH_TEXT_REVEAL_FRACTION) /
            (1f - YomuMotion.SEARCH_TEXT_REVEAL_FRACTION)).coerceIn(0f, 1f)
    }
}

@Composable
fun SearchTransition(
    searching: Boolean,
    focus: FocusRequester,
    openMillis: Int = YomuMotion.SEARCH_OPEN_MS,
    alignment: Alignment = Alignment.TopStart,
    content: @Composable (Boolean) -> Unit,
) {
    if (LocalReduceMotion.current) {
        content(searching)
        LaunchedEffect(searching) { if (searching) focus.requestFocus() }
        return
    }
    val transition = updateTransition(searching, label = "header-search")
    val reveal = transition.animateFloat(
        transitionSpec = {
            tween(
                if (targetState) openMillis else YomuMotion.SEARCH_CLOSE_MS,
                easing = GlassEase,
            )
        },
        label = "search-capsule",
    ) { if (it) 1f else 0f }
    // Avoid starting the keyboard during the most expensive frames. Back cancels a pending focus request.
    LaunchedEffect(searching, focus) {
        if (searching) {
            snapshotFlow { reveal.value }.first { it >= YomuMotion.SEARCH_FOCUS_THRESHOLD }
            focus.requestFocus()
        }
    }
    transition.AnimatedContent(
        contentAlignment = alignment,
        transitionSpec = {
            // Keep the text and close action on the same GlassEase curve as the capsule. A linear fade here
            // made the content appear to drift behind the expanding glass, especially on the 0.5× reference pass.
            val enter = if (targetState) {
                fadeIn(tween(180, easing = GlassEase))
            } else {
                fadeIn(tween(220, delayMillis = 60, easing = GlassEase))
            }
            val exit = if (initialState) {
                fadeOut(tween(180, delayMillis = 60, easing = GlassEase))
            } else {
                fadeOut(tween(160, easing = GlassEase))
            }
            (enter togetherWith exit).using(SizeTransform(clip = false) { _, _ ->
                tween(
                    if (targetState) openMillis else YomuMotion.SEARCH_CLOSE_MS,
                    easing = GlassEase,
                )
            })
        },
    ) { active ->
        CompositionLocalProvider(LocalSearchReveal provides if (active) reveal else null) { content(active) }
    }
}
