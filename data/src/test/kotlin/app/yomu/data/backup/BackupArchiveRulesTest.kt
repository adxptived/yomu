package app.yomu.data.backup

import android.content.Context
import app.yomu.core.common.AppError
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * R3: the preview and the restore agree on one archive. Both use the same format, version and manifest rules; a
 * preview reads the central directory of a seekable archive and returns a fingerprint that a restore verifies before
 * touching anything; a newer or doubled manifest is refused already in the preview.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupArchiveRulesTest {
    private val context get() = RuntimeEnvironment.getApplication() as Context
    private var db: YomuDatabase? = null

    @After fun close() {
        db?.close()
    }

    private fun archive(manifest: String, files: Map<String, ByteArray> = emptyMap(), manifests: Int = 1): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            repeat(manifests) {
                zip.putNextEntry(ZipEntry("backup.json"))
                zip.write(manifest.toByteArray())
                zip.closeEntry()
            }
            files.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun manifest(version: Int = 2, tables: String = "{\"books\":[]}", extra: String = "") =
        """{"format":"yomu-backup","version":$version,"createdAt":1,"tables":$tables$extra}"""

    @Test fun aNewerArchiveIsRefusedAlreadyInThePreview() {
        val error = runCatching { BackupManager.previewZip(archive(manifest(version = BackupManager.VERSION + 1)).inputStream()) }.exceptionOrNull()
        assertTrue("a newer archive must not look restorable", error is IOException)
        // The last supported version still previews.
        assertEquals(BackupManager.VERSION, BackupManager.previewZip(archive(manifest()).inputStream()).version)
    }

    @Test fun twoManifestsAreRefusedInThePreview() {
        val error = runCatching { BackupManager.previewZip(archive(manifest(), manifests = 2).inputStream()) }.exceptionOrNull()
        assertTrue(error is IOException)
    }

    @Test fun theCentralDirectoryPreviewMatchesTheStreamingOne() {
        val bytes = archive(manifest(), mapOf("files/books/a.txt" to ByteArray(10), "files/covers/b.jpg" to ByteArray(4)))
        val streamed = BackupManager.previewZip(bytes.inputStream())
        val file = File(context.cacheDir, "archive-rules-${System.nanoTime()}.zip").apply { writeBytes(bytes) }
        try {
            val direct = BackupManager.previewFile(file)
            assertEquals(2, direct.files)
            assertEquals(14, direct.bytes)
            assertEquals(streamed.files, direct.files)
            assertEquals(streamed.bytes, direct.bytes)
            assertEquals("the fingerprint names the same bytes", streamed.fingerprint, direct.fingerprint)
        } finally {
            file.delete()
        }
    }

    @Test fun streamingPreviewCountsUnlistedEntriesTowardTheByteLimit() {
        val bytes = archive(manifest(), mapOf("extra.txt" to ByteArray(4), "files/books/a.txt" to ByteArray(3)))

        val error = runCatching { BackupManager.previewZip(bytes.inputStream(), 6) }.exceptionOrNull()
        assertEquals("Backup files are too large", error?.message)
        val preview = BackupManager.previewZip(bytes.inputStream(), 7)
        assertEquals(1, preview.files)
        assertEquals(3L, preview.bytes)
    }

    @Test fun aManifestBetweenTheOldPreviewLimitAndTheRestoreLimitIsAccepted() {
        // Preview used to stop at 8 MiB while restore accepted 128 MiB: the dialog then lied about the archive.
        val padding = "x".repeat(9 * 1024 * 1024)
        val bytes = archive(manifest(extra = ",\"padding\":\"$padding\""))
        val preview = BackupManager.previewZip(bytes.inputStream())
        assertEquals(2, preview.version)
    }

    @Test fun aRestoreRefusesAnArchiveThatChangedAfterThePreview() = runBlocking<Unit> {
        val database = YomuDatabase.build(context, inMemory = true).also { db = it }
        val manager = BackupManager(context, database, AppSettings(context))
        val bytes = archive(manifest())
        val preview = manager.preview(bytes.inputStream())
        val error = runCatching {
            manager.restore(bytes.inputStream(), expectedFingerprint = "0".repeat(64))
        }.exceptionOrNull()
        assertTrue("a different archive must not be applied", error is AppError.BackupChanged)
        assertTrue("nothing may be written when the archive does not match", database.books().all().isEmpty())

        // The same archive with the fingerprint from its preview restores.
        manager.restore(bytes.inputStream(), expectedFingerprint = preview.fingerprint)
    }

    @Test fun aRestoreWithoutAPreviewStillWorks() = runBlocking<Unit> {
        val database = YomuDatabase.build(context, inMemory = true).also { db = it }
        val manager = BackupManager(context, database, AppSettings(context))
        val result = manager.restore(archive(manifest()).inputStream())
        assertEquals(0, result.rows)
        try {
            manager.restore(archive(manifest(version = BackupManager.VERSION + 1)).inputStream())
            fail("a newer archive must be refused")
        } catch (_: IOException) {
            // expected
        }
    }

    @Test fun cancellingDuringArchiveReadKeepsSettingsAndCleansStaging() = runBlocking {
        val database = YomuDatabase.build(context, inMemory = true).also { db = it }
        val settings = AppSettings(context)
        settings.haptics.set(true)
        val manager = BackupManager(context, database, settings)
        val bytes = archive(manifest(extra = """, "settings":{"haptics":{"t":"b","v":false}}"""))
        val control = RestoreControl()
        val input = object : FilterInputStream(bytes.inputStream()) {
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                control.cancel()
                return super.read(buffer, offset, length)
            }
        }

        val error = runCatching { manager.restore(input, control = control) }.exceptionOrNull()
        assertTrue(error is CancellationException)
        assertTrue(settings.haptics.get())
        assertTrue(context.filesDir.listFiles().orEmpty().none { it.name.startsWith(".yomu-restore-") })

        val retry = RestoreControl()
        manager.restore(bytes.inputStream(), control = retry)
        assertEquals(RestorePhase.APPLYING, retry.phase.value)
        assertTrue(!retry.cancel())
        assertTrue(!settings.haptics.get())
    }
}
