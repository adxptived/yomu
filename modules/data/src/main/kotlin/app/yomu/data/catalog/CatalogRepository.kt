package app.yomu.data.catalog

import android.content.Context
import android.graphics.BitmapFactory
import androidx.room.withTransaction
import app.yomu.data.download.ChapterDownloadFiles
import app.yomu.core.common.AppError
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.ChapterEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SettingsJson
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.book.PageSource
import app.yomu.data.repository.joinList
import app.yomu.data.repository.toDomain
import app.yomu.data.source.SourceCalls
import app.yomu.data.source.SourceConnectionProbe
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceHealthTracker
import app.yomu.data.source.SourceImageRegistry
import app.yomu.data.source.SourceManager
import app.yomu.data.source.SourceInfo
import app.yomu.domain.catalog.ChapterDisplay
import app.yomu.domain.catalog.ChapterNavigation
import app.yomu.domain.catalog.ChapterOrder
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.catalog.PublicationStatus
import app.yomu.domain.catalog.UpdatePolicy
import app.yomu.domain.catalog.UpdateRestriction
import app.yomu.domain.catalog.UpdateSkip
import app.yomu.domain.catalog.UpdateTitleState
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ChapterInfo
import app.yomu.domain.model.ContentType
import app.yomu.domain.reader.ImageSize
import app.yomu.source.CatalogSource
import app.yomu.source.ConnectionKind
import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.HttpSource
import app.yomu.source.ItemsPage
import app.yomu.source.Page
import app.yomu.source.ProbeResult
import app.yomu.source.SBookLink
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.SourceException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import app.yomu.sources.opds.OpdsSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.util.Collections
import app.yomu.sources.local.LocalSource
import app.yomu.sources.mangadex.MangaDexSource
import app.yomu.sources.novels.RanobeLibSource

data class GlobalSearchResult(val sourceId: Long, val sourceName: String, val items: List<SItem>, val error: Throwable? = null, val loading: Boolean = false)

data class SearchTagItem(
    val label: String,
    val group: String? = null,
    val sourceCount: Int = 1,
    val adult: Boolean = false,
)

data class SearchTagSnapshot(
    val tags: List<SearchTagItem> = emptyList(),
    val loading: Boolean = false,
)

data class HistoryEntry(val chapter: ChapterInfo, val entryTitle: String, val coverUrl: String?, val sourceId: Long, val readAt: Long)

data class CatalogEditionSummary(
    val entry: CatalogEntry,
    val chapterCount: Int,
    val chaptersRead: Int,
    val lastChapter: ChapterInfo?,
    val tabIds: Set<Long>,
)

/** New chapters of one title found by the update check. */
data class TitleUpdate(val entryId: Long, val title: String, val newChapterIds: List<Long>)

/** Outcome of [CatalogRepository.checkUpdates]. [skipped] titles were not due (interval, shelf, restrictions). */
data class UpdateCheckResult(
    val updated: List<TitleUpdate>,
    val failed: List<Pair<String, Throwable>>,
    val checked: Int,
    val skipped: Int = 0,
    /** The skipped titles with the rule that held them back, for the results screen (E2). */
    val skippedTitles: List<Pair<String, UpdateSkip>> = emptyList(),
) {
    val newChapters: Int get() = updated.sumOf { it.newChapterIds.size }
}

// Forward a database failure to the observers instead of losing it in the sharing coroutine.
internal fun <T> Flow<T>.shareHomeFavorites(scope: CoroutineScope): Flow<T> =
    map { Result.success(it) }
        .catch { emit(Result.failure(it)) }
        .shareIn(scope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)
        .map { it.getOrThrow() }

