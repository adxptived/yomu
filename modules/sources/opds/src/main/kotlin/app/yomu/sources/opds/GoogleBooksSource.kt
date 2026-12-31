package app.yomu.sources.opds

import app.yomu.source.ConfigurableSource
import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.HttpSource
import app.yomu.source.HttpStatusException
import app.yomu.source.ItemsPage
import app.yomu.source.SBookLink
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Google Books volumes that are available through the public volumes API.
 *
 * Supports an optional user-supplied API key (`api_key`) and tracks daily 429 quota exhaustion so the Discover
 * hub can hide the source until the quota resets the next UTC day.
 */
class GoogleBooksSource(private val api: String = "https://www.googleapis.com/books/v1/volumes") : HttpSource(), ConfigurableSource {
    override val name = "Google Books"
    override val lang = "all"
    override val baseUrl = api
    override val content = SourceContent.BOOK
    override val supportsLatest = true
    override val configKeys = listOf(KEY_API_KEY)

    @Volatile
    private var apiKey: String? = null

    @Volatile
    private var quotaExhaustedUtcDay: Long = -1L

    override fun configure(values: Map<String, String>) {
        val next = values[KEY_API_KEY]?.trim()?.takeIf { it.isNotEmpty() }
        if (next != apiKey) {
            apiKey = next
            quotaExhaustedUtcDay = -1L
        }
    }

    /** True when Google Books returned HTTP 429 today (UTC) and no new API key has been configured since. */
    val isQuotaExhaustedToday: Boolean
        get() = quotaExhaustedUtcDay == LocalDate.now(ZoneOffset.UTC).toEpochDay()

    private suspend fun fetchJson(url: String): JsonObject = try {
        val fullUrl = apiKey?.let { key ->
            val sep = if ('?' in url) '&' else '?'
            "$url${sep}key=${enc(key)}"
        } ?: url
        json.parseToJsonElement(getJsonText(fullUrl)).jsonObject
    } catch (e: HttpStatusException) {
        if (e.code == 429) {
            quotaExhaustedUtcDay = LocalDate.now(ZoneOffset.UTC).toEpochDay()
        }
        throw e
    }

    private suspend fun list(query: String, page: Int, orderBy: String? = null): ItemsPage {
        val start = (page - 1).coerceAtLeast(0) * PAGE
        val params = buildString {
            append("?q=").append(enc(query.ifBlank { "subject:fiction" }))
            append("&startIndex=").append(start)
            append("&maxResults=").append(PAGE)
            append("&printType=books")
            append("&filter=free-ebooks")
            orderBy?.let { append("&orderBy=").append(enc(it)) }
        }
        val root = fetchJson(api + params)
        val rawItems = root["items"] as? JsonArray ?: JsonArray(emptyList())
        val items = parse(rawItems)
        val total = root["totalItems"]?.jsonPrimitive?.intOrNull ?: 0
        return ItemsPage(items, start + rawItems.size < total && rawItems.size == PAGE)
    }

    override fun getFilterList(): FilterList = FilterList(
        Filter.Select(
            name = "Genre",
            values = GENRE_LABELS,
            keys = GENRE_KEYS,
        ),
    )

    private fun selectedGenre(filters: FilterList): String? {
        val select = filters.filterIsInstance<Filter.Select>().firstOrNull() ?: return null
        return select.keys.getOrNull(select.state)?.takeIf { it.isNotBlank() }
    }

    override suspend fun getPopular(page: Int): ItemsPage = list("subject:fiction", page, "relevance")

    override suspend fun getLatest(page: Int): ItemsPage = list("subject:fiction", page, "newest")

    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage {
        val genre = selectedGenre(filters)
        val subjectExpr = genre?.let { if (' ' in it) "subject:\"$it\"" else "subject:$it" }
        val trimmed = query.trim()
        val effective = when {
            trimmed.isNotEmpty() && subjectExpr != null -> "$trimmed $subjectExpr"
            trimmed.isNotEmpty() -> trimmed
            subjectExpr != null -> subjectExpr
            else -> ""
        }
        return list(effective, page)
    }

    override suspend fun getDownloadLinks(book: SItem): List<SBookLink> {
        // Search items already carry the links; persisted titles also keep them in memo so reopening never
        // burns the daily Google Books quota or fails on transient network errors.
        if (book.links.isNotEmpty()) return book.links
        book.memo?.let { raw ->
            val cached = runCatching {
                json.decodeFromString(GoogleBooksMemo.serializer(), raw).links
            }.getOrNull()
            if (!cached.isNullOrEmpty()) return cached
        }
        val rawId = book.url.substringAfter("?id=", "").substringBefore('&').takeIf { it.isNotBlank() } ?: return emptyList()
        val id = runCatching { java.net.URLDecoder.decode(rawId, "UTF-8") }.getOrDefault(rawId)
        val root = fetchJson("$api/${enc(id)}")
        return links(root["accessInfo"] as? JsonObject)
    }

    @Serializable
    private data class GoogleBooksMemo(val volumeId: String, val links: List<SBookLink> = emptyList())

    companion object {
        const val KEY_API_KEY = "api_key"
        private const val PAGE = 40
        private val GENRE_LABELS = listOf(
            "All", "Fiction", "Fantasy", "Science Fiction", "Mystery", "Thriller",
            "Horror", "Romance", "History", "Biography", "Philosophy", "Poetry", "Drama", "Humor",
        )
        private val GENRE_KEYS = listOf(
            "", "fiction", "fantasy", "science fiction", "mystery", "thriller",
            "horror", "romance", "history", "biography", "philosophy", "poetry", "drama", "humor",
        )

        internal fun parse(items: JsonArray): List<SItem> = items.mapNotNull { (it as? JsonObject)?.let(::item) }

        private fun item(o: JsonObject): SItem? {
            val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return null
            val info = o["volumeInfo"] as? JsonObject ?: return null
            val title = info["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isEmpty()) return null
            val access = o["accessInfo"] as? JsonObject
            val links = links(access)
            val image = (info["imageLinks"] as? JsonObject)?.get("thumbnail")?.jsonPrimitive?.contentOrNull
                ?.replace("http://", "https://")
            return SItem(
                url = "https://books.google.com/books?id=${enc(id)}",
                title = title,
                author = (info["authors"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }?.joinToString(", ")?.ifBlank { null },
                description = info["description"]?.jsonPrimitive?.contentOrNull,
                genres = (info["categories"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }?.take(8).orEmpty(),
                thumbnailUrl = image,
                type = SourceContent.BOOK,
                language = info["language"]?.jsonPrimitive?.contentOrNull,
                links = links,
                initialized = true,
                memo = app.yomu.source.SourceNetwork.json.encodeToString(GoogleBooksMemo.serializer(), GoogleBooksMemo(id, links)),
            )
        }

        private fun links(access: JsonObject?): List<SBookLink> {
            if (access == null || access["publicDomain"]?.jsonPrimitive?.contentOrNull == "false") return emptyList()
            val out = mutableListOf<SBookLink>()
            fun add(format: String, mime: String) {
                val obj = access[format] as? JsonObject ?: return
                val url = obj["downloadLink"]?.jsonPrimitive?.contentOrNull ?: return
                out += SBookLink(url, mime, format.uppercase())
            }
            add("epub", "application/epub+zip")
            add("pdf", "application/pdf")
            return out
        }

        private fun enc(text: String): String = URLEncoder.encode(text, "UTF-8")
    }
}
