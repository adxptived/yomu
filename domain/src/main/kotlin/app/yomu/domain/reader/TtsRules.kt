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

    fun apply(sentence: String, rules: List<TtsRule>): Result {
        var value = sentence
        rules.filter { it.enabled && it.isSkip }.forEach { rule ->
            val regex = compile(rule) ?: return@forEach
            value = regex.replace(value, "")
        }
        if (value.isBlank()) return Result("", skipped = true)
        rules.filter { it.enabled && !it.isSkip }.forEach { rule ->
            val regex = compile(rule) ?: return@forEach
            value = regex.replace(value) { rule.replacement }
        }
        return if (value.isBlank()) Result("", skipped = true) else Result(value)
    }

    fun isValid(rule: TtsRule): Boolean = compile(rule) != null

    private fun compile(rule: TtsRule): Regex? = runCatching {
        val raw = rule.pattern.trim()
        val regex = if (raw.length >= 2 && raw.startsWith('/') && raw.endsWith('/')) raw.substring(1, raw.length - 1)
        else if (rule.wholeWord) "(?<![\\p{L}\\p{N}])${Regex.escape(raw)}(?![\\p{L}\\p{N}])"
        else Regex.escape(raw)
        Regex(regex, if (rule.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE))
    }.getOrNull()?.takeIf { rule.pattern.isNotBlank() }
}
