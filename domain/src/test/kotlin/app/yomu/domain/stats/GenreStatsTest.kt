package app.yomu.domain.stats

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class GenreStatsTest {
    @Test fun `genres aggregate titles and reading time`() {
        val result = GenreStats.favoriteGenres(
            mapOf("a" to setOf("Fantasy", "Action"), "b" to setOf("Fantasy")),
            listOf(TitleTime("a", 100, 1, 1), TitleTime("b", 300, 1, 2)),
        )
        assertEquals("Fantasy", result.first().genre)
        assertEquals(2, result.first().titleCount)
        assertEquals(400, result.first().readingMs)
    }
}
