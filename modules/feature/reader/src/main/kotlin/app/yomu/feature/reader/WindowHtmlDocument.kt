package app.yomu.feature.reader

import app.yomu.domain.model.TocItem
import app.yomu.domain.reader.HeaderRedundancy
import app.yomu.feature.reader.epub.ChapterHtmlHeaderCleaner
import app.yomu.feature.reader.epub.TextDocument
import org.jsoup.Jsoup
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * A bounded document of the online chapters held in the reader window.
 *
 * The text engine navigates *sections*, while the library speaks in global chapter ids. This document is the bridge:
 * a section index maps to the chapter it came from and back, so progress, the header and the next-chapter decision
 * always name the real chapter even though only the current chapter and its neighbours are in the WebView. The whole
 * series is never concatenated into one document: the window is what the reader holds, nothing more.
 *
 * External `img[src]` URLs are rewritten to `__img/<sha256>` and fetched via [imageLoader] inside [resource] so they
 * work within the WebView CSP (`img-src 'self' data: blob:`).
 */
class WindowHtmlDocument(
    override val title: String,
    val chapters: List<Chapter>,
    override val language: String? = null,
    var headerRedundancy: HeaderRedundancy = HeaderRedundancy.OFF,
    private val imageLoader: ((String) -> ByteArray?)? = null,
) : TextDocument {
    private val imageUrls = ConcurrentHashMap<String, String>()
    private val imageBytes = ConcurrentHashMap<String, ByteArray>()

    data class Chapter(
        val id: Long,
        val title: String,
        val html: String,
        val number: String? = null,
    ) {
        val weight: Long get() = html.length.toLong().coerceAtLeast(1)
    }

    override val rtl: Boolean = false
    override val chapterCount: Int get() = chapters.size
    override val toc: List<TocItem> get() = chapters.mapIndexed { index, chapter -> TocItem(chapter.title, index) }
    override val appliesHeaderCleaning: Boolean get() = false

    /** The global chapter id of a section, or null when the section does not exist. */
    fun chapterId(index: Int): Long? = chapters.getOrNull(index)?.id

    /** The section of a global chapter id, or -1 when that chapter is not in the window. */
    fun indexOfChapterId(id: Long): Int = chapters.indexOfFirst { it.id == id }

    override fun chapterPath(index: Int): String =
        "chapter-${chapters.getOrNull(index)?.id ?: 0}.xhtml"

    override fun chapterIndexOf(path: String): Int {
        val name = path.substringBefore('#')
        return chapters.indices.firstOrNull { chapterPath(it) == name } ?: -1
    }

    override fun chapterTitle(index: Int): String? = chapters.getOrNull(index)?.title

    override fun chapterNumber(index: Int): String? = chapters.getOrNull(index)?.number

    override fun weight(index: Int): Long = chapters.getOrNull(index)?.weight ?: 1

    override suspend fun chapterHtml(index: Int): String {
        val chapter = chapters.getOrNull(index) ?: return ""
        val html = if (chapter.html.contains("<body", ignoreCase = true)) {
            chapter.html
        } else {
            "<html><head><title>${chapter.title}</title></head><body>${chapter.html}</body></html>"
        }
        val needsImages = imageLoader != null && html.contains("<img", ignoreCase = true)
        if (headerRedundancy == HeaderRedundancy.OFF && !needsImages) return html
        val parsed = Jsoup.parse(html)
        parsed.outputSettings().prettyPrint(false)
        var changed = false
        if (headerRedundancy != HeaderRedundancy.OFF) {
            changed = ChapterHtmlHeaderCleaner.clean(parsed, chapter.number, chapter.title, headerRedundancy) || changed
        }
        if (needsImages) {
            parsed.select("img[src]").forEach { img ->
                val raw = img.attr("src").trim()
                if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
                    val key = imageKey(raw)
                    imageUrls[key] = raw
                    img.attr("src", "$IMAGE_PREFIX$key")
                    changed = true
                }
            }
        }
        return if (changed) parsed.outerHtml() else html
    }

    override fun resource(path: String): ByteArray? {
        val normalized = path.removePrefix("/")
        if (!normalized.startsWith(IMAGE_PREFIX)) return null
        val key = normalized.removePrefix(IMAGE_PREFIX)
        imageBytes[key]?.let { return it }
        val url = imageUrls[key] ?: return null
        val loader = imageLoader ?: return null
        val bytes = runCatching { loader(url) }.getOrNull()?.takeIf { it.isNotEmpty() && it.size <= MAX_IMAGE_BYTES } ?: return null
        if (imageBytes.size < MAX_CACHED_IMAGES) imageBytes[key] = bytes
        return bytes
    }

    override fun close() {
        imageUrls.clear()
        imageBytes.clear()
    }

    private fun imageKey(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
        val hex = digest.take(16).joinToString("") { "%02x".format(it) }
        val ext = url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase()
            .takeIf { it in SUPPORTED_EXTS } ?: "img"
        return "$hex.$ext"
    }

    private companion object {
        const val IMAGE_PREFIX = "__img/"
        const val MAX_IMAGE_BYTES = 10 * 1024 * 1024
        const val MAX_CACHED_IMAGES = 64
        val SUPPORTED_EXTS = setOf("png", "jpg", "jpeg", "webp", "gif", "avif", "svg")
    }
}
