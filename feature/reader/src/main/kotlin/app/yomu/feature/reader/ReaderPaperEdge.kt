package app.yomu.feature.reader

import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import app.yomu.domain.model.TextReaderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** A small, in-memory sample keeps the WebView out of the glass capture layer. Disposed with the bars. */
@Composable
internal fun rememberPaperPreview(
    view: View?,
    page: Int,
    chapter: Int,
    settings: TextReaderSettings,
    bounds: Rect,
): ImageBitmap? {
    val preview by produceState<ImageBitmap?>(null, view, page, chapter, settings, bounds) {
        if (view == null || !view.isLaidOut || view.width == 0 || view.height == 0) return@produceState
        // Draw on the UI thread once per page, never while the slider thumb moves.
        val scale = 192f / maxOf(view.width, view.height)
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
            value = withContext(Dispatchers.Default) { ReaderBackgroundStorage.blurBitmap(sample, 4).asImageBitmap() }
        } finally {
            sample.recycle()
        }
    }
    return preview
}

/** Paint only the strip occupied by this bar. Fade towards the page without affecting the controls. */
internal fun Modifier.paperEdge(preview: ImageBitmap?, paper: Color, top: Boolean): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val mask = if (top) {
            Brush.verticalGradient(0.86f to Color.Black, 1f to Color.Transparent)
        } else {
            Brush.verticalGradient(0f to Color.Transparent, 0.10f to Color.Black)
        }
        val tint = if (preview == null) paper else paper.copy(alpha = if (top) 0.55f else 0.22f)
        onDrawWithContent {
            if (preview != null) {
                val height = (size.width * preview.height / preview.width).roundToInt()
                drawImage(
                    preview,
                    dstOffset = IntOffset(0, if (top) 0 else size.height.roundToInt() - height),
                    dstSize = IntSize(size.width.roundToInt(), height),
                )
            }
            drawRect(tint)
            drawRect(mask, blendMode = BlendMode.DstIn)
            drawContent()
        }
    }
