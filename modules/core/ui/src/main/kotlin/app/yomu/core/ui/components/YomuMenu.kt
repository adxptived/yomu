package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.isDarkScheme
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

internal class MenuScrubState(
    val compactText: Boolean = false,
    val reveal: () -> Float = { 1f },
) {
    var containerCoords: LayoutCoordinates? = null
    private val entries = LinkedHashMap<Any, MenuScrubEntry>()
    var hoveredId by mutableStateOf<Any?>(null)
    var highlight by mutableStateOf(Rect.Zero)
        private set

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
                highlight = box
                return key
            }
        }
        return null
    }
}

internal val DropdownShape = RoundedCornerShape(24.dp)

@Composable
internal fun MenuContent(scrub: MenuScrubState, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val palette = remember(colors) { colors.copy(outlineVariant = colors.onSurface.copy(alpha = 0.025f)) }
    MaterialTheme(colorScheme = palette) {
        CompositionLocalProvider(LocalMenuScrubState provides scrub, content = content)
    }
}

internal val LocalMenuScrubState = compositionLocalOf<MenuScrubState?> { null }

/** A single moving capsule follows measured item bounds, including variable-height rows. */
@Composable
private fun Modifier.menuHighlight(scrub: MenuScrubState): Modifier {
    val box = scrub.highlight
    val active = scrub.hoveredId != null
    val color = MaterialTheme.colorScheme.onSurface
    val top = remember(scrub) { Animatable(0f) }
    val opacity = remember(scrub) { Animatable(0f) }
    val reduce = LocalReduceMotion.current
    LaunchedEffect(active, box, reduce) {
        if (active && (reduce || opacity.value == 0f)) top.snapTo(box.top)
        if (active && !reduce && top.value != box.top) {
            top.animateTo(box.top, spring(dampingRatio = 0.88f, stiffness = 850f))
        }
    }
    LaunchedEffect(active, reduce) {
        val target = if (active) 0.105f else 0f
        if (reduce) opacity.snapTo(target) else opacity.animateTo(target, tween(if (active) 100 else 195))
    }
    return drawBehind {
        if (opacity.value > 0f && !box.isEmpty) {
            drawRoundRect(
                color, Offset(box.left, top.value), box.size,
                cornerRadius = CornerRadius(box.height / 2f), alpha = opacity.value,
            )
        }
    }
}

@Composable
internal fun Modifier.verticalMenuScrub(
    scrub: MenuScrubState,
    scrollState: ScrollState,
    haptic: Haptic = rememberHaptic(),
): Modifier = this
    .menuHighlight(scrub)
    .onGloballyPositioned { if (it.isAttached) scrub.containerCoords = it }
    .pointerInput(scrub, scrollState) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var scrubbing = false
            if (scrollState.maxValue == 0) scrub.hoveredId = scrub.findAt(down.position, size.width.toFloat())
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
    if (!expanded && transitionState.isIdle && !transitionState.currentState) return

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
                targetState -> tween(YomuMotion.MENU_OPEN_MS, easing = YomuMotion.ScreenEase)
                else -> tween(YomuMotion.MENU_CLOSE_MS, easing = GlassEase)
            }
        },
        label = "menu-scale",
    ) { shown -> if (shown) 1f else 0.88f }
    val alpha by transition.animateFloat(
        transitionSpec = {
            when {
                reduce -> snap()
                targetState -> tween(YomuMotion.CONTENT_ENTER_MS, easing = YomuMotion.ScreenEase)
                else -> tween(YomuMotion.MENU_CLOSE_MS, easing = GlassEase)
            }
        },
        label = "menu-alpha",
    ) { shown -> if (shown) 1f else 0f }

    val dismiss by rememberUpdatedState(onDismissRequest)
    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true, clippingEnabled = false),
    ) {
        Box {
            // The transparent travel area belongs to the popup window, but
            // touches there still count as outside taps.
            Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { dismiss() } })
            Surface(
                modifier = Modifier.padding(MenuPullSpace).then(modifier)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                        // Expand from just inside the edge nearest the anchor.
                        transformOrigin = TransformOrigin(0.18f + origin[0] * 0.64f, 0.12f + origin[1] * 0.76f)
                    }
                    .glassMenuPull()
                    .widthIn(min = 168.dp, max = 280.dp)
                    .width(IntrinsicSize.Max),
                shape = DropdownShape,
                color = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                val scrub = remember { MenuScrubState(compactText = true, reveal = { alpha }) }
                val scrollState = rememberScrollState()
                val haptic = rememberHaptic()
                val finish = Modifier.glassDropdownFinish(DropdownShape)
                MenuContent(scrub) {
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
}

