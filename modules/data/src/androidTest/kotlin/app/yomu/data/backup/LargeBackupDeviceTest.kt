package app.yomu.data.backup

import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.ChapterEntity
import app.yomu.core.database.SourceEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * On-device stress test for issue #81: verifies that creating, previewing, and restoring (replace + merge)
 * a large library (50,000 chapters) succeeds on real Android ART without exhausting the heap.
 */
@RunWith(AndroidJUnit4::class)
class LargeBackupDeviceTest {
    private val appContext = InstrumentationRegistry.getInstrumentation().targetContext

    private fun isolatedContext(root: File): Context = object : ContextWrapper(appContext) {
        override fun getFilesDir() = File(root, "files").apply { mkdirs() }
        override fun getCacheDir() = File(root, "cache").apply { mkdirs() }
    }

    @Test
    fun largeLibraryCreatePreviewReplaceAndMergeRestoreOnDevice(): Unit = runBlocking {
        val root = File(appContext.cacheDir, "large-backup-device-${UUID.randomUUID()}").apply { mkdirs() }
        val srcCtx = isolatedContext(File(root, "src"))
        val dstCtx = isolatedContext(File(root, "dst"))
        val srcDb = Room.databaseBuilder(srcCtx, YomuDatabase::class.java, File(root, "src.db").absolutePath).build()
        val dstDb = Room.databaseBuilder(dstCtx, YomuDatabase::class.java, File(root, "dst.db").absolutePath).build()
        val settings = AppSettings(srcCtx)
        try {
            val chapterCount = 50_000
            srcDb.sources().upsert(
                SourceEntity(
                    id = 500L,
                    name = "StressSource",
                    lang = "en",
                    kind = "mangadex",
                    pinned = false,
                    enabled = true,
                    configJson = null,
                    lastUsedAt = 1L,
                ),
            )
            val itemId = srcDb.catalog().insert(
                CatalogItemEntity(
                    sourceId = 500L,
                    url = "/manga/stress",
                    title = "Stress \"Title\" — 物語",
                    author = "Author",
                    artist = null,
                    description = "Desc\nLine 2",
                    genres = "Action,Drama",
                    status = 1,
                    coverUrl = null,
                    type = "MANGA",
                    favorite = true,
                    categoryId = null,
                    addedAt = 100L,
                    lastUpdateAt = 200L,
                    initialized = true,
                ),
            )

            // Insert 50,000 chapters in batches of 1,000.
            for (start in 1..chapterCount step 1000) {
                val end = minOf(start + 999, chapterCount)
                val batch = (start..end).map { i ->
                    ChapterEntity(
                        itemId = itemId,
                        url = "/ch/$i",
                        name = "Chapter $i — 話",
                        number = i.toFloat(),
                        scanlator = if (i % 2 == 0) "GroupA" else null,
                        uploadDate = 1_700_000_000_000L + i,
                        read = i % 3 == 0,
                        bookmarked = i % 11 == 0,
                        lastPageRead = i % 30,
                        downloaded = false,
                        localPath = null,
                        isNew = false,
                        sourceOrder = i,
                        fetchedAt = 1_700_000_100_000L,
                        lastReadAt = if (i % 3 == 0) 1_700_000_200_000L else null,
                    )
                }
                srcDb.catalog().insertChapters(batch)
            }

            val backupFile = File(root, "large.yomubackup")
            val t0 = System.currentTimeMillis()
            backupFile.outputStream().use { out ->
                BackupManager(srcCtx, srcDb, settings).create(out, includeFiles = false)
            }
            val createMs = System.currentTimeMillis() - t0
            assertTrue("Backup archive should be non-empty", backupFile.length() > 10_000L)

            val t1 = System.currentTimeMillis()
            val filePreview = BackupManager.previewFile(backupFile)
            val previewFileMs = System.currentTimeMillis() - t1
            val zipPreview = backupFile.inputStream().use { BackupManager.previewZip(it) }
            assertEquals(filePreview.fingerprint, zipPreview.fingerprint)
            assertEquals(chapterCount + 2, filePreview.categories[BackupCategory.CATALOG])

            val t2 = System.currentTimeMillis()
            val restored = backupFile.inputStream().use { input ->
                BackupManager(dstCtx, dstDb, settings).restore(
                    input = input,
                    options = BackupOptions(merge = false),
                    expectedFingerprint = filePreview.fingerprint,
                )
            }
            val restoreMs = System.currentTimeMillis() - t2
            assertEquals(chapterCount + 2, restored.rows)
            val restoredCount = dstDb.openHelper.readableDatabase.query("SELECT COUNT(*) FROM chapters").use { c ->
                c.moveToFirst()
                c.getInt(0)
            }
            assertEquals(chapterCount, restoredCount)

            // Merge restore onto the already-populated 50,000-chapter database exercises identityIndex() at scale.
            val t3 = System.currentTimeMillis()
            val merged = backupFile.inputStream().use { input ->
                BackupManager(dstCtx, dstDb, settings).restore(
                    input = input,
                    options = BackupOptions(merge = true),
                    expectedFingerprint = filePreview.fingerprint,
                )
            }
            val mergeMs = System.currentTimeMillis() - t3
            assertEquals(0, merged.rows)
            assertEquals(chapterCount + 2, merged.skipped)

            val rt = Runtime.getRuntime()
            val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
            Log.i(
                "LargeBackupDeviceTest",
                "50k chapters OK: size=${backupFile.length() / 1024}KB create=${createMs}ms preview=${previewFileMs}ms restore=${restoreMs}ms merge=${mergeMs}ms heapUsed=${usedMb}MB",
            )
        } finally {
            srcDb.close()
            dstDb.close()
            root.deleteRecursively()
        }
    }
}
