package app.yomu.data.recommendations

import app.yomu.domain.recommendations.SourceGenreFilterOption
import app.yomu.source.CatalogSource
import app.yomu.source.Filter
import app.yomu.source.FilterList
import java.util.Locale

/**
 * Safely inspects a [CatalogSource]'s [FilterList] to extract genuine genre/tag filter options
 * and apply a single selected genre filter onto a fresh [FilterList] copy without touching manual search state.
 */
object SourceFilterExtractor {

    private val GENRE_SELECT_KEYWORDS = setOf(
        "genre", "genres", "tag", "tags", "category", "categories", "subject", "жанр", "жанры", "тег", "теги", "категория",
    )

    private val NON_GENRE_KEYWORDS = setOf(
        "language", "lang", "язык", "library", "библиотека", "sort", "сортировка",
        "order", "порядок", "type", "тип", "status", "статус", "format", "формат",
    )

    fun extractGenreOptions(source: CatalogSource): List<SourceGenreFilterOption> {
        val filters = runCatching { source.getFilterList() }.getOrElse { return emptyList() }
        val options = ArrayList<SourceGenreFilterOption>()
        collectFromList(filters.list, parentGroup = "", out = options)
        return options
    }

    /**
     * Returns a fresh [FilterList] with ONLY [filterKey] enabled, or null if the filter could not be applied.
     */
    fun buildSingleGenreFilterList(source: CatalogSource, filterKey: String): FilterList? {
        val fresh = runCatching { source.getFilterList().deepCopy() }.getOrElse { return null }
        val applied = applyToList(fresh.list, parentGroup = "", targetKey = filterKey)
        return if (applied) fresh else null
    }

    private fun collectFromList(
        filters: List<Filter<*>>,
        parentGroup: String,
        out: MutableList<SourceGenreFilterOption>,
    ) {
        for (f in filters) {
            when (f) {
                is Filter.Group -> {
                    val groupLower = f.name.trim().lowercase(Locale.ROOT)
                    if (NON_GENRE_KEYWORDS.any { it in groupLower }) continue
                    collectFromList(f.filters, f.name, out)
                }
                is Filter.CheckBox -> {
                    out.add(SourceGenreFilterOption(filterKey = "cb:${f.key}", label = f.name, groupName = parentGroup))
                }
                is Filter.TriState -> {
                    out.add(SourceGenreFilterOption(filterKey = "tri:${f.key}", label = f.name, groupName = parentGroup))
                }
                is Filter.Select -> {
                    val nameLower = f.name.trim().lowercase(Locale.ROOT)
                    val isGenreSelect = GENRE_SELECT_KEYWORDS.any { it in nameLower } &&
                        NON_GENRE_KEYWORDS.none { it in nameLower }
                    if (isGenreSelect) {
                        f.values.forEachIndexed { idx, label ->
                            val key = f.keys.getOrElse(idx) { label }
                            if (idx > 0 || !isAllPlaceholder(label)) {
                                out.add(
                                    SourceGenreFilterOption(
                                        filterKey = "sel:${f.name}:$idx:$key",
                                        label = label,
                                        groupName = f.name,
                                    ),
                                )
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
    }

    private fun applyToList(
        filters: List<Filter<*>>,
        parentGroup: String,
        targetKey: String,
    ): Boolean {
        for (f in filters) {
            when (f) {
                is Filter.Group -> {
                    if (applyToList(f.filters, f.name, targetKey)) return true
                }
                is Filter.CheckBox -> {
                    if ("cb:${f.key}" == targetKey) {
                        f.state = true
                        return true
                    }
                }
                is Filter.TriState -> {
                    if ("tri:${f.key}" == targetKey) {
                        f.state = Filter.TriState.INCLUDE
                        return true
                    }
                }
                is Filter.Select -> {
                    f.values.forEachIndexed { idx, label ->
                        val key = f.keys.getOrElse(idx) { label }
                        if ("sel:${f.name}:$idx:$key" == targetKey) {
                            f.state = idx
                            return true
                        }
                    }
                }
                else -> Unit
            }
        }
        return false
    }

    private fun isAllPlaceholder(label: String): Boolean {
        val norm = label.trim().lowercase(Locale.ROOT)
        return norm in setOf("all", "any", "none", "все", "любой", "не выбрано", "")
    }
}
