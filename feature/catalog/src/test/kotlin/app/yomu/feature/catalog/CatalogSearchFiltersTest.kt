package app.yomu.feature.catalog

import app.yomu.data.catalog.SearchTagItem
import app.yomu.domain.catalog.CanonicalGenreGroup
import app.yomu.domain.catalog.GenreMatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CatalogSearchFiltersTest {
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
