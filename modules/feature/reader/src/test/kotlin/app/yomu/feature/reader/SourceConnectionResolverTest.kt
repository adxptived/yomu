package app.yomu.feature.reader

import android.content.Context
import app.yomu.core.common.AppError
import app.yomu.core.network.DataSaver
import app.yomu.data.catalog.CatalogRepository
import app.yomu.domain.model.ChapterInfo
import app.yomu.domain.model.ContentType
import io.mockk.mockk
import io.mockk.every
import io.mockk.coEvery
import io.mockk.coVerify
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Q01: the reader's source/capability decisions live in one testable facade. */
class SourceConnectionResolverTest {

    @TempDir lateinit var dir: File

    private fun resolver() = SourceConnectionResolver(mockk(relaxed = true), mockk(relaxed = true))

    private fun chapter(localPath: String?) = ChapterInfo(
        id = 5L,
        entryId = 7L,
        url = "chapter-url",
        name = "Chapter",
        localPath = localPath,
        downloaded = localPath != null,
    )

    @Test
    fun `content type decides the canvas and the window in one place`() {
        for (type in listOf(ContentType.NOVEL, ContentType.BOOK, ContentType.AUDIO)) {
            assertTrue(SourceConnectionResolver.isTextContent(type), "$type is laid out as text")
            assertFalse(SourceConnectionResolver.showImageCanvas(type))
            assertEquals(SourceConnectionResolver.WindowMode.TEXT, resolver().windowMode(type))
        }
        assertFalse(SourceConnectionResolver.isTextContent(ContentType.MANGA))
        assertTrue(SourceConnectionResolver.showImageCanvas(ContentType.MANGA))
        assertEquals(SourceConnectionResolver.WindowMode.PAGES, resolver().windowMode(ContentType.MANGA))
    }

    @Test
    fun `data saver caps only the preloading of network chapters`() {
        assertEquals(DataSaver.PRELOAD_PAGES, SourceConnectionResolver.preloadLimit(true, online = true))
        assertNull(SourceConnectionResolver.preloadLimit(true, online = false))
        assertNull(SourceConnectionResolver.preloadLimit(false, online = true))
        assertNull(SourceConnectionResolver.preloadLimit(false, online = false))
    }

    @Test
    fun `a window swap requires the engine the title actually uses`() {
        val text = SourceConnectionResolver.WindowMode.TEXT
        val pages = SourceConnectionResolver.WindowMode.PAGES

        assertTrue(SourceConnectionResolver.isWindowed(text, textOpen = true, pagesOpen = false))
        assertFalse(SourceConnectionResolver.isWindowed(text, textOpen = false, pagesOpen = true))
        assertTrue(SourceConnectionResolver.isWindowed(pages, textOpen = false, pagesOpen = true))
        assertFalse(SourceConnectionResolver.isWindowed(pages, textOpen = true, pagesOpen = false))
        assertFalse(SourceConnectionResolver.isWindowed(text, textOpen = false, pagesOpen = false))
    }

    @Test
    fun validArchiveAndFolderOpenTheirActualPagesWithoutTheSource() = runBlocking {
        val context = mockk<Context>()
        every { context.cacheDir } returns File(dir, "cache").apply { mkdirs() }
        val catalog = mockk<CatalogRepository>()
        val resolver = SourceConnectionResolver(context, catalog)
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val archive = File(dir, "chapter.cbz")
        ZipOutputStream(archive.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("000.jpg"))
            zip.write(jpeg)
        }
        val folder = File(dir, "folder").apply { mkdirs() }
        File(folder, "000.jpg").writeBytes(jpeg)
        for (file in listOf(archive, folder)) {
            resolver.openPages(chapter(file.path)).use { pages ->
                assertEquals(1, pages.count)
                assertTrue(jpeg.contentEquals(pages.file(0).readBytes()))
            }
        }
        coVerify(exactly = 0) { catalog.pages(any()) }
    }

    @Test
    fun missingAndCorruptCopiesRequestRedownloadWithoutOpeningTheSource() = runBlocking {
        val catalog = mockk<CatalogRepository>()
        val resolver = SourceConnectionResolver(mockk(), catalog)
        val broken = File(dir, "chapter.cbz").apply { writeText("truncated archive") }
        for ((file, missing) in listOf(broken to false, File(dir, "gone.cbz") to true)) {
            val chapter = chapter(file.path)
            coEvery { catalog.rejectOfflineChapter(chapter, missing) } throws AppError.OfflineChapter(chapter.id, chapter.entryId, missing)
            val error = runCatching { resolver.openPages(chapter) }.exceptionOrNull() as AppError.OfflineChapter
            assertEquals(missing, error.missing)
        }
        assertEquals(SourceConnectionResolver.Route.SOURCE, resolver.routeOf(chapter(null)))
        coVerify(exactly = 0) { catalog.pages(any()) }
    }
}
