package app.yomu.core.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

val YomuStar by lazy { starVector(true) }
val YomuStarOutline by lazy { starVector(false) }

private fun starVector(filled: Boolean) = ImageVector.Builder(
    name = if (filled) "YomuStar" else "YomuStarOutline",
    defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).apply {
    val ink = SolidColor(Color.Black)
    path(fill = if (filled) ink else null, stroke = ink, strokeLineWidth = 1.8f, strokeLineJoin = StrokeJoin.Round) {
        moveTo(10.65f, 3.55f)
        curveTo(11.2f, 2.37f, 12.8f, 2.37f, 13.35f, 3.55f)
        lineTo(15.62f, 8.1f)
        lineTo(20.55f, 8.87f)
        curveTo(21.87f, 9.07f, 22.27f, 10.52f, 21.32f, 11.46f)
        lineTo(17.76f, 15f)
        lineTo(18.55f, 19.92f)
        curveTo(18.76f, 21.22f, 17.5f, 22.08f, 16.32f, 21.46f)
        lineTo(12f, 19.14f)
        lineTo(7.68f, 21.46f)
        curveTo(6.5f, 22.08f, 5.24f, 21.22f, 5.45f, 19.92f)
        lineTo(6.24f, 15f)
        lineTo(2.68f, 11.46f)
        curveTo(1.73f, 10.52f, 2.13f, 9.07f, 3.45f, 8.87f)
        lineTo(8.38f, 8.1f)
        close()
    }
}.build()
