package app.yomu.feature.catalog

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel

/** Session snapshot for one source in [SourceContextCache]. */
data class CachedSourceContext<P>(
    val sourceId: Long,
    val browseMode: BrowseTab,
    val savedFiltersJson: String?,
    val searchQuery: String = "",
    val scrollIndex: Int = 0,
    val scrollOffset: Int = 0,
    val pagingFlow: P? = null,
    val pagingScope: CoroutineScope? = null,
)

/**
 * Bounded LRU cache holding the active browse mode, serialized filters, scroll position, and paging stream
 * of recently visited sources so quick hops in the Pinned Sources Rail restore instantly without losing state.
 */
class SourceContextCache<P>(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
) {
    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    private val entries = LinkedHashMap<Long, CachedSourceContext<P>>(maxEntries + 1, 0.75f, true)

    @Synchronized
    fun get(sourceId: Long): CachedSourceContext<P>? = entries[sourceId]

    @Synchronized
    fun put(entry: CachedSourceContext<P>) {
        val previous = entries.put(entry.sourceId, entry)
        if (previous != null && previous.pagingScope !== entry.pagingScope) {
            previous.pagingScope?.cancel()
        }
        while (entries.size > maxEntries) {
            val eldestKey = entries.keys.firstOrNull() ?: break
            val evicted = entries.remove(eldestKey)
            evicted?.pagingScope?.cancel()
        }
    }

    @Synchronized
    fun updateScroll(sourceId: Long, index: Int, offset: Int) {
        val existing = entries[sourceId] ?: return
        entries[sourceId] = existing.copy(scrollIndex = index, scrollOffset = offset)
    }

    @Synchronized
    fun remove(sourceId: Long) {
        val removed = entries.remove(sourceId)
        removed?.pagingScope?.cancel()
    }

    @Synchronized
    fun clear() {
        val all = entries.values.toList()
        entries.clear()
        all.forEach { it.pagingScope?.cancel() }
    }

    @Synchronized
    fun size(): Int = entries.size

    companion object {
        const val DEFAULT_MAX_ENTRIES = 5
    }
}
