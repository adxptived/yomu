package app.yomu.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** Sleek variable-sweep velvet ring spinner that stays calm and static when motion is reduced. */
@Composable
fun ExpressiveLoadingIndicator(modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val rotation = if (reduce) null else {
        val transition = rememberInfiniteTransition(label = "expressive-loading")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(1050, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "loading-rotation",
        )
    }
    val breath = if (reduce) null else {
        val transition = rememberInfiniteTransition(label = "expressive-loading-sweep")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "loading-sweep",
        )
    }
    val color = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Canvas(modifier.size(28.dp)) {
        val strokeWidth = (size.minDimension * 0.13f).coerceIn(1.8.dp.toPx(), 3.2.dp.toPx())
        val inset = strokeWidth / 2f
        val arcSize = Size(
            (size.width - strokeWidth).coerceAtLeast(1f),
            (size.height - strokeWidth).coerceAtLeast(1f),
        )
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        drawArc(
            color = track,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = stroke,
        )
        val sweep = if (breath != null) {
            80f + 150f * (0.5f + 0.5f * sin(breath.value))
        } else {
            120f
        }
        val startAngle = (rotation?.value ?: 0f) - 90f
        drawArc(
            color = color,
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = stroke,
        )
    }
}
