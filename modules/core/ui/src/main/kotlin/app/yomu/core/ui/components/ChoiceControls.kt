package app.yomu.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor

/** A null callback leaves input and accessibility to the enclosing row. */
@Composable
fun YomuCheckbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    val target = if (onCheckedChange == null) modifier else {
        modifier.size(48.dp).clip(CircleShape).toggleable(
            value = checked,
            interactionSource = interaction,
            indication = null,
            role = Role.Checkbox,
            onValueChange = {
                haptic.tick()
                onCheckedChange(it)
            },
        )
    }
    val pressed by interaction.collectIsPressedAsState()
    ChoiceMark(checked, multiple = true, modifier = target, pressed = pressed)
}

/** Tri-state checkbox (`Off ↔ On (✓) ↔ Indeterminate (−)`) with smooth path morphing and haptic feedback. */
@Composable
fun YomuTriStateCheckbox(
    state: ToggleableState,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    val target = if (onClick == null) modifier else {
        modifier.size(48.dp).clip(CircleShape).triStateToggleable(
            state = state,
            interactionSource = interaction,
            indication = null,
            role = Role.Checkbox,
            onClick = {
                haptic.tick()
                onClick()
            },
        )
    }
    val pressed by interaction.collectIsPressedAsState()
    ChoiceMark(state != ToggleableState.Off, multiple = true, modifier = target, tab = state, pressed = pressed)
}

@Composable
fun YomuRadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    val target = if (onClick == null) modifier else {
        modifier.size(48.dp).clip(CircleShape).selectable(
            selected = selected,
            interactionSource = interaction,
            indication = null,
            role = Role.RadioButton,
            onClick = {
                haptic.tick()
                onClick()
            },
        )
    }
    val pressed by interaction.collectIsPressedAsState()
    ChoiceMark(selected, multiple = false, modifier = target, pressed = pressed)
}

@Composable
internal fun TabChoiceMark(state: ToggleableState) {
    ChoiceMark(state != ToggleableState.Off, multiple = true, modifier = Modifier, tab = state)
}

@Composable
private fun ChoiceMark(
    selected: Boolean,
    multiple: Boolean,
    modifier: Modifier,
    tab: ToggleableState? = null,
    pressed: Boolean = false,
) {
    val fraction by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = motionSpec(tween(if (multiple) 400 else 360, easing = YomuMotion.IconEase)),
        label = "choice-fraction",
    )
    val minusMorph by animateFloatAsState(
        targetValue = if (tab == ToggleableState.Indeterminate) 1f else 0f,
        animationSpec = motionSpec(tween(340, easing = YomuMotion.IconEase)),
        label = "choice-minus",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !LocalReduceMotion.current) 0.88f else 1f,
        animationSpec = if (pressed) tween(YomuMotion.PRESS_DOWN_MS, easing = GlassEase) else YomuMotion.pressReturnSpring(),
        label = "choice-press",
    )
    val colors = MaterialTheme.colorScheme
    val shape = if (multiple && tab == null) RoundedCornerShape(7.dp) else CircleShape
    val activeInk = yomuAccentContainerColor()
    val inactiveFill = colors.onSurface.copy(alpha = 0.04f)
    val inactiveBorder = colors.onSurface.copy(alpha = 0.58f)
    val glyphColor = yomuAccentContentColor()
    val strokeBorder = if (!multiple) (1.5f + 0.5f * fraction).dp else 1.5.dp
    val fullPath = remember { Path() }
    val segmentPath = remember { Path() }
    val measure = remember { PathMeasure() }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(24.dp).graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(21.dp)
                    .background(lerp(inactiveFill, activeInk, fraction), shape)
                    .border(strokeBorder, lerp(inactiveBorder, activeInk, fraction), shape),
                contentAlignment = Alignment.Center,
            ) {
                if (multiple) {
                    Canvas(Modifier.size(16.dp)) {
                        if (fraction <= 0.01f) return@Canvas
                        val w = size.width
                        val h = size.height
                        // Smoothly morph points between Check (m=0) and Minus (m=1)
                        val m = minusMorph
                        val x0 = lerpFloat(w * 0.16f, w * 0.22f, m)
                        val y0 = lerpFloat(h * 0.52f, h * 0.50f, m)
                        val x1 = lerpFloat(w * 0.40f, w * 0.50f, m)
                        val y1 = lerpFloat(h * 0.76f, h * 0.50f, m)
                        val x2 = lerpFloat(w * 0.86f, w * 0.78f, m)
                        val y2 = lerpFloat(h * 0.26f, h * 0.50f, m)
                        fullPath.reset()
                        fullPath.moveTo(x0, y0)
                        fullPath.lineTo(x1, y1)
                        fullPath.lineTo(x2, y2)
                        measure.setPath(fullPath, false)
                        segmentPath.reset()
                        measure.getSegment(0f, measure.length * fraction, segmentPath, true)
                        drawPath(
                            path = segmentPath,
                            color = glyphColor,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                } else {
                    Box(
                        Modifier.size(9.dp).graphicsLayer {
                            alpha = fraction
                            scaleX = fraction
                            scaleY = fraction
                        }.background(glyphColor, CircleShape),
                    )
                }
            }
        }
    }
}

private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t
