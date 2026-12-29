package app.yomu.data.book

import app.yomu.data.download.DownloadRepository
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Path

class NewFormatsConverterTest {
    @Test
    fun `markdown frontmatter, gfm features and epub round trip`(@TempDir dir: Path) {
        val md = """
            ---
            title: "My Notes"
            authors:
              - Alice
              - Bob
            lang: en
            tags: [kotlin, markdown]
            description: Sample document
            ---

            # Intro

            Hello **bold**, *italic*, ~~strike~~, and `code`.
            See [Yomu][y] and footnote[^1].

            ## Details

            - [x] Done task
            - [ ] Open task

            | Name | Score |
            | :--- | ---: |
            | One | 10 |

            > A quoted line

            ```kotlin
            val x = 1 < 2
            ```

            [y]: https://example.org "Home"
            [^1]: Footnote body.
        """.trimIndent()

        val conv = MarkdownConverter.convert(md.toByteArray(), "notes.md")
        assertEquals("My Notes", conv.builder.meta.title)
        assertEquals(listOf("Alice", "Bob"), conv.builder.meta.authors)
        assertEquals("en", conv.builder.meta.language)
        assertEquals(listOf("kotlin", "markdown"), conv.builder.meta.subjects)
        assertEquals("Sample document", conv.builder.meta.description)
        assertEquals(listOf("Intro", "Details"), conv.builder.toc.map { it.title })

        val xhtml = conv.builder.chapters.single().xhtml
        assertTrue(xhtml.contains("<strong>bold</strong>"), xhtml)
        assertTrue(xhtml.contains("<em>italic</em>"), xhtml)
        assertTrue(xhtml.contains("<del>strike</del>"), xhtml)
        assertTrue(xhtml.contains("<code>code</code>"), xhtml)
        assertTrue(xhtml.contains("href=\"https://example.org\""), xhtml)
        assertTrue(xhtml.contains("<table>"), xhtml)
        assertTrue(xhtml.contains("text-align:right"), xhtml)
        assertTrue(xhtml.contains("type=\"checkbox\"") && xhtml.contains("checked="), xhtml)
        assertTrue(xhtml.contains("<blockquote>"), xhtml)
        assertTrue(xhtml.contains("class=\"language-kotlin\""), xhtml)
        assertTrue(xhtml.contains("val x = 1 &lt; 2"), xhtml)
        assertTrue(xhtml.contains("Footnote body."), xhtml)

        // Verify dangerous URL schemes are stripped while keeping label text.
        val xssHtml = MarkdownConverter.toHtml("[Click](javascript:alert(1))")
        assertTrue(!xssHtml.contains("javascript:") && xssHtml.contains("Click"), xssHtml)

        // Verify valid EPUB can be written and parsed back.
        val epubFile = File(dir.toFile(), "out.epub")
        conv.builder.writeTo(epubFile)
        ZipContainer.open(epubFile).use { zip ->
            val pkg = EpubParser.parse(zip)
            assertEquals("My Notes", pkg.meta.title)
            assertEquals(1, pkg.spine.size)
        }
    }

    @Test
    fun `rtf decodes cyrillic codepage, unicode escapes, formatting and metadata`() {
        // \ansicpg1251: \'cf\'f0\'e8\'e2\'e5\'f2 == "Привет" in windows-1251
        val rtf = """
            {\rtf1\ansi\ansicpg1251
            {\info{\title Test RTF}{\author Ivan}}
            {\fonttbl{\f0 Arial;}}
            {\fs36 Heading\par}
            {\b \'cf\'f0\'e8\'e2\'e5\'f2}, {\i \u1084?\u1080?\u1088?}!\par
            }
        """.trimIndent()

        val conv = RtfConverter.convert(rtf.toByteArray(Charsets.ISO_8859_1), "sample.rtf")
        assertEquals("Test RTF", conv.builder.meta.title)
        assertEquals(listOf("Ivan"), conv.builder.meta.authors)
        val xhtml = conv.builder.chapters.single().xhtml
        assertTrue(xhtml.contains("<h2 id=\"sec-1\">Heading</h2>"), xhtml)
        assertTrue(xhtml.contains("<strong>Привет</strong>"), xhtml)
        assertTrue(xhtml.contains("<em>мир</em>"), xhtml)

        // Legacy Cyrillic RTF without \ansicpg, using \fcharset204 in fonttbl.
        val legacyRtf = """{\rtf1\ansi{\fonttbl{\f0\fcharset204 Times New Roman;}}\'cf\'f0\'e8\'e2\'e5\'f2\par}"""
        val legacyConv = RtfConverter.convert(legacyRtf.toByteArray(Charsets.ISO_8859_1), "legacy.rtf")
        assertTrue(legacyConv.builder.chapters.single().xhtml.contains("Привет"), legacyConv.builder.chapters.single().xhtml)
    }

