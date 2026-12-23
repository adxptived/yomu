package app.yomu.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter

// Each segment meets the next with zero velocity. The return gets more time than the initial lift.
private fun gesture(t: Float, overshoot: Float): Float {
    fun ease(x: Float) = x * x * (3f - 2f * x)
    return when {
        t <= 0f || t >= 1f -> 0f
        t < .38f -> ease(t / .38f)
        t < .81f -> 1f - (1f + overshoot) * ease((t - .38f) / .43f)
        else -> -overshoot * (1f - ease((t - .81f) / .19f))
    }
}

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
            phase.animateTo(1f, tween(800, easing = LinearEasing))
        } else phase.snapTo(1f)
    }
    val weight = animateFloatAsState(
        if (selected) 1f else 0f, motionSpec(tween(260, easing = GlassEase)), label = "dock-ink",
    )
    val outline = rememberVectorPainter(item.icon)
    val filled = rememberVectorPainter(item.selectedIcon)
    val tint = remember(ink) { ColorFilter.tint(ink) }
    val dim = remember(muted) { ColorFilter.tint(muted) }
    Canvas(modifier) {
        val t = phase.value
        val u = size.width / 24f
        val fill = weight.value
        fun render() {
            if (fill < 1f) with(outline) { draw(size, alpha = 1f - fill, colorFilter = dim) }
            if (fill > 0f) with(filled) { draw(size, alpha = fill, colorFilter = tint) }
        }
        if (t >= 1f || t <= 0f) {
            render()
            return@Canvas
        }
        when (tab) {
            NavTab.LIBRARY -> repeat(2) { side ->
                val left = side == 0
                val bend = gesture((t - if (left) .07f else 0f) / .93f, .12f)
                val width = 1f - (if (left) .21f else .32f) * bend
                clipRect(left = side * center.x, right = (side + 1) * center.x) {
                    scale(width, 1f, Offset((if (left) 10.5f else 13.5f) * u, center.y)) { render() }
                }
            }
            NavTab.HISTORY -> repeat(3) { i ->
                val lift = gesture((t - i * .07f) / .86f, .22f)
                clipRect(left = i * 8 * u, right = (i + 1) * 8 * u) {
                    scale(1f, 1f - .32f * lift, Offset(center.x, 20f * u)) { render() }
                }
            }
            NavTab.CATALOG -> rotate(-sign[0] * 38f * gesture(t, .13f)) { render() }
            NavTab.DICTIONARY -> translate(top = -2f * u * gesture(t, .16f)) { render() }
            NavTab.SETTINGS -> rotate(-24f * gesture(t, .13f)) { render() }
        }
    }
}
