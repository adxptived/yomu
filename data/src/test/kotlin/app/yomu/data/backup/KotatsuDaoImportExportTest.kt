package app.yomu.data.backup

import android.content.Context
import androidx.room.Room
import app.yomu.core.database.CatalogCollectionCrossRef
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.ChapterEntity
import app.yomu.core.database.CollectionEntity
import app.yomu.core.database.TrackEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.domain.backup.KotatsuBackupEntry
import app.yomu.domain.backup.KotatsuBackupFile
import app.yomu.domain.backup.KotatsuTrackerMapper
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import app.yomu.source.SourceContent
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KotatsuDaoImportExportTest {
    private val context = RuntimeEnvironment.getApplication() as Context
    private val db = Room.inMemoryDatabaseBuilder(context, YomuDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    @After
    fun close() = db.close()

    @Test
    fun `imports unified archive into Room DAOs remaps trackers and reports skipped`() = runBlocking {
        val archive = KotatsuBackupFile(
            categories = listOf("Favorites", "Reading"),
            favorites = listOf(
                KotatsuBackupEntry(
                    url = "/manga/hero",
                    title = "Hero Tale",
                    source = "MangaDex",
                    category = "Reading",
                    status = "PLANNED",
                    chapter = 12f,
                    trackerId = 9001L,
                    trackerService = 2, // Kotatsu AniList -> Yomu ANILIST (2)
                ),
                KotatsuBackupEntry(
                    url = "/novel/shiki",
                    title = "Spirit Chronicle",
                    source = "RanobeLib",
                    category = "Completed",
                    status = "COMPLETED",
                    chapter = 40f,
                    trackerId = 555L,
                    trackerService = 1, // Kotatsu Shikimori -> Yomu SHIKIMORI (4)
                ),
                KotatsuBackupEntry(
                    url = "/manga/unknown",
                    title = "Lost Entry",
                    source = "RemovedSource",
                ),
                KotatsuBackupEntry(
                    url = "/manga/mal",
                    title = "Mal Test",
                    source = "MangaDex",
                    status = "RE_READING",
                    chapter = 7f,
                    trackerId = 77L,
                    trackerService = 3, // Kotatsu MAL -> Yomu MYANIMELIST (1)
                ),
                KotatsuBackupEntry(
                    url = "/manga/bad-tracker",
                    title = "Unsupported Tracker Title",
                    source = "MangaDex",
                    trackerId = 123L,
                    trackerService = 99,
                ),
            ),
            history = listOf(
                KotatsuBackupEntry(
                    url = "/manga/hero",
                    title = "Hero Tale",
                    source = "MangaDex",
                    chapter = 12f,
                    historyAt = 50_000L,
                ),
            ),
            bookmarks = listOf(
                KotatsuBackupEntry(
                    url = "/manga/hero",
                    title = "Hero Tale",
                    source = "MangaDex",
                    chapter = 15f,
                    bookmark = "Boss Fight",
                ),
            ),
        )
        val zipBytes = ByteArrayOutputStream().also { KotatsuBackupCodec().write(archive, it) }.toByteArray()

        val importer = KotatsuImporter(
            db = db,
            resolveSource = { source, _ ->
                when (source.lowercase()) {
                    "mangadex" -> 101L
                    "ranobelib" -> 202L
                    else -> null
                }
            },
            contentOf = { id -> if (id == 202L) SourceContent.NOVEL else SourceContent.MANGA },
        )

        val report = importer.import(ByteArrayInputStream(zipBytes))
        assertEquals(4, report.importedFavorites)
        assertEquals(1, report.importedHistory)
        assertEquals(1, report.importedBookmarks)
        assertEquals(3, report.importedCategories)
        assertEquals(3, report.importedTracks)
        assertTrue(report.skipped.single().contains("Lost Entry"))
        assertTrue(report.skippedTrackers.single().contains("Unsupported Tracker Title"))

        val hero = db.catalog().find(101L, "/manga/hero")!!
        assertTrue(hero.favorite)
        assertEquals("MANGA", hero.type)

        val shiki = db.catalog().find(202L, "/novel/shiki")!!
        assertEquals("NOVEL", shiki.type)

        val heroChapters = db.catalog().chapters(hero.id)
        assertEquals(2, heroChapters.size)
        assertTrue(heroChapters.any { it.read && it.lastReadAt == 50_000L })
        assertTrue(heroChapters.any { it.bookmarked && it.name == "Boss Fight" })

        val tabs = db.collections().bookCollections().associate { it.name to it.id }
        assertEquals(setOf("Favorites", "Reading", "Completed"), tabs.keys)
        assertEquals(listOf(tabs.getValue("Reading")), db.collections().collectionsOfItem(hero.id))
        assertEquals(listOf(tabs.getValue("Completed")), db.collections().collectionsOfItem(shiki.id))

        val heroTrack = db.tracks().get(hero.id, TrackService.ANILIST.id)!!
        assertEquals(9001L, heroTrack.remoteId)
        assertEquals(TrackStatus.PLAN_TO_READ.code, heroTrack.status)

        val shikiTrack = db.tracks().get(shiki.id, TrackService.SHIKIMORI.id)!!
        assertEquals(555L, shikiTrack.remoteId)
        assertEquals(TrackStatus.COMPLETED.code, shikiTrack.status)

        val malItem = db.catalog().find(101L, "/manga/mal")!!
        val malTrack = db.tracks().get(malItem.id, TrackService.MYANIMELIST.id)!!
        assertEquals(77L, malTrack.remoteId)
        assertEquals(TrackStatus.REREADING.code, malTrack.status)
    }

    @Test
    fun `merge preserves newer local history bookmarks and account-bound trackers`() = runBlocking {
        val existingId = db.catalog().insert(
            CatalogItemEntity(
                sourceId = 101L,
                url = "/manga/hero",
                title = "Local Hero Title",
                author = "Kept Author",
                artist = null,
                description = null,
                genres = "Action",
                status = 0,
                coverUrl = null,
                type = "MANGA",
                favorite = true,
                categoryId = null,
                addedAt = 1000L,
                lastUpdateAt = 0L,
                initialized = false,
            ),
        )
        db.catalog().insertChapters(
            listOf(
                ChapterEntity(
                    itemId = existingId,
                    url = "/ch/5",
                    name = "Chapter 5",
                    number = 5f,
                    scanlator = null,
                    uploadDate = 0L,
                    read = true,
                    bookmarked = true,
                    lastPageRead = 14,
                    downloaded = false,
                    localPath = null,
                    isNew = false,
                    sourceOrder = 0,
                    fetchedAt = 1000L,
                    lastReadAt = 999_999L,
                ),
            ),
        )
        db.tracks().insert(
            TrackEntity(
                itemId = existingId,
                service = TrackService.SHIKIMORI.id,
                remoteId = 111L,
                title = "Local Track",
                url = "https://shikimori.one/mangas/111",
                status = TrackStatus.COMPLETED.code,
                lastChapterRead = 50f,
                accountId = 42L,
            ),
        )
        val tabId = db.collections().insert(CollectionEntity(name = "Action", sortOrder = 1))
        db.collections().addItems(listOf(CatalogCollectionCrossRef(existingId, tabId)))

        val incoming = KotatsuBackupFile(
            categories = listOf("Action", "New Shelf"),
            favorites = listOf(
                KotatsuBackupEntry(
                    url = "/manga/hero",
                    title = "Old Kotatsu Name",
                    source = "MangaDex",
                    category = "New Shelf",
                    chapter = 2f,
                    status = "READING",
                    trackerId = 999L,
                    trackerService = KotatsuTrackerMapper.toKotatsuServiceId(TrackService.SHIKIMORI),
                ),
            ),
            history = listOf(
                KotatsuBackupEntry(
                    url = "/manga/hero",
                    title = "Hero",
                    source = "MangaDex",
                    chapter = 5f,
                    historyAt = 10_000L,
                ),
            ),
            bookmarks = listOf(
                KotatsuBackupEntry(
                    url = "/manga/hero",
                    title = "Hero",
                    source = "MangaDex",
                    chapter = 5f,
                    bookmark = "Chapter 5",
                ),
            ),
        )

        val report = KotatsuImporter(db, resolveSource = { _, _ -> 101L }).apply(incoming)
        assertEquals(0, report.importedTracks) // Kept account-bound local track untouched!

        val item = db.catalog().find(101L, "/manga/hero")!!
        assertEquals("Local Hero Title", item.title)
        assertEquals("Kept Author", item.author)

        val chapter = db.catalog().chapters(existingId).single()
        assertEquals(999_999L, chapter.lastReadAt)
        assertEquals(14, chapter.lastPageRead)
        assertTrue(chapter.bookmarked)

        val shelves = db.collections().collectionsOfItem(existingId).toSet()
        assertEquals(2, shelves.size)

        val track = db.tracks().get(existingId, TrackService.SHIKIMORI.id)!!
        assertEquals(111L, track.remoteId)
        assertEquals(50f, track.lastChapterRead)
        assertEquals(42L, track.accountId)
    }

    @Test
    fun `reads multi-entry kotatsu zip and exports DAO state without secrets`() = runBlocking {
        val multiZip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("categories"))
                zip.write("""[{"category_id":7,"title":"Fantasy"}]""".encodeToByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("favourites"))
                zip.write(
                    """[{"manga_id":10,"category_id":7,"manga":{"id":10,"title":"Multi Entry","url":"/m/10","source":"MangaDex"}}]"""
                        .encodeToByteArray(),
                )
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("scrobblings"))
                zip.write(
                    """[{"manga_id":10,"scrobbler":4,"target_id":8080,"status":"PAUSED"}]""".encodeToByteArray(),
                )
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("settings"))
                zip.write("""{"secret_token":"must-be-ignored"}""".encodeToByteArray())
                zip.closeEntry()
            }
        }.toByteArray()

        val manager = BackupManager(context, db, AppSettings(context))
        val parsed = manager.importKotatsu(ByteArrayInputStream(multiZip))
        assertEquals(listOf("Fantasy"), parsed.categories)
        assertEquals(4, parsed.favorites.single().trackerService)
        assertEquals(8080L, parsed.favorites.single().trackerId)

        val importer = KotatsuImporter(db, resolveSource = { s, _ -> if (s == "MangaDex") 101L else null })
        val report = importer.import(ByteArrayInputStream(multiZip))
        assertEquals(1, report.importedFavorites)
        assertEquals(1, report.importedTracks)

        val item = db.catalog().find(101L, "/m/10")!!
        val track = db.tracks().get(item.id, TrackService.KITSU.id)!!
        assertEquals(8080L, track.remoteId)
        assertEquals(TrackStatus.ON_HOLD.code, track.status)

        // Add chapter history + bookmark + a local EPUB (which must be counted as skipped on Kotatsu export).
        db.catalog().insertChapters(
            listOf(
                ChapterEntity(
                    itemId = item.id,
                    url = "/c/3",
                    name = "Chapter 3",
                    number = 3f,
                    scanlator = null,
                    uploadDate = 0L,
                    read = true,
                    bookmarked = true,
                    lastPageRead = 2,
                    downloaded = false,
                    localPath = null,
                    isNew = false,
                    sourceOrder = 0,
                    fetchedAt = 100L,
                    lastReadAt = 20_000L,
                ),
            ),
        )

        val exportedZip = ByteArrayOutputStream()
        val exportResult = KotatsuExporter(db, sourceNameOf = { if (it == 101L) "MangaDex" else null })
            .export(exportedZip)
        assertEquals(1, exportResult.favorites)
        assertEquals(1, exportResult.history)
        assertEquals(1, exportResult.bookmarks)
        assertEquals(1, exportResult.categories)
        assertTrue(exportResult.hasAnything)

        val reimported = KotatsuBackupCodec().read(ByteArrayInputStream(exportedZip.toByteArray()))
        assertEquals("Multi Entry", reimported.favorites.single().title)
        assertEquals("Fantasy", reimported.favorites.single().category)
        assertEquals(4, reimported.favorites.single().trackerService)
        assertEquals(8080L, reimported.favorites.single().trackerId)
        assertEquals(3f, reimported.history.single().chapter)
        assertEquals(20_000L, reimported.history.single().historyAt)
        assertEquals("Chapter 3", reimported.bookmarks.single().bookmark)
        assertFalse(exportedZip.toString().contains("secret_token"))
    }
}
