package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.LocalIsAmoled
import app.yomu.core.ui.theme.isDarkScheme

@Composable
fun SettingsGroup(active: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val insideSheet = LocalInsideSheet.current
    val dark = isDarkScheme()
    val shape = MaterialTheme.shapes.large
    val restColor = if (insideSheet) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.065f else 0.042f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val containerColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary.copy(alpha = if (insideSheet) 0.16f else 0.12f)
        else restColor,
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "settings-group-color",
    )
    Surface(
        shape = shape,
        color = containerColor,
        border = if (insideSheet) null else yomuCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l, vertical = Dimens.xs + Dimens.xxs)
            .then(if (insideSheet) Modifier.glassSheetCardRim(shape, dark) else Modifier),
    ) {
        Column(content = content)
    }
}

/** Subtle outline on pure-black AMOLED surfaces so flat tonal cards remain crisp against pure black. */
@Composable
fun yomuCardBorder(alpha: Float = 0.35f): BorderStroke? =
    if (LocalIsAmoled.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = alpha)) else null

/** Flat tonal container card of the Yomu design code (24dp corners, zero drop shadow, optional AMOLED outline). */
@Composable
fun YomuCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    border: BorderStroke? = yomuCardBorder(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = color,
        contentColor = contentColor,
        border = border,
    ) {
        Column(content = content)
    }
}

/** Interactive flat tonal container card with shape-clipped ripple and unified corner tokens. */
@Composable
fun YomuCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.large,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    border: BorderStroke? = yomuCardBorder(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.glassCardPress(interaction),
        shape = shape,
        color = color,
        contentColor = contentColor,
        border = border,
    ) {
        Column(content = content)
    }
}

/** Compact flat tonal card (18dp corners, `surfaceContainerLow`) for rows, secondary panels and dense lists. */
@Composable
fun YomuCompactCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    border: BorderStroke? = yomuCardBorder(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = color,
        contentColor = contentColor,
        border = border,
    ) {
        Column(content = content)
    }
}

/** Interactive compact flat tonal card with shape-clipped ripple. */
@Composable
fun YomuCompactCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.medium,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    border: BorderStroke? = yomuCardBorder(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier.glassCardPress(interaction),
        shape = shape,
        color = color,
        contentColor = contentColor,
        border = border,
    ) {
        Column(content = content)
    }
}

/**
 * Unified section header across all screens: optional leading icon (or custom [leading]), title, tonal count pill,
 * optional trailing "actionLabel →" button, and optional extra [trailing] controls.
 */
@Composable
fun YomuSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    count: Int? = null,
    countLabel: String? = null,
    accentBadge: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = Dimens.l),
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        when {
            leading != null -> leading()
            icon != null -> Box(
                modifier = Modifier
                    .size(36.dp)
                    .glassFinish(GlassFinishRole.Tool, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            val badgeText = countLabel ?: count?.toString()
            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .then(
                            if (accentBadge) Modifier.glassAccent(CircleShape)
                            else Modifier.glassFinish(GlassFinishRole.Tool, CircleShape),
                        )
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val badgeStyle = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    )
                    val badgeColor = if (accentBadge) glassAccentContentColor()
                    else MaterialTheme.colorScheme.onSurfaceVariant
                    if (countLabel == null && count != null) {
                        AnimatedCounter(count = count, style = badgeStyle, color = badgeColor)
                    } else {
                        Text(
                            text = badgeText,
                            style = badgeStyle,
                            color = badgeColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        if (actionLabel != null && onAction != null) {
            GlassPill(onClick = onAction) {
                val pillInteraction = LocalGlassPillInteraction.current
                val chevronMotion = if (pillInteraction != null) Modifier.actionChevronPress(pillInteraction) else Modifier
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    Icon(
                        imageVector = ActionIcons.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.padding(start = Dimens.xs).size(16.dp).then(chevronMotion),
                    )
                }
            }
        }
        trailing?.invoke(this)
    }
}
