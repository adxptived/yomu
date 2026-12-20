package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.ChapterEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Exercise the production Koin registration against real Room rows and owned chapter files. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class AuditRetentionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun resetState() = resetScreenState()

    @After
    fun tearDown() {
        stopKoin()
    }

    private fun seed(): Long = runBlocking {
        val db = GlobalContext.get().get<YomuDatabase>()
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val id = db.catalog().insert(
            CatalogItemEntity(
                sourceId = 987654321L, url = "/title/smoke", title = "Retention",
                author = "Test Author", artist = null, description = "A made-up title for screenshots of the catalog screens.",
                genres = "Action,Comedy,Slice of Life", status = 1, coverUrl = null, type = "MANGA", favorite = true, categoryId = null,
                addedAt = now - 30 * day, lastUpdateAt = now - day, initialized = true,
            ),
        )
        val chapters = (1..12).map { n ->
            ChapterEntity(
                itemId = id, url = "/c$n", name = "Chapter $n", number = n.toFloat(), scanlator = if (n % 4 == 0) "Beta Scans" else "Alpha Group",
                uploadDate = now - (12 - n) * day, read = n <= 4, bookmarked = n == 6, lastPageRead = if (n == 5) 7 else 0,
                downloaded = n == 5 || n == 6, localPath = null, isNew = false, sourceOrder = 12 - n, fetchedAt = now,
                lastReadAt = if (n <= 4) now - n * 3_600_000L else null,
            )
        }
        db.catalog().insertChapters(chapters)
        id
    }

    private val koin get() = GlobalContext.get()
    private val db get() = koin.get<YomuDatabase>()
    private val settings get() = koin.get<AppSettings>()
    private val downloads get() = koin.get<app.yomu.data.download.DownloadRepository>()
    private val catalog get() = koin.get<app.yomu.data.catalog.CatalogRepository>()

    private suspend fun fixture(): Pair<ChapterEntity, java.io.File> {
        val id = seed()
        val wrong = db.catalog().chapter(id)!!
        val actual = db.catalog().chapters(id).first { it.id != id && !it.read && !it.bookmarked && !it.downloaded }
        val file = java.io.File(downloads.chaptersDir, "987654321/Retention/${wrong.name} [${wrong.id}].cbz").apply {
            parentFile!!.mkdirs()
            writeText("fixture")
        }
        db.catalog().setRead(listOf(wrong.id), false)
        db.catalog().setBookmarked(listOf(wrong.id), false)
        db.catalog().setDownloaded(wrong.id, true, file.path)
        return actual to file
    }

    @Test fun unrelatedChapter() = runBlocking {
        val (actual, file) = fixture()
        settings.autoDeleteRead.set(true)
        val target = java.io.File(file.parentFile, "${actual.name} [${actual.id}].cbz").apply { writeText("target") }
        db.catalog().setDownloaded(actual.id, true, target.path)
        catalog.setRead(listOf(actual.id), true)
        kotlinx.coroutines.withTimeout(5000) {
            while (db.catalog().chapter(actual.id)!!.downloaded) kotlinx.coroutines.delay(50)
        }
        assertFalse(target.exists())
        assertTrue("Unread file disappeared", file.exists())
    }

    @Test fun explicitDeleteRead() = runBlocking {
        val (actual, file) = fixture()
        settings.downloadMaxMb.set(1)
        java.io.RandomAccessFile(file, "rw").use { it.setLength(2L * 1024 * 1024) }
        downloads.deleteReadDownloads(actual.itemId)
        assertTrue("Unread file disappeared", file.exists())
    }

    @Test fun undoReadProtectsFileEvenWhenTheLimitIsExceeded() = runBlocking {
        val (actual, file) = fixture()
        val wrong = actual.itemId
        settings.downloadMaxMb.set(1)
        settings.autoDeleteRead.set(true)
        settings.downloadKeepLast.set(0)
        java.io.RandomAccessFile(file, "rw").use { it.setLength(2L * 1024 * 1024) }
        db.catalog().setRead(listOf(wrong), true)
        val preview = downloads.retentionPreview()
        assertTrue(wrong in preview.plan.delete)
        db.catalog().setRead(listOf(wrong), false)
        assertTrue(wrong in downloads.retentionPreview().plan.delete)
        downloads.applyRetention(preview)
        assertTrue(file.exists())
        assertTrue(db.catalog().chapter(wrong)!!.downloaded)
    }

    @Test fun newestChapter() = runBlocking {
        val (actual, file) = fixture()
        settings.autoDeleteRead.set(true)
        settings.downloadKeepLast.set(3)
        db.catalog().setRead(listOf(actual.itemId), true)
        assertTrue(downloads.retentionPreview().plan.delete.isEmpty())
        downloads.onChapterRead(actual.itemId)
        assertTrue("Protected file disappeared", file.exists())
    }
}
