package app.yomu.feature.catalog

import app.yomu.data.catalog.GlobalSearchResult
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.core.datastore.CatalogSearchPreset
import app.yomu.domain.catalog.GenreMatcher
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

    @Test
    fun strictRequiresEveryTagAndRejectsMissingOrExcludedMetadata() {
        val candidates = listOf(
            SItem("/ok", "Match", genres = listOf("Экшен / Fantasy")),
            SItem("/missing", "Partial", genres = listOf("Action")),
            SItem("/unknown", "No tags"),
            SItem("/excluded", "Excluded", genres = listOf("Action", "Fantasy | Ужасы")),
        )
        val input = listOf(rows.first().copy(items = candidates))
        val tags = setOf("action", "fantasy", GenreMatcher.EXCLUDE + "horror")
        val strict = CatalogResultFilters(strictTags = true)
        assertEquals(listOf(candidates.first()), strict.applyTo(input, emptyMap(), tags).single().items)
        assertEquals(candidates, strict.applyTo(input, emptyMap()).single().items)
        assertSame(input, CatalogResultFilters().applyTo(input, emptyMap(), tags))
    }

    @Test
    fun negativeOnlyStrictSearchAlsoNeedsEvidence() {
        val candidates = listOf(
            SItem("/yes", "Match", genres = listOf("Action")),
            SItem("/empty", "Blank", genres = listOf(" / ")),
            SItem("/missing", "No tags"),
            SItem("/no", "Mismatch", genres = listOf("Horror")),
        )
        val input = listOf(rows.first().copy(items = candidates))
        val strict = CatalogResultFilters(strictTags = true)
        val result = strict.applyTo(input, emptyMap(), setOf(GenreMatcher.EXCLUDE + "horror"))
        assertEquals(listOf(candidates.first()), result.single().items)
    }

    @Test
    fun multipleFormatsAndLongPressExclusionsRespectEachOther() {
        val all = SearchFormats()
        val both = all.toggle(SourceContent.MANGA, false).toggle(SourceContent.BOOK, false)
        assertEquals(setOf(SourceContent.MANGA, SourceContent.BOOK), both.allowed)
        val excluded = both.toggle(SourceContent.MANGA, true)
        assertEquals(setOf(SourceContent.BOOK), excluded.allowed)
        assertEquals(setOf(SourceContent.MANGA), excluded.excluded)
        val exceptManga = excluded.toggle(SourceContent.BOOK, false)
        assertEquals(SourceContent.entries.toSet() - SourceContent.MANGA, exceptManga.allowed)
        assertEquals(all, exceptManga.toggle(SourceContent.MANGA, false))
    }

    @Test
    fun restoresSingleFormatAndMixedPresets() {
        assertEquals(setOf(SourceContent.MANGA), SearchFormats.from(CatalogSearchPreset("old", format = "MANGA")).allowed)
        val mixed = SearchFormats.from(CatalogSearchPreset(
            "new", formats = setOf("BOOK", "NOVEL", "UNKNOWN"), excludedFormats = setOf("AUDIO"), unpinnedOnly = true,
        ))
        assertEquals(setOf(SourceContent.BOOK, SourceContent.NOVEL), mixed.allowed)
        assertEquals(setOf(SourceContent.AUDIO), mixed.excluded)
        assertEquals(SearchRule.INVERSE, mixed.pins)
    }

    @Test
    fun inverseOptionsRespectLibraryMembershipPerSource() {
        val own = mapOf(1L to setOf("/blank", "/same"))
        val filtered = CatalogResultFilters(libraryOnly = true, withoutCover = true, descending = true).applyTo(rows, own)
        assertEquals(listOf("Beta"), filtered.first().items.map { it.title })
        assertEquals(emptyList<SItem>(), filtered[1].items)
        val sorted = CatalogResultFilters(descending = true).applyTo(rows, emptyMap())
        assertEquals(listOf("Zeta", "Beta", "alpha"), sorted.first().items.map { it.title })
    }
}
