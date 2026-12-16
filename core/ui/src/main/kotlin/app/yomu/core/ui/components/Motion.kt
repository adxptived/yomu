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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Expressive motion tokens shared by menus, dialogs, tabs, routes and overlays. */
object YomuMotion {
    const val SEARCH_OPEN_MS = 600
    const val SEARCH_CLOSE_MS = 480
    const val SEARCH_TEXT_DELAY_MS = 58
    const val SEARCH_TEXT_REVEAL_FRACTION = 0.58f
    const val SEARCH_FOCUS_THRESHOLD = 0.90f
    const val PRESS_DOWN_MS = 155
    const val PRESS_UP_MS = 240
    const val SELECTION_MARK_MS = 240
    const val SELECTION_COLOR_MS = 250
    const val SELECTION_MOVE_MS = 280
    const val MENU_OPEN_MS = 500
    const val MENU_CLOSE_MS = 360
    const val BACK_SETTLE_MS = 180
    const val NAV_BAR_ENTER_MS = 380
    const val NAV_BAR_EXIT_MS = 200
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
    val ScreenEase: Easing = CubicBezierEasing(0.20f, 0.90f, 0.20f, 1f)
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    fun <T> navBarSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.86f, stiffness = 360f)

    fun <T> segmentedSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.85f, stiffness = 440f)

    fun <T> spatialSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.84f, stiffness = 420f)

    fun <T> fastSpatialSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.82f, stiffness = 520f)

    fun <T> slowSpatialSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.85f, stiffness = 260f)

    fun <T> pressReturnSpring(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.87f, stiffness = 240f)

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
                EnterTransition.None togetherWith ExitTransition.None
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
    val duration = if (active) 75 else YomuMotion.PRESS_UP_MS
    val tone by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = motionSpec(tween(durationMillis = duration, easing = GlassEase)),
        label = "press-pulse-tone",
    )
    val factor by animateFloatAsState(
        targetValue = if (active && scaleOnPress && !reduce) 0.97f else 1f,
        animationSpec = motionSpec(tween(durationMillis = duration, easing = GlassEase)),
        label = "press-pulse-scale",
    )
    return this
        .graphicsLayer {
            scaleX = factor
            scaleY = factor
            shape = pulseShape
            clip = pulseShape != RectangleShape
        }
        .background(tone)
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
    val scale = remember { Animatable(1f) }
    // Only a change pops: the first composition (and returning to the screen) shows the icon as it is.
    val first = remember { BooleanArray(1) { true } }
    LaunchedEffect(on) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        if (reduce || !on) { scale.snapTo(1f); return@LaunchedEffect }
        scale.snapTo(0.6f)
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium))
    }
    val tint by animateColorAsState(
        if (on) onTint else offTint,
        motionSpec(tween(250, easing = GlassEase)),
        label = "pop-tint",
    )
    Icon(if (on) onIcon else offIcon, contentDescription, modifier.scale(scale.value), tint = tint)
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
fun Modifier.glassPress(source: InteractionSource): Modifier =
    glassPressScale(source, pressedScale = 0.94f, label = "glass-press")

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
