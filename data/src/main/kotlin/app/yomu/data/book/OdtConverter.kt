package app.yomu.data.book

import app.yomu.core.common.AppError
import app.yomu.core.common.Files
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import java.io.ByteArrayInputStream

/**
 * Converts OpenDocument Text (`.odt`) containers into the internal EPUB model.
 * Extracts metadata from `meta.xml`, text styles from `styles.xml` / `content.xml`,
 * and body headings, paragraphs, lists, tables, links and embedded `Pictures/` images.
 */
object OdtConverter {
    private const val MAX_XML_BYTES = 16L * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 32L * 1024 * 1024
    private const val MAX_TOTAL_IMAGE_BYTES = 128L * 1024 * 1024

    private data class TextStyle(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strike: Boolean = false,
    )

    fun convert(container: ResourceContainer, fileName: String): Converted {
        val contentBytes = readBoundedEntry(container, "content.xml", MAX_XML_BYTES)
            ?: throw AppError.CorruptedFile("Missing content.xml in ODT")
        val contentDoc = Jsoup.parse(ByteArrayInputStream(contentBytes), "UTF-8", "", Parser.xmlParser())
        val fallbackTitle = fileName.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { fileName }

        val metaDoc = readBoundedEntry(container, "meta.xml", MAX_XML_BYTES)
            ?.let { Jsoup.parse(ByteArrayInputStream(it), "UTF-8", "", Parser.xmlParser()) }
        val stylesDoc = readBoundedEntry(container, "styles.xml", MAX_XML_BYTES)
            ?.let { Jsoup.parse(ByteArrayInputStream(it), "UTF-8", "", Parser.xmlParser()) }

        val styles = HashMap<String, TextStyle>()
        stylesDoc?.let { parseStyles(it, styles) }
        parseStyles(contentDoc, styles)

        val metaRoot = metaDoc?.firstLocal("meta")
        val title = metaRoot?.firstLocal("title")?.text()?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackTitle
        val creator = metaRoot?.firstLocal("creator")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: metaRoot?.firstLocal("initial-creator")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val language = metaRoot?.firstLocal("language")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val description = metaRoot?.firstLocal("description")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val keywords = metaRoot?.allLocal("keyword").orEmpty().mapNotNull { it.text().trim().takeIf(String::isNotEmpty) }

        val bodyText = contentDoc.firstLocal("body")?.firstLocal("text")
            ?: throw AppError.CorruptedFile("Missing office:text in ODT")

        val meta = EpubMeta(
            title = title,
            authors = listOfNotNull(creator),
            language = language ?: TxtConverter.guessLanguage(bodyText.text()),
            description = description,
            subjects = keywords,
        )
        val builder = EpubBuilder(meta)
        val embeddedImages = HashMap<String, String>()
        var totalImageBytes = 0L
        val tocHeadings = mutableListOf<Triple<String, String, Int>>() // (id, title, level)
        var secCounter = 0

        fun embedImage(href: String): String? {
            val clean = href.removePrefix("./").removePrefix("/")
            embeddedImages[clean]?.let { return it }
            val bytes = readBoundedEntry(container, clean, MAX_IMAGE_BYTES) ?: return null
            totalImageBytes += bytes.size
            if (totalImageBytes > MAX_TOTAL_IMAGE_BYTES) {
                throw AppError.ImportTooLarge(AppError.ImportTooLarge.Kind.BYTES, MAX_TOTAL_IMAGE_BYTES)
            }
            val mime = Files.mimeOf(clean.substringAfterLast('.', ""))
            val resHref = builder.addResource(clean.substringAfterLast('/'), mime, bytes)
            embeddedImages[clean] = resHref
            return resHref
        }

        fun renderInline(node: Node, out: StringBuilder) {
            when (node) {
                is TextNode -> out.append(Xhtml.escape(node.wholeText))
                is Element -> {
                    val local = node.tagName().substringAfter(':')
                    when (local) {
                        "s" -> {
                            val count = node.attr("text:c").toIntOrNull()?.coerceIn(1, 32) ?: 1
                            out.append(" ".repeat(count))
                        }
                        "tab" -> out.append("    ")
                        "line-break" -> out.append("<br/>")
                        "a" -> {
                            val href = sanitizeHref(node.attr("xlink:href"))
                            if (href != null) out.append("<a href=\"${Xhtml.escape(href)}\">")
                            node.childNodes().forEach { renderInline(it, out) }
                            if (href != null) out.append("</a>")
                        }
                        "span" -> {
                            val st = styles[node.attr("text:style-name")]
                            val inner = StringBuilder()
                            node.childNodes().forEach { renderInline(it, inner) }
                            var s = inner.toString()
                            if (st != null) {
                                if (st.bold) s = "<strong>$s</strong>"
                                if (st.italic) s = "<em>$s</em>"
                                if (st.underline) s = "<u>$s</u>"
                                if (st.strike) s = "<s>$s</s>"
                            }
                            out.append(s)
                        }
                        "frame" -> {
                            val img = node.firstLocal("image")
                            val href = img?.attr("xlink:href")?.takeIf { it.isNotEmpty() }
                            if (href != null) {
                                val res = embedImage(href)
                                if (res != null) out.append("<img src=\"../$res\" alt=\"\"/>")
                            }
                        }
                        else -> node.childNodes().forEach { renderInline(it, out) }
                    }
                }
            }
        }

        fun renderBlock(el: Element, out: StringBuilder) {
            val local = el.tagName().substringAfter(':')
            when (local) {
                "h" -> {
                    val level = el.attr("text:outline-level").toIntOrNull()?.coerceIn(1, 6) ?: 2
                    val inner = StringBuilder()
                    el.childNodes().forEach { renderInline(it, inner) }
                    val plain = el.text().trim()
                    if (plain.isNotEmpty()) {
                        secCounter++
                        val id = "sec-$secCounter"
                        tocHeadings += Triple(id, plain, (level - 1).coerceAtLeast(0))
                        out.append("<h$level id=\"$id\">").append(inner).append("</h$level>\n")
                    }
                }
                "p" -> {
                    val inner = StringBuilder()
                    el.childNodes().forEach { renderInline(it, inner) }
                    if (inner.isNotBlank()) {
                        val st = styles[el.attr("text:style-name")]
                        var content = inner.toString()
                        if (st != null) {
                            if (st.bold) content = "<strong>$content</strong>"
                            if (st.italic) content = "<em>$content</em>"
                        }
                        out.append("<p>").append(content).append("</p>\n")
                    }
                }
                "list" -> {
                    out.append("<ul>\n")
                    el.children().forEach { item ->
                        if (item.tagName().substringAfter(':') == "list-item") {
                            out.append("<li>")
                            item.children().forEach { renderBlock(it, out) }
                            out.append("</li>\n")
                        }
                    }
                    out.append("</ul>\n")
                }
                "table" -> {
                    out.append("<table>\n")
                    el.allLocal("table-row").forEach { row ->
                        out.append("<tr>")
                        row.children().forEach { cell ->
                            if (cell.tagName().substringAfter(':') == "table-cell") {
                                out.append("<td>")
                                cell.children().forEach { renderBlock(it, out) }
                                out.append("</td>")
                            }
                        }
                        out.append("</tr>\n")
                    }
                    out.append("</table>\n")
                }
                "section" -> el.children().forEach { renderBlock(it, out) }
            }
        }

        val bodyHtml = StringBuilder()
        bodyText.children().forEach { renderBlock(it, bodyHtml) }
        val href = builder.addChapter(title, bodyHtml.toString().ifBlank { "<p></p>" }, alreadyXhtml = true)
        tocHeadings.forEach { (id, hTitle, level) ->
            builder.addTocEntry(hTitle, href, id, level)
        }
        return Converted(builder, null)
    }