    @Test
    fun `odt extracts metadata, headings, styles, lists and embedded images`() {
        val metaXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-meta xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                xmlns:dc="http://purl.org/dc/elements/1.1/">
              <office:meta>
                <dc:title>ODT Sample</dc:title>
                <dc:creator>Jane Doe</dc:creator>
                <dc:language>en</dc:language>
              </office:meta>
            </office:document-meta>
        """.trimIndent()
        val contentXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
                xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
                xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"
                xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
                xmlns:xlink="http://www.w3.org/1999/xlink">
              <office:automatic-styles>
                <style:style style:name="T1" style:family="text">
                  <style:text-properties fo:font-weight="bold"/>
                </style:style>
              </office:automatic-styles>
              <office:body>
                <office:text>
                  <text:h text:outline-level="1">Chapter One</text:h>
                  <text:p>Hello <text:span text:style-name="T1">world</text:span>!</text:p>
                  <text:p><draw:frame><draw:image xlink:href="Pictures/pic.png"/></draw:frame></text:p>
                </office:text>
              </office:body>
            </office:document-content>
        """.trimIndent()

        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)
        val container = InMemoryContainer(
            mapOf(
                "meta.xml" to metaXml.toByteArray(),
                "content.xml" to contentXml.toByteArray(),
                "Pictures/pic.png" to fakePng,
            ),
        )
        val conv = OdtConverter.convert(container, "fallback.odt")
        assertEquals("ODT Sample", conv.builder.meta.title)
        assertEquals(listOf("Jane Doe"), conv.builder.meta.authors)
        assertEquals(listOf("Chapter One"), conv.builder.toc.map { it.title })
        val xhtml = conv.builder.chapters.single().xhtml
        assertTrue(xhtml.contains("<strong>world</strong>"), xhtml)
        assertTrue(xhtml.contains("<img src=\"../images/pic.png\""), xhtml)
        assertEquals(1, conv.builder.resources.size)
    }

    @Test
    fun `tar container reads cbt entries`(@TempDir dir: Path) {
        val cbt = File(dir.toFile(), "comic.cbt")
        TarArchiveOutputStream(cbt.outputStream()).use { tar ->
            listOf("001.jpg" to "img1", "002.jpg" to "img2").forEach { (name, body) ->
                val data = body.toByteArray()
                val entry = TarArchiveEntry(name).apply { size = data.size.toLong() }
                tar.putArchiveEntry(entry)
                tar.write(data)
                tar.closeArchiveEntry()
            }
        }
        TarContainer.open(cbt).use { container ->
            assertEquals(listOf("001.jpg", "002.jpg"), container.entries)
            assertEquals("img2", container.read("002.jpg")?.decodeToString())
        }
    }

    @Test
    fun `download repository resolves extensions for new formats`() {
        assertEquals(".md", DownloadRepository.extensionFor("text/markdown", "readme"))
        assertEquals(".md", DownloadRepository.extensionFor("text/plain", "notes.md"))
        assertEquals(".rtf", DownloadRepository.extensionFor("application/rtf", "doc"))
        assertEquals(".odt", DownloadRepository.extensionFor("application/vnd.oasis.opendocument.text", "doc"))
        assertEquals(".cbt", DownloadRepository.extensionFor("application/vnd.comicbook+tar", "vol1"))
    }

    private class InMemoryContainer(private val files: Map<String, ByteArray>) : ResourceContainer {
        override val entries: List<String> = files.keys.toList()
        override val entrySet: Set<String> = files.keys
        override fun open(path: String): InputStream? = files[path]?.let(::ByteArrayInputStream)
        override fun size(path: String): Long = files[path]?.size?.toLong() ?: -1
        override fun close() = Unit
    }
}
