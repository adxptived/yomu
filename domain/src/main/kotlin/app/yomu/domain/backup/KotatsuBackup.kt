package app.yomu.domain.backup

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
)
