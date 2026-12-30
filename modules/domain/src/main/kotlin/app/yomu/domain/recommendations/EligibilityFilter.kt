package app.yomu.domain.recommendations

import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.catalog.GenreMatcher
import java.util.Locale

data class EligibilityPolicy(
    val contentPreference: ContentPreference = ContentPreference.MIXED,
    val hideNsfwInFeed: Boolean = false,
    val allowedSourceIds: Set<Long>? = null, // null = automatic mode (all enabled non-hidden sources)
    val enabledSourceIds: Set<Long> = emptySet(),
    val globallyHiddenSourceIds: Set<Long> = emptySet(),
    val allowedLanguages: Set<String> = emptySet(), // empty = all languages
    val formatFilter: String? = null, // null = all formats
    val excludedTags: Set<String> = emptySet(),
    val hiddenWorkIdentities: Set<String> = emptySet(),
    val knownReadOrSavedIdentities: Set<String> = emptySet(),
    val unreadLibraryIdentities: Set<String> = emptySet(),
    val includeLocalLibrary: Boolean = true,
    val offlineOnlyOnDevice: Boolean = false,
    /** Earliest unread volume per seriesKey, to prevent recommending vol 3 before vol 1. */
    val earliestUnreadVolumeBySeries: Map<String, Float> = emptyMap(),
) {
    val isStrictContentOrExclusionMode: Boolean
        get() = contentPreference == ContentPreference.SAFE || hideNsfwInFeed || excludedTags.isNotEmpty()
}

data class EligibilityResult(
    val eligibleVariants: List<EditionVariant>,
    val skippedUntaggedCount: Int,
)

/**
 * Enforces admission rules before any scoring happens ("Правила допуска важнее любого балла").
 */
object EligibilityFilter {

    private val ADULT_TAG_TOKENS = setOf(
        "nsfw", "18+", "adult", "hentai", "erotica", "erotic", "erotico", "erótico", "smut", "pornographic",
        "хентай", "эротика", "для взрослых", "взрослое",
    )

    fun filterVariants(
        variants: List<EditionVariant>,
        policy: EligibilityPolicy,
    ): EligibilityResult {
        if (variants.isEmpty()) return EligibilityResult(emptyList(), 0)

        val normalizedExcluded = buildExcludedAliasSet(policy.excludedTags)
        val rawLangs = policy.allowedLanguages.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }.toSet()
        // "*" / "all" / "multi" is SourceManager.ALL_LANGUAGES — treat as unrestricted instead of dropping every remote work!
        val normalizedLangs = if (rawLangs.isEmpty() || rawLangs.any { it == "*" || it == "all" || it == "multi" }) {
            emptySet()
        } else {
            rawLangs.map(::normalizeLanguageCode).toSet()
        }

        // Track works with conflicting adult flags across variants (strict mode hides whole work).
        val nsfwWorkIdentities = if (policy.contentPreference == ContentPreference.SAFE || policy.hideNsfwInFeed) {
            variants.filter { isAdultVariant(it) }.map { it.workIdentity }.toSet()
        } else {
            emptySet()
        }

        // Track works that carry any excluded tag on ANY of their variants.
        val excludedTagWorkIdentities = if (normalizedExcluded.isNotEmpty()) {
            variants.filter { hasAnyExcludedTag(it, normalizedExcluded) }.map { it.workIdentity }.toSet()
        } else {
            emptySet()
        }

        val accepted = ArrayList<EditionVariant>(variants.size)
        var skippedUntagged = 0

        for (v in variants) {
            if (!isBasicValid(v)) continue

            // Source / local library participation.
            if (v.isLocal) {
                if (!policy.includeLocalLibrary) continue
            } else {
                if (policy.offlineOnlyOnDevice && v.availability != EditionAvailability.ON_DEVICE) continue
                if (v.sourceId in policy.globallyHiddenSourceIds) continue
                if (policy.enabledSourceIds.isNotEmpty() && v.sourceId !in policy.enabledSourceIds) continue
                if (policy.allowedSourceIds != null && v.sourceId !in policy.allowedSourceIds) continue
            }

            // Format filter.
            if (policy.formatFilter != null && !v.content.equals(policy.formatFilter, ignoreCase = true)) {
                continue
            }

            // Language filter (when explicit languages are set, unknown/blank language is excluded until confirmed).
            if (normalizedLangs.isNotEmpty() && !v.isLocal) {
                val vLang = v.language?.trim()?.lowercase(Locale.ROOT).orEmpty()
                if (vLang.isEmpty() || !matchesAnyLanguage(vLang, normalizedLangs)) continue
            }

            // Content restrictions (SAFE / hide 18+ in feed).
            if (v.workIdentity in nsfwWorkIdentities || isBlockedByContentPreference(v, policy)) {
                continue
            }

            // Hidden works.
            if (v.workIdentity in policy.hiddenWorkIdentities) continue

            // Excluded tags across any variant of this work.
            if (v.workIdentity in excludedTagWorkIdentities) continue

            // Already read/started/rated/dropped/saved (except unread library shelf candidates).
            if (v.workIdentity in policy.knownReadOrSavedIdentities &&
                v.workIdentity !in policy.unreadLibraryIdentities
            ) {
                continue
            }

            // Volume order guard (only when structured seriesKey + volumeNumber are present).
            if (v.seriesKey != null && v.volumeNumber != null) {
                val earliest = policy.earliestUnreadVolumeBySeries[v.seriesKey]
                if (earliest != null && v.volumeNumber > earliest) {
                    continue
                }
            }

            // Strict-mode untagged gating: require at least one meaningful genre/tag from card, book metadata,
            // or confirmed genre-section provenance.
            if (policy.isStrictContentOrExclusionMode &&
                v.meaningfulGenres.isEmpty() &&
                v.fromSearchFilterTag.isNullOrBlank()
            ) {
                skippedUntagged++
                continue
            }

            accepted.add(v)
        }

