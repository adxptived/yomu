package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.isDarkScheme
import kotlin.math.abs

/** Expressive motion tokens shared by menus, dialogs, tabs, routes and overlays. */
object YomuMotion {
    const val SEARCH_OPEN_MS = 400
    const val SEARCH_CLOSE_MS = 300
    const val SEARCH_TEXT_REVEAL_FRACTION = 0.58f
    const val SEARCH_FOCUS_THRESHOLD = 0.90f
    const val PRESS_DOWN_MS = 90
    const val GLASS_FOLLOW_STIFFNESS = 900f
    const val GLASS_RETURN_STIFFNESS = 265f
    const val GLASS_RETURN_DAMPING = 0.38f
    const val PRESS_UP_MS = 180
    const val SELECTION_MARK_MS = 240
    const val SELECTION_COLOR_MS = 250
    const val SELECTION_MOVE_MS = 280
    const val MENU_OPEN_MS = 300
    const val MENU_CLOSE_MS = 180
    const val PAGER_SETTLE_MS = 360
    const val BACK_SETTLE_MS = 180
    const val NAV_BAR_ENTER_MS = 380
    const val NAV_BAR_EXIT_MS = 200
    const val TAB_FADE_MS = 240
    const val TAB_SWITCH_MS = 280
    const val SCREEN_ENTER_MS = 340
    const val SCREEN_EXIT_MS = 300
    const val SCREEN_POP_MS = 320
    const val MODAL_ENTER_MS = 340
    const val MODAL_EXIT_MS = 260
    const val CONTENT_ENTER_MS = 240
    const val CONTENT_EXIT_MS = 170
    const val EXPAND_MS = 280
    const val COLLAPSE_MS = 220

    val GlassEase: Easing = CubicBezierEasing(0.32f, 0.04f, 0.32f, 1f)
    val ScreenEase: Easing = CubicBezierEasing(0.22f, 0.62f, 0.24f, 1f)
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    fun <T> navBarSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.86f, stiffness = 360f)

    fun <T> segmentedSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.85f, stiffness = 440f)

    fun <T> spatialSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.84f, stiffness = 420f)

    fun <T> fastSpatialSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.82f, stiffness = 520f)

    fun <T> slowSpatialSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.85f, stiffness = 260f)

    fun <T> pressReturnSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.86f, stiffness = 520f)

    fun <T> effectsTween(durationMs: Int = 220): FiniteAnimationSpec<T> = tween(durationMs, easing = GlassEase)
}

val GlassEase: Easing get() = YomuMotion.GlassEase

/** The "Reduce motion" setting: decorative animations are skipped when it is on (provided by the app root). */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** The "Hide covers" setting: covers show only their generated placeholder (provided by the app root). */
val LocalHideCovers = androidx.compose.runtime.compositionLocalOf { false }

/** Animates insertions, removals and moves of a list row, unless motion is reduced. */
@Composable
fun LazyItemScope.motionItem(): Modifier = if (LocalReduceMotion.current) Modifier else Modifier.animateItem()

/** Animates insertions, removals and moves of a grid cell, unless motion is reduced. */
@Composable
fun LazyGridItemScope.motionItem(): Modifier = if (LocalReduceMotion.current) Modifier else Modifier.animateItem()

/** [spec], or an instant change when motion is reduced. */
@Composable
fun <T> motionSpec(spec: FiniteAnimationSpec<T> = spring()): FiniteAnimationSpec<T> = if (LocalReduceMotion.current) snap() else spec

/** Float animation that jumps straight to the target when motion is reduced (progress bars, rotations). */
@Composable
fun animateMotionFloat(target: Float, label: String = "motion"): State<Float> =
    animateFloatAsState(target, motionSpec(tween(durationMillis = YomuMotion.SELECTION_MOVE_MS, easing = GlassEase)), label = label)

/** Shows [content] with an expand-and-fade (sections, filter groups); without animation when motion is reduced. */
@Composable
fun ExpandVisibility(visible: Boolean, modifier: Modifier = Modifier, content: @Composable AnimatedVisibilityScope.() -> Unit) {
    val reduce = LocalReduceMotion.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduce) {
            EnterTransition.None
        } else {
            expandVertically(tween(YomuMotion.EXPAND_MS, easing = GlassEase), expandFrom = Alignment.Top) +
                fadeIn(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase))
        },
        exit = if (reduce) {
            ExitTransition.None
        } else {
            shrinkVertically(tween(YomuMotion.COLLAPSE_MS, easing = GlassEase), shrinkTowards = Alignment.Top) +
                fadeOut(tween(YomuMotion.CONTENT_EXIT_MS, easing = GlassEase))
        },
        content = content,
    )
}

