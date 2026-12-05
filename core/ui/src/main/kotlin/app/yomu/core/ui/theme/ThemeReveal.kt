package app.yomu.core.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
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
    val radius = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (active) radius.animateTo(2_000f, tween(360)) else radius.snapTo(0f)
    }
    Box(modifier) {
        content()
        if (active) Canvas(Modifier.fillMaxSize()) {
            val max = hypot(size.width.toDouble(), size.height.toDouble()).toFloat()
            val r = radius.value.coerceAtMost(max)
            val path = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
            clipPath(path) { drawRect(color) }
        }
    }
}
