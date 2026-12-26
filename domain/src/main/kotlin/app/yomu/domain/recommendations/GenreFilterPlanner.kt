package app.yomu.domain.recommendations

import app.yomu.domain.catalog.GenreMatcher
import java.util.Locale

data class SourceGenreFilterOption(
    val filterKey: String,
    val label: String,
    val groupName: String = "",
)

data class GenreFilterSourceCandidate(
    val sourceId: Long,
    val sourceName: String,
    val groupKey: String,
    val lang: String,
    val pinned: Boolean,
    val hasCachedCards: Boolean,
    val supportsSearch: Boolean,
    val genreOptions: List<SourceGenreFilterOption>,
)

/**
 * Pure JVM planner for "Find more by genre" (max 3 targets, 1 page each).
 *
 * Matching rules:
 * 1. Rejects non-genre filters (language, library, sort, type).
 * 2. Matches by priority: exact canonical key -> exact RU/EN display name -> unambiguous alias.
 * 3. Rejects ambiguous overlaps (e.g. MangaDex "Detective" vs NovelBin "Mystery" when searching Detective).
 * 4. Queue order: pinned first, then unrepresented groups, rotating by stable [groupKey],
 *    avoiding multiple language variants of the same group when other groups exist.
 */
object GenreFilterPlanner {

    const val MAX_TARGETS_PER_EXPAND = 3

    private val NON_GENRE_GROUP_KEYWORDS = setOf(
        "language", "lang", "язык", "library", "библиотека", "sort", "сортировка",
        "order", "порядок", "type", "тип", "status", "статус", "format", "формат",
    )

    /** Pairs of canonical keys that share overlapping aliases in GenreMatcher and must not cross-match loosely. */
    private val AMBIGUOUS_CANONICAL_PAIRS = setOf(
        "detective" to "mystery",
        "mystery" to "detective",
    )

    fun plan(
        genreKey: String,
        sources: List<GenreFilterSourceCandidate>,
        rotationCursorByGenre: Map<String, Int> = emptyMap(),
        maxTargets: Int = MAX_TARGETS_PER_EXPAND,
    ): ExpandSearchPlan {
        val canonical = GenreMatcher.findGenre(genreKey)
        val normalizedKey = canonical?.key ?: GenreMatcher.normalize(genreKey)
        val displayRu = canonical?.ru ?: genreKey
        val displayEn = canonical?.en ?: genreKey

        val matched = sources.mapNotNull { source ->
            if (!source.supportsSearch) return@mapNotNull null
            val option = matchOptionForGenre(normalizedKey, source.genreOptions) ?: return@mapNotNull null
            ExpandSearchTarget(
                sourceId = source.sourceId,
                sourceName = source.sourceName,
                groupKey = source.groupKey,
                lang = source.lang,
                filterLabel = option.label,
                filterKey = option.filterKey,
                pinned = source.pinned,
            ) to source.hasCachedCards
        }

        if (matched.isEmpty()) {
            return ExpandSearchPlan(normalizedKey, displayRu, displayEn, emptyList())
        }

        // Deduplicate by groupKey first so one group doesn't take multiple slots when other groups exist.
        val byGroup = matched.groupBy { it.first.groupKey }
        val groupRepresentatives = byGroup.values.map { groupList ->
            groupList.sortedWith(
                compareByDescending<Pair<ExpandSearchTarget, Boolean>> { it.first.pinned }
                    .thenBy { it.second } // unrepresented first
                    .thenBy { it.first.sourceId },
            ).first()
        }

        // Stable ordering: pinned first, then unrepresented, then stable groupKey.
        val ordered = groupRepresentatives.sortedWith(
            compareByDescending<Pair<ExpandSearchTarget, Boolean>> { it.first.pinned }
                .thenBy { it.second }
                .thenBy { it.first.groupKey },
        ).map { it.first }

        // Apply rotation cursor so repeated "Find more" visits every eligible catalog before repeating.
        val cursor = (rotationCursorByGenre[normalizedKey] ?: 0).coerceAtLeast(0) % ordered.size
        val rotated = ordered.drop(cursor) + ordered.take(cursor)

        return ExpandSearchPlan(
            genreKey = normalizedKey,
            genreDisplayRu = displayRu,
            genreDisplayEn = displayEn,
            targets = rotated.take(maxTargets),
        )
    }

    internal fun matchOptionForGenre(
        canonicalKey: String,
        options: List<SourceGenreFilterOption>,
    ): SourceGenreFilterOption? {
        val validOptions = options.filterNot { isNonGenreOption(it) }
        if (validOptions.isEmpty()) return null

        val canonical = GenreMatcher.findGenre(canonicalKey)
        val targetNorm = GenreMatcher.normalize(canonicalKey)
        val exactNames = buildSet {
            add(targetNorm)
            if (canonical != null) {
                add(GenreMatcher.normalize(canonical.key))
                add(GenreMatcher.normalize(canonical.en))
                add(GenreMatcher.normalize(canonical.ru))
            }
        }

        // 1. Exact canonical key match on filterKey or label.
        validOptions.firstOrNull { opt ->
            GenreMatcher.normalize(opt.filterKey) == targetNorm ||
                GenreMatcher.normalize(opt.label) == targetNorm
        }?.let { return it }

        // 2. Exact RU/EN display name match.
        validOptions.firstOrNull { opt ->
            GenreMatcher.normalize(opt.label) in exactNames
        }?.let { return it }

        // 3. Unambiguous alias match (skip aliases that belong to a conflicting canonical pair).
        val allowedAliases = if (canonical != null) {
            val conflictingExact = AMBIGUOUS_CANONICAL_PAIRS
                .filter { it.first == canonical.key }
                .mapNotNull { GenreMatcher.findGenre(it.second) }
                .flatMap { listOf(GenreMatcher.normalize(it.key), GenreMatcher.normalize(it.en), GenreMatcher.normalize(it.ru)) }
                .toSet()
            GenreMatcher.aliasesFor(canonical.key) - conflictingExact
        } else {
            emptySet()
        }

        if (allowedAliases.isEmpty()) return null
        val aliasMatches = validOptions.filter { opt ->
            GenreMatcher.normalize(opt.label) in allowedAliases
        }
        return aliasMatches.singleOrNull()
    }

    private fun isNonGenreOption(option: SourceGenreFilterOption): Boolean {
        val group = option.groupName.trim().lowercase(Locale.ROOT)
        if (group.isNotEmpty() && NON_GENRE_GROUP_KEYWORDS.any { it in group }) return true
        return false
    }
}
