package app.yomu.sources.mangadex

import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.HttpSource
import app.yomu.source.ItemsPage
import app.yomu.source.Page
import app.yomu.source.SChapter
import app.yomu.source.SItem
import app.yomu.source.Source
import app.yomu.source.SourceContent
import app.yomu.source.SourceFactory
import app.yomu.source.SourceNetwork
import app.yomu.source.Status
import app.yomu.source.await
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

/** MangaDex through its official public API (https://api.mangadex.org/docs). */
class MangaDexSource(
    override val lang: String,
    private val apiUrl: String = "https://api.mangadex.org",
    private val coversUrl: String = "https://uploads.mangadex.org",
    private val preferDataSaver: () -> Boolean = { false },
) : HttpSource() {
    override val name = "MangaDex"
    override val baseUrl = "https://mangadex.org"
    override val content = SourceContent.MANGA
    override val supportsLatest = true

    private var tagCache: Map<String, String>? = null
    private val observedTags = ConcurrentHashMap<String, MdTagDef>()

    // MangaDex redirects browser-like User-Agents on api.* and uploads.* to an anti-bot HTML page, while API clients
    // must identify themselves (https://api.mangadex.org/docs/2-limitations/). So never send the shared browser UA here.
    override fun headersBuilder(): Headers.Builder = Headers.Builder()
        .add("User-Agent", API_USER_AGENT)
        .add("Referer", "$baseUrl/")

    override fun imageHeaders(): Map<String, String> = mapOf("User-Agent" to API_USER_AGENT, "Referer" to "$baseUrl/")

    private fun mangaUrl(page: Int) = "$apiUrl/manga".toHttpUrl().newBuilder()
        .addQueryParameter("limit", LIMIT.toString())
        .addQueryParameter("offset", (((page - 1).coerceAtLeast(0)) * LIMIT).toString())
        .addQueryParameter("includes[]", "cover_art")
        .addQueryParameter("includes[]", "author")
        .addQueryParameter("includes[]", "artist")
        .addQueryParameter("availableTranslatedLanguage[]", lang)

    private suspend fun list(url: String): ItemsPage {
        val res = json.decodeFromString(MdList.serializer(), getJsonText(url))
        return ItemsPage(res.data.map { toItem(it) }, res.offset + res.limit < res.total)
    }

    override suspend fun getPopular(page: Int) = list(
        mangaUrl(page).addQueryParameter("order[followedCount]", "desc").ratings(listOf("safe", "suggestive")).build().toString(),
    )

    override suspend fun getLatest(page: Int) = list(
        mangaUrl(page).addQueryParameter("order[latestUploadedChapter]", "desc").ratings(listOf("safe", "suggestive")).build().toString(),
    )

    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage {
        val b = mangaUrl(page)
        if (query.isNotBlank()) b.addQueryParameter("title", query)
        var ratings = listOf("safe", "suggestive")
        val includedTags = LinkedHashSet<String>()
        val excludedTags = LinkedHashSet<String>()
        for (f in filters.leaves()) when {
            f is Filter.Sort && f.name == SORT -> f.state?.let { s ->
                f.selectedKey?.let { key -> b.addQueryParameter("order[$key]", if (s.ascending) "asc" else "desc") }
            }
            f is Filter.CheckBox && f.key.startsWith("status:") && f.state -> b.addQueryParameter("status[]", f.key.removePrefix("status:"))
            f is Filter.CheckBox && f.key.startsWith("demo:") && f.state -> b.addQueryParameter("publicationDemographic[]", f.key.removePrefix("demo:"))
            f is Filter.Select && f.name == RATING -> ratings = when (f.state) {
                1 -> listOf("safe")
                2 -> listOf("safe", "suggestive", "erotica")
                else -> ratings
            }
            f is Filter.Text && f.name == YEAR -> f.state.trim().toIntOrNull()?.let { b.addQueryParameter("year", it.toString()) }
            f is Filter.Select && f.name == ORIGINAL && f.state > 0 && f.selectedKey.isNotEmpty() -> b.addQueryParameter("originalLanguage[]", f.selectedKey)
            f is Filter.TriState && f.state != Filter.TriState.IGNORE -> {
                val uuid = f.key.removePrefix("tag:").takeIf { it != f.key && it.isNotBlank() }
                    ?: MANGADEX_GENRE_UUIDS[f.name]
                    ?: tags()[f.name.lowercase()]
                if (uuid != null) {
                    if (f.state == Filter.TriState.INCLUDE) includedTags += uuid else excludedTags += uuid
                }
            }
            f is Filter.Text && f.name == TAGS && f.state.isNotBlank() -> {
                val tags = tags()
                f.state.split(',').map { it.trim().lowercase() }.forEach { t -> tags[t]?.let { includedTags += it } }
            }
        }
        includedTags.forEach { b.addQueryParameter("includedTags[]", it) }
        excludedTags.forEach { b.addQueryParameter("excludedTags[]", it) }
        b.ratings(ratings)
        if (filters.none { it is Filter.Sort }) b.addQueryParameter("order[relevance]", "desc")
        return list(b.build().toString())
    }

    private fun okhttp3.HttpUrl.Builder.ratings(list: List<String>) = apply { list.forEach { addQueryParameter("contentRating[]", it) } }

    suspend fun warmTagCatalog() {
        val rawTags = remoteRawTagCatalogCache[apiUrl] ?: run {
            val res = json.decodeFromString(MdList.serializer(), getJsonText("$apiUrl/manga/tag"))
            if (res.data.isNotEmpty()) remoteRawTagCatalogCache[apiUrl] = res.data
            res.data
        }
        val key = "$apiUrl|$lang"
        if (remoteTagCatalogCache.containsKey(key)) return
        val defs = rawTags.mapNotNull { t ->
            val tagName = localized(t.attributes?.name).trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val group = t.attributes?.group?.trim()?.lowercase().orEmpty()
            MdTagDef(id = t.id, name = tagName, group = group)
        }.sortedBy { it.name.lowercase() }
        if (defs.isNotEmpty()) {
            remoteTagCatalogCache[key] = defs
            tagCache = defs.associate { it.name.lowercase() to it.id }
        }
    }

    private suspend fun tags(): Map<String, String> = tagCache ?: remoteTagCatalogCache["$apiUrl|$lang"]
        ?.associate { it.name.lowercase() to it.id }
        ?.also { tagCache = it }
        ?: run {
            warmTagCatalog()
            tagCache.orEmpty()
        }

    override fun getFilterList(): FilterList {
        val cachedDefs = remoteTagCatalogCache["$apiUrl|$lang"]
            ?: observedTags.values.sortedBy { it.name.lowercase() }
        val extraGenres = cachedDefs.filter {
            it.group == "genre" && it.id !in MANGADEX_GENRE_UUID_SET && it.name.lowercase() !in MANGADEX_GENRE_NAMES_LOWER
        }
        val themes = cachedDefs.filter {
            it.group == "theme" && it.id !in MANGADEX_GENRE_UUID_SET && it.name.lowercase() !in MANGADEX_GENRE_NAMES_LOWER
        }
        val formats = cachedDefs.filter {
            it.group == "format" && it.id !in MANGADEX_GENRE_UUID_SET && it.name.lowercase() !in MANGADEX_GENRE_NAMES_LOWER
        }
        val contents = cachedDefs.filter {
            it.group == "content" && it.id !in MANGADEX_GENRE_UUID_SET && it.name.lowercase() !in MANGADEX_GENRE_NAMES_LOWER
        }
        val genreFilters = MANGADEX_GENRE_TAGS.map { (name, uuid) -> Filter.TriState(name, key = "tag:$uuid") } +
            extraGenres.map { Filter.TriState(it.name, key = "tag:${it.id}") }
        return FilterList(
            buildList {
                add(
                    Filter.Sort(
                        SORT,
                        listOf("Relevance", "Popularity", "Latest chapter", "Title", "Year", "Rating"),
                        Filter.Sort.Selection(1, false),
                        keys = listOf("relevance", "followedCount", "latestUploadedChapter", "title", "year", "rating"),
                    ),
                )
                add(Filter.Group("Status", listOf("ongoing", "completed", "hiatus", "cancelled").map { Filter.CheckBox(it.replaceFirstChar(Char::uppercase), key = "status:$it") }))
                add(Filter.Group("Demographic", listOf("shounen", "shoujo", "seinen", "josei", "none").map { Filter.CheckBox(it.replaceFirstChar(Char::uppercase), key = "demo:$it") }))
                add(Filter.Group("Genres", genreFilters))
                if (themes.isNotEmpty()) add(Filter.Group("Themes", themes.map { Filter.TriState(it.name, key = "tag:${it.id}") }))
                if (formats.isNotEmpty()) add(Filter.Group("Format", formats.map { Filter.TriState(it.name, key = "tag:${it.id}") }))
                if (contents.isNotEmpty()) add(Filter.Group("Content", contents.map { Filter.TriState(it.name, key = "tag:${it.id}") }))
                add(Filter.Select(RATING, listOf("Safe + suggestive", "Safe only", "Include erotica")))
                add(Filter.Select(ORIGINAL, listOf("Any", "Japanese", "Korean", "Chinese", "English"), keys = listOf("", "ja", "ko", "zh", "en")))
                add(Filter.Text(YEAR))
                add(Filter.Text(TAGS))
            },
        )
    }

    override suspend fun getDetails(item: SItem): SItem {
        val id = item.url.substringAfterLast('/')
        val res = json.decodeFromString(MdSingle.serializer(), getJsonText("$apiUrl/manga/$id?includes[]=cover_art&includes[]=author&includes[]=artist"))
        return toItem(res.data).copy(initialized = true)
    }

    override suspend fun getDetailsAndChapters(item: SItem): Pair<SItem, List<SChapter>> = coroutineScope {
        val details = async { getDetails(item) }
        val chapters = async { getChapters(item) }
        details.await() to chapters.await()
    }

    override suspend fun getChapters(item: SItem): List<SChapter> {
        val id = item.url.substringAfterLast('/')
        fun feedUrl(offset: Int) = "$apiUrl/manga/$id/feed".toHttpUrl().newBuilder()
            .addQueryParameter("translatedLanguage[]", lang)
            .addQueryParameter("limit", "500")
            .addQueryParameter("offset", offset.toString())
            .addQueryParameter("includes[]", "scanlation_group")
            .addQueryParameter("order[volume]", "desc")
            .addQueryParameter("order[chapter]", "desc")
            .ratings(listOf("safe", "suggestive", "erotica", "pornographic"))
            .build().toString()

        fun mapFeed(res: MdList): List<SChapter> = res.data.mapNotNull { c ->
            val a = c.attributes ?: return@mapNotNull null
            if (a.externalUrl != null) return@mapNotNull null
            val title = buildString {
                a.volume?.let { append("Vol.$it ") }
                a.chapter?.let { append("Ch.$it") }
                localized(a.title).takeIf { it.isNotBlank() }?.let { append(if (isEmpty()) it else " - $it") }
                if (isEmpty()) append("Oneshot")
            }
            SChapter(
                url = "/chapter/${c.id}",
                name = title,
                number = a.chapter?.toFloatOrNull() ?: -1f,
                dateUpload = parseDate(a.publishAt ?: a.readableAt),
                scanlator = c.relationships.firstOrNull { it.type == "scanlation_group" }?.attributes?.name?.let { localized(it) },
            )
        }

        val first = json.decodeFromString(MdList.serializer(), getJsonText(feedUrl(0)))
        val out = mapFeed(first).toMutableList()
        val limit = first.limit
        if (first.data.isNotEmpty() && limit > 0 && first.total > limit) {
            val offsets = generateSequence(limit) { it + limit }
                .takeWhile { it < first.total && it < 5000 }
                .toList()
            val semaphore = Semaphore(3)
            val rest = coroutineScope {
                offsets.map { off ->
                    async {
                        semaphore.acquire()
                        try {
                            mapFeed(json.decodeFromString(MdList.serializer(), getJsonText(feedUrl(off))))
                        } finally {
                            semaphore.release()
                        }
                    }
                }.map { it.await() }
            }
            rest.forEach { out.addAll(it) }
        }
        return out
    }

    override suspend fun getPages(chapter: SChapter): List<Page> = getPages(chapter, forcePort443 = false)

    suspend fun getPages(chapter: SChapter, forcePort443: Boolean): List<Page> {
        val id = chapter.url.substringAfterLast('/')
        val query = if (forcePort443) "?forcePort443=true" else ""
        val home = json.decodeFromString(MdAtHome.serializer(), getJsonText("$apiUrl/at-home/server/$id$query"))
        val useDataSaver = preferDataSaver() && home.chapter.dataSaver.isNotEmpty()
        val files = when {
            useDataSaver -> home.chapter.dataSaver
            home.chapter.data.isNotEmpty() -> home.chapter.data
            else -> home.chapter.dataSaver
        }
        val quality = if (files === home.chapter.dataSaver) "data-saver" else "data"
        return files.mapIndexed { i, file -> Page(i, imageUrl = "${home.baseUrl}/$quality/${home.chapter.hash}/$file") }
    }

    /** Best-effort MD@H node health report as required by the MangaDex@Home API (never throws). */
    suspend fun reportAtHome(url: String, success: Boolean, bytes: Long, durationMs: Long, cached: Boolean = false) {
        if (!url.startsWith("https://", ignoreCase = true)) return
        if (url.contains("uploads.mangadex.org", ignoreCase = true) || url.contains("localhost") || url.contains("127.0.0.1")) return
        runCatching {
            val payload = """{"url":${JsonPrimitive(url)},"success":$success,"cached":$cached,"bytes":${bytes.coerceAtLeast(0L)},"duration":${durationMs.coerceAtLeast(0L)}}"""
            val req = Request.Builder()
                .url("https://api.mangadex.network/report")
                .headers(headers)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            app.yomu.source.SourceNetwork.client.newCall(req).await().close()
        }
    }

    private fun toItem(e: MdEntity): SItem {
        val a = e.attributes
        val cover = e.relationships.firstOrNull { it.type == "cover_art" }?.attributes?.fileName
        val title = title(a?.title, a?.altTitles) ?: e.id
        a?.tags.orEmpty().forEach { tag ->
            val tagName = localized(tag.attributes?.name).trim()
            val group = tag.attributes?.group?.trim()?.lowercase().orEmpty()
            if (tag.id.isNotBlank() && tagName.isNotEmpty() && group.isNotEmpty()) {
                observedTags.putIfAbsent(tag.id, MdTagDef(tag.id, tagName, group))
            }
        }
        return SItem(
            url = "/manga/${e.id}",
            title = title,
            author = e.relationships.filter { it.type == "author" }.mapNotNull { r -> r.attributes?.name?.let { localized(it) } }.distinct().joinToString(", ").ifBlank { null },
            artist = e.relationships.filter { it.type == "artist" }.mapNotNull { r -> r.attributes?.name?.let { localized(it) } }.distinct().joinToString(", ").ifBlank { null },
            description = localized(a?.description).trim().ifBlank { null },
            genres = a?.tags.orEmpty().map { localized(it.attributes?.name) }.filter { it.isNotBlank() },
            lastChapter = a?.lastChapter?.trim()?.takeIf { it.isNotEmpty() },
            status = when (a?.status) {
                "ongoing" -> Status.ONGOING
                "completed" -> Status.COMPLETED
                "hiatus" -> Status.HIATUS
                "cancelled" -> Status.CANCELLED
                else -> Status.UNKNOWN
            },
            thumbnailUrl = cover?.let { "$coversUrl/covers/${e.id}/$it.256.jpg" },
            type = SourceContent.MANGA,
            language = lang,
        )
    }

    /** A localized MangaDex value: a plain string or a `{lang: text}` map (anything else is ignored). */
    private fun localized(e: JsonElement?): String = when (e) {
        is JsonPrimitive -> e.contentOrNull.orEmpty()
        is JsonObject -> listOfNotNull(e[lang], e["en"]).plus(e.values)
            .firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }.orEmpty()
        else -> ""
    }

    /**
     * Title in the source language, then English, looking at the main title before the alternative
     * ones (`altTitles` is `[{"ja": "..."}, {"en": "..."}]`), then whatever the main title has.
     */
    private fun title(main: JsonElement?, alt: JsonElement?): String? {
        val maps = listOfNotNull(main as? JsonObject) + (alt as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        fun pick(key: String) = maps.firstNotNullOfOrNull { (it[key] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
        return pick(lang) ?: pick("en") ?: localized(main).ifBlank { null }
    }

    private fun parseDate(s: String?): Long {
        if (s == null) return 0L
        return runCatching {
            val timestamp = DateTimeFormatter.ISO_DATE_TIME.parse(s)
            val offset = timestamp.query(java.time.temporal.TemporalQueries.offset()) ?: ZoneOffset.UTC
            LocalDateTime.from(timestamp).toInstant(offset).toEpochMilli()
        }.getOrDefault(0L)
    }

    companion object {
        const val LIMIT = 20

        /** Non-browser agent accepted by api.mangadex.org and uploads.mangadex.org. */
        val API_USER_AGENT: String get() = "Yomu/${SourceNetwork.appVersion} (Android)"
        private const val SORT = "Sort"
        private const val RATING = "Content rating"
        private const val ORIGINAL = "Original language"
        private const val YEAR = "Year"
        private const val TAGS = "Tags (comma separated)"
        val MANGADEX_GENRE_TAGS: List<Pair<String, String>> = listOf(
            "Action" to "391b0423-d847-456f-aff0-8b0cfc03066b",
            "Adventure" to "87cc87cd-a395-47af-b27a-93258283bbc6",
            "Comedy" to "4d32cc48-9f00-4cca-9b5a-a399f226f93b",
            "Drama" to "b9af3a63-f058-46de-a9a0-e0c13906197a",
            "Fantasy" to "cdc58593-87dd-415e-bbc0-2627bf4c8e6f",
            "Horror" to "cdad7e68-1419-41dd-bdce-27753074a640",
            "Isekai" to "ace04997-f6bd-436e-b261-779182193d3d",
            "Mystery" to "ee968100-4191-4968-93d3-f82d72be7e46",
            "Psychological" to "3b60b75c-a2d7-4860-ab56-05f391bb889c",
            "Romance" to "423e2eae-a7a2-4a8b-ac03-a8351462d71d",
            "Sci-Fi" to "256c8bd9-4904-4360-bf4f-508a76d67183",
            "Slice of Life" to "e5301a23-ebd9-49dd-a0cb-2add944c7fe9",
            "Sports" to "69964a64-2f90-4d33-beeb-f3ed2875eb4c",
            "Thriller" to "07251805-a27e-4d59-b488-f0bfbec15168",
            "Tragedy" to "f8f62932-27da-4fe4-8ee1-6779a8c5edba",
            "Historical" to "33771934-028e-4cb3-8744-691e866a923e",
            "Martial Arts" to "799c202e-7daa-44eb-9cf7-8a3c0441531e",
            "School Life" to "caaa44eb-cd40-4177-b930-79d3ef2afe87",
            "Supernatural" to "eabc5b4c-6aff-42f3-b657-3e90cbd00b75",
            "Magic" to "a1f53773-c69a-4ce5-8cab-fffcd90b1565",
            "Mecha" to "50880a9d-5440-4732-9afb-8f457127e836",
            "Detective" to "df33b754-73a3-4c54-80e6-1a74a8058539",
            "Boys' Love" to "5920b825-4181-4a17-beeb-9918b0ff7a30",
            "Girls' Love" to "a3c67850-4684-404e-9b7f-c69850ee5da6",
        )
        private val MANGADEX_GENRE_UUIDS: Map<String, String> = MANGADEX_GENRE_TAGS.toMap()
        private val MANGADEX_GENRE_UUID_SET: Set<String> = MANGADEX_GENRE_TAGS.map { it.second }.toSet()
        private val MANGADEX_GENRE_NAMES_LOWER: Set<String> = MANGADEX_GENRE_TAGS.map { it.first.lowercase() }.toSet()
        private val remoteRawTagCatalogCache = ConcurrentHashMap<String, List<MdEntity>>()
        private val remoteTagCatalogCache = ConcurrentHashMap<String, List<MdTagDef>>()
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        val languages =
            listOf("en", "ru", "uk", "es", "es-la", "fr", "de", "it", "pt-br", "pl", "id", "vi", "tr", "zh", "zh-hk", "ko", "ja")
    }
}

/** One source per translation language, like in Mihon. */
class MangaDexFactory(
    private val preferDataSaver: () -> Boolean = { false },
) : SourceFactory {
    override fun createSources(): List<Source> = MangaDexSource.languages.map {
        MangaDexSource(it, preferDataSaver = preferDataSaver)
    }
}

private data class MdTagDef(val id: String, val name: String, val group: String)
