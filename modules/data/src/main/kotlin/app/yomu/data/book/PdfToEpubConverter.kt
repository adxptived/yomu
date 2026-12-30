package app.yomu.data.book

import java.io.IOException
import java.io.OutputStream

/** Thrown when a PDF has no extractable text layer (e.g., a scanned image PDF). */
class ScannedPdfException(message: String = "This PDF contains no extractable text layer (scanned pages)") : IOException(message)

/**
 * Converts a text-based PDF into a reflowable EPUB 3 book using [PdfReflow] and [EpubBuilder].
 * - Removes repeated running headers and footers across pages.
 * - Joins paragraphs split across page boundaries (including hyphenated line/page breaks).
 * - Splits into EPUB chapters following the PDF's outline/bookmarks (or page chunks when absent).
 */
object PdfToEpubConverter {
    private val TERMINAL_PUNCT = setOf('.', '!', '?', ':', '…', '»', '"', '”', ')', ']', '。', '！', '？')
    private const val DEFAULT_PAGES_PER_CHAPTER = 25

    data class PageLines(val lines: List<PdfLine>, val pageWidth: Float)
    data class OutlineChapter(val title: String, val startPage: Int, val level: Int = 0)

    /**
     * Converts [pages] into an EPUB 3 archive written to [out].
     * Returns the number of EPUB chapters written.
     */
    fun convert(
        pages: List<PageLines>,
        meta: EpubMeta,
        out: OutputStream,
        outline: List<OutlineChapter> = emptyList(),
        coverBytes: ByteArray? = null,
        coverMediaType: String = "image/jpeg",
        onProgress: (Float) -> Unit = {},
    ): Int {
        if (pages.isEmpty()) throw ScannedPdfException("PDF has no pages")
        val repeatedNoise = detectRepeatedHeadersFooters(pages)
        val perPageParagraphs = ArrayList<List<String>>(pages.size)
        var totalParagraphs = 0
        pages.forEachIndexed { index, page ->
            val filtered = page.lines.filterNot { line ->
                val norm = normalizeEdge(line.text)
                norm.isNotEmpty() && norm in repeatedNoise
            }
            val paragraphs = PdfReflow.paragraphs(filtered, page.pageWidth)
            perPageParagraphs += paragraphs
            totalParagraphs += paragraphs.size
            onProgress(((index + 1).toFloat() / pages.size) * 0.8f)
        }
        if (totalParagraphs == 0) throw ScannedPdfException()

        val sections = buildSections(pages.size, outline)
        val builder = EpubBuilder(meta)
        if (coverBytes != null && coverBytes.isNotEmpty()) {
            val ext = if (coverMediaType.contains("png")) "png" else "jpg"
            builder.coverHref = builder.addResource("cover.$ext", coverMediaType, coverBytes)
        }
        var written = 0
        sections.forEachIndexed { idx, (title, range, level) ->
            val merged = mergeCrossPageParagraphs(range.map { perPageParagraphs[it] })
            if (merged.isEmpty()) return@forEachIndexed
            val body = buildString {
                if (title.isNotBlank()) append("<h1>").append(Xhtml.escape(title)).append("</h1>\n")
                for (p in merged) {
                    append("<p>").append(Xhtml.escape(p)).append("</p>\n")
                }
            }
            builder.addChapter(title.ifBlank { "Section ${idx + 1}" }, body, level = level, alreadyXhtml = true)
            written++
        }
        if (written == 0) throw ScannedPdfException()
        builder.write(out)
        onProgress(1f)
        return written
    }

    internal fun detectRepeatedHeadersFooters(pages: List<PageLines>): Set<String> {
        if (pages.size < 4) return emptySet()
        val counts = HashMap<String, Int>()
        for (page in pages) {
            val sorted = page.lines.filter { it.text.isNotBlank() }.sortedBy { it.top }
            if (sorted.size < 3) continue
            val candidates = listOf(sorted.first().text, sorted.last().text)
                .map(::normalizeEdge)
                .filter { it.length in 3..90 }
                .distinct()
            candidates.forEach { counts[it] = (counts[it] ?: 0) + 1 }
        }
        val minPages = maxOf(3, (pages.size * 0.35).toInt())
        return counts.filterValues { it >= minPages }.keys
    }

    internal fun mergeCrossPageParagraphs(pageParagraphs: List<List<String>>): List<String> {
        val result = mutableListOf<String>()
        for (paragraphs in pageParagraphs) {
            for (p in paragraphs) {
                val trimmed = p.trim()
                if (trimmed.isEmpty()) continue
                if (result.isNotEmpty() && shouldJoin(result.last(), trimmed)) {
                    val prev = result.removeAt(result.lastIndex)
                    result += joinText(prev, trimmed)
                } else {
                    result += trimmed
                }
            }
        }
        return result
    }

    private fun shouldJoin(previous: String, next: String): Boolean {
        val lastChar = previous.lastOrNull() ?: return false
        val firstChar = next.firstOrNull() ?: return false
        if (lastChar in TERMINAL_PUNCT) return false
        return firstChar.isLowerCase() || lastChar == '-' || lastChar == '\u00ad'
    }

    private fun joinText(previous: String, next: String): String = when {
        previous.endsWith("\u00ad") -> previous.dropLast(1) + next
        previous.endsWith("-") && next.firstOrNull()?.isLowerCase() == true -> previous.dropLast(1) + next
        else -> "$previous $next"
    }

    private fun buildSections(pageCount: Int, outline: List<OutlineChapter>): List<Triple<String, IntRange, Int>> {
        val valid = outline
            .filter { it.startPage in 0 until pageCount }
            .distinctBy { it.startPage }
            .sortedBy { it.startPage }
        if (valid.isNotEmpty()) {
            val out = mutableListOf<Triple<String, IntRange, Int>>()
            if (valid.first().startPage > 0) {
                out += Triple("", 0 until valid.first().startPage, 0)
            }
            for (i in valid.indices) {
                val start = valid[i].startPage
                val end = (if (i + 1 < valid.size) valid[i + 1].startPage else pageCount) - 1
                if (end >= start) out += Triple(valid[i].title, start..end, valid[i].level)
            }
            return out
        }
        val out = mutableListOf<Triple<String, IntRange, Int>>()
        var start = 0
        var part = 1
        while (start < pageCount) {
            val end = minOf(start + DEFAULT_PAGES_PER_CHAPTER, pageCount) - 1
            val label = if (pageCount <= DEFAULT_PAGES_PER_CHAPTER) "" else "Part $part"
            out += Triple(label, start..end, 0)
            start = end + 1
            part++
        }
        return out
    }

    private fun normalizeEdge(text: String): String =
        text.trim().replace(Regex("\\d+"), "#").replace(Regex("\\s+"), " ").lowercase()
}
