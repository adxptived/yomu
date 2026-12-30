package app.yomu.data.tracking

import app.yomu.core.database.YomuDatabase
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import timber.log.Timber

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
 * Mass-links unlinked favorite catalog titles to a [TrackService] with per-service rate limiting,
 * alternative-title matching via [TrackMatch], and a bulk reset/unlink helper.
 */
class BulkTrackLinker(
    private val db: YomuDatabase,
    private val manager: TrackerManager,
    private val rateLimitMs: (TrackService) -> Long = ::defaultRateLimitMs,
) {
    suspend fun linkUnlinked(
        service: TrackService,
        onProgress: (BulkLinkProgress) -> Unit = {},
    ): BulkLinkReport {
        val tracker = manager.tracker(service)
        if (!tracker.loggedIn()) throw TrackerException("Sign in to ${service.displayName} first")
        val favorites = db.catalog().favorites()
        val alreadyLinked = db.tracks().all()
            .filter { it.service == service.id && it.itemId != null }
            .mapNotNullTo(HashSet()) { it.itemId }
        val targets = favorites.filter { it.id !in alreadyLinked }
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
        return exact.singleOrNull()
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