        return EligibilityResult(
            eligibleVariants = accepted,
            skippedUntaggedCount = skippedUntagged,
        )
    }

    /** Filters already-grouped candidates (e.g. when checking cached snapshots before render). */
    fun isCandidateStillEligible(
        candidate: RecommendationCandidate,
        policy: EligibilityPolicy,
    ): Boolean {
        val result = filterVariants(candidate.variants, policy)
        return result.eligibleVariants.isNotEmpty()
    }

    fun isAdultTag(rawTag: String): Boolean {
        val norm = GenreMatcher.normalize(rawTag)
        return norm in ADULT_TAG_TOKENS
    }

    private fun isBasicValid(v: EditionVariant): Boolean {
        if (v.isNavigation) return false
        if (!v.hasValidAccess) return false
        if (v.title.isBlank()) return false
        if (!v.isLocal && v.url.isBlank()) return false
        if (v.workIdentity.isBlank()) return false
        return true
    }

    private fun isAdultVariant(v: EditionVariant): Boolean {
        if (v.isNsfw) return true
        return v.genres.any { isAdultTag(it) }
    }

    private fun isBlockedByContentPreference(v: EditionVariant, policy: EligibilityPolicy): Boolean {
        if (!isAdultVariant(v)) return false
        return policy.contentPreference == ContentPreference.SAFE || policy.hideNsfwInFeed
    }

    private fun buildExcludedAliasSet(excludedTags: Set<String>): Set<String> {
        if (excludedTags.isEmpty()) return emptySet()
        return buildSet {
            for (tag in excludedTags) {
                val clean = GenreMatcher.tagName(tag)
                add(GenreMatcher.normalize(clean))
                addAll(GenreMatcher.aliasesFor(clean))
            }
        }
    }

    private fun hasAnyExcludedTag(v: EditionVariant, excludedAliases: Set<String>): Boolean {
        if (v.genres.isEmpty() && v.fromSearchFilterTag.isNullOrBlank()) return false
        for (raw in v.genres) {
            val fullNorm = GenreMatcher.normalize(raw)
            if (fullNorm.isNotEmpty() && fullNorm in excludedAliases) return true
            for (part in GenreMatcher.splitRawTag(raw)) {
                val norm = GenreMatcher.normalize(part)
                if (norm.isNotEmpty() && norm in excludedAliases) return true
                val canonical = GenreMatcher.findGenre(part)?.key
                if (canonical != null && canonical in excludedAliases) return true
            }
        }
        v.fromSearchFilterTag?.let { weak ->
            val norm = GenreMatcher.normalize(weak)
            if (norm.isNotEmpty() && norm in excludedAliases) return true
            val canonical = GenreMatcher.findGenre(weak)?.key
            if (canonical != null && canonical in excludedAliases) return true
        }
        return false
    }

    internal fun normalizeLanguageCode(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT)
        if (cleaned.isEmpty()) return ""
        val primary = cleaned.substringBefore('-').substringBefore('_')
        return LANGUAGE_ALIASES[cleaned] ?: LANGUAGE_ALIASES[primary] ?: primary
    }

    private fun matchesAnyLanguage(lang: String, allowed: Set<String>): Boolean {
        val norm = normalizeLanguageCode(lang)
        if (norm.isEmpty() || norm == "all" || norm == "multi" || norm == "*") return false
        return allowed.any { a -> norm == a || lang.startsWith("$a-") }
    }

    private val LANGUAGE_ALIASES = mapOf(
        "eng" to "en", "english" to "en",
        "rus" to "ru", "russian" to "ru", "русский" to "ru",
        "ger" to "de", "deu" to "de", "german" to "de", "deutsch" to "de",
        "fre" to "fr", "fra" to "fr", "french" to "fr", "français" to "fr",
        "spa" to "es", "spanish" to "es", "español" to "es",
        "ita" to "it", "italian" to "it", "italiano" to "it",
        "por" to "pt", "portuguese" to "pt", "português" to "pt",
        "jpn" to "ja", "japanese" to "ja", "日本語" to "ja",
        "kor" to "ko", "korean" to "ko", "한국어" to "ko",
        "zho" to "zh", "chi" to "zh", "chinese" to "zh", "中文" to "zh",
        "pol" to "pl", "polish" to "pl",
        "ukr" to "uk", "ukrainian" to "uk",
        "tur" to "tr", "turkish" to "tr",
        "ara" to "ar", "arabic" to "ar",
        "nld" to "nl", "dut" to "nl", "dutch" to "nl",
    )
}
