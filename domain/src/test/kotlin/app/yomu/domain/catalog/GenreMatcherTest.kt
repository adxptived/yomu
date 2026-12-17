package app.yomu.domain.catalog

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GenreMatcherTest {
    @Test
    fun canonicalCatalogInitializesCleanlyWithNonEmptyAliases() {
        assertTrue(GenreMatcher.CANONICAL_GENRES.isNotEmpty())
        val fantasy = GenreMatcher.findGenre("fantasy")
        assertNotNull(fantasy)
        assertEquals("Fantasy", fantasy?.en)
        assertEquals("Фэнтези", fantasy?.ru)
    }

    @Test
    fun findGenreBridgesEnglishRussianAndYoNormalization() {
        assertEquals("fantasy", GenreMatcher.findGenre("Фэнтези")?.key)
        assertEquals("action", GenreMatcher.findGenre("боевик")?.key)
        assertEquals("action", GenreMatcher.findGenre("ЭКШН")?.key)
        assertEquals("slice_of_life", GenreMatcher.findGenre("Повседневность")?.key)
        assertEquals("sci_fi", GenreMatcher.findGenre("Научная фантастика")?.key)
        assertEquals("shounen", GenreMatcher.findGenre("Сенен")?.key)
        assertEquals("boys_love", GenreMatcher.findGenre("Boy's Love")?.key)
        assertEquals("girls_love", GenreMatcher.findGenre("Girl's Love")?.key)
        assertEquals("slice_of_life", GenreMatcher.findGenre("slice-of-life")?.key)
        assertNull(GenreMatcher.findGenre("   "))
    }

    @Test
    fun canonicalGenreGroupsCoverAllCanonicalGenresWithoutGaps() {
        val grouped = GenreMatcher.CANONICAL_GENRES.groupBy { GenreMatcher.groupOf(it.key) }
        assertTrue(CanonicalGenreGroup.CORE in grouped)
        assertTrue(CanonicalGenreGroup.THEMES in grouped)
        assertTrue(CanonicalGenreGroup.AUDIENCE in grouped)
        assertEquals(GenreMatcher.CANONICAL_GENRES.size, grouped.values.sumOf { it.size })
        assertEquals(CanonicalGenreGroup.CORE, GenreMatcher.groupOf("isekai"))
        assertEquals(CanonicalGenreGroup.AUDIENCE, GenreMatcher.groupOf("Boy's Love"))
    }

    @Test
    fun displayNameLocalizesCanonicalGenres() {
        assertEquals("Фэнтези", GenreMatcher.displayName("fantasy", russian = true))
        assertEquals("Fantasy", GenreMatcher.displayName("фэнтези", russian = false))
        assertEquals("custom-tag", GenreMatcher.displayName("custom-tag", russian = true))
    }

    @Test
    fun matchesItemHandlesCrossLanguageAndCompositeTagLists() {
        assertTrue(GenreMatcher.matchesItem(listOf("Фэнтези, Боевик"), listOf("fantasy", "action")))
        assertTrue(GenreMatcher.matchesItem(listOf("Sci-Fi / Drama"), listOf("Фантастика")))
        assertFalse(GenreMatcher.matchesItem(listOf("Comedy"), listOf("fantasy")))
        assertFalse(GenreMatcher.matchesItem(emptyList(), listOf("fantasy")))
        assertTrue(GenreMatcher.matchesItem(emptyList(), emptyList()))
    }
}
