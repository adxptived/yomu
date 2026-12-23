package app.yomu.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter

@Composable
internal fun DockIcon(
    item: NavItem,
    selected: Boolean,
    ink: Color,
    modifier: Modifier,
    direction: Int = 1,
    muted: Color = ink,
) {
    val tab = item.tab
    if (tab == null || LocalReduceMotion.current) {
        Icon(if (selected) item.selectedIcon else item.icon, null, modifier, tint = if (selected) ink else muted)
        return
    }
    val phase = remember { Animatable(1f) }
    val previous = remember { booleanArrayOf(selected) }
    val sign = remember { intArrayOf(direction) }
    LaunchedEffect(selected) {
        val arriving = selected && !previous[0]
        previous[0] = selected
        if (arriving) {
            sign[0] = direction
            phase.snapTo(0f)
            val durationMs = when (tab) {
                NavTab.LIBRARY -> 440
                NavTab.HISTORY -> 460
                NavTab.CATALOG -> 480
                NavTab.DICTIONARY -> 420
                NavTab.SETTINGS -> 420
            }
            phase.animateTo(1f, tween(durationMs, easing = LinearEasing))
        } else {
            phase.snapTo(1f)
        }
    }
    val weight = animateFloatAsState(
        if (selected) 1f else 0f,
        motionSpec(tween(240, easing = GlassEase)),
        label = "dock-ink",
    )
    val outline = rememberVectorPainter(item.icon)
    val filled = rememberVectorPainter(item.selectedIcon)
    val tint = remember(ink) { ColorFilter.tint(ink) }
    val dim = remember(muted) { ColorFilter.tint(muted) }
    val needlePath = remember { Path() }
    Canvas(modifier) {
        val t = phase.value
        val u = size.width / 24f
        val fill = weight.value
        val activeColor = lerp(muted, ink, fill)

        fun render() {
            if (fill < 1f) with(outline) { draw(size, alpha = 1f - fill, colorFilter = dim) }
            if (fill > 0f) with(filled) { draw(size, alpha = fill, colorFilter = tint) }
        }

        if (t >= 1f || t <= 0f) {
            render()
            return@Canvas
        }
        when (tab) {
            // Library: spine stays fixed; right page turns noticeably (scaleX 0.48 -> 1.08), left page follows (0.65 -> 1.05)
            NavTab.LIBRARY -> repeat(2) { side ->
                val left = side == 0
                val bend = velvetGesture((t - if (left) .08f else 0f) / .92f, if (left) .16f else .22f)
                val width = 1f - (if (left) .35f else .52f) * bend
                clipRect(left = side * center.x, right = (side + 1) * center.x) {
                    scale(width, 1f, Offset((if (left) 10.5f else 13.5f) * u, center.y)) { render() }
                }
            }
            // Activity: 3 bars sequentially dip & rebound (scaleY 0.50 -> 1.14) from shared bottom baseline
            NavTab.HISTORY -> repeat(3) { i ->
                val lift = velvetGesture((t - i * .09f) / .82f, .28f)
                clipRect(left = i * 8f * u, right = (i + 1) * 8f * u) {
                    scale(1f, 1f - .48f * lift, Offset(center.x, 20f * u)) { render() }
                }
            }
            // Catalog: outer compass ring stays COMPLETELY STILL, ONLY the diamond needle swings (-44° -> +9° -> 0°)
            NavTab.CATALOG -> drawCompassParts(
                u = u,
                color = activeColor,
                fillAlpha = fill,
                needleAngle = -sign[0] * 44f * velvetGesture(t, .22f),
                needle = needlePath,
            )
            // Dictionary: left glyph shifts down (+3.2u), right glyph shifts up (-3.2u) in opposite directions
            NavTab.DICTIONARY -> repeat(2) { side ->
                val left = side == 0
                val shift = (if (left) 1f else -1f) * 3.2f * u * velvetGesture((t - if (left) 0f else .06f) / .94f, .28f)
                clipRect(left = side * center.x, right = (side + 1) * center.x) {
                    translate(top = shift) { render() }
                }
            }
            // Settings: outer gear teeth rotate (-30° -> +6° -> 0°) while center remains anchored
            NavTab.SETTINGS -> rotate(-30f * velvetGesture(t, .20f)) { render() }
        }
    }
}

private fun DrawScope.drawCompassParts(
    u: Float,
    color: Color,
    fillAlpha: Float,
    needleAngle: Float,
    needle: Path,
) {
    val stroke = Stroke(width = 1.85f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    // Stationary outer compass bezel
    drawCircle(color = color, radius = 9.6f * u, center = Offset(12f * u, 12f * u), style = stroke)
    // Independent swinging diamond needle
    needle.reset()
    needle.moveTo(16.6f * u, 7.4f * u)
    needle.lineTo(13.8f * u, 13.8f * u)
    needle.lineTo(7.4f * u, 16.6f * u)
    needle.lineTo(10.2f * u, 10.2f * u)
    needle.close()
    rotate(needleAngle, pivot = Offset(12f * u, 12f * u)) {
        if (fillAlpha > 0.01f) {
            drawPath(needle, color = color.copy(alpha = color.alpha * fillAlpha))
        }
        drawPath(needle, color = color, style = stroke)
    }
}
