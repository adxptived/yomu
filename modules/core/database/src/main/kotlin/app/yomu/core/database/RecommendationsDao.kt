package app.yomu.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Projection of a local book joined with its work_ratings row (if any) for recommendations. */
data class RecBookProjection(
    val id: Long,
    val title: String,
    val authorsText: String,
    val seriesName: String?,
    val seriesIndex: Float?,
    val language: String?,
    val description: String?,
    val format: String,
    val uri: String,
    val fileHash: String?,
    val coverPath: String?,
    val status: String,
    val isManga: Boolean,
    val addedAt: Long,
    val lastReadAt: Long?,
    val progress: Float,
    val favorite: Boolean,
    val rating: Int,
    val metaUpdatedAt: Long,
    val score100: Int?,
    val tierId: Long?,
    val ratingUpdatedAt: Long?,
)

/** Projection of a catalog item joined with its work_ratings row (if any). */
data class RecCatalogItemProjection(
    val id: Long,
    val sourceId: Long,
    val url: String,
    val title: String,
    val author: String?,
    val description: String?,
    val genres: String,
    val coverUrl: String?,
    val type: String,
    val favorite: Boolean,
    val addedAt: Long,
    val lastUpdateAt: Long,
    val score100: Int?,
    val tierId: Long?,
    val ratingUpdatedAt: Long?,
)

/** Book tag name pair for batch tag loading. */
data class RecBookTagRow(
    val bookId: Long,
    val tagName: String,
)

/** Visible reading session projection (strictly hidden = 0). */
data class RecVisibleSessionRow(
    val id: Long,
    val bookId: Long?,
    val catalogItemId: Long?,
    val startedAt: Long,
    val durationMs: Long,
    val pages: Int,
    val chars: Long,
)

@Dao
interface RecommendationsDao {
    // --- Profile state ---
    @Query("SELECT * FROM rec_profile_state WHERE id = 1")
    fun observeProfileState(): Flow<RecProfileStateEntity?>

    @Query("SELECT * FROM rec_profile_state WHERE id = 1")
    suspend fun getProfileState(): RecProfileStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfileState(state: RecProfileStateEntity)

    // --- Tag preferences ---
    @Query("SELECT * FROM rec_tag_preferences ORDER BY updatedAt DESC")
    fun observeTagPreferences(): Flow<List<RecTagPreferenceEntity>>

