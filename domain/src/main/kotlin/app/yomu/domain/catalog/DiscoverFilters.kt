package app.yomu.domain.catalog

enum class DiscoverOrder { TRENDING, POPULAR, NEW }

/** Pure tag/genre filtering shared by Discover sources. */
data class DiscoverFilters(
    val include: Set<String> = emptySet(),
    val exclude: Set<String> = emptySet(),
    val hideAdult: Boolean = true,
) {
    fun accepts(tags: Set<String>): Boolean {
        val normalized = tags.map(::normalize).toSet()
        if (hideAdult && normalized.any { it in ADULT }) return false
        if (include.isNotEmpty() && include.none { matches(normalize(it), normalized) }) return false
        return exclude.none { matches(normalize(it), normalized) }
    }

    private fun matches(query: String, tags: Set<String>): Boolean = synonyms(query).any { it in tags }

    companion object {
        private val ADULT = setOf("18+", "adult", "smut", "mature", "explicit")
        private val SYNONYMS = mapOf(
            "yaoi" to setOf("yaoi", "bl", "boys love", "boys' love"),
            "bl" to setOf("bl", "yaoi", "boys love", "boys' love"),
            "yuri" to setOf("yuri", "gl", "girls love", "girls' love"),
            "gl" to setOf("gl", "yuri", "girls love", "girls' love"),
        )
        private fun synonyms(tag: String): Set<String> = SYNONYMS[tag] ?: setOf(tag)
        fun normalize(value: String): String = value.trim().lowercase().replace(Regex("\\s+"), " ")
    }
}
