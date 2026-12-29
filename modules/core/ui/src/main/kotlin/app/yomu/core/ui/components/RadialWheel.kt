package app.yomu.core.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import dev.chrisbanes.haze.HazeState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.yomu.core.ui.R
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** How labels are shown on [RadialMenu] ring buttons. */
enum class RadialWheelLabelMode { SHORT, ICONS_ONLY, FULL }

/** User preference for how labels are displayed inside [RadialMenu]. */
val LocalRadialLabelMode = compositionLocalOf { RadialWheelLabelMode.SHORT }

/** User preference for drag-to-select steering inside [RadialMenu]. */
val LocalRadialDrag = compositionLocalOf { true }

/** One entry of [RadialMenu]. */
data class RadialAction(
    val icon: ImageVector,
    val label: String,
    val destructive: Boolean = false,
    /** Icon colour for actions that carry a colour of their own (a highlight). */
    val tint: Color? = null,
    /** Optional 1–2 word label for [RadialWheelLabelMode.SHORT]; falls back to [label]. */
    val shortLabel: String? = null,
    val onClick: () -> Unit,
)

/**
 * Shared controller for a screen's radial wheel so any nested scrollable or clickable child can open the wheel while
 * [radialHost] handles press-tracking and drag-steering on [PointerEventPass.Initial].
 */
@Stable
class RadialWheelController(val dragSelect: Boolean) {
    var state by mutableStateOf<RadialState?>(null)
        internal set
    internal val rootCoords = AtomicReference<LayoutCoordinates?>(null)
    internal val pressAt = AtomicReference(Offset.Unspecified)
    internal val fingerDown = AtomicBoolean(false)

    /** True while a tracked pointer is currently held down inside the attached [radialHost]. */
    val isFingerDown: Boolean get() = fingerDown.get()

    /** Resolves the press point in window coordinates, or [Offset.Unspecified] when unavailable. */
    fun pressWindowOffset(): Offset {
        val local = pressAt.get()
        return rootCoords.get()?.takeIf { it.isAttached }?.let { c ->
            if (local.isSpecified) c.localToWindow(local) else Offset.Unspecified
        } ?: Offset.Unspecified
    }

    /** Opens the wheel at [anchorOverride] or the last tracked pointer-down coordinate. */
    fun open(
        actions: List<RadialAction>,
        title: String? = null,
        anchorOverride: Offset = Offset.Unspecified,
    ) {
        if (actions.isEmpty()) return
        val anchor = if (anchorOverride.isSpecified) anchorOverride else pressWindowOffset()
        state = RadialState(anchor, actions, title).also {
            it.dragging = dragSelect && anchor.isSpecified && fingerDown.get()
        }
    }

    fun dismiss() {
        state = null
    }
}

@Composable
fun rememberRadialWheelController(): RadialWheelController {
    val dragSelect = LocalRadialDrag.current
    return remember(dragSelect) { RadialWheelController(dragSelect) }
}

/**
 * An open long-press wheel: where the finger went down, the actions and which one the finger is over now.
 * [active] and [dragging] are written by the gesture that opened the wheel: while the finger is down the ring
 * follows it, and after a release in the middle the ring stays open, tappable.
 */
class RadialState(val anchor: Offset, val actions: List<RadialAction>, val title: String? = null) {
    var active by mutableStateOf<Int?>(null)
    var dragging by mutableStateOf(false)

    /** True while the actions that did not fit on the ring are shown as a list instead of the wheel. */
    var overflow by mutableStateOf(false)

    /** True while a press on the menu's own scrim steers the wheel (press, slide, lift to run). */
    var steering by mutableStateOf(false)
}

/** The popup covers the whole window; the wheel is placed in window coordinates. */
private object WheelOrigin : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

/** Distance of the ring from the centre, in dp, for [count] actions. */
fun radialRadiusDp(count: Int) = when {
    count <= 5 -> 74.dp
    count <= 7 -> 84.dp
    else -> 92.dp
}

/** Margin around the button ring inside the disc, in dp. */
val RADIAL_DISC_MARGIN_DP = 8.dp

/** Size of an action button on the ring, in dp. */
val RADIAL_BUTTON_DP = 54.dp

/** Diameter of the central "cancel" button, in dp. */
val RADIAL_CENTER_DP = 48.dp

