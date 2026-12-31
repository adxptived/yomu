package app.yomu.sources.opds

import app.yomu.source.boundedText
import app.yomu.source.ConfigurableSource
import app.yomu.source.FilterList
import app.yomu.source.HttpSource
import app.yomu.source.HttpStatusException
import app.yomu.source.ItemsPage
import app.yomu.source.SBookLink
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.SourceIds
import app.yomu.source.WebViewRequiredException
import app.yomu.source.awaitUse
import okhttp3.Request
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Generic OPDS 1.2 / 2.0 catalog. The user adds any catalog by address (Project Gutenberg, Standard Ebooks,
 * Internet Archive, a personal Calibre server, …). Pagination follows rel="next" links.
 */
class OpdsSource(
    override val name: String,
    feedUrl: String,
    override val lang: String = "all",
    private var username: String? = null,
    private var password: String? = null,
    storedId: Long? = null,
    private var apiKey: String? = null,
    private var apiKeyHeader: String = DEFAULT_API_KEY_HEADER,
) : HttpSource(), ConfigurableSource {
    override var baseUrl: String = feedUrl.trimEnd('/')
        private set
    override val id: Long = storedId ?: SourceIds.generate("opds:${normalizeFeedUrl(feedUrl)}", lang)
    override val content = SourceContent.BOOK
    override val supportsLatest = true
    override val configKeys = listOf("url", "username", "password", "apiKey", "apiKeyHeader")

    /** Bounded LRU page-number -> URL map for browsed feeds, since OPDS paginates with links. */
    private val pages: MutableMap<String, ConcurrentHashMap<Int, String>> = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, ConcurrentHashMap<Int, String>>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ConcurrentHashMap<Int, String>>?) = size > 16
        },
    )
    private var searchTemplate: String? = null

    private fun normalizeFeedUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        val parsed = trimmed.toHttpUrlOrNull() ?: return trimmed
        return parsed.newBuilder().fragment(null).build().toString().trimEnd('/')
    }

    override fun configure(values: Map<String, String>) {
        values["url"]?.let { baseUrl = it.trim().trimEnd('/') }
        pages.clear()
        searchTemplate = null
        rootSectionsCachedAt = 0L
        cachedPopularUrl = null
        cachedNewUrl = null
        username = values["username"]?.ifBlank { null }
        password = values["password"]?.ifBlank { null }
        apiKey = values["apiKey"]?.ifBlank { null }
        apiKeyHeader = values["apiKeyHeader"]?.ifBlank { null } ?: DEFAULT_API_KEY_HEADER
    }

    private fun headersFor(url: String): Headers = super.headersBuilder().apply {
        val root = baseUrl.toHttpUrlOrNull()
        val target = url.toHttpUrlOrNull()
        val sameOrigin = root != null && target != null &&
            root.scheme == target.scheme && root.host == target.host && root.port == target.port
        val user = username
        val key = apiKey
        if (sameOrigin && !user.isNullOrBlank()) {
            add("Authorization", Credentials.basic(user, password.orEmpty()))
        } else if (sameOrigin && !key.isNullOrBlank()) {
            val header = apiKeyHeader.ifBlank { DEFAULT_API_KEY_HEADER }
            if (header.equals("Authorization", ignoreCase = true) && !key.contains(' ')) {
                add("Authorization", "Bearer $key")
            } else {
                add(header, key)
            }
        }
        add("Accept", "application/atom+xml, application/opds+json, application/json;q=0.9, */*;q=0.8")
    }.build()

    fun downloadHeaders(url: String): Map<String, String> {
        val h = headersFor(url)
        val headerName = apiKeyHeader.ifBlank { DEFAULT_API_KEY_HEADER }
        return buildMap {
            h["Authorization"]?.let { put("Authorization", it) }
            if (!headerName.equals("Authorization", ignoreCase = true)) {
                h[headerName]?.let { put(headerName, it) }
            }
        }
    }

    override fun imageHeaders(): Map<String, String> = downloadHeaders(baseUrl)

    private suspend fun fetchBody(url: String): Pair<String, String> =
        client.newCall(Request.Builder().url(url).headers(headersFor(url)).build()).awaitUse { response ->
            if (!response.isSuccessful) {
                val code = response.code
                val server = response.header("Server").orEmpty()
                val retryAfter = app.yomu.source.RetryAfter.parse(response.header("Retry-After"), System.currentTimeMillis())
                if ((code == 403 || code == 503) && server.contains("cloudflare", ignoreCase = true)) {
                    throw WebViewRequiredException(url)
                }
                throw HttpStatusException(code, url, retryAfter)
            }
            response.body.boundedText() to response.request.url.toString()
        }

    private suspend fun load(url: String): OpdsFeed {
        val (body, finalUrl) = fetchBody(url)
        return OpdsParser.parse(body, finalUrl)
    }

    private fun rememberNext(key: String, url: String, page: Int, feed: OpdsFeed): ItemsPage {
        val next = feed.nextUrl?.takeUnless { it == url }
        val map = pages.getOrPut(key) { ConcurrentHashMap() }
        if (page == 1) map.clear()
        if (next == null) map.remove(page + 1) else map[page + 1] = next
        val items = feed.items.map { item ->
            if (item.links.isEmpty()) item else item.copy(memo = Json.encodeToString(AcquisitionMemo(item.links)))
        }
        return ItemsPage(items, next != null)
    }

    private suspend fun paged(key: String, firstUrl: String, page: Int): ItemsPage {
        val safePage = page.coerceAtLeast(1)
        val url = if (safePage == 1) firstUrl else pages[key]?.get(safePage) ?: return ItemsPage(emptyList(), false)
        return rememberNext(key, url, safePage, load(url))
    }

    @Volatile
    private var rootSectionsCachedAt = 0L
    @Volatile
    private var cachedPopularUrl: String? = null
    @Volatile
    private var cachedNewUrl: String? = null

    private suspend fun browseRoot(key: String, page: Int, section: (OpdsFeed) -> String?): ItemsPage {
        val safePage = page.coerceAtLeast(1)
        if (safePage > 1) return paged(key, baseUrl, safePage)
        val now = System.currentTimeMillis()
        if (rootSectionsCachedAt > 0L && now - rootSectionsCachedAt < ROOT_CACHE_TTL_MS) {
            val cachedUrl = when (key) {
                "popular" -> cachedPopularUrl
                "new" -> cachedNewUrl
                else -> null
            }
            if (cachedUrl != null) return paged(key, cachedUrl, safePage)
        }
        val root = load(baseUrl)
        cachedPopularUrl = root.popularUrl?.takeUnless { it == baseUrl }
        cachedNewUrl = root.newUrl?.takeUnless { it == baseUrl }
        rootSectionsCachedAt = System.currentTimeMillis()
        val url = section(root)?.takeUnless { it == baseUrl }
        return if (url == null) rememberNext(key, baseUrl, safePage, root) else paged(key, url, safePage)
    }

    override suspend fun getPopular(page: Int): ItemsPage = browseRoot("popular", page) { it.popularUrl }

    override suspend fun getLatest(page: Int): ItemsPage = browseRoot("new", page) { it.newUrl }

    override suspend fun browse(url: String, page: Int): ItemsPage = paged("browse:$url", url, page)

    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage {
        val template = searchTemplate ?: run {
            val r = load(baseUrl)
            val s = r.searchUrl ?: return ItemsPage(emptyList(), false)
            (if (r.searchIsOpenSearchDescription) {
                val (body, finalUrl) = fetchBody(s)
                OpdsParser.parseOpenSearch(body, finalUrl)
            } else s).also { searchTemplate = it }
        } ?: return ItemsPage(emptyList(), false)
        return paged("search:$query", OpdsParser.fillTemplate(template, query), page)
    }

    override suspend fun getDetails(item: SItem): SItem = item

    // The catalog stores source-specific data in memo when it saves a book from the feed.
    override suspend fun getDownloadLinks(book: SItem): List<SBookLink> {
        if (book.links.isNotEmpty()) return book.links
        val memo = book.memo ?: return emptyList()
        return try {
            Json.decodeFromString<AcquisitionMemo>(memo).links
        } catch (_: SerializationException) {
            emptyList()
        }
    }

    @Serializable
    internal data class AcquisitionMemo(val links: List<SBookLink>)

    companion object {
        const val DEFAULT_API_KEY_HEADER = "X-API-Key"
        private const val ROOT_CACHE_TTL_MS = 5 * 60_000L

        /** Verified public legal OPDS catalogs accessible without an account. */
        val presets = listOf(
            "Project Gutenberg" to "https://www.gutenberg.org/ebooks/search.opds/",
            "ImWerden (RU)" to "https://imwerden.de/opds/",
        )
    }
}
