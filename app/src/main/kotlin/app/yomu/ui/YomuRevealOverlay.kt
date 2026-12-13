package app.yomu.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalReduceMotion

/** Short cold-start handoff from the system splash to the first composed screen. */
@Composable
fun YomuRevealOverlay(visible: Boolean, modifier: Modifier = Modifier, onFinished: () -> Unit = {}) {
    val reduceMotion = LocalReduceMotion.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(visible, reduceMotion) {
        if (!visible) return@LaunchedEffect
        if (reduceMotion) {
            onFinished()
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(1f, tween(320, easing = GlassEase))
        onFinished()
    }
    if (!visible || reduceMotion) return
    Canvas(modifier.fillMaxSize()) {
        val spread = size.minDimension * .42f * progress.value
        drawCircle(Color(0xFF8F7FD6), spread, Offset(size.width * .5f, size.height * .45f), alpha = 1f - progress.value)
        drawCircle(Color.White, spread * .72f, Offset(size.width * .5f, size.height * .45f), alpha = (1f - progress.value) * .65f)
    }
}
