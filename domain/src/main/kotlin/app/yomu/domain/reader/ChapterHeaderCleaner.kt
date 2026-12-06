package app.yomu.domain.reader

/** Which repeated chapter-header parts should be removed from the first content block. */
enum class HeaderRedundancy { OFF, NUMBER, NAME, BOTH }

/** Pure, conservative removal of a source repeating the reader chrome in its chapter body. */
object ChapterHeaderCleaner {
    fun clean(firstBlock: String, chapterNumber: String?, chapterName: String?, mode: HeaderRedundancy): String {
        if (mode == HeaderRedundancy.OFF || firstBlock.isBlank()) return firstBlock
        val lines = firstBlock.lines().toMutableList()
        while (lines.firstOrNull()?.isBlank() == true) lines.removeAt(0)
        if (lines.isEmpty()) return firstBlock
        val removeNumber = mode == HeaderRedundancy.NUMBER || mode == HeaderRedundancy.BOTH
        val removeName = mode == HeaderRedundancy.NAME || mode == HeaderRedundancy.BOTH
        var removed = false
        if (removeNumber && chapterNumber != null && lines.firstOrNull()?.trim().equals(chapterNumber.trim(), ignoreCase = true)) {
            lines.removeAt(0)
            removed = true
        }
        if (removeName && chapterName != null && lines.firstOrNull()?.trim().equals(chapterName.trim(), ignoreCase = true)) {
            lines.removeAt(0)
            removed = true
        }
        return if (removed) lines.joinToString("\n").trimStart() else firstBlock
    }
}
