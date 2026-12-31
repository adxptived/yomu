package app.yomu.data.catalog

import app.yomu.source.boundedText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Serializable
data class BookOnlineInfo(
    val provider: String,
    val title: String,
    val authors: List<String> = emptyList(),
    val year: Int? = null,
    val pages: Int? = null,
    val publisher: String? = null,
    val rating: Float? = null,
    val ratingsCount: Int? = null,
    val subjects: List<String> = emptyList(),
    val description: String? = null,
    val coverUrl: String? = null,
    val infoUrl: String? = null,
    val language: String? = null,
    val isbn: String? = null,
    val series: String? = null,
)

/**
 * Multi-source online metadata aggregator for books:
 * - Parallel fan-out across Google Books, Apple Books (iTunes Search API), Open Library, and FantLab (for Cyrillic/RU).
 * - Relevance scoring guardrails to prevent mismatched books.
 * - Smart field merging with a short grace window so fast providers enrich each other without waiting on slow stragglers.
 * - Persistent disk-backed LRU cache (30-day TTL) + synchronous [peek] for frame-0 UI hydration.
 */
class BookInfoLookup(
    private val client: () -> OkHttpClient,
    private val cacheFile: File? = null,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    @Serializable
    private data class DiskCacheRecord(
        val key: String,
        val info: BookOnlineInfo?,
        val atMs: Long,
    )

    private data class CacheEntry(val info: BookOnlineInfo?, val atMs: Long)

    private val cache = object : LinkedHashMap<String, CacheEntry>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<BookOnlineInfo?>>()
    private val dedupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val diskWriteLock = Any()

    @Volatile
    private var diskLoaded = cacheFile == null

    init {
        if (cacheFile != null) {
            dedupScope.launch { ensureDiskLoaded() }
        }
    }

    private fun ensureDiskLoaded() {
        if (diskLoaded) return
        val file = cacheFile ?: run { diskLoaded = true; return }
        synchronized(diskWriteLock) {
            if (diskLoaded) return
            runCatching {
                if (file.isFile && file.length() in 2L..MAX_DISK_CACHE_BYTES) {
                    val records = json.decodeFromString(ListSerializer(DiskCacheRecord.serializer()), file.readText())
                    val now = System.currentTimeMillis()
                    synchronized(cache) {
                        for (r in records.asReversed()) {
                            val ttl = if (r.info != null) HIT_CACHE_TTL_MS else MISS_CACHE_TTL_MS
                            if (now - r.atMs <= ttl && !cache.containsKey(r.key)) {
                                cache[r.key] = CacheEntry(r.info, r.atMs)
                            }
                        }
                    }
                }
            }
            diskLoaded = true
        }
    }

    private fun persistCacheAsync() {
        val file = cacheFile ?: return
        dedupScope.launch {
            synchronized(diskWriteLock) {
                val snapshot = synchronized(cache) {
                    cache.entries.map { (k, v) -> DiskCacheRecord(k, v.info, v.atMs) }
                }
                runCatching {
                    val records = snapshot.asReversed().asSequence().map { json.encodeToString(DiskCacheRecord.serializer(), it).encodeToByteArray() }
                    app.yomu.data.importing.publishFile(file) { tmp ->
                        tmp.outputStream().buffered().use { out ->
                            out.write('['.code)
                            var used = 2L
                            for (record in records) {
                                val separator = if (used > 2) 1 else 0
                                if (used + separator + record.size > MAX_DISK_CACHE_BYTES) continue
                                if (separator != 0) out.write(','.code)
                                out.write(record)
                                used += separator + record.size
                            }
                            out.write(']'.code)
                        }
                    }
                }
            }
        }
    }

    private fun cacheKey(title: String, author: String?): String =
        "${normalizeBookTitle(title).lowercase()}|${normalizeAuthor(author)?.lowercase().orEmpty()}"

    /** Synchronous cache peek for instant frame-0 UI hydration without layout shift. */
    fun peek(title: String, author: String? = null): BookOnlineInfo? {
        val cleanTitle = normalizeBookTitle(title)
        if (cleanTitle.isEmpty()) return null
        val key = cacheKey(title, author)
        val now = System.currentTimeMillis()
        return synchronized(cache) {
            cache[key]?.takeIf { entry ->
                val ttl = if (entry.info != null) HIT_CACHE_TTL_MS else MISS_CACHE_TTL_MS
                now - entry.atMs <= ttl
            }?.info
        }
    }

    suspend fun lookup(title: String, author: String? = null, forceRefresh: Boolean = false): BookOnlineInfo? =
        withContext(Dispatchers.IO) {
            ensureDiskLoaded()
            val cleanTitle = normalizeBookTitle(title)
            if (cleanTitle.isEmpty()) return@withContext null
            val cleanAuthor = normalizeAuthor(author)
            val key = cacheKey(title, author)
            val now = System.currentTimeMillis()
            if (!forceRefresh) {
                synchronized(cache) {
                    cache[key]?.let { entry ->
                        val ttl = if (entry.info != null) HIT_CACHE_TTL_MS else MISS_CACHE_TTL_MS
                        if (now - entry.atMs <= ttl) return@withContext entry.info
                    }
                }
                inFlight[key]?.let { return@withContext it.await() }
            }
            val deferred = CompletableDeferred<BookOnlineInfo?>()
            if (!forceRefresh) {
                inFlight.putIfAbsent(key, deferred)?.let { return@withContext it.await() }
            } else {
                inFlight[key] = deferred
            }
            dedupScope.launch {
                try {
                    val found = fetchMerged(cleanTitle, cleanAuthor, PROVIDER_TIMEOUT_MS)
                        ?: if (cleanAuthor != null) {
                            fetchMerged(cleanTitle, null, FALLBACK_TIMEOUT_MS)
                        } else {
                            null
                        }
                    val current = synchronized(cache) {
                        if (inFlight[key] !== deferred) false else {
                            cache[key] = CacheEntry(found, System.currentTimeMillis())
                            true
                        }
                    }
                    if (current) persistCacheAsync()
                    deferred.complete(found)
                } catch (t: Throwable) {
                    deferred.completeExceptionally(t)
                } finally {
                    inFlight.remove(key, deferred)
                }
            }
            deferred.await()
        }

    /**
     * Queries all applicable providers in parallel, waits a short grace window after the first match
     * so sibling providers can enrich missing fields (rating, description, high-res cover, series),
     * then cancels slow stragglers and merges the best fields.
     */
    private suspend fun fetchMerged(title: String, author: String?, timeoutMs: Long): BookOnlineInfo? =
        coroutineScope {
            val isCyrillic = containsCyrillic(title) || (author != null && containsCyrillic(author))
            val tasks = mutableListOf<Deferred<ScoredInfo?>>()
            tasks += async { withTimeoutOrNull(timeoutMs) { safeLookup { lookupGoogleBooks(title, author) } } }
            tasks += async { withTimeoutOrNull(timeoutMs) { safeLookup { lookupAppleBooks(title, author, isCyrillic) } } }
            tasks += async { withTimeoutOrNull(timeoutMs) { safeLookup { lookupOpenLibrary(title, author) } } }
            if (isCyrillic) {
                tasks += async { withTimeoutOrNull(timeoutMs) { safeLookup { lookupFantLab(title, author) } } }
            }

            val pending = tasks.toMutableList()
            val collected = mutableListOf<ScoredInfo>()
            var graceDeadlineMs: Long? = null

            try {
                while (pending.isNotEmpty()) {
                    val remainingGrace = graceDeadlineMs?.let { (it - System.currentTimeMillis()).coerceAtLeast(0L) }
                    if (remainingGrace != null && remainingGrace <= 0L) break

                    val finished: Deferred<ScoredInfo?>? = if (remainingGrace != null) {
                        withTimeoutOrNull(remainingGrace) {
                            select<Deferred<ScoredInfo?>> {
                                pending.forEach { d -> d.onAwait { d } }
                            }
                        }
                    } else {
                        select<Deferred<ScoredInfo?>> {
                            pending.forEach { d -> d.onAwait { d } }
                        }
                    }

                    if (finished == null) break // grace window elapsed
                    pending.remove(finished)
                    val res = runCatching { finished.await() }.getOrNull()
                    if (res != null) {
                        collected += res
                        if (graceDeadlineMs == null) {
                            // First match arrived: give siblings a brief window to enrich missing fields
                            graceDeadlineMs = System.currentTimeMillis() + MERGE_GRACE_MS
                        }
                        // If we already have description + rating + cover + pages, no need to wait further
                        val hasRich = collected.any { !it.info.description.isNullOrBlank() } &&
                            collected.any { it.info.rating != null } &&
                            collected.any { !it.info.coverUrl.isNullOrBlank() } &&
                            collected.any { it.info.pages != null }
                        if (hasRich) break
                    }
                }
            } finally {
                pending.forEach { if (!it.isCompleted) it.cancel() }
            }

            mergeScoredInfos(collected)
        }

    internal data class ScoredInfo(
        val info: BookOnlineInfo,
        val score: Float,
        val coverPriority: Int = 1,
    )

    private suspend inline fun safeLookup(block: () -> ScoredInfo?): ScoredInfo? =
        try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }

    private suspend fun fetchJsonBody(req: Request): String? {
        val call = client().newCall(req)
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!cont.isCancelled) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { r ->
                        if (!r.isSuccessful) {
                            cont.resume(null)
                        } else {
                            val body = runCatching { r.body.boundedText() }.getOrNull()
                            cont.resume(body)
                        }
                    }
                }
            })
        }
    }

    private suspend fun lookupGoogleBooks(title: String, author: String?): ScoredInfo? {
        val query = buildString {
            append("intitle:\"").append(title).append('"')
            if (author != null) append(" inauthor:\"").append(author).append('"')
        }
        val url = "https://www.googleapis.com/books/v1/volumes".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("maxResults", "5")
            .build()
        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        val body = fetchJsonBody(req) ?: return null
        val root = json.parseToJsonElement(body) as? JsonObject ?: return null
        val items = root["items"] as? JsonArray ?: return null

        var best: ScoredInfo? = null
        for (el in items) {
            val vol = (el as? JsonObject)?.get("volumeInfo") as? JsonObject ?: continue
            val foundTitle = vol.str("title") ?: continue
            val authors = (vol["authors"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
            val score = scoreCandidate(title, author, foundTitle, authors)
            if (score < MIN_MATCH_SCORE) continue

            val year = vol.str("publishedDate")?.take(4)?.toIntOrNull()?.takeIf { it in 1000..2100 }
            val pages = (vol["pageCount"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
            val publisher = vol.str("publisher")
            val rating = (vol["averageRating"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it in 0.5f..5f }
            val ratingsCount = (vol["ratingsCount"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
            val subjects = (vol["categories"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty().take(8)
            val desc = cleanHtml(vol.str("description"))
            val cover = (vol["imageLinks"] as? JsonObject)?.let { it.str("thumbnail") ?: it.str("smallThumbnail") }
                ?.replace("http://", "https://")
            val infoUrl = vol.str("infoLink") ?: vol.str("canonicalVolumeLink")
            val language = vol.str("language")
            val isbn = (vol["industryIdentifiers"] as? JsonArray)
                ?.mapNotNull { it as? JsonObject }
                ?.sortedByDescending { it.str("type") == "ISBN_13" }
                ?.firstNotNullOfOrNull { it.str("identifier") }

            val candidate = ScoredInfo(
                info = BookOnlineInfo(
                    provider = "Google Books",
                    title = foundTitle,
                    authors = authors,
                    year = year,
                    pages = pages,
                    publisher = publisher,
                    rating = rating,
                    ratingsCount = ratingsCount,
                    subjects = subjects,
                    description = desc,
                    coverUrl = cover,
                    infoUrl = infoUrl,
                    language = language,
                    isbn = isbn,
                ),
                score = score + (if (desc != null) 0.05f else 0f),
                coverPriority = 1,
            )
            if (best == null || candidate.score > best.score) best = candidate
        }
        return best
    }

    private suspend fun lookupAppleBooks(title: String, author: String?, preferRu: Boolean): ScoredInfo? {
        val term = if (author != null) "$title $author" else title
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("media", "ebook")
            .addQueryParameter("limit", "5")
            .addQueryParameter("country", if (preferRu) "ru" else "us")
            .addQueryParameter("term", term)
            .build()
        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        val body = fetchJsonBody(req) ?: return null
        val root = json.parseToJsonElement(body) as? JsonObject ?: return null
        val results = root["results"] as? JsonArray ?: return null

        var best: ScoredInfo? = null
        for (el in results) {
            val item = el as? JsonObject ?: continue
            val foundTitle = item.str("trackName") ?: item.str("trackCensoredName") ?: continue
            val artist = item.str("artistName")
            val authors = artist?.split(',', '&')?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
            val score = scoreCandidate(title, author, foundTitle, authors)
            if (score < MIN_MATCH_SCORE) continue

            val year = item.str("releaseDate")?.take(4)?.toIntOrNull()?.takeIf { it in 1000..2100 }
            val rating = (item["averageUserRating"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it in 0.5f..5f }
            val ratingsCount = (item["userRatingCount"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
            val subjects = (item["genres"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                ?.filterNot { it.equals("Books", ignoreCase = true) || it.equals("Книги", ignoreCase = true) }
                .orEmpty()
                .take(8)
            val desc = cleanHtml(item.str("description"))
            val cover = (item.str("artworkUrl100") ?: item.str("artworkUrl60"))
                ?.replace("100x100bb", "600x600bb")
                ?.replace("60x60bb", "600x600bb")
            val infoUrl = item.str("trackViewUrl")

            val candidate = ScoredInfo(
                info = BookOnlineInfo(
                    provider = "Apple Books",
                    title = foundTitle,
                    authors = authors,
                    year = year,
                    rating = rating,
                    ratingsCount = ratingsCount,
                    subjects = subjects,
                    description = desc,
                    coverUrl = cover,
                    infoUrl = infoUrl,
                    language = if (preferRu) "ru" else null,
                ),
                score = score + (if (rating != null) 0.05f else 0f),
                coverPriority = 3, // High-res 600x600 Apple CDN covers
            )
            if (best == null || candidate.score > best.score) best = candidate
        }
        return best
    }

    private suspend fun lookupOpenLibrary(title: String, author: String?): ScoredInfo? {
        val url = "https://openlibrary.org/search.json".toHttpUrl().newBuilder()
            .addQueryParameter("title", title)
            .apply { if (author != null) addQueryParameter("author", author) }
            .addQueryParameter("limit", "5")
            .addQueryParameter("fields", "key,title,author_name,first_publish_year,number_of_pages_median,publisher,ratings_average,ratings_count,subject,cover_i,language,isbn")
            .build()
        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        val body = fetchJsonBody(req) ?: return null
        val root = json.parseToJsonElement(body) as? JsonObject ?: return null
        val docs = root["docs"] as? JsonArray ?: return null

        var best: ScoredInfo? = null
        for (el in docs) {
            val doc = el as? JsonObject ?: continue
            val foundTitle = doc.str("title") ?: continue
            val authors = (doc["author_name"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
            val score = scoreCandidate(title, author, foundTitle, authors)
            if (score < MIN_MATCH_SCORE) continue

            val year = (doc["first_publish_year"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1000..2100 }
            val pages = (doc["number_of_pages_median"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
            val publisher = ((doc["publisher"] as? JsonArray)?.firstOrNull() as? JsonPrimitive)?.contentOrNull
            val rating = (doc["ratings_average"] as? JsonPrimitive)?.doubleOrNull?.toFloat()?.takeIf { it in 0.5f..5f }
            val ratingsCount = (doc["ratings_count"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
            val subjects = (doc["subject"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty().take(8)
            val coverId = (doc["cover_i"] as? JsonPrimitive)?.intOrNull
            val coverUrl = coverId?.let { "https://covers.openlibrary.org/b/id/$it-L.jpg" }
            val key = doc.str("key")
            val infoUrl = key?.let { "https://openlibrary.org$it" }
            val language = ((doc["language"] as? JsonArray)?.firstOrNull() as? JsonPrimitive)?.contentOrNull
            val isbn = ((doc["isbn"] as? JsonArray)?.firstOrNull() as? JsonPrimitive)?.contentOrNull

            val candidate = ScoredInfo(
                info = BookOnlineInfo(
                    provider = "Open Library",
                    title = foundTitle,
                    authors = authors,
                    year = year,
                    pages = pages,
                    publisher = publisher,
                    rating = rating,
                    ratingsCount = ratingsCount,
                    subjects = subjects,
                    description = null,
                    coverUrl = coverUrl,
                    infoUrl = infoUrl,
                    language = language,
                    isbn = isbn,
                ),
                score = score,
                coverPriority = 2,
            )
            if (best == null || candidate.score > best.score) best = candidate
        }
        return best
    }

    private suspend fun lookupFantLab(title: String, author: String?): ScoredInfo? {
        val q = if (author != null) "$title $author" else title
        val url = "https://api.fantlab.ru/search-works.json".toHttpUrl().newBuilder()
            .addQueryParameter("q", q)
            .build()
        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        val body = fetchJsonBody(req) ?: return null
        val root = json.parseToJsonElement(body) as? JsonObject ?: return null
        val matches = root["matches"] as? JsonArray ?: return null

        var bestMatch: Pair<JsonObject, Float>? = null
        for (el in matches.take(6)) {
            val m = el as? JsonObject ?: continue
            val rusName = m.str("rusname")
            val origName = m.str("name")
            val candidates = listOfNotNull(rusName, origName)
            if (candidates.isEmpty()) continue
            val authors = listOfNotNull(m.str("all_autor_rusname"), m.str("all_autor_name"))
                .flatMap { it.split(',') }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            val score = candidates.maxOf { scoreCandidate(title, author, it, authors) }
            if (score < MIN_MATCH_SCORE) continue
            if (bestMatch == null || score > bestMatch.second) bestMatch = m to score
        }

        val (m, score) = bestMatch ?: return null
        val workId = (m["work_id"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
        val displayTitle = m.str("rusname") ?: m.str("name") ?: return null
        val authors = (m.str("all_autor_rusname") ?: m.str("all_autor_name"))
            ?.split(',')?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
        val year = (m["year"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1000..2100 }
        // FantLab uses a 10-point scale; convert to 5-star scale for uniform display
        val rating10 = (m["rating"] as? JsonPrimitive)?.doubleOrNull
            ?: (m["midmark"] as? JsonPrimitive)?.doubleOrNull
        val rating5 = rating10?.takeIf { it in 1.0..10.0 }?.let { (it / 2.0).toFloat() }
        val ratingsCount = (m["markcount"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
        val picId = (m["pic_edition_id"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
            ?: (m["pic_edition_id_auto"] as? JsonPrimitive)?.intOrNull?.takeIf { it > 0 }
        val coverUrl = picId?.let { "https://fantlab.ru/images/editions/big/$it" }
        val infoUrl = workId?.let { "https://fantlab.ru/work$it" }

        // Fetch work details (fast ~150ms JSON) to get annotation and cycle/series name
        var description: String? = null
        var series: String? = null
        if (workId != null) {
            runCatching {
                val detailReq = Request.Builder()
                    .url("https://api.fantlab.ru/work/$workId")
                    .header("Accept", "application/json")
                    .build()
                val detailBody = fetchJsonBody(detailReq)
                if (detailBody != null) {
                    val detailObj = json.parseToJsonElement(detailBody) as? JsonObject
                    description = cleanHtml(detailObj?.str("work_description"))
                    val parents = detailObj?.get("parents") as? JsonObject
                    val cycles = (parents?.get("cycles") as? JsonArray)?.firstOrNull() as? JsonArray
                    val firstCycle = cycles?.firstOrNull() as? JsonObject
                    series = firstCycle?.str("work_name") ?: firstCycle?.str("work_orig_name")
                }
            }
        }

        return ScoredInfo(
            info = BookOnlineInfo(
                provider = "FantLab",
                title = displayTitle,
                authors = authors,
                year = year,
                rating = rating5,
                ratingsCount = ratingsCount,
                subjects = listOfNotNull(m.str("name_show_im")?.replaceFirstChar { it.uppercase() }),
                description = description,
                coverUrl = coverUrl,
                infoUrl = infoUrl,
                language = "ru",
                series = series,
            ),
            score = score + (if (ratingsCount != null && ratingsCount >= 50) 0.08f else 0f),
            coverPriority = 2,
        )
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    internal companion object {
        const val MAX_CACHE_ENTRIES = 250
        const val MAX_DISK_CACHE_BYTES = 1_500_000L
        const val HIT_CACHE_TTL_MS = 30L * 24 * 60 * 60_000L // 30 days
        const val MISS_CACHE_TTL_MS = 6L * 60 * 60_000L // 6 hours
        const val PROVIDER_TIMEOUT_MS = 4_000L
        const val FALLBACK_TIMEOUT_MS = 3_200L
        const val MERGE_GRACE_MS = 750L
        const val MIN_MATCH_SCORE = 0.50f

        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val NON_WORD_REGEX = Regex("[^\\p{L}\\p{Nd}]+")
        private val CYRILLIC_REGEX = Regex("[\\p{IsCyrillic}]")

        fun containsCyrillic(text: String): Boolean = CYRILLIC_REGEX.containsMatchIn(text)

        fun normalizeBookTitle(raw: String): String = raw
            .substringBefore(" : \$b")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .take(120)

        fun normalizeAuthor(raw: String?): String? {
            val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
            // Convert "Tolstoy, Leo, graf" -> "Leo Tolstoy"
            val parts = trimmed.split(',').map { it.trim() }.filter { it.isNotBlank() }
            return if (parts.size >= 2) "${parts[1]} ${parts[0]}".trim() else trimmed
        }

        fun cleanHtml(raw: String?): String? = raw
            ?.replace("<br>", "\n", ignoreCase = true)
            ?.replace("<br/>", "\n", ignoreCase = true)
            ?.replace("<br />", "\n", ignoreCase = true)
            ?.replace("</p>", "\n", ignoreCase = true)
            ?.replace(HTML_TAG_REGEX, "")
            ?.replace("&nbsp;", " ")
            ?.replace("&amp;", "&")
            ?.replace("&quot;", "\"")
            ?.replace("&laquo;", "«")
            ?.replace("&raquo;", "»")
            ?.replace("&mdash;", "—")
            ?.replace("&#39;", "'")
            ?.replace(Regex("\n{3,}"), "\n\n")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        private fun tokenize(text: String): Set<String> = text
            .lowercase()
            .replace('ё', 'е')
            .split(NON_WORD_REGEX)
            .filter { it.length >= 2 }
            .toSet()

        /**
         * Scores how well a provider candidate matches the requested book title and optional author.
         * Returns a score in [0f, 1.5f]; values below [MIN_MATCH_SCORE] are rejected as mismatches.
         */
        fun scoreCandidate(
            queryTitle: String,
            queryAuthor: String?,
            candidateTitle: String,
            candidateAuthors: List<String>,
        ): Float {
            val qNorm = queryTitle.lowercase().replace('ё', 'е').trim()
            val cNorm = candidateTitle.lowercase().replace('ё', 'е').substringBefore(':').trim()
            val qTokens = tokenize(qNorm)
            val cTokens = tokenize(cNorm)
            if (qTokens.isEmpty() || cTokens.isEmpty()) {
                return if (qNorm == cNorm && qNorm.isNotEmpty()) 1.0f else 0f
            }

            val titleScore = when {
                qNorm == cNorm -> 1.0f
                cNorm.contains(qNorm) || qNorm.contains(cNorm) -> 0.82f
                else -> {
                    val inter = qTokens.intersect(cTokens).size.toFloat()
                    val containment = inter / qTokens.size.coerceAtLeast(1)
                    val jaccard = inter / (qTokens.size + cTokens.size - inter).coerceAtLeast(1f)
                    (containment * 0.65f + jaccard * 0.35f)
                }
            }
            if (titleScore < 0.45f) return 0f

            var total = titleScore
            if (!queryAuthor.isNullOrBlank()) {
                val qAuthorTokens = tokenize(queryAuthor)
                val cAuthorTokens = candidateAuthors.flatMap { tokenize(it) }.toSet()
                if (qAuthorTokens.isNotEmpty() && cAuthorTokens.isNotEmpty()) {
                    val authorMatch = qAuthorTokens.intersect(cAuthorTokens).isNotEmpty()
                    total += if (authorMatch) 0.35f else -0.25f
                }
            }
            return total.coerceAtLeast(0f)
        }

        /** Merges verified results from multiple providers into one rich [BookOnlineInfo]. */
        fun mergeScoredInfos(items: List<ScoredInfo>): BookOnlineInfo? {
            if (items.isEmpty()) return null
            val ranked = items.sortedByDescending { it.score }
            val primary = ranked.first().info
            if (ranked.size == 1) return primary

            val bestDesc = ranked
                .mapNotNull { it.info.description?.takeIf { d -> d.length >= 20 } }
                .maxByOrNull { it.length }
                ?: ranked.firstNotNullOfOrNull { it.info.description }

            val bestRated = ranked
                .filter { it.info.rating != null }
                .maxWithOrNull(compareBy<ScoredInfo> { it.info.ratingsCount ?: 0 }.thenBy { it.score })
                ?.info

            val bestCover = ranked
                .filter { !it.info.coverUrl.isNullOrBlank() }
                .maxWithOrNull(compareBy<ScoredInfo> { it.coverPriority }.thenBy { it.score })
                ?.info?.coverUrl

            val earliestYear = ranked.mapNotNull { it.info.year }.minOrNull()
            val bestPages = ranked.firstNotNullOfOrNull { it.info.pages }
            val bestPublisher = ranked.firstNotNullOfOrNull { it.info.publisher }
            val bestLanguage = ranked.firstNotNullOfOrNull { it.info.language }
            val bestIsbn = ranked.firstNotNullOfOrNull { it.info.isbn }
            val bestSeries = ranked.firstNotNullOfOrNull { it.info.series }
            val bestAuthors = ranked.firstOrNull { it.info.authors.isNotEmpty() }?.info?.authors.orEmpty()

            val mergedSubjects = linkedSetOf<String>()
            for (item in ranked) {
                for (s in item.info.subjects) {
                    val clean = s.trim()
                    if (clean.isNotEmpty() && mergedSubjects.none { it.equals(clean, ignoreCase = true) }) {
                        mergedSubjects += clean
                    }
                    if (mergedSubjects.size >= 6) break
                }
                if (mergedSubjects.size >= 6) break
            }

            val providersLabel = ranked
                .map { it.info.provider }
                .distinct()
                .take(2)
                .joinToString(" · ")

            return BookOnlineInfo(
                provider = providersLabel,
                title = primary.title,
                authors = bestAuthors,
                year = earliestYear,
                pages = bestPages,
                publisher = bestPublisher,
                rating = bestRated?.rating,
                ratingsCount = bestRated?.ratingsCount,
                subjects = mergedSubjects.toList(),
                description = bestDesc,
                coverUrl = bestCover,
                infoUrl = primary.infoUrl ?: ranked.firstNotNullOfOrNull { it.info.infoUrl },
                language = bestLanguage,
                isbn = bestIsbn,
                series = bestSeries,
            )
        }
    }
}
