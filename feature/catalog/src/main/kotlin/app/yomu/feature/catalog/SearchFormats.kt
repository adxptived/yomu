package app.yomu.feature.catalog

import app.yomu.core.datastore.CatalogSearchPreset
import app.yomu.source.SourceContent

internal enum class SearchRule {
    OFF, ON, INVERSE;

    fun accepts(matches: Boolean) = this == OFF || matches == (this == ON)

    companion object {
        fun of(active: Boolean, inverse: Boolean) = when {
            inverse -> INVERSE
            active -> ON
            else -> OFF
        }
    }
}

internal data class SearchFormats(
    val included: Set<SourceContent> = emptySet(),
    val excluded: Set<SourceContent> = emptySet(),
    val pins: SearchRule = SearchRule.OFF,
) {
    val count get() = included.size + excluded.size + if (pins == SearchRule.OFF) 0 else 1
    val allowed = if (included.isEmpty() && excluded.isEmpty()) null
        else included.ifEmpty { SourceContent.entries.toSet() } - excluded

    fun accepts(type: SourceContent) = allowed == null || type in allowed

    fun toggle(type: SourceContent, exclude: Boolean): SearchFormats {
        val wasSelected = type in included || type in excluded
        val next = copy(included = included - type, excluded = excluded - type)
        return when {
            exclude && type !in excluded -> next.copy(excluded = excluded + type)
            wasSelected -> next
            else -> next.copy(included = included + type)
        }
    }

    companion object {
        fun from(preset: CatalogSearchPreset): SearchFormats {
            val excluded = SourceContent.entries.filterTo(mutableSetOf()) { it.name in preset.excludedFormats }
            val included = SourceContent.entries.filterTo(mutableSetOf()) {
                it.name in preset.formats || it.name == preset.format
            }
            return SearchFormats(included - excluded, excluded, SearchRule.of(preset.pinned, preset.unpinnedOnly))
        }
    }
}