class CatalogRepository(
    private val context: Context,
    private val db: YomuDatabase,
    private val sources: SourceManager,
    private val settings: AppSettings,
    private val client: () -> OkHttpClient,
    private val healthTracker: SourceHealthTracker = SourceHealthTracker(),
    private val network: NetworkMonitor? = null,
    private val downloadClient: () -> OkHttpClient = client,
) {
    private val dao = db.catalog()
    private val sourceTagCache = object : LinkedHashMap<Long, List<Pair<String, String?>>>(MAX_SOURCE_TAG_CACHE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<Pair<String, String?>>>?): Boolean =
            size > MAX_SOURCE_TAG_CACHE
    }

    // Lightweight in-memory snapshot caches so TitleScreen renders header + Continue action on frame 0 without flashing skeletons.
    private val recentEntries = object : LinkedHashMap<Long, CatalogEntry>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, CatalogEntry>?): Boolean = size > 128
    }
    private val recentChapters = object : LinkedHashMap<Long, List<ChapterInfo>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<ChapterInfo>>?): Boolean = size > 32
    }
    private val recentDisplays = object : LinkedHashMap<Long, ChapterDisplay>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ChapterDisplay>?): Boolean = size > 32
    }

    fun peekEntry(id: Long): CatalogEntry? = synchronized(recentEntries) { recentEntries[id] }
    fun peekChapters(entryId: Long): List<ChapterInfo>? = synchronized(recentChapters) { recentChapters[entryId] }
    fun peekChapterDisplay(entryId: Long): ChapterDisplay? = synchronized(recentDisplays) { recentDisplays[entryId] }

    private fun cacheEntry(entry: CatalogEntry) {
        synchronized(recentEntries) { recentEntries[entry.id] = entry }
    }

    private fun cacheEntries(entries: List<CatalogEntry>) {
        if (entries.isEmpty()) return
        synchronized(recentEntries) { for (e in entries) recentEntries[e.id] = e }
    }

    private fun cacheChapters(entryId: Long, list: List<ChapterInfo>) {
        synchronized(recentChapters) { recentChapters[entryId] = list }
    }

    private fun cacheDisplay(entryId: Long, display: ChapterDisplay) {
        synchronized(recentDisplays) { recentDisplays[entryId] = display }
    }

    private fun getCachedSourceTags(sourceId: Long): List<Pair<String, String?>>? =
        synchronized(sourceTagCache) { sourceTagCache[sourceId] }

    private fun cacheSourceTags(sourceId: Long, entries: List<Pair<String, String?>>) {
        synchronized(sourceTagCache) { sourceTagCache[sourceId] = entries }
    }

    /** Recent failures per source id (see [SourceHealth]). */
    val health: StateFlow<Map<Long, SourceHealth>> get() = healthTracker.state

    suspend fun registerFavoriteCovers(): List<String> = withContext(Dispatchers.IO) {
        dao.favoriteCovers().map { cover ->
            rememberCoverHeaders(cover.sourceId, cover.coverUrl)
            cover.coverUrl
        }
    }

    /** Share the chapter aggregate across library, online and discover. One-off reads keep their own snapshot. */
    val homeFavorites: Flow<List<CatalogEntry>> by lazy {
        observeFavorites().shareHomeFavorites(CoroutineScope(Dispatchers.Default))
    }

    fun observeFavorites(): Flow<List<CatalogEntry>> = dao.observeFavorites().map { l ->
        l.map { it.item.toDomain(it.unread, it.downloadedCount, it.lastReadAt ?: 0, it.chapterCount) }
    }.onEach { entries ->
        cacheEntries(entries)
        entries.forEach { rememberCoverHeaders(it.sourceId, it.coverUrl) }
    }

    fun observeBySource(sourceId: Long, limit: Int = 30): Flow<List<CatalogEntry>> = dao.observeBySource(sourceId, limit).map { l ->
        l.map { it.item.toDomain(chapterCount = it.chapterCount) }
    }.onEach { entries ->
        cacheEntries(entries)
        entries.forEach { rememberCoverHeaders(it.sourceId, it.coverUrl) }
    }

    fun observeRecentItems(limit: Int = 20): Flow<List<CatalogEntry>> = dao.observeRecent(limit).map { l ->
        l.map { it.toDomain() }
    }.onEach { entries ->
        cacheEntries(entries)
        entries.forEach { rememberCoverHeaders(it.sourceId, it.coverUrl) }
    }

    private val connectionProbe by lazy { SourceConnectionProbe(client) }

    /**
     * Checks an address before it becomes a saved connection. Nothing is written here: the caller saves only after
     * [ProbeResult.Recognised], and every other outcome names its cause.
     */
    suspend fun probeConnection(
        url: String,
        username: String? = null,
        password: String? = null,
        supported: Set<ConnectionKind> = SourceConnectionProbe.DEFAULT_SUPPORTED,
        apiKey: String? = null,
        apiKeyHeader: String = "X-API-Key",
        discoverOpdsPath: Boolean = false,
    ): ProbeResult = connectionProbe.probe(url, username, password, supported, apiKey, apiKeyHeader, discoverOpdsPath)

    /** Chapter list sort and filters of [entryId]: its own, or the app default. */
    fun observeChapterDisplay(entryId: Long): Flow<ChapterDisplay> =
        kotlinx.coroutines.flow.combine(dao.observeChapterFlags(entryId).distinctUntilChanged(), settings.chapterDisplayDefault.flow) { json, default ->
            (json?.let { runCatching { SettingsJson.decodeFromString(ChapterDisplay.serializer(), it) }.getOrNull() } ?: default)
                .also { cacheDisplay(entryId, it) }
        }

    suspend fun chapterDisplay(entryId: Long): ChapterDisplay =
        (dao.get(entryId)?.chapterFlags?.let { runCatching { SettingsJson.decodeFromString(ChapterDisplay.serializer(), it) }.getOrNull() }
            ?: settings.chapterDisplayDefault.get()).also { cacheDisplay(entryId, it) }

    suspend fun setChapterDisplay(entryId: Long, display: ChapterDisplay) =
        dao.setChapterFlags(entryId, SettingsJson.encodeToString(ChapterDisplay.serializer(), display))

    /** Makes [display] the default of every title and drops the titles' own settings (keeping only excluded groups). */
    suspend fun setChapterDisplayDefault(entryId: Long, display: ChapterDisplay) {
        settings.chapterDisplayDefault.set(display.copy(excludedScanlators = emptySet()))
        dao.setChapterFlags(entryId, if (display.excludedScanlators.isEmpty()) null else SettingsJson.encodeToString(ChapterDisplay.serializer(), display))
    }

    /**
     * A call to a source with an overall deadline, a retry on transient errors (timeouts, dropped connections, 429, 5xx)
     * while the device is online, health tracking, and structured diagnostic context on failure.
     */
    suspend fun <T> sourceCall(
        sourceId: Long,
        timeoutMs: Long = SourceCalls.CALL_TIMEOUT_MS,
        attempts: Int = 2,
        stage: String? = null,
        block: suspend () -> T,
    ): T =
        withContext(Dispatchers.IO) {
            if (sourceId == LocalSource.ID) {
                return@withContext SourceCalls.withDeadline(timeoutMs) { block() }
            }
            val src = sources.get(sourceId)
            val srcName = src?.name
            val extPkg = (src as? app.yomu.data.source.tachiyomi.TachiyomiSource)?.pkg
            val homeUrl = src?.homeUrl ?: (src as? HttpSource)?.baseUrl
            if (!isOnline()) {
                throw AppError.NoNetwork(java.net.UnknownHostException("Offline")).withDiagnostic(
                    app.yomu.core.common.ErrorDiagnosticContext(
                        sourceName = srcName,
                        stage = stage,
                        url = homeUrl,
                        extensionPkg = extPkg,
                    ),
                )
            }
            val started = System.currentTimeMillis()
            try {
                SourceCalls.retrying(attempts, retryIf = { SourceCalls.isTransient(it) && isOnline() }) {
                    SourceCalls.withDeadline(timeoutMs) { block() }
                }.also { healthTracker.success(sourceId, System.currentTimeMillis() - started) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val elapsed = System.currentTimeMillis() - started
                if (isOnline()) healthTracker.failure(sourceId, e)
                val ctx = app.yomu.core.common.ErrorDiagnosticContext(
                    sourceName = srcName,
                    stage = stage,
                    url = homeUrl,
                    durationMs = elapsed,
                    extensionPkg = extPkg,
                )
                @Suppress("InstanceOfCheckForException")
                if (e is AppError) {
                    throw e.withDiagnostic(ctx)
                }
                throw app.yomu.core.common.DiagnosticException(ctx, e)
            }
        }

    private fun isOnline(): Boolean = network?.isOnline ?: true
    fun observeEntry(id: Long): Flow<CatalogEntry?> = dao.observe(id).map { it?.toDomain()?.also(::cacheEntry) }
    fun observeChapters(entryId: Long): Flow<List<ChapterInfo>> = dao.observeChapters(entryId).map { l ->
        l.map { it.toDomain() }.also { cacheChapters(entryId, it) }
    }
    fun observeNewCount(): Flow<Int> = dao.observeNewCount()

    /** New unread chapters of favourites for the home-screen widget; a local query, no network. */
    fun observeNewChapters(limit: Int = 3): Flow<List<app.yomu.core.database.NewChapterRow>> = dao.observeNewChapterRows(limit)
    suspend fun entry(id: Long): CatalogEntry? = dao.get(id)?.toDomain()?.also(::cacheEntry)

    /** Lightweight local Room lookup without network calls, used to enrich quick preview sheets. */
    suspend fun findCachedItem(sourceId: Long, url: String): CatalogEntry? = withContext(Dispatchers.IO) {
        dao.find(sourceId, url)?.toDomain()?.also(::cacheEntry)
    }
    suspend fun hasChapters(entryId: Long): Boolean = dao.hasChapters(entryId)

    suspend fun chapters(entryId: Long): List<ChapterInfo> = dao.chapters(entryId).map { it.toDomain() }.also { cacheChapters(entryId, it) }
    suspend fun chapter(id: Long): ChapterInfo? = dao.chapter(id)?.toDomain()

    suspend fun duplicateEditions(entryId: Long): List<CatalogEditionSummary> = withContext(Dispatchers.IO) {
        val target = dao.get(entryId) ?: return@withContext emptyList()
        val title = SearchRanking.normalize(target.title)
        if (title.isEmpty()) return@withContext emptyList()
        dao.favorites()
            .filter { it.id != entryId && it.type == target.type && SearchRanking.normalize(it.title) == title }
            .map { editionSummary(it) }
    }

    suspend fun editionSummary(entryId: Long): CatalogEditionSummary? = withContext(Dispatchers.IO) {
        dao.get(entryId)?.let { editionSummary(it) }
    }

    private suspend fun editionSummary(entity: CatalogItemEntity): CatalogEditionSummary {
        val rows = dao.chapters(entity.id)
        val chapters = ChapterOrder.reading(rows.map { it.toDomain() })
        val slots = ChapterOrder.slots(chapters)
        return CatalogEditionSummary(
            entry = entity.toDomain(),
            chapterCount = slots.size,
            chaptersRead = slots.count { releases -> releases.any { it.read } },
            lastChapter = rows.filter { it.lastReadAt != null }.maxByOrNull { it.lastReadAt ?: 0L }?.toDomain(),
            tabIds = tabs.onlineTabsOf(entity.id),
        )
    }

    fun observeHistory(): Flow<List<HistoryEntry>> = dao.observeHistory().map { l ->
        l.map { HistoryEntry(it.chapter.toDomain(), it.itemTitle, it.coverUrl, it.sourceId, it.chapter.lastReadAt ?: 0) }
    }.onEach { entries ->
        entries.forEach { rememberCoverHeaders(it.sourceId, it.coverUrl) }
    }

    fun observeUpdates(): Flow<List<HistoryEntry>> = dao.observeUpdates().map { l ->
        l.map { HistoryEntry(it.chapter.toDomain(), it.itemTitle, it.coverUrl, it.sourceId, it.chapter.fetchedAt) }
    }.onEach { entries ->
        entries.forEach { rememberCoverHeaders(it.sourceId, it.coverUrl) }
    }

    suspend fun removeHistory(chapterId: Long) = dao.removeHistory(chapterId)
    suspend fun clearHistory() = dao.clearHistory()

    /** The library tabs (shared with the books since 1.5.0; online titles join them through `catalog_collections`). */
    val tabs = app.yomu.data.library.LibraryTabs(db)

    fun source(id: Long): CatalogSource = sources.get(id) ?: throw SourceException("Source $id is not installed")

    fun sourceBaseUrl(id: Long): String? =
        sources.get(id)?.let { (it as? CatalogSource)?.homeUrl ?: (it as? HttpSource)?.baseUrl }

    /** Optional observer called when catalog items are upserted/enriched (used by Recommendations pool ingestor). */
    var onItemsObserved: (suspend (sourceId: Long, items: List<SItem>, initialized: Boolean) -> Unit)? = null

    /** Stores (or refreshes) a catalog item seen in a listing and returns its local id. */
    suspend fun upsert(sourceId: Long, item: SItem): Long {
        withContext(Dispatchers.IO) { rememberCoverHeaders(sourceId, item.thumbnailUrl) }
        // Keep full-row metadata updates atomic with respect to favourites and reading settings.
        val id = db.withTransaction { upsertItem(sourceId, item) }
        if (item.links.isNotEmpty()) {
            val sorted = SearchRanking.sortLinks(item.links)
            if (sorted.isNotEmpty()) {
                bookLinksCache[Triple(id, sourceId, item.url)] = System.currentTimeMillis() to sorted
            }
        }
        if (sourceId != LocalSource.ID && !item.isNavigation && (item.initialized || item.genres.isNotEmpty() || !item.description.isNullOrBlank())) {
            runCatching { onItemsObserved?.invoke(sourceId, listOf(item), item.initialized) }
        }
        return id
    }

    private suspend fun upsertItem(sourceId: Long, item: SItem): Long {
        val existing = dao.find(sourceId, item.url)
        val type = when (item.type) {
            SourceContent.MANGA -> ContentType.MANGA
            SourceContent.NOVEL -> ContentType.NOVEL
            SourceContent.BOOK -> ContentType.BOOK
            SourceContent.AUDIO -> ContentType.AUDIO
        }
        return if (existing == null) {
            val id = dao.insert(
                CatalogItemEntity(
                    sourceId = sourceId, url = item.url, title = item.title, author = item.author, artist = item.artist,
                    description = item.description, genres = joinList(item.genres), status = item.status, coverUrl = item.thumbnailUrl,
                    type = type.name, favorite = false, categoryId = null, addedAt = 0, lastUpdateAt = 0, initialized = item.initialized,
                    memo = item.memo,
                ),
            )
            // Another writer inserted the same title between the find and the insert: the unique index ignored ours.
            if (id > 0L) id else dao.find(sourceId, item.url)?.id ?: error("Catalog item disappeared")
        } else {
            if (item.initialized || existing.coverUrl == null || (item.memo != null && item.memo != existing.memo)) {
                dao.update(
                    existing.copy(
                        title = item.title.ifBlank { existing.title },
                        author = item.author ?: existing.author,
                        artist = item.artist ?: existing.artist,
                        description = item.description ?: existing.description,
                        genres = if (item.genres.isNotEmpty()) joinList(item.genres) else existing.genres,
                        status = if (item.initialized) item.status else existing.status,
                        coverUrl = item.thumbnailUrl ?: existing.coverUrl,
                        initialized = existing.initialized || item.initialized,
                        memo = item.memo ?: existing.memo,
                    ),
                )
            }
            existing.id
        }
    }

    fun toSItem(e: CatalogItemEntity) = SItem(
        url = e.url, title = e.title, author = e.author, artist = e.artist, description = e.description,
        genres = e.genres.split(',').filter { it.isNotBlank() }, status = e.status, thumbnailUrl = e.coverUrl,
        type = when (e.type) { "NOVEL" -> SourceContent.NOVEL; "BOOK" -> SourceContent.BOOK; "AUDIO" -> SourceContent.AUDIO; else -> SourceContent.MANGA },
        initialized = e.initialized,
        memo = e.memo,
    )

    /** Covers of extension sources often need the source's Referer/User-Agent and HTTP client; register both per host. */
    fun rememberCoverHeaders(sourceId: Long, url: String?) {
        if (url.isNullOrBlank() || !url.startsWith("http")) return
        val src = sources.get(sourceId) ?: return
        SourceImageRegistry.registerUrl(url, src)
    }

    private fun rememberItemsCovers(sourceId: Long, items: Iterable<SItem>) {
        val src = sources.get(sourceId) ?: return
        items.forEach { item ->
            val url = item.thumbnailUrl
            if (!url.isNullOrBlank() && url.startsWith("http")) {
                SourceImageRegistry.registerUrl(url, src)
            }
        }
    }

    private fun ChapterEntity.toSChapter() = SChapter(url, name, number, uploadDate, scanlator, memo = memo)

    suspend fun sItem(entryId: Long): SItem? = dao.get(entryId)?.let { toSItem(it) }

    /** Fetches details and the chapter list from the source and stores them. Returns the number of new chapters. */
    suspend fun refresh(entryId: Long): Int = refreshNew(entryId).size

    /** Like [refresh], returning the ids of the new chapters (none on the first fetch of a title). */
    suspend fun refreshNew(entryId: Long, timeoutMs: Long = SourceCalls.CALL_TIMEOUT_MS): List<Long> = withContext(Dispatchers.IO) {
        val e = dao.get(entryId) ?: return@withContext emptyList()
        val src = source(e.sourceId)
        // One call: extensions (and MangaDex-like APIs) return details and chapters together.
        val (details, chapters) = sourceCall(e.sourceId, timeoutMs, stage = "details") { src.getDetailsAndChapters(toSItem(e)) }
        upsert(e.sourceId, details.copy(initialized = true))
        if (details.type == SourceContent.BOOK || details.type == SourceContent.AUDIO) return@withContext emptyList()
        syncChapters(entryId, chapters, markNew = e.favorite)
    }

    private suspend fun syncChapters(entryId: Long, remote: List<SChapter>, markNew: Boolean): List<Long> = db.withTransaction {
        val localList = dao.chapters(entryId)
        // An empty answer for a title with chapters is a failed page or a source glitch, not "every chapter removed":
        // keeping the list protects read marks and history.
        if (remote.isEmpty() && localList.isNotEmpty()) return@withTransaction emptyList()
        val local = localList.associateBy { it.url }
        val now = System.currentTimeMillis()
        val firstFetch = local.isEmpty()
        val remoteUrls = remote.mapTo(HashSet()) { it.url }
        // Chapters whose address changed (site redesigns): read marks move to the new entry with the same number and group.
        val carry = local.values.filter { it.url !in remoteUrls && it.number >= 0 && (it.read || it.bookmarked || it.lastReadAt != null) }
            .associateBy { it.number to it.scanlator.orEmpty() }
        val inserts = mutableListOf<ChapterEntity>()
        val carriedFrom = mutableListOf<Long?>()
        val updates = mutableListOf<ChapterEntity>()
        val savedCount = dao.get(entryId)?.savedChapterCount ?: 0
        val unique = remote.distinctBy { it.url }
        val positions = if (savedCount > 0 && carry.isNotEmpty()) {
            ChapterOrder.positions(unique.mapIndexed { i, chapter ->
                ChapterInfo(id = i.toLong(), entryId = entryId, url = chapter.url, name = chapter.name,
                    number = chapter.number, scanlator = chapter.scanlator, uploadDate = chapter.dateUpload, sourceOrder = i)
            })
        } else emptyMap()
        unique.forEachIndexed { i, c ->
            val old = local[c.url]
            if (old == null) {
                val withinSnapshot = ChapterOrder.canCarryProgress(savedCount, positions[i.toLong()] ?: 1)
                val prev = if (c.number >= 0 && withinSnapshot) carry[c.number to c.scanlator.orEmpty()] else null
                inserts += ChapterEntity(
                    itemId = entryId, url = c.url, name = c.name, number = c.number, scanlator = c.scanlator, uploadDate = c.dateUpload,
                    read = prev?.read ?: false, bookmarked = prev?.bookmarked ?: false, lastPageRead = prev?.lastPageRead ?: 0,
                    downloaded = false, localPath = null, isNew = markNew && !firstFetch && prev == null, sourceOrder = i, fetchedAt = now,
                    lastReadAt = prev?.lastReadAt, memo = c.memo,
                )
                carriedFrom += prev?.id
            } else {
                val nextMemo = c.memo ?: old.memo
                val nextDate = c.dateUpload.takeIf { it > 0 } ?: old.uploadDate
                if (old.name != c.name || old.sourceOrder != i || old.scanlator != c.scanlator || old.memo != nextMemo ||
                    old.uploadDate != nextDate || old.number != c.number
                ) {
                    updates += old.copy(name = c.name, sourceOrder = i, scanlator = c.scanlator, number = c.number, memo = nextMemo, uploadDate = nextDate)
                }
            }
        }
        val ids = if (inserts.isNotEmpty()) dao.insertChapters(inserts) else emptyList()
        if (updates.isNotEmpty()) dao.updateChapters(updates)
        val removed = local.keys - remoteUrls
        val carried = ids.indices.filter { ids[it] > 0 }.mapNotNullTo(HashSet()) { carriedFrom[it] }
        // Downloaded chapters stay (their files are still readable); bookmarks stay unless they moved to the new entry.
        val removable = removed.mapNotNull { local[it] }.filter { !it.downloaded && (!it.bookmarked || it.id in carried) }.map { it.id }
        if (removable.isNotEmpty()) {
            removable.chunked(SQL_IN_CHUNK).forEach { dao.deleteChapters(it) }
        }
        if (inserts.isNotEmpty() || updates.isNotEmpty() || removable.isNotEmpty()) {
            val reading = ChapterOrder.reading(dao.chapters(entryId).map { it.toDomain() })
            dao.snapshotChapterCount(entryId, ChapterOrder.slots(reading).size)
        }
        val fresh = inserts.indices.filter { carriedFrom[it] == null }.mapNotNull { ids.getOrNull(it)?.takeIf { id -> id > 0 } }
        if (fresh.isNotEmpty() && !firstFetch) dao.get(entryId)?.let { dao.update(it.copy(lastUpdateAt = now)) }
        if (firstFetch) emptyList() else fresh
    }

    /** Adds the title to the online library (in the [tabIds]) or removes it (it also leaves its tabs). */
    suspend fun setFavorite(entryId: Long, favorite: Boolean, tabIds: Set<Long> = emptySet()) {
        db.withTransaction {
            dao.setFavorite(entryId, favorite, null, System.currentTimeMillis())
            if (favorite) tabIds.forEach { tabs.setOnline(listOf(entryId), it, true) } else tabs.forgetOnline(listOf(entryId))
        }
        if (favorite && dao.chapters(entryId).isEmpty()) runCatching { refresh(entryId) }
    }

    /** Called after a chapter is explicitly marked read or finished, once per title: trackers and retention both listen. */
    data class ChaptersRead(
        val itemId: Long,
        val chapterIds: Set<Long>,
        val finishedChapterId: Long? = null,
    )

    val chaptersReadListeners = mutableListOf<suspend (ChaptersRead) -> Unit>()

    suspend fun setRead(ids: Collection<Long>, read: Boolean) {
        val changed = db.withTransaction {
            ids.distinct().chunked(900).flatMap { batch ->
                val unread = if (read) dao.unreadChapters(batch) else emptyList()
                dao.setRead(batch, read)
                unread
            }
        }
        changed.groupBy { it.itemId }.forEach { (itemId, chapters) ->
            val event = ChaptersRead(itemId, chapters.mapTo(linkedSetOf()) { it.id })
            chaptersReadListeners.forEach { it(event) }
        }
    }

    suspend fun setBookmarked(ids: Collection<Long>, bookmarked: Boolean) {
        if (ids.isEmpty()) return
        db.withTransaction {
            ids.distinct().chunked(SQL_IN_CHUNK).forEach { dao.setBookmarked(it, bookmarked) }
        }
    }
    suspend fun clearNew(entryId: Long) = dao.clearNew(entryId)
    suspend fun setReaderSettings(entryId: Long, json: String?) = dao.setReaderSettings(entryId, json)
    suspend fun readerSettings(entryId: Long): String? = dao.get(entryId)?.readerSettingsJson

    suspend fun saveProgress(chapterId: Long, page: Int, finished: Boolean) {
        // Incognito: no automatic persistent progress and no automatic read mark — the position lives in the open
        // session only. An explicit "mark read" by the user is a different call and is still honoured.
        if (settings.incognito.get()) return
        val event = db.withTransaction {
            val chapter = dao.chapter(chapterId) ?: return@withTransaction null
            val id = chapter.itemId
            dao.saveProgress(chapterId, page, System.currentTimeMillis(), finished)
            val justFinished = finished && !chapter.read
            // Older libraries may not have a migration snapshot yet.
            if (!justFinished && dao.get(id)?.savedChapterCount != 0) return@withTransaction null
            val reading = ChapterOrder.reading(dao.chapters(id).map { it.toDomain() })
            dao.snapshotChapterCount(id, ChapterOrder.slots(reading).size)
            if (justFinished) {
                // When numbering is reliable, other releases of the same chapter are marked read with it.
                val alternatives = ChapterNavigation.alternativeReleases(reading, chapterId)
                if (alternatives.isNotEmpty()) dao.setRead(alternatives, true)
                ChaptersRead(id, setOf(chapterId) + alternatives, chapterId)
            } else null
        } ?: return
        if (finished) {
            val key = event.itemId.toString()
            if (key !in settings.trackPromptCompletedTitles.get()) {
                settings.trackPromptCompletedTitles.update { it + key }
            }
            chaptersReadListeners.forEach { it(event) }
        }
    }

    /** The next check of every favourite, decided by the same policy the worker uses. */
    suspend fun checkPlan(): List<app.yomu.domain.catalog.PlannedCheck> = withContext(Dispatchers.IO) {
        val rows = dao.checkRows().filter { it.item.type != ContentType.BOOK.name && it.item.type != ContentType.AUDIO.name }
        val interval = runCatching { settings.updateIntervalHours.get() }.getOrDefault(6)
        val restrictions = runCatching { settings.updateRestrictions.get() }.getOrDefault(emptySet())
            .mapNotNull { name -> UpdateRestriction.entries.firstOrNull { it.name == name } }
            .toSet()
        val excluded = runCatching { settings.updateExcludedShelves.get() }.getOrDefault(emptySet())
            .mapNotNull { it.toLongOrNull() }
            .toSet()
        val shelves = db.collections().allItemRefs().groupBy({ it.itemId }, { it.collectionId })
        val dates = if (rows.isEmpty()) emptyMap() else rows.map { it.item.id }.distinct().chunked(SQL_IN_CHUNK).flatMap { dao.uploadDates(it) }.groupBy({ it.itemId }, { it.uploadDate })
        val now = System.currentTimeMillis()
        rows.map { row ->
            val sourceAvailable = sources.get(row.item.sourceId) != null
            val status = when {
                row.lastReadAt == null -> "NEW"
                row.unread > 0 -> "READING"
                else -> "FINISHED"
            }
            val decision = UpdatePolicy.decide(
                title = UpdateTitleState(
                    status = status,
                    unreadChapters = row.unread,
                    chapterCount = 0,
                    shelfIds = shelves[row.item.id].orEmpty().toSet(),
                    lastAttemptAt = row.item.lastCheckAt,
                    lastSuccessAt = row.item.lastCheckSuccessAt,
                    intervalOverrideHours = row.item.updateIntervalHours,
                    excludedFromUpdates = row.item.updateExcluded,
                ),
                now = now,
                intervalHours = interval,
                restrictions = restrictions,
                excludedShelves = excluded,
                uploadDates = dates[row.item.id].orEmpty(),
                sourceAvailable = sourceAvailable,
            )
            app.yomu.domain.catalog.PlannedCheck(
                titleId = row.item.id,
                title = row.item.title,
                nextCheckAt = if (decision.eligible) now else (decision.nextCheckAt ?: 0),
                reason = decision.reason,
                shelfIds = shelves[row.item.id].orEmpty().toSet(),
            )
        }.sortedWith(compareBy({ if (it.nextCheckAt <= 0) Long.MAX_VALUE else it.nextCheckAt }, { it.title.lowercase() }))
    }

    /** Every library shelf, shared by books and online titles; sorted in the user's order. */
    suspend fun shelves(): List<app.yomu.domain.model.BookCollection> = withContext(Dispatchers.IO) {
        db.collections().all()
            .sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))
            .map { app.yomu.domain.model.BookCollection(it.id, it.name, 0) }
    }

    /** A title's own check interval; null restores the app-wide one. */
    suspend fun setUpdateInterval(entryId: Long, hours: Int?) = withContext(Dispatchers.IO) {
        dao.setUpdateInterval(entryId, hours?.coerceIn(1, 24 * 30))
    }

    /** The shortest own interval among library titles, so the periodic worker can run often enough for all of them. */
    suspend fun shortestUpdateIntervalHours(): Int? = withContext(Dispatchers.IO) { dao.shortestUpdateIntervalHours() }

    /** Leaves a title out of (or back in) the automatic checks. Its history is untouched. */
    suspend fun setUpdateExcluded(entryId: Long, excluded: Boolean) = withContext(Dispatchers.IO) {
        dao.setUpdateExcluded(entryId, excluded)
    }

    /**
     * Checks all favourites for new chapters. Sources are checked in parallel, the titles of one source one after another
     * (with a short pause) so that a big library does not hit a single site with dozens of parallel requests.
     */
    suspend fun checkUpdates(
        onProgress: (Int, Int) -> Unit = { _, _ -> },
        force: Boolean = false,
        onTitleUpdated: (suspend (TitleUpdate) -> Unit)? = null,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        sources.awaitReady()
        val rows = dao.checkRows().filter { it.item.type != ContentType.BOOK.name && it.item.type != ContentType.AUDIO.name && sources.get(it.item.sourceId) != null }
        // One policy decides for every title: the interval, the title's own upload rhythm, the chosen restrictions and
        // the shelves the user excluded. The decision is pure (UpdatePolicy), this method only feeds it.
        val interval = runCatching { settings.updateIntervalHours.get() }.getOrDefault(6)
        val restrictions = runCatching { settings.updateRestrictions.get() }.getOrDefault(emptySet())
            .mapNotNull { name -> UpdateRestriction.entries.firstOrNull { it.name == name } }
            .toSet()
        val excluded = runCatching { settings.updateExcludedShelves.get() }.getOrDefault(emptySet())
            .mapNotNull { it.toLongOrNull() }
            .toSet()
        val shelves = db.collections().allItemRefs().groupBy({ it.itemId }, { it.collectionId })
        val dates = if (rows.isEmpty()) emptyMap() else rows.map { it.item.id }.distinct().chunked(SQL_IN_CHUNK).flatMap { dao.uploadDates(it) }.groupBy({ it.itemId }, { it.uploadDate })
        val now = System.currentTimeMillis()
        val deadline = now + UPDATE_CHECK_BUDGET_MS
        val skippedTitles = mutableListOf<Pair<String, UpdateSkip>>()
        val due = rows.filter { row ->
            val status = when {
                row.lastReadAt == null -> "NEW"
                row.unread > 0 -> "READING"
                else -> "FINISHED"
            }
            val publication = when (row.item.status) {
                2 -> PublicationStatus.ENDED
                1 -> PublicationStatus.ONGOING
                else -> PublicationStatus.UNKNOWN
            }
            val decision = UpdatePolicy.decide(
                title = UpdateTitleState(
                    status = status,
                    unreadChapters = row.unread,
                    chapterCount = 0,
                    shelfIds = shelves[row.item.id].orEmpty().toSet(),
                    lastAttemptAt = row.item.lastCheckAt,
                    lastSuccessAt = row.item.lastCheckSuccessAt,
                    intervalOverrideHours = row.item.updateIntervalHours,
                    excludedFromUpdates = row.item.updateExcluded,
                    publication = publication,
                ),
                now = now,
                intervalHours = interval,
                restrictions = restrictions,
                excludedShelves = excluded,
                uploadDates = dates[row.item.id].orEmpty(),
                force = force,
            )
            if (!decision.eligible) skippedTitles += row.item.title to (decision.reason ?: UpdateSkip.INTERVAL)
            decision.eligible
        }
        val updated = mutableListOf<TitleUpdate>()
        val failed = mutableListOf<Pair<String, Throwable>>()
        val parallelSources = Semaphore(4)
        var done = 0
        coroutineScope {
            due.groupBy { it.item.sourceId }.values.map { group ->
                async {
                    parallelSources.withPermit {
                        var consecutiveTimeouts = 0
                        for (i in group.indices) {
                            if (System.currentTimeMillis() >= deadline) break
                            val f = group[i]
                            if (i > 0) delay(UPDATE_PAUSE_MS)
                            val r = runCatching { refreshNew(f.item.id, SourceCalls.UPDATE_TIMEOUT_MS) }
                            // A cancelled check stops here; a CancellationException thrown by a source itself is just a failed title.
                            ensureActive()
                            val err = r.exceptionOrNull()
                            val isTimeout = err is kotlinx.coroutines.TimeoutCancellationException ||
                                err is java.net.SocketTimeoutException ||
                                err?.cause is java.net.SocketTimeoutException
                            consecutiveTimeouts = if (isTimeout) consecutiveTimeouts + 1 else 0
                            var newlyUpdated: TitleUpdate? = null
                            synchronized(updated) {
                                r.onSuccess { ids ->
                                    if (ids.isNotEmpty()) {
                                        val u = TitleUpdate(f.item.id, f.item.title, ids)
                                        updated += u
                                        newlyUpdated = u
                                    }
                                }
                                err?.let { failed += f.item.title to it }
                                done++
                                onProgress(done, due.size)
                            }
                            newlyUpdated?.let { runCatching { onTitleUpdated?.invoke(it) } }
                            // The attempt is recorded even when it failed; the success time only moves on a real answer.
                            dao.recordCheck(f.item.id, now, success = r.isSuccess)
                            if (consecutiveTimeouts >= MAX_CONSECUTIVE_SOURCE_TIMEOUTS) {
                                timber.log.Timber.w("Stopping update poll for source ${f.item.sourceId} after $consecutiveTimeouts consecutive timeouts")
                                break
                            }
                        }
                    }
                }
            }.forEach { it.await() }
        }
        UpdateCheckResult(updated.sortedBy { it.title.lowercase() }, failed, due.size, skipped = rows.size - due.size, skippedTitles = skippedTitles.sortedBy { it.first.lowercase() })
    }

    /** Sources asked by global search, in the order of the source list: pinned, recently used, then by name. */
    private fun searchTargets(
        onlyContent: SourceContent?, langs: Set<String>, pinnedOnly: Boolean,
        formats: Set<SourceContent>?, unpinnedOnly: Boolean,
    ): List<SourceInfo> {
        return sources.infos.value.filter { info ->
            info.enabled && !info.hidden && info.capabilities.search && sources.isShown(info, langs) &&
                (!pinnedOnly || info.pinned) &&
                (!unpinnedOnly || !info.pinned) &&
                (formats == null || info.content in formats) &&
                (onlyContent == null || info.content == onlyContent) &&
                (info.kind != SourceInfo.Kind.LOCAL || sources.local.isConfigured)
        }.sortedWith(compareByDescending<SourceInfo> { it.pinned }.thenByDescending { it.lastUsedAt }.thenBy { it.name.lowercase() })
    }

    /**
     * Streams tag suggestions with group metadata across eligible sources (cached schemas + DB genres first,
     * then parallel filter scans, built-in remote tag catalogs, and lazy extension filter re-polls).
     */
    fun observeSearchTagSuggestions(
        content: SourceContent?,
        languages: Set<String>,
        pinnedOnly: Boolean,
        hideAdult: Boolean,
        formats: Set<SourceContent>? = null,
        unpinnedOnly: Boolean = false,
    ): Flow<SearchTagSnapshot> = channelFlow {
        sources.ready.first { it }
        val targets = searchTargets(content, languages, pinnedOnly, formats, unpinnedOnly)
            .filter { !hideAdult || !it.isNsfw }
        if (targets.isEmpty()) {
            send(SearchTagSnapshot(emptyList(), loading = false))
            return@channelFlow
        }

        val cachedDbTags = targets.groupBy { it.isNsfw }.flatMap { (adult, group) ->
            group.map { it.id }.chunked(500)
                .flatMap { chunk -> dao.distinctGenresForSources(chunk) }
                .flatMap { raw -> raw.split(',').map { SearchTagItem(it.trim(), sourceCount = 0, adult = adult) } }
        }

        fun emitSnapshot(loading: Boolean) {
            trySend(aggregateTagSnapshot(targets, cachedDbTags, loading))
        }

        // Phase 0: immediate cached schemas + local DB genres
        emitSnapshot(loading = true)

        // Phase 1: parallel fast scan of getFilterList() across all eligible sources
        val scanSem = Semaphore(TAG_SCAN_CONCURRENCY)
        val lazyTargets = Collections.synchronizedList(mutableListOf<SourceInfo>())
        val warmCandidates = Collections.synchronizedList(mutableListOf<CatalogSource>())
        coroutineScope {
            for (info in targets) {
                launch(Dispatchers.IO) {
                    scanSem.withPermit {
                        val src = try {
                            source(info.id)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Throwable) {
                            return@withPermit
                        }
                        val schema = try {
                            withTimeoutOrNull(FAST_FILTER_SCHEMA_MS) { src.getFilterList() }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Throwable) {
                            null
                        } ?: return@withPermit
                        val entries = schema.searchTagEntries()
                        if (entries.isNotEmpty()) {
                            cacheSourceTags(info.id, entries)
                        }
                        if (schema.hasReloadHint()) {
                            lazyTargets += info
                        }
                        if (src is MangaDexSource || src is RanobeLibSource) {
                            warmCandidates += src
                        }
                    }
                }
            }
        }

        val online = isOnline()
        val seenWarmKeys = HashSet<String>()
        val warmTargets = if (online) {
            warmCandidates.filter { src ->
                when (src) {
                    is MangaDexSource -> seenWarmKeys.add("md:${src.lang}")
                    is RanobeLibSource -> seenWarmKeys.add("rl")
                    else -> false
                }
            }
        } else {
            emptyList()
        }

        val needsPhase2 = online && (lazyTargets.isNotEmpty() || warmTargets.isNotEmpty())
        emitSnapshot(loading = needsPhase2)

        if (!needsPhase2) return@channelFlow

        // Phase 2: warm built-in tag catalogs + re-poll lazy extensions
        coroutineScope {
            for (src in warmTargets) {
                launch(Dispatchers.IO) {
                    scanSem.withPermit {
                        try {
                            withTimeoutOrNull(WARM_TAGS_TIMEOUT_MS) {
                                when (src) {
                                    is MangaDexSource -> src.warmTagCatalog()
                                    is RanobeLibSource -> src.warmGenres()
                                }
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Throwable) {
                            // Best-effort warming; keep existing static genres on failure.
                        }
                        var refreshed = false
                        for (info in targets) {
                            val matchesWarm = (src is MangaDexSource && info.name == "MangaDex" && info.lang == src.lang) ||
                                info.id == src.id
                            if (!matchesWarm) continue
                            val entries = try {
                                source(info.id).getFilterList().searchTagEntries()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Throwable) {
                                emptyList()
                            }
                            if (entries.isNotEmpty() && entries != getCachedSourceTags(info.id)) {
                                cacheSourceTags(info.id, entries)
                                refreshed = true
                            }
                        }
                        if (refreshed) emitSnapshot(loading = true)
                    }
                }
            }

            if (lazyTargets.isNotEmpty()) {
                launch(Dispatchers.IO) {
                    val pending = lazyTargets.toMutableList()
                    val pollDelays = longArrayOf(700L, 1_500L, 2_500L)
                    for (waitMs in pollDelays) {
                        if (pending.isEmpty()) break
                        delay(waitMs)
                        var updated = false
                        val stillPending = Collections.synchronizedList(mutableListOf<SourceInfo>())
                        coroutineScope {
                            for (info in pending) {
                                launch(Dispatchers.IO) {
                                    scanSem.withPermit {
                                        val schema = try {
                                            withTimeoutOrNull(FAST_FILTER_SCHEMA_MS) { source(info.id).getFilterList() }
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Throwable) {
                                            null
                                        }
                                        if (schema == null) {
                                            stillPending += info
                                            return@withPermit
                                        }
                                        val entries = schema.searchTagEntries()
                                        if (entries.isNotEmpty() && entries != getCachedSourceTags(info.id)) {
                                            cacheSourceTags(info.id, entries)
                                            updated = true
                                        }
                                        if (schema.hasReloadHint()) {
                                            stillPending += info
                                        }
                                    }
                                }
                            }
                        }
                        pending.clear()
                        pending.addAll(stillPending)
                        if (updated) {
                            emitSnapshot(loading = pending.isNotEmpty() || warmTargets.isNotEmpty())
                        }
                    }
                }
            }
        }

        send(aggregateTagSnapshot(targets, cachedDbTags, loading = false))
    }.conflate().flowOn(Dispatchers.IO)

    private fun aggregateTagSnapshot(
        targets: List<SourceInfo>,
        cachedDbTags: List<SearchTagItem>,
        loading: Boolean,
    ): SearchTagSnapshot {
        data class Acc(
            val label: String,
            val group: String?,
            val sourceIds: MutableSet<Long>,
            var adult: Boolean,
        )
        val russian = java.util.Locale.getDefault().language.equals("ru", ignoreCase = true)
        val merged = LinkedHashMap<String, Acc>()
        fun mergeTag(rawLabel: String, groupName: String?, sourceId: Long?, adult: Boolean) {
            for (part in GenreMatcher.splitRawTag(rawLabel)) {
                val clean = part.trim()
                if (clean.isEmpty()) continue
                val canonical = GenreMatcher.findGenre(clean)
                val key = canonical?.key ?: GenreMatcher.normalize(clean)
                if (key.isEmpty() || key in GenreMatcher.NON_MEANINGFUL_TAGS) continue
                val displayLabel = canonical?.let { if (russian) it.ru else it.en } ?: clean
                val cleanGroup = groupName?.trim()?.takeIf { it.isNotEmpty() }
                val prev = merged[key]
                if (prev == null) {
                    val srcSet = linkedSetOf<Long>()
                    if (sourceId != null) srcSet += sourceId
                    merged[key] = Acc(displayLabel, cleanGroup, srcSet, adult)
                } else {
                    if (sourceId != null) prev.sourceIds += sourceId
                    prev.adult = prev.adult && adult
                    if (prev.group == null && cleanGroup != null) {
                        merged[key] = prev.copy(group = cleanGroup)
                    }
                }
            }
        }
        for (info in targets) {
            val entries = getCachedSourceTags(info.id) ?: continue
            for ((rawLabel, groupName) in entries) {
                mergeTag(rawLabel, groupName, info.id, info.isNsfw)
            }
        }
        for (rawDb in cachedDbTags) {
            mergeTag(rawDb.label, rawDb.group, sourceId = null, adult = rawDb.adult)
        }
        val items = merged.values
            .map { SearchTagItem(label = it.label, group = it.group, sourceCount = it.sourceIds.size, adult = it.adult) }
            .sortedWith(compareByDescending<SearchTagItem> { it.sourceCount }.thenBy { it.label.lowercase() })
        return SearchTagSnapshot(tags = items, loading = loading)
    }

    /** Read filter declarations for eligible sources and return collected tag labels. */
    suspend fun searchTagSuggestions(
        content: SourceContent?,
        languages: Set<String>,
        pinnedOnly: Boolean,
        hideAdult: Boolean,
    ): List<String> = observeSearchTagSuggestions(content, languages, pinnedOnly, hideAdult)
        .lastOrNull()?.tags?.map { it.label }.orEmpty()

    /** First page of [query] in one source, without duplicates and with the best title matches first. */
    suspend fun searchSource(sourceId: Long, query: String): List<SItem> {
        val s = source(sourceId)
        val page = sourceCall(sourceId, SourceCalls.SEARCH_TIMEOUT_MS) { s.search(query, s.getFilterList(), 1) }
        rememberItemsCovers(sourceId, page.items)
        return SearchRanking.rank(page.items.distinctBy { it.url }, query)
    }

    /** Fast first-page search with a shorter timeout and single attempt for responsive catalog search. */
    suspend fun searchSourceFast(sourceId: Long, query: String, timeoutMs: Long = FAST_TIMEOUT_MS): List<SItem> {
        val s = source(sourceId)
        val page = sourceCall(sourceId, timeoutMs, attempts = 1) { s.search(query, s.getFilterList(), 1) }
        rememberItemsCovers(sourceId, page.items)
        return SearchRanking.rank(page.items.distinctBy { it.url }, query)
    }

    /** Rebuild the same filter plan as global search, without reusing mutable extension filters. */
    suspend fun retrySourceSearch(
        sourceId: Long,
        query: String,
        genres: List<String>,
        fast: Boolean,
        timeoutMs: Long = FAST_TIMEOUT_MS,
    ): List<SItem> = withContext(Dispatchers.IO) {
        val keys = normalizedGenreKeys(genres)
        if (keys.isEmpty()) {
            return@withContext if (fast) searchSourceFast(sourceId, query, timeoutMs) else searchSource(sourceId, query)
        }
        val plan = genrePlan(source(sourceId), query, keys) ?: return@withContext emptyList()
        searchSourceWithGenres(sourceId, query, plan.filters, plan.matchedCount, keys, fast, timeoutMs)
    }

    private fun normalizedGenreKeys(genres: List<String>) = genres.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    private fun genrePlan(src: CatalogSource, query: String, keys: List<String>): GenreApplyResult? {
        val applied = runCatching { GenreMatcher.applyGenres(src.getFilterList(), keys) }
            .getOrElse { GenreApplyResult(FilterList(), 0) }
        return applied.takeUnless { it.matchedCount == 0 && query.isBlank() && keys.none(GenreMatcher::isExcluded) }
    }

    private suspend fun searchSourceWithGenres(
        sourceId: Long,
        query: String,
        filters: FilterList?,
        matchedCount: Int,
        genres: List<String>,
        fast: Boolean,
        timeoutMs: Long,
    ): List<SItem> {
        val s = source(sourceId)
        val effectiveFilters = if (matchedCount > 0 && filters != null) filters else s.getFilterList()
        val callTimeout = if (fast) timeoutMs else SourceCalls.SEARCH_TIMEOUT_MS
        val attempts = if (fast) 1 else 2
        val page = sourceCall(sourceId, callTimeout, attempts = attempts) { s.search(query, effectiveFilters, 1) }
        rememberItemsCovers(sourceId, page.items)
        val distinct = page.items.distinctBy { it.url }
        // Some sources can apply only one genre. A missing tag list cannot
        // confirm the remaining selections, so don't show unfiltered results.
        val selection = GenreMatcher.Selection(genres)
        val filtered = distinct.filter { item -> matchesSearchGenres(item.genres, genres, matchedCount, selection) }
        return SearchRanking.rank(filtered, query)
    }

    /**
     * Searches all enabled sources in parallel. Rows keep the order of the source list while results arrive (the list
     * does not jump); the screen may hide empty rows.
     */
    fun globalSearch(
        query: String,
        onlyContent: SourceContent? = null,
        languages: Set<String>? = null,
        pinnedOnly: Boolean = false,
        concurrency: Int = 5,
        fast: Boolean = false,
        timeoutMs: Long = SourceCalls.SEARCH_TIMEOUT_MS,
        genres: List<String> = emptyList(),
        formats: Set<SourceContent>? = null,
        unpinnedOnly: Boolean = false,
    ): Flow<List<GlobalSearchResult>> = channelFlow {
        sources.ready.first { it }
        val targets = searchTargets(onlyContent, languages ?: sources.languages.value, pinnedOnly, formats, unpinnedOnly)
        val normalizedGenres = normalizedGenreKeys(genres)
        // Publish the ordered rows immediately. Display order stays stable while launch order puts healthy sources
        // ahead of unstable or circuit-open ones so dead hosts never stall the first semaphore slots.
        val results = LinkedHashMap<Long, GlobalSearchResult>()
        targets.forEach { info ->
            val name = info.lang.takeIf { it.isNotBlank() && it != "all" && it != "multi" }
                ?.let { "${info.name} ($it)" } ?: info.name
            results[info.id] = GlobalSearchResult(info.id, name, emptyList(), loading = true)
        }
        send(results.values.toList())
        val launchTargets = targets.sortedBy { info ->
            when {
                healthTracker.isCircuitOpen(info.id) -> 2
                healthTracker[info.id].unstable -> 1
                else -> 0
            }
        }
        val semaphore = Semaphore(concurrency.coerceAtLeast(1))
        var remaining = launchTargets.size
        var lastEmitNs = 0L
        var pendingFlush: kotlinx.coroutines.Job? = null
        fun publishLocked() {
            val isFirst = lastEmitNs == 0L
            val isDone = remaining <= 0
            val nowNs = System.nanoTime()
            if (isFirst || isDone || (nowNs - lastEmitNs) >= 120_000_000L) {
                pendingFlush?.cancel()
                pendingFlush = null
                lastEmitNs = nowNs
                trySend(results.values.toList())
            } else if (pendingFlush == null) {
                pendingFlush = launch {
                    kotlinx.coroutines.delay(120)
                    synchronized(results) {
                        pendingFlush = null
                        lastEmitNs = System.nanoTime()
                        trySend(results.values.toList())
                    }
                }
            }
        }
        launchTargets.forEach { info ->
            launch(Dispatchers.IO) {
                val r = semaphore.withPermit {
                    runCatching {
                        if (normalizedGenres.isEmpty()) {
                            if (fast) searchSourceFast(info.id, query, timeoutMs) else searchSource(info.id, query)
                        } else {
                            val plan = genrePlan(source(info.id), query, normalizedGenres)
                            if (plan == null) {
                                synchronized(results) {
                                    results.remove(info.id)
                                    remaining--
                                    publishLocked()
                                }
                                return@launch
                            }
                            ensureActive()
                            searchSourceWithGenres(
                                sourceId = info.id,
                                query = query,
                                filters = plan.filters,
                                matchedCount = plan.matchedCount,
                                genres = normalizedGenres,
                                fast = fast,
                                timeoutMs = timeoutMs,
                            )
                        }
                    }
                }
                ensureActive() // the search was cancelled (new query, screen closed); otherwise any error belongs to this row
                synchronized(results) {
                    results[info.id] = results.getValue(info.id).copy(items = r.getOrNull().orEmpty(), error = r.exceptionOrNull(), loading = false)
                    remaining--
                    publishLocked()
                }
            }
        }
    }.conflate()

    private data class BrowseCacheKey(val sourceId: Long, val mode: BrowseMode, val page: Int)
    /** Waits for extension and saved-source loading to finish so cold background workers see all sources. */
    suspend fun awaitSourcesReady(timeoutMs: Long = 15_000L): Boolean = sources.awaitReady(timeoutMs)

    private val browseCache = object : LinkedHashMap<BrowseCacheKey, TimedValue<ItemsPage>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<BrowseCacheKey, TimedValue<ItemsPage>>?): Boolean = size > 32
    }
    private val browseCacheLocks = Array(16) { kotlinx.coroutines.sync.Mutex() }

    private suspend fun cachedBrowse(
        sourceId: Long,
        mode: BrowseMode,
        page: Int,
        fetch: suspend () -> ItemsPage,
    ): ItemsPage {
        val key = BrowseCacheKey(sourceId, mode, page)
        val now = System.currentTimeMillis()
        synchronized(browseCache) { browseCache[key] }?.takeIf { now - it.storedAtMs < BROWSE_CACHE_TTL_MS }?.let { return it.value }
        return browseCacheLocks[(key.hashCode() and 0x7FFFFFFF) % browseCacheLocks.size].withLock {
            val again = System.currentTimeMillis()
            synchronized(browseCache) { browseCache[key] }?.takeIf { again - it.storedAtMs < BROWSE_CACHE_TTL_MS }?.let { return@withLock it.value }
            fetch().also { result ->
                if (result.items.isNotEmpty()) {
                    synchronized(browseCache) { browseCache[key] = TimedValue(result, System.currentTimeMillis()) }
                }
            }
        }
    }

    /** Drops cached page-1 browse results for [sourceId]/[mode] (used by explicit pull-to-refresh). */
    fun invalidateBrowseCache(sourceId: Long, mode: BrowseMode) {
        synchronized(browseCache) { browseCache.remove(BrowseCacheKey(sourceId, mode, 1)) }
    }

    /** Lightweight page-1 preview used to populate Source Hub carousels without mutating source usage order. */
    suspend fun browsePreview(sourceId: Long, mode: BrowseMode): ItemsPage {
        val s = source(sourceId)
        val fetch: suspend () -> ItemsPage = {
            sourceCall(sourceId, timeoutMs = FAST_TIMEOUT_MS, attempts = 1, stage = "catalog") {
                when (mode) {
                    BrowseMode.POPULAR -> s.getPopular(1)
                    BrowseMode.LATEST -> s.getLatest(1)
                    BrowseMode.SEARCH -> s.search("", s.getFilterList(), 1)
                    BrowseMode.NAVIGATE -> s.browse("", 1)
                }
            }.also { rememberItemsCovers(sourceId, it.items) }
        }
        return if (mode == BrowseMode.POPULAR || mode == BrowseMode.LATEST) {
            cachedBrowse(sourceId, mode, 1, fetch)
        } else {
            fetch()
        }
    }

    suspend fun browse(sourceId: Long, mode: BrowseMode, page: Int, query: String = "", filters: app.yomu.source.FilterList? = null, url: String? = null): ItemsPage {
        val s = source(sourceId)
        sources.touch(sourceId)
        val fetch: suspend () -> ItemsPage = {
            sourceCall(sourceId, stage = if (mode == BrowseMode.SEARCH) "search" else "catalog") {
                when (mode) {
                    BrowseMode.POPULAR -> s.getPopular(page)
                    BrowseMode.LATEST -> s.getLatest(page)
                    BrowseMode.SEARCH -> s.search(query, filters ?: s.getFilterList(), page)
                    BrowseMode.NAVIGATE -> s.browse(url.orEmpty(), page)
                }
            }.also { rememberItemsCovers(sourceId, it.items) }
        }
        return if ((mode == BrowseMode.POPULAR || mode == BrowseMode.LATEST) && page == 1) {
            cachedBrowse(sourceId, mode, page, fetch)
        } else {
            fetch()
        }
    }

    /** Checks the first real catalog page without recording a visit or fetching another page. */
    suspend fun checkSourceAvailability(sourceId: Long) {
        val source = source(sourceId)
        if (!isOnline()) throw AppError.NoNetwork()
        val capabilities = sources.capabilitiesOf(source)
        require(capabilities.popular || capabilities.latest)
        sourceCall(sourceId, timeoutMs = 12_000, attempts = 1) {
            if (capabilities.popular) source.getPopular(1) else source.getLatest(1)
        }
    }

    fun bookDownloadHeaders(sourceId: Long, url: String): Map<String, String> = when (val source = source(sourceId)) {
        is OpdsSource -> source.downloadHeaders(url)
        else -> source.imageHeaders()
    }

    private val bookLinksCache = java.util.concurrent.ConcurrentHashMap<Triple<Long, Long, String>, Pair<Long, List<SBookLink>>>()

    /** Synchronous cache peek so book pages open on frame 0 without a loading spinner when links are known. */
    fun peekBookLinks(entryId: Long): List<SBookLink>? {
        val now = System.currentTimeMillis()
        for ((key, value) in bookLinksCache) {
            if (key.first == entryId && value.second.isNotEmpty() && now - value.first < BOOK_LINKS_TTL_MS) {
                return value.second
            }
        }
        return null
    }

    fun invalidateBookLinks(entryId: Long) {
        bookLinksCache.keys.removeIf { it.first == entryId }
    }

    /** Download links of a catalog book: duplicates removed, preferred formats first (EPUB, FB2, MOBI/AZW3, PDF…). */
    suspend fun bookLinks(entryId: Long): List<SBookLink> {
        val e = dao.get(entryId) ?: error("Entry not found")
        val cacheKey = Triple(entryId, e.sourceId, e.url)
        val now = System.currentTimeMillis()
        bookLinksCache[cacheKey]?.let { (ts, cached) ->
            if (cached.isNotEmpty() && now - ts < BOOK_LINKS_TTL_MS) return cached
        }
        val source = source(e.sourceId)
        val item = toSItem(e)
        var detailsMs = 0L
        var linksMs = 0L
        val links = sourceCall(e.sourceId, stage = "links") {
            // Try direct link resolution first (most book sources resolve from url/memo without an extra getDetails roundtrip).
            val t1 = android.os.SystemClock.elapsedRealtime()
            val direct = source.getDownloadLinks(item)
            linksMs = android.os.SystemClock.elapsedRealtime() - t1
            if (direct.isNotEmpty() || item.initialized) {
                direct
            } else {
                val t0 = android.os.SystemClock.elapsedRealtime()
                val fetched = withTimeoutOrNull(BOOK_DETAILS_TIMEOUT_MS) {
                    runCatching { source.getDetails(item) }.getOrElse { if (it is CancellationException) throw it else item }
                } ?: item
                detailsMs = android.os.SystemClock.elapsedRealtime() - t0
                if (fetched === item) {
                    emptyList()
                } else {
                    val t2 = android.os.SystemClock.elapsedRealtime()
                    val resolved = source.getDownloadLinks(fetched.copy(links = fetched.links.ifEmpty { item.links }))
                    linksMs += android.os.SystemClock.elapsedRealtime() - t2
                    resolved
                }
            }
        }
        val sorted = SearchRanking.sortLinks(links)
        timber.log.Timber.d("bookLinks: source=%d detailsMs=%d linksMs=%d count=%d", e.sourceId, detailsMs, linksMs, sorted.size)
        if (sorted.isNotEmpty()) {
            bookLinksCache[cacheKey] = System.currentTimeMillis() to sorted
        }
        return sorted
    }

    /**
     * Moves reading state and favourite flag from one entry to the same title in another source.
     *
     * Kept as the one-shot form of [planMigration] + [applyMigration]: the preview UI uses the pair, while older
     * callers get the same matching, journal and stale-plan checks instead of another matching implementation.
     */
    suspend fun migrate(fromEntryId: Long, targetSourceId: Long, target: SItem): Long {
        val plan = planMigration(fromEntryId, targetSourceId, target)
        return applyMigration(plan).targetEntryId
    }

    /**
     * Reads the target title from its source and matches its chapters, without changing a single row. The plan names
     * its confidence for every chapter and the revision of both sides, so [applyMigration] can refuse a stale preview.
     */
    suspend fun planMigration(
        fromEntryId: Long,
        targetSourceId: Long,
        target: SItem,
        categories: Set<MigrationCategory> = MigrationCategory.entries.toSet(),
    ): MigrationPlan = withContext(Dispatchers.IO) {
        val fromEntity = dao.get(fromEntryId) ?: error("Entry not found")
        val fromChapters = dao.chapters(fromEntryId)
        val src = source(targetSourceId)
        val (details, remote) = sourceCall(targetSourceId) { src.getDetailsAndChapters(target) }
        val targets = remote.map { MigrationTargetChapter(it.url, it.name, it.number, it.scanlator) }
        val fromRevision = migrationRevision(fromEntity, fromChapters)
        val targetRevision = fingerprint(remote.size, remote.joinToString("\n") { it.url })
        MigrationPlan(
            planId = fingerprint(fromEntryId, targetSourceId, target.url, fromRevision, targetRevision),
            fromEntryId = fromEntryId,
            fromTitle = fromEntity.title,
            fromRevision = fromRevision,
            targetSourceId = targetSourceId,
            targetItem = details.copy(initialized = true, url = target.url),
            targetTitle = details.title.ifBlank { target.title },
            targetRevision = targetRevision,
            matches = MigrationMatcher.match(fromChapters.map { it.toDomain() }, targets),
            categories = categories,
            targetChapterCount = targets.size,
            targetChapters = remote,
        )
    }

    /**
     * Applies a preview in one transaction. The journal is written before the transaction and deleted if it fails, so
     * a crash leaves either "nothing changed" or an undoable migration. Applying the same plan twice is a no-op.
     */
    suspend fun applyMigration(
        plan: MigrationPlan,
        categories: Set<MigrationCategory> = plan.categories,
    ): MigrationResult = withContext(Dispatchers.IO) {
        val selected = categories intersect plan.categories
        readJournal(plan.planId)?.let {
            return@withContext MigrationResult(it.targetEntryId, 0, 0, selected, alreadyApplied = true)
        }
        val fromBefore = dao.get(plan.fromEntryId) ?: throw StaleMigrationPlanException("The source title is gone")
        val fromChapters = dao.chapters(plan.fromEntryId)
        if (migrationRevision(fromBefore, fromChapters) != plan.fromRevision) {
            throw StaleMigrationPlanException("The source title changed after the preview")
        }
        val targetId = upsert(plan.targetSourceId, plan.targetItem)
        if (plan.targetChapters.isNotEmpty()) {
            syncChapters(targetId, plan.targetChapters, markNew = false)
        } else {
            refresh(targetId)
        }
        val targetBefore = dao.get(targetId) ?: throw StaleMigrationPlanException("The target title disappeared")
        val newChapters = dao.chapters(targetId)
        val byUrl = newChapters.associateBy { it.url }
        val plannedUrls = plan.matches.mapNotNull { it.target?.url }
        if (plannedUrls.any { it !in byUrl }) {
            throw StaleMigrationPlanException("The target chapter list changed after the preview")
        }
        val fromTabs = tabs.onlineTabsOf(plan.fromEntryId)
        val targetTabs = tabs.onlineTabsOf(targetId)
        val fromChaptersById = dao.chapters(plan.fromEntryId).associateBy { it.id }
        val migratedReadAt = HashMap<Long, Long>()
        val updates = plan.matches.mapNotNull { match ->
            val new = match.target?.let { byUrl[it.url] } ?: return@mapNotNull null
            val read = if (MigrationCategory.PROGRESS in selected) match.from.read else new.read
            val bookmarked = if (MigrationCategory.BOOKMARKS in selected) match.from.bookmarked else new.bookmarked
            val page = when {
                MigrationCategory.PROGRESS !in selected -> new.lastPageRead
                // A different release may paginate differently: keep the read status, drop the page, say so in the plan.
                match.pagePositionSafe -> match.from.lastPageRead
                else -> 0
            }
            if (MigrationCategory.PROGRESS in selected) {
                fromChaptersById[match.from.id]?.lastReadAt?.let { ts ->
                    migratedReadAt[new.id] = maxOf(ts, new.lastReadAt ?: 0L)
                }
            }
            JournalChapter(
                targetId = new.id,
                fromRead = match.from.read,
                fromBookmarked = match.from.bookmarked,
                fromPage = match.from.lastPageRead,
                targetRead = new.read,
                targetBookmarked = new.bookmarked,
                targetPage = new.lastPageRead,
                appliedRead = read,
                appliedBookmarked = bookmarked,
                appliedPage = page,
            )
        }
        val journal = MigrationJournal(
            planId = plan.planId,
            appliedAt = System.currentTimeMillis(),
            fromEntryId = plan.fromEntryId,
            targetEntryId = targetId,
            fromFavorite = fromBefore.favorite,
            fromCategoryId = fromBefore.categoryId,
            fromTabs = fromTabs.toList(),
            targetFavorite = targetBefore.favorite,
            targetCategoryId = targetBefore.categoryId,
            targetTabs = targetTabs.toList(),
            appliedFromFavorite = if (MigrationCategory.FAVORITE in selected) false else fromBefore.favorite,
            appliedTargetFavorite = if (MigrationCategory.FAVORITE in selected) true else targetBefore.favorite,
            categories = selected.map { it.name },
            chapters = updates,
        )
        writeJournal(journal)
        try {
            db.withTransaction {
                updates.forEach {
                    val readAt = migratedReadAt[it.targetId]
                    if (readAt != null) {
                        dao.setChapterStateWithHistory(it.targetId, it.appliedRead, it.appliedBookmarked, it.appliedPage, readAt)
                    } else {
                        dao.setChapterState(it.targetId, it.appliedRead, it.appliedBookmarked, it.appliedPage)
                    }
                }
                if (MigrationCategory.FAVORITE in selected) {
                    val now = System.currentTimeMillis()
                    dao.setFavorite(targetId, true, targetBefore.categoryId, now)
                    // The old title stays in the library (and keeps its downloads), but is no longer a favourite.
                    dao.setFavorite(plan.fromEntryId, false, null, fromBefore.addedAt)
                }
                if (MigrationCategory.TABS in selected) {
                    fromTabs.forEach { tabs.setOnline(listOf(targetId), it, true) }
                    tabs.forgetOnline(listOf(plan.fromEntryId))
                }
            }
        } catch (e: Throwable) {
            deleteJournal(plan.planId)
            throw e
        }
        MigrationResult(targetId, updates.size, plan.matches.size - updates.size, selected)
    }

    /** Restores the values an apply wrote, but only where they are still exactly those values. */
    suspend fun undoMigration(planId: String): Boolean = withContext(Dispatchers.IO) {
        val journal = readJournal(planId) ?: return@withContext false
        db.withTransaction {
            journal.chapters.forEach { entry ->
                val current = dao.chapter(entry.targetId) ?: return@forEach
                if (current.read == entry.appliedRead && current.bookmarked == entry.appliedBookmarked &&
                    current.lastPageRead == entry.appliedPage
                ) {
                    dao.setChapterState(entry.targetId, entry.targetRead, entry.targetBookmarked, entry.targetPage)
                }
            }
            dao.get(journal.fromEntryId)?.takeIf { it.favorite == journal.appliedFromFavorite }?.let {
                dao.setFavorite(it.id, journal.fromFavorite, journal.fromCategoryId, it.addedAt)
            }
            dao.get(journal.targetEntryId)?.takeIf { it.favorite == journal.appliedTargetFavorite }?.let {
                dao.setFavorite(it.id, journal.targetFavorite, journal.targetCategoryId, it.addedAt)
            }
            val currentTargetTabs = tabs.onlineTabsOf(journal.targetEntryId)
            (currentTargetTabs - journal.targetTabs.toSet()).forEach { tabs.setOnline(listOf(journal.targetEntryId), it, false) }
            journal.targetTabs.forEach { tabs.setOnline(listOf(journal.targetEntryId), it, true) }
            journal.fromTabs.forEach { tabs.setOnline(listOf(journal.fromEntryId), it, true) }
        }
        deleteJournal(planId)
        true
    }

    /** Plans several titles for one target source; a failed preview is reported without stopping the others. */
    suspend fun planMigrations(
        targetSourceId: Long,
        entries: List<Pair<Long, SItem>>,
        categories: Set<MigrationCategory> = MigrationCategory.entries.toSet(),
    ): List<Result<MigrationPlan>> = entries.map { (fromId, item) ->
        runCatching { planMigration(fromId, targetSourceId, item, categories) }
    }

    /** Applies a batch in order; each result is independent, so one stale plan does not roll back the others. */
    suspend fun applyMigrations(
        plans: List<MigrationPlan>,
        categories: Set<MigrationCategory> = MigrationCategory.entries.toSet(),
    ): List<Result<MigrationResult>> = plans.map { runCatching { applyMigration(it, categories) } }

    private fun migrationRevision(entry: CatalogItemEntity, chapters: List<ChapterEntity>): String =
        fingerprint(entry.lastUpdateAt, chapters.size, chapters.joinToString("\n") { it.url })

    private fun journalFile(planId: String): File = File(context.filesDir, "migration").apply { mkdirs() }.resolve("$planId.json")

    private fun readJournal(planId: String): MigrationJournal? = runCatching {
        val file = journalFile(planId)
        if (!file.isFile) null else MIGRATION_JSON.decodeFromString(MigrationJournal.serializer(), file.readText())
    }.getOrNull()

    private fun writeJournal(journal: MigrationJournal) {
        val file = journalFile(journal.planId)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(MIGRATION_JSON.encodeToString(MigrationJournal.serializer(), journal))
        java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }

    private fun deleteJournal(planId: String) {
        journalFile(planId).delete()
    }

    private data class TimedValue<T>(val value: T, val storedAtMs: Long)
    private data class PageCacheKey(val chapterId: Long, val dataSaver: Boolean)
    private val pageFetchLocks = Array(64) { kotlinx.coroutines.sync.Mutex() }
    private val novelFetchLocks = Array(64) { kotlinx.coroutines.sync.Mutex() }
    private val pageListCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<PageCacheKey, TimedValue<Pair<CatalogSource, List<Page>>>>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PageCacheKey, TimedValue<Pair<CatalogSource, List<Page>>>>?) = size > 64
        },
    )
    private val novelContentCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<Long, TimedValue<String>>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, TimedValue<String>>?) = size > 16
        },
    )

    fun invalidatePages(chapterId: Long) {
        pageListCache.remove(PageCacheKey(chapterId, false))
        pageListCache.remove(PageCacheKey(chapterId, true))
    }

    /** Non-suspending check for whether [chapterId] already has a fresh in-memory page list. */
    fun hasCachedPages(chapterId: Long): Boolean {
        val cacheKey = PageCacheKey(chapterId, app.yomu.core.network.DataSaver.active)
        val cached = pageListCache[cacheKey] ?: return false
        return System.currentTimeMillis() - cached.storedAtMs < PAGE_LIST_TTL_MS
    }

    /** Non-suspending check for whether [chapterId] already has fresh in-memory novel HTML. */
    fun hasCachedNovelContent(chapterId: Long): Boolean {
        val cached = novelContentCache[chapterId] ?: return false
        return System.currentTimeMillis() - cached.storedAtMs < NOVEL_CONTENT_TTL_MS
    }

    suspend fun pages(chapterId: Long, useCache: Boolean = true, forcePort443: Boolean = false): Pair<CatalogSource, List<Page>> {
        val cacheKey = PageCacheKey(chapterId, app.yomu.core.network.DataSaver.active)
        if (useCache) {
            val now = System.currentTimeMillis()
            pageListCache[cacheKey]?.let { cached ->
                if (now - cached.storedAtMs < PAGE_LIST_TTL_MS) return cached.value
                pageListCache.remove(cacheKey)
            }
        }
        return pageFetchLocks[(chapterId.hashCode() and 0x7FFFFFFF) % pageFetchLocks.size].withLock {
            if (useCache) {
                val now = System.currentTimeMillis()
                pageListCache[cacheKey]?.let { cached ->
                    if (now - cached.storedAtMs < PAGE_LIST_TTL_MS) return@withLock cached.value
                    pageListCache.remove(cacheKey)
                }
            }
            val c = dao.chapter(chapterId) ?: error("Chapter not found")
            val e = dao.get(c.itemId) ?: error("Entry not found")
            if (sources.get(e.sourceId) == null) sources.awaitReady()
            val s = source(e.sourceId)
            val pages = sourceCall(e.sourceId, stage = "pages") {
                if (forcePort443 && s is MangaDexSource) s.getPages(c.toSChapter(), forcePort443 = true)
                else s.getPages(c.toSChapter())
            }
            if (pages.isEmpty()) throw SourceException("The source returned no pages for ${c.name}")
            (s to pages).also { pageListCache[cacheKey] = TimedValue(it, System.currentTimeMillis()) }
        }
    }

    suspend fun novelContent(chapterId: Long): String {
        val chapter = dao.chapter(chapterId) ?: error("Chapter not found")
        if (chapter.downloaded || chapter.localPath != null) {
            val file = chapter.localPath?.let(::File)
            val offline = if (chapter.downloaded && file != null) withContext(Dispatchers.IO) { ChapterDownloadFiles.readHtml(file) } else null
            if (offline != null) return offline
            rejectOfflineChapter(chapter.toDomain(), file?.exists() != true)
        }
        val now = System.currentTimeMillis()
        novelContentCache[chapterId]?.let { cached ->
            if (now - cached.storedAtMs < NOVEL_CONTENT_TTL_MS) return cached.value
            novelContentCache.remove(chapterId)
        }
        return novelFetchLocks[(chapterId.hashCode() and 0x7FFFFFFF) % novelFetchLocks.size].withLock {
            val again = System.currentTimeMillis()
            novelContentCache[chapterId]?.let { cached ->
                if (again - cached.storedAtMs < NOVEL_CONTENT_TTL_MS) return@withLock cached.value
                novelContentCache.remove(chapterId)
            }
            val entry = dao.get(chapter.itemId) ?: error("Entry not found")
            if (sources.get(entry.sourceId) == null) sources.awaitReady()
            val text = sourceCall(entry.sourceId, SourceCalls.UPDATE_TIMEOUT_MS, stage = "content") { source(entry.sourceId).getContent(chapter.toSChapter()) }
            if (text.isBlank()) throw SourceException("The source returned an empty chapter: ${chapter.name}")
            novelContentCache[chapterId] = TimedValue(text, System.currentTimeMillis())
            text
        }
    }

    suspend fun rejectOfflineChapter(chapter: ChapterInfo, missing: Boolean): Nothing {
        db.withTransaction {
            val current = dao.chapter(chapter.id)
            if (current != null && current.localPath == chapter.localPath && current.downloaded == chapter.downloaded) {
                dao.setDownloaded(chapter.id, false, null)
                chapter.localPath?.let { path ->
                    db.downloads().invalidateChapterFile(chapter.id, path, System.currentTimeMillis())
                }
            }
        }
        throw AppError.OfflineChapter(chapter.id, chapter.entryId, missing)
    }

    /** Online page source that caches page images as files (shared with the downloader). */
    fun onlinePages(source: CatalogSource, pages: List<Page>, cacheKey: String): PageSource {
        val chapterId = cacheKey.removePrefix("ch_").toLongOrNull()
        val refreshPages: (suspend (Boolean) -> List<Page>?)? = chapterId?.let { id ->
            { force443 ->
                invalidatePages(id)
                runCatching { pages(id, useCache = false, forcePort443 = force443).second }.getOrNull()
            }
        }
        return OnlinePageSource(context, downloadClient(), source, pages, cacheKey, refreshPages)
    }

    enum class BrowseMode { POPULAR, LATEST, SEARCH, NAVIGATE }

    companion object {
        const val KIND_CATALOG = "CATALOG"
        /** Journal of a migration, readable after a restart. */
        private val MIGRATION_JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        /** Pause between two titles of the same source during the update check. */
        const val UPDATE_PAUSE_MS = 400L
        private const val SQL_IN_CHUNK = 900
        private const val UPDATE_CHECK_BUDGET_MS = 8 * 60_000L
        private const val MAX_CONSECUTIVE_SOURCE_TIMEOUTS = 2
        private const val FAST_TIMEOUT_MS = 12_000L
        private const val TAG_SCAN_CONCURRENCY = 8
        private const val FAST_FILTER_SCHEMA_MS = 1_500L
        private const val WARM_TAGS_TIMEOUT_MS = 2_500L
        private const val PAGE_LIST_TTL_MS = 5 * 60_000L
        private const val BROWSE_CACHE_TTL_MS = 2 * 60_000L
        private const val NOVEL_CONTENT_TTL_MS = 10 * 60_000L
        private const val BOOK_LINKS_TTL_MS = 10 * 60_000L
        private const val BOOK_DETAILS_TIMEOUT_MS = 10_000L
        private const val MAX_SOURCE_TAG_CACHE = 128
    }
}

