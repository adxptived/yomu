package app.yomu.data.tracking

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
import kotlinx.serialization.json.JsonElement
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** MyAnimeList: REST API v2, OAuth with PKCE (plain challenge, as MAL requires), refresh tokens. */
class MyAnimeListTracker(
    store: TrackerStore,
    keys: TrackerKeys,
    client: () -> OkHttpClient,
    private val apiUrl: String = "https://api.myanimelist.net/v2",
    private val authBase: String = "https://myanimelist.net/v1/oauth2",
    private val titleLanguage: suspend () -> TrackTitleLanguage = { TrackTitleLanguage.AUTO },
) : Tracker(TrackService.MYANIMELIST, store, keys, client) {
    override val redirectHost = "myanimelist-auth"

    override fun authUrl(state: String): String {
        val verifier = newPkceVerifier()
        return "$authBase/authorize".toHttpUrl().newBuilder()
            .addQueryParameter("response_type", "code")
            .addQueryParameter("client_id", clientId())
            .addQueryParameter("code_challenge", verifier)
            .addQueryParameter("code_challenge_method", "plain")
            .addQueryParameter("redirect_uri", redirectUri)
            .addQueryParameter("state", state)
            .build().toString()
    }

    override suspend fun finishLogin(redirect: String) {
        requireRedirectState(redirect)
        val p = redirectParams(redirect)
        val code = p["code"] ?: throw TrackerException("MyAnimeList: ${p["error_description"] ?: p["error"] ?: "no code in the answer"}")
        val verifier = store.extra(service, "verifier") ?: throw TrackerException("MyAnimeList: start signing in again")
        store.setExtra(service, "verifier", null)
        val form = FormBody.Builder()
            .add("client_id", clientId())
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("code_verifier", verifier)
            .add("redirect_uri", redirectUri)
            .build()
        val tokens = requestTokens(form)
        val profile = Request.Builder().url("$apiUrl/users/@me").header("Authorization", "Bearer ${tokens.access}").build()
        val me = json.parseToJsonElement(execute(profile)!!)
        val id = me["id"].long()?.takeIf { it > 0 } ?: throw TrackerException("MyAnimeList: invalid account ID")
        store.saveAccount(service, tokens.access, tokens.refresh, tokens.expiresAt, id, me["name"].str())
    }

    private suspend fun requestTokens(form: FormBody): OAuthTokens =
        parseOAuthTokens(execute(Request.Builder().url("$authBase/token").post(form).build())!!)

    /** Access tokens live about a month; an expired one is renewed with the refresh token. */
    private suspend fun freshToken(): String {
        val expires = store.expiresAt(service)
        if (expires > 0 && expires < System.currentTimeMillis() + 60_000) refresh(store.token(service))
        return token()
    }

    /** Renews the access token, unless a request made at the same time already did (see [refreshOnce]). */
    private suspend fun refresh(staleToken: String?) = refreshOnce(staleToken) {
        val refresh = store.refreshToken(service) ?: throw TrackerException("MyAnimeList: sign in again", unauthorized = true)
        val form = FormBody.Builder().add("client_id", clientId()).add("grant_type", "refresh_token").add("refresh_token", refresh).build()
        try {
            val tokens = requestTokens(form)
            store.saveTokens(service, tokens.access, tokens.refresh, tokens.expiresAt)
        } catch (e: TrackerException) {
            // A server error or a broken answer is tried again later; only a refused refresh token signs out.
            if (!e.refused) throw e
            throw TrackerException("MyAnimeList: sign in again", unauthorized = true, cause = e)
        }
    }

    private suspend fun send(spec: Request.Builder.() -> Request.Builder, allowNotFound: Boolean = false): String? {
        val token = freshToken()
        val first =
            runCatching { execute(Request.Builder().header("Authorization", "Bearer $token").spec().build(), allowNotFound) }
        val e = first.exceptionOrNull()
        if (e is CancellationException) throw e
        if (e is TrackerException && e.unauthorized && store.refreshToken(service) != null) {
            refresh(token)
            return execute(Request.Builder().header("Authorization", "Bearer ${token()}").spec().build(), allowNotFound)
        }
        return first.getOrThrow()
    }

    private suspend fun get(url: String, allowNotFound: Boolean = false) = send({ url(url).get() }, allowNotFound)

    override suspend fun search(query: String): List<TrackSearchResult> {
        val url = "$apiUrl/manga".toHttpUrl().newBuilder()
            .addQueryParameter("q", query.take(64))
            .addQueryParameter("limit", "25")
            .addQueryParameter("nsfw", "true")
            .addQueryParameter("fields", "id,title,alternative_titles,synopsis,num_chapters,main_picture,status,media_type,start_date")
            .build().toString()
        val text = if (loggedIn()) get(url) else execute(Request.Builder().url(url).header("X-MAL-CLIENT-ID", clientId()).build())
        val lang = titleLanguage()
        return json.parseToJsonElement(text!!)["data"].list().mapNotNull { d ->
            val n = d["node"]
            val id = n["id"].long() ?: return@mapNotNull null
            val romaji = n["title"].str()?.ifBlank { null }
            val english = n["alternative_titles"]["en"].str()?.ifBlank { null }
            val native = n["alternative_titles"]["ja"].str()?.ifBlank { null }
            val main = lang.pick(romaji = romaji, english = english, native = native, preferred = romaji).orEmpty()
            TrackSearchResult(
                remoteId = id,
                title = main,
                altTitle = listOfNotNull(english, romaji, native).firstOrNull { it != main },
                coverUrl = n["main_picture"]["large"].str() ?: n["main_picture"]["medium"].str(),
                url = "https://myanimelist.net/manga/$id",
                format = n["media_type"].str(),
                publishing = n["status"].str(),
                totalChapters = n["num_chapters"].int() ?: 0,
                year = n["start_date"].str()?.take(4)?.toIntOrNull(),
                description = n["synopsis"].str(),
            )
        }
    }

    override suspend fun find(remoteId: Long): TrackEntry? {
        val text = get("$apiUrl/manga/$remoteId?fields=id,title,num_chapters,my_list_status{start_date,finish_date}", allowNotFound = true) ?: return null
        val n = json.parseToJsonElement(text)
        val status = n["my_list_status"] ?: return null
        return entry(remoteId, n["title"].str().orEmpty(), n["num_chapters"].int() ?: 0, status)
    }

    override suspend fun save(entry: TrackEntry): TrackEntry {
        val form = FormBody.Builder()
            .add("status", statusName(entry.status))
            .add("is_rereading", (entry.status == TrackStatus.REREADING).toString())
            .add("score", entry.score.toInt().coerceIn(0, 10).toString())
            .add("num_chapters_read", entry.lastChapterRead.toInt().toString())
            .apply {
                dayOf(entry.startedAt)?.let { add("start_date", it.toString()) }
                dayOf(entry.finishedAt)?.let { add("finish_date", it.toString()) }
            }
            .build()
        val text = send({ url("$apiUrl/manga/${entry.remoteId}/my_list_status").put(form) })!!
        val saved = entry(entry.remoteId, entry.title, entry.totalChapters, json.parseToJsonElement(text))
        return saved.copy(startedAt = saved.startedAt.takeIf { it > 0 } ?: entry.startedAt, finishedAt = saved.finishedAt.takeIf { it > 0 } ?: entry.finishedAt)
    }

    override suspend fun delete(entry: TrackEntry) {
        send({ url("$apiUrl/manga/${entry.remoteId}/my_list_status").delete() }, allowNotFound = true)
    }

    override suspend fun fetchUserLibrary(): List<TrackEntry> {
        val out = ArrayList<TrackEntry>()
        var nextUrl: String? = "$apiUrl/users/@me/mangalist".toHttpUrl().newBuilder()
            .addQueryParameter("fields", "list_status{start_date,finish_date},num_chapters")
            .addQueryParameter("limit", LIBRARY_PAGE_SIZE.toString())
            .addQueryParameter("nsfw", "true")
            .build().toString()
        var pages = 0
        val apiOrigin = apiUrl.toHttpUrl().let { "${it.scheme}://${it.host}${if (it.port != 80 && it.port != 443) ":${it.port}" else ""}" }
        while (nextUrl != null && pages++ < MAX_LIBRARY_PAGES) {
            val url = if (nextUrl.startsWith("/")) apiOrigin + nextUrl else nextUrl
            val root = json.parseToJsonElement(get(url)!!)
            root["data"].list().forEach { item ->
                val node = item["node"]
                val id = node["id"].long() ?: return@forEach
                val listStatus = item["list_status"] ?: return@forEach
                out += entry(id, node["title"].str().orEmpty(), node["num_chapters"].int() ?: 0, listStatus)
            }
            nextUrl = root["paging"]["next"].str()?.takeIf { it.isNotBlank() }
        }
        return out.distinctBy { it.remoteId }
    }

    /**
     * The public title page (C3): MAL answers it with a client id and no account, which is also how search works.
     * MAL's v2 has no characters, staff or recommendations, so those sections are simply absent for this provider.
     */
    suspend fun details(remoteId: Long): TrackerTitleDetails? {
        val fields = "id,title,alternative_titles,synopsis,main_picture,media_type,status,start_date,mean,genres,num_volumes,num_chapters,num_list_users,related_manga,related_anime,recommendations,authors{first_name,last_name}"
        val url = "$apiUrl/manga/$remoteId".toHttpUrl().newBuilder()
            .addQueryParameter("fields", fields)
            .build().toString()
        val text = if (loggedIn()) {
            get(url, allowNotFound = true)
        } else {
            execute(Request.Builder().url(url).header("X-MAL-CLIENT-ID", clientId()).build(), allowNotFound = true)
        } ?: return null
        val n = json.parseToJsonElement(text)
        val id = n["id"].long() ?: remoteId
        val romaji = n["title"].str()?.takeIf { it.isNotBlank() }
        val alternative = n["alternative_titles"]
        val english = alternative["en"].str()?.ifBlank { null }
        val native = alternative["ja"].str()?.ifBlank { null }
        val title = titleLanguage().pick(romaji = romaji, english = english, native = native, preferred = romaji) ?: return null
        val alt = buildList {
            romaji?.let(::add)
            english?.let(::add)
            native?.let(::add)
            alternative["synonyms"].list().mapNotNullTo(this) { it.str() }
        }.filter { it.isNotBlank() && it != title }.distinct()
        val staff = n["authors"].list().mapNotNull { entry ->
            val node = entry["node"]
            val pid = node["id"].long() ?: return@mapNotNull null
            val fullName = listOfNotNull(
                node["first_name"].str()?.ifBlank { null },
                node["last_name"].str()?.ifBlank { null },
            ).joinToString(" ").ifBlank { return@mapNotNull null }
            TrackerPerson(
                id = pid,
                name = fullName,
                role = entry["role"].str()?.ifBlank { null },
                siteUrl = "https://myanimelist.net/people/$pid",
            )
        }.distinctBy { it.id }
        val relatedManga = n["related_manga"].list().mapNotNull { rel ->
            val node = rel["node"]
            val rid = node["id"].long() ?: return@mapNotNull null
            val rTitle = node["title"].str()?.ifBlank { null } ?: return@mapNotNull null
            val relation = rel["relation_type_formatted"].str()?.ifBlank { null }
                ?: rel["relation_type"].str()?.ifBlank { null }
                ?: return@mapNotNull null
            RelatedTitle(
                relation = relation,
                id = rid,
                title = rTitle,
                coverUrl = node["main_picture"]["large"].str() ?: node["main_picture"]["medium"].str(),
                url = "https://myanimelist.net/manga/$rid",
            )
        }.distinctBy { it.id }
        val relatedAnime = n["related_anime"].list().mapNotNull { rel ->
            val node = rel["node"]
            val rid = node["id"].long() ?: return@mapNotNull null
            val rTitle = node["title"].str()?.ifBlank { null } ?: return@mapNotNull null
            val relation = rel["relation_type_formatted"].str()?.ifBlank { null }
                ?: rel["relation_type"].str()?.ifBlank { null }
                ?: return@mapNotNull null
            RelatedTitle(
                relation = relation,
                id = rid,
                title = rTitle,
                coverUrl = node["main_picture"]["large"].str() ?: node["main_picture"]["medium"].str(),
                url = "https://myanimelist.net/anime/$rid",
            )
        }.distinctBy { it.id }
        val recommendations = n["recommendations"].list().mapNotNull { rec ->
            val node = rec["node"]
            val rid = node["id"].long() ?: return@mapNotNull null
            val rTitle = node["title"].str()?.ifBlank { null } ?: return@mapNotNull null
            TrackerRecommendation(
                id = rid,
                title = rTitle,
                coverUrl = node["main_picture"]["large"].str() ?: node["main_picture"]["medium"].str(),
                url = "https://myanimelist.net/manga/$rid",
            )
        }.distinctBy { it.id }
        val sections = buildSet {
            if (staff.isNotEmpty()) add(TrackerSection.STAFF)
            if (recommendations.isNotEmpty()) add(TrackerSection.RECOMMENDATIONS)
        }
        return TrackerTitleDetails(
            service = service,
            id = id,
            title = title,
            altTitles = alt,
            coverUrl = n["main_picture"]["large"].str() ?: n["main_picture"]["medium"].str(),
            description = n["synopsis"].str()?.trim()?.takeIf { it.isNotBlank() },
            url = "https://myanimelist.net/manga/$id",
            format = n["media_type"].str(),
            status = n["status"].str(),
            year = n["start_date"].str()?.take(4)?.toIntOrNull(),
            score = n["mean"].float()?.times(10f),
            tags = n["genres"].list().mapNotNull { it["name"].str() },
            sections = sections,
            chapters = n["num_chapters"].int()?.takeIf { it > 0 },
            volumes = n["num_volumes"].int()?.takeIf { it > 0 },
            popularity = n["num_list_users"].int()?.takeIf { it > 0 },
            relatedAnime = relatedAnime,
            initialRelated = relatedManga,
            initialStaff = TrackerPage(staff, hasMore = false).takeIf { staff.isNotEmpty() },
            initialRecommendations = TrackerPage(recommendations, hasMore = false).takeIf { recommendations.isNotEmpty() },
        )
    }

    private fun entry(id: Long, title: String, total: Int, s: JsonElement): TrackEntry {
        val rereading = s["is_rereading"].str() == "true"
        return TrackEntry(
            service = service,
            remoteId = id,
            title = title,
            url = "https://myanimelist.net/manga/$id",
            status = if (rereading) TrackStatus.REREADING else status(s["status"].str()),
            score = (s["score"].int() ?: 0).toFloat(),
            lastChapterRead = (s["num_chapters_read"].int() ?: 0).toFloat(),
            totalChapters = total,
            startedAt = millisOf(s["start_date"].str()),
            finishedAt = millisOf(s["finish_date"].str()),
        )
    }

    companion object {
        private const val LIBRARY_PAGE_SIZE = 100
        private const val MAX_LIBRARY_PAGES = 20

        fun statusName(s: TrackStatus) = when (s) {
            TrackStatus.READING, TrackStatus.REREADING -> "reading"
            TrackStatus.PLAN_TO_READ -> "plan_to_read"
            TrackStatus.COMPLETED -> "completed"
            TrackStatus.ON_HOLD -> "on_hold"
            TrackStatus.DROPPED -> "dropped"
        }

        fun status(name: String?) = when (name) {
            "plan_to_read" -> TrackStatus.PLAN_TO_READ
            "completed" -> TrackStatus.COMPLETED
            "on_hold" -> TrackStatus.ON_HOLD
            "dropped" -> TrackStatus.DROPPED
            else -> TrackStatus.READING
        }
    }
}
