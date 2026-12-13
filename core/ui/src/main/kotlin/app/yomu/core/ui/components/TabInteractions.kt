package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

const val TAB_SWITCH_MS = YomuMotion.TAB_SWITCH_MS
val LocalTabReselect = compositionLocalOf { 0 }

@Composable
fun OnTabReselect(scroll: suspend (Boolean) -> Unit) {
    val request = LocalTabReselect.current
    val action by rememberUpdatedState(scroll)
    val reduce = LocalReduceMotion.current
    val handled = remember { intArrayOf(request) }
    LaunchedEffect(request) {
        if (handled[0] != request) {
            handled[0] = request
            action(reduce)
        }
    }
}

/** Shared directional slide and fade-through spec for sibling tabs or panels. */
fun yomuTabTransition(
    forward: Boolean,
    rtl: Boolean,
    reduceMotion: Boolean,
    shiftPx: Int,
): ContentTransform {
    if (reduceMotion) return EnterTransition.None togetherWith ExitTransition.None
    val dir = if (forward != rtl) 1 else -1
    val enter = slideInHorizontally(tween(YomuMotion.TAB_SWITCH_MS, delayMillis = 30, easing = YomuMotion.ScreenEase)) { dir * shiftPx } +
        fadeIn(tween(220, delayMillis = 45, easing = YomuMotion.ScreenEase))
    val exit = slideOutHorizontally(tween(130, easing = YomuMotion.EmphasizedAccelerate)) { -dir * (shiftPx / 2) } +
        fadeOut(tween(100, easing = YomuMotion.EmphasizedAccelerate))
    return enter togetherWith exit
}

/** Directional shared-axis glide between sibling panels, retaining their saveable scroll and filter state. */
@Composable
fun TabCrossfade(selected: Int, content: @Composable (Int) -> Unit) {
    val states = rememberSaveableStateHolder()
    val reduce = LocalReduceMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shiftPx = with(LocalDensity.current) { 14.dp.roundToPx() }
    AnimatedContent(
        targetState = selected,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = { yomuTabTransition(targetState >= initialState, rtl, reduce, shiftPx) },
        label = "tab-switch",
    ) { pane ->
        val modifier = if (selected == pane) {
            Modifier
        } else {
            Modifier.clearAndSetSemantics {}.pointerInput(pane) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }
        Box(modifier.fillMaxSize()) { states.SaveableStateProvider(pane) { content(pane) } }
    }
}
