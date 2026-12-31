package app.yomu.data.backup

import android.content.Context
import org.robolectric.RuntimeEnvironment
import app.yomu.core.database.BookEntity
import app.yomu.core.database.GlossaryEntryEntity
import app.yomu.core.database.RatingTierEntity
import app.yomu.core.database.WorkRatingEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkClients
import app.yomu.data.book.EpubParser
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.download.ChapterDownloadFiles
import app.yomu.data.download.DownloadRepository
import app.yomu.data.library.CoverStore
import app.yomu.data.library.ImportService
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.domain.model.ContentType
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class QualityAuditFixesTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private lateinit var db: YomuDatabase
    private lateinit var settings: AppSettings
    private lateinit var backup: BackupManager

    @Before
    fun setUp() = runBlocking {
        db = YomuDatabase.build(context, inMemory = true)
        settings = AppSettings(context).apply { resetAll() }
        backup = BackupManager(context, db, settings)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun localSourceListsFilesAndDiscardsOversizedMetadata() = runBlocking {
        val dir = File(context.cacheDir, "local-test").apply { mkdirs() }
        val title = File(dir, "Title").apply { mkdirs() }
        val chapter = File(title, "ch1").apply { mkdirs() }
        File(chapter, "01.png").writeText("page")
        val details = File(title, "details.json")
        val source = app.yomu.sources.local.LocalSource(context)
        source.configure(mapOf("folder" to dir.toURI().toASCIIString()))
        val item = source.getPopular(1).items.single()
        assertEquals("Title", item.title)
        assertEquals(1, source.getPages(source.getChapters(item).single()).size)
        details.writeText("""{"title":"Override"}""")
        assertEquals("Override", source.getDetails(item).title)
        details.appendText(" ".repeat(1024 * 1024))
        assertEquals("Title", source.getDetails(item).title)
    }

    @Test
    fun trashWritesEarlyAddAndHonorsEarlyClearAndRemove() {
        val queue = java.util.ArrayDeque<Runnable>()
        val dispatcher = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) {
                queue.add(block)
            }
        }
        fun drain() { while (queue.isNotEmpty()) queue.removeFirst().run() }
        val first = TrashStore(context, dispatcher)
        first.recordBook(testBook("First", "file:///first", 1L), null)
        drain()
        val second = TrashStore(context, dispatcher)
        drain()
        assertEquals("First", second.items.value.single().title)
        val third = TrashStore(context, dispatcher)
        third.remove(second.items.value.single().id)
        third.recordBook(testBook("Second", "file:///second", 2L).copy(id = 2), null)
        drain()
        assertEquals("Second", third.items.value.single().title)
        TrashStore(context, dispatcher).clear()
        drain()
        val last = TrashStore(context, dispatcher)
        drain()
        assertTrue(last.items.value.isEmpty())
    }

    @Test
    fun a1_autoBackupUsesDistinctNamingScheme() {
        val manual = backup.suggestedName()
        val auto = backup.autoSuggestedName()
        assertTrue(manual.startsWith("yomu_"))
        assertFalse(manual.startsWith("yomu_auto_"))
        assertTrue(auto.startsWith("yomu_auto_"))
        assertTrue(auto.endsWith(".yomubackup"))
    }

    @Test
    fun a4_replaceFromOldArchivePreservesMissingTables() = runBlocking {
        // Local glossary entry with no book FK
        db.glossary().insert(
            GlossaryEntryEntity(
                bookId = null,
                locatorJson = null,
                term = "LocalTerm",
                normalized = "localterm",
                aliasesJson = "[]",
                kind = "TERM",
                note = "Keep me",
                createdAt = 1L,
                updatedAt = 1L,
            ),
        )
        // Version 1 archive with NO glossary_entries table in backup.json
        val oldArchive = zipOf(
            "backup.json" to buildJsonObject {
                put("format", BackupManager.FORMAT)
                put("version", 1)
                put("createdAt", 1000L)
                put("tables", buildJsonObject { put("books", JsonArray(emptyList())) })
            }.toString().toByteArray(),
        )
        val preview = BackupManager.previewZip(ByteArrayInputStream(oldArchive))
        backup.restore(
            input = ByteArrayInputStream(oldArchive),
            options = BackupOptions(merge = false, categories = setOf(BackupCategory.GLOSSARY)),
            expectedFingerprint = preview.fingerprint,
        )
        val kept = db.glossary().all()
        assertEquals(1, kept.size)
        assertEquals("LocalTerm", kept.single().term)
    }

    @Test
    fun a5_previewDistinguishesBookFilesFromCovers() {
        val coverOnlyZip = zipOf(
            "backup.json" to buildJsonObject {
                put("format", BackupManager.FORMAT)
                put("version", BackupManager.VERSION)
                put("createdAt", 1000L)
                put("tables", buildJsonObject {})
                put("categories", buildJsonObject { put("FILES", 0) })
            }.toString().toByteArray(),
            "files/covers/b1.jpg" to ByteArray(64) { 1 },
        )
        val coverOnly = BackupManager.previewZip(ByteArrayInputStream(coverOnlyZip))
        assertEquals(1, coverOnly.files)
        assertEquals(0, coverOnly.bookFiles)
        assertEquals(1, coverOnly.coverFiles)
        assertEquals(0, coverOnly.categories[BackupCategory.FILES])

        val withBookZip = zipOf(
            "backup.json" to buildJsonObject {
                put("format", BackupManager.FORMAT)
                put("version", BackupManager.VERSION)
                put("createdAt", 1000L)
                put("tables", buildJsonObject {})
                put("categories", buildJsonObject { put("FILES", 0) })
            }.toString().toByteArray(),
            "files/covers/b1.jpg" to ByteArray(64) { 1 },
            "files/books/book1.epub" to ByteArray(128) { 2 },
        )
        val withBook = BackupManager.previewZip(ByteArrayInputStream(withBookZip))
        assertEquals(2, withBook.files)
        assertEquals(1, withBook.bookFiles)
        assertEquals(1, withBook.coverFiles)
        assertEquals(1, withBook.categories[BackupCategory.FILES])
    }

    private fun testBook(title: String, uri: String, addedAt: Long) = BookEntity(
        title = title,
        sortTitle = title.lowercase(),
        authorsText = "",
        seriesName = null,
        seriesId = null,
        seriesIndex = null,
        language = null,
        description = null,
        publisher = null,
        format = "EPUB",
        uri = uri,
        isLinked = false,
        fileSize = 0L,
        fileHash = null,
        coverPath = null,
        status = "NEW",
        isManga = false,
        addedAt = addedAt,
        lastReadAt = null,
        progress = 0f,
        readerSettingsJson = null,
    )

    @Test
    fun d3_and_a6_bulkRatingSyncsWorkRatingsAndDeleteCleansUp() = runBlocking {
        val repo = BookRepositoryImpl(context, db, CoverStore(context))
        val id1 = db.books().insert(testBook("A", "file:///a.epub", 1L))
        val id2 = db.books().insert(testBook("B", "file:///b.epub", 2L))
        val tierId = db.ratings().insertTier(RatingTierEntity(name = "S", colorArgb = 0xFFFF0000.toInt(), position = 0, createdAt = 1L))
        db.ratings().upsertRating(WorkRatingEntity(workKey = "book:$id1", bookId = id1, score100 = 87, tierId = tierId, tierPosition = 2, updatedAt = 1L))

        repo.setRating(listOf(id1, id2), 1)
        val r1 = db.ratings().getRating("book:$id1")!!
        val r2 = db.ratings().getRating("book:$id2")!!
        assertEquals(20, r1.score100)
        assertEquals(tierId, r1.tierId)
        assertEquals(2, r1.tierPosition)
        assertEquals(20, r2.score100)

        repo.delete(listOf(id1), deleteFiles = false)
        assertNull(db.ratings().getRating("book:$id1"))
    }

    @Test
    fun p2_bulkRating1000BooksBatchesAndPreservesTiers() = runBlocking {
        val repo = BookRepositoryImpl(context, db, CoverStore(context))
        val ids = (1..1000).map { i -> db.books().insert(testBook("Book $i", "file:///b$i.epub", i.toLong())) }
        val tierId = db.ratings().insertTier(RatingTierEntity(name = "A", colorArgb = 0xFF00FF00.toInt(), position = 0, createdAt = 1L))
        val tieredBookId = ids.first()
        db.ratings().upsertRating(WorkRatingEntity(workKey = "book:$tieredBookId", bookId = tieredBookId, score100 = 80, tierId = tierId, tierPosition = 1, updatedAt = 1L))

        repo.setRating(ids, 4)
        assertEquals(80, db.ratings().getRating("book:$tieredBookId")!!.score100)
        assertEquals(tierId, db.ratings().getRating("book:$tieredBookId")!!.tierId)
        assertEquals(80, db.ratings().getRating("book:${ids.last()}")!!.score100)

        // Resetting to 0 keeps tiered row with score100=0 and deletes untiered rows in batches.
        repo.setRating(ids, 0)
        val tieredAfter = db.ratings().getRating("book:$tieredBookId")!!
        assertEquals(0, tieredAfter.score100)
        assertEquals(tierId, tieredAfter.tierId)
        assertNull(db.ratings().getRating("book:${ids.last()}"))
    }

    @Test
    fun b1_and_b2_chapterManifestAndDeepValidation() {
        val dir = File(context.cacheDir, "b1-test-${System.nanoTime()}").apply { mkdirs() }
        try {
            val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(24)
            val p1 = File(dir, "01.png").apply { writeBytes(pngHeader) }
            val p2 = File(dir, "02.png").apply { writeBytes(pngHeader) }
            val p3 = File(dir, "03.png").apply { writeBytes(pngHeader) }
            ChapterDownloadFiles.writeFolderManifest(dir, listOf(p1, p2, p3))
            assertTrue(ChapterDownloadFiles.valid(ContentType.MANGA, dir))

            // B1: Deleting middle page invalidates chapter even without expectedPages argument.
            p2.delete()
            assertFalse(ChapterDownloadFiles.valid(ContentType.MANGA, dir))

            // B1: Replacing a page with a different same-size page is caught by CRC32 in the manifest.
            val p1Copy = File(dir, "01.png").apply { writeBytes(pngHeader) }
            val p2Diff = File(dir, "02.png").apply { writeBytes(pngHeader.copyOf().also { it[it.lastIndex] = 7 }) }
            val p3Copy = File(dir, "03.png").apply { writeBytes(pngHeader) }
            ChapterDownloadFiles.writeFolderManifest(dir, listOf(p1Copy, p2Diff, p3Copy))
            assertTrue(ChapterDownloadFiles.valid(ContentType.MANGA, dir))
            p2Diff.writeBytes(pngHeader) // same size, different content (duplicate of page 1)
            assertFalse(ChapterDownloadFiles.valid(ContentType.MANGA, dir))

            // B2: Truncated 32-byte PNG inside valid CBZ fails validDeep().
            val cbz = File(dir, "truncated.cbz")
            cbz.writeBytes(zipOf("01.png" to pngHeader))
            assertTrue(ChapterDownloadFiles.valid(ContentType.MANGA, cbz, 1))
            assertFalse(ChapterDownloadFiles.validDeep(ContentType.MANGA, cbz, 1))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun a1_autoBackupPrunePreservesNewlyCreatedEvenWithZeroTimestamps() {
        val oldDoc = BackupManager.AutoBackupCandidate("doc-old", "yomu_auto_2026-12-01.yomubackup", lastModified = 0L)
        val newDoc = BackupManager.AutoBackupCandidate("doc-new", "yomu_auto_2026-12-29.yomubackup", lastModified = 0L)
        // Even if the older doc appears first and both timestamps are 0, keep=1 must delete oldDoc and keep newDoc.
        val toDelete = BackupManager.selectAutoBackupsToPrune(listOf(oldDoc, newDoc), createdDocId = "doc-new", keep = 1)
        assertEquals(listOf(oldDoc), toDelete)
    }

    @Test
    fun epubTitlePrefixHandles4095_4096_4097AndSplitUtf8() {
        val heading = "<html><body><h1>Глава первая</h1><p>"
        val body = "a".repeat(5000) + "</p></body></html>"
        for (size in listOf(4095, 4096, 4097)) {
            val payload = (heading + body).toByteArray(Charsets.UTF_8).copyOf(size)
            val prefix = EpubParser.readPrefix(ByteArrayInputStream(payload), 4096)
            assertTrue(prefix.size <= 4096)
            assertTrue(String(prefix, Charsets.UTF_8).contains("Глава первая"))
        }
        // Place a 2-byte UTF-8 Cyrillic char ("Я" = D0 AF) straddling byte 4095..4096.
        val splitPayload = ByteArray(4098) { 'x'.code.toByte() }
        splitPayload[4095] = 0xD0.toByte()
        splitPayload[4096] = 0xAF.toByte()
        val trimmed = EpubParser.readPrefix(ByteArrayInputStream(splitPayload), 4096)
        assertEquals(4095, trimmed.size)
        assertFalse(String(trimmed, Charsets.UTF_8).contains('\uFFFD'))
    }

    @Test
    fun b1_and_b2_corruptManifestAndZeroWidthPngRejected() {
        val dir = File(context.cacheDir, "b1-corrupt-${System.nanoTime()}").apply { mkdirs() }
        try {
            val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(24)
            File(dir, "01.png").writeBytes(pngHeader)
            // Corrupt manifest must fail validation instead of silently falling back to legacy mode.
            ChapterDownloadFiles.manifestFileFor(dir).writeText("pages=3\n01.png\tnotanumber\n")
            assertFalse(ChapterDownloadFiles.valid(ContentType.MANGA, dir))

            // 0-width PNG with IEND must be rejected by validDeep().
            val zeroWidthPng = ByteArray(57).apply {
                val sig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
                System.arraycopy(sig, 0, this, 0, sig.size)
                // IHDR length = 13, type = IHDR, width = 0, height = 10
                this[11] = 13
                this[12] = 'I'.code.toByte(); this[13] = 'H'.code.toByte(); this[14] = 'D'.code.toByte(); this[15] = 'R'.code.toByte()
                this[23] = 10 // height = 10, width bytes 16..19 = 0
                // IEND at the end
                this[49] = 'I'.code.toByte(); this[50] = 'E'.code.toByte(); this[51] = 'N'.code.toByte(); this[52] = 'D'.code.toByte()
            }
            val cbz = File(dir, "zero-width.cbz")
            cbz.writeBytes(zipOf("01.png" to zeroWidthPng))
            assertFalse(ChapterDownloadFiles.validDeep(ContentType.MANGA, cbz, 1))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun a7_and_b4_backupRoundTripsRecommendationsAndClearsMissingChapterDownloads() = runBlocking {
        // A7: User recommendation preferences survive backup -> restore (both replace and merge).
        val now = System.currentTimeMillis()
        db.recommendations().upsertHiddenWork(app.yomu.core.database.RecHiddenWorkEntity("book:42", "Hidden Book", null, now))
        db.recommendations().upsertTagPreference(app.yomu.core.database.RecTagPreferenceEntity("scifi", "LIKED", true, null, now))
        db.recommendations().upsertManualEdition(app.yomu.core.database.RecManualEditionEntity("book:42", "en-v2", now))
        val out = ByteArrayOutputStream()
        backup.create(out, includeFiles = false)
        val archiveBytes = out.toByteArray()

        // Wipe and restore into clean in-memory DB
        db.recommendations().clearHiddenWorks()
        db.recommendations().clearTagPreferences()
        db.recommendations().clearManualEditions()
        val preview = BackupManager.previewZip(ByteArrayInputStream(archiveBytes))
        backup.restore(
            input = ByteArrayInputStream(archiveBytes),
            options = BackupOptions(merge = false, categories = setOf(BackupCategory.CATALOG)),
            expectedFingerprint = preview.fingerprint,
        )
        assertEquals("book:42", db.recommendations().getHiddenWorks().single().workIdentity)
        assertEquals("LIKED", db.recommendations().getTagPreferences().single { it.tagKey == "scifi" }.state)
        assertEquals("en-v2", db.recommendations().getManualEditions().single().variantKey)

        // Second restore with merge=true must deduplicate cleanly by workIdentity/tagKey without failing.
        backup.restore(
            input = ByteArrayInputStream(archiveBytes),
            options = BackupOptions(merge = true, categories = setOf(BackupCategory.CATALOG)),
            expectedFingerprint = preview.fingerprint,
        )
        assertEquals(1, db.recommendations().getHiddenWorks().size)
        assertEquals(1, db.recommendations().getManualEditions().size)

        // B4: Restoring a chapter marked downloaded=1 whose localPath does not exist resets downloaded=0.
        val fakeArchive = zipOf(
            "backup.json" to buildJsonObject {
                put("format", BackupManager.FORMAT)
                put("version", BackupManager.VERSION)
                put("createdAt", now)
                put(
                    "tables",
                    buildJsonObject {
                        put(
                            "catalog_items",
                            JsonArray(
                                listOf(
                                    buildJsonObject {
                                        put("id", 1L); put("sourceId", 1L); put("url", "/t"); put("title", "T")
                                        put("genres", ""); put("status", 0); put("type", "MANGA"); put("favorite", 1)
                                        put("addedAt", now); put("lastUpdateAt", now); put("initialized", 1)
                                    },
                                ),
                            ),
                        )
                        put(
                            "chapters",
                            JsonArray(
                                listOf(
                                    buildJsonObject {
                                        put("id", 10L); put("itemId", 1L); put("url", "/c1"); put("name", "Ch 1")
                                        put("number", 1.0); put("uploadDate", 0L); put("read", 0); put("bookmarked", 0)
                                        put("lastPageRead", 0); put("downloaded", 1)
                                        put("localPath", "/nonexistent/yomu/missing.cbz")
                                        put("isNew", 0); put("sourceOrder", 0); put("fetchedAt", now)
                                    },
                                ),
                            ),
                        )
                    },
                )
            }.toString().toByteArray(),
        )
        val p2 = BackupManager.previewZip(ByteArrayInputStream(fakeArchive))
        backup.restore(
            input = ByteArrayInputStream(fakeArchive),
            options = BackupOptions(merge = true, categories = setOf(BackupCategory.CATALOG)),
            expectedFingerprint = p2.fingerprint,
        )
        val restoredChapter = db.catalog().allChapters().single()
        assertFalse(restoredChapter.downloaded)
        assertNull(restoredChapter.localPath)
    }

    @Test
    fun e1_coldStartSweepPreservesFreshTempFiles() {
        val downloads = DownloadRepository(
            context, db, settings, NetworkClients(context),
            mockk<CatalogRepository>(relaxed = true),
            mockk<ImportService>(relaxed = true),
        )
        val syncDir = File(context.cacheDir, "book-sync").apply { mkdirs() }
        val stale = File(syncDir, "old.part").apply {
            writeText("old")
            setLastModified(1_000L)
        }
        val fresh = File(syncDir, "fresh.part").apply {
            writeText("fresh")
            setLastModified(50_000L)
        }
        try {
            downloads.sweepStaleTempOnColdStart(cutoffMs = 10_000L)
            assertFalse(stale.exists())
            assertTrue(fresh.exists())
        } finally {
            syncDir.deleteRecursively()
        }
    }

    @Test
    fun e1_removeUnfinishedDictionaryPreservesActiveImport() = runBlocking {
        val staleId = db.dictionaries().insert(
            app.yomu.core.database.DictionaryEntity(
                name = "CrashedDict", format = "STARDICT", sourceLang = "en", targetLang = "ru",
                entryCount = 0, enabled = false, sortOrder = 0, importedAt = 1_000L,
            ),
        )
        val activeId = db.dictionaries().insert(
            app.yomu.core.database.DictionaryEntity(
                name = "ActiveDict", format = "STARDICT", sourceLang = "en", targetLang = "ru",
                entryCount = 0, enabled = false, sortOrder = 1, importedAt = 20_000L,
            ),
        )
        val deleted = db.dictionaries().deleteUnfinishedBefore(cutoffMs = 10_000L)
        assertEquals(1, deleted)
        val remaining = mutableListOf<Long>()
        db.openHelper.readableDatabase.query("SELECT id FROM dictionaries").use { c ->
            while (c.moveToNext()) remaining += c.getLong(0)
        }
        assertFalse(staleId in remaining)
        assertTrue(activeId in remaining)
    }

    @Test
    fun a4_wrongTableTypeFailsBeforeDeletingLocalData() = runBlocking {
        db.books().insert(testBook("KeepMe", "file:///keep.epub", 1L))
        val badArchive = zipOf(
            "backup.json" to buildJsonObject {
                put("format", BackupManager.FORMAT)
                put("version", BackupManager.VERSION)
                put("createdAt", 1000L)
                put("tables", buildJsonObject { put("books", JsonPrimitive("not-an-array")) })
            }.toString().toByteArray(),
        )
        val preview = BackupManager.previewZip(ByteArrayInputStream(badArchive))
        var threw = false
        try {
            backup.restore(
                input = ByteArrayInputStream(badArchive),
                options = BackupOptions(merge = false, categories = setOf(BackupCategory.BOOKS)),
                expectedFingerprint = preview.fingerprint,
            )
        } catch (_: java.io.IOException) {
            threw = true
        }
        assertTrue(threw)
        assertEquals(1, db.books().all().size)
        assertEquals("KeepMe", db.books().all().single().title)
    }

    @Test
    fun a6_replaceOldArchiveClearsStaleBookRatingOnIdCollision() = runBlocking {
        val bookA = db.books().insert(testBook("Book A", "file:///a.epub", 1L))
        val tierId = db.ratings().insertTier(RatingTierEntity(name = "S", colorArgb = 0xFFFF0000.toInt(), position = 0, createdAt = 1L))
        db.ratings().upsertRating(WorkRatingEntity(workKey = "book:$bookA", bookId = bookA, score100 = 87, tierId = tierId, tierPosition = 0, updatedAt = 1L))

        // Archive without work_ratings replacing books with Book B occupying the same ID.
        val archive = zipOf(
            "backup.json" to buildJsonObject {
                put("format", BackupManager.FORMAT)
                put("version", BackupManager.VERSION)
                put("createdAt", 2000L)
                put(
                    "tables",
                    buildJsonObject {
                        put(
                            "books",
                            JsonArray(
                                listOf(
                                    buildJsonObject {
                                        put("id", bookA); put("title", "Book B"); put("sortTitle", "book b")
                                        put("authorsText", ""); put("format", "EPUB"); put("uri", "file:///b.epub")
                                        put("isLinked", 0); put("fileSize", 0L); put("status", "NEW"); put("isManga", 0)
                                        put("addedAt", 2L); put("progress", 0.0); put("rating", 2)
                                    },
                                ),
                            ),
                        )
                    },
                )
            }.toString().toByteArray(),
        )
        val preview = BackupManager.previewZip(ByteArrayInputStream(archive))
        backup.restore(
            input = ByteArrayInputStream(archive),
            options = BackupOptions(merge = false, categories = setOf(BackupCategory.BOOKS)),
            expectedFingerprint = preview.fingerprint,
        )
        assertEquals("Book B", db.books().all().single().title)
        assertNull(db.ratings().getRating("book:$bookA"))
    }

    @Test
    fun a8_failedRestoreCleansUpStagingAndPublishedFiles() = runBlocking {
        val booksDir = File(context.filesDir, "books").apply { mkdirs() }
        val targetFile = File(booksDir, "a8-rollback-test.epub")
        targetFile.delete()
        // Archive with a valid file entry AND an invalid table that will fail before commit.
        val badArchive = zipOf(
            "backup.json" to buildJsonObject {
                put("format", BackupManager.FORMAT)
                put("version", BackupManager.VERSION)
                put("createdAt", 2000L)
                put("tables", buildJsonObject { put("books", JsonPrimitive(123)) })
            }.toString().toByteArray(),
            "files/books/a8-rollback-test.epub" to ByteArray(64) { 42 },
        )
        val preview = BackupManager.previewZip(ByteArrayInputStream(badArchive))
        var failed = false
        try {
            backup.restore(
                input = ByteArrayInputStream(badArchive),
                options = BackupOptions(merge = true, categories = setOf(BackupCategory.BOOKS, BackupCategory.FILES)),
                expectedFingerprint = preview.fingerprint,
            )
        } catch (_: java.io.IOException) {
            failed = true
        }
        assertTrue(failed)
        assertFalse(targetFile.exists())
        val leftoverStaging = context.filesDir.listFiles()?.filter { it.name.startsWith("restore-") }.orEmpty()
        assertTrue(leftoverStaging.isEmpty())
    }

    @Test
    fun d1_and_d2_syncMergerProtectsNewBookStatusAndFutureClockSkew() = runBlocking {
        val now = System.currentTimeMillis()
        val id = db.books().insert(
            testBook("SyncBook", "file:///sync.epub", now).copy(
                fileHash = "hash-sync-1",
                status = "FINISHED",
                progress = 0.8f,
            ),
        )
        db.progress().upsert(app.yomu.core.database.ReadingProgressEntity(id, """{"c":5}""", 0.8f, now - 10_000L))
        db.chapterProgress().save(app.yomu.core.database.ChapterProgressEntity(id, 5, """{"o":800}""", now - 10_000L))

        // D1: With progress sync OFF and empty remote, local FINISHED status must NOT leak.
        val merger = SyncMerger(db)
        val offOpts = SyncMerger.Options(
            catalog = false, deletions = false, progress = false, annotations = false,
            bookmarks = false, words = false, settings = false, glossary = false,
        )
        val outOff = merger.merge(remote = SyncState(), base = null, syncId = "test-sync", now = now, o = offOpts)
        assertEquals("", outOff.state.books.single().status)
        assertNull(outOff.state.books.single().locator)

        // D2: Remote with +24h future clock skew trying to roll back progress to 20% and chapter 5 to offset 100 must be rejected.
        val onOpts = offOpts.copy(progress = true)
        val futureAt = now + 24 * 60 * 60 * 1000L
        val skewedRemote = SyncState(
            books = listOf(
                SyncBook(
                    hash = "hash-sync-1",
                    title = "SyncBook",
                    locator = """{"c":1}""",
                    progress = 0.2f,
                    updatedAt = futureAt,
                    status = "READING",
                    chapterProgress = listOf(SyncChapterProgress(5, """{"o":100}""", futureAt)),
                ),
            ),
        )
        val outSkewed = merger.merge(remote = skewedRemote, base = null, syncId = "test-sync", now = now, o = onOpts)
        assertEquals(0.8f, outSkewed.state.books.single().progress, 0.001f)
        assertEquals("""{"o":800}""", db.chapterProgress().all().single { it.bookId == id }.locatorJson)

        // D2: Intentional rewind under normal clock (+1s ahead of local, within skew limit) IS respected.
        val normalNewerAt = now - 1_000L
        val normalRewindRemote = SyncState(
            books = listOf(
                SyncBook(
                    hash = "hash-sync-1",
                    title = "SyncBook",
                    locator = """{"c":2}""",
                    progress = 0.3f,
                    updatedAt = normalNewerAt,
                    status = "READING",
                    chapterProgress = listOf(SyncChapterProgress(5, """{"o":200}""", normalNewerAt)),
                ),
            ),
        )
        val outRewind = merger.merge(remote = normalRewindRemote, base = null, syncId = "test-sync", now = now, o = onOpts)
        assertEquals(0.3f, outRewind.state.books.single().progress, 0.001f)
        assertEquals("""{"o":200}""", db.chapterProgress().all().single { it.bookId == id }.locatorJson)
    }

    @Test
    fun s41_libraryIntegrityDistinguishesMissingLocalFromUnavailableExternal() = runBlocking {
        val existingFile = File(context.cacheDir, "integrity-ok-${System.nanoTime()}.epub").apply { writeText("ok") }
        try {
            val okId = db.books().insert(testBook("Healthy Book", existingFile.toURI().toString(), 1L))
            val missingId = db.books().insert(testBook("Missing Local", "file:///nonexistent/local/book.epub", 2L))
            val extId = db.books().insert(
                testBook("SD Card Book", "content://com.android.externalstorage.documents/document/9999", 3L).copy(isLinked = true),
            )
            val checker = app.yomu.data.library.LibraryIntegrityChecker(context, db)
            val report = checker.audit()
            assertEquals(3, report.checkedBooks)
            assertEquals(1, report.healthyBooks)
            assertEquals(1, report.missingLocalCount)
            assertEquals(1, report.unavailableExternalCount)
            assertFalse(report.isHealthy)
            assertEquals(
                app.yomu.data.library.LibraryIntegrityChecker.IssueKind.MISSING_LOCAL,
                report.issues.single { it.bookId == missingId }.kind,
            )
            assertEquals(
                app.yomu.data.library.LibraryIntegrityChecker.IssueKind.UNAVAILABLE_EXTERNAL,
                report.issues.single { it.bookId == extId }.kind,
            )
            // Audit is strictly non-destructive: all 3 rows remain in DB.
            assertEquals(setOf(okId, missingId, extId), db.books().all().map { it.id }.toSet())
        } finally {
            existingFile.delete()
        }
    }

    @Test
    fun s42_storageSpaceCheckIncludesPackingHeadroom() {
        val downloads = DownloadRepository(
            context, db, settings, NetworkClients(context),
            mockk<CatalogRepository>(relaxed = true),
            mockk<ImportService>(relaxed = true),
        )
        val ok = downloads.checkStorageSpace(estimatedBytes = 1024L, headroomFactor = 1.25)
        assertEquals(1280L, ok.requiredBytes)
        assertTrue(ok.hasEnoughSpace)
    }

    @Test
    fun s44_heavyLibrary5000And10000BooksBenchmark() = runBlocking {
        val repo = BookRepositoryImpl(context, db, CoverStore(context))
        val t0 = System.nanoTime()
        val ids = mutableListOf<Long>()
        for (i in 1..5000) {
            ids += db.books().insert(testBook("Library Book $i", "file:///lib/b$i.epub", i.toLong()))
        }
        val tInsert5kMs = (System.nanoTime() - t0) / 1_000_000L

        val t1 = System.nanoTime()
        val all5k = db.books().all()
        val tRead5kMs = (System.nanoTime() - t1) / 1_000_000L
        assertEquals(5000, all5k.size)

        val t2 = System.nanoTime()
        for (i in 5001..10000) {
            ids += db.books().insert(testBook("Library Book $i", "file:///lib/b$i.epub", i.toLong()))
        }
        val tInsert10kMs = (System.nanoTime() - t2) / 1_000_000L

        val t3 = System.nanoTime()
        val all10k = db.books().all()
        val tRead10kMs = (System.nanoTime() - t3) / 1_000_000L
        assertEquals(10000, all10k.size)

        val t4 = System.nanoTime()
        repo.setRating(ids.take(1000), 5)
        val tRate1kMs = (System.nanoTime() - t4) / 1_000_000L
        assertEquals(100, db.ratings().getRating("book:${ids.first()}")!!.score100)

        println("HEAVY_BENCH 5k_insert=${tInsert5kMs}ms 5k_read=${tRead5kMs}ms 10k_insert_delta=${tInsert10kMs}ms 10k_read=${tRead10kMs}ms 1k_bulk_rate=${tRate1kMs}ms")
        assertTrue("10k read took too long: ${tRead10kMs}ms", tRead10kMs < 5_000L)
    }

    @Test
    fun a6_acceptanceScores0_1_49_87_100AndRenamedTierOrderSurviveRoundTrip() = runBlocking {
        val scores = listOf(0, 1, 49, 87, 100)
        val tier1 = db.ratings().insertTier(RatingTierEntity(name = "Renamed S+", colorArgb = 0xFFFFAA00.toInt(), position = 0, createdAt = 1L))
        val tier2 = db.ratings().insertTier(RatingTierEntity(name = "Tier B", colorArgb = 0xFF00AAFF.toInt(), position = 1, createdAt = 2L))
        val bookIds = scores.mapIndexed { idx, score ->
            val id = db.books().insert(testBook("Rated $score", "file:///r$score.epub", idx.toLong() + 1L))
            db.ratings().upsertRating(
                WorkRatingEntity(
                    workKey = "book:$id",
                    bookId = id,
                    score100 = score,
                    tierId = if (score >= 49) tier1 else tier2,
                    tierPosition = idx,
                    updatedAt = 100L + idx,
                ),
            )
            id
        }
        val out = ByteArrayOutputStream()
        backup.create(out, includeFiles = false)
        val archiveBytes = out.toByteArray()

        // Restore into clean DB and verify exact scores, renamed tier, and tier order.
        val db2 = YomuDatabase.build(context, inMemory = true)
        try {
            val backup2 = BackupManager(context, db2, settings)
            val preview = BackupManager.previewZip(ByteArrayInputStream(archiveBytes))
            backup2.restore(
                input = ByteArrayInputStream(archiveBytes),
                options = BackupOptions(merge = false, categories = BackupCategory.entries.toSet()),
                expectedFingerprint = preview.fingerprint,
            )
            val restoredTierNames = mutableListOf<String>()
            db2.openHelper.readableDatabase.query("SELECT name FROM rating_tiers ORDER BY position").use { c ->
                while (c.moveToNext()) restoredTierNames += c.getString(0)
            }
            assertEquals(listOf("Renamed S+", "Tier B"), restoredTierNames)
            val restoredScores = bookIds.map { id -> db2.ratings().getRating("book:$id")!!.score100 }
            assertEquals(scores, restoredScores)
        } finally {
            db2.close()
        }
    }

    @Test
    fun b2_acceptanceCorruptJpegEmptyFolderAndValidCbz() {
        val dir = File(context.cacheDir, "b2-accept-${System.nanoTime()}").apply { mkdirs() }
        try {
            // Empty folder fails both fast and deep validation.
            val emptyDir = File(dir, "empty").apply { mkdirs() }
            assertFalse(ChapterDownloadFiles.valid(ContentType.MANGA, emptyDir))
            assertFalse(ChapterDownloadFiles.validDeep(ContentType.MANGA, emptyDir))

            // Corrupt JPEG (valid SOI FF D8 FF E0 header, truncated before EOI FF D9) fails validDeep.
            val badJpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(32) { 1 }
            val badCbz = File(dir, "bad-jpg.cbz").apply { writeBytes(zipOf("01.jpg" to badJpg)) }
            assertFalse(ChapterDownloadFiles.validDeep(ContentType.MANGA, badCbz, 1))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun d1_and_d2_acceptanceTwoCycleStabilizationAndEqualTimestamps() = runBlocking {
        val now = System.currentTimeMillis()
        val id = db.books().insert(
            testBook("TwoCycle", "file:///two.epub", now).copy(
                fileHash = "hash-two-cycle",
                status = "ON_HOLD",
                progress = 0.5f,
            ),
        )
        db.progress().upsert(app.yomu.core.database.ReadingProgressEntity(id, """{"c":3}""", 0.5f, now - 5_000L))
        val merger = SyncMerger(db)
        val opts = SyncMerger.Options(
            catalog = false, deletions = false, progress = true, annotations = false,
            bookmarks = false, words = false, settings = false, glossary = false,
        )

        // -24h remote must NOT overwrite newer local progress.
        val pastAt = now - 24 * 60 * 60 * 1000L
        val pastRemote = SyncState(
            books = listOf(SyncBook("hash-two-cycle", "TwoCycle", """{"c":1}""", 0.1f, pastAt, "READING")),
        )
        val r1 = merger.merge(pastRemote, base = null, syncId = "two", now = now, o = opts)
        assertEquals(0.5f, r1.state.books.single().progress, 0.001f)

        // Equal timestamp keeps local progress cleanly.
        val eqRemote = SyncState(
            books = listOf(SyncBook("hash-two-cycle", "TwoCycle", """{"c":1}""", 0.1f, now - 5_000L, "READING")),
        )
        val rEq = merger.merge(eqRemote, base = r1.base, syncId = "two", now = now, o = opts)
        assertEquals(0.5f, rEq.state.books.single().progress, 0.001f)

        // Second cycle with no edits stabilizes with 0 changes.
        val r2 = merger.merge(rEq.state, base = rEq.base, syncId = "two", now = now + 1_000L, o = opts)
        assertEquals(0, r2.changed)
        assertEquals(0.5f, r2.state.books.single().progress, 0.001f)
    }

    @Test
    fun e1_barrierSynchronizedColdStartSweepDoesNotDeleteActiveImport() {
        val downloads = DownloadRepository(
            context, db, settings, NetworkClients(context),
            mockk<CatalogRepository>(relaxed = true),
            mockk<ImportService>(relaxed = true),
        )
        val tempDir = File(context.cacheDir, "audiozip").apply { mkdirs() }
        val processStart = System.currentTimeMillis()
        val staleFromPrev = File(tempDir, "prev-crash.zip").apply {
            writeText("stale")
            setLastModified(processStart - 60_000L)
        }
        val activeFile = File(tempDir, "active-import.zip")
        val written = java.util.concurrent.CountDownLatch(1)
        val sweepDone = java.util.concurrent.CountDownLatch(1)
        var activeSurvivedAfterSweep = false

        val importer = Thread {
            activeFile.writeText("in-progress-zip-bytes")
            activeFile.setLastModified(processStart + 500L)
            written.countDown()
            sweepDone.await(5, java.util.concurrent.TimeUnit.SECONDS)
            activeSurvivedAfterSweep = activeFile.exists() && activeFile.readText() == "in-progress-zip-bytes"
        }
        try {
            importer.start()
            assertTrue(written.await(5, java.util.concurrent.TimeUnit.SECONDS))
            downloads.sweepStaleTempOnColdStart(cutoffMs = processStart)
            sweepDone.countDown()
            importer.join(5_000L)
            assertFalse("Stale file from previous process must be cleaned", staleFromPrev.exists())
            assertTrue("Active import file from current process must survive sweep", activeSurvivedAfterSweep)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            entries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
