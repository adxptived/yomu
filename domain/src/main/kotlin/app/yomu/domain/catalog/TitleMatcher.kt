package app.yomu.domain.catalog

import java.text.Normalizer
import java.util.Locale

/**
 * Pure heuristic matcher between a source title and an external tracker/metadata result.
 * Strips noisy edition markers and punctuation, compares normalized token overlap, and accepts
 * high-confidence contiguous title matches while rejecting short single-token false positives.
 */
object TitleMatcher {
    const val DEFAULT_THRESHOLD = 0.80

    private const val CONTIGUOUS_PREFIX_SCORE = 0.85
    private const val MIN_LENGTH_RATIO = 0.55
    private const val MIN_CONTIGUOUS_TOKENS = 2
    private const val MIN_CONTIGUOUS_CHARS = 5

    private val bracketedTagRegex = Regex("""\[[^\]]*\]""")
    private val parenEditionRegex = Regex(
        """\((?:manga|novel|light novel|web novel|colored|official|digital|raw|oneshot|one-shot)\)""",
        RegexOption.IGNORE_CASE,
    )
    private val diacriticsRegex = Regex("""\p{Mn}+""")
    private val nonWordRegex = Regex("""[^\p{L}\p{N}\s]""")
    private val multiSpaceRegex = Regex("""\s+""")

    fun normalize(raw: String): String {
        val stripped = raw
            .lowercase(Locale.ROOT)
            .replace(bracketedTagRegex, " ")
            .replace(parenEditionRegex, " ")
        val folded = Normalizer.normalize(stripped, Normalizer.Form.NFKD).replace(diacriticsRegex, "")
        return folded
            .replace(nonWordRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()
    }

    fun score(query: String, candidate: String, altCandidate: String? = null): Double {
        val normQuery = normalize(query)
        val primary = scorePair(normQuery, normalize(candidate))
        val secondary = altCandidate?.let { scorePair(normQuery, normalize(it)) } ?: 0.0
        return maxOf(primary, secondary)
    }

    fun isConfidentMatch(
        query: String,
        candidate: String,
        altCandidate: String? = null,
        threshold: Double = DEFAULT_THRESHOLD,
    ): Boolean = score(query, candidate, altCandidate) >= threshold

    private fun scorePair(a: String, b: String): Double {
        if (a.isBlank() || b.isBlank()) return 0.0
        if (a == b) return 1.0

        val tokensA = a.split(' ').filter { it.isNotBlank() }
        val tokensB = b.split(' ').filter { it.isNotBlank() }
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0

        val setA = tokensA.toSet()
        val setB = tokensB.toSet()
        val intersection = setA.intersect(setB).size
        val dice = (2.0 * intersection) / (setA.size + setB.size)

        val (shorterTokens, longerTokens, shorterStr, longerStr) = if (tokensA.size <= tokensB.size) {
            Tuple(tokensA, tokensB, a, b)
        } else {
            Tuple(tokensB, tokensA, b, a)
        }

        val contiguous = isContiguousSublist(shorterTokens, longerTokens)
        val hasEnoughSubstance =
            shorterTokens.size >= MIN_CONTIGUOUS_TOKENS || shorterStr.length >= MIN_CONTIGUOUS_CHARS
        val ratio = shorterStr.length.toDouble() / longerStr.length.coerceAtLeast(1)
        return if (contiguous && hasEnoughSubstance && ratio >= MIN_LENGTH_RATIO) {
            maxOf(dice, CONTIGUOUS_PREFIX_SCORE)
        } else {
            dice
        }
    }

    private fun isContiguousSublist(sub: List<String>, whole: List<String>): Boolean {
        if (sub.isEmpty() || sub.size > whole.size) return false
        val lastStart = whole.size - sub.size
        for (start in 0..lastStart) {
            if (whole.subList(start, start + sub.size) == sub) return true
        }
        return false
    }

    private data class Tuple(
        val shorterTokens: List<String>,
        val longerTokens: List<String>,
        val shorterStr: String,
        val longerStr: String,
    )
}
