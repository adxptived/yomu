package app.yomu.feature.reader

import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import app.yomu.domain.model.TextReaderSettings
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PaperPreview(val bitmap: ImageBitmap, val bounds: Rect)

/**
 * Lightweight paper preview hook. Avoids synchronous software `view.draw(canvas)` captures of Chromium WebView
 * on the main thread (which stall page turns and bar animations by 30-120ms); returns `null` so controls use
 * the zero-cost frosted paper backing (`paperPanel` / `paperEdge`).
 */
@Composable
internal fun rememberPaperPreview(
    view: View?,
    page: Int,
    chapter: Int,
    settings: TextReaderSettings,
    bounds: Rect,
): PaperPreview? = null

/** Only the floating controls sample the page. Falls back to a clean frosted paper backing in scroll mode (0 ms cost). */
internal fun Modifier.paperPanel(
    preview: PaperPreview?,
    shape: Shape,
    fallbackPaper: Color? = null,
): Modifier {
    if (preview == null || preview.bounds.isEmpty) {
        if (fallbackPaper == null || fallbackPaper == Color.Transparent) return this
        return clip(shape).drawBehind { drawRect(fallbackPaper.copy(alpha = 0.88f)) }
    }
    return composed {
        var origin by remember { mutableStateOf(Offset.Zero) }
        val bounds = preview.bounds
        clip(shape).onGloballyPositioned { origin = it.positionInRoot() }.drawBehind {
            drawImage(
                preview.bitmap,
                alpha = 1f,
                dstOffset = IntOffset((bounds.left - origin.x).roundToInt(), (bounds.top - origin.y).roundToInt()),
                dstSize = IntSize(bounds.width.roundToInt(), bounds.height.roundToInt()),
            )
        }
    }
}

/** Match the manga header tint while keeping the live WebView outside the capture layer. */
internal fun Modifier.paperEdge(preview: PaperPreview?, paper: Color, dim: Boolean): Modifier {
    if (preview == null) {
        return drawWithCache {
            val scrim = Brush.verticalGradient(
                0f to paper.copy(alpha = if (dim) 0.98f else 0.96f),
                0.66f to paper.copy(alpha = if (dim) 0.94f else 0.90f),
                0.86f to paper.copy(alpha = if (dim) 0.55f else 0.45f),
                1f to Color.Transparent,
            )
            onDrawWithContent {
                drawRect(scrim)
                drawContent()
            }
        }
    }
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val mask = Brush.verticalGradient(0.76f to Color.Black, 1f to Color.Transparent)
        val tint = if (dim) paper.copy(alpha = 0.32f) else Color.Transparent
        onDrawWithContent {
            val bitmap = preview.bitmap
            val height = (size.width * bitmap.height / bitmap.width).roundToInt()
            drawImage(bitmap, alpha = 1f, dstSize = IntSize(size.width.roundToInt(), height))
            drawRect(tint)
            drawRect(mask, blendMode = BlendMode.DstIn)
            drawContent()
        }
    }
}
