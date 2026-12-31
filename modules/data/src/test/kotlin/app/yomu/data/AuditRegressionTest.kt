package app.yomu.data

import app.yomu.data.backup.relocateAudioManifest
import app.yomu.data.book.EpubBuilder
import app.yomu.data.book.EpubMeta
import app.yomu.data.download.DownloadRepository
import app.yomu.data.source.lnreader.LnJsHost
import app.yomu.data.source.lnreader.LnJsTimeoutException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class AuditRegressionTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test
    fun restoreChangesLocalPathsOnlyAndRejectsInvalidData() {
        val file = tmp.newFile()
        file.writeText("""{"title":"/old/title","tracks":[{"title":"t","uri":"file:///old/a","file":"/old/b"},{"title":"r","uri":"https://host/old/c"}],"future":true}""")
        relocateAudioManifest(file, "/old", "/new")
        assertEquals("""{"title":"/old/title","tracks":[{"title":"t","uri":"file:///new/a","file":"/new/b"},{"title":"r","uri":"https://host/old/c"}],"future":true}""", file.readText())
        for (invalid in listOf("{", " ".repeat(2 * 1024 * 1024 + 1))) {
            file.writeText(invalid)
            assertTrue(runCatching { relocateAudioManifest(file, "/old", "/new") }.isFailure)
            assertEquals(invalid, file.readText())
        }
    }

    @Test
    fun epubReadsImagesOnWriteAndKeepsPreviousOutputOnFailure() {
        val image = tmp.newFile()
        val output = tmp.newFile()
        val builder = EpubBuilder(EpubMeta("Test"))
        val href = builder.addFileResource("test.png", "image/png", image)
        builder.addChapter("one", "<p>text</p>")
        image.writeText("written later")
        builder.writeTo(output)
        ZipFile(output).use { zip ->
            assertEquals("written later", zip.getInputStream(zip.getEntry("OEBPS/$href")).bufferedReader().use { it.readText() })
        }
        val before = output.readBytes()
        assertTrue(image.delete())
        assertTrue(runCatching { builder.writeTo(output) }.isFailure)
        assertTrue(before.contentEquals(output.readBytes()))
    }

    @Test
    fun genericDownloadsUseContent() {
        val ext = DownloadRepository.extensionFor("application/octet-stream", "https://example.org/download")
        assertEquals("", ext)
        for ((entry, expected) in mapOf("page.png" to ".cbz", "META-INF/container.xml" to ".epub", "word/document.xml" to ".docx", "other" to "")) {
            val file = tmp.newFile()
            ZipOutputStream(file.outputStream()).use { it.putNextEntry(ZipEntry(entry)) }
            assertEquals(expected, DownloadRepository.resolveBookExtension(file, ext))
            assertEquals(".epub", DownloadRepository.resolveBookExtension(file, ".epub"))
        }
    }

    @Test
    fun timeoutDoesNotReleaseRunningNativeCall() = runBlocking {
        val finish = CountDownLatch(1)
        val calls = AtomicInteger()
        val host = LnJsHost(timeoutMs = 250, maxConcurrency = 1) { _, _, _, _, _ ->
            calls.incrementAndGet()
            finish.await(5, TimeUnit.SECONDS)
            "ok"
        }
        try {
            repeat(2) {
                assertTrue(runCatching { host.call("", "test", emptyList()) }.exceptionOrNull() is LnJsTimeoutException)
            }
            assertEquals(1, calls.get())
        } finally {
            finish.countDown()
        }
        assertEquals("ok", host.call("", "test", emptyList()))
    }
}
