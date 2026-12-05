package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Glass-ready menu wrapper with consistent motion and item spacing. */
@Composable
fun ExpressiveMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    items: List<ExpressiveMenuItem>,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(motionSpec()) + scaleIn(motionSpec(), initialScale = .9f),
            exit = fadeOut(motionSpec()) + scaleOut(motionSpec(), targetScale = .9f),
        ) {
            Column {
                items.forEach { item ->
                    DropdownMenuItem(
                        text = { androidx.compose.material3.Text(item.label) },
                        onClick = { item.onClick(); onDismissRequest() },
                        enabled = item.enabled,
                    )
                }
            }
        }
    }
}

data class ExpressiveMenuItem(val label: String, val enabled: Boolean = true, val onClick: () -> Unit)
