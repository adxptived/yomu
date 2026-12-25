package app.yomu.domain.reader

import kotlinx.serialization.Serializable

@Serializable
data class TtsRule(
    val pattern: String,
    val replacement: String = "",
    val isSkip: Boolean = false,
    val wholeWord: Boolean = true,
    val caseSensitive: Boolean = false,
    val enabled: Boolean = true,
)

object TtsRules {
    data class Result(val text: String, val skipped: Boolean = false)

    class CompiledRule internal constructor(
        val rule: TtsRule,
        internal val regex: Regex,
    )

    private const val MAX_REGEX_STEPS = 200_000

    private class BudgetExceededException : RuntimeException()

    private class BoundedCharSequence(
        private val delegate: CharSequence,
        private val budget: IntArray,
    ) : CharSequence {
        override val length: Int get() = delegate.length
        override fun get(index: Int): Char {
            if (--budget[0] < 0) throw BudgetExceededException()
            return delegate[index]
        }
        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence =
            BoundedCharSequence(delegate.subSequence(startIndex, endIndex), budget)
        override fun toString(): String = delegate.toString()
    }

    fun compileAll(rules: List<TtsRule>): List<CompiledRule> =
        rules.mapNotNull { r -> if (!r.enabled) null else compile(r)?.let { CompiledRule(r, it) } }

    fun apply(sentence: String, rules: List<TtsRule>): Result = applyCompiled(sentence, compileAll(rules))

    fun applyCompiled(sentence: String, compiled: List<CompiledRule>): Result {
        var value = sentence
        for (c in compiled) {
            if (!c.rule.isSkip) continue
            value = safeReplace(c.regex, value) { "" }
            if (value.isBlank()) return Result("", skipped = true)
        }
        if (value.isBlank()) return Result("", skipped = true)
        for (c in compiled) {
            if (c.rule.isSkip) continue
            value = safeReplace(c.regex, value) { c.rule.replacement }
        }
        return if (value.isBlank()) Result("", skipped = true) else Result(value)
    }

    private fun safeReplace(regex: Regex, input: String, replacement: (MatchResult) -> String): String =
        try {
            val budget = intArrayOf(MAX_REGEX_STEPS)
            regex.replace(BoundedCharSequence(input, budget), replacement)
        } catch (_: BudgetExceededException) {
            input
        }

    fun isValid(rule: TtsRule): Boolean = compile(rule) != null

    /**
     * Rejects catastrophic nested-quantifier patterns (e.g. `(a+)+`, `(\w*)*`, `(a{1,5})+`) upfront so
     * Android ART's native ICU4C regex engine (which copies CharSequence via toString() and bypasses
     * BoundedCharSequence) can never stall the TTS thread.
     */
    internal fun hasNestedQuantifier(pattern: String): Boolean {
        val groupHasQuantifier = ArrayDeque<Boolean>()
        var inCharClass = false
        var escaped = false
        var i = 0
        while (i < pattern.length) {
            val ch = pattern[i]
            if (escaped) {
                escaped = false
                i++
                continue
            }
            if (ch == '\\') {
                escaped = true
                i++
                continue
            }
            if (inCharClass) {
                if (ch == ']') inCharClass = false
                i++
                continue
            }
            when (ch) {
                '[' -> inCharClass = true
                '(' -> groupHasQuantifier.addLast(false)
                ')' -> {
                    val innerHadQuantifier = if (groupHasQuantifier.isNotEmpty()) groupHasQuantifier.removeLast() else false
                    val next = pattern.getOrNull(i + 1)
                    val outerQuantified = next == '+' || next == '*' || next == '{'
                    if (innerHadQuantifier && outerQuantified) return true
                    if ((innerHadQuantifier || outerQuantified) && groupHasQuantifier.isNotEmpty()) {
                        groupHasQuantifier[groupHasQuantifier.lastIndex] = true
                    }
                }
                '+', '*' -> {
                    if (groupHasQuantifier.isNotEmpty()) {
                        groupHasQuantifier[groupHasQuantifier.lastIndex] = true
                    }
                }
                '{' -> {
                    val close = pattern.indexOf('}', i + 1)
                    if (close > i + 1 && pattern.substring(i + 1, close).contains(',')) {
                        if (groupHasQuantifier.isNotEmpty()) {
                            groupHasQuantifier[groupHasQuantifier.lastIndex] = true
                        }
                    }
                }
            }
            i++
        }
        return false
    }

    private fun compile(rule: TtsRule): Regex? = runCatching {
        val raw = rule.pattern.trim()
        val regex = if (raw.length >= 2 && raw.startsWith('/') && raw.endsWith('/')) {
            val inner = raw.substring(1, raw.length - 1)
            if (hasNestedQuantifier(inner)) return null
            inner
        } else if (rule.wholeWord) {
            "(?<![\\p{L}\\p{N}])${Regex.escape(raw)}(?![\\p{L}\\p{N}])"
        } else {
            Regex.escape(raw)
        }
        Regex(regex, if (rule.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
    }.getOrNull()?.takeIf { rule.pattern.isNotBlank() }
}
