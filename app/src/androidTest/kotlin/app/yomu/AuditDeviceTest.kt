package app.yomu

import android.util.Log
import androidx.lifecycle.viewModelScope
import app.yomu.core.database.BookEntity
import app.yomu.core.database.HighlightEntity
import app.yomu.data.library.LibraryTabs
import app.yomu.data.glossary.GlossaryRepository
import app.yomu.domain.glossary.GlossaryIndex
import app.yomu.data.repository.AnnotationRepositoryImpl
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.feature.library.LibraryViewModel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.ChapterEntity
import app.yomu.core.database.DownloadTaskEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.repository.toDomain
import app.yomu.domain.catalog.ChapterOrder
import app.yomu.feature.settings.UpdateDownloader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.koin.core.context.GlobalContext
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.measureTimeMillis

/** Real SQLite and app repositories, with a disposable database and preferences. */
class AuditDeviceTest {
    @Test fun updateIntentExposesReadableApkThroughFileProvider() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = UpdateDownloader.dir(context).apply { mkdirs() }
        val file = File.createTempFile("update-test-", ".apk", dir)
        try {
            file.writeText("apk")
            val intent = UpdateDownloader.installIntent(context, file)
            val uri = checkNotNull(intent.data)
            assertEquals("application/vnd.android.package-archive", intent.type)
            assertEquals("content", uri.scheme)
            assertEquals("${context.packageName}.files", uri.authority)
            val grant = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            assertEquals(grant, intent.flags and grant)
            assertEquals("apk", context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() })
        } finally {
            file.delete()
        }
    }

    @Test fun progressAndQueue() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "audit-${System.nanoTime()}"
        val prefs = File(context.cacheDir, "$name.preferences_pb")
        val scope = CoroutineScope(Dispatchers.IO)
        val scans = AtomicInteger()
        val highlights = AtomicInteger()
        val settings = AppSettings(PreferenceDataStoreFactory.create(scope = scope) { prefs })
        val db = Room.databaseBuilder(context, YomuDatabase::class.java, name)
            .setQueryCallback(RoomDatabase.QueryCallback { sql, _ ->
                if (sql.contains("SELECT * FROM highlights", ignoreCase = true)) highlights.incrementAndGet()
                if (sql.contains("FROM chapters WHERE itemId", ignoreCase = true)) scans.incrementAndGet()
            }, java.util.concurrent.Executor { it.run() }).build()
        try {
            val repo = CatalogRepository(context, db, GlobalContext.get().get(), settings, { error("offline") })
            checkProgress(db, repo, settings, scans)
            checkQueue(db)
            checkLibrary(db, repo, settings, highlights)
            checkNovel(db, repo, settings)
            checkGlossary(db)
        } finally {
            db.close()
            context.deleteDatabase(name)
            scope.cancel()
            prefs.delete()
        }
    }

    private suspend fun checkProgress(db: YomuDatabase, repo: CatalogRepository, settings: AppSettings, scans: AtomicInteger) {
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
        val chapters = (1..5000).map { n ->
            ChapterEntity(
                itemId = id, url = "/c$n", name = "Chapter $n", number = n.toFloat(), scanlator = if (n % 4 == 0) "Beta Scans" else "Alpha Group",
                uploadDate = now - (5000 - n) * day, read = n <= 4, bookmarked = n == 6, lastPageRead = if (n == 5) 7 else 0,
                downloaded = n == 5 || n == 6, localPath = null, isNew = false, sourceOrder = 5000 - n, fetchedAt = now,
                lastReadAt = if (n <= 4) now - n * 3_600_000L else null,
            )
        }
        db.catalog().insertChapters(chapters)
        val dao = db.catalog()
        val chapter = dao.chapters(id).first { !it.read }.id
        repo.saveProgress(chapter, 0, false)
        scans.set(0)
        // Replay the previous full-snapshot transaction for a same-device comparison.
        val baseline = measureTimeMillis {
            repeat(100) { page ->
                db.withTransaction {
                    val item = dao.chapter(chapter)!!.itemId
                    dao.saveProgress(chapter, page, System.currentTimeMillis(), false)
                    val reading = ChapterOrder.reading(dao.chapters(item).map { it.toDomain() })
                    dao.snapshotChapterCount(item, ChapterOrder.slots(reading).size)
                }
            }
        }
        assertEquals(100, scans.getAndSet(0))
        val current = measureTimeMillis { repeat(100) { repo.saveProgress(chapter, it + 100, false) } }
        Log.i("YomuAudit", "5000 chapters, 100 writes, baseline=$baseline ms current=$current ms scans=${scans.get()}")
        assertEquals(0, scans.get())
        assertEquals(199, dao.chapter(chapter)!!.lastPageRead)
        settings.incognito.set(true)
        repo.saveProgress(chapter, 200, true)
        assertEquals(199, dao.chapter(chapter)!!.lastPageRead)
        settings.incognito.set(false)
        val original = dao.chapter(chapter)!!
        dao.insertChapters(listOf(original.copy(id = 0, url = "/alternative", scanlator = "Alternative")))
        val alternative = dao.chapters(id).single { it.url == "/alternative" }
        val events = mutableListOf<CatalogRepository.ChaptersRead>()
        repo.chaptersReadListeners.add { events.add(it) }
        repeat(2) { repo.saveProgress(chapter, 200, true) }
        repo.setRead(listOf(chapter), true)
        assertEquals(1, events.size)
        assertEquals(chapter, events.single().finishedChapterId)
        assertEquals(setOf(chapter, alternative.id), events.single().chapterIds)
        assertEquals(true, dao.chapter(alternative.id)!!.read)

        val otherId = dao.insert(dao.get(id)!!.copy(id = 0, url = "/second"))
        dao.insertChapters(listOf(original.copy(id = 0, itemId = otherId, url = "/second/one")))
        val other = dao.chapters(otherId).single().id
        val bulk = dao.chapters(id).filterNot { it.read }.take(1000).map { it.id }
        events.clear()
        repo.setRead(bulk + other + other, true)
        assertEquals(2, events.size)
        assertEquals(bulk.toSet(), events.single { it.itemId == id }.chapterIds)
        assertEquals(setOf(other), events.single { it.itemId == otherId }.chapterIds)
        repo.setRead(bulk + other, true)
        assertEquals(2, events.size)
    }

    private suspend fun book(db: YomuDatabase, id: Long) = db.books().insert(
        BookEntity(
            id = id, title = "Book $id", sortTitle = "Book $id", authorsText = "", seriesName = null, seriesId = null,
            seriesIndex = null, language = "en", description = null, publisher = null, format = "EPUB",
            uri = "file:///book/$id", isLinked = false, fileSize = 1, fileHash = null, coverPath = null,
            status = "READING", isManga = false, addedAt = 1, lastReadAt = null, progress = 0f,
            readerSettingsJson = null,
        ),
    )


    private suspend fun checkLibrary(
        db: YomuDatabase,
        catalog: CatalogRepository,
        settings: AppSettings,
        highlights: AtomicInteger,
    ) = coroutineScope {
        db.withTransaction {
            for (id in 1L..1000L) book(db, id)
            repeat(50) { batch ->
                db.annotations().insertHighlights(List(1000) { n ->
                    HighlightEntity(bookId = n.toLong() + 1, locatorJson = "{}", chapter = 0,
                        text = "marker $batch $n", color = "YELLOW", style = "HIGHLIGHT", isQuote = false,
                        isFavorite = false, tags = "", note = null, createdAt = 1, updatedAt = 1)
                })
            }
        }
        val koin = GlobalContext.get()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vm = LibraryViewModel(context, BookRepositoryImpl(context, db, koin.get()), koin.get(), settings,
            LibraryTabs(db), catalog, koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), AnnotationRepositoryImpl(db))
        val collecting = launch { vm.paged.collect {} }
        try {
            withTimeout(15000) { vm.visibleTotal.first { it == 1000 } }
            delay(600)
            assertEquals(0, highlights.get())
            vm.setSearch("Book")
            delay(600)
            assertEquals(0, highlights.get())
            vm.setSearch("notes:marker")
            withTimeout(15000) { while (highlights.get() == 0) delay(50) }
            assertEquals(1, highlights.get())
            Log.i("YomuAudit", "1000 books, 50000 highlights, scans empty=0 title=0 notes=1")
            vm.setSearch("")
        } finally {
            collecting.cancelAndJoin()
            vm.viewModelScope.cancel()
        }
    }

    private suspend fun checkGlossary(db: YomuDatabase) {
        val repo = GlossaryRepository(db)
        val csv = buildString {
            appendLine("term,translation,note")
            repeat(10_000) { appendLine("Term $it,Translation $it,\"First line\nSecond line\"") }
        }
        val elapsed = measureTimeMillis {
            val parsed = GlossaryIndex.parseImport(csv)
            assertEquals(10_000, parsed.entries.size)
            val preview = repo.preview(parsed, 1L, replace = true)
            assertEquals(0, db.glossary().forBook(1L).size)
            assertEquals(10_000, repo.confirm(preview).added)
        }
        assertEquals(10_000, db.glossary().forBook(1L).size)
        assertEquals(0, db.glossary().forBook(2L).size)
        Log.i("YomuAudit", "10000 multiline terms, parse + preview + commit=$elapsed ms")
    }

    private suspend fun checkNovel(db: YomuDatabase, repo: CatalogRepository, settings: AppSettings) {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val id = db.catalog().insert(
            CatalogItemEntity(
                sourceId = 987654321L, url = "/title/novel", title = "Retention",
                author = "Test Author", artist = null, description = "A made-up title for screenshots of the catalog screens.",
                genres = "Action,Comedy,Slice of Life", status = 1, coverUrl = null, type = "NOVEL", favorite = true, categoryId = null,
                addedAt = now - 30 * day, lastUpdateAt = now - day, initialized = true,
            ),
        )
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("window", ".html", context.cacheDir)
        try {
            file.writeText("<html><body>" + (1..500).joinToString("") {
                "<p>Marker $it. This is the text used to check the chapter offset on a physical device.</p>"
            } + "</body></html>")
            db.catalog().insertChapters(listOf(ChapterEntity(
                itemId = id, url = "/chapter", name = "Position", number = 1f, scanlator = null,
                uploadDate = now, read = false, bookmarked = false, lastPageRead = 0,
                downloaded = true, localPath = file.path, isNew = false, sourceOrder = 0,
                fetchedAt = now, lastReadAt = null,
            )))
            val chapter = db.catalog().chapters(id).single().id
            exerciseNovel(context, db, repo, settings, chapter)
        } finally { file.delete() }
    }

    private suspend fun checkQueue(db: YomuDatabase) {
        val dao = db.downloads()
        db.withTransaction {
            repeat(10003) { n ->
                dao.insert(DownloadTaskEntity(
                    kind = "BOOK", title = "Task $n", url = "/$n", headersJson = null,
                    status = if (n < 10000) "DONE" else "RUNNING", bytesDownloaded = 50, bytesTotal = 100,
                    pagesDone = 0, pagesTotal = 0, error = null, chapterId = null, itemId = null, sourceId = null,
                    destPath = null, mimeType = null, createdAt = n.toLong(), updatedAt = n.toLong(),
                ))
            }
        }
        val full = List(11) { measureTimeMillis { assertEquals(10003, dao.observeAll().first().size) } }
        val narrow = List(11) { measureTimeMillis { assertEquals(3, dao.observeProgress().first().count { it.status == "RUNNING" }) } }
        Log.i("YomuAudit", "10000 history, 3 active, full median=${full.sorted()[5]} ms summary median=${narrow.sorted()[5]} ms")
    }
}
