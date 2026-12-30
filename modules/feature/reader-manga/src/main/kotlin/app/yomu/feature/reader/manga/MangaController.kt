package app.yomu.feature.reader.manga

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ColorMatrix
import app.yomu.data.book.PageSource
import app.yomu.domain.model.MangaSettings
import app.yomu.domain.model.TapZoneLayout
import app.yomu.domain.reader.ImageSize
import app.yomu.domain.reader.MangaFit
import app.yomu.domain.reader.ReaderInput
import app.yomu.domain.reader.ReaderPoint
import app.yomu.domain.reader.ReaderTapAction
import app.yomu.domain.reader.WidePageRotation
import coil3.size.Size
import coil3.transform.Transformation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import java.io.File

/** A text block recognised on a page, with coordinates as fractions of the image. */
data class OverlayBlock(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val original: String,
    val translated: String?,
    val darkBackground: Boolean = false,
)

internal data class MangaViewport(
    val offset: Int = 0,
    val scale: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val boundary: Boolean = false,
    val busy: Boolean = false,
)

/** State of the image based reader. */
class MangaController(
    val pages: PageSource,
    /** The chapters of an online window; null for a local publication, where the pager spans one chapter. */
    val session: SessionPageSource? = pages as? SessionPageSource,
) {
    val count: Int get() = pages.count

    /** The flat page the pager shows: inside the session for online chapters, inside the file for a local book. */
    var page by mutableIntStateOf(0)

    /** Flat page indices visible in the active slot (single page, or both pages of a spread). */
    var visibleRange by mutableStateOf(0..0)

    /** Local page indices visible inside the current chapter. */
    val localVisibleRange: IntRange
        get() {
            val ch = chapter
            val maxPage = (localCount - 1).coerceAtLeast(0)
            val fallback = localPage.coerceIn(0, maxPage)
            val r = visibleRange
            if (page !in r) return fallback..fallback
            return if (ch == null) {
                r.first.coerceIn(0, maxPage)..r.last.coerceIn(0, maxPage)
            } else {
                val first = if (chapterAt(r.first)?.id == ch.id) localOf(r.first) else fallback
                val last = if (chapterAt(r.last)?.id == ch.id) localOf(r.last) else fallback
                minOf(first, last).coerceIn(0, maxPage)..maxOf(first, last).coerceIn(0, maxPage)
            }
        }

    // A strip may show several actionable images independently of the progress anchor.
    internal var visibleImage: ((Int) -> Boolean)? = null
    fun canActOn(index: Int): Boolean = visibleImage?.invoke(index) ?: (index == page)

    internal var initialViewport = MangaViewport()
    internal var viewport by mutableStateOf<() -> MangaViewport>({ MangaViewport() })

    /** Exact measured layout dimensions shared with the preloader so Coil cache keys match 1:1. */
    @Volatile internal var pageViewportWidthPx: Int = 0
    @Volatile internal var pageViewportHeightPx: Int = 0
    @Volatile internal var webtoonContentWidthPx: Int = 0
    @Volatile internal var dualPageActive: Boolean = false

    /** Bounded LRU cache for BitmapRegionDecoder webtoon tiles so preloading & back-scrolling hit frame-0 RAM. */
    internal val tileCache = WebtoonTileCache()

    fun onTrimMemory(level: Int = ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            tileCache.evictAll()
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE) {
            tileCache.trimHalf()
        }
    }

    suspend fun awaitIdle() {
        androidx.compose.runtime.snapshotFlow { viewport().busy }.first { !it }
    }

    /** Neighbour loading may outlast several page turns. Read the live anchor at handover. */
    fun restoreWindow(previous: MangaController) {
        val id = previous.chapter?.id ?: return
        page = globalIndex(id, previous.localPage) ?: return
        initialViewport = previous.viewport()
        lockedZoom = previous.lockedZoom
        if (previous.pageViewportWidthPx > 0) pageViewportWidthPx = previous.pageViewportWidthPx
        if (previous.pageViewportHeightPx > 0) pageViewportHeightPx = previous.pageViewportHeightPx
        if (previous.webtoonContentWidthPx > 0) webtoonContentWidthPx = previous.webtoonContentWidthPx
        dualPageActive = previous.dualPageActive
        for ((index, size) in previous.pageSizes) {
            val chapterId = previous.chapterAt(index)?.id ?: continue
            globalIndex(chapterId, previous.localOf(index))?.let { noteSize(it, size) }
        }
    }

    /** Bumped by "fit the page": every page drops its temporary zoom and pan. */
    var zoomReset by mutableIntStateOf(0)
        private set

    fun resetZoom() {
        lockedZoom = 1f
        zoomReset++
    }

    /** The chapter loaded at a flat page, or null for a local publication. */
    fun chapterAt(index: Int): MangaChapter? = session?.chapterAt(index)

    /** The chapter of the current page. */
    val chapter: MangaChapter? get() = chapterAt(page)

    /** Page inside the current chapter; equals [page] when there is no window. */
    val localPage: Int get() = session?.pageAt(page) ?: page

    /** Pages of the current chapter; equals [count] when there is no window. */
    val localCount: Int get() = chapter?.count ?: count

    /** The flat index of [localPage] in [chapterId]; null when that chapter is not loaded. */
    fun globalIndex(chapterId: Long, localPage: Int): Int? =
        if (session != null) session.locate(chapterId, localPage) else localPage.takeIf { it in 0 until count }

    /** The flat index of a page of the current chapter. */
    fun globalOfCurrent(localPage: Int): Int =
        chapter?.let { session?.locate(it.id, localPage) } ?: localPage.coerceIn(0, (count - 1).coerceAtLeast(0))

    /** The page inside its chapter of a flat index (the identity for a local publication). */
    fun localOf(index: Int): Int = session?.pageAt(index) ?: index

    /**
     * True when a chapter follows the last chapter loaded in the window, so the end page leads somewhere. It is not
     * the same as "the current chapter has a next one": the next chapter is already inside the window.
     */
    var hasNextAfterWindow by mutableStateOf(false)

    /**
     * The chapter breaks the pager draws: the last flat page of every loaded chapter except the last, with the title
     * of the chapter that follows. A break is an ordinary page turn, not a reload.
     */
    fun chapterBreaks(): Map<Int, String> {
        val s = session ?: return emptyMap()
        return s.slices.zipWithNext().associate { (chapter, next) ->
            chapter.lastIndex to s.chapters.first { it.id == next.chapterId }.title
        }
    }

    var settings by mutableStateOf(MangaSettings())
    val overlays = mutableStateMapOf<Int, List<OverlayBlock>>()
    var overlayVisible by mutableStateOf(true)

    /** Cap on the pages preloaded ahead (the data saver on mobile data); null = the preload setting alone. */
    var preloadLimit by mutableStateOf<Int?>(null)

    /** Pages preloaded ahead of the current one. */
    val preloadAhead: Int get() = minOf(preloadLimit ?: 8, settings.preload).coerceIn(0, 8)

    /** Zoom kept for the next pages while [MangaSettings.zoomLock] is on. */
    var lockedZoom by mutableFloatStateOf(1f)

    /**
     * Pixel sizes learned from page headers, by physical page. Split mode uses them to cut only wide scans; the map is
     * observable so the slot list follows when a page ahead is measured.
     */
    val pageSizes = androidx.compose.runtime.mutableStateMapOf<Int, ImageSize>()

    /** Records a size seen by the image loader or read from a page; an unusable size is ignored. */
    fun noteSize(index: Int, size: ImageSize?) {
        if (size != null && size.isUsable && pageSizes[index] != size) pageSizes[index] = size
    }

    /** True when the page is a wide scan (the only pages split mode cuts); an unknown page is not wide. */
    fun isWide(index: Int): Boolean = pageSizes[index]?.let { MangaFit.isWide(it.width, it.height) } == true

    /** Reads a page size without materialising the page when the source can provide it. */
    suspend fun size(index: Int): ImageSize? = pageSizes[index] ?: pages.size(index)?.also { noteSize(index, it) }

    /** Incremented to show the tap zone overlay for a few seconds. */
    var tapZonesHint by mutableIntStateOf(0)
        private set

    fun showTapZones() {
        tapZonesHint++
    }
    private val requests = Channel<Int>(Channel.CONFLATED)
    val pageRequests: Flow<Int> = requests.receiveAsFlow()

    suspend fun file(index: Int): File = pages.file(index.coerceIn(0, (count - 1).coerceAtLeast(0)))
    suspend fun previewFile(index: Int): File? = if (index in 0 until count) pages.previewFile(index) else null
    fun peekFile(index: Int): File? = if (index in 0 until count) pages.peekFile(index) else null
    fun peekSize(index: Int): ImageSize? = if (index in 0 until count) pageSizes[index] ?: pages.peekSize(index) else null

    /** Safely invalidates only cached/derived data for [index] on retry without deleting original local files. */
    fun invalidatePage(index: Int) {
        if (index !in 0 until count) return
        val existingPath = peekFile(index)?.absolutePath
        pageSizes.remove(index)
        if (existingPath != null) tileCache.removeByPath(existingPath)
        pages.invalidate(index)
    }

    fun goTo(index: Int) {
        requests.trySend(index)
    }

    fun next() = goTo(page + 1)
    fun prev() = goTo(page - 1)
}

