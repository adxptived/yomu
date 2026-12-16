package app.yomu.feature.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.YomuMotion

/** A quiet silk bookmark ribbon with swallowtail notch dropping from the top edge when the chapter is bookmarked. */
@Composable
fun BookmarkRibbon(
    bookmarked: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val reduce = LocalReduceMotion.current
    AnimatedVisibility(
        bookmarked,
        enter = if (reduce) EnterTransition.None else expandVertically(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase), expandFrom = Alignment.Top),
        exit = if (reduce) ExitTransition.None else shrinkVertically(tween(YomuMotion.CONTENT_EXIT_MS, easing = GlassEase), shrinkTowards = Alignment.Top),
        modifier = modifier,
    ) {
        Canvas(
            Modifier
                .width(24.dp)
                .height(32.dp)
                .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        ) {
            val notch = 7.dp.toPx()
            val ribbon = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height)
                lineTo(size.width / 2f, size.height - notch)
                lineTo(0f, size.height)
                close()
            }
            drawPath(ribbon, color)
        }
    }
}
