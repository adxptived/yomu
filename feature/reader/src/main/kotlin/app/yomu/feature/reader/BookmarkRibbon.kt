package app.yomu.feature.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import app.yomu.core.ui.components.LocalReduceMotion
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** A quiet silk bookmark that drops from the top edge when the current chapter is bookmarked. */
@Composable
fun BookmarkRibbon(bookmarked: Boolean, color: Color, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    AnimatedVisibility(
        bookmarked,
        enter = if (reduce) EnterTransition.None else expandVertically(),
        exit = if (reduce) ExitTransition.None else shrinkVertically(),
        modifier = modifier,
    ) {
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val width = size.width.coerceAtMost(28.dp.toPx())
            drawRect(color, size = androidx.compose.ui.geometry.Size(width, size.height))
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, size.height - 6.dp.toPx())
                lineTo(width / 2f, size.height)
                lineTo(width, size.height - 6.dp.toPx())
                close()
            }
            drawPath(path, Color.Black.copy(alpha = .16f))
        }
    }
}
