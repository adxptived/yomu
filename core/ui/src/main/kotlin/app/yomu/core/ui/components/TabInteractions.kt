package app.yomu.core.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.semantics.clearAndSetSemantics

const val TAB_SWITCH_MS = 180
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

/** Fade sibling panels in place, retaining their saveable scroll and filter state. */
@Composable
fun TabCrossfade(selected: Int, content: @Composable (Int) -> Unit) {
    val states = rememberSaveableStateHolder()
    if (LocalReduceMotion.current) {
        states.SaveableStateProvider(selected) { content(selected) }
    } else {
        Crossfade(selected, Modifier.fillMaxSize(), tween(TAB_SWITCH_MS), label = "tab-switch") { pane ->
            val modifier = if (selected == pane) Modifier else Modifier.clearAndSetSemantics {}.pointerInput(pane) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
            Box(modifier.fillMaxSize()) { states.SaveableStateProvider(pane) { content(pane) } }
        }
    }
}