fun Density.wheelFits(count: Int, window: IntSize): Boolean =
    fontScale <= 1.3f && minOf(window.width, window.height) >=
        (radialRadiusDp(count) * 2 + RADIAL_BUTTON_DP + RADIAL_DISC_MARGIN_DP * 2 + 24.dp).roundToPx()

/**
 * Where the ring is drawn for a finger at [anchor]: under it, unless that would push the ring off the screen or into
 * system safe insets — then just close enough to the edge that every action stays visible. Both the drawing and the
 * choice of the action use this function, so a sector is always where it looks.
 */
fun wheelCenter(
    anchor: Offset,
    radiusPx: Float,
    buttonPx: Float,
    marginPx: Float,
    widthPx: Float,
    heightPx: Float,
    insetLeftPx: Float = 0f,
    insetTopPx: Float = 0f,
    insetRightPx: Float = 0f,
    insetBottomPx: Float = 0f,
): Offset {
    val reach = radiusPx + buttonPx / 2f + marginPx * 2f
    val minX = insetLeftPx + reach
    val maxX = widthPx - insetRightPx - reach
    val x = if (maxX <= minX) (insetLeftPx + widthPx - insetRightPx) / 2f else anchor.x.coerceIn(minX, maxX)
    val minY = insetTopPx + reach
    val maxY = heightPx - insetBottomPx - reach
    val y = if (maxY <= minY) (insetTopPx + heightPx - insetBottomPx) / 2f else anchor.y.coerceIn(minY, maxY)
    return Offset(x, y)
}

/** The action index on the visible ring under [finger], using the same safe-inset center geometry [RadialMenu] draws with. */
fun Density.wheelSectorAt(
    state: RadialState,
    finger: Offset,
    window: IntSize,
    insetLeftPx: Float = 0f,
    insetTopPx: Float = 0f,
    insetRightPx: Float = 0f,
    insetBottomPx: Float = 0f,
): Int? {
    if (state.actions.isEmpty()) return null
    val count = WheelLayout.ringIndices(state.actions.size).count().coerceAtLeast(1)
    if (!wheelFits(count, window)) return null
    val radius = radialRadiusDp(count).toPx()
    val button = RADIAL_BUTTON_DP.toPx()
    val margin = RADIAL_DISC_MARGIN_DP.toPx()
    val center = wheelCenter(
        if (state.anchor.isSpecified) state.anchor else Offset(window.width / 2f, window.height / 2f),
        radius,
        button,
        margin,
        window.width.toFloat(),
        window.height.toFloat(),
        insetLeftPx,
        insetTopPx,
        insetRightPx,
        insetBottomPx,
    )
    return radialSector(count, center, finger, RADIAL_CENTER_DP.toPx() / 2f)
}

/**
 * The sector of the wheel under [finger], or null in the dead zone around the central button (lifting the finger
 * there cancels). Sectors start at the top and go clockwise, like the buttons are drawn — any direction outside the
 * dead zone is a choice, no need to hit the button exactly.
 */
fun radialSector(count: Int, center: Offset, finger: Offset, deadZonePx: Float): Int? {
    if (count <= 0) return null
    val dx = finger.x - center.x
    val dy = finger.y - center.y
    if (dx * dx + dy * dy < deadZonePx * deadZonePx) return null
    val step = (2 * PI / count).toFloat()
    val angle = atan2(dy, dx) + PI.toFloat() / 2
    return ((angle / step).roundToInt() % count + count) % count
}

/**
 * The long-press wheel: one ring of the same actions on every screen (library books, manga pages, text selections,
 * audio covers). A drag highlights an action and lifting the finger runs it; lifting it in the middle leaves the ring
 * open, so the same actions can simply be tapped (and read by TalkBack). Without [dragSelect] the ring never follows a
 * drag — the actions are tapped directly.
 */
