package app.yomu.domain.recommendations

import kotlinx.coroutines.flow.Flow

/**
 * Pluggable local description embedder (Stage 4).
 * Default implementation is [NoOpDescriptionEmbedder] so Stages 1-3 never pull heavy ML runtimes.
 */
interface DescriptionEmbedder {
    val modelVersion: String?
    val isAvailable: Boolean
    fun observeModelInfo(): Flow<SemanticModelInfo>
    suspend fun embed(text: String, language: String?): FloatArray?
    suspend fun downloadModel(): Result<Unit>
    suspend fun cancelDownload()
    suspend fun deleteModel()
}

object NoOpDescriptionEmbedder : DescriptionEmbedder {
    override val modelVersion: String? = null
    override val isAvailable: Boolean = false
    override fun observeModelInfo(): Flow<SemanticModelInfo> =
        kotlinx.coroutines.flow.flowOf(SemanticModelInfo(status = SemanticModelStatus.NOT_DOWNLOADED))
    override suspend fun embed(text: String, language: String?): FloatArray? = null
    override suspend fun downloadModel(): Result<Unit> = Result.failure(UnsupportedOperationException("Model pack not configured"))
    override suspend fun cancelDownload() = Unit
    override suspend fun deleteModel() = Unit
}

data class RecommendationProfileSummary(
    val generation: Long = 0L,
    val onboardingCompleted: Boolean = false,
    val bannerDismissed: Boolean = false,
    val resetBoundaryMs: Long = 0L,
    val likedCount: Int = 0,
    val excludedCount: Int = 0,
    val hiddenWorksCount: Int = 0,
    val excludedWorksCount: Int = 0,
    val anchoredWorksCount: Int = 0,
    val manualSourceSelectionActive: Boolean = false,
    val selectedSourceIds: Set<Long> = emptySet(),
    val includeLocalLibrary: Boolean = true,
)

data class ExpandSearchOutcome(
    val genreKey: String,
    val addedCount: Int,
    val succeededSources: List<String>,
    val failedSources: Map<String, String>,
    val briefCandidateIdentities: List<String>,
)

data class EnrichDetailsOutcome(
    val enrichedCount: Int,
    val failedCount: Int,
)

/**
 * Single source of truth for the Recommendations system.
 * All mutable profile state lives inside Room transactions (`YomuDatabase`).
 */
interface RecommendationsRepository {
    fun observeProfileSummary(): Flow<RecommendationProfileSummary>
    fun observeTagPreferences(): Flow<List<TagPreference>>
    fun observeHiddenWorks(): Flow<List<HiddenWorkRecord>>
    fun observeExcludedWorks(): Flow<List<ExcludedWorkRecord>>
    fun observeTierOverrides(): Flow<Map<Long, TierInfluence>>
    fun observeCandidatePoolCount(): Flow<Int>

    suspend fun loadTasteProfile(nowMs: Long = System.currentTimeMillis()): TasteProfile
    suspend fun buildFeedSnapshot(
        formatFilter: String? = null,
        genreFilter: String? = null,
        offlineMode: Boolean = false,
        onlyOnDevice: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): RecommendationFeedSnapshot

    suspend fun getSourcePickerEntries(): List<SourcePickerEntry>
    suspend fun getAvailableSourceTags(russian: Boolean = false): List<RecommendationTagOption>
    suspend fun saveSourceSelection(
        selectedSourceIds: Set<Long>,
        includeLocalLibrary: Boolean,
        allAvailableSelected: Boolean,
    )

    suspend fun saveTagPreferences(preferences: List<TagPreference>)
    suspend fun setTagPreference(tagKey: String, state: TagPreferenceState, isCanonicalGenre: Boolean = true)
    suspend fun hideWork(workIdentity: String, title: String, sourceName: String?)
    suspend fun unhideWork(workIdentity: String, restoreAnchor: Boolean = false)
    suspend fun setAnchor(workIdentity: String, anchored: Boolean)
    suspend fun excludeWorkFromAnalysis(workIdentity: String, title: String)
    suspend fun restoreWorkToAnalysis(workIdentity: String)
    /** A null influence restores the automatic weight for this tier only. */
    suspend fun setTierInfluence(tierId: Long, influence: TierInfluence?)
    suspend fun selectManualEdition(workIdentity: String, variantKey: String)
    suspend fun recordImpression(workIdentity: String, nowMs: Long = System.currentTimeMillis())
    suspend fun markOnboardingCompleted()
    suspend fun dismissProfileHintBanner()
    suspend fun reset(mode: RecommendationResetMode)
    suspend fun restorePreResetData()

    /** Called when global recommendations or history toggles change, to record disabled intervals. */
    suspend fun onRecommendationsEnabledChanged(enabled: Boolean, nowMs: Long = System.currentTimeMillis())
    suspend fun onUseHistoryChanged(useHistory: Boolean, nowMs: Long = System.currentTimeMillis())

    /** Invalidate cached pool items & vectors for a removed/logged-out source or cleared search history. */
    suspend fun invalidateSource(sourceId: Long)
    suspend fun invalidateSearchOriginCandidates()

    /** Plans "Find more by genre" without hitting the network. */
    suspend fun planExpandSearch(genreKey: String?, formatFilter: String? = null): ExpandSearchPlan?

    /** Executes confirmed "Find more by genre" (max 3 targets, 1 page each, 2 concurrent, 12s timeout). */
    suspend fun executeExpandSearch(plan: ExpandSearchPlan): ExpandSearchOutcome

    /** Pull-to-refresh soft rotation: loads up to 3 uncached selected groups beyond HUB_MAX_SECTIONS. */
    suspend fun softRotateUncachedSources(formatFilter: String? = null): Int

    /** Enriches up to 6 brief candidates via getDetails (max 2 per source, 1 concurrent per source). */
    suspend fun enrichBriefCandidates(workIdentities: List<String>): EnrichDetailsOutcome
}
