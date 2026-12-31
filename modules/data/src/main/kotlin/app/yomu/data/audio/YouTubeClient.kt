package app.yomu.data.audio

import app.yomu.source.boundedText
import app.yomu.core.common.runCatchingApp
import app.yomu.domain.model.AudioChapter
import app.yomu.domain.model.AudioOrigin
import app.yomu.domain.model.AudioTrack
import app.yomu.domain.model.AudiobookManifest
import app.yomu.domain.model.ChapterMarks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import timber.log.Timber
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** A YouTube address: a video, a playlist, a video inside a playlist, or a channel ([channelUrl]). */
data class YouTubeRef(val videoId: String?, val playlistId: String?, val channelUrl: String? = null)

/** A playable stream of a video: progressive audio or an HLS manifest, with the headers its server expects. */
data class YouTubeStream(
    val url: String,
    val mimeType: String?,
    val isHls: Boolean,
    val headers: Map<String, String>,
    val contentLength: Long? = null,
    val videoUrl: String? = null,
    val hasVideo: Boolean = mimeType?.startsWith("audio/") != true,
    val videoHeight: Int? = null,
) {
    /** Audio alone: an audiobook never needs the pictures, and they are most of the bytes. */
    val audioOnly: Boolean get() = !hasVideo && videoUrl == null && mimeType?.startsWith("audio/") == true
}

/** A search result: a video or a playlist. */
data class YouTubeResult(
    val id: String,
    val isPlaylist: Boolean,
    val title: String,
    val author: String?,
    val thumbnailUrl: String?,
    val durationMs: Long = 0,
    val videoCount: Int? = null,
) {
    val url: String get() = if (isPlaylist) "https://www.youtube.com/playlist?list=$id" else "https://www.youtube.com/watch?v=$id"
    val ref: YouTubeRef get() = if (isPlaylist) YouTubeRef(null, id) else YouTubeRef(id, null)
}

data class YouTubeSearchPage(val items: List<YouTubeResult>, val continuation: String?)

/** What a search returns; [params] are YouTube's own encoded search filters. */
enum class YouTubeSearchFilter(val params: String) {
    /** Videos longer than 20 minutes: audiobooks, lectures, podcasts. */
    LONG_VIDEOS("EgQQARgC"),
    VIDEOS("EgIQAQ=="),
    PLAYLISTS("EgIQAw=="),
}

class YouTubeException(val reason: Reason, message: String? = null) : IOException(message ?: reason.name) {
    enum class Reason { NOT_FOUND, UNPLAYABLE, BLOCKED }
}

/**
 * A small client of YouTube's internal API (InnerTube), without signature deciphering: it asks the player of clients
 * that return direct addresses (see yt-dlp's client table) and keeps the first stream that answers. YouTube changes
 * these rules often, so [CLIENTS] is the single place to update.
 */
class YouTubeClient(private val client: () -> OkHttpClient) {

    private data class Client(
        val name: String,
        val id: Int,
        val version: String,
        val userAgent: String,
        val extra: Map<String, Any> = emptyMap(),
        val sendOriginHeaders: Boolean = true,
        val thirdPartyEmbedUrl: String? = null,
        val apiHost: String = "https://www.youtube.com",
    )

    private sealed class ProbeResult {
        data object Ok : ProbeResult()
        data class Refused(val code: Int) : ProbeResult()
        data class TransportError(val error: IOException) : ProbeResult()
    }

    private data class ClientHealth(val failedUntilMs: Long = 0L)

    private val streamHealth = ConcurrentHashMap<String, ClientHealth>()
    private val metaHealth = ConcurrentHashMap<String, ClientHealth>()
    @Volatile private var lastGoodStreamClient: String? = null
    @Volatile private var lastGoodMetaClient: String? = null

    private val streams = ConcurrentHashMap<Triple<String, Boolean, Boolean>, YouTubeStream>()
    private val inFlightStreams = ConcurrentHashMap<Triple<String, Boolean, Boolean>, CompletableDeferred<YouTubeStream>>()

    /** Clears cached IP/session-bound stream addresses and client health state (e.g. sign-out). */
    fun clearCache() {
        streams.clear()
        streamHealth.clear()
        metaHealth.clear()
        lastGoodStreamClient = null
        lastGoodMetaClient = null
    }

    /** Called on Wi-Fi / cellular / VPN switch: IP-bound googlevideo URLs and anonymous visitor IDs become stale. */
    fun onNetworkChanged() {
        streams.clear()
        streamHealth.clear()
        metaHealth.clear()
        if (!YouTubeAuth.isSignedIn()) {
            YouTubeAuth.resetVisitor()
        }
    }

    suspend fun video(videoId: String): AudiobookManifest = withContext(Dispatchers.IO) {
        coroutineScope {
            var playerNetworkErr: IOException? = null
            var nextNetworkErr: IOException? = null
            val playerDef = async {
                try {
                    player(videoId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: YouTubeException) {
                    null
                } catch (e: IOException) {
                    playerNetworkErr = e
                    null
                } catch (e: Exception) {
                    Timber.d(e, "YouTube player")
                    null
                }
            }
            val nextDef = async {
                try {
                    postMeta("next", buildJsonObject { put("videoId", videoId) }, validate = {
                        parseNextDetails(it).first != null || parseChapters(it).isNotEmpty()
                    })
                } catch (e: CancellationException) {
                    throw e
                } catch (e: YouTubeException) {
                    Timber.d(e, "YouTube next")
                    null
                } catch (e: IOException) {
                    nextNetworkErr = e
                    Timber.d(e, "YouTube next")
                    null
                } catch (e: Exception) {
                    Timber.d(e, "YouTube next")
                    null
                }
            }
            val playerPair = playerDef.await()
            val next = nextDef.await()
            val player = playerPair?.second
            // Reuse streamingData ONLY when playability is OK AND the stream actually probes reachable,
            // so a 403/broken URL is never poisoned into the cache before playback starts.
            if (playerPair != null && player != null && player.obj("playabilityStatus")?.str("status") == "OK") {
                val (c, resp) = playerPair
                val headers = mediaHeadersFor(c)
                val saveData = app.yomu.core.network.DataSaver.active
                val cand = candidates(resp, headers, preferVideo = false, dataSaver = saveData)
                    .firstOrNull { it.audioOnly }
                if (cand != null && probeStream(cand) is ProbeResult.Ok) {
                    cacheStream(Triple(videoId, false, false), cand)
                }
            }
            val nextDetails = next?.let(::parseNextDetails)
            val details = player?.obj("videoDetails")
            val fallback = if (details?.str("title") == null && nextDetails?.first == null) oembed(videoId) else null
            val title = details?.str("title") ?: nextDetails?.first ?: fallback?.first
            if (title == null) {
                (playerNetworkErr ?: nextNetworkErr)?.let { throw it }
                throw YouTubeException(YouTubeException.Reason.NOT_FOUND)
            }
            val author = details?.str("author")
                ?: next?.let { n -> findAll(n, "videoOwnerRenderer").firstNotNullOfOrNull { text(it["title"]) } }
                ?: fallback?.second
            val durationMs = (details?.str("lengthSeconds")?.toLongOrNull() ?: 0) * 1000
            val description = details?.str("shortDescription") ?: nextDetails?.second
            val chapters = next?.let(::parseChapters).orEmpty().ifEmpty { ChapterMarks.parse(description, durationMs) }
            AudiobookManifest(
                title = title,
                authors = listOfNotNull(author),
                description = description,
                coverUrl = thumbnail(videoId),
                origin = AudioOrigin.YOUTUBE,
                sourceUrl = "https://www.youtube.com/watch?v=$videoId",
                tracks = listOf(AudioTrack(title, AudiobookManifest.youtubeUri(videoId), durationMs, chapters)),
            )
        }
    }

    /** Name of the signed-in Google account (best effort; null when signed out or the answer has no name). */
    suspend fun accountName(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val response = post("account/account_menu", WEB, buildJsonObject {})
            findAll(response, "accountName").firstNotNullOfOrNull { text(it) }
        }.onFailure { Timber.d(it, "YouTube account menu") }.getOrNull()
    }

