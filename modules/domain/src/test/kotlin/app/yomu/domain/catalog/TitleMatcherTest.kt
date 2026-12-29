package app.yomu.domain.catalog

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TitleMatcherTest {
    @Test
    fun `normalizes brackets edition tags punctuation and accents`() {
        assertEquals(
            "chainsaw man",
            TitleMatcher.normalize("Chainsaw Man [Colored] (Manga)!!"),
        )
        assertEquals(
            "cafe terrace",
            TitleMatcher.normalize("Café: Terrace (Light Novel)"),
        )
    }

    @Test
    fun `matches exact and alternate titles across punctuation`() {
        assertEquals(
            1.0,
            TitleMatcher.score("Chainsaw Man [Colored]", "Chainsaw Man"),
        )
        assertTrue(
            TitleMatcher.isConfidentMatch(
                query = "Sousou no Frieren (Manga)",
                candidate = "Frieren: Beyond Journey's End",
                altCandidate = "Sousou no Frieren",
            ),
        )
        assertTrue(
            TitleMatcher.isConfidentMatch(
                query = "Человек-бензопила [Цветная]",
                candidate = "Человек-бензопила",
            ),
        )
    }

    @Test
    fun `accepts strong multi-token contiguous prefix and rejects short ambiguity`() {
        assertTrue(TitleMatcher.isConfidentMatch("Chainsaw Man", "Chainsaw Man Part 2"))
        assertFalse(TitleMatcher.isConfidentMatch("One", "One Piece"))
        assertFalse(TitleMatcher.isConfidentMatch("Solo", "Solo Leveling"))
        assertFalse(TitleMatcher.isConfidentMatch("Berserk", "Berserk of Gluttony"))
    }
}
