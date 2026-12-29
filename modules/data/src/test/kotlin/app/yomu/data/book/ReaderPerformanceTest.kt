package app.yomu.data.book

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReaderPerformanceTest {
    private val tempDir = File(System.getProperty("java.io.tmpdir"), "yomu-perf-test-${UUID.randomUUID()}").apply { mkdirs() }

    @After
    fun cleanup() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `DirContainer ArchivePageSource serves original files zero-copy and never deletes them on invalidate`() = runBlocking {
        val mangaDir = File(tempDir, "folder-manga").apply { mkdirs() }
        val cacheDir = File(tempDir, "cache").apply { mkdirs() }
        val page0 = File(mangaDir, "001.jpg").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)) }
        val page1 = File(mangaDir, "002.jpg").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 4, 5, 6)) }

        DirContainer(mangaDir).use { container ->
            val pages = Containers.imageEntries(container)
            ArchivePageSource(container, pages, cacheDir).use { source ->
                // Frame-0 peek returns the live file directly without copying into cacheDir.
                assertEquals(page0.canonicalFile, source.peekFile(0)?.canonicalFile)
                assertEquals(page1.canonicalFile, source.file(1).canonicalFile)
                assertEquals(0, cacheDir.listFiles()?.size ?: 0)

                // Retry invalidation must never delete the user's original file.
                source.invalidate(0)
                assertTrue(page0.exists())
                assertEquals(page0.canonicalFile, source.file(0).canonicalFile)
            }
        }
    }

    @Test
    fun `ZipContainer ArchivePageSource extracts distinct pages concurrently with exact bytes`() = runBlocking {
        val cbz = File(tempDir, "chapter.cbz")
        val cacheDir = File(tempDir, "cbz-cache").apply { mkdirs() }
        val payloads = (0 until 12).map { i -> ByteArray(32 * 1024) { b -> ((i * 31 + b) and 0xFF).toByte() } }
        ZipOutputStream(cbz.outputStream().buffered()).use { zip ->
            payloads.forEachIndexed { idx, bytes ->
                zip.putNextEntry(ZipEntry("%03d.png".format(idx)))
                zip.write(bytes)
                zip.closeEntry()
            }
        }

        ZipContainer.open(cbz).use { container ->
            val pages = Containers.imageEntries(container)
            ArchivePageSource(container, pages, cacheDir).use { source ->
                val files = payloads.indices.map { i -> async { i to source.file(i) } }.awaitAll()
                for ((i, file) in files) {
                    assertArrayEquals(payloads[i], file.readBytes())
                    assertEquals(file, source.peekFile(i))
                }
                // Invalidating a derived CBZ cache file removes only the cached copy, and file() re-extracts it.
                source.invalidate(0)
                assertArrayEquals(payloads[0], source.file(0).readBytes())
            }
        }
    }

    @Test
    fun `Xhtml escape avoids allocation on clean text and escapes special characters accurately`() {
        val clean = "Plain text without markup characters 12345 — Привет мир"
        assertSame(clean, Xhtml.escape(clean))
        assertEquals("a &amp; b &lt; c &gt; &quot;d&quot;", Xhtml.escape("a & b < c > \"d\""))
    }

    @Test
    fun `EpubBuilder BEST_SPEED output round-trips cleanly through EpubParser`() {
        val epub = File(tempDir, "fast.epub")
        val builder = EpubBuilder(EpubMeta(title = "Fast Book", authors = listOf("Author"), language = "en"))
        repeat(40) { i ->
            builder.addChapter("Chapter ${i + 1}", "<p>Paragraph content for chapter ${i + 1} with &amp; symbols.</p>", alreadyXhtml = true)
        }
        builder.writeTo(epub, Deflater.BEST_SPEED)

        ZipContainer.open(epub).use { container ->
            val pkg = EpubParser.parse(container, needCover = false)
            assertEquals("Fast Book", pkg.meta.title)
            assertEquals(40, pkg.spine.size)
            assertEquals(40, pkg.toc.size)
            assertEquals("Chapter 1", pkg.toc.first().title)
            assertEquals("Chapter 40", pkg.toc.last().title)
        }
    }

    @Test
    fun `Fb2Converter StringBuilder rendering preserves sections, formatting and footnotes`() {
        val fb2 = """
            <?xml version="1.0" encoding="utf-8"?>
            <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0" xmlns:l="http://www.w3.org/1999/xlink">
              <description>
                <title-info>
                  <book-title>FB2 Fast Test</book-title>
                  <lang>ru</lang>
                </title-info>
              </description>
              <body>
                <section>
                  <title><p>Глава 1</p></title>
                  <epigraph><p>Эпиграф</p></epigraph>
                  <p>Обычный <emphasis>курсив</emphasis> и <strong>жирный</strong> с <a l:href="#n1" type="note">[1]</a>.</p>
                </section>
                <section>
                  <title><p>Глава 2</p></title>
                  <p>Второй текст &amp; проверка.</p>
                </section>
              </body>
              <body name="notes">
                <section id="n1"><p>Текст сноски</p></section>
              </body>
            </FictionBook>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val converted = Fb2Converter.convert(fb2, "test.fb2")
        assertEquals("FB2 Fast Test", converted.builder.meta.title)
        assertEquals(3, converted.builder.chapters.size)
        val ch1 = converted.builder.chapters[0].xhtml
        assertTrue(ch1.contains("<em>курсив</em>"))
        assertTrue(ch1.contains("<strong>жирный</strong>"))
        assertTrue(ch1.contains("epub:type=\"noteref\""))
        assertTrue(ch1.contains("notes.xhtml#n1"))
        val ch2 = converted.builder.chapters[1].xhtml
        assertTrue(ch2.contains("Второй текст &amp; проверка."))
        assertNotNull(converted.builder.chapters[2].xhtml.takeIf { it.contains("Текст сноски") })
    }
}
