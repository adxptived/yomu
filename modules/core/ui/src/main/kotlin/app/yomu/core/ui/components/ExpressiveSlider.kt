package app.yomu.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/**
 * Tactile Material 3 slider that elevates an active value badge while dragged (instant when motion is reduced)
 * while preserving [Slider] semantics and [stateDescription].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: (Float) -> String,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    showValueBadge: Boolean = true,
    compact: Boolean = false,
    trackBrush: Brush? = null,
    trackHeight: Dp? = null,
) {
    val dragged by interactionSource.collectIsDraggedAsState()
    val formatted = valueLabel(value)
    val thickness = trackHeight ?: if (compact) 3.dp else 6.dp
    Column(modifier.fillMaxWidth()) {
        ExpandVisibility(visible = dragged && showValueBadge) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.glassAccent(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        formatted,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = glassAccentContentColor(),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            interactionSource = interactionSource,
            thumb = {
                val diameter = if (compact) 12.dp else 20.dp
                val zoom = animateFloatAsState(
                    if (dragged) 1f + 2f / diameter.value else 1f,
                    motionSpec(tween(140)), label = "slider-thumb",
                )
                Box(
                    Modifier.size(diameter).graphicsLayer { scaleX = zoom.value; scaleY = zoom.value }
                        .background(if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                )
            },
            track = { state ->
                if (trackBrush != null) {
                    Box(Modifier.fillMaxWidth().height(thickness).clip(CircleShape).background(trackBrush))
                } else {
                    val scheme = MaterialTheme.colorScheme
                    val fraction = ((state.value - valueRange.start) / (valueRange.endInclusive - valueRange.start))
                        .takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                    Box(Modifier.fillMaxWidth().height(thickness).background(scheme.onSurface.copy(alpha = 0.15f), CircleShape)) {
                        Box(Modifier.fillMaxWidth(fraction).height(thickness).background(scheme.primary.copy(alpha = if (enabled) 1f else 0.4f), CircleShape))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().semantics { stateDescription = formatted },
        )
    }
}
