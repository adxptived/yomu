package app.yomu.data.backup

import androidx.room.withTransaction
import app.yomu.core.database.CatalogCollectionCrossRef
import app.yomu.core.database.CatalogDao
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.ChapterEntity
import app.yomu.core.database.CollectionDao
import app.yomu.core.database.CollectionEntity
import app.yomu.core.database.TrackEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.domain.backup.KotatsuBackupEntry
import app.yomu.domain.backup.KotatsuBackupFile
import app.yomu.domain.backup.KotatsuBackupReport
import app.yomu.domain.backup.KotatsuTrackerMapper
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import app.yomu.source.SourceContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.abs

/** Summary of a Kotatsu library export written from Yomu's catalog and reading history. */
data class KotatsuExportResult(
    val favorites: Int,
    val history: Int,
    val bookmarks: Int,
    val categories: Int,
    val skippedLocal: Int,
) {
    val hasAnything: Boolean get() = favorites > 0 || history > 0 || bookmarks > 0
}

/**
 * Applies a Kotatsu `.bk.zip` archive directly to Yomu's Room DAOs without overwriting existing local
 * reading progress, bookmarks, categories, or active account tracker bindings.
 */
class KotatsuImporter(
    private val db: YomuDatabase,
    private val resolveSource: (source: String, url: String) -> Long? = { _, _ -> null },
    private val contentOf: (Long) -> SourceContent? = { null },
) {
    private val codec = KotatsuBackupCodec()

    suspend fun import(input: InputStream): KotatsuBackupReport = withContext(Dispatchers.IO) {
        apply(codec.read(input))
    }

    suspend fun apply(file: KotatsuBackupFile): KotatsuBackupReport = db.withTransaction {
        val now = System.currentTimeMillis()
        val catalog = db.catalog()
        val collections = db.collections()
        val tracks = db.tracks()

        val (tabByName, importedCategories) = ensureCategories(collections, file)
        val existingItems = catalog.all()
        val itemCache = existingItems.associateByTo(HashMap()) { it.sourceId to it.url }
        val existingByUrl = existingItems.groupBy { it.url }
        val knownSources = db.sources().all()

        val skipped = LinkedHashSet<String>()
        val skippedTrackers = LinkedHashSet<String>()
        val resolvedEntries = mutableListOf<Pair<CatalogItemEntity, KotatsuBackupEntry>>()

        var importedFavorites = 0
        val pendingRefs = mutableListOf<CatalogCollectionCrossRef>()
        file.favorites.forEach { entry ->
            val item = ensureItem(entry, markFavorite = true, now, catalog, itemCache, existingByUrl, knownSources, skipped)
            if (item != null) {
                importedFavorites++
                resolvedEntries += item to entry
                entry.category?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { cat ->
                    tabByName[cat]?.let { tabId -> pendingRefs += CatalogCollectionCrossRef(item.id, tabId) }
                }
            }
        }
        if (pendingRefs.isNotEmpty()) collections.addItems(pendingRefs.distinct())

        var importedHistory = 0
        file.history.forEach { entry ->
            val item = ensureItem(entry, markFavorite = false, now, catalog, itemCache, existingByUrl, knownSources, skipped)
            if (item != null) {
                mergeHistory(catalog, item.id, entry, now)
                importedHistory++
                resolvedEntries += item to entry
            }
        }

        var importedBookmarks = 0
        file.bookmarks.forEach { entry ->
            val item = ensureItem(entry, markFavorite = false, now, catalog, itemCache, existingByUrl, knownSources, skipped)
            if (item != null) {
                mergeBookmark(catalog, item.id, entry, now)
                importedBookmarks++
                resolvedEntries += item to entry
            }
        }

        val importedTracks = importTrackers(tracks, resolvedEntries, now, skippedTrackers)

        KotatsuBackupReport(
            importedFavorites = importedFavorites,
            importedHistory = importedHistory,
            importedBookmarks = importedBookmarks,
            skipped = skipped.toList(),
            importedCategories = importedCategories,
            importedTracks = importedTracks,
            skippedTrackers = skippedTrackers.toList(),
        )
    }

    private suspend fun ensureCategories(collections: CollectionDao, file: KotatsuBackupFile): Pair<Map<String, Long>, Int> {
        val tabByName = LinkedHashMap<String, Long>()
        collections.bookCollections().forEach { tab ->
            tabByName.putIfAbsent(tab.name.trim().lowercase(), tab.id)
        }
        var maxSort = collections.maxSortOrder()
        var created = 0
        val requested = buildList {
            addAll(file.categories)
            file.favorites.mapNotNullTo(this) { it.category }
            file.history.mapNotNullTo(this) { it.category }
            file.bookmarks.mapNotNullTo(this) { it.category }
        }
        requested.forEach { raw ->
            val name = raw.trim()
            if (name.isEmpty()) return@forEach
            val key = name.lowercase()
            if (key !in tabByName) {
                val id = collections.insert(CollectionEntity(name = name, sortOrder = ++maxSort))
                tabByName[key] = id
                created++
            }
        }
        return tabByName to created
    }

    @Suppress("LongParameterList")
    private suspend fun ensureItem(
        entry: KotatsuBackupEntry,
        markFavorite: Boolean,
        now: Long,
        catalog: CatalogDao,
        itemCache: MutableMap<Pair<Long, String>, CatalogItemEntity>,
        existingByUrl: Map<String, List<CatalogItemEntity>>,
        knownSources: List<app.yomu.core.database.SourceEntity>,
        skipped: MutableSet<String>,
    ): CatalogItemEntity? {
        val url = entry.url.trim()
        if (url.isEmpty()) {
            skipped += "${entry.title.ifBlank { "(untitled)" }}: missing URL"
            return null
        }
        val sourceId = resolveEntrySource(entry, url, existingByUrl, knownSources)
        if (sourceId == null) {
            skipped += "${entry.title.ifBlank { url }} (${entry.source.ifBlank { "unknown source" }})"
            return null
        }
        val key = sourceId to url
        val existing = itemCache[key] ?: catalog.find(sourceId, url)?.also { itemCache[key] = it }
        if (existing != null) {
            return if (markFavorite && !existing.favorite) {
                val updated = existing.copy(favorite = true, addedAt = existing.addedAt.takeIf { it > 0 } ?: now)
                catalog.update(updated)
                itemCache[key] = updated
                updated
            } else {
                existing
            }
        }
        val type = when (contentOf(sourceId)) {
            SourceContent.NOVEL -> "NOVEL"
            SourceContent.BOOK -> "BOOK"
            SourceContent.AUDIO -> "AUDIO"
            else -> "MANGA"
        }
        val fresh = CatalogItemEntity(
            sourceId = sourceId,
            url = url,
            title = entry.title.ifBlank { url },
            author = null,
            artist = null,
            description = null,
            genres = "",
            status = 0,
            coverUrl = null,
            type = type,
            favorite = markFavorite,
            categoryId = null,
            addedAt = now,
            lastUpdateAt = 0,
            initialized = false,
        )
        val id = catalog.insert(fresh)
        val inserted = fresh.copy(id = id)
        itemCache[key] = inserted
        return inserted
    }

    private fun resolveEntrySource(
        entry: KotatsuBackupEntry,
        url: String,
        existingByUrl: Map<String, List<CatalogItemEntity>>,
        knownSources: List<app.yomu.core.database.SourceEntity>,
    ): Long? {
        resolveSource(entry.source, url)?.let { return it }
        existingByUrl[url]?.singleOrNull()?.sourceId?.let { return it }
        val numeric = entry.source.trim().toLongOrNull()
        if (numeric != null && knownSources.any { it.id == numeric }) return numeric
        val normalized = normalizeSourceName(entry.source)
        if (normalized.isNotEmpty()) {
            knownSources.firstOrNull { normalizeSourceName(it.name) == normalized }?.let { return it.id }
        }
        return null
    }

    private suspend fun mergeHistory(catalog: CatalogDao, itemId: Long, entry: KotatsuBackupEntry, now: Long) {
        val chapters = catalog.chapters(itemId)
        val syntheticUrl = "kotatsu://chapter/${entry.chapter}"
        val existing = chapters.firstOrNull {
            (entry.chapter > 0f && abs(it.number - entry.chapter) < CHAPTER_MATCH_EPSILON) || it.url == syntheticUrl
        }
        val incomingReadAt = entry.historyAt.takeIf { it > 0 } ?: now
        if (existing == null) {
            catalog.insertChapters(
                listOf(
                    ChapterEntity(
                        itemId = itemId,
                        url = syntheticUrl,
                        name = chapterLabel(entry.chapter, entry.title),
                        number = entry.chapter,
                        scanlator = null,
                        uploadDate = 0L,
                        read = true,
                        bookmarked = false,
                        lastPageRead = 0,
                        downloaded = false,
                        localPath = null,
                        isNew = false,
                        sourceOrder = chapters.size,
                        fetchedAt = now,
                        lastReadAt = incomingReadAt,
                    ),
                ),
            )
        } else {
            val mergedAt = maxOf(existing.lastReadAt ?: 0L, incomingReadAt)
            if (!existing.read || existing.lastReadAt != mergedAt) {
                catalog.updateChapters(listOf(existing.copy(read = true, lastReadAt = mergedAt)))
            }
        }
    }

    private suspend fun mergeBookmark(catalog: CatalogDao, itemId: Long, entry: KotatsuBackupEntry, now: Long) {
        val chapters = catalog.chapters(itemId)
        val label = entry.bookmark?.trim()?.takeIf { it.isNotEmpty() }
        val existing = (label?.let { ref -> chapters.firstOrNull { it.url == ref || it.name == ref } })
            ?: chapters.firstOrNull { entry.chapter > 0f && abs(it.number - entry.chapter) < CHAPTER_MATCH_EPSILON }
        if (existing == null) {
            catalog.insertChapters(
                listOf(
                    ChapterEntity(
                        itemId = itemId,
                        url = label ?: "kotatsu://bookmark/${entry.chapter}",
                        name = label ?: chapterLabel(entry.chapter, entry.title),
                        number = entry.chapter,
                        scanlator = null,
                        uploadDate = 0L,
                        read = false,
                        bookmarked = true,
                        lastPageRead = 0,
                        downloaded = false,
                        localPath = null,
                        isNew = false,
                        sourceOrder = chapters.size,
                        fetchedAt = now,
                        lastReadAt = entry.historyAt.takeIf { it > 0 },
                    ),
                ),
            )
        } else if (!existing.bookmarked) {
            catalog.updateChapters(listOf(existing.copy(bookmarked = true)))
        }
    }

    private suspend fun importTrackers(
        tracks: app.yomu.core.database.TrackDao,
        resolved: List<Pair<CatalogItemEntity, KotatsuBackupEntry>>,
        now: Long,
        skippedTrackers: MutableSet<String>,
    ): Int {
        var count = 0
        val seen = HashSet<Pair<Long, Int>>()
        for ((item, entry) in resolved) {
            if (entry.trackerService == null && entry.trackerId == null) continue
            val serviceId = entry.trackerService
            val service = serviceId?.let(KotatsuTrackerMapper::toTrackService)
            val remoteId = entry.trackerId ?: 0L
            if (service == null || remoteId <= 0L) {
                skippedTrackers += "${entry.title.ifBlank { item.title }}: tracker #${serviceId ?: "?"}"
                continue
            }
            if (!seen.add(item.id to service.id)) continue
            val existing = tracks.get(item.id, service.id)
            if (existing != null && (existing.accountId != null || existing.pending || existing.lastChapterRead >= entry.chapter)) {
                continue
            }
            val entity = TrackEntity(
                id = existing?.id ?: 0L,
                itemId = item.id,
                service = service.id,
                remoteId = remoteId,
                libraryId = existing?.libraryId ?: 0L,
                title = entry.title.ifBlank { item.title },
                url = existing?.url?.ifBlank { entry.url } ?: entry.url,
                status = KotatsuTrackerMapper.toTrackStatus(entry.status).code,
                score = existing?.score ?: 0f,
                lastChapterRead = maxOf(existing?.lastChapterRead ?: 0f, entry.chapter),
                totalChapters = existing?.totalChapters ?: 0,
                startedAt = existing?.startedAt ?: 0L,
                finishedAt = existing?.finishedAt ?: 0L,
                updatedAt = now,
            )
            if (existing == null) tracks.insert(entity) else tracks.update(entity)
            count++
        }
        return count
    }

    private fun chapterLabel(chapter: Float, fallbackTitle: String): String = when {
        chapter <= 0f -> fallbackTitle.ifBlank { "Chapter" }
        chapter % 1f == 0f -> "Chapter ${chapter.toInt()}"
        else -> "Chapter $chapter"
    }

    private companion object {
        const val CHAPTER_MATCH_EPSILON = 0.001f
    }
}

