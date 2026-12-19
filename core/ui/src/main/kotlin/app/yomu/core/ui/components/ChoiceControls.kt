package app.yomu.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.ui.state.ToggleableState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** A null callback leaves input and accessibility to the enclosing row. */
@Composable
fun YomuCheckbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val target = if (onCheckedChange == null) modifier else {
        modifier.minimumInteractiveComponentSize().clip(CircleShape).toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange)
    }
    ChoiceMark(checked, multiple = true, modifier = target)
}

@Composable
fun YomuRadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val target = if (onClick == null) modifier else {
        modifier.minimumInteractiveComponentSize().clip(CircleShape).selectable(selected, role = Role.RadioButton, onClick = onClick)
    }
    ChoiceMark(selected, multiple = false, modifier = target)
}

@Composable
internal fun TabChoiceMark(state: ToggleableState) {
    ChoiceMark(state != ToggleableState.Off, multiple = true, modifier = Modifier, tab = state)
}

@Composable
private fun ChoiceMark(selected: Boolean, multiple: Boolean, modifier: Modifier, tab: ToggleableState? = null) {
    val fraction by animateFloatAsState(
        if (selected) 1f else 0f,
        motionSpec(tween(YomuMotion.SELECTION_MARK_MS, easing = GlassEase)),
        label = "choice",
    )
    val colors = MaterialTheme.colorScheme
    val shape = if (multiple && tab == null) RoundedCornerShape(7.dp) else CircleShape
    val ink = if (tab == null) colors.onSurface else colors.primary
    Box(modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(21.dp)
                .background(lerp(ink.copy(alpha = 0.04f), ink, fraction), shape)
                .border(1.5.dp, lerp(ink.copy(alpha = 0.58f), ink, fraction), shape),
            contentAlignment = Alignment.Center,
        ) {
            val mark = Modifier.graphicsLayer {
                alpha = fraction
                scaleX = 0.6f + 0.4f * fraction
                scaleY = scaleX
            }
            if (multiple) {
                Icon(if (tab == ToggleableState.Indeterminate) Icons.Filled.Remove else Icons.Filled.Check, null, mark.size(17.dp), tint = if (tab == null) colors.surface else colors.onPrimary)
            } else {
                Box(mark.size(9.dp).background(colors.surface, CircleShape))
            }
        }
    }
}
