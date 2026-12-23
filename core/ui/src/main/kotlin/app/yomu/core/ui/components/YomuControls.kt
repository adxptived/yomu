package app.yomu.core.ui.components

import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SelectableChipColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.isDarkScheme

@Composable
fun YomuFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    shape: Shape = if (LocalSheetDismiss.current != null) MaterialTheme.shapes.small else CircleShape,
    colors: SelectableChipColors? = null,
    selectedFill: Color? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val interaction = remember { MutableInteractionSource() }
    val normal = scheme.onSurface.copy(alpha = if (dark) 0.075f else 0.055f)
    val active = selectedFill ?: if (LocalInsideSheet.current) {
        scheme.primary.copy(alpha = if (dark) 0.22f else 0.16f)
    } else {
        scheme.glassSelection()
    }
    val palette = colors ?: FilterChipDefaults.filterChipColors(
        containerColor = if (LocalInsideSheet.current) Color.Transparent else normal,
        labelColor = scheme.onSurfaceVariant,
        iconColor = scheme.onSurfaceVariant,
        selectedContainerColor = if (LocalInsideSheet.current) Color.Transparent else active,
        selectedLabelColor = scheme.onSurface,
        selectedLeadingIconColor = if (LocalInsideSheet.current) scheme.primary else scheme.onSurface,
    )
    val fill = if (selected) active else normal
    val sheen = LocalInsideSheet.current
    GlassControlSurface(modifier, interaction, fill, shape, enabled) { surface, joined ->
        val painted = if (sheen && !joined) {
            surface
                .clip(shape)
                .background(fill)
                .glassReflection(
                    GlassFinishRole.Tool,
                    shape,
                    dark,
                    rimTint = if (selected) scheme.primary.copy(alpha = if (dark) 0.26f else 0.18f) else Color.Transparent,
                    compactEdges = true,
                )
        } else surface
        FilterChip(
            selected = selected,
            onClick = onClick,
            label = label,
            modifier = painted,
            enabled = enabled,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            interactionSource = interaction,
            shape = shape,
            border = null,
            colors = if (joined) palette.copy(
                containerColor = Color.Transparent,
                selectedContainerColor = Color.Transparent,
            ) else palette,
        )
    }
}

@Composable
fun YomuInputChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    shape: Shape = if (LocalSheetDismiss.current != null) MaterialTheme.shapes.small else CircleShape,
    colors: SelectableChipColors? = null,
    selectedFill: Color? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val interaction = remember { MutableInteractionSource() }
    val normal = scheme.onSurface.copy(alpha = if (dark) 0.075f else 0.055f)
    val active = selectedFill ?: if (LocalInsideSheet.current) {
        scheme.primary.copy(alpha = if (dark) 0.22f else 0.16f)
    } else {
        scheme.glassSelection()
    }
    val palette = colors ?: InputChipDefaults.inputChipColors(
        containerColor = if (LocalInsideSheet.current) Color.Transparent else normal,
        labelColor = scheme.onSurfaceVariant,
        selectedContainerColor = if (LocalInsideSheet.current) Color.Transparent else active,
        selectedLabelColor = scheme.onSurface,
        selectedLeadingIconColor = if (LocalInsideSheet.current) scheme.primary else scheme.onSurface,
    )
    val fill = if (selected) active else normal
    val sheen = LocalInsideSheet.current
    GlassControlSurface(modifier, interaction, fill, shape, enabled) { surface, joined ->
        val painted = if (sheen && !joined) {
            surface
                .clip(shape)
                .background(fill)
                .glassReflection(
                    GlassFinishRole.Tool,
                    shape,
                    dark,
                    rimTint = if (selected) scheme.primary.copy(alpha = if (dark) 0.26f else 0.18f) else Color.Transparent,
                    compactEdges = true,
                )
        } else surface
        InputChip(
            selected = selected,
            onClick = onClick,
            label = label,
            modifier = painted,
            enabled = enabled,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            interactionSource = interaction,
            shape = shape,
            border = null,
            colors = if (joined) palette.copy(
                containerColor = Color.Transparent,
                selectedContainerColor = Color.Transparent,
            ) else palette,
        )
    }
}

