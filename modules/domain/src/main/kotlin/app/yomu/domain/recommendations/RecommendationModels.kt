package app.yomu.domain.recommendations

import app.yomu.domain.catalog.TitleMatcher
import kotlinx.serialization.Serializable
import java.util.Locale

/** Stable cross-backup work identity (never raw auto-increment Room IDs). */
object WorkIdentityResolver {
    private const val PREFIX_CATALOG = "catalog:"
    private const val PREFIX_LOCAL_HASH = "local:hash:"
    private const val PREFIX_LOCAL_URI = "local:uri:"

    fun forCatalog(sourceId: Long, url: String): String =
        "$PREFIX_CATALOG$sourceId:${url.trim()}"

    fun forLocal(fileHash: String?, uri: String): String {
        val hash = fileHash?.trim().orEmpty()
        return if (hash.isNotEmpty()) {
            "$PREFIX_LOCAL_HASH$hash"
        } else {
            "$PREFIX_LOCAL_URI${uri.trim()}"
        }
    }

    fun variantKey(sourceId: Long, url: String, localBookId: Long? = null): String =
        if (localBookId != null && sourceId <= 0L) "local:$localBookId:$url" else "$sourceId:${url.trim()}"

    fun normalizeAuthor(author: String?): String {
        val raw = author?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        return TitleMatcher.normalize(raw)
    }

    fun normalizeTitle(title: String): String = TitleMatcher.normalize(title)

    fun normalizeTagKey(raw: String): String = raw.trim().lowercase(Locale.ROOT)
}

enum class TagPreferenceState { NEUTRAL, LIKED, EXCLUDED }

@Serializable
data class TagPreference(
    val tagKey: String,
    val state: TagPreferenceState,
    val isCanonicalGenre: Boolean = true,
    val sourceScopeId: Long? = null,
    val updatedAt: Long = 0L,
)

enum class TierInfluence(val weight: Double, val ignored: Boolean = false) {
    STRONGLY_LIKE(1.0),
    LIKE(0.7),
    SLIGHTLY_LIKE(0.3),
    NEUTRAL(0.0),
    DISLIKE(-0.6),
    IGNORE(0.0, ignored = true),
}

@Serializable
data class TierWeightConfig(
    val tierId: Long,
    val influence: TierInfluence,
)

enum class RecommendationResetMode {
    /** Removes only manual liked/excluded genre/tag choices. */
    CLEAR_GENRES,

    /** Keeps manual genres, exclusions, and hidden works; clears learned inferences, impressions, anchors, and sets reset boundary. */
    RETRAIN,

    /** Clears manual genres, exclusions, hidden works, tier overrides, and applies the same reset boundary. */
    RESET_ALL,
}

@Serializable
data class DisabledInterval(
    val startMs: Long,
    val endMs: Long? = null,
) {
    fun overlaps(sessionStartMs: Long, sessionEndMs: Long): Boolean {
        val intervalEnd = endMs ?: Long.MAX_VALUE
        return sessionStartMs < intervalEnd && sessionEndMs > startMs
    }
}

enum class EditionAvailability(val priority: Int) {
    ON_DEVICE(5),
    DIRECT_OR_CHAPTERS(4),
    NEEDS_CHECK(3),
    AUTH_REQUIRED(2),
    DESCRIPTION_ONLY(1),
}

@Serializable
data class ExternalLinkId(
    val provider: String,
    val remoteId: String,
)

