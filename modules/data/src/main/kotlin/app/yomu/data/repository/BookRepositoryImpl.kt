package app.yomu.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import app.yomu.core.database.AuthorEntity
import app.yomu.core.database.BookAuthorCrossRef
import app.yomu.core.database.BookCollectionCrossRef
import app.yomu.core.database.BookEntity
import app.yomu.core.database.BookTagCrossRef
import app.yomu.core.database.ChapterProgressEntity
import app.yomu.core.database.CollectionEntity
import app.yomu.core.database.ReadingProgressEntity
import app.yomu.core.database.SeriesEntity
import app.yomu.core.database.TagEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.data.audio.AudiobookStore
import app.yomu.data.backup.FolderManifestCodec
import app.yomu.data.backup.FolderReadSyncGate
import app.yomu.data.backup.FolderRevisionCommit
import app.yomu.data.backup.FolderSnapshot
import app.yomu.data.book.FolderPageProof
import app.yomu.data.library.BookFiles
import app.yomu.data.library.CoverStore
import app.yomu.data.backup.BookFileSync
import app.yomu.domain.model.BatchMetadata
import app.yomu.domain.model.Book
import app.yomu.domain.model.BookCollection
import app.yomu.domain.model.BookFormat
import app.yomu.domain.model.LibraryQuery
import app.yomu.domain.model.LibrarySort
import app.yomu.domain.model.Locator
import app.yomu.domain.model.ReadingStatus
import app.yomu.domain.repository.BookRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

