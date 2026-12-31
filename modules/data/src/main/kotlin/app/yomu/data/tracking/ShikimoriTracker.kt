package app.yomu.data.tracking

import app.yomu.domain.catalog.DiscoverOrder
import app.yomu.domain.model.RelatedTitle
import app.yomu.domain.model.TrackerPage
import app.yomu.domain.model.TrackerPerson
import app.yomu.domain.model.TrackerRecommendation
import app.yomu.domain.model.TrackerSection
import app.yomu.domain.model.TrackerTitleDetails
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import app.yomu.domain.tracking.TrackTitleLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale

/**
 * Shikimori: REST API, OAuth authorization code with the application secret; tokens live a day and are refreshed.
 * Manga and ranobe (light novels) are both "Manga" in the user's rates.
 */
class ShikimoriTracker(
    store: TrackerStore,
    keys: TrackerKeys,
    client: () -> OkHttpClient,
    private val baseUrl: String = "https://shikimori.io",
    private val titleLanguage: suspend () -> TrackTitleLanguage = { TrackTitleLanguage.AUTO },
) : Tracker(TrackService.SHIKIMORI, store, keys, client) {
    override val redirectHost = "shikimori-auth"
    override val needsSecret = true

    override fun authUrl(state: String): String {
        val verifier = newPkceVerifier()
        return "$baseUrl/oauth/authorize".toHttpUrl().newBuilder()
            .addQueryParameter("client_id", clientId())
            .addQueryParameter("redirect_uri", redirectUri)
            .addQueryParameter("response_type", "code")
            .addQueryParameter("scope", "user_rates")
            .addQueryParameter("state", state)
            .addQueryParameter("code_challenge", codeChallenge(verifier))
            .addQueryParameter("code_challenge_method", "S256")
            .build().toString()
    }

    override suspend fun finishLogin(redirect: String) {
        requireRedirectState(redirect)
        val p = redirectParams(redirect)
        val code = p["code"] ?: throw TrackerException("Shikimori: ${p["error_description"] ?: p["error"] ?: "no code in the answer"}")
        val verifier = store.extra(service, "verifier") ?: throw TrackerException("Shikimori: start signing in again")
        store.setExtra(service, "verifier", null)
        val tokens = tokenRequest(
            FormBody.Builder().add("grant_type", "authorization_code").add("code", code).add("redirect_uri", redirectUri),
            verifier,
        )
        val profile = Request.Builder().url("$baseUrl/api/users/whoami")
            .header("User-Agent", USER_AGENT).header("Authorization", "Bearer ${tokens.access}").build()
        val me = json.parseToJsonElement(execute(profile)!!)
        val id = me["id"].long()?.takeIf { it > 0 } ?: throw TrackerException("Shikimori: invalid account ID")
        store.saveAccount(service, tokens.access, tokens.refresh, tokens.expiresAt, id, me["nickname"].str())
    }

    private suspend fun tokenRequest(form: FormBody.Builder, verifier: String? = null): OAuthTokens {
        if (verifier != null) form.add("code_verifier", verifier)
        val body = form.add("client_id", clientId()).add("client_secret", clientSecret()).build()
        val text = execute(Request.Builder().url("$baseUrl/oauth/token").header("User-Agent", USER_AGENT).post(body).build())!!
        return parseOAuthTokens(text)
    }

    /** Renews the access token, unless a request made at the same time already did (see [refreshOnce]). */
    private suspend fun refresh(staleToken: String?) = refreshOnce(staleToken) {
        val refresh = store.refreshToken(service) ?: throw TrackerException("Shikimori: sign in again", unauthorized = true)
        try {
            val tokens = tokenRequest(FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", refresh))
            store.saveTokens(service, tokens.access, tokens.refresh, tokens.expiresAt)
        } catch (e: TrackerException) {
            // A server error or a broken answer is tried again later; only a refused refresh token signs out.
            if (!e.refused) throw e
            throw TrackerException("Shikimori: sign in again", unauthorized = true, cause = e)
        }
    }

    private suspend fun send(spec: Request.Builder.() -> Request.Builder, allowNotFound: Boolean = false, authorized: Boolean = true): String? {
        val expires = store.expiresAt(service)
        if (authorized && expires > 0 && expires < System.currentTimeMillis() + 60_000) refresh(store.token(service))
        val used = store.token(service)
        fun build() = Request.Builder().header("User-Agent", USER_AGENT).apply { if (authorized) header("Authorization", "Bearer ${token()}") }.spec().build()
        val first = runCatching { execute(build(), allowNotFound) }
        val e = first.exceptionOrNull()
        if (e is CancellationException) throw e
        if (authorized && e is TrackerException && e.unauthorized && store.refreshToken(service) != null) {
            refresh(used)
            return execute(build(), allowNotFound)
        }
        return first.getOrThrow()
    }

    private suspend fun get(url: String, allowNotFound: Boolean = false, authorized: Boolean = true) = send({ url(url).get() }, allowNotFound, authorized)

    override suspend fun search(query: String): List<TrackSearchResult> = coroutineScope {
        val q = query.take(100)
        val lists = listOf("mangas", "ranobe").map { kind ->
            async {
                val url = "$baseUrl/api/$kind".toHttpUrl().newBuilder().addQueryParameter("search", q).addQueryParameter("limit", "20").build().toString()
                try {
                    Result.success(json.parseToJsonElement(get(url, authorized = false)!!).list())
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    Result.failure(error)
                }
            }
        }.map { it.await() }
        val lang = titleLanguage()
        val results = lists.flatMap { it.getOrNull().orEmpty() }.mapNotNull { parseSearchItem(it, lang) }.distinctBy { it.remoteId }
        if (results.isEmpty()) lists.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
        results
    }

    /** Public unauthenticated catalog query used as fallback when AniList Discover cannot be reached. */
    suspend fun browseDiscoverPage(
        order: DiscoverOrder,
        allowAdult: Boolean = false,
        page: Int = 1,
    ): TrackerPage<TrackSearchResult> {
        val shikiOrder = when (order) {
            DiscoverOrder.TRENDING -> "popularity"
            DiscoverOrder.POPULAR -> "ranked"
            DiscoverOrder.NEW -> "aired_on"
        }
        val url = "$baseUrl/api/mangas".toHttpUrl().newBuilder()
            .addQueryParameter("order", shikiOrder)
            .addQueryParameter("limit", DISCOVER_PAGE_SIZE.toString())
            .addQueryParameter("page", page.coerceAtLeast(1).toString())
            .addQueryParameter("censored", if (allowAdult) "false" else "true")
            .build()
            .toString()
        val body = get(url, authorized = false) ?: return TrackerPage()
        val lang = titleLanguage()
        val items = json.parseToJsonElement(body).list().mapNotNull { parseSearchItem(it, lang) }.distinctBy { it.remoteId }
        return TrackerPage(items, hasMore = items.size >= DISCOVER_PAGE_SIZE)
    }

    /** Public manga/ranobe details without an account, including characters, staff, related titles and recommendations. */
    suspend fun titleDetails(remoteId: Long): TrackerTitleDetails? {
        val (kind, m) = detailsWithKind(remoteId) ?: return null
        val id = m["id"].long() ?: remoteId
        val russian = m["russian"].str()?.ifBlank { null }
        val name = m["name"].str()?.ifBlank { null }.orEmpty()
        val lang = titleLanguage()
        val preferRu = lang == TrackTitleLanguage.RUSSIAN || (lang == TrackTitleLanguage.AUTO && Locale.getDefault().language == "ru")
        val main = lang.pick(romaji = name, english = name, russian = russian, preferred = if (preferRu) russian else name).orEmpty()
        if (main.isBlank()) return null
        val alt = listOfNotNull(russian, name).distinct().filter { it != main }
        val tags = (m["genres"].list() + m["tags"].list()).mapNotNull { g ->
            val r = if (preferRu) g["russian"].str()?.ifBlank { null } else null
            r ?: g["name"].str()?.ifBlank { null }
        }.distinct()
        val score = m["score"].str()?.toFloatOrNull()?.takeIf { it > 0f }?.let { (it * 10f).coerceIn(0f, 100f) }
        val chapters = m["chapters"].int()?.takeIf { it > 0 }
        val volumes = m["volumes"].int()?.takeIf { it > 0 }
        val popularity = m["rates_statuses_stats"].list().sumOf { it["value"].int() ?: 0 }.takeIf { it > 0 }

        val (rolesJson, similarJson, relatedJson) = coroutineScope {
            suspend fun fetchOptional(path: String): JsonElement? = try {
                get("$baseUrl/api/$kind/$id/$path", allowNotFound = true, authorized = false)
                    ?.let(json::parseToJsonElement)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
            val rolesDef = async { fetchOptional("roles") }
            val similarDef = async { fetchOptional("similar") }
            val relatedDef = async { fetchOptional("related") }
            Triple(rolesDef.await(), similarDef.await(), relatedDef.await())
        }

        val characters = mutableListOf<TrackerPerson>()
        val staff = mutableListOf<TrackerPerson>()
        rolesJson?.list().orEmpty().forEach { entry ->
            val roleList = if (preferRu) {
                entry["roles_russian"].list().mapNotNull { it.str()?.ifBlank { null } }
                    .ifEmpty { entry["roles"].list().mapNotNull { it.str()?.ifBlank { null } } }
            } else {
                entry["roles"].list().mapNotNull { it.str()?.ifBlank { null } }
            }
            val role = roleList.joinToString(", ").ifBlank { null }
            val ch = entry["character"]
            val chId = ch["id"].long()
            if (chId != null) {
                val chRu = ch["russian"].str()?.ifBlank { null }
                val chEn = ch["name"].str()?.ifBlank { null }
                val chName = if (preferRu) (chRu ?: chEn) else (chEn ?: chRu)
                if (!chName.isNullOrBlank()) {
                    val img = ch["image"]["original"].str() ?: ch["image"]["preview"].str()
                    characters += TrackerPerson(
                        id = chId,
                        name = chName,
                        imageUrl = img?.let(::absolute),
                        role = role,
                        nativeName = chEn.takeIf { it != chName },
                        siteUrl = ch["url"].str()?.let(::absolute),
                    )
                }
            }
            val p = entry["person"]
            val pId = p["id"].long()
            if (pId != null) {
                val pRu = p["russian"].str()?.ifBlank { null }
                val pEn = p["name"].str()?.ifBlank { null }
                val pName = if (preferRu) (pRu ?: pEn) else (pEn ?: pRu)
                if (!pName.isNullOrBlank()) {
                    val img = p["image"]["original"].str() ?: p["image"]["preview"].str()
                    staff += TrackerPerson(
                        id = pId,
                        name = pName,
                        imageUrl = img?.let(::absolute),
                        role = role,
                        nativeName = pEn.takeIf { it != pName },
                        siteUrl = p["url"].str()?.let(::absolute),
                    )
                }
            }
        }

        val recommendations = similarJson?.list().orEmpty().take(24).mapNotNull { s ->
            val sid = s["id"].long() ?: return@mapNotNull null
            val sRu = s["russian"].str()?.ifBlank { null }
            val sEn = s["name"].str()?.ifBlank { null }
            val sTitle = if (preferRu) (sRu ?: sEn) else (sEn ?: sRu)
            if (sTitle.isNullOrBlank()) return@mapNotNull null
            val img = s["image"]["original"].str() ?: s["image"]["preview"].str()
            TrackerRecommendation(
                id = sid,
                title = sTitle,
                coverUrl = img?.let(::absolute),
                url = absolute(s["url"].str() ?: "/mangas/$sid"),
            )
        }

        val relatedManga = mutableListOf<RelatedTitle>()
        val relatedAnime = mutableListOf<RelatedTitle>()
        relatedJson?.list().orEmpty().forEach { rel ->
            val relation = (if (preferRu) rel["relation_russian"].str()?.ifBlank { null } else null)
                ?: rel["relation"].str()?.ifBlank { null }
                ?: return@forEach
            val mangaNode = rel["manga"]
            val mangaId = mangaNode["id"].long()
            if (mangaId != null) {
                val rRu = mangaNode["russian"].str()?.ifBlank { null }
                val rEn = mangaNode["name"].str()?.ifBlank { null }
                val rTitle = if (preferRu) (rRu ?: rEn) else (rEn ?: rRu)
                if (!rTitle.isNullOrBlank()) {
                    val img = mangaNode["image"]["original"].str() ?: mangaNode["image"]["preview"].str()
                    relatedManga += RelatedTitle(
                        relation = relation,
                        id = mangaId,
                        title = rTitle,
                        coverUrl = img?.let(::absolute),
                        url = absolute(mangaNode["url"].str() ?: "/mangas/$mangaId"),
                    )
                }
            }
            val animeNode = rel["anime"]
            val animeId = animeNode["id"].long()
            if (animeId != null) {
                val aRu = animeNode["russian"].str()?.ifBlank { null }
                val aEn = animeNode["name"].str()?.ifBlank { null }
                val aTitle = if (preferRu) (aRu ?: aEn) else (aEn ?: aRu)
                if (!aTitle.isNullOrBlank()) {
                    val img = animeNode["image"]["original"].str() ?: animeNode["image"]["preview"].str()
                    relatedAnime += RelatedTitle(
                        relation = relation,
                        id = animeId,
                        title = aTitle,
                        coverUrl = img?.let(::absolute),
                        url = absolute(animeNode["url"].str() ?: "/animes/$animeId"),
                    )
                }
            }
        }

        val sections = buildSet {
            if (characters.isNotEmpty()) add(TrackerSection.CHARACTERS)
            if (staff.isNotEmpty()) add(TrackerSection.STAFF)
            if (recommendations.isNotEmpty()) add(TrackerSection.RECOMMENDATIONS)
        }
        return TrackerTitleDetails(
            service = service,
            id = id,
            title = main,
            altTitles = alt,
            coverUrl = m["image"]["original"].str()?.let(::absolute),
            description = cleanShikimoriDescription(m["description"].str()),
            url = absolute(m["url"].str() ?: "/$kind/$id"),
            format = m["kind"].str()?.uppercase(),
            status = m["status"].str()?.uppercase(),
            year = m["aired_on"].str()?.take(4)?.toIntOrNull(),
            score = score,
            tags = tags,
            sections = sections,
            chapters = chapters,
            volumes = volumes,
            popularity = popularity,
            relatedAnime = relatedAnime.distinctBy { it.id },
            initialRelated = relatedManga.distinctBy { it.id },
            initialCharacters = TrackerPage(characters.distinctBy { it.id }, hasMore = false).takeIf { characters.isNotEmpty() },
            initialStaff = TrackerPage(staff.distinctBy { it.id }, hasMore = false).takeIf { staff.isNotEmpty() },
            initialRecommendations = TrackerPage(recommendations.distinctBy { it.id }, hasMore = false).takeIf { recommendations.isNotEmpty() },
        )
    }

    private fun parseSearchItem(m: JsonElement, lang: TrackTitleLanguage = TrackTitleLanguage.AUTO): TrackSearchResult? {
        val id = m["id"].long() ?: return null
        val russian = m["russian"].str()?.ifBlank { null }
        val name = m["name"].str().orEmpty()
        val score = m["score"].str()?.toFloatOrNull()?.takeIf { it > 0f }?.let { (it * 10f).coerceIn(0f, 100f) }
        val main = lang.pick(romaji = name, english = name, russian = russian, preferred = russian ?: name).orEmpty()
        return TrackSearchResult(
            remoteId = id,
            title = main,
            altTitle = listOfNotNull(russian, name).firstOrNull { it.isNotBlank() && it != main },
            coverUrl = m["image"]["original"].str()?.let(::absolute),
            url = absolute(m["url"].str() ?: "/mangas/$id"),
            format = m["kind"].str()?.uppercase(),
            publishing = m["status"].str()?.uppercase(),
            totalChapters = m["chapters"].int() ?: 0,
            year = m["aired_on"].str()?.take(4)?.toIntOrNull(),
            score = score,
            service = service,
        )
    }

    /** Title and chapter count; ranobe ids answer on their own endpoint. */
    private suspend fun details(remoteId: Long): JsonElement? = detailsWithKind(remoteId)?.second

    private suspend fun detailsWithKind(remoteId: Long): Pair<String, JsonElement>? {
        for (kind in listOf("mangas", "ranobe")) {
            val text = runCatching { get("$baseUrl/api/$kind/$remoteId", allowNotFound = true, authorized = false) }.getOrNull() ?: continue
            return kind to json.parseToJsonElement(text)
        }
        return null
    }

    override suspend fun find(remoteId: Long): TrackEntry? {
        val url = "$baseUrl/api/v2/user_rates".toHttpUrl().newBuilder()
            .addQueryParameter("user_id", store.userId(service).toString())
            .addQueryParameter("target_id", remoteId.toString())
            .addQueryParameter("target_type", "Manga")
            .build().toString()
        val rate = json.parseToJsonElement(get(url)!!).list().firstOrNull() ?: return null
        val d = details(remoteId)
        return entry(rate, remoteId, d)
    }

    override suspend fun save(entry: TrackEntry): TrackEntry {
        val body = buildJsonObject {
            putJsonObject("user_rate") {
                if (entry.libraryId == 0L) {
                    put("user_id", store.userId(service))
                    put("target_id", entry.remoteId)
                    put("target_type", "Manga")
                }
                put("status", statusName(entry.status))
                put("chapters", entry.lastChapterRead.toInt())
                put("score", entry.score.toInt().coerceIn(0, 10))
            }
        }.toString().toRequestBody(JSON)
        val text = if (entry.libraryId == 0L) {
            send({ url("$baseUrl/api/v2/user_rates").post(body) })!!
        } else {
            send({ url("$baseUrl/api/v2/user_rates/${entry.libraryId}").patch(body) })!!
        }
        val rate = json.parseToJsonElement(text)
        return entry(rate, entry.remoteId, null).copy(title = entry.title, url = entry.url, totalChapters = entry.totalChapters, startedAt = entry.startedAt, finishedAt = entry.finishedAt)
    }

    override suspend fun delete(entry: TrackEntry) {
        val id = entry.libraryId.takeIf { it > 0 } ?: find(entry.remoteId)?.libraryId ?: return
        send({ url("$baseUrl/api/v2/user_rates/$id").delete() }, allowNotFound = true)
    }

    override suspend fun fetchUserLibrary(): List<TrackEntry> {
        val uid = store.userId(service).takeIf { it > 0 } ?: throw TrackerException("Shikimori: account ID missing", unauthorized = true)
        val out = ArrayList<TrackEntry>()
        for (page in 1..MAX_LIBRARY_PAGES) {
            val url = "$baseUrl/api/v2/user_rates".toHttpUrl().newBuilder()
                .addQueryParameter("user_id", uid.toString())
                .addQueryParameter("target_type", "Manga")
                .addQueryParameter("limit", LIBRARY_PAGE_SIZE.toString())
                .addQueryParameter("page", page.toString())
                .build().toString()
            val rates = json.parseToJsonElement(get(url)!!).list()
            rates.forEach { rate ->
                val remoteId = rate["target_id"].long()?.takeIf { it > 0 } ?: return@forEach
                val embedded = rate["manga"] ?: rate["target"]
                out += entry(rate, remoteId, embedded)
            }
            if (rates.size < LIBRARY_PAGE_SIZE) break
        }
        return out.distinctBy { it.remoteId }
    }

    private fun entry(rate: JsonElement, remoteId: Long, details: JsonElement?): TrackEntry {
        val name = details["russian"].str()?.ifBlank { null } ?: details["name"].str().orEmpty()
        return TrackEntry(
            service = service,
            remoteId = remoteId,
            libraryId = rate["id"].long() ?: 0,
            title = name,
            url = absolute(details["url"].str() ?: "/mangas/$remoteId"),
            status = status(rate["status"].str()),
            score = (rate["score"].int() ?: 0).toFloat(),
            lastChapterRead = (rate["chapters"].int() ?: 0).toFloat(),
            totalChapters = details["chapters"].int() ?: 0,
        )
    }

    private fun absolute(url: String) = if (url.startsWith("http")) url else baseUrl + url

    companion object {
        /** Shikimori asks clients to name themselves. */
        const val USER_AGENT = "Yomu"
        private const val DISCOVER_PAGE_SIZE = 30
        private const val LIBRARY_PAGE_SIZE = 1000
        private const val MAX_LIBRARY_PAGES = 10
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val BBCODE_TAG = Regex("""\[/?[a-zA-Z0-9_=:-]+(?:\s[^\]]*)?]""")

        private fun cleanShikimoriDescription(raw: String?): String? = raw
            ?.replace(BBCODE_TAG, "")
            ?.replace(Regex("\n{3,}"), "\n\n")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        fun statusName(s: TrackStatus) = when (s) {
            TrackStatus.READING -> "watching"
            TrackStatus.PLAN_TO_READ -> "planned"
            TrackStatus.COMPLETED -> "completed"
            TrackStatus.ON_HOLD -> "on_hold"
            TrackStatus.DROPPED -> "dropped"
            TrackStatus.REREADING -> "rewatching"
        }

        fun status(name: String?) = when (name) {
            "planned" -> TrackStatus.PLAN_TO_READ
            "completed" -> TrackStatus.COMPLETED
            "on_hold" -> TrackStatus.ON_HOLD
            "dropped" -> TrackStatus.DROPPED
            "rewatching" -> TrackStatus.REREADING
            else -> TrackStatus.READING
        }
    }
}
