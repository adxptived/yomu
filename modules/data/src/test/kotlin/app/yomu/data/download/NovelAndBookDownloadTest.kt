package app.yomu.data.download

import app.yomu.core.common.AppError
import app.yomu.data.book.Xhtml
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ChapterInfo
import app.yomu.domain.model.ContentType
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class NovelAndBookDownloadTest {
    @get:Rule val tmp = TemporaryFolder()

    private val minimalPng = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
        0x08, 0x02, 0x00, 0x00, 0x00, 0x90.toByte(), 0x77, 0x53, 0xDE.toByte(),
        0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
        0xAE.toByte(), 0x42, 0x60, 0x82.toByte(),
    )

    @Test
    fun `BookFormatSniffer detects magic bytes for pdf epub cbz fb2 and mobi`() {
        val pdf = tmp.newFile("a.bin").apply { writeBytes("%PDF-1.7\n...".encodeToByteArray()) }
        assertEquals(".pdf", BookFormatSniffer.detectExtension(pdf))

        val fb2 = tmp.newFile("b.bin").apply { writeText("<?xml version=\"1.0\"?><FictionBook><body></body></FictionBook>") }
        assertEquals(".fb2", BookFormatSniffer.detectExtension(fb2))

        val mobi = tmp.newFile("c.bin").apply {
            val bytes = ByteArray(80)
            "BOOKMOBI".encodeToByteArray().copyInto(bytes, 60)
            writeBytes(bytes)
        }
        assertEquals(".mobi", BookFormatSniffer.detectExtension(mobi))

        val epub = tmp.newFile("d.bin")
        ZipOutputStream(epub.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("mimetype"))
            z.write("application/epub+zip".encodeToByteArray())
            z.closeEntry()
        }
        assertEquals(".epub", BookFormatSniffer.detectExtension(epub))

        val cbz = tmp.newFile("e.bin")
        ZipOutputStream(cbz.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("001.jpg"))
            z.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
            z.closeEntry()
        }
        assertEquals(".cbz", BookFormatSniffer.detectExtension(cbz))

        assertTrue(BookFormatSniffer.looksLikeChallengeHtml("<html><title>Just a moment...</title><div id='cf-turnstile'></div></html>"))
        assertFalse(BookFormatSniffer.looksLikeChallengeHtml("<html><body><p>Chapter 1: The journey begins.</p></body></html>"))
    }

    @Test
    fun `NovelDownloadProcessor validates cleans downloads images and exports epub`() = runBlocking {
        // Challenge HTML throws NeedsWebView.
        val cfErr = runCatching {
            NovelDownloadProcessor.validate("<html><title>Just a moment...</title>cf-browser-verification</html>", "https://novel.test/ch1")
        }.exceptionOrNull()
        assertTrue(cfErr is AppError.NeedsWebView)

        // Empty stub throws UnexpectedContentException.
        val emptyErr = runCatching {
            NovelDownloadProcessor.validate("<div>hi</div>", "https://novel.test/ch1")
        }.exceptionOrNull()
        assertTrue(emptyErr is UnexpectedContentException)

        // Clean strips scripts & event handlers.
        val cleaned = NovelDownloadProcessor.cleanHtml(
            """<p onclick="evil()">Hello world of novels!</p><script>alert(1)</script><img data-src="/art/1.png"/>""",
        )
        assertFalse(cleaned.contains("<script"))
        assertFalse(cleaned.contains("onclick"))
        assertTrue(cleaned.contains("Hello world of novels!"))

        // Download images rewrites src to local relative path and soft-fails broken ones.
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(Buffer().write(minimalPng)))
            server.enqueue(MockResponse().setResponseCode(404))
            val chDir = tmp.newFolder("ch1")
            val (rewritten, count) = NovelDownloadProcessor.downloadImages(
                cleanBodyHtml = """<p>Chapter 1 text content here.</p><img data-src="/art/1.png"/><img src="/art/missing.png"/>""",
                imagesDir = File(chDir, "images"),
                baseUrl = server.url("/novels/ch1").toString(),
                client = OkHttpClient(),
            )
            assertEquals(1, count)
            assertTrue(rewritten.contains("""src="images/img_000.png""""))
            assertTrue(File(chDir, "images/img_000.png").isFile)

            File(chDir, "index.html").writeText(Xhtml.page("Chapter 1", rewritten + """<img src="images/img_000.png"/>""", null, css = ""))
            assertTrue(ChapterDownloadFiles.valid(ContentType.NOVEL, chDir))

            val ch2File = tmp.newFile("ch2.html").apply {
                writeText(Xhtml.page("Chapter 2", "<p>Second chapter plain prose without illustrations.</p>", null, css = ""))
            }
            val entry = CatalogEntry(id = 1, sourceId = 10, url = "/n/1", title = "Test Novel", author = "Author", type = ContentType.NOVEL)
            val chapters = listOf(
                ChapterInfo(id = 1, entryId = 1, url = "/ch1", name = "Chapter 1", downloaded = true, localPath = chDir.path),
                ChapterInfo(id = 2, entryId = 1, url = "/ch2", name = "Chapter 2", downloaded = true, localPath = ch2File.path),
            )
            val epubOut = ByteArrayOutputStream()
            val written = NovelDownloadProcessor.exportToEpub(entry, chapters, epubOut, coverBytes = minimalPng, coverMediaType = "image/png")
            assertEquals(2, written)

            val entries = mutableListOf<String>()
            ZipInputStream(ByteArrayInputStream(epubOut.toByteArray())).use { zis ->
                while (true) {
                    val e = zis.nextEntry ?: break
                    entries += e.name
                }
            }
            assertEquals(1, entries.count { it.endsWith("img_000.png") })
            assertTrue("mimetype" in entries)
            assertTrue("META-INF/container.xml" in entries)
            assertTrue("OEBPS/content.opf" in entries)
            assertTrue(entries.any { it.startsWith("OEBPS/images/") && it.endsWith(".png") })
            assertTrue(entries.any { it.startsWith("OEBPS/text/ch0001") })
            assertTrue(entries.any { it.startsWith("OEBPS/text/ch0002") })
        }
    }
}
