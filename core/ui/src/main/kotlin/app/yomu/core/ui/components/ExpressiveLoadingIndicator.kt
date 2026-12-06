package app.yomu.core.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp

/** Small morphing loading mark that becomes static when motion is reduced. */
@Composable
fun ExpressiveLoadingIndicator(modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val value = if (reduce) .5f else {
        val transition = rememberInfiniteTransition(label = "expressive-loading")
        val phase by transition.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(900), repeatMode = RepeatMode.Reverse),
            label = "loading-phase",
        )
        phase
    }
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier.size(32.dp)) {
        val radius = size.minDimension * (.18f + .12f * value)
        drawCircle(color, radius, Offset(size.width * .35f, size.height / 2))
        drawCircle(color.copy(alpha = .7f), radius * .8f, Offset(size.width * .65f, size.height / 2))
    }
}
