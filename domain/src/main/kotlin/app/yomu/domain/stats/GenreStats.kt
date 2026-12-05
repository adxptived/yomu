package app.yomu.domain.stats

/** Genre totals used by the Journal card; callers provide only local library metadata. */
data class GenreReading(val genre: String, val titleCount: Int, val readingMs: Long)

object GenreStats {
    fun favoriteGenres(
        titleGenres: Map<String, Set<String>>,
        sessions: List<TitleTime>,
    ): List<GenreReading> {
        val time = sessions.associateBy { it.key }
        val totals = linkedMapOf<String, Pair<Int, Long>>()
        titleGenres.forEach { (title, genres) ->
            val duration = time[title]?.ms ?: 0L
            genres.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { genre ->
                val old = totals[genre] ?: (0 to 0L)
                totals[genre] = (old.first + 1) to (old.second + duration)
            }
        }
        return totals.map { (name, values) -> GenreReading(name, values.first, values.second) }
            .sortedWith(compareByDescending<GenreReading> { it.readingMs }.thenByDescending { it.titleCount }.thenBy { it.genre.lowercase() })
    }
}
