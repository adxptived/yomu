package app.yomu.feature.editor

import app.yomu.core.common.AppError
import app.yomu.data.book.ZipContainer
import app.yomu.data.importing.ImportBudget
import app.yomu.data.importing.ImportLimits
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EditorImportTest {
    @TempDir lateinit var directory: File

    @Test fun `working copy applies the same budget across resources`() {
        val archive = File(directory, "book.epub")
        val bytes = ByteArray(8) { it.toByte() }
        ZipOutputStream(archive.outputStream()).use { zip ->
            for (name in listOf("book.opf", "chapter.xhtml")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        ZipContainer.open(archive).use { container ->
            val budget = ImportBudget(ImportLimits(maxTotalBytes = 15, maxEntryBytes = 8, maxEntries = 2))
            val metadata = File(directory, "working/book.opf")
            val chapter = File(directory, "working/chapter.xhtml")
            container.copyEditorResource("book.opf", metadata, budget)
            assertArrayEquals(bytes, metadata.readBytes())
            assertThrows(AppError.ImportTooLarge::class.java) {
                container.copyEditorResource("chapter.xhtml", chapter, budget)
            }
            assertFalse(chapter.exists())
        }
    }
}
