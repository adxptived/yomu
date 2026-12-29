package app.yomu.data.tracking

import app.yomu.core.database.BookEntity
import app.yomu.core.database.ChapterEntity
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.TrackEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.common.AppError
import app.yomu.core.common.SecretCipher
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalTrackingTest {
    private val context = RuntimeEnvironment.getApplication()
    private val db = YomuDatabase.build(context, inMemory = true)
    private val store = TrackerStore(context, trackerTestCipher())
    private val service = TrackService.ANILIST
    private val fake = FakeTracker(store)
    private val manager = TrackerManager(null, db, store, TrackerKeys(), { OkHttpClient() }, null, listOf(fake))
    private val result = TrackSearchResult(22, "Series", url = "https://anilist.co/manga/22", totalChapters = 100)

    private class FakeTracker(store: TrackerStore) : Tracker(TrackService.ANILIST, store, TrackerKeys(), { OkHttpClient() }) {
        var remote: TrackEntry? = null
        var failSave = false
        var refuseToken = false
        var expired = false
        var failFind = false
        var deleted = false
        val saved = mutableListOf<TrackEntry>()
        override val redirectHost = "local-test"
        override fun authUrl(state: String) = "https://example.invalid"
        override suspend fun finishLogin(redirect: String) = Unit
        override suspend fun search(query: String) = emptyList<TrackSearchResult>()
        override suspend fun find(remoteId: Long): TrackEntry? {
            if (failFind) throw IOException("offline")
            return remote
        }
        override suspend fun save(entry: TrackEntry): TrackEntry {
            if (expired) throw TrackerException("expired", unauthorized = true, code = 401)
            if (refuseToken) throw TrackerException("${TrackService.ANILIST.displayName}: sign in again", unauthorized = true, code = 401)
            if (failSave) throw IOException("offline")
            saved += entry
            return entry.also { remote = it }
        }
        override suspend fun delete(entry: TrackEntry) { deleted = true }
    }
    private suspend fun addBook(title: String = "Local") = db.books().insert(BookEntity(
        title = title, sortTitle = title, authorsText = "", seriesName = null, seriesId = null, seriesIndex = null,
        language = null, description = null, publisher = null, format = "CBZ", uri = "file:///$title.cbz", isLinked = false,
        fileSize = 123, fileHash = "hash-$title", coverPath = null, status = "READING", isManga = true,
        addedAt = 1, lastReadAt = 2, progress = .75f, readerSettingsJson = null,
    ))
    @After fun tearDown() { store.logout(service); db.close() }

    @Test fun unavailableKeystoreLeavesThePreviousAccountAndTokenUntouched() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        var canEncrypt = false
        val cipher = object : SecretCipher("tracker-test", key) {
            override fun encode(value: String): String? = if (canEncrypt) super.encode(value) else null
        }
        val protectedStore = TrackerStore(context, cipher)
        val preferences = context.getSharedPreferences("trackers", android.content.Context.MODE_PRIVATE)
        protectedStore.logout(service)
        assertThrows(AppError.SecretStorage::class.java) { protectedStore.saveAccount(service, "new", "refresh", 1, 9, "reader") }
        assertFalse(preferences.contains("${service.id}.token"))

        canEncrypt = true
        protectedStore.saveAccount(service, "previous", "previous-refresh", 2, 42, "previous-reader")
        val before = preferences.all
        canEncrypt = false
        assertThrows(AppError.SecretStorage::class.java) { protectedStore.saveAccount(service, "new", "refresh", 1, 9, "reader") }
        assertEquals(before, preferences.all)
        assertEquals("previous", protectedStore.token(service))
        protectedStore.logout(service)
        assertNull(protectedStore.token(service))
    }

    @Test fun bindPreservesRemoteAndDoesNotConvertPageProgressIntoChapters() = runBlocking {
        store.saveAccount(service, "token", null, 0, 42, "reader")
        val bookId = addBook()
        fake.remote = TrackEntry(service, 22, title = "Series", url = result.url, status = TrackStatus.READING, lastChapterRead = 7f, score = 8f)
        val track = manager.bindBook(bookId, service, result)
        assertEquals(bookId, track.bookId); assertNull(track.itemId)
        assertEquals(7f, track.lastChapterRead, .001f); assertEquals(8f, track.score, .001f)
        assertTrue(fake.saved.isEmpty())
        assertEquals(bookId, db.tracks().observeWithItems().first().single().track.bookId)
    }

    @Test fun localEditsQueueOfflineThenSendAndUnlinkWithoutDeletingRemote() = runBlocking {
        store.saveAccount(service, "token", null, 0, 42, "reader")
        val id = addBook(); val track = manager.bindBook(id, service, result)
        store.logout(service)
        assertFalse(manager.update(track, with(TrackerManager) { track.toEntry() }.copy(lastChapterRead = 12f)))
        assertTrue(db.tracks().getBook(id, service.id)!!.pending)
        assertEquals(0, manager.pushPending())
        store.saveAccount(service, "token", null, 0, 42, "reader")
        assertEquals(0, manager.pushPending())
        val sent = db.tracks().getBook(id, service.id)!!
        assertEquals(12f, sent.lastChapterRead, .001f); assertFalse(sent.pending); assertEquals(id, sent.bookId)
        manager.unbind(sent, false)
        assertNull(db.tracks().getBook(id, service.id)); assertFalse(fake.deleted)
    }

    @Test fun staleUiEditsAreAppliedToLatestEntry() = runBlocking {
        store.saveAccount(service, "token", null, 0, 42, "reader")
        val bookId = addBook(); val stale = manager.bindBook(bookId, service, result)
        assertTrue(manager.edit(stale) { it.copy(score = 9f) })
        assertTrue(manager.edit(stale) { it.copy(lastChapterRead = 14f) })
        val current = db.tracks().getBook(bookId, service.id)!!
        assertEquals(9f, current.score, .001f); assertEquals(14f, current.lastChapterRead, .001f)
        assertEquals(9f, fake.saved.last().score, .001f)
    }

    @Test fun failedSaveStaysPendingAndRetries() = runBlocking {
        store.saveAccount(service, "token", null, 0, 42, "reader")
        val bookId = addBook(); val row = manager.bindBook(bookId, service, result)
        fake.failSave = true
        assertFalse(manager.edit(row) { it.copy(lastChapterRead = 8f) })
        assertEquals(1, manager.pushPending())
        assertTrue(db.tracks().getBook(bookId, service.id)!!.pending)
        fake.failSave = false
        assertEquals(0, manager.pushPending())
        val sent = db.tracks().getBook(bookId, service.id)!!
        assertFalse(sent.pending); assertEquals(8f, sent.lastChapterRead, .001f)
    }

    @Test fun expiredSessionKeepsProgressUntilTheSameAccountSignsInAgain() = runBlocking {
        store.saveAccount(service, "old-token", null, 0, 42, "reader")
        val book = addBook()
        val row = manager.bindBook(book, service, result)
        fake.saved.clear()
        fake.expired = true
        assertFalse(manager.edit(row) { it.copy(lastChapterRead = 9f) })
        assertFalse(fake.loggedIn())
        assertTrue(db.tracks().byId(row.id)!!.pending)
        assertEquals(0, manager.pushPending())
        assertTrue(fake.saved.isEmpty())

        fake.expired = false
        store.saveAccount(service, "new-token", null, 0, 42, "reader")
        assertEquals(0, manager.pushPending())
        assertEquals(row.remoteId, fake.saved.single().remoteId)
        assertEquals(9f, fake.saved.single().lastChapterRead, .001f)
        assertFalse(db.tracks().byId(row.id)!!.pending)
    }

    @Test fun anotherAccountCannotSendThePreviousAccountsPendingProgress() = runBlocking {
        store.saveAccount(service, "old-token", null, 0, 42, "reader")
        val row = manager.bindBook(addBook(), service, result)
        fake.saved.clear()
        fake.refuseToken = true
        assertFalse(manager.edit(row) { it.copy(lastChapterRead = 9f) })

        fake.refuseToken = false
        store.saveAccount(service, "other-token", null, 0, 73, "other-reader")
        assertEquals(0, manager.pushPending())
        manager.refreshBook(row.bookId!!)
        assertTrue(runCatching { manager.edit(row) { it.copy(lastChapterRead = 15f) } }.exceptionOrNull() is TrackerException)
        assertTrue(runCatching { manager.unbind(row, removeRemote = true) }.exceptionOrNull() is TrackerException)
        assertTrue(fake.saved.isEmpty())
        assertFalse(fake.deleted)
        assertTrue(db.tracks().byId(row.id)!!.pending)

        store.saveAccount(service, "new-token", null, 0, 42, "reader")
        assertEquals(0, manager.pushPending())
        assertEquals(9f, fake.saved.single().lastChapterRead, .001f)
    }

    @Test fun restoredPendingProgressWithUnknownOwnerIsKeptLocally() = runBlocking {
        val book = addBook()
        val id = db.tracks().insert(TrackEntity(
            itemId = null, bookId = book, service = service.id, remoteId = 22,
            libraryId = 77, title = "Series", url = result.url, status = 2, lastChapterRead = 9f, pending = true,
        ))
        store.saveAccount(service, "token", null, 0, 42, "reader")
        assertEquals(0, manager.pushPending())
        manager.refreshBook(book)
        assertTrue(fake.saved.isEmpty())
        assertTrue(db.tracks().byId(id)!!.pending)
        assertEquals(9f, db.tracks().byId(id)!!.lastChapterRead, .001f)
    }

    @Test fun syncedBindingRefreshesServiceStateBeforeEditing() = runBlocking {
        val book = addBook()
        val id = db.tracks().insert(TrackEntity(itemId = null, bookId = book, service = service.id, remoteId = 22,
            libraryId = TrackerManager.NEEDS_REMOTE_REFRESH, title = "Series", url = result.url, status = 2))
        val row = db.tracks().byId(id)!!
        val failure = runCatching { manager.edit(row) { it.copy(lastChapterRead = 13f) } }.exceptionOrNull()
        assertTrue(failure is TrackerException)
        assertEquals(TrackerManager.NEEDS_REMOTE_REFRESH, db.tracks().byId(id)!!.libraryId)
        assertTrue(fake.saved.isEmpty())
        store.saveAccount(service, "token", null, 0, 42, "reader")
        fake.remote = TrackEntry(service, 22, libraryId = 77, title = "Series", url = result.url,
            status = TrackStatus.READING, score = 9f, lastChapterRead = 12f)
        assertTrue(manager.edit(row) { it.copy(lastChapterRead = 13f) })
        assertEquals(9f, fake.saved.single().score, .001f)
        assertEquals(13f, fake.saved.single().lastChapterRead, .001f)
        assertEquals(77L, fake.saved.single().libraryId)
    }

    @Test fun syncedBindingWithoutRemoteEntryCanBeEditedAfterChecking() = runBlocking {
        val book = addBook()
        val id = db.tracks().insert(TrackEntity(itemId = null, bookId = book, service = service.id, remoteId = 22,
            libraryId = TrackerManager.NEEDS_REMOTE_REFRESH, title = "Series", url = result.url, status = 2))
        store.saveAccount(service, "token", null, 0, 42, "reader")
        assertTrue(manager.edit(db.tracks().byId(id)!!) { it.copy(score = 8f) })
        assertEquals(0L, fake.saved.single().libraryId)
        assertEquals(8f, fake.saved.single().score, .001f)
    }

    @Test fun networkErrorNeverClearsUnrefreshedBindingOrSendsDefaults() = runBlocking {
        val book = addBook()
        val id = db.tracks().insert(TrackEntity(itemId = null, bookId = book, service = service.id, remoteId = 22,
            libraryId = TrackerManager.NEEDS_REMOTE_REFRESH, title = "Series", url = result.url, status = 2))
        store.saveAccount(service, "token", null, 0, 42, "reader")
        fake.failFind = true
        val row = db.tracks().byId(id)!!
        assertTrue(runCatching { manager.edit(row) { it.copy(score = 7f) } }.exceptionOrNull() is IOException)
        assertTrue(runCatching { manager.update(row, with(TrackerManager) { row.toEntry() }) }.exceptionOrNull() is TrackerException)
        assertEquals(TrackerManager.NEEDS_REMOTE_REFRESH, db.tracks().byId(id)!!.libraryId)
        assertTrue(fake.saved.isEmpty())
    }

    @Test fun automaticOnlineProgressFetchesSyncedBindingBeforeSending() = runBlocking {
        val title = db.catalog().insert(CatalogItemEntity(sourceId = 1, url = "/22", title = "Series", author = null, artist = null,
            description = null, genres = "", status = 0, coverUrl = null, type = "MANGA", favorite = true, categoryId = null,
            addedAt = 1, lastUpdateAt = 1, initialized = true))
        db.catalog().insertChapters(listOf(ChapterEntity(itemId = title, url = "/22/13", name = "13", number = 13f,
            scanlator = null, uploadDate = 0, read = true, bookmarked = false, lastPageRead = 0, downloaded = false,
            localPath = null, isNew = false, sourceOrder = 0, fetchedAt = 0, lastReadAt = 1)))
        val id = db.tracks().insert(TrackEntity(itemId = title, service = service.id, remoteId = 22,
            libraryId = TrackerManager.NEEDS_REMOTE_REFRESH, title = "Series", url = result.url, status = 2))
        assertEquals(0, manager.advance(title))
        assertTrue(fake.saved.isEmpty())
        store.saveAccount(service, "token", null, 0, 42, "reader")
        fake.failFind = true
        assertEquals(0, manager.advance(title))
        assertEquals(TrackerManager.NEEDS_REMOTE_REFRESH, db.tracks().byId(id)!!.libraryId)
        assertTrue(fake.saved.isEmpty())
        fake.failFind = false
        fake.remote = TrackEntry(service, 22, libraryId = 77, title = "Series", url = result.url,
            status = TrackStatus.READING, score = 9f, lastChapterRead = 12f)
        assertEquals(1, manager.advance(title))
        assertEquals(9f, fake.saved.single().score, .001f)
        assertEquals(13f, fake.saved.single().lastChapterRead, .001f)
        assertEquals(77L, db.tracks().byId(id)!!.libraryId)
    }

    @Test fun aRefusedTokenSignsOutAndKeepsThePendingProgressForTheNextSignIn() = runBlocking {
        store.saveAccount(service, "token", null, 0, 42, "reader")
        val bookId = addBook()
        val row = manager.bindBook(bookId, service, result)
        // The service refuses the token it was given: the account is signed out, the edit is not lost.
        fake.refuseToken = true
        assertFalse(manager.edit(row) { it.copy(lastChapterRead = 9f) })
        assertNull("a refused token signs the service out", store.token(service))
        val queued = db.tracks().getBook(bookId, service.id)!!
        assertTrue(queued.pending)
        assertEquals(9f, queued.lastChapterRead, .001f)
        assertEquals("nothing is sent while signed out", 0, manager.pushPending())
        // Signing in again sends what was waiting, without asking the reader to repeat the edit.
        fake.refuseToken = false
        store.saveAccount(service, "token-2", null, 0, 42, "reader")
        assertEquals(0, manager.pushPending())
        val sent = db.tracks().getBook(bookId, service.id)!!
        assertFalse(sent.pending)
        assertEquals(9f, sent.lastChapterRead, .001f)
        assertEquals(9f, fake.saved.last().lastChapterRead, .001f)
    }

    @Test fun localAndOnlineIdsDoNotCollideAndDeletionCascadesOnlyOwnTrack() = runBlocking {
        store.saveAccount(service, "token", null, 0, 42, "reader")
        val id = addBook()
        val online = db.catalog().insert(CatalogItemEntity(id = id, sourceId = 1, url = "/1", title = "Online", author = null, artist = null,
            description = null, genres = "", status = 0, coverUrl = null, type = "MANGA", favorite = true, categoryId = null,
            addedAt = 1, lastUpdateAt = 1, initialized = true))
        db.tracks().insert(TrackEntity(itemId = online, service = service.id, remoteId = 99, title = "Online", url = "", status = 1))
        manager.bindBook(id, service, result)
        assertEquals(2, db.tracks().observeWithItems().first().size)
        db.books().delete(listOf(id))
        assertEquals(1, db.tracks().all().size); assertEquals(online, db.tracks().all().single().itemId)
    }

    @Test fun automaticAlignmentKeepsRemoteProgressWhenTheSourceIsBehind() = runBlocking {
        val settings = app.yomu.core.datastore.AppSettings(context)
        settings.trackAlignProgress.set(true)
        try {
            val aligned = TrackerManager(null, db, store, TrackerKeys(), { OkHttpClient() }, settings, listOf(fake))
            store.saveAccount(service, "token", null, 0, 42, "reader")
            val title = db.catalog().insert(CatalogItemEntity(sourceId = 1, url = "/22", title = "Series", author = null, artist = null,
                description = null, genres = "", status = 0, coverUrl = null, type = "MANGA", favorite = true, categoryId = null,
                addedAt = 1, lastUpdateAt = 1, initialized = true))
            db.catalog().insertChapters(listOf(ChapterEntity(itemId = title, url = "/22/12", name = "12", number = 12f,
                scanlator = null, uploadDate = 0, read = true, bookmarked = false, lastPageRead = 0, downloaded = false,
                localPath = null, isNew = false, sourceOrder = 0, fetchedAt = 0, lastReadAt = 1)))
            db.tracks().insert(TrackEntity(itemId = title, service = service.id, remoteId = 22, title = "Series", url = result.url,
                status = TrackStatus.READING.code, lastChapterRead = 10f, accountId = 42))
            fake.remote = TrackEntry(service, 22, title = "Series", url = result.url, status = TrackStatus.READING, lastChapterRead = 20f)

            assertEquals(0, aligned.advance(title))
            assertEquals(20f, fake.remote!!.lastChapterRead, .001f)
            assertTrue(fake.saved.isEmpty())

            val previous = db.tracks().get(title, service.id)!!
            db.tracks().update(previous.copy(lastChapterRead = 12f, pending = true))
            fake.failFind = true
            assertEquals(1, aligned.pushPending())
            assertTrue(fake.saved.isEmpty())
            fake.failFind = false
            assertEquals(0, aligned.pushPending())
            assertEquals(20f, fake.remote!!.lastChapterRead, .001f)
        } finally {
            settings.trackAlignProgress.set(false)
        }
    }
}
