package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor

/** Collection-card selection treatment: restrained compression, animated accent frame and a smooth check badge. */
@Composable
fun SelectionPress(selected: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scale by animateFloatAsState(
        targetValue = if (selected && !LocalReduceMotion.current) .94f else 1f,
        animationSpec = motionSpec(tween(YomuMotion.COUNTER_MS, easing = YomuMotion.IconEase)),
        label = "selection-scale",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 2.dp else 0.dp,
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_MARK_MS, easing = YomuMotion.IconEase)),
        label = "selection-border-width",
    )
    val color by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "selection-color",
    )
    val badge by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = motionSpec(tween(YomuMotion.COUNTER_MS, easing = YomuMotion.IconEase)),
        label = "selection-badge",
    )
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (borderWidth > 0.dp) Modifier.border(BorderStroke(borderWidth, color), RoundedCornerShape(16.dp))
                else Modifier,
            ),
        contentAlignment = Alignment.TopEnd,
    ) {
        Box(Modifier.fillMaxSize()) { content() }
        if (badge > 0.01f) {
            Box(
                Modifier
                    .padding(6.dp)
                    .size(22.dp)
                    .graphicsLayer {
                        alpha = badge
                        scaleX = badge
                        scaleY = badge
                    }
                    .clip(CircleShape)
                    .background(yomuAccentContainerColor()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    ActionIcons.Check,
                    contentDescription = "Selected",
                    modifier = Modifier.size(14.dp),
                    tint = yomuAccentContentColor(),
                )
            }
        }
    }
}
