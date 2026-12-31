package app.yomu.data.catalog

import app.yomu.source.boundedText
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.model.TrackerPage
import app.yomu.domain.model.TrackerPerson
import app.yomu.domain.model.TrackerSection
import app.yomu.domain.model.TrackerTitleDetails
import app.yomu.domain.tracking.TrackService
import app.yomu.source.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * MangaBaka's public API v2 (C1). Search needs no account or key and already returns covers, titles and descriptions;
 * `schema=full` is only needed for tags, links and relations, which the card does not show yet.
 *
 * The contract follows https://mangabaka.org/developers/guides/first-request: `data` is the list of series, a series
 * has `titles` (one per language, `is_primary` marks the main spelling), `cover`, `published.start_date` and `state`
 * ("merged" records must not be linked: their `merged_with` is the surviving id).
 */
object MangaBakaClient {
    const val API = "https://api.mangabaka.org/v2"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun search(query: String, limit: Int, client: () -> OkHttpClient): List<ExternalMetadata> = withContext(Dispatchers.IO) {
        val url = "$API/series/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query.trim().take(100))
            .addQueryParameter("limit", limit.coerceIn(1, 25).toString())
            .build()
        val request = Request.Builder().url(url).header("Accept", "application/json").header("User-Agent", "Yomu").build()
        client().newCall(request).await().use { response ->
            if (!response.isSuccessful) throw IOException("MangaBaka HTTP ${response.code}")
            parse(response.body.boundedText())
        }
    }

    data class SeriesDetails(
        val details: TrackerTitleDetails,
        val anilistId: Long? = null,
    )

    suspend fun details(id: Long, client: () -> OkHttpClient): SeriesDetails? = withContext(Dispatchers.IO) {
        val url = "$API/series/$id".toHttpUrl()
        val request = Request.Builder().url(url).header("Accept", "application/json").header("User-Agent", "Yomu").build()
        client().newCall(request).await().use { response ->
            if (!response.isSuccessful) return@withContext null
            parseDetails(response.body.boundedText(), id)
        }
    }

    internal fun parseDetails(text: String, fallbackId: Long): SeriesDetails? {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        val d = root["data"] as? JsonObject ?: return null
        val id = d["id"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0 } ?: fallbackId
        val titles = d["titles"]?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
        val main = pickTitle(titles) ?: return null
        val alt = titles.mapNotNull { it["title"]?.jsonPrimitive?.contentOrNull?.takeIf { s -> s.isNotBlank() && s != main } }.distinct()
        val cover = d["cover"] as? JsonObject
        val type = d["type"]?.jsonPrimitive?.contentOrNull
        val start = (d["published"] as? JsonObject)?.get("start_date")?.jsonPrimitive?.contentOrNull
        val score = d["rating"]?.jsonPrimitive?.floatOrNull?.takeIf { it > 0f }?.coerceIn(0f, 100f)
        val chapters = d["total_chapters"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
        val volumes = d["final_volume"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
        val authors = d["authors"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.ifBlank { null } }
        val artists = d["artists"]?.jsonArray.orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.ifBlank { null } }
        val staffMap = LinkedHashMap<String, MutableList<String>>()
        authors.forEach { staffMap.getOrPut(it) { mutableListOf() }.add("Story") }
        artists.forEach { staffMap.getOrPut(it) { mutableListOf() }.add("Art") }
        val staff = staffMap.entries.mapIndexed { idx, (personName, roles) ->
            TrackerPerson(
                id = -(idx + 1L),
                name = personName,
                role = roles.distinct().joinToString(" & "),
            )
        }
        val anilistId = ((d["source"] as? JsonObject)?.get("anilist") as? JsonObject)?.get("id")?.jsonPrimitive?.longOrNull?.takeIf { it > 0 }
        val sections = if (staff.isNotEmpty()) setOf(TrackerSection.STAFF) else emptySet()
        return SeriesDetails(
            details = TrackerTitleDetails(
                service = TrackService.ANILIST,
                id = id,
                title = main,
                altTitles = alt,
                coverUrl = cover?.let {
                    it["x250"]?.jsonPrimitive?.contentOrNull
                        ?: it["x150"]?.jsonPrimitive?.contentOrNull
                        ?: it["raw"]?.jsonPrimitive?.contentOrNull
                },
                description = d["description"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                url = d["canonical_url"]?.jsonPrimitive?.contentOrNull ?: "https://mangabaka.org/$id",
                format = type?.uppercase(),
                status = d["status"]?.jsonPrimitive?.contentOrNull?.uppercase(),
                year = start?.take(4)?.toIntOrNull(),
                score = score,
                sections = sections,
                chapters = chapters,
                volumes = volumes,
                initialStaff = TrackerPage(staff, hasMore = false).takeIf { staff.isNotEmpty() },
            ),
            anilistId = anilistId,
        )
    }

    /** Reads a search answer; a malformed record is skipped instead of failing the whole search. */
    internal fun parse(text: String): List<ExternalMetadata> {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return emptyList()
        val data = root["data"] as? kotlinx.serialization.json.JsonArray ?: return emptyList()
        return data.mapNotNull { element ->
            (element as? JsonObject)?.let { record -> runCatching { record.toMetadata() }.getOrNull() }
        }
    }

    private fun JsonObject.toMetadata(): ExternalMetadata? {
        val id = this["id"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0 } ?: return null
        // A merged record points at the surviving series; linking it would attach the card to a tombstone.
        if (this["state"]?.jsonPrimitive?.contentOrNull == "merged") return null
        val titles = this["titles"]?.jsonArray.orEmpty().mapNotNull { it as? JsonObject }
        val main = pickTitle(titles) ?: return null
        val native = titles.firstOrNull { it["language"]?.jsonPrimitive?.contentOrNull == "ja-Latn" }
            ?.get("title")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != main }
        val cover = this["cover"] as? JsonObject
        val type = this["type"]?.jsonPrimitive?.contentOrNull
        val start = (this["published"] as? JsonObject)?.get("start_date")?.jsonPrimitive?.contentOrNull
        return ExternalMetadata(
            provider = MetadataProvider.MANGABAKA.displayName,
            id = id,
            title = main,
            altTitle = native,
            coverUrl = cover?.let {
                it["x250"]?.jsonPrimitive?.contentOrNull
                    ?: it["x150"]?.jsonPrimitive?.contentOrNull
                    ?: it["raw"]?.jsonPrimitive?.contentOrNull
            },
            description = this["description"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
            url = this["canonical_url"]?.jsonPrimitive?.contentOrNull,
            year = start?.take(4)?.toIntOrNull(),
            format = type?.uppercase(),
            contentType = type,
            provenance = listOfNotNull("title", "cover".takeIf { cover != null }, "description", "year", "format"),
        )
    }

    /** The English main title when there is one, then the native romaji, then any primary spelling. */
    private fun pickTitle(titles: List<JsonObject>): String? {
        fun title(t: JsonObject) = t["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        fun lang(t: JsonObject) = t["language"]?.jsonPrimitive?.contentOrNull
        fun primary(t: JsonObject) = (t["is_primary"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toBoolean() == true
        return titles.firstOrNull { lang(it) == "en" && primary(it) }?.let(::title)
            ?: titles.firstOrNull { lang(it) == "en" }?.let(::title)
            ?: titles.firstOrNull { lang(it) == "ja-Latn" && primary(it) }?.let(::title)
            ?: titles.firstOrNull { primary(it) }?.let(::title)
            ?: titles.firstOrNull()?.let(::title)
    }
}
