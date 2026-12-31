package app.yomu.data.tracking

import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.domain.tracking.TrackMatcher
import app.yomu.domain.tracking.TrackQuery
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import timber.log.Timber

/** Which local catalog titles [BulkTrackLinker.linkUnlinked] should consider. */
enum class BulkLinkScope {
    FAVORITES,
    READ_AND_RATED,
    ALL,
}

/** Progress update emitted while [BulkTrackLinker.linkUnlinked] runs. */
data class BulkLinkProgress(
    val processed: Int,
    val total: Int,
    val currentTitle: String,
    val linked: Int,
    val skipped: Int,
)

/** Final report of a bulk link pass. */
data class BulkLinkReport(
    val linked: Int,
    val skipped: Int,
    val ambiguous: List<Pair<Long, String>>,
    val failed: Int,
)

/**
 * Mass-links unlinked catalog titles (favorites, already read, or rated) to a [TrackService] with
 * per-service rate limiting, confident matching via [TrackMatcher], and a bulk reset/unlink helper.
 */
class BulkTrackLinker(
    private val db: YomuDatabase,
    private val manager: TrackerManager,
    private val rateLimitMs: (TrackService) -> Long = ::defaultRateLimitMs,
) {
    suspend fun linkUnlinked(
        service: TrackService,
        scope: BulkLinkScope = BulkLinkScope.FAVORITES,
        onProgress: (BulkLinkProgress) -> Unit = {},
    ): BulkLinkReport {
        val tracker = manager.tracker(service)
        if (!tracker.loggedIn()) throw TrackerException("Sign in to ${service.displayName} first")
        val candidates = collectCandidates(scope)
        val alreadyLinked = db.tracks().all()
            .filter { it.service == service.id && it.itemId != null }
            .mapNotNullTo(HashSet()) { it.itemId }
        val targets = candidates.filter { it.id !in alreadyLinked }
        val delayMs = rateLimitMs(service)

        var linked = 0
        var skipped = 0
        var failed = 0
        val ambiguous = mutableListOf<Pair<Long, String>>()

        targets.forEachIndexed { idx, item ->
            onProgress(BulkLinkProgress(idx, targets.size, item.title, linked, skipped))
            if (idx > 0 && delayMs > 0L) delay(delayMs)
            try {
                val results = tracker.search(item.title)
                val best = pickConfidentMatch(item.title, results)
                if (best != null) {
                    manager.bind(item.id, service, best)
                    linked++
                } else {
                    skipped++
                    if (results.isNotEmpty()) ambiguous += item.id to item.title
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Bulk link failed for %s on %s", item.title, service)
                failed++
            }
        }
        onProgress(BulkLinkProgress(targets.size, targets.size, "", linked, skipped))
        return BulkLinkReport(linked, skipped, ambiguous, failed)
    }

    private suspend fun collectCandidates(scope: BulkLinkScope): List<CatalogItemEntity> = when (scope) {
        BulkLinkScope.FAVORITES -> db.catalog().favorites()
        BulkLinkScope.READ_AND_RATED -> {
            val allItems = db.catalog().all()
            val ratedIds = db.ratings().observeRatings().first()
                .filter { it.score100 > 0 && it.catalogItemId != null }
                .mapNotNullTo(HashSet()) { it.catalogItemId }
            allItems.filter { item ->
                item.id in ratedIds || db.catalog().chapters(item.id).any { it.read }
            }
        }
        BulkLinkScope.ALL -> {
            val favorites = db.catalog().favorites()
            val seen = favorites.mapTo(HashSet()) { it.id }
            val allItems = db.catalog().all()
            val ratedIds = db.ratings().observeRatings().first()
                .filter { it.score100 > 0 && it.catalogItemId != null }
                .mapNotNullTo(HashSet()) { it.catalogItemId }
            val extras = allItems.filter { item ->
                item.id !in seen && (item.id in ratedIds || db.catalog().chapters(item.id).any { it.read })
            }
            favorites + extras
        }
    }

    /** Unlinks every title linked to [service], optionally removing entries from the remote site as well. */
    suspend fun unlinkAll(service: TrackService, removeRemote: Boolean = false): Int {
        val tracks = db.tracks().all().filter { it.service == service.id }
        var removed = 0
        for (track in tracks) {
            try {
                manager.unbind(track, removeRemote = removeRemote)
                removed++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Bulk unlink failed for track %d", track.id)
            }
        }
        return removed
    }

    internal fun pickConfidentMatch(title: String, results: List<TrackSearchResult>): TrackSearchResult? {
        if (results.isEmpty()) return null
        val target = normalize(title)
        if (target.isEmpty()) return null
        // Exact normalized match on primary or alternative title wins immediately when unambiguous.
        val exact = results.filter { r ->
            normalize(r.title) == target || r.altTitle?.let { normalize(it) == target } == true
        }
        if (exact.size == 1) return exact.single()
        // Otherwise defer to TrackMatcher's automatic confidence gate.
        val matched = TrackMatcher.match(TrackQuery(title = title), results)
        return if (matched.automatic) matched.best?.result else null
    }

    private fun normalize(s: String): String =
        s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    companion object {
        fun defaultRateLimitMs(service: TrackService): Long = when (service) {
            TrackService.ANILIST -> 700L
            TrackService.SHIKIMORI -> 400L
            TrackService.MYANIMELIST -> 450L
            TrackService.KITSU -> 350L
            TrackService.MANGAUPDATES -> 500L
        }
    }
}
