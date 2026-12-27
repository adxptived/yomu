package app.yomu.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "books",
    indices = [
        Index("title"), Index("sortTitle"), Index("addedAt"), Index("lastReadAt"), Index("format"), Index("status"),
        Index("language"), Index(value = ["uri"], unique = true), Index("fileHash"), Index("scanFolder"), Index("favorite"),
        // The library's "last read" order is (lastReadAt, addedAt): one index for both keys, or the second one sorts.
        Index(value = ["lastReadAt", "addedAt"]),
        Index("progress"),
    ],
)
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sortTitle: String,
    val authorsText: String,
    val seriesName: String?,
    val seriesId: Long?,
    val seriesIndex: Float?,
    val language: String?,
    val description: String?,
    val publisher: String?,
    val format: String,
    val uri: String,
    val isLinked: Boolean,
    val fileSize: Long,
    val fileHash: String?,
    val coverPath: String?,
    val status: String,
    val isManga: Boolean,
    val addedAt: Long,
    val lastReadAt: Long?,
    val progress: Float,
    val readerSettingsJson: String?,
    val scanFolder: String? = null,
    val favorite: Boolean = false,
    /** The reader's own score, 0 (not rated) to 5. */
    val rating: Int = 0,
    /** Upload date carried by ComicInfo (milliseconds), 0 when unknown. Added in schema 17. */
    @ColumnInfo(defaultValue = "0") val uploadDate: Long = 0,
    /** When the settings, rating or favourite last changed; 0 for books from before sync carried them. Added in schema 18. */
    @ColumnInfo(defaultValue = "0") val metaUpdatedAt: Long = 0,
)

/** Reading position inside one chapter of a text book; restored when the reader comes back to that chapter. */
@Entity(
    tableName = "chapter_progress",
    primaryKeys = ["bookId", "chapter"],
    indices = [Index("bookId")],
    foreignKeys = [ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE)],
)
data class ChapterProgressEntity(
    val bookId: Long,
    val chapter: Int,
    val locatorJson: String,
    val updatedAt: Long,
)

@Fts4(contentEntity = BookEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "books_fts")
data class BookFts(val title: String, val authorsText: String, val seriesName: String?)

