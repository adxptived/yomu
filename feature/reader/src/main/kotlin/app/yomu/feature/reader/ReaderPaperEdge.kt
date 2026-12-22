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

/** A small, in-memory sample keeps the WebView out of the glass capture layer. Disposed with the bars. */
@Composable
internal fun rememberPaperPreview(
    view: View?,
    page: Int,
    chapter: Int,
    settings: TextReaderSettings,
    bounds: Rect,
): PaperPreview? {
    val sizeKey = androidx.compose.ui.unit.IntSize(bounds.width.roundToInt(), bounds.height.roundToInt())
    val scrollX = view?.scrollX ?: 0
    val scrollY = view?.scrollY ?: 0
    val preview by produceState<ImageBitmap?>(null, view, page, chapter, scrollX, scrollY, settings, sizeKey) {
        if (view == null || !view.isLaidOut || view.width == 0 || view.height == 0) {
            value = null
            return@produceState
        }
        // Keep the previous preview while computing the new one to avoid a flash.
        val scale = 384f / maxOf(view.width, view.height)
        val sample = createBitmap(
            (view.width * scale).roundToInt().coerceAtLeast(1),
            (view.height * scale).roundToInt().coerceAtLeast(1),
        )
        val canvas = Canvas(sample)
        canvas.drawColor(Color(settings.background).toArgb())
        canvas.scale(scale, scale)
        canvas.translate(-view.scrollX.toFloat(), -view.scrollY.toFloat())
        try {
            try {
                view.draw(canvas)
            } catch (_: RuntimeException) {
                // Hardware-only WebView content can reject a software canvas.
                value = null
                return@produceState
            }
            value = withContext(Dispatchers.Default) { ReaderBackgroundStorage.blurBitmap(sample, 3).asImageBitmap() }
        } finally {
            sample.recycle()
        }
    }
    return preview?.let { PaperPreview(it, bounds) }
}

/** Only the floating controls sample the page. The spaces between them stay clear. */
@Composable
internal fun Modifier.paperPanel(preview: PaperPreview?, shape: Shape): Modifier {
    if (preview == null || preview.bounds.isEmpty) return this
    var origin by remember { mutableStateOf(Offset.Zero) }
    val bounds = preview.bounds
    return clip(shape).onGloballyPositioned { origin = it.positionInRoot() }.drawBehind {
        drawImage(
            preview.bitmap,
            alpha = 0.78f,
            dstOffset = IntOffset((bounds.left - origin.x).roundToInt(), (bounds.top - origin.y).roundToInt()),
            dstSize = IntSize(bounds.width.roundToInt(), bounds.height.roundToInt()),
        )
    }
}

/** Match the manga header tint while keeping the live WebView outside the capture layer. */
internal fun Modifier.paperEdge(preview: PaperPreview?, paper: Color, dim: Boolean): Modifier {
    if (preview == null) {
        return drawWithCache {
            val scrim = Brush.verticalGradient(
                0f to paper.copy(alpha = if (dim) 0.90f else 0.80f),
                0.76f to paper.copy(alpha = if (dim) 0.72f else 0.56f),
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
            drawImage(bitmap, alpha = 0.9f, dstSize = IntSize(size.width.roundToInt(), height))
            drawRect(tint)
            drawRect(mask, blendMode = BlendMode.DstIn)
            drawContent()
        }
    }
}
