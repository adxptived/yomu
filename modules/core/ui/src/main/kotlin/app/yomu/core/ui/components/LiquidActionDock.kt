package app.yomu.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A tool strip, its round action, and an optional stacked panel share one liquid glass blur mask. */
@Composable
fun LiquidActionDock(
    diameter: Dp,
    backdrop: GlassBackdrop,
    onAction: () -> Unit,
    action: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    underlay: Modifier = Modifier,
    panelShape: Shape = MaterialTheme.shapes.extraLarge,
    panelSpacing: Dp = 8.dp,
    panelUnderlay: Modifier = Modifier,
    panelModifier: Modifier = Modifier,
    panelAccept: (Offset) -> Boolean = { true },
    panel: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    // The blur layer uses coordinates local to this dock, even if the app dock
    // is still composed during a navigation transition.
    val group = if (supportsGlassMaterial()) remember { GlassSurfaceGroup() } else null
    val panelMaterial = if (panel != null) rememberGlassMaterial(group, backdrop, shape = panelShape) else null
    val dock = rememberGlassMaterial(group, backdrop)
    val button = rememberGlassMaterial(group, backdrop)
    val interaction = remember { MutableInteractionSource() }
    Box(modifier.fillMaxWidth()) {
        if (group != null) Spacer(Modifier.matchParentSize().joinedGlass(group, backdrop))
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(panelSpacing),
        ) {
            if (panel != null) {
                Box(
                    panelModifier
                        .fillMaxWidth()
                        .glassPanelPull(accept = panelAccept, material = panelMaterial)
                        .clip(panelShape),
                ) {
                    Spacer(
                        Modifier.matchParentSize()
                            .unjoinedGlass(panelMaterial)
                            .then(panelUnderlay)
                            .glassFinish(GlassFinishRole.Dock, panelShape, backdrop),
                    )
                    panel()
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(FloatingNavBarDefaults.actionGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).glassDockPull(dock).clip(CircleShape)) {
                    Spacer(
                        Modifier.matchParentSize().unjoinedGlass(dock).then(underlay)
                            .glassFinish(GlassFinishRole.Dock, CircleShape, backdrop),
                    )
                    content()
                }
                Box(
                    Modifier.size(diameter).dockActionPull(interaction, button).clip(CircleShape)
                        .clickable(interaction, glassIndication(), role = Role.Button, onClick = onAction),
                    contentAlignment = Alignment.Center,
                ) {
                    Spacer(
                        Modifier.matchParentSize().unjoinedGlass(button).then(underlay)
                            .glassFinish(GlassFinishRole.Dock, CircleShape, backdrop),
                    )
                    action()
                }
            }
        }
    }
}
