package app.yomu.data.book

import org.jsoup.Jsoup

/**
 * Converts Markdown (CommonMark + GFM: YAML frontmatter, headings, bold/italic/strike,
 * fenced & indented code blocks, blockquotes, nested lists, task lists, tables, links,
 * reference links, autolinks, images, footnotes, horizontal rules) into an internal EPUB.
 */
object MarkdownConverter {
    private const val SPLIT_THRESHOLD = 60_000

    private val MARKDOWN_CSS = EpubBuilder.DEFAULT_CSS + """
        pre { background: rgba(128,128,128,0.12); padding: 0.75em 0.9em; border-radius: 6px; overflow-x: auto; font-size: 0.88em; line-height: 1.45; }
        code { font-family: monospace; font-size: 0.9em; background: rgba(128,128,128,0.12); padding: 0.1em 0.3em; border-radius: 3px; }
        pre code { background: transparent; padding: 0; font-size: inherit; }
        table { border-collapse: collapse; width: 100%; margin: 0.9em 0; font-size: 0.92em; }
        th, td { border: 1px solid rgba(128,128,128,0.35); padding: 0.4em 0.6em; }
        th { font-weight: 600; background: rgba(128,128,128,0.08); }
        blockquote { border-left: 3px solid rgba(128,128,128,0.45); margin: 0.8em 0; padding: 0.1em 0 0.1em 0.9em; opacity: 0.88; }
        hr { border: 0; border-top: 1px solid rgba(128,128,128,0.35); margin: 1.4em 0; }
        ul, ol { margin: 0.5em 0 0.5em 1.4em; padding: 0; }
        li { margin: 0.2em 0; }
        li.task-item { list-style: none; margin-left: -1.1em; }
        .footnotes { margin-top: 2em; font-size: 0.88em; }
        del { text-decoration: line-through; opacity: 0.78; }
    """.trimIndent()

    private data class ParsedFrontmatter(
        val meta: Map<String, Any>,
        val body: String,
    )

    private data class RefDef(val url: String, val title: String?)
    private data class HeadingAnchor(val id: String, val title: String, val level: Int)

    fun convert(bytes: ByteArray, fileName: String): Converted {
        val raw = TextDecoding.decode(bytes).replace("\r\n", "\n").replace('\r', '\n')
        val fallbackTitle = fileName.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { fileName }
        val meta = extractMeta(raw, fallbackTitle)
        val fm = parseFrontmatter(raw)
        val builder = EpubBuilder(meta).apply { css = MARKDOWN_CSS }

        val headings = mutableListOf<HeadingAnchor>()
        val htmlBody = renderToHtml(fm.body, headings)
        val doc = Jsoup.parseBodyFragment(htmlBody)
        HtmlConverter.embedDataImages(doc.body(), builder)

        val body = doc.body()
        val topHeadings = body.select("h1, h2")
        if (body.text().length > SPLIT_THRESHOLD && topHeadings.size > 1) {
            var currentTitle = meta.title
            var buffer = StringBuilder()
            body.children().forEach { el ->
                if (el.tagName() == "h1" || el.tagName() == "h2") {
                    if (buffer.isNotBlank()) builder.addChapter(currentTitle, buffer.toString())
                    buffer = StringBuilder()
                    currentTitle = el.text().ifBlank { currentTitle }
                }
                buffer.append(el.outerHtml())
            }
            if (buffer.isNotBlank()) builder.addChapter(currentTitle, buffer.toString())
        } else {
            val href = builder.addChapter(meta.title, body.html())
            if (headings.isNotEmpty()) {
                val minLevel = headings.minOf { it.level }
                headings.forEach { h ->
                    builder.addTocEntry(h.title, href, h.id, level = (h.level - minLevel).coerceAtLeast(0))
                }
            }
        }
        return Converted(builder, null)
    }

    /** Renders Markdown source to an HTML fragment (also used by the editor's live preview). */
    fun toHtml(markdown: String): String {
        val normalized = markdown.replace("\r\n", "\n").replace('\r', '\n')
        val fm = parseFrontmatter(normalized)
        return renderToHtml(fm.body, mutableListOf())
    }

