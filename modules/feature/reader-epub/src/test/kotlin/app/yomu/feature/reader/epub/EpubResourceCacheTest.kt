package app.yomu.feature.reader.epub

import app.yomu.data.book.EpubBuilder
import app.yomu.data.book.EpubMeta
import app.yomu.data.book.ResourceContainer
import app.yomu.data.book.ZipContainer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class EpubResourceCacheTest {
    private val tempDir = File(System.getProperty("java.io.tmpdir"), "yomu-epub-res-${UUID.randomUUID()}").apply { mkdirs() }

    @AfterEach
    fun cleanup() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `EpubTextDocument caches repeated CSS reads and streams images directly`() {
        val epub = File(tempDir, "book.epub")
        val imageBytes = ByteArray(1024) { (it and 0xFF).toByte() }
        val builder = EpubBuilder(EpubMeta(title = "Cache Test", language = "en")).apply {
            addChapter("Ch 1", "<p>Hello</p>", alreadyXhtml = true)
            addResource("pic.jpg", "image/jpeg", imageBytes)
        }
        builder.writeTo(epub)

        val cssReads = AtomicInteger(0)
        val imgOpens = AtomicInteger(0)
        val imgReads = AtomicInteger(0)
        val rawZip = ZipContainer.open(epub)
        val counting = object : ResourceContainer by rawZip {
            override fun open(path: String): InputStream? {
                if (path.endsWith(".jpg")) imgOpens.incrementAndGet()
                return rawZip.open(path)
            }

            override fun read(path: String): ByteArray? {
                if (path.endsWith(".css")) cssReads.incrementAndGet()
                if (path.endsWith(".jpg")) imgReads.incrementAndGet()
                return rawZip.read(path)
            }
        }

        EpubTextDocument.open(counting).use { doc ->
            // CSS is read once from the container and served from the in-memory resource cache thereafter.
            val css1 = doc.resource("OEBPS/styles.css")
            val css2 = doc.resource("OEBPS/styles.css")
            val css3 = doc.openResource("OEBPS/styles.css")?.use { it.readBytes() }
            assertArrayEquals(css1, css2)
            assertArrayEquals(css1, css3)
            assertEquals(1, cssReads.get())

            // Images stream via openResource() without forcing container.read() full-array buffering.
            val streamed = doc.openResource("OEBPS/images/pic.jpg")?.use { it.readBytes() }
            assertArrayEquals(imageBytes, streamed)
            assertEquals(1, imgOpens.get())
            assertEquals(0, imgReads.get())
        }
        tempDir.deleteRecursively()
    }

    @Test
    fun `ReaderCss emits font-face only for the selected custom font`() {
        val f1 = File(tempDir, "Bookerly.ttf").apply { writeBytes(ByteArray(8)) }
        val f2 = File(tempDir, "LiterataCustom.ttf").apply { writeBytes(ByteArray(8)) }
        val fonts = listOf(f1, f2)

        val builtInCss = ReaderCss.build(app.yomu.domain.model.TextReaderSettings(fontFamily = "serif"), fonts, 0xFF336699)
        assertEquals(false, builtInCss.contains("@font-face"))

        val customCss = ReaderCss.build(app.yomu.domain.model.TextReaderSettings(fontFamily = "Bookerly.ttf"), fonts, 0xFF336699)
        assertEquals(true, customCss.contains("Bookerly.ttf"))
        assertEquals(false, customCss.contains("LiterataCustom.ttf"))
    }
}
