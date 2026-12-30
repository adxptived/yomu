package app.yomu.data.repository

import app.yomu.core.database.YomuDatabase
import app.yomu.data.source.SourceManager
import app.yomu.domain.catalog.ChapterOrder
import app.yomu.domain.model.BookFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class TitleInfo(
    val title: String,
    val cover: String?,
    val isManga: Boolean = false,
    val isAudio: Boolean = false,
    val format: String? = null,
)

/** What was read on one day: a local book or an online title (latest chapter of that day). */
data class ReadingHistoryItem(
    val key: String,
    val day: LocalDate,
    val readAt: Long,
    val title: String,
    /** Authors of a book, or the chapter name of an online title. */
    val subtitle: String?,
    /** A file path (books) or an URL (online titles). */
    val cover: String?,
    val durationMs: Long,
    val pages: Int,
    val bookId: Long? = null,
    val progress: Float? = null,
    val finished: Boolean = false,
    val catalogItemId: Long? = null,
    val chapterId: Long? = null,
    val chaptersRead: Int = 0,
    val sourceName: String? = null,
    val isManga: Boolean = false,
    val isAudio: Boolean = false,
    val format: String? = null,
    val pageNumber: Int? = null,
)

/**
 * The reading timeline shared by local books and online titles: reading sessions (time, pages) plus the chapters
 * marked as read. Removing something from the history keeps its time in the statistics.
 */