/** Writes Yomu's online library state into a Kotatsu `.bk.zip` without settings or credentials. */
class KotatsuExporter(
    private val db: YomuDatabase,
    private val sourceNameOf: (Long) -> String? = { null },
) {
    private val codec = KotatsuBackupCodec()

    suspend fun export(output: OutputStream): KotatsuExportResult = withContext(Dispatchers.IO) {
        val collections = db.collections()
        val catalog = db.catalog()
        val tracks = db.tracks()

        val shelves = collections.bookCollections()
        val shelfById = shelves.associateBy { it.id }
        val allItems = catalog.all().associateBy { it.id }
        val chaptersByItem = catalog.allChapters().groupBy { it.itemId }
        val tracksByItem = tracks.all().filter { it.itemId != null }.groupBy { it.itemId!! }
        val localCount = db.books().all().size

        var skippedLocal = localCount
        val favorites = mutableListOf<KotatsuBackupEntry>()
        for (item in catalog.favorites()) {
            if (item.type == "BOOK" || item.type == "AUDIO" || item.url.isBlank()) {
                skippedLocal++
                continue
            }
            val firstShelf = collections.collectionsOfItem(item.id).firstNotNullOfOrNull { shelfById[it]?.name }
            val chapters = chaptersByItem[item.id].orEmpty()
            val maxChapter = chapters.filter { it.read }.maxOfOrNull { it.number } ?: 0f
            val track = tracksByItem[item.id].orEmpty().firstOrNull { TrackService.of(it.service) != null }
            val kotatsuService = track?.service?.let(TrackService::of)?.let(KotatsuTrackerMapper::toKotatsuServiceId)
            val kotatsuStatus = track?.status?.let(TrackStatus::of)?.let(KotatsuTrackerMapper::toKotatsuStatus)
            favorites += KotatsuBackupEntry(
                url = item.url,
                title = item.title,
                source = sourceNameOf(item.sourceId) ?: item.sourceId.toString(),
                category = firstShelf,
                status = kotatsuStatus,
                chapter = maxChapter,
                trackerId = track?.remoteId,
                trackerService = kotatsuService,
            )
        }

        val history = mutableListOf<KotatsuBackupEntry>()
        val bookmarks = mutableListOf<KotatsuBackupEntry>()
        allItems.values.forEach { item ->
            if (item.type == "BOOK" || item.type == "AUDIO" || item.url.isBlank()) return@forEach
            val sourceName = sourceNameOf(item.sourceId) ?: item.sourceId.toString()
            chaptersByItem[item.id].orEmpty().forEach { chapter ->
                val lastRead = chapter.lastReadAt
                if (lastRead != null) {
                    history += KotatsuBackupEntry(
                        url = item.url,
                        title = item.title,
                        source = sourceName,
                        chapter = chapter.number,
                        historyAt = lastRead,
                    )
                }
                if (chapter.bookmarked) {
                    bookmarks += KotatsuBackupEntry(
                        url = item.url,
                        title = item.title,
                        source = sourceName,
                        chapter = chapter.number,
                        bookmark = chapter.name,
                    )
                }
            }
        }

        val categories = shelves.map { it.name }.filter { it.isNotBlank() }.distinct()
        val file = KotatsuBackupFile(
            version = 1,
            favorites = favorites,
            history = history,
            bookmarks = bookmarks,
            categories = categories,
        )
        codec.write(file, output)
        KotatsuExportResult(
            favorites = favorites.size,
            history = history.size,
            bookmarks = bookmarks.size,
            categories = categories.size,
            skippedLocal = skippedLocal,
        )
    }
}

