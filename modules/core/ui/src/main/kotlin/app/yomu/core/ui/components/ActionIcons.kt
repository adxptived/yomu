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

    val Minus by lazy {
        outline("Minus") {
            moveTo(5f, 12f)
            lineTo(19f, 12f)
        }
    }

    val ChevronDown by lazy {
        outline("ChevronDown") {
            moveTo(6f, 9.5f)
            lineTo(12f, 15.5f)
            lineTo(18f, 9.5f)
        }
    }

    val ChevronRight by lazy {
        outline("ChevronRight", mirrored = true) {
            moveTo(9.5f, 6f)
            lineTo(15.5f, 12f)
            lineTo(9.5f, 18f)
        }
    }

    val Sort by lazy {
        outline("Sort") {
            moveTo(4f, 7f)
            lineTo(20f, 7f)
            moveTo(6.5f, 12f)
            lineTo(17.5f, 12f)
            moveTo(9.5f, 17f)
            lineTo(14.5f, 17f)
        }
    }

    val Copy by lazy {
        outline("Copy") {
            moveTo(8.5f, 10.5f)
            quadTo(8.5f, 8.5f, 10.5f, 8.5f)
            lineTo(17.5f, 8.5f)
            quadTo(19.5f, 8.5f, 19.5f, 10.5f)
            lineTo(19.5f, 18.5f)
            quadTo(19.5f, 20.5f, 17.5f, 20.5f)
            lineTo(10.5f, 20.5f)
            quadTo(8.5f, 20.5f, 8.5f, 18.5f)
            close()
            moveTo(5.5f, 15.5f)
            lineTo(5.5f, 5.5f)
            quadTo(5.5f, 3.5f, 7.5f, 3.5f)
            lineTo(15f, 3.5f)
        }
    }

    val Share by lazy {
        outline("Share") {
            circle(18f, 5.5f, 2.5f)
            circle(6f, 12f, 2.5f)
            circle(18f, 18.5f, 2.5f)
            moveTo(8.3f, 10.8f)
            lineTo(15.7f, 6.7f)
            moveTo(8.3f, 13.2f)
            lineTo(15.7f, 17.3f)
        }
    }

    val Bell by lazy {
        outline("Bell") {
            moveTo(5f, 17f)
            lineTo(19f, 17f)
            lineTo(17.5f, 15f)
            lineTo(17.5f, 10f)
            curveTo(17.5f, 6.2f, 15.2f, 3.8f, 12f, 3.8f)
            curveTo(8.8f, 3.8f, 6.5f, 6.2f, 6.5f, 10f)
            lineTo(6.5f, 15f)
            close()
            moveTo(10f, 20f)
            lineTo(14f, 20f)
        }
    }

    val Play by lazy {
        outline("Play") {
            moveTo(7f, 4.5f)
            lineTo(19.5f, 12f)
            lineTo(7f, 19.5f)
            close()
        }
    }

    val Pause by lazy {
        outline("Pause") {
            moveTo(7.5f, 5f)
            lineTo(7.5f, 19f)
            moveTo(16.5f, 5f)
            lineTo(16.5f, 19f)
        }
    }

    val Visibility by lazy {
        outline("Visibility") {
            moveTo(2.5f, 12f)
            quadTo(12f, 3.5f, 21.5f, 12f)
            quadTo(12f, 20.5f, 2.5f, 12f)
            close()
            circle(12f, 12f, 3f)
        }
    }

    val VisibilityOff by lazy {
        outline("VisibilityOff") {
            moveTo(2.5f, 12f)
            quadTo(12f, 3.5f, 21.5f, 12f)
            quadTo(12f, 20.5f, 2.5f, 12f)
            close()
            circle(12f, 12f, 3f)
            moveTo(4f, 4f)
            lineTo(20f, 20f)
        }
    }

    val OpenInNew by lazy {
        outline("OpenInNew", mirrored = true) {
            moveTo(14f, 4f)
            lineTo(20f, 4f)
            lineTo(20f, 10f)
            moveTo(10.5f, 13.5f)
            lineTo(19.5f, 4.5f)
            moveTo(18f, 14f)
            lineTo(18f, 18f)
            quadTo(18f, 20f, 16f, 20f)
            lineTo(6f, 20f)
            quadTo(4f, 20f, 4f, 18f)
            lineTo(4f, 8f)
            quadTo(4f, 6f, 6f, 6f)
            lineTo(10f, 6f)
        }
    }

    /** A manga page split by diagonal panel gutters — reads clearly at 13–24 dp. */
    val Manga by lazy {
        outline("Manga") {
            moveTo(6.5f, 3f)
            lineTo(17.5f, 3f)
            quadTo(20f, 3f, 20f, 5.5f)
            lineTo(20f, 18.5f)
            quadTo(20f, 21f, 17.5f, 21f)
            lineTo(6.5f, 21f)
            quadTo(4f, 21f, 4f, 18.5f)
            lineTo(4f, 5.5f)
            quadTo(4f, 3f, 6.5f, 3f)
            close()
            moveTo(4f, 11.5f)
            lineTo(20f, 8.5f)
            moveTo(12.5f, 10f)
            lineTo(10.5f, 21f)
        }
    }

    /** A closed book with a rounded spine and bookmark ribbon — reads clearly at 13–24 dp. */
    val Book by lazy {
        outline("Book") {
            moveTo(5.5f, 18.75f)
            quadTo(5.5f, 16.5f, 7.75f, 16.5f)
            lineTo(18.5f, 16.5f)
            lineTo(18.5f, 3f)
            lineTo(7.75f, 3f)
            quadTo(5.5f, 3f, 5.5f, 5.25f)
            close()
            moveTo(5.5f, 18.75f)
            quadTo(5.5f, 21f, 7.75f, 21f)
            lineTo(18.5f, 21f)
            lineTo(18.5f, 16.5f)
            moveTo(10.8f, 3f)
            lineTo(10.8f, 10f)
            lineTo(13f, 8.4f)
            lineTo(15.2f, 10f)
            lineTo(15.2f, 3f)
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