    @Query("SELECT * FROM rec_tag_preferences")
    suspend fun getTagPreferences(): List<RecTagPreferenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTagPreference(pref: RecTagPreferenceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTagPreferences(prefs: List<RecTagPreferenceEntity>)

    @Query("DELETE FROM rec_tag_preferences WHERE tagKey = :tagKey")
    suspend fun deleteTagPreference(tagKey: String)

    @Query("DELETE FROM rec_tag_preferences")
    suspend fun clearTagPreferences()

    // --- Tier weights ---
    @Query("SELECT * FROM rec_tier_weights")
    fun observeTierWeights(): Flow<List<RecTierWeightEntity>>

    @Query("SELECT * FROM rec_tier_weights")
    suspend fun getTierWeights(): List<RecTierWeightEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTierWeight(entity: RecTierWeightEntity)

    @Query("DELETE FROM rec_tier_weights WHERE tierId = :tierId")
    suspend fun deleteTierWeight(tierId: Long)

    @Query("DELETE FROM rec_tier_weights")
    suspend fun clearTierWeights()

    // --- Hidden works ---
    @Query("SELECT * FROM rec_hidden_works ORDER BY hiddenAtMs DESC")
    fun observeHiddenWorks(): Flow<List<RecHiddenWorkEntity>>

    @Query("SELECT * FROM rec_hidden_works")
    suspend fun getHiddenWorks(): List<RecHiddenWorkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHiddenWork(entity: RecHiddenWorkEntity)

    @Query("DELETE FROM rec_hidden_works WHERE workIdentity = :workIdentity")
    suspend fun deleteHiddenWork(workIdentity: String)

    @Query("DELETE FROM rec_hidden_works")
    suspend fun clearHiddenWorks()

    // --- Anchors ("More like this") ---
    @Query("SELECT * FROM rec_anchors ORDER BY createdAtMs DESC")
    fun observeAnchors(): Flow<List<RecAnchorEntity>>

    @Query("SELECT * FROM rec_anchors")
    suspend fun getAnchors(): List<RecAnchorEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnchor(entity: RecAnchorEntity)

    @Query("DELETE FROM rec_anchors WHERE workIdentity = :workIdentity")
    suspend fun deleteAnchor(workIdentity: String)

    @Query("DELETE FROM rec_anchors")
    suspend fun clearAnchors()

    // --- Excluded from analysis ("Don't count this book") ---
    @Query("SELECT * FROM rec_excluded_works ORDER BY excludedAtMs DESC")
    fun observeExcludedWorks(): Flow<List<RecExcludedWorkEntity>>

    @Query("SELECT * FROM rec_excluded_works")
    suspend fun getExcludedWorks(): List<RecExcludedWorkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExcludedWork(entity: RecExcludedWorkEntity)

    @Query("DELETE FROM rec_excluded_works WHERE workIdentity = :workIdentity")
    suspend fun deleteExcludedWork(workIdentity: String)

    @Query("DELETE FROM rec_excluded_works")
    suspend fun clearExcludedWorks()

    // --- Source selection ---
    @Query("SELECT sourceId FROM rec_source_selection")
    fun observeSelectedSourceIds(): Flow<List<Long>>

    @Query("SELECT sourceId FROM rec_source_selection")
    suspend fun getSelectedSourceIds(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSelectedSources(items: List<RecSourceSelectionEntity>)

    @Query("DELETE FROM rec_source_selection")
    suspend fun clearSelectedSources()

    @Query("DELETE FROM rec_source_selection WHERE sourceId = :sourceId")
    suspend fun deleteSelectedSource(sourceId: Long)

    // --- Manual editions ---
    @Query("SELECT * FROM rec_manual_editions")
    suspend fun getManualEditions(): List<RecManualEditionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertManualEdition(entity: RecManualEditionEntity)

    @Query("DELETE FROM rec_manual_editions")
    suspend fun clearManualEditions()

    // --- Disabled intervals ---
    @Query("SELECT * FROM rec_disabled_intervals ORDER BY startMs ASC")
    suspend fun getDisabledIntervals(): List<RecDisabledIntervalEntity>

    @Query("SELECT * FROM rec_disabled_intervals WHERE kind = :kind AND endMs IS NULL ORDER BY startMs DESC LIMIT 1")
    suspend fun getOpenDisabledInterval(kind: String): RecDisabledIntervalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDisabledInterval(entity: RecDisabledIntervalEntity): Long

    @Query("UPDATE rec_disabled_intervals SET endMs = :endMs WHERE id = :id")
    suspend fun closeDisabledInterval(id: Long, endMs: Long)

    @Query("DELETE FROM rec_disabled_intervals WHERE endMs IS NOT NULL AND endMs < :cutoffMs")
    suspend fun pruneOldDisabledIntervals(cutoffMs: Long)

    // --- Signal snapshots (for reset boundaries) ---
    @Query("SELECT * FROM rec_signal_snapshots")
    suspend fun getSignalSnapshots(): List<RecSignalSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSignalSnapshots(items: List<RecSignalSnapshotEntity>)

    @Query("DELETE FROM rec_signal_snapshots")
    suspend fun clearSignalSnapshots()

    // --- Impressions ---
    @Query("SELECT * FROM rec_impressions WHERE lastShownAtMs >= :sinceMs")
    suspend fun getImpressionsSince(sinceMs: Long): List<RecImpressionEntity>

    @Query("SELECT * FROM rec_impressions WHERE workIdentity = :workIdentity")
    suspend fun getImpression(workIdentity: String): RecImpressionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImpression(entity: RecImpressionEntity)

    @Query("DELETE FROM rec_impressions")
    suspend fun clearImpressions()

    @Query("DELETE FROM rec_impressions WHERE lastShownAtMs < :cutoffMs")
    suspend fun pruneImpressions(cutoffMs: Long)

    // --- Candidate pool ---
    @Query("SELECT COUNT(*) FROM rec_candidate_pool")
    fun observeCandidatePoolCount(): Flow<Int>

    @Query("SELECT * FROM rec_candidate_pool ORDER BY fetchedAtMs DESC")
    suspend fun getAllCandidates(): List<RecCandidatePoolEntity>

    @Query("SELECT * FROM rec_candidate_pool WHERE workIdentity IN (:workIdentities)")
    suspend fun getCandidatesByIdentities(workIdentities: List<String>): List<RecCandidatePoolEntity>

    @Query("SELECT * FROM rec_candidate_pool WHERE variantKey IN (:variantKeys)")
    suspend fun getCandidatesByVariantKeys(variantKeys: List<String>): List<RecCandidatePoolEntity>

    @Query("SELECT DISTINCT genresJson FROM rec_candidate_pool WHERE genresJson != '[]' AND genresJson != ''")
    suspend fun getAllCandidateGenresJson(): List<String>

    @Query("SELECT DISTINCT genres FROM catalog_items WHERE genres != ''")
    suspend fun getAllCatalogItemGenres(): List<String>

    @Query("SELECT DISTINCT sourceId FROM rec_candidate_pool")
    suspend fun getCoveredSourceIds(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCandidates(items: List<RecCandidatePoolEntity>)

    @Query("DELETE FROM rec_candidate_pool WHERE sourceId = :sourceId")
    suspend fun deleteCandidatesBySource(sourceId: Long)

    @Query("DELETE FROM rec_candidate_pool WHERE origin = 'SEARCH'")
    suspend fun deleteSearchOriginCandidates()

    @Query("DELETE FROM rec_candidate_pool WHERE fetchedAtMs < :cutoffMs")
    suspend fun deleteExpiredCandidates(cutoffMs: Long)

    @Query(
        "DELETE FROM rec_candidate_pool WHERE variantKey NOT IN (" +
            "SELECT variantKey FROM rec_candidate_pool ORDER BY fetchedAtMs DESC LIMIT :maxEntries)",
    )
    suspend fun trimCandidatePool(maxEntries: Int)

    @Query("DELETE FROM rec_candidate_pool")
    suspend fun clearCandidatePool()

    // --- Semantic vectors ---
    @Query("SELECT * FROM rec_semantic_vectors WHERE modelVersion = :modelVersion AND textHash IN (:hashes)")
    suspend fun getSemanticVectors(modelVersion: String, hashes: List<String>): List<RecSemanticVectorEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSemanticVector(entity: RecSemanticVectorEntity)

    @Query("UPDATE rec_semantic_vectors SET lastUsedAtMs = :nowMs WHERE textHash = :textHash")
    suspend fun touchSemanticVector(textHash: String, nowMs: Long)

    @Query("SELECT COALESCE(SUM(byteSize), 0) FROM rec_semantic_vectors")
    suspend fun totalSemanticVectorBytes(): Long

    @Query(
        "DELETE FROM rec_semantic_vectors WHERE textHash IN (" +
            "SELECT textHash FROM rec_semantic_vectors ORDER BY lastUsedAtMs ASC LIMIT :limit)",
    )
    suspend fun deleteOldestSemanticVectors(limit: Int)

    @Query("DELETE FROM rec_semantic_vectors")
    suspend fun clearSemanticVectors()

    // --- Read-only projections from core tables (strictly hidden = 0 and orphan-safe joins) ---
    @Query(
        "SELECT id, bookId, catalogItemId, startedAt, durationMs, pages, chars " +
            "FROM reading_sessions WHERE hidden = 0 AND startedAt >= :sinceMs",
    )
    suspend fun getVisibleSessionsSince(sinceMs: Long): List<RecVisibleSessionRow>

    @Query(
        "SELECT b.id, b.title, b.authorsText, b.seriesName, b.seriesIndex, b.language, b.description, " +
            "b.format, b.uri, b.fileHash, b.coverPath, b.status, b.isManga, b.addedAt, b.lastReadAt, " +
            "b.progress, b.favorite, b.rating, b.metaUpdatedAt, wr.score100, wr.tierId, wr.updatedAt AS ratingUpdatedAt " +
            "FROM books b LEFT JOIN work_ratings wr ON wr.bookId = b.id",
    )
    suspend fun getBooksWithRatings(): List<RecBookProjection>

    @Query(
        "SELECT bt.bookId, t.name AS tagName FROM book_tags bt INNER JOIN tags t ON t.id = bt.tagId",
    )
    suspend fun getAllBookTags(): List<RecBookTagRow>

    @Query(
        "SELECT c.id, c.sourceId, c.url, c.title, c.author, c.description, c.genres, c.coverUrl, " +
            "c.type, c.favorite, c.addedAt, c.lastUpdateAt, wr.score100, wr.tierId, wr.updatedAt AS ratingUpdatedAt " +
            "FROM catalog_items c LEFT JOIN work_ratings wr ON wr.catalogItemId = c.id " +
            "WHERE c.favorite = 1 OR wr.workKey IS NOT NULL OR c.id IN (" +
            "SELECT DISTINCT catalogItemId FROM reading_sessions WHERE hidden = 0 AND catalogItemId IS NOT NULL" +
            ") OR c.id IN (SELECT DISTINCT itemId FROM chapters WHERE read = 1)",
    )
    suspend fun getRelevantCatalogItemsWithRatings(): List<RecCatalogItemProjection>

    @Query("SELECT * FROM rating_tiers ORDER BY position ASC")
    suspend fun getAllRatingTiers(): List<RatingTierEntity>

    @Query("SELECT DISTINCT itemId FROM chapters WHERE read = 1")
    suspend fun getCatalogItemIdsWithReadChapters(): List<Long>
}
