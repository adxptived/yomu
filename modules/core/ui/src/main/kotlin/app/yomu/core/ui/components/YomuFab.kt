package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState

/**
 * Liquid Glass floating action button with smooth [YomuMotion.FAB_MORPH_MS] label expand/collapse
 * preserving [GlassFinishRole.Dock], `liquidPull`, and accessibility (the label is exposed on the icon too).
 */
@Composable
fun YomuFab(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    backdrop: HazeState? = null,
    iconContent: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val reduce = LocalReduceMotion.current
    val contentColor = MaterialTheme.colorScheme.onSurface
    val finishBackdrop = backdrop?.let { GlassBackdrop.Capture(it) } ?: GlassBackdrop.AlreadyBlurred
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 56.dp)
            .glassFinishedPress(interaction, GlassFinishRole.Dock, finishBackdrop)
            .clickable(
                interactionSource = interaction,
                indication = glassIndication(),
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).actionIconPress(interaction), contentAlignment = Alignment.Center) {
                    if (iconContent != null) iconContent()
                    else Icon(icon, contentDescription = text, modifier = Modifier.size(24.dp))
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = if (reduce) {
                        EnterTransition.None
                    } else {
                        expandHorizontally(
                            animationSpec = tween(YomuMotion.FAB_MORPH_MS, easing = YomuMotion.IconEase),
                            expandFrom = Alignment.Start,
                        ) + fadeIn(tween(YomuMotion.FAB_MORPH_MS / 2, easing = YomuMotion.IconEase))
                    },
                    exit = if (reduce) {
                        ExitTransition.None
                    } else {
                        shrinkHorizontally(
                            animationSpec = tween(YomuMotion.COLLAPSE_MS, easing = YomuMotion.IconEase),
                            shrinkTowards = Alignment.Start,
                        ) + fadeOut(tween(YomuMotion.CONTENT_EXIT_MS, easing = GlassEase))
                    },
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
            }
        }
    }
}