/** Cross-fades (with a slight zoom) between states such as an icon of a download state; instant when motion is reduced. */
@Composable
fun <S> MotionContent(
    targetState: S,
    modifier: Modifier = Modifier,
    label: String = "content",
    content: @Composable AnimatedContentScope.(S) -> Unit,
) {
    val reduce = LocalReduceMotion.current
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            if (reduce) {
                (EnterTransition.None togetherWith ExitTransition.None).using(null)
            } else {
                (fadeIn(tween(220, easing = GlassEase)) + scaleIn(tween(240, easing = GlassEase), initialScale = 0.90f)) togetherWith
                    fadeOut(tween(140, easing = GlassEase))
            }
        },
        contentAlignment = Alignment.Center,
        label = label,
        content = content,
    )
}

/**
 * A target that answers a press with a short, local change of tone (and an optional tiny scale) that returns when the
 * finger lifts or the gesture is cancelled (B3). Only the pressed target changes: no layout moves, focus indication and
 * the Material ripple stay, and reduced motion keeps an instant tone without scaling. Long press stays available for TalkBack.
 */
@Composable
fun PulseClickable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    onLongClickLabel: String? = null,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    shape: Shape = RectangleShape,
    /** A press also shrinks the target a little; off for rows and other full-width actions. */
    scaleOnPress: Boolean = false,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressPulse(interaction, enabled = enabled, scaleOnPress = scaleOnPress, pulseShape = shape)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = role,
                onClickLabel = onClickLabel,
                onLongClickLabel = onLongClickLabel,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        content = { content() },
    )
}

/**
 * The same press tone for a target that keeps its own gesture (`selectable`, a custom clickable): pass the interaction
 * source the gesture uses. Draws behind the content, so text and icons stay crisp.
 */
@Composable
fun Modifier.pressPulse(
    interaction: InteractionSource,
    enabled: Boolean = true,
    scaleOnPress: Boolean = false,
    pulseShape: Shape = RectangleShape,
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val active = pressed && enabled
    val duration = if (active) YomuMotion.PRESS_DOWN_MS else YomuMotion.PRESS_UP_MS
    val tone = MaterialTheme.colorScheme.onSurface
    val pulse by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = motionSpec(tween(durationMillis = duration, easing = GlassEase)),
        label = "press-pulse",
    )
    return this
        .graphicsLayer {
            if (scaleOnPress && !reduce) {
                scaleX = 1f - 0.03f * pulse
                scaleY = scaleX
            }
            shape = pulseShape
            clip = pulseShape != RectangleShape
        }
        .drawBehind { if (pulse > 0f) drawRect(tone, alpha = 0.10f * pulse) }
}

/**
 * Icon of an on/off state (a heart, a bookmark) that pops when it turns on: a short scale bounce and a colour fade.
 * Plain when motion is reduced.
 */
@Composable
fun PopIcon(
    on: Boolean,
    onIcon: ImageVector,
    offIcon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    onTint: Color = LocalContentColor.current,
    offTint: Color = LocalContentColor.current,
) {
    val reduce = LocalReduceMotion.current
    val scale = remember(reduce) { Animatable(1f) }
    // Only a change pops: the first composition (and returning to the screen) shows the icon as it is.
    val previous = remember(reduce) { booleanArrayOf(on) }
    LaunchedEffect(on, scale) {
        if (reduce || previous[0] == on) return@LaunchedEffect
        previous[0] = on
        if (on) scale.animateTo(1.14f, tween(YomuMotion.PRESS_DOWN_MS, easing = GlassEase))
        scale.animateTo(1f, YomuMotion.pressReturnSpring())
    }
    val tint by animateColorAsState(
        if (on) onTint else offTint,
        motionSpec(tween(250, easing = GlassEase)),
        label = "pop-tint",
    )
    Icon(
        if (on) onIcon else offIcon,
        contentDescription,
        modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scaleX
        },
        tint = tint,
    )
}

