package app.yomu.data.recommendations

import androidx.room.withTransaction
import app.yomu.core.database.RecCandidatePoolEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.source.SourceInfo
import app.yomu.domain.recommendations.EditionAvailability
import app.yomu.domain.recommendations.WorkIdentityResolver
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber

/**
 * Background ingestor that populates `rec_candidate_pool` from normal catalog browsing,
 * HubFeedCache shelves, and confirmed expand-search results.
 *
 * Privacy invariants:
 * - Never writes when incognito is enabled or recommendations are disabled.
 * - Never stores search query text or click/tap history.
 * - Enforces 30-day TTL and 2,000 unique variants cap.
 */
class CandidatePoolIngestor(
    private val db: YomuDatabase,
    private val settings: AppSettings,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    suspend fun ingest(
        source: SourceInfo,
        items: List<SItem>,
        origin: String = ORIGIN_HUB,
        contextId: String = "",
        fromSearchFilterTag: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): Int = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext 0
        if (settings.incognito.get() || !settings.recommendationsEnabled.get()) return@withContext 0

        val entities = items.mapNotNull { item ->
            toPoolEntity(
                source = source,
                item = item,
                origin = origin,
                contextId = contextId,
                fromSearchFilterTag = fromSearchFilterTag,
                nowMs = nowMs,
            )
        }
        if (entities.isEmpty()) return@withContext 0

        runCatching {
            val dao = db.recommendations()
            db.withTransaction {
                val merged = mergeWithExisting(dao, entities)
                dao.upsertCandidates(merged)
                dao.deleteExpiredCandidates(nowMs - POOL_TTL_MS)
                dao.trimCandidatePool(MAX_POOL_ENTRIES)
            }
            entities.size
        }.onFailure {
            Timber.w(it, "Failed to ingest recommendation candidates")
        }.getOrDefault(0)
    }

    suspend fun ingestBySourceMeta(
        sourceId: Long,
        sourceName: String,
        sourceLang: String,
        sourceContent: SourceContent,
        sourceIsNsfw: Boolean,
        items: List<SItem>,
        origin: String = ORIGIN_HUB,
        contextId: String = "",
        fromSearchFilterTag: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): Int = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext 0
        if (settings.incognito.get() || !settings.recommendationsEnabled.get()) return@withContext 0

        val entities = items.mapNotNull { item ->
            if (item.isNavigation || item.title.isBlank() || item.url.isBlank()) return@mapNotNull null
            val workIdentity = WorkIdentityResolver.forCatalog(sourceId, item.url)
            val variantKey = WorkIdentityResolver.variantKey(sourceId, item.url)
            val cleanedDesc = sanitizeDescription(item.description)
            val availability = resolveAvailability(item, sourceContent)
            RecCandidatePoolEntity(
                variantKey = variantKey,
                workIdentity = workIdentity,
                sourceId = sourceId,
                sourceName = sourceName,
                url = item.url.trim(),
                title = item.title.trim().take(MAX_TITLE_CHARS),
                author = item.author?.trim()?.take(MAX_AUTHOR_CHARS)?.takeIf { it.isNotEmpty() },
                language = item.language?.trim()?.takeIf { it.isNotEmpty() } ?: sourceLang.takeIf { it.isNotBlank() },
                content = item.type.name,
                coverUrl = item.thumbnailUrl?.trim()?.takeIf { it.isNotEmpty() },
                description = cleanedDesc,
                genresJson = json.encodeToString(item.genres.take(MAX_GENRES_PER_ITEM)),
                isNsfw = sourceIsNsfw,
                availability = availability.name,
                fetchedAtMs = nowMs,
                contextId = contextId,
                origin = origin,
                fromSearchFilterTag = fromSearchFilterTag,
            )
        }
        if (entities.isEmpty()) return@withContext 0
        runCatching {
            val dao = db.recommendations()
            db.withTransaction {
                val merged = mergeWithExisting(dao, entities)
                dao.upsertCandidates(merged)
                dao.deleteExpiredCandidates(nowMs - POOL_TTL_MS)
                dao.trimCandidatePool(MAX_POOL_ENTRIES)
            }
            entities.size
        }.onFailure {
            Timber.w(it, "Failed to ingest recommendation candidates")
        }.getOrDefault(0)
    }

    /**
     * Merges incoming pool rows with any existing rows for the same `variantKey` so a sparse Discover Hub
     * refresh never overwrites previously enriched genres, descriptions, authors, or genre-search provenance.
     */
    private suspend fun mergeWithExisting(
        dao: app.yomu.core.database.RecommendationsDao,
        incoming: List<RecCandidatePoolEntity>,
    ): List<RecCandidatePoolEntity> {
        val keys = incoming.map { it.variantKey }.distinct()
        val existingByKey = keys.chunked(500)
            .flatMap { dao.getCandidatesByVariantKeys(it) }
            .associateBy { it.variantKey }
        if (existingByKey.isEmpty()) return incoming
        return incoming.map { next ->
            val prev = existingByKey[next.variantKey] ?: return@map next
            val prevGenres = decodeGenres(prev.genresJson)
            val nextGenres = decodeGenres(next.genresJson)
            val combinedGenres = when {
                nextGenres.isEmpty() -> prevGenres
                prevGenres.isEmpty() -> nextGenres
                else -> (nextGenres + prevGenres)
                    .distinctBy { it.trim().lowercase() }
                    .take(MAX_GENRES_PER_ITEM)
            }
            val nextDesc = next.description
            val prevDesc = prev.description
            val bestDesc = when {
                nextDesc.isNullOrBlank() -> prevDesc
                prevDesc.isNullOrBlank() -> nextDesc
                nextDesc.length >= prevDesc.length -> nextDesc
                else -> prevDesc
            }
            val bestOrigin = if (prev.origin == ORIGIN_ENRICH && next.origin == ORIGIN_HUB) prev.origin else next.origin
            next.copy(
                author = next.author ?: prev.author,
                language = next.language?.takeUnless { it.equals("all", true) || it.equals("multi", true) }
                    ?: prev.language ?: next.language,
                coverUrl = next.coverUrl ?: prev.coverUrl,
                description = bestDesc,
                genresJson = json.encodeToString(combinedGenres),
                isNsfw = next.isNsfw || prev.isNsfw,
                seriesKey = next.seriesKey ?: prev.seriesKey,
                volumeNumber = next.volumeNumber ?: prev.volumeNumber,
                externalIdsJson = if (next.externalIdsJson == "[]" && prev.externalIdsJson != "[]") prev.externalIdsJson else next.externalIdsJson,
                origin = bestOrigin,
                fromSearchFilterTag = next.fromSearchFilterTag ?: prev.fromSearchFilterTag,
            )
        }
    }

    private fun decodeGenres(raw: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

    suspend fun invalidateSource(sourceId: Long) = withContext(Dispatchers.IO) {
        runCatching { db.recommendations().deleteCandidatesBySource(sourceId) }
    }

    suspend fun invalidateSearchOrigin() = withContext(Dispatchers.IO) {
        runCatching { db.recommendations().deleteSearchOriginCandidates() }
    }

    private fun toPoolEntity(
        source: SourceInfo,
        item: SItem,
        origin: String,
        contextId: String,
        fromSearchFilterTag: String?,
        nowMs: Long,
    ): RecCandidatePoolEntity? {
        if (item.isNavigation || item.title.isBlank() || item.url.isBlank()) return null
        val workIdentity = WorkIdentityResolver.forCatalog(source.id, item.url)
        val variantKey = WorkIdentityResolver.variantKey(source.id, item.url)
        val cleanedDesc = sanitizeDescription(item.description)
        val availability = resolveAvailability(item, source.content)
        return RecCandidatePoolEntity(
            variantKey = variantKey,
            workIdentity = workIdentity,
            sourceId = source.id,
            sourceName = source.name,
            url = item.url.trim(),
            title = item.title.trim().take(MAX_TITLE_CHARS),
            author = item.author?.trim()?.take(MAX_AUTHOR_CHARS)?.takeIf { it.isNotEmpty() },
            language = item.language?.trim()?.takeIf { it.isNotEmpty() } ?: source.lang.takeIf { it.isNotBlank() },
            content = item.type.name,
            coverUrl = item.thumbnailUrl?.trim()?.takeIf { it.isNotEmpty() },
            description = cleanedDesc,
            genresJson = json.encodeToString(item.genres.take(MAX_GENRES_PER_ITEM)),
            isNsfw = source.isNsfw,
            availability = availability.name,
            fetchedAtMs = nowMs,
            contextId = contextId,
            origin = origin,
            fromSearchFilterTag = fromSearchFilterTag,
        )
    }

    private fun resolveAvailability(item: SItem, content: SourceContent): EditionAvailability = when {
        item.links.isNotEmpty() -> EditionAvailability.DIRECT_OR_CHAPTERS
        content == SourceContent.MANGA || content == SourceContent.NOVEL -> EditionAvailability.DIRECT_OR_CHAPTERS
        item.initialized && content == SourceContent.BOOK && item.links.isEmpty() -> EditionAvailability.DESCRIPTION_ONLY
        else -> EditionAvailability.NEEDS_CHECK
    }

    private fun sanitizeDescription(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val stripped = HTML_TAG_REGEX.replace(text, " ").replace(WHITESPACE_REGEX, " ").trim()
        return stripped.take(MAX_DESCRIPTION_CHARS).takeIf { it.isNotEmpty() }
    }

    companion object {
        const val ORIGIN_HUB = "HUB"
        const val ORIGIN_BROWSE = "BROWSE"
        const val ORIGIN_SEARCH = "SEARCH"
        const val ORIGIN_EXPAND = "EXPAND"
        const val ORIGIN_ENRICH = "ENRICH"

        const val MAX_POOL_ENTRIES = 2_000
        const val POOL_TTL_MS = 30L * 24L * 60L * 60L * 1000L

        private const val MAX_TITLE_CHARS = 240
        private const val MAX_AUTHOR_CHARS = 160
        private const val MAX_DESCRIPTION_CHARS = 900
        private const val MAX_GENRES_PER_ITEM = 24
        private val HTML_TAG_REGEX = Regex("<[^>]+>")
        private val WHITESPACE_REGEX = Regex("\\s+")
    }
}