class BookRepositoryImpl(
    private val context: Context,
    private val db: YomuDatabase,
    private val covers: CoverStore,
    private val trash: app.yomu.data.backup.TrashStore? = null,
) : BookRepository {
    private val books = db.books()

    // Lightweight in-memory snapshot caches so BookDetailsScreen renders immediately on frame 0 without a skeleton flash.
    private val recentBooks = object : LinkedHashMap<Long, Book>(MAX_RECENT_BOOKS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Book>?): Boolean = size > MAX_RECENT_BOOKS
    }
    private val recentProgress = object : LinkedHashMap<Long, Locator>(MAX_RECENT_BOOKS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Locator>?): Boolean = size > MAX_RECENT_BOOKS
    }

    fun peekBook(id: Long): Book? = synchronized(recentBooks) { recentBooks[id] }
    fun peekProgress(id: Long): Locator? = synchronized(recentProgress) { recentProgress[id] }

    private fun cacheBook(book: Book) {
        synchronized(recentBooks) { recentBooks[book.id] = book }
    }

    private fun cacheBooks(list: List<Book>) {
        if (list.isEmpty()) return
        synchronized(recentBooks) { for (b in list) recentBooks[b.id] = b }
    }

    private fun cacheProgress(bookId: Long, locator: Locator) {
        synchronized(recentProgress) { recentProgress[bookId] = locator }
    }

    private fun evictBookCaches(ids: Collection<Long>) {
        synchronized(recentBooks) { for (id in ids) recentBooks.remove(id) }
        synchronized(recentProgress) { for (id in ids) recentProgress.remove(id) }
    }

    fun rawDb(): YomuDatabase = db

    class FolderReadSession internal constructor(val pages: List<FolderPageProof>, private val lease: java.io.Closeable) : java.io.Closeable {
        override fun close() = lease.close()
    }

    /** Hold until the reader closes so sync cannot remap positions under an active reader. */
    suspend fun beginFolderReading(bookId: Long): FolderReadSession? {
        val book = books.get(bookId) ?: return null
        if (book.format != "FOLDER" || book.fileHash?.let(FolderManifestCodec::validId) != true) return null
        val lease = FolderReadSyncGate.readerAfterClose(db)
        try {
            verifyFolderRevisionBeforeReading(bookId)
            val current = books.get(bookId) ?: throw java.io.IOException("Image folder no longer exists")
            if (current.fileHash != book.fileHash || current.uri != book.uri) throw java.io.IOException("Image folder changed while opening")
            val id = book.fileHash ?: throw java.io.IOException("Folder identity missing")
            val revision = FolderRevisionCommit.localRevision(db, id) ?: throw java.io.IOException("Folder page revision missing")
            return FolderReadSession(revision.pages.map { FolderPageProof(it.path, it.sha256, it.size) }, lease)
        } catch (e: Throwable) {
            lease.close()
            throw e
        }
    }

    /** Refuse to open a stable image folder if its saved locators reference an older page set. */
    suspend fun verifyFolderRevisionBeforeReading(bookId: Long) = withContext(Dispatchers.IO) {
        val book = books.get(bookId) ?: return@withContext
        val id = book.fileHash ?: return@withContext
        if (book.format != "FOLDER" || !FolderManifestCodec.validId(id)) return@withContext
        val revision = FolderRevisionCommit.localRevision(db, id)
            ?: throw java.io.IOException("Folder page revision is missing; restore a backup before reading: ${book.title}")
        val observed = FolderSnapshot.snapshot(context, Uri.parse(book.uri), id, book.title)
        if (observed.pages != revision.pages)
            throw java.io.IOException("Image folder changed; synchronize it before reading to preserve saved positions: ${book.title}")
        val current = books.get(bookId)
        if (current?.fileHash != id || current.uri != book.uri || FolderRevisionCommit.localRevision(db, id)?.pages != revision.pages)
            throw java.io.IOException("Image folder changed while opening; try again: ${book.title}")
    }

    /** Resolve UI positions only after acquiring the folder read lease: sync may have remapped them. */
    suspend fun resolveSavedPosition(bookId: Long, reference: String): Locator? {
        fun decode(json: String?): Locator? = json?.let {
            try { DataJson.decodeFromString(Locator.serializer(), it) } catch (e: Exception) { throw java.io.IOException("Saved position is invalid", e) }
        }
        val parts = reference.split(":")
        // N04 full-text hits use "i:<index key>" (H:id / N:id / W:id / O:book:section). The key is the stable
        // identity of saved text, so it resolves to the same live locator as the highlight/note/word list; OCR has
        // no locator and deliberately falls back to the book's saved position.
        if (parts.firstOrNull() == "i") {
            val key = parts.drop(1)
            val id = key.getOrNull(1)?.toLongOrNull()
            if (key.firstOrNull() in setOf("O", "T") && id == bookId && !key.getOrNull(2).isNullOrBlank()) return null
            val found = when (key.firstOrNull()) {
                "H" -> id?.let { db.annotations().highlight(it)?.takeIf { row -> row.bookId == bookId }?.let { true to it.locatorJson } }
                "N" -> id?.let { db.annotations().note(it)?.takeIf { row -> row.bookId == bookId }?.let { true to it.locatorJson } }
                "W" -> id?.let { db.words().get(it)?.takeIf { row -> row.bookId == bookId }?.let { true to it.locatorJson } }
                else -> null
            }
            if (found == null) throw java.io.IOException("Saved position no longer exists; reopen the list and try again")
            return decode(found.second)
        }
        if (parts.size != 3) throw java.io.IOException("Invalid saved position reference")
        val id = parts[1].toLongOrNull() ?: throw java.io.IOException("Invalid saved position reference")
        val createdAt = parts[2].toLongOrNull() ?: throw java.io.IOException("Invalid saved position reference")
        // Pair keeps "row exists but has no locator" distinct from "row is gone": a null locator is a valid saved
        // position (the reader opens the book at its own progress), while a missing row is an error.
        val found = when (parts[0]) {
            "h" -> db.annotations().highlight(id)?.takeIf { it.bookId == bookId && it.createdAt == createdAt }?.let { true to it.locatorJson }
            "n" -> db.annotations().note(id)?.takeIf { it.bookId == bookId && it.createdAt == createdAt }?.let { true to it.locatorJson }
            "b" -> db.annotations().bookmark(id)?.takeIf { it.bookId == bookId && it.createdAt == createdAt }?.let { true to it.locatorJson }
            "w" -> db.words().get(id)?.takeIf { it.bookId == bookId && it.createdAt == createdAt }?.let { true to it.locatorJson }
            else -> null
        } ?: throw java.io.IOException("Saved position no longer exists; reopen the list and try again")
        return decode(found.second)
    }

    fun buildQuery(q: LibraryQuery): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val sql = StringBuilder(
            if (q.sort == LibrarySort.GENRE) {
                "SELECT books.* FROM books " +
                    "LEFT JOIN (SELECT bt.bookId, MIN(t.name) AS genre FROM book_tags bt JOIN tags t ON t.id = bt.tagId GROUP BY bt.bookId) first_tag " +
                    "ON first_tag.bookId = books.id WHERE 1 = 1"
            } else {
                "SELECT books.* FROM books WHERE 1 = 1"
            },
        )
        val f = q.filter
        if (f.formats.isNotEmpty()) {
            sql.append(" AND books.format IN (").append(f.formats.joinToString(",") { "?" }).append(")")
            args.addAll(f.formats.map { it.name })
        }
        if (f.statuses.isNotEmpty()) {
            sql.append(" AND books.status IN (").append(f.statuses.joinToString(",") { "?" }).append(")")
            args.addAll(f.statuses.map { it.name })
        }
        f.language?.let {
            sql.append(" AND books.language = ?")
            args += it
        }
        f.tag?.let {
            sql.append(" AND books.id IN (SELECT bt.bookId FROM book_tags bt JOIN tags t ON t.id = bt.tagId WHERE t.name = ?)")
            args += it
        }
        f.collectionId?.let {
            sql.append(" AND books.id IN (SELECT bookId FROM book_collections WHERE collectionId = ?)")
            args += it
        }
        if (f.favoritesOnly) sql.append(" AND books.favorite = 1")
        val search = q.search.trim()
        if (search.isNotEmpty()) {
            // FTS operators must not reach the MATCH expression: a lone quote, "*" or "-" is a syntax error that
            // would crash the library screen. Tokens are quoted literally and prefix-matched.
            val terms = search.split(Regex("\\s+"))
                .map { it.replace("\"", "").trim() }
                .filter { it.isNotEmpty() }
            // LIKE treats % and _ as wildcards: a search for "50%" must not match everything.
            val like = "%" + search.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
            val likeColumns =
                "books.title LIKE ? ESCAPE '\\' OR books.authorsText LIKE ? ESCAPE '\\' OR books.seriesName LIKE ? ESCAPE '\\'" +
                    " OR books.description LIKE ? ESCAPE '\\'" +
                    " OR books.id IN (SELECT bt.bookId FROM book_tags bt JOIN tags t ON t.id = bt.tagId WHERE t.name LIKE ? ESCAPE '\\')"
            if (terms.isNotEmpty()) {
                val match = terms.joinToString(" ") { "\"$it\"*" }
                sql.append(" AND (books.id IN (SELECT rowid FROM books_fts WHERE books_fts MATCH ?) OR $likeColumns)")
                args += match
            } else {
                sql.append(" AND ($likeColumns)")
            }
            // title, authors, series, description and tag
            repeat(5) { args += like }
        }
        val dir = if (q.ascending) "ASC" else "DESC"
        // Every order is served by an index: the collated title/author indices and the (lastReadAt, addedAt) pair are
        // created in YomuDatabase.SORT_INDEX_SQL; Room's own indices cover the rest. COALESCE(lastReadAt, 0) was
        // dropped from the ORDER BY because NULL sorts exactly where 0 would in both directions, and the expression
        // could not use an index.
        val order = when (q.sort) {
            LibrarySort.TITLE -> "books.sortTitle COLLATE NOCASE $dir"
            LibrarySort.AUTHOR -> "books.authorsText COLLATE NOCASE $dir, books.seriesName, books.seriesIndex"
            LibrarySort.ADDED -> "books.addedAt $dir, books.id $dir"
            LibrarySort.LAST_READ -> "books.lastReadAt $dir, books.addedAt $dir"
            LibrarySort.GENRE -> "COALESCE(first_tag.genre, '') $dir, books.id $dir"
            LibrarySort.STATUS -> "books.status $dir, books.id $dir"
            LibrarySort.RATING -> "books.rating $dir, books.id $dir"
            LibrarySort.PROGRESS -> "books.progress $dir, books.id $dir"
        }
        sql.append(" ORDER BY ").append(order)
        return SimpleSQLiteQuery(sql.toString(), args.toTypedArray())
    }

    private suspend fun batchTags(ids: List<Long>): Map<Long, List<String>> {
        if (ids.isEmpty()) return emptyMap()
        val out = HashMap<Long, MutableList<String>>(ids.size)
        for (chunk in ids.distinct().chunked(SQL_IN_CHUNK)) {
            for (row in db.tags().tagsForBooks(chunk)) {
                out.getOrPut(row.bookId) { mutableListOf() }.add(row.name)
            }
        }
        return out
    }

    fun pagedBooks(query: LibraryQuery): Flow<PagingData<Book>> =
        // One page already fills several screens. Keeping placeholders enabled preserves exact scroll indices
        // when Room invalidates the PagingSource (e.g. saving progress on return from the reader).
        Pager(PagingConfig(pageSize = 60, initialLoadSize = 60, prefetchDistance = 30, enablePlaceholders = true)) {
            val delegate = books.pagingSource(buildQuery(query))
            object : androidx.paging.PagingSource<Int, Book>() {
                override val jumpingSupported: Boolean get() = delegate.jumpingSupported
                override val keyReuseSupported: Boolean get() = delegate.keyReuseSupported
                private val cb: () -> Unit = {
                    app.yomu.core.common.traceSection("Yomu.paging.invalidated") { invalidate() }
                }
                init {
                    delegate.registerInvalidatedCallback(cb)
                    registerInvalidatedCallback { delegate.unregisterInvalidatedCallback(cb); delegate.invalidate() }
                }
                override fun getRefreshKey(state: androidx.paging.PagingState<Int, Book>): Int? {
                    val anchor = state.anchorPosition ?: return null
                    return (anchor - state.config.initialLoadSize / 2).coerceAtLeast(0)
                }
                override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Book> {
                    val operation = if (params is LoadParams.Refresh) "Yomu.paging.refresh" else "Yomu.paging.page"
                    val result = app.yomu.core.common.traceWork(operation) { delegate.load(params) }
                    return when (val r = result) {
                        is LoadResult.Page -> {
                            val tagMap = batchTags(r.data.map { it.id })
                            val mapped = r.data.map { it.toDomain(tagMap[it.id].orEmpty()) }
                            cacheBooks(mapped)
                            LoadResult.Page(
                                data = mapped,
                                prevKey = r.prevKey,
                                nextKey = r.nextKey,
                                itemsBefore = r.itemsBefore,
                                itemsAfter = r.itemsAfter,
                            )
                        }
                        is LoadResult.Error -> LoadResult.Error(r.throwable)
                        is LoadResult.Invalid -> LoadResult.Invalid()
                    }
                }
            }
        }.flow

    override fun observeBooks(query: LibraryQuery): Flow<List<Book>> = books.observeRaw(buildQuery(query)).map { l ->
        val tagMap = batchTags(l.map { it.id })
        l.map { it.toDomain(tagMap[it.id].orEmpty()) }.also(::cacheBooks)
    }

    suspend fun getProgressMap(bookIds: Collection<Long>): Map<Long, Locator> {
        if (bookIds.isEmpty()) return emptyMap()
        val out = HashMap<Long, Locator>(bookIds.size)
        for (chunk in bookIds.distinct().chunked(SQL_IN_CHUNK)) {
            for (entity in db.progress().getAll(chunk)) {
                runCatching { entity.locatorJson.toLocator() }.getOrNull()?.let {
                    out[entity.bookId] = it
                    cacheProgress(entity.bookId, it)
                }
            }
        }
        return out
    }

    suspend fun allIdsAndCovers(): List<Pair<Long, String?>> =
        books.allIdsAndCovers().map { it.id to it.coverPath }

    private companion object {
        const val SQL_IN_CHUNK = 900
        const val MAX_RECENT_BOOKS = 128
    }

    override fun observeContinueReading(limit: Int): Flow<List<Book>> = books.observeContinue(limit).map { l ->
        l.map { it.toDomain() }.also(::cacheBooks)
    }

    override fun observeBook(id: Long): Flow<Book?> =
        kotlinx.coroutines.flow.combine(books.observe(id), db.tags().observeTagsFor(id)) { entity, tags ->
            entity?.toDomain(tags)?.also(::cacheBook)
        }

    /** Preserve selection order for series numbering. A book may have been deleted since selection. */
    suspend fun booksForBatchEdit(ids: List<Long>): List<Book> = withContext(Dispatchers.IO) {
        val byId = ids.chunked(SQL_IN_CHUNK).flatMap { books.getAll(it) }.associateBy { it.id }
        val tags = batchTags(ids)
        ids.mapNotNull { id -> byId[id]?.toDomain(tags[id].orEmpty()) }
    }

    override suspend fun getBook(id: Long): Book? = books.get(id)?.toDomain(db.tags().tagsFor(id))?.also(::cacheBook)

    suspend fun getEntity(id: Long): BookEntity? = books.get(id)

    fun observeCount(): Flow<Int> = books.observeCount()

    fun observeSeries(): Flow<List<String>> = db.authors().observeSeries()

    override suspend fun update(book: Book) {
        val e = books.get(book.id) ?: return
        db.withTransaction {
            books.update(
                e.copy(
                    title = book.title,
                    sortTitle = sortTitle(book.title),
                    authorsText = authorsToText(book.authors),
                    seriesName = book.series,
                    seriesIndex = book.seriesIndex,
                    language = book.language,
                    description = book.description,
                    publisher = book.publisher,
                    status = book.status.name,
                    isManga = book.isManga,
                    coverPath = book.coverPath,
                    rating = book.rating,
                ),
            )
            linkAuthors(book.id, book.authors)
            linkSeries(book.id, book.series)
        }
    }

    /** Inserts a newly imported book together with authors, series and tags. */
    suspend fun insert(entity: BookEntity, authors: List<String>, tags: List<String>): Long = db.withTransaction {
        val id = books.insert(entity)
        linkAuthors(id, authors)
        linkSeries(id, entity.seriesName)
        if (tags.isNotEmpty()) setTags(id, tags)
        id
    }

    private suspend fun linkAuthors(bookId: Long, authors: List<String>) {
        val dao = db.authors()
        dao.clear(bookId)
        val refs = authors.mapIndexedNotNull { i, name ->
            if (name.isBlank()) return@mapIndexedNotNull null
            val id = dao.byName(name)?.id ?: dao.insert(AuthorEntity(name = name)).takeIf { it > 0 } ?: dao.byName(name)?.id ?: return@mapIndexedNotNull null
            BookAuthorCrossRef(bookId, id, i)
        }
        if (refs.isNotEmpty()) dao.link(refs)
    }

    private suspend fun linkSeries(bookId: Long, series: String?) {
        if (series.isNullOrBlank()) {
            books.get(bookId)?.let { if (it.seriesId != null) books.update(it.copy(seriesId = null)) }
            return
        }
        val dao = db.authors()
        val id = dao.seriesByName(series)?.id ?: dao.insertSeries(SeriesEntity(name = series))
        books.get(bookId)?.let { if (it.seriesId != id) books.update(it.copy(seriesId = id)) }
    }

    override suspend fun setStatus(ids: Collection<Long>, status: ReadingStatus) {
        if (ids.isEmpty()) return
        db.withTransaction { ids.distinct().chunked(SQL_IN_CHUNK).forEach { books.setStatus(it, status.name) } }
    }

    override suspend fun setFavorite(ids: Collection<Long>, favorite: Boolean) {
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction { ids.distinct().chunked(SQL_IN_CHUNK).forEach { books.setFavorite(it, favorite, now) } }
    }

    override suspend fun setRating(ids: Collection<Long>, rating: Int) {
        if (ids.isEmpty()) return
        val clamped = rating.coerceIn(0, 5)
        val now = System.currentTimeMillis()
        val distinctIds = ids.distinct()
        db.withTransaction {
            val ratingsDao = db.ratings()
            distinctIds.chunked(SQL_IN_CHUNK).forEach { chunk ->
                books.setRating(chunk, clamped, now)
                // D3: Batch-sync work_ratings in the same transaction, preserving any assigned tier.
                val keys = chunk.map { "book:$it" }
                val existingByKey = ratingsDao.getRatings(keys).associateBy { it.workKey }
                val toUpsert = ArrayList<app.yomu.core.database.WorkRatingEntity>(chunk.size)
                val toDelete = ArrayList<String>()
                for (bookId in chunk) {
                    val key = "book:$bookId"
                    val existing = existingByKey[key]
                    if (clamped == 0) {
                        if (existing != null) {
                            if (existing.tierId == null) {
                                toDelete += key
                            } else {
                                toUpsert += existing.copy(score100 = 0, updatedAt = now)
                            }
                        }
                    } else {
                        toUpsert += existing?.copy(score100 = clamped * 20, updatedAt = now)
                            ?: app.yomu.core.database.WorkRatingEntity(
                                workKey = key,
                                bookId = bookId,
                                score100 = clamped * 20,
                                updatedAt = now,
                            )
                    }
                }
                if (toDelete.isNotEmpty()) ratingsDao.deleteRatings(toDelete)
                if (toUpsert.isNotEmpty()) ratingsDao.upsertRatings(toUpsert)
            }
        }
    }

    /**
     * Applies the batch [edit] to the [list] of books (already in the order they are numbered in, see
     * [BatchMetadata.ordered]) in one transaction. Returns how many books changed.
     */
    suspend fun batchEdit(list: List<Book>, edit: BatchMetadata): Int = db.withTransaction {
        var changed = 0
        list.forEachIndexed { i, before ->
            val after = edit.applyTo(before, i)
            if (after == before) return@forEachIndexed
            if (after.copy(tags = before.tags) != before) update(after)
            if (after.tags != before.tags) setTags(before.id, after.tags)
            changed++
        }
        changed
    }

    suspend fun setManga(id: Long, manga: Boolean) = books.setManga(id, manga)

    override suspend fun delete(ids: Collection<Long>, deleteFiles: Boolean) {
        if (ids.isEmpty()) return
        val unique = ids.distinct()
        evictBookCaches(unique)
        val list = db.withTransaction {
            val found = unique.chunked(SQL_IN_CHUNK).flatMap { books.getAll(it) }
            if (trash != null && !deleteFiles) {
                for (b in found) {
                    val progress = db.progress().get(b.id)?.locatorJson?.let { runCatching { it.toLocator() }.getOrNull() }
                    if (b.isLinked || !android.net.Uri.parse(b.uri).scheme.equals("file", ignoreCase = true)) {
                        trash.recordBook(b, progress)
                    }
                }
            }
            unique.chunked(SQL_IN_CHUNK).forEach { books.delete(it) }
            // A6: Remove work_ratings bound to deleted books so recycled IDs never inherit old scores.
            val ratingsDao = db.ratings()
            unique.forEach { ratingsDao.deleteRating("book:$it") }
            found
        }
        list.forEach { b ->
            covers.delete(b.coverPath)
            BookFiles.convertedFile(context, b.id).delete()
            File(context.filesDir, "converted/${b.id}.epub").delete()
            File(context.filesDir, "audio_history/${b.id}.json").delete()
            File(context.cacheDir, "pages/book_${b.id}").deleteRecursively()
            File(context.cacheDir, "book-html/${b.id}.html").delete()
            File(context.cacheDir, "book-html/${b.id}.stamp").delete()
            File(context.filesDir, "reader-bg").listFiles()
                ?.filter { it.name.startsWith("book_${b.id}_") }
                ?.forEach { it.delete() }
            val uri = Uri.parse(b.uri)
            if (!b.isLinked && uri.scheme == "file") {
                File(uri.path!!).let { if (it.isDirectory) it.deleteRecursively() else it.delete() }
                // Offline copies of an online audiobook live next to its manifest.
                if (AudiobookStore.isManifest(b.uri)) AudiobookStore.downloadDirOf(File(uri.path!!)).deleteRecursively()
            } else if (deleteFiles && b.isLinked) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.onFailure { Timber.w(it, "Cannot delete ${b.uri}") }
            }
        }
        db.tags().prune()
    }

    override suspend fun saveProgress(bookId: Long, locator: Locator) = db.withTransaction {
        val now = System.currentTimeMillis()
        db.progress().upsert(ReadingProgressEntity(bookId, locator.toJson(), locator.totalProgression, now))
        books.updateProgress(bookId, locator.totalProgression, now)
        cacheProgress(bookId, locator)
    }

    override suspend fun getProgress(bookId: Long): Locator? =
        db.progress().get(bookId)?.locatorJson?.toLocator()?.also { cacheProgress(bookId, it) }

    override suspend fun saveChapterProgress(bookId: Long, chapter: Int, locator: Locator) {
        if (bookId <= 0 || chapter < 0) return
        db.chapterProgress().save(ChapterProgressEntity(bookId, chapter, locator.toJson(), System.currentTimeMillis()))
    }

    override suspend fun getChapterProgress(bookId: Long, chapter: Int): Locator? =
        db.chapterProgress().get(bookId, chapter)?.locatorJson?.toLocator()

    override suspend fun saveReaderSettings(bookId: Long, json: String?) = books.setReaderSettings(bookId, json, System.currentTimeMillis())

    /**
     * Points the book at a new file (used by the editor for "Replace original" when the format changes,
     * e.g. FB2 -> EPUB or CBR -> CBZ). Cached conversions and rendered pages are dropped.
     */
    suspend fun replaceFile(bookId: Long, file: File, format: BookFormat) {
        val e = books.get(bookId) ?: return
        val hash = updatedFileHash(file, e)
        books.update(e.copy(uri = Uri.fromFile(file).toString(), format = format.name, isLinked = false, fileSize = file.length(), fileHash = hash))
        invalidateCaches(bookId)
    }

    /**
     * Points a book whose file went missing or lost its permission at the document the user picked again.
     * Reading progress, notes and statistics stay attached to the book.
     */
    suspend fun relink(bookId: Long, uri: Uri) {
        val e = books.get(bookId) ?: return
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }.recoverCatching {
            context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val size = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.takeIf { l -> l >= 0 } }
        }.getOrNull() ?: e.fileSize
        books.update(e.copy(uri = uri.toString(), isLinked = true, fileSize = size))
        invalidateCaches(bookId)
    }

    /** Called after the content of a book file was rewritten in place. */
    suspend fun contentChanged(bookId: Long, file: File?) {
        if (file != null) {
            books.get(bookId)?.let { e ->
                val hash = updatedFileHash(file, e)
                books.update(e.copy(fileSize = file.length(), fileHash = hash))
            }
        }
        invalidateCaches(bookId)
    }

    private suspend fun updatedFileHash(file: File, book: BookEntity): String {
        val digest = file.inputStream().use { BookFileSync.digest(it) }
        book.fileHash?.takeIf(digest::matchesBookHash)?.let { return it }
        val legacy = books.byHash(digest.bookHash)
        return if (legacy == null || legacy.id == book.id) digest.bookHash else digest.collisionHash
    }

    fun invalidateCaches(bookId: Long) = BookFiles.invalidate(context, bookId)

    private val coverMutex = Mutex()

    suspend fun setCover(bookId: Long, bytes: ByteArray): String? = coverMutex.withLock {
        val path = covers.save("b$bookId", bytes) ?: return@withLock null
        books.setCover(bookId, path)
        path
    }

    /** Atomically saves a fallback cover only if the book still has no valid local cover under [coverMutex]. */
    suspend fun setCoverIfMissing(bookId: Long, bytes: ByteArray): String? = coverMutex.withLock {
        if (bytes.isEmpty()) return@withLock null
        val current = books.get(bookId) ?: return@withLock null
        val existing = current.coverPath?.let { File(it) }
        if (existing != null && existing.isFile && existing.length() > 0L) return@withLock null
        val path = covers.save("b$bookId", bytes) ?: return@withLock null
        books.setCover(bookId, path)
        path
    }

    override fun observeCollections(): Flow<List<BookCollection>> =
        db.collections().observeBookCollections().map { l -> l.map { BookCollection(it.id, it.name, it.count) } }

    override suspend fun createCollection(name: String): Long = db.collections().insert(CollectionEntity(name = name.trim()))
    override suspend fun renameCollection(id: Long, name: String) = db.collections().rename(id, name.trim())
    override suspend fun deleteCollection(id: Long) = db.collections().delete(id)
    override suspend fun addToCollection(bookIds: Collection<Long>, collectionId: Long) =
        db.collections().add(bookIds.map { BookCollectionCrossRef(it, collectionId) })
    override suspend fun removeFromCollection(bookIds: Collection<Long>, collectionId: Long) {
        if (bookIds.isEmpty()) return
        db.withTransaction {
            bookIds.distinct().chunked(SQL_IN_CHUNK).forEach { db.collections().remove(it, collectionId) }
        }
    }
    suspend fun collectionsOf(bookId: Long): List<Long> = db.collections().collectionsOf(bookId)

    override fun observeTags(): Flow<List<String>> = db.tags().observeNames()
    override fun observeLanguages(): Flow<List<String>> = books.observeLanguages()

    override suspend fun setTags(bookId: Long, tags: List<String>) {
        db.withTransaction {
            val dao = db.tags()
            dao.clear(bookId)
            val refs = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().map { name ->
                val id = dao.byName(name)?.id ?: dao.insert(TagEntity(name = name))
                BookTagCrossRef(bookId, id)
            }
            dao.link(refs)
            dao.prune()
        }
    }

    override suspend fun addTag(bookIds: Collection<Long>, tag: String) {
        val dao = db.tags()
        val name = tag.trim()
        if (name.isEmpty()) return
        val id = dao.byName(name)?.id ?: dao.insert(TagEntity(name = name))
        dao.link(bookIds.map { BookTagCrossRef(it, id) })
    }
}

suspend fun BookRepositoryImpl.findByHash(hash: String): Long? = rawDb().books().byHash(hash)?.id
suspend fun BookRepositoryImpl.findByUri(uri: String): Long? = rawDb().books().byUri(uri)?.id
suspend fun BookRepositoryImpl.setFileUri(id: Long, uri: String, isLinked: Boolean) = rawDb().books().setUri(id, uri, isLinked)
suspend fun BookRepositoryImpl.urisInFolder(folder: String): List<String> = rawDb().books().urisInFolder(folder)
