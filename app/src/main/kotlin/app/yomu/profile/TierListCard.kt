package app.yomu.profile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import java.io.File
import kotlin.math.ceil
import kotlin.math.max

/**
 * Renders the user's Tier List into a shareable high-resolution PNG card off the main thread.
 * Supports cover thumbnails (local files when [hideCovers] is false) and graceful styled
 * book tiles when a cover is remote/unavailable or hidden.
 */
object TierListCard {
    const val WIDTH = 1080

    data class Palette(val start: Int, val end: Int, val card: Int, val content: Int, val muted: Int)

    data class TierItem(
        val title: String,
        val coverPath: String?,
    )

    data class TierRow(
        val name: String,
        val colorArgb: Int,
        val items: List<TierItem>,
    )

    data class Content(
        val brand: String,
        val title: String,
        val subtitle: String,
        val rows: List<TierRow>,
        val footer: String,
        val hideCovers: Boolean,
    )

    fun render(file: File, content: Content, palette: Palette): File {
        val margin = 56f
        val headerHeight = 200f
        val footerHeight = 92f
        val rowGap = 18f
        val badgeW = 132f
        val innerPad = 16f
        val coverW = 104f
        val coverH = 148f
        val itemGap = 12f
        val itemsAreaW = WIDTH - margin * 2 - badgeW - innerPad * 3
        val perRow = max(1, ((itemsAreaW + itemGap) / (coverW + itemGap)).toInt())

        val rowHeights = content.rows.map { row ->
            val lines = max(1, ceil(row.items.size / perRow.toDouble()).toInt())
            max(164f, innerPad * 2 + lines * coverH + (lines - 1) * itemGap)
        }
        val totalHeight = (
            headerHeight +
                rowHeights.sum() +
                max(0, content.rows.size - 1) * rowGap +
                footerHeight
            ).toInt().coerceIn(720, 4096)

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        try {
            val c = Canvas(bitmap)
            val w = WIDTH.toFloat()
            val h = totalHeight.toFloat()

            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, w, h, palette.start, palette.end, Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, w, h, this)
            }
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = withAlpha(palette.content, 0.05f)
                c.drawCircle(w * 0.92f, 110f, 240f, this)
                c.drawCircle(w * 0.06f, h * 0.94f, 200f, this)
            }

            val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.content }

            // Brand + Title
            text.textSize = 26f
            text.typeface = bold
            text.letterSpacing = 0.22f
            text.color = palette.muted
            c.drawText(content.brand.uppercase(), margin, 82f, text)
            text.letterSpacing = 0f

            text.textSize = 50f
            text.color = palette.content
            c.drawText(ellipsize(content.title, text, w - margin * 2), margin, 144f, text)

            text.textSize = 26f
            text.typeface = Typeface.DEFAULT
            text.color = palette.muted
            c.drawText(ellipsize(content.subtitle, text, w - margin * 2), margin, 182f, text)

            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.card }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = withAlpha(palette.content, 0.09f)
            }
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val coverText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = bold
                textSize = 20f
                textAlign = Paint.Align.CENTER
            }

            var y = headerHeight
            content.rows.forEachIndexed { idx, row ->
                val rowH = rowHeights[idx]
                val rowRect = RectF(margin, y, w - margin, y + rowH)
                c.drawRoundRect(rowRect, 28f, 28f, cardPaint)
                c.drawRoundRect(rowRect, 28f, 28f, strokePaint)

                // Colored tier badge
                val badgeRect = RectF(
                    rowRect.left + innerPad,
                    rowRect.top + innerPad,
                    rowRect.left + innerPad + badgeW,
                    rowRect.bottom - innerPad,
                )
                badgePaint.color = row.colorArgb
                c.drawRoundRect(badgeRect, 20f, 20f, badgePaint)

                // Tier label centered with contrast color
                val badgeInk = if (luminance(row.colorArgb) > 0.56f) Color.rgb(20, 20, 26) else Color.WHITE
                text.color = badgeInk
                text.typeface = bold
                text.textAlign = Paint.Align.CENTER
                text.textSize = if (row.name.length <= 2) 52f else if (row.name.length <= 5) 34f else 24f
                val fm = text.fontMetrics
                val label = ellipsize(row.name, text, badgeRect.width() - 16f)
                c.drawText(label, badgeRect.centerX(), badgeRect.centerY() - (fm.ascent + fm.descent) / 2f, text)
                text.textAlign = Paint.Align.LEFT

                // Covers inside tier
                val startX = badgeRect.right + innerPad
                val startY = rowRect.top + innerPad
                row.items.forEachIndexed { itemIdx, item ->
                    val col = itemIdx % perRow
                    val line = itemIdx / perRow
                    val left = startX + col * (coverW + itemGap)
                    val top = startY + line * (coverH + itemGap)
                    val tileRect = RectF(left, top, left + coverW, top + coverH)
                    val clipPath = Path().apply { addRoundRect(tileRect, 14f, 14f, Path.Direction.CW) }

                    val bmp = if (!content.hideCovers) decodeLocalThumb(item.coverPath, coverW.toInt(), coverH.toInt()) else null
                    if (bmp != null) {
                        c.save()
                        c.clipPath(clipPath)
                        val src = centerCropRect(bmp.width, bmp.height, coverW / coverH)
                        c.drawBitmap(bmp, src, tileRect, null)
                        c.restore()
                        bmp.recycle()
                    } else {
                        tilePaint.color = placeholderArgb(item.title)
                        c.drawRoundRect(tileRect, 14f, 14f, tilePaint)
                        val shortTitle = ellipsize(item.title, coverText, coverW - 14f)
                        val cfm = coverText.fontMetrics
                        c.drawText(shortTitle, tileRect.centerX(), tileRect.centerY() - (cfm.ascent + cfm.descent) / 2f, coverText)
                    }
                }
                y += rowH + rowGap
            }

            // Footer
            text.textSize = 24f
            text.typeface = Typeface.DEFAULT
            text.color = palette.muted
            c.drawText(content.footer, margin, h - 34f, text)

            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            bitmap.recycle()
        }
        return file
    }

    private fun decodeLocalThumb(path: String?, reqW: Int, reqH: Int): Bitmap? {
        if (path.isNullOrBlank() || path.startsWith("http://") || path.startsWith("https://")) return null
        val file = File(path)
        if (!file.isFile) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= reqW && bounds.outHeight / (sample * 2) >= reqH) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private fun centerCropRect(srcW: Int, srcH: Int, targetAspect: Float): Rect {
        val srcAspect = srcW.toFloat() / srcH.toFloat()
        return if (srcAspect > targetAspect) {
            val cropW = (srcH * targetAspect).toInt().coerceIn(1, srcW)
            val x = (srcW - cropW) / 2
            Rect(x, 0, x + cropW, srcH)
        } else {
            val cropH = (srcW / targetAspect).toInt().coerceIn(1, srcH)
            val y = (srcH - cropH) / 2
            Rect(0, y, srcW, y + cropH)
        }
    }

    private fun placeholderArgb(title: String): Int {
        val hue = ((200f + title.hashCode().mod(180)) % 360f)
        return Color.HSVToColor(floatArrayOf(hue, 0.42f, 0.36f))
    }

    private fun luminance(argb: Int): Float {
        val r = Color.red(argb) / 255f
        val g = Color.green(argb) / 255f
        val b = Color.blue(argb) / 255f
        return 0.299f * r + 0.587f * g + 0.114f * b
    }

    private fun ellipsize(s: String, paint: TextPaint, width: Float): String =
        TextUtils.ellipsize(s, paint, width.coerceAtLeast(1f), TextUtils.TruncateAt.END).toString()

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