internal fun normalizeSourceName(raw: String): String = raw.trim().lowercase().replace(Regex("[^a-z0-9]"), "")

internal fun resolveKotatsuSourceId(manager: app.yomu.data.source.SourceManager, sourceName: String, url: String): Long? {
    val available = manager.infos.value
    val numeric = sourceName.trim().toLongOrNull()
    if (numeric != null && available.any { it.id == numeric }) return numeric

    val normalized = normalizeSourceName(sourceName)
    if (normalized.isNotEmpty()) {
        available.firstOrNull { normalizeSourceName(it.name) == normalized }?.let { return it.id }
        val alias = when (normalized) {
            "mangadex", "mangadexorg" -> "mangadex"
            "ranobelib", "ranobelibme" -> "ranobelib"
            "novelbin", "novelbincom", "novelbinme" -> "novelbin"
            "local", "localsource" -> "local"
            else -> null
        }
        if (alias != null) {
            available.firstOrNull { normalizeSourceName(it.name) == alias }?.let { return it.id }
        }
    }

    val host = if (url.startsWith("http://") || url.startsWith("https://")) {
        runCatching { android.net.Uri.parse(url).host?.lowercase()?.removePrefix("www.") }.getOrNull()
    } else {
        null
    }
    if (!host.isNullOrBlank()) {
        available.firstOrNull { info ->
            val srcHost = manager.get(info.id)?.homeUrl
                ?.let { base -> runCatching { android.net.Uri.parse(base).host?.lowercase()?.removePrefix("www.") }.getOrNull() }
            srcHost != null && (host == srcHost || host.endsWith(".$srcHost"))
        }?.let { return it.id }
    }
    return null
}
