package app.yomu.domain.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RatingSystemTest {
    @Test
    fun starConversionsRoundTripCleanly() {
        assertEquals(0, RatingScale.fromStars5(0))
        assertEquals(0, RatingScale.toStars5(0))
        for (stars in 1..5) {
            val score100 = RatingScale.fromStars5(stars)
            assertEquals(stars, RatingScale.toStars5(score100))
        }
    }

    @Test
    fun score10ConversionsRoundTripCleanly() {
        assertEquals(0, RatingScale.fromScore10(0))
        assertEquals(0, RatingScale.toScore10(0))
        for (s10 in 1..10) {
            val score100 = RatingScale.fromScore10(s10)
            assertEquals(s10, RatingScale.toScore10(score100))
        }
        assertEquals(9, RatingScale.toScore10(87))
        assertEquals(10, RatingScale.toScore10(98))
    }

    @Test
    fun formatScoreRespectsScale() {
        assertNull(RatingScale.formatScore(RatingScale.SCORE_10, 0))
        assertEquals("4/5 ★", RatingScale.formatScore(RatingScale.STARS_5, 80))
        assertEquals("9/10", RatingScale.formatScore(RatingScale.SCORE_10, 87))
        assertEquals("87/100", RatingScale.formatScore(RatingScale.SCORE_100, 87))
        assertEquals("S", RatingScale.formatScore(RatingScale.TIER, 0, tierName = "S"))
        assertNull(RatingScale.formatScore(RatingScale.TIER, 80, tierName = null))
    }
}
