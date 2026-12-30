package app.yomu.feature.downloads

import app.yomu.data.download.DownloadRepository
import app.yomu.domain.model.DownloadItem
import app.yomu.domain.model.DownloadStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Waiting downloads of one title (or a single book download), in queue order. */
data class QueueGroup(val entryId: Long?, val items: List<DownloadItem>)

/** Download queue split into the sections shown on screen. */
data class DownloadSections(
    val running: List<DownloadItem> = emptyList(),
    /** Waiting and paused downloads in the order they will run (see [DownloadRepository.moveToTop]). */
    val queued: List<DownloadItem> = emptyList(),
    val failed: List<DownloadItem> = emptyList(),
    val finished: List<DownloadItem> = emptyList(),
    val moreHistory: Boolean = false,
) {
    val isEmpty: Boolean get() = running.isEmpty() && queued.isEmpty() && failed.isEmpty() && finished.isEmpty()
    val hasActive: Boolean get() = running.isNotEmpty() || queued.any { it.status == DownloadStatus.QUEUED }
    val hasPaused: Boolean get() = queued.any { it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.NEEDS_SOLVE } || failed.isNotEmpty()
    val hasPending: Boolean get() = running.isNotEmpty() || queued.isNotEmpty() || failed.isNotEmpty()

    /** [queued] grouped by title; a title's group stays where its first chapter is in the queue. */
    val queueGroups: List<QueueGroup> = groups(queued)

    companion object {
        fun of(list: List<DownloadItem>): DownloadSections {
            val running = mutableListOf<DownloadItem>()
            val queued = mutableListOf<DownloadItem>()
            val failed = mutableListOf<DownloadItem>()
            val finished = mutableListOf<DownloadItem>()
            for (item in list) {
                when (item.status) {
                    DownloadStatus.RUNNING -> running += item
                    DownloadStatus.NEEDS_SOLVE, DownloadStatus.QUEUED, DownloadStatus.PAUSED -> queued += item
                    DownloadStatus.FAILED -> failed += item
                    DownloadStatus.DONE, DownloadStatus.CANCELLED -> finished += item
                }
            }
            finished.sortByDescending { it.updatedAt }
            return DownloadSections(running, queued, failed, finished)
        }

        fun groups(items: List<DownloadItem>): List<QueueGroup> {
            val out = LinkedHashMap<String, MutableList<DownloadItem>>()
            items.forEach { d -> out.getOrPut(d.entryId?.let { "e$it" } ?: "d${d.id}") { mutableListOf() } += d }
            return out.values.map { QueueGroup(it.first().entryId, it) }
        }

        /** Row label inside a title group: "Title — Chapter 5" becomes "Chapter 5". */
        fun shortTitle(item: DownloadItem, entryTitle: String?): String =
            entryTitle?.takeIf { it.isNotEmpty() }?.let { item.title.removePrefix("$it — ").ifBlank { null } } ?: item.title
    }
}

internal class QueueTitles(private val lookup: suspend (Collection<Long>) -> Map<Long, String>) {
    private val titles = MutableStateFlow<Map<Long, String>>(emptyMap())
    val state: StateFlow<Map<Long, String>> = titles

    suspend fun load(list: List<DownloadItem>) {
        val known = titles.value
        val missing = list.mapNotNullTo(HashSet()) { it.entryId }.filterNot { it in known }
        if (missing.isEmpty()) return
        val found = try {
            lookup(missing)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Only a successful lookup can establish that a title is missing.
            return
        }
        titles.update { it + missing.associateWith { id -> found[id].orEmpty() } }
    }
}
