package app.yomu.domain.catalog

/** Layout options for browsing a single catalog source. */
enum class SourceViewLayout { GRID_3, GRID_2, DETAILED_LIST, LIST }

/** Display modes for the Sources tab. */
enum class SourcesListLayout { LIST, COMPACT, CARDS, GRID }

/** Display modes for the Genres & tags picker in catalog search filters. */
enum class SearchTagsLayout { GROUPS, GRID, CHIPS, LIST }

/** Target scope for Omnisearch while viewing the global catalog feed. */
enum class CatalogSearchScope { GLOBAL, SOURCES, HISTORY_LIBRARY }

/** Pure representation of an installed or built-in source for language deduplication. */
data class SourceGroupInput(
    val id: Long,
    val name: String,
    val lang: String,
    val contentName: String,
    val kindName: String,
    val extensionPkg: String?,
    val pinned: Boolean,
    val enabled: Boolean,
    val isNsfw: Boolean,
    val hidden: Boolean,
    val lastUsedAt: Long,
)

/** One language instance belonging to a deduplicated [SourceGroup]. */
data class SourceLanguageVariant(val sourceId: Long, val lang: String)

/** A source group merging duplicate language variants under a single entry. */
data class SourceGroup(
    val groupKey: String,
    val title: String,
    val variants: List<SourceLanguageVariant>,
    val activeVariant: SourceLanguageVariant,
    val pinned: Boolean,
    val isNsfw: Boolean,
    val lastUsedAt: Long,
)

/** Deduplicates sources that share the same origin across multiple languages. */
object SourceGrouping {
    fun isMultiLang(lang: String): Boolean =
        lang.isBlank() || lang.equals("all", ignoreCase = true) || lang.equals("multi", ignoreCase = true)

    fun groupKeyOf(input: SourceGroupInput): String = when (input.kindName) {
        "EXTENSION", "BUILT_IN" ->
            "${input.kindName}:${input.extensionPkg.orEmpty()}:${input.contentName}:${input.name.trim().lowercase()}"
        else -> "${input.kindName}:${input.id}"
    }

    fun group(
        inputs: List<SourceGroupInput>,
        preferredLanguages: Map<String, String> = emptyMap(),
        deviceLanguage: String = "en",
    ): List<SourceGroup> {
        if (inputs.isEmpty()) return emptyList()
        val devLang = deviceLanguage.trim().lowercase()
        return inputs.groupBy(::groupKeyOf).map { (groupKey, groupInputs) ->
            val bestPerLang = groupInputs
                .groupBy { it.lang.trim().lowercase() }
                .values
                .map { candidates ->
                    candidates.minWith(
                        compareByDescending<SourceGroupInput> { it.enabled && !it.hidden }
                            .thenByDescending { it.pinned }
                            .thenByDescending { it.lastUsedAt }
                            .thenBy { it.id },
                    )
                }

            val sortedEntries = bestPerLang.sortedWith(variantComparator(devLang))
            val variants = sortedEntries.map { SourceLanguageVariant(it.id, it.lang) }
            val activeVariant = pickActiveVariant(
                groupKey = groupKey,
                sortedEntries = sortedEntries,
                variants = variants,
                preferredLanguages = preferredLanguages,
                devLang = devLang,
            )

            SourceGroup(
                groupKey = groupKey,
                title = groupInputs.first().name,
                variants = variants,
                activeVariant = activeVariant,
                pinned = groupInputs.any { it.pinned },
                isNsfw = groupInputs.any { it.isNsfw },
                lastUsedAt = groupInputs.maxOf { it.lastUsedAt },
            )
        }
    }

    private fun variantComparator(devLang: String): Comparator<SourceGroupInput> = compareBy<SourceGroupInput>(
        { !isMultiLang(it.lang) },
        { !matchesLanguage(it.lang, devLang) },
        { !matchesLanguage(it.lang, "en") },
        { it.lang.trim().lowercase() },
        { it.id },
    )

    private fun pickActiveVariant(
        groupKey: String,
        sortedEntries: List<SourceGroupInput>,
        variants: List<SourceLanguageVariant>,
        preferredLanguages: Map<String, String>,
        devLang: String,
    ): SourceLanguageVariant {
        val preferred = preferredLanguages[groupKey]?.trim()
        if (!preferred.isNullOrEmpty()) {
            variants.firstOrNull { it.lang.trim().equals(preferred, ignoreCase = true) }?.let { return it }
        }
        val recentlyUsed = sortedEntries
            .filter { it.lastUsedAt > 0L }
            .maxByOrNull { it.lastUsedAt }
        if (recentlyUsed != null) {
            return SourceLanguageVariant(recentlyUsed.id, recentlyUsed.lang)
        }
        variants.firstOrNull { matchesLanguage(it.lang, devLang) }?.let { return it }
        variants.firstOrNull { matchesLanguage(it.lang, "en") }?.let { return it }
        variants.firstOrNull { isMultiLang(it.lang) }?.let { return it }
        return variants.first()
    }

    private fun matchesLanguage(lang: String, target: String): Boolean {
        if (target.isEmpty()) return false
        val normalized = lang.trim().lowercase()
        return normalized == target || normalized.startsWith("$target-")
    }
}
