package app.yomu.data.source.audiobookshelf

import app.yomu.data.importing.readBounded
import app.yomu.source.HttpStatusException
import app.yomu.source.awaitUse
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class AbsLoginResult(
    val token: String,
    val username: String,
    val serverName: String? = null,
    val refreshToken: String? = null,
)

data class AbsLibrary(
    val id: String,
    val name: String,
    val mediaType: String,
)

data class AbsLibraryItem(
    val id: String,
    val libraryId: String,
    val title: String,
    val author: String? = null,
    val narrator: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val durationSec: Double = 0.0,
    val language: String? = null,
    val mediaType: String = "book",
)

data class AbsItemsPage(
    val items: List<AbsLibraryItem>,
    val total: Int,
    val hasNext: Boolean,
)

data class AbsAudioFile(
    val ino: String,
    val filename: String,
    val durationSec: Double,
    val mimeType: String,
    val sizeBytes: Long,
)

data class AbsChapter(
    val title: String,
    val startSec: Double,
    val endSec: Double,
)

data class AbsItemDetails(
    val item: AbsLibraryItem,
    val audioFiles: List<AbsAudioFile>,
    val chapters: List<AbsChapter>,
    val ebookIno: String? = null,
    val ebookMime: String? = null,
)

data class AbsMediaProgress(
    val itemId: String,
    val currentTimeSec: Double,
    val durationSec: Double,
    val progress: Double,
    val isFinished: Boolean,
    val lastUpdateMs: Long,
)

/**
 * Native Audiobookshelf REST API client (`GET /ping`, `POST /login`, `POST /api/authorize`,
 * `/api/libraries`, `/api/items/{id}`, `/api/me/progress/{id}`).
 *
 * Credentials travel only to the same scheme/host/port as [baseUrl] via `Authorization: Bearer <token>`.
 */
