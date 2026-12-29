package app.yomu.core.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalReduceMotion
import kotlin.math.hypot

/** Compose-only theme transition originating at the switch touch point. */
@Composable
fun ThemeReveal(
    active: Boolean,
    center: Offset,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(active, reduceMotion) {
        if (active && !reduceMotion) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(340, easing = GlassEase))
        } else {
            progress.snapTo(0f)
        }
    }
    Box(modifier) {
        content()
        val p = progress.value
        if (active && !reduceMotion && p > 0f && p < 1f) {
            Canvas(Modifier.fillMaxSize()) {
                val max = hypot(size.width.toDouble(), size.height.toDouble()).toFloat()
                val origin = if (center.isSpecified) center else Offset(size.width / 2f, size.height / 2f)
                val path = Path().apply { addOval(Rect(origin, max * p)) }
                clipPath(path) { drawRect(color.copy(alpha = 0.28f * (1f - p))) }
            }
        }
    }
}

/** Triggers a soft radial theme transition whenever [triggerKey] changes (skipped on first compose and reduced motion). */
@Composable
fun ThemeReveal(
    triggerKey: Any,
    color: Color,
    center: Offset = Offset.Unspecified,
    reduceMotion: Boolean = LocalReduceMotion.current,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var initialized by remember { mutableStateOf(false) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(triggerKey, reduceMotion) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (reduceMotion) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(1f, tween(320, easing = GlassEase))
    }
    Box(modifier) {
        content()
        val p = progress.value
        if (!reduceMotion && p in 0.001f..0.999f) {
            Canvas(Modifier.fillMaxSize()) {
                val max = hypot(size.width.toDouble(), size.height.toDouble()).toFloat()
                val origin = if (center.isSpecified) center else Offset(size.width / 2f, size.height / 2f)
                val path = Path().apply { addOval(Rect(origin, max * p)) }
                clipPath(path) { drawRect(color.copy(alpha = 0.28f * (1f - p))) }
            }
        }
    }
}