enum class TapAction { PREV, NEXT, MENU }

/**
 * Manga-facing adapter over [ReaderInput]: the zone logic itself lives in `domain` so the PDF and text
 * readers resolve taps exactly like this one. New code should call [ReaderInput] directly.
 */
object TapZones {
    /** Action for a tap at fractions [x], [y] of the reader. */
    fun action(layout: TapZoneLayout, inverted: Boolean, rtl: Boolean, x: Float, y: Float, sideFraction: Float = 0.4f): TapAction =
        when (ReaderInput.action(layout, inverted, rtl, ReaderPoint(x, y), sideFraction)) {
            ReaderTapAction.PREV -> TapAction.PREV
            ReaderTapAction.NEXT -> TapAction.NEXT
            ReaderTapAction.MENU -> TapAction.MENU
        }
}

object ImageFilters {
    /** Colour matrix for brightness (-1..1), contrast (0.5..2), grayscale and invert. */
    fun matrix(s: MangaSettings): ColorMatrix? {
        if (s.brightness == 0f && s.contrast == 1f && !s.grayscale && !s.invert) return null
        val m = ColorMatrix()
        if (s.grayscale) m.setToSaturation(0f)
        val c = s.contrast
        val t = (1f - c) * 128f + s.brightness * 255f
        val contrast =
            ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f))
        m.timesAssign(contrast)
        if (s.invert) m.timesAssign(ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))
        return m
    }
}

