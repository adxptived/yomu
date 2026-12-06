package app.yomu.data.backup

import app.yomu.domain.backup.KotatsuBackupEntry
import app.yomu.domain.backup.KotatsuBackupFile
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KotatsuBackupCodecTest {
    @Test fun roundTripTransfersOnlyLibraryState() {
        val source = KotatsuBackupFile(favorites = listOf(KotatsuBackupEntry(url = "u", title = "Book")), categories = listOf("Reading"))
        val bytes = ByteArrayOutputStream().also { KotatsuBackupCodec().write(source, it) }.toByteArray()
        val restored = KotatsuBackupCodec().read(ByteArrayInputStream(bytes))
        assertEquals("Book", restored.favorites.single().title)
        assertEquals(listOf("Reading"), restored.categories)
    }

    @Test fun readsNestedMetadata() {
        val bytes = ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("export/backup.json"))
                zip.write("""{"favorites":[{"url":"https://example.org/book","title":"Book"}]}""".encodeToByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        assertEquals("Book", KotatsuBackupCodec().read(ByteArrayInputStream(bytes)).favorites.single().title)
    }

    @Test fun mergeKeepsLocalEntriesAndAddsNewUrls() {
        val codec = KotatsuBackupCodec()
        val merged = codec.merge(
            KotatsuBackupFile(
                favorites = listOf(KotatsuBackupEntry(url = "same", title = "Local")),
                categories = listOf("Reading"),
            ),
            KotatsuBackupFile(
                favorites = listOf(KotatsuBackupEntry(url = "same", title = "Incoming"), KotatsuBackupEntry(url = "new", title = "New")),
                categories = listOf("Reading", "Done"),
            ),
        )
        assertEquals(listOf("Local", "New"), merged.favorites.map { it.title })
        assertEquals(listOf("Reading", "Done"), merged.categories)
    }

    @Test fun reportMarksIncompatibleEntries() {
        val file = KotatsuBackupFile(favorites = listOf(KotatsuBackupEntry(url = "ok", title = "OK"), KotatsuBackupEntry(url = "bad", title = "Bad")))
        val report = KotatsuBackupCodec().report(file, setOf("ok"))
        assertEquals(1, report.importedFavorites)
        assertTrue(report.skipped.single().startsWith("Bad"))
    }
}