// Reserve room in the native popup for translation, stretch and spring overshoot.
private val MenuPullSpace = 32.dp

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
        val space = with(density) { MenuPullSpace.roundToPx() }
        val width = (popupContentSize.width - 2 * space).coerceAtLeast(0)
        val height = (popupContentSize.height - 2 * space).coerceAtLeast(0)
        val marginPx = with(density) { 8.dp.roundToPx() }
        val offsetXPx = with(density) { offset.x.roundToPx() }
        val offsetYPx = with(density) { offset.y.roundToPx() }
        val ltr = layoutDirection == LayoutDirection.Ltr
        val directedOffsetX = if (ltr) offsetXPx else -offsetXPx

        val maxX = (windowSize.width - width - marginPx).coerceAtLeast(marginPx)
        val toStart = anchorBounds.left + directedOffsetX
        val toEnd = anchorBounds.right - width + directedOffsetX
        val rawX = if (ltr) {
            if (toStart + width <= windowSize.width - marginPx) toStart else toEnd
        } else {
            if (toEnd >= marginPx) toEnd else toStart
        }
        val x = rawX.coerceIn(marginPx, maxX)

        val maxY = (windowSize.height - height - marginPx).coerceAtLeast(marginPx)
        val below = anchorBounds.bottom + offsetYPx
        val above = anchorBounds.top - height - offsetYPx
        val y = when {
            below + height <= windowSize.height - marginPx -> below
            above >= marginPx -> above
            else -> below.coerceIn(marginPx, maxY)
        }

        val anchorCenterX = (anchorBounds.left + anchorBounds.right) / 2f
        origin[0] = if (width > 0) {
            ((anchorCenterX - x) / width.toFloat()).coerceIn(0f, 1f)
        } else {
            0.5f
        }
        origin[1] = if (y >= anchorBounds.top) 0f else 1f
        return IntOffset(x - space, y - space)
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

    val pressed by interaction.collectIsPressedAsState()
    val hovered = if (scrub == null) pressed else scrub.hoveredId == scrubKey
    val itemShape = RoundedCornerShape(50)
    val bg by animateColorAsState(
        targetValue = when {
            hovered && destructive -> colors.error.copy(alpha = 0.08f)
            hovered && scrub == null -> colors.onSurface.copy(alpha = 0.085f)
            hovered -> Color.Transparent
            selected && destructive -> colors.error.copy(alpha = 0.12f)
            selected -> colors.primary.copy(alpha = 0.12f)
            else -> Color.Transparent
        },
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "menu-item-bg",
    )
    val emphasis by animateFloatAsState(
        targetValue = if (hovered && !reduce) 1f else 0f,
        animationSpec = motionSpec(tween(110, easing = GlassEase)),
        label = "menu-item-scale",
    )

    val contentAlpha = if (enabled) 0.89f else 0.38f
    val fg = when {
        destructive -> colors.error
        selected -> colors.primary
        else -> colors.onSurface
    }.copy(alpha = contentAlpha)
    val iconColor = when {
        destructive -> colors.error
        iconTint != null -> iconTint
        selected -> colors.primary
        else -> colors.onSurfaceVariant
    }.copy(alpha = if (enabled && iconTint == null && !selected && !destructive) 0.80f else contentAlpha)

    val resolvedTrailing: (@Composable () -> Unit)? = when {
        trailing != null -> trailing
        selected -> ({ Icon(ActionIcons.Check, null, Modifier.size(20.dp), tint = iconColor) })
        else -> null
    }
    // Dropdown items show their leading icon whenever provided; homogeneous value pickers
    // omit `icon` to stay clean with only the selection checkmark on the right.
    val compactText = scrub?.compactText == true
    val baseStyle = textStyle ?: if (compactText) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge
    val itemStyle = if (selected) baseStyle.copy(fontWeight = FontWeight.Medium) else baseStyle

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 7.dp, vertical = 0.dp)
            .onGloballyPositioned { c ->
                if (c.isAttached) scrub?.register(scrubKey, c, enabled) { latestOnClick() }
            }
            .graphicsLayer {
                scaleX = 1f - .015f * emphasis
                scaleY = scaleX
            }
            .clip(itemShape)
            .drawBehind { drawRect(bg) }
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { if (selected) this.selected = true }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            // Reuse the popup timeline. Sliding between items only animates the hovered glyph.
            val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
            val glyph = if (reduce) Modifier else Modifier.graphicsLayer {
                val remaining = 1f - (scrub?.reveal?.invoke() ?: 1f)
                translationX = direction * (1.5.dp.toPx() * emphasis - 5.dp.toPx() * remaining)
                scaleX = 1f - .28f * remaining + .12f * emphasis
                scaleY = scaleX
            }
            Icon(icon, null, Modifier.size(20.dp).then(glyph), tint = iconColor)
        }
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

