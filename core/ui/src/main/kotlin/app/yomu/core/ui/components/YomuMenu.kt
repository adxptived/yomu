package app.yomu.core.ui.components

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/**
 * Unified overflow and context dropdown menu styled to the Yomu design code (18dp corners, tonal high surface,
 * subtle edge) with expansion and collapse around its anchor.
 */
@Composable
fun YomuDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 4.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val transitionState = remember { MutableTransitionState(false) }
    LaunchedEffect(expanded) { transitionState.targetState = expanded }
    if (!expanded && !transitionState.currentState && !transitionState.targetState) return

    val density = LocalDensity.current
    val origin = remember { floatArrayOf(1f, 0f) }
    val positionProvider = remember(density, offset) {
        YomuMenuPositionProvider(density = density, offset = offset, origin = origin)
    }
    val transition = rememberTransition(transitionState, label = "yomu-menu")
    val scale by transition.animateFloat(
        transitionSpec = {
            when {
                reduce -> snap()
                targetState -> tween(YomuMotion.MENU_OPEN_MS, easing = GlassEase)
                else -> tween(YomuMotion.MENU_CLOSE_MS, easing = GlassEase)
            }
        },
        label = "menu-scale",
    ) { shown -> if (shown) 1f else 0.54f }
    val alpha by transition.animateFloat(
        transitionSpec = {
            when {
                reduce -> snap()
                targetState -> tween(300, easing = GlassEase)
                else -> tween(270, delayMillis = 60, easing = GlassEase)
            }
        },
        label = "menu-alpha",
    ) { shown -> if (shown) 1f else 0f }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                    transformOrigin = TransformOrigin(origin[0], origin[1])
                }
                .widthIn(min = 168.dp, max = 280.dp)
                .width(IntrinsicSize.Max),
            shape = MaterialTheme.shapes.medium,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            val finish = Modifier.glassFinish(GlassFinishRole.Menu, MaterialTheme.shapes.medium)
            Column(
                modifier = finish
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                content = content,
            )
        }
    }
}

@Immutable
private class YomuMenuPositionProvider(
    private val density: Density,
    private val offset: DpOffset,
    private val origin: FloatArray,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val marginPx = with(density) { 8.dp.roundToPx() }
        val offsetXPx = with(density) { offset.x.roundToPx() }
        val offsetYPx = with(density) { offset.y.roundToPx() }
        val ltr = layoutDirection == LayoutDirection.Ltr
        val directedOffsetX = if (ltr) offsetXPx else -offsetXPx

        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val toStart = anchorBounds.left + directedOffsetX
        val toEnd = anchorBounds.right - popupContentSize.width + directedOffsetX
        val rawX = if (ltr) {
            if (toStart + popupContentSize.width <= windowSize.width - marginPx) toStart else toEnd
        } else {
            if (toEnd >= marginPx) toEnd else toStart
        }
        val x = rawX.coerceIn(marginPx, maxX)

        val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
        val below = anchorBounds.bottom + offsetYPx
        val above = anchorBounds.top - popupContentSize.height - offsetYPx
        val y = when {
            below + popupContentSize.height <= windowSize.height - marginPx -> below
            above >= marginPx -> above
            else -> below.coerceIn(marginPx, maxY)
        }

        val anchorCenterX = (anchorBounds.left + anchorBounds.right) / 2f
        origin[0] = if (popupContentSize.width > 0) {
            ((anchorCenterX - x) / popupContentSize.width.toFloat()).coerceIn(0f, 1f)
        } else {
            0.5f
        }
        origin[1] = if (y >= anchorBounds.top) 0f else 1f
        return IntOffset(x, y)
    }
}

/** Standard item for [YomuDropdownMenu] with consistent selection checkmark and destructive error tinting. */
@Composable
fun YomuMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = when {
        destructive -> MenuDefaults.itemColors(
            textColor = MaterialTheme.colorScheme.error,
            leadingIconColor = MaterialTheme.colorScheme.error,
            trailingIconColor = MaterialTheme.colorScheme.error,
        )
        selected -> MenuDefaults.itemColors(
            textColor = MaterialTheme.colorScheme.primary,
            leadingIconColor = MaterialTheme.colorScheme.primary,
            trailingIconColor = MaterialTheme.colorScheme.primary,
        )
        else -> MenuDefaults.itemColors()
    }
    val resolvedTrailing: (@Composable () -> Unit)? = when {
        trailing != null -> trailing
        selected -> ({ Icon(Icons.Filled.Check, contentDescription = null) })
        else -> null
    }
    DropdownMenuItem(
        text = { Text(text) },
        onClick = onClick,
        modifier = modifier,
        leadingIcon = icon?.let { vector -> { Icon(vector, contentDescription = null) } },
        trailingIcon = resolvedTrailing,
        enabled = enabled,
        colors = colors,
    )
}
