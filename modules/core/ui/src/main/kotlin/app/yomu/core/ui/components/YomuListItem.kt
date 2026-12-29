package app.yomu.core.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.Dimens

/**
 * Unified list row replacement for Material [androidx.compose.material3.ListItem].
 * Uses Yomu spacing, minimum 48 dp touch target, and optional [pressPulse] feedback.
 */
@Composable
fun YomuListItem(
    headlineContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    overlineContent: (@Composable () -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    containerColor: Color = Color.Transparent,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    shape: Shape = RoundedCornerShape(Dimens.m),
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = Dimens.l, vertical = Dimens.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            if (leadingContent != null) {
                CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
                    val motion = if (enabled && onClick != null) Modifier.actionIconPress(interaction) else Modifier
                    Box(motion, contentAlignment = Alignment.Center) { leadingContent() }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (overlineContent != null) {
                    CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
                        ProvideTextStyle(MaterialTheme.typography.labelSmall) { overlineContent() }
                    }
                }
                CompositionLocalProvider(LocalContentColor provides contentColor) {
                    ProvideTextStyle(MaterialTheme.typography.bodyLarge) { headlineContent() }
                }
                if (supportingContent != null) {
                    CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
                        ProvideTextStyle(MaterialTheme.typography.bodyMedium) { supportingContent() }
                    }
                }
            }
            if (trailingContent != null) {
                CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
                    Box(contentAlignment = Alignment.Center) { trailingContent() }
                }
            }
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interaction,
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            modifier = modifier.fillMaxWidth().pressPulse(interaction, enabled = enabled, scaleOnPress = false, pulseShape = shape),
            content = rowContent,
        )
    } else {
        Surface(
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            modifier = modifier.fillMaxWidth(),
            content = rowContent,
        )
    }
}
