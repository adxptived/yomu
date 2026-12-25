package app.yomu.data.book

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/**
 * Pure-JVM RTF 1.x converter to the internal EPUB model.
 * Supports codepages (`\ansicpg`, including Cyrillic CP1251), `\uN` Unicode escapes with `\uc`,
 * inline formatting (`\b`, `\i`, `\ul`, `\strike`), headings by font size, and `\info` metadata.
 */
object RtfConverter {
    private const val SPLIT_SIZE = 40_000
    private const val HEADING_HALF_POINTS = 32 // 16pt+

    private data class State(
        var bold: Boolean = false,
        var italic: Boolean = false,
        var underline: Boolean = false,
        var strike: Boolean = false,
        var fontSize: Int = 24, // half-points (12pt)
        var uc: Int = 1,
        var skip: Boolean = false,
        var infoField: String? = null,
    )

    private data class Span(
        val text: String,
        val bold: Boolean,
        val italic: Boolean,
        val underline: Boolean,
        val strike: Boolean,
        val fontSize: Int,
    )

    fun convert(bytes: ByteArray, fileName: String): Converted {
        val raw = String(bytes, Charsets.ISO_8859_1)
        val fallbackTitle = fileName.substringBeforeLast('.').replace('_', ' ').trim().ifBlank { fileName }
        val parsed = parse(raw)
        val title = parsed.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val authors = listOfNotNull(parsed.author?.takeIf { it.isNotBlank() })
        val fullText = parsed.paragraphs.joinToString("\n") { p -> p.joinToString("") { it.text } }
        val meta = EpubMeta(
            title = title,
            authors = authors,
            language = TxtConverter.guessLanguage(fullText),
            description = parsed.subject?.takeIf { it.isNotBlank() },
        )
        val builder = EpubBuilder(meta)

        val blocks = mutableListOf<Pair<String, Boolean>>() // (html, isHeading)
        val headingTitles = mutableListOf<Pair<String, String>>() // (id, title)
        var secCounter = 0

        for (para in parsed.paragraphs) {
            val plain = para.joinToString("") { it.text }.trim()
            if (plain.isEmpty()) continue
            val maxFs = para.maxOfOrNull { it.fontSize } ?: 24
            val isHeading = maxFs >= HEADING_HALF_POINTS && plain.length <= 160
            if (isHeading) {
                secCounter++
                val id = "sec-$secCounter"
                val tag = if (maxFs >= 40) "h1" else "h2"
                headingTitles += id to plain
                blocks += "<$tag id=\"$id\">${Xhtml.escape(plain)}</$tag>" to true
            } else {
                val html = buildString {
                    append("<p>")
                    para.forEach { span ->
                        var content = Xhtml.escape(span.text).replace("\n", "<br/>")
                        if (span.bold) content = "<strong>$content</strong>"
                        if (span.italic) content = "<em>$content</em>"
                        if (span.underline) content = "<u>$content</u>"
                        if (span.strike) content = "<s>$content</s>"
                        append(content)
                    }
                    append("</p>")
                }
                blocks += html to false
            }
        }

        if (blocks.isEmpty()) {
            builder.addChapter(title, "<p></p>", alreadyXhtml = true)
            return Converted(builder, null)
        }

        val totalLen = fullText.length
        if (totalLen > SPLIT_SIZE && headingTitles.isEmpty()) {
            var part = StringBuilder()
            var partIdx = 1
            blocks.forEach { (html, _) ->
                part.append(html)
                if (part.length > SPLIT_SIZE) {
                    builder.addChapter("$partIdx", part.toString(), alreadyXhtml = true)
                    part = StringBuilder()
                    partIdx++
                }
            }
            if (part.isNotEmpty()) builder.addChapter("$partIdx", part.toString(), alreadyXhtml = true)
        } else {
            val body = blocks.joinToString("\n") { it.first }
            val href = builder.addChapter(title, body, alreadyXhtml = true)
            headingTitles.forEach { (id, hTitle) ->
                builder.addTocEntry(hTitle, href, id, level = 0)
            }
        }
        return Converted(builder, null)
    }

    private data class ParsedRtf(
        val paragraphs: List<List<Span>>,
        val title: String?,
        val author: String?,
        val subject: String?,
    )