/** Removes uniform white or black borders around a scanned page. */
class CropBordersTransformation(private val threshold: Int = 28) : Transformation() {
    override val cacheKey: String = "crop-borders-v2-$threshold"
    override fun equals(other: Any?): Boolean = other is CropBordersTransformation && other.threshold == threshold
    override fun hashCode(): Int = threshold

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        val bounds = findCropBounds(
            w = w,
            h = h,
            threshold = threshold,
            readRow = { y, buf -> input.getPixels(buf, 0, w, 0, y, w, 1) },
            readCol = { x, buf -> input.getPixels(buf, 0, 1, x, 0, 1, h) },
        ) ?: return input
        return Bitmap.createBitmap(input, bounds[0], bounds[1], bounds[2], bounds[3])
    }

    companion object {
        /**
         * Returns `[left, top, width, height]` when a border should be cropped, or `null` to keep the page intact.
         * Samples each of the 4 edges independently so black letterboxes and white margins crop reliably even with JPEG noise.
         */
        internal fun findCropBounds(
            w: Int,
            h: Int,
            threshold: Int = 28,
            readRow: (y: Int, buf: IntArray) -> Unit,
            readCol: (x: Int, buf: IntArray) -> Unit,
        ): IntArray? {
            if (w < 32 || h < 32) return null
            val step = maxOf(1, minOf(w, h) / 300)
            val rowBuf = IntArray(w)
            val colBuf = IntArray(h)

            fun luma(c: Int): Int = (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000

            fun medianColor(samples: IntArray, count: Int): Int {
                if (count <= 0) return 0
                val a = IntArray(count) { (samples[it] ushr 24) and 0xFF }.apply { sort() }
                val r = IntArray(count) { (samples[it] ushr 16) and 0xFF }.apply { sort() }
                val g = IntArray(count) { (samples[it] ushr 8) and 0xFF }.apply { sort() }
                val b = IntArray(count) { samples[it] and 0xFF }.apply { sort() }
                val mid = count / 2
                return (a[mid] shl 24) or (r[mid] shl 16) or (g[mid] shl 8) or b[mid]
            }

            fun differs(c: Int, ref: Int, isDarkBorder: Boolean): Boolean {
                val da = kotlin.math.abs(((c ushr 24) and 0xFF) - ((ref ushr 24) and 0xFF))
                if (da > threshold) return true
                val dr = kotlin.math.abs(((c shr 16) and 0xFF) - ((ref shr 16) and 0xFF))
                val dg = kotlin.math.abs(((c shr 8) and 0xFF) - ((ref shr 8) and 0xFF))
                val db = kotlin.math.abs((c and 0xFF) - (ref and 0xFF))
                val effective = if (isDarkBorder) (threshold * 1.35f).toInt() else threshold
                return dr + dg + db > effective * 3
            }

            val samplePts = 16
            fun edgeRefRow(y: Int): Int {
                readRow(y, rowBuf)
                val pts = IntArray(samplePts) { i -> rowBuf[(i * (w - 1)) / (samplePts - 1)] }
                return medianColor(pts, samplePts)
            }

            fun rowHasContent(y: Int, ref: Int, isDark: Boolean): Boolean {
                readRow(y, rowBuf)
                var checked = 0
                var diff = 0
                var x = 0
                while (x < w) {
                    checked++
                    if (differs(rowBuf[x], ref, isDark)) diff++
                    x += step
                }
                return diff > maxOf(1, (checked * 0.015f).toInt())
            }

            val maxCropY = (h * 0.4f).toInt()
            val maxCropX = (w * 0.4f).toInt()

            val topRef = edgeRefRow(0)
            val bottomRef = edgeRefRow(h - 1)
            val top = (0 until maxCropY step step).firstOrNull { rowHasContent(it, topRef, luma(topRef) < 40) } ?: 0
            val bottom = (h - 1 downTo h - 1 - maxCropY step step).firstOrNull { rowHasContent(it, bottomRef, luma(bottomRef) < 40) } ?: (h - 1)

            // Scan left/right columns within the vertically cropped span [top..bottom] so a top/bottom letterbox
            // of a different color never masks side margins.
            fun colHasContentInSpan(x: Int, ref: Int, isDark: Boolean): Boolean {
                readCol(x, colBuf)
                var checked = 0
                var diff = 0
                var y = top
                while (y <= bottom) {
                    checked++
                    if (differs(colBuf[y], ref, isDark)) diff++
                    y += step
                }
                return diff > maxOf(1, (checked * 0.015f).toInt())
            }
            fun edgeRefColInSpan(x: Int): Int {
                readCol(x, colBuf)
                val span = (bottom - top).coerceAtLeast(1)
                val pts = IntArray(samplePts) { i -> colBuf[top + (i * span) / (samplePts - 1)] }
                return medianColor(pts, samplePts)
            }

            val leftRef = edgeRefColInSpan(0)
            val rightRef = edgeRefColInSpan(w - 1)
            val left = (0 until maxCropX step step).firstOrNull { colHasContentInSpan(it, leftRef, luma(leftRef) < 40) } ?: 0
            val right = (w - 1 downTo w - 1 - maxCropX step step).firstOrNull { colHasContentInSpan(it, rightRef, luma(rightRef) < 40) } ?: (w - 1)

            val cw = right - left + 1
            val ch = bottom - top + 1
            if (cw < w / 3 || ch < h / 3 || (cw >= w - 2 && ch >= h - 2)) return null
            return intArrayOf(left, top, cw, ch)
        }
    }
}