    /** Extracts book metadata from YAML frontmatter and/or the first H1 heading. */
    fun extractMeta(markdown: String, fallbackTitle: String): EpubMeta {
        val normalized = markdown.replace("\r\n", "\n").replace('\r', '\n')
        val fm = parseFrontmatter(normalized)
        val map = fm.meta

        fun str(vararg keys: String): String? = keys.firstNotNullOfOrNull { k ->
            (map[k] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        }

        fun strList(vararg keys: String): List<String> = keys.firstNotNullOfOrNull { k ->
            when (val v = map[k]) {
                is List<*> -> v.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }.takeIf { it.isNotEmpty() }
                is String -> v.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }
                else -> null
            }
        }.orEmpty()

        val firstH1 = Regex("^#\\s+(.+?)\\s*#*\\s*$", RegexOption.MULTILINE)
            .find(fm.body)?.groupValues?.get(1)?.trim()
            ?.replace(Regex("[*_`~\\[\\]]"), "")
            ?.takeIf { it.isNotEmpty() }

        val title = str("title", "name") ?: firstH1 ?: fallbackTitle
        val authors = strList("authors", "author", "creator")
        val lang = str("lang", "language") ?: TxtConverter.guessLanguage(fm.body)
        val description = str("description", "summary", "abstract", "subtitle")
        val publisher = str("publisher")
        val series = str("series")
        val seriesIndex = str("series_index", "seriesIndex", "volume", "number")?.toFloatOrNull()
        val subjects = strList("tags", "subjects", "keywords", "categories", "genre")
        val date = str("date", "published")

