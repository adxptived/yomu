package app.yomu.domain.tracking

import java.util.Locale

/** One merged work across tracker libraries. */
data class TrackerLibraryGroup(
    val entries: List<TrackEntry>,
    val title: String,
    val outOfSync: Boolean,
    val missingOn: Set<TrackService>,
)

/** Deterministic grouping. A group cannot contain conflicting local bindings or two titles from one service. */
object TrackerLibraryMerger {
    data class Work(val entry: TrackEntry, val localKey: String? = null, val alternativeTitles: List<String> = emptyList())

    fun merge(libraries: Map<TrackService, List<TrackEntry>>): List<TrackerLibraryGroup> =
        mergeWorks(libraries.values.flatten().map { Work(it) }, libraries.keys)

    fun mergeWorks(works: List<Work>, services: Set<TrackService>): List<TrackerLibraryGroup> {
        val ordered = works.sortedWith(compareBy<Work> { it.entry.service.id }.thenBy { it.entry.remoteId })
        val parents = IntArray(ordered.size) { it }
        val members = ordered.map { mutableSetOf(it.entry.service) }
        val bindings = ordered.map { it.localKey }.toMutableList()
        fun root(i: Int): Int {
            var current = i
            while (parents[current] != current) {
                parents[current] = parents[parents[current]]
                current = parents[current]
            }
            return current
        }
        fun join(a: Int, b: Int) {
            val x = root(a)
            val y = root(b)
            if (x == y || members[x].any { it in members[y] }) return
            if (bindings[x] != null && bindings[y] != null && bindings[x] != bindings[y]) return
            parents[y] = x
            members[x].addAll(members[y])
            bindings[x] = bindings[x] ?: bindings[y]
        }
        fun groupByKeys(keys: (Work) -> List<String>) {
            val indicesByKey = mutableMapOf<String, MutableList<Int>>()
            ordered.forEachIndexed { index, work ->
                keys(work).filter(String::isNotBlank).distinct().forEach { key ->
                    indicesByKey.getOrPut(key) { mutableListOf() }.add(index)
                }
            }
            // Ambiguous names from a single tracker are not evidence of an identity.
            indicesByKey.toSortedMap().values.forEach { indices ->
                if (indices.distinctBy { ordered[it].entry.service }.size == indices.size) {
                    indices.drop(1).forEach { join(indices.first(), it) }
                }
            }
        }
        groupByKeys { listOfNotNull(it.localKey) }
        groupByKeys { listOf(TrackMatcher.normalize(it.entry.title)) }
        groupByKeys { (listOf(it.entry.title) + it.alternativeTitles).map(TrackMatcher::normalize) }
        return ordered.indices.groupBy(::root).values.map { indices ->
            val entries = indices.map { ordered[it].entry }
            TrackerLibraryGroup(
                entries = entries,
                title = entries.first().title,
                outOfSync = entries.distinctBy { it.lastChapterRead to it.status }.size > 1,
                missingOn = services - entries.map { it.service }.toSet(),
            )
        }.sortedBy { it.title.lowercase(Locale.ROOT) }
    }
}
