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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder

/** AniList: GraphQL API, implicit OAuth grant (the token lives a year). */
class AniListTracker(
    store: TrackerStore,
    keys: TrackerKeys,
    client: () -> OkHttpClient,
    private val apiUrl: String = "https://graphql.anilist.co",
    private val titleLanguage: suspend () -> TrackTitleLanguage = { TrackTitleLanguage.AUTO },
) : Tracker(TrackService.ANILIST, store, keys, client) {
    override val redirectHost = "anilist-auth"

    // AniList has no secret for user-supplied client ids, so the implicit grant is the only usable flow; it does
    // support state, which is what makes the redirect attributable to a sign-in started here.
    override fun authUrl(state: String) = "https://anilist.co/api/v2/oauth/authorize?client_id=${URLEncoder.encode(clientId(), "UTF-8")}" +
        "&response_type=token&state=${URLEncoder.encode(state, "UTF-8")}"

    override suspend fun finishLogin(redirect: String) {
        requireRedirectState(redirect)
        val p = redirectParams(redirect)
        val token = p["access_token"] ?: throw TrackerException("AniList: ${p["error_description"] ?: p["error"] ?: "no token in the answer"}")
        val expires = p["expires_in"]?.toLongOrNull()?.let { System.currentTimeMillis() + it * 1000 } ?: 0
        val viewer = query("query { Viewer { id name } }", accessToken = token)["Viewer"]
        val id = viewer["id"].long()?.takeIf { it > 0 } ?: throw TrackerException("AniList: invalid account ID")
        store.saveAccount(service, token, null, expires, id, viewer["name"].str())
    }

    private data class CachedGraphQl(val data: JsonElement?, val expiresAtMs: Long)
    private val publicCache = object : LinkedHashMap<String, CachedGraphQl>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedGraphQl>?): Boolean = size > 128
    }
    private val inFlightPublic = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<JsonElement?>>()
    private val dedupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private suspend fun query(
        q: String,
        variables: JsonObject = JsonObject(emptyMap()),
        authorized: Boolean = true,
        accessToken: String? = null,
    ): JsonElement? {
        val payloadStr = buildJsonObject {
            put("query", q)
            put("variables", variables)
        }.toString()
        val isPublic = !authorized && accessToken == null
        if (isPublic) {
            val now = System.currentTimeMillis()
            synchronized(publicCache) {
                publicCache[payloadStr]?.takeIf { it.expiresAtMs > now }?.let { return it.data }
            }
            val existing = inFlightPublic[payloadStr]
            if (existing != null) return existing.await()
            val deferred = kotlinx.coroutines.CompletableDeferred<JsonElement?>()
            val prev = inFlightPublic.putIfAbsent(payloadStr, deferred)
            if (prev != null) return prev.await()
            // Execute on a supervisor IO scope so cancelling one caller never poisons other concurrent waiters.
            dedupScope.launch {
                try {
                    val res = executeGraphQl(payloadStr, authorized = false, accessToken = null)
                    if (res != null) {
                        synchronized(publicCache) {
                            publicCache[payloadStr] = CachedGraphQl(res, System.currentTimeMillis() + PUBLIC_CACHE_TTL_MS)
                        }
                    }
                    deferred.complete(res)
                } catch (t: Throwable) {
                    deferred.completeExceptionally(t)
                } finally {
                    inFlightPublic.remove(payloadStr, deferred)
                }
            }
            return deferred.await()
        }
        return executeGraphQl(payloadStr, authorized, accessToken)
    }

    private suspend fun executeGraphQl(
        payloadStr: String,
        authorized: Boolean,
        accessToken: String?,
    ): JsonElement? {
        val body = payloadStr.toRequestBody(JSON)
        val request = Request.Builder().url(apiUrl).post(body)
            .header("Accept", "application/json")
            .apply { if (authorized) header("Authorization", "Bearer ${accessToken ?: token()}") }
            .build()
        val text = execute(request, allowNotFound = true) ?: return null
        val root = json.parseToJsonElement(text)
        val errors = root["errors"].list()
        val data = root["data"]
        if (errors.isNotEmpty()) {
            // "Not Found" for a title that is not in the user's list; any other error is real.
            val notFound = errors.all { it["status"].int() == 404 }
            if (!notFound) {
                val unauthorized = errors.any { it["status"].int() == 401 }
                val message = "AniList: " + errors.joinToString("; ") { it["message"].str().orEmpty() }
                throw TrackerException(message, unauthorized = unauthorized, code = if (unauthorized) 401 else 0)
            }
        }
        return data
    }

    override suspend fun search(query: String): List<TrackSearchResult> {
        val q = """
            query Search(${'$'}query: String) {
              Page(perPage: 30) {
                media(search: ${'$'}query, type: MANGA) {
                  id title { userPreferred romaji english native } coverImage { large } format status chapters averageScore
                  description(asHtml: false) startDate { year } countryOfOrigin genres siteUrl
                }
              }
            }
        """.trimIndent()
        val data = query(q, buildJsonObject { put("query", query) }, authorized = loggedIn())
        return parseSearchPage(data, titleLanguage())
    }

    /** Public catalog query: never sends a tracker account or reading-history data. */
    suspend fun browseDiscover(order: app.yomu.domain.catalog.DiscoverOrder, allowAdult: Boolean = false): List<TrackSearchResult> =
        browseDiscoverPage(order, allowAdult, page = 1).items

    /** Paged public catalog query for Discover feeds and "Load more". */
    suspend fun browseDiscoverPage(
        order: app.yomu.domain.catalog.DiscoverOrder,
        allowAdult: Boolean = false,
        page: Int = 1,
    ): TrackerPage<TrackSearchResult> {
        val sort = when (order) {
            app.yomu.domain.catalog.DiscoverOrder.TRENDING -> "TRENDING_DESC"
            app.yomu.domain.catalog.DiscoverOrder.POPULAR -> "POPULARITY_DESC"
            app.yomu.domain.catalog.DiscoverOrder.NEW -> "START_DATE_DESC"
        }
        val adultFilter = if (allowAdult) "" else "isAdult: false, "
        val q = """
            query Discover(${'$'}page: Int) {
              Page(page: ${'$'}page, perPage: 30) {
                pageInfo { hasNextPage }
                media(type: MANGA, sort: $sort, ${adultFilter}status_not: NOT_YET_RELEASED) {
                  id title { userPreferred romaji english native } coverImage { large } format status chapters averageScore
                  description(asHtml: false) startDate { year } countryOfOrigin genres siteUrl
                }
              }
            }
        """.trimIndent()
        val data = query(q, buildJsonObject { put("page", page.coerceAtLeast(1)) }, authorized = false)
        val items = parseSearchPage(data, titleLanguage())
        val hasNext = data["Page"]["pageInfo"]["hasNextPage"].bool() == true
        return TrackerPage(items, hasNext)
    }

    private fun parseSearchPage(data: JsonElement?, lang: TrackTitleLanguage = TrackTitleLanguage.AUTO): List<TrackSearchResult> =
        data["Page"]["media"].list().mapNotNull { m ->
            val id = m["id"].long() ?: return@mapNotNull null
            val title = m["title"]
            val main = lang.pick(
                romaji = title["romaji"].str(),
                english = title["english"].str(),
                native = title["native"].str(),
                preferred = title["userPreferred"].str(),
            ) ?: return@mapNotNull null
            TrackSearchResult(
                remoteId = id,
                title = main,
                altTitle = listOfNotNull(title["english"].str(), title["romaji"].str(), title["native"].str()).firstOrNull { it != main },
                coverUrl = cleanAniListImage(m["coverImage"]["large"].str()),
                url = m["siteUrl"].str() ?: "https://anilist.co/manga/$id",
                format = m["format"].str(),
                publishing = m["status"].str(),
                totalChapters = m["chapters"].int() ?: 0,
                year = m["startDate"]["year"].int(),
                country = m["countryOfOrigin"].str(),
                tags = m["genres"].list().mapNotNull { it.str() },
                description = cleanAniListDescription(m["description"].str()),
                score = m["averageScore"].float(),
            )
        }

    override suspend fun find(remoteId: Long): TrackEntry? {
        val q = """
            query Entry(${'$'}mediaId: Int, ${'$'}userId: Int) {
              MediaList(userId: ${'$'}userId, mediaId: ${'$'}mediaId, type: MANGA) { $ENTRY_FIELDS }
            }
        """.trimIndent()
        val data = query(q, buildJsonObject { put("mediaId", remoteId); put("userId", store.userId(service)) })
        return data["MediaList"]?.let { entry(it) }
    }

    override suspend fun save(entry: TrackEntry): TrackEntry {
        val q = """
            mutation Save(${'$'}mediaId: Int, ${'$'}status: MediaListStatus, ${'$'}progress: Int, ${'$'}score: Int, ${'$'}startedAt: FuzzyDateInput, ${'$'}completedAt: FuzzyDateInput) {
              SaveMediaListEntry(mediaId: ${'$'}mediaId, status: ${'$'}status, progress: ${'$'}progress, scoreRaw: ${'$'}score, startedAt: ${'$'}startedAt, completedAt: ${'$'}completedAt) { $ENTRY_FIELDS }
            }
        """.trimIndent()
        val vars = buildJsonObject {
            put("mediaId", entry.remoteId)
            put("status", statusName(entry.status))
            put("progress", entry.lastChapterRead.toInt())
            put("score", (entry.score * 10).toInt().coerceIn(0, 100))
            putJsonObject("startedAt") { fuzzy(entry.startedAt) }
            putJsonObject("completedAt") { fuzzy(entry.finishedAt) }
        }
        val saved = query(q, vars)["SaveMediaListEntry"] ?: throw TrackerException("AniList: the entry was not saved")
        return entry(saved)
    }

    override suspend fun delete(entry: TrackEntry) {
        val id = entry.libraryId.takeIf { it > 0 } ?: find(entry.remoteId)?.libraryId ?: return
        query("mutation Delete(\$id: Int) { DeleteMediaListEntry(id: \$id) { deleted } }", buildJsonObject { put("id", id) })
    }

    override suspend fun fetchUserLibrary(): List<TrackEntry> {
        val userId = store.userId(service).takeIf { it > 0 } ?: throw TrackerException("AniList: account ID missing", unauthorized = true)
        val q = """
            query UserLibrary(${'$'}userId: Int) {
              MediaListCollection(userId: ${'$'}userId, type: MANGA) {
                lists {
                  entries { $ENTRY_FIELDS }
                }
              }
            }
        """.trimIndent()
        val data = query(q, buildJsonObject { put("userId", userId) })
        return data["MediaListCollection"]["lists"].list()
            .flatMap { list -> list["entries"].list() }
            .map { entry(it) }
            .filter { it.remoteId > 0 }
            .distinctBy { it.remoteId }
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.fuzzy(millis: Long) {
        val d = dayOf(millis)
        if (d == null) {
            put("year", JsonNull); put("month", JsonNull); put("day", JsonNull)
        } else {
            put("year", d.year); put("month", d.monthValue); put("day", d.dayOfMonth)
        }
    }

    private fun entry(e: JsonElement): TrackEntry {
        val media = e["media"]
        val mediaId = media["id"].long() ?: 0
        return TrackEntry(
            service = service,
            remoteId = mediaId,
            libraryId = e["id"].long() ?: 0,
            title = media["title"]["userPreferred"].str().orEmpty(),
            url = media["siteUrl"].str() ?: "https://anilist.co/manga/$mediaId",
            status = status(e["status"].str()),
            score = (e["score"].float() ?: 0f) / 10f,
            lastChapterRead = (e["progress"].int() ?: 0).toFloat(),
            totalChapters = media["chapters"].int() ?: 0,
            startedAt = date(e["startedAt"]),
            finishedAt = date(e["completedAt"]),
        )
    }

    private fun date(d: JsonElement?): Long {
        val y = d["year"].int()?.takeIf { it > 0 } ?: return 0
        val m = (d["month"].int() ?: 1).coerceIn(1, 12)
        val day = (d["day"].int() ?: 1).coerceIn(1, 31)
        return runCatching { millisOf(java.time.LocalDate.of(y, m, day)) }.getOrDefault(0L)
    }

    /** Explicit relations of a title (sequel, prequel, side story); the public query works without an account. */
    suspend fun relations(mediaId: Long): List<RelatedTitle> {
        val q = """
            query Relations(${'$'}id: Int) {
              Media(id: ${'$'}id, type: MANGA) {
                relations {
                  edges {
                    relationType
                    node { id title { userPreferred romaji } coverImage { large } siteUrl }
                  }
                }
              }
            }
        """.trimIndent()
        return parseRelations(query(q, buildJsonObject { put("id", mediaId) }, authorized = false))
    }

    /**
     * The public title page (C3): description, alternative names, score, tags, relations, and page 1 of
     * characters, staff, and recommendations bundled in a single GraphQL request (prevents 5-way burst 429s
     * and eliminates section loading spinners on title open).
     */
    suspend fun details(mediaId: Long): TrackerTitleDetails? {
        val q = """
            query Details(${'$'}id: Int) {
              Media(id: ${'$'}id, type: MANGA) {
                id title { userPreferred romaji english native } synonyms coverImage { extraLarge large }
                description(asHtml: false) siteUrl format status averageScore
                chapters volumes popularity favourites countryOfOrigin
                startDate { year } genres
                relations {
                  edges {
                    relationType
                    node { id type title { userPreferred romaji } coverImage { large } siteUrl }
                  }
                }
                characters(page: 1, perPage: 20, sort: [ROLE, RELEVANCE, ID]) {
                  pageInfo { hasNextPage }
                  edges { role node { id name { full native } image { large } siteUrl favourites } }
                }
                staff(page: 1, perPage: 20) {
                  pageInfo { hasNextPage }
                  edges { role node { id name { full native } image { large } siteUrl favourites } }
                }
                recommendations(page: 1, perPage: 20, sort: [RATING_DESC]) {
                  pageInfo { hasNextPage }
                  nodes { mediaRecommendation { id title { userPreferred romaji } coverImage { large } siteUrl } }
                }
              }
            }
        """.trimIndent()
        val media = try {
            query(q, buildJsonObject { put("id", mediaId) }, authorized = false)["Media"]
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (t: Throwable) {
            // Do not fire a duplicate query when offline, timed out, or rate-limited (429).
            if (t is java.io.IOException || t is app.yomu.core.common.AppError.NoNetwork ||
                (t is app.yomu.core.common.AppError.Http && t.code == 429)
            ) {
                throw t
            }
            // Fallback to lightweight core query if the bundled query hits GraphQL complexity/schema limits
            val lightQ = """
                query DetailsLight(${'$'}id: Int) {
                  Media(id: ${'$'}id, type: MANGA) {
                    id title { userPreferred romaji english native } synonyms coverImage { extraLarge large }
                    description(asHtml: false) siteUrl format status averageScore
                    chapters volumes popularity favourites countryOfOrigin
                    startDate { year } genres
                    relations {
                      edges {
                        relationType
                        node { id type title { userPreferred romaji } coverImage { large } siteUrl }
                      }
                    }
                  }
                }
            """.trimIndent()
            query(lightQ, buildJsonObject { put("id", mediaId) }, authorized = false)["Media"]
        } ?: return null
        val titles = media["title"]
        val lang = titleLanguage()
        val main = lang.pick(
            romaji = titles["romaji"].str(),
            english = titles["english"].str(),
            native = titles["native"].str(),
            preferred = titles["userPreferred"].str(),
        ) ?: return null
        val alt = (listOfNotNull(titles["english"].str(), titles["native"].str(), titles["romaji"].str()) +
            media["synonyms"].list().mapNotNull { it.str() }.take(4))
            .filter { it.isNotBlank() && it != main }.distinct()
        val allRelations = media["relations"]["edges"].list().mapNotNull { edge ->
            val node = edge["node"]
            val id = node["id"].long() ?: return@mapNotNull null
            val title = node["title"]["userPreferred"].str() ?: node["title"]["romaji"].str() ?: return@mapNotNull null
            val type = node["type"].str()
            val item = RelatedTitle(
                relation = edge["relationType"].str().orEmpty(),
                id = id,
                title = title,
                coverUrl = cleanAniListImage(node["coverImage"]["large"].str()),
                url = node["siteUrl"].str() ?: if (type == "ANIME") "https://anilist.co/anime/$id" else "https://anilist.co/manga/$id",
            )
            type to item
        }
        val animeRelations = allRelations.filter { it.first == "ANIME" }.map { it.second }.distinctBy { it.id }
        val nonAnimeRelations = allRelations.map { it.second }.distinctBy { it.relation to it.id }

        val charSection = media["characters"]
        val initialChars = charSection?.let { sec ->
            val charItems = sec["edges"].list().mapNotNull { edge ->
                val node = edge["node"]
                val id = node["id"].long() ?: return@mapNotNull null
                val name = node["name"]["full"].str()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                TrackerPerson(
                    id = id,
                    name = name,
                    imageUrl = cleanAniListImage(node["image"]["large"].str()),
                    role = edge["role"].str(),
                    nativeName = node["name"]["native"].str()?.takeIf { it.isNotBlank() && it != name },
                    siteUrl = node["siteUrl"].str() ?: "https://anilist.co/character/$id",
                    favourites = node["favourites"].int()?.takeIf { it > 0 },
                )
            }
            TrackerPage(charItems, sec["pageInfo"]["hasNextPage"].bool() == true)
        }

        val staffSection = media["staff"]
        val initialStaff = staffSection?.let { sec ->
            val staffItems = sec["edges"].list().mapNotNull { edge ->
                val node = edge["node"]
                val id = node["id"].long() ?: return@mapNotNull null
                val name = node["name"]["full"].str()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                TrackerPerson(
                    id = id,
                    name = name,
                    imageUrl = cleanAniListImage(node["image"]["large"].str()),
                    role = edge["role"].str(),
                    nativeName = node["name"]["native"].str()?.takeIf { it.isNotBlank() && it != name },
                    siteUrl = node["siteUrl"].str() ?: "https://anilist.co/staff/$id",
                    favourites = node["favourites"].int()?.takeIf { it > 0 },
                )
            }
            TrackerPage(staffItems, sec["pageInfo"]["hasNextPage"].bool() == true)
        }

        val recSection = media["recommendations"]
        val initialRecs = recSection?.let { sec ->
            val recItems = sec["nodes"].list().mapNotNull { node ->
                val recMedia = node["mediaRecommendation"] ?: return@mapNotNull null
                val id = recMedia["id"].long() ?: return@mapNotNull null
                val title = recMedia["title"]["userPreferred"].str() ?: recMedia["title"]["romaji"].str() ?: return@mapNotNull null
                TrackerRecommendation(
                    id,
                    title,
                    cleanAniListImage(recMedia["coverImage"]["large"].str()),
                    recMedia["siteUrl"].str() ?: "https://anilist.co/manga/$id",
                )
            }
            TrackerPage(recItems, sec["pageInfo"]["hasNextPage"].bool() == true)
        }

        return TrackerTitleDetails(
            service = service,
            id = mediaId,
            title = main,
            altTitles = alt,
            coverUrl = cleanAniListImage(media["coverImage"]["extraLarge"].str())
                ?: cleanAniListImage(media["coverImage"]["large"].str()),
            description = cleanAniListDescription(media["description"].str()),
            url = media["siteUrl"].str() ?: "https://anilist.co/manga/$mediaId",
            format = media["format"].str(),
            status = media["status"].str(),
            year = media["startDate"]["year"].int(),
            score = media["averageScore"].float(),
            tags = media["genres"].list().mapNotNull { it.str() },
            sections = SECTIONS,
            chapters = media["chapters"].int()?.takeIf { it > 0 },
            volumes = media["volumes"].int()?.takeIf { it > 0 },
            popularity = media["popularity"].int()?.takeIf { it > 0 },
            favourites = media["favourites"].int()?.takeIf { it > 0 },
            country = media["countryOfOrigin"].str(),
            relatedAnime = animeRelations,
            initialRelated = nonAnimeRelations,
            initialCharacters = initialChars,
            initialStaff = initialStaff,
            initialRecommendations = initialRecs,
        )
    }

    /** Characters, paged (20 per page, matching initial details bundle). */
    suspend fun characters(mediaId: Long, page: Int): TrackerPage<TrackerPerson> {
        val q = """
            query Characters(${'$'}id: Int, ${'$'}page: Int) {
              Media(id: ${'$'}id, type: MANGA) {
                characters(page: ${'$'}page, perPage: 20, sort: [ROLE, RELEVANCE, ID]) {
                  pageInfo { hasNextPage }
                  edges { role node { id name { full native } image { large } siteUrl favourites } }
                }
              }
            }
        """.trimIndent()
        val data = query(q, buildJsonObject { put("id", mediaId); put("page", page.coerceAtLeast(1)) }, authorized = false)
        val section = data["Media"]["characters"]
        val items = section["edges"].list().mapNotNull { edge ->
            val node = edge["node"]
            val id = node["id"].long() ?: return@mapNotNull null
            val name = node["name"]["full"].str()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TrackerPerson(
                id = id,
                name = name,
                imageUrl = cleanAniListImage(node["image"]["large"].str()),
                role = edge["role"].str(),
                nativeName = node["name"]["native"].str()?.takeIf { it.isNotBlank() && it != name },
                siteUrl = node["siteUrl"].str() ?: "https://anilist.co/character/$id",
                favourites = node["favourites"].int()?.takeIf { it > 0 },
            )
        }
        return TrackerPage(items, section["pageInfo"]["hasNextPage"].bool() == true)
    }

    /** Staff of the work, paged. */
    suspend fun staff(mediaId: Long, page: Int): TrackerPage<TrackerPerson> {
        val q = """
            query Staff(${'$'}id: Int, ${'$'}page: Int) {
              Media(id: ${'$'}id, type: MANGA) {
                staff(page: ${'$'}page, perPage: 20) {
                  pageInfo { hasNextPage }
                  edges { role node { id name { full native } image { large } siteUrl favourites } }
                }
              }
            }
        """.trimIndent()
        val data = query(q, buildJsonObject { put("id", mediaId); put("page", page.coerceAtLeast(1)) }, authorized = false)
        val section = data["Media"]["staff"]
        val items = section["edges"].list().mapNotNull { edge ->
            val node = edge["node"]
            val id = node["id"].long() ?: return@mapNotNull null
            val name = node["name"]["full"].str()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TrackerPerson(
                id = id,
                name = name,
                imageUrl = cleanAniListImage(node["image"]["large"].str()),
                role = edge["role"].str(),
                nativeName = node["name"]["native"].str()?.takeIf { it.isNotBlank() && it != name },
                siteUrl = node["siteUrl"].str() ?: "https://anilist.co/staff/$id",
                favourites = node["favourites"].int()?.takeIf { it > 0 },
            )
        }
        return TrackerPage(items, section["pageInfo"]["hasNextPage"].bool() == true)
    }

    /** "If you liked this" of the service itself, paged; each item opens the same page with its own id. */
    suspend fun recommendations(mediaId: Long, page: Int): TrackerPage<TrackerRecommendation> {
        val q = """
            query Recommendations(${'$'}id: Int, ${'$'}page: Int) {
              Media(id: ${'$'}id, type: MANGA) {
                recommendations(page: ${'$'}page, perPage: 20, sort: [RATING_DESC]) {
                  pageInfo { hasNextPage }
                  nodes { mediaRecommendation { id title { userPreferred romaji } coverImage { large } siteUrl } }
                }
              }
            }
        """.trimIndent()
        val data = query(q, buildJsonObject { put("id", mediaId); put("page", page.coerceAtLeast(1)) }, authorized = false)
        val section = data["Media"]["recommendations"]
        val items = section["nodes"].list().mapNotNull { node ->
            val media = node["mediaRecommendation"] ?: return@mapNotNull null
            val id = media["id"].long() ?: return@mapNotNull null
            val title = media["title"]["userPreferred"].str() ?: media["title"]["romaji"].str() ?: return@mapNotNull null
            TrackerRecommendation(
                id,
                title,
                cleanAniListImage(media["coverImage"]["large"].str()),
                media["siteUrl"].str() ?: "https://anilist.co/manga/$id",
            )
        }
        return TrackerPage(items, section["pageInfo"]["hasNextPage"].bool() == true)
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val SECTIONS = setOf(TrackerSection.CHARACTERS, TrackerSection.STAFF, TrackerSection.RECOMMENDATIONS)
        private const val ENTRY_FIELDS = "id status progress score(format: POINT_100) startedAt { year month day } completedAt { year month day } " +
            "media { id title { userPreferred } chapters siteUrl }"

        fun statusName(s: TrackStatus) = when (s) {
            TrackStatus.READING -> "CURRENT"
            TrackStatus.PLAN_TO_READ -> "PLANNING"
            TrackStatus.COMPLETED -> "COMPLETED"
            TrackStatus.ON_HOLD -> "PAUSED"
            TrackStatus.DROPPED -> "DROPPED"
            TrackStatus.REREADING -> "REPEATING"
        }

        fun status(name: String?) = when (name) {
            "PLANNING" -> TrackStatus.PLAN_TO_READ
            "COMPLETED" -> TrackStatus.COMPLETED
            "PAUSED" -> TrackStatus.ON_HOLD
            "DROPPED" -> TrackStatus.DROPPED
            "REPEATING" -> TrackStatus.REREADING
            else -> TrackStatus.READING
        }
    }
}

/** Drops AniList's built-in "NO IMAGE" placeholder URLs (e.g. .../default.jpg) so Yomu draws its own clean placeholder. */
internal fun cleanAniListImage(url: String?): String? {
    val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val fileName = trimmed.substringBefore('?').substringBefore('#').substringAfterLast('/')
    return trimmed.takeUnless { fileName.startsWith("default.", ignoreCase = true) }
}

private val ANILIST_BR_REGEX = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val ANILIST_TAG_REGEX = Regex("<[^>]+>")
private val ANILIST_MULTI_NL_REGEX = Regex("\n{3,}")

/** Turns AniList HTML snippets into clean plain text without broken line breaks or raw HTML entities. */
internal fun cleanAniListDescription(raw: String?): String? {
    val text = raw ?: return null
    return text
        .replace(ANILIST_BR_REGEX, "\n")
        .replace(ANILIST_TAG_REGEX, "")
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(ANILIST_MULTI_NL_REGEX, "\n\n")
        .trim()
        .takeIf { it.isNotEmpty() }
}

/** Reads the `Media.relations.edges` answer; a node without an id or a title is skipped rather than shown blank. */
internal fun parseRelations(data: JsonElement?): List<RelatedTitle> =
    data["Media"]["relations"]["edges"].list().mapNotNull { edge ->
        val node = edge["node"]
        val id = node["id"].long() ?: return@mapNotNull null
        val title = node["title"]["userPreferred"].str() ?: node["title"]["romaji"].str() ?: return@mapNotNull null
        RelatedTitle(
            relation = edge["relationType"].str().orEmpty(),
            id = id,
            title = title,
            coverUrl = cleanAniListImage(node["coverImage"]["large"].str()),
            url = node["siteUrl"].str() ?: "https://anilist.co/manga/$id",
        )
    }

private const val PUBLIC_CACHE_TTL_MS = 15 * 60_000L