class ReadingHistoryRepository(private val db: YomuDatabase, private val sources: SourceManager) {

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRecent(limit: Int = 8, zone: ZoneId = ZoneId.systemDefault()): Flow<List<ReadingHistoryItem>> =
        combine(
            db.sessions().observeVisible(maxOf(limit * 16, 64)),
            db.catalog().observeHistory(),
        ) { s, c -> s to c }
            .mapLatest { (sessions, chapters) ->
                fun day(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
                // Select the top `limit` unique (bookId/catalogItemId, day) pairs across BOTH tables
                // while keeping all sessions of those pairs so durationMs/pages stay exact.
                val sessionBookGroups = sessions.filter { it.bookId != null }.groupBy { it.bookId!! to day(it.startedAt) }
                val onlineTimeGroups = sessions.filter { it.catalogItemId != null }.groupBy { it.catalogItemId!! to day(it.startedAt) }
                val chapterGroups = chapters.groupBy { it.chapter.itemId to day(it.chapter.lastReadAt ?: 0) }

                data class KeyTime(val isBook: Boolean, val id: Long, val day: LocalDate, val readAt: Long)
                val candidates = ArrayList<KeyTime>()
                sessionBookGroups.forEach { (k, v) ->
                    candidates += KeyTime(true, k.first, k.second, v.maxOf { it.startedAt + it.durationMs })
                }
                val seenOnline = HashSet<Pair<Long, LocalDate>>()
                chapterGroups.forEach { (k, rows) ->
                    seenOnline += k
                    val latestCh = rows.maxOf { it.chapter.lastReadAt ?: 0 }
                    val latestSes = onlineTimeGroups[k]?.maxOfOrNull { it.startedAt + it.durationMs } ?: 0
                    candidates += KeyTime(false, k.first, k.second, maxOf(latestCh, latestSes))
                }
                onlineTimeGroups.filterKeys { it !in seenOnline }.forEach { (k, v) ->
                    candidates += KeyTime(false, k.first, k.second, v.maxOf { it.startedAt + it.durationMs })
                }
                val top = candidates.sortedByDescending { it.readAt }.take(limit)
                val topBookIds = top.filter { it.isBook }.map { it.id }.toSet()
                val topItemIds = top.filter { !it.isBook }.map { it.id }.toSet()
                val books = getBooksChunked(topBookIds).associateBy { it.id }
                val items = getItemsChunked(topItemIds).associateBy { it.id }
                val progress = if (topItemIds.isEmpty()) {
                    emptyMap()
                } else {
                    topItemIds.chunked(SQL_IN_CHUNK)
                        .flatMap { db.catalog().chapterProgress(it.toSet()) }
                        .associate { it.itemId to it.completed.toFloat() / it.total }
                }
                val out = ArrayList<ReadingHistoryItem>(top.size)
                for (entry in top) {
                    val key = entry.id to entry.day
                    if (entry.isBook) {
                        val b = books[entry.id] ?: continue
                        val v = sessionBookGroups[key].orEmpty()
                        out += ReadingHistoryItem(
                            key = "b:${b.id}:${entry.day}",
                            day = entry.day,
                            readAt = entry.readAt,
                            title = b.title,
                            subtitle = b.authorsText.ifBlank { null },
                            cover = b.coverPath,
                            durationMs = v.sumOf { it.durationMs },
                            pages = v.sumOf { it.pages },
                            bookId = b.id,
                            progress = b.progress,
                            finished = b.status == "FINISHED",
                            isManga = b.isManga,
                            isAudio = b.format == BookFormat.AUDIO.name,
                            format = b.format,
                        )
                    } else {
                        val rows = chapterGroups[key]
                        val time = onlineTimeGroups[key].orEmpty()
                        if (!rows.isNullOrEmpty()) {
                            val latest = rows.maxBy { it.chapter.lastReadAt ?: 0 }
                            out += ReadingHistoryItem(
                                key = "c:${entry.id}:${entry.day}",
                                day = entry.day,
                                readAt = entry.readAt,
                                title = latest.itemTitle,
                                subtitle = latest.chapter.name,
                                cover = latest.coverUrl,
                                durationMs = time.sumOf { it.durationMs },
                                pages = time.sumOf { it.pages },
                                catalogItemId = entry.id,
                                chapterId = latest.chapter.id,
                                chaptersRead = rows.size,
                                progress = progress[entry.id],
                                pageNumber = if (items[entry.id]?.type == "MANGA" && !latest.chapter.read) {
                                    latest.chapter.lastPageRead + 1
                                } else {
                                    null
                                },
                                sourceName = sources.get(latest.sourceId)?.name,
                                isManga = items[entry.id]?.type !in setOf("NOVEL", "BOOK", "AUDIO"),
                                isAudio = items[entry.id]?.type == "AUDIO",
                                format = items[entry.id]?.type,
                            )
                        } else {
                            val item = items[entry.id] ?: continue
                            out += ReadingHistoryItem(
                                key = "c:${entry.id}:${entry.day}",
                                day = entry.day,
                                readAt = entry.readAt,
                                title = item.title,
                                subtitle = null,
                                cover = item.coverUrl,
                                durationMs = time.sumOf { it.durationMs },
                                pages = time.sumOf { it.pages },
                                catalogItemId = item.id,
                                progress = progress[item.id],
                                sourceName = sources.get(item.sourceId)?.name,
                                isManga = item.type !in setOf("NOVEL", "BOOK", "AUDIO"),
                                isAudio = item.type == "AUDIO",
                                format = item.type,
                            )
                        }
                    }
                }
                out
            }
            .flowOn(Dispatchers.IO)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(zone: ZoneId = ZoneId.systemDefault()): Flow<List<ReadingHistoryItem>> =
        combine(db.sessions().observeVisible(LIMIT), db.catalog().observeHistory()) { s, c -> s to c }
            .mapLatest { (sessions, chapters) ->
                fun day(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
                val bookIds = sessions.mapNotNull { it.bookId }.toSet()
                val books = getBooksChunked(bookIds).associateBy { it.id }
                val itemIds = sessions.mapNotNull { it.catalogItemId }.toSet() + chapters.map { it.chapter.itemId }
                val items = getItemsChunked(itemIds).associateBy { it.id }
                val progress = if (itemIds.isEmpty()) {
                    emptyMap()
                } else {
                    itemIds.chunked(SQL_IN_CHUNK)
                        .flatMap { db.catalog().chapterProgress(it.toSet()) }
                        .associate { it.itemId to it.completed.toFloat() / it.total }
                }
                val out = ArrayList<ReadingHistoryItem>()

                sessions.filter { it.bookId != null }.groupBy { it.bookId!! to day(it.startedAt) }.forEach { (k, v) ->
                    val b = books[k.first] ?: return@forEach
                    out += ReadingHistoryItem(
                        key = "b:${b.id}:${k.second}",
                        day = k.second,
                        readAt = v.maxOf { it.startedAt + it.durationMs },
                        title = b.title,
                        subtitle = b.authorsText.ifBlank { null },
                        cover = b.coverPath,
                        durationMs = v.sumOf { it.durationMs },
                        pages = v.sumOf { it.pages },
                        bookId = b.id,
                        progress = b.progress,
                        finished = b.status == "FINISHED",
                        isManga = b.isManga,
                        isAudio = b.format == BookFormat.AUDIO.name,
                        format = b.format,
                    )
                }

                val onlineTime = sessions.filter { it.catalogItemId != null }.groupBy { it.catalogItemId!! to day(it.startedAt) }
                val seen = HashSet<Pair<Long, LocalDate>>()
                chapters.groupBy { it.chapter.itemId to day(it.chapter.lastReadAt ?: 0) }.forEach { (k, rows) ->
                    val latest = rows.maxBy { it.chapter.lastReadAt ?: 0 }
                    val time = onlineTime[k].orEmpty()
                    seen += k
                    out += ReadingHistoryItem(
                        key = "c:${k.first}:${k.second}",
                        day = k.second,
                        readAt = maxOf(latest.chapter.lastReadAt ?: 0, time.maxOfOrNull { it.startedAt + it.durationMs } ?: 0),
                        title = latest.itemTitle,
                        subtitle = latest.chapter.name,
                        cover = latest.coverUrl,
                        durationMs = time.sumOf { it.durationMs },
                        pages = time.sumOf { it.pages },
                        catalogItemId = k.first,
                        chapterId = latest.chapter.id,
                        chaptersRead = rows.size,
                        progress = progress[k.first],
                        pageNumber = if (items[k.first]?.type == "MANGA" && !latest.chapter.read) {
                            latest.chapter.lastPageRead + 1
                        } else null,
                        sourceName = sources.get(latest.sourceId)?.name,
                        isManga = items[k.first]?.type !in setOf("NOVEL", "BOOK", "AUDIO"),
                        isAudio = items[k.first]?.type == "AUDIO",
                        format = items[k.first]?.type,
                    )
                }
                // Online reading whose chapters dropped out of the chapter list (older than its window).
                onlineTime.filterKeys { it !in seen }.forEach { (k, v) ->
                    val item = items[k.first] ?: return@forEach
                    out += ReadingHistoryItem(
                        key = "c:${k.first}:${k.second}",
                        day = k.second,
                        readAt = v.maxOf { it.startedAt + it.durationMs },
                        title = item.title,
                        subtitle = null,
                        cover = item.coverUrl,
                        durationMs = v.sumOf { it.durationMs },
                        pages = v.sumOf { it.pages },
                        catalogItemId = item.id,
                        progress = progress[item.id],
                        sourceName = sources.get(item.sourceId)?.name,
                        isManga = item.type !in setOf("NOVEL", "BOOK", "AUDIO"),
                        isAudio = item.type == "AUDIO",
                        format = item.type,
                    )
                }
                out.sortedByDescending { it.readAt }
            }
            .flowOn(Dispatchers.IO)

    /**
     * The chapter to open to continue [itemId]: its last chapter, or the next unread one when that was finished
     * (in the reading order of the title page; other groups' releases of a read chapter count as read).
     */
    suspend fun resumeChapter(itemId: Long, chapterId: Long?): Long? {
        val entities = db.catalog().chapters(itemId)
        if (entities.isEmpty()) return null
        val lastReadAt = entities.associate { it.id to (it.lastReadAt ?: 0L) }
        val chapters = ChapterOrder.reading(entities.map { it.toDomain() })
        val ch = chapters.firstOrNull { it.id == chapterId } ?: chapters.maxByOrNull { lastReadAt[it.id] ?: 0L } ?: chapters.first()
        if (!ch.read) return ch.id
        return ChapterOrder.nextUnread(chapters, ch.id)?.id ?: ch.id
    }

    /** Titles and covers for statistics keys ("b:<bookId>", "c:<catalogItemId>"). */
    suspend fun describe(keys: Collection<String>): Map<String, TitleInfo> {
        val bookIds = keys.filter { it.startsWith("b:") }.mapNotNull { it.substring(2).toLongOrNull() }.toSet()
        val itemIds = keys.filter { it.startsWith("c:") }.mapNotNull { it.substring(2).toLongOrNull() }.toSet()
        val out = HashMap<String, TitleInfo>()
        getBooksChunked(bookIds).forEach {
            out["b:${it.id}"] = TitleInfo(
                title = it.title,
                cover = it.coverPath,
                isManga = it.isManga,
                isAudio = it.format == BookFormat.AUDIO.name,
                format = it.format,
            )
        }
        getItemsChunked(itemIds).forEach {
            out["c:${it.id}"] = TitleInfo(
                title = it.title,
                cover = it.coverUrl,
                isManga = it.type != "NOVEL" && it.type != "BOOK" && it.type != "AUDIO",
                isAudio = it.type == "AUDIO",
                format = it.type,
            )
        }
        return out
    }

    /** Genres/tags for statistics keys ("b:<bookId>", "c:<catalogItemId>"). */
    suspend fun genresFor(keys: Collection<String>): Map<String, Set<String>> {
        val bookIds = keys.filter { it.startsWith("b:") }.mapNotNull { it.substring(2).toLongOrNull() }.toSet()
        val itemIds = keys.filter { it.startsWith("c:") }.mapNotNull { it.substring(2).toLongOrNull() }.toSet()
        val out = HashMap<String, Set<String>>()
        getItemsChunked(itemIds).forEach { item ->
            val genres = item.genres.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            if (genres.isNotEmpty()) out["c:${item.id}"] = genres
        }
        if (bookIds.isNotEmpty()) {
            val grouped = HashMap<Long, MutableSet<String>>()
            for (chunk in bookIds.chunked(SQL_IN_CHUNK)) {
                for (row in db.tags().tagsForBooks(chunk)) {
                    val trimmed = row.name.trim()
                    if (trimmed.isNotEmpty()) grouped.getOrPut(row.bookId) { mutableSetOf() }.add(trimmed)
                }
            }
            grouped.forEach { (bookId, tags) -> out["b:$bookId"] = tags }
        }
        return out
    }

    private suspend fun getBooksChunked(ids: Collection<Long>): List<app.yomu.core.database.BookEntity> {
        if (ids.isEmpty()) return emptyList()
        return ids.distinct().chunked(SQL_IN_CHUNK).flatMap { db.books().getAll(it) }
    }

    private suspend fun getItemsChunked(ids: Collection<Long>): List<app.yomu.core.database.CatalogItemEntity> {
        if (ids.isEmpty()) return emptyList()
        return ids.distinct().chunked(SQL_IN_CHUNK).flatMap { db.catalog().items(it) }
    }

    suspend fun finishedBooksSince(from: Long): Int = db.books().finishedSince(from)

    suspend fun remove(item: ReadingHistoryItem) {
        item.bookId?.let { db.sessions().hideBook(it) }
        item.catalogItemId?.let {
            db.sessions().hideCatalogItem(it)
            db.catalog().removeHistoryOfItem(it)
        }
    }

    suspend fun clear() {
        db.sessions().hideAll()
        db.catalog().clearHistory()
    }

    private companion object {
        const val LIMIT = 4000
        const val SQL_IN_CHUNK = 900
    }
}
