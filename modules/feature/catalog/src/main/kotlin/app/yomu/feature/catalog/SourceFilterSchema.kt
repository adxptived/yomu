package app.yomu.feature.catalog

import app.yomu.source.Filter
import app.yomu.source.FilterList

/** Immutable schema descriptor mapped from a source's [FilterList]. */
sealed interface SourceFilterField {
    val path: List<Int>
    val name: String

    data class Sort(
        override val path: List<Int>,
        override val name: String,
        val values: List<String>,
        val selection: Filter.Sort.Selection?,
        val keys: List<String>,
    ) : SourceFilterField

    data class TriState(
        override val path: List<Int>,
        override val name: String,
        val state: Int,
        val key: String,
    ) : SourceFilterField

    data class CheckBox(
        override val path: List<Int>,
        override val name: String,
        val state: Boolean,
        val key: String,
    ) : SourceFilterField

    data class Select(
        override val path: List<Int>,
        override val name: String,
        val values: List<String>,
        val state: Int,
        val keys: List<String>,
    ) : SourceFilterField

    data class Text(
        override val path: List<Int>,
        override val name: String,
        val state: String,
    ) : SourceFilterField

    data class Group(
        override val path: List<Int>,
        override val name: String,
        val fields: List<SourceFilterField>,
    ) : SourceFilterField
}

/** One quick-access tag chip derived from a [Filter.TriState] or [Filter.CheckBox] leaf. */
data class QuickFilterTag(
    val path: List<Int>,
    val name: String,
    val isTriState: Boolean,
    val state: Int,
)

/** Unified description of a source's filters for the Inline Filter Bar and Filter Sheet. */
data class SourceFilterSchema(
    val fields: List<SourceFilterField>,
    val primarySort: SourceFilterField.Sort?,
    val quickTags: List<QuickFilterTag>,
    val activeFilters: List<ActiveFilter>,
    val totalTagCount: Int,
    val canReload: Boolean = false,
) {
    val hasFilters: Boolean get() = fields.isNotEmpty() || canReload
    val activeCount: Int get() = activeFilters.size
    val supportsTagSearch: Boolean get() = totalTagCount > TAG_SEARCH_THRESHOLD

    companion object {
        const val TAG_SEARCH_THRESHOLD = 20
        const val DEFAULT_MAX_QUICK_TAGS = 12
    }
}

/** Maps mutable [FilterList] objects into [SourceFilterSchema] and performs targeted edits by path. */
object SourceFilterSchemaMapper {
    private val PRIORITY_GROUP_REGEX = Regex(
        "genre|genres|tag|tags|category|categories|theme|themes|жанр|жанры|тег|теги|категор",
        RegexOption.IGNORE_CASE,
    )

    fun build(
        current: FilterList,
        defaults: FilterList,
        maxQuickTags: Int = SourceFilterSchema.DEFAULT_MAX_QUICK_TAGS,
    ): SourceFilterSchema {
        val priorityTags = mutableListOf<QuickFilterTag>()
        val otherTags = mutableListOf<QuickFilterTag>()
        val sorts = mutableListOf<SourceFilterField.Sort>()

        val fields = mapLevel(
            list = current,
            pathPrefix = emptyList(),
            inPriorityGroup = false,
            priorityTags = priorityTags,
            otherTags = otherTags,
            sorts = sorts,
        )

        val totalTags = priorityTags.size + otherTags.size
        val quickTags = (priorityTags + otherTags).take(maxQuickTags.coerceAtLeast(0))

        return SourceFilterSchema(
            fields = fields,
            primarySort = sorts.firstOrNull(),
            quickTags = quickTags,
            activeFilters = SourceFilterState.active(current, defaults),
            totalTagCount = totalTags,
            canReload = SourceFilterState.hasReloadHint(current),
        )
    }

    fun cycleQuickTag(current: FilterList, path: List<Int>): Boolean {
        return when (val target = atPath(current, path)) {
            is Filter.TriState -> {
                target.state = when (target.state) {
                    Filter.TriState.IGNORE -> Filter.TriState.INCLUDE
                    Filter.TriState.INCLUDE -> Filter.TriState.EXCLUDE
                    else -> Filter.TriState.IGNORE
                }
                true
            }
            is Filter.CheckBox -> {
                target.state = !target.state
                true
            }
            else -> false
        }
    }

