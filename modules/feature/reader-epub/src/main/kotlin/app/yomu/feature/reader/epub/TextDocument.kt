package app.yomu.feature.reader.epub

import app.yomu.data.book.EpubPackage
import app.yomu.data.book.EpubParser
import app.yomu.data.book.ResourceContainer
import app.yomu.data.book.Xhtml
import app.yomu.domain.model.TocItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import java.io.Closeable

/** A reflowable document split into chapters, rendered by the WebView engine. */
interface TextDocument : Closeable {
    val title: String
    val language: String?
    val rtl: Boolean
    val chapterCount: Int
    val toc: List<TocItem>
    fun isFixedLayout(index: Int): Boolean = false
    fun isImageChapter(index: Int): Boolean = false

    /** Path of chapter [index] relative to the virtual host (used in URLs). */
    fun chapterPath(index: Int): String
    fun chapterIndexOf(path: String): Int
    fun chapterTitle(index: Int): String?
    fun chapterNumber(index: Int): String? = null
    val appliesHeaderCleaning: Boolean get() = false

    /** Relative weight of a chapter (used to compute the progression in the whole book). */
    fun weight(index: Int): Long
    val totalWeight: Long get() = (0 until chapterCount).sumOf { weight(it).coerceAtLeast(1) }

    /** Raw (X)HTML of chapter [index]. */
    suspend fun chapterHtml(index: Int): String

    /** Bytes of a resource (image, CSS, font) by path, or null. */
    fun resource(path: String): ByteArray?

    /** Streaming access to a resource when available, avoiding full heap copies for large images/media. */
    fun openResource(path: String): java.io.InputStream? = resource(path)?.let { java.io.ByteArrayInputStream(it) }

    fun totalProgression(chapter: Int, progression: Float): Float =
        ChapterProgress(chapterCount, ::weight).totalProgression(chapter, progression)

    /** Inverse of [totalProgression]: chapter and progression inside it. */
    fun locate(total: Float): Pair<Int, Float> = ChapterProgress(chapterCount, ::weight).locate(total)
}

/** Prefix sums keep all chapter markers linear to generate, even for very large books. */
internal class ChapterProgress(private val count: Int, weight: (Int) -> Long) {
    private val offsets = DoubleArray(count + 1)

    init {
        for (i in 0 until count) offsets[i + 1] = offsets[i] + weight(i).coerceAtLeast(1L)
    }

    fun totalProgression(chapter: Int, progression: Float): Float {
        if (count == 0 || chapter < 0) return 0f
        if (chapter >= count) return 1f
        val start = offsets[chapter]
        val span = offsets[chapter + 1] - start
        return ((start + span * (progression.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f)) / offsets.last()).toFloat()
    }

    fun locate(total: Float): Pair<Int, Float> {
        if (count == 0) return 0 to 0f
        val fraction = total.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        if (fraction == 1f) return count - 1 to 1f
        // Compare in the same precision as the markers emitted by totalProgression.
        var low = 1
        var end = count
        while (low < end) {
            val mid = low + (end - low) / 2
            if ((offsets[mid] / offsets.last()).toFloat() < fraction) low = mid + 1 else end = mid
        }
        if ((offsets[end] / offsets.last()).toFloat() == fraction) return end - 1 to 1f
        val target = offsets.last() * fraction
        val start = offsets[end - 1]
        val span = offsets[end] - start
        return end - 1 to if (span > 0) ((target - start) / span).toFloat().coerceIn(0f, 1f) else 1f
    }
}

/** Text of a chapter as the reader runtime sees it (concatenated text nodes of the body). */
object ChapterText {
    fun of(html: String): String {
        val doc = Jsoup.parse(html)
        val sb = StringBuilder()
        fun walk(e: Element) {
            for (n in e.childNodes()) {
                when (n) {
                    is TextNode -> sb.append(n.wholeText)
                    is Element -> if (n.tagName().lowercase() !in setOf("script", "style", "noscript")) walk(n)
                }
            }
        }
        doc.body().let(::walk)
        return sb.toString()
    }
}

class EpubTextDocument(private val container: ResourceContainer, val pkg: EpubPackage) : TextDocument {
    override val title: String get() = pkg.meta.title
    override val language: String? get() = pkg.meta.language
    override val rtl: Boolean get() = pkg.rtl
    override val chapterCount: Int get() = pkg.spine.size
    override val toc: List<TocItem> = pkg.toc.ifEmpty {
        pkg.spine.mapIndexed { i, item -> TocItem(item.path.substringAfterLast('/').substringBeforeLast('.'), i) }
    }
    private val weights = pkg.spine.map { container.size(it.path).coerceAtLeast(1) }
    private val progress = ChapterProgress(chapterCount, ::weight)
    override val totalWeight: Long = weights.sum()
    private val titles = java.util.TreeMap<Int, String>().apply {
        for (item in pkg.toc) putIfAbsent(item.chapter, item.title)
    }
    // Cache small shared book resources (CSS & embedded fonts) across chapter loads to avoid repeated ZIP decompression.
    private val resourceCache = ByteLruCache(MAX_RESOURCE_CACHE_BYTES)

