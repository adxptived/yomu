package app.yomu.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor

/**
 * Smooth animated count/status badge that pulses gently when its value changes.
 * When [text] is empty and [visible] is true, renders a compact 8 dp dot indicator.
 */
@Composable
fun YomuBadge(
    text: String,
    modifier: Modifier = Modifier,
    visible: Boolean = text.isNotEmpty(),
    containerColor: Color = yomuAccentContainerColor(),
    contentColor: Color = yomuAccentContentColor(),
) {
    val reduce = LocalReduceMotion.current
    val alphaScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.COUNTER_MS, easing = YomuMotion.IconEase)),
        label = "badge-visibility",
    )
    val pulse = remember { Animatable(1f) }
    val prev = remember { mutableListOf(text) }
    LaunchedEffect(text) {
        if (!reduce && visible && prev[0] != text) {
            pulse.animateTo(1.16f, tween(110, easing = GlassEase))
            pulse.animateTo(1f, YomuMotion.pressReturnSpring())
        }
        prev[0] = text
    }
    if (alphaScale <= 0.01f) return
    val baseModifier = modifier
        .graphicsLayer {
            alpha = alphaScale
            val s = alphaScale * pulse.value
            scaleX = s
            scaleY = s
        }
        .clip(CircleShape)
        .background(containerColor)
    if (text.isEmpty()) {
        Box(baseModifier.size(8.dp))
    } else {
        Box(
            baseModifier.padding(horizontal = 6.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}
