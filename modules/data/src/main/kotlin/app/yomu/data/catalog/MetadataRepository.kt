package app.yomu.data.catalog

import app.yomu.core.database.CatalogExternalMetadataEntity
import app.yomu.core.database.TrackEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import app.yomu.data.tracking.AniListTracker
import app.yomu.data.tracking.MyAnimeListTracker
import app.yomu.data.tracking.ShikimoriTracker
import app.yomu.data.tracking.TrackerManager
import app.yomu.domain.catalog.TitleMatcher
import app.yomu.domain.model.ContentType
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.model.MetadataProviderState
import app.yomu.domain.model.MetadataProviders
import app.yomu.domain.model.MetadataUnavailableException
import app.yomu.domain.model.RelatedTitle
import app.yomu.domain.model.TrackerPage
import app.yomu.domain.model.TrackerPerson
import app.yomu.domain.model.TrackerRecommendation
import app.yomu.domain.model.TrackerSection
import app.yomu.domain.model.TrackerTitleDetails
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import timber.log.Timber

/**
 * External metadata for a title (C1). AniList and MangaBaka are searched without an account; MyAnimeList uses the
 * official API v2 with the client id the tracker is configured with (anonymous requests work when a client id is
 * known). A confirmed match is kept by the entry id and the provider's own id, separately from the source's fields and
 * from any tracker account: removing it restores the source's own cover and description without touching chapters,
 * progress or bookmarks.
 */
