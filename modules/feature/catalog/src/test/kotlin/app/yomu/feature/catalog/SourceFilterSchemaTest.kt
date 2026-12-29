package app.yomu.feature.catalog

import app.yomu.source.Filter
import app.yomu.source.FilterList
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SourceFilterSchemaTest {
    @Test
    fun `a reload prompt alone must keep the filter sheet accessible`() {
        val pending = FilterList(Filter.Header("Tap Reload to fetch the genres"))
        assertTrue(SourceFilterSchemaMapper.build(pending, pending).hasFilters)
        val russian = FilterList(Filter.Header("Для загрузки жанров нажмите «Сбросить»"))
        assertTrue(SourceFilterSchemaMapper.build(russian, russian).hasFilters)
    }

    @Test
    fun `empty or header-only filters yield hasFilters false`() {
        val emptySchema = SourceFilterSchemaMapper.build(FilterList(), FilterList())
        assertFalse(emptySchema.hasFilters)
        assertNull(emptySchema.primarySort)
        assertEquals(0, emptySchema.activeCount)
        assertFalse(emptySchema.supportsTagSearch)

        val headerOnly = FilterList(Filter.Header("Info"), Filter.Separator())
        val headerSchema = SourceFilterSchemaMapper.build(headerOnly, headerOnly.deepCopy())
        assertFalse(headerSchema.hasFilters)
    }

    @Test
    fun `extracts primarySort prioritizes genre tags caps at 12 and enables search past 20`() {
        val genreTags = (1..15).map { Filter.TriState("Genre $it") }
        val extraTags = (1..10).map { Filter.CheckBox("Flag $it") }
        val list = FilterList(
            Filter.Sort("Sort by", listOf("Popular", "Latest"), Filter.Sort.Selection(0, false)),
            Filter.Group("Other Flags", extraTags),
            Filter.Group("Genres", genreTags),
        )
        val defaults = list.deepCopy()

        val schema = SourceFilterSchemaMapper.build(list, defaults)
        assertTrue(schema.hasFilters)
        assertNotNull(schema.primarySort)
        assertEquals("Sort by", schema.primarySort?.name)
        assertEquals(25, schema.totalTagCount)
        assertTrue(schema.supportsTagSearch)
        assertEquals(12, schema.quickTags.size)
        // Genre group prioritized over Flag group
        assertTrue(schema.quickTags.all { it.name.startsWith("Genre ") })

        val matches = SourceFilterSchemaMapper.matchingTagPaths(list, "genre 12")
        assertEquals(listOf("Genre 12"), matches.map { it.name })
    }

    @Test
    fun `cycleQuickTag and selectSort mutate filter states and update activeCount`() {
        val list = FilterList(
            Filter.Sort("Order", listOf("Popular", "Title"), Filter.Sort.Selection(0, false)),
            Filter.Group(
                "Genres",
                listOf(
                    Filter.TriState("Action"),
                    Filter.CheckBox("Completed"),
                ),
            ),
        )
        val defaults = list.deepCopy()

        val initial = SourceFilterSchemaMapper.build(list, defaults)
        assertEquals(0, initial.activeCount)
        val actionPath = initial.quickTags.first { it.name == "Action" }.path
        val completedPath = initial.quickTags.first { it.name == "Completed" }.path
        val sortPath = initial.primarySort!!.path

        assertTrue(SourceFilterSchemaMapper.cycleQuickTag(list, actionPath))
        assertEquals(Filter.TriState.INCLUDE, (list.leaves().first { it.name == "Action" } as Filter.TriState).state)
        assertEquals(1, SourceFilterSchemaMapper.build(list, defaults).activeCount)

        assertTrue(SourceFilterSchemaMapper.cycleQuickTag(list, actionPath))
        assertEquals(Filter.TriState.EXCLUDE, (list.leaves().first { it.name == "Action" } as Filter.TriState).state)

        assertTrue(SourceFilterSchemaMapper.cycleQuickTag(list, actionPath))
        assertEquals(Filter.TriState.IGNORE, (list.leaves().first { it.name == "Action" } as Filter.TriState).state)

        assertTrue(SourceFilterSchemaMapper.cycleQuickTag(list, completedPath))
        assertTrue((list.leaves().first { it.name == "Completed" } as Filter.CheckBox).state)

        assertTrue(SourceFilterSchemaMapper.selectSort(list, sortPath, 1, ascending = true))
        val afterSort = SourceFilterSchemaMapper.build(list, defaults)
        assertEquals(2, afterSort.activeCount)
        assertEquals(Filter.Sort.Selection(1, true), afterSort.primarySort?.selection)
    }
}