class OnlinePageSource(
    context: Context,
    private val client: OkHttpClient,
    private val source: CatalogSource,
    initialPages: List<Page>,
    cacheKey: String,
    private val refreshPages: (suspend (Boolean) -> List<Page>?)? = null,
) : PageSource {
    private val context = context.applicationContext
    private val dir = app.yomu.data.book.PageSources.cacheDirFor(context, cacheKey)
    private val sizes = java.util.concurrent.ConcurrentHashMap<Int, ImageSize>()
    @Volatile
    private var pages: List<Page> = initialPages
    private val refreshLock = kotlinx.coroutines.sync.Mutex()
    @Volatile
    private var lastRefreshMs = 0L

    override val count: Int get() = pages.size
    override fun name(index: Int): String = "${index + 1}"

    override fun peekFile(index: Int): File? =
        if (index in 0 until count) File(dir, "%05d.img".format(index)).takeIf { it.isFile && it.length() > 0 } else null

    override fun peekSize(index: Int): ImageSize? = sizes[index]

    override fun invalidate(index: Int) {
        if (index !in 0 until count) return
        sizes.remove(index)
        runCatching { File(dir, "%05d.img".format(index)).delete() }
    }

    override suspend fun previewFile(index: Int): File? = withContext(Dispatchers.IO) {
        File(dir, "%05d.img".format(index)).takeIf { it.isFile && it.length() > 0 }
    }

    // Reopening a chapter can overlap the last prefetch from the previous session.
    // Bound the number of locks and protect the same .part file across both sessions.
    private companion object {
        val locks = Array(256) { kotlinx.coroutines.sync.Mutex() }
    }

    override suspend fun file(index: Int): File = withContext(Dispatchers.IO) {
        val out = File(dir, "%05d.img".format(index))
        if (out.exists() && out.length() > 0) return@withContext out
        locks[out.hashCode() and locks.lastIndex].withLock {
            if (out.exists() && out.length() > 0) return@withLock
            val page = pages[index]
            val startMs = android.os.SystemClock.elapsedRealtime()
            try {
                PageFetcher.fetch(context, client, source, page, out)
                if (source is MangaDexSource && page.imageUrl != null) {
                    source.reportAtHome(page.imageUrl!!, success = true, bytes = out.length(), durationMs = android.os.SystemClock.elapsedRealtime() - startMs)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (source is MangaDexSource && page.imageUrl != null) {
                    source.reportAtHome(page.imageUrl!!, success = false, bytes = 0L, durationMs = android.os.SystemClock.elapsedRealtime() - startMs)
                }
                @Suppress("InstanceOfCheckForException")
                val isExpiredOrNodeFail = (e is app.yomu.source.HttpStatusException && e.code in setOf(403, 404, 410)) ||
                    (source is MangaDexSource && e is java.io.IOException)
                val refresher = refreshPages
                if (isExpiredOrNodeFail && refresher != null) {
                    val refreshed = refreshLock.withLock {
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastRefreshMs > 5_000L) {
                            val next = refresher(source is MangaDexSource)
                            if (next != null && index < next.size) {
                                pages = next
                                lastRefreshMs = now
                                true
                            } else false
                        } else {
                            index < pages.size
                        }
                    }
                    if (refreshed) {
                        PageFetcher.fetch(context, client, source, pages[index], out)
                        return@withLock
                    }
                }
                throw e
            }
        }
        out
    }

    /** Only a page already on the device is measured: choosing a split must not download the whole chapter. */
    override suspend fun size(index: Int): ImageSize? = withContext(Dispatchers.IO) {
        sizes[index]?.let { return@withContext it }
        val out = File(dir, "%05d.img".format(index))
        if (!out.exists() || out.length() == 0L) return@withContext null
        app.yomu.data.book.readImageSizeWithExif(out)?.also { sizes[index] = it }
    }

    override fun close() = Unit
}

