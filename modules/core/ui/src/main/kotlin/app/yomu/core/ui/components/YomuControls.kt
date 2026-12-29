package app.yomu.core.ui.components

import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor
import kotlin.math.roundToInt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults.textButtonColors
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    shape: Shape = CircleShape,
    colors: SelectableChipColors? = null,
    selectedFill: Color? = null,
    destructive: Boolean = false,
    showLeadingIconOnlyWhenSelected: Boolean = false,
) {
    YomuGlassSelectableChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        showLeadingIconOnlyWhenSelected = showLeadingIconOnlyWhenSelected,
        trailingIcon = trailingIcon,
        shape = shape,
        destructive = destructive || (colors != null && selectedFill == MaterialTheme.colorScheme.errorContainer),
        selectedFill = selectedFill,
    )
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
    shape: Shape = CircleShape,
    colors: SelectableChipColors? = null,
    selectedFill: Color? = null,
    destructive: Boolean = false,
) {
    YomuGlassSelectableChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = shape,
        destructive = destructive || (colors != null && selectedFill == MaterialTheme.colorScheme.errorContainer),
        selectedFill = selectedFill,
    )
}

@Composable
private fun YomuGlassSelectableChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    leadingIcon: (@Composable () -> Unit)?,
    trailingIcon: (@Composable () -> Unit)?,
    shape: Shape,
    destructive: Boolean,
    selectedFill: Color?,
    showLeadingIconOnlyWhenSelected: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val interaction = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    val useDestructive = selected && destructive
    val useCustomFill = selected && !destructive && selectedFill != null
    val accentInk = glassAccentContentColor()
    val destructiveInk = glassDestructiveContentColor()
    val labelColor by animateColorAsState(
        targetValue = when {
            !enabled -> scheme.onSurface.copy(alpha = 0.38f)
            useDestructive -> destructiveInk
            useCustomFill -> contentColorFor(selectedFill!!).takeIf { it != Color.Unspecified } ?: scheme.onSurface
            selected -> accentInk
            else -> scheme.onSurfaceVariant
        },
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_MOVE_MS, easing = GlassEase)),
        label = "chip-label",
    )
    val glassModifier = when {
        useDestructive -> Modifier
            .glassCardPress(interaction)
            .clip(shape)
            .glassDestructive(shape)
        useCustomFill -> Modifier
            .glassCardPress(interaction)
            .clip(shape)
            .background(selectedFill!!)
            .glassReflection(GlassFinishRole.Tool, shape, dark)
        shape == CircleShape -> Modifier.glassBarControl(
            source = interaction,
            role = if (selected) GlassFinishRole.Tool else GlassFinishRole.Search,
            accent = selected,
            enabled = enabled,
        )
        else -> Modifier
            .glassCardPress(interaction)
            .clip(shape)
            .then(
                if (selected) Modifier.glassAccent(shape)
                else Modifier.glassFinish(GlassFinishRole.Search, shape),
            )
    }
    // Reserve the row 6 dp gap even while the selected icon is hidden.
    val startPad = when {
        leadingIcon == null -> 15.dp
        showLeadingIconOnlyWhenSelected -> 9.dp
        else -> 11.dp
    }
    val endPad = if (trailingIcon != null) 11.dp else 15.dp
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .then(glassModifier)
            .alpha(if (enabled) 1f else 0.55f)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.Checkbox,
                interactionSource = interaction,
                indication = glassIndication(),
                onClick = {
                    haptic.tick()
                    onClick()
                },
            )
            .padding(start = startPad, end = endPad, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides labelColor) {
                if (showLeadingIconOnlyWhenSelected) {
                    Box {
                        InlineActionVisibility(selected) {
                            Box(Modifier.padding(start = 2.dp).size(18.dp), contentAlignment = Alignment.Center) {
                                leadingIcon()
                            }
                        }
                    }
                } else {
                    Box(Modifier.size(18.dp).selectionLift(selected), contentAlignment = Alignment.Center) { leadingIcon() }
                }
            }
        }
        CompositionLocalProvider(LocalContentColor provides labelColor) {
            ProvideTextStyle(
                MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
            ) {
                label()
            }
        }
        if (trailingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides labelColor) {
                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { trailingIcon() }
            }
        }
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
    val haptic = rememberHaptic()
    val scheme = MaterialTheme.colorScheme
    val startPad = if (leadingIcon != null) 11.dp else 15.dp
    val endPad = if (trailingIcon != null) 11.dp else 15.dp
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .glassBarControl(interaction, GlassFinishRole.Search)
            .clickable(
                interactionSource = interaction,
                indication = glassIndication(),
                role = Role.Button,
                onClick = {
                    haptic.tick()
                    onClick()
                },
            )
            .padding(start = startPad, end = endPad, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leadingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides scheme.primary) {
                Box(Modifier.size(18.dp).actionIconPress(interaction), contentAlignment = Alignment.Center) { leadingIcon() }
            }
        }
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                label()
            }
        }
        if (trailingIcon != null) {
            CompositionLocalProvider(LocalContentColor provides scheme.onSurfaceVariant) {
                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { trailingIcon() }
            }
        }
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

