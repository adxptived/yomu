package app.yomu.data.tracking

import app.yomu.core.database.TrackEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.data.tracking.TrackerManager.Companion.toEntry
import app.yomu.data.tracking.TrackerManager.Companion.toEntity
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackMatcher
import app.yomu.domain.tracking.TrackQuery
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import app.yomu.domain.tracking.TrackerLibraryGroup
import app.yomu.domain.tracking.TrackerLibraryMerger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import timber.log.Timber

/** Failure of a single tracker call during a library sync batch; other entries continue. */
data class TrackerSyncFailure(
    val service: TrackService,
    val title: String,
    val error: Throwable,
)

/** Outcome of synchronizing merged entries across signed-in trackers. */
data class TrackerSyncSummary(
    val fetchedByService: Map<TrackService, Int> = emptyMap(),
    val groups: List<TrackerLibraryGroup> = emptyList(),
    val updated: Int = 0,
    val created: Int = 0,
    val skippedAmbiguous: Int = 0,
    val failures: List<TrackerSyncFailure> = emptyList(),
)

/**
 * Fetches user libraries across all signed-in trackers, merges works across services with
 * [TrackerLibraryMerger], and synchronizes furthest chapter progress and missing entries while
 * throttling remote calls and isolating individual errors.
 */
class TrackerSynchronizer(
    private val db: YomuDatabase,
    private val trackers: TrackerManager,
    private val rateLimitMs: Long = DEFAULT_RATE_LIMIT_MS,
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
) {
    /** Fetches every signed-in service's list and merges with linked local entries. */
    suspend fun fetchMergedLibraries(): Pair<List<TrackerLibraryGroup>, List<TrackerSyncFailure>> {
        val (groups, failures, _) = fetchMergedInternal()
        return groups to failures
    }

    private data class FetchResult(
        val groups: List<TrackerLibraryGroup>,
        val failures: List<TrackerSyncFailure>,
        val fetchedByService: Map<TrackService, Int>,
    )

    private suspend fun fetchMergedInternal(): FetchResult {
        val signedIn = trackers.trackers.filter { it.loggedIn() }
        val signedInServices = signedIn.map { it.service }.toSet()
        if (signedIn.isEmpty()) return FetchResult(emptyList(), emptyList(), emptyMap())

        val localTracks = db.tracks().all()
        val localKeys = HashMap<Pair<Int, Long>, String>()
        localTracks.forEach { entity ->
            val key = localKeyFor(entity)
            if (key != null) localKeys[entity.service to entity.remoteId] = key
        }

        val failures = ArrayList<TrackerSyncFailure>()
        val fetchedCounts = LinkedHashMap<TrackService, Int>()
        val works = ArrayList<TrackerLibraryMerger.Work>()
        val seenKeys = HashSet<Pair<TrackService, Long>>()

        signedIn.forEachIndexed { index, tracker ->
            try {
                if (index > 0 && rateLimitMs > 0) delayFn(rateLimitMs)
                val entries = tracker.fetchUserLibrary()
                fetchedCounts[tracker.service] = entries.size
                entries.forEach { entry ->
                    seenKeys += entry.service to entry.remoteId
                    works += TrackerLibraryMerger.Work(
                        entry = entry,
                        localKey = localKeys[entry.service.id to entry.remoteId],
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Failed fetching library from ${tracker.service.displayName}")
                failures += TrackerSyncFailure(tracker.service, tracker.service.displayName, e)
            }
        }

        // Keep signed-in local links that were not in the remote response so missingOn still flags gaps.
        localTracks.forEach { entity ->
            val service = TrackService.of(entity.service) ?: return@forEach
            if (service !in signedInServices || entity.libraryId == TrackerManager.NEEDS_REMOTE_REFRESH) return@forEach
            if ((service to entity.remoteId) in seenKeys) return@forEach
            works += TrackerLibraryMerger.Work(
                entry = entity.toEntry(),
                localKey = localKeyFor(entity),
            )
        }

        return FetchResult(TrackerLibraryMerger.mergeWorks(works, signedInServices), failures, fetchedCounts)
    }

    /** Synchronizes every merged work across all signed-in trackers. */
    suspend fun syncAll(preloadedGroups: List<TrackerLibraryGroup>? = null): TrackerSyncSummary {
        val fetched = if (preloadedGroups == null) fetchMergedInternal() else FetchResult(preloadedGroups, emptyList(), emptyMap())
        val groups = fetched.groups
        val failures = fetched.failures.toMutableList()
        var updated = 0
        var created = 0
        var skippedAmbiguous = 0
        val context = SyncContext()

        groups.forEach { group ->
            syncGroupInternal(group, context)?.let { res ->
                updated += res.updated
                created += res.created
                skippedAmbiguous += res.skippedAmbiguous
                failures += res.failures
            }
        }
        return TrackerSyncSummary(
            fetchedByService = fetched.fetchedByService,
            groups = groups,
            updated = updated,
            created = created,
            skippedAmbiguous = skippedAmbiguous,
            failures = failures,
        )
    }

    /** Synchronizes a single merged group across signed-in trackers. */
    suspend fun syncGroup(group: TrackerLibraryGroup): TrackerSyncSummary {
        val context = SyncContext()
        val res = syncGroupInternal(group, context)
        return TrackerSyncSummary(
            groups = listOf(group),
            updated = res?.updated ?: 0,
            created = res?.created ?: 0,
            skippedAmbiguous = res?.skippedAmbiguous ?: 0,
            failures = res?.failures.orEmpty(),
        )
    }

    private class SyncContext {
        var remoteCalls = 0
    }

    private data class GroupOutcome(
        val updated: Int,
        val created: Int,
        val skippedAmbiguous: Int,
        val failures: List<TrackerSyncFailure>,
    )

    private suspend fun throttle(context: SyncContext) {
        if (context.remoteCalls++ > 0 && rateLimitMs > 0) delayFn(rateLimitMs)
    }

    private suspend fun syncGroupInternal(group: TrackerLibraryGroup, context: SyncContext): GroupOutcome? {
        if (group.entries.isEmpty()) return null
        val signedIn = trackers.trackers.filter { it.loggedIn() }.associateBy { it.service }
        if (signedIn.isEmpty()) return null

        val targetChapter = group.entries.maxOf { it.lastChapterRead }
        val targetStatus = targetStatusFor(group.entries, targetChapter)
        val targetScore = group.entries.maxOf { it.score }

        val localTracks = db.tracks().all()
        var updated = 0
        var created = 0
        var skippedAmbiguous = 0
        val failures = ArrayList<TrackerSyncFailure>()

        // 1. Bring lagging entries forward to match the canonical target state.
        for (entry in group.entries) {
            val tracker = signedIn[entry.service] ?: continue
            val needsUpdate = entry.lastChapterRead < targetChapter || entry.status != targetStatus ||
                (entry.score <= 0f && targetScore > 0f)
            if (!needsUpdate) continue

            val candidate = entry.copy(
                lastChapterRead = maxOf(entry.lastChapterRead, targetChapter),
                status = targetStatus,
                score = if (entry.score > 0f) entry.score else targetScore,
            )
            try {
                throttle(context)
                val saved = tracker.save(candidate)
                updated++
                updateMatchingLocalTrack(localTracks, saved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Failed updating ${entry.service.displayName} for ${group.title}")
                failures += TrackerSyncFailure(entry.service, group.title, e)
            }
        }

        // 2. Create entries on missing signed-in services only when TrackMatcher is unambiguous & confident.
        val linkedLocal = group.entries.firstNotNullOfOrNull { entry ->
            localTracks.firstOrNull { it.service == entry.service.id && it.remoteId == entry.remoteId }
        }
        val queryTitle = group.title.ifBlank { group.entries.firstNotNullOfOrNull { it.title.takeIf(String::isNotBlank) }.orEmpty() }
        if (queryTitle.isNotBlank()) {
            for (service in group.missingOn) {
                val tracker = signedIn[service] ?: continue
                try {
                    throttle(context)
                    val results = tracker.search(queryTitle)
                    val match = TrackMatcher.match(TrackQuery(title = queryTitle), results)
                    val best = match.best
                    if (!match.automatic || best == null) {
                        skippedAmbiguous++
                        continue
                    }
                    val toCreate = TrackEntry(
                        service = service,
                        remoteId = best.result.remoteId,
                        libraryId = 0,
                        title = best.result.title,
                        url = best.result.url,
                        status = targetStatus,
                        score = targetScore,
                        lastChapterRead = targetChapter,
                        totalChapters = best.result.totalChapters,
                    )
                    throttle(context)
                    val saved = tracker.save(toCreate)
                    created++
                    if (linkedLocal != null) {
                        val existing = db.tracks().all().firstOrNull {
                            it.service == service.id && it.itemId == linkedLocal.itemId && it.bookId == linkedLocal.bookId
                        }
                        if (existing == null) {
                            val accountId = trackers.store.userId(service).takeIf { it > 0 }
                            db.tracks().insert(
                                saved.toEntity(linkedLocal.itemId, 0, System.currentTimeMillis(), linkedLocal.bookId)
                                    .copy(accountId = accountId),
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Failed creating ${service.displayName} entry for $queryTitle")
                    failures += TrackerSyncFailure(service, queryTitle, e)
                }
            }
        }

        return GroupOutcome(updated, created, skippedAmbiguous, failures)
    }

    private suspend fun updateMatchingLocalTrack(localTracks: List<TrackEntity>, saved: TrackEntry) {
        val local = localTracks.firstOrNull { it.service == saved.service.id && it.remoteId == saved.remoteId } ?: return
        val accountId = local.accountId ?: trackers.store.userId(saved.service).takeIf { it > 0 }
        val updatedEntity = saved.copy(
            title = saved.title.ifBlank { local.title },
            url = saved.url.ifBlank { local.url },
            totalChapters = saved.totalChapters.takeIf { it > 0 } ?: local.totalChapters,
            libraryId = saved.libraryId.takeIf { it > 0 } ?: local.libraryId,
        ).toEntity(local.itemId, local.id, System.currentTimeMillis(), local.bookId)
            .copy(accountId = accountId ?: local.accountId, pending = false)
        db.tracks().update(updatedEntity)
    }

    private fun targetStatusFor(entries: List<TrackEntry>, maxChapter: Float): TrackStatus {
        val atMax = entries.filter { it.lastChapterRead >= maxChapter }
        return atMax.minByOrNull { STATUS_PRIORITY.indexOf(it.status).let { idx -> if (idx < 0) Int.MAX_VALUE else idx } }?.status
            ?: TrackStatus.READING
    }

    private fun localKeyFor(entity: TrackEntity): String? = when {
        entity.bookId != null -> "b:${entity.bookId}"
        entity.itemId != null -> "c:${entity.itemId}"
        else -> null
    }

    companion object {
        const val DEFAULT_RATE_LIMIT_MS = 250L
        private val STATUS_PRIORITY = listOf(
            TrackStatus.COMPLETED,
            TrackStatus.REREADING,
            TrackStatus.READING,
            TrackStatus.ON_HOLD,
            TrackStatus.PLAN_TO_READ,
            TrackStatus.DROPPED,
        )
    }
}
