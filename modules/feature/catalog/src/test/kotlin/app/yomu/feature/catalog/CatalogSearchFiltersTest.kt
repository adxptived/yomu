package app.yomu.feature.catalog

import app.yomu.data.catalog.SearchTagItem
import app.yomu.domain.catalog.CanonicalGenreGroup
import app.yomu.domain.catalog.GenreMatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CatalogSearchFiltersTest {
    @Test
    fun sourceOnlyTagsStaySeparateAndSharedTagsRemainGeneral() {
        val tags = listOf(
            SearchTagItem("Moonlight", adult = true),
            SearchTagItem("Time loop", adult = true),
            SearchTagItem("time_loop"),
            SearchTagItem("Erotica"),
        )
        assertEquals(listOf("Erotica", "Moonlight"), extraTagItems(tags).filter { it.adult }.map { it.label })
        assertEquals(listOf("time_loop"), extraTagItems(tags, hideAdult = true).map { it.label })
        assertEquals(1, extraTagItems(tags.reversed()).count { !it.adult })
    }

    @Test
    fun changingPolarityReplacesTheNormalizedSelection() {
        val negative = toggleNormalizedTag("Time loop", setOf("time_loop"), exclude = true)
        assertEquals(setOf(GenreMatcher.EXCLUDE + "Time loop"), negative)
        assertTrue(isTagSelected("time-loop", negative))
        assertTrue(toggleNormalizedTag("time_loop", negative, exclude = true).isEmpty())
        assertEquals(setOf("Time loop"), toggleNormalizedTag("Time loop", negative))
    }

    @Test
    fun ignoresSourceSlugsAndRespectsHiddenAdultTags() {
        val tags = listOf("1", "action-drama-fantasy-themes", "Adult (18+)", "4-Koma", "Time loop", "time_loop")
        assertEquals(listOf("4-Koma", "Time loop"), extraTags(tags, hideAdult = true))
    }

    @Test
    fun keepsValidHyphenatedThreeWordTagsAndExcludesApostropheVariantOfBoysLove() {
        val items = extraTagItems(
            tagItems = listOf(
                SearchTagItem("Boy's Love", group = "Demographic", sourceCount = 2),
                SearchTagItem("coming-of-age", group = "Themes", sourceCount = 3),
                SearchTagItem("slice-of-life", group = "Themes", sourceCount = 1),
            ),
            extraLabels = listOf("Coming of Age", "action-drama-fantasy-themes"),
        )
        assertEquals(listOf("coming-of-age"), items.map { it.label })
        assertEquals("Themes", items.single().group)
        assertEquals(3, items.single().sourceCount)
    }

    @Test
    fun searchIncludesTranslatedAliases() {
        assertTrue("action" in matchingGenres("  БОЕВИК "))
        assertTrue("isekai" in matchingGenres("reincarnation"))
        assertTrue("sci_fi" in matchingGenres("SCI__FI"))
        assertTrue(matchingGenres("xyz123").isEmpty())
    }

    @Test
    fun extraTagsAvoidDuplicatesAndKnownGenres() {
        val tags = listOf("Action, Space opera", "space opera | Юмор / Cats", " ")
        assertEquals(listOf("Cats", "Space opera"), extraTags(tags))
    }

    @Test
    fun groupCanonicalGenresAndSourceTagsStructureCleanly() {
        val genreGroups = groupCanonicalGenres(GenreMatcher.CANONICAL_GENRES.map { it.key })
        assertEquals(listOf(CanonicalGenreGroup.CORE, CanonicalGenreGroup.THEMES, CanonicalGenreGroup.AUDIENCE), genreGroups.map { it.first })
        assertEquals(GenreMatcher.CANONICAL_GENRES.size, genreGroups.sumOf { it.second.size })

        val sourceGrouped = groupSourceTagItems(
            items = listOf(
                SearchTagItem("Time Travel", "Themes", 2),
                SearchTagItem("Reincarnation", "theme", 3),
                SearchTagItem("Survival", "Themes", 1),
                SearchTagItem("4-Koma", "Format", 2),
                SearchTagItem("Magic Academy", "Genres", 1),
            ),
            otherLabel = "Other tags",
        )
        assertEquals(listOf("Themes", "Other tags"), sourceGrouped.map { it.first })
        assertEquals(listOf("Reincarnation", "Survival", "Time Travel"), sourceGrouped[0].second.map { it.label })
        assertEquals(listOf("4-Koma", "Magic Academy"), sourceGrouped[1].second.map { it.label })
    }
}
