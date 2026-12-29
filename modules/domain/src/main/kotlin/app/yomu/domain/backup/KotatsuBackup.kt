package app.yomu.domain.backup

import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import kotlinx.serialization.Serializable

@Serializable
data class KotatsuBackupEntry(
    val url: String = "",
    val title: String = "",
    val source: String = "",
    val category: String? = null,
    val status: String? = null,
    val chapter: Float = 0f,
    val historyAt: Long = 0L,
    val bookmark: String? = null,
    val trackerId: Long? = null,
    val trackerService: Int? = null,
)

@Serializable
data class KotatsuBackupFile(
    val version: Int = 1,
    val favorites: List<KotatsuBackupEntry> = emptyList(),
    val history: List<KotatsuBackupEntry> = emptyList(),
    val bookmarks: List<KotatsuBackupEntry> = emptyList(),
    val categories: List<String> = emptyList(),
)

data class KotatsuBackupReport(
    val importedFavorites: Int,
    val importedHistory: Int,
    val importedBookmarks: Int,
    val skipped: List<String> = emptyList(),
    val importedCategories: Int = 0,
    val importedTracks: Int = 0,
    val skippedTrackers: List<String> = emptyList(),
)

/** Remaps Kotatsu scrobbler service ids & status labels onto Yomu tracking models. */
object KotatsuTrackerMapper {
    private const val KOTATSU_SHIKIMORI = 1
    private const val KOTATSU_ANILIST = 2
    private const val KOTATSU_MYANIMELIST = 3
    private const val KOTATSU_KITSU = 4
    private const val KOTATSU_MANGAUPDATES = 5

    fun toTrackService(kotatsuServiceId: Int): TrackService? = when (kotatsuServiceId) {
        KOTATSU_SHIKIMORI -> TrackService.SHIKIMORI
        KOTATSU_ANILIST -> TrackService.ANILIST
        KOTATSU_MYANIMELIST -> TrackService.MYANIMELIST
        KOTATSU_KITSU -> TrackService.KITSU
        KOTATSU_MANGAUPDATES -> TrackService.MANGAUPDATES
        else -> null
    }

    fun toKotatsuServiceId(service: TrackService): Int = when (service) {
        TrackService.SHIKIMORI -> KOTATSU_SHIKIMORI
        TrackService.ANILIST -> KOTATSU_ANILIST
        TrackService.MYANIMELIST -> KOTATSU_MYANIMELIST
        TrackService.KITSU -> KOTATSU_KITSU
        TrackService.MANGAUPDATES -> KOTATSU_MANGAUPDATES
    }

    fun toTrackStatus(raw: String?): TrackStatus = when (raw?.trim()?.uppercase()) {
        "READING", "CURRENT" -> TrackStatus.READING
        "PLANNED", "PLAN_TO_READ" -> TrackStatus.PLAN_TO_READ
        "COMPLETED" -> TrackStatus.COMPLETED
        "PAUSED", "ON_HOLD" -> TrackStatus.ON_HOLD
        "ABANDONED", "DROPPED" -> TrackStatus.DROPPED
        "RE_READING", "REREADING" -> TrackStatus.REREADING
        else -> TrackStatus.READING
    }

    fun toKotatsuStatus(status: TrackStatus): String = when (status) {
        TrackStatus.READING -> "READING"
        TrackStatus.PLAN_TO_READ -> "PLANNED"
        TrackStatus.COMPLETED -> "COMPLETED"
        TrackStatus.ON_HOLD -> "PAUSED"
        TrackStatus.DROPPED -> "ABANDONED"
        TrackStatus.REREADING -> "RE_READING"
    }
}
