package app.yomu.sources.opds

import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.HttpSource
import app.yomu.source.HttpStatusException
import app.yomu.source.ItemsPage
import app.yomu.source.MIME_AUDIO_FEED
import app.yomu.source.SBookLink
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.Status
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.atomic.AtomicReference
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URLEncoder

/**
 * LibriVox public-domain audiobooks (JSON API). Each book offers "Listen online" (its chapter feed, streamed by the
 * player) and the MP3 ZIP from the Internet Archive (downloaded and unpacked into the library).
 */
class LibriVoxSource(private val api: String = "https://librivox.org") : HttpSource() {
    override val name = "LibriVox"
    override val lang = "all"
    override val baseUrl = api
    override val content = SourceContent.AUDIO
    override val supportsLatest = true

    override fun getFilterList(): FilterList = FilterList(
        Filter.Select(
            name = "Language",
            values = LANGUAGE_LABELS,
            keys = LANGUAGE_KEYS,
        ),
        Filter.Select(
            name = "Genre",
            values = GENRE_LABELS,
            keys = GENRE_KEYS,
        ),
    )

    private fun selectedLanguage(filters: FilterList): String? {
        val select = filters.filterIsInstance<Filter.Select>().firstOrNull() ?: return null
        return select.keys.getOrNull(select.state)?.takeIf { it.isNotBlank() }
    }

    private fun selectedGenre(filters: FilterList): String? {
        val select = filters.filterIsInstance<Filter.Select>().getOrNull(1) ?: return null
        return select.keys.getOrNull(select.state)?.takeIf { it.isNotBlank() }
    }

    private fun feed(params: String, page: Int) =
        "$api/api/feed/audiobooks/?format=json&coverart=1&limit=$PAGE&offset=${(page - 1).coerceAtLeast(0) * PAGE}&$params"

    private suspend fun list(url: String): ItemsPage {
        val items = try {
            parse(getJsonText(url))
        } catch (e: HttpStatusException) {
            if (e.code == 404) emptyList() else throw e
        }
        return ItemsPage(items, items.size >= PAGE)
    }

    override suspend fun getPopular(page: Int) = list(feed("", page))
    override suspend fun getLatest(page: Int) = list(feed("sort_field=id&sort_order=desc", page))