data class GenreApplyResult(
    val filters: FilterList,
    val matchedCount: Int,
)

private val TAG_FIELD_KEYWORDS = listOf("tag", "genre", "theme", "category", "label", "keyword", "тег", "тэг", "жанр", "тем", "категор", "метк")

fun GenreMatcher.applyGenres(filters: FilterList, selectedKeys: List<String>): GenreApplyResult {
    val keys = selectedKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (keys.isEmpty()) return GenreApplyResult(filters.deepCopy(), 0)
    val copy = filters.deepCopy()
    val matchedKeys = HashSet<String>()

    // Resolve aliases once per search rather than once per source filter and key.
    val aliases = keys.associateWith { aliasesFor(tagName(it)) }
    fun matchField(name: String, key: String): String? {
        val label = normalize(name)
        val slug = normalize(key.substringAfterLast(':'))
        return keys.firstOrNull { selected ->
            val names = aliases.getValue(selected)
            label in names || slug in names
        }
    }

    fun applyStructured(list: List<Filter<*>>) {
        for (f in list) {
            when (f) {
                is Filter.Group -> applyStructured(f.filters)
                is Filter.TriState -> {
                    val matched = matchField(f.name, f.key)
                    if (matched != null) {
                        f.state = if (isExcluded(matched)) Filter.TriState.EXCLUDE else Filter.TriState.INCLUDE
                        matchedKeys += matched
                    }
                }
                is Filter.CheckBox -> {
                    val matched = matchField(f.name, f.key)
                    if (matched != null && !isExcluded(matched)) {
                        f.state = true
                        matchedKeys += matched
                    }
                }
                is Filter.Select -> {
                    for (k in keys) {
                        if (isExcluded(k)) continue
                        val names = aliases.getValue(k)
                        val idx = f.values.indices.firstOrNull { i ->
                            normalize(f.values[i]) in names || normalize(f.keys.getOrNull(i).orEmpty()) in names
                        }
                        if (idx != null) {
                            f.state = idx
                            matchedKeys += k
                            break
                        }
                    }
                }
                is Filter.Header, is Filter.Separator, is Filter.Sort, is Filter.Text -> Unit
            }
        }
    }

    fun applyText(list: List<Filter<*>>, remainingKeys: List<String>) {
        for (f in list) {
            when (f) {
                is Filter.Group -> applyText(f.filters, remainingKeys)
                is Filter.Text -> {
                    val nameNorm = normalize(f.name)
                    if (TAG_FIELD_KEYWORDS.any { it in nameNorm }) {
                        val existing = f.state.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
                        val existingNorm = existing.map { normalize(it) }.toHashSet()
                        for (k in remainingKeys) {
                            val label = displayName(k, russian = false)
                            if (normalize(label) !in existingNorm) {
                                existing += label
                                existingNorm += normalize(label)
                            }
                            matchedKeys += k
                        }
                        f.state = existing.joinToString(", ")
                    }
                }
                else -> Unit
            }
        }
    }

    applyStructured(copy.list)
    val remaining = keys.filterNot { it in matchedKeys || isExcluded(it) }
    if (remaining.isNotEmpty()) {
        applyText(copy.list, remaining)
    }
    return GenreApplyResult(copy, matchedKeys.size)
}


