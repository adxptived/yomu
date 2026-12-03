package app.yomu.data.book

import android.net.Uri
import app.yomu.core.common.AppError
import app.yomu.data.importing.ImportBudget
import app.yomu.data.importing.ImportLimits
import app.yomu.data.importing.collectBounded
import app.yomu.domain.model.BookFormat
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ComicContainerTest {
    @Test fun unsupportedRarFromDocumentProviderLeavesNoStagedArchive() {
        val context = RuntimeEnvironment.getApplication()
        val uri = Uri.parse("content://app.yomu.test/invalid.rar")
        shadowOf(context.contentResolver).registerInputStream(uri, byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1a, 0x07, 0x01, 0).inputStream())
        val staging = File(context.cacheDir, "rar")
        val before = staging.listFiles().orEmpty().toSet()

        val error = runCatching { Containers.open(context, uri, BookFormat.CBR).close() }.exceptionOrNull()

        assertTrue(error is AppError.CorruptedFile)
        assertTrue(staging.listFiles().orEmpty().all { it in before })
    }

    @Test fun failedDocumentReadAndByteLimitBothCleanRarStaging() {
        val context = RuntimeEnvironment.getApplication()
        val resolver = shadowOf(context.contentResolver)
        val truncated = Uri.parse("content://app.yomu.test/truncated.rar")
        resolver.registerInputStream(truncated, object : InputStream() {
            private var remaining = 16
            override fun read(): Int {
                if (remaining-- > 0) return 0
                throw IOException("Read interrupted")
            }
        })
        val oversized = Uri.parse("content://app.yomu.test/oversized.rar")
        resolver.registerInputStream(oversized, ByteArray(5).inputStream())
        val staging = File(context.cacheDir, "rar")
        val before = staging.listFiles().orEmpty().toSet()

        assertThrows(AppError.CorruptedFile::class.java) { Containers.open(context, truncated, BookFormat.CBR) }
        val error = assertThrows(AppError.ImportTooLarge::class.java) { Containers.openRarDocument(context, oversized, 4) }
        assertEquals(4L, error.limit)
        assertEquals(before, staging.listFiles().orEmpty().toSet())
    }

    @Test fun pushDecoderRejectsAnOversizedWriteBeforeAppendingBytes() {
        val data = collectBounded(3) { output ->
            output.write(byteArrayOf(1, 2))
            val error = assertThrows(AppError.ImportTooLarge::class.java) { output.write(byteArrayOf(3, 4)) }
            assertEquals(3L, error.limit)
            output.write(3)
            assertThrows(AppError.ImportTooLarge::class.java) { output.write(4) }
        }
        assertArrayEquals(byteArrayOf(1, 2, 3), data)
    }

    @Test fun sevenZipReadAndStreamReturnTheSamePage() {
        val context = RuntimeEnvironment.getApplication()
        val file = File.createTempFile("comic-", ".cb7", context.cacheDir)
        val page = byteArrayOf(1, 2, 3)
        try {
            SevenZOutputFile(file).use { archive ->
                archive.putArchiveEntry(SevenZArchiveEntry().apply { name = "001.png" })
                archive.write(page)
                archive.closeArchiveEntry()
            }
            SevenZContainer.open(file).use { archive ->
                assertArrayEquals(page, archive.read("001.png"))
                assertArrayEquals(page, archive.open("001.png")?.use { it.readBytes() })
                assertNull(archive.read("missing.png"))
                val output = ByteArrayOutputStream()
                val smaller = ImportBudget(ImportLimits(maxEntryBytes = 2))
                smaller.nextEntry()
                assertThrows(AppError.ImportTooLarge::class.java) { archive.copyTo("001.png", output, smaller) }
                assertEquals(0, output.size())
                val exact = ImportBudget(ImportLimits(maxEntryBytes = 3))
                exact.nextEntry()
                assertTrue(archive.copyTo("001.png", output, exact))
                assertArrayEquals(page, output.toByteArray())
            }
        } finally {
            file.delete()
        }
    }
}
