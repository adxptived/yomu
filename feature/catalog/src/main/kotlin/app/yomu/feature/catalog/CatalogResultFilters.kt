package app.yomu.feature.catalog

import app.yomu.data.catalog.GlobalSearchResult

internal data class CatalogResultFilters(val hideLibrary: Boolean, val coversOnly: Boolean, val alphabetical: Boolean) {
    val count: Int get() = listOf(hideLibrary, coversOnly, alphabetical).count { it }

    fun applyTo(rows: List<GlobalSearchResult>, favorites: Map<Long, Set<String>>): List<GlobalSearchResult> {
        if (count == 0) return rows
        return rows.map { row ->
            val saved = favorites[row.sourceId].orEmpty()
            val matches = row.items.filter { item ->
                (!hideLibrary || item.url !in saved) && (!coversOnly || !item.thumbnailUrl.isNullOrBlank())
            }
            row.copy(items = if (alphabetical) matches.sortedBy { it.title.lowercase() } else matches)
        }
    }
}