    /** Videos (long ones first in relevance, as YouTube ranks them) and playlists for [query]. */
    suspend fun search(query: String): List<YouTubeResult> = withContext(Dispatchers.IO) {
        val locale = Locale.getDefault()
        val (_, response) = postMetaWithClient(
            endpoint = "search",
            body = buildJsonObject { put("query", query) },
            locale = locale,
            validate = { parseSearch(it).isNotEmpty() },
        )
        parseSearch(response)
    }

    /**
     * The videos of a playlist (at most [limit]); a playlist's videos are its chapters. Pins continuations to the
     * same InnerTube client that issued the token so page 2+ never breaks across mismatched clients.
     */
    suspend fun playlist(playlistId: String, limit: Int = MAX_PLAYLIST, reverse: Boolean = false): AudiobookManifest = withContext(Dispatchers.IO) {
        val list = readPlaylist(playlistId, limit)
        if (list.videos.isEmpty()) throw YouTubeException(YouTubeException.Reason.NOT_FOUND)
        val tracks = if (reverse) list.videos.reversed() else list.videos
        AudiobookManifest(
            title = list.title,
            authors = listOfNotNull(list.author),
            description = list.description,
            coverUrl = tracks.firstNotNullOfOrNull { AudiobookManifest.youtubeId(it.uri) }?.let(::thumbnail),
            origin = AudioOrigin.YOUTUBE,
            sourceUrl = "https://www.youtube.com/playlist?list=$playlistId",
            tracks = tracks,
        )
    }

    private class PlaylistPage(val title: String, val author: String?, val description: String?, val videos: List<AudioTrack>)

