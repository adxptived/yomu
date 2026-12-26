package app.yomu.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Single-row metadata and generation counter for the local recommendations profile (schema 26). */
@Entity(tableName = "rec_profile_state")
data class RecProfileStateEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(defaultValue = "0") val generation: Long = 0L,
    @ColumnInfo(defaultValue = "0") val onboardingCompleted: Boolean = false,
    @ColumnInfo(defaultValue = "0") val bannerDismissed: Boolean = false,
    @ColumnInfo(defaultValue = "0") val resetBoundaryMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val manualSourceSelection: Boolean = false,
    @ColumnInfo(defaultValue = "1") val includeLocalLibrary: Boolean = true,
)

/** Manual liked (+) or excluded (-) genre/tag preferences (schema 26). */
@Entity(tableName = "rec_tag_preferences")
data class RecTagPreferenceEntity(
    @PrimaryKey val tagKey: String,
    /** LIKED or EXCLUDED. */
    val state: String,
    @ColumnInfo(defaultValue = "1") val isCanonicalGenre: Boolean = true,
    val sourceScopeId: Long? = null,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
)

/** User override for how a specific rating tier influences recommendations (schema 26). */
@Entity(tableName = "rec_tier_weights")
data class RecTierWeightEntity(
    @PrimaryKey val tierId: Long,
    /** TierInfluence enum name. */
    val influence: String,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
)

/** Works hidden via "Not interested" — suppressed from all recommendation shelves & Stream (schema 26). */
@Entity(tableName = "rec_hidden_works")
data class RecHiddenWorkEntity(
    @PrimaryKey val workIdentity: String,
    val title: String,
    val sourceName: String? = null,
    val hiddenAtMs: Long,
)

/** Works pinned as "More like this" anchors (+1.0 override until removed) (schema 26). */
@Entity(tableName = "rec_anchors")
data class RecAnchorEntity(
    @PrimaryKey val workIdentity: String,
    val createdAtMs: Long,
)

/** Works excluded from taste analysis via "Don't count this book" without affecting library/ratings (schema 26). */
@Entity(tableName = "rec_excluded_works")
data class RecExcludedWorkEntity(
    @PrimaryKey val workIdentity: String,
    val title: String,
    val excludedAtMs: Long,
)

/** Explicit source selection for the Recommendations tab when manualSourceSelection = true (schema 26). */
@Entity(tableName = "rec_source_selection")
data class RecSourceSelectionEntity(
    @PrimaryKey val sourceId: Long,
)

/** Manually chosen edition/translation per workIdentity (schema 26). */
@Entity(tableName = "rec_manual_editions")
data class RecManualEditionEntity(
    @PrimaryKey val workIdentity: String,
    val variantKey: String,
    val updatedAtMs: Long,
)

/** Periods during which recommendations or history tracking were turned off (schema 26). */
@Entity(
    tableName = "rec_disabled_intervals",
    indices = [Index("kind")],
)
data class RecDisabledIntervalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** RECOMMENDATIONS or HISTORY. */
    val kind: String,
    val startMs: Long,
    val endMs: Long? = null,
)

/** Baseline snapshot of ratings/tiers/favorites captured on RETRAIN / RESET_ALL (schema 26). */
@Entity(tableName = "rec_signal_snapshots")
data class RecSignalSnapshotEntity(
    @PrimaryKey val workIdentity: String,
    val score100: Int,
    val tierId: Long? = null,
    val isLocalFavorite: Boolean = false,
    val capturedAtMs: Long,
)

/** Impression tracking for the 7-day cooldown window (schema 26). */
@Entity(
    tableName = "rec_impressions",
    indices = [Index("lastShownAtMs")],
)
data class RecImpressionEntity(
    @PrimaryKey val workIdentity: String,
    val lastShownAtMs: Long,
    @ColumnInfo(defaultValue = "1") val showCount: Int = 1,
)

/** Local candidate pool (max 2,000 unique variants, 30-day TTL, no search queries or click logs) (schema 26). */
@Entity(
    tableName = "rec_candidate_pool",
    indices = [
        Index("sourceId"),
        Index("fetchedAtMs"),
        Index("origin"),
        Index("workIdentity"),
    ],
)
data class RecCandidatePoolEntity(
    @PrimaryKey val variantKey: String,
    val workIdentity: String,
    val sourceId: Long,
    val sourceName: String,
    val url: String,
    val title: String,
    val author: String? = null,
    val language: String? = null,
    val content: String = "MANGA",
    val coverUrl: String? = null,
    val description: String? = null,
    val genresJson: String = "[]",
    @ColumnInfo(defaultValue = "0") val isNsfw: Boolean = false,
    @ColumnInfo(defaultValue = "'NEEDS_CHECK'") val availability: String = "NEEDS_CHECK",
    val fetchedAtMs: Long,
    @ColumnInfo(defaultValue = "''") val contextId: String = "",
    /** HUB, BROWSE, SEARCH, EXPAND, ENRICH. */
    @ColumnInfo(defaultValue = "'HUB'") val origin: String = "HUB",
    val fromSearchFilterTag: String? = null,
    val seriesKey: String? = null,
    val volumeNumber: Float? = null,
    @ColumnInfo(defaultValue = "'[]'") val externalIdsJson: String = "[]",
)

/** Cached normalized description embeddings keyed by text fingerprint, model version, and language (32 MiB cap) (schema 26). */
@Entity(
    tableName = "rec_semantic_vectors",
    indices = [Index("modelVersion"), Index("lastUsedAtMs")],
)
data class RecSemanticVectorEntity(
    @PrimaryKey val textHash: String,
    val modelVersion: String,
    val language: String,
    val vectorBytes: ByteArray,
    val lastUsedAtMs: Long,
    val byteSize: Int,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RecSemanticVectorEntity) return false
        return textHash == other.textHash &&
            modelVersion == other.modelVersion &&
            language == other.language &&
            vectorBytes.contentEquals(other.vectorBytes) &&
            lastUsedAtMs == other.lastUsedAtMs &&
            byteSize == other.byteSize
    }

    override fun hashCode(): Int {
        var result = textHash.hashCode()
        result = 31 * result + modelVersion.hashCode()
        result = 31 * result + language.hashCode()
        result = 31 * result + vectorBytes.contentHashCode()
        result = 31 * result + lastUsedAtMs.hashCode()
        result = 31 * result + byteSize
        return result
    }
}
