package app.yomu.data.catalog

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.source.Filter
import app.yomu.source.FilterList

class SearchGenresTest {
    @Test
    fun exclusionsUseNativeTristateAndNeverBecomePositiveFilters() {
        val schema = FilterList(Filter.TriState("Horror"), Filter.CheckBox("Drama"), Filter.Text("Tags"))
        val keys = listOf("horror", "drama").map { GenreMatcher.EXCLUDE + it }
        val plan = GenreMatcher.applyGenres(schema, keys)
        assertEquals(1, plan.matchedCount)
        assertEquals(Filter.TriState.EXCLUDE, (plan.filters.list[0] as Filter.TriState).state)
        assertFalse((plan.filters.list[1] as Filter.CheckBox).state)
        assertEquals("", (plan.filters.list[2] as Filter.Text).state)
        assertFalse(matchesSearchGenres(emptyList(), keys, plan.matchedCount))
        assertTrue(matchesSearchGenres(emptyList(), keys.take(1), plan.matchedCount))
        assertTrue(matchesSearchGenres(listOf("Экшен"), keys + "action", 1))
        assertFalse(matchesSearchGenres(listOf("Action / Ужасы"), keys + "action", 1))
    }

    @Test
    fun sourceTagsIncludeNestedChoicesWithoutUnrelatedSettings() {
        val schema = FilterList(
            Filter.Group("Теги", listOf(Filter.TriState("Space opera"), Filter.CheckBox("Cozy"))),
            Filter.Select("Themes", listOf("All", "Time loop")),
            Filter.Select("Language", listOf("English", "Russian")),
            Filter.CheckBox("Only completed"),
        )
        assertTrue(schema.searchTags() == setOf("Space opera", "Cozy", "Time loop"))
    }

    @Test
    fun sourceTagsPullBroadGroupsAndSkipNonTagOrHintEntries() {
        val schema = FilterList(
            Filter.Header("Tap Reset to load tags"),
            Filter.Group("Demographic", listOf(Filter.CheckBox("Shounen"), Filter.CheckBox("Young Adult"))),
            Filter.Group("Format", listOf(Filter.TriState("4-Koma"), Filter.TriState("Web Comic"))),
            Filter.Group("Content rating", listOf(Filter.CheckBox("Safe"), Filter.CheckBox("Erotica"))),
            Filter.Group(
                "Features",
                listOf(
                    Filter.TriState("Action"),
                    Filter.TriState("Alchemy"),
                    Filter.TriState("Vampires"),
                    Filter.TriState("Time loop"),
                ),
            ),
            Filter.Select("Category", listOf("Не выбрано", "LitRPG")),
            Filter.CheckBox("Time travel"),
        )
        assertTrue(schema.hasReloadHint())
        assertEquals(
            setOf("Shounen", "Young Adult", "4-Koma", "Web Comic", "Action", "Alchemy", "Vampires", "Time loop", "LitRPG"),
            schema.searchTags(),
        )
        assertTrue(("LitRPG" to "Category") in schema.searchTagEntries())
        assertTrue(("Web Comic" to "Format") in schema.searchTagEntries())
    }

    @Test
    fun applyGenresDoesNotDuplicateStructuredMatchesIntoTextFilters() {
        val schema = FilterList(
            Filter.Group("Genres", listOf(Filter.TriState("Fantasy"))),
            Filter.Text("Tags"),
        )
        val applied = GenreMatcher.applyGenres(schema, listOf("fantasy", "Time Travel"))
        assertEquals(2, applied.matchedCount)
        val fantasyFilter = applied.filters.leaves().filterIsInstance<Filter.TriState>().single()
        val textFilter = applied.filters.leaves().filterIsInstance<Filter.Text>().single()
        assertEquals(Filter.TriState.INCLUDE, fantasyFilter.state)
        assertEquals("Time Travel", textFilter.state)
    }

    @Test
    fun partialSourceFiltersNeedMetadataForAllSelections() {
        val selected = listOf("fantasy", "isekai")
        assertFalse(matchesSearchGenres(emptyList(), selected, 1))
        assertFalse(matchesSearchGenres(listOf("Fantasy"), selected, 2))
        assertTrue(matchesSearchGenres(listOf("Фэнтези", "Isekai"), selected, 1))
        assertTrue(matchesSearchGenres(emptyList(), selected, 2))
    }
}
