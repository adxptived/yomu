package app.yomu.feature.reader.epub

import app.yomu.domain.reader.ChapterHeaderCleaner
import app.yomu.domain.reader.HeaderRedundancy
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * Removes repeated chapter number / chapter name blocks from the top of an HTML chapter body while preserving
 * inline markup after the header and never stripping a chapter down to an empty body.
 */
object ChapterHtmlHeaderCleaner {
    private val BLOCK_TAGS = setOf("h1", "h2", "h3", "h4", "h5", "h6", "p", "div")

    fun clean(doc: Document, chapterNumber: String?, chapterName: String?, mode: HeaderRedundancy): Boolean {
        if (mode == HeaderRedundancy.OFF) return false
        val body = doc.body()
        if (body.text().isBlank()) return false

        var changed = false
        repeat(2) {
            val block = findLeadingBlock(body) ?: return@repeat
            val rawLines = extractLines(block)
            val rawText = rawLines.joinToString("\n")
            if (rawText.isBlank()) return@repeat
            val cleaned = ChapterHeaderCleaner.clean(rawText, chapterNumber, chapterName, mode)
            if (cleaned == rawText) return@repeat

            val bodyWithoutBlock = remainingTextExcluding(body, block)
            if (cleaned.isBlank() && bodyWithoutBlock.isBlank()) return@repeat

            if (cleaned.isBlank()) {
                block.remove()
                changed = true
            } else if (applyLineTrim(block, rawLines, cleaned)) {
                changed = true
            } else if (bodyWithoutBlock.isNotBlank()) {
                block.text(cleaned)
                changed = true
            }
        }
        return changed
    }

    private fun findLeadingBlock(root: Element): Element? {
        for (child in root.childNodes()) {
            when (child) {
                is TextNode -> if (child.wholeText.isNotBlank()) return null
                is Element -> {
                    val tag = child.tagName().lowercase()
                    if (tag in setOf("script", "style", "noscript", "br", "hr")) continue
                    if (child.text().isBlank() && child.selectFirst("img,svg,image") == null) continue
                    if (tag in BLOCK_TAGS) {
                        val hasBlockChild = child.children().any {
                            it.tagName().lowercase() in BLOCK_TAGS || it.tagName().lowercase() == "section"
                        }
                        return if (hasBlockChild) findLeadingBlock(child) else child
                    }
                    return null
                }
            }
        }
        return null
    }

    private fun extractLines(el: Element): List<String> {
        val lines = mutableListOf(StringBuilder())
        fun walk(node: Node) {
            when (node) {
                is TextNode -> lines.last().append(node.wholeText)
                is Element -> if (node.tagName().equals("br", ignoreCase = true)) {
                    lines.add(StringBuilder())
                } else {
                    node.childNodes().forEach(::walk)
                }
            }
        }
        el.childNodes().forEach(::walk)
        return lines.map { it.toString().trim() }
    }

    private fun applyLineTrim(block: Element, beforeLines: List<String>, cleaned: String): Boolean {
        val cleanedLines = cleaned.lines()
        val nonEmptyBefore = beforeLines.count { it.isNotEmpty() }
        val dropCount = nonEmptyBefore - cleanedLines.size
        if (dropCount < 0) return false

        val hasBr = block.selectFirst("br") != null
        if (dropCount > 0 && hasBr) {
            var remainingToDrop = dropCount
            var currentHasText = false
            val nodes = block.childNodes().toList()
            for (n in nodes) {
                if (remainingToDrop <= 0) break
                if (n is Element && n.tagName().equals("br", ignoreCase = true)) {
                    n.remove()
                    if (currentHasText) remainingToDrop--
                    currentHasText = false
                } else {
                    if (n is TextNode && n.wholeText.isNotBlank()) currentHasText = true
                    if (n is Element && n.text().isNotBlank()) currentHasText = true
                    n.remove()
                }
            }
            if (cleanedLines.isNotEmpty()) {
                val firstText = firstTextNode(block)
                if (firstText != null) firstText.text(cleanedLines.first())
            }
            return true
        }

        if (dropCount == 0 && cleanedLines.isNotEmpty()) {
            val firstText = firstTextNode(block)
            if (firstText != null) {
                firstText.text(cleanedLines.first())
                return true
            }
        }
        return false
    }

    private fun firstTextNode(node: Node): TextNode? {
        for (child in node.childNodes()) {
            if (child is TextNode && child.wholeText.isNotBlank()) return child
            firstTextNode(child)?.let { return it }
        }
        return null
    }

    private fun remainingTextExcluding(body: Element, excluded: Element): String {
        val sb = StringBuilder()
        fun walk(n: Node) {
            if (n === excluded) return
            when (n) {
                is TextNode -> sb.append(n.wholeText)
                is Element -> n.childNodes().forEach(::walk)
            }
        }
        body.childNodes().forEach(::walk)
        return sb.toString()
    }
}