    fun selectSort(current: FilterList, path: List<Int>, index: Int, ascending: Boolean): Boolean {
        val target = atPath(current, path) as? Filter.Sort ?: return false
        if (target.values.isEmpty()) return false
        val clampedIndex = index.coerceIn(0, target.values.lastIndex)
        target.state = Filter.Sort.Selection(clampedIndex, ascending)
        return true
    }

    fun matchingTagPaths(current: FilterList, query: String): List<QuickFilterTag> {
        val needle = query.trim()
        val out = mutableListOf<QuickFilterTag>()
        collectTags(current, emptyList(), needle, out)
        return out
    }

    private fun mapLevel(
        list: List<Filter<*>>,
        pathPrefix: List<Int>,
        inPriorityGroup: Boolean,
        priorityTags: MutableList<QuickFilterTag>,
        otherTags: MutableList<QuickFilterTag>,
        sorts: MutableList<SourceFilterField.Sort>,
    ): List<SourceFilterField> {
        val out = mutableListOf<SourceFilterField>()
        list.forEachIndexed { index, f ->
            val path = pathPrefix + index
            when (f) {
                is Filter.Header, is Filter.Separator -> Unit
                is Filter.Sort -> {
                    val field = SourceFilterField.Sort(path, f.name, f.values, f.state, f.keys)
                    sorts += field
                    out += field
                }
                is Filter.TriState -> {
                    out += SourceFilterField.TriState(path, f.name, f.state, f.key)
                    val tag = QuickFilterTag(path, f.name, isTriState = true, state = f.state)
                    if (inPriorityGroup) priorityTags += tag else otherTags += tag
                }
                is Filter.CheckBox -> {
                    out += SourceFilterField.CheckBox(path, f.name, f.state, f.key)
                    val tag = QuickFilterTag(
                        path = path,
                        name = f.name,
                        isTriState = false,
                        state = if (f.state) Filter.TriState.INCLUDE else Filter.TriState.IGNORE,
                    )
                    if (inPriorityGroup) priorityTags += tag else otherTags += tag
                }
                is Filter.Select -> out += SourceFilterField.Select(path, f.name, f.values, f.state, f.keys)
                is Filter.Text -> out += SourceFilterField.Text(path, f.name, f.state)
                is Filter.Group -> {
                    val groupPriority = inPriorityGroup || PRIORITY_GROUP_REGEX.containsMatchIn(f.name)
                    val children = mapLevel(f.filters, path, groupPriority, priorityTags, otherTags, sorts)
                    if (children.isNotEmpty()) {
                        out += SourceFilterField.Group(path, f.name, children)
                    }
                }
            }
        }
        return out
    }

    private fun collectTags(
        list: List<Filter<*>>,
        pathPrefix: List<Int>,
        needle: String,
        out: MutableList<QuickFilterTag>,
    ) {
        list.forEachIndexed { index, f ->
            val path = pathPrefix + index
            when (f) {
                is Filter.TriState -> {
                    if (needle.isEmpty() || f.name.contains(needle, ignoreCase = true)) {
                        out += QuickFilterTag(path, f.name, isTriState = true, state = f.state)
                    }
                }
                is Filter.CheckBox -> {
                    if (needle.isEmpty() || f.name.contains(needle, ignoreCase = true)) {
                        out += QuickFilterTag(
                            path = path,
                            name = f.name,
                            isTriState = false,
                            state = if (f.state) Filter.TriState.INCLUDE else Filter.TriState.IGNORE,
                        )
                    }
                }
                is Filter.Group -> collectTags(f.filters, path, needle, out)
                else -> Unit
            }
        }
    }

    private fun atPath(list: List<Filter<*>>, path: List<Int>): Filter<*>? {
        var level: List<Filter<*>> = list
        var found: Filter<*>? = null
        for (idx in path) {
            val f = level.getOrNull(idx) ?: return null
            found = f
            level = (f as? Filter.Group)?.filters ?: emptyList()
        }
        return found
    }
}