    private fun isCacheableResource(path: String): Boolean = when (path.substringAfterLast('.', "").lowercase()) {
        "css", "ttf", "otf", "woff", "woff2" -> true
        else -> false
    }

    override fun isFixedLayout(index: Int): Boolean = pkg.spine.getOrNull(index)?.layoutOverride ?: pkg.fixedLayout
    override fun isImageChapter(index: Int): Boolean = pkg.spine.getOrNull(index)?.isImage == true

    override fun chapterPath(index: Int): String = pkg.spine[index.coerceIn(0, pkg.spine.lastIndex)].path
    override fun chapterIndexOf(path: String): Int = pkg.spineIndexOf(path)
    override fun chapterTitle(index: Int): String? = titles.floorEntry(index)?.value
    override fun weight(index: Int): Long = weights.getOrElse(index) { 1 }

    override fun totalProgression(chapter: Int, progression: Float): Float = progress.totalProgression(chapter, progression)
    override fun locate(total: Float): Pair<Int, Float> = progress.locate(total)

    override suspend fun chapterHtml(index: Int): String = withContext(Dispatchers.IO) {
        val bytes = container.read(chapterPath(index)) ?: return@withContext Xhtml.page("", "", language)
        val item = pkg.spine[index.coerceIn(0, pkg.spine.lastIndex)]
        if (item.isImage) {
            val src = item.path.split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            """<html><head><meta name="viewport" content="width=1024,height=768"/></head><body style="margin:0;width:1024px;height:768px"><img src="/$src" style="width:100%;height:100%;object-fit:contain"/></body></html>"""
        } else decodeHtmlBytes(bytes)
    }

    override fun resource(path: String): ByteArray? {
        resourceCache.get(path)?.let { return it }
        val bytes = container.read(path) ?: return null
        if (isCacheableResource(path) && bytes.size <= MAX_CACHED_RESOURCE_BYTES) {
            resourceCache.put(path, bytes)
        }
        return bytes
    }

    override fun openResource(path: String): java.io.InputStream? {
        resourceCache.get(path)?.let { return java.io.ByteArrayInputStream(it) }
        if (isCacheableResource(path)) {
            val size = container.size(path)
            if (size in 1..MAX_CACHED_RESOURCE_BYTES) {
                return resource(path)?.let { java.io.ByteArrayInputStream(it) }
            }
        }
        return container.open(path)
    }

    override fun close() {
        resourceCache.clear()
        container.close()
    }

    private class ByteLruCache(private val maxBytes: Int) {
        private val map = LinkedHashMap<String, ByteArray>(16, 0.75f, true)
        private var bytes = 0

        @Synchronized
        fun get(key: String): ByteArray? = map[key]

        @Synchronized
        fun put(key: String, value: ByteArray) {
            val prev = map.put(key, value)
            if (prev != null) bytes -= prev.size
            bytes += value.size
            val it = map.entries.iterator()
            while (bytes > maxBytes && it.hasNext()) {
                val eldest = it.next()
                bytes -= eldest.value.size
                it.remove()
            }
        }

        @Synchronized
        fun clear() {
            map.clear()
            bytes = 0
        }
    }

    companion object {
        private const val MAX_RESOURCE_CACHE_BYTES = 8 * 1024 * 1024
        private const val MAX_CACHED_RESOURCE_BYTES = 2 * 1024 * 1024
        private val CHARSET_REGEX = Regex("""(?:encoding|charset)\s*=\s*["']?([A-Za-z0-9._-]+)""", RegexOption.IGNORE_CASE)

        fun open(container: ResourceContainer): EpubTextDocument = try {
            EpubTextDocument(container, EpubParser.parse(container, needCover = false))
        } catch (t: Throwable) {
            runCatching { container.close() }
            throw t
        }

        private fun decodeHtmlBytes(bytes: ByteArray): String {
            if (bytes.size >= 2) {
                val b0 = bytes[0].toInt() and 0xFF
                val b1 = bytes[1].toInt() and 0xFF
                if (b0 == 0xFE && b1 == 0xFF) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
                if (b0 == 0xFF && b1 == 0xFE) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            val head = String(bytes, 0, minOf(bytes.size, 512), Charsets.ISO_8859_1)
            val match = CHARSET_REGEX.find(head)
            val charset = match?.groupValues?.getOrNull(1)?.let { name ->
                runCatching { java.nio.charset.Charset.forName(name) }.getOrNull()
            } ?: Charsets.UTF_8
            return String(bytes, charset)
        }
    }
}
