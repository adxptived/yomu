package app.yomu.core.database

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

@Dao
interface ChapterProgressDao {
    @Upsert
    suspend fun save(row: ChapterProgressEntity)

    @Query("SELECT * FROM chapter_progress WHERE bookId = :bookId AND chapter = :chapter")
    suspend fun get(bookId: Long, chapter: Int): ChapterProgressEntity?

    @Query("SELECT * FROM chapter_progress")
    suspend fun all(): List<ChapterProgressEntity>

    @Query("DELETE FROM chapter_progress WHERE bookId = :bookId")
    suspend fun clear(bookId: Long)

    @Query("DELETE FROM chapter_progress")
    suspend fun clearAll()
}

@Dao
interface BookDao {
    @RawQuery(observedEntities = [BookEntity::class, BookTagCrossRef::class, TagEntity::class, BookCollectionCrossRef::class])
    fun pagingSource(query: SupportSQLiteQuery): PagingSource<Int, BookEntity>

    @RawQuery(observedEntities = [BookEntity::class, BookTagCrossRef::class, TagEntity::class, BookCollectionCrossRef::class])
    fun observeRaw(query: SupportSQLiteQuery): Flow<List<BookEntity>>

    @RawQuery
    suspend fun queryRaw(query: SupportSQLiteQuery): List<BookEntity>

    @Query("SELECT * FROM books WHERE lastReadAt IS NOT NULL AND status = 'READING' ORDER BY lastReadAt DESC LIMIT :limit")
    fun observeContinue(limit: Int): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id")
    fun observe(id: Long): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun get(id: Long): BookEntity?

    @Query("SELECT * FROM books WHERE id IN (:ids)")
    suspend fun getAll(ids: Collection<Long>): List<BookEntity>

    @Query("SELECT * FROM books WHERE uri = :uri LIMIT 1")
    suspend fun byUri(uri: String): BookEntity?

    @Query("SELECT id FROM books WHERE LOWER(TRIM(title)) = :cleanTitle LIMIT 1")
    suspend fun findIdByTitle(cleanTitle: String): Long?

    @Query("UPDATE books SET uri = :uri, isLinked = :isLinked WHERE id = :id")
    suspend fun setUri(id: Long, uri: String, isLinked: Boolean)

    @Query("SELECT * FROM books WHERE fileHash = :hash LIMIT 1")
    suspend fun byHash(hash: String): BookEntity?

    @Query("SELECT id, coverPath FROM books")
    suspend fun allIdsAndCovers(): List<BookIdCoverRow>

    @Query("SELECT * FROM books ORDER BY id")
    suspend fun all(): List<BookEntity>

    @Query("SELECT id, title, authorsText, coverPath, rating, addedAt, metaUpdatedAt FROM books ORDER BY title COLLATE NOCASE")
    fun observeRatingRows(): Flow<List<BookRatingRow>>

    @Query("SELECT COUNT(*) FROM books")
    fun observeCount(): Flow<Int>

    @Insert
    suspend fun insert(book: BookEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(books: List<BookEntity>)

    @Update
    suspend fun update(book: BookEntity)

    @Query("DELETE FROM books WHERE id IN (:ids)")
    suspend fun delete(ids: Collection<Long>)

    @Query("UPDATE books SET status = :status WHERE id IN (:ids)")
    suspend fun setStatus(ids: Collection<Long>, status: String)

    @Query("UPDATE books SET favorite = :favorite, metaUpdatedAt = :at WHERE id IN (:ids)")
    suspend fun setFavorite(ids: Collection<Long>, favorite: Boolean, at: Long)

    @Query("UPDATE books SET rating = :rating, metaUpdatedAt = :at WHERE id IN (:ids)")
    suspend fun setRating(ids: Collection<Long>, rating: Int, at: Long)

    @Query("UPDATE books SET progress = :progress, lastReadAt = :at, status = CASE WHEN status = 'NEW' THEN 'READING' ELSE status END WHERE id = :id")
    suspend fun updateProgress(id: Long, progress: Float, at: Long)

    @Query("UPDATE books SET readerSettingsJson = :json, metaUpdatedAt = :at WHERE id = :id")
    suspend fun setReaderSettings(id: Long, json: String?, at: Long)

    /** Applies the fields of a newer sync record in one write. */
    @Query("UPDATE books SET readerSettingsJson = :json, rating = :rating, favorite = :favorite, metaUpdatedAt = :at WHERE id = :id")
    suspend fun setMeta(id: Long, json: String?, rating: Int, favorite: Boolean, at: Long)

    @Query("UPDATE books SET coverPath = :path WHERE id = :id")
    suspend fun setCover(id: Long, path: String?)

    @Query("UPDATE books SET isManga = :manga WHERE id = :id")
    suspend fun setManga(id: Long, manga: Boolean)

    @Query("SELECT DISTINCT language FROM books WHERE language IS NOT NULL AND language != '' ORDER BY language")
    fun observeLanguages(): Flow<List<String>>

    @Query("SELECT uri FROM books WHERE scanFolder = :folder")
    suspend fun urisInFolder(folder: String): List<String>

    @Query("SELECT COUNT(*) FROM books WHERE status = 'FINISHED'")
    suspend fun finishedCount(): Int

    @Query("SELECT COUNT(*) FROM books WHERE status = 'FINISHED' AND COALESCE(lastReadAt, addedAt) >= :from")
    suspend fun finishedSince(from: Long): Int

    @Query("SELECT * FROM books WHERE status = 'FINISHED' AND isLinked = 0")
    suspend fun finishedCopied(): List<BookEntity>

    @Query("SELECT COALESCE(SUM(fileSize), 0) FROM books WHERE isLinked = 0")
    fun observeCopiedSize(): Flow<Long>

    @Query("INSERT INTO books_fts(books_fts) VALUES('rebuild')")
    suspend fun rebuildFts()
}

data class CollectionWithCount(val id: Long, val name: String, val count: Int)

@Dao
interface CollectionDao {
    /** Library tabs with the number of books and online library titles in each. */
    @Query(
        "SELECT c.id, c.name, (SELECT COUNT(*) FROM book_collections bc WHERE bc.collectionId = c.id) + " +
            "(SELECT COUNT(*) FROM catalog_collections cc JOIN catalog_items i ON i.id = cc.itemId WHERE cc.collectionId = c.id AND i.favorite = 1) AS count " +
            "FROM collections c WHERE c.kind = 'BOOK' ORDER BY c.sortOrder, c.name",
    )
    fun observeBookCollections(): Flow<List<CollectionWithCount>>

    @Query("SELECT * FROM collections WHERE kind = 'BOOK' ORDER BY sortOrder, name")
    suspend fun bookCollections(): List<CollectionEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM collections WHERE kind = 'BOOK'")
    suspend fun maxSortOrder(): Int

    @Query("UPDATE collections SET sortOrder = :order WHERE id = :id")
    suspend fun setSortOrder(id: Long, order: Int)

    /** Tabs of the online library titles (titles removed from the library are left out). */
    @Query("SELECT cc.* FROM catalog_collections cc JOIN catalog_items i ON i.id = cc.itemId WHERE i.favorite = 1")
    fun observeCatalogMemberships(): Flow<List<CatalogCollectionCrossRef>>