/** Morphs corner radius between resting and active states; instant when motion is reduced. */
@Composable
fun rememberMorphingShape(
    active: Boolean,
    restingCorner: Dp = 14.dp,
    activeCorner: Dp = 24.dp,
): Shape {
    val radius by animateDpAsState(
        targetValue = if (active) activeCorner else restingCorner,
        animationSpec = motionSpec(tween(200, easing = GlassEase)),
        label = "morph-corner",
    )
    return RoundedCornerShape(radius)
}

/** Animate only the drawing layer so the hit area and surrounding layout stay put. */
@Composable
fun Modifier.glassPress(
    source: InteractionSource,
    enabled: Boolean = true,
    glassSize: State<IntSize>? = null,
    contactTint: Color = Color.Transparent,
): Modifier =
    if (!enabled || LocalReduceMotion.current) this else {
        val pressed by source.collectIsPressedAsState()
        liquidPull(source, pressed, GlassTarget.Button, glassSize = glassSize, contactTint = contactTint)
    }

@Composable
internal fun supportsGlassMaterial() = android.os.Build.VERSION.SDK_INT >= 33 && !LocalReduceMotion.current &&
    LocalGlassOverlayView.current === LocalView.current && LocalView.current.isHardwareAccelerated &&
    LocalGlassContacts.current != null

/** Shared surface for controls on a bar which already supplies its blur. */
@Composable
fun Modifier.glassBarControl(
    source: InteractionSource? = null,
    role: GlassFinishRole = GlassFinishRole.Search,
    accent: Boolean = false,
    highlight: Color = Color.Transparent,
): Modifier = glassMaterialPress(source, LocalGlassSurfaces.current, role, highlight, accent)

@Composable
internal fun Modifier.glassMaterialPress(
    source: InteractionSource?,
    row: GlassSurfaceGroup?,
    role: GlassFinishRole,
    highlight: Color,
    accent: Boolean = false,
    glassSize: State<IntSize>? = null,
): Modifier {
    val overlay = if (accent) glassAccentOverlay() else Color.Transparent
    if (android.os.Build.VERSION.SDK_INT < 33 || row == null || !supportsGlassMaterial()) {
        val press = if (source == null) glassFieldPull(glassSize)
            else glassPress(source, glassSize = glassSize, contactTint = if (accent) glassAccentTint() else highlight)
        if (glassSize != null) return press
        return press.glassFinish(role, CircleShape, GlassBackdrop.AlreadyBlurred, overlay).background(highlight)
    }
    val colors = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val tint = overlay.compositeOver(role.base(colors.background, colors.surfaceContainerHigh, dark)).onBlurredBar(dark)
    val material = remember(row, source, role, dark) { GlassMaterial(row, role, dark) }
    val pressed = source?.collectIsPressedAsState()?.value ?: false
    val kind = if (source == null) GlassTarget.Field else GlassTarget.Button
    val surface = liquidPull(source ?: Unit, pressed, kind, glassSize, highlight.compositeOver(tint), material)
        .drawGlassMaterial(material, tint, highlight)
    return if (glassSize == null) surface.clip(CircleShape) else surface
}

/** Applied outside the clipped surface so the rim, backdrop and material contents travel together. */
@Composable
internal fun Modifier.glassDockPull(material: GlassMaterial?): Modifier =
    if (LocalReduceMotion.current) this else liquidPull(Unit, false, GlassTarget.Dock, material = material)

/** Do not consume pointer changes: the field still owns selection, caret and IME gestures. */
@Composable
fun Modifier.glassFieldPull(glassSize: State<IntSize>? = null): Modifier =
    if (LocalReduceMotion.current) this else liquidPull(Unit, false, GlassTarget.Field, glassSize = glassSize)

/** Give the floating action enough travel to meet the dock on a short horizontal pull. */
@Composable
internal fun Modifier.dockActionPull(source: InteractionSource, material: GlassMaterial?): Modifier =
    if (LocalReduceMotion.current) this else {
        val pressed by source.collectIsPressedAsState()
        liquidPull(source, pressed, GlassTarget.DockAction, material = material)
    }

private enum class GlassTarget { Button, Field, Dock, DockAction }