/**
 * Turns a landscape scan a quarter turn so it fills a portrait screen. Portrait pages and an option turned off
 * return the bitmap untouched, so the same cached request can be reused when the page is not wide.
 */
class RotateWideTransformation(private val rotation: WidePageRotation) : Transformation() {
    override val cacheKey: String = "rotate-wide-${rotation.name.lowercase()}"
    override fun equals(other: Any?): Boolean = other is RotateWideTransformation && other.rotation == rotation
    override fun hashCode(): Int = rotation.hashCode()

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        if (rotation == WidePageRotation.NONE) return input
        if (input.width <= input.height * 1.15f) return input
        val degrees = if (rotation == WidePageRotation.LEFT) -90f else 90f
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(input, 0, 0, input.width, input.height, matrix, true)
    }
}

/**
 * One half of a wide scan, for split pages. The bitmap is cut, not scaled: each half then fits the screen as a whole
 * page would, and the physical page identity stays with the reader (see MangaPaging).
 */
class SplitPageTransformation(private val secondHalf: Boolean) : Transformation() {
    override val cacheKey: String = if (secondHalf) "split-right" else "split-left"
    override fun equals(other: Any?): Boolean = other is SplitPageTransformation && other.secondHalf == secondHalf
    override fun hashCode(): Int = secondHalf.hashCode()

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val half = input.width / 2
        if (half < 2) return input
        val x = if (secondHalf) input.width - half else 0
        return Bitmap.createBitmap(input, x, 0, half, input.height)
    }
}