@Entity(tableName = "authors", indices = [Index(value = ["name"], unique = true)])
data class AuthorEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity(
    tableName = "book_authors",
    primaryKeys = ["bookId", "authorId"],
    indices = [Index("authorId")],
    foreignKeys = [
        ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AuthorEntity::class, parentColumns = ["id"], childColumns = ["authorId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class BookAuthorCrossRef(val bookId: Long, val authorId: Long, val position: Int)

@Entity(tableName = "series", indices = [Index(value = ["name"], unique = true)])
data class SeriesEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

/**
 * The user's library tabs (kind = BOOK): books ([BookCollectionCrossRef]) and online titles ([CatalogCollectionCrossRef]).
 * Until 1.4 the online library had its own categories (kind = CATALOG); the 3 → 4 migration made them tabs.
 */
@Entity(tableName = "collections", indices = [Index("kind")])
data class CollectionEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val kind: String = "BOOK", val sortOrder: Int = 0)

@Entity(
    tableName = "book_collections",
    primaryKeys = ["bookId", "collectionId"],
    indices = [Index("collectionId")],
    foreignKeys = [
        ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CollectionEntity::class, parentColumns = ["id"], childColumns = ["collectionId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class BookCollectionCrossRef(val bookId: Long, val collectionId: Long)

/** Online library titles in the user's tabs (1.5.0). */
@Entity(
    tableName = "catalog_collections",
    primaryKeys = ["itemId", "collectionId"],
    indices = [Index("collectionId")],
    foreignKeys = [
        ForeignKey(entity = CatalogItemEntity::class, parentColumns = ["id"], childColumns = ["itemId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = CollectionEntity::class, parentColumns = ["id"], childColumns = ["collectionId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class CatalogCollectionCrossRef(val itemId: Long, val collectionId: Long)

@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity(
    tableName = "book_tags",
    primaryKeys = ["bookId", "tagId"],
    indices = [Index("tagId")],
    foreignKeys = [
        ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class BookTagCrossRef(val bookId: Long, val tagId: Long)

@Entity(
    tableName = "reading_progress",
    foreignKeys = [ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE)],
)
data class ReadingProgressEntity(@PrimaryKey val bookId: Long, val locatorJson: String, val progress: Float, val updatedAt: Long)

@Entity(tableName = "bookmarks", indices = [Index("bookId")])
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val locatorJson: String,
    val title: String,
    val progress: Float,
    val createdAt: Long,
)

@Entity(tableName = "highlights", indices = [Index("bookId"), Index("isQuote"), Index("createdAt")])
data class HighlightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val locatorJson: String,
    val chapter: Int,
    val text: String,
    val color: String,
    val style: String,
    val isQuote: Boolean,
    val isFavorite: Boolean,
    val tags: String,
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "notes", indices = [Index("bookId"), Index("highlightId")])
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long,
    val highlightId: Long?,
    val locatorJson: String?,
    val text: String,
    val tags: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "words", indices = [Index(value = ["normalized", "lang"], unique = true), Index("dueAt"), Index("bookId"), Index("level")])
data class WordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val term: String,
    val normalized: String,
    val lang: String,
    val translation: String?,
    val definition: String?,
    val context: String?,
    val bookId: Long?,
    val bookTitle: String?,
    val locatorJson: String?,
    val tags: String,
    val createdAt: Long,
    val level: Int,
    val ease: Double,
    val intervalDays: Int,
    val repetitions: Int,
    val dueAt: Long,
    val lapses: Int,
    val lastReviewedAt: Long?,
    val imagePath: String? = null,
)

@Entity(tableName = "dictionaries")
data class DictionaryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val format: String,
    val sourceLang: String?,
    val targetLang: String?,
    val entryCount: Int,
    val enabled: Boolean,
    val sortOrder: Int,
    val importedAt: Long,
)

@Entity(
    tableName = "dictionary_entries",
    indices = [Index("normalized"), Index("dictId"), Index("reading")],
    foreignKeys = [ForeignKey(entity = DictionaryEntity::class, parentColumns = ["id"], childColumns = ["dictId"], onDelete = ForeignKey.CASCADE)],
)
data class DictionaryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dictId: Long,
    val headword: String,
    val normalized: String,
    val reading: String?,
    val pos: String?,
    val ipa: String?,
    /** Definitions separated by \u001e, examples after \u001d. */
    val body: String,
)

/**
 * A user's note about a character, term or place, tied to a book and a reader position (both optional for notes
 * that are not about a particular book). The id is stable across backups; matches use the normalised term and
 * aliases, not the display spelling. Added in schema 19.
 */
@Entity(
    tableName = "glossary_entries",
    indices = [Index("bookId"), Index("normalized"), Index("updatedAt")],
    foreignKeys = [ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE)],
)
data class GlossaryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long?,
    val locatorJson: String?,
    val term: String,
    /** Normalised [term], used to find the same note again after an import. */
    val normalized: String,
    /** JSON array of the display aliases; their normalised forms are derived in the domain layer. */
    val aliasesJson: String,
    /** Name of a domain GlossaryKind. */
    val kind: String,
    val note: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val translation: String? = null,
)

/**
 * One indexed piece of a book's text. [key] is a stable per-source key ("H:42" for a highlight, and so on) so a
 * rebuild can update only what changed. The FTS4 virtual table below indexes [text]; Room keeps it in sync with
 * triggers, so deleting a book removes its text from the index too. Added in schema 19.
 */
@Entity(
    tableName = "indexed_text",
    indices = [Index("bookId"), Index("source")],
    foreignKeys = [ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE)],
)
data class IndexedTextEntity(
    @PrimaryKey val key: String,
    val bookId: Long,
    val sectionId: String,
    val text: String,
    /** TEXT or OCR: where this piece came from. */
    val source: String,
    val updatedAt: Long,
)

@Fts4(contentEntity = IndexedTextEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "indexed_text_fts")
data class IndexedTextFts(val text: String)

@Entity(tableName = "lookup_history", indices = [Index(value = ["query"], unique = true), Index("at")])
data class LookupHistoryEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val query: String, val at: Long)

@Entity(tableName = "translation_cache", indices = [Index("at")])
data class TranslationCacheEntity(@PrimaryKey val key: String, val engine: String, val source: String, val result: String, val at: Long)

@Entity(tableName = "sources")
data class SourceEntity(
    @PrimaryKey val id: Long,
    val name: String,
    val lang: String,
    val kind: String,
    val pinned: Boolean,
    val enabled: Boolean,
    val configJson: String?,
    val lastUsedAt: Long,
    /** Repository URL that installed this source (e.g., CATALOG_PACK); null for manual or built-in sources. Added in schema 23. */
    val originRepoUrl: String? = null,
    /** User-defined ordering override; 0 = default order. Added in schema 23. */
    @ColumnInfo(defaultValue = "0") val sortOrder: Int = 0,
)