    private fun parse(input: String): ParsedRtf {
        val stack = ArrayDeque<State>()
        var state = State()
        var charset: Charset = Charset.forName("windows-1252")
        var explicitCodePage = false
        val paragraphs = mutableListOf<MutableList<Span>>()
        var currentPara = mutableListOf<Span>()
        val textBuf = StringBuilder()
        val hexBuf = ByteArrayOutputStream()
        val infoMap = HashMap<String, StringBuilder>()
        var inInfoGroup = false
        var infoDepth = -1

        fun flushHex() {
            if (hexBuf.size() == 0) return
            val decoded = String(hexBuf.toByteArray(), charset)
            hexBuf.reset()
            if (state.infoField != null) {
                infoMap.getOrPut(state.infoField!!) { StringBuilder() }.append(decoded)
            } else if (!state.skip) {
                textBuf.append(decoded)
            }
        }

        fun flushText() {
            flushHex()
            if (textBuf.isEmpty()) return
            val str = textBuf.toString()
            textBuf.clear()
            if (!state.skip) {
                currentPara += Span(str, state.bold, state.italic, state.underline, state.strike, state.fontSize)
            }
        }

        fun flushParagraph() {
            flushText()
            if (currentPara.isNotEmpty()) {
                paragraphs += currentPara
                currentPara = mutableListOf()
            }
        }

        fun appendChar(ch: Char) {
            flushHex()
            if (state.infoField != null) {
                infoMap.getOrPut(state.infoField!!) { StringBuilder() }.append(ch)
            } else if (!state.skip) {
                textBuf.append(ch)
            }
        }

        var i = 0
        val n = input.length
        while (i < n) {
            val c = input[i]
            when (c) {
                '{' -> {
                    flushText()
                    stack.addLast(state.copy())
                    i++
                }
                '}' -> {
                    flushText()
                    if (inInfoGroup && stack.size <= infoDepth) {
                        inInfoGroup = false
                        infoDepth = -1
                    }
                    state = if (stack.isNotEmpty()) stack.removeLast() else State()
                    i++
                }
                '\r', '\n' -> {
                    i++
                }
                '\\' -> {
                    i++
                    if (i >= n) break
                    val next = input[i]
                    when {
                        next == '\\' || next == '{' || next == '}' -> {
                            appendChar(next)
                            i++
                        }
                        next == '~' -> {
                            appendChar('\u00A0')
                            i++
                        }
                        next == '_' -> {
                            appendChar('\u2011')
                            i++
                        }
                        next == '-' -> {
                            i++ // optional hyphen
                        }
                        next == '*' -> {
                            flushText()
                            state.skip = true
                            i++
                        }
                        next == '\r' || next == '\n' -> {
                            flushParagraph()
                            i++
                        }
                        next == '\'' -> {
                            if (i + 2 < n) {
                                val hex = input.substring(i + 1, i + 3).toIntOrNull(16)
                                if (hex != null) hexBuf.write(hex)
                                i += 3
                            } else {
                                i++
                            }
                        }
                        next.isLetter() -> {
                            val wordStart = i
                            while (i < n && input[i].isLetter()) i++
                            val word = input.substring(wordStart, i)
                            val paramStart = i
                            if (i < n && (input[i] == '-' || input[i].isDigit())) {
                                if (input[i] == '-') i++
                                while (i < n && input[i].isDigit()) i++
                            }
                            val param = if (i > paramStart) input.substring(paramStart, i).toIntOrNull() else null
                            if (i < n && input[i] == ' ') i++ // delimiter space

                            when (word) {
                                "ansicpg" -> param?.let {
                                    charset = charsetForCodePage(it)
                                    explicitCodePage = true
                                }
                                "fcharset" -> if (!explicitCodePage && param != null) {
                                    charsetForFontCharset(param)?.let { charset = it }
                                }
                                "mac" -> charset = runCatching { Charset.forName("x-MacRoman") }.getOrDefault(charset)
                                "pc" -> charset = runCatching { Charset.forName("IBM437") }.getOrDefault(charset)
                                "pca" -> charset = runCatching { Charset.forName("IBM850") }.getOrDefault(charset)
                                "uc" -> state.uc = (param ?: 1).coerceAtLeast(0)
                                "u" -> {
                                    flushHex()
                                    if (param != null) {
                                        val codePoint = if (param < 0) param + 65536 else param
                                        appendChar(codePoint.toChar())
                                    }
                                    // Skip `uc` fallback characters
                                    var skipped = 0
                                    while (skipped < state.uc && i < n) {
                                        if (input[i] == '\\' && i + 1 < n && input[i + 1] == '\'' && i + 3 < n) {
                                            i += 4
                                            skipped++
                                        } else if (input[i] == '{' || input[i] == '}') {
                                            break
                                        } else {
                                            i++
                                            skipped++
                                        }
                                    }
                                }
                                "info" -> {
                                    flushText()
                                    inInfoGroup = true
                                    infoDepth = stack.size
                                    state.skip = true
                                }
                                "title", "author", "subject" -> if (inInfoGroup) {
                                    flushText()
                                    state.infoField = word
                                    state.skip = false
                                }
                                "b" -> {
                                    flushText()
                                    state.bold = param != 0
                                }
                                "i" -> {
                                    flushText()
                                    state.italic = param != 0
                                }
                                "ul" -> {
                                    flushText()
                                    state.underline = param != 0
                                }
                                "ulnone" -> {
                                    flushText()
                                    state.underline = false
                                }
                                "strike" -> {
                                    flushText()
                                    state.strike = param != 0
                                }
                                "plain" -> {
                                    flushText()
                                    state.bold = false
                                    state.italic = false
                                    state.underline = false
                                    state.strike = false
                                    state.fontSize = 24
                                }
                                "fs" -> {
                                    flushText()
                                    if (param != null && param > 0) state.fontSize = param
                                }
                                "par", "sect", "page" -> if (!state.skip) flushParagraph()
                                "line" -> appendChar('\n')
                                "tab" -> appendChar('\t')
                                "emdash" -> appendChar('—')
                                "endash" -> appendChar('–')
                                "lquote" -> appendChar('‘')
                                "rquote" -> appendChar('’')
                                "ldblquote" -> appendChar('“')
                                "rdblquote" -> appendChar('”')
                                "bullet" -> appendChar('•')
                                in SKIP_DESTINATIONS -> {
                                    flushText()
                                    state.skip = true
                                }
                            }
                        }
                        else -> i++
                    }
                }
                else -> {
                    appendChar(c)
                    i++
                }
            }
        }
        flushParagraph()
        return ParsedRtf(
            paragraphs = paragraphs,
            title = infoMap["title"]?.toString()?.trim(),
            author = infoMap["author"]?.toString()?.trim(),
            subject = infoMap["subject"]?.toString()?.trim(),
        )
    }

