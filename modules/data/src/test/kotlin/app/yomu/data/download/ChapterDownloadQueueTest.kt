package app.yomu.data.download

import android.content.Context
import androidx.work.Configuration
import androidx.work.WorkManager
import app.yomu.core.database.CatalogCollectionCrossRef
import app.yomu.core.database.CollectionEntity
import app.yomu.core.database.DownloadTaskEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkClients
import app.yomu.data.R
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.catalog.TitleUpdate
import app.yomu.data.catalog.UpdateCheckResult
import app.yomu.data.library.ImportService
import app.yomu.data.source.SourceManager
import app.yomu.domain.model.ChapterInfo
import app.yomu.domain.model.DownloadStatus
import app.yomu.source.CatalogSource
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.Page
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.Collections
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Chapter downloads end to end against a fake site: one release per chapter, "move to top", retries of transient
 * errors, error pages that must not be saved as manga pages, CBZ packing without leftovers — and the chapter sync that
 * keeps read marks when a source glitches or changes its addresses, feeding "download new chapters".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChapterDownloadQueueTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var server: MockWebServer
    private lateinit var db: YomuDatabase
    private lateinit var settings: AppSettings
    private lateinit var catalog: CatalogRepository
    private lateinit var downloads: DownloadRepository
    private lateinit var source: FakeSource
    private lateinit var sources: SourceManager
    private val requests: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val flaky = HashSet<String>()

    @Before
    fun setUp(): Unit = runBlocking {
        // Workers must not race the queue processed by the test itself.
        runCatching { WorkManager.initialize(context, Configuration.Builder().setExecutor { }.build()) }
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.url.encodedPath
                    requests += path
                    return when {
                        // Chapter 3 is behind a verification page: HTML instead of the image.
                        path.startsWith("/img/c3/") -> MockResponse.Builder().code(200).setHeader("Content-Type", "text/html")
                            .body("<!doctype html><html><body>Checking your browser…</body></html>").build()
                        // The second page of chapter 2 fails once with 503.
                        path == "/img/c2/1.png" && synchronized(flaky) { flaky.add(path) } -> MockResponse.Builder().code(503).build()
                        else -> MockResponse.Builder().code(200).setHeader("Content-Type", "image/png")
                            .body(Buffer().write(PNG).writeByte(path.substringAfterLast('/').substringBefore('.').toIntOrNull() ?: 0)).build()
                    }
                }
            }
            start()
        }
        db = YomuDatabase.build(context, inMemory = true)
        settings = AppSettings(context).apply {
            resetAll()
            maxParallelDownloads.set(1) // one after another: the order of requests shows the queue order
            packCbz.set(true)
            downloadRetries.set(0)
        }
        source = FakeSource(server.url("/").toString().trimEnd('/'))
        sources = mockk<SourceManager>(relaxed = true)
        every { sources.get(any()) } answers {
            when (firstArg<Long>()) {
                FakeSource.ID -> source
                else -> null
            }
        }
        val net = NetworkClients(context)
        catalog = CatalogRepository(context, db, sources, settings, { net.client })
        downloads = DownloadRepository(context, db, settings, net, catalog, mockk<ImportService>(relaxed = true))
    }

    @After
    fun tearDown() {
        db.close()
        server.close()
    }

    @Test
    fun downloadsOneReleasePerChapterWithRetriesAndValidation(): Unit = runBlocking {
        val entryId = addTitle()
        val c1 = chapter(entryId, "/c1")
        val c2 = chapter(entryId, "/c2")
        val c3 = chapter(entryId, "/c3")

        // Chapter 2 exists twice (two groups): only the release of the group the title is read in is queued.
        assertEquals(3, downloads.enqueueUnread(entryId))
        assertNull(task(chapter(entryId, "/c2b").id))
        // Queued again: nothing new.
        assertEquals(0, downloads.enqueueUnread(entryId))
        downloads.moveToTop(listOf(task(c3.id)!!.id))

        downloads.runQueue { }

        // Chapter 3 went first (moved to the top) and failed with an understandable reason instead of saving HTML.
        assertTrue(requests.first().startsWith("/img/c3/"))
        val failed = task(c3.id)!!
        assertEquals(DownloadStatus.FAILED.name, failed.status)
        assertEquals(context.getString(R.string.download_error_not_image), failed.error)
        assertFalse(chapter(entryId, "/c3").downloaded)

        // Chapter 2 survived the 503 (retried) and both chapters were packed into complete CBZ files.
        assertEquals(2, requests.count { it == "/img/c2/1.png" })
        listOf(c1, c2).forEach { c ->
            assertEquals(DownloadStatus.DONE.name, task(c.id)!!.status)
            val saved = chapter(entryId, c.url)
            assertTrue(saved.downloaded)
            val cbz = File(saved.localPath!!)
            assertTrue("not a CBZ: $cbz", cbz.name.endsWith(".cbz") && cbz.exists())
            ZipFile(cbz).use { zip ->
                val names = zip.entries().toList().map { it.name }.sorted()
                assertEquals(listOf("000.png", "001.png", "002.png", "ComicInfo.xml"), names)
            }
            // No half-written archive and no page folder left behind.
            assertFalse(File(cbz.path + ".part").exists())
            assertFalse(File(cbz.parentFile, cbz.nameWithoutExtension + ".tmp").exists())
        }

        // "Retry failed" puts the failed chapter back into the queue; "delete read" keeps unread downloads.
        downloads.retryFailed()
        assertEquals(DownloadStatus.QUEUED.name, task(c3.id)!!.status)
        catalog.setRead(listOf(c1.id), true)
        assertEquals(1, downloads.deleteReadDownloads(entryId))
        assertFalse(chapter(entryId, "/c1").downloaded)
        assertTrue(chapter(entryId, "/c2").downloaded)
    }

    @Test
    fun syncKeepsReadMarksAndFeedsAutoDownload(): Unit = runBlocking {
        val entryId = addTitle()
        catalog.setFavorite(entryId, true)
        catalog.setRead(listOf(chapter(entryId, "/c1").id), true)

        // A glitch (empty chapter list) must not wipe the chapters and their read marks.
        source.chapters = emptyList()
        assertEquals(0, catalog.refresh(entryId))
        assertEquals(4, catalog.chapters(entryId).size)

        // The site moves chapter 1 to a new address and publishes chapter 4.
        source.chapters = listOf(SChapter("/c4", "Chapter 4", 4f, scanlator = "Alpha")) + INITIAL.map { if (it.url == "/c1") it.copy(url = "/c1-new") else it }
        val result = catalog.checkUpdates()
        assertTrue(result.failed.isEmpty())
        val update = result.updated.single()
        assertEquals(listOf(chapter(entryId, "/c4").id), update.newChapterIds)
        assertTrue("read mark lost", chapter(entryId, "/c1-new").read)
        assertTrue(catalog.chapters(entryId).none { it.url == "/c1" })

        // "Download new chapters": off by default, then the new chapter is queued once.
        assertEquals(0, downloads.autoDownloadNew(result))
        settings.autoDownloadNew.set(true)
        assertEquals(1, downloads.autoDownloadNew(result))
        assertEquals(0, downloads.autoDownloadNew(result))

        // "Download ahead" while reading chapter 1: chapters 2 and 3 (one release each); chapter 4 is already queued.
        assertEquals(2, downloads.ensureAhead(entryId, chapter(entryId, "/c1-new").id, count = 3))
        val queued = db.downloads().withStatus(listOf(DownloadStatus.QUEUED.name)).mapNotNull { it.chapterId }.toSet()
        assertEquals(setOf("/c2", "/c3", "/c4").map { chapter(entryId, it).id }.toSet(), queued)
    }

    @Test
    fun fullStoragePausesTheQueue(): Unit = runBlocking {
        val entryId = addTitle()
        val c1 = chapter(entryId, "/c1")
        val c2 = chapter(entryId, "/c2")
        val c3 = chapter(entryId, "/c3")
        source.noSpaceFor = "/img/c2/"
        assertEquals(3, downloads.enqueueUnread(entryId))

        val outcome = downloads.runQueue { }

        // Chapter 1 was saved; chapter 2 hit the full storage and the rest of the queue was paused, not failed one by one.
        assertTrue(outcome.outOfSpace)
        assertFalse(outcome.waitingForNetwork)
        assertEquals(0, outcome.failed)
        assertEquals(DownloadStatus.DONE.name, task(c1.id)!!.status)
        assertEquals(DownloadStatus.PAUSED.name, task(c2.id)!!.status)
        assertEquals(context.getString(R.string.download_error_space), task(c2.id)!!.error)
        assertEquals(DownloadStatus.PAUSED.name, task(c3.id)!!.status)
        // The rest of the queue shows the reason too, not a message left from an earlier attempt.
        assertEquals(context.getString(R.string.download_error_space), task(c3.id)!!.error)
        assertFalse(requests.any { it.startsWith("/img/c3/") })

        // After freeing space, "Resume all" puts everything back into the queue.
        source.noSpaceFor = null
        downloads.resumeAll()
        assertEquals(DownloadStatus.QUEUED.name, task(c2.id)!!.status)
        assertEquals(DownloadStatus.QUEUED.name, task(c3.id)!!.status)
    }

    @Test
    fun aBusySourceDoesNotStarveAnother() = runBlocking {
        // One source with six chapters and one with a single chapter, two workers, two per source: the single task
        // must not wait for the whole other source.
        settings.maxParallelDownloads.set(2)
        source.chapters = (1..6).map { SChapter("/many$it", "Many $it", it.toFloat()) }
        val other = FakeSource(server.url("/").toString().trimEnd('/'), id = SECOND_SOURCE)
        other.chapters = listOf(SChapter("/one", "Only one", 1f))
        every { sources.get(SECOND_SOURCE) } returns other

        val busy = catalog.upsert(FakeSource.ID, SItem(url = "/many", title = "Many"))
        catalog.refresh(busy)
        val single = catalog.upsert(SECOND_SOURCE, SItem(url = "/one-title", title = "One"))
        catalog.refresh(single)
        assertEquals(6, downloads.enqueueUnread(busy))
        assertEquals(1, downloads.enqueueUnread(single))

        downloads.runQueue { }

        val otherAt = requests.indexOfFirst { it.startsWith("/img/one/") }
        val lastManyAt = requests.indexOfLast { it.startsWith("/img/many") }
        assertTrue("the single chapter of the second source never ran", otherAt >= 0)
        assertTrue("it only ran after the busy source finished", otherAt < lastManyAt)
        // Both sources finished: fairness delayed nothing permanently.
        assertEquals(0, db.downloads().withStatus(listOf(DownloadStatus.QUEUED.name, DownloadStatus.RUNNING.name, DownloadStatus.FAILED.name)).size)
    }

    @Test
    fun delayedRetryWakesForNewWorkAndPause() = runBlocking {
        val entry = addTitle()
        val ready = chapter(entry, "/c1")
        val delayed = downloads.enqueueBook("Delayed", server.url("/later.txt").toString(), "text/plain", sourceId = 999L)
        val now = System.currentTimeMillis()
        // Stay under LONG_RETRY_THRESHOLD_MS so the worker waits in-process and can wake on new work or pause.
        db.downloads().requeueAt(delayed, 1, "429", now, now + 60_000)
        val worker = async(Dispatchers.IO) { downloads.runQueue {} }
        delay(1000)
        downloads.enqueueChapters(entry, listOf(ready.id))
        withTimeout(15_000) {
            while (!catalog.chapter(ready.id)!!.downloaded) delay(25)
            assertEquals("QUEUED", db.downloads().get(delayed)!!.status)
            downloads.pause(listOf(delayed))
            worker.await()
        }
        assertFalse(requests.contains("/later.txt"))
        assertEquals("PAUSED", db.downloads().get(delayed)!!.status)
    }

    @Test
    fun summaryProjectionMatchesBatchProgressWithoutHistoryRows() = runBlocking {
        val id = downloads.enqueueBook("Current", server.url("/current").toString(), "text/plain")
        val dao = db.downloads()
        val current = dao.get(id)!!
        dao.insert(current.copy(id = 0, url = "running", status = "RUNNING", bytesDownloaded = 3L, bytesTotal = 4L))
        listOf("DONE", "DONE", "FAILED", "PAUSED", "CANCELLED").forEachIndexed { i, status ->
            dao.insert(current.copy(id = 0, url = "file/$i", status = status, updatedAt = current.createdAt + i - 1))
        }
        val rows = dao.observeProgress().first()
        assertEquals(5, rows.size)
        val projected = rows.filter { it.status in setOf("QUEUED", "PAUSED", "RUNNING") }
            .map { TaskProgress(TaskProgress.State.valueOf(it.status), it.fraction, it.createdAt, it.createdAt) }
        assertEquals(
            DownloadSummary.of(downloads.observe().first().mapNotNull(TaskProgress::of)),
            DownloadSummary.of(projected, rows.single { it.status == "DONE" }.count, rows.single { it.status == "FAILED" }.count),
        )
    }

    @Test
    fun retentionPreviewNamesFilesAndRechecksProtection() = runBlocking {
        val entryId = addTitle()
        val c1 = chapter(entryId, "/c1")
        val file = File(downloads.chaptersDir, "${FakeSource.ID}/Test Manga/${c1.name} [${c1.id}].cbz").apply {
            parentFile!!.mkdirs()
            writeBytes(ByteArray(1_024))
        }
        db.catalog().setDownloaded(c1.id, true, file.path)
        // DAO directly: the repository listener would delete the file before the preview exists.
        db.catalog().setRead(listOf(c1.id), true)
        settings.autoDeleteRead.set(true)

        val preview = downloads.retentionPreview()
        assertEquals(listOf(c1.id), preview.plan.delete)
        assertEquals("Test Manga", preview.delete.single().title)
        assertEquals(1_024L, preview.plan.bytesFreed)

        // A bookmark added after the preview protects the file when the plan is applied.
        db.catalog().setBookmarked(listOf(c1.id), true)
        assertEquals(0, downloads.applyRetention(preview.plan.delete))
        assertTrue(file.exists())

        db.catalog().setBookmarked(listOf(c1.id), false)
        db.catalog().setRead(listOf(c1.id), false)
        assertEquals(0, downloads.applyRetention(preview.plan.delete))
        assertTrue(file.exists())
        db.catalog().setRead(listOf(c1.id), true)
        assertEquals(1, downloads.applyRetention(preview.plan.delete))
        assertFalse(file.exists())
        assertFalse(catalog.chapter(c1.id)!!.downloaded)
    }

    @Test
    fun autoDownloadHonoursItsShelfScopeAndDownloadAheadAfterReading() = runBlocking {
        val entryId = addTitle()
        catalog.setFavorite(entryId, true)
        val shelf = db.collections().insert(CollectionEntity(name = "Auto", sortOrder = 1))
        val other = db.collections().insert(CollectionEntity(name = "Other", sortOrder = 2))
        db.collections().addItems(listOf(CatalogCollectionCrossRef(entryId, shelf)))
        settings.autoDownloadNew.set(true)
        val newChapter = chapter(entryId, "/c1")
        val result = UpdateCheckResult(listOf(TitleUpdate(entryId, "Test Manga", listOf(newChapter.id))), emptyList(), checked = 1)

        settings.autoDownloadShelves.set(setOf(other.toString()))
        assertEquals(0, downloads.autoDownloadNew(result))
        settings.autoDownloadShelves.set(setOf(shelf.toString()))
        assertEquals(1, downloads.autoDownloadNew(result))
        downloads.clearQueue()

        // "Download ahead" after finishing a chapter uses the same event and the same scope.
        settings.autoDownloadShelves.set(emptySet())
        settings.downloadAhead.set(2)
        db.catalog().setRead(listOf(newChapter.id), true)
        downloads.onChapterRead(newChapter.id)
        val queued = db.downloads().withStatus(listOf(DownloadStatus.QUEUED.name)).mapNotNull { it.chapterId }.toSet()
        assertEquals(setOf("/c2", "/c3").map { chapter(entryId, it).id }.toSet(), queued)
    }

    @Test
    fun startupAndImmediateResumeDoNotStealAnActiveAttempt() = runBlocking {
        val entryId = addTitle()
        val chapter = chapter(entryId, "/c1")
        settings.pageDownloadThreads.set(1)
        downloads.enqueueChapters(entryId, listOf(chapter.id))
        val id = task(chapter.id)!!.id
        val writing = CompletableDeferred<Unit>()
        val unblock = CompletableDeferred<Unit>()
        source.imageGate = { url ->
            if (url.endsWith("/1.png") && writing.complete(Unit)) withContext(NonCancellable) { unblock.await() }
        }
        val initial = async(Dispatchers.IO) { downloads.runQueue {} }
        try {
            withTimeout(10_000) { writing.await() }
            downloads.resumePending()
            assertEquals(DownloadStatus.RUNNING.name, task(chapter.id)?.status)
            val pause = async(Dispatchers.IO) { downloads.pause(listOf(id)) }
            withTimeout(10_000) {
                while (task(chapter.id)?.status != DownloadStatus.PAUSED.name) delay(10)
            }
            assertFalse(pause.isCompleted)
            val resume = async(Dispatchers.IO) { downloads.resume(listOf(id)) }
            assertEquals(DownloadStatus.PAUSED.name, task(chapter.id)?.status)
            unblock.complete(Unit)
            pause.await()
            resume.await()
            initial.await()
            downloads.runQueue {}
            assertEquals(DownloadStatus.DONE.name, task(chapter.id)?.status)
            assertEquals(1, requests.count { it.endsWith("/0.png") })
        } finally {
            unblock.complete(Unit)
        }
    }

    @Test
    fun cancelAndClearWaitForTheWriterAndRemoveItsDraft() = runBlocking {
        val entryId = addTitle()
        val ids = listOf(chapter(entryId, "/c1").id, chapter(entryId, "/c2").id)
        settings.pageDownloadThreads.set(1)
        ids.forEachIndexed { index, chapterId ->
            downloads.enqueueChapters(entryId, listOf(chapterId))
            val id = task(chapterId)!!.id
            val entered = CompletableDeferred<Unit>()
            val unblock = CompletableDeferred<Unit>()
            source.imageGate = { url ->
                if (url.endsWith("/1.png") && entered.complete(Unit)) withContext(NonCancellable) { unblock.await() }
            }
            val queue = async(Dispatchers.IO) { downloads.runQueue {} }
            try {
                withTimeout(10_000) { entered.await() }
                val chapter = catalog.chapter(chapterId)!!
                val prior = File(downloads.chaptersDir, "${FakeSource.ID}/Test Manga/${chapter.name} [$chapterId].cbz")
                prior.parentFile!!.mkdirs()
                ZipOutputStream(prior.outputStream()).use { zip ->
                    zip.putNextEntry(ZipEntry("000.png"))
                    zip.write(PNG)
                }
                val priorBytes = prior.readBytes()
                val cancel = async(Dispatchers.IO) {
                    if (index == 0) downloads.cancel(listOf(id)) else downloads.clearQueue()
                }
                withTimeout(10_000) {
                    while (task(chapterId)?.status != DownloadStatus.CANCELLED.name) delay(10)
                }
                assertFalse(cancel.isCompleted)
                unblock.complete(Unit)
                cancel.await()
                queue.await()
                assertFalse(File(downloads.chaptersDir, ".staging/$id").exists())
                assertFalse(catalog.chapter(chapterId)!!.downloaded)
                assertTrue(priorBytes.contentEquals(prior.readBytes()))
                prior.delete()
            } finally {
                unblock.complete(Unit)
            }
        }
    }

    @Test
    fun deletingDownloadsWhileRepairRunsCannotPublishAnActiveChapter() = runBlocking {
        val entryId = addTitle()
        val chapter = chapter(entryId, "/c1")
        settings.pageDownloadThreads.set(1)
        downloads.enqueueChapters(entryId, listOf(chapter.id))
        val id = task(chapter.id)!!.id
        val entered = CompletableDeferred<Unit>()
        val unblock = CompletableDeferred<Unit>()
        source.imageGate = { url ->
            if (url.endsWith("/1.png") && entered.complete(Unit)) withContext(NonCancellable) { unblock.await() }
        }
        val queue = async(Dispatchers.IO) { downloads.runQueue {} }
        try {
            withTimeout(10_000) { entered.await() }
            val deleting = async(Dispatchers.IO) { downloads.deleteAllDownloads(entryId) }
            withTimeout(10_000) {
                while (task(chapter.id)?.status != DownloadStatus.CANCELLED.name) delay(10)
            }
            assertEquals(0, downloads.repairIndex().restored)
            unblock.complete(Unit)
            deleting.await()
            queue.await()
            downloads.resumePending()
            assertEquals(0, downloads.repairIndex().restored)
            assertNull(task(chapter.id))
            assertFalse(catalog.chapter(chapter.id)!!.downloaded)
            assertFalse(File(downloads.chaptersDir, ".staging/$id").exists())
            val remaining = downloads.chaptersDir.walkTopDown()
                .filter { it.isFile && it.name != ".nomedia" }
                .map { it.relativeTo(downloads.chaptersDir).path }
                .toList()
            assertEquals(emptyList<String>(), remaining)
        } finally {
            unblock.complete(Unit)
        }
    }

    @Test
    fun reorderingPagesAtTheSameCountDiscardsTheOldDraft() = runBlocking {
        checkPageResume(pack = true, order = listOf(1, 0, 2), downloadedAgain = listOf(1, 0, 2))
        checkPageResume(pack = false, order = listOf(1, 0, 2), downloadedAgain = listOf(1, 0, 2))
    }

    @Test
    fun shorteningThePageListDiscardsSurplusAndUnverifiedPages() = runBlocking {
        checkPageResume(pack = true, order = listOf(0, 1), downloadedAgain = listOf(0, 1))
        checkPageResume(pack = false, order = listOf(0, 1), downloadedAgain = listOf(0, 1))
    }

    @Test
    fun unchangedPageListKeepsCompletedPages() = runBlocking {
        checkPageResume(pack = true, order = listOf(0, 1, 2), downloadedAgain = listOf(2))
        checkPageResume(pack = false, order = listOf(0, 1, 2), downloadedAgain = listOf(2))
    }

    private suspend fun checkPageResume(pack: Boolean, order: List<Int>, downloadedAgain: List<Int>) {
        val entryId = addTitle()
        val chapter = chapter(entryId, "/c1")
        settings.packCbz.set(pack)
        settings.pageDownloadThreads.set(1)
        source.pageOrder = listOf(0, 1, 2)
        source.failPage = 2
        requests.clear()
        downloads.enqueueChapters(entryId, listOf(chapter.id))
        downloads.runQueue {}
        assertEquals(DownloadStatus.FAILED.name, task(chapter.id)?.status)

        source.pageOrder = order
        source.failPage = null
        requests.clear()
        downloads.resume(listOf(task(chapter.id)!!.id))
        downloads.runQueue {}
        assertEquals(downloadedAgain.map { "/img/c1/$it.png" }.sorted(), requests.toList().sorted())
        val path = File(chapter(entryId, "/c1").localPath!!)
        val pageNames = listOf("000.png", "001.png", "002.png").take(order.size)
        if (pack) {
            ZipFile(path).use { zip ->
                assertEquals(pageNames + "ComicInfo.xml", zip.entries().toList().map { it.name })
                assertEquals(order, pageNames.map { zip.getInputStream(zip.getEntry(it)).use { input -> input.readBytes().last().toInt() } })
                val info = zip.getInputStream(zip.getEntry("ComicInfo.xml")).bufferedReader().use { it.readText() }
                assertTrue("<PageCount>${pageNames.size}</PageCount>" in info)
            }
        } else {
            assertEquals(pageNames, path.list()!!.sorted())
            assertEquals(order, pageNames.map { File(path, it).readBytes().last().toInt() })
        }
        downloads.deleteChapterFiles(listOf(chapter.id))
    }

    @Test
    fun failedIndexWriteRollsBackCompletionAndStartupRecoversThePublishedFile() = runBlocking {
        val entryId = addTitle()
        val chapter = chapter(entryId, "/c1")
        downloads.enqueueChapters(entryId, listOf(chapter.id))
        val sql = db.openHelper.writableDatabase
        sql.execSQL(
            """CREATE TRIGGER fail_download_index BEFORE UPDATE OF downloaded ON chapters
               WHEN NEW.downloaded = 1 BEGIN SELECT RAISE(ABORT, 'index unavailable'); END""",
        )
        downloads.runQueue {}
        assertFalse(chapter(entryId, "/c1").downloaded)
        assertTrue(task(chapter.id)?.status != DownloadStatus.DONE.name)
        sql.execSQL("DROP TRIGGER fail_download_index")

        val net = NetworkClients(context)
        val restarted = DownloadRepository(context, db, settings, net, catalog, mockk<ImportService>(relaxed = true))
        requests.clear()
        restarted.resumePending()
        restarted.resumePending()
        assertTrue(chapter(entryId, "/c1").downloaded)
        assertEquals(DownloadStatus.DONE.name, task(chapter.id)?.status)
        assertEquals(chapter(entryId, "/c1").localPath, task(chapter.id)?.destPath)
        assertTrue(requests.isEmpty())
        assertEquals(1, File(chapter(entryId, "/c1").localPath!!).parentFile.listFiles()!!.count { it.extension == "cbz" })
        downloads.deleteChapterFiles(listOf(chapter.id))
    }

    @Test
    fun deletionPreventsRecoveryOfAPublishedButUnindexedChapter() = runBlocking {
        val entryId = addTitle()
        val chapter = chapter(entryId, "/c1")
        downloads.enqueueChapters(entryId, listOf(chapter.id))
        val sql = db.openHelper.writableDatabase
        sql.execSQL(
            """CREATE TRIGGER fail_download_index BEFORE UPDATE OF downloaded ON chapters
               WHEN NEW.downloaded = 1 BEGIN SELECT RAISE(ABORT, 'index unavailable'); END""",
        )
        try {
            downloads.runQueue {}
        } finally {
            sql.execSQL("DROP TRIGGER fail_download_index")
        }
        val published = File(checkNotNull(task(chapter.id)?.destPath))
        assertTrue(published.isFile)
        assertFalse(chapter(entryId, "/c1").downloaded)

        downloads.deleteChapterFiles(listOf(chapter.id))
        downloads.resumePending()
        downloads.repairIndex()

        assertFalse(published.exists())
        assertFalse(chapter(entryId, "/c1").downloaded)
        assertEquals(DownloadStatus.CANCELLED.name, task(chapter.id)?.status)
    }

    private suspend fun addTitle(): Long {
        val id = catalog.upsert(FakeSource.ID, SItem(url = "/title", title = "Test Manga"))
        catalog.refresh(id)
        assertEquals(4, catalog.chapters(id).size)
        return id
    }

    private suspend fun chapter(entryId: Long, url: String): ChapterInfo = catalog.chapters(entryId).single { it.url == url }

    private suspend fun task(chapterId: Long): DownloadTaskEntity? =
        db.downloads().withStatus(DownloadStatus.entries.map { it.name }).filter { it.chapterId == chapterId }.maxByOrNull { it.id }

    private class FakeSource(private val base: String, override val id: Long = ID) : CatalogSource {
        override val name = "Fake"
        override val lang = "en"
        override val content = SourceContent.MANGA
        override val supportsLatest = false

        @Volatile var chapters: List<SChapter> = INITIAL

        /** Pages whose address contains this text fail as if the storage were full. */
        @Volatile var noSpaceFor: String? = null
        @Volatile var pageOrder = listOf(0, 1, 2)
        @Volatile var failPage: Int? = null
        @Volatile var imageGate: suspend (String) -> Unit = {}

        override suspend fun fetchImage(page: Page, imageUrl: String): okhttp3.Response? {
            imageGate(imageUrl)
            if (imageUrl.substringAfterLast('/').substringBefore('.').toIntOrNull() == failPage && failPage != null) {
                throw app.yomu.data.catalog.NotAnImageException("fixture failure")
            }
            val prefix = noSpaceFor
            if (prefix != null && prefix in imageUrl) throw java.io.IOException("write failed: ENOSPC (No space left on device)")
            return null
        }

        override suspend fun getPopular(page: Int) = ItemsPage(emptyList(), false)
        override suspend fun getLatest(page: Int) = ItemsPage(emptyList(), false)
        override suspend fun search(query: String, filters: FilterList, page: Int) = ItemsPage(emptyList(), false)
        override suspend fun getChapters(item: SItem): List<SChapter> = chapters
        override suspend fun getPages(chapter: SChapter): List<Page> {
            val key = chapter.url.trim('/').substringBefore("-new")
            return pageOrder.mapIndexed { index, image -> Page(index, imageUrl = "$base/img/$key/$image.png") }
        }

        companion object {
            const val ID = 4242L
        }
    }

    private companion object {
        const val SECOND_SOURCE = 4343L

        /** Newest first, like Mihon extensions; chapter 2 also has a release by a second group. */
        val INITIAL = listOf(
            SChapter("/c3", "Chapter 3", 3f, scanlator = "Alpha"),
            SChapter("/c2b", "Chapter 2", 2f, scanlator = "Beta"),
            SChapter("/c2", "Chapter 2", 2f, scanlator = "Alpha"),
            SChapter("/c1", "Chapter 1", 1f, scanlator = "Alpha"),
        )

        /** A 1×1 PNG. */
        val PNG: ByteArray = java.util.Base64.getDecoder()
            .decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")
    }
}
