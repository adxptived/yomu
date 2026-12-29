package app.yomu.domain.model

import kotlin.math.roundToInt

/**
 * Rating scales supported in Yomu's Activity Ratings & Tier List hub.
 * The user chooses which scale is their primary one; numeric scores are stored normalized
 * in `0..100` (`0` = unrated) so switching scales preserves precision without losing ratings.
 */
enum class RatingScale {
    TIER,
    STARS_5,
    SCORE_10,
    SCORE_100;

    companion object {
        fun fromStars5(stars: Int): Int = (stars.coerceIn(0, 5)) * 20

        fun toStars5(score100: Int): Int {
            val s = score100.coerceIn(0, 100)
            if (s == 0) return 0
            return ((s + 10) / 20).coerceIn(1, 5)
        }

        fun fromScore10(score10: Int): Int = (score10.coerceIn(0, 10)) * 10

        fun toScore10(score100: Int): Int {
            val s = score100.coerceIn(0, 100)
            if (s == 0) return 0
            return ((s + 5) / 10).coerceIn(1, 10)
        }

        fun formatScore(scale: RatingScale, score100: Int, tierName: String? = null): String? {
            if (scale == TIER) return tierName?.takeIf { it.isNotBlank() }
            val s = score100.coerceIn(0, 100)
            if (s == 0) return null
            return when (scale) {
                STARS_5 -> "${toStars5(s)}/5 ★"
                SCORE_10 -> "${toScore10(s)}/10"
                SCORE_100 -> "$s/100"
                TIER -> tierName
            }
        }

        fun formatAverage(scale: RatingScale, avg100: Double): String {
            if (avg100 <= 0.0) return "—"
            return when (scale) {
                STARS_5 -> String.format(java.util.Locale.US, "%.1f/5", (avg100 / 20.0).coerceIn(0.0, 5.0))
                SCORE_10 -> String.format(java.util.Locale.US, "%.1f/10", (avg100 / 10.0).coerceIn(0.0, 10.0))
                SCORE_100 -> "${avg100.roundToInt()}/100"
                TIER -> "${avg100.roundToInt()}/100"
            }
        }
    }
}

data class DefaultTierSpec(val name: String, val colorArgb: Int)

val DEFAULT_TIER_SPECS: List<DefaultTierSpec> = listOf(
    DefaultTierSpec("S", 0xFFFF6B6B.toInt()),
    DefaultTierSpec("A", 0xFFFF9F43.toInt()),
    DefaultTierSpec("B", 0xFFFECA57.toInt()),
    DefaultTierSpec("C", 0xFF54A0FF.toInt()),
    DefaultTierSpec("D", 0xFFA29BFE.toInt()),
)

val TIER_COLOR_PALETTE: List<Int> = listOf(
    0xFFFF6B6B.toInt(),
    0xFFFF7F50.toInt(),
    0xFFFF9F43.toInt(),
    0xFFFECA57.toInt(),
    0xFF2ED573.toInt(),
    0xFF1DD1A1.toInt(),
    0xFF54A0FF.toInt(),
    0xFF5F27CD.toInt(),
    0xFFA29BFE.toInt(),
    0xFFFF6B81.toInt(),
    0xFF8395A7.toInt(),
)

data class RatingTier(
    val id: Long,
    val name: String,
    val colorArgb: Int,
    val position: Int,
)

data class RatedWork(
    val workKey: String,
    val bookId: Long?,
    val catalogItemId: Long?,
    val title: String,
    val subtitle: String?,
    val cover: String?,
    val isBook: Boolean,
    val score100: Int,
    val tierId: Long?,
    val tierPosition: Int,
    val updatedAt: Long,
)