internal fun matchesSearchGenres(
    metadata: List<String>,
    selected: List<String>,
    appliedCount: Int,
    selection: GenreMatcher.Selection = GenreMatcher.Selection(selected),
): Boolean = if (metadata.isEmpty()) appliedCount == selected.size else selection.matches(metadata)

private val nonTagLabels = Regex(
    "sort|order|status|lang|language|rating|age|date|year|time|chapter|page|author|artist|scanlat|translator|publisher|magazine|publication|source|server|mirror|quality|display|view|limit|сортир|порядок|статус|состоян|язык|рейтинг|возраст|год|дата|глав|страниц|автор|художн|перевод|издат|журнал",
    RegexOption.IGNORE_CASE,
)

private val tagLabels = Regex(
    "genre|subgenre|tag|theme|category|categories|trope|demographic|format|content|audience|warning|setting|style|keyword|topic|subject|fetish|parody|label|collection|жанр|поджанр|тег|тэг|тем[аыуе]|тематик|категор|метк|демограф|формат|контент|аудитор|направлен|предупрежд|сеттинг|стиль|особенност|ключев|género|genero|etiqueta|thème|kategorie",
    RegexOption.IGNORE_CASE,
)

private val reloadHintRegex = Regex("\\b(reset|reload|refresh)\\b|сброс|обнов|загруз", RegexOption.IGNORE_CASE)
private val edgePunctRegex = Regex("""^[\s\-—–_•.:,;()\[\]]+|[\s\-—–_•.:,;()\[\]]+$""")
private val placeholderChoices = setOf(
    "any", "all", "none", "default", "select", "choose", "select all", "clear", "reset",
    "-", "--", "---", "—",
    "все", "всё", "любой", "любая", "любое", "любые", "не выбрано", "без фильтра", "нет", "выбрать",
)