/** Memory-bounded cache of decoded vertical webtoon tiles keyed by file path, mtime, target width and tile height. */
internal class WebtoonTileCache(
    private val maxBytes: Int = (Runtime.getRuntime().maxMemory() / 12).toInt().coerceIn(16 * 1024 * 1024, 64 * 1024 * 1024),
) {
    private val locks = Array(16) { kotlinx.coroutines.sync.Mutex() }
    private val cache = object : LruCache<String, List<Bitmap>>(maxBytes) {
        override fun sizeOf(key: String, value: List<Bitmap>): Int {
            var total = 0L
            for (bmp in value) total += bmp.allocationByteCount
            return total.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
        }
    }

    fun key(file: File, widthPx: Int, maxTileHeight: Int): String =
        "${file.absolutePath}|${file.lastModified()}|$widthPx|$maxTileHeight"

    fun get(key: String): List<Bitmap>? = cache.get(key)

    fun put(key: String, tiles: List<Bitmap>) {
        cache.put(key, tiles)
    }

    /** Coalesces concurrent tile decodes for the same [key] (e.g. preloader + visible item) so a strip is never decoded twice. */
    suspend fun getOrDecode(key: String, decode: suspend () -> List<Bitmap>?): List<Bitmap>? {
        cache.get(key)?.let { return it }
        val lock = locks[(key.hashCode() and 0x7FFFFFFF) % locks.size]
        lock.lock()
        return try {
            cache.get(key) ?: decode()?.also { cache.put(key, it) }
        } finally {
            lock.unlock()
        }
    }

    fun removeByPath(path: String) {
        val prefix = "$path|"
        for (k in cache.snapshot().keys) {
            if (k.startsWith(prefix)) cache.remove(k)
        }
    }

    fun trimHalf() = cache.trimToSize(maxBytes / 2)

    fun evictAll() = cache.evictAll()
}
