package app.yomu.feature.reader.pdf

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.yomu.data.book.PdfLink
import app.yomu.data.book.PdfSource
import app.yomu.data.book.PdfTextHit
import app.yomu.domain.model.CropMargins
import app.yomu.domain.model.Highlight
import app.yomu.domain.model.PdfSettings
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Only crop affects the pixels returned by PdfSource; night mode is applied on GPU via ColorFilter. */
internal data class PdfRenderKey(val crop: CropMargins?)

internal val PdfSettings.renderKey: PdfRenderKey
    get() = PdfRenderKey(if (autoCrop) null else manualCrop)

/** Text selected on a PDF page; [rects] are in page points (origin top-left). */
data class PdfSelection(val page: Int, val start: Int, val end: Int, val text: String, val rects: List<RectF>)

/** State shared by the PDF views: rendering cache, selection, search hits, highlights and navigation requests. */
class PdfController(val pdf: PdfSource) {
    val pageCount: Int get() = pdf.pageCount
    var page by mutableIntStateOf(0)
    var dualPageLayout by mutableStateOf(false)
        internal set
    var settings by mutableStateOf(PdfSettings())
    var selection by mutableStateOf<PdfSelection?>(null)
    var highlights by mutableStateOf<List<Highlight>>(emptyList())
    var hits by mutableStateOf<List<PdfTextHit>>(emptyList())
    var currentHit by mutableStateOf<PdfTextHit?>(null)
    var ttsMark by mutableStateOf<Triple<Int, Int, Int>?>(null)

    /** Zoom kept for the next pages while [PdfSettings.zoomLock] is on. */
    var lockedZoom by mutableFloatStateOf(1f)

    /** Bumped by "fit the page": the views drop their temporary zoom and keep the locked one, if any. */
    var zoomReset by mutableIntStateOf(0)
        private set

    fun resetZoom() {
        lockedZoom = 1f
        zoomReset++
    }

    private val requests = Channel<Int>(Channel.CONFLATED)
    val pageRequests: Flow<Int> = requests.receiveAsFlow()

    private val maxBytes = (Runtime.getRuntime().maxMemory() / 6).toInt()
    private val cache = object : LruCache<String, Bitmap>(maxBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private val margins = LruCache<Int, RectF>(256)
    private val ratioCache = LruCache<String, Float>(256)
    private val linkCache = LruCache<Int, List<PdfLink>>(128)
    private val marginLocks = Array(16) { Mutex() }
    private val renderLock = Mutex()
    private val activeVisibleRenders = MutableStateFlow(0)

    fun goTo(index: Int) {
        requests.trySend(index.coerceIn(0, (pageCount - 1).coerceAtLeast(0)))
    }

    fun turnPage(forward: Boolean) {
        val target = adjacentPdfPage(page, pageCount, dualPageLayout, forward)
        if (target != page && (!dualPageLayout || target / 2 != page / 2)) goTo(target)
    }

    fun canTurnPage(forward: Boolean): Boolean {
        val target = adjacentPdfPage(page, pageCount, dualPageLayout, forward)
        return if (dualPageLayout) target / 2 != page / 2 else target != page
    }

    fun visiblePages(page: Int): IntRange {
        if (!dualPageLayout) return page..page
        val left = page / 2 * 2
        return left..minOf(left + 1, pageCount - 1)
    }

    /** Crop applied to [index]: manual margins or detected ones in auto mode. */
    suspend fun crop(index: Int): RectF {
        val s = settings
        if (s.autoCrop) {
            margins.get(index)?.let { return it }
            return marginLocks[index and (marginLocks.size - 1)].withLock {
                margins.get(index) ?: runCatching { pdf.detectMargins(index) }.getOrDefault(RectF()).also { margins.put(index, it) }
            }
        }
        val m = s.manualCrop
        return RectF(m.left, m.top, m.right, m.bottom)
    }

    /**
     * Size of [index] in points. A page the PDF library cannot read (a damaged file, or the document already closed
     * while the reader is leaving) counts as A4 instead of failing the screen that asked.
     */
    private suspend fun pageSize(index: Int): Pair<Int, Int> =
        runCatching { pdf.pageSize(index) }.getOrNull()?.takeIf { it.first > 0 && it.second > 0 } ?: (A4_WIDTH to A4_HEIGHT)

    private fun currentCropFast(index: Int): RectF? {
        val s = settings
        if (s.autoCrop) return margins.get(index)
        val m = s.manualCrop
        return RectF(m.left, m.top, m.right, m.bottom)
    }

    private fun cacheKey(index: Int, renderWidth: Int, c: RectF): String =
        "$index:$renderWidth:${c.left},${c.top},${c.right},${c.bottom}"

    /** Non-suspending cache lookup for frame-0 rendering without a placeholder flash. */
    fun peekBitmap(index: Int, width: Int): Bitmap? {
        if (width <= 0) return null
        val c = currentCropFast(index) ?: return null
        val renderWidth = width.coerceIn(64, 4096)
        return cache.get(cacheKey(index, renderWidth, c))
    }

    /** Non-suspending aspect-ratio lookup for frame-0 layout stability. */
    fun peekRatio(index: Int): Float? {
        val c = currentCropFast(index) ?: return null
        return ratioCache.get("$index:${c.left},${c.top},${c.right},${c.bottom}")
    }

    /** Aspect ratio (height / width) of the visible part of [index]. */
    suspend fun ratio(index: Int): Float {
        val c = crop(index)
        val key = "$index:${c.left},${c.top},${c.right},${c.bottom}"
        ratioCache.get(key)?.let { return it }
        val (w, h) = pageSize(index)
        val vw = (1f - c.left - c.right).coerceAtLeast(0.2f)
        val vh = (1f - c.top - c.bottom).coerceAtLeast(0.2f)
        return ((h * vh) / (w * vw)).also { ratioCache.put(key, it) }
    }

    suspend fun bitmap(index: Int, width: Int, highPriority: Boolean = true): Bitmap {
        val c = crop(index)
        val renderWidth = width.coerceIn(64, 4096)
        val key = cacheKey(index, renderWidth, c)
        cache.get(key)?.let { return it }
        if (!highPriority && activeVisibleRenders.value > 0) {
            activeVisibleRenders.first { it == 0 }
        }
        if (highPriority) activeVisibleRenders.update { it + 1 }
        return try {
            renderLock.withLock {
                // Render in RGB_565 (night = false); night mode is composited on GPU in PdfReaderView (2x cache capacity, 0ms CPU).
                cache.get(key) ?: pdf.render(index, renderWidth, c, night = false).also { cache.put(key, it) }
            }
        } finally {
            if (highPriority) activeVisibleRenders.update { (it - 1).coerceAtLeast(0) }
        }
    }

    /** Background prefetch for adjacent pages; yields to visible renders, skips cached pages and never throws. */
    suspend fun prefetch(index: Int, width: Int) {
        if (index !in 0 until pageCount || width <= 0) return
        currentCoroutineContext().ensureActive()
        if (activeVisibleRenders.value > 0) activeVisibleRenders.first { it == 0 }
        val c = runCatching { crop(index) }.getOrNull() ?: return
        val renderWidth = width.coerceIn(64, 4096)
        val key = cacheKey(index, renderWidth, c)
        if (cache.get(key) != null) return
        runCatching {
            if (activeVisibleRenders.value > 0) activeVisibleRenders.first { it == 0 }
            currentCoroutineContext().ensureActive()
            renderLock.withLock {
                if (cache.get(key) == null) {
                    val bmp = pdf.render(index, renderWidth, c, night = false)
                    cache.put(key, bmp)
                }
            }
        }
    }

    suspend fun links(index: Int): List<PdfLink> = linkCache.get(index) ?: runCatching { pdf.links(index) }.getOrDefault(emptyList()).also { linkCache.put(index, it) }

    fun clearCache() {
        cache.evictAll()
        margins.evictAll()
        ratioCache.evictAll()
        linkCache.evictAll()
    }

    /** Clears or trims caches in response to system memory pressure. */
    fun onTrimMemory(level: Int = ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            clearCache()
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE) {
            cache.trimToSize(maxBytes / 2)
        }
    }

