package app.yomu.sources.opds

import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.HttpSource
import app.yomu.source.ItemsPage
import app.yomu.source.SBookLink
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLEncoder

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

/** Project Gutenberg through Gutendex JSON API with language filter and automatic fallback to official OPDS. */
class GutenbergSource(
    private val api: String = "https://gutendex.com",
    private val fallbackOpds: OpdsSource? = if (api == "https://gutendex.com") {
        OpdsSource("Project Gutenberg", "https://www.gutenberg.org/ebooks/search.opds/")
    } else null,
) : HttpSource() {
    override val name = "Project Gutenberg"
    override val lang = "all"
    override val baseUrl = api
    override val content = SourceContent.BOOK
    override val supportsLatest = true

    override fun getFilterList(): FilterList = FilterList(
        Filter.Select(
            name = "Language",
            values = listOf("All", "Russian", "English", "German", "French", "Spanish"),
            keys = listOf("", "ru", "en", "de", "fr", "es"),
        ),
        Filter.Select(
            name = "Genre",
            values = TOPIC_LABELS,
            keys = TOPIC_KEYS,
        ),
    )

    private fun selectedLanguage(filters: FilterList): String? {
        val select = filters.filterIsInstance<Filter.Select>().firstOrNull() ?: return null
        return select.keys.getOrNull(select.state)?.takeIf { it.isNotBlank() }
    }

    private fun selectedTopic(filters: FilterList): String? {
        val select = filters.filterIsInstance<Filter.Select>().getOrNull(1) ?: return null
        return select.keys.getOrNull(select.state)?.takeIf { it.isNotBlank() }
    }

    override fun webUrl(item: SItem): String? {
        val id = extractGutenbergId(item.url) ?: return super.webUrl(item)
        return "https://www.gutenberg.org/ebooks/$id"
    }

    private fun parseLinks(o: JsonObject): List<SBookLink> {
        val formats = (o["formats"] as? JsonObject).orEmpty()
        return formats.mapNotNull { (type, v) ->
            val href = (v as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            if (type.startsWith("application/epub") || type.startsWith("application/x-mobipocket") || type.startsWith("text/plain") || type.startsWith("application/pdf")) {
                SBookLink(href, type.substringBefore(';'))
            } else {
                null
            }
        }.sortedBy { if (it.mimeType.contains("epub")) 0 else 1 }
    }

    private suspend fun list(url: String): ItemsPage {
        val root = json.parseToJsonElement(getJsonText(url)) as? JsonObject ?: return ItemsPage(emptyList(), false)
        val items = (root["results"] as? JsonArray).orEmpty().mapNotNull { r ->
            val o = r as? JsonObject ?: return@mapNotNull null
            val id = (o["id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val formats = (o["formats"] as? JsonObject).orEmpty()
            val links = parseLinks(o)
            SItem(
                url = "$api/books/$id",
                title = o.str("title").orEmpty(),
                author = (o["authors"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("name")?.takeIf { n -> n.isNotBlank() } }?.joinToString("; ")?.ifBlank { null },
                genres = (o["subjects"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.take(8).orEmpty(),
                thumbnailUrl = (formats["image/jpeg"] as? JsonPrimitive)?.contentOrNull,
                type = SourceContent.BOOK,
                language = (o["languages"] as? JsonArray)?.firstOrNull()?.let { (it as? JsonPrimitive)?.contentOrNull },
                links = links,
                initialized = true,
                memo = if (links.isEmpty()) null else json.encodeToString(OpdsSource.AcquisitionMemo.serializer(), OpdsSource.AcquisitionMemo(links)),
            )
        }
        return ItemsPage(items, root.str("next") != null)
    }

    override suspend fun getDownloadLinks(book: SItem): List<SBookLink> {
        if (book.links.isNotEmpty()) return book.links
        // Fast offline path: links saved in memo (either from Gutendex or from OPDS fallback).
        book.memo?.let { raw ->
            val cached = runCatching {
                json.decodeFromString(OpdsSource.AcquisitionMemo.serializer(), raw).links
            }.getOrNull()
            if (!cached.isNullOrEmpty()) return cached
        }
        val url = book.url.takeIf { it.startsWith("http") }
        val id = extractGutenbergId(book.url)
        val opds = fallbackOpds
        val isGutendexUrl = url != null && url.startsWith(api.trimEnd('/'))
        val now = System.currentTimeMillis()
        val inCooldown = opds != null && gutendexFailedAt > 0L && now - gutendexFailedAt < GUTENDEX_COOLDOWN_MS
        var primaryError: Throwable? = null

        if (isGutendexUrl && !inCooldown) {
            try {
                val root = withTimeout(GUTENDEX_TIMEOUT_MS) {
                    json.parseToJsonElement(getJsonText(url)) as? JsonObject
                }
                if (root != null) {
                    gutendexFailedAt = 0L
                    val parsed = parseLinks(root)
                    if (parsed.isNotEmpty()) return parsed
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                gutendexFailedAt = System.currentTimeMillis()
                primaryError = e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                gutendexFailedAt = System.currentTimeMillis()
                primaryError = e
            }
        }

        if (opds != null) {
            val opdsLinks = runCatching { opds.getDownloadLinks(book) }.getOrNull().orEmpty()
            if (opdsLinks.isNotEmpty()) return opdsLinks
            if (id != null && opds.baseUrl.contains("gutenberg.org", ignoreCase = true)) {
                val entryOpdsUrl = "https://www.gutenberg.org/ebooks/$id.opds"
                val fetchedFromOpds = runCatching {
                    withTimeout(GUTENDEX_TIMEOUT_MS) {
                        OpdsParser.parse(getText(entryOpdsUrl), entryOpdsUrl).items.flatMap { it.links }
                    }
                }.getOrNull().orEmpty()
                if (fetchedFromOpds.isNotEmpty()) return fetchedFromOpds
            }
            if (id != null) return gutenbergDirectLinks(id)
        }
        primaryError?.let { throw it }
        return if (id != null && !isGutendexUrl) gutenbergDirectLinks(id) else emptyList()
    }

    @Volatile
    private var gutendexFailedAt: Long = 0L

    private suspend fun withFallback(primary: suspend () -> ItemsPage, fallback: suspend (OpdsSource) -> ItemsPage): ItemsPage {
        val opds = fallbackOpds
        val now = System.currentTimeMillis()
        if (opds != null && gutendexFailedAt > 0L && now - gutendexFailedAt < GUTENDEX_COOLDOWN_MS) {
            return try {
                fallback(opds)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Cooldown fallback also failed: try primary once more.
                withTimeout(GUTENDEX_TIMEOUT_MS) { primary() }.also { gutendexFailedAt = 0L }
            }
        }
        return try {
            withTimeout(GUTENDEX_TIMEOUT_MS) { primary() }.also { gutendexFailedAt = 0L }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            if (opds == null) throw e
            gutendexFailedAt = System.currentTimeMillis()
            try { fallback(opds) } catch (ce: CancellationException) { throw ce } catch (_: Exception) { throw e }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (opds == null) throw e
            gutendexFailedAt = System.currentTimeMillis()
            try { fallback(opds) } catch (ce: CancellationException) { throw ce } catch (_: Exception) { throw e }
        }
    }

    companion object {
        private const val GUTENDEX_TIMEOUT_MS = 8_000L
        private const val GUTENDEX_COOLDOWN_MS = 5 * 60_000L
        private val GUTENBERG_ID_REGEX = Regex("""/(?:e?books)/(\d+)(?:[/?#.]|$)""")
        private val TOPIC_LABELS = listOf(
            "All", "Fiction", "Fantasy", "Science Fiction", "Mystery", "Detective",
            "Adventure", "Horror", "Romance", "Historical", "Drama", "Comedy",
            "Psychological", "Thriller", "Biography", "Philosophy", "Poetry", "Children",
        )
        private val TOPIC_KEYS = listOf(
            "", "fiction", "fantasy", "science fiction", "mystery", "detective",
            "adventure", "horror", "romance", "historical", "drama", "humor",
            "psychological", "thriller", "biography", "philosophy", "poetry", "children",
        )

        internal fun extractGutenbergId(url: String): String? =
            GUTENBERG_ID_REGEX.find(url)?.groupValues?.getOrNull(1)

        internal fun gutenbergDirectLinks(id: String): List<SBookLink> = listOf(
            SBookLink("https://www.gutenberg.org/ebooks/$id.epub3.images", "application/epub+zip", "EPUB3"),
            SBookLink("https://www.gutenberg.org/ebooks/$id.epub.images", "application/epub+zip", "EPUB"),
            SBookLink("https://www.gutenberg.org/ebooks/$id.txt.utf-8", "text/plain", "TXT"),
        )
    }

    override suspend fun getPopular(page: Int): ItemsPage {
        val safePage = page.coerceAtLeast(1)
        return withFallback(
            primary = { list("$api/books/?sort=popular&page=$safePage") },
            fallback = { it.getPopular(safePage) },
        )
    }

    override suspend fun getLatest(page: Int): ItemsPage {
        val safePage = page.coerceAtLeast(1)
        return withFallback(
            primary = { list("$api/books/?sort=descending&page=$safePage") },
            fallback = { it.getLatest(safePage) },
        )
    }

    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage {
        val safePage = page.coerceAtLeast(1)
        val langParam = selectedLanguage(filters)?.let { "&languages=${enc(it)}" }.orEmpty()
        val topic = selectedTopic(filters)
        val topicParam = topic?.let { "&topic=${enc(it)}" }.orEmpty()
        val q = query.trim()
        val url = if (q.isEmpty()) {
            "$api/books/?sort=popular$langParam$topicParam&page=$safePage"
        } else {
            "$api/books/?search=${enc(q)}$langParam$topicParam&page=$safePage"
        }
        val fallbackQuery = listOfNotNull(q.takeIf { it.isNotEmpty() }, topic).joinToString(" ")
        return withFallback(
            primary = { list(url) },
            fallback = { if (fallbackQuery.isEmpty()) it.getPopular(safePage) else it.search(fallbackQuery, FilterList(), safePage) },
        )
    }
}

/** Internet Archive texts with EPUB/PDF files (advanced search + metadata API). */
class InternetArchiveSource(private val api: String = "https://archive.org") : HttpSource() {
    override val name = "Internet Archive"
    override val lang = "all"
    override val baseUrl = api
    override val content = SourceContent.BOOK
    override val supportsLatest = true

    private suspend fun query(q: String, sort: String, page: Int): ItemsPage {
        val safePage = page.coerceAtLeast(1)
        val trimmed = q.trim()
        val baseFilter = "mediatype:(texts) AND format:(EPUB)"
        val solrQuery = if (trimmed.isEmpty()) baseFilter else "($trimmed) AND $baseFilter"
        val url = "$api/advancedsearch.php?q=${enc(solrQuery)}" +
            "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=language&fl[]=description&fl[]=subject&sort[]=${enc(sort)}&rows=30&page=$safePage&output=json"
        val resp = (json.parseToJsonElement(getJsonText(url)) as? JsonObject)?.get("response") as? JsonObject
            ?: return ItemsPage(emptyList(), false)
        val docs = (resp["docs"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
        val total = resp["numFound"]?.jsonPrimitive?.intOrNull ?: 0
        val items = docs.mapNotNull { d ->
            val id = d.str("identifier")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            fun first(k: String) = d.str(k) ?: (d[k] as? JsonArray)?.firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull }
            val subjects = when (val s = d["subject"]) {
                is JsonArray -> s.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { t -> t.isNotEmpty() } }.take(8)
                is JsonPrimitive -> s.contentOrNull?.split(';')?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(8).orEmpty()
                else -> emptyList()
            }
            SItem(
                url = "$api/details/$id",
                title = first("title") ?: id,
                author = first("creator"),
                description = first("description"),
                genres = subjects,
                thumbnailUrl = "$api/services/img/$id",
                type = SourceContent.BOOK,
                language = first("language"),
            )
        }
        return ItemsPage(items, docs.isNotEmpty() && safePage * 30 < total)
    }

    override suspend fun getPopular(page: Int) = query("collection:(gutenberg OR americana OR opensource)", "downloads desc", page)
    override suspend fun getLatest(page: Int) = query("collection:(opensource)", "publicdate desc", page)
    override suspend fun search(query: String, filters: FilterList, page: Int) =
        if (query.isBlank()) getPopular(page) else query(query, "downloads desc", page)

    override suspend fun getDownloadLinks(book: SItem): List<SBookLink> =
        fetchInternetArchiveLinks(api, book, json, ::getJsonText)
}

internal suspend fun fetchInternetArchiveLinks(
    api: String,
    book: SItem,
    json: kotlinx.serialization.json.Json,
    fetchText: suspend (String) -> String,
): List<SBookLink> {
    val id = book.url.substringAfterLast("/details/").substringBefore('/')
    // Fetch only /files sub-endpoint (5-10x smaller and faster than full /metadata/$id).
    // Never mask cancellation or transport/DNS failures with a redundant second request to the same host.
    val root = try {
        json.parseToJsonElement(fetchText("$api/metadata/$id/files")).jsonObject
    } catch (e: CancellationException) {
        throw e
    } catch (e: java.net.UnknownHostException) {
        throw e
    } catch (e: java.net.ConnectException) {
        throw e
    } catch (e: java.net.SocketTimeoutException) {
        throw e
    } catch (e: javax.net.ssl.SSLException) {
        throw e
    } catch (_: Exception) {
        json.parseToJsonElement(fetchText("$api/metadata/$id")).jsonObject
    }
    val files = (root["result"] as? JsonArray) ?: (root["files"] as? JsonArray) ?: return emptyList()
    return files.filterIsInstance<JsonObject>().filter { f ->
        val format = f.str("format").orEmpty()
        (format == "EPUB" || format == "Text PDF" || format == "DjVuTXT") && f.str("private") != "true"
    }.mapNotNull { f ->
        val file = f.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val mime = when {
            file.endsWith(".epub", ignoreCase = true) -> "application/epub+zip"
            file.endsWith(".pdf", ignoreCase = true) -> "application/pdf"
            else -> "text/plain"
        }
        SBookLink("$api/download/$id/${file.split('/').joinToString("/") { enc(it).replace("+", "%20") }}", mime, file, f.str("size")?.toLongOrNull())
    }
}

/** Open Library search; downloadable editions are served by the Internet Archive. */
class OpenLibrarySource(private val api: String = "https://openlibrary.org") : HttpSource() {
    override val name = "Open Library"
    override val lang = "all"
    override val baseUrl = api
    override val content = SourceContent.BOOK
    override val supportsLatest = false

    override fun getFilterList(): FilterList = FilterList(
        Filter.Select(
            name = "Language",
            values = listOf("All", "Russian", "English", "German", "French", "Spanish"),
            keys = listOf("", "rus", "eng", "ger", "fre", "spa"),
        ),
        Filter.Select(
            name = "Genre",
            values = SUBJECT_LABELS,
            keys = SUBJECT_KEYS,
        ),
    )

    private fun selectedLanguage(filters: FilterList): String? {
        val select = filters.filterIsInstance<Filter.Select>().firstOrNull() ?: return null
        return select.keys.getOrNull(select.state)?.takeIf { it.isNotBlank() }
    }

    private fun selectedSubject(filters: FilterList): String? {
        val select = filters.filterIsInstance<Filter.Select>().getOrNull(1) ?: return null
        return select.keys.getOrNull(select.state)?.takeIf { it.isNotBlank() }
    }

    private suspend fun list(q: String, page: Int, language: String? = null, subject: String? = null): ItemsPage {
        val safePage = page.coerceAtLeast(1)
        val langParam = language?.let { "&language=${enc(it)}" }.orEmpty()
        val trimmed = q.trim()
        val effectiveQuery = when {
            trimmed.isNotEmpty() && subject != null -> "$trimmed subject:\"$subject\""
            trimmed.isNotEmpty() -> trimmed
            subject != null -> "subject:\"$subject\""
            else -> "subject:classics"
        }
        val root = json.parseToJsonElement(
            getJsonText("$api/search.json?q=${enc(effectiveQuery)}&has_fulltext=true&ebook_access=public$langParam&fields=key,title,author_name,cover_i,ia,language,first_publish_year,subject&limit=20&page=$safePage"),
        ) as? JsonObject ?: return ItemsPage(emptyList(), false)
        val docs = (root["docs"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val total = root["numFound"]?.jsonPrimitive?.intOrNull ?: 0
        val items = docs.mapNotNull { d ->
            val ia = (d["ia"] as? JsonArray)?.firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull } ?: return@mapNotNull null
            SItem(
                url = "https://archive.org/details/$ia",
                title = d.str("title").orEmpty(),
                author = (d["author_name"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.joinToString(", ")?.ifBlank { null },
                genres = (d["subject"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.take(6).orEmpty(),
                thumbnailUrl = (d["cover_i"] as? JsonPrimitive)?.contentOrNull?.let { "https://covers.openlibrary.org/b/id/$it-M.jpg" },
                type = SourceContent.BOOK,
                language = (d["language"] as? JsonArray)?.firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull },
            )
        }
        return ItemsPage(items, docs.isNotEmpty() && safePage * 20 < total)
    }

    override suspend fun getPopular(page: Int) = list("subject:classics", page)
    override suspend fun getLatest(page: Int) = getPopular(page)
    override suspend fun search(query: String, filters: FilterList, page: Int) =
        list(query, page, selectedLanguage(filters), selectedSubject(filters))
    override suspend fun getDownloadLinks(book: SItem): List<SBookLink> =
        fetchInternetArchiveLinks("https://archive.org", book, json, ::getJsonText)

    companion object {
        private val SUBJECT_LABELS = listOf(
            "All", "Classics", "Fantasy", "Science Fiction", "Mystery", "Detective",
            "Adventure", "Horror", "Romance", "Historical", "Drama", "Comedy",
            "Psychological", "Thriller", "Biography", "Philosophy", "Poetry", "Children",
        )
        private val SUBJECT_KEYS = listOf(
            "", "classics", "fantasy", "science_fiction", "mystery", "detective",
            "adventure", "horror", "romance", "historical_fiction", "drama", "humor",
            "psychological", "thriller", "biography", "philosophy", "poetry", "children",
        )
    }
}

/** Wikisource texts exported to EPUB by the official WS Export tool. */
class WikisourceSource(override val lang: String = "en", private val apiBase: String = "https://$lang.wikisource.org") : HttpSource() {
    override val name = "Wikisource"
    override val baseUrl = apiBase
    override val content = SourceContent.BOOK
    override val supportsLatest = false
    private val continueTokens = ConcurrentHashMap<String, String>()

    override fun headersBuilder(): okhttp3.Headers.Builder =
        okhttp3.Headers.Builder().add("User-Agent", WIKISOURCE_USER_AGENT)

    override fun imageHeaders(): Map<String, String> = mapOf("User-Agent" to WIKISOURCE_USER_AGENT)

    private suspend fun apiGetText(url: String): String = getJsonText(url)

    private fun featuredCategories(): List<String> = when (lang.lowercase()) {
        "ru" -> listOf("Категория:Романы", "Категория:Повести")
        "de" -> listOf("Kategorie:Roman")
        "fr" -> listOf("Catégorie:Textes validés")
        else -> listOf("Category:Featured texts")
    }

    private fun item(title: String, snippet: String?) = SItem(
        url = "$baseUrl/wiki/${enc(title.replace(' ', '_'))}",
        title = title,
        description = snippet?.replace(Regex("<[^>]+>"), ""),
        type = SourceContent.BOOK,
        language = lang,
        links = listOf(SBookLink("https://ws-export.wmcloud.org/?format=epub&lang=$lang&page=${enc(title)}", "application/epub+zip", "EPUB")),
        initialized = true,
    )

    override suspend fun getDownloadLinks(book: SItem): List<SBookLink> {
        if (book.links.isNotEmpty()) return book.links
        val title = book.title.ifBlank {
            val encoded = book.url.substringAfterLast("/wiki/", "").substringBefore('#').substringBefore('?')
            if (encoded.isBlank()) return emptyList()
            java.net.URLDecoder.decode(encoded, "UTF-8").replace('_', ' ')
        }
        return listOf(SBookLink("https://ws-export.wmcloud.org/?format=epub&lang=$lang&page=${enc(title)}", "application/epub+zip", "EPUB"))
    }

    override suspend fun getPopular(page: Int): ItemsPage = fetchCategoryPage("popular", page)

    override suspend fun getLatest(page: Int): ItemsPage = fetchCategoryPage("latest", page)

    private suspend fun fetchCategoryPage(listKey: String, page: Int): ItemsPage {
        val categories = featuredCategories()
        val tokenKey = { cat: String, p: Int -> "$listKey:$cat:$p" }
        for (category in categories) {
            val token = if (page <= 1) null else continueTokens[tokenKey(category, page)]
            if (page > 1 && token == null) continue
            val cmContinue = token?.let { "&cmcontinue=${enc(it)}" }.orEmpty()
            val categoryUrl = "$baseUrl/w/api.php?action=query&list=categorymembers&cmtitle=${enc(category)}&cmnamespace=0&cmlimit=30$cmContinue&format=json"
            val root = json.parseToJsonElement(apiGetText(categoryUrl)) as? JsonObject ?: continue
            val query = root["query"] as? JsonObject
            val members = (query?.get("categorymembers") as? JsonArray).orEmpty().mapNotNull {
                (it as? JsonObject)?.str("title")?.let { t -> item(t, null) }
            }
            if (members.isNotEmpty()) {
                val next = (root["continue"] as? JsonObject)?.str("cmcontinue")
                if (next != null) {
                    if (continueTokens.size > 128) continueTokens.clear()
                    continueTokens[tokenKey(category, page + 1)] = next
                } else {
                    continueTokens.remove(tokenKey(category, page + 1))
                }
                return ItemsPage(members, next != null)
            }
        }
        if (page > 1) return ItemsPage(emptyList(), false)
        // Fallback for wikis without the featured category: browse alphabetical namespace-0 works rather than random pages.
        val allPages = json.parseToJsonElement(
            apiGetText("$baseUrl/w/api.php?action=query&list=allpages&apnamespace=0&apfilterredir=nonredirects&aplimit=30&format=json"),
        ) as? JsonObject ?: return ItemsPage(emptyList(), false)
        val pages = ((allPages["query"] as? JsonObject)?.get("allpages") as? JsonArray).orEmpty().mapNotNull {
            (it as? JsonObject)?.str("title")?.let { t -> item(t, null) }
        }
        return ItemsPage(pages, false)
    }

    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return getPopular(page)
        val offset = ((page - 1).coerceAtLeast(0)) * 30
        val root = json.parseToJsonElement(
            apiGetText("$baseUrl/w/api.php?action=query&list=search&srsearch=${enc(trimmed)}&srnamespace=0&srlimit=30&sroffset=$offset&format=json"),
        ) as? JsonObject ?: return ItemsPage(emptyList(), false)
        val q = root["query"] as? JsonObject ?: return ItemsPage(emptyList(), false)
        val list = (q["search"] as? JsonArray).orEmpty().mapNotNull {
            val o = it as? JsonObject ?: return@mapNotNull null
            o.str("title")?.let { t -> item(t, o.str("snippet")) }
        }
        val total = (q["searchinfo"] as? JsonObject)?.get("totalhits")?.let { (it as? JsonPrimitive)?.intOrNull } ?: 0
        return ItemsPage(list, list.isNotEmpty() && offset + 30 < total)
    }

    companion object {
        const val WIKISOURCE_USER_AGENT = "Yomu/3.0 (Android; https://github.com/adxptived/yomu)"
    }
}
