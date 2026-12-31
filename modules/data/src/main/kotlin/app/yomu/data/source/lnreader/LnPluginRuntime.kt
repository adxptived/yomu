package app.yomu.data.source.lnreader

import app.yomu.data.source.normalizeImageUrl
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.MIME_AUDIO_FEED
import app.yomu.source.MIME_AUDIO_STREAM
import app.yomu.source.SBookLink
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.Status
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap

/**
 * Data adapter for an already loaded JS plugin (LNReader v3 novels and Yomu JS book/audio plugins).
 * Supports filters, latest novels, paginated chapter lists (`parsePage` + 7-day incremental cache),
 * chapter release dates, and status normalization.
 */
internal class LnPluginRuntime(
    private val baseUrl: String = "",
    private val content: SourceContent = SourceContent.NOVEL,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val filterCacheFile: java.io.File? = null,
    private val call: suspend (function: String, args: List<String>) -> String,
) {
    @Volatile
    private var cachedFilterSpecs: List<LnFilterMapper.FilterSpec>? = null

    private data class CachedChapters(
        val fetchedAtMs: Long,
        val totalPages: Int,
        val chapters: List<SChapter>,
    )

    private data class CachedDetails(
        val fetchedAtMs: Long,
        val value: Pair<SItem, List<SChapter>>,
    )

    private data class CachedChapterContent(
        val fetchedAtMs: Long,
        val html: String,
    )

    private val chapterCache = ConcurrentHashMap<String, CachedChapters>()
    private val detailsCache = ConcurrentHashMap<String, CachedDetails>()
    private val contentCache = object : LinkedHashMap<String, CachedChapterContent>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedChapterContent>?): Boolean =
            size > MAX_CACHED_CHAPTER_TEXTS
    }

    suspend fun filterSpecs(): List<LnFilterMapper.FilterSpec> {
        cachedFilterSpecs?.let { return it }
        filterCacheFile?.takeIf { it.isFile }?.let { file ->
            val fromDisk = runCatching {
                val obj = json.parseToJsonElement(file.readText()) as? JsonObject
                LnFilterMapper.parseSpecs(obj)
            }.getOrNull()
            if (fromDisk != null) {
                cachedFilterSpecs = fromDisk
                return fromDisk
            }
        }
        return try {
            val raw = call("__yomu_meta", emptyList())
            val obj = json.parseToJsonElement(raw) as? JsonObject
            val filtersObj = obj?.get("filters") as? JsonObject
            val specs = LnFilterMapper.parseSpecs(filtersObj)
            cachedFilterSpecs = specs
            filterCacheFile?.let { file ->
                runCatching {
                    val tmp = java.io.File(file.parentFile, "${file.name}.tmp")
                    tmp.writeText((filtersObj ?: JsonObject(emptyMap())).toString())
                    if (!tmp.renameTo(file)) {
                        file.writeText(tmp.readText())
                        tmp.delete()
                    }
                }
            }
            specs
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Do not cache transient errors/timeouts as emptyList().
            emptyList()
        }
    }

    suspend fun filterList(): FilterList = LnFilterMapper.toFilterList(filterSpecs())

    suspend fun search(query: String, page: Int): ItemsPage =
        novels(call("searchNovels", listOf(query, page.toString())))

    suspend fun popular(page: Int, filters: FilterList = FilterList(), showLatest: Boolean = false): ItemsPage {
        val specs = if (filters.isNotEmpty()) filterSpecs() else emptyList()
        val hasOptions = showLatest || specs.isNotEmpty()
        val args = if (hasOptions) {
            val optionsJson = buildJsonObject {
                put("showLatestNovels", showLatest)
                put("filters", LnFilterMapper.toLnFiltersJson(specs, filters))
            }.toString()
            listOf(page.toString(), optionsJson)
        } else {
            listOf(page.toString())
        }
        return novels(call("popularNovels", args))
    }

    suspend fun latest(page: Int): ItemsPage = popular(page, FilterList(), showLatest = true)

    private fun novels(raw: String): ItemsPage {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null") return ItemsPage(emptyList(), false)
        val entries = json.decodeFromString<List<Novel>>(trimmed)
        val items = entries.mapNotNull { it.item(baseUrl, content) }
        return ItemsPage(items, items.isNotEmpty())
    }

    suspend fun details(item: SItem, forceRefresh: Boolean = false): Pair<SItem, List<SChapter>> {
        val now = clockMs()
        if (!forceRefresh) {
            detailsCache[item.url]?.takeIf { now - it.fetchedAtMs < DETAILS_DEDUPE_TTL_MS }?.let { return it.value }
        }
        val result = json.decodeFromString<Novel>(call("parseNovel", listOf(item.url)))
        val details = (result.item(item.url, baseUrl, content) ?: item).copy(initialized = true)
        val totalPages = result.totalPages.coerceIn(0, MAX_CHAPTER_PAGES)

        val chapters = if (totalPages > 1) {
            loadPaginatedChapters(item.url, totalPages, result.chapters, forceRefresh)
        } else {
            mapChapters(result.chapters)
        }
        return (details to chapters).also { detailsCache[item.url] = CachedDetails(now, it) }
    }

    private suspend fun loadPaginatedChapters(
        novelPath: String,
        totalPages: Int,
        initialChapters: List<Chapter>,
        forceRefresh: Boolean,
    ): List<SChapter> {
        val now = clockMs()
        val cached = if (!forceRefresh) chapterCache[novelPath]?.takeIf { now - it.fetchedAtMs < CHAPTER_CACHE_TTL_MS } else null
        if (cached != null && cached.totalPages == totalPages) {
            return cached.chapters
        }
        val collected = ArrayList<Chapter>()
        val startPage = if (cached != null && cached.totalPages in 1 until totalPages) {
            // Re-fetch the previous tail page too so chapters added before it spilled onto page N+1 are not missed.
            cached.totalPages
        } else {
            1
        }
        val baseChapters = if (startPage > 1 && cached != null) cached.chapters else emptyList()
        val seenUrls = HashSet<String>(baseChapters.size + initialChapters.size)
        baseChapters.forEach { seenUrls.add(it.url) }
        if (startPage == 1 && initialChapters.isNotEmpty()) {
            initialChapters.forEach { ch ->
                if (ch.path.isNotBlank() && seenUrls.add(ch.path)) {
                    collected.add(ch)
                }
            }
        }

        val firstPageToFetch = if (startPage == 1 && initialChapters.isNotEmpty()) 2 else startPage
        var complete = true
        for (page in firstPageToFetch..totalPages) {
            val pageDto = fetchPageWithRetry(novelPath, page)
            if (pageDto == null) {
                complete = false
                break
            }
            pageDto.chapters.forEach { ch ->
                if (ch.path.isNotBlank() && seenUrls.add(ch.path)) {
                    collected.add(ch)
                }
            }
        }
        val merged = if (baseChapters.isEmpty()) {
            mapChapters(collected)
        } else {
            baseChapters + mapChapters(collected, startIndex = baseChapters.size)
        }
        if (complete) {
            chapterCache[novelPath] = CachedChapters(now, totalPages, merged)
        }
        return merged
    }

    private suspend fun fetchPageWithRetry(novelPath: String, page: Int): PageResult? {
        repeat(2) { attempt ->
            try {
                val raw = call("parsePage", listOf(novelPath, page.toString()))
                return json.decodeFromString<PageResult>(raw)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (attempt == 0) delay(PAGE_RETRY_DELAY_MS)
            }
        }
        return null
    }

    private fun mapChapters(raw: List<Chapter>, startIndex: Int = 0): List<SChapter> {
        var idx = startIndex
        return raw.mapNotNull { ch ->
            if (ch.path.isBlank()) return@mapNotNull null
            idx++
            SChapter(
                url = ch.path,
                name = decodeHtmlEntities(ch.name),
                number = ch.chapterNumber ?: idx.toFloat(),
                dateUpload = parseReleaseTime(ch.releaseTime),
            )
        }
    }

    suspend fun content(chapter: SChapter): String {
        val now = clockMs()
        synchronized(contentCache) {
            contentCache[chapter.url]?.takeIf { now - it.fetchedAtMs < CHAPTER_CONTENT_TTL_MS }?.let { return it.html }
        }
        val rawHtml = call("parseChapter", listOf(chapter.url)).trim()
        val html = if (rawHtml.isEmpty() || rawHtml == "null") "" else json.decodeFromString<String>(rawHtml)
        if (html.isNotBlank()) {
            synchronized(contentCache) {
                contentCache[chapter.url] = CachedChapterContent(now, html)
            }
        }
        return html
    }

    @Serializable
    private data class PageResult(
        val chapters: List<Chapter> = emptyList(),
    )

    @Serializable
    private data class BookLinkDto(
        val url: String = "",
        val mimeType: String = "application/epub+zip",
        val title: String? = null,
        val size: Long? = null,
    )

    @Serializable
    private data class Novel(
        val path: String = "",
        val name: String = "",
        val cover: String? = null,
        val author: String? = null,
        val artist: String? = null,
        val summary: String? = null,
        val status: String? = null,
        val genres: JsonElement? = null,
        val genre: JsonElement? = null,
        val language: String? = null,
        val totalPages: Int = 0,
        val chapters: List<Chapter> = emptyList(),
        val links: List<BookLinkDto> = emptyList(),
        val audioFeed: String? = null,
        val audioStream: String? = null,
    ) {
        private fun parseGenres(el: JsonElement?): List<String> = when (el) {
            is kotlinx.serialization.json.JsonArray -> el.mapNotNull {
                (it as? JsonPrimitive)?.content?.trim()?.takeIf { s -> s.isNotEmpty() }
            }
            is JsonPrimitive -> el.content.split(',', ';', '|')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            else -> emptyList()
        }

        private fun parseStatus(raw: String?): Int = when (raw?.trim()?.lowercase()) {
            "ongoing", "publishing" -> Status.ONGOING
            "completed", "publishing finished", "finished" -> Status.COMPLETED
            "on hiatus", "hiatus" -> Status.HIATUS
            "cancelled", "canceled", "dropped" -> Status.CANCELLED
            else -> Status.UNKNOWN
        }

        fun item(url: String, baseUrl: String, sourceContent: SourceContent): SItem? {
            if (url.isBlank() || name.isBlank()) return null
            val resolvedLinks = buildList {
                links.forEach { dto ->
                    val resolved = normalizeImageUrl(dto.url, baseUrl) ?: dto.url.trim()
                    if (resolved.startsWith("http://") || resolved.startsWith("https://")) {
                        add(SBookLink(resolved, dto.mimeType.ifBlank { "application/epub+zip" }, dto.title, dto.size))
                    }
                }
                audioFeed?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }?.let { feed ->
                    add(SBookLink(feed, MIME_AUDIO_FEED))
                }
                audioStream?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }?.let { stream ->
                    add(SBookLink(stream, MIME_AUDIO_STREAM))
                }
            }
            val parsedGenres = parseGenres(genres).ifEmpty { parseGenres(genre) }
            return SItem(
                url = url,
                title = decodeHtmlEntities(name),
                author = author?.let(::decodeHtmlEntities),
                artist = artist?.let(::decodeHtmlEntities),
                description = summary?.let(::decodeHtmlEntities),
                genres = parsedGenres.map(::decodeHtmlEntities),
                status = parseStatus(status),
                thumbnailUrl = normalizeImageUrl(cover, baseUrl),
                type = sourceContent,
                language = language,
                links = resolvedLinks,
            )
        }

        fun item(baseUrl: String, sourceContent: SourceContent): SItem? = item(path, baseUrl, sourceContent)
    }

    @Serializable
    private data class Chapter(
        val path: String = "",
        val name: String = "",
        val releaseTime: String? = null,
        val chapterNumber: Float? = null,
    )

    companion object {
        private fun decodeHtmlEntities(raw: String): String =
            if ('&' in raw) org.jsoup.parser.Parser.unescapeEntities(raw, false) else raw
        private const val MAX_CHAPTER_PAGES = 500
        private const val CHAPTER_CACHE_TTL_MS = 7L * 24 * 60 * 60_000L
        private const val DETAILS_DEDUPE_TTL_MS = 30_000L
        private const val CHAPTER_CONTENT_TTL_MS = 15L * 60_000L
        private const val MAX_CACHED_CHAPTER_TEXTS = 12
        private const val PAGE_RETRY_DELAY_MS = 1_500L
        private val json = Json { ignoreUnknownKeys = true }

        internal fun parseReleaseTime(raw: String?): Long {
            val s = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return 0L
            s.toLongOrNull()?.let { num ->
                return if (num in 1_000_000_000L..9_999_999_999L) num * 1000L else num
            }
            runCatching { Instant.parse(s).toEpochMilli() }.getOrNull()?.let { return it }
            runCatching { LocalDate.parse(s.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
                .getOrNull()?.let { return it }
            return 0L
        }
    }
}