@Entity(tableName = "catalog_items", indices = [Index(value = ["sourceId", "url"], unique = true), Index("favorite"), Index("categoryId")])
data class CatalogItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: Long,
    val url: String,
    val title: String,
    val author: String?,
    val artist: String?,
    val description: String?,
    val genres: String,
    val status: Int,
    val coverUrl: String?,
    val type: String,
    val favorite: Boolean,
    val categoryId: Long?,
    val addedAt: Long,
    val lastUpdateAt: Long,
    val initialized: Boolean,
    val readerSettingsJson: String? = null,
    /** Source-specific data of Tachiyomi/Mihon extensions (JSON object), added in schema 2. */
    val memo: String? = null,
    /** Sort and filters of the chapter list (JSON of domain ChapterDisplay); null = app default. Added in schema 3. */
    val chapterFlags: String? = null,
    /** Last automatic check of this title; 0 = never. The attempt is recorded even when it failed. Added in schema 14. */
    @ColumnInfo(defaultValue = "0") val lastCheckAt: Long = 0,
    /** Last check that actually reached the source; 0 = never successful. Added in schema 14. */
    @ColumnInfo(defaultValue = "0") val lastCheckSuccessAt: Long = 0,
    /** This title's own check interval in hours; null = the app-wide setting. Added in schema 15. */
    val updateIntervalHours: Int? = null,
    /** The user left this title out of automatic checks entirely. Added in schema 15. */
    @ColumnInfo(defaultValue = "0") val updateExcluded: Boolean = false,
    /** Chapter count at the last progress write; zero for legacy progress. */
    @ColumnInfo(defaultValue = "0") val savedChapterCount: Int = 0,
)

@Entity(
    tableName = "chapters",
    indices = [
        Index(value = ["itemId", "url"], unique = true),
        Index(value = ["itemId", "read", "downloaded", "lastReadAt"]),
        Index("lastReadAt"),
        Index("isNew"),
        Index("downloaded"),
    ],
    foreignKeys = [ForeignKey(entity = CatalogItemEntity::class, parentColumns = ["id"], childColumns = ["itemId"], onDelete = ForeignKey.CASCADE)],
)
data class ChapterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long,
    val url: String,
    val name: String,
    val number: Float,
    val scanlator: String?,
    val uploadDate: Long,
    val read: Boolean,
    val bookmarked: Boolean,
    val lastPageRead: Int,
    val downloaded: Boolean,
    val localPath: String?,
    val isNew: Boolean,
    val sourceOrder: Int,
    val fetchedAt: Long,
    val lastReadAt: Long?,
    /** Source-specific data of Tachiyomi/Mihon extensions (JSON object), added in schema 2. */
    val memo: String? = null,
)

@Entity(tableName = "downloads", indices = [Index("status"), Index("chapterId"), Index("url")])
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val title: String,
    val url: String,
    val headersJson: String?,
    val status: String,
    val bytesDownloaded: Long,
    val bytesTotal: Long,
    val pagesDone: Int,
    val pagesTotal: Int,
    val error: String?,
    val chapterId: Long?,
    val itemId: Long?,
    val sourceId: Long?,
    val destPath: String?,
    val mimeType: String?,
    val createdAt: Long,
    val updatedAt: Long,
    /** Automatic retries already made after transient errors (schema 3). */
    @ColumnInfo(defaultValue = "0") val attempts: Int = 0,
    /** Higher runs first ("move to top"); ties by [createdAt] (schema 3). */
    @ColumnInfo(defaultValue = "0") val priority: Int = 0,
    /** Earliest time this queued task may run after a server's Retry-After; 0 = immediately (schema 16). */
    @ColumnInfo(defaultValue = "0") val retryAt: Long = 0,
)

@Entity(
    tableName = "reading_sessions",
    indices = [
        Index("startedAt"),
        Index("bookId"),
        Index("catalogItemId"),
        Index(value = ["hidden", "startedAt"]),
    ],
)
data class ReadingSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long?,
    val startedAt: Long,
    val durationMs: Long,
    val pages: Int,
    val chars: Long,
    /** Set for online manga/novel reading (schema 2); [bookId] is null then. */
    val catalogItemId: Long? = null,
    /** Removed from the reading history by the user; still counted in the statistics (schema 2). */
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
)

@Entity(tableName = "extension_repos")
data class ExtensionRepoEntity(
    @PrimaryKey val url: String,
    val name: String,
    val addedAt: Long,
    /** SHA-256 fingerprint of the key the store signs its extensions with (pinned when the store is added). */
    val signingKey: String? = null,
    val website: String? = null,
    val badge: String? = null,
    /** MIHON or LNREADER. */
    @ColumnInfo(defaultValue = "'MIHON'") val kind: String = "MIHON",
)

@Entity(tableName = "ocr_cache")
data class OcrCacheEntity(@PrimaryKey val key: String, val blocksJson: String, val at: Long)

/** Confirmed external metadata (AniList / MAL / Shikimori / MangaBaka) stored per catalog entry instead of DataStore. */
@Entity(
    tableName = "catalog_external_metadata",
    foreignKeys = [ForeignKey(entity = CatalogItemEntity::class, parentColumns = ["id"], childColumns = ["entryId"], onDelete = ForeignKey.CASCADE)],
)
data class CatalogExternalMetadataEntity(
    @PrimaryKey val entryId: Long,
    val payloadJson: String,
    val updatedAt: Long,
)

