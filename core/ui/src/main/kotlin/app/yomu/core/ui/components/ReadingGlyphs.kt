package app.yomu.core.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun readingGlyph(name: String, lines: PathBuilder.() -> Unit) =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = lines,
        )
    }.build()

/** A turning leaf above the fold, paired with the broken ribbon of a set-aside book. */
val ReadingGlyph by lazy {
    readingGlyph("TurningLeaf") {
        moveTo(12f, 20f)
        curveTo(9f, 17.8f, 5.8f, 17.4f, 2.5f, 18f)
        lineTo(2.5f, 6f)
        curveTo(6.2f, 5.3f, 9.4f, 6.2f, 12f, 8f)
        lineTo(12f, 20f)
        curveTo(14.8f, 18f, 18.1f, 17.3f, 21.5f, 18f)
        lineTo(21.5f, 6f)
        moveTo(12f, 16f)
        curveTo(13.4f, 14f, 15.2f, 12.7f, 18f, 12f)
        lineTo(18f, 2.8f)
        curveTo(15.1f, 3.6f, 13.1f, 5.4f, 12f, 8f)
    }
}

val DroppedGlyph by lazy {
    readingGlyph("BrokenRibbon") {
        moveTo(5f, 12f)
        lineTo(5f, 5f)
        quadTo(5f, 3f, 7f, 3f)
        lineTo(17f, 3f)
        quadTo(19f, 3f, 19f, 5f)
        lineTo(19f, 8f)
        lineTo(13f, 11f)
        lineTo(11f, 9f)
        close()
        moveTo(5f, 15.8f)
        lineTo(11f, 12.8f)
        lineTo(13f, 14.8f)
        lineTo(19f, 11.8f)
        lineTo(19f, 21f)
        lineTo(12f, 17.5f)
        lineTo(5f, 21f)
        close()
    }
}