    @Query("SELECT collectionId FROM catalog_collections WHERE itemId = :itemId")
    suspend fun collectionsOfItem(itemId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addItems(refs: List<CatalogCollectionCrossRef>)

    @Query("DELETE FROM catalog_collections WHERE collectionId = :collectionId AND itemId IN (:itemIds)")
    suspend fun removeItems(itemIds: Collection<Long>, collectionId: Long)

    @Query("DELETE FROM catalog_collections WHERE itemId IN (:itemIds)")
    suspend fun clearItems(itemIds: Collection<Long>)

    @Query("SELECT * FROM collections WHERE kind = :kind ORDER BY sortOrder, name")
    fun observeKind(kind: String): Flow<List<CollectionEntity>>

    @Query("SELECT collectionId FROM book_collections WHERE bookId = :bookId")
    suspend fun collectionsOf(bookId: Long): List<Long>

    @Insert
    suspend fun insert(collection: CollectionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(collections: List<CollectionEntity>)

    @Query("UPDATE collections SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(refs: List<BookCollectionCrossRef>)

    @Query("DELETE FROM book_collections WHERE collectionId = :collectionId AND bookId IN (:bookIds)")
    suspend fun remove(bookIds: Collection<Long>, collectionId: Long)

    @Query("SELECT * FROM collections")
    suspend fun all(): List<CollectionEntity>

    @Query("SELECT * FROM book_collections")
    suspend fun allRefs(): List<BookCollectionCrossRef>

    @Query("SELECT * FROM catalog_collections")
    suspend fun allItemRefs(): List<CatalogCollectionCrossRef>
}

data class BookIdCoverRow(val id: Long, val coverPath: String?)

data class BookTagNameRow(val bookId: Long, val name: String)

@Dao
interface TagDao {
    @Query("SELECT name FROM tags ORDER BY name")
    fun observeNames(): Flow<List<String>>

    @Query("SELECT t.name FROM tags t JOIN book_tags bt ON bt.tagId = t.id WHERE bt.bookId = :bookId ORDER BY t.name")
    suspend fun tagsFor(bookId: Long): List<String>

    @Query("SELECT t.name FROM tags t JOIN book_tags bt ON bt.tagId = t.id WHERE bt.bookId = :bookId ORDER BY t.name")
    fun observeTagsFor(bookId: Long): Flow<List<String>>

    @Query("SELECT bt.bookId, t.name FROM tags t JOIN book_tags bt ON bt.tagId = t.id WHERE bt.bookId IN (:bookIds) ORDER BY bt.bookId, t.name")
    suspend fun tagsForBooks(bookIds: Collection<Long>): List<BookTagNameRow>

    @Query("SELECT * FROM tags WHERE name = :name LIMIT 1")
    suspend fun byName(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun link(refs: List<BookTagCrossRef>)

    @Query("DELETE FROM book_tags WHERE bookId = :bookId")
    suspend fun clear(bookId: Long)

    @Query("DELETE FROM tags WHERE id NOT IN (SELECT tagId FROM book_tags)")
    suspend fun prune()

    @Query("SELECT * FROM tags")
    suspend fun all(): List<TagEntity>

    @Query("SELECT * FROM book_tags")
    suspend fun allRefs(): List<BookTagCrossRef>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tags: List<TagEntity>)
}

@Dao
interface AuthorDao {
    @Query("SELECT * FROM authors WHERE name = :name LIMIT 1")
    suspend fun byName(name: String): AuthorEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(author: AuthorEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun link(refs: List<BookAuthorCrossRef>)

    @Query("DELETE FROM book_authors WHERE bookId = :bookId")
    suspend fun clear(bookId: Long)

    @Query("SELECT * FROM series WHERE name = :name LIMIT 1")
    suspend fun seriesByName(name: String): SeriesEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSeries(series: SeriesEntity): Long

    @Query("SELECT name FROM series ORDER BY name")
    fun observeSeries(): Flow<List<String>>
}

@Dao
interface ProgressDao {
    @Upsert
    suspend fun upsert(progress: ReadingProgressEntity)

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId")
    suspend fun get(bookId: Long): ReadingProgressEntity?

    @Query("SELECT * FROM reading_progress WHERE bookId IN (:bookIds)")
    suspend fun getAll(bookIds: Collection<Long>): List<ReadingProgressEntity>

    @Query("SELECT * FROM reading_progress")
    suspend fun all(): List<ReadingProgressEntity>

    @Query("DELETE FROM reading_progress WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)
}

@Dao
interface AnnotationDao {
    @Query("SELECT DISTINCT text FROM highlights WHERE bookId = :bookId AND text IN (:texts)")
    suspend fun existingTexts(bookId: Long, texts: List<String>): List<String>

    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY chapter, createdAt")
    fun observeHighlights(bookId: Long): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights ORDER BY createdAt DESC")
    fun observeAllHighlights(): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights WHERE bookId = :bookId ORDER BY chapter, createdAt")
    suspend fun highlights(bookId: Long): List<HighlightEntity>

    @Query("SELECT * FROM highlights")
    suspend fun allHighlights(): List<HighlightEntity>

    @Query("SELECT * FROM highlights WHERE id = :id")
    suspend fun highlight(id: Long): HighlightEntity?

    @Insert
    suspend fun insertHighlight(highlight: HighlightEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHighlights(highlights: List<HighlightEntity>)

    @Update
    suspend fun updateHighlight(highlight: HighlightEntity)

    @Query("DELETE FROM highlights WHERE id = :id")
    suspend fun deleteHighlight(id: Long)

    @Query("SELECT * FROM notes WHERE bookId = :bookId ORDER BY createdAt")
    fun observeNotes(bookId: Long): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeAllNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE bookId = :bookId ORDER BY createdAt")
    suspend fun notes(bookId: Long): List<NoteEntity>

    @Query("SELECT * FROM notes")
    suspend fun allNotes(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun note(id: Long): NoteEntity?

    @Insert
    suspend fun insertNote(note: NoteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotes(notes: List<NoteEntity>)

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: Long)

    @Query("DELETE FROM notes WHERE highlightId = :highlightId")
    suspend fun deleteNotesOfHighlight(highlightId: Long)

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY progress")
    fun observeBookmarks(bookId: Long): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY progress")
    suspend fun bookmarks(bookId: Long): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks")
    suspend fun allBookmarks(): List<BookmarkEntity>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE id = :id")
    suspend fun bookmark(id: Long): BookmarkEntity?

    @Insert
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmarks(bookmarks: List<BookmarkEntity>)

    @Update
    suspend fun updateBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: Long)

    @Query("SELECT bookId FROM highlights UNION SELECT bookId FROM notes UNION SELECT bookId FROM bookmarks")
    suspend fun annotatedBookIds(): List<Long>

    @Query("SELECT COUNT(*) FROM highlights")
    fun observeHighlightCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM notes")
    fun observeNoteCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM bookmarks")
    fun observeBookmarkCount(): Flow<Int>
}

@Dao
interface WordDao {
    @Query(
        "SELECT * FROM words WHERE (:search = '' OR term LIKE '%' || :search || '%' OR translation LIKE '%' || :search || '%') " +
            "AND (:bookId IS NULL OR bookId = :bookId) AND (:tag IS NULL OR (',' || tags || ',') LIKE '%,' || :tag || ',%') " +
            "AND (:maxLevel IS NULL OR level <= :maxLevel) ORDER BY createdAt DESC",
    )
    fun observe(search: String, bookId: Long?, tag: String?, maxLevel: Int?): Flow<List<WordEntity>>

    @Query("SELECT COUNT(*) FROM words WHERE dueAt <= :now")
    fun observeDue(now: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM words")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM words WHERE dueAt <= :now ORDER BY dueAt LIMIT :limit")
    suspend fun due(now: Long, limit: Int): List<WordEntity>

    @Query("SELECT * FROM words WHERE normalized = :normalized AND lang = :lang LIMIT 1")
    suspend fun find(normalized: String, lang: String): WordEntity?

    @Query("SELECT * FROM words WHERE normalized = :normalized LIMIT 1")
    suspend fun findAnyLang(normalized: String): WordEntity?

    @Query("SELECT * FROM words WHERE id = :id")
    suspend fun get(id: Long): WordEntity?

    @Insert
    suspend fun insert(word: WordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(words: List<WordEntity>)

    @Update
    suspend fun update(word: WordEntity)

    @Query("DELETE FROM words WHERE id IN (:ids)")
    suspend fun delete(ids: Collection<Long>)

    @Query("SELECT COUNT(*) FROM words WHERE lastReviewedAt >= :since")
    suspend fun reviewedSince(since: Long): Int

    @Query("SELECT term FROM words WHERE (:lang IS NULL OR lang = :lang)")
    suspend fun terms(lang: String?): List<String>

    @Query("SELECT normalized FROM words")
    fun observeNormalized(): Flow<List<String>>

    @Query("SELECT * FROM words ORDER BY createdAt DESC")
    suspend fun all(): List<WordEntity>

    @Query("SELECT DISTINCT tags FROM words WHERE tags != ''")
    fun observeTagStrings(): Flow<List<String>>
}

@Dao
interface DictionaryDao {
    @Query("SELECT * FROM dictionaries WHERE entryCount > 0 ORDER BY sortOrder, id")
    fun observe(): Flow<List<DictionaryEntity>>

    @Query("SELECT * FROM dictionaries WHERE enabled = 1 ORDER BY sortOrder, id")
    suspend fun enabled(): List<DictionaryEntity>

    @Insert
    suspend fun insert(dictionary: DictionaryEntity): Long

    @Update
    suspend fun update(dictionary: DictionaryEntity)

    @Query("UPDATE dictionaries SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE dictionaries SET sortOrder = :order WHERE id = :id")
    suspend fun setOrder(id: Long, order: Int)

    @Query("DELETE FROM dictionaries WHERE id = :id")
    suspend fun delete(id: Long)

    /** Dictionaries whose import never finished (the count is set only at its end); their entries go with them. */
    @Query("DELETE FROM dictionaries WHERE entryCount = 0 AND importedAt < :cutoffMs")
    suspend fun deleteUnfinishedBefore(cutoffMs: Long): Int

    @Query("DELETE FROM dictionaries WHERE entryCount = 0")
    suspend fun deleteUnfinished(): Int

    @Insert
    suspend fun insertEntries(entries: List<DictionaryEntryEntity>)

    @Query("UPDATE dictionaries SET entryCount = :count, enabled = 1 WHERE id = :id")
    suspend fun finishImport(id: Long, count: Int)

    @Query(
        "SELECT e.* FROM dictionary_entries e JOIN dictionaries d ON d.id = e.dictId " +
            "WHERE d.enabled = 1 AND (e.normalized IN (:keys) OR e.reading IN (:keys)) ORDER BY d.sortOrder, e.id LIMIT 80",
    )
    suspend fun lookup(keys: List<String>): List<DictionaryEntryEntity>

    @Query(
        "SELECT e.headword FROM dictionary_entries e JOIN dictionaries d ON d.id = e.dictId " +
            "WHERE d.entryCount > 0 AND e.normalized >= :prefix AND e.normalized < :upper " +
            "GROUP BY e.normalized ORDER BY length(e.normalized) LIMIT 20",
    )
    suspend fun suggestRange(prefix: String, upper: String): List<String>

    suspend fun suggest(prefix: String): List<String> =
        if (prefix.isEmpty()) emptyList() else suggestRange(prefix, prefix + "\uFFFF")

    @Query("SELECT * FROM dictionaries WHERE id = :id")
    suspend fun get(id: Long): DictionaryEntity?

    @Query("INSERT OR REPLACE INTO lookup_history(`query`, at) VALUES(:query, :at)")
    suspend fun addHistory(query: String, at: Long)

    @Query("SELECT * FROM lookup_history ORDER BY at DESC LIMIT 50")
    fun observeHistory(): Flow<List<LookupHistoryEntity>>

    @Query("DELETE FROM lookup_history")
    suspend fun clearHistory()

    @Query("DELETE FROM lookup_history WHERE `query` NOT IN (SELECT `query` FROM lookup_history ORDER BY at DESC LIMIT :maxEntries)")
    suspend fun trimHistory(maxEntries: Int)
}

@Dao
interface TranslationCacheDao {
    @Query("SELECT * FROM translation_cache WHERE `key` = :key")
    suspend fun get(key: String): TranslationCacheEntity?

    @Upsert
    suspend fun put(entry: TranslationCacheEntity)

    @Query("DELETE FROM translation_cache WHERE at < :before")
    suspend fun trim(before: Long)

    @Query("DELETE FROM translation_cache WHERE `key` NOT IN (SELECT `key` FROM translation_cache ORDER BY at DESC LIMIT :maxEntries)")
    suspend fun trimTo(maxEntries: Int)

    @Query("DELETE FROM translation_cache")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM translation_cache")
    fun observeCount(): Flow<Int>
}

@Dao
interface HubFeedCacheDao {
    @Query("SELECT * FROM hub_feed_cache")
    suspend fun all(): List<HubFeedCacheEntity>

    @Query("SELECT * FROM hub_feed_cache WHERE sourceId = :sourceId AND browseTab = :browseTab AND configFingerprint = :configFingerprint LIMIT 1")
    suspend fun get(sourceId: Long, browseTab: String, configFingerprint: String): HubFeedCacheEntity?

    @Upsert
    suspend fun upsert(entry: HubFeedCacheEntity)

    @Query("DELETE FROM hub_feed_cache WHERE sourceId = :sourceId")
    suspend fun deleteBySource(sourceId: Long)

    @Query("DELETE FROM hub_feed_cache")
    suspend fun deleteAll()
}

data class FavoriteCover(val sourceId: Long, val coverUrl: String)

data class CatalogItemWithCount(@Embedded val item: CatalogItemEntity, val chapterCount: Int)

data class CatalogItemWithUnread(
    @Embedded val item: CatalogItemEntity,
    val unread: Int,
    val downloadedCount: Int,
    val lastReadAt: Long?,
    val chapterCount: Int,
)

/** A favourite as the update policy sees it: its unread count, newest upload and last read time. */
data class TitleCheckRow(
    @Embedded val item: CatalogItemEntity,
    val unread: Int,
    val lastUploadAt: Long,
    val lastReadAt: Long?,
)

/** One chapter's upload date, for the rhythm prediction of one title. */
data class ChapterDateRow(val itemId: Long, val uploadDate: Long)

/** A new, unread chapter of a favourite: what the new-chapters widget shows (U03). */
data class NewChapterRow(
    val chapterId: Long,
    val entryId: Long,
    val title: String,
    val chapter: String,
    val coverUrl: String?,
    val uploadedAt: Long,
)

data class ChapterProgressRow(val itemId: Long, val total: Int, val completed: Int)

data class HistoryRow(
    @Embedded val chapter: ChapterEntity,
    val itemTitle: String,
    val coverUrl: String?,
    val sourceId: Long,
)

@Dao
interface SourceDao {
    @Query("UPDATE sources SET configJson = :replacement WHERE id = :id AND configJson = :expected")
    suspend fun replaceConfig(id: Long, expected: String?, replacement: String)

    @Query("SELECT * FROM sources")
    fun observe(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM sources")
    suspend fun all(): List<SourceEntity>

    @Query("SELECT * FROM sources WHERE id = :id")
    suspend fun get(id: Long): SourceEntity?

    @Upsert
    suspend fun upsert(source: SourceEntity)

    @Query("UPDATE sources SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    @Query("UPDATE sources SET pinned = :pinned WHERE id IN (:ids)")
    suspend fun setPinnedAll(ids: List<Long>, pinned: Boolean)

    @Query("UPDATE sources SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE sources SET enabled = :enabled WHERE id IN (:ids)")
    suspend fun setEnabledAll(ids: List<Long>, enabled: Boolean)

    @Query("UPDATE sources SET lastUsedAt = :at WHERE id = :id")
    suspend fun touch(id: Long, at: Long)

    @Query("DELETE FROM sources WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM sources WHERE originRepoUrl = :repoUrl")
    suspend fun byOriginRepo(repoUrl: String): List<SourceEntity>

    @Query("UPDATE sources SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: Long, sortOrder: Int)

    @Query("SELECT * FROM extension_repos ORDER BY addedAt")
    fun observeRepos(): Flow<List<ExtensionRepoEntity>>

    @Query("SELECT * FROM extension_repos")
    suspend fun repos(): List<ExtensionRepoEntity>

    @Query("SELECT * FROM extension_repos WHERE kind = :kind ORDER BY addedAt")
    suspend fun reposByKind(kind: String): List<ExtensionRepoEntity>

    @Upsert
    suspend fun upsertRepo(repo: ExtensionRepoEntity)

    @Query("DELETE FROM extension_repos WHERE url = :url")
    suspend fun deleteRepo(url: String)

    @Query("DELETE FROM extension_repos WHERE url = :url AND kind = :kind")
    suspend fun deleteRepoByKind(url: String, kind: String)
}

@Dao
interface CatalogDao {
    @Query("SELECT * FROM catalog_items WHERE sourceId = :sourceId AND url = :url LIMIT 1")
    suspend fun find(sourceId: Long, url: String): CatalogItemEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: CatalogItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CatalogItemEntity>)

    @Update
    suspend fun update(item: CatalogItemEntity)

    @Query(
        "SELECT i.*, COALESCE(COUNT(CASE WHEN c.read = 0 THEN 1 END), 0) AS unread, " +
            "COALESCE(MAX(c.uploadDate), 0) AS lastUploadAt, " +
            "MAX(c.lastReadAt) AS lastReadAt " +
            "FROM catalog_items i LEFT JOIN chapters c ON c.itemId = i.id " +
            "WHERE i.favorite = 1 GROUP BY i.id ORDER BY i.title",
    )
    suspend fun checkRows(): List<TitleCheckRow>

    /** Newest upload dates of [ids]: the title's own rhythm, used to predict its next chapter. */
    @Query("SELECT itemId, uploadDate FROM chapters WHERE itemId IN (:ids) AND uploadDate > 0 ORDER BY itemId, uploadDate DESC")
    suspend fun uploadDates(ids: Collection<Long>): List<ChapterDateRow>

    @Query("UPDATE catalog_items SET lastCheckAt = :at, lastCheckSuccessAt = CASE WHEN :success = 1 THEN :at ELSE lastCheckSuccessAt END WHERE id = :id")
    suspend fun recordCheck(id: Long, at: Long, success: Boolean)

    @Query("UPDATE catalog_items SET lastCheckAt = 0, lastCheckSuccessAt = 0 WHERE id = :id")
    suspend fun resetCheck(id: Long)

    /** Per-title schedule; null restores the app-wide interval. */
    @Query("UPDATE catalog_items SET updateIntervalHours = :hours WHERE id = :id")
    suspend fun setUpdateInterval(id: Long, hours: Int?)

    /**
     * The shortest own interval among library titles that take part in updates. The periodic worker runs at this
     * window (or at the app-wide one when it is shorter), so a title asking for 3 hours is not scheduled every 24.
     */
    @Query(
        "SELECT MIN(updateIntervalHours) FROM catalog_items " +
            "WHERE favorite = 1 AND updateExcluded = 0 AND updateIntervalHours IS NOT NULL AND updateIntervalHours > 0",
    )
    suspend fun shortestUpdateIntervalHours(): Int?

    @Query("UPDATE catalog_items SET updateExcluded = :excluded WHERE id = :id")
    suspend fun setUpdateExcluded(id: Long, excluded: Boolean)

    @Query("SELECT * FROM catalog_items WHERE id = :id")
    fun observe(id: Long): Flow<CatalogItemEntity?>

    @Query("SELECT * FROM catalog_items WHERE id = :id")
    suspend fun get(id: Long): CatalogItemEntity?

    @Query(
        "SELECT i.*, COALESCE(COUNT(CASE WHEN c.read = 0 THEN 1 END), 0) AS unread, " +
            "COALESCE(COUNT(CASE WHEN c.downloaded = 1 THEN 1 END), 0) AS downloadedCount, " +
            "MAX(c.lastReadAt) AS lastReadAt, " +
            "COUNT(c.id) AS chapterCount " +
            "FROM catalog_items i LEFT JOIN chapters c ON c.itemId = i.id " +
            "WHERE i.favorite = 1 GROUP BY i.id ORDER BY i.lastUpdateAt DESC, i.title",
    )
    fun observeFavorites(): Flow<List<CatalogItemWithUnread>>

    // Registering image headers needs neither chapter aggregates nor the full item metadata.
    @Query(
        "SELECT sourceId, coverUrl FROM catalog_items WHERE favorite = 1 AND coverUrl IS NOT NULL " +
            "AND coverUrl LIKE 'http%' ORDER BY lastUpdateAt DESC, title",
    )
    suspend fun favoriteCovers(): List<FavoriteCover>

    @Query("UPDATE catalog_items SET chapterFlags = :json WHERE id = :id")
    suspend fun setChapterFlags(id: Long, json: String?)

    @Query("SELECT chapterFlags FROM catalog_items WHERE id = :id")
    fun observeChapterFlags(id: Long): Flow<String?>

    @Query("SELECT * FROM catalog_items WHERE favorite = 1")
    suspend fun favorites(): List<CatalogItemEntity>

    @Query(
        "SELECT * FROM catalog_items WHERE favorite = 1 " +
            "OR id IN (SELECT catalogItemId FROM work_ratings WHERE catalogItemId IS NOT NULL) " +
            "ORDER BY lastUpdateAt DESC, title",
    )
    fun observeFavoriteOrRated(): Flow<List<CatalogItemEntity>>

    @Query("SELECT COUNT(*) FROM catalog_items WHERE sourceId = :sourceId AND favorite = 1")
    suspend fun countFavoritesBySource(sourceId: Long): Int

    @Query(
        "SELECT i.*, (SELECT COUNT(*) FROM chapters c WHERE c.itemId = i.id) AS chapterCount " +
            "FROM catalog_items i WHERE i.sourceId = :sourceId " +
            "ORDER BY i.favorite DESC, i.lastUpdateAt DESC, i.addedAt DESC LIMIT :limit",
    )
    fun observeBySource(sourceId: Long, limit: Int = 30): Flow<List<CatalogItemWithCount>>

    @Query("SELECT * FROM catalog_items ORDER BY favorite DESC, lastUpdateAt DESC, addedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int = 20): Flow<List<CatalogItemEntity>>

    @Query("SELECT * FROM catalog_items")
    suspend fun all(): List<CatalogItemEntity>

    @Query("SELECT DISTINCT genres FROM catalog_items WHERE sourceId IN (:sourceIds) AND genres != ''")
    suspend fun distinctGenresForSources(sourceIds: Collection<Long>): List<String>

    @Query("UPDATE catalog_items SET favorite = :favorite, categoryId = :categoryId, addedAt = :at WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean, categoryId: Long?, at: Long)

    @Query("UPDATE catalog_items SET readerSettingsJson = :json WHERE id = :id")
    suspend fun setReaderSettings(id: Long, json: String?)

    @Query(
        "DELETE FROM catalog_items WHERE favorite = 0 " +
            "AND id NOT IN (SELECT itemId FROM chapters WHERE lastReadAt IS NOT NULL OR downloaded = 1 OR bookmarked = 1) " +
            "AND id NOT IN (SELECT itemId FROM tracks WHERE itemId IS NOT NULL) " +
            "AND id NOT IN (SELECT catalogItemId FROM reading_sessions WHERE catalogItemId IS NOT NULL) " +
            "AND id NOT IN (SELECT itemId FROM downloads WHERE itemId IS NOT NULL) " +
            "AND id NOT IN (SELECT catalogItemId FROM work_ratings WHERE catalogItemId IS NOT NULL)",
    )
    suspend fun pruneUnused()

    @Query("SELECT * FROM chapters WHERE itemId = :itemId ORDER BY sourceOrder")
    fun observeChapters(itemId: Long): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM chapters WHERE itemId = :itemId ORDER BY sourceOrder")
    suspend fun chapters(itemId: Long): List<ChapterEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM chapters WHERE itemId = :itemId)")
    suspend fun hasChapters(itemId: Long): Boolean

    @Query("SELECT * FROM chapters WHERE id = :id")
    suspend fun chapter(id: Long): ChapterEntity?

    @Query("SELECT * FROM chapters")
    suspend fun allChapters(): List<ChapterEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChapters(chapters: List<ChapterEntity>): List<Long>

    @Update
    suspend fun updateChapters(chapters: List<ChapterEntity>)

    @Query("DELETE FROM chapters WHERE id IN (:ids)")
    suspend fun deleteChapters(ids: Collection<Long>)

    @Query("SELECT * FROM chapters WHERE read = 0 AND id IN (:ids)")
    suspend fun unreadChapters(ids: Collection<Long>): List<ChapterEntity>

    @Query("UPDATE chapters SET read = :read WHERE id IN (:ids)")
    suspend fun setRead(ids: Collection<Long>, read: Boolean)

    @Query("UPDATE chapters SET bookmarked = :bookmarked WHERE id IN (:ids)")
    suspend fun setBookmarked(ids: Collection<Long>, bookmarked: Boolean)

    @Query("UPDATE chapters SET lastPageRead = :page, lastReadAt = :at, read = (read OR :finished), isNew = 0 WHERE id = :id")
    suspend fun saveProgress(id: Long, page: Int, at: Long, finished: Boolean)

    @Query("UPDATE catalog_items SET savedChapterCount = :count WHERE id = :itemId AND savedChapterCount != :count")
    suspend fun snapshotChapterCount(itemId: Long, count: Int)

    /** Migration: read state, bookmark and page written together, so undo can restore all three as one value. */
    @Query("UPDATE chapters SET read = :read, bookmarked = :bookmarked, lastPageRead = :page WHERE id = :id")
    suspend fun setChapterState(id: Long, read: Boolean, bookmarked: Boolean, page: Int)

    /** Migration with history: also carries the reading timestamp so History preserves migrated entries. */
    @Query("UPDATE chapters SET read = :read, bookmarked = :bookmarked, lastPageRead = :page, lastReadAt = COALESCE(:lastReadAt, lastReadAt) WHERE id = :id")
    suspend fun setChapterStateWithHistory(id: Long, read: Boolean, bookmarked: Boolean, page: Int, lastReadAt: Long?)

    @Query("UPDATE chapters SET downloaded = :downloaded, localPath = :path WHERE id = :id")
    suspend fun setDownloaded(id: Long, downloaded: Boolean, path: String?): Int

    @Query("UPDATE chapters SET isNew = 0 WHERE itemId = :itemId AND isNew <> 0")
    suspend fun clearNew(itemId: Long)

    @Query("SELECT COUNT(*) FROM chapters WHERE isNew = 1")
    fun observeNewCount(): Flow<Int>

    /** New unread chapters of favourites, newest first; a local projection, so the widget works without a network. */
    @Query(
        "SELECT c.id AS chapterId, c.itemId AS entryId, i.title AS title, c.name AS chapter, i.coverUrl AS coverUrl, " +
            "CASE WHEN c.uploadDate > 0 THEN c.uploadDate ELSE c.fetchedAt END AS uploadedAt " +
            "FROM chapters c JOIN catalog_items i ON i.id = c.itemId " +
            "WHERE c.isNew = 1 AND c.read = 0 AND i.favorite = 1 ORDER BY uploadedAt DESC LIMIT :limit",
    )
    fun observeNewChapterRows(limit: Int): Flow<List<NewChapterRow>>

    @Query(
        "SELECT c.*, i.title AS itemTitle, i.coverUrl AS coverUrl, i.sourceId AS sourceId FROM chapters c " +
            "JOIN catalog_items i ON i.id = c.itemId WHERE c.lastReadAt IS NOT NULL ORDER BY c.lastReadAt DESC LIMIT 300",
    )
    fun observeHistory(): Flow<List<HistoryRow>>

    @Query("SELECT itemId, COUNT(*) AS total, SUM(read) AS completed FROM chapters WHERE itemId IN (:ids) GROUP BY itemId")
    suspend fun chapterProgress(ids: Set<Long>): List<ChapterProgressRow>

    @Query(
        "SELECT c.*, i.title AS itemTitle, i.coverUrl AS coverUrl, i.sourceId AS sourceId FROM chapters c " +
            "JOIN catalog_items i ON i.id = c.itemId WHERE c.isNew = 1 ORDER BY c.fetchedAt DESC LIMIT 300",
    )
    fun observeUpdates(): Flow<List<HistoryRow>>

    @Query("UPDATE chapters SET lastReadAt = NULL WHERE id = :id")
    suspend fun removeHistory(id: Long)

    @Query("UPDATE chapters SET lastReadAt = NULL")
    suspend fun clearHistory()

    @Query("UPDATE chapters SET lastReadAt = NULL WHERE itemId = :itemId")
    suspend fun removeHistoryOfItem(itemId: Long)

    @Query("SELECT * FROM catalog_items WHERE id IN (:ids)")
    suspend fun items(ids: Collection<Long>): List<CatalogItemEntity>

    @Query("SELECT * FROM chapters WHERE downloaded = 1")
    suspend fun downloadedChapters(): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE downloaded = 1 AND read = 1")
    suspend fun downloadedRead(): List<ChapterEntity>
}

data class DownloadProgressRow(
    val status: String,
    val fraction: Float?,
    val createdAt: Long,
    val count: Int,
)

@Dao
interface DownloadDao {
    @Query(
        """
        SELECT status,
               CASE WHEN pagesTotal > 0 THEN pagesDone * 1.0 / pagesTotal
                    WHEN bytesTotal > 0 THEN bytesDownloaded * 1.0 / bytesTotal END AS fraction,
               createdAt, 1 AS count
        FROM downloads WHERE status IN ('RUNNING','QUEUED','PAUSED','NEEDS_SOLVE')
        UNION ALL
        SELECT 'FAILED', NULL, 0, COUNT(*) FROM downloads WHERE status = 'FAILED'
        UNION ALL
        SELECT 'DONE', NULL, 0, COUNT(*) FROM downloads WHERE status = 'DONE'
          AND updatedAt >= (SELECT MIN(createdAt) FROM downloads WHERE status IN ('RUNNING','QUEUED','PAUSED','NEEDS_SOLVE'))
        """,
    )
    fun observeProgress(): Flow<List<DownloadProgressRow>>

    @Query("SELECT COALESCE(MIN(retryAt), -1) FROM downloads WHERE status = 'QUEUED'")
    fun observeEarliestQueued(): Flow<Long>

    @Query("SELECT * FROM downloads ORDER BY CASE status WHEN 'RUNNING' THEN 0 WHEN 'NEEDS_SOLVE' THEN 1 WHEN 'QUEUED' THEN 2 WHEN 'PAUSED' THEN 3 WHEN 'FAILED' THEN 4 ELSE 5 END, priority DESC, createdAt, id")
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query(
        """
        SELECT * FROM downloads
        WHERE status NOT IN ('DONE','CANCELLED') OR id IN (
            SELECT id FROM downloads WHERE status IN ('DONE','CANCELLED')
            ORDER BY updatedAt DESC, id DESC LIMIT :historyLimit
        )
        ORDER BY CASE status WHEN 'RUNNING' THEN 0 WHEN 'NEEDS_SOLVE' THEN 1 WHEN 'QUEUED' THEN 2 WHEN 'PAUSED' THEN 3 WHEN 'FAILED' THEN 4 ELSE 5 END,
                 priority DESC, createdAt, id
        """,
    )
    fun observeQueue(historyLimit: Int): Flow<List<DownloadTaskEntity>>

    /** Queued tasks in the order they should run, whose retry time has passed. */
    @Query("SELECT * FROM downloads WHERE status = 'QUEUED' AND retryAt <= :now ORDER BY priority DESC, createdAt, id LIMIT :limit")
    suspend fun nextQueued(limit: Int, now: Long): List<DownloadTaskEntity>

    /** Next queued task whose source is not busy ([busy] may be empty) and whose retry time has passed. */
    @Query(
        "SELECT * FROM downloads WHERE status = 'QUEUED' AND retryAt <= :now AND id NOT IN (:attempts) AND (sourceId IS NULL OR sourceId NOT IN (:busy)) " +
            "ORDER BY priority DESC, createdAt, id LIMIT 1",
    )
    suspend fun nextQueuedExcluding(busy: Collection<Long>, attempts: Collection<Long>, now: Long): DownloadTaskEntity?

    /**
     * Next queued task from a source that has nothing running. Used first, so one source cannot take every worker
     * slot while another source waits; the busy-source query above remains the fallback.
     */
    @Query(
        "SELECT * FROM downloads WHERE status = 'QUEUED' AND retryAt <= :now AND id NOT IN (:attempts) AND (sourceId IS NULL OR sourceId NOT IN (:active)) " +
            "ORDER BY priority DESC, createdAt, id LIMIT 1",
    )
    suspend fun nextQueuedFromOtherSources(active: Collection<Long>, attempts: Collection<Long>, now: Long): DownloadTaskEntity?

    /** When the next delayed retry becomes ready, or null when nothing is waiting for a server's Retry-After. */
    @Query("SELECT MIN(retryAt) FROM downloads WHERE status = 'QUEUED' AND retryAt > :now")
    suspend fun nextRetryAt(now: Long): Long?

    @Query("SELECT * FROM downloads WHERE status IN (:statuses)")
    suspend fun withStatus(statuses: Collection<String>): List<DownloadTaskEntity>

    @Query("SELECT * FROM downloads WHERE itemId = :entryId AND kind = 'BOOK' ORDER BY id DESC LIMIT 5")
    fun observeBookTasksForEntry(entryId: Long): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM downloads WHERE itemId = :entryId AND kind = 'BOOK' AND status = 'DONE' AND destPath IS NOT NULL ORDER BY id DESC LIMIT 5")
    suspend fun doneBookTasksForEntry(entryId: Long): List<DownloadTaskEntity>

    @Query("SELECT * FROM downloads WHERE kind = 'BOOK' AND url = :url AND status = 'FAILED' LIMIT 1")
    suspend fun failedForUrl(url: String): DownloadTaskEntity?

    @Query("SELECT * FROM downloads WHERE status = 'RUNNING'")
    suspend fun running(): List<DownloadTaskEntity>

    @Query("SELECT COALESCE(MAX(priority), 0) FROM downloads WHERE status IN ('QUEUED','PAUSED')")
    suspend fun maxPriority(): Int

    @Query("UPDATE downloads SET priority = :priority, updatedAt = :at WHERE id IN (:ids)")
    suspend fun setPriority(ids: Collection<Long>, priority: Int, at: Long)

    /** Back to the queue after a transient error, counting the attempt. */
    @Query("UPDATE downloads SET status = 'QUEUED', attempts = :attempts, error = :error, updatedAt = :at, retryAt = 0 WHERE id = :id")
    suspend fun requeue(id: Long, attempts: Int, error: String?, at: Long)

    /** Back to the queue no earlier than [retryAt] (a server's Retry-After, or an exponential wait). */
    @Query("UPDATE downloads SET status = 'QUEUED', attempts = :attempts, error = :error, updatedAt = :at, retryAt = :retryAt WHERE id = :id")
    suspend fun requeueAt(id: Long, attempts: Int, error: String?, at: Long, retryAt: Long)

    @Query("SELECT * FROM downloads WHERE itemId = :itemId AND status IN ('QUEUED','RUNNING','PAUSED','NEEDS_SOLVE','FAILED') ORDER BY priority DESC, createdAt, id")
    fun observeActiveForItem(itemId: Long): Flow<List<DownloadTaskEntity>>

    /** Manual retry: failed, paused, needs-solve or cancelled tasks go back to the queue with a fresh retry budget. */
    @Query("UPDATE downloads SET status = 'QUEUED', attempts = 0, error = NULL, updatedAt = :at, retryAt = 0 WHERE id IN (:ids) AND status IN ('PAUSED','NEEDS_SOLVE','FAILED','CANCELLED')")
    suspend fun restart(ids: Collection<Long>, at: Long)

    @Query("UPDATE downloads SET status = 'NEEDS_SOLVE', error = :error, updatedAt = :at WHERE sourceId = :sourceId AND status = 'QUEUED'")
    suspend fun pauseSourceForSolve(sourceId: Long, error: String?, at: Long): Int

    @Query("UPDATE downloads SET status = 'QUEUED', attempts = 0, error = NULL, updatedAt = :at, retryAt = 0 WHERE sourceId = :sourceId AND status = 'NEEDS_SOLVE'")
    suspend fun resumeSolvedForSource(sourceId: Long, at: Long): Int

    @Query("UPDATE downloads SET status = 'QUEUED', attempts = 0, error = NULL, updatedAt = :at, retryAt = 0 WHERE id = :id AND status = 'NEEDS_SOLVE'")
    suspend fun resumeSolvedTask(id: Long, at: Long): Int

    @Query("SELECT id FROM downloads WHERE status = :status")
    suspend fun idsWithStatus(status: String): List<Long>

    @Query("SELECT COUNT(*) FROM downloads WHERE status = 'DONE' AND updatedAt >= :since")
    suspend fun doneSince(since: Long): Int

    /** Drops tasks that finished long ago: the list and its history table must not grow forever. */
    @Query("DELETE FROM downloads WHERE status IN ('DONE','CANCELLED') AND updatedAt < :before")
    suspend fun deleteFinishedBefore(before: Long): Int

    @Query("SELECT * FROM downloads WHERE chapterId IN (:chapterIds) AND status IN ('QUEUED','RUNNING','PAUSED','FAILED')")
    suspend fun pendingForChapters(chapterIds: Collection<Long>): List<DownloadTaskEntity>

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun get(id: Long): DownloadTaskEntity?

    /**
     * Marks a task done only while it still runs: a cancel between the last progress check and this write must not
     * resurrect the task and put the cancelled file into the library. Returns the number of rows changed.
     */
    @Query(
        "UPDATE downloads SET status = 'DONE', destPath = :path, pagesDone = :pagesDone, pagesTotal = :pagesTotal, " +
            "error = NULL, updatedAt = :at WHERE id = :id AND status = 'RUNNING'",
    )
    suspend fun complete(id: Long, path: String?, pagesDone: Int, pagesTotal: Int, at: Long): Int

    @Query("UPDATE downloads SET destPath = :path, pagesDone = :pages, pagesTotal = :pages WHERE id = :id AND status = 'RUNNING'")
    suspend fun recordChapterPublication(id: Long, path: String, pages: Int): Int

    @Query(
        "UPDATE downloads SET status = 'DONE', destPath = :path, pagesDone = :pages, pagesTotal = :pages, " +
            "error = NULL, updatedAt = :at WHERE id = :id AND status IN ('RUNNING','QUEUED','FAILED')",
    )
    suspend fun completeChapter(id: Long, path: String, pages: Int, at: Long): Int

    @Query("SELECT * FROM downloads WHERE kind = 'CHAPTER' AND destPath IS NOT NULL AND status IN ('RUNNING','QUEUED','FAILED')")
    suspend fun pendingChapterPublications(): List<DownloadTaskEntity>

    @Query(
        "SELECT downloads.* FROM downloads JOIN chapters ON chapters.id = downloads.chapterId " +
            "WHERE downloads.status = 'DONE' AND downloads.destPath IS NOT NULL AND chapters.downloaded = 0",
    )
    suspend fun completedChaptersWithoutIndex(): List<DownloadTaskEntity>

    @Query(
        "UPDATE downloads SET status = 'FAILED', destPath = NULL, pagesDone = 0, updatedAt = :at " +
            "WHERE id = (SELECT MAX(id) FROM downloads WHERE chapterId = :chapterId AND destPath = :path AND status = 'DONE') " +
            "AND NOT EXISTS(SELECT 1 FROM downloads pending WHERE pending.chapterId = :chapterId " +
            "AND pending.status IN ('QUEUED','RUNNING','PAUSED','FAILED'))",
    )
    suspend fun invalidateChapterFile(chapterId: Long, path: String, at: Long)

    @Insert
    suspend fun insert(task: DownloadTaskEntity): Long

    @Update
    suspend fun update(task: DownloadTaskEntity)

    @Query("UPDATE downloads SET status = :status, error = :error, updatedAt = :at WHERE id IN (:ids)")
    suspend fun setStatus(ids: Collection<Long>, status: String, error: String?, at: Long)

    @Query("UPDATE downloads SET status = :to, updatedAt = :at WHERE status IN (:from)")
    suspend fun moveAll(from: List<String>, to: String, at: Long)

    /** Like [moveAll], replacing the message shown with the tasks ([error] null clears it). */
    @Query("UPDATE downloads SET status = :to, error = :error, updatedAt = :at WHERE status IN (:from)")
    suspend fun moveAllWithError(from: List<String>, to: String, error: String?, at: Long)

    @Query("UPDATE downloads SET bytesDownloaded = :done, bytesTotal = :total, pagesDone = :pagesDone, pagesTotal = :pagesTotal, updatedAt = :at WHERE id = :id AND status = 'RUNNING'")
    suspend fun progress(id: Long, done: Long, total: Long, pagesDone: Int, pagesTotal: Int, at: Long)

    @Query("DELETE FROM downloads WHERE status IN ('DONE','CANCELLED')")
    suspend fun clearFinished()

    @Query("DELETE FROM downloads WHERE id IN (:ids)")
    suspend fun delete(ids: Collection<Long>)

    @Query("SELECT COUNT(*) FROM downloads WHERE status IN ('QUEUED','RUNNING')")
    suspend fun activeCount(): Int

    @Query("SELECT * FROM downloads WHERE chapterId = :chapterId AND status IN ('QUEUED','RUNNING','PAUSED') LIMIT 1")
    suspend fun activeForChapter(chapterId: Long): DownloadTaskEntity?

    @Query("SELECT * FROM downloads WHERE kind = 'BOOK' AND url = :url AND status IN ('QUEUED','RUNNING','PAUSED') LIMIT 1")
    suspend fun activeForUrl(url: String): DownloadTaskEntity?
}

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: ReadingSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<ReadingSessionEntity>)

    @Query("SELECT * FROM reading_sessions ORDER BY startedAt")
    suspend fun all(): List<ReadingSessionEntity>

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM reading_sessions WHERE bookId = :bookId")
    suspend fun timeForBook(bookId: Long): Long

    @Query("SELECT * FROM reading_sessions WHERE hidden = 0 ORDER BY startedAt DESC LIMIT :limit")
    fun observeVisible(limit: Int): Flow<List<ReadingSessionEntity>>

    @Query("SELECT * FROM reading_sessions ORDER BY startedAt")
    fun observeAll(): Flow<List<ReadingSessionEntity>>

    @Query("UPDATE reading_sessions SET hidden = 1 WHERE bookId = :bookId")
    suspend fun hideBook(bookId: Long)

    @Query("UPDATE reading_sessions SET hidden = 1 WHERE catalogItemId = :itemId")
    suspend fun hideCatalogItem(itemId: Long)

    @Query("UPDATE reading_sessions SET hidden = 1")
    suspend fun hideAll()

    @Query("DELETE FROM reading_sessions")
    suspend fun deleteAll()
}

@Dao
interface OcrCacheDao {
    @Query("SELECT * FROM ocr_cache WHERE `key` = :key")
    suspend fun get(key: String): OcrCacheEntity?

    @Upsert
    suspend fun put(entry: OcrCacheEntity)

    @Query("DELETE FROM ocr_cache")
    suspend fun clear()

    @Query("DELETE FROM ocr_cache WHERE `key` = :key")
    suspend fun remove(key: String)

    @Query("DELETE FROM ocr_cache WHERE at < :before")
    suspend fun deleteBefore(before: Long)

    /** Keeps the [keep] newest entries (pages read recently). */
    @Query("DELETE FROM ocr_cache WHERE `key` NOT IN (SELECT `key` FROM ocr_cache ORDER BY at DESC LIMIT :keep)")
    suspend fun trimTo(keep: Int)
}

/** A tracking entry with the title of the online library it belongs to (2.0.1). */
data class TrackWithItem(
    @Embedded val track: TrackEntity,
    val itemTitle: String,
    val itemCover: String?,
    val itemFavorite: Boolean,
    val isBook: Boolean,
)

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks WHERE itemId = :itemId ORDER BY service")
    fun observe(itemId: Long): Flow<List<TrackEntity>>

    /** Every tracked title with its online library entry, the latest change first (the profile's Tracking tab). */
    @Query(
        "SELECT tracks.*, COALESCE(catalog_items.title, books.title) AS itemTitle, " +
            "COALESCE(catalog_items.coverUrl, books.coverPath) AS itemCover, " +
            "COALESCE(catalog_items.favorite, 1) AS itemFavorite, (tracks.bookId IS NOT NULL) AS isBook " +
            "FROM tracks LEFT JOIN catalog_items ON catalog_items.id = tracks.itemId " +
            "LEFT JOIN books ON books.id = tracks.bookId " +
            "WHERE catalog_items.id IS NOT NULL OR books.id IS NOT NULL ORDER BY tracks.updatedAt DESC",
    )
    fun observeWithItems(): Flow<List<TrackWithItem>>

    @Query("SELECT * FROM tracks WHERE bookId = :bookId ORDER BY service")
    fun observeBook(bookId: Long): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE bookId = :bookId ORDER BY service")
    suspend fun forBook(bookId: Long): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE bookId = :bookId AND service = :service")
    suspend fun getBook(bookId: Long, service: Int): TrackEntity?

    @Query("SELECT * FROM tracks WHERE itemId = :itemId ORDER BY service")
    suspend fun forItem(itemId: Long): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :id")
    suspend fun byId(id: Long): TrackEntity?

    @Query("SELECT * FROM tracks WHERE itemId = :itemId AND service = :service")
    suspend fun get(itemId: Long, service: Int): TrackEntity?

    /** The reader's own entry of a tracker title, used by the tracker title page to show private fields. */
    @Query("SELECT * FROM tracks WHERE service = :service AND remoteId = :remoteId ORDER BY (itemId IS NULL), updatedAt DESC, id LIMIT 1")
    suspend fun byRemote(service: Int, remoteId: Long): TrackEntity?

    @Query("SELECT * FROM tracks")
    suspend fun all(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE pending = 1")
    suspend fun pending(): List<TrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(track: TrackEntity): Long

    @Update
    suspend fun update(track: TrackEntity)

    @Query("DELETE FROM tracks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface RemoteBookBindingDao {
    @Query("SELECT * FROM remote_book_bindings WHERE bookId = :bookId")
    suspend fun get(bookId: Long): RemoteBookBindingEntity?

    @Query("SELECT * FROM remote_book_bindings WHERE sourceId = :sourceId AND remoteItemId = :remoteItemId LIMIT 1")
    suspend fun findByRemote(sourceId: Long, remoteItemId: String): RemoteBookBindingEntity?

    @Query("SELECT * FROM remote_book_bindings WHERE sourceId = :sourceId")
    suspend fun bySource(sourceId: Long): List<RemoteBookBindingEntity>

    @Query("SELECT * FROM remote_book_bindings")
    suspend fun all(): List<RemoteBookBindingEntity>

    @Upsert
    suspend fun upsert(binding: RemoteBookBindingEntity)

    @Query("UPDATE remote_book_bindings SET lastSyncedPosMs = :posMs, lastSyncedAt = :at WHERE bookId = :bookId")
    suspend fun recordSync(bookId: Long, posMs: Long, at: Long)

    @Query("DELETE FROM remote_book_bindings WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)

    @Query("DELETE FROM remote_book_bindings WHERE sourceId = :sourceId")
    suspend fun deleteForSource(sourceId: Long)
}

@Dao
interface AudioSubscriptionDao {
    @Query("SELECT * FROM audio_subscriptions ORDER BY title COLLATE NOCASE")
    fun observe(): Flow<List<AudioSubscriptionEntity>>

    @Query("SELECT * FROM audio_subscriptions WHERE enabled = 1 ORDER BY lastCheckedAt, id")
    suspend fun enabled(): List<AudioSubscriptionEntity>

    @Query("SELECT * FROM audio_subscriptions")
    suspend fun all(): List<AudioSubscriptionEntity>

    @Query("SELECT * FROM audio_subscriptions WHERE id = :id")
    suspend fun get(id: Long): AudioSubscriptionEntity?

    @Query("SELECT * FROM audio_subscriptions WHERE feedUrl = :url LIMIT 1")
    suspend fun byFeedUrl(url: String): AudioSubscriptionEntity?

    @Upsert
    suspend fun upsert(row: AudioSubscriptionEntity): Long

    /** The conditional-request state after a refresh, also written for a 304. */
    @Query("UPDATE audio_subscriptions SET etag = :etag, lastModified = :modified, lastCheckedAt = :at WHERE id = :id")
    suspend fun setChecked(id: Long, etag: String?, modified: String?, at: Long)

    @Query("UPDATE audio_subscriptions SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM audio_subscriptions WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface FolderSyncBaseDao {
    @Query("SELECT * FROM folder_sync_bases WHERE targetId = :targetId")
    suspend fun forTarget(targetId: String): List<FolderSyncBaseEntity>

    @Query("SELECT * FROM folder_sync_bases WHERE folderId = :folderId")
    suspend fun forFolder(folderId: String): List<FolderSyncBaseEntity>

    @Upsert
    suspend fun upsert(base: FolderSyncBaseEntity)

    @Query("DELETE FROM folder_sync_bases WHERE targetId = :targetId AND folderId = :folderId")
    suspend fun delete(targetId: String, folderId: String)

    @Query("DELETE FROM folder_sync_bases")
    suspend fun clear()
}

/** Character/term/place notes. [observe] with a null book filter watches every note. */
@Dao
interface GlossaryDao {
    @Query("SELECT * FROM glossary_entries WHERE (:bookId IS NULL OR bookId = :bookId) ORDER BY updatedAt DESC, id DESC")
    fun observe(bookId: Long?): Flow<List<GlossaryEntryEntity>>

    @Query("SELECT * FROM glossary_entries ORDER BY updatedAt DESC, id DESC")
    suspend fun all(): List<GlossaryEntryEntity>

    @Query("SELECT * FROM glossary_entries WHERE id = :id")
    suspend fun get(id: Long): GlossaryEntryEntity?

    @Query("SELECT * FROM glossary_entries WHERE bookId = :bookId")
    suspend fun forBook(bookId: Long): List<GlossaryEntryEntity>

    @Query("SELECT * FROM glossary_entries WHERE bookId = :bookId OR bookId IS NULL")
    suspend fun forBookAndGlobal(bookId: Long): List<GlossaryEntryEntity>

    @Query("SELECT * FROM glossary_entries WHERE bookId IS NULL")
    suspend fun globalOnly(): List<GlossaryEntryEntity>

    @Insert
    suspend fun insert(entry: GlossaryEntryEntity): Long

    @Update
    suspend fun update(entry: GlossaryEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<GlossaryEntryEntity>)

    @Query("DELETE FROM glossary_entries WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM glossary_entries WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)

    @Query("DELETE FROM glossary_entries")
    suspend fun clear()
}

/** Only the light stamp is read before a rebuild, so deciding what changed does not load every indexed text. */
data class IndexStamp(val key: String, val updatedAt: Long)

@Dao
interface IndexedTextDao {
    /**
     * Full-text match over indexed content. Raw query, like the library's title search: Room's SQL parser does not
     * understand FTS `MATCH`, while SQLite does. The caller passes an already escaped FTS expression as argument 0.
     */
    @RawQuery
    suspend fun search(query: SupportSQLiteQuery): List<IndexedTextEntity>

    @Query("SELECT * FROM indexed_text ORDER BY key")
    suspend fun all(): List<IndexedTextEntity>

    @Query("SELECT `key`, updatedAt FROM indexed_text")
    suspend fun stamps(): List<IndexStamp>

    @Upsert
    suspend fun upsertAll(rows: List<IndexedTextEntity>)

    @Query("DELETE FROM indexed_text WHERE `key` IN (:keys)")
    suspend fun deleteKeys(keys: Collection<String>)

    @Query("DELETE FROM indexed_text WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)

    @Query("DELETE FROM indexed_text")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM indexed_text")
    fun observeCount(): Flow<Int>

    @Query(
        "SELECT COUNT(DISTINCT bookId) AS books, COUNT(*) AS sections, " +
            "COALESCE(SUM(LENGTH(text)), 0) AS chars, " +
            "COALESCE(SUM(CASE WHEN source = 'OCR' THEN 1 ELSE 0 END), 0) AS ocrSections " +
            "FROM indexed_text WHERE `key` LIKE 'O:%' OR `key` LIKE 'T:%'",
    )
    suspend fun externalStats(): IndexedTextStatsRow
}

data class IndexedTextStatsRow(
    val books: Int,
    val sections: Int,
    val chars: Long,
    val ocrSections: Int,
)

data class BookRatingRow(
    val id: Long,
    val title: String,
    val authorsText: String,
    val coverPath: String?,
    val rating: Int,
    val addedAt: Long,
    val metaUpdatedAt: Long,
)

@Dao
interface RatingDao {
    @Query("SELECT * FROM rating_tiers ORDER BY position ASC, id ASC")
    fun observeTiers(): Flow<List<RatingTierEntity>>

    @Query("SELECT * FROM rating_tiers ORDER BY position ASC, id ASC")
    suspend fun tiers(): List<RatingTierEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTier(tier: RatingTierEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTiers(tiers: List<RatingTierEntity>)

    @Update
    suspend fun updateTier(tier: RatingTierEntity)

    @Query("UPDATE rating_tiers SET position = :position WHERE id = :id")
    suspend fun setTierPosition(id: Long, position: Int)

    @Query("DELETE FROM rating_tiers WHERE id = :id")
    suspend fun deleteTier(id: Long)

    @Query("DELETE FROM rating_tiers")
    suspend fun clearTiers()

    @Query("SELECT * FROM work_ratings")
    fun observeRatings(): Flow<List<WorkRatingEntity>>

    @Query("SELECT * FROM work_ratings WHERE workKey = :workKey")
    suspend fun getRating(workKey: String): WorkRatingEntity?

    @Query("SELECT * FROM work_ratings WHERE workKey IN (:workKeys)")
    suspend fun getRatings(workKeys: List<String>): List<WorkRatingEntity>

    @Upsert
    suspend fun upsertRating(rating: WorkRatingEntity)

    @Upsert
    suspend fun upsertRatings(ratings: List<WorkRatingEntity>)

    @Query("DELETE FROM work_ratings WHERE workKey = :workKey")
    suspend fun deleteRating(workKey: String)

    @Query("DELETE FROM work_ratings WHERE workKey IN (:workKeys)")
    suspend fun deleteRatings(workKeys: List<String>)

    @Query("UPDATE work_ratings SET tierId = NULL, tierPosition = 0, updatedAt = :at WHERE tierId = :tierId")
    suspend fun unassignTier(tierId: Long, at: Long)

    @Query("SELECT COALESCE(MAX(tierPosition), -1) + 1 FROM work_ratings WHERE tierId = :tierId")
    suspend fun nextPositionInTier(tierId: Long): Int
}

@Dao
interface CatalogExternalMetadataDao {
    @Query("SELECT * FROM catalog_external_metadata WHERE entryId = :entryId")
    fun observe(entryId: Long): Flow<CatalogExternalMetadataEntity?>

    @Query("SELECT * FROM catalog_external_metadata WHERE entryId = :entryId")
    suspend fun get(entryId: Long): CatalogExternalMetadataEntity?

    @Upsert
    suspend fun upsert(entity: CatalogExternalMetadataEntity)

    @Query("DELETE FROM catalog_external_metadata WHERE entryId = :entryId")
    suspend fun delete(entryId: Long)
}