private fun isPlaceholderChoice(raw: String): Boolean {
    val trimmed = raw.trim().lowercase()
    if (trimmed.isEmpty()) return true
    val stripped = trimmed.replace(edgePunctRegex, "")
    return trimmed in placeholderChoices || stripped in placeholderChoices || stripped.isEmpty()
}

private fun isTagGroupByShape(group: Filter.Group): Boolean {
    var triStates = 0
    var checkOrTri = 0
    var hasKnownGenre = false
    fun countLeaves(filters: List<Filter<*>>) {
        for (f in filters) {
            when (f) {
                is Filter.Group -> if (!nonTagLabels.containsMatchIn(f.name)) countLeaves(f.filters)
                is Filter.TriState -> if (!isPlaceholderChoice(f.name) && !reloadHintRegex.containsMatchIn(f.name)) {
                    triStates++
                    checkOrTri++
                    if (!hasKnownGenre && GenreMatcher.findGenre(f.name) != null) hasKnownGenre = true
                }
                is Filter.CheckBox -> if (!isPlaceholderChoice(f.name) && !reloadHintRegex.containsMatchIn(f.name)) {
                    checkOrTri++
                    if (!hasKnownGenre && GenreMatcher.findGenre(f.name) != null) hasKnownGenre = true
                }
                else -> Unit
            }
        }
    }
    countLeaves(group.filters)
    return triStates >= 4 || (checkOrTri >= 5 && hasKnownGenre)
}

