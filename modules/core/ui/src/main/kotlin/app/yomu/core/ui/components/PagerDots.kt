package app.yomu.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Transfer the capsule's extra width between neighbours in sync with the finger, including reversals. */
@Composable
fun PagerDots(
    pager: PagerState,
    active: Color,
    inactive: Color,
    modifier: Modifier = Modifier,
    diameter: Dp = 6.dp,
) {
    val count = pager.pageCount
    if (count < 2) return
    val reduce = LocalReduceMotion.current
    val gap = 6.dp
    val track = 20.dp + (diameter + gap) * (count - 1)
    Canvas(modifier.width(track).height(diameter)) {
        val position = (pager.currentPage + if (reduce) 0f else pager.currentPageOffsetFraction)
            .coerceIn(0f, count - 1f)
        val unit = size.width / track.toPx()
        val radius = CornerRadius(size.height / 2)
        var x = 0f
        repeat(count) { index ->
            val weight = (1f - abs(position - index)).coerceAtLeast(0f)
            val width = (diameter.toPx() + (20.dp - diameter).toPx() * weight) * unit
            val left = if (layoutDirection == LayoutDirection.Rtl) size.width - x - width else x
            drawRoundRect(lerp(inactive, active, weight), Offset(left, 0f), Size(width, size.height), radius)
            x += width + gap.toPx() * unit
        }
    }
}