data class EditionVariant(
    val variantKey: String,
    val workIdentity: String,
    val sourceId: Long,
    val sourceName: String,
    val url: String,
    val title: String,
    val author: String? = null,
    val language: String? = null,
    /** SourceContent name: MANGA, NOVEL, BOOK, AUDIO. */
    val content: String = "MANGA",
    val coverUrl: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val isNsfw: Boolean = false,
    val isPinnedSource: Boolean = false,
    val availability: EditionAvailability = EditionAvailability.NEEDS_CHECK,
    val isLocal: Boolean = false,
    val localBookId: Long? = null,
    val catalogItemId: Long? = null,
    val downloadedChapters: Int = 0,
    val totalChapters: Int = 0,
    val seriesKey: String? = null,
    val volumeNumber: Float? = null,
    val externalIds: List<ExternalLinkId> = emptyList(),
    val fetchedAtMs: Long = 0L,
    val contextId: String = "",
    /** Weak provenance when discovered via a genre filter without card tags. */
    val fromSearchFilterTag: String? = null,
    val isNavigation: Boolean = false,
    val hasValidAccess: Boolean = true,
) {
    val meaningfulGenres: List<String>
        get() = genres
            .flatMap { app.yomu.domain.catalog.GenreMatcher.splitRawTag(it) }
            .distinctBy { TasteProfileBuilder.canonicalizeTag(it).ifEmpty { it.lowercase(Locale.ROOT) } }
            .sortedBy { if (app.yomu.domain.catalog.GenreMatcher.findGenre(it) != null) 0 else 1 }

    companion object {
        private val NON_MEANINGFUL_GENRE_TOKENS = app.yomu.domain.catalog.GenreMatcher.NON_MEANINGFUL_TAGS
    }
}

/** Combined source/catalog tag option surfaced in Recommendation tag pickers. */
data class RecommendationTagOption(
    val canonicalKey: String,
    val displayLabel: String,
    val sourceCount: Int,
    val isCanonicalGenre: Boolean,
    val isAdult: Boolean = false,
)

data class RecommendationCandidate(
    val workIdentity: String,
    val primaryVariant: EditionVariant,
    val variants: List<EditionVariant>,
    val mergedGenres: List<String>,
    val title: String,
    val author: String?,
    val description: String?,
    val content: String,
    val isLibraryUnread: Boolean = false,
    val seriesKey: String? = null,
    val volumeNumber: Float? = null,
)

enum class RecommendationReasonKind {
    MANUAL_GENRE,
    TIER_MATCH,
    RATING_MATCH,
    ANCHOR_SIMILAR,
    SHARED_AUTHOR,
    HISTORY_MATCH,
    SEMANTIC_DESCRIPTION,
    GENRE_SECTION_WEAK,
    DISCOVERY_BRIDGE,
    LIBRARY_UNREAD,
    NEUTRAL_FRESH,
}

data class RecommendationReason(
    val kind: RecommendationReasonKind,
    val labelKey: String,
    val detail: String? = null,
    val weight: Double = 0.0,
    val referenceWorkIdentity: String? = null,
)

enum class RecommendationBucket {
    STRONG,
    ADJACENT,
    DISCOVERY,
    LIBRARY_UNREAD,
    NEUTRAL,
}

data class RecommendationItem(
    val workIdentity: String,
    val primaryVariant: EditionVariant,
    val variants: List<EditionVariant>,
    val score: Double,
    val baseScore: Double,
    val semanticScore: Double? = null,
    val bucket: RecommendationBucket,
    val reasons: List<RecommendationReason>,
    val isBookmarked: Boolean = false,
    val isAnchored: Boolean = false,
    val isOfflineUnavailable: Boolean = false,
    val mergedGenres: List<String> = primaryVariant.meaningfulGenres,
)

enum class RecommendationShelfKind {
    FOR_YOUR_INTERESTS,
    SIMILAR_TO_WORK,
    GENRE_COMBO,
    TRY_SOMETHING_NEW,
    ALREADY_IN_LIBRARY,
}

data class RecommendationShelf(
    val id: String,
    val kind: RecommendationShelfKind,
    val titleKey: String,
    val titleArg: String? = null,
    val items: List<RecommendationItem>,
)

data class RecommendationFeedSnapshot(
    val generation: Long,
    val dayKey: String,
    val hero: RecommendationItem?,
    val heroAlternatives: List<RecommendationItem>,
    val primaryItems: List<RecommendationItem>,
    val shelves: List<RecommendationShelf>,
    val streamQueue: List<RecommendationItem>,
    val skippedUntaggedCount: Int,
    val coveredSourceIds: Set<Long>,
    val isColdStart: Boolean,
    val hasProfileSignals: Boolean,
    val hasHistoryOnly: Boolean,
)

enum class TasteSignalSource {
    EXPLICIT_RATING,
    TIER,
    ANCHOR,
    FAVORITE_LOCAL,
    READING_HISTORY,
    AUDIO_HISTORY,
    LIBRARY_PLAN,
}