    private suspend fun readPlaylist(playlistId: String, limit: Int): PlaylistPage {
        val (firstClient, first) = postMetaWithClient(
            endpoint = "browse",
            body = buildJsonObject { put("browseId", "VL$playlistId") },
            validate = { playlistTitle(it) != null && parsePlaylistVideos(it).isNotEmpty() },
        )
        val title = playlistTitle(first) ?: throw YouTubeException(YouTubeException.Reason.NOT_FOUND)
        val videos = LinkedHashMap<String, AudioTrack>()
        var page: JsonElement = first
        var activeClient = firstClient
        for (n in 0 until MAX_PAGES) {
            parsePlaylistVideos(page).forEach { videos.putIfAbsent(AudiobookManifest.youtubeId(it.uri)!!, it) }
            if (videos.size >= limit) break
            val token = continuation(page) ?: break
            val next = try {
                postMetaWithClient(
                    endpoint = "browse",
                    body = buildJsonObject { put("continuation", token) },
                    preferredClient = activeClient,
                    validate = { parsePlaylistVideos(it).isNotEmpty() },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.d(e, "YouTube playlist continuation stopped at page %d", n + 1)
                break
            }
            activeClient = next.first
            page = next.second
        }
        val description = findAll(first, "playlistMetadataRenderer").firstNotNullOfOrNull { it.str("description") }?.takeIf { it.isNotBlank() }
        return PlaylistPage(title, playlistAuthor(first), description, videos.values.take(limit))
    }

    /**
     * The uploads of a channel (`@handle`, `/channel/…`, `/c/…`, `/user/…` links) in the order they were published,
     * like a podcast.
     */
    suspend fun channel(url: String, limit: Int = MAX_PLAYLIST): AudiobookManifest = withContext(Dispatchers.IO) {
        val resolved = postMeta(
            endpoint = "navigation/resolve_url",
            body = buildJsonObject { put("url", url) },
            validate = { findAll(it, "browseEndpoint").any { e -> e.str("browseId")?.startsWith("UC") == true } },
        )
        val channelId = findAll(resolved, "browseEndpoint").firstNotNullOfOrNull { e -> e.str("browseId") }
            ?.takeIf { it.startsWith("UC") && it.length > 2 }
            ?: throw YouTubeException(YouTubeException.Reason.NOT_FOUND)
        val uploads = playlist("UU" + channelId.drop(2), limit, reverse = true)
        uploads.copy(
            title = uploads.title.removePrefix("Uploads from ").trim(),
            authors = uploads.authors.ifEmpty { listOf(uploads.title.removePrefix("Uploads from ").trim()) },
            sourceUrl = "https://www.youtube.com/channel/$channelId",
        )
    }

    /** One page of search results; [continuation] comes from the previous page (pinned to the issuing client). */
    suspend fun search(query: String, filter: YouTubeSearchFilter, continuation: String? = null): YouTubeSearchPage = withContext(Dispatchers.IO) {
        val (pinnedClientName, rawToken) = decodePinnedContinuation(continuation)
        val pinnedClient = pinnedClientName?.let { name -> (META_CLIENTS).firstOrNull { it.name == name } }
        val body = buildJsonObject {
            if (rawToken != null) {
                put("continuation", rawToken)
            } else {
                put("query", query)
                put("params", filter.params)
            }
        }
        val (usedClient, page) = postMetaWithClient(
            endpoint = "search",
            body = body,
            locale = Locale.getDefault(),
            preferredClient = pinnedClient,
            validate = { parseSearch(it).isNotEmpty() },
        )
        val nextRaw = continuation(page)
        val encodedNext = nextRaw?.let { encodePinnedContinuation(usedClient.name, it) }
        YouTubeSearchPage(parseSearch(page), encodedNext)
    }

    private fun cacheStream(key: Triple<String, Boolean, Boolean>, value: YouTubeStream) {
        val now = System.currentTimeMillis()
        streams.entries.removeIf {
            expiresAt(it.value.url) <= now ||
                (it.value.videoUrl != null && expiresAt(it.value.videoUrl!!) <= now)
        }
        if (!streams.containsKey(key) && streams.size >= MAX_STREAM_CACHE) {
            val toEvict = (streams.size - MAX_STREAM_CACHE) + 1
            streams.entries
                .sortedBy { expiresAt(it.value.url) }
                .take(toEvict)
                .forEach { streams.remove(it.key) }
        }
        streams[key] = value
    }

    /** Fast InnerTube API client without the 64 MB HTTP cache so stale responses/probes never poison playback. */
    private val apiClient: OkHttpClient by lazy {
        client().newBuilder()
            .cache(null)
            .connectTimeout(API_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(API_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .writeTimeout(API_WRITE_TIMEOUT_SEC, TimeUnit.SECONDS)
            .callTimeout(API_CALL_TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
    }

    /**
     * InnerTube client without its cookie jar: the metadata fallback when YouTube refuses the account session, and
     * the player requests of every client that is not the web player.
     */
    private val anonymous: OkHttpClient by lazy {
        apiClient.newBuilder()
            .cookieJar(CookieJar.NO_COOKIES)
            .build()
    }

    /** Dedicated short-timeout, cache-free client for stream reachability probes on googlevideo.com. */
    private val probeClient: OkHttpClient by lazy {
        anonymous.newBuilder()
            .connectTimeout(PROBE_CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(PROBE_READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .callTimeout(PROBE_CALL_TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Only the web player accepts a Google session. The JS-less clients answer a request that carries the account
     * cookies and the `SAPISIDHASH` with a bot check or "the page needs to be reloaded" — even for a signed-in user —
     * while the very same request anonymous plays. So the session follows the client, not the app.
     */
    private fun httpFor(c: Client): OkHttpClient = if (c === WEB && YouTubeAuth.isSignedIn()) apiClient else anonymous

    private fun withSession(c: Client): Boolean = c === WEB && YouTubeAuth.isSignedIn()

    private fun mediaHeadersFor(c: Client): Map<String, String> = buildMap {
        put("User-Agent", c.userAgent)
        if (c.sendOriginHeaders) {
            put("Referer", "https://www.youtube.com/")
            put("Origin", "https://www.youtube.com")
        }
    }

    private fun orderedStreamClients(): List<Client> = orderClients(clients(), streamHealth, lastGoodStreamClient)

    private fun orderedMetaClients(preferred: Client? = null): List<Client> {
        val base = orderClients(META_CLIENTS, metaHealth, lastGoodMetaClient)
        return if (preferred != null) listOf(preferred) + base.filterNot { it.name == preferred.name } else base
    }

    private fun orderClients(all: List<Client>, health: ConcurrentHashMap<String, ClientHealth>, lastGood: String?): List<Client> {
        val now = System.currentTimeMillis()
        val healthy = mutableListOf<Client>()
        val cooledDown = mutableListOf<Client>()
        for (c in all) {
            val h = health[c.name]
            if (h != null && h.failedUntilMs > now) cooledDown += c else healthy += c
        }
        val orderedHealthy = if (lastGood != null) {
            val preferred = healthy.firstOrNull { it.name == lastGood }
            if (preferred != null) listOf(preferred) + healthy.filterNot { it.name == lastGood } else healthy
        } else {
            healthy
        }
        return orderedHealthy + cooledDown
    }

    private fun recordStreamSuccess(c: Client) {
        streamHealth.remove(c.name)
        lastGoodStreamClient = c.name
    }

    private fun recordStreamFailure(c: Client) {
        streamHealth[c.name] = ClientHealth(System.currentTimeMillis() + CLIENT_COOLDOWN_MS)
        if (lastGoodStreamClient == c.name) lastGoodStreamClient = null
    }

    private fun recordMetaSuccess(c: Client) {
        metaHealth.remove(c.name)
        lastGoodMetaClient = c.name
    }

    private fun recordMetaFailure(c: Client) {
        metaHealth[c.name] = ClientHealth(System.currentTimeMillis() + CLIENT_COOLDOWN_MS)
        if (lastGoodMetaClient == c.name) lastGoodMetaClient = null
    }

    /**
     * A stream address of [videoId] (valid for a few hours); [progressive] skips HLS, for downloading a single file.
     * An address that still has a while to live is reused, so reopening a book does not ask YouTube again; [fresh]
     * skips it (an address the server refused). Concurrent non-fresh calls for the same key coalesce into one resolve.
     */
    suspend fun stream(
        videoId: String,
        progressive: Boolean = false,
        fresh: Boolean = false,
        preferVideo: Boolean = false,
    ): YouTubeStream = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val saveData = app.yomu.core.network.DataSaver.active
        val effectivePreferVideo = preferVideo && !saveData
        val key = Triple(videoId, progressive, effectivePreferVideo)
        if (!fresh) {
            streams[key]?.takeIf {
                expiresAt(it.url) > now + CACHE_MARGIN_MS &&
                    (it.videoUrl == null || expiresAt(it.videoUrl) > now + CACHE_MARGIN_MS)
            }?.let { return@withContext it }
            val pending = CompletableDeferred<YouTubeStream>()
            val existing = inFlightStreams.putIfAbsent(key, pending)
            if (existing != null) {
                try {
                    return@withContext existing.await()
                } catch (e: CancellationException) {
                    if (!currentCoroutineContext().isActive) throw e
                    // Coalesced owner was cancelled while we are still active: fall through to resolve ourselves.
                }
            } else {
                return@withContext try {
                    resolveStream(videoId, progressive, effectivePreferVideo, saveData, key).also { pending.complete(it) }
                } catch (t: Throwable) {
                    pending.completeExceptionally(t)
                    throw t
                } finally {
                    inFlightStreams.remove(key, pending)
                }
            }
        }
        resolveStream(videoId, progressive, effectivePreferVideo, saveData, key)
    }

    private suspend fun resolveStream(
        videoId: String,
        progressive: Boolean,
        effectivePreferVideo: Boolean,
        saveData: Boolean,
        key: Triple<String, Boolean, Boolean>,
    ): YouTubeStream {
        val now = System.currentTimeMillis()
        streams.entries.removeIf {
            expiresAt(it.value.url) <= now ||
                (it.value.videoUrl != null && expiresAt(it.value.videoUrl!!) <= now)
        }
        val firstPass = tryResolveStreamWithClients(
            clients = orderedStreamClients(),
            videoId = videoId,
            progressive = progressive,
            effectivePreferVideo = effectivePreferVideo,
            saveData = saveData,
            key = key,
        )
        if (firstPass.stream != null) return firstPass.stream

        // If every client hit a bot-check / LOGIN_REQUIRED while carrying a stored visitorData, reset the
        // tainted visitorData once and retry the top anonymous clients with a clean session.
        if (firstPass.sawLoginRequired && !YouTubeAuth.visitorData.isNullOrBlank()) {
            Timber.d("YouTube LOGIN_REQUIRED across clients; resetting visitorData and retrying")
            YouTubeAuth.resetVisitor()
            val retryClients = CLIENTS.take(2)
            val secondPass = tryResolveStreamWithClients(
                clients = retryClients,
                videoId = videoId,
                progressive = progressive,
                effectivePreferVideo = effectivePreferVideo,
                saveData = saveData,
                key = key,
            )
            if (secondPass.stream != null) return secondPass.stream
        }

        // Pure network/transport errors (either /player failed to connect OR every googlevideo.com probe timed out
        // without any HTTP 403 refusal) must remain IOException so AudioPlaybackService retries automatically.
        if (!firstPass.answered && firstPass.networkError != null) throw firstPass.networkError
        if (!firstPass.sawHardRefusal && firstPass.probeNetworkError != null) throw firstPass.probeNetworkError
        val detail = firstPass.failures.joinToString(" · ").take(240).ifBlank { null }
        throw YouTubeException(firstPass.lastError?.reason ?: YouTubeException.Reason.BLOCKED, detail ?: firstPass.lastError?.message)
    }

    private data class StreamAttemptOutcome(
        val stream: YouTubeStream? = null,
        val answered: Boolean = false,
        val sawHardRefusal: Boolean = false,
        val sawLoginRequired: Boolean = false,
        val networkError: IOException? = null,
        val probeNetworkError: IOException? = null,
        val lastError: YouTubeException? = null,
        val failures: List<String> = emptyList(),
    )

    private suspend fun tryResolveStreamWithClients(
        clients: List<Client>,
        videoId: String,
        progressive: Boolean,
        effectivePreferVideo: Boolean,
        saveData: Boolean,
        key: Triple<String, Boolean, Boolean>,
    ): StreamAttemptOutcome {
        var lastError: YouTubeException? = null
        var networkError: IOException? = null
        var probeNetworkError: IOException? = null
        var answered = false
        var sawHardRefusal = false
        var sawLoginRequired = false
        val failures = mutableListOf<String>()
        val offered = mutableListOf<Pair<Client, YouTubeStream>>()
        val failedHosts = HashSet<String>()

        for (c in clients) {
            if (c.apiHost in failedHosts) continue
            val response = try {
                postPlayer(c, videoId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                networkError = e
                recordStreamFailure(c)
                if (isTransportFailure(e)) failedHosts.add(c.apiHost)
                failures += "${c.name}: ${e.message ?: "network error"}"
                continue
            } catch (e: kotlinx.serialization.SerializationException) {
                recordStreamFailure(c)
                failures += "${c.name}: unexpected answer"
                continue
            } catch (e: IllegalArgumentException) {
                recordStreamFailure(c)
                failures += "${c.name}: unexpected answer"
                continue
            }
            val status = response.obj("playabilityStatus")?.str("status")
            answered = true
            if (status != "OK") {
                val reason = response.obj("playabilityStatus")?.str("reason")
                val isLogin = status == "LOGIN_REQUIRED"
                if (isLogin) sawLoginRequired = true
                sawHardRefusal = true
                recordStreamFailure(c)
                lastError = YouTubeException(
                    if (isLogin) YouTubeException.Reason.BLOCKED else YouTubeException.Reason.UNPLAYABLE,
                    reason,
                )
                failures += "${c.name}: ${reason ?: status}"
                continue
            }
            val headers = mediaHeadersFor(c)
            val formats = candidates(response, headers, effectivePreferVideo, dataSaver = saveData).filter {
                !progressive || (!it.isHls && it.videoUrl == null)
            }
            if (formats.isEmpty()) {
                sawHardRefusal = true
                recordStreamFailure(c)
                failures += "${c.name}: no direct stream"
                continue
            }
            formats.forEach { offered += c to it }
            val primaryCandidates = if (effectivePreferVideo) {
                formats.filter { it.hasVideo }.take(MAX_PROBES_PER_CLIENT)
            } else {
                formats.filter { it.audioOnly }.take(MAX_PROBES_PER_CLIENT)
            }
            var clientFailedHard = false
            for (cand in primaryCandidates) {
                when (val probe = probeStream(cand)) {
                    is ProbeResult.Ok -> {
                        recordStreamSuccess(c)
                        cacheStream(key, cand)
                        return StreamAttemptOutcome(stream = cand, answered = true)
                    }
                    is ProbeResult.Refused -> {
                        sawHardRefusal = true
                        clientFailedHard = true
                    }
                    is ProbeResult.TransportError -> {
                        probeNetworkError = probe.error
                    }
                }
            }
            if (clientFailedHard) recordStreamFailure(c)
            if (primaryCandidates.isNotEmpty()) {
                failures += if (effectivePreferVideo) "${c.name}: video not reachable" else "${c.name}: audio not reachable"
            }
        }

        val fallbackCandidates = if (effectivePreferVideo) {
            offered.filterNot { it.second.hasVideo }.take(MAX_PROBES_PER_CLIENT)
        } else if (!saveData) {
            offered.filterNot { it.second.audioOnly }.take(MAX_PROBES_PER_CLIENT)
        } else {
            emptyList()
        }
        for ((c, cand) in fallbackCandidates) {
            when (val probe = probeStream(cand)) {
                is ProbeResult.Ok -> {
                    Timber.d(
                        if (effectivePreferVideo) "No video YouTube stream for %s: using %s" else "No audio-only YouTube stream for %s: using %s",
                        videoId,
                        cand.mimeType,
                    )
                    recordStreamSuccess(c)
                    cacheStream(key, cand)
                    return StreamAttemptOutcome(stream = cand, answered = true)
                }
                is ProbeResult.Refused -> sawHardRefusal = true
                is ProbeResult.TransportError -> probeNetworkError = probe.error
            }
        }
        return StreamAttemptOutcome(
            stream = null,
            answered = answered,
            sawHardRefusal = sawHardRefusal,
            sawLoginRequired = sawLoginRequired,
            networkError = networkError,
            probeNetworkError = probeNetworkError,
            lastError = lastError,
            failures = failures,
        )
    }

    /**
     * The regular clients, plus the web player when a Google session is present: it is the most likely one to accept
     * the session's SAPISIDHASH (and the visitor id) when the JS-less clients hit a bot check.
     */
    private fun clients(): List<Client> = if (YouTubeAuth.isSignedIn()) CLIENTS + WEB else CLIENTS

    private suspend fun player(videoId: String): Pair<Client, JsonObject> {
        var last: Throwable? = null
        var metadataFallback: Pair<Client, JsonObject>? = null
        val failedHosts = HashSet<String>()
        for (c in orderedStreamClients()) {
            if (c.apiHost in failedHosts) continue
            val r = try {
                postPlayer(c, videoId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                last = e
                if (isTransportFailure(e)) failedHosts.add(c.apiHost)
                continue
            } catch (e: Throwable) {
                last = e
                continue
            }
            if (r.obj("videoDetails") != null) {
                if (r.obj("playabilityStatus")?.str("status") == "OK") {
                    return c to r
                }
                if (metadataFallback == null) metadataFallback = c to r
            }
        }
        metadataFallback?.let { return it }
        throw last ?: YouTubeException(YouTubeException.Reason.NOT_FOUND)
    }

    private suspend fun postPlayer(c: Client, videoId: String): JsonObject = post(
        "player", c,
        buildJsonObject {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        },
        http = httpFor(c),
        auth = withSession(c),
    ).jsonObject

    private suspend fun postMeta(
        endpoint: String,
        body: JsonObject,
        locale: Locale? = null,
        preferredClient: Client? = null,
        validate: (JsonElement) -> Boolean = { true },
    ): JsonElement = postMetaWithClient(endpoint, body, locale, preferredClient, validate).second

    /**
     * A metadata call (search, browse, next): tries clients in health-prioritized order.
     * Session cookies are sent ONLY to [WEB] (JS-less clients reject Google sessions with bot checks),
     * falling back to anonymous [WEB] if the signed-in session fails. Also validates HTTP 200 payloads
     * via [validate] so empty/consent/unrecognized responses automatically try the next client.
     */
    private suspend fun postMetaWithClient(
        endpoint: String,
        body: JsonObject,
        locale: Locale? = null,
        preferredClient: Client? = null,
        validate: (JsonElement) -> Boolean = { true },
    ): Pair<Client, JsonElement> {
        var last: Throwable? = null
        var fallbackCandidate: Pair<Client, JsonElement>? = null
        val failedHosts = HashSet<String>()
        for (c in orderedMetaClients(preferredClient)) {
            // Skip repeated calls to a host that already hit a transport/timeout error during this call
            // so we fail over immediately to the alternate API host (youtubei.googleapis.com <-> www.youtube.com).
            if (c.apiHost in failedHosts) continue
            val attempts = if (c === WEB && YouTubeAuth.isSignedIn()) {
                listOf(apiClient to true, anonymous to false)
            } else {
                listOf(anonymous to false)
            }
            var clientSucceeded = false
            for ((http, auth) in attempts) {
                try {
                    val resp = post(endpoint, c, body, locale, http, auth = auth)
                    if (validate(resp)) {
                        recordMetaSuccess(c)
                        return c to resp
                    }
                    if (fallbackCandidate == null) fallbackCandidate = c to resp
                    clientSucceeded = true
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IOException) {
                    last = e
                    if (isTransportFailure(e)) {
                        failedHosts.add(c.apiHost)
                        break
                    }
                } catch (e: kotlinx.serialization.SerializationException) {
                    last = e
                }
            }
            if (!clientSucceeded) recordMetaFailure(c)
        }
        fallbackCandidate?.let { return it }
        throw last as? IOException ?: IOException("YouTube $endpoint failed", last)
    }

    private fun isTransportFailure(e: IOException): Boolean =
        e !is YouTubeException && e.message?.startsWith("YouTube ") != true

    /** The server's own sentence from a failed answer ("Precondition check failed"), for the error screen. */
    private fun serverReason(body: String): String =
        Regex("\"(?:reason|message|status)\"\\s*:\\s*\"([^\"]{1,160})\"")
            .find(body)?.groupValues?.getOrNull(1)?.let { ": $it" }.orEmpty()

    private suspend fun <T> executeCancellable(http: OkHttpClient, request: Request, block: (Response) -> T): T =
        suspendCancellableCoroutine { cont ->
            val call = http.newCall(request)
            cont.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onResponse(call: Call, response: Response) {
                    try {
                        val value = response.use(block)
                        if (cont.isActive) cont.resume(value)
                    } catch (t: Throwable) {
                        if (cont.isActive) cont.resumeWithException(t)
                    }
                }

                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }
            })
        }

    private suspend fun post(
        endpoint: String,
        c: Client,
        body: JsonObject,
        locale: Locale? = null,
        http: OkHttpClient = apiClient,
        auth: Boolean = true,
    ): JsonElement {
        val visitor = YouTubeAuth.visitorData
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", c.name)
                    put("clientVersion", c.version)
                    put("hl", locale?.language?.ifBlank { null } ?: "en")
                    put("gl", locale?.country?.ifBlank { null } ?: "US")
                    if (!visitor.isNullOrBlank()) put("visitorData", visitor)
                    c.extra.forEach { (k, v) -> if (v is Int) put(k, v) else put(k, v.toString()) }
                }
                c.thirdPartyEmbedUrl?.let { embedUrl ->
                    putJsonObject("thirdParty") { put("embedUrl", embedUrl) }
                }
            }
            body.forEach { (k, v) -> put(k, v) }
        }
        val builder = Request.Builder()
            .url("${c.apiHost}/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", c.userAgent)
            .header("X-YouTube-Client-Name", c.id.toString())
            .header("X-YouTube-Client-Version", c.version)
            .post(Json.encodeToString(JsonObject.serializer(), payload).toRequestBody(JSON))
        if (c.sendOriginHeaders) {
            builder.header("Origin", "https://www.youtube.com")
        }
        // A Google session from the in-app WebView (Settings → YouTube): the cookies come from the shared cookie
        // jar, the signature from here. Without a session, and for the anonymous fallback, the call stays anonymous;
        // the visitor id is still sent, it keeps the bot check away without pretending to be an account.
        if (auth) YouTubeAuth.headers().forEach { (k, v) -> builder.header(k, v) }
        else YouTubeAuth.visitorHeaders().forEach { (k, v) -> builder.header(k, v) }
        return executeCancellable(http, builder.build()) { r ->
            val text = r.body.boundedText()
            if (!r.isSuccessful) throw IOException("YouTube $endpoint: HTTP ${r.code}${serverReason(text)}")
            val element = json.parseToJsonElement(text)
            rememberVisitor(element)
            element
        }
    }

    /** YouTube's visitor id identifies the device between calls; sending it back keeps the bot check away. */
    private fun rememberVisitor(root: JsonElement) {
        val context = (root as? JsonObject)?.get("responseContext") as? JsonObject ?: return
        YouTubeAuth.rememberVisitor(context.str("visitorData"))
    }

    private suspend fun probeUrl(url: String, headers: Map<String, String>, range: Boolean): ProbeResult {
        val request = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> header(k, v) }
            if (range) header("Range", "bytes=0-1") else head()
        }.build()
        return try {
            val statusCode = executeCancellable(probeClient, request) { r -> r.code }
            if (statusCode in 200..299) return ProbeResult.Ok
            if (!range && (statusCode == 405 || statusCode == 400)) {
                val getReq = Request.Builder().url(url).apply {
                    headers.forEach { (k, v) -> header(k, v) }
                }.build()
                val getCode = executeCancellable(probeClient, getReq) { it.code }
                if (getCode in 200..299) ProbeResult.Ok else ProbeResult.Refused(getCode)
            } else {
                ProbeResult.Refused(statusCode)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            ProbeResult.TransportError(e)
        } catch (e: Exception) {
            ProbeResult.TransportError(IOException(e.message ?: "probe failed", e))
        }
    }

    private suspend fun probeStream(s: YouTubeStream): ProbeResult {
        val audioProbe = probeUrl(s.url, s.headers, range = !s.isHls)
        if (audioProbe !is ProbeResult.Ok) return audioProbe
        val video = s.videoUrl ?: return ProbeResult.Ok
        return probeUrl(video, s.headers, range = true)
    }

    private suspend fun oembed(videoId: String): Pair<String, String?>? = try {
        val url = "https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v=$videoId"
        executeCancellable(anonymous, Request.Builder().url(url).build()) { r ->
            if (!r.isSuccessful) return@executeCancellable null
            val o = json.parseToJsonElement(r.body.boundedText()).jsonObject
            (o.str("title") ?: return@executeCancellable null) to o.str("author_name")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        private val JSON = "application/json".toMediaType()
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
        private const val MAX_PLAYLIST = 500

        // Playlists come 20 videos per page.
        private const val MAX_PAGES = 30
        private const val CACHE_MARGIN_MS = 30 * 60_000L
        private const val MAX_STREAM_CACHE = 128
        private const val CLIENT_COOLDOWN_MS = 3 * 60_000L
        private const val API_CONNECT_TIMEOUT_SEC = 6L
        private const val API_READ_TIMEOUT_SEC = 9L
        private const val API_WRITE_TIMEOUT_SEC = 8L
        private const val API_CALL_TIMEOUT_SEC = 13L
        private const val PROBE_CONNECT_TIMEOUT_SEC = 5L
        private const val PROBE_READ_TIMEOUT_SEC = 7L
        private const val PROBE_CALL_TIMEOUT_SEC = 9L
        private const val PINNED_CONTINUATION_PREFIX = "ytc:"

        internal fun encodePinnedContinuation(clientName: String, token: String): String =
            "$PINNED_CONTINUATION_PREFIX$clientName|$token"

        internal fun decodePinnedContinuation(continuation: String?): Pair<String?, String?> {
            if (continuation == null) return null to null
            if (!continuation.startsWith(PINNED_CONTINUATION_PREFIX)) return null to continuation
            val rest = continuation.removePrefix(PINNED_CONTINUATION_PREFIX)
            val sep = rest.indexOf('|')
            if (sep <= 0) return null to continuation
            return rest.substring(0, sep) to rest.substring(sep + 1)
        }

        private val WEB = Client(
            "WEB", 1, "2.20260708.01.00",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Safari/537.36",
            sendOriginHeaders = true,
        )

        private val MWEB = Client(
            "MWEB", 2, "2.20260708.01.00",
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/138.0.0.0 Mobile Safari/537.36",
            sendOriginHeaders = true,
        )

        private val VISIONOS = Client(
            "VISIONOS", 101, "1.02",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            mapOf("deviceMake" to "Apple", "deviceModel" to "RealityDevice17,1", "osName" to "visionOS", "osVersion" to "26.5.23O471"),
            sendOriginHeaders = true,
        )

        private val TV_EMBEDDED = Client(
            "TVHTML5_SIMPLY_EMBEDDED_PLAYER", 85, "2.0",
            "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
            mapOf("clientScreen" to "EMBED"),
            sendOriginHeaders = true,
            thirdPartyEmbedUrl = "https://www.youtube.com/",
        )

        private val ANDROID_VR = Client(
            "ANDROID_VR", 28, "1.61.48",
            "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 3", "androidSdkVersion" to 32, "osName" to "Android", "osVersion" to "12L"),
            sendOriginHeaders = false,
            apiHost = "https://youtubei.googleapis.com",
        )

        private val ANDROID = Client(
            "ANDROID", 3, "20.10.38",
            "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip",
            mapOf("androidSdkVersion" to 34, "osName" to "Android", "osVersion" to "14"),
            sendOriginHeaders = false,
            apiHost = "https://youtubei.googleapis.com",
        )

        private val IOS = Client(
            "IOS", 5, "21.26.4",
            "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2", "osName" to "iPhone", "osVersion" to "18.3.2.22D82"),
            sendOriginHeaders = false,
            apiHost = "https://youtubei.googleapis.com",
        )

        // Clients without a JavaScript player, newest working first (interleaving youtubei.googleapis.com and
        // www.youtube.com so a throttled/flaky host immediately fails over to the alternate host).
        private val CLIENTS = listOf(
            ANDROID_VR,
            VISIONOS,
            ANDROID,
            IOS,
            TV_EMBEDDED,
        )

        // Metadata endpoints interleave www.youtube.com (VISIONOS/WEB) with youtubei.googleapis.com (ANDROID_VR/ANDROID).
        private val META_CLIENTS = listOf(VISIONOS, ANDROID_VR, WEB, ANDROID, MWEB, IOS)

        fun thumbnail(videoId: String) = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        /** Recognizes youtube.com/watch, youtu.be, shorts, live, music.youtube.com, playlist and channel links. */
        fun parseUrl(text: String): YouTubeRef? {
            val url = text.trim().let { if (it.startsWith("http")) it else "https://$it" }.toHttpUrlOrNull() ?: return null
            val host = url.host.removePrefix("www.").removePrefix("m.").removePrefix("music.")
            val list = url.queryParameter("list")?.takeIf { ID.matches(it) }
            val first = url.pathSegments.firstOrNull().orEmpty()
            val video = when (host) {
                "youtu.be" -> first
                "youtube.com", "youtube-nocookie.com" -> when {
                    first == "watch" -> url.queryParameter("v")
                    first in setOf("shorts", "live", "embed", "v") -> url.pathSegments.getOrNull(1)
                    first == "playlist" -> null
                    list == null && (first.startsWith("@") || first in setOf("channel", "c", "user")) -> {
                        val name = if (first.startsWith("@")) first else url.pathSegments.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
                        val path = if (first.startsWith("@")) name else "$first/$name"
                        return YouTubeRef(null, null, "https://www.youtube.com/$path")
                    }
                    else -> return null
                }
                else -> return null
            }?.takeIf { ID.matches(it) }
            if (video == null && list == null) return null
            return YouTubeRef(video, list)
        }

        internal fun playlistTitle(page: JsonElement): String? =
            findAll(page, "playlistHeaderRenderer").firstNotNullOfOrNull { text(it["title"]) }
                ?: findAll(page, "playlistMetadataRenderer").firstNotNullOfOrNull { it.str("title") }
                ?: findAll(page, "pageHeaderViewModel").firstNotNullOfOrNull { it.obj("title")?.obj("dynamicTextViewModel")?.obj("text")?.str("content") }

        private fun playlistAuthor(page: JsonElement): String? =
            findAll(page, "playlistHeaderRenderer").firstNotNullOfOrNull { text(it["ownerText"]) }
                ?: findAll(page, "pageHeaderViewModel").firstNotNullOfOrNull { header ->
                    findAll(header, "avatarStackViewModel").firstNotNullOfOrNull { it.obj("text")?.str("content") }?.removePrefix("by ")?.trim()
                }
                ?: findAll(page, "videoOwnerRenderer").firstNotNullOfOrNull { text(it["title"]) }

        /** The token of the next page, in the newer (`continuationCommand`) or older (`nextContinuationData`) form. */
        internal fun continuation(page: JsonElement): String? =
            findAll(page, "continuationCommand").firstNotNullOfOrNull { it.str("token") }
                ?: findAll(page, "nextContinuationData").firstNotNullOfOrNull { it.str("continuation") }

        private fun bestThumbnail(o: JsonObject): String? =
            ((o["thumbnail"] as? JsonObject)?.get("thumbnails") as? JsonArray)?.lastOrNull()?.let { (it as? JsonObject)?.str("url") }
                ?.let { if (it.startsWith("//")) "https:$it" else it }

        private val ID = Regex("[A-Za-z0-9_-]{6,64}")

        /**
         * Playable streams of a player response, best first:
         * - audio-only mode ([preferVideo] == false): audio-only (AAC, then Opus), 360p mp4 with sound, HLS.
         * - video mode ([preferVideo] == true): HLS, paired adaptive video/mp4 + audio/mp4, muxed (720p/360p), audio-only.
         */
        private const val MAX_PROBES_PER_CLIENT = 2

        internal fun candidates(
            response: JsonObject,
            headers: Map<String, String>,
            preferVideo: Boolean = false,
            dataSaver: Boolean = false,
        ): List<YouTubeStream> {
            val streaming = response.obj("streamingData") ?: return emptyList()
            fun formats(key: String) = (streaming[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.filter { it.str("url") != null }
            val adaptive = formats("adaptiveFormats")
            val audioRaw = originalLanguage(adaptive.filter { it.str("mimeType")?.startsWith("audio/") == true })
                // DRC tracks are quieter copies; ExoPlayer plays mp4 everywhere, webm/opus since Android 5.
                .filter { it.str("xtags")?.contains("drc") != true }
            val audioSorted = if (dataSaver) {
                // On mobile data saver, prefer Opus (transparent for speech at ~48-70 kbps) and lower bitrates first.
                audioRaw.sortedWith(
                    compareByDescending<JsonObject> { it.str("mimeType")?.startsWith("audio/webm") == true }
                        .thenBy { val br = it["bitrate"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE; if (br in 40_000..96_000) 0 else 1 }
                        .thenBy { it["bitrate"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE },
                )
            } else {
                audioRaw.sortedWith(
                    compareByDescending<JsonObject> { it.str("mimeType")!!.startsWith("audio/mp4") }
                        .thenByDescending { it["bitrate"]?.jsonPrimitive?.intOrNull ?: 0 },
                )
            }
            val audio = audioSorted
                .map {
                    YouTubeStream(
                        url = it.str("url")!!,
                        mimeType = it.str("mimeType")?.substringBefore(';'),
                        isHls = false,
                        headers = headers,
                        contentLength = it.str("contentLength")?.toLongOrNull(),
                        hasVideo = false,
                    )
                }
            val hls = listOfNotNull(
                streaming.str("hlsManifestUrl")?.let {
                    YouTubeStream(it, "application/x-mpegURL", true, headers, hasVideo = true)
                },
            )
            if (!preferVideo) {
                if (dataSaver) return audio
                val muxed = formats("formats").filter { it["itag"]?.jsonPrimitive?.intOrNull == 18 }
                    .map { YouTubeStream(it.str("url")!!, "video/mp4", false, headers, hasVideo = true, videoHeight = 360) }
                return audio + muxed + hls
            }
            val bestAudioMp4 = audio.firstOrNull { it.mimeType?.startsWith("audio/mp4") == true }
            val paired = if (bestAudioMp4 != null) {
                val rawVideo = adaptive.filter {
                    val mime = it.str("mimeType").orEmpty()
                    val height = it["height"]?.jsonPrimitive?.intOrNull
                    mime.startsWith("video/mp4") && (height == null || height <= 1080)
                }
                val hasAvc1 = rawVideo.any { it.str("mimeType")?.contains("avc1", ignoreCase = true) == true }
                val filteredVideo = if (hasAvc1) {
                    rawVideo.filter {
                        val mime = it.str("mimeType").orEmpty()
                        !mime.contains("av01", ignoreCase = true) &&
                            !mime.contains("dvh", ignoreCase = true) &&
                            !mime.contains("dvhe", ignoreCase = true) &&
                            !mime.contains("dolby", ignoreCase = true)
                    }
                } else {
                    rawVideo
                }
                filteredVideo
                    .sortedWith(
                        compareBy<JsonObject> { if (hasAvc1 && it.str("mimeType")?.contains("avc1", ignoreCase = true) != true) 1 else 0 }
                            .thenBy { videoHeightRank(it["height"]?.jsonPrimitive?.intOrNull) }
                            .thenByDescending { it["height"]?.jsonPrimitive?.intOrNull ?: 0 }
                            .thenByDescending { it["bitrate"]?.jsonPrimitive?.intOrNull ?: 0 },
                    )
                    .map { video ->
                        val height = video["height"]?.jsonPrimitive?.intOrNull
                        YouTubeStream(
                            url = bestAudioMp4.url,
                            mimeType = bestAudioMp4.mimeType,
                            isHls = false,
                            headers = headers,
                            contentLength = bestAudioMp4.contentLength,
                            videoUrl = video.str("url")!!,
                            hasVideo = true,
                            videoHeight = height,
                        )
                    }
            } else {
                emptyList()
            }
            val muxedVideo = formats("formats")
                .filter { it["itag"]?.jsonPrimitive?.intOrNull in setOf(22, 18) }
                .sortedBy { if (it["itag"]?.jsonPrimitive?.intOrNull == 22) 0 else 1 }
                .map {
                    val itag = it["itag"]?.jsonPrimitive?.intOrNull
                    val height = it["height"]?.jsonPrimitive?.intOrNull ?: if (itag == 22) 720 else 360
                    YouTubeStream(
                        url = it.str("url")!!,
                        mimeType = "video/mp4",
                        isHls = false,
                        headers = headers,
                        contentLength = it.str("contentLength")?.toLongOrNull(),
                        hasVideo = true,
                        videoHeight = height,
                    )
                }
            return hls + paired + muxedVideo + audio
        }

        private fun videoHeightRank(height: Int?): Int = when (height) {
            720 -> 0
            1080 -> 1
            480 -> 2
            360 -> 3
            null -> 5
            else -> 4
        }

        /**
         * Videos with several audio languages (uploaded or automatic dubs) list each as its own formats; the default
         * one is the original voice, which an audiobook wants rather than a dub.
         */
        private fun originalLanguage(formats: List<JsonObject>): List<JsonObject> {
            if (formats.none { it.obj("audioTrack") != null }) return formats
            fun flag(f: JsonObject) = f.obj("audioTrack")?.get("audioIsDefault")?.jsonPrimitive?.booleanOrNull == true
            fun original(f: JsonObject) = f.obj("audioTrack")?.str("displayName")?.contains("original", ignoreCase = true) == true
            return formats.filter(::flag).ifEmpty { formats.filter(::original) }.ifEmpty { formats }
        }

        /**
         * The chapters YouTube shows on the progress bar (written by the uploader or generated), from a `next`
         * response: the player bar's markers map, else the chapters panel.
         */
        internal fun parseChapters(next: JsonElement): List<AudioChapter> {
            val fromBar = findAll(next, "multiMarkersPlayerBarRenderer").flatMap { bar ->
                (bar["markersMap"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                    .filter { it.str("key") in CHAPTER_KEYS }
                    .flatMap { findAll(it, "chapterRenderer") }
                    .mapNotNull { c ->
                        val start = c["timeRangeStartMillis"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                        AudioChapter(text(c["title"]) ?: return@mapNotNull null, start)
                    }
            }
            val chapters = fromBar.ifEmpty {
                findAll(next, "engagementPanelSectionListRenderer")
                    .filter { p -> (p.str("panelIdentifier") ?: p.str("targetId")).orEmpty().let { "description-chapters" in it || "auto-chapters" in it } }
                    .flatMap { findAll(it, "macroMarkersListItemRenderer") }
                    .mapNotNull { m ->
                        val start = findAll(m, "watchEndpoint").firstNotNullOfOrNull { it["startTimeSeconds"]?.jsonPrimitive?.longOrNull }?.times(1000)
                            ?: text(m["timeDescription"])?.let(ChapterMarks::parseTime) ?: return@mapNotNull null
                        AudioChapter(text(m["title"]) ?: return@mapNotNull null, start)
                    }
            }
            val sorted = chapters.distinctBy { it.startMs }.sortedBy { it.startMs }
            return if (sorted.size >= 2 && sorted.first().startMs == 0L) sorted else emptyList()
        }

        /** Title and description of a video from a `next` response (when the player refused to answer). */
        internal fun parseNextDetails(next: JsonElement): Pair<String?, String?> {
            val title = findAll(next, "videoPrimaryInfoRenderer").firstNotNullOfOrNull { text(it["title"]) }
            val description = findAll(next, "videoSecondaryInfoRenderer").firstNotNullOfOrNull { it.obj("attributedDescription")?.str("content") }
            return title to description
        }

        private val CHAPTER_KEYS = setOf("DESCRIPTION_CHAPTERS", "AUTO_CHAPTERS")

        internal fun parsePlaylistVideos(page: JsonElement): List<AudioTrack> {
            val classic = findAll(page, "playlistVideoRenderer").mapNotNull { r ->
                val id = r.str("videoId") ?: return@mapNotNull null
                if (r["isPlayable"]?.jsonPrimitive?.contentOrNull == "false") return@mapNotNull null
                val length = r.str("lengthSeconds")?.toLongOrNull()
                val title = text(r["title"]) ?: id
                // "[Deleted video]" and "[Private video]" entries have no length and cannot play.
                if (length == null && title.startsWith("[") && title.endsWith("]")) return@mapNotNull null
                AudioTrack(title, AudiobookManifest.youtubeUri(id), (length ?: 0) * 1000)
            }
            val lockups = findAll(page, "lockupViewModel").mapNotNull { r ->
                if (r.str("contentType")?.contains("VIDEO") != true) return@mapNotNull null
                val id = r.str("contentId") ?: return@mapNotNull null
                val title = r.obj("metadata")?.obj("lockupMetadataViewModel")?.obj("title")?.str("content") ?: id
                // The length is only written on the thumbnail's badge ("12:34").
                val length = findAll(r, "thumbnailBadgeViewModel").firstNotNullOfOrNull { b -> b.str("text")?.trim()?.let(ChapterMarks::parseTime) } ?: 0
                AudioTrack(title, AudiobookManifest.youtubeUri(id), length)
            }
            return classic + lockups
        }

        /**
         * Videos and playlists of a search page in page order: compact renderers (visionOS client), full ones and the
         * newer lockups (web). Live streams (no length), Shorts and entries without a title are left out.
         */
        internal fun parseSearch(page: JsonElement): List<YouTubeResult> {
            val out = LinkedHashMap<Pair<Boolean, String>, YouTubeResult>()
            walk(page, setOf("videoRenderer", "compactVideoRenderer", "playlistRenderer", "compactPlaylistRenderer", "lockupViewModel")) { key, o ->
                val r = when (key) {
                    "videoRenderer", "compactVideoRenderer" -> o.str("videoId")?.let { id ->
                        val length = text(o["lengthText"])?.let(ChapterMarks::parseTime) ?: return@let null
                        YouTubeResult(
                            id = id, isPlaylist = false, title = text(o["title"]) ?: return@let null,
                            author = text(o["shortBylineText"]) ?: text(o["longBylineText"]) ?: text(o["ownerText"]),
                            thumbnailUrl = thumbnail(id), durationMs = length,
                        )
                    }
                    "playlistRenderer", "compactPlaylistRenderer" -> o.str("playlistId")?.let { id ->
                        val firstVideo = findAll(o, "watchEndpoint").firstNotNullOfOrNull { it.str("videoId") }
                        YouTubeResult(
                            id = id, isPlaylist = true, title = text(o["title"]) ?: return@let null,
                            author = text(o["shortBylineText"]) ?: text(o["longBylineText"]),
                            thumbnailUrl = bestThumbnail(o) ?: findAll(o, "thumbnailRenderer").firstNotNullOfOrNull(::bestThumbnail) ?: firstVideo?.let(::thumbnail),
                            videoCount = (text(o["videoCountShortText"]) ?: o.str("videoCount"))?.filter(Char::isDigit)?.toIntOrNull(),
                        )
                    }
                    else -> o.str("contentId")?.let { id ->
                        val type = o.str("contentType").orEmpty()
                        if ("PLAYLIST" !in type && "VIDEO" !in type) return@let null
                        val meta = o.obj("metadata")?.obj("lockupMetadataViewModel")
                        val title = meta?.obj("title")?.str("content") ?: return@let null
                        val author = meta.let { findAll(it, "contentMetadataViewModel").firstOrNull() }
                            ?.let { (it["metadataRows"] as? JsonArray)?.firstOrNull() as? JsonObject }
                            ?.let { (it["metadataParts"] as? JsonArray)?.firstOrNull() as? JsonObject }
                            ?.obj("text")?.str("content")
                        val badge = findAll(o, "thumbnailBadgeViewModel").firstNotNullOfOrNull { it.str("text") }
                        if ("PLAYLIST" in type) {
                            val image = findAll(o, "thumbnailViewModel").firstNotNullOfOrNull { t ->
                                ((t.obj("image")?.get("sources") as? JsonArray)?.firstOrNull() as? JsonObject)?.str("url")
                            }
                            YouTubeResult(id, true, title, author, image, videoCount = badge?.filter(Char::isDigit)?.toIntOrNull())
                        } else {
                            val length = badge?.trim()?.let(ChapterMarks::parseTime) ?: return@let null
                            YouTubeResult(id, false, title, author, thumbnail(id), durationMs = length)
                        }
                    }
                }
                if (r != null) out.putIfAbsent(r.isPlaylist to r.id, r)
            }
            return out.values.toList()
        }

        /** When a stream address stops working (its `expire` parameter), or 0 when it does not say. */
        fun expiresAt(url: String): Long {
            val http = url.toHttpUrlOrNull() ?: return 0
            val seconds = http.queryParameter("expire")?.toLongOrNull()
                ?: http.pathSegments.indexOf("expire").takeIf { it >= 0 }?.let { http.pathSegments.getOrNull(it + 1)?.toLongOrNull() }
            return (seconds ?: 0) * 1000
        }

        private fun walk(root: JsonElement, keys: Set<String>, onMatch: (String, JsonObject) -> Unit) {
            when (root) {
                is JsonObject -> root.forEach { (k, v) ->
                    if (k in keys && v is JsonObject) onMatch(k, v) else walk(v, keys, onMatch)
                }
                is JsonArray -> root.forEach { walk(it, keys, onMatch) }
                else -> Unit
            }
        }

        /** Every object stored under [key] anywhere in [root]. */
        internal fun findAll(root: JsonElement, key: String): List<JsonObject> {
            val out = mutableListOf<JsonObject>()
            fun walk(e: JsonElement) {
                when (e) {
                    is JsonObject -> e.forEach { (k, v) ->
                        if (k == key && v is JsonObject) out += v
                        walk(v)
                    }
                    is JsonArray -> e.forEach(::walk)
                    is JsonPrimitive -> Unit
                }
            }
            walk(root)
            return out
        }

        /** Text of a `{simpleText}` or `{runs: [{text}]}` object. */
        private fun text(e: JsonElement?): String? {
            val o = e as? JsonObject ?: return null
            return o.str("simpleText") ?: (o["runs"] as? JsonArray)?.joinToString("") { (it as? JsonObject)?.str("text").orEmpty() }?.takeIf { it.isNotBlank() }
        }

        private fun JsonObject.str(key: String): String? = (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
        private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    }
}
