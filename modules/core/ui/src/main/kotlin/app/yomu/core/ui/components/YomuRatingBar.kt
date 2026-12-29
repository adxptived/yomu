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

/** Cascading wave star rating bar using [YomuStar] / [YomuStarOutline] with `65 ms` stagger per star. */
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
    val reduce = LocalReduceMotion.current
    val haptic = rememberHaptic()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..maxStars) {
            val filled = i <= rating
            val scale = remember { Animatable(1f) }
            val previousRating = remember { intArrayOf(rating) }
            LaunchedEffect(rating) {
                val rising = rating > previousRating[0] && filled
                previousRating[0] = rating
                if (reduce || !rising) {
                    scale.snapTo(1f)
                    return@LaunchedEffect
                }
                delay((i - 1) * 65L)
                scale.snapTo(0.75f)
                scale.animateTo(1.16f, tween(180, easing = YomuMotion.IconEase))
                scale.animateTo(1f, tween(300, easing = YomuMotion.IconEase))
            }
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