class AudiobookshelfClient(
    serverUrl: String,
    token: String,
    private val client: () -> OkHttpClient,
    refreshToken: String? = null,
    private val onTokensRefreshed: (suspend (accessToken: String, refreshToken: String?) -> Unit)? = null,
) {
    val baseUrl: String = serverUrl.trim().trimEnd('/')

    @Volatile
    private var currentToken: String = token

    @Volatile
    private var currentRefreshToken: String? = refreshToken?.takeIf { it.isNotBlank() }

    private val refreshLock = Mutex()

    private val httpClient: OkHttpClient by lazy {
        client().newBuilder()
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private fun http(): OkHttpClient = httpClient

    private fun request(path: String): Request.Builder {
        val url = "$baseUrl$path"
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
        val tok = currentToken
        if (tok.isNotBlank() && isSameOrigin(baseUrl, url)) {
            builder.header("Authorization", "Bearer $tok")
        }
        return builder
    }

    private suspend fun tryRefreshToken(failedAccessToken: String): Boolean {
        val rt = currentRefreshToken?.takeIf { it.isNotBlank() } ?: return false
        return refreshLock.withLock {
            // Another coroutine already refreshed the token while we waited for the lock.
            if (currentToken != failedAccessToken && currentToken.isNotBlank()) return@withLock true
            val latestRt = currentRefreshToken?.takeIf { it.isNotBlank() } ?: return@withLock false
            val req = Request.Builder()
                .url("$baseUrl/auth/refresh")
                .post("{}".toRequestBody(JSON_MEDIA))
                .header("Accept", "application/json")
                .header("x-refresh-token", latestRt)
                .build()
            runCatching {
                val refreshed = http().newCall(req).awaitUse { resp ->
                    if (!resp.isSuccessful) return@awaitUse null
                    val body = resp.body.byteStream().use { it.readBounded(256 * 1024L).decodeToString() }
                    val parsed = parseAuthPayload(body)
                    if (parsed.token.isBlank()) return@awaitUse null
                    currentToken = parsed.token
                    if (!parsed.refreshToken.isNullOrBlank()) {
                        currentRefreshToken = parsed.refreshToken
                    }
                    currentToken to currentRefreshToken
                }
                if (refreshed != null) {
                    onTokensRefreshed?.invoke(refreshed.first, refreshed.second)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        }
    }

    private suspend fun <T> withAuthRetry(block: suspend () -> Pair<Int, T?>): T {
        val firstToken = currentToken
        val (code, value) = block()
        if (code == 401 && tryRefreshToken(firstToken)) {
            val (retryCode, retryValue) = block()
            if (retryValue != null && retryCode in 200..299) return retryValue
            throw HttpStatusException(retryCode, "Authentication required (HTTP $retryCode)")
        }
        if (value != null && code in 200..299) return value
        val message = if (code == 401 || code == 403) {
            "Authentication required (HTTP $code)"
        } else {
            "Audiobookshelf HTTP $code"
        }
        throw HttpStatusException(code, message)
    }

    private suspend fun getJson(path: String): JsonObject = withAuthRetry {
        http().newCall(request(path).build()).awaitUse { response ->
            if (!response.isSuccessful) {
                response.code to null
            } else {
                val text = response.body.byteStream().use { it.readBounded(MAX_RESPONSE_BYTES).decodeToString() }
                val obj = json.parseToJsonElement(text) as? JsonObject ?: throw IOException("Unexpected JSON response")
                response.code to obj
            }
        }
    }

    suspend fun libraries(): List<AbsLibrary> {
        val root = getJson("/api/libraries")
        return (root["libraries"] as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            AbsLibrary(
                id = id,
                name = o.str("name") ?: id,
                mediaType = o.str("mediaType") ?: "book",
            )
        }
    }

    suspend fun libraryItems(
        libraryId: String,
        page: Int,
        limit: Int = 25,
        sort: String? = null,
        desc: Boolean = false,
    ): AbsItemsPage {
        val zeroBased = (page - 1).coerceAtLeast(0)
        val sortParam = buildString {
            if (!sort.isNullOrBlank()) {
                append("&sort=").append(enc(sort))
                if (desc) append("&desc=1")
            }
        }
        val root = getJson("/api/libraries/${enc(libraryId)}/items?limit=$limit&page=$zeroBased$sortParam")
        val results = (root["results"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::parseLibraryItem) }
        val total = root.int("total") ?: results.size
        return AbsItemsPage(results, total, (zeroBased + 1) * limit < total)
    }

    suspend fun search(libraryId: String, query: String): List<AbsLibraryItem> {
        val root = getJson("/api/libraries/${enc(libraryId)}/search?q=${enc(query.trim())}")
        val books = (root["book"] as? JsonArray).orEmpty().mapNotNull { el ->
            val wrapper = el as? JsonObject ?: return@mapNotNull null
            (wrapper["libraryItem"] as? JsonObject)?.let(::parseLibraryItem)
        }
        val podcasts = (root["podcast"] as? JsonArray).orEmpty().mapNotNull { el ->
            val wrapper = el as? JsonObject ?: return@mapNotNull null
            (wrapper["libraryItem"] as? JsonObject)?.let(::parseLibraryItem)
        }
        return (books + podcasts).distinctBy { it.id }
    }

    suspend fun itemDetails(itemId: String): AbsItemDetails {
        val root = getJson("/api/items/${enc(itemId)}?expanded=1")
        val summary = parseLibraryItem(root) ?: throw IOException("Malformed Audiobookshelf item")
        val media = root["media"] as? JsonObject
        val bookAudioFiles = (media?.get("audioFiles") as? JsonArray).orEmpty().mapNotNull { el ->
            val f = el as? JsonObject ?: return@mapNotNull null
            if (f.bool("exclude") == true) return@mapNotNull null
            val ino = f.str("ino") ?: return@mapNotNull null
            val meta = f["metadata"] as? JsonObject
            AbsAudioFile(
                ino = ino,
                filename = meta?.str("filename") ?: "track-$ino.mp3",
                durationSec = f.dbl("duration") ?: 0.0,
                mimeType = f.str("mimeType") ?: "audio/mpeg",
                sizeBytes = meta?.long("size") ?: 0L,
            )
        }
        val podcastEpisodeFiles = if (bookAudioFiles.isNotEmpty()) {
            emptyList()
        } else {
            (media?.get("episodes") as? JsonArray).orEmpty().mapNotNull { el ->
                val ep = el as? JsonObject ?: return@mapNotNull null
                val af = ep["audioFile"] as? JsonObject ?: return@mapNotNull null
                if (af.bool("exclude") == true) return@mapNotNull null
                val ino = af.str("ino") ?: return@mapNotNull null
                val meta = af["metadata"] as? JsonObject
                val epTitle = ep.str("title")?.takeIf { it.isNotBlank() }
                AbsAudioFile(
                    ino = ino,
                    filename = epTitle ?: meta?.str("filename") ?: "episode-$ino.mp3",
                    durationSec = af.dbl("duration") ?: ep.dbl("duration") ?: 0.0,
                    mimeType = af.str("mimeType") ?: "audio/mpeg",
                    sizeBytes = meta?.long("size") ?: ep.long("size") ?: 0L,
                )
            }
        }
        val audioFiles = bookAudioFiles.ifEmpty { podcastEpisodeFiles }
        val chapters = (media?.get("chapters") as? JsonArray).orEmpty().mapNotNull { el ->
            val ch = el as? JsonObject ?: return@mapNotNull null
            AbsChapter(
                title = ch.str("title") ?: "",
                startSec = ch.dbl("start") ?: 0.0,
                endSec = ch.dbl("end") ?: 0.0,
            )
        }
        val ebook = media?.get("ebookFile") as? JsonObject
        val ebookIno = ebook?.str("ino")
        val ebookFormat = ebook?.str("ebookFormat")?.lowercase()
        val ebookMime = when (ebookFormat) {
            "epub" -> "application/epub+zip"
            "pdf" -> "application/pdf"
            "mobi", "azw3" -> "application/x-mobipocket-ebook"
            else -> ebookFormat?.let { "application/$it" }
        }
        return AbsItemDetails(summary, audioFiles, chapters, ebookIno, ebookMime)
    }

    suspend fun getProgress(itemId: String): AbsMediaProgress? {
        suspend fun attempt(): Pair<Int, AbsMediaProgress?> {
            return http().newCall(request("/api/me/progress/${enc(itemId)}").build()).awaitUse { response ->
                if (response.code == 404) return@awaitUse 200 to null
                if (!response.isSuccessful) return@awaitUse response.code to null
                val text = response.body.byteStream().use { it.readBounded(MAX_RESPONSE_BYTES).decodeToString() }
                val o = json.parseToJsonElement(text) as? JsonObject ?: return@awaitUse 200 to null
                200 to AbsMediaProgress(
                    itemId = o.str("libraryItemId") ?: itemId,
                    currentTimeSec = o.dbl("currentTime") ?: 0.0,
                    durationSec = o.dbl("duration") ?: 0.0,
                    progress = o.dbl("progress") ?: 0.0,
                    isFinished = o.bool("isFinished") ?: false,
                    lastUpdateMs = o.long("lastUpdate") ?: 0L,
                )
            }
        }
        val firstToken = currentToken
        val (code, value) = attempt()
        if (code == 401 && tryRefreshToken(firstToken)) {
            val (retryCode, retryValue) = attempt()
            if (retryCode in 200..299) return retryValue
            throw HttpStatusException(retryCode, "Audiobookshelf progress HTTP $retryCode")
        }
        if (code !in 200..299) throw HttpStatusException(code, "Audiobookshelf progress HTTP $code")
        return value
    }

    suspend fun updateProgress(itemId: String, currentTimeSec: Double, durationSec: Double, isFinished: Boolean): Boolean =
        updateProgressWithServerTime(itemId, currentTimeSec, durationSec, isFinished).first

    /**
     * Pushes playback progress and returns `(ok, serverTimeMs)` where `serverTimeMs` is derived from the server's
     * response body (`lastUpdate`) or HTTP `Date` header so callers never mix device and server clocks.
     * Only sends `isFinished` when `true` so a normal save never resets a finished book on Audiobookshelf.
     */
    suspend fun updateProgressWithServerTime(
        itemId: String,
        currentTimeSec: Double,
        durationSec: Double,
        isFinished: Boolean,
    ): Pair<Boolean, Long?> {
        val ratio = if (durationSec > 0.0) (currentTimeSec / durationSec).coerceIn(0.0, 1.0) else 0.0
        val payload = buildJsonObject {
            put("currentTime", currentTimeSec.coerceAtLeast(0.0))
            if (durationSec > 0.0) put("duration", durationSec)
            put("progress", if (isFinished) 1.0 else ratio)
            if (isFinished) put("isFinished", true)
        }.toString()
        suspend fun sendOnce(): Triple<Int, Boolean, Long?> {
            val req = request("/api/me/progress/${enc(itemId)}")
                .patch(payload.toRequestBody(JSON_MEDIA))
                .build()
            return http().newCall(req).awaitUse { response ->
                if (!response.isSuccessful) return@awaitUse Triple(response.code, false, null)
                val bodyTime = runCatching {
                    val text = response.body.byteStream().use { it.readBounded(64 * 1024L).decodeToString() }
                    if (text.isBlank()) null
                    else (json.parseToJsonElement(text) as? JsonObject)?.long("lastUpdate")
                }.getOrNull()
                // HTTP Date has 1-second resolution (truncated down); add 999ms so our own push never appears older than itself.
                val headerTime = response.headers.getDate("Date")?.time?.let { it + 999L }
                Triple(response.code, true, bodyTime ?: headerTime)
            }
        }
        val firstToken = currentToken
        val (code, ok, serverTime) = sendOnce()
        if (code == 401 && tryRefreshToken(firstToken)) {
            val (_, retryOk, retryTime) = sendOnce()
            return retryOk to retryTime
        }
        return ok to serverTime
    }

    fun fileUrl(itemId: String, ino: String): String = "$baseUrl/api/items/${enc(itemId)}/file/${enc(ino)}"

    fun coverUrl(itemId: String, width: Int = 400): String =
        if (width > 0) "$baseUrl/api/items/${enc(itemId)}/cover?width=$width&format=webp"
        else "$baseUrl/api/items/${enc(itemId)}/cover"

    fun authHeaders(): Map<String, String> =
        currentToken.takeIf { it.isNotBlank() }?.let { mapOf("Authorization" to "Bearer $it") } ?: emptyMap()

    companion object {
        private const val MAX_RESPONSE_BYTES = 4L * 1024L * 1024L
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** Checks whether [serverUrl] responds to Audiobookshelf's public `GET /ping` endpoint. */
        suspend fun ping(serverUrl: String, client: () -> OkHttpClient): Boolean {
            val base = serverUrl.trim().trimEnd('/')
            val http = client().newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
            return runCatching {
                http.newCall(Request.Builder().url("$base/ping").header("Accept", "application/json").build()).awaitUse { r ->
                    if (!r.isSuccessful) return@awaitUse false
                    val body = r.body.byteStream().use { it.readBounded(4096).decodeToString() }
                    val o = json.parseToJsonElement(body) as? JsonObject
                    o?.bool("success") == true
                }
            }.getOrDefault(false)
        }

        /** Authenticates with username and password via `POST /login` and returns the user's JWT token. */
        suspend fun login(serverUrl: String, username: String, password: String, client: () -> OkHttpClient): AbsLoginResult {
            val base = serverUrl.trim().trimEnd('/')
            val payload = buildJsonObject {
                put("username", username)
                put("password", password)
            }.toString()
            val http = client().newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
            val req = Request.Builder()
                .url("$base/login")
                .post(payload.toRequestBody(JSON_MEDIA))
                .header("Accept", "application/json")
                .header("x-return-tokens", "true")
                .build()
            return http.newCall(req).awaitUse { response ->
                if (response.code == 401 || response.code == 403) throw HttpStatusException(response.code, "Invalid Audiobookshelf credentials")
                if (!response.isSuccessful) throw HttpStatusException(response.code, "Audiobookshelf login HTTP ${response.code}")
                val body = response.body.byteStream().use { it.readBounded(256 * 1024L).decodeToString() }
                parseAuthPayload(body)
            }
        }

        /** Validates an existing API token via `POST /api/authorize`, preserving the entered key without replacement. */
        suspend fun authorize(serverUrl: String, token: String, client: () -> OkHttpClient): AbsLoginResult {
            val base = serverUrl.trim().trimEnd('/')
            val http = client().newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
            val req = Request.Builder()
                .url("$base/api/authorize")
                .post("{}".toRequestBody(JSON_MEDIA))
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .build()
            return http.newCall(req).awaitUse { response ->
                if (response.code == 401 || response.code == 403) throw HttpStatusException(response.code, "Invalid Audiobookshelf token")
                if (!response.isSuccessful) throw HttpStatusException(response.code, "Audiobookshelf authorize HTTP ${response.code}")
                val body = response.body.byteStream().use { it.readBounded(256 * 1024L).decodeToString() }
                val parsed = parseAuthPayload(body)
                parsed.copy(token = token, refreshToken = null)
            }
        }

        private fun parseAuthPayload(body: String): AbsLoginResult {
            val root = json.parseToJsonElement(body) as? JsonObject ?: throw IOException("Invalid auth response")
            val user = root["user"] as? JsonObject ?: throw IOException("Missing user in auth response")
            // Audiobookshelf 3.0+ returns user.accessToken + user.refreshToken; 2.x returns user.token.
            val accessToken = user.str("accessToken")?.takeIf { it.isNotBlank() }
                ?: root.str("accessToken")?.takeIf { it.isNotBlank() }
                ?: user.str("token").orEmpty()
            val refreshToken = user.str("refreshToken")?.takeIf { it.isNotBlank() }
                ?: root.str("refreshToken")?.takeIf { it.isNotBlank() }
            val username = user.str("username").orEmpty()
            val serverName = (root["serverSettings"] as? JsonObject)?.str("serverName")
            return AbsLoginResult(
                token = accessToken,
                username = username,
                serverName = serverName,
                refreshToken = refreshToken,
            )
        }

        internal fun parseLibraryItem(o: JsonObject): AbsLibraryItem? {
            val id = o.str("id") ?: return null
            val media = o["media"] as? JsonObject
            val meta = media?.get("metadata") as? JsonObject
            val title = meta?.str("title") ?: o.str("title") ?: return null
            val author = meta?.str("authorName")
                ?: (meta?.get("authors") as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("name") }?.joinToString(", ")?.ifBlank { null }
                ?: meta?.str("author")
            val narrator = meta?.str("narratorName")
                ?: (meta?.get("narrators") as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.joinToString(", ")?.ifBlank { null }
            val genres = (meta?.get("genres") as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
            return AbsLibraryItem(
                id = id,
                libraryId = o.str("libraryId").orEmpty(),
                title = title,
                author = author,
                narrator = narrator,
                description = meta?.str("description"),
                genres = genres,
                durationSec = media?.dbl("duration") ?: 0.0,
                language = meta?.str("language"),
                mediaType = o.str("mediaType") ?: "book",
            )
        }

        private fun isSameOrigin(base: String, target: String): Boolean {
            val a = base.toHttpUrlOrNull() ?: return false
            val b = target.toHttpUrlOrNull() ?: return false
            return a.scheme == b.scheme && a.host == b.host && a.port == b.port
        }

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        private fun JsonObject.str(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        private fun JsonObject.int(key: String) = (this[key] as? JsonPrimitive)?.intOrNull
        private fun JsonObject.long(key: String) = (this[key] as? JsonPrimitive)?.longOrNull
        private fun JsonObject.dbl(key: String) = (this[key] as? JsonPrimitive)?.doubleOrNull
        private fun JsonObject.bool(key: String) = (this[key] as? JsonPrimitive)?.booleanOrNull
    }
}
