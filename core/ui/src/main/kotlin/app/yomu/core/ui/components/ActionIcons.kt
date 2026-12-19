package app.yomu.core.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** One 24 dp grid for recurring actions in bars, menus and search fields. */
object ActionIcons {
    private fun outline(name: String, mirrored: Boolean = false, draw: PathBuilder.() -> Unit) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirrored).apply {
            path(
                stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
                pathBuilder = draw,
            )
        }.build()

    val Back by lazy {
        outline("Back", mirrored = true) {
            moveTo(11f, 4.5f)
            lineTo(3.5f, 12f)
            lineTo(11f, 19.5f)
            moveTo(4f, 12f)
            lineTo(20.5f, 12f)
        }
    }

    val Forward by lazy {
        outline("Forward", mirrored = true) {
            moveTo(13f, 4.5f)
            lineTo(20.5f, 12f)
            lineTo(13f, 19.5f)
            moveTo(20f, 12f)
            lineTo(3.5f, 12f)
        }
    }

    val Check by lazy {
        outline("Check") {
            moveTo(3.5f, 12f)
            lineTo(9f, 17.5f)
            lineTo(20.5f, 6f)
        }
    }

    val Add by lazy {
        outline("Add") {
            moveTo(4f, 12f)
            lineTo(20f, 12f)
            moveTo(12f, 4f)
            lineTo(12f, 20f)
        }
    }

    val Bookmark by lazy { bookmark(false) }
    val BookmarkFilled by lazy { bookmark(true) }

    private fun bookmark(filled: Boolean) =
        ImageVector.Builder(if (filled) "Saved" else "Bookmark", 24.dp, 24.dp, 24f, 24f).apply {
            val ink = SolidColor(Color.Black)
            path(
                stroke = ink, strokeLineWidth = 1.9f, strokeLineJoin = StrokeJoin.Round,
                fill = if (filled) ink else null,
            ) {
                moveTo(5.5f, 20.8f)
                lineTo(5.5f, 6f)
                quadTo(5.5f, 3f, 8.5f, 3f)
                lineTo(15.5f, 3f)
                quadTo(18.5f, 3f, 18.5f, 6f)
                lineTo(18.5f, 20.8f)
                lineTo(12f, 16.8f)
                close()
            }
        }.build()

    val Close by lazy {
        outline("Close") {
            moveTo(5.5f, 5.5f)
            lineTo(18.5f, 18.5f)
            moveTo(18.5f, 5.5f)
            lineTo(5.5f, 18.5f)
        }
    }

    val Refresh by lazy {
        outline("Refresh") {
            moveTo(20f, 9f)
            curveTo(18.8f, 5.7f, 15.7f, 3.5f, 12f, 3.5f)
            curveTo(7.3f, 3.5f, 3.5f, 7.3f, 3.5f, 12f)
            curveTo(3.5f, 16.7f, 7.3f, 20.5f, 12f, 20.5f)
            curveTo(15.7f, 20.5f, 18.8f, 18.3f, 20f, 15f)
            moveTo(20f, 3.8f)
            lineTo(20f, 9f)
            lineTo(14.8f, 9f)
        }
    }

    val Search by lazy {
        outline("Search") {
            circle(10.4f, 10.4f, 7.1f)
            moveTo(15.5f, 15.5f)
            lineTo(20.8f, 20.8f)
        }
    }

    val More by lazy {
        ImageVector.Builder("More", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                circle(12f, 5.5f, 1.8f)
                circle(12f, 12f, 1.8f)
                circle(12f, 18.5f, 1.8f)
            }
        }.build()
    }

    val Adjust by lazy {
        outline("Adjust") {
            moveTo(3f, 7.5f)
            lineTo(6f, 7.5f)
            circle(8.5f, 7.5f, 2.5f)
            moveTo(11f, 7.5f)
            lineTo(21f, 7.5f)
            moveTo(3f, 16.5f)
            lineTo(13f, 16.5f)
            circle(15.5f, 16.5f, 2.5f)
            moveTo(18f, 16.5f)
            lineTo(21f, 16.5f)
        }
    }

    val Edit by lazy {
        outline("Edit") {
            moveTo(3.5f, 20.5f)
            lineTo(4.5f, 15.6f)
            lineTo(16.2f, 3.9f)
            curveTo(18.8f, 1.3f, 22.7f, 5.2f, 20.1f, 7.8f)
            lineTo(8.4f, 19.5f)
            close()
            moveTo(14.3f, 5.8f)
            lineTo(18.2f, 9.7f)
        }
    }

    val Download by lazy {
        outline("Download") {
            moveTo(12f, 3f)
            lineTo(12f, 15f)
            moveTo(7.5f, 10.5f)
            lineTo(12f, 15f)
            lineTo(16.5f, 10.5f)
            moveTo(3.5f, 15.5f)
            lineTo(3.5f, 17.5f)
            quadTo(3.5f, 20.5f, 6.5f, 20.5f)
            lineTo(17.5f, 20.5f)
            quadTo(20.5f, 20.5f, 20.5f, 17.5f)
            lineTo(20.5f, 15.5f)
        }
    }

    val Delete by lazy {
        outline("Delete") {
            moveTo(3f, 6f)
            lineTo(21f, 6f)
            moveTo(9f, 6f)
            lineTo(9f, 3f)
            lineTo(15f, 3f)
            lineTo(15f, 6f)
            moveTo(5f, 6f)
            lineTo(6f, 18.5f)
            quadTo(6.2f, 21f, 8.5f, 21f)
            lineTo(15.5f, 21f)
            quadTo(17.8f, 21f, 18f, 18.5f)
            lineTo(19f, 6f)
            moveTo(10f, 10f)
            lineTo(10f, 17f)
            moveTo(14f, 10f)
            lineTo(14f, 17f)
        }
    }
}

private fun PathBuilder.circle(x: Float, y: Float, r: Float) {
    val k = 0.552285f * r
    moveTo(x + r, y)
    curveTo(x + r, y + k, x + k, y + r, x, y + r)
    curveTo(x - k, y + r, x - r, y + k, x - r, y)
    curveTo(x - r, y - k, x - k, y - r, x, y - r)
    curveTo(x + k, y - r, x + r, y - k, x + r, y)
    close()
}
