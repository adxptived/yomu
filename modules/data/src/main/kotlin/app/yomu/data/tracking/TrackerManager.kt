package app.yomu.data.tracking

import android.content.Context
import app.yomu.data.R
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.yomu.core.database.TrackEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.repository.toDomain
import app.yomu.domain.catalog.ChapterOrder
import app.yomu.domain.tracking.ProgressAlign
import app.yomu.domain.tracking.ProgressParticipant
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackProgress
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * Tracking (2.0.0): the online library's titles linked to their entries on MyAnimeList, AniList and Shikimori.
 * Reading a chapter moves the entry forward; a change that cannot be sent (offline, error) stays pending and is retried
 * by [TrackSyncWorker].
 */
class TrackerManager(
    private val context: Context?,
    private val db: YomuDatabase,
    val store: TrackerStore,
    keys: TrackerKeys,
    client: () -> OkHttpClient,
    private val settings: AppSettings?,
    val trackers: List<Tracker> = listOf(
        AniListTracker(store, keys, client, titleLanguage = { app.yomu.domain.tracking.TrackTitleLanguage.of(settings?.trackTitleLanguage?.get()) }),
        MyAnimeListTracker(store, keys, client, titleLanguage = { app.yomu.domain.tracking.TrackTitleLanguage.of(settings?.trackTitleLanguage?.get()) }),
        ShikimoriTracker(store, keys, client, titleLanguage = { app.yomu.domain.tracking.TrackTitleLanguage.of(settings?.trackTitleLanguage?.get()) }),
        KitsuTracker(store, keys, client, titleLanguage = { app.yomu.domain.tracking.TrackTitleLanguage.of(settings?.trackTitleLanguage?.get()) }),
        MangaUpdatesTracker(store, keys, client),
    ),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + app.yomu.core.common.AntiCrash.backgroundHandler)
    private val mutex = Mutex()

    fun tracker(service: TrackService): Tracker = trackers.first { it.service == service }

    suspend fun finishLogin(service: TrackService, redirect: String) = mutex.withLock {
        tracker(service).run { changeAccount { finishLogin(redirect) } }
    }

    suspend fun loginWithPassword(service: TrackService, username: String, password: String) = mutex.withLock {
        tracker(service).run { changeAccount { loginWithPassword(username, password) } }
    }

    suspend fun logout(service: TrackService) = mutex.withLock {
        tracker(service).run { changeAccount { logout() } }
    }

    private fun accountId(service: TrackService): Long? =
        store.userId(service).takeIf { it > 0 && tracker(service).loggedIn() }

    private fun requireAccount(service: TrackService): Long = accountId(service) ?: throw accountMismatch()

    private fun canSend(track: TrackEntity, service: TrackService): Boolean =
        track.accountId != null && track.accountId == accountId(service)

    private fun accountMismatch() = TrackerException(
        context?.getString(R.string.track_account_required) ?: "Sign in to the account that linked this title or link it again.",
    )

    /** The tracker whose redirect this is (`yomu://anilist-auth…`); scheme and host must match exactly. */
    fun trackerForRedirect(uri: String): Tracker? {
        val parsed = runCatching { java.net.URI(uri) }.getOrNull() ?: return null
        if (!parsed.scheme.equals("yomu", ignoreCase = true)) return null
        val host = parsed.host ?: return null
        return trackers.firstOrNull { !it.passwordLogin && it.redirectHost.equals(host, ignoreCase = true) }
    }

    fun observe(itemId: Long): Flow<List<TrackEntity>> = db.tracks().observe(itemId)
    fun observeBook(bookId: Long): Flow<List<TrackEntity>> = db.tracks().observeBook(bookId)

    /** The reader's entry of a tracker title (C3): private fields are shown only when one exists. */
    suspend fun trackFor(service: TrackService, remoteId: Long): TrackEntity? {
        val linked = db.tracks().byRemote(service.id, remoteId)
        return tracker(service).find(remoteId)?.toEntity(linked?.itemId, linked?.id ?: 0L, System.currentTimeMillis(), linked?.bookId)
    }

    /** The local online title behind a tracker title, when the reader linked one; null = offer "Find a source". */
    suspend fun localItemId(service: TrackService, remoteId: Long): Long? =
        db.tracks().byRemote(service.id, remoteId)?.itemId?.takeIf { it > 0 }

    suspend fun localBookId(service: TrackService, remoteId: Long): Long? =
        db.tracks().byRemote(service.id, remoteId)?.bookId?.takeIf { it > 0 }

    /** Highest chapter number read in the title (0 = none). */
    private suspend fun readUpTo(itemId: Long): Float = db.catalog().chapters(itemId).filter { it.read && it.number > 0 }.maxOfOrNull { it.number } ?: 0f

    /** Local normalized rating (0–10, 0 = unrated) from `work_ratings` or legacy 1–5 book stars. */
    private suspend fun localScoreForTitle(itemId: Long): Float {
        if (settings?.trackSyncRatings?.get() == false) return 0f
        val score100 = db.ratings().getRating("title:$itemId")?.score100 ?: 0
        return if (score100 > 0) (score100 / 10f).coerceIn(0f, 10f) else 0f
    }

    private suspend fun localScoreForBook(bookId: Long, legacyRating: Int): Float {
        if (settings?.trackSyncRatings?.get() == false) return 0f
        val score100 = db.ratings().getRating("book:$bookId")?.score100?.takeIf { it > 0 } ?: (legacyRating * 20)
        return if (score100 > 0) (score100 / 10f).coerceIn(0f, 10f) else 0f
    }

    /**
     * Links the title to [result]. An entry the user already has there is kept; the larger progress wins (Yomu's read
     * chapters or the service's); local Yomu rating is carried over if the remote entry has no score yet; a new entry
     * starts as reading (or planned when nothing is read yet).
     */
    suspend fun bind(itemId: Long, service: TrackService, result: TrackSearchResult): TrackEntity = mutex.withLock {
        val account = requireAccount(service)
        val t = tracker(service)
        val now = System.currentTimeMillis()
        val read = readUpTo(itemId)
        val localScore = localScoreForTitle(itemId)
        val remote = t.find(result.remoteId)
        var entry = (remote ?: TrackEntry(service, result.remoteId, title = result.title, url = result.url, status = TrackStatus.PLAN_TO_READ))
            .let { it.copy(title = it.title.ifBlank { result.title }, url = it.url.ifBlank { result.url }, totalChapters = it.totalChapters.takeIf { n -> n > 0 } ?: result.totalChapters) }
        var changed = false
        TrackProgress.afterReading(entry, read, now)?.let { entry = it; changed = true }
        if (entry.score <= 0f && localScore > 0f) {
            entry = entry.copy(score = localScore)
            changed = true
        }
        val saved = if (remote == null || changed) t.save(entry).withLocal(entry) else entry
        val old = db.tracks().get(itemId, service.id)
        val entity = saved.toEntity(itemId, old?.id ?: 0, now).copy(accountId = account)
        if (old == null) db.tracks().insert(entity) else db.tracks().update(entity)
        db.tracks().get(itemId, service.id) ?: entity
    }

    /** Local files have no reliable service chapter numbering: preserve remote progress, carry over status & local rating. */
    suspend fun bindBook(bookId: Long, service: TrackService, result: TrackSearchResult): TrackEntity = mutex.withLock {
        val book = requireNotNull(db.books().get(bookId)) { "Book not found" }
        val account = requireAccount(service)
        val t = tracker(service)
        val now = System.currentTimeMillis()
        val localScore = localScoreForBook(bookId, book.rating)
        val remote = t.find(result.remoteId)
        val defaultStatus = when (book.status.uppercase()) {
            "FINISHED" -> TrackStatus.COMPLETED
            "READING" -> TrackStatus.READING
            "DROPPED" -> TrackStatus.DROPPED
            "ON_HOLD" -> TrackStatus.ON_HOLD
            else -> TrackStatus.PLAN_TO_READ
        }
        var entry = (remote ?: TrackEntry(
            service = service,
            remoteId = result.remoteId,
            title = result.title,
            url = result.url,
            status = defaultStatus,
            startedAt = if (defaultStatus == TrackStatus.READING || defaultStatus == TrackStatus.COMPLETED) now else 0L,
            finishedAt = if (defaultStatus == TrackStatus.COMPLETED) now else 0L,
        )).let {
            it.copy(
                title = it.title.ifBlank { result.title },
                url = it.url.ifBlank { result.url },
                totalChapters = it.totalChapters.takeIf { n -> n > 0 } ?: result.totalChapters,
            )
        }
        var scoreApplied = false
        if (entry.score <= 0f && localScore > 0f) {
            entry = entry.copy(score = localScore)
            scoreApplied = true
        }
        val saved = if (remote == null || scoreApplied) t.save(entry).withLocal(entry) else entry
        val old = db.tracks().getBook(bookId, service.id)
        val row = saved.toEntity(null, old?.id ?: 0, now, bookId).copy(accountId = account)
        if (old == null) db.tracks().insert(row) else db.tracks().update(row)
        db.tracks().getBook(bookId, service.id) ?: row
    }

    /**
     * Adds or updates an entry directly on [service] without requiring a local catalog link (for example, logging an
     * already-read or rated manga from the Tracking tab or a tracker title page). Updates any linked local row too.
     */
    suspend fun saveDirectEntry(service: TrackService, entry: TrackEntry): TrackEntity = mutex.withLock {
        val account = requireAccount(service)
        val t = tracker(service)
        val now = System.currentTimeMillis()
        val existingRemote = if (entry.libraryId <= 0L) runCatching { t.find(entry.remoteId) }.getOrNull() else null
        val prepared = entry.copy(
            service = service,
            libraryId = entry.libraryId.takeIf { it > 0L } ?: existingRemote?.libraryId ?: 0L,
            startedAt = entry.startedAt.takeIf { it > 0L }
                ?: existingRemote?.startedAt?.takeIf { it > 0L }
                ?: if (entry.status == TrackStatus.READING || entry.status == TrackStatus.COMPLETED) now else 0L,
            finishedAt = entry.finishedAt.takeIf { it > 0L }
                ?: existingRemote?.finishedAt?.takeIf { it > 0L }
                ?: if (entry.status == TrackStatus.COMPLETED) now else 0L,
        )
        val saved = t.save(prepared).withLocal(prepared)
        val linked = db.tracks().byRemote(service.id, saved.remoteId)
        val entity = saved.toEntity(linked?.itemId, linked?.id ?: 0L, now, linked?.bookId)
            .copy(accountId = account, pending = false)
        if (linked != null) {
            db.tracks().update(entity)
        }
        entity
    }

    /**
     * Pushes local Yomu ratings (`work_ratings`) to linked signed-in tracker entries. By default only fills entries
     * that have no score yet on the tracker; pass [overwriteExisting] = true to replace existing tracker scores too.
     */
    suspend fun pushLocalRatings(overwriteExisting: Boolean = false): Int = mutex.withLock {
        val allTracks = db.tracks().all()
        var updated = 0
        val now = System.currentTimeMillis()
        for (track in allTracks) {
            val service = TrackService.of(track.service) ?: continue
            if (!tracker(service).loggedIn() || !canSend(track, service)) continue
            if (!overwriteExisting && track.score > 0f) continue
            val localScore = when {
                track.itemId != null -> {
                    val s100 = db.ratings().getRating("title:${track.itemId}")?.score100 ?: 0
                    if (s100 > 0) (s100 / 10f).coerceIn(0f, 10f) else 0f
                }
                track.bookId != null -> {
                    val bookId = track.bookId ?: continue
                    val book = db.books().get(bookId)
                    val s100 = db.ratings().getRating("book:$bookId")?.score100?.takeIf { it > 0 }
                        ?: ((book?.rating ?: 0) * 20)
                    if (s100 > 0) (s100 / 10f).coerceIn(0f, 10f) else 0f
                }
                else -> 0f
            }
            if (localScore <= 0f || localScore == track.score) continue
            val desired = track.toEntry().copy(score = localScore)
            try {
                val saved = tracker(service).save(desired).withLocal(desired)
                db.tracks().update(
                    saved.toEntity(track.itemId, track.id, now, track.bookId)
                        .copy(accountId = track.accountId, pending = false),
                )
                updated++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Failed pushing rating to %s for %s", service.displayName, track.title)
            }
        }
        updated
    }

    suspend fun refreshBook(bookId: Long) {
        var error: Exception? = null
        db.tracks().forBook(bookId).forEach { track ->
            try { refreshEntry(track) } catch (e: CancellationException) { throw e } catch (e: Exception) { if (error == null) error = e }
        }
        error?.let { throw it }
    }

    /** Serialises edits and sends so an older in-flight response cannot overwrite a newer local change. */
    suspend fun update(track: TrackEntity, entry: TrackEntry): Boolean = mutex.withLock {
        val current = db.tracks().byId(track.id) ?: return@withLock false
        // A full entry from a stale UI could contain placeholder values and overwrite remote state.
        if (current.accountId == null) throw accountMismatch()
        saveEdit(current, entry)
    }

    /** Apply a UI edit to the latest row, not a stale snapshot captured before another edit. */
    suspend fun edit(track: TrackEntity, transform: (TrackEntry) -> TrackEntry): Boolean = mutex.withLock {
        val current = db.tracks().byId(track.id) ?: return@withLock false
        val ready = resolveImported(current)
        saveEdit(ready, transform(ready.toEntry()))
    }

    private suspend fun saveEdit(track: TrackEntity, entry: TrackEntry): Boolean {
        val service = TrackService.of(track.service) ?: throw accountMismatch()
        if (track.accountId == null || (tracker(service).loggedIn() && !canSend(track, service))) throw accountMismatch()
        val local = entry.toEntity(track.itemId, track.id, System.currentTimeMillis(), track.bookId)
            .copy(pending = true, accountId = track.accountId)
        db.tracks().update(local)
        return push(local)
    }

    /** Unlinks the title; [removeRemote] also deletes the entry from the user's list on the service. */
    suspend fun unbind(track: TrackEntity, removeRemote: Boolean) = mutex.withLock {
        val current = db.tracks().byId(track.id) ?: return@withLock
        if (removeRemote) {
            val service = TrackService.of(current.service) ?: throw accountMismatch()
            if (!canSend(current, service)) throw accountMismatch()
            tracker(service).delete(current.toEntry())
        }
        db.tracks().deleteById(current.id)
    }

    /** Reads the entries from the services again (pending local changes are sent instead); the first error is rethrown. */
    suspend fun refresh(itemId: Long) {
        var error: Exception? = null
        db.tracks().forItem(itemId).forEach { track ->
            try {
                refreshEntry(track)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (error == null) error = e
            }
        }
        error?.let { throw it }
    }

    /**
     * Reads every linked entry from the services again (the profile's Tracking tab): one service failing does not stop the
     * others. Uses bulk [Tracker.fetchUserLibrary] when multiple entries share a service instead of N individual calls.
     * Returns the number of entries that could not be read and the first error.
     */
    suspend fun refreshAll(): Pair<Int, Exception?> {
        var failed = 0
        var first: Exception? = null
        val allTracks = db.tracks().all()
        val byService = allTracks.groupBy { TrackService.of(it.service) }
        for ((service, tracks) in byService) {
            if (service == null) continue
            val t = tracker(service)
            val bulkEligible = tracks.filter { it.accountId != null && !it.pending && canSend(it, service) }
            val bulkMap: Map<Long, TrackEntry>? = if (bulkEligible.size >= 2 && accountId(service) != null) {
                try {
                    t.fetchUserLibrary().takeIf { it.isNotEmpty() }?.associateBy { it.remoteId }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Bulk tracking refresh failed for %s; falling back to per-entry", service)
                    null
                }
            } else {
                null
            }
            for (track in tracks) {
                try {
                    val bulkRemote = if (bulkMap != null && track.accountId != null && !track.pending) bulkMap[track.remoteId] else null
                    if (bulkRemote != null) {
                        mutex.withLock {
                            val current = db.tracks().byId(track.id) ?: return@withLock
                            if (current.pending || current.accountId == null || !canSend(current, service)) return@withLock
                            val fresh = bulkRemote.withLocal(current.toEntry())
                                .toEntity(current.itemId, current.id, current.updatedAt, current.bookId)
                                .copy(accountId = current.accountId)
                            if (fresh != current) db.tracks().update(fresh.copy(updatedAt = System.currentTimeMillis()))
                        }
                    } else {
                        refreshEntry(track)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Tracking refresh")
                    failed++
                    if (first == null) first = e
                }
            }
        }
        return failed to first
    }

    /** A synced binding is only an identity, not a service account's state. */
    private suspend fun resolveImported(track: TrackEntity): TrackEntity {
        if (track.accountId != null) return track
        if (track.pending) throw accountMismatch()
        val service = TrackService.of(track.service) ?: throw TrackerException("Unsupported tracking service")
        val account = requireAccount(service)
        val t = tracker(service)
        val remote = t.find(track.remoteId)
        if (remote == null && track.libraryId != NEEDS_REMOTE_REFRESH) throw accountMismatch()
        val identity = TrackEntry(service, track.remoteId, title = track.title, url = track.url, status = TrackStatus.PLAN_TO_READ)
        val ready = (remote?.withLocal(identity) ?: identity).toEntity(track.itemId, track.id, System.currentTimeMillis(), track.bookId)
            .copy(accountId = account)
        db.tracks().update(ready)
        return ready
    }

    private suspend fun refreshEntry(snapshot: TrackEntity) = mutex.withLock {
        val track = db.tracks().byId(snapshot.id) ?: return@withLock
        val service = TrackService.of(track.service) ?: return@withLock
        val t = tracker(service)
        if (accountId(service) == null) return@withLock
        if (track.accountId == null) {
            if (!track.pending) resolveImported(track)
            return@withLock
        }
        if (!canSend(track, service)) return@withLock
        if (track.pending) {
            push(track, reconcileQueuedProgress = true)
            return@withLock
        }
        val remote = t.find(track.remoteId) ?: return@withLock
        val fresh = remote.withLocal(track.toEntry()).toEntity(track.itemId, track.id, track.updatedAt, track.bookId)
            .copy(accountId = track.accountId)
        if (fresh != track) db.tracks().update(fresh.copy(updatedAt = System.currentTimeMillis()))
        val linkedItemId = track.itemId
        if (settings?.trackReverseSync?.get() == true && linkedItemId != null && remote.lastChapterRead > 0f) {
            applyRemoteProgressLocked(linkedItemId, remote.lastChapterRead)
        }
    }

    /**
     * Reverse Tracking: pulls [remoteLastChapter] from a tracker into local chapters of [itemId],
     * marking unread chapters with `0 < number <= remoteLastChapter` as read. Returns the count updated.
     */
    suspend fun pullRemoteProgress(itemId: Long, remoteLastChapter: Float): Int = mutex.withLock {
        applyRemoteProgressLocked(itemId, remoteLastChapter)
    }

    /** Mass-links unlinked catalog titles to [service] using [BulkTrackLinker]. */
    suspend fun bulkLink(
        service: TrackService,
        scope: BulkLinkScope = BulkLinkScope.FAVORITES,
        onProgress: (BulkLinkProgress) -> Unit = {},
    ): BulkLinkReport = BulkTrackLinker(db, this).linkUnlinked(service, scope, onProgress)

    /** Mass-unlinks all titles for [service], optionally removing them from the remote site. */
    suspend fun bulkUnlink(service: TrackService, removeRemote: Boolean = false): Int =
        BulkTrackLinker(db, this).unlinkAll(service, removeRemote)

    private suspend fun applyRemoteProgressLocked(itemId: Long, remoteLastChapter: Float): Int {
        if (remoteLastChapter <= 0f) return 0
        val chapters = db.catalog().chapters(itemId)
        val toMark = chapters.filter { !it.read && it.number > 0f && it.number <= remoteLastChapter }
        if (toMark.isEmpty()) return 0
        db.catalog().setRead(toMark.map { it.id }, read = true)
        return toMark.size
    }

    private val chapterReadJobs = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.Job>()

    /** After reading or marking chapters as read: moves the title's entries forward (coalesced per title). */
    fun onChaptersRead(itemId: Long) {
        chapterReadJobs.remove(itemId)?.cancel()
        val job = scope.launch {
            kotlinx.coroutines.delay(CHAPTER_READ_COALESCE_MS)
            runCatching {
                if (settings?.incognito?.flow?.first() == true) return@runCatching
                if (settings != null && !settings.trackAutoUpdate.get()) return@runCatching
                advance(itemId)
            }.onFailure { if (it !is CancellationException) Timber.w(it, "Tracking update") }
        }
        chapterReadJobs[itemId] = job
        job.invokeOnCompletion { chapterReadJobs.remove(itemId, job) }
    }

    /**
     * Applies the read chapters to every entry of the title; returns the number of entries changed. One title at a time:
     * two chapters finished in a row must not send the older progress last.
     *
     * With "The furthest progress wins" on (D2) the linked services are read first: the maximum of Yomu and the
     * services is applied to the ones behind, before the local chapters move anything forward.
     */
    suspend fun advance(itemId: Long): Int = mutex.withLock {
        if (settings?.trackAlignProgress?.get() == true) return@withLock alignLocked(itemId).changes.size
        val tracks = db.tracks().forItem(itemId)
        if (tracks.isEmpty()) return@withLock 0
        val read = readUpTo(itemId)
        val now = System.currentTimeMillis()
        var changed = 0
        tracks.forEach { track ->
            val service = TrackService.of(track.service) ?: return@forEach
            if (track.accountId == null && (track.libraryId != NEEDS_REMOTE_REFRESH || accountId(service) == null)) return@forEach
            if (track.accountId != null && tracker(service).loggedIn() && !canSend(track, service)) return@forEach
            val ready = runCatching { resolveImported(track) }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    Timber.w(error, "Tracking binding could not be resolved for ${track.service}")
                }
                .getOrNull() ?: return@forEach
            val next = TrackProgress.afterReading(ready.toEntry(), read, now) ?: return@forEach
            val local = next.toEntity(itemId, ready.id, now).copy(pending = true, accountId = ready.accountId)
            db.tracks().update(local)
            push(local)
            changed++
        }
        changed
    }

    /** Outcome of one alignment: what moved, what was already waiting and what could not be read. */
    data class AlignResult(
        val target: Float,
        val changes: List<Pair<TrackService, Float>>,
        val localApplied: Float?,
        val deferredRemote: Float?,
        val failed: Map<TrackService, String>,
    ) {
        val anything: Boolean get() = changes.isNotEmpty() || localApplied != null || deferredRemote != null || failed.isNotEmpty()
    }

    /**
     * "The furthest progress wins" (D2) for the title's explicitly linked services: reads their fresh values, takes
     * the maximum of the comparable ones and moves only the lagging participants. Nothing is inferred when the source
     * lacks the chapter, the numbers are fractional or the value is unknown; those cases are returned, not written.
     */
    suspend fun alignProgress(itemId: Long): AlignResult = mutex.withLock { alignLocked(itemId) }

    private suspend fun alignLocked(itemId: Long): AlignResult {
        val tracks = db.tracks().forItem(itemId)
        if (tracks.isEmpty()) return AlignResult(0f, emptyList(), null, null, emptyMap())
        val failed = LinkedHashMap<TrackService, String>()
        val remotes = mutableListOf<ProgressParticipant>()
        val remoteEntries = LinkedHashMap<String, Pair<TrackEntity, TrackEntry>>()
        for (track in tracks) {
            val service = TrackService.of(track.service) ?: continue
            val t = tracker(service)
            val account = accountId(service)
            if (account == null || (track.accountId != null && track.accountId != account) || (track.accountId == null && track.pending)) {
                if (!t.loggedIn() && track.accountId != null && track.pending) {
                    remotes += ProgressParticipant(service.name, track.lastChapterRead, pending = true)
                }
                continue
            }
            val entry = try {
                t.find(track.remoteId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed[service] = e.message.orEmpty()
                null
            }
            if (entry != null) remoteEntries[service.name] = track.copy(accountId = account) to entry
            else if (service !in failed) failed[service] = ""
            val pending = track.lastChapterRead.takeIf { track.pending }
            val confirmed = entry?.lastChapterRead
            val best = listOfNotNull(confirmed, pending).filter { it.isFinite() && it >= 0f }.maxOrNull()
            if (best != null) remotes += ProgressParticipant(service.name, best, pending = track.pending)
        }
        val chapters = db.catalog().chapters(itemId)
        val reliable = ChapterOrder.numbersReliable(chapters.map { it.toDomain() })
        val numbers = chapters.map { it.number }.filter { it.isFinite() && it > 0f }.toSet()
        val localRead = chapters.filter { it.read && it.number in numbers }.maxOfOrNull { it.number } ?: 0f
        val plan = ProgressAlign.plan(
            local = ProgressParticipant("local", localRead),
            remote = remotes,
            localHasChapter = { target ->
                reliable && target in numbers &&
                    numbers.count { it % 1f == 0f && it > localRead && it <= target } >= target - kotlin.math.floor(localRead)
            },
        )
        val written = mutableListOf<Pair<TrackService, Float>>()
        if (reliable && failed.isEmpty()) {
            for (change in plan.changes) {
                val (track, remote) = remoteEntries[change.key] ?: continue
                val service = remote.service
                val desired = remote.copy(lastChapterRead = change.to)
                try {
                    val saved = tracker(service).save(desired)
                    db.tracks().update(saved.withLocal(desired).toEntity(itemId, track.id, System.currentTimeMillis()).copy(accountId = track.accountId))
                    written += service to saved.lastChapterRead
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A later alignment re-reads the remote value before attempting this change again.
                    failed[service] = e.message.orEmpty()
                }
            }
        }
        val applied = plan.applyLocal?.takeIf { failed.isEmpty() }?.let { target ->
            val ids = chapters.filter { !it.read && it.number in numbers && it.number <= target }.map { it.id }
            if (ids.isEmpty()) null else {
                catalogSetRead(ids)
                target
            }
        }
        if (failed.isNotEmpty() && localRead > 0f) {
            // Preserve local progress as pending on any service that failed to respond so TrackSyncWorker retries it.
            val now = System.currentTimeMillis()
            for (track in tracks) {
                val service = TrackService.of(track.service) ?: continue
                if (service in failed && localRead > track.lastChapterRead) {
                    db.tracks().update(track.copy(lastChapterRead = localRead, pending = true, updatedAt = now))
                }
            }
            context?.let { TrackSyncWorker.schedule(it) }
        }
        return AlignResult(plan.target, written, applied, plan.deferred, failed)
    }

    /** Marks chapters read without firing the reader listeners again: alignment is a background correction. */
    private suspend fun catalogSetRead(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        ids.distinct().chunked(900).forEach { batch ->
            db.catalog().setRead(batch, true)
        }
    }

    /**
     * Sends every pending change; returns how many are still pending on services the user is signed in to. Changes for a
     * signed-out service wait for the sign-in (which sends them), so the background retry does not run for them forever.
     */
    suspend fun pushPending(): Int = mutex.withLock {
        val failedServices = HashSet<TrackService>()
        var anyRetryableFailure = false
        for (track in db.tracks().pending()) {
            val service = TrackService.of(track.service) ?: continue
            if (service in failedServices) continue
            val ok = push(track, reconcileQueuedProgress = true, scheduleOnFailure = false)
            if (!ok) {
                failedServices += service
                if (canSend(track, service)) anyRetryableFailure = true
            }
        }
        if (anyRetryableFailure) context?.let { TrackSyncWorker.schedule(it) }
        db.tracks().pending().count { track -> TrackService.of(track.service)?.let { canSend(track, it) } == true }
    }

    private suspend fun push(
        track: TrackEntity,
        reconcileQueuedProgress: Boolean = false,
        scheduleOnFailure: Boolean = true,
    ): Boolean {
        val service = TrackService.of(track.service) ?: return false
        val t = tracker(service)
        if (!canSend(track, service)) return false
        return try {
            val local = track.toEntry()
            val remote = if (reconcileQueuedProgress && track.itemId != null && settings?.trackAlignProgress?.get() == true) {
                t.find(track.remoteId)
            } else null
            val desired = if (remote != null && remote.lastChapterRead > local.lastChapterRead) {
                local.copy(lastChapterRead = remote.lastChapterRead)
            } else local
            val saved = t.save(desired)
            val sent = saved.withLocal(desired).toEntity(track.itemId, track.id, System.currentTimeMillis(), track.bookId)
            db.tracks().update(sent.copy(accountId = track.accountId))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: TrackerException) {
            if (e.unauthorized) t.changeAccount { t.logout() } else if (scheduleOnFailure) context?.let { TrackSyncWorker.schedule(it) }
            Timber.w(e, "Tracking ${service.displayName}")
            false
        } catch (e: Exception) {
            Timber.w(e, "Tracking ${service.displayName}")
            if (scheduleOnFailure) context?.let { TrackSyncWorker.schedule(it) }
            false
        }
    }

    /** What the service answered, with the values it does not keep (dates on Shikimori, names) from the local entry. */
    private fun TrackEntry.withLocal(local: TrackEntry) = copy(
        title = title.ifBlank { local.title },
        url = url.ifBlank { local.url },
        totalChapters = totalChapters.takeIf { it > 0 } ?: local.totalChapters,
        startedAt = startedAt.takeIf { it > 0 } ?: local.startedAt,
        finishedAt = finishedAt.takeIf { it > 0 } ?: local.finishedAt,
        libraryId = libraryId.takeIf { it > 0 } ?: local.libraryId,
    )

    companion object {
        /** Local-only sentinel: the binding was synced, but its account state has not been fetched. */
        const val NEEDS_REMOTE_REFRESH = -1L

        fun TrackEntity.toEntry() = TrackEntry(
            service = TrackService.of(service) ?: TrackService.ANILIST,
            remoteId = remoteId,
            libraryId = libraryId,
            title = title,
            url = url,
            status = TrackStatus.of(status),
            score = score,
            lastChapterRead = lastChapterRead,
            totalChapters = totalChapters,
            startedAt = startedAt,
            finishedAt = finishedAt,
        )

        fun TrackEntry.toEntity(itemId: Long?, id: Long, now: Long, bookId: Long? = null) = TrackEntity(
            id = id, itemId = itemId, bookId = bookId, service = service.id, remoteId = remoteId, libraryId = libraryId, title = title, url = url,
            status = status.code, score = score, lastChapterRead = lastChapterRead, totalChapters = totalChapters,
            startedAt = startedAt, finishedAt = finishedAt, updatedAt = now,
        )
    }
}

/** Sends tracking changes that failed (no network, service down) once the device is online. */
class TrackSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val trackers: TrackerManager by inject()

    override suspend fun doWork(): Result = try {
        val left = trackers.pushPending()
        // Still pending means the service is unreachable; give up after a few attempts instead of retrying forever
        // (the change is not lost: it stays pending in the database and is sent on the next sign-in or sync).
        if (left == 0) Result.success() else if (runAttemptCount >= MAX_ATTEMPTS) Result.failure() else Result.retry()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.w(e, "Tracking sync")
        if (runAttemptCount >= MAX_ATTEMPTS) Result.failure() else Result.retry()
    }

    companion object {
        private const val NAME = "tracking_sync"
        private const val MAX_ATTEMPTS = 5

        /** [restart]: start over without the backoff of earlier failures (after signing in). */
        fun schedule(context: Context, restart: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<TrackSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, if (restart) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
        }
    }
}

private const val CHAPTER_READ_COALESCE_MS = 350L