/**
 * The online title's entry in the user's list on a tracking service (2.0.0): one row per title and service.
 * Services use Mihon's numbering (1 MyAnimeList, 2 AniList, 4 Shikimori) so imported backups map one to one.
 */
@Entity(
    tableName = "tracks",
    indices = [Index(value = ["itemId", "service"], unique = true), Index(value = ["bookId", "service"], unique = true)],
    foreignKeys = [
        ForeignKey(entity = CatalogItemEntity::class, parentColumns = ["id"], childColumns = ["itemId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long?,
    val service: Int,
    /** Title id on the service. */
    val remoteId: Long,
    /** Id of the list entry on the service (AniList list entry, Shikimori user rate); 0 = not known yet. */
    val libraryId: Long = 0,
    val title: String,
    val url: String,
    /** Code of domain TrackStatus. */
    val status: Int,
    /** 0–10, 0 = not rated. */
    val score: Float = 0f,
    val lastChapterRead: Float = 0f,
    val totalChapters: Int = 0,
    val startedAt: Long = 0,
    val finishedAt: Long = 0,
    val updatedAt: Long = 0,
    /** Changed here but not sent to the service yet (offline, error, not signed in). */
    val pending: Boolean = false,
    /** Exactly one of itemId and bookId is set by the app. */
    val bookId: Long? = null,
    /** The account that owns the list entry. Null for bindings saved before account ownership was recorded. */
    val accountId: Long? = null,
)

/** Last successfully applied folder revision. Stored transactionally with page-position migration. */
@Entity(tableName = "folder_sync_bases", primaryKeys = ["targetId", "folderId"])
data class FolderSyncBaseEntity(val targetId: String, val folderId: String, val revisionJson: String)

/**
 * A feed the user subscribed to (S03): its address and conditional-request state, next to the audiobook it keeps
 * filling. The book holds what is playable now; this row is what makes the feed updatable after a restart.
 */
@Entity(
    tableName = "audio_subscriptions",
    indices = [Index(value = ["feedUrl"], unique = true), Index("bookId")],
    foreignKeys = [ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE)],
)
data class AudioSubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val feedUrl: String,
    val title: String,
    val bookId: Long,
    val etag: String? = null,
    val lastModified: String? = null,
    val lastCheckedAt: Long = 0,
    val createdAt: Long = 0,
    val enabled: Boolean = true,
)

/** Persistent stale-while-revalidate cache for Discover hub shelves (schema 22). */
@Entity(
    tableName = "hub_feed_cache",
    primaryKeys = ["sourceId", "browseTab", "configFingerprint"],
)
data class HubFeedCacheEntity(
    val sourceId: Long,
    val browseTab: String,
    val configFingerprint: String,
    val itemsJson: String,
    val fetchedAtMs: Long,
)

/**
 * Links a library book/audiobook to an item on a personal remote server (e.g., Audiobookshelf) for
 * two-way playback progress sync. Deleting the book removes its binding automatically. Added in schema 23.
 */
@Entity(
    tableName = "remote_book_bindings",
    indices = [Index(value = ["sourceId", "remoteItemId"], unique = true)],
    foreignKeys = [ForeignKey(entity = BookEntity::class, parentColumns = ["id"], childColumns = ["bookId"], onDelete = ForeignKey.CASCADE)],
)
data class RemoteBookBindingEntity(
    @PrimaryKey val bookId: Long,
    val sourceId: Long,
    val remoteItemId: String,
    val lastSyncedPosMs: Long = 0,
    val lastSyncedAt: Long = 0,
)

/** Customizable tier row (e.g., S, A, B, C, D or user-defined) for the Activity Tier List. Added in schema 24. */
@Entity(
    tableName = "rating_tiers",
    indices = [Index("position")],
)
data class RatingTierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorArgb: Int,
    val position: Int,
    val createdAt: Long = 0,
)

/**
 * Normalized 0..100 score and optional tier placement for a local book (`book:<id>`) or online
 * library title (`title:<id>`). Added in schema 24.
 */
@Entity(
    tableName = "work_ratings",
    indices = [Index("bookId"), Index("catalogItemId"), Index("tierId")],
    foreignKeys = [
        ForeignKey(
            entity = RatingTierEntity::class,
            parentColumns = ["id"],
            childColumns = ["tierId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
)
data class WorkRatingEntity(
    @PrimaryKey val workKey: String,
    val bookId: Long? = null,
    val catalogItemId: Long? = null,
    val score100: Int = 0,
    val tierId: Long? = null,
    val tierPosition: Int = 0,
    val updatedAt: Long = 0,
)
