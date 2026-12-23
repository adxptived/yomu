package app.yomu.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Smooth linear progress bar (`520 ms`, [YomuMotion.IconEase]) replacing raw Material `LinearProgressIndicator`.
 */
@Composable
fun YomuProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
    height: Dp = 4.dp,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = motionSpec(tween(YomuMotion.PROGRESS_MS, easing = YomuMotion.IconEase)),
        label = "yomu-progress",
    )
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) },
    ) {
        val r = CornerRadius(size.height / 2f)
        drawRoundRect(trackColor, cornerRadius = r)
        if (animated > 0.002f) {
            drawRoundRect(color, size = Size(size.width * animated, size.height), cornerRadius = r)
        }
    }
}

/** Smooth indeterminate linear progress bar for ongoing tasks. */
@Composable
fun YomuProgressBar(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
    height: Dp = 4.dp,
) {
    val reduce = LocalReduceMotion.current
    val shift = if (reduce) null else {
        rememberInfiniteTransition(label = "yomu-progress-indeterminate").animateFloat(
            initialValue = -0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "yomu-progress-shift",
        )
    }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate },
    ) {
        val r = CornerRadius(size.height / 2f)
        drawRoundRect(trackColor, cornerRadius = r)
        val x = (shift?.value ?: 0.25f) * size.width
        val w = size.width * 0.35f
        drawRoundRect(color, topLeft = Offset(x, 0f), size = Size(w, size.height), cornerRadius = r)
    }
}

/** Smooth determinate circular progress ring replacing raw Material `CircularProgressIndicator(progress = ...)`. */
@Composable
fun YomuCircularProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
    strokeWidth: Dp = 4.dp,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = motionSpec(tween(YomuMotion.PROGRESS_MS, easing = YomuMotion.IconEase)),
        label = "yomu-circular-progress",
    )
    Canvas(
        modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f) },
    ) {
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
            width = strokeWidth.toPx(),
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        val inset = stroke.width / 2f
        val arcSize = Size(
            (size.width - stroke.width).coerceAtLeast(1f),
            (size.height - stroke.width).coerceAtLeast(1f),
        )
        val topLeft = Offset(inset, inset)
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
        )
        if (animated > 0.002f) {
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )
        }
    }
}
