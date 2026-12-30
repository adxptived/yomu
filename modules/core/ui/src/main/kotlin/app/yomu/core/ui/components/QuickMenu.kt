package app.yomu.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** One entry of a long-press menu. */
data class QuickMenuItem(
    val key: String,
    val icon: ImageVector,
    val label: String,
    val tint: Color? = null,
    val destructive: Boolean = false,
    val shortLabel: String? = null,
    val onClick: () -> Unit,
)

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
    dragSelect: Boolean = false,
    state: RadialState? = null,
    focusable: Boolean = true,
    backdrop: HazeState? = null,
    avoidRect: Rect? = null,
) {
    if (items.isEmpty()) return
    if (radial) {
        val latestItems by rememberUpdatedState(items)
        val resolvedState = state ?: remember(items.map { it.copy(onClick = EmptyAction) }, anchor, title) {
            RadialState(anchor, items.map { item ->
                RadialAction(item.icon, item.label, destructive = item.destructive, tint = item.tint, shortLabel = item.shortLabel) {
                    latestItems.firstOrNull { it.key == item.key }?.onClick?.invoke()
                }
            }, title)
        }
        RadialMenu(
            state = resolvedState,
            dragSelect = dragSelect,
            onDismiss = onDismiss,
            onActionChosen = onActionChosen,
            focusable = focusable,
            backdrop = backdrop,
        )
        return
    }
    val reduce = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(reduce) {
        if (reduce) progress.snapTo(1f) else progress.animateTo(1f, tween(YomuMotion.MENU_OPEN_MS, easing = YomuMotion.ScreenEase))
    }
    val dismiss by rememberUpdatedState(onDismiss)
    val chosen by rememberUpdatedState(onActionChosen)
    fun closeWith(after: () -> Unit) {
        if (closing) return
        closing = true
        if (reduce) {
            after()
            return
        }
        scope.launch {
            progress.animateTo(0f, tween(YomuMotion.MENU_CLOSE_MS, easing = GlassEase))
            after()
        }
    }
    // The popup must cover the whole window: [anchor] is in window coordinates and the list is placed from it.
    Popup(
        popupPositionProvider = WindowOrigin,
        onDismissRequest = { closeWith(dismiss) },
        properties = PopupProperties(focusable = true, clippingEnabled = false, usePlatformDefaultWidth = false),
    ) {
        val p = progress.value
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.14f * p))
                .pointerInput(Unit) { detectTapGestures { closeWith(dismiss) } },
        ) {
            ListMenu(anchor, avoidRect, items, p, title) { runAction ->
                closeWith {
                    chosen()
                    runAction()
                }
            }
        }
    }
}

@Composable
private fun ListMenu(
    anchor: Offset,
    avoidRect: Rect?,
    items: List<QuickMenuItem>,
    progress: Float,
    title: String?,
    onSelect: (() -> Unit) -> Unit,
) {
    val density = LocalDensity.current
    val margin = with(density) { 12.dp.roundToPx() }
    val handleGap = with(density) { 36.dp.roundToPx() }
    val topSafe = with(density) { 48.dp.roundToPx() }
    Layout(
        content = {
            Surface(
                shape = DropdownShape,
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 0.dp,
                modifier = Modifier.widthIn(min = 200.dp, max = 300.dp).heightIn(max = 460.dp),
            ) {
                val scrub = remember { MenuScrubState() }
                val scrollState = rememberScrollState()
                val haptic = rememberHaptic()
                MenuContent(scrub) {
                    Box(
                        Modifier
                            .glassDropdownFinish(DropdownShape)
                            .verticalMenuScrub(scrub, scrollState, haptic),
                    ) {
                        Column(Modifier.verticalScroll(scrollState).padding(vertical = 6.dp)) {
                            if (title != null) {
                                Text(
                                    title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            items.forEach { item ->
                                YomuMenuItem(
                                    text = item.label,
                                    icon = item.icon,
                                    iconTint = item.tint,
                                    destructive = item.destructive,
                                    onClick = { onSelect(item.onClick) },
                                )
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
            val y = if (avoidRect != null) {
                val avoidTop = avoidRect.top.roundToInt().coerceIn(0, constraints.maxHeight)
                val avoidBottom = avoidRect.bottom.roundToInt().coerceIn(avoidTop, constraints.maxHeight)
                val maxY = (constraints.maxHeight - placeable.height - verticalMargin).coerceAtLeast(0)
                val minY = topSafe.coerceAtMost(maxY)
                val above = avoidTop - placeable.height - verticalMargin
                val below = avoidBottom + handleGap
                val spaceAbove = (avoidTop - minY).coerceAtLeast(0)
                val spaceBelow = (constraints.maxHeight - verticalMargin - avoidBottom).coerceAtLeast(0)
                when {
                    above >= minY -> above
                    below <= maxY -> below
                    spaceAbove >= spaceBelow -> minY
                    else -> maxY
                }
            } else if (anchor.isSpecified) {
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
