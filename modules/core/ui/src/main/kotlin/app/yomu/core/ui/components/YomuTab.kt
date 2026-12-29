package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Liquid Glass pill tab used inside scrollable tab strips (Annotations, Editor, Catalog):
 * keeps `Role.Tab` and `selected` semantics while matching [PillTabRow]'s compact 36 dp pill
 * proportions with centered label text and a 48 dp accessible touch target.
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
    val interaction = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    val scheme = MaterialTheme.colorScheme
    val accented = selected && highlight
    val accentInk = glassAccentContentColor()
    val fg by animateColorAsState(
        targetValue = when {
            accented -> accentInk
            selected -> scheme.onSurface
            else -> scheme.onSurfaceVariant
        },
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_MOVE_MS, easing = GlassEase)),
        label = "tab-fg",
    )
    Box(
        modifier = modifier.minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .then(
                    if (highlight) {
                        Modifier.glassBarControl(
                            source = interaction,
                            role = if (accented) GlassFinishRole.Tool else GlassFinishRole.Search,
                            accent = accented,
                        )
                    } else {
                        Modifier.glassCardPress(interaction)
                    },
                )
                .selectable(
                    selected = selected,
                    role = Role.Tab,
                    interactionSource = interaction,
                    indication = glassIndication(),
                    onClick = {
                        haptic.tick()
                        onClick()
                    },
                )
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            CompositionLocalProvider(LocalContentColor provides fg) {
                if (icon != null) Box(Modifier.selectionLift(selected)) { icon() }
                ProvideTextStyle(
                    MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                ) {
                    text()
                }
            }
        }
    }
}
