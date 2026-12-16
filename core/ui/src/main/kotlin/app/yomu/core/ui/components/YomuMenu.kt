package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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

internal class MenuScrubEntry(
    var coords: LayoutCoordinates,
    var enabled: Boolean,
    var onClick: () -> Unit,
)

internal class MenuScrubState {
    var containerCoords: LayoutCoordinates? = null
    private val entries = LinkedHashMap<Any, MenuScrubEntry>()
    var hoveredId by mutableStateOf<Any?>(null)

    fun register(key: Any, coords: LayoutCoordinates, enabled: Boolean, onClick: () -> Unit) {
        val existing = entries[key]
        if (existing != null) {
            existing.coords = coords
            existing.enabled = enabled
            existing.onClick = onClick
        } else {
            entries[key] = MenuScrubEntry(coords, enabled, onClick)
        }
    }

    fun update(key: Any, enabled: Boolean, onClick: () -> Unit) {
        entries[key]?.let {
            it.enabled = enabled
            it.onClick = onClick
        }
    }

    fun unregister(key: Any) {
        entries.remove(key)
        if (hoveredId == key) hoveredId = null
    }

    fun entry(key: Any): MenuScrubEntry? = entries[key]

    fun findAt(localOffset: Offset, viewportWidth: Float): Any? {
        val container = containerCoords?.takeIf { it.isAttached } ?: return null
        if (viewportWidth > 0f && (localOffset.x < -24f || localOffset.x > viewportWidth + 24f)) return null
        for ((key, entry) in entries) {
            if (!entry.enabled || !entry.coords.isAttached) continue
            val box = container.localBoundingBoxOf(entry.coords, clipBounds = false)
            if (localOffset.y >= box.top && localOffset.y <= box.bottom) {
                return key
            }
        }
        return null
    }
}

internal val LocalMenuScrubState = compositionLocalOf<MenuScrubState?> { null }

@Composable
internal fun Modifier.verticalMenuScrub(
    scrub: MenuScrubState,
    scrollState: ScrollState,
    haptic: Haptic = rememberHaptic(),
): Modifier = this
    .onGloballyPositioned { if (it.isAttached) scrub.containerCoords = it }
    .pointerInput(scrub, scrollState) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var scrubbing = false
            try {
                if (scrollState.maxValue > 0) {
                    val interrupted = withTimeoutOrNull(220L) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                            if (!change.pressed) return@withTimeoutOrNull true
                            if ((change.position - down.position).getDistance() >= slop) return@withTimeoutOrNull true
                        }
                    }
                    if (interrupted == null && currentEvent.changes.any { it.id == down.id && it.pressed }) {
                        scrubbing = true
                        val hit = scrub.findAt(down.position, size.width.toFloat())
                        scrub.hoveredId = hit
                        if (hit != null) haptic.tick()
                    } else {
                        return@awaitEachGesture
                    }
                }
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        if (scrubbing) {
                            change.consume()
                            val target = scrub.hoveredId?.let(scrub::entry)
                            scrub.hoveredId = null
                            if (target != null && target.enabled) {
                                haptic.perform()
                                target.onClick()
                            }
                        }
                        break
                    }
                    if (!scrubbing && (change.position - down.position).getDistance() >= slop) {
                        scrubbing = true
                    }
                    if (scrubbing) {
                        change.consume()
                        val hit = scrub.findAt(change.position, size.width.toFloat())
                        if (hit != scrub.hoveredId) {
                            scrub.hoveredId = hit
                            if (hit != null) haptic.tick()
                        }
                    }
                }
            } finally {
                scrub.hoveredId = null
            }
        }
    }

/**
 * Unified overflow and context dropdown menu styled to the Yomu design code (18dp corners, tonal high surface,
 * subtle edge) with expansion and collapse around its anchor and vertical finger-scrubbing.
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
                .widthIn(min = 200.dp, max = 280.dp)
                .width(IntrinsicSize.Max),
            shape = MaterialTheme.shapes.medium,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
            shadowElevation = 8.dp,
        ) {
            val scrub = remember { MenuScrubState() }
            val scrollState = rememberScrollState()
            val haptic = rememberHaptic()
            val finish = Modifier.glassFinish(GlassFinishRole.Menu, MaterialTheme.shapes.medium)
            CompositionLocalProvider(LocalMenuScrubState provides scrub) {
                Box(modifier = finish.verticalMenuScrub(scrub, scrollState, haptic)) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(scrollState)
                            .padding(vertical = 6.dp),
                        content = content,
                    )
                }
            }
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

/** Standard item for [YomuDropdownMenu] with clipped glass hover/selection pill and destructive tinting. */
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
    textStyle: TextStyle? = null,
    iconTint: Color? = null,
) {
    val colors = MaterialTheme.colorScheme
    val reduce = LocalReduceMotion.current
    val scrub = LocalMenuScrubState.current
    val scrubKey = remember { Any() }
    val latestOnClick by rememberUpdatedState(onClick)
    val interaction = remember { MutableInteractionSource() }

    LaunchedEffect(scrub, enabled) {
        scrub?.update(scrubKey, enabled) { latestOnClick() }
    }
    DisposableEffect(scrub) {
        onDispose { scrub?.unregister(scrubKey) }
    }

    val hovered = scrub?.hoveredId == scrubKey
    val itemShape = RoundedCornerShape(14.dp)
    val bg by animateColorAsState(
        targetValue = when {
            hovered && destructive -> colors.error.copy(alpha = 0.18f)
            hovered -> colors.primary.copy(alpha = 0.18f)
            selected && destructive -> colors.error.copy(alpha = 0.12f)
            selected -> colors.primary.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "menu-item-bg",
    )
    val scale by animateFloatAsState(
        targetValue = if (hovered && !reduce) 0.985f else 1f,
        animationSpec = motionSpec(tween(110, easing = GlassEase)),
        label = "menu-item-scale",
    )

    val contentAlpha = if (enabled) 1f else 0.38f
    val fg = when {
        destructive -> colors.error
        selected || hovered -> colors.primary
        else -> colors.onSurface
    }.copy(alpha = contentAlpha)
    val iconColor = when {
        destructive -> colors.error
        iconTint != null -> iconTint
        selected || hovered -> colors.primary
        else -> colors.onSurfaceVariant
    }.copy(alpha = contentAlpha)

    val resolvedTrailing: (@Composable () -> Unit)? = when {
        trailing != null -> trailing
        selected && icon != null -> ({ Icon(Icons.Filled.Check, null, Modifier.size(20.dp), tint = iconColor) })
        else -> null
    }
    val baseStyle = textStyle ?: MaterialTheme.typography.bodyLarge
    val itemStyle = if (selected || hovered) baseStyle.copy(fontWeight = FontWeight.Medium) else baseStyle

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .onGloballyPositioned { c ->
                if (c.isAttached) scrub?.register(scrubKey, c, enabled) { latestOnClick() }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(itemShape)
            .background(bg)
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { if (selected) this.selected = true }
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val fallback = if (selected) Icons.Filled.RadioButtonChecked else Icons.Filled.RadioButtonUnchecked
        Icon(icon ?: fallback, null, Modifier.size(20.dp), tint = iconColor)
        Text(
            text = text,
            style = itemStyle,
            color = fg,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        resolvedTrailing?.invoke()
    }
}