    /** Converts a point inside the rendered (cropped) page of size [w]x[h] px to page points. */
    suspend fun toPage(index: Int, x: Float, y: Float, w: Float, h: Float): Pair<Float, Float> {
        val (pw, ph) = pageSize(index)
        val c = crop(index)
        val vw = 1f - c.left - c.right
        val vh = 1f - c.top - c.bottom
        return Pair((c.left + x / w * vw) * pw, (c.top + y / h * vh) * ph)
    }

    /** Converts a rectangle in page points to px of the rendered page. */
    suspend fun toView(index: Int, r: RectF, w: Float, h: Float): RectF {
        val (pw, ph) = pageSize(index)
        val c = crop(index)
        val vw = 1f - c.left - c.right
        val vh = 1f - c.top - c.bottom
        fun fx(v: Float) = ((v / pw) - c.left) / vw * w
        fun fy(v: Float) = ((v / ph) - c.top) / vh * h
        return RectF(fx(r.left), fy(r.top), fx(r.right), fy(r.bottom))
    }

    /** Selects the word around [charIndex]. */
    suspend fun selectWord(index: Int, charIndex: Int): PdfSelection? {
        val text = pdf.text(index)
        if (charIndex !in text.indices) return null
        if (!text[charIndex].isLetterOrDigit()) return null
        var s = charIndex
        var e = charIndex + 1
        while (s > 0 && text[s - 1].isLetterOrDigit()) s--
        while (e < text.length && text[e].isLetterOrDigit()) e++
        return select(index, s, e)
    }

    suspend fun select(index: Int, start: Int, end: Int): PdfSelection? {
        val text = pdf.text(index)
        val a = minOf(start, end).coerceIn(0, text.length)
        val b = maxOf(start, end).coerceIn(0, text.length)
        if (b <= a) return null
        val rects = runCatching { pdf.rects(index, a, b - a) }.getOrDefault(emptyList())
        currentCoroutineContext().ensureActive()
        return PdfSelection(index, a, b, text.substring(a, b), rects).also { selection = it }
    }

    /** Expands the current selection to the sentence or paragraph around it. */
    suspend fun expand(paragraph: Boolean) {
        val sel = selection ?: return
        val text = pdf.text(sel.page)
        var s = sel.start
        var e = sel.end
        if (paragraph) {
            while (s > 0 && !(text[s - 1] == '\n' && s >= 2 && text[s - 2] == '\n') && !(text[s - 1] == '\n' && s >= 2 && text[s - 2] == '\r')) s--
            while (e < text.length && !(text[e] == '\n' && e + 1 < text.length && (text[e + 1] == '\n' || text[e + 1] == '\r'))) e++
        } else {
            while (s > 0 && text[s - 1] !in ".!?。！？") s--
            while (e < text.length && text[e - 1] !in ".!?。！？") e++
        }
        while (s < e && text[s].isWhitespace()) s++
        select(sel.page, s, e)
    }

    fun close() {
        clearCache()
        pdf.close()
    }

    private companion object {
        const val A4_WIDTH = 595
        const val A4_HEIGHT = 842
    }
}