internal fun FilterList.hasReloadHint(): Boolean {
    fun scan(list: List<Filter<*>>): Boolean = list.any { f ->
        (f is Filter.Header && reloadHintRegex.containsMatchIn(f.name)) ||
            (f is Filter.Group && scan(f.filters))
    }
    return scan(list)
}

internal fun FilterList.searchTagEntries(): List<Pair<String, String?>> = buildList {
    val seen = HashSet<Pair<String, String?>>()
    fun addEntry(name: String, group: String?) {
        val clean = name.trim()
        if (clean.isEmpty() || isPlaceholderChoice(clean) || reloadHintRegex.containsMatchIn(clean)) return
        val entry = clean to group?.trim()?.takeIf { it.isNotEmpty() }
        if (seen.add(entry)) add(entry)
    }

    fun visit(filters: List<Filter<*>>, inTags: Boolean, currentGroup: String?) {
        for (filter in filters) {
            val isNonTag = nonTagLabels.containsMatchIn(filter.name)
            val explicitlyTag = !isNonTag && tagLabels.containsMatchIn(filter.name)
            when (filter) {
                is Filter.Group -> {
                    val entersTags = when {
                        isNonTag -> false
                        inTags -> true
                        explicitlyTag -> true
                        else -> isTagGroupByShape(filter)
                    }
                    val nextGroup = if (entersTags) {
                        currentGroup ?: filter.name.trim().takeIf { it.isNotEmpty() }
                    } else {
                        null
                    }
                    visit(filter.filters, entersTags, nextGroup)
                }
                is Filter.CheckBox, is Filter.TriState -> {
                    if (inTags || GenreMatcher.findGenre(filter.name) != null) {
                        addEntry(filter.name, currentGroup)
                    }
                }
                is Filter.Select -> if (!isNonTag && (inTags || explicitlyTag)) {
                    val selectGroup = currentGroup ?: filter.name.trim().takeIf { it.isNotEmpty() }
                    filter.values.forEachIndexed { i, name ->
                        if (filter.keys.getOrNull(i)?.isNotBlank() != false) {
                            addEntry(name, selectGroup)
                        }
                    }
                }
                else -> Unit
            }
        }
    }
    visit(this@searchTagEntries, false, null)
}

internal fun FilterList.searchTags(): Set<String> = searchTagEntries().mapTo(linkedSetOf()) { it.first }
