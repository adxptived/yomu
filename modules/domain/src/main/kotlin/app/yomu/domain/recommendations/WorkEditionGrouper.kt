package app.yomu.domain.recommendations

import java.util.Locale

/**
 * Safely groups [EditionVariant]s into [RecommendationCandidate]s without false merges.
 *
 * Rules:
 * - Same (sourceId, url) deduplicates into a single variant (keeping fresher metadata).
 * - Cross-source merge ONLY happens on:
 *   1) Confirmed shared external ID (provider + remoteId) with identical content type, OR
 *   2) Exact normalized title + non-blank normalized author + identical content type +
 *      non-conflicting structured volume number (never guessing volume from title text).
 * - Different content types (e.g. MANGA vs NOVEL vs AUDIO) are never merged.
 * - Never copies URLs, headers, or auth context between variants.
 */
object WorkEditionGrouper {

    fun group(
        variants: List<EditionVariant>,
        preferredLanguages: Set<String> = emptySet(),
        manualEditionByWork: Map<String, String> = emptyMap(),
        forLibraryShelf: Boolean = false,
        unreadLibraryWorkIdentities: Set<String> = emptySet(),
    ): List<RecommendationCandidate> {
        if (variants.isEmpty()) return emptyList()

        // 1. Deduplicate identical variantKeys, keeping the freshest / most complete record.
        val deduped = LinkedHashMap<String, EditionVariant>(variants.size)
        for (v in variants) {
            val existing = deduped[v.variantKey]
            if (existing == null || isBetterDuplicate(v, existing)) {
                deduped[v.variantKey] = v
            }
        }

        // 2. Group into work clusters safely (never allow volume conflicts with ANY member of a cluster).
        val clusters = ArrayList<MutableList<EditionVariant>>()
        for (variant in deduped.values) {
            val matchingCluster = clusters.firstOrNull { cluster ->
                cluster.none { existing -> hasVolumeConflict(existing, variant) } &&
                    cluster.any { existing -> canConfidentlyMerge(existing, variant) }
            }
            if (matchingCluster != null) {
                matchingCluster.add(variant)
            } else {
                clusters.add(mutableListOf(variant))
            }
        }

        val rawLangs = preferredLanguages.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
        val normalizedPreferredLangs = if (rawLangs.any { it == "*" || it == "all" || it == "multi" }) {
            emptySet()
        } else {
            rawLangs.map(EligibilityFilter::normalizeLanguageCode).toSet()
        }

        return clusters.map { cluster ->
            val sortedVariants = cluster.sortedWith(
                variantComparator(
                    preferredLanguages = normalizedPreferredLangs,
                    manualVariantKey = cluster.firstNotNullOfOrNull { manualEditionByWork[it.workIdentity] },
                    forLibraryShelf = forLibraryShelf,
                ),
            )
            val primary = sortedVariants.first()
            // Combine tags across all grouped variants by canonical key so cross-language duplicates
            // (e.g. "Fantasy" and "Фэнтези") unify cleanly into a single tag entry.
            val mergedGenres = sortedVariants
                .flatMap { it.meaningfulGenres }
                .distinctBy { TasteProfileBuilder.canonicalizeTag(it).ifEmpty { WorkIdentityResolver.normalizeTagKey(it) } }
                .sortedBy { if (app.yomu.domain.catalog.GenreMatcher.findGenre(it) != null) 0 else 1 }
            val bestDescription = sortedVariants
                .mapNotNull { it.description?.trim()?.takeIf { d -> d.isNotEmpty() } }
                .maxByOrNull { it.length }
            val bestAuthor = sortedVariants.firstNotNullOfOrNull { it.author?.trim()?.takeIf { a -> a.isNotEmpty() } }
            val isLibraryUnread = sortedVariants.any { it.workIdentity in unreadLibraryWorkIdentities }
            RecommendationCandidate(
                workIdentity = primary.workIdentity,
                primaryVariant = primary,
                variants = sortedVariants,
                mergedGenres = mergedGenres,
                title = primary.title,
                author = bestAuthor,
                description = bestDescription,
                content = primary.content,
                isLibraryUnread = isLibraryUnread,
                seriesKey = sortedVariants.firstNotNullOfOrNull { it.seriesKey },
                volumeNumber = sortedVariants.firstNotNullOfOrNull { it.volumeNumber },
            )
        }
    }

    private fun hasVolumeConflict(a: EditionVariant, b: EditionVariant): Boolean =
        a.volumeNumber != null && b.volumeNumber != null && a.volumeNumber != b.volumeNumber

    internal fun canConfidentlyMerge(a: EditionVariant, b: EditionVariant): Boolean {
        // Never merge different media formats (e.g. manga adaptation vs light novel vs audiobook).
        if (!a.content.equals(b.content, ignoreCase = true)) return false

        // Same explicit workIdentity.
        if (a.workIdentity == b.workIdentity) return true

        // Volume conflict check (only when both carry structured volume numbers).
        if (hasVolumeConflict(a, b)) return false

        // 1. Confirmed external ID overlap (provider + remoteId).
        if (a.externalIds.isNotEmpty() && b.externalIds.isNotEmpty()) {
            val bSet = b.externalIds.toSet()
            if (a.externalIds.any { it in bSet }) return true
        }

        // 2. Strict normalized title + non-blank normalized author + compatible volume.
        val titleA = WorkIdentityResolver.normalizeTitle(a.title)
        val titleB = WorkIdentityResolver.normalizeTitle(b.title)
        if (titleA.isEmpty() || titleA != titleB) return false

        val authorA = WorkIdentityResolver.normalizeAuthor(a.author)
        val authorB = WorkIdentityResolver.normalizeAuthor(b.author)
        if (authorA.isEmpty() || authorB.isEmpty()) return false
        return authorA == authorB
    }

    private fun isBetterDuplicate(candidate: EditionVariant, existing: EditionVariant): Boolean {
        val candidateMeta = metadataCompleteness(candidate)
        val existingMeta = metadataCompleteness(existing)
        if (candidate.fetchedAtMs != existing.fetchedAtMs) {
            return candidate.fetchedAtMs > existing.fetchedAtMs
        }
        return candidateMeta > existingMeta
    }

    private fun metadataCompleteness(v: EditionVariant): Int {
        var score = 0
        if (!v.author.isNullOrBlank()) score += 2
        if (!v.description.isNullOrBlank()) score += 2
        if (!v.coverUrl.isNullOrBlank()) score += 1
        if (v.meaningfulGenres.isNotEmpty()) score += 3
        if (!v.language.isNullOrBlank()) score += 1
        return score
    }

    private fun variantComparator(
        preferredLanguages: Set<String>,
        manualVariantKey: String?,
        forLibraryShelf: Boolean,
    ): Comparator<EditionVariant> = compareBy<EditionVariant>(
        { if (forLibraryShelf) !it.isLocal else false },
        { if (manualVariantKey != null) it.variantKey != manualVariantKey else false },
        { !matchesPreferredLanguage(it.language, preferredLanguages) },
        { -it.availability.priority },
        { !it.isPinnedSource },
        { -metadataCompleteness(it) },
        { -it.fetchedAtMs },
        { it.variantKey },
    )

    private fun matchesPreferredLanguage(lang: String?, preferred: Set<String>): Boolean {
        if (preferred.isEmpty()) return true
        val norm = EligibilityFilter.normalizeLanguageCode(lang.orEmpty())
        if (norm.isEmpty()) return false
        return preferred.any { p -> norm == p || norm.startsWith("$p-") }
    }
}
