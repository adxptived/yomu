package app.yomu.domain.translation

import app.yomu.domain.glossary.GlossaryKind
import java.security.MessageDigest
import java.util.TreeMap

/** A glossary rule supplied to [TextShield]. */
data class ShieldTerm(val source: String, val target: String, val kind: GlossaryKind = GlossaryKind.TERM)

data class ShieldedText(val maskedText: String, internal val replacements: List<String>)

/** Masks private data and substitutes glossary terms without sending their values to the translation engine. */
class TextShield(
    private val terms: List<ShieldTerm>,
    private val retainHonorifics: Boolean = false,
    private val privacy: TranslationPrivacy = TranslationPrivacy(),
) {
    private data class Rule(val source: String, val target: String, val pattern: String)
    private data class Match(val end: Int, val replacement: String)

    private val rules: List<Rule> = run {
        val usable = terms.filter { it.source.isNotBlank() && it.target.isNotBlank() }
        val custom = usable.filter { it.kind == GlossaryKind.HONORIFIC }.associate { it.source to it.target }
        val ordinary = usable.filterNot { it.kind == GlossaryKind.HONORIFIC }
        val combined = if (retainHonorifics) {
            ordinary.filter { it.kind == GlossaryKind.CHARACTER }.flatMap { name ->
                (honorifics + custom).map { (suffix, replacement) ->
                    ShieldTerm(name.source + suffix, name.target + replacement, GlossaryKind.CHARACTER)
                }
            }
        } else emptyList()
        (ordinary + combined + if (retainHonorifics) usable.filter { it.kind == GlossaryKind.HONORIFIC } else emptyList())
            .distinctBy { it.source.lowercase() }
            .sortedWith(compareByDescending<ShieldTerm> { it.source.length }.thenBy { it.source })
            .map { term ->
                val escaped = Regex.escape(term.source)
                val pattern = if (cjk.containsMatchIn(term.source)) escaped else "(?i)$WORD_START$escaped$WORD_END"
                Rule(term.source, term.target, pattern)
            }
    }

    private val ruleTargets: Map<String, String> = rules.associate { it.source to it.target }
    private val ruleTargetsLower: Map<String, String> = rules.associate { it.source.lowercase() to it.target }

    /** Active glossary pairs (source -> target) for engines that accept glossary natively in prompts. */
    val glossaryPairs: List<Pair<String, String>> = rules.map { it.source to it.target }

    // Single combined alternation matcher (sorted longest-first) turns O(rules * text) scans into a single O(text) pass.
    private val combinedRulesRegex: Regex? = if (rules.isEmpty()) {
        null
    } else {
        Regex(rules.joinToString("|") { "(?:${it.pattern})" })
    }

    fun withPrivacy(next: TranslationPrivacy): TextShield =
        if (next == privacy) this else TextShield(terms, retainHonorifics, next)

    /** Returns a shield that only redacts links/numbers without masking glossary terms. */
    fun privacyOnly(): TextShield = TextShield(emptyList(), retainHonorifics = false, privacy = privacy)

    fun protect(text: String): ShieldedText {
        val matches = TreeMap<Int, Match>()
        fun reserveMatch(start: Int, end: Int, replacement: String) {
            if ((matches.floorEntry(start)?.value?.end ?: 0) <= start &&
                (matches.ceilingKey(start) ?: text.length) >= end
            ) {
                matches[start] = Match(end, replacement)
            }
        }
        fun reserve(pattern: Regex, replacement: String? = null) {
            pattern.findAll(text).forEach { match ->
                reserveMatch(match.range.first, match.range.last + 1, replacement ?: match.value)
            }
        }
        // Match against the original text, never against previously generated markers.
        if (privacy.redactLinks) reserve(links)
        if (privacy.redactNumbers) reserve(numbers)
        reserve(marker) // Input may already contain text that looks like a marker.
        combinedRulesRegex?.findAll(text)?.forEach { match ->
            val replacement = ruleTargets[match.value] ?: ruleTargetsLower[match.value.lowercase()] ?: return@forEach
            reserveMatch(match.range.first, match.range.last + 1, replacement)
        }

        var cursor = 0
        val masked = buildString {
            matches.entries.forEachIndexed { index, (start, match) ->
                append(text, cursor, start)
                append("QZ").append(index).append("ZQ")
                cursor = match.end
            }
            append(text, cursor, text.length)
        }
        return ShieldedText(masked, matches.values.map { it.replacement })
    }

    fun restore(translated: String, shielded: ShieldedText): String = marker.replace(translated) { match ->
        match.groupValues[1].toIntOrNull()?.let(shielded.replacements::getOrNull) ?: match.value
    }

    /** True when every placeholder inserted by [protect] survived translation and can be restored. */
    fun markersIntact(translated: String, shielded: ShieldedText): Boolean {
        if (shielded.replacements.isEmpty()) return true
        val found = marker.findAll(translated).mapNotNull { it.groupValues[1].toIntOrNull() }.toSet()
        return shielded.replacements.indices.all { it in found }
    }

    fun fingerprint(): String {
        val canonical = buildString {
            append(privacy.redactLinks).append('/').append(privacy.redactNumbers)
            rules.forEach { append('/').append(it.source.length).append(':').append(it.source).append(it.target.length).append(':').append(it.target) }
        }
        return MessageDigest.getInstance("SHA-1").digest(canonical.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val WORD_START = "(?<![\\p{L}\\p{N}])"
        private const val WORD_END = "(?![\\p{L}\\p{N}])"
        private val cjk = Regex("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsHangul}]")
        private val marker = Regex("Q\\s?Z\\s?(\\d+)\\s?Z\\s?Q", RegexOption.IGNORE_CASE)
        private val links = Regex("(?:https?://|www\\.)[^\\s<>]+|[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE)
        private val numbers = Regex("$WORD_START\\d{7,}$WORD_END")
        private val honorifics = mapOf(
            "さん" to "-san", "くん" to "-kun", "君" to "-kun", "ちゃん" to "-chan",
            "様" to "-sama", "さま" to "-sama", "先輩" to "-senpai", "先生" to "-sensei",
            "殿" to "-dono", "씨" to "-ssi", "님" to "-nim", "선배" to "-sunbae",
        )
    }
}