@Composable
fun YomuAssistChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val fill = scheme.onSurface.copy(alpha = if (dark) 0.08f else 0.055f)
    val shape = if (LocalSheetDismiss.current != null) MaterialTheme.shapes.small else CircleShape
    val sheen = LocalInsideSheet.current
    GlassControlSurface(modifier, interaction, fill, shape) { surface, joined ->
        val painted = if (sheen && !joined) {
            surface.clip(shape).background(fill).glassReflection(GlassFinishRole.Tool, shape, dark, compactEdges = true)
        } else surface
        AssistChip(
            onClick = onClick,
            label = label,
            modifier = painted,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            interactionSource = interaction,
            shape = shape,
            border = null,
            colors = AssistChipDefaults.assistChipColors(
                containerColor = if (joined || sheen) Color.Transparent else fill,
                labelColor = scheme.onSurface,
                leadingIconContentColor = scheme.onSurfaceVariant,
            ),
        )
    }
}

internal val LocalPairedAction = compositionLocalOf { false }

@Composable
fun YomuSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
    border: BorderStroke? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalPairedAction.current && border == null) {
        GlassButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val fill = scheme.onSurface.copy(alpha = 0.10f)
    val shape = ButtonDefaults.shape
    GlassControlSurface(modifier, interaction, fill, shape, enabled) { surface, joined ->
        val glass = !joined && enabled && border == null
        Button(
            onClick = onClick,
            modifier = if (glass) surface.clip(shape).background(fill).glassReflection(GlassFinishRole.Tool, shape, dark) else surface,
            enabled = enabled,
            border = if (joined) null else border,
            contentPadding = contentPadding,
            interactionSource = interaction,
            colors = ButtonDefaults.buttonColors(containerColor = if (joined || glass) Color.Transparent else fill, contentColor = scheme.onSurface),
        ) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center)) { content() }
        }
    }
}

@Composable
fun YomuSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val track = animateColorAsState(
        if (checked) scheme.primary else scheme.onSurface.copy(alpha = 0.22f),
        motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "switch-track",
    )
    val progress = animateFloatAsState(
        if (checked) 1f else 0f,
        motionSpec(tween(YomuMotion.SELECTION_MOVE_MS, easing = GlassEase)),
        label = "switch-thumb",
    )
    val target = if (onCheckedChange == null) Modifier else Modifier.size(48.dp).toggleable(
        value = checked,
        enabled = enabled,
        role = Role.Switch,
        interactionSource = interaction,
        indication = null,
        onValueChange = onCheckedChange,
    )
    Box(modifier.then(target).alpha(if (enabled) 1f else 0.42f), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(42.dp, 24.dp)
                .glassControlPress(interaction, track.value, Modifier.background(track.value, CircleShape), enabled)
                .padding(3.dp),
        ) {
            Box(
                Modifier.offset { IntOffset((18.dp.toPx() * progress.value).roundToInt(), 0) }
                    .size(18.dp).drawBehind {
                        val t = progress.value
                        if (t > 0f && t < 1f) drawCircle(
                            Color.White.copy(alpha = .42f * t * (1f - t)), radius = 12.dp.toPx(),
                        )
                    }.background(if (checked) scheme.onPrimary else Color.White, CircleShape),
            )
        }
    }
}

@Composable
fun YomuDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    equalActions: Boolean = true,
) {
    YomuSheet(onDismiss = onDismissRequest) {
        Column(
            Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (icon != null || title != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    icon?.invoke()
                    ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)) {
                        title?.invoke()
                    }
                }
            }
            if (text != null) {
                Box(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
                }
            }
            if (equalActions && dismissButton != null) {
                GlassActionRow(secondary = dismissButton, primary = confirmButton)
            } else FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}

/** Equal glass actions for forms, cards and sheets. The primary action follows the secondary one. */
@Composable
fun GlassActionRow(secondary: @Composable () -> Unit, primary: @Composable () -> Unit) {
    // Match the taller label, including when a translation wraps to a second line.
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val slot = Modifier.weight(1f).fillMaxHeight()
        CompositionLocalProvider(LocalPairedAction provides true) {
            Box(slot.heightIn(min = 48.dp), propagateMinConstraints = true) { secondary() }
            Box(slot.heightIn(min = 48.dp), propagateMinConstraints = true) { primary() }
        }
    }
}