/**
 * Liquid Glass replacement for Material [TextButton]: keeps a soft pill target, press pulse and 48 dp touch height.
 */
@Composable
fun YomuTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val fill = Color.Transparent
    GlassControlSurface(modifier.heightIn(min = 48.dp), interaction, fill, shape, enabled) { surface, _ ->
        TextButton(
            onClick = onClick,
            modifier = surface.pressPulse(interaction, enabled = enabled, scaleOnPress = true, pulseShape = shape),
            enabled = enabled,
            shape = shape,
            contentPadding = contentPadding,
            interactionSource = interaction,
            colors = textButtonColors(
                containerColor = Color.Transparent,
                contentColor = contentColor,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = scheme.onSurface.copy(alpha = 0.38f),
            ),
            content = content,
        )
    }
}

@Composable
fun YomuSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptic = rememberHaptic()
    val accentBg = yomuAccentContainerColor()
    val accentFg = yomuAccentContentColor()
    val track = animateColorAsState(
        if (checked) accentBg else scheme.onSurface.copy(alpha = 0.22f),
        motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "switch-track",
    )
    val progress = animateFloatAsState(
        if (checked) 1f else 0f,
        motionSpec(tween(YomuMotion.SELECTION_MOVE_MS, easing = GlassEase)),
        label = "switch-thumb",
    )
    val thumbStretch by animateDpAsState(
        targetValue = if (pressed && !LocalReduceMotion.current) 22.dp else 18.dp,
        animationSpec = motionSpec(YomuMotion.pressReturnSpring()),
        label = "switch-stretch",
    )
    val target = if (onCheckedChange == null) Modifier else Modifier.size(48.dp).toggleable(
        value = checked,
        enabled = enabled,
        role = Role.Switch,
        interactionSource = interaction,
        indication = null,
        onValueChange = {
            haptic.tick()
            onCheckedChange(it)
        },
    )
    Box(modifier.then(target).alpha(if (enabled) 1f else 0.42f), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(42.dp, 24.dp)
                .glassControlPress(interaction, track.value, Modifier.background(track.value, CircleShape), enabled)
                .padding(3.dp),
        ) {
            val extraWidth = (thumbStretch - 18.dp).coerceAtLeast(0.dp)
            Box(
                Modifier.offset {
                    val maxTravel = (18.dp - extraWidth).coerceAtLeast(0.dp)
                    IntOffset((maxTravel.toPx() * progress.value).roundToInt(), 0)
                }
                    .size(width = thumbStretch, height = 18.dp).drawBehind {
                        val t = progress.value
                        if (t > 0f && t < 1f) drawCircle(
                            Color.White.copy(alpha = .42f * t * (1f - t)), radius = 12.dp.toPx(),
                        )
                    }.background(if (checked) accentFg else Color.White, CircleShape),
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

/** Run the pending action once the sheet has finished closing. */
@Composable
fun YomuAlertDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmButton: @Composable (requestClose: (action: (() -> Unit)?) -> Unit) -> Unit,
    dismissButton: (@Composable (requestClose: () -> Unit) -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    var closing by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    YomuDialog(
        onDismissRequest = {
            val action = pendingAction
            pendingAction = null
            action?.invoke()
            onDismiss()
        },
        title = { Text(title, modifier) },
        text = text,
        dismissButton = dismissButton?.let { button ->
            { button(checkNotNull(LocalSheetDismiss.current)) }
        },
        confirmButton = {
            val hide = checkNotNull(LocalSheetDismiss.current)
            confirmButton { action ->
                if (!closing) {
                    closing = true
                    pendingAction = action
                    hide()
                }
            }
        },
    )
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
