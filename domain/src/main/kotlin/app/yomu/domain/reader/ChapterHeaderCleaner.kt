package app.yomu.domain.reader

import java.math.BigDecimal

/** Which repeated chapter-header parts should be removed from the first content block. */
enum class HeaderRedundancy { OFF, NUMBER, NAME, BOTH }

/** Pure, conservative removal of a source repeating the reader chrome in its chapter body. */
object ChapterHeaderCleaner {
    private val WHITESPACE = Regex("\\s+")

    fun formatChapterNumber(number: Float?): String? {
        if (number == null || !number.isFinite() || number < 0f) return null
        return if (number == number.toInt().toFloat()) {
            number.toInt().toString()
        } else {
            BigDecimal.valueOf(number.toDouble()).stripTrailingZeros().toPlainString()
        }
    }

    fun clean(firstBlock: String, chapterNumber: String?, chapterName: String?, mode: HeaderRedundancy): String {
        if (mode == HeaderRedundancy.OFF || firstBlock.isBlank()) return firstBlock
        val num = chapterNumber?.trim()?.takeIf { it.isNotEmpty() }
        val name = chapterName?.trim()?.takeIf { it.isNotEmpty() }?.let(::normalize)
        val lines = firstBlock.lines().toMutableList()
        while (lines.firstOrNull()?.isBlank() == true) lines.removeAt(0)
        if (lines.isEmpty()) return firstBlock

        val removeNumber = (mode == HeaderRedundancy.NUMBER || mode == HeaderRedundancy.BOTH) && num != null
        val removeName = (mode == HeaderRedundancy.NAME || mode == HeaderRedundancy.BOTH) && name != null
        var removed = false

        val firstLine = lines.firstOrNull()?.trim().orEmpty()
        if (removeNumber) {
            if (matchesStandaloneNumber(firstLine, num)) {
                lines.removeAt(0)
                removed = true
            } else {
                val remainder = stripInlineNumberPrefix(firstLine, num, requireSeparatorOrPrefix = true)
                if (remainder != null) {
                    if (removeName && normalize(remainder).equals(name, ignoreCase = true)) {
                        lines.removeAt(0)
                    } else {
                        lines[0] = remainder
                    }
                    removed = true
                } else if (removeName) {
                    val looseRemainder = stripInlineNumberPrefix(firstLine, num, requireSeparatorOrPrefix = false)
                    if (looseRemainder != null && normalize(looseRemainder).equals(name, ignoreCase = true)) {
                        lines.removeAt(0)
                        removed = true
                    }
                }
            }
        }

        while (lines.firstOrNull()?.isBlank() == true) lines.removeAt(0)
        val candidate = lines.firstOrNull()?.trim().orEmpty()
        if (removeName && candidate.isNotEmpty()) {
            if (normalize(candidate).equals(name, ignoreCase = true)) {
                lines.removeAt(0)
                removed = true
            }
        }

        while (lines.firstOrNull()?.isBlank() == true) lines.removeAt(0)
        return if (removed) lines.joinToString("\n").trimStart() else firstBlock
    }

    private fun normalize(value: String): String = WHITESPACE.replace(value.trim(), " ")

    private fun matchesStandaloneNumber(line: String, num: String): Boolean {
        val esc = Regex.escape(num)
        val pattern = Regex(
            "^(?:(?:chapter|ch\\.?|глава|гл\\.?)\\s+|#)?$esc(?![0-9.])[.:\\s—–-]*$|" +
                "^第$esc[章話]?$|^$esc[章話]$",
            setOf(RegexOption.IGNORE_CASE),
        )
        return pattern.matches(normalize(line))
    }

    private fun stripInlineNumberPrefix(
        line: String,
        num: String,
        requireSeparatorOrPrefix: Boolean,
    ): String? {
        val esc = Regex.escape(num)
        val regex = if (requireSeparatorOrPrefix) {
            Regex(
                "^(?:(?:chapter|ch\\.?|глава|гл\\.?)\\s+|#)$esc(?![0-9.])(?:\\s*[:.\\-–—]+\\s*|\\s+)(.+)$|" +
                    "^$esc(?![0-9.])\\s*[:.\\-–—]+\\s*(.+)$",
                setOf(RegexOption.IGNORE_CASE),
            )
        } else {
            Regex("^$esc(?![0-9.])\\s+(.+)$", setOf(RegexOption.IGNORE_CASE))
        }
        val match = regex.matchEntire(normalize(line)) ?: return null
        val rest = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.trim().orEmpty()
        return rest.takeIf { it.isNotEmpty() }
    }
}
