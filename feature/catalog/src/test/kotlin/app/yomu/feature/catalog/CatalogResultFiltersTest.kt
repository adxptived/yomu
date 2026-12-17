package app.yomu.feature.catalog

import app.yomu.data.catalog.GlobalSearchResult
import app.yomu.source.SItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class CatalogResultFiltersTest {
    private val items = listOf(
        SItem("/same", "Zeta", thumbnailUrl = "https://example.org/z.jpg"),
        SItem("/blank", "Beta", thumbnailUrl = " "),
        SItem("/a", "alpha", thumbnailUrl = "https://example.org/a.jpg"),
    )
    private val rows = listOf(
        GlobalSearchResult(1, "One", items),
        GlobalSearchResult(2, "Two", items),
        GlobalSearchResult(3, "Three", emptyList(), loading = true),
        GlobalSearchResult(4, "Four", emptyList(), error = IllegalStateException()),
    )

    @Test
    fun filtersAndSortsWithinEachSourceAndPreservesProgress() {
        val result = CatalogResultFilters(true, true, true).applyTo(rows, mapOf(1L to setOf("/same")))
        assertEquals(listOf("alpha"), result[0].items.map { it.title })
        assertEquals(listOf("alpha", "Zeta"), result[1].items.map { it.title })
        assertEquals(rows.drop(2), result.drop(2))
    }

    @Test
    fun resetKeepsSourceRankingAndOriginalRows() {
        assertSame(rows, CatalogResultFilters(false, false, false).applyTo(rows, emptyMap()))
    }
}
