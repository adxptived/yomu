package app.yomu.data.backup

import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import app.yomu.core.database.BookEntity
import app.yomu.core.database.BookmarkEntity
import app.yomu.core.database.ReadingProgressEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SafeBackupRestoreTest {
    private val app = RuntimeEnvironment.getApplication() as Context
    private fun context(root: File): Context = object : ContextWrapper(app) {
        override fun getFilesDir() = File(root, "files").apply { mkdirs() }
        override fun getCacheDir() = File(root, "cache").apply { mkdirs() }
    }
    private suspend fun book(db: YomuDatabase, file: File, title: String): Long = db.books().insert(BookEntity(
        title = title, sortTitle = title, authorsText = "", seriesName = null, seriesId = null, seriesIndex = null,
        language = null, description = null, publisher = null, format = "TXT", uri = Uri.fromFile(file).toString(),
        isLinked = false, fileSize = file.length(), fileHash = title, coverPath = null, status = "READING",
        isManga = false, addedAt = 1, lastReadAt = 1, progress = .5f, readerSettingsJson = null))

    @Test fun restoreCanCancelWhileWaitingForSyncToReleasePublication() = runBlocking {
        val root = File(app.cacheDir, "backup-wait-${UUID.randomUUID()}")
        val source = context(File(root, "source"))
        val destination = context(File(root, "destination"))
        val from = YomuDatabase.build(source, true)
        val to = YomuDatabase.build(destination, true)
        val publication = Mutex(locked = true)
        try {
            val file = File(source.filesDir, "books/book.txt").apply { parentFile.mkdirs(); writeText("book") }
            book(from, file, "From backup")
            val archive = ByteArrayOutputStream().also { BackupManager(source, from, AppSettings(source)).create(it, true) }.toByteArray()
            val manager = BackupManager(destination, to, AppSettings(destination), publication)
            val control = RestoreControl()
            val failed = async(Dispatchers.IO) { runCatching { manager.restore(archive.inputStream(), control = control) } }
            fun hasStaging() = destination.filesDir.listFiles().orEmpty().any { it.name.startsWith(".yomu-restore-") }
            withTimeout(5_000) { while (!hasStaging()) delay(10) }
            assertTrue(to.books().all().isEmpty())
            assertTrue(control.cancel())
            assertTrue(withTimeout(5_000) { failed.await() }.exceptionOrNull() is CancellationException)
            assertFalse(hasStaging())
            assertTrue(publication.isLocked)
            publication.unlock()
            manager.restore(archive.inputStream())
            assertEquals("From backup", to.books().all().single().title)
        } finally {
            if (publication.isLocked) publication.unlock()
            from.close()
            to.close()
            root.deleteRecursively()
        }
    }

    @Test fun conflictingExistingFileIsNeverOverwritten() = runBlocking {
        val root = File(app.cacheDir, "backup-safe-${UUID.randomUUID()}"); val source = context(File(root, "a")); val dest = context(File(root, "b"))
        val a = YomuDatabase.build(source, true); val b = YomuDatabase.build(dest, true)
        try {
            val original = File(source.filesDir, "books/book.txt").apply { parentFile.mkdirs(); writeText("backup content") }
            book(a, original, "backup")
            val archive = ByteArrayOutputStream().also { BackupManager(source, a, AppSettings(source)).create(it, true) }.toByteArray()
            val existing = File(dest.filesDir, "books/book.txt").apply { parentFile.mkdirs(); writeText("newer local content") }
            val localId = book(b, existing, "existing")
            b.progress().upsert(ReadingProgressEntity(localId, "{}", .5f, 2))
            assertTrue(runCatching { BackupManager(dest, b, AppSettings(dest)).restore(archive.inputStream()) }.exceptionOrNull() is IOException)
            assertEquals("newer local content", existing.readText())
            assertEquals("existing", b.books().all().single().title)
            assertEquals(.5f, b.progress().get(localId)!!.progress, .001f)
        } finally { a.close(); b.close(); root.deleteRecursively() }
    }

    @Test fun databaseIdConflictIsRemappedInsteadOfMixingBooks() = runBlocking {
        val root = File(app.cacheDir, "backup-safe-${UUID.randomUUID()}"); val source = context(File(root, "a")); val dest = context(File(root, "b"))
        val a = YomuDatabase.build(source, true); val b = YomuDatabase.build(dest, true)
        try {
            val saved = File(source.filesDir, "books/from-backup.txt").apply { parentFile.mkdirs(); writeText("backup content") }
            val backupId = book(a, saved, "backup")
            a.annotations().insertBookmark(BookmarkEntity(0, backupId, "{}", "from the backup", 0f, 1))
            val archive = ByteArrayOutputStream().also { BackupManager(source, a, AppSettings(source)).create(it, true) }.toByteArray()
            val existing = File(dest.filesDir, "books/existing.txt").apply { parentFile.mkdirs(); writeText("local content") }
            val localId = book(b, existing, "existing")
            b.progress().upsert(ReadingProgressEntity(localId, "{}", .5f, 2))
            val result = BackupManager(dest, b, AppSettings(dest)).restore(archive.inputStream())
            // The same numeric id belongs to another book here: the archive's book is inserted under a fresh id and
            // its bookmark follows it, so nothing is attached to the local book.
            assertEquals(2, b.books().all().size)
            assertEquals("existing", b.books().all().first { it.id == localId }.title)
            assertEquals(.5f, b.progress().get(localId)!!.progress, .001f)
            val restored = b.books().all().first { it.id != localId }
            assertEquals("backup", restored.title)
            assertEquals(listOf("from the backup"), b.annotations().allBookmarks().map { it.title })
            assertTrue(b.annotations().allBookmarks().single().bookId == restored.id)
            assertTrue(File(dest.filesDir, "books/from-backup.txt").exists())
            assertTrue(result.rows >= 2)
        } finally { a.close(); b.close(); root.deleteRecursively() }
    }

    @Test fun sameBookIdentityKeepsLocalRowAndRestoresItsAnnotations() = runBlocking {
        val root = File(app.cacheDir, "backup-safe-${UUID.randomUUID()}"); val source = context(File(root, "a")); val dest = context(File(root, "b"))
        val a = YomuDatabase.build(source, true); val b = YomuDatabase.build(dest, true)
        try {
            val saved = File(source.filesDir, "books/from-backup.txt").apply { parentFile.mkdirs(); writeText("backup content") }
            val backupId = book(a, saved, "same")
            a.annotations().insertBookmark(BookmarkEntity(0, backupId, "{}", "backup bookmark", 0f, 1))
            val archive = ByteArrayOutputStream().also { BackupManager(source, a, AppSettings(source)).create(it, true) }.toByteArray()
            val existing = File(dest.filesDir, "books/existing.txt").apply { parentFile.mkdirs(); writeText("backup content") }
            book(b, existing, "same")
            val result = BackupManager(dest, b, AppSettings(dest)).restore(archive.inputStream())
            // The same book (same file hash) at the same id: the local row wins, its missing bookmark is restored.
            assertEquals("same", b.books().all().single().title)
            assertEquals(listOf("backup bookmark"), b.annotations().allBookmarks().map { it.title })
            assertTrue(result.skipped >= 1)
        } finally { a.close(); b.close(); root.deleteRecursively() }
    }

    @Test fun selectiveRestoreChecksFullContentBeforeRemappingBookmarks() = runBlocking {
        val root = File(app.cacheDir, "backup-selective-${UUID.randomUUID()}")
        val source = context(File(root, "a"))
        val dest = context(File(root, "b"))
        val a = YomuDatabase.build(source, true)
        val b = YomuDatabase.build(dest, true)
        try {
            val prefix = "a".repeat(1024 * 1024)
            val saved = File(source.filesDir, "books/saved.txt").apply { parentFile.mkdirs(); writeText(prefix + "A") }
            val backupId = book(a, saved, "same-prefix-hash")
            a.annotations().insertBookmark(BookmarkEntity(0, backupId, "{}", "incoming", 0f, 1))
            val archive = ByteArrayOutputStream().also { BackupManager(source, a, AppSettings(source)).create(it, false) }.toByteArray()
            val existing = File(dest.filesDir, "books/local.txt").apply { parentFile.mkdirs(); writeText(prefix + "B") }
            val localId = book(b, existing, "same-prefix-hash")
            b.annotations().insertBookmark(BookmarkEntity(0, localId, "{}", "local", 0f, 2))
            val manager = BackupManager(dest, b, AppSettings(dest))
            val options = BackupOptions(categories = setOf(BackupCategory.ANNOTATIONS))
            assertEquals(1, manager.restore(archive.inputStream(), options).skipped)
            assertEquals(listOf("local"), b.annotations().allBookmarks().map { it.title })
            assertTrue(runCatching { manager.restore(archive.inputStream(), options.copy(merge = false)) }.exceptionOrNull() is IOException)
            assertEquals(listOf("local"), b.annotations().allBookmarks().map { it.title })

            val full = ByteArrayOutputStream().also { BackupManager(source, a, AppSettings(source)).create(it, true) }
            val legacy = ByteArrayOutputStream()
            ZipInputStream(full.toByteArray().inputStream()).use { input ->
                ZipOutputStream(legacy).use { output ->
                    while (true) {
                        val e = input.nextEntry ?: break
                        output.putNextEntry(ZipEntry(e.name))
                        if (e.name == "backup.json") {
                            val json = input.readBytes().decodeToString().replace(Regex(""","contentSha256":"[0-9a-f]{64}""""), "")
                            output.write(json.toByteArray())
                        } else input.copyTo(output)
                        output.closeEntry()
                    }
                }
            }
            existing.writeText(prefix + "A")
            manager.restore(legacy.toByteArray().inputStream(), options)
            assertEquals(2, b.annotations().allBookmarks().size)
            manager.restore(archive.inputStream(), options)
            assertEquals(listOf("incoming", "local"), b.annotations().allBookmarks().map { it.title }.sorted())
            assertTrue(b.annotations().allBookmarks().all { it.bookId == localId })
        } finally {
            a.close()
            b.close()
            root.deleteRecursively()
        }
    }

    @Test fun replacingBooksCannotEraseAnnotationsOutsideTheSelectedCategories() = runBlocking {
        val root = File(app.cacheDir, "backup-selective-replace-${UUID.randomUUID()}")
        val source = context(File(root, "a"))
        val dest = context(File(root, "b"))
        val a = YomuDatabase.build(source, true)
        val b = YomuDatabase.build(dest, true)
        try {
            val saved = File(source.filesDir, "saved.txt").apply { writeText("incoming book") }
            book(a, saved, "incoming")
            val archive = ByteArrayOutputStream().also { BackupManager(source, a, AppSettings(source)).create(it, false) }
            val existing = File(dest.filesDir, "local.txt").apply { writeText("local book") }
            val localId = book(b, existing, "local")
            b.annotations().insertBookmark(BookmarkEntity(0, localId, "{}", "keep this", 0f, 2))
            val options = BackupOptions(merge = false, categories = setOf(BackupCategory.BOOKS))
            val result = runCatching { BackupManager(dest, b, AppSettings(dest)).restore(archive.toByteArray().inputStream(), options) }
            assertTrue(result.exceptionOrNull() is IOException)
            assertEquals("local", b.books().all().single().title)
            assertEquals("keep this", b.annotations().allBookmarks().single().title)
        } finally {
            a.close()
            b.close()
            root.deleteRecursively()
        }
    }

    @Test fun unsafeArchivePathCannotOverwriteSyncState() = runBlocking {
        val root = File(app.cacheDir, "backup-safe-${UUID.randomUUID()}"); val dest = context(root)
        val db = YomuDatabase.build(dest, true)
        try {
            val sync = File(dest.filesDir, "sync/base.json").apply { parentFile.mkdirs(); writeText("original") }
            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { z ->
                z.putNextEntry(ZipEntry("backup.json")); z.write("{\"format\":\"yomu-backup\",\"version\":1,\"tables\":{}}".toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("files/books/../sync/base.json")); z.write("changed".toByteArray()); z.closeEntry()
            }
            assertTrue(runCatching { BackupManager(dest, db, AppSettings(dest)).restore(out.toByteArray().inputStream()) }.exceptionOrNull() is IOException)
            assertEquals("original", sync.readText())
        } finally { db.close(); root.deleteRecursively() }
    }

    @Test fun unselectedArchiveFileCountsTowardRestoreBudget() = runBlocking {
        val root = File(app.cacheDir, "backup-skipped-entry-${UUID.randomUUID()}")
        val dest = context(root)
        val db = YomuDatabase.build(dest, true)
        try {
            val output = ByteArrayOutputStream()
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("backup.json"))
                zip.write("""{"format":"yomu-backup","version":1,"tables":{}}""".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("files/books/book.txt"))
                zip.write(byteArrayOf(1, 2, 3, 4))
                zip.closeEntry()
            }
            val manager = BackupManager(dest, db, AppSettings(dest))
            val options = BackupOptions(categories = setOf(BackupCategory.BOOKS))
            val archive = output.toByteArray()
            val failed = runCatching { manager.restore(archive.inputStream(), options, null, 3) }

            assertEquals("Backup files are too large", failed.exceptionOrNull()?.message)
            assertFalse(dest.filesDir.listFiles().orEmpty().any { it.name.startsWith(".yomu-restore-") })
            assertEquals(0, manager.restore(archive.inputStream(), options, null, 4).files)
        } finally {
            db.close()
            root.deleteRecursively()
        }
    }

    @Test fun failedSyncResetIsReportedAndDoesNotSkipRestoringSettings() = runBlocking {
        val root = File(app.cacheDir, "backup-sync-reset-${UUID.randomUUID()}")
        val dest = context(root)
        val db = YomuDatabase.build(dest, true)
        try {
            val settings = AppSettings(dest)
            settings.haptics.set(true)
            val blocker = File(dest.filesDir, "sync/base.json/child").apply { parentFile!!.mkdirs(); writeText("blocked") }
            val output = ByteArrayOutputStream()
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry("backup.json"))
                val manifest = """{"format":"yomu-backup","version":1,"settings":{"haptics":{"t":"b","v":false}}}"""
                zip.write(manifest.toByteArray())
                zip.closeEntry()
            }

            val manager = BackupManager(dest, db, settings)
            val archive = output.toByteArray()
            val options = BackupOptions(categories = setOf(BackupCategory.SETTINGS))
            val result = manager.restore(archive.inputStream(), options)

            assertFalse(result.syncReset)
            assertEquals(true, result.settingsApplied)
            assertFalse(settings.haptics.get())
            assertTrue(blocker.delete())

            assertTrue(result.canRetry)
            settings.haptics.set(true)
            val retry = manager.retryRestoreFollowUp(result)
            assertTrue(retry.syncReset)
            assertEquals(true, retry.settingsApplied)
            assertFalse(retry.canRetry)
            assertTrue(settings.haptics.get())
        } finally {
            db.close()
            root.deleteRecursively()
        }
    }

    @Test fun cancellingPreparationChangesNothingAndTheArchiveCanBeRestoredAgain() = runBlocking {
        val root = File(app.cacheDir, "backup-cancel-${UUID.randomUUID()}")
        val source = context(File(root, "a")); val dest = context(File(root, "b"))
        val a = YomuDatabase.build(source, true); val b = YomuDatabase.build(dest, true)
        try {
            val original = File(source.filesDir, "books/cancelled.txt").apply { parentFile.mkdirs(); writeText("backup content") }
            book(a, original, "backup")
            val archive = ByteArrayOutputStream().also { BackupManager(source, a, AppSettings(source)).create(it, true) }.toByteArray()
            val manager = BackupManager(dest, b, AppSettings(dest))
            val options = BackupOptions(categories = setOf(BackupCategory.BOOKS, BackupCategory.FILES))

            val cancelled = RestoreControl()
            assertTrue(cancelled.cancel())
            val failure = runCatching { manager.restore(archive.inputStream(), options, null, cancelled) }.exceptionOrNull()
            assertTrue("a cancelled preparation stops the restore: $failure", failure is kotlinx.coroutines.CancellationException)
            assertEquals(0, b.books().all().size)
            assertFalse(File(dest.filesDir, "books/cancelled.txt").exists())
            assertFalse("staging is removed", dest.filesDir.listFiles().orEmpty().any { it.name.startsWith(".yomu-restore-") })

            // The same archive restores after the user starts over; the cancel of the finished restore is refused.
            val control = RestoreControl()
            val result = manager.restore(archive.inputStream(), options, null, control)
            assertEquals(1, result.files)
            assertEquals(RestorePhase.APPLYING, control.phase.value)
            assertFalse("a restore that already published cannot be cancelled", control.cancel())
            assertEquals("backup content", File(dest.filesDir, "books/cancelled.txt").readText())
        } finally { a.close(); b.close(); root.deleteRecursively() }
    }
}