@Composable
fun RadialMenu(
    state: RadialState,
    dragSelect: Boolean,
    onDismiss: () -> Unit,
    onActionChosen: () -> Unit = onDismiss,
    focusable: Boolean = true,
    backdrop: HazeState? = null,
) {
    val haptic = rememberHaptic()
    val density = LocalDensity.current
    val title = state.title
    val actions = state.actions
    val moreLabel = stringResource(R.string.more)
    // Past the sector cap the ring keeps the first actions and adds one "More" that opens the rest as a list:
    // twenty sectors cannot be hit with a thumb or described by TalkBack, and shrinking the buttons is not a fix.
    val ring = remember(actions.size) { WheelLayout.ringIndices(actions.size) }
    val ringActions = remember(actions, ring, moreLabel) {
        ring.map { index ->
            if (index < actions.size) actions[index] else RadialAction(Icons.Default.MoreHoriz, moreLabel) { state.overflow = true }
        }
    }
    val count = ring.count().coerceAtLeast(1)
    val labelMode = LocalRadialLabelMode.current
    val window = LocalWindowInfo.current.containerSize
    val layoutDir = LocalLayoutDirection.current
    val safeDrawing = WindowInsets.safeDrawing
    val insetLeftPx = safeDrawing.getLeft(density, layoutDir).toFloat()
    val insetTopPx = safeDrawing.getTop(density).toFloat()
    val insetRightPx = safeDrawing.getRight(density, layoutDir).toFloat()
    val insetBottomPx = safeDrawing.getBottom(density).toFloat()
    val listOnly = !density.wheelFits(count, window)
    val showList = state.overflow || listOnly
    val base = radialRadiusDp(count)
    // While the finger that opened the wheel is still down nothing can be tapped; once it lifts, everything can.
    val tappable = !dragSelect || !state.dragging

    // A tic per sector: the finger feels the wheel change before the eye catches it.
    LaunchedEffect(state.active) { if (state.active != null) haptic.tick() }
    val reduce = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(reduce) {
        if (reduce) progress.snapTo(1f) else progress.animateTo(1f, tween(YomuMotion.MENU_OPEN_MS, easing = YomuMotion.ScreenEase))
    }
    val colors = MaterialTheme.colorScheme
    val over = state.active?.let(ringActions::getOrNull)
    var lastWedgeColor by remember { mutableStateOf(colors.primary) }
    val targetWedgeColor = when {
        over == null -> lastWedgeColor
        over.destructive -> colors.error
        else -> over.tint ?: colors.primary
    }
    LaunchedEffect(over) {
        if (over != null) lastWedgeColor = targetWedgeColor
    }
    val wedgeColor by animateColorAsState(
        targetValue = targetWedgeColor,
        animationSpec = motionSpec(tween(80, easing = GlassEase)),
        label = "radial-wedge-color",
    )
    val wedgeAlpha = remember { Animatable(0f) }
    val wedgeAngleDeg = remember { Animatable(-90f) }
    LaunchedEffect(state.active, count, reduce) {
        val idx = state.active
        if (idx != null) {
            val target = -90f + 360f * idx / count
            if (reduce || wedgeAlpha.value < 0.05f) {
                wedgeAngleDeg.snapTo(target)
            } else {
                val raw = ((target - wedgeAngleDeg.value) % 360f + 360f) % 360f
                val delta = if (raw > 180f) raw - 360f else raw
                launch { wedgeAngleDeg.animateTo(wedgeAngleDeg.value + delta, tween(80, easing = GlassEase)) }
            }
            if (reduce) wedgeAlpha.snapTo(1f) else wedgeAlpha.animateTo(1f, tween(80, easing = GlassEase))
        } else {
            wedgeAlpha.snapTo(0f)
        }
    }
    val dismissLatest by rememberUpdatedState(onDismiss)
    val chosenLatest by rememberUpdatedState(onActionChosen)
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
    val cancelLabel = stringResource(R.string.close)

    BackHandler(enabled = !closing) { closeWith(dismissLatest) }

    val glassBackdrop = backdrop?.let { GlassBackdrop.Capture(it) } ?: GlassBackdrop.AlreadyBlurred
    val menuContent: @Composable (Offset) -> Unit = { hostOrigin ->
        val localAnchor = if (state.anchor.isSpecified) state.anchor - hostOrigin else Offset.Unspecified
        val p = progress.value.coerceIn(0f, 1f)
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.14f * p))
                // Steering on the open wheel: preview a sector on press, drag to steer seamlessly, or lift without
                // moving to trigger the sector/button under the finger (tapping scrim outside closes). While the long-press
                // gesture that opened the wheel owns the stream, this stays inactive ([wheelGesture] steers instead).
                .pointerInput(state, localAnchor, tappable, showList, count, base, window, density, insetLeftPx, insetTopPx, insetRightPx, insetBottomPx) {
                    if (!tappable) return@pointerInput
                    // Once "More" is open the ring is gone. Keep the scrim as a plain dismiss target instead of
                    // steering the hidden sectors behind the overflow list.
                    if (showList) {
                        detectTapGestures(onTap = { closeWith(dismissLatest) })
                        return@pointerInput
                    }
                    val deadZone = RADIAL_CENTER_DP.toPx() / 2f
                    val marginPx = RADIAL_DISC_MARGIN_DP.toPx()
                    val radiusPx = base.toPx()
                    val buttonPx = RADIAL_BUTTON_DP.toPx()
                    val discRadius = radiusPx + buttonPx / 2f + marginPx
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val center = wheelCenter(
                            if (localAnchor.isSpecified) localAnchor else Offset(size.width / 2f, size.height / 2f),
                            radiusPx,
                            buttonPx,
                            marginPx,
                            size.width.toFloat(),
                            size.height.toFloat(),
                            insetLeftPx,
                            insetTopPx,
                            insetRightPx,
                            insetBottomPx,
                        )
                        val startedInDisc = (down.position - center).getDistance() <= discRadius
                        val downSector = if (startedInDisc) radialSector(count, center, down.position, deadZone) else null
                        state.active = downSector
                        var steering = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.singleOrNull { it.id == down.id }
                                if (event.changes.size != 1 || change == null || change.isConsumed) {
                                    event.changes.forEach { it.consume() }
                                    break
                                }
                                if (!change.pressed) {
                                    when {
                                        steering -> {
                                            change.consume()
                                            when (val index = state.active) {
                                                null -> closeWith(dismissLatest)
                                                else -> if (WheelLayout.isMore(actions.size, index)) {
                                                    state.active = null
                                                    state.overflow = true
                                                } else {
                                                    ringActions.getOrNull(index)?.let { action ->
                                                        closeWith {
                                                            chosenLatest()
                                                            action.onClick()
                                                        }
                                                    } ?: closeWith(dismissLatest)
                                                }
                                            }
                                        }
                                        !startedInDisc -> {
                                            change.consume()
                                            closeWith(dismissLatest)
                                        }
                                        else -> {
                                            // Let child WheelButton / Center Hub handle direct clicks first; handle annular
                                            // sector taps outside child bounds on the Final pass.
                                            val finalEvent = awaitPointerEvent(PointerEventPass.Final)
                                            val consumed = finalEvent.changes.firstOrNull { it.id == down.id }?.isConsumed == true
                                            if (!consumed) {
                                                if (downSector != null) {
                                                    if (WheelLayout.isMore(actions.size, downSector)) {
                                                        state.active = null
                                                        state.overflow = true
                                                    } else {
                                                        ringActions.getOrNull(downSector)?.let { action ->
                                                            closeWith {
                                                                chosenLatest()
                                                                action.onClick()
                                                            }
                                                        } ?: closeWith(dismissLatest)
                                                    }
                                                } else {
                                                    closeWith(dismissLatest)
                                                }
                                            }
                                        }
                                    }
                                    break
                                }
                                if (!steering) {
                                    val dx = change.position.x - down.position.x
                                    val dy = change.position.y - down.position.y
                                    if (dx * dx + dy * dy < slop * slop) continue
                                    steering = true
                                    state.steering = true
                                }
                                change.consume()
                                val index = radialSector(count, center, change.position, deadZone)
                                if (state.active != index) state.active = index
                            }
                        } finally {
                            state.steering = false
                            state.active = null
                        }
                    }
                },
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val widthPx = with(density) { maxWidth.toPx() }
                val heightPx = with(density) { maxHeight.toPx() }
                val radiusPx = with(density) { base.toPx() }
                val buttonPx = with(density) { RADIAL_BUTTON_DP.toPx() }
                val marginPx = with(density) { RADIAL_DISC_MARGIN_DP.toPx() }
                // Under the finger, or as close to it as the screen permits: the same point the sectors use.
                val center = wheelCenter(
                    if (localAnchor.isSpecified) localAnchor else Offset(widthPx / 2f, heightPx / 2f),
                    radiusPx,
                    buttonPx,
                    marginPx,
                    widthPx,
                    heightPx,
                    insetLeftPx,
                    insetTopPx,
                    insetRightPx,
                    insetBottomPx,
                )
                val disc = radiusPx + buttonPx / 2f + marginPx
                val revealScale = 0.88f + 0.12f * p
                if (!showList) {
                    if (!title.isNullOrBlank()) {
                        val gapPx = with(density) { 14.dp.toPx() }
                        val estimatedPillHeightPx = with(density) { 52.dp.toPx() }
                        val placeBelow = center.y - disc - gapPx - estimatedPillHeightPx < insetTopPx + with(density) { 8.dp.toPx() }
                        val pillY = if (placeBelow) {
                            (center.y + disc + gapPx).coerceAtMost(heightPx - insetBottomPx - estimatedPillHeightPx - with(density) { 8.dp.toPx() })
                        } else {
                            (center.y - disc - gapPx - estimatedPillHeightPx).coerceAtLeast(insetTopPx + with(density) { 8.dp.toPx() })
                        }
                        val maxPillWidthPx = with(density) { 280.dp.toPx() }.coerceAtMost(widthPx - insetLeftPx - insetRightPx - with(density) { 32.dp.toPx() })
                        val sidePadPx = with(density) { 16.dp.toPx() }
                        var measuredPillWidthPx by remember(title) { mutableStateOf(0) }
                        val effectiveWidthPx = if (measuredPillWidthPx > 0) measuredPillWidthPx.toFloat() else maxPillWidthPx
                        val pillX = (center.x - effectiveWidthPx / 2f)
                            .coerceIn(
                                insetLeftPx + sidePadPx,
                                (widthPx - insetRightPx - effectiveWidthPx - sidePadPx)
                                    .coerceAtLeast(insetLeftPx + sidePadPx),
                            )
                        val pillShape = RoundedCornerShape(18.dp)
                        Box(
                            Modifier
                                .absoluteOffset { IntOffset(pillX.roundToInt(), pillY.roundToInt()) }
                                .widthIn(max = with(density) { maxPillWidthPx.toDp() })
                                .onSizeChanged { measuredPillWidthPx = it.width }
                                .scale(0.94f + 0.06f * p)
                                .alpha(p)
                                .glassFinish(GlassFinishRole.Menu, pillShape, glassBackdrop)
                                .border(1.dp, colors.onSurface.copy(alpha = 0.14f), pillShape)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = title,
                                color = colors.onSurface,
                                style = MaterialTheme.typography.labelLarge.copy(lineHeight = 17.sp),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Box(
                        Modifier.absoluteOffset { IntOffset((center.x - disc).roundToInt(), (center.y - disc).roundToInt()) }
                            .size(with(density) { disc.toDp() } * 2)
                            .scale(revealScale).alpha(p),
                    ) {
                        Box(
                            Modifier.matchParentSize()
                                .glassFinish(GlassFinishRole.Dock, CircleShape, glassBackdrop)
                                .border(1.dp, colors.onSurface.copy(alpha = 0.10f), CircleShape)
                                .drawBehind {
                                    val outerR = size.minDimension / 2f
                                    val innerR = (outerR - RADIAL_BUTTON_DP.toPx() - RADIAL_DISC_MARGIN_DP.toPx() - 4.dp.toPx())
                                        .coerceAtLeast(RADIAL_CENTER_DP.toPx() / 2f + 4.dp.toPx())
                                    val a = wedgeAlpha.value
                                    if (a > 0.005f) {
                                        val rInner = innerR + 2.dp.toPx()
                                        val rOuter = outerR - 3.dp.toPx()
                                        val outerRect = Rect(
                                            this.center.x - rOuter,
                                            this.center.y - rOuter,
                                            this.center.x + rOuter,
                                            this.center.y + rOuter,
                                        )
                                        val innerRect = Rect(
                                            this.center.x - rInner,
                                            this.center.y - rInner,
                                            this.center.x + rInner,
                                            this.center.y + rInner,
                                        )
                                        val wedgePath = Path().apply {
                                            if (count == 1) {
                                                fillType = PathFillType.EvenOdd
                                                addOval(outerRect)
                                                addOval(innerRect)
                                            } else {
                                                val halfSweep = (360f / count) / 2f - 1.5f
                                                val startDeg = wedgeAngleDeg.value - halfSweep
                                                val sweepDeg = halfSweep * 2f
                                                arcTo(outerRect, startDeg, sweepDeg, forceMoveTo = true)
                                                arcTo(innerRect, startDeg + sweepDeg, -sweepDeg, forceMoveTo = false)
                                                close()
                                            }
                                        }
                                        drawPath(
                                            path = wedgePath,
                                            brush = Brush.radialGradient(
                                                colorStops = arrayOf(
                                                    (rInner / rOuter).coerceIn(0f, 0.99f) to wedgeColor.copy(alpha = 0.13f * a),
                                                    1f to wedgeColor.copy(alpha = 0.25f * a),
                                                ),
                                                center = this.center,
                                                radius = rOuter,
                                            ),
                                        )
                                        if (count == 1) {
                                            drawCircle(
                                                color = wedgeColor.copy(alpha = 0.65f * a),
                                                radius = rOuter,
                                                style = Stroke(2.dp.toPx()),
                                            )
                                        } else {
                                            val halfSweep = (360f / count) / 2f - 1.5f
                                            val startDeg = wedgeAngleDeg.value - halfSweep
                                            val sweepDeg = halfSweep * 2f
                                            drawArc(
                                                color = wedgeColor.copy(alpha = 0.65f * a),
                                                startAngle = startDeg,
                                                sweepAngle = sweepDeg,
                                                useCenter = false,
                                                topLeft = Offset(this.center.x - rOuter, this.center.y - rOuter),
                                                size = Size(rOuter * 2f, rOuter * 2f),
                                                style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
                                            )
                                        }
                                    }
                                    val stroke = 1.dp.toPx()
                                    drawCircle(colors.onSurface.copy(alpha = 0.11f), innerR, style = Stroke(stroke))
                                    if (count > 1) repeat(count) { i ->
                                        val angle = -PI / 2 + (i + 0.5) * 2 * PI / count
                                        val ray = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                                        drawLine(
                                            colors.onSurface.copy(alpha = 0.11f),
                                            this.center + ray * (innerR + 5.dp.toPx()),
                                            this.center + ray * (outerR - 6.dp.toPx()),
                                            stroke,
                                        )
                                    }
                                },
                        )
                        val caption = over?.label
                        val hubIcon = over?.icon ?: ActionIcons.Close
                        val hubTint = when {
                            over?.destructive == true -> colors.error
                            over != null -> over.tint ?: colors.primary
                            else -> colors.onSurface
                        }
                        Column(
                            Modifier.align(Alignment.Center).width(if (count <= 5) 78.dp else 94.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            val closeInteraction = remember { MutableInteractionSource() }
                            Box(
                                Modifier
                                    .size(RADIAL_CENTER_DP)
                                    .then(
                                        if (tappable) {
                                            Modifier.clickable(
                                                interactionSource = closeInteraction,
                                                indication = null,
                                                role = Role.Button,
                                            ) { closeWith(dismissLatest) }
                                        } else {
                                            Modifier
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .glassFinish(GlassFinishRole.Dock, CircleShape, GlassBackdrop.AlreadyBlurred)
                                        .border(1.dp, hubTint.copy(alpha = if (over != null) 0.28f else 0.12f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(hubIcon, if (over == null) cancelLabel else null, tint = hubTint, modifier = Modifier.size(19.dp))
                                }
                            }
                            if (caption != null) {
                                Text(
                                    caption,
                                    color = hubTint,
                                    style = MaterialTheme.typography.labelSmall.copy(lineHeight = 12.sp),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 3.dp),
                                )
                            }
                        }
                        ringActions.forEachIndexed { index, action ->
                            val angle = -PI / 2 + 2 * PI * index / count
                            val active = state.active == index
                            val scale by animateFloatAsState(
                                if (active) 1.06f else 1f,
                                motionSpec(spring(dampingRatio = 0.84f, stiffness = 520f)),
                                label = "radial-focus",
                            )
                            WheelButton(
                                action = action,
                                active = active,
                                tappable = tappable,
                                labelMode = labelMode,
                                modifier = Modifier.align(Alignment.Center).absoluteOffset {
                                    IntOffset((radiusPx * cos(angle)).roundToInt(), (radiusPx * sin(angle)).roundToInt())
                                }.scale(scale).alpha(if (over == null || active) 1f else 0.64f),
                            ) {
                                if (WheelLayout.isMore(actions.size, index)) {
                                    state.active = null
                                    state.overflow = true
                                } else {
                                    closeWith { chosenLatest(); action.onClick() }
                                }
                            }
                        }
                    }
                } else {
                    val rest = if (listOnly) actions else WheelLayout.overflowIndices(actions.size).mapNotNull(actions::getOrNull)
                    val scrub = remember { MenuScrubState() }
                    val scrollState = rememberScrollState()
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .widthIn(min = 210.dp, max = 300.dp)
                            .heightIn(max = 420.dp)
                            .padding(horizontal = 16.dp)
                            .scale(0.94f + 0.06f * p)
                            .alpha(p),
                    ) {
                        CompositionLocalProvider(LocalMenuScrubState provides scrub) {
                            Box(
                                Modifier
                                    .glassFinish(GlassFinishRole.Menu, MaterialTheme.shapes.large, glassBackdrop)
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
                                    rest.forEach { action ->
                                        YomuMenuItem(
                                            text = action.label,
                                            icon = action.icon,
                                            iconTint = action.tint,
                                            destructive = action.destructive,
                                            onClick = {
                                                closeWith {
                                                    chosenLatest()
                                                    action.onClick()
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (backdrop != null) {
        var hostOrigin by remember { mutableStateOf(Offset.Zero) }
        Box(Modifier.fillMaxSize().onGloballyPositioned { hostOrigin = it.positionInWindow() }) {
            menuContent(hostOrigin)
        }
    } else {
        Popup(
            popupPositionProvider = WheelOrigin,
            onDismissRequest = { closeWith(dismissLatest) },
            // While the finger that opened the wheel is down, the wheel must not take the touch stream away from it.
            // The window must be the whole screen: with the platform's default width the anchor (window coordinates)
            // lands outside the popup, and the ring shows up somewhere far from the finger.
            properties = PopupProperties(focusable = tappable && focusable, clippingEnabled = false, usePlatformDefaultWidth = false),
        ) {
            menuContent(Offset.Zero)
        }
    }
}

@Composable
private fun WheelButton(
    action: RadialAction,
    active: Boolean,
    tappable: Boolean,
    labelMode: RadialWheelLabelMode,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tint = when {
        action.destructive -> colors.error
        active -> colors.primary
        else -> action.tint ?: colors.onSurface
    }
    val interaction = remember { MutableInteractionSource() }
    val sizeModifier = when (labelMode) {
        RadialWheelLabelMode.ICONS_ONLY -> Modifier.size(RADIAL_BUTTON_DP)
        RadialWheelLabelMode.SHORT -> Modifier.widthIn(min = RADIAL_BUTTON_DP, max = 66.dp).heightIn(min = RADIAL_BUTTON_DP)
        RadialWheelLabelMode.FULL -> Modifier.widthIn(min = RADIAL_BUTTON_DP, max = 68.dp).heightIn(min = RADIAL_BUTTON_DP)
    }
    Column(
        modifier
            .then(sizeModifier)
            .then(
                if (tappable) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .semantics(mergeDescendants = true) {
                if (labelMode == RadialWheelLabelMode.ICONS_ONLY || action.shortLabel != null) {
                    contentDescription = action.label
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val iconSize = if (labelMode == RadialWheelLabelMode.ICONS_ONLY) 23.dp else 20.dp
        Icon(action.icon, null, Modifier.size(iconSize), tint = tint)
        val shownLabel = when (labelMode) {
            RadialWheelLabelMode.ICONS_ONLY -> null
            RadialWheelLabelMode.SHORT -> action.shortLabel ?: action.label
            RadialWheelLabelMode.FULL -> action.label
        }
        if (shownLabel != null) {
            Text(
                shownLabel,
                color = if (active || action.destructive) tint else colors.onSurface,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (labelMode == RadialWheelLabelMode.FULL) 9.sp else 10.sp,
                    lineHeight = if (labelMode == RadialWheelLabelMode.FULL) 10.5.sp else 11.5.sp,
                ),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * Tracks finger down position and steers the active [RadialWheelController] on [PointerEventPass.Initial] once open.
 * Consumes nothing until a drag-select wheel opens, so clicks, scrolls, swipes and zoom behave identically.
 */
@Composable
fun Modifier.radialHost(
    controller: RadialWheelController,
    enabled: Boolean = true,
    activeState: (() -> RadialState?)? = null,
    onMove: ((RadialState, Offset) -> Unit)? = null,
    onEnd: ((RadialState) -> Unit)? = null,
): Modifier {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val window = LocalWindowInfo.current.containerSize
    val safeDrawing = WindowInsets.safeDrawing
    val insetLeft = safeDrawing.getLeft(density, layoutDirection).toFloat()
    val insetTop = safeDrawing.getTop(density).toFloat()
    val insetRight = safeDrawing.getRight(density, layoutDirection).toFloat()
    val insetBottom = safeDrawing.getBottom(density).toFloat()
    val latestStateProvider by rememberUpdatedState(activeState)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestOnEnd by rememberUpdatedState(onEnd)

    fun currentWheel(): RadialState? = latestStateProvider?.invoke() ?: controller.state

    fun defaultMove(w: RadialState, at: Offset) {
        w.active = with(density) {
            wheelSectorAt(w, at, window, insetLeft, insetTop, insetRight, insetBottom)
        }
    }

    fun defaultEnd(w: RadialState) {
        val sector = w.active
        if (sector != null) {
            if (WheelLayout.isMore(w.actions.size, sector)) {
                w.active = null
                w.overflow = true
                w.dragging = false
            } else {
                val index = WheelLayout.ringIndices(w.actions.size).getOrNull(sector)
                val picked = index?.let(w.actions::getOrNull)
                if (latestStateProvider == null) controller.dismiss()
                picked?.onClick()
            }
        } else {
            w.dragging = false
        }
    }

    return this
        .onGloballyPositioned { if (it.isAttached) controller.rootCoords.set(it) }
        .pointerInput(controller, enabled, window, density, insetLeft, insetTop, insetRight, insetBottom) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                controller.fingerDown.set(true)
                controller.pressAt.set(down.position)
                var tracking = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.singleOrNull() ?: break
                        if (change.id != down.id || change.isConsumed) break
                        val w = currentWheel()
                        if (!change.pressed) {
                            controller.fingerDown.set(false)
                            if (tracking || (w != null && w.dragging)) {
                                change.consume()
                                if (w != null) {
                                    (latestOnEnd ?: ::defaultEnd)(w)
                                    w.dragging = false
                                }
                            }
                            break
                        }
                        if (!tracking && w != null && w.dragging) {
                            tracking = true
                        }
                        if (tracking && w != null) {
                            change.consume()
                            controller.rootCoords.get()?.takeIf { it.isAttached }?.localToWindow(change.position)?.let { pos ->
                                (latestOnMove ?: ::defaultMove)(w, pos)
                            }
                        }
                    }
                } finally {
                    controller.fingerDown.set(false)
                    currentWheel()?.takeIf { it.dragging }?.let {
                        it.active = null
                        it.dragging = false
                    }
                }
            }
        }
}

/**
 * While the finger stays down after the long press, this steers the wheel: once the item's own gesture has opened it
 * (the same gesture, so no second long-press timer competes), the drag updates the sector under the finger and the
 * lift runs it. Nothing is consumed before that, so taps and scrolling behave as before.
 */
@Composable
fun Modifier.wheelGesture(
    key: Any,
    enabled: Boolean,
    /** True while the wheel is open and waiting for this finger, set by the long press. */
    wheelOpen: () -> Boolean,
    onMove: (Offset) -> Unit,
    onEnd: () -> Unit,
): Modifier {
    if (!enabled) return this
    val coords = remember(key) { AtomicReference<LayoutCoordinates?>(null) }
    val latestWheelOpen by rememberUpdatedState(wheelOpen)
    val latestOnMove by rememberUpdatedState(onMove)
    val latestOnEnd by rememberUpdatedState(onEnd)
    return this
        .onGloballyPositioned { if (it.isAttached) coords.set(it) }
        .pointerInput(key) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var tracking = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        // Also on a release without a move: the wheel then stays open, tappable.
                        if (tracking || latestWheelOpen()) {
                            change.consume()
                            latestOnEnd()
                        }
                        break
                    }
                    if (!tracking && latestWheelOpen()) tracking = true
                    if (tracking) {
                        change.consume()
                        coords.get()?.takeIf { it.isAttached }?.localToWindow(change.position)?.let(latestOnMove)
                    }
                }
            }
        }
}