    /** The API matches title prefixes ("^") and exact author surnames; supports optional language & genre filters. */
    override suspend fun search(query: String, filters: FilterList, page: Int): ItemsPage = coroutineScope {
        val q = query.trim()
        val langFilter = selectedLanguage(filters)
        val genreFilter = selectedGenre(filters)
        if (q.isEmpty()) {
            val parts = listOfNotNull(
                langFilter?.let { "language=${enc(it)}" },
                genreFilter?.let { "genre=${enc(it)}" },
            )
            if (parts.isNotEmpty()) return@coroutineScope list(feed(parts.joinToString("&"), page))
            return@coroutineScope getPopular(page)
        }
        val failure = AtomicReference<Exception?>(null)
        suspend fun lookup(params: String): List<SItem> = try {
            parse(getJsonText(feed(params, page)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpStatusException) {
            // LibriVox returns HTTP 404 with {"error":"audiobooks could not be found"} for empty searches.
            if (e.code == 404) emptyList() else {
                failure.compareAndSet(null, e)
                emptyList()
            }
        } catch (e: Exception) {
            failure.compareAndSet(null, e)
            emptyList()
        }
        val titleDef = async { lookup("title=${enc("^$q")}") }
        val surname = q.split(' ').last()
        val authorDef = async { lookup("author=${enc(surname)}") }
        val byTitle = titleDef.await()
        val byAuthor = authorDef.await()
        val merged = (byTitle + byAuthor).distinctBy { it.url }
        val items = merged.filter { item ->
            val langOk = langFilter == null || item.language.equals(langFilter, ignoreCase = true)
            val genreOk = genreFilter == null || item.genres.any { it.contains(genreFilter, ignoreCase = true) }
            langOk && genreOk
        }
        if (merged.isEmpty()) failure.get()?.let { throw it }
        ItemsPage(items, byTitle.size >= PAGE || byAuthor.size >= PAGE)
    }

    override suspend fun getDetails(item: SItem): SItem {
        if (item.links.isNotEmpty()) return item
        val id = extractId(item) ?: return item
        return parse(getJsonText("$api/api/feed/audiobooks/?format=json&coverart=1&id=$id")).firstOrNull() ?: item
    }

    override suspend fun getDownloadLinks(book: SItem): List<SBookLink> {
        if (book.links.isNotEmpty()) return book.links
        decodeMemo(book.memo)?.links?.takeIf { it.isNotEmpty() }?.let { return it }
        val id = extractId(book) ?: return emptyList()
        val fetched = runCatching { getDetails(book).links }.getOrNull().orEmpty()
        if (fetched.isNotEmpty()) return fetched
        return listOf(SBookLink("${api.trimEnd('/')}/rss/$id", MIME_AUDIO_FEED))
    }

    private fun extractId(item: SItem): String? {
        decodeMemo(item.memo)?.id?.takeIf { it.isNotBlank() }?.let { return it }
        item.memo?.let { Regex(""""id"\s*:\s*"?(\d+)""").find(it)?.groupValues?.get(1) }?.let { return it }
        return Regex("""[?&]p=(\d+)""").find(item.url)?.groupValues?.get(1)
    }

    @Serializable
    private data class LibriVoxMemo(val id: String, val links: List<SBookLink> = emptyList())

    companion object {
        private const val PAGE = 30
        private val LANGUAGE_LABELS = listOf("All", "Russian", "English", "German", "French", "Spanish", "Italian")
        private val LANGUAGE_KEYS = listOf("", "Russian", "English", "German", "French", "Spanish", "Italian")
        private val GENRE_LABELS = listOf(
            "All", "Action & Adventure", "Fantasy", "Science Fiction", "Detective & Mystery",
            "Horror & Supernatural", "Romance", "Historical Fiction", "Humor", "Drama",
            "Children's Fiction", "Biography", "Philosophy", "Poetry",
        )
        private val GENRE_KEYS = listOf(
            "", "Action & Adventure Fiction", "Fantasy Fiction", "Science Fiction", "Detective Fiction",
            "Horror & Supernatural Fiction", "Romance", "Historical Fiction", "Humorous Fiction", "Dramatic Readings",
            "Children's Fiction", "Biography & Autobiography", "Philosophy", "Poetry",
        )
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        private val TAGS = Regex("<[^>]+>")

        private fun decodeMemo(memo: String?): LibriVoxMemo? =
            memo?.let { runCatching { app.yomu.source.SourceNetwork.json.decodeFromString(LibriVoxMemo.serializer(), it) }.getOrNull() }

        /** Books of an API answer; `{"error": …}` (nothing found) is an empty list. */
        internal fun parse(text: String): List<SItem> {
            val root = app.yomu.source.SourceNetwork.json.parseToJsonElement(text) as? JsonObject ?: return emptyList()
            val books = root["books"] as? JsonArray ?: return emptyList()
            return books.mapNotNull { (it as? JsonObject)?.let(::item) }
        }

        private fun item(o: JsonObject): SItem? {
            val id = o.str("id") ?: return null
            val title = o.str("title") ?: return null
            val page = o.str("url_librivox") ?: "https://librivox.org/?p=$id"
            val authors = (o["authors"] as? JsonArray).orEmpty().mapNotNull { a ->
                val ao = a as? JsonObject ?: return@mapNotNull null
                listOfNotNull(ao.str("first_name"), ao.str("last_name")).joinToString(" ").trim().ifBlank { null }
            }
            val links = listOfNotNull(
                o.str("url_rss")?.let { SBookLink(it, MIME_AUDIO_FEED) },
                o.str("url_zip_file")?.let { SBookLink(it.replace(" ", "%20"), "application/zip", "MP3 (ZIP)") },
            )
            val time = o.str("totaltime")
            return SItem(
                url = page,
                title = title,
                author = authors.joinToString("; ").ifBlank { null },
                description = listOfNotNull(
                    o.str("description")?.replace(TAGS, "")?.trim(),
                    time?.let { "⏱ $it" },
                ).joinToString("\n\n").ifBlank { null },
                genres = (o["genres"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("name") },
                status = Status.COMPLETED,
                thumbnailUrl = o.str("coverart_thumbnail") ?: o.str("coverart_jpg"),
                type = SourceContent.AUDIO,
                language = o.str("language"),
                links = links,
                initialized = true,
                memo = app.yomu.source.SourceNetwork.json.encodeToString(LibriVoxMemo.serializer(), LibriVoxMemo(id, links)),
            )
        }

        private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    }
}