        return EpubMeta(
            title = title,
            authors = authors,
            language = lang,
            description = description,
            publisher = publisher,
            series = series,
            seriesIndex = seriesIndex,
            subjects = subjects,
            date = date,
        )
    }

    private fun parseFrontmatter(text: String): ParsedFrontmatter {
        if (!text.startsWith("---\n") && !text.startsWith("---\r\n")) return ParsedFrontmatter(emptyMap(), text)
        val lines = text.split('\n')
        var endIdx = -1
        for (i in 1 until lines.size) {
            val trimmed = lines[i].trim()
            if (trimmed == "---" || trimmed == "...") {
                endIdx = i
                break
            }
            if (i > 80) break
        }
        if (endIdx < 0) return ParsedFrontmatter(emptyMap(), text)

        val meta = LinkedHashMap<String, Any>()
        var currentListKey: String? = null
        val currentList = mutableListOf<String>()

        fun flushList() {
            currentListKey?.let { key ->
                if (currentList.isNotEmpty()) meta[key] = currentList.toList()
            }
            currentListKey = null
            currentList.clear()
        }

        for (i in 1 until endIdx) {
            val line = lines[i]
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            if (currentListKey != null && (trimmed.startsWith("- ") || trimmed == "-")) {
                val item = unquoteYaml(trimmed.removePrefix("-").trim())
                if (item.isNotEmpty()) currentList += item
                continue
            }
            val colon = line.indexOf(':')
            if (colon > 0 && !line.startsWith(" ")) {
                flushList()
                val key = line.substring(0, colon).trim().lowercase()
                val rawVal = line.substring(colon + 1).trim()
                if (rawVal.isEmpty()) {
                    currentListKey = key
                } else if (rawVal.startsWith("[") && rawVal.endsWith("]")) {
                    val items = rawVal.substring(1, rawVal.length - 1)
                        .split(',')
                        .map { unquoteYaml(it.trim()) }
                        .filter { it.isNotEmpty() }
                    meta[key] = items
                } else {
                    meta[key] = unquoteYaml(rawVal)
                }
            }
        }
        flushList()
        val body = lines.drop(endIdx + 1).joinToString("\n")
        return ParsedFrontmatter(meta, body)
    }

    private fun unquoteYaml(s: String): String {
        if (s.length >= 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'")))) {
            return s.substring(1, s.length - 1)
        }
        return s
    }

    private fun renderToHtml(source: String, headings: MutableList<HeadingAnchor>): String {
        val rawLines = source.split('\n')
        val refs = HashMap<String, RefDef>()
        val footnotes = LinkedHashMap<String, String>()
        val lines = mutableListOf<String>()

        // First pass: extract reference link definitions and footnote definitions outside fenced code blocks.
        var inFence: Char? = null
        var fenceLen = 0
        var i = 0
        while (i < rawLines.size) {
            val line = rawLines[i]
            val fenceMatch = FENCE_OPEN.matchEntire(line)
            if (inFence == null && fenceMatch != null) {
                inFence = fenceMatch.groupValues[1][0]
                fenceLen = fenceMatch.groupValues[1].length
                lines += line
                i++
                continue
            } else if (inFence != null) {
                if (isFenceClose(line, inFence, fenceLen)) {
                    inFence = null
                    fenceLen = 0
                }
                lines += line
                i++
                continue
            }

            val fnMatch = FOOTNOTE_DEF.matchEntire(line)
            if (fnMatch != null) {
                val id = fnMatch.groupValues[1]
                val sb = StringBuilder(fnMatch.groupValues[2].trim())
                i++
                while (i < rawLines.size && (rawLines[i].startsWith("    ") || rawLines[i].startsWith("\t"))) {
                    sb.append(' ').append(rawLines[i].trim())
                    i++
                }
                footnotes[id] = sb.toString()
                continue
            }

            val refMatch = REF_DEF.matchEntire(line)
            if (refMatch != null) {
                val id = refMatch.groupValues[1].trim().lowercase()
                val url = refMatch.groupValues[2].trim().removeSurrounding("<", ">")
                val title = refMatch.groupValues[3].ifEmpty { refMatch.groupValues[4] }.ifEmpty { null }
                refs[id] = RefDef(url, title)
                i++
                continue
            }

            lines += line
            i++
        }

        val usedFootnotes = LinkedHashSet<String>()
        val html = renderBlocks(lines, refs, footnotes, usedFootnotes, headings)
        if (usedFootnotes.isEmpty()) return html

        return buildString {
            append(html)
            append("\n<section class=\"footnotes\"><hr/><ol>\n")
            usedFootnotes.forEach { id ->
                val text = footnotes[id] ?: return@forEach
                val safeId = Xhtml.escape(id)
                append("<li id=\"fn-$safeId\">")
                append(renderInline(text, refs, footnotes, usedFootnotes))
                append(" <a href=\"#fnref-$safeId\">↩</a></li>\n")
            }
            append("</ol></section>\n")
        }
    }

    private fun renderBlocks(
        lines: List<String>,
        refs: Map<String, RefDef>,
        footnotes: Map<String, String>,
        usedFootnotes: MutableSet<String>,
        headings: MutableList<HeadingAnchor>,
    ): String = buildString {
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.isBlank()) {
                i++
                continue
            }

            // 1. Fenced code block
            val fence = FENCE_OPEN.matchEntire(line)
            if (fence != null) {
                val ch = fence.groupValues[1][0]
                val len = fence.groupValues[1].length
                val lang = fence.groupValues[2].trim().substringBefore(' ')
                val code = StringBuilder()
                i++
                while (i < lines.size && !isFenceClose(lines[i], ch, len)) {
                    if (code.isNotEmpty()) code.append('\n')
                    code.append(lines[i])
                    i++
                }
                if (i < lines.size) i++ // consume closing fence
                append("<pre><code")
                if (lang.isNotEmpty()) append(" class=\"language-${Xhtml.escape(lang)}\"")
                append(">").append(Xhtml.escape(code.toString())).append("</code></pre>\n")
                continue
            }

            // 2. ATX Heading (# .. ######)
            val atx = ATX_HEADING.matchEntire(line)
            if (atx != null) {
                val level = atx.groupValues[1].length.coerceIn(1, 6)
                val rawTitle = atx.groupValues[2].trim().replace(Regex("\\s+#+\\s*$"), "")
                val id = "sec-${headings.size + 1}"
                val plain = stripInlineMarkers(rawTitle)
                headings += HeadingAnchor(id, plain.ifBlank { rawTitle }, level)
                append("<h$level id=\"$id\">")
                    .append(renderInline(rawTitle, refs, footnotes, usedFootnotes))
                    .append("</h$level>\n")
                i++
                continue
            }

            // 3. Horizontal rule
            if (HR_LINE.matches(line)) {
                append("<hr/>\n")
                i++
                continue
            }

            // 4. Blockquote
            if (line.trimStart().startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size) {
                    val cur = lines[i]
                    val isContinuation = cur.isNotBlank() && quoteLines.isNotEmpty() && !isBlockStart(lines, i)
                    if (!cur.trimStart().startsWith(">") && !isContinuation) break
                    val trimmed = cur.trimStart()
                    quoteLines += if (trimmed.startsWith("> ")) trimmed.drop(2)
                    else if (trimmed.startsWith(">")) trimmed.drop(1)
                    else trimmed
                    i++
                }
                append("<blockquote>\n")
                    .append(renderBlocks(quoteLines, refs, footnotes, usedFootnotes, headings))
                    .append("</blockquote>\n")
                continue
            }

            // 5. GFM Table
            if (i + 1 < lines.size && line.contains('|') && TABLE_SEP.matches(lines[i + 1].trim())) {
                val headerCells = splitTableRow(line)
                val aligns = parseTableAligns(lines[i + 1])
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].isNotBlank() && lines[i].contains('|')) {
                    rows += splitTableRow(lines[i])
                    i++
                }
                append("<table><thead><tr>")
                headerCells.forEachIndexed { idx, cell ->
                    val align = aligns.getOrNull(idx)
                    append("<th").append(alignAttr(align)).append(">")
                        .append(renderInline(cell, refs, footnotes, usedFootnotes))
                        .append("</th>")
                }
                append("</tr></thead>")
                if (rows.isNotEmpty()) {
                    append("<tbody>")
                    rows.forEach { row ->
                        append("<tr>")
                        val cols = maxOf(headerCells.size, row.size)
                        for (c in 0 until cols) {
                            val cell = row.getOrElse(c) { "" }
                            val align = aligns.getOrNull(c)
                            append("<td").append(alignAttr(align)).append(">")
                                .append(renderInline(cell, refs, footnotes, usedFootnotes))
                                .append("</td>")
                        }
                        append("</tr>")
                    }
                    append("</tbody>")
                }
                append("</table>\n")
                continue
            }

            // 6. Unordered or Ordered List
            val listMatch = matchListItem(line)
            if (listMatch != null) {
                val (ordered, startNum) = listMatch
                val tag = if (ordered) "ol" else "ul"
                append("<$tag")
                if (ordered && startNum != 1) append(" start=\"$startNum\"")
                append(">\n")
                val baseIndent = line.takeWhile { it == ' ' }.length
                while (i < lines.size) {
                    val itemLine = lines[i]
                    val m = matchListItem(itemLine) ?: break
                    val indent = itemLine.takeWhile { it == ' ' }.length
                    if (indent < baseIndent || (indent == baseIndent && m.first != ordered)) break
                    val itemContent = mutableListOf<String>()
                    var firstText = m.third
                    val taskMatch = TASK_PREFIX.matchEntire(firstText)
                    val isTask = !ordered && taskMatch != null
                    val checked = taskMatch?.groupValues?.get(1)?.equals("x", ignoreCase = true) == true
                    if (isTask) firstText = taskMatch!!.groupValues[2]
                    itemContent += firstText
                    i++
                    while (i < lines.size) {
                        val next = lines[i]
                        if (next.isBlank()) {
                            // Peek if continuation follows
                            val peek = lines.getOrNull(i + 1)
                            if (peek != null && peek.takeWhile { it == ' ' }.length > baseIndent) {
                                itemContent += ""
                                i++
                                continue
                            }
                            break
                        }
                        val nextIndent = next.takeWhile { it == ' ' }.length
                        val nextList = matchListItem(next)
                        if (nextIndent <= baseIndent && nextList != null) break
                        if (nextIndent > baseIndent) {
                            itemContent += next.drop(minOf(nextIndent, baseIndent + 2))
                            i++
                        } else if (!isBlockStart(lines, i)) {
                            itemContent += next.trim()
                            i++
                        } else {
                            break
                        }
                    }
                    if (isTask) {
                        val checkedAttr = if (checked) " checked=\"checked\"" else ""
                        append("<li class=\"task-item\"><input type=\"checkbox\" disabled=\"disabled\"$checkedAttr/> ")
                    } else {
                        append("<li>")
                    }
                    val hasSubBlocks = itemContent.size > 1 && itemContent.drop(1).any {
                        it.isBlank() || matchListItem(it) != null || it.trimStart().startsWith(">") || FENCE_OPEN.matches(it)
                    }
                    if (hasSubBlocks) {
                        append(renderBlocks(itemContent, refs, footnotes, usedFootnotes, headings))
                    } else {
                        append(renderInline(itemContent.joinToString("\n"), refs, footnotes, usedFootnotes))
                    }
                    append("</li>\n")
                }
                append("</$tag>\n")
                continue
            }

            // 7. Indented code block (4 spaces or tab)
            if (line.startsWith("    ") || line.startsWith("\t")) {
                val code = StringBuilder()
                while (i < lines.size && (lines[i].startsWith("    ") || lines[i].startsWith("\t") || lines[i].isBlank())) {
                    val cur = lines[i]
                    val stripped = when {
                        cur.startsWith("    ") -> cur.drop(4)
                        cur.startsWith("\t") -> cur.drop(1)
                        else -> ""
                    }
                    if (code.isNotEmpty()) code.append('\n')
                    code.append(stripped)
                    i++
                }
                append("<pre><code>").append(Xhtml.escape(code.toString().trimEnd())).append("</code></pre>\n")
                continue
            }

            // 8. Paragraph (or Setext heading if next line is === or ---)
            val para = mutableListOf<String>()
            para += line
            i++
            if (i < lines.size && SETEXT_H1.matches(lines[i])) {
                val id = "sec-${headings.size + 1}"
                val rawTitle = para[0].trim()
                headings += HeadingAnchor(id, stripInlineMarkers(rawTitle).ifBlank { rawTitle }, 1)
                append("<h1 id=\"$id\">").append(renderInline(rawTitle, refs, footnotes, usedFootnotes)).append("</h1>\n")
                i++
                continue
            }
            if (i < lines.size && SETEXT_H2.matches(lines[i])) {
                val id = "sec-${headings.size + 1}"
                val rawTitle = para[0].trim()
                headings += HeadingAnchor(id, stripInlineMarkers(rawTitle).ifBlank { rawTitle }, 2)
                append("<h2 id=\"$id\">").append(renderInline(rawTitle, refs, footnotes, usedFootnotes)).append("</h2>\n")
                i++
                continue
            }
            while (i < lines.size && lines[i].isNotBlank() && !isBlockStart(lines, i)) {
                para += lines[i]
                i++
            }
            append("<p>").append(renderParagraphLines(para, refs, footnotes, usedFootnotes)).append("</p>\n")
        }
    }

    private fun renderParagraphLines(
        para: List<String>,
        refs: Map<String, RefDef>,
        footnotes: Map<String, String>,
        usedFootnotes: MutableSet<String>,
    ): String = buildString {
        para.forEachIndexed { idx, raw ->
            val hardBreak = raw.endsWith("  ") || raw.endsWith("\\")
            val cleaned = when {
                raw.endsWith("\\") -> raw.dropLast(1)
                else -> raw.trimEnd()
            }
            append(renderInline(cleaned, refs, footnotes, usedFootnotes))
            if (idx < para.lastIndex) {
                append(if (hardBreak) "<br/>" else " ")
            }
        }
    }

    private fun renderInline(
        text: String,
        refs: Map<String, RefDef>,
        footnotes: Map<String, String>,
        usedFootnotes: MutableSet<String>,
    ): String = buildString {
        var i = 0
        val n = text.length
        while (i < n) {
            val ch = text[i]

            // Backslash escape
            if (ch == '\\' && i + 1 < n && text[i + 1] in ESCAPABLE) {
                append(Xhtml.escape(text[i + 1].toString()))
                i += 2
                continue
            }

            // Inline code span (` or ``)
            if (ch == '`') {
                var ticks = 0
                while (i + ticks < n && text[i + ticks] == '`') ticks++
                val delim = "`".repeat(ticks)
                val close = text.indexOf(delim, i + ticks)
                if (close > 0) {
                    val inner = text.substring(i + ticks, close).let {
                        if (it.length >= 2 && it.startsWith(' ') && it.endsWith(' ') && it.any { c -> c != ' ' }) {
                            it.substring(1, it.length - 1)
                        } else {
                            it
                        }
                    }
                    append("<code>").append(Xhtml.escape(inner)).append("</code>")
                    i = close + ticks
                    continue
                }
            }

            // Image: ![alt](url "title")
            if (ch == '!' && i + 1 < n && text[i + 1] == '[') {
                val parsed = parseBracketLink(text, i + 1, refs)
                if (parsed != null) {
                    append("<img src=\"").append(Xhtml.escape(parsed.url))
                        .append("\" alt=\"").append(Xhtml.escape(parsed.label)).append("\"")
                    parsed.title?.let { append(" title=\"").append(Xhtml.escape(it)).append("\"") }
                    append("/>")
                    i = parsed.endIndex
                    continue
                }
            }

            // Footnote reference: [^id]
            if (ch == '[' && i + 1 < n && text[i + 1] == '^') {
                val close = text.indexOf(']', i + 2)
                if (close > i + 2) {
                    val id = text.substring(i + 2, close)
                    if (id in footnotes) {
                        usedFootnotes += id
                        val num = usedFootnotes.indexOf(id) + 1
                        val safeId = Xhtml.escape(id)
                        append("<sup id=\"fnref-$safeId\"><a href=\"#fn-$safeId\">[$num]</a></sup>")
                        i = close + 1
                        continue
                    }
                }
            }

            // Wikilink: [[target]] or [[target|label]]
            if (ch == '[' && i + 1 < n && text[i + 1] == '[') {
                val close = text.indexOf("]]", i + 2)
                if (close > i + 2) {
                    val content = text.substring(i + 2, close)
                    val label = content.substringAfter('|', content)
                    append("<em>").append(Xhtml.escape(label)).append("</em>")
                    i = close + 2
                    continue
                }
            }

            // Link: [text](url "title") or [text][ref]
            if (ch == '[') {
                val parsed = parseBracketLink(text, i, refs)
                if (parsed != null) {
                    val safeUrl = sanitizeUrl(parsed.url)
                    if (safeUrl != null) {
                        append("<a href=\"").append(Xhtml.escape(safeUrl)).append("\"")
                        parsed.title?.let { append(" title=\"").append(Xhtml.escape(it)).append("\"") }
                        append(">").append(renderInline(parsed.label, refs, footnotes, usedFootnotes)).append("</a>")
                    } else {
                        append(renderInline(parsed.label, refs, footnotes, usedFootnotes))
                    }
                    i = parsed.endIndex
                    continue
                }
            }

            // Autolink: <https://...> or <mailto:...>
            if (ch == '<') {
                val close = text.indexOf('>', i + 1)
                if (close > i + 1) {
                    val inner = text.substring(i + 1, close)
                    if (inner.startsWith("http://") || inner.startsWith("https://") || inner.startsWith("mailto:")) {
                        val safe = Xhtml.escape(inner)
                        append("<a href=\"$safe\">$safe</a>")
                        i = close + 1
                        continue
                    }
                }
            }

            // Strikethrough: ~~text~~
            if (ch == '~' && i + 1 < n && text[i + 1] == '~') {
                val close = text.indexOf("~~", i + 2)
                if (close > i + 2) {
                    append("<del>").append(renderInline(text.substring(i + 2, close), refs, footnotes, usedFootnotes)).append("</del>")
                    i = close + 2
                    continue
                }
            }

            // Bold + italic: ***text*** or ___text___
            if ((ch == '*' || ch == '_') && i + 2 < n && text[i + 1] == ch && text[i + 2] == ch) {
                val delim = "$ch$ch$ch"
                val close = text.indexOf(delim, i + 3)
                if (close > i + 3) {
                    append("<strong><em>")
                        .append(renderInline(text.substring(i + 3, close), refs, footnotes, usedFootnotes))
                        .append("</em></strong>")
                    i = close + 3
                    continue
                }
            }

            // Bold: **text** or __text__
            if ((ch == '*' || ch == '_') && i + 1 < n && text[i + 1] == ch) {
                val delim = "$ch$ch"
                val close = text.indexOf(delim, i + 2)
                if (close > i + 2) {
                    append("<strong>")
                        .append(renderInline(text.substring(i + 2, close), refs, footnotes, usedFootnotes))
                        .append("</strong>")
                    i = close + 2
                    continue
                }
            }

            // Italic: *text* or _text_ (avoid intraword underscores like foo_bar_baz)
            if (ch == '*' || (ch == '_' && (i == 0 || !text[i - 1].isLetterOrDigit()))) {
                val close = findClosingEmphasis(text, i + 1, ch)
                if (close > i + 1) {
                    append("<em>")
                        .append(renderInline(text.substring(i + 1, close), refs, footnotes, usedFootnotes))
                        .append("</em>")
                    i = close + 1
                    continue
                }
            }

            // Plain character
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\n' -> append("<br/>")
                else -> append(ch)
            }
            i++
        }
    }

    private fun findClosingEmphasis(text: String, start: Int, marker: Char): Int {
        if (start >= text.length || text[start].isWhitespace()) return -1
        var i = start
        while (i < text.length) {
            if (text[i] == '\\' && i + 1 < text.length) {
                i += 2
                continue
            }
            if (text[i] == marker && !text[i - 1].isWhitespace()) {
                if (marker == '_' && i + 1 < text.length && text[i + 1].isLetterOrDigit()) {
                    i++
                    continue
                }
                return i
            }
            i++
        }
        return -1
    }

    private data class ParsedLink(val label: String, val url: String, val title: String?, val endIndex: Int)

    private fun parseBracketLink(text: String, openBracket: Int, refs: Map<String, RefDef>): ParsedLink? {
        var depth = 0
        var closeBracket = -1
        var i = openBracket
        while (i < text.length) {
            when (text[i]) {
                '\\' -> i++
                '[' -> depth++
                ']' -> {
                    depth--
                    if (depth == 0) {
                        closeBracket = i
                        break
                    }
                }
            }
            i++
        }
        if (closeBracket < 0) return null
        val label = text.substring(openBracket + 1, closeBracket)
        val next = closeBracket + 1
        if (next < text.length && text[next] == '(') {
            var pDepth = 0
            var closeParen = -1
            var j = next
            while (j < text.length) {
                when (text[j]) {
                    '\\' -> j++
                    '(' -> pDepth++
                    ')' -> {
                        pDepth--
                        if (pDepth == 0) {
                            closeParen = j
                            break
                        }
                    }
                }
                j++
            }
            if (closeParen < 0) return null
            val destRaw = text.substring(next + 1, closeParen).trim()
            val (url, title) = splitUrlAndTitle(destRaw)
            if (url.isEmpty()) return null
            return ParsedLink(label, url, title, closeParen + 1)
        }
        // Reference-style link: [label][ref] or [label][]
        if (next < text.length && text[next] == '[') {
            val closeRef = text.indexOf(']', next + 1)
            if (closeRef > next) {
                val refKey = text.substring(next + 1, closeRef).ifBlank { label }.trim().lowercase()
                val def = refs[refKey] ?: return null
                return ParsedLink(label, def.url, def.title, closeRef + 1)
            }
        }
        // Shortcut reference link: [label]
        val def = refs[label.trim().lowercase()] ?: return null
        return ParsedLink(label, def.url, def.title, closeBracket + 1)
    }

    private fun splitUrlAndTitle(raw: String): Pair<String, String?> {
        if (raw.startsWith("<")) {
            val end = raw.indexOf('>')
            if (end > 0) {
                val url = raw.substring(1, end)
                val rest = raw.substring(end + 1).trim()
                val title = rest.takeIf { it.length >= 2 && (it.startsWith('"') || it.startsWith('\'')) }
                    ?.let { it.substring(1, it.length - 1) }
                return url to title
            }
        }
        val space = raw.indexOfFirst { it.isWhitespace() }
        if (space < 0) return raw to null
        val url = raw.substring(0, space)
        val rest = raw.substring(space + 1).trim()
        val title = rest.takeIf { it.length >= 2 && (it.startsWith('"') || it.startsWith('\'')) }
            ?.let { it.substring(1, it.length - 1) }
        return url to title
    }

    private fun isBlockStart(lines: List<String>, index: Int): Boolean {
        val line = lines[index]
        return FENCE_OPEN.matches(line) ||
            ATX_HEADING.matches(line) ||
            HR_LINE.matches(line) ||
            line.trimStart().startsWith(">") ||
            matchListItem(line) != null ||
            (index + 1 < lines.size && line.contains('|') && TABLE_SEP.matches(lines[index + 1].trim()))
    }

    private fun isFenceClose(line: String, ch: Char, minLen: Int): Boolean {
        val trimmed = line.trim()
        return trimmed.length >= minLen && trimmed.all { it == ch }
    }

    private fun matchListItem(line: String): Triple<Boolean, Int, String>? {
        val u = UL_ITEM.matchEntire(line)
        if (u != null) return Triple(false, 1, u.groupValues[1])
        val o = OL_ITEM.matchEntire(line)
        if (o != null) return Triple(true, o.groupValues[1].toIntOrNull() ?: 1, o.groupValues[2])
        return null
    }

    private fun splitTableRow(line: String): List<String> {
        val trimmed = line.trim().removePrefix("|").removeSuffix("|")
        return trimmed.split(Regex("(?<!\\\\)\\|")).map { it.trim().replace("\\|", "|") }
    }

    private fun parseTableAligns(line: String): List<String?> = splitTableRow(line).map { cell ->
        val c = cell.trim()
        when {
            c.startsWith(':') && c.endsWith(':') -> "center"
            c.endsWith(':') -> "right"
            c.startsWith(':') -> "left"
            else -> null
        }
    }

    private fun alignAttr(align: String?): String = if (align != null) " style=\"text-align:$align\"" else ""

    private fun sanitizeUrl(url: String): String? {
        val trimmed = url.trim()
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("vbscript:") || lower.startsWith("data:text/html")) {
            return null
        }
        return trimmed
    }

    private fun stripInlineMarkers(s: String): String = s
        .replace(Regex("!\\[([^\\]]*)]\\([^)]*\\)"), "$1")
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("[*_`~]"), "")
        .trim()

    private const val ESCAPABLE = "\\`*_{}[]()#+-.!|~"
    private val FENCE_OPEN = Regex("^\\s{0,3}(`{3,}|~{3,})([^`]*)$")
    private val ATX_HEADING = Regex("^\\s{0,3}(#{1,6})\\s+(.+)$")
    private val HR_LINE = Regex("^\\s{0,3}([-*_])(?:\\s*\\1){2,}\\s*$")
    private val SETEXT_H1 = Regex("^\\s{0,3}=+\\s*$")
    private val SETEXT_H2 = Regex("^\\s{0,3}-+\\s*$")
    private val UL_ITEM = Regex("^\\s*[-*+]\\s+(.*)$")
    private val OL_ITEM = Regex("^\\s*(\\d+)[.)]\\s+(.*)$")
    private val TASK_PREFIX = Regex("^\\[([ xX])]\\s+(.*)$")
    private val TABLE_SEP = Regex("^\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)*\\|?$")
    private val REF_DEF = Regex("^\\s{0,3}\\[([^\\]]+)]:\\s*(\\S+)(?:\\s+(?:\"([^\"]*)\"|'([^']*)'))?\\s*$")
    private val FOOTNOTE_DEF = Regex("^\\s{0,3}\\[\\^([^\\]]+)]:\\s*(.*)$")
}
