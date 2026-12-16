package app.yomu.core.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip

/**
 * A tab with a readable unselected state: Material's [Tab] paints selected and unselected labels in the same colour,
 * so only the thin indicator tells them apart.
 */
@Composable
fun YomuTab(
    selected: Boolean,
    onClick: () -> Unit,
    text: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    highlight: Boolean = true,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val fill = animateColorAsState(
        ink.copy(alpha = if (selected && highlight) 0.12f else 0f),
        motionSpec(tween(280, easing = GlassEase)),
        label = "tab-selection",
    )
    Tab(
        selected = selected,
        onClick = onClick,
        modifier = modifier.padding(horizontal = 2.dp).clip(CircleShape).background(fill.value, CircleShape),
        text = text,
        icon = icon,
        selectedContentColor = ink,
        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