    private fun parseStyles(doc: org.jsoup.nodes.Document, out: MutableMap<String, TextStyle>) {
        doc.allLocal("style").forEach { st ->
            val name = st.attr("style:name")
            if (name.isEmpty()) return@forEach
            val tp = st.firstLocal("text-properties") ?: return@forEach
            val weight = tp.attr("fo:font-weight")
            val fontStyle = tp.attr("fo:font-style")
            val underline = tp.attr("style:text-underline-style")
            val strike = tp.attr("style:text-line-through-style")
            out[name] = TextStyle(
                bold = weight == "bold" || (weight.toIntOrNull() ?: 0) >= 600,
                italic = fontStyle == "italic" || fontStyle == "oblique",
                underline = underline.isNotEmpty() && underline != "none",
                strike = strike.isNotEmpty() && strike != "none",
            )
        }
    }

    private fun sanitizeHref(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        val safe = lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("mailto:") ||
            lower.startsWith("#") ||
            !lower.substringBefore('/').contains(':')
        return if (safe) trimmed else null
    }

    private fun readBoundedEntry(container: ResourceContainer, path: String, maxBytes: Long): ByteArray? {
        val size = container.size(path)
        if (size > maxBytes) throw AppError.ImportTooLarge(AppError.ImportTooLarge.Kind.BYTES, maxBytes)
        return container.read(path)?.also {
            if (it.size > maxBytes) throw AppError.ImportTooLarge(AppError.ImportTooLarge.Kind.BYTES, maxBytes)
        }
    }
}