@Composable
private fun Modifier.liquidPull(
    key: Any,
    pressed: Boolean,
    kind: GlassTarget,
    glassSize: State<IntSize>? = null,
    contactTint: Color = Color.Transparent,
    material: GlassMaterial? = null,
): Modifier {
    // Clickable cancels outside its bounds. Keep tracking the original pointer independently.
    var held by remember(key) { mutableStateOf(false) }
    var drag by remember(key) { mutableStateOf(Offset.Zero) }
    val active = held || pressed
    // Keep the physical response tied to the finger even on devices with accelerated
    // animators. Compose still handles scale zero and intentional slow motion.
    val clock = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val speed = (clock?.scaleFactor ?: 1f).coerceIn(0.1f, 1f)
    val stiffness = (if (active) YomuMotion.GLASS_FOLLOW_STIFFNESS else YomuMotion.GLASS_RETURN_STIFFNESS) * speed * speed
    val damping = if (active) 0.81f else YomuMotion.GLASS_RETURN_DAMPING
    val pressure by animateFloatAsState(
        if (active) 1f else 0f,
        animationSpec = spring(damping, stiffness, visibilityThreshold = 0.001f),
        label = "glass-pressure",
    )
    val response = spring(damping, stiffness, visibilityThreshold = Offset(0.001f, 0.001f))
    // The outline yields early, but the centre continues to travel over a long drag.
    val distance = drag.getDistance()
    val resistance = when (kind) {
        GlassTarget.DockAction -> 195f
        GlassTarget.Button -> if (material?.dockTarget?.value != null) 90f else 290f
        GlassTarget.Dock, GlassTarget.Field -> 465f
    }
    val pull by animateOffsetAsState(drag / (distance + resistance), response, label = "glass-pull")
    // Animate strain separately: taking abs() after the spring would squash the glass
    // again on rebound instead of letting it overshoot its original dimensions.
    val strain by animateOffsetAsState(
        Offset(abs(drag.x), abs(drag.y)) / (distance + 125f),
        response,
        label = "glass-strain",
    )
    var contact by remember(key) { mutableStateOf(Offset.Zero) }
    val ink = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDarkScheme()) 0.21f else 0.10f)
    val light by animateFloatAsState(
        if (held) 1f else 0f,
        tween(if (held) 85 else 330, easing = GlassEase),
        label = "glass-contact",
    )
    val touch = observeGlassTouch(key, material, kind == GlassTarget.Button, onEnd = {
        held = false
        drag = Offset.Zero
    }) { origin, position, _ ->
        contact = position
        held = true
        drag = (position - origin) / 1.dp.toPx()
    }
    // Draw outside parent masks only while the glass moves. Keep pointer input and
    // semantics in the original row and let the row clip normally during scrolling.
    val scope = LocalSharedTransitionScope.current
    val moving by remember(key) { derivedStateOf { held || pressure != 0f || pull != Offset.Zero || strain != Offset.Zero } }
    // The dock is drawn above the scrolling page. Lift the stationary label too
    // while the dock paints its glass, otherwise the blur hides the label.
    val density = LocalDensity.current
    val joinedToResume by remember(material, density) {
        derivedStateOf {
            material != null && material.role != GlassFinishRole.Dock &&
                material.row.isResumeAnchor(material, density)
        }
    }
    val layer = if ((moving || joinedToResume) && scope != null && LocalGlassOverlayView.current === LocalView.current) {
        val visible = LocalSharedElementsEnabled.current
        with(scope) { touch.renderInSharedTransitionScopeOverlay { visible.value } }
    } else {
        touch
    }
    val pose: Density.(Size) -> GlassPose = remember(key, kind) {
        { size -> glassPose(kind, size, pressure, pull, strain) }
    }
    val connected = if (LocalGlassOverlayView.current === LocalView.current) {
        layer.glassContacts(moving, glassSize, contactTint, pose, kind == GlassTarget.DockAction, material) { pressure }
    } else layer
    return connected.graphicsLayer {
        val transform = pose(size)
        translationX = transform.x
        translationY = transform.y
        scaleX = transform.sx
        scaleY = transform.sy
    }.drawWithContent {
        val radius = size.minDimension * 2f
        val bounds = size.toRect()
        // A long field can keep the pointer within its bounds throughout a pull.
        // Fade the contact light before it reaches the seam with a neighbouring control.
        val intensity = light * (1f - strain.getDistance() * 1.85f).coerceIn(0f, 1f)
        if (intensity <= 0f || radius <= 0f || !bounds.inflate(radius).contains(contact)) {
            drawContent()
        } else {
            // Mask the light to the painted pixels, including inset fields and small icons.
            // Leave the moving layer itself unclipped when the finger travels outside.
            drawIntoCanvas { canvas ->
                canvas.withSaveLayer(bounds, Paint()) {
                    drawContent()
                    drawCircle(
                        Brush.radialGradient(listOf(ink, ink.copy(alpha = 0f)), contact, radius),
                        radius, contact, alpha = intensity, blendMode = BlendMode.SrcAtop,
                    )
                }
            }
        }
    }
}

