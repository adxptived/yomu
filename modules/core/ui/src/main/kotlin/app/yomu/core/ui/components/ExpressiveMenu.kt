package app.yomu.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Convenience menu wrapper built on [YomuDropdownMenu] + [YomuMenuItem] with consistent shape, outline and spring
 * reveal from the anchor.
 */
@Composable
fun ExpressiveMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    items: List<ExpressiveMenuItem>,
) {
    YomuDropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        items.forEach { item ->
            YomuMenuItem(
                text = item.label,
                icon = item.icon,
                selected = item.selected,
                destructive = item.destructive,
                enabled = item.enabled,
                onClick = {
                    item.onClick()
                    onDismissRequest()
                },
            )
        }
    }
}

data class ExpressiveMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)
