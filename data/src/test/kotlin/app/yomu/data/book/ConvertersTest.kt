package app.yomu.data.book

import app.yomu.core.common.AppError
import app.yomu.data.importing.ImportLimits
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ConvertersTest {
    @Test
    fun `fb2 zip counts skipped entries toward the total limit`() {
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            for ((name, content) in listOf("readme.txt" to "123456", "book.fb2" to "abcdef")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        val bytes = archive.toByteArray()
        val limits = ImportLimits(maxTotalBytes = 12, maxEntryBytes = 8, maxEntries = 2)

        assertEquals("abcdef", Fb2Converter.unzipFirstFb2(bytes, limits).decodeToString())
        assertThrows(AppError.ImportTooLarge::class.java) {
            Fb2Converter.unzipFirstFb2(bytes, limits.copy(maxTotalBytes = 11))
        }
        assertThrows(AppError.ImportTooLarge::class.java) {
            Fb2Converter.unzipFirstFb2(bytes, limits.copy(maxEntries = 1))
        }
    }

    @Test
    fun `txt chapters are detected by headings`() {
        val text = "Глава 1\n\nПервый абзац\nпродолжение.\n\nВторой абзац.\n\nГлава 2\n\nТекст второй главы, довольно длинный для определения языка.\n"
        val conv = TxtConverter.convert(text.toByteArray(), "Моя книга.txt")
        assertEquals("Моя книга", conv.builder.meta.title)
        assertEquals("ru", conv.builder.meta.language)
        assertEquals(listOf("Глава 1", "Глава 2"), conv.builder.chapters.map { it.title })
        assertTrue(conv.builder.chapters[0].xhtml.contains("<p>Первый абзац продолжение.</p>"), conv.builder.chapters[0].xhtml)
    }

    @Test
    fun `txt without headings becomes one chapter`() {
        val conv = TxtConverter.convert("Just a line.\nAnother line.".toByteArray(), "notes.txt")
        assertEquals(1, conv.builder.chapters.size)
        assertEquals("notes", conv.builder.chapters[0].title)
    }

    @Test
    fun `legacy cyrillic encoding is decoded`() {
        val original = "Привет, мир! Это проверка кодировки."
        assertEquals(original, TextDecoding.decode(original.toByteArray(charset("windows-1251"))))
        assertEquals(original, TextDecoding.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + original.toByteArray()))
        assertEquals(original, TextDecoding.decode(original.toByteArray(Charsets.UTF_16LE).let { byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + it }))
    }

    @Test
    fun `fb2 sections become chapters`() {
        val fb2 = """
            <?xml version="1.0" encoding="utf-8"?>
            <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
              <description>
                <title-info>
                  <author><first-name>Лев</first-name><last-name>Толстой</last-name></author>
                  <book-title>Война и мир</book-title>
                  <lang>ru</lang>
                </title-info>
              </description>
              <body>
                <section><title><p>Часть первая</p></title><p>Текст <emphasis>первой</emphasis> части.</p></section>
                <section><title><p>Часть вторая</p></title><p>Текст второй части.</p></section>
              </body>
            </FictionBook>
        """.trimIndent()
        val conv = Fb2Converter.convert(fb2.toByteArray(), "war.fb2")
        assertEquals("Война и мир", conv.builder.meta.title)
        assertEquals(listOf("Лев Толстой"), conv.builder.meta.authors)
        assertEquals("ru", conv.builder.meta.language)
        val titles = conv.builder.chapters.map { it.title }
        assertTrue(titles.containsAll(listOf("Часть первая", "Часть вторая")), titles.toString())
        assertTrue(conv.builder.chapters.any { it.xhtml.contains("<em>первой</em>") })
    }

    @Test
    fun `html is converted to a chapter`() {
        val conv = HtmlConverter.convert("<html><head><title>Page</title></head><body><h1>Head</h1><p>Body text</p></body></html>".toByteArray(), "page.html")
        assertTrue(conv.builder.chapters.isNotEmpty())
        assertTrue(conv.builder.chapters.joinToString { it.xhtml }.contains("Body text"))
    }

    @Test
    fun `docx is one document with its headings as a contents outline`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Chapter One</w:t></w:r></w:p>
                <w:p><w:r><w:t>First paragraph.</w:t></w:r></w:p>
                <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Chapter Two</w:t></w:r></w:p>
                <w:p><w:r><w:t>Second paragraph.</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val conv = DocxConverter.convert(MapContainer(mapOf("word/document.xml" to xml.toByteArray())), "report.docx")
        // No cut at Heading 1: the whole document is one chapter, so pages never reset between headings.
        assertEquals(1, conv.builder.chapters.size)
        assertEquals(listOf("Chapter One", "Chapter Two"), conv.builder.toc.map { it.title })
        assertEquals(listOf("yomu-h1-1", "yomu-h1-2"), conv.builder.toc.map { it.anchor })
        assertEquals(conv.builder.chapters[0].href, conv.builder.toc[0].href)
        val body = conv.builder.chapters[0].xhtml
        assertTrue(body.contains("First paragraph."), body)
        assertTrue(body.contains("Second paragraph."), body)
        assertTrue(body.contains("id=\"yomu-h1-2\""), body)
        assertNotNull(conv.builder.toc[1].anchor)
    }

    @Test
    fun `docx unwraps sdt content controls and tracked insertions`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:sdt><w:sdtContent><w:p><w:r><w:t>Inside SDT.</w:t></w:r></w:p></w:sdtContent></w:sdt>
                <w:p><w:r><w:t>Before </w:t></w:r><w:ins><w:r><w:t>Inserted</w:t></w:r></w:ins></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val conv = DocxConverter.convert(MapContainer(mapOf("word/document.xml" to xml.toByteArray())), "sdt.docx")
        val body = conv.builder.chapters.single().xhtml
        assertTrue(body.contains("Inside SDT."), body)
        assertTrue(body.contains("Inserted"), body)
    }

    @Test
    fun `shift jis text is decoded without mojibake`() {
        val original = "吾輩は猫である。名前はまだ無い。"
        val encoded = original.toByteArray(charset("Shift_JIS"))
        assertEquals(original, TextDecoding.decode(encoded))
    }

    @Test
    fun `mobi converter rejects truncated or corrupted record offsets cleanly`() {
        val bad = ByteArray(100)
        // 2 PDB records at offset 76: count = 2, record0 offset = 0x7FFF_0000 (out of bounds)
        bad[76] = 0
        bad[77] = 2
        bad[78] = 0x7F
        bad[79] = 0xFF.toByte()
        bad[80] = 0
        bad[81] = 0
        assertThrows(AppError.CorruptedFile::class.java) {
            MobiConverter.convert(bad, "broken.mobi")
        }
    }

    private class MapContainer(private val files: Map<String, ByteArray>) : ResourceContainer {
        override val entries: List<String> = files.keys.toList()
        override val entrySet: Set<String> = files.keys
        override fun open(path: String) = files[path]?.let { ByteArrayInputStream(it) }
        override fun close() = Unit
    }
}