data class TasteConflict(
    val workIdentity: String,
    val title: String,
    val ratingScore100: Int,
    val tierName: String,
    val ratingContribution: Double,
    val tierContribution: Double,
)

data class TasteWorkContribution(
    val workIdentity: String,
    val title: String,
    val author: String?,
    val genres: List<String>,
    val content: String?,
    val weight: Double,
    val sources: Set<TasteSignalSource>,
    val tierName: String? = null,
    val description: String? = null,
    val isExcludedFromAnalysis: Boolean = false,
)

data class TasteProfile(
    val generation: Long,
    val likedTags: Set<String>,
    val excludedTags: Set<String>,
    val genreWeights: Map<String, Double>,
    val tagPairWeights: Map<Pair<String, String>, Double>,
    val authorWeights: Map<String, Double>,
    val formatWeights: Map<String, Double>,
    val positiveExamples: List<TasteWorkContribution>,
    val negativeExamples: List<TasteWorkContribution>,
    val recentGenreWeights: Map<String, Double>,
    val recentAuthorWeights: Map<String, Double>,
    val conflicts: List<TasteConflict>,
    val anchoredWorks: Set<String>,
    val hasExplicitSignals: Boolean,
    val hasHistorySignals: Boolean,
) {
    val isEmpty: Boolean
        get() = likedTags.isEmpty() && positiveExamples.isEmpty() && !hasExplicitSignals && !hasHistorySignals
}

/** Pure JVM input for building a [TasteProfile] without Android/Room dependencies. */
data class ProfileInputWork(
    val workIdentity: String,
    val title: String,
    val author: String?,
    val genres: List<String>,
    val content: String?,
    val description: String? = null,
    val score100: Int = 0,
    val legacyStars5: Int = 0,
    val tierId: Long? = null,
    val isLocalFavorite: Boolean = false,
    val isOnlineSaved: Boolean = false,
    val isCompleted: Boolean = false,
    val isDropped: Boolean = false,
    val isPlanToRead: Boolean = false,
    val isStarted: Boolean = false,
    val isAudio: Boolean = false,
    val updatedAtMs: Long = 0L,
)

data class ProfileInputSession(
    val sessionId: Long,
    val workIdentity: String,
    val startedAtMs: Long,
    val durationMs: Long,
    val pages: Int,
    val chars: Long,
    val isAudio: Boolean,
    val isKnownFormat: Boolean = true,
)

data class ProfileInputTier(
    val id: Long,
    val name: String,
    val position: Int,
)

@Serializable
data class SignalSnapshotRecord(
    val workIdentity: String,
    val score100: Int,
    val tierId: Long?,
    val isLocalFavorite: Boolean,
)

data class ExpandSearchTarget(
    val sourceId: Long,
    val sourceName: String,
    val groupKey: String,
    val lang: String,
    val filterLabel: String,
    val filterKey: String,
    val pinned: Boolean,
)

data class ExpandSearchPlan(
    val genreKey: String,
    val genreDisplayRu: String,
    val genreDisplayEn: String,
    val targets: List<ExpandSearchTarget>,
)

enum class SemanticModelStatus {
    NOT_DOWNLOADED,
    DOWNLOADING,
    READY,
    ERROR,
    INCOMPATIBLE,
}

data class SemanticModelInfo(
    val status: SemanticModelStatus = SemanticModelStatus.NOT_DOWNLOADED,
    val version: String? = null,
    val sizeBytes: Long = 0L,
    val languages: List<String> = listOf("ru", "en"),
    val downloadProgress: Float = 0f,
    val errorMessage: String? = null,
)

data class SourcePickerEntry(
    val sourceId: Long,
    val groupKey: String,
    val name: String,
    val lang: String,
    val content: String,
    val pinned: Boolean,
    val supportsGenreSearch: Boolean,
    val hasCachedCards: Boolean,
    val isLocalLibrary: Boolean = false,
)

data class HiddenWorkRecord(
    val workIdentity: String,
    val title: String,
    val sourceName: String?,
    val hiddenAtMs: Long,
)

data class ExcludedWorkRecord(
    val workIdentity: String,
    val title: String,
    val excludedAtMs: Long,
)
