package app.yomu.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

/** One entry of a long-press menu. */
data class QuickMenuItem(val key: String, val icon: ImageVector, val label: String, val tint: Color? = null, val onClick: () -> Unit)

/** The popup covers the whole window; its content is placed in window coordinates. */
private object WindowOrigin : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

/**
 * Long-press menu at [anchor] (window coordinates): the shared [RadialMenu] wheel for [radial], or a list next to the
 * finger. A tap outside closes it. The wheel is the same one the library, the manga pages and the audio player use.
 */
@Composable
fun QuickActionMenu(
    radial: Boolean,
    anchor: Offset,
    items: List<QuickMenuItem>,
    onDismiss: () -> Unit,
    title: String? = null,
    onActionChosen: () -> Unit = onDismiss,
) {
    if (items.isEmpty()) return
    if (radial) {
        val latestItems by rememberUpdatedState(items)
        val state = remember(items.map { it.copy(onClick = EmptyAction) }, anchor, title) {
            RadialState(anchor, items.map { item ->
                RadialAction(item.icon, item.label, tint = item.tint) {
                    latestItems.firstOrNull { it.key == item.key }?.onClick?.invoke()
                }
            }, title)
        }
        RadialMenu(state = state, dragSelect = false, onDismiss = onDismiss, onActionChosen = onActionChosen)
        return
    }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    // Reduced motion: the menu is there at once; the items are tappable from the first frame either way.
    val reduce = LocalReduceMotion.current
    val progress by animateFloatAsState(
        if (shown) 1f else 0f,
        if (reduce) snap() else spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "quickMenu",
    )
    // The popup must cover the whole window: [anchor] is in window coordinates and the list is placed from it.
    val dismiss by rememberUpdatedState(onDismiss)
    Popup(
        popupPositionProvider = WindowOrigin,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, clippingEnabled = false, usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.12f * progress))
                .pointerInput(Unit) { detectTapGestures { dismiss() } },
        ) {
            ListMenu(anchor, items, progress, title, onActionChosen)
        }
    }
}

@Composable
private fun ListMenu(anchor: Offset, items: List<QuickMenuItem>, progress: Float, title: String?, onActionChosen: () -> Unit) {
    val margin = with(LocalDensity.current) { 12.dp.roundToPx() }
    Layout(
        content = {
            Surface(
                shape = MaterialTheme.shapes.large,
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                modifier = Modifier.widthIn(min = 200.dp, max = 300.dp).heightIn(max = 460.dp),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                    if (title != null) {
                        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                    items.forEach { item ->
                        Surface(onClick = { onActionChosen(); item.onClick() }, color = Color.Transparent) {
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Icon(item.icon, null, tint = item.tint ?: MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(item.label, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val horizontalMargin = margin.coerceAtMost(constraints.maxWidth / 2)
        val verticalMargin = margin.coerceAtMost(constraints.maxHeight / 2)
        val placeable = measurables.first().measure(
            constraints.copy(
                minWidth = 0,
                minHeight = 0,
                maxWidth = constraints.maxWidth - horizontalMargin * 2,
                maxHeight = constraints.maxHeight - verticalMargin * 2,
            ),
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            val centerX = if (anchor.isSpecified) anchor.x.roundToInt().coerceIn(0, constraints.maxWidth) else constraints.maxWidth / 2
            val x = (centerX - placeable.width / 2).coerceIn(horizontalMargin, constraints.maxWidth - placeable.width - horizontalMargin)
            val y = if (anchor.isSpecified) {
                val anchorY = anchor.y.roundToInt().coerceIn(0, constraints.maxHeight)
                val below = anchorY + verticalMargin
                val maxY = constraints.maxHeight - placeable.height - verticalMargin
                if (below <= maxY) below else (anchorY - placeable.height - verticalMargin).coerceIn(verticalMargin, maxY)
            } else {
                (constraints.maxHeight - placeable.height) / 2
            }
            // The reveal grows from the anchor: horizontally from the finger, vertically from the edge nearest to it.
            val originX = if (anchor.isSpecified && placeable.width > 0) ((anchor.x - x) / placeable.width).coerceIn(0f, 1f) else 0.5f
            val originY = if (anchor.isSpecified && anchor.y < y) 0f else 1f
            placeable.placeWithLayer(x, y) {
                alpha = progress
                scaleX = 0.9f + 0.1f * progress
                scaleY = 0.9f + 0.1f * progress
                transformOrigin = TransformOrigin(originX, originY)
            }
        }
    }
}

private val EmptyAction: () -> Unit = {}
