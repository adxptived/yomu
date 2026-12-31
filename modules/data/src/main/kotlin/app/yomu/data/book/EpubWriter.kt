package app.yomu.data.book

import app.yomu.data.importing.publishFile
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Entities
import java.io.File
import java.io.OutputStream
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object Xhtml {
    fun escape(s: String): String {
        var first = -1
        for (i in s.indices) {
            when (s[i]) {
                '&', '<', '>', '"' -> {
                    first = i
                    break
                }
            }
        }
        if (first < 0) return s
        val sb = StringBuilder(s.length + 16)
        sb.append(s, 0, first)
        for (i in first until s.length) {
            when (val ch = s[i]) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** Converts an HTML fragment into well formed XHTML. */
    fun fromFragment(html: String): String {
        val doc = Jsoup.parseBodyFragment(html)
        configure(doc)
        return doc.body().html()
    }

    fun configure(doc: Document): Document {
        doc.outputSettings()
            .syntax(Document.OutputSettings.Syntax.xml)
            .escapeMode(Entities.EscapeMode.xhtml)
            .charset(Charsets.UTF_8)
            .prettyPrint(false)
        return doc
    }

    fun page(title: String, body: String, lang: String?, css: String = "../styles.css", bodyClass: String? = null): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<!DOCTYPE html>\n")
        append("<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\"")
        if (!lang.isNullOrBlank()) append(" lang=\"${escape(lang)}\" xml:lang=\"${escape(lang)}\"")
        append(">\n<head><meta charset=\"utf-8\"/><title>").append(escape(title)).append("</title>")
        if (css.isNotBlank()) append("<link rel=\"stylesheet\" type=\"text/css\" href=\"").append(css).append("\"/>")
        append("</head>\n<body")
        if (bodyClass != null) append(" class=\"$bodyClass\"")
        append(">\n").append(body).append("\n</body>\n</html>\n")
    }
}

/** Builds an EPUB 3 publication (with an NCX for EPUB 2 readers). Used by converters, the editor and bilingual export. */
class EpubBuilder(var meta: EpubMeta) {
    data class Chapter(val title: String, val href: String, val xhtml: String, val level: Int)
    /** A contents entry; [anchor] points inside a chapter (a heading of one continuous document). */
    data class TocEntry(val title: String, val href: String, val anchor: String? = null, val level: Int = 0)
    data class Resource(val href: String, val mediaType: String, val bytes: ByteArray, val file: File? = null)

    val chapters = mutableListOf<Chapter>()
    /** An explicit table of contents; empty means "one entry per chapter". */
    val toc = mutableListOf<TocEntry>()
    val resources = mutableListOf<Resource>()
    var css: String = DEFAULT_CSS
    var coverHref: String? = null
    var rtl: Boolean = false

    fun addTocEntry(title: String, href: String, anchor: String? = null, level: Int = 0) {
        toc += TocEntry(title, href, anchor, level)
    }

    /** Adds a chapter whose body is an HTML fragment. Returns its href relative to the OPF. */
    fun addChapter(title: String, bodyHtml: String, level: Int = 0, alreadyXhtml: Boolean = false): String {
        val href = "text/ch%04d.xhtml".format(chapters.size + 1)
        val body = if (alreadyXhtml) bodyHtml else Xhtml.fromFragment(bodyHtml)
        chapters += Chapter(title, href, Xhtml.page(title, body, meta.language), level)
        return href
    }

    fun addRawChapter(title: String, href: String, xhtml: String, level: Int = 0) {
        chapters += Chapter(title, href, xhtml, level)
    }

    fun addResource(name: String, mediaType: String, bytes: ByteArray): String =
        registerResource(name, mediaType, bytes, null)

    /** The caller keeps this file available until write finishes. */
    fun addFileResource(name: String, mediaType: String, file: File): String =
        registerResource(name, mediaType, ByteArray(0), file)

    private fun registerResource(name: String, mediaType: String, bytes: ByteArray, file: File?): String {
        val folder = if (mediaType.startsWith("image/")) "images" else if (mediaType.contains("font")) "fonts" else "misc"
        var href = "$folder/" + name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (resources.any { it.href == href }) href = "$folder/${resources.size}_" + href.substringAfterLast('/')
        resources += Resource(href, mediaType, bytes, file)
        return href
    }

    fun write(out: OutputStream, compressionLevel: Int = Deflater.DEFAULT_COMPRESSION) {
        val id = meta.identifier ?: "urn:uuid:${UUID.randomUUID()}"
        ZipOutputStream(out).use { zip ->
            zip.setLevel(compressionLevel)
            writeMimetype(zip)
            zip.text("META-INF/container.xml", CONTAINER_XML)
            zip.text("OEBPS/styles.css", css)
            chapters.forEach { zip.text("OEBPS/${it.href}", it.xhtml) }
            resources.forEach { res ->
                if (res.file != null) {
                    zip.setLevel(Deflater.NO_COMPRESSION)
                    zip.putNextEntry(ZipEntry("OEBPS/${res.href}"))
                    res.file.inputStream().use { it.copyTo(zip, 64 * 1024) }
                    zip.closeEntry()
                    zip.setLevel(compressionLevel)
                } else if (res.mediaType in PRECOMPRESSED_MIME_TYPES) zip.stored("OEBPS/${res.href}", res.bytes)
                else zip.bytes("OEBPS/${res.href}", res.bytes)
            }
            zip.text("OEBPS/nav.xhtml", nav())
            zip.text("OEBPS/toc.ncx", ncx(id))
            zip.text("OEBPS/content.opf", opf(id))
        }
    }

    fun writeTo(file: File, compressionLevel: Int = Deflater.DEFAULT_COMPRESSION) {
        publishFile(file) { tmp ->
            tmp.outputStream().buffered().use { write(it, compressionLevel) }
        }
    }

    private fun opf(id: String): String = buildString {
        val e = Xhtml::escape
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        append("<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"bookid\">\n")
        append("<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:opf=\"http://www.idpf.org/2007/opf\">\n")
        append("<dc:identifier id=\"bookid\">${e(id)}</dc:identifier>\n")
        append("<dc:title>${e(meta.title.ifBlank { "Untitled" })}</dc:title>\n")
        meta.authors.forEach { append("<dc:creator>${e(it)}</dc:creator>\n") }
        append("<dc:language>${e(meta.language ?: "und")}</dc:language>\n")
        meta.description?.let { append("<dc:description>${e(it)}</dc:description>\n") }
        meta.publisher?.let { append("<dc:publisher>${e(it)}</dc:publisher>\n") }
        meta.date?.let { append("<dc:date>${e(it)}</dc:date>\n") }
        meta.subjects.forEach { append("<dc:subject>${e(it)}</dc:subject>\n") }
        meta.series?.let {
            append("<meta name=\"calibre:series\" content=\"${e(it)}\"/>\n")
            append("<meta property=\"belongs-to-collection\" id=\"series\">${e(it)}</meta>\n")
            meta.seriesIndex?.let { i ->
                append("<meta name=\"calibre:series_index\" content=\"$i\"/>\n")
                append("<meta refines=\"#series\" property=\"group-position\">$i</meta>\n")
            }
        }
        coverHref?.let { append("<meta name=\"cover\" content=\"${itemId(it)}\"/>\n") }
        append("<meta property=\"dcterms:modified\">${java.time.Instant.now().toString().substringBefore('.') + "Z"}</meta>\n")
        append("</metadata>\n<manifest>\n")
        append("<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>\n")
        append("<item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>\n")
        append("<item id=\"css\" href=\"styles.css\" media-type=\"text/css\"/>\n")
        chapters.forEach { append("<item id=\"${itemId(it.href)}\" href=\"${e(it.href)}\" media-type=\"application/xhtml+xml\"/>\n") }
        resources.forEach {
            val props = if (it.href == coverHref) " properties=\"cover-image\"" else ""
            append("<item id=\"${itemId(it.href)}\" href=\"${e(it.href)}\" media-type=\"${it.mediaType}\"$props/>\n")
        }
        append("</manifest>\n<spine toc=\"ncx\"${if (rtl) " page-progression-direction=\"rtl\"" else ""}>\n")
        chapters.forEach { append("<itemref idref=\"${itemId(it.href)}\"/>\n") }
        append("</spine>\n</package>\n")
    }

    /** The entries written into the nav and the NCX: an explicit outline, or one entry per chapter. */
    private fun entries(): List<TocEntry> =
        toc.ifEmpty { chapters.map { TocEntry(it.title, it.href, level = it.level) } }

    private fun TocEntry.target(): String = href + (anchor?.let { "#$it" } ?: "")

    private fun nav(): String {
        val entries = entries()
        val body = buildString {
            append("<nav epub:type=\"toc\" id=\"toc\"><h1>${Xhtml.escape(meta.title)}</h1><ol>")
            var depth = 0
            entries.forEachIndexed { i, c ->
                val level = c.level.coerceIn(0, depth + 1)
                when {
                    i == 0 -> Unit
                    level > depth -> append("<ol>")
                    else -> {
                        append("</li>")
                        repeat(depth - level) { append("</ol></li>") }
                    }
                }
                depth = level
                append("<li><a href=\"${Xhtml.escape(c.target())}\">${Xhtml.escape(c.title)}</a>")
            }
            if (entries.isNotEmpty()) {
                append("</li>")
                repeat(depth) { append("</ol></li>") }
            }
            append("</ol></nav>")
        }
        return Xhtml.page(meta.title, body, meta.language, css = "styles.css")
    }

    private fun ncx(id: String): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\">\n")
        append("<head><meta name=\"dtb:uid\" content=\"${Xhtml.escape(id)}\"/></head>\n")
        append("<docTitle><text>${Xhtml.escape(meta.title)}</text></docTitle>\n<navMap>\n")
        entries().forEachIndexed { i, c ->
            append("<navPoint id=\"np$i\" playOrder=\"${i + 1}\"><navLabel><text>${Xhtml.escape(c.title)}</text></navLabel>")
            append("<content src=\"${Xhtml.escape(c.target())}\"/></navPoint>\n")
        }
        append("</navMap>\n</ncx>\n")
    }

    companion object {
        fun itemId(href: String) = "i_" + href.replace(Regex("[^A-Za-z0-9]"), "_")

        const val CONTAINER_XML = "<?xml version=\"1.0\"?>\n<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">\n" +
            "<rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>\n</container>\n"

        val DEFAULT_CSS = """
            body { margin: 0; padding: 0; line-height: 1.5; }
            h1, h2, h3, h4 { text-align: center; line-height: 1.25; }
            p { margin: 0 0 0.4em 0; text-indent: 1.2em; }
            p.v { text-indent: 0; margin-left: 2em; }
            .poem, .stanza { margin: 0.8em 0; }
            blockquote, .epigraph, .cite { margin: 1em 2em; font-style: italic; }
            .subtitle { text-align: center; font-weight: bold; text-indent: 0; }
            img { max-width: 100%; height: auto; }
            .center { text-align: center; text-indent: 0; }
            aside { font-size: 0.9em; }
            p.yomu-tr { opacity: 0.75; font-style: italic; }
            table { border-collapse: collapse; }
            td, th { border: 1px solid #8888; padding: 0.2em 0.4em; }
        """.trimIndent()

        fun writeMimetype(zip: ZipOutputStream) {
            val bytes = "application/epub+zip".toByteArray()
            val entry = ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = bytes.size.toLong()
                compressedSize = bytes.size.toLong()
                crc = CRC32().also { it.update(bytes) }.value
            }
            zip.putNextEntry(entry)
            zip.write(bytes)
            zip.closeEntry()
        }

        private val PRECOMPRESSED_MIME_TYPES = setOf(
            "image/jpeg", "image/jpg", "image/png", "image/webp", "image/gif", "image/avif", "font/woff2",
        )

        private fun ZipOutputStream.text(name: String, text: String) = bytes(name, text.toByteArray())

        private fun ZipOutputStream.bytes(name: String, bytes: ByteArray) {
            putNextEntry(ZipEntry(name))
            write(bytes)
            closeEntry()
        }

        private fun ZipOutputStream.stored(name: String, bytes: ByteArray) {
            val entry = ZipEntry(name).apply {
                method = ZipEntry.STORED
                size = bytes.size.toLong()
                compressedSize = bytes.size.toLong()
                crc = CRC32().also { it.update(bytes) }.value
            }
            putNextEntry(entry)
            write(bytes)
            closeEntry()
        }

        /** Re-packs an extracted EPUB directory (editor working copy) into [out]; mimetype is stored first. */
        fun zipDirectory(dir: File, out: File) {
            require(dir.isDirectory) { "Missing EPUB working directory" }
            publishFile(out) { tmp ->
                ZipOutputStream(tmp.outputStream().buffered()).use { zip ->
                    writeMimetype(zip)
                    dir.walkTopDown().filter { it.isFile && it.absoluteFile != tmp && it.absoluteFile != out.absoluteFile }.forEach { f ->
                        val name = f.relativeTo(dir).path.replace('\\', '/')
                        if (name == "mimetype") return@forEach
                        zip.putNextEntry(ZipEntry(name))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
        }
    }
}