/**
 * Vertical floating Liquid Glass action rail with dropdown-style sliding selection highlight,
 * vertical finger scrubbing, elastic pull response, and seamless dock joining with [FloatingNavBar].
 */
@Composable
fun GlassActionRail(
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    tintOverlay: Color = Color.Transparent,
    rimTint: Color = Color.Transparent,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val role = GlassFinishRole.Dock
    val base = if (tintOverlay == Color.Transparent) {
        role.base(scheme.background, scheme.surfaceContainerHigh, dark)
    } else {
        tintOverlay.compositeOver(role.base(scheme.background, scheme.surfaceContainerHigh, dark))
    }
    val contactTint = role.surfaceTint(base, dark, scheme.background, backdrop)
    val group = if (supportsGlassMaterial()) LocalGlassSurfaces.current else null
    val material = rememberGlassMaterial(group, backdrop, tintOverlay, liftWhenAnchored = true)
    val scrub = remember { MenuScrubState() }
    val scrollState = rememberScrollState()
    val haptic = rememberHaptic()

    Surface(
        modifier = modifier.glassMenuPull(material = material, contactTint = contactTint),
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = scheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box {
            Spacer(
                Modifier
                    .matchParentSize()
                    .unjoinedGlass(material)
                    .glassFinish(
                        role = role,
                        shape = CircleShape,
                        backdrop = backdrop,
                        tintOverlay = tintOverlay,
                        rimTint = rimTint,
                    ),
            )
            MenuContent(scrub) {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .verticalMenuScrub(scrub, scrollState, haptic),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(scrollState)
                            .padding(Dimens.xs),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        content = content,
                    )
                }
            }
        }
    }
}

/**
 * Icon action inside [GlassActionRail], participating in its sliding circular selection highlight
 * and vertical scrub gesture with concentric 48dp touch bounds.
 */
@Composable
fun GlassActionRailItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    content: @Composable () -> Unit,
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

    val pressed by interaction.collectIsPressedAsState()
    val hovered = if (scrub == null) pressed else scrub.hoveredId == scrubKey
    val bg by animateColorAsState(
        targetValue = when {
            hovered && destructive -> colors.error.copy(alpha = 0.10f)
            hovered && scrub == null -> colors.onSurface.copy(alpha = 0.105f)
            else -> Color.Transparent
        },
        animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
        label = "rail-item-bg",
    )
    val emphasis by animateFloatAsState(
        targetValue = if (hovered && !reduce) 1f else 0f,
        animationSpec = motionSpec(tween(110, easing = GlassEase)),
        label = "rail-item-scale",
    )
    val fg = (if (destructive) colors.error else colors.onSurface).copy(alpha = if (enabled) 0.92f else 0.38f)

    Box(
        modifier = modifier
            .size(Dimens.touch)
            .onGloballyPositioned { c ->
                if (c.isAttached) scrub?.register(scrubKey, c, enabled) { latestOnClick() }
            }
            .clip(CircleShape)
            .drawBehind { drawRect(bg) }
            .then(
                if (contentDescription != null) {
                    Modifier.semantics(mergeDescendants = true) { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides fg) {
            Box(
                modifier = if (reduce) Modifier else Modifier.graphicsLayer {
                    scaleX = 1f + 0.12f * emphasis
                    scaleY = scaleX
                },
                contentAlignment = Alignment.Center,
            ) {
                content()
            }
        }
    }
}