private fun Density.glassPose(
    kind: GlassTarget,
    size: Size,
    pressure: Float,
    pull: Offset,
    strain: Offset,
): GlassPose {
    val diagonal = minOf(strain.x, strain.y).coerceAtLeast(0f)
    // Keep glyphs upright. Diagonal pulls change both dimensions without shearing the content.
    return when (kind) {
        GlassTarget.Dock -> {
            val translationX = pull.x * 24.dp.toPx()
            val translationY = pull.y * 25.dp.toPx()
            val scaleX = 1f - 0.05f * pressure + 0.08f * strain.x - 0.14f * strain.y + 0.05f * diagonal
            val scaleY = 1f - 0.075f * pressure + 0.15f * strain.y - 0.10f * strain.x - 0.04f * diagonal
            GlassPose(translationX, translationY, scaleX, scaleY)
        }
        GlassTarget.Field -> {
            val translationX = pull.x * 16.dp.toPx()
            val translationY = pull.y * 24.dp.toPx()
            val scaleX = 1f - 0.035f * pressure + 0.10f * strain.x - 0.11f * strain.y
            val scaleY = 1f - 0.015f * pressure + 0.105f * strain.y - 0.095f * strain.x
            GlassPose(translationX, translationY, scaleX, scaleY)
        }
        GlassTarget.Button, GlassTarget.DockAction -> {
            val travel = if (kind == GlassTarget.DockAction) 27.dp.toPx() else minOf(size.minDimension * 0.58f, 25.dp.toPx())
            val translationX = pull.x * travel
            val translationY = pull.y * travel
            val aspect = size.minDimension / size.maxDimension.coerceAtLeast(1f)
            val scaleX = 1f + aspect * (0.145f * strain.x - 0.135f * strain.y - 0.09f * pressure + 0.05f * diagonal)
            val scaleY = 1f - 0.09f * pressure + 0.15f * strain.y - aspect * (0.14f * strain.x + 0.055f * diagonal)
            GlassPose(translationX, translationY, scaleX, scaleY)
        }
    }
}

/** Reserve only a direct pull from a nearby button towards the resume action. */
internal fun Modifier.observeGlassTouch(
    key: Any,
    material: GlassMaterial?,
    canReachDock: Boolean,
    onEnd: () -> Unit = {},
    onTouch: androidx.compose.ui.unit.Density.(Offset, Offset, Boolean) -> Unit,
): Modifier = pointerInput(key, material, canReachDock) {
    awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        material?.dockTarget?.value = null
        var decide = canReachDock && material != null
        var captured = false
        try {
            onTouch(first.position, first.position, true)
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == first.id } ?: break
                if (!change.pressed) {
                    if (captured) change.consume()
                    break
                }
                val delta = change.position - first.position
                if (decide && delta.getDistance() >= viewConfiguration.touchSlop) {
                    decide = false
                    val source = material?.contact
                    if (!change.isConsumed && delta.y > abs(delta.x) && source != null) {
                        val target = material.row.resumeBelow(source, this)
                        material.dockTarget.value = target
                        captured = target != null
                    }
                }
                if (captured) change.consume()
                onTouch(first.position, change.position, false)
            }
        } finally {
            onEnd()
        }
    }
}

/** Gentler press compression for full-width cards so tiles feel responsive without excessive shrink. */
@Composable
fun Modifier.glassCardPress(source: InteractionSource): Modifier =
    glassPressScale(source, pressedScale = 0.975f, label = "glass-card-press")

@Composable
private fun Modifier.glassPressScale(source: InteractionSource, pressedScale: Float, label: String): Modifier {
    if (LocalReduceMotion.current) return this
    val down by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (down) pressedScale else 1f,
        animationSpec = if (down) {
            tween(YomuMotion.PRESS_DOWN_MS, easing = GlassEase)
        } else {
            YomuMotion.pressReturnSpring()
        },
        label = label,
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
