package app.yomu.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.theme.isDarkScheme

/**
 * Soft Liquid Glass radial light bloom for the cold-start handoff from the system splash
 * into the first composed screen. Uses the active theme accent instead of a flat white disc.
 */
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
        progress.animateTo(1f, tween(180, easing = GlassEase))
        onFinished()
    }
    if (!visible || reduceMotion) return
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val dark = isDarkScheme()
    Canvas(modifier.fillMaxSize()) {
        val t = progress.value
        val fade = (1f - t) * (1f - t)
        val center = Offset(size.width * 0.5f, size.height * 0.42f)
        val maxRadius = (size.maxDimension * 0.72f).coerceAtLeast(1f)
        val glowRadius = (maxRadius * (0.18f + 0.82f * t)).coerceAtLeast(1f)
        val peak = (if (dark) 0.24f else 0.16f) * fade
        drawCircle(
            brush = Brush.radialGradient(
                0f to primary.copy(alpha = peak),
                0.45f to tertiary.copy(alpha = peak * 0.48f),
                1f to Color.Transparent,
                center = center,
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = center,
        )
        // Subtle specular glass halo expanding smoothly out of the icon center
        val ringRadius = (size.minDimension * (0.14f + 0.56f * t)).coerceAtLeast(1f)
        drawCircle(
            color = primary.copy(alpha = (if (dark) 0.28f else 0.18f) * fade),
            radius = ringRadius,
            center = center,
            style = Stroke(width = (1.5f * (1f - 0.5f * t)).dp.toPx()),
        )
    }
}
