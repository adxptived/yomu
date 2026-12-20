package app.yomu.feature.catalog

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CatalogHeaderStateTest {
    @Test
    fun primarySortIsNotDuplicatedInTagsOrCounter() {
        val sort = ActiveFilter(listOf(1), "Date", ActiveFilter.Kind.SORT)
        val second = ActiveFilter(listOf(2, 1), "Rating", ActiveFilter.Kind.SORT)
        val tag = ActiveFilter(listOf(3), "Action", ActiveFilter.Kind.INCLUDE)
        val all = listOf(sort, tag, second)
        assertEquals(listOf(tag, second), all.toolbarFilters(sort.path))
        assertEquals(all, all.toolbarFilters(null))
        assertEquals(emptyList<ActiveFilter>(), listOf(sort).toolbarFilters(sort.path))
    }
}
