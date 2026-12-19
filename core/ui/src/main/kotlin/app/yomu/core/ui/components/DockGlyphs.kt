package app.yomu.core.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Keep the same silhouette while the dock crossfades between outline and fill. */
private fun dockGlyph(name: String, filled: Boolean, draw: PathBuilder.() -> Unit) =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        val ink = SolidColor(Color.Black)
        path(
            fill = if (filled) ink else null,
            stroke = ink,
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = draw,
        )
    }.build()

private fun PathBuilder.columnPath(x: Float, top: Float) {
    moveTo(x, 19f)
    lineTo(x, top + 1f)
    quadTo(x, top, x + 1f, top)
    lineTo(x + 2.5f, top)
    quadTo(x + 3.5f, top, x + 3.5f, top + 1f)
    lineTo(x + 3.5f, 19f)
    quadTo(x + 3.5f, 20f, x + 2.5f, 20f)
    lineTo(x + 1f, 20f)
    quadTo(x, 20f, x, 19f)
    close()
}

internal fun shelfGlyph(filled: Boolean) = dockGlyph("Library", filled) {
    moveTo(10.5f, 6f)
    quadTo(7f, 3.8f, 2f, 4.6f)
    lineTo(2f, 18.2f)
    quadTo(7f, 17.4f, 10.5f, 19.6f)
    close()
    moveTo(13.5f, 6f)
    quadTo(17f, 3.8f, 22f, 4.6f)
    lineTo(22f, 18.2f)
    quadTo(17f, 17.4f, 13.5f, 19.6f)
    close()
}

internal fun activityGlyph(filled: Boolean) = dockGlyph("Activity", filled) {
    columnPath(3f, 11f)
    columnPath(10.25f, 4f)
    columnPath(17.5f, 8f)
}

internal val ResumeGlyph = dockGlyph("Resume", true) {
    moveTo(5.8f, 6.3f)
    curveTo(5.8f, 3.8f, 7.4f, 3f, 9.5f, 4.2f)
    lineTo(18.9f, 9.8f)
    curveTo(21.3f, 11.2f, 21.3f, 12.8f, 18.9f, 14.2f)
    lineTo(9.5f, 19.8f)
    curveTo(7.4f, 21f, 5.8f, 20.2f, 5.8f, 17.7f)
    close()
}
