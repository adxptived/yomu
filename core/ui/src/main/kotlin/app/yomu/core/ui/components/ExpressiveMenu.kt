package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** Glass-ready menu wrapper with consistent motion, optional icons and destructive tinting. */
@Composable
fun ExpressiveMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    items: List<ExpressiveMenuItem>,
) {
    val reduce = LocalReduceMotion.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = if (reduce) EnterTransition.None else fadeIn(motionSpec()) + scaleIn(motionSpec(), initialScale = .9f),
            exit = if (reduce) ExitTransition.None else fadeOut(motionSpec()) + scaleOut(motionSpec(), targetScale = .9f),
        ) {
            Column {
                items.forEach { item ->
                    val colors = if (item.destructive) {
                        MenuDefaults.itemColors(
                            textColor = MaterialTheme.colorScheme.error,
                            leadingIconColor = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        MenuDefaults.itemColors()
                    }
                    DropdownMenuItem(
                        text = { Text(item.label) },
                        leadingIcon = item.icon?.let { icon -> { Icon(icon, contentDescription = null) } },
                        colors = colors,
                        onClick = { item.onClick(); onDismissRequest() },
                        enabled = item.enabled,
                    )
                }
            }
        }
    }
}

data class ExpressiveMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)