    private fun charsetForFontCharset(fcharset: Int): Charset? = when (fcharset) {
        204 -> Charset.forName("windows-1251")
        238 -> Charset.forName("windows-1250")
        161 -> Charset.forName("windows-1253")
        162 -> Charset.forName("windows-1254")
        177 -> Charset.forName("windows-1255")
        178 -> Charset.forName("windows-1256")
        186 -> Charset.forName("windows-1257")
        163 -> Charset.forName("windows-1258")
        else -> null
    }

    private fun charsetForCodePage(cp: Int): Charset = when (cp) {
        65001 -> Charsets.UTF_8
        1250 -> Charset.forName("windows-1250")
        1251 -> Charset.forName("windows-1251")
        1252 -> Charset.forName("windows-1252")
        1253 -> Charset.forName("windows-1253")
        1254 -> Charset.forName("windows-1254")
        1255 -> Charset.forName("windows-1255")
        1256 -> Charset.forName("windows-1256")
        1257 -> Charset.forName("windows-1257")
        1258 -> Charset.forName("windows-1258")
        932 -> runCatching { Charset.forName("Shift_JIS") }.getOrDefault(Charsets.UTF_8)
        936 -> runCatching { Charset.forName("GBK") }.getOrDefault(Charsets.UTF_8)
        949 -> runCatching { Charset.forName("EUC-KR") }.getOrDefault(Charsets.UTF_8)
        950 -> runCatching { Charset.forName("Big5") }.getOrDefault(Charsets.UTF_8)
        else -> runCatching { Charset.forName("windows-$cp") }.getOrDefault(Charset.forName("windows-1252"))
    }

    private val SKIP_DESTINATIONS = setOf(
        "fonttbl", "colortbl", "stylesheet", "pict", "object", "objdata", "objclass",
        "header", "headerl", "headerr", "headerf", "footer", "footerl", "footerr", "footerf",
        "fldinst", "listtable", "listoverridetable", "revtbl", "rsidtbl", "generator",
        "mmathPr", "themedata", "colorschememapping", "latentstyles", "datastore", "xmlnstbl",
        "bkmkstart", "bkmkend", "xe", "tc", "rxe", "tcn",
    )
}
