package app.yomu.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Only the stars that change participate, starting at the previous score in either direction. */
@Composable
internal fun rememberStarPulse(star: Int, rating: Int, scrubbing: Boolean = false): androidx.compose.runtime.State<Float> {
    val reduce = LocalReduceMotion.current
    val scale = remember { Animatable(1f) }
    val previous = remember { intArrayOf(rating) }
    LaunchedEffect(rating, reduce, scrubbing) {
        val from = previous[0]
        previous[0] = rating
        if (reduce || scrubbing || (star <= from) == (star <= rating)) {
            scale.snapTo(1f)
            return@LaunchedEffect
        }
        val adding = rating > from
        val order = if (adding) star - from - 1 else from - star
        delay(order.coerceIn(0, 5) * 38L)
        scale.animateTo(if (adding) 1.16f else 0.86f, tween(115, easing = GlassEase))
        scale.animateTo(1f, tween(YomuMotion.CONTENT_ENTER_MS, easing = YomuMotion.ScreenEase))
    }
    return scale.asState()
}


@Composable
fun YomuRatingBar(
    rating: Int,
    onRatingChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    maxStars: Int = 5,
    starSize: Dp = 32.dp,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
) {
    val haptic = rememberHaptic()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..maxStars) {
            val filled = i <= rating
            val scale = rememberStarPulse(i, rating)
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(interactionSource = interaction, indication = null, role = Role.RadioButton) {
                        haptic.tick()
                        onRatingChange(i)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (filled) YomuStar else YomuStarOutline,
                    contentDescription = "$i/$maxStars",
                    tint = if (filled) activeColor else inactiveColor,
                    modifier = Modifier.size(starSize).graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    },
                )
            }
        }
    }
}
