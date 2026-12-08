package app.yomu.feature.catalog

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SourceContextCacheTest {
    private fun entry(id: Long, scope: CoroutineScope = CoroutineScope(Job())) = CachedSourceContext(
        sourceId = id,
        browseMode = BrowseTab.POPULAR,
        savedFiltersJson = "[$id]",
        searchQuery = "q$id",
        scrollIndex = id.toInt(),
        scrollOffset = id.toInt() * 10,
        pagingFlow = "flow-$id",
        pagingScope = scope,
    )

    @Test
    fun `evicts least recently used beyond max capacity and cancels its scope`() {
        val cache = SourceContextCache<String>(maxEntries = 5)
        val scopes = (1L..6L).map { id -> id to CoroutineScope(Job()) }.toMap()

        (1L..5L).forEach { id -> cache.put(entry(id, scopes.getValue(id))) }
        assertEquals(5, cache.size())

        // Touch source 1 so source 2 becomes eldest
        assertNotNull(cache.get(1L))

        // Adding source 6 must evict source 2 and cancel its scope
        cache.put(entry(6L, scopes.getValue(6L)))
        assertEquals(5, cache.size())
        assertNull(cache.get(2L))
        assertFalse(scopes.getValue(2L).isActive)
        assertTrue(scopes.getValue(1L).isActive)
        assertTrue(scopes.getValue(6L).isActive)
    }

    @Test
    fun `updateScroll preserves pagingFlow and clear cancels remaining scopes`() {
        val cache = SourceContextCache<String>(maxEntries = 3)
        val scope = CoroutineScope(Job())
        cache.put(entry(10L, scope))

        cache.updateScroll(10L, index = 42, offset = 120)
        val updated = cache.get(10L)!!
        assertEquals(42, updated.scrollIndex)
        assertEquals(120, updated.scrollOffset)
        assertEquals("flow-10", updated.pagingFlow)

        cache.clear()
        assertEquals(0, cache.size())
        assertFalse(scope.isActive)
    }
}