class MetadataRepository(
    private val trackers: TrackerManager,
    private val settings: AppSettings,
    private val client: () -> OkHttpClient = { OkHttpClient() },
    /** Overridable in tests: the MangaBaka search, so no test has to reach the network. */
    private val mangaBakaSearch: (suspend (String, Int) -> List<ExternalMetadata>)? = null,
    private val db: YomuDatabase? = null,
) : TrackerPageSource {
    private val migrateLock = Mutex()
    @Volatile
    private var migratedLegacy = false

    private data class TimedCache<V>(val value: V, val expiresAtMs: Long)

    private val detailsCache = object : LinkedHashMap<Pair<TrackService, Long>, TimedCache<TrackerTitleDetails>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<TrackService, Long>, TimedCache<TrackerTitleDetails>>?): Boolean = size > 64
    }
    private val mangaBakaDetailsCache = object : LinkedHashMap<Long, TimedCache<TrackerTitleDetails>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, TimedCache<TrackerTitleDetails>>?): Boolean = size > 32
    }
    private val inFlightMangaBakaDetails = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.CompletableDeferred<TrackerTitleDetails?>>()
    private val inFlightDetails = java.util.concurrent.ConcurrentHashMap<Pair<TrackService, Long>, kotlinx.coroutines.CompletableDeferred<TrackerTitleDetails?>>()
    private val dedupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val searchCache = object : LinkedHashMap<String, TimedCache<List<ExternalMetadata>>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TimedCache<List<ExternalMetadata>>>?): Boolean = size > 64
    }
    private val autoMatchMisses = object : LinkedHashMap<String, Long>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 128
    }

    private suspend fun ensureLegacyMigrated() {
        val database = db ?: return
        if (migratedLegacy) return
        migrateLock.withLock {
            if (migratedLegacy) return@withLock
            withContext(Dispatchers.IO) {
                val legacy = runCatching { settings.metadataLinks.get() }.getOrDefault(emptyMap())
                if (legacy.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    for ((entryId, meta) in legacy) {
                        if (database.catalog().get(entryId) != null && database.catalogExternalMetadata().get(entryId) == null) {
                            runCatching {
                                database.catalogExternalMetadata().upsert(
                                    CatalogExternalMetadataEntity(
                                        entryId = entryId,
                                        payloadJson = metadataJson.encodeToString(ExternalMetadata.serializer(), meta),
                                        updatedAt = now,
                                    ),
                                )
                            }
                        }
                    }
                    runCatching { settings.metadataLinks.set(emptyMap()) }
                }
            }
            migratedLegacy = true
        }
    }
    /** Every provider with its state; unavailable ones stay visible with the reason instead of disappearing. */
    fun providers(): List<MetadataProviderState> {
        val mal = trackers.tracker(TrackService.MYANIMELIST).configured()
        return MetadataProvider.entries.map { provider ->
            val availability = MetadataProviders.state(provider, malConfigured = mal)
            MetadataProviderState(provider, availability)
        }
    }

    /** The provider the settings pick for this kind of title, used when the matching screen opens. */
    suspend fun preferred(type: ContentType): MetadataProvider = MetadataProviders.preferred(
        type = type,
        manga = settings.metadataProviderManga.get(),
        novel = settings.metadataProviderNovel.get(),
    )

    suspend fun setPreferred(type: ContentType, provider: MetadataProvider) {
        if (type == ContentType.NOVEL) settings.metadataProviderNovel.set(provider) else settings.metadataProviderManga.set(provider)
    }

    /**
     * Search on one provider (null = the preferred one for [type]). A provider that cannot be asked throws
     * [MetadataUnavailableException] so the matching screen can name what is missing; a refused or broken answer is thrown too.
     */
    suspend fun search(
        query: String,
        provider: MetadataProvider? = null,
        type: ContentType = ContentType.MANGA,
        limit: Int = 10,
    ): List<ExternalMetadata> {
        val clean = query.trim().takeIf { it.isNotEmpty() } ?: return emptyList()
        val chosen = provider ?: preferred(type)
        val state = providers().firstOrNull { it.provider == chosen }
        if (state != null && !state.usable) throw MetadataUnavailableException(chosen, state.availability)
        val cacheKey = "${chosen.name}|${type.name}|$limit|${clean.lowercase()}"
        val now = System.currentTimeMillis()
        synchronized(searchCache) {
            searchCache[cacheKey]?.takeIf { it.expiresAtMs > now }?.let { return it.value }
        }
        val hits = when (chosen) {
            MetadataProvider.ANILIST -> trackers.tracker(TrackService.ANILIST).search(clean)
                .take(limit).map { it.toExternalMetadata(MetadataProvider.ANILIST) }

            MetadataProvider.SHIKIMORI -> trackers.tracker(TrackService.SHIKIMORI).search(clean)
                .take(limit).map { it.toExternalMetadata(MetadataProvider.SHIKIMORI) }

            MetadataProvider.MYANIMELIST -> trackers.tracker(TrackService.MYANIMELIST).search(clean)
                .take(limit).map { it.toExternalMetadata(MetadataProvider.MYANIMELIST) }

            MetadataProvider.MANGABAKA -> (mangaBakaSearch ?: { q, n -> MangaBakaClient.search(q, n, client) })(clean, limit)
        }
        if (hits.isNotEmpty()) {
            synchronized(searchCache) {
                searchCache[cacheKey] = TimedCache(hits, System.currentTimeMillis() + SEARCH_CACHE_TTL_MS)
            }
        }
        return hits
    }

    /**
     * Honour the preferred service, retaining the default AniList to Shikimori fallback. Returns null for books/audio or when no candidate clears [TitleMatcher].
     */
    suspend fun autoMatch(title: String, type: ContentType = ContentType.MANGA): ExternalMetadata? {
        if (title.isBlank() || (type != ContentType.MANGA && type != ContentType.NOVEL)) return null
        val missKey = "${type.name}|${title.trim().lowercase()}"
        val now = System.currentTimeMillis()
        synchronized(autoMatchMisses) {
            autoMatchMisses[missKey]?.takeIf { it > now }?.let { return null }
        }
        val chosen = preferred(type)
        val found = findBestMatch(title, type, chosen)
            ?: if (chosen == MetadataProvider.ANILIST) findBestMatch(title, type, MetadataProvider.SHIKIMORI) else null
        if (found == null) {
            synchronized(autoMatchMisses) {
                autoMatchMisses[missKey] = System.currentTimeMillis() + AUTO_MATCH_MISS_TTL_MS
            }
        }
        return found
    }

    private suspend fun findBestMatch(
        title: String,
        type: ContentType,
        provider: MetadataProvider,
    ): ExternalMetadata? {
        val hits = try {
            search(title, provider, type, limit = AUTO_MATCH_LIMIT)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Auto-match search failed on %s", provider.displayName)
            emptyList()
        }
        val best = hits.maxByOrNull { TitleMatcher.score(title, it.title, it.altTitle) } ?: return null
        return best.takeIf { TitleMatcher.isConfidentMatch(title, it.title, it.altTitle) }
    }

    suspend fun browseDiscover(order: app.yomu.domain.catalog.DiscoverOrder, allowAdult: Boolean = false): List<TrackSearchResult> =
        browseDiscoverPage(order, allowAdult, page = 1).items

    suspend fun browseDiscoverPage(
        order: app.yomu.domain.catalog.DiscoverOrder,
        allowAdult: Boolean = false,
        page: Int = 1,
    ): TrackerPage<TrackSearchResult> {
        val primary = tryDiscoverProvider("AniList") {
            (trackers.tracker(TrackService.ANILIST) as? AniListTracker)?.browseDiscoverPage(order, allowAdult, page)
        }
        val primaryRes = primary.getOrNull()
        if (primaryRes != null && (primaryRes.items.isNotEmpty() || page > 1)) return primaryRes

        val fallbackRes = tryDiscoverProvider("Shikimori") {
            (trackers.tracker(TrackService.SHIKIMORI) as? ShikimoriTracker)?.browseDiscoverPage(order, allowAdult, page)
        }.getOrNull()
        if (fallbackRes != null && fallbackRes.items.isNotEmpty()) return fallbackRes

        primary.exceptionOrNull()?.let { throw it }
        return TrackerPage()
    }

    private suspend fun tryDiscoverProvider(
        label: String,
        block: suspend () -> TrackerPage<TrackSearchResult>?,
    ): Result<TrackerPage<TrackSearchResult>?> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Timber.w(e, "%s discover failed", label)
        Result.failure(e)
    }

    fun observeLink(entryId: Long): Flow<ExternalMetadata?> {
        val database = db ?: return settings.metadataLinks.flow.map { it[entryId] }
        return flow {
            ensureLegacyMigrated()
            emitAll(
                database.catalogExternalMetadata().observe(entryId).map { row ->
                    row?.payloadJson?.let { runCatching { metadataJson.decodeFromString(ExternalMetadata.serializer(), it) }.getOrNull() }
                },
            )
        }
    }

    suspend fun getLink(entryId: Long): ExternalMetadata? {
        val database = db ?: return settings.metadataLinks.get()[entryId]
        ensureLegacyMigrated()
        return withContext(Dispatchers.IO) {
            database.catalogExternalMetadata().get(entryId)?.payloadJson?.let {
                runCatching { metadataJson.decodeFromString(ExternalMetadata.serializer(), it) }.getOrNull()
            }
        }
    }

    /** Synchronous cache peek for any external metadata provider (including MangaBaka). */
    fun peekDetailsFor(meta: ExternalMetadata): TrackerTitleDetails? {
        val service = trackServiceOf(meta.providerKind)
        if (service != null) return peekTrackerTitle(service, meta.id)
        if (meta.providerKind == MetadataProvider.MANGABAKA) {
            val now = System.currentTimeMillis()
            return synchronized(mangaBakaDetailsCache) {
                mangaBakaDetailsCache[meta.id]?.takeIf { it.expiresAtMs > now }?.value
            }
        }
        return null
    }

    /** Rich public details for any matched metadata provider (AniList, Shikimori, MyAnimeList, MangaBaka). */
    suspend fun detailsFor(meta: ExternalMetadata): TrackerTitleDetails? {
        val service = trackServiceOf(meta.providerKind)
        if (service != null) return trackerTitle(service, meta.id)
        if (meta.providerKind != MetadataProvider.MANGABAKA) return null
        peekDetailsFor(meta)?.let { return it }
        inFlightMangaBakaDetails[meta.id]?.let { return it.await() }
        val deferred = kotlinx.coroutines.CompletableDeferred<TrackerTitleDetails?>()
        inFlightMangaBakaDetails.putIfAbsent(meta.id, deferred)?.let { return it.await() }
        dedupScope.launch {
            try {
                val mb = runCatching { MangaBakaClient.details(meta.id, client) }.getOrNull()
                if (mb == null) {
                    deferred.complete(null)
                    return@launch
                }
                val enriched = mb.anilistId?.let { alId ->
                    runCatching { trackerTitle(TrackService.ANILIST, alId) }.getOrNull()
                }
                val merged = if (enriched != null) {
                    val staff = enriched.initialStaff?.takeIf { it.items.isNotEmpty() } ?: mb.details.initialStaff
                    val sections = buildSet {
                        addAll(mb.details.sections)
                        addAll(enriched.sections)
                        if (staff != null && staff.items.isNotEmpty()) add(TrackerSection.STAFF)
                    }
                    mb.details.copy(
                        score = mb.details.score ?: enriched.score,
                        chapters = mb.details.chapters ?: enriched.chapters,
                        volumes = mb.details.volumes ?: enriched.volumes,
                        popularity = enriched.popularity,
                        favourites = enriched.favourites,
                        relatedAnime = enriched.relatedAnime,
                        initialRelated = enriched.initialRelated,
                        initialCharacters = enriched.initialCharacters,
                        initialStaff = staff,
                        initialRecommendations = enriched.initialRecommendations,
                        sections = sections,
                    )
                } else {
                    mb.details
                }
                synchronized(mangaBakaDetailsCache) {
                    mangaBakaDetailsCache[meta.id] = TimedCache(merged, System.currentTimeMillis() + DETAILS_CACHE_TTL_MS)
                }
                deferred.complete(merged)
            } catch (t: Throwable) {
                deferred.completeExceptionally(t)
            } finally {
                inFlightMangaBakaDetails.remove(meta.id, deferred)
            }
        }
        return deferred.await()
    }

    /** Synchronous cache peek so ViewModels can populate UI on frame 0 without layout jump or spinner. */
    fun peekTrackerTitle(service: TrackService, id: Long): TrackerTitleDetails? {
        val now = System.currentTimeMillis()
        return synchronized(detailsCache) {
            detailsCache[service to id]?.takeIf { it.expiresAtMs > now }?.value
        }
    }

    /**
     * The public page of a tracker title (C3): AniList and MyAnimeList answer without an account when the client is
     * configured. Null when the service does not expose pages or the title is gone.
     * Cached in memory for 15 minutes with in-flight request deduplication.
     */
    override suspend fun trackerTitle(service: TrackService, id: Long): TrackerTitleDetails? {
        val key = service to id
        val now = System.currentTimeMillis()
        synchronized(detailsCache) {
            detailsCache[key]?.takeIf { it.expiresAtMs > now }?.let { return it.value }
        }
        inFlightDetails[key]?.let { return it.await() }
        val deferred = kotlinx.coroutines.CompletableDeferred<TrackerTitleDetails?>()
        inFlightDetails.putIfAbsent(key, deferred)?.let { return it.await() }
        dedupScope.launch {
            try {
                val res = when (service) {
                    TrackService.ANILIST -> (trackers.tracker(service) as? AniListTracker)?.details(id)
                    TrackService.MYANIMELIST -> (trackers.tracker(service) as? MyAnimeListTracker)?.details(id)
                    TrackService.SHIKIMORI -> (trackers.tracker(service) as? ShikimoriTracker)?.titleDetails(id)
                    else -> null
                }
                if (res != null) {
                    synchronized(detailsCache) {
                        detailsCache[key] = TimedCache(res, System.currentTimeMillis() + DETAILS_CACHE_TTL_MS)
                    }
                }
                deferred.complete(res)
            } catch (t: Throwable) {
                deferred.completeExceptionally(t)
            } finally {
                inFlightDetails.remove(key, deferred)
            }
        }
        return deferred.await()
    }

    override suspend fun trackerPeople(service: TrackService, id: Long, section: TrackerSection, page: Int): TrackerPage<TrackerPerson> {
        val tracker = trackers.tracker(service) as? AniListTracker ?: return TrackerPage()
        return when (section) {
            TrackerSection.CHARACTERS -> tracker.characters(id, page)
            TrackerSection.STAFF -> tracker.staff(id, page)
            TrackerSection.RECOMMENDATIONS -> TrackerPage()
        }
    }

    override suspend fun trackerRecommendations(service: TrackService, id: Long, page: Int): TrackerPage<TrackerRecommendation> =
        (trackers.tracker(service) as? AniListTracker)?.recommendations(id, page) ?: TrackerPage()

    /** The reader's own entry on the service, shown on the page only with a working account. */
    override suspend fun trackFor(service: TrackService, id: Long): TrackEntity? = trackers.trackFor(service, id)

    /** Saves or updates the reader's entry directly on the service from the tracker title page. */
    override suspend fun saveTrackEntry(service: TrackService, entry: app.yomu.domain.tracking.TrackEntry): TrackEntity =
        trackers.saveDirectEntry(service, entry)

    /** The local title linked to this tracker title, if any. */
    override suspend fun localItemId(service: TrackService, id: Long): Long? = trackers.localItemId(service, id)

    override suspend fun localBookId(service: TrackService, id: Long): Long? = trackers.localBookId(service, id)

    override fun signedIn(service: TrackService): Boolean = trackers.tracker(service).loggedIn()

    /**
     * Explicit relations of a confirmed match: only AniList publishes them. A match from another provider has no list
     * here; the card simply shows none, and an offline or failing answer leaves it without the list.
     */
    suspend fun related(metadata: ExternalMetadata): List<RelatedTitle> {
        if (metadata.providerKind != MetadataProvider.ANILIST) return emptyList()
        return runCatching { (trackers.tracker(TrackService.ANILIST) as? AniListTracker)?.relations(metadata.id) }
            .onFailure { Timber.w(it, "Metadata relations") }
            .getOrNull()
            .orEmpty()
    }

    suspend fun setAutomaticLink(entryId: Long, metadata: ExternalMetadata) {
        val database = db
        if (database == null) {
            settings.setAutomaticMetadataLink(entryId, metadata)
            return
        }
        ensureLegacyMigrated()
        withContext(Dispatchers.IO) {
            if (settings.incognito.get()) return@withContext
            if (entryId.toString() in settings.metadataAutoMatchDismissed.get()) return@withContext
            if (database.catalogExternalMetadata().get(entryId) != null) return@withContext
            if (database.catalog().get(entryId) == null) return@withContext
            database.catalogExternalMetadata().upsert(
                CatalogExternalMetadataEntity(
                    entryId = entryId,
                    payloadJson = metadataJson.encodeToString(ExternalMetadata.serializer(), metadata),
                    updatedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun setManualLink(entryId: Long, metadata: ExternalMetadata?) {
        val database = db
        if (database == null) {
            settings.setManualMetadataLink(entryId, metadata)
            return
        }
        ensureLegacyMigrated()
        withContext(Dispatchers.IO) {
            if (metadata == null) {
                database.catalogExternalMetadata().delete(entryId)
                settings.metadataAutoMatchDismissed.update { it + entryId.toString() }
            } else {
                if (database.catalog().get(entryId) != null) {
                    database.catalogExternalMetadata().upsert(
                        CatalogExternalMetadataEntity(
                            entryId = entryId,
                            payloadJson = metadataJson.encodeToString(ExternalMetadata.serializer(), metadata),
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
                settings.metadataAutoMatchDismissed.update { it - entryId.toString() }
            }
        }
    }

    companion object {
        private const val AUTO_MATCH_LIMIT = 5
        private const val DETAILS_CACHE_TTL_MS = 15 * 60_000L
        private const val SEARCH_CACHE_TTL_MS = 5 * 60_000L
        private const val AUTO_MATCH_MISS_TTL_MS = 30 * 60_000L
        private val metadataJson = Json { ignoreUnknownKeys = true; encodeDefaults = false }

        fun trackServiceOf(provider: MetadataProvider?): TrackService? = when (provider) {
            MetadataProvider.ANILIST -> TrackService.ANILIST
            MetadataProvider.MYANIMELIST -> TrackService.MYANIMELIST
            MetadataProvider.SHIKIMORI -> TrackService.SHIKIMORI
            MetadataProvider.MANGABAKA, null -> null
        }
    }
}

/**
 * A tracker search hit as card metadata. The provider is recorded by its display name, which is what older saved
 * AniList links contain; the fields the provider actually supplied are listed for provenance.
 */
internal fun TrackSearchResult.toExternalMetadata(provider: MetadataProvider = MetadataProvider.ANILIST): ExternalMetadata =
    ExternalMetadata(
        provider = provider.displayName,
        id = remoteId,
        title = title,
        altTitle = altTitle?.takeIf { it.isNotBlank() && it != title },
        coverUrl = coverUrl,
        description = description,
        url = url,
        year = year,
        format = format,
        contentType = format?.lowercase(),
        country = country,
        tags = tags,
        provenance = listOfNotNull(
            "title",
            "cover".takeIf { !coverUrl.isNullOrBlank() },
            "description".takeIf { !description.isNullOrBlank() },
            "year".takeIf { year != null },
            "format".takeIf { !format.isNullOrBlank() },
        ),
    )
