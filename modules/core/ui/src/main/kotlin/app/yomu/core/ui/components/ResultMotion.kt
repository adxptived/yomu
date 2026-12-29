package app.yomu.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector

/** Only changes to the committed value move. Recycling a row starts at its final frame. */
@Composable
fun ResultIcon(
    on: Boolean,
    onIcon: ImageVector,
    offIcon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    onTint: Color = LocalContentColor.current,
    offTint: Color = LocalContentColor.current,
    fromTop: Boolean = false,
) {
    val fill = animateFloatAsState(
        if (on) 1f else 0f,
        motionSpec(tween(if (fromTop) 210 else 220, easing = GlassEase)),
        label = "confirmed-fill",
    )
    Box(modifier) {
        Icon(offIcon, contentDescription, Modifier.drawWithContent {
            val edge = size.height * (if (fromTop) fill.value else 1f - fill.value)
            clipRect(top = if (fromTop) edge else 0f, bottom = if (fromTop) size.height else edge) {
                this@drawWithContent.drawContent()
            }
        }, tint = offTint)
        Icon(onIcon, null, Modifier.matchParentSize().drawWithContent {
            val edge = size.height * (if (fromTop) fill.value else 1f - fill.value)
            clipRect(top = if (fromTop) 0f else edge, bottom = if (fromTop) edge else size.height) {
                this@drawWithContent.drawContent()
            }
        }, tint = onTint)
    }
}

@Composable
fun Modifier.turnOnChange(active: Boolean, degrees: Float = 180f, duration: Int = 220): Modifier {
    val angle = animateFloatAsState(
        if (active) degrees else 0f, motionSpec(tween(duration, easing = GlassEase)), label = "control-turn",
    )
    return graphicsLayer { rotationZ = angle.value }
}

/** Feedback for an explicit command. Never run it on restoration or wait for it before dispatch. */
class ActionMotion internal constructor(private val scope: CoroutineScope, private val reduce: Boolean) {
    private val phase = Animatable(0f)
    private var job: Job? = null
    val progress: Float get() = phase.value

    fun play(durationMillis: Int = 440) {
        if (reduce) return
        job?.cancel()
        job = scope.launch {
            phase.animateTo(1f, tween(durationMillis * 2 / 5, easing = GlassEase))
            phase.animateTo(0f, tween(durationMillis * 3 / 5, easing = GlassEase))
        }
    }
}

@Composable
fun rememberActionMotion(): ActionMotion {
    val scope = rememberCoroutineScope()
    val reduce = LocalReduceMotion.current
    return remember(scope, reduce) { ActionMotion(scope, reduce) }
}
