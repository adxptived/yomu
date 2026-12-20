package app.yomu.feature.catalog

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import app.yomu.data.catalog.GlobalSearchResult
import app.yomu.domain.catalog.GenreMatcher

internal data class CatalogResultFilters(
    val hideLibrary: Boolean = false,
    val coversOnly: Boolean = false,
    val alphabetical: Boolean = false,
    val strictTags: Boolean = false,
    val libraryOnly: Boolean = false,
    val withoutCover: Boolean = false,
    val descending: Boolean = false,
) {
    val count: Int get() = listOf(hideLibrary, coversOnly, alphabetical, strictTags, libraryOnly, withoutCover, descending).count { it }

    constructor(hide: SearchRule, covers: SearchRule, sort: SearchRule, strict: Boolean) : this(
        hide == SearchRule.ON, covers == SearchRule.ON, sort == SearchRule.ON, strict,
        hide == SearchRule.INVERSE, covers == SearchRule.INVERSE, sort == SearchRule.INVERSE,
    )

    fun accepts(url: String, cover: String?, saved: Set<String>): Boolean =
        (!hideLibrary || url !in saved) && (!libraryOnly || url in saved) &&
            (!coversOnly || !cover.isNullOrBlank()) && (!withoutCover || cover.isNullOrBlank())

    private fun selection(tags: Set<String>) =
        if (strictTags && tags.isNotEmpty()) GenreMatcher.Selection(tags) else null

    private fun filter(row: GlobalSearchResult, saved: Set<String>, selection: GenreMatcher.Selection?): GlobalSearchResult {
        if (row.items.isEmpty()) return row
        val matches = row.items.filter { item ->
            accepts(item.url, item.thumbnailUrl, saved) &&
                (selection == null || selection.matches(item.genres))
        }
        return row.copy(items = when {
            alphabetical -> matches.sortedBy { it.title.lowercase() }
            descending -> matches.sortedByDescending { it.title.lowercase() }
            else -> matches
        })
    }

    fun applyTo(
        rows: List<GlobalSearchResult>,
        favorites: Map<Long, Set<String>>,
        tags: Set<String> = emptySet(),
    ): List<GlobalSearchResult> {
        if (count == 0) return rows
        val selection = selection(tags)
        return rows.map { filter(it, favorites[it.sourceId].orEmpty(), selection) }
    }

    // A source finishing should not re-sort or re-check the other sources.
    @Composable
    fun rememberResults(
        rows: List<GlobalSearchResult>,
        favorites: Map<Long, Set<String>>,
        tags: Set<String>,
    ): List<GlobalSearchResult> {
        if (count == 0) return rows
        val selection = remember(strictTags, tags) { selection(tags) }
        return rows.map { row ->
            key(row.sourceId) {
                val saved = if (hideLibrary || libraryOnly) favorites[row.sourceId].orEmpty() else emptySet()
                remember(this, row, saved, selection) { filter(row, saved, selection) }
            }
        }
    }
}
