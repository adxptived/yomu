package app.yomu.data.recommendations

import androidx.room.withTransaction
import app.yomu.core.database.RecAnchorEntity
import app.yomu.core.database.RecBookProjection
import app.yomu.core.database.RecCandidatePoolEntity
import app.yomu.core.database.RecCatalogItemProjection
import app.yomu.core.database.RecDisabledIntervalEntity
import app.yomu.core.database.RecExcludedWorkEntity
import app.yomu.core.database.RecHiddenWorkEntity
import app.yomu.core.database.RecImpressionEntity
import app.yomu.core.database.RecManualEditionEntity
import app.yomu.core.database.RecProfileStateEntity
import app.yomu.core.database.RecSemanticVectorEntity
import app.yomu.core.database.RecSignalSnapshotEntity
import app.yomu.core.database.RecSourceSelectionEntity
import app.yomu.core.database.RecTagPreferenceEntity
import app.yomu.core.database.RecTierWeightEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.SourceManager
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.catalog.SourceGroupInput
import app.yomu.domain.catalog.SourceGrouping
import app.yomu.domain.model.ReadingStatus
import app.yomu.domain.recommendations.DescriptionEmbedder
import app.yomu.domain.recommendations.DisabledInterval
import app.yomu.domain.recommendations.EditionAvailability
import app.yomu.domain.recommendations.EditionVariant
import app.yomu.domain.recommendations.EligibilityFilter
import app.yomu.domain.recommendations.EligibilityPolicy
import app.yomu.domain.recommendations.EnrichDetailsOutcome
import app.yomu.domain.recommendations.ExcludedWorkRecord
import app.yomu.domain.recommendations.ExpandSearchOutcome
import app.yomu.domain.recommendations.ExpandSearchPlan
import app.yomu.domain.recommendations.ExternalLinkId
import app.yomu.domain.recommendations.GenreFilterPlanner
import app.yomu.domain.recommendations.GenreFilterSourceCandidate
import app.yomu.domain.recommendations.HiddenWorkRecord
import app.yomu.domain.recommendations.NoOpDescriptionEmbedder
import app.yomu.domain.recommendations.ProfileInputSession
import app.yomu.domain.recommendations.ProfileInputTier
import app.yomu.domain.recommendations.ProfileInputWork
import app.yomu.domain.recommendations.RecommendationFeedSnapshot
import app.yomu.domain.recommendations.RecommendationProfileSummary
import app.yomu.domain.recommendations.RecommendationResetMode
import app.yomu.domain.recommendations.RecommendationScorer
import app.yomu.domain.recommendations.RecommendationTagOption
import app.yomu.domain.recommendations.RecommendationsRepository
import app.yomu.domain.recommendations.SignalSnapshotRecord
import app.yomu.domain.recommendations.SourcePickerEntry
import app.yomu.domain.recommendations.TagPreference
import app.yomu.domain.recommendations.TagPreferenceState
import app.yomu.domain.recommendations.TasteProfile
import app.yomu.domain.recommendations.TasteProfileBuilder
import app.yomu.domain.recommendations.TierInfluence
import app.yomu.domain.recommendations.WorkEditionGrouper
import app.yomu.domain.recommendations.WorkIdentityResolver
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.sources.mangadex.MangaDexSource
import app.yomu.sources.novels.RanobeLibSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Room-backed, transactionally consistent implementation of [RecommendationsRepository].
 */
class RecommendationsRepositoryImpl(
    private val db: YomuDatabase,
    private val settings: AppSettings,
    private val sources: SourceManager,
    private val catalog: CatalogRepository,
    private val network: NetworkMonitor?,
    private val ingestor: CandidatePoolIngestor,
    private val embedder: DescriptionEmbedder = NoOpDescriptionEmbedder,
) : RecommendationsRepository {

    private val dao = db.recommendations()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val expandRotationByGenre = ConcurrentHashMap<String, Int>()
    private val softRotationCursor = ConcurrentHashMap<String, Int>()

    override fun observeProfileSummary(): Flow<RecommendationProfileSummary> = combine(
        dao.observeProfileState(),
        dao.observeTagPreferences(),
        dao.observeHiddenWorks(),
        dao.observeExcludedWorks(),
        dao.observeAnchors(),
        dao.observeSelectedSourceIds(),
    ) { arr ->
        val state = arr[0] as RecProfileStateEntity? ?: RecProfileStateEntity()
        @Suppress("UNCHECKED_CAST")
        val tags = arr[1] as List<RecTagPreferenceEntity>
        @Suppress("UNCHECKED_CAST")
        val hidden = arr[2] as List<RecHiddenWorkEntity>
        @Suppress("UNCHECKED_CAST")
        val excluded = arr[3] as List<RecExcludedWorkEntity>
        @Suppress("UNCHECKED_CAST")
        val anchors = arr[4] as List<RecAnchorEntity>
        @Suppress("UNCHECKED_CAST")
        val selectedSources = arr[5] as List<Long>
        RecommendationProfileSummary(
            generation = state.generation,
            onboardingCompleted = state.onboardingCompleted,
            bannerDismissed = state.bannerDismissed,
            resetBoundaryMs = state.resetBoundaryMs,
            likedCount = tags.count { it.state == TagPreferenceState.LIKED.name },
            excludedCount = tags.count { it.state == TagPreferenceState.EXCLUDED.name },
            hiddenWorksCount = hidden.size,
            excludedWorksCount = excluded.size,
            anchoredWorksCount = anchors.size,
            manualSourceSelectionActive = state.manualSourceSelection,
            selectedSourceIds = selectedSources.toSet(),
            includeLocalLibrary = state.includeLocalLibrary,
        )
    }

    override fun observeTagPreferences(): Flow<List<TagPreference>> =
        dao.observeTagPreferences().map { list -> list.mapNotNull { it.toDomain() } }

    override fun observeHiddenWorks(): Flow<List<HiddenWorkRecord>> =
        dao.observeHiddenWorks().map { list ->
            list.map { HiddenWorkRecord(it.workIdentity, it.title, it.sourceName, it.hiddenAtMs) }
        }

    override fun observeExcludedWorks(): Flow<List<ExcludedWorkRecord>> =
        dao.observeExcludedWorks().map { list ->
            list.map { ExcludedWorkRecord(it.workIdentity, it.title, it.excludedAtMs) }
        }

    override fun observeTierOverrides(): Flow<Map<Long, TierInfluence>> =
        dao.observeTierWeights().map { list ->
            list.mapNotNull { row ->
                runCatching { TierInfluence.valueOf(row.influence) }.getOrNull()?.let { row.tierId to it }
            }.toMap()
        }

    override fun observeCandidatePoolCount(): Flow<Int> = dao.observeCandidatePoolCount()

    private data class LoadedProfileContext(
        val profile: TasteProfile,
        val state: RecProfileStateEntity,
        val hiddenWorks: Set<String>,
        val books: List<RecBookProjection>,
        val bookTagsByBookId: Map<Long, List<String>>,
        val catalogItems: List<RecCatalogItemProjection>,
    )

    override suspend fun loadTasteProfile(nowMs: Long): TasteProfile = withContext(Dispatchers.IO) {
        loadTasteProfileContext(nowMs).profile
    }

    private suspend fun loadTasteProfileContext(nowMs: Long): LoadedProfileContext {
        val state = dao.getProfileState() ?: RecProfileStateEntity()
        val tagPrefs = dao.getTagPreferences().mapNotNull { it.toDomain() }
        val tierOverrides = dao.getTierWeights().mapNotNull { row ->
            runCatching { TierInfluence.valueOf(row.influence) }.getOrNull()?.let { row.tierId to it }
        }.toMap()
        val anchors = dao.getAnchors().map { it.workIdentity }.toSet()
        val excludedFromAnalysis = dao.getExcludedWorks().map { it.workIdentity }.toSet()
        val hiddenWorks = dao.getHiddenWorks().map { it.workIdentity }.toSet()
        val snapshots = dao.getSignalSnapshots().associate {
            it.workIdentity to SignalSnapshotRecord(it.workIdentity, it.score100, it.tierId, it.isLocalFavorite)
        }
        val disabledIntervals = dao.getDisabledIntervals().map { DisabledInterval(it.startMs, it.endMs) }
        val useHistory = settings.recommendationsUseHistory.get()

        val tiers = dao.getAllRatingTiers().map { ProfileInputTier(it.id, it.name, it.position) }
        val books = dao.getBooksWithRatings()
        val bookTagsByBookId = dao.getAllBookTags().groupBy({ it.bookId }, { it.tagName })
        val catalogItems = dao.getRelevantCatalogItemsWithRatings()
        val readCatalogItemIds = dao.getCatalogItemIdsWithReadChapters().toSet()

        val bookIdentityById = HashMap<Long, String>(books.size)
        val bookAudioById = HashMap<Long, Boolean>(books.size)
        val inputWorks = ArrayList<ProfileInputWork>(books.size + catalogItems.size)

        for (b in books) {
            val identity = WorkIdentityResolver.forLocal(b.fileHash, b.uri)
            bookIdentityById[b.id] = identity
            val isAudio = b.format.equals("AUDIO", ignoreCase = true) ||
                b.format.equals("MP3", ignoreCase = true) ||
                b.format.equals("M4B", ignoreCase = true)
            bookAudioById[b.id] = isAudio
            val status = runCatching { ReadingStatus.valueOf(b.status) }.getOrDefault(ReadingStatus.NEW)
            inputWorks.add(
                ProfileInputWork(
                    workIdentity = identity,
                    title = b.title,
                    author = b.authorsText.takeIf { it.isNotBlank() },
                    genres = bookTagsByBookId[b.id].orEmpty(),
                    content = when {
                        isAudio -> SourceContent.AUDIO.name
                        b.isManga -> SourceContent.MANGA.name
                        else -> SourceContent.BOOK.name
                    },
                    description = b.description,
                    score100 = b.score100 ?: 0,
                    legacyStars5 = b.rating,
                    tierId = b.tierId,
                    isLocalFavorite = b.favorite,
                    isOnlineSaved = false,
                    isCompleted = status == ReadingStatus.FINISHED,
                    isDropped = status == ReadingStatus.DROPPED,
                    isPlanToRead = status == ReadingStatus.PLAN_TO_READ,
                    isStarted = b.progress > 0.01f || status == ReadingStatus.READING,
                    isAudio = isAudio,
                    updatedAtMs = maxOf(b.ratingUpdatedAt ?: 0L, b.metaUpdatedAt),
                ),
            )
        }

        val catalogIdentityById = HashMap<Long, String>(catalogItems.size)
        val catalogAudioById = HashMap<Long, Boolean>(catalogItems.size)
        for (c in catalogItems) {
            val identity = WorkIdentityResolver.forCatalog(c.sourceId, c.url)
            catalogIdentityById[c.id] = identity
            val isAudio = c.type.equals(SourceContent.AUDIO.name, ignoreCase = true)
            catalogAudioById[c.id] = isAudio
            val genres = GenreMatcher.splitRawTag(c.genres).ifEmpty {
                c.genres.split(',', '|').map { it.trim() }.filter { it.isNotEmpty() }
            }
            val hasReadChapters = c.id in readCatalogItemIds
            inputWorks.add(
                ProfileInputWork(
                    workIdentity = identity,
                    title = c.title,
                    author = c.author,
                    genres = genres,
                    content = c.type,
                    description = c.description,
                    score100 = c.score100 ?: 0,
                    legacyStars5 = 0,
                    tierId = c.tierId,
                    isLocalFavorite = false,
                    isOnlineSaved = c.favorite,
                    isCompleted = false,
                    isDropped = false,
                    isPlanToRead = c.favorite && !hasReadChapters,
                    isStarted = hasReadChapters,
                    isAudio = isAudio,
                    updatedAtMs = maxOf(c.ratingUpdatedAt ?: 0L, c.lastUpdateAt),
                ),
            )
        }

        // Also include anchored works from candidate pool so "More like this" on an unread card works immediately.
        val knownWorkIds = inputWorks.mapTo(HashSet()) { it.workIdentity }
        val missingAnchors = anchors.filter { it !in knownWorkIds }
        if (missingAnchors.isNotEmpty()) {
            val poolAnchors = missingAnchors.chunked(500).flatMap { dao.getCandidatesByIdentities(it) }
            for (p in poolAnchors) {
                inputWorks.add(
                    ProfileInputWork(
                        workIdentity = p.workIdentity,
                        title = p.title,
                        author = p.author,
                        genres = decodeGenres(p.genresJson),
                        content = p.content,
                        description = p.description,
                        updatedAtMs = p.fetchedAtMs,
                    ),
                )
            }
        }

        val sinceMs = maxOf(nowMs - TasteProfileBuilder.HISTORY_WINDOW_MS, state.resetBoundaryMs)
        val rawSessions = if (useHistory) dao.getVisibleSessionsSince(sinceMs) else emptyList()
        val inputSessions = rawSessions.mapNotNull { row ->
            val identity = when {
                row.bookId != null -> bookIdentityById[row.bookId]
                row.catalogItemId != null -> catalogIdentityById[row.catalogItemId]
                else -> null
            } ?: return@mapNotNull null
            val isAudio = when {
                row.bookId != null -> bookAudioById[row.bookId] ?: false
                row.catalogItemId != null -> catalogAudioById[row.catalogItemId] ?: false
                else -> false
            }
            ProfileInputSession(
                sessionId = row.id,
                workIdentity = identity,
                startedAtMs = row.startedAt,
                durationMs = row.durationMs,
                pages = row.pages,
                chars = row.chars,
                isAudio = isAudio,
                isKnownFormat = true,
            )
        }

        val profile = TasteProfileBuilder.build(
            generation = state.generation,
            nowMs = nowMs,
            tagPreferences = tagPrefs,
            works = inputWorks,
            sessions = inputSessions,
            tiers = tiers,
            tierOverrides = tierOverrides,
            anchoredWorkIdentities = anchors,
            excludedFromAnalysisIdentities = excludedFromAnalysis,
            hiddenWorkIdentities = hiddenWorks,
            useHistory = useHistory,
            resetBoundaryMs = state.resetBoundaryMs,
            signalSnapshots = snapshots,
            disabledIntervals = disabledIntervals,
        )
        return LoadedProfileContext(
            profile = profile,
            state = state,
            hiddenWorks = hiddenWorks,
            books = books,
            bookTagsByBookId = bookTagsByBookId,
            catalogItems = catalogItems,
        )
    }

    private suspend fun awaitSourcesReady() {
        if (!sources.ready.value) {
            withTimeoutOrNull(SOURCES_READY_TIMEOUT_MS) { sources.ready.first { it } }
        }
    }

    override suspend fun buildFeedSnapshot(
        formatFilter: String?,
        genreFilter: String?,
        offlineMode: Boolean,
        onlyOnDevice: Boolean,
        nowMs: Long,
    ): RecommendationFeedSnapshot = withContext(Dispatchers.IO) {
        awaitSourcesReady()
        val ctx = loadTasteProfileContext(nowMs)
        val state = ctx.state
        val profile = ctx.profile

        val allSources = sources.infos.value
        val sourceById = allSources.associateBy { it.id }
        val globallyHidden = settings.hiddenSources.get().mapNotNull { it.toLongOrNull() }.toSet()
        val enabledSourceIds = allSources.filter { it.enabled && it.id !in globallyHidden }.map { it.id }.toSet()
        val allowedSourceIds = if (state.manualSourceSelection) {
            dao.getSelectedSourceIds().toSet()
        } else {
            null
        }
        val contentPref = settings.contentPreference.get()
        val hideNsfwInFeed = settings.hideNsfwInCatalogFeed.get()
        val rawAllowedLangs = settings.catalogLanguages.get()
        val allowedLangs = if (rawAllowedLangs.any { it == "*" || it.equals("all", true) || it.equals("multi", true) }) {
            emptySet()
        } else {
            rawAllowedLangs
        }
        val preferredContentTypes = settings.preferredContentTypes.get()
        val hiddenWorks = ctx.hiddenWorks
        val manualEditions = dao.getManualEditions().associate { it.workIdentity to it.variantKey }

        // Reuse already-loaded books, tags and catalog items (avoids 5 duplicate full-table scans).
        val books = ctx.books
        val bookTagsByBookId = ctx.bookTagsByBookId
        val catalogItems = ctx.catalogItems
        val readCatalogItemIds = dao.getCatalogItemIdsWithReadChapters().toSet()

        val knownReadOrSaved = HashSet<String>()
        val unreadLibraryIds = HashSet<String>()
        val bookmarkedIds = HashSet<String>()
        val earliestUnreadVolBySeries = HashMap<String, Float>()
        val localUnreadVariants = ArrayList<EditionVariant>()

        for (b in books) {
            val identity = WorkIdentityResolver.forLocal(b.fileHash, b.uri)
            knownReadOrSaved.add(identity)
            bookmarkedIds.add(identity)
            val status = runCatching { ReadingStatus.valueOf(b.status) }.getOrDefault(ReadingStatus.NEW)
            val isUnreadUnrated = (status == ReadingStatus.NEW || status == ReadingStatus.PLAN_TO_READ) &&
                b.progress <= 0.01f &&
                (b.score100 ?: 0) == 0 &&
                b.rating == 0 &&
                b.tierId == null
            if (isUnreadUnrated) {
                unreadLibraryIds.add(identity)
                val seriesKey = b.seriesName?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
                val seriesIdx = b.seriesIndex
                if (seriesKey != null && seriesIdx != null) {
                    val prev = earliestUnreadVolBySeries[seriesKey]
                    if (prev == null || seriesIdx < prev) {
                        earliestUnreadVolBySeries[seriesKey] = seriesIdx
                    }
                }
                localUnreadVariants.add(
                    toLocalVariant(b, identity, bookTagsByBookId[b.id].orEmpty()),
                )
            }
        }

        for (c in catalogItems) {
            val identity = WorkIdentityResolver.forCatalog(c.sourceId, c.url)
            if (c.favorite) bookmarkedIds.add(identity)
            if (c.favorite || (c.score100 ?: 0) > 0 || c.tierId != null || c.id in readCatalogItemIds) {
                knownReadOrSaved.add(identity)
            }
        }

        var poolRows = dao.getAllCandidates()
        // Seed candidate pool from existing hub_feed_cache on first open (e.g. right after v25->v26 upgrade)
        // so existing users never see an empty Recommendations tab when HubFeedCache already has shelves.
        if (poolRows.isEmpty() && !settings.incognito.get() && settings.recommendationsEnabled.get()) {
            seedPoolFromHubFeedCache(sourceById)
            poolRows = dao.getAllCandidates()
        }
        val poolVariants = poolRows.map { row ->
            val srcInfo = sourceById[row.sourceId]
            EditionVariant(
                variantKey = row.variantKey,
                workIdentity = row.workIdentity,
                sourceId = row.sourceId,
                sourceName = srcInfo?.name ?: row.sourceName,
                url = row.url,
                title = row.title,
                author = row.author,
                language = row.language,
                content = row.content,
                coverUrl = row.coverUrl,
                description = row.description,
                genres = decodeGenres(row.genresJson),
                isNsfw = row.isNsfw || (srcInfo?.isNsfw == true),
                isPinnedSource = srcInfo?.pinned == true,
                availability = runCatching { EditionAvailability.valueOf(row.availability) }
                    .getOrDefault(EditionAvailability.NEEDS_CHECK),
                isLocal = false,
                seriesKey = row.seriesKey,
                volumeNumber = row.volumeNumber,
                externalIds = decodeExternalIds(row.externalIdsJson),
                fetchedAtMs = row.fetchedAtMs,
                contextId = row.contextId,
                fromSearchFilterTag = row.fromSearchFilterTag,
            )
        }

        val policy = EligibilityPolicy(
            contentPreference = contentPref,
            hideNsfwInFeed = hideNsfwInFeed,
            allowedSourceIds = allowedSourceIds,
            enabledSourceIds = enabledSourceIds,
            globallyHiddenSourceIds = globallyHidden,
            allowedLanguages = allowedLangs,
            formatFilter = formatFilter,
            excludedTags = profile.excludedTags,
            hiddenWorkIdentities = hiddenWorks,
            knownReadOrSavedIdentities = knownReadOrSaved,
            unreadLibraryIdentities = unreadLibraryIds,
            includeLocalLibrary = state.includeLocalLibrary,
            offlineOnlyOnDevice = onlyOnDevice,
            earliestUnreadVolumeBySeries = earliestUnreadVolBySeries,
        )

        val eligibility = EligibilityFilter.filterVariants(
            variants = poolVariants + localUnreadVariants,
            policy = policy,
        )

        val candidates = WorkEditionGrouper.group(
            variants = eligibility.eligibleVariants,
            preferredLanguages = allowedLangs,
            manualEditionByWork = manualEditions,
            unreadLibraryWorkIdentities = unreadLibraryIds,
        )

        // Optional semantic embeddings (Stage 4: runs only when embedder is downloaded & available).
        val (candidateEmbeddings, positiveEmbeddings) = loadSemanticEmbeddingsIfAvailable(
            profile = profile,
            candidates = candidates,
            nowMs = nowMs,
        )

        val impressions = dao.getImpressionsSince(nowMs - RecommendationScorer.IMPRESSION_COOLDOWN_MS)
            .associate { it.workIdentity to it.lastShownAtMs }

        val dayKey = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault()).toLocalDate().toString()

        RecommendationScorer.scoreAndAssemble(
            profile = profile,
            candidates = candidates,
            dayKey = dayKey,
            nowMs = nowMs,
            recentImpressionsMs = impressions,
            bookmarkedWorkIdentities = bookmarkedIds,
            offlineMode = offlineMode,
            skippedUntaggedCount = eligibility.skippedUntaggedCount,
            candidateEmbeddings = candidateEmbeddings,
            positiveExampleEmbeddings = positiveEmbeddings,
            activeGenreFilter = genreFilter,
            preferredContentTypes = preferredContentTypes,
        )
    }

    override suspend fun getSourcePickerEntries(): List<SourcePickerEntry> = withContext(Dispatchers.IO) {
        awaitSourcesReady()
        val coveredIds = dao.getCoveredSourceIds().toSet()
        val globallyHidden = settings.hiddenSources.get().mapNotNull { it.toLongOrNull() }.toSet()
        val contentPref = settings.contentPreference.get()
        val hideNsfwInFeed = settings.hideNsfwInCatalogFeed.get()
        val visibleSources = sources.infos.value.filter { info ->
            info.enabled &&
                info.id !in globallyHidden &&
                contentPref.allows(info.isNsfw) &&
                (!hideNsfwInFeed || !info.isNsfw)
        }
        val entries = visibleSources.map { info ->
            val groupKey = SourceGrouping.groupKeyOf(
                SourceGroupInput(
                    id = info.id,
                    name = info.name,
                    lang = info.lang,
                    contentName = info.content.name,
                    kindName = info.kind.name,
                    extensionPkg = info.extensionPkg,
                    pinned = info.pinned,
                    enabled = info.enabled,
                    isNsfw = info.isNsfw,
                    hidden = false,
                    lastUsedAt = info.lastUsedAt,
                ),
            )
            SourcePickerEntry(
                sourceId = info.id,
                groupKey = groupKey,
                name = info.name,
                lang = info.lang,
                content = info.content.name,
                pinned = info.pinned,
                supportsGenreSearch = info.capabilities.search,
                hasCachedCards = info.id in coveredIds,
                isLocalLibrary = false,
            )
        }.sortedWith(compareByDescending<SourcePickerEntry> { it.pinned }.thenBy { it.name.lowercase(Locale.ROOT) })

        val localEntry = SourcePickerEntry(
            sourceId = LOCAL_LIBRARY_SOURCE_ID,
            groupKey = "LOCAL_LIBRARY",
            name = "Library",
            lang = "",
            content = SourceContent.BOOK.name,
            pinned = false,
            supportsGenreSearch = false,
            hasCachedCards = true,
            isLocalLibrary = true,
        )
        entries + localEntry
    }

    override suspend fun getAvailableSourceTags(russian: Boolean): List<RecommendationTagOption> = withContext(Dispatchers.IO) {
        awaitSourcesReady()
        val globallyHidden = settings.hiddenSources.get().mapNotNull { it.toLongOrNull() }.toSet()
        val contentPref = settings.contentPreference.get()
        val hideNsfw = settings.hideNsfwInCatalogFeed.get()
        val state = dao.getProfileState() ?: RecProfileStateEntity()
        val selectedIds = if (state.manualSourceSelection) dao.getSelectedSourceIds().toSet() else null

        val visibleSources = sources.infos.value.filter { info ->
            info.enabled &&
                info.id !in globallyHidden &&
                contentPref.allows(info.isNsfw) &&
                (!hideNsfw || !info.isNsfw) &&
                (selectedIds == null || info.id in selectedIds)
        }

        data class Acc(
            val canonicalKey: String,
            var displayLabel: String,
            val sourceIds: MutableSet<Long>,
            val isCanonicalGenre: Boolean,
            var isAdult: Boolean,
        )

        val merged = LinkedHashMap<String, Acc>()

        // 1. Seed canonical genres so core categories are always available and properly localized.
        for (g in GenreMatcher.CANONICAL_GENRES) {
            merged[g.key] = Acc(
                canonicalKey = g.key,
                displayLabel = if (russian) g.ru else g.en,
                sourceIds = LinkedHashSet(),
                isCanonicalGenre = true,
                isAdult = false,
            )
        }

        fun absorbRawTag(raw: String, sourceId: Long?, sourceIsNsfw: Boolean) {
            for (part in GenreMatcher.splitRawTag(raw)) {
                val clean = part.trim()
                if (clean.isEmpty()) continue
                val canonical = GenreMatcher.findGenre(clean)
                val key = canonical?.key ?: GenreMatcher.normalize(clean)
                if (key.isEmpty() || key in GenreMatcher.NON_MEANINGFUL_TAGS) continue
                val adultTag = EligibilityFilter.isAdultTag(clean) || sourceIsNsfw
                if ((contentPref == app.yomu.domain.catalog.ContentPreference.SAFE || hideNsfw) && adultTag) continue
                val prev = merged[key]
                if (prev == null) {
                    val label = canonical?.let { if (russian) it.ru else it.en } ?: clean.replaceFirstChar {
                        if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
                    }
                    val srcSet = LinkedHashSet<Long>()
                    if (sourceId != null) srcSet.add(sourceId)
                    merged[key] = Acc(
                        canonicalKey = key,
                        displayLabel = label,
                        sourceIds = srcSet,
                        isCanonicalGenre = canonical != null,
                        isAdult = adultTag,
                    )
                } else {
                    if (sourceId != null) prev.sourceIds.add(sourceId)
                    if (!adultTag) prev.isAdult = false
                }
            }
        }

        // 2. Collect filter tags across enabled sources (warming MangaDex/RanobeLib tag catalogs when online).
        val online = network?.isOnline != false
        // Only these two adapters can fetch missing options. Start those requests together
        // while we scan local tags, so timeouts do not accumulate across sources.
        val warming = visibleSources.mapNotNull { info ->
            val src = sources.get(info.id) ?: return@mapNotNull null
            val options = SourceFilterExtractor.extractGenreOptions(src)
            if (online && options.isEmpty() && (src is MangaDexSource || src is RanobeLibSource)) {
                async {
                    try {
                        withTimeoutOrNull(WARM_TAGS_TIMEOUT_MS) {
                            when (src) {
                                is MangaDexSource -> src.warmTagCatalog()
                                is RanobeLibSource -> src.warmGenres()
                                else -> Unit
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // An unavailable catalog must not hide local tags.
                    }
                    info to SourceFilterExtractor.extractGenreOptions(src)
                }
            } else {
                for (opt in options) absorbRawTag(opt.label, info.id, info.isNsfw)
                null
            }
        }

        // 3. Collect real tags observed in candidate pool cards, catalog items, and local library books.
        for (rawJson in runCatching { dao.getAllCandidateGenresJson() }.getOrDefault(emptyList())) {
            for (tag in decodeGenres(rawJson)) {
                absorbRawTag(tag, sourceId = null, sourceIsNsfw = false)
            }
        }
        for (rawGenres in runCatching { dao.getAllCatalogItemGenres() }.getOrDefault(emptyList())) {
            absorbRawTag(rawGenres, sourceId = null, sourceIsNsfw = false)
        }
        for (bookTag in runCatching { dao.getAllBookTags() }.getOrDefault(emptyList())) {
            absorbRawTag(bookTag.tagName, sourceId = null, sourceIsNsfw = false)
        }

        for ((info, options) in warming.awaitAll()) {
            for (opt in options) absorbRawTag(opt.label, info.id, info.isNsfw)
        }

        merged.values
            .map {
                RecommendationTagOption(
                    canonicalKey = it.canonicalKey,
                    displayLabel = it.displayLabel,
                    sourceCount = it.sourceIds.size,
                    isCanonicalGenre = it.isCanonicalGenre,
                    isAdult = it.isAdult,
                )
            }
            .sortedWith(
                compareByDescending<RecommendationTagOption> { it.isCanonicalGenre }
                    .thenByDescending { it.sourceCount }
                    .thenBy { it.displayLabel.lowercase(Locale.ROOT) },
            )
    }

    override suspend fun saveSourceSelection(
        selectedSourceIds: Set<Long>,
        includeLocalLibrary: Boolean,
        allAvailableSelected: Boolean,
    ) {
        db.withTransaction {
            val state = dao.getProfileState() ?: RecProfileStateEntity()
            dao.clearSelectedSources()
            if (!allAvailableSelected && selectedSourceIds.isNotEmpty()) {
                dao.insertSelectedSources(selectedSourceIds.map { RecSourceSelectionEntity(it) })
            }
            dao.upsertProfileState(
                state.copy(
                    generation = state.generation + 1L,
                    manualSourceSelection = !allAvailableSelected,
                    includeLocalLibrary = includeLocalLibrary,
                ),
            )
        }
    }

    override suspend fun saveTagPreferences(preferences: List<TagPreference>) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val state = dao.getProfileState() ?: RecProfileStateEntity()
            dao.clearTagPreferences()
            val toSave = preferences.filter { it.state != TagPreferenceState.NEUTRAL }.map {
                RecTagPreferenceEntity(
                    tagKey = TasteProfileBuilder.canonicalizeTag(it.tagKey),
                    state = it.state.name,
                    isCanonicalGenre = it.isCanonicalGenre,
                    sourceScopeId = it.sourceScopeId,
                    updatedAt = now,
                )
            }
            if (toSave.isNotEmpty()) dao.upsertTagPreferences(toSave)
            dao.upsertProfileState(
                state.copy(
                    generation = state.generation + 1L,
                    onboardingCompleted = true,
                ),
            )
        }
    }

    override suspend fun setTagPreference(tagKey: String, state: TagPreferenceState, isCanonicalGenre: Boolean) {
        val canonical = TasteProfileBuilder.canonicalizeTag(tagKey)
        if (canonical.isEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            if (state == TagPreferenceState.NEUTRAL) {
                dao.deleteTagPreference(canonical)
            } else {
                dao.upsertTagPreference(
                    RecTagPreferenceEntity(
                        tagKey = canonical,
                        state = state.name,
                        isCanonicalGenre = isCanonicalGenre,
                        updatedAt = now,
                    ),
                )
            }
            dao.upsertProfileState(current.copy(generation = current.generation + 1L))
        }
    }

    override suspend fun hideWork(workIdentity: String, title: String, sourceName: String?) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            // Spec: "Не интересно" also removes any active anchor ("Больше похожего").
            dao.deleteAnchor(workIdentity)
            dao.upsertHiddenWork(RecHiddenWorkEntity(workIdentity, title, sourceName, now))
            dao.upsertProfileState(current.copy(generation = current.generation + 1L))
        }
    }

    override suspend fun unhideWork(workIdentity: String, restoreAnchor: Boolean) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            dao.deleteHiddenWork(workIdentity)
            if (restoreAnchor) {
                dao.upsertAnchor(RecAnchorEntity(workIdentity, now))
            }
            dao.upsertProfileState(current.copy(generation = current.generation + 1L))
        }
    }

    override suspend fun setAnchor(workIdentity: String, anchored: Boolean) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            if (anchored) {
                dao.upsertAnchor(RecAnchorEntity(workIdentity, now))
            } else {
                dao.deleteAnchor(workIdentity)
            }
            dao.upsertProfileState(current.copy(generation = current.generation + 1L))
        }
    }

    override suspend fun excludeWorkFromAnalysis(workIdentity: String, title: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            dao.deleteAnchor(workIdentity)
            dao.upsertExcludedWork(RecExcludedWorkEntity(workIdentity, title, now))
            dao.upsertProfileState(current.copy(generation = current.generation + 1L))
        }
    }

    override suspend fun restoreWorkToAnalysis(workIdentity: String) {
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            dao.deleteExcludedWork(workIdentity)
            dao.upsertProfileState(current.copy(generation = current.generation + 1L))
        }
    }

    override suspend fun setTierInfluence(tierId: Long, influence: TierInfluence?) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            if (influence == null) {
                dao.deleteTierWeight(tierId)
            } else {
                dao.upsertTierWeight(RecTierWeightEntity(tierId, influence.name, now))
            }
            dao.upsertProfileState(current.copy(generation = current.generation + 1L))
        }
    }

    override suspend fun selectManualEdition(workIdentity: String, variantKey: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            dao.upsertManualEdition(RecManualEditionEntity(workIdentity, variantKey, now))
        }
    }

    override suspend fun recordImpression(workIdentity: String, nowMs: Long) {
        if (settings.incognito.get() || !settings.recommendationsEnabled.get()) return
        withContext(Dispatchers.IO) {
            val existing = dao.getImpression(workIdentity)
            dao.upsertImpression(
                RecImpressionEntity(
                    workIdentity = workIdentity,
                    lastShownAtMs = nowMs,
                    showCount = (existing?.showCount ?: 0) + 1,
                ),
            )
            dao.pruneImpressions(nowMs - RecommendationScorer.IMPRESSION_COOLDOWN_MS * 2)
        }
    }

    override suspend fun markOnboardingCompleted() {
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            dao.upsertProfileState(current.copy(onboardingCompleted = true))
        }
    }

    override suspend fun dismissProfileHintBanner() {
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            dao.upsertProfileState(current.copy(bannerDismissed = true))
        }
    }

    override suspend fun reset(mode: RecommendationResetMode) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            when (mode) {
                RecommendationResetMode.CLEAR_GENRES -> {
                    dao.clearTagPreferences()
                    dao.upsertProfileState(current.copy(generation = current.generation + 1L))
                }
                RecommendationResetMode.RETRAIN -> {
                    captureSignalSnapshots(now)
                    dao.clearAnchors()
                    dao.clearImpressions()
                    dao.clearSemanticVectors()
                    dao.upsertProfileState(
                        current.copy(
                            generation = current.generation + 1L,
                            resetBoundaryMs = now,
                        ),
                    )
                }
                RecommendationResetMode.RESET_ALL -> {
                    captureSignalSnapshots(now)
                    dao.clearTagPreferences()
                    dao.clearHiddenWorks()
                    dao.clearExcludedWorks()
                    dao.clearAnchors()
                    dao.clearTierWeights()
                    dao.clearManualEditions()
                    dao.clearImpressions()
                    dao.clearSemanticVectors()
                    dao.upsertProfileState(
                        current.copy(
                            generation = current.generation + 1L,
                            resetBoundaryMs = now,
                            bannerDismissed = false,
                        ),
                    )
                }
            }
        }
    }

    override suspend fun restorePreResetData() {
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            dao.clearSignalSnapshots()
            dao.upsertProfileState(
                current.copy(
                    generation = current.generation + 1L,
                    resetBoundaryMs = 0L,
                ),
            )
        }
    }

    override suspend fun onRecommendationsEnabledChanged(enabled: Boolean, nowMs: Long) {
        updateDisabledInterval(KIND_RECOMMENDATIONS, enabled, nowMs)
    }

    override suspend fun onUseHistoryChanged(useHistory: Boolean, nowMs: Long) {
        updateDisabledInterval(KIND_HISTORY, useHistory, nowMs)
    }

    override suspend fun invalidateSource(sourceId: Long) {
        db.withTransaction {
            val current = dao.getProfileState() ?: RecProfileStateEntity()
            dao.deleteCandidatesBySource(sourceId)
            dao.deleteSelectedSource(sourceId)
            dao.upsertProfileState(current.copy(generation = current.generation + 1L))
        }
    }

    override suspend fun invalidateSearchOriginCandidates() {
        ingestor.invalidateSearchOrigin()
    }

    override suspend fun planExpandSearch(genreKey: String?, formatFilter: String?): ExpandSearchPlan? =
        withContext(Dispatchers.IO) {
            awaitSourcesReady()
            val state = dao.getProfileState() ?: RecProfileStateEntity()
            val selectedIds = if (state.manualSourceSelection) dao.getSelectedSourceIds().toSet() else null
            val coveredIds = dao.getCoveredSourceIds().toSet()
            val globallyHidden = settings.hiddenSources.get().mapNotNull { it.toLongOrNull() }.toSet()
            val contentPref = settings.contentPreference.get()
            val hideNsfw = settings.hideNsfwInCatalogFeed.get()

            val targetGenre = genreKey?.takeIf { it.isNotBlank() }
                ?: dao.getTagPreferences().firstOrNull { it.state == TagPreferenceState.LIKED.name }?.tagKey
                ?: loadTasteProfileContext(System.currentTimeMillis()).profile.genreWeights
                    .entries.maxByOrNull { it.value }?.key
                ?: "fantasy"

            val eligibleInfos = sources.infos.value.filter { info ->
                info.enabled &&
                    info.capabilities.search &&
                    info.id !in globallyHidden &&
                    contentPref.allows(info.isNsfw) &&
                    (!hideNsfw || !info.isNsfw) &&
                    (selectedIds == null || info.id in selectedIds) &&
                    (formatFilter == null || info.content.name.equals(formatFilter, ignoreCase = true))
            }

            val online = network?.isOnline != false
            val filterCandidates = eligibleInfos.mapNotNull { info ->
                val src = sources.get(info.id) ?: return@mapNotNull null
                var options = SourceFilterExtractor.extractGenreOptions(src)
                if (options.isEmpty() && online) {
                    runCatching {
                        withTimeoutOrNull(WARM_TAGS_TIMEOUT_MS) {
                            when (src) {
                                is MangaDexSource -> src.warmTagCatalog()
                                is RanobeLibSource -> src.warmGenres()
                            }
                        }
                    }
                    options = SourceFilterExtractor.extractGenreOptions(src)
                }
                if (options.isEmpty()) return@mapNotNull null
                val groupKey = SourceGrouping.groupKeyOf(
                    SourceGroupInput(
                        id = info.id,
                        name = info.name,
                        lang = info.lang,
                        contentName = info.content.name,
                        kindName = info.kind.name,
                        extensionPkg = info.extensionPkg,
                        pinned = info.pinned,
                        enabled = info.enabled,
                        isNsfw = info.isNsfw,
                        hidden = false,
                        lastUsedAt = info.lastUsedAt,
                    ),
                )
                GenreFilterSourceCandidate(
                    sourceId = info.id,
                    sourceName = info.name,
                    groupKey = groupKey,
                    lang = info.lang,
                    pinned = info.pinned,
                    hasCachedCards = info.id in coveredIds,
                    supportsSearch = info.capabilities.search,
                    genreOptions = options,
                )
            }

            GenreFilterPlanner.plan(
                genreKey = targetGenre,
                sources = filterCandidates,
                rotationCursorByGenre = expandRotationByGenre,
            )
        }

    override suspend fun executeExpandSearch(plan: ExpandSearchPlan): ExpandSearchOutcome =
        withContext(Dispatchers.IO) {
            if (settings.incognito.get() || !settings.recommendationsEnabled.get()) {
                return@withContext ExpandSearchOutcome(plan.genreKey, 0, emptyList(), emptyMap(), emptyList())
            }
            if (network?.isOnline == false) {
                return@withContext ExpandSearchOutcome(plan.genreKey, 0, emptyList(), mapOf("Network" to "Offline"), emptyList())
            }

            val startGeneration = dao.getProfileState()?.generation ?: 0L
            val targets = plan.targets.take(GenreFilterPlanner.MAX_TARGETS_PER_EXPAND)
            val semaphore = Semaphore(EXPAND_CONCURRENCY)
            val succeeded = ArrayList<String>()
            val failed = LinkedHashMap<String, String>()
            val briefIdentities = ArrayList<String>()
            var addedTotal = 0

            val results = coroutineScope {
                targets.map { target ->
                    async {
                        semaphore.withPermit {
                            val src = sources.get(target.sourceId)
                            val info = sources.infos.value.firstOrNull { it.id == target.sourceId }
                            if (src == null || info == null) {
                                target to Result.failure<List<SItem>>(IllegalStateException("Source unavailable"))
                            } else {
                                val filters = SourceFilterExtractor.buildSingleGenreFilterList(src, target.filterKey)
                                if (filters == null) {
                                    target to Result.failure(IllegalStateException("Filter unavailable"))
                                } else {
                                    val callResult = runCatching {
                                        catalog.sourceCall(
                                            sourceId = target.sourceId,
                                            timeoutMs = EXPAND_TIMEOUT_MS,
                                            attempts = 1,
                                            stage = "rec_expand_genre",
                                        ) {
                                            src.search("", filters, 1).items
                                        }
                                    }
                                    target to callResult
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            // Re-check generation & incognito before committing to pool (prevents stale writes!).
            val currentGen = dao.getProfileState()?.generation ?: 0L
            if (currentGen != startGeneration || settings.incognito.get() || !settings.recommendationsEnabled.get()) {
                return@withContext ExpandSearchOutcome(plan.genreKey, 0, emptyList(), emptyMap(), emptyList())
            }

            val infoById = sources.infos.value.associateBy { it.id }
            for ((target, result) in results) {
                result.onSuccess { items ->
                    succeeded.add(target.sourceName)
                    val info = infoById[target.sourceId]
                    if (info != null && items.isNotEmpty()) {
                        addedTotal += ingestor.ingest(
                            source = info,
                            items = items,
                            origin = CandidatePoolIngestor.ORIGIN_EXPAND,
                            fromSearchFilterTag = plan.genreKey,
                        )
                        items.filter { it.genres.isEmpty() || it.description.isNullOrBlank() }
                            .take(2)
                            .forEach { briefIdentities.add(WorkIdentityResolver.forCatalog(target.sourceId, it.url)) }
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    failed[target.sourceName] = err.message ?: "Error"
                }
            }

            // Advance rotation cursor for next expand call on this genre.
            expandRotationByGenre[plan.genreKey] = (expandRotationByGenre[plan.genreKey] ?: 0) + targets.size

            ExpandSearchOutcome(
                genreKey = plan.genreKey,
                addedCount = addedTotal,
                succeededSources = succeeded,
                failedSources = failed,
                briefCandidateIdentities = briefIdentities.distinct().take(MAX_ENRICH_TOTAL),
            )
        }

    override suspend fun softRotateUncachedSources(formatFilter: String?): Int = withContext(Dispatchers.IO) {
        awaitSourcesReady()
        if (settings.incognito.get() || !settings.recommendationsEnabled.get()) return@withContext 0
        if (network?.isOnline == false) return@withContext 0
        if (settings.dataSaver.get() || settings.dataSaverMode.get().equals("ALWAYS", ignoreCase = true)) {
            return@withContext 0
        }

        val state = dao.getProfileState() ?: RecProfileStateEntity()
        val startGen = state.generation
        val selectedIds = if (state.manualSourceSelection) dao.getSelectedSourceIds().toSet() else null
        val coveredIds = dao.getCoveredSourceIds().toSet()
        val globallyHidden = settings.hiddenSources.get().mapNotNull { it.toLongOrNull() }.toSet()
        val contentPref = settings.contentPreference.get()
        val hideNsfw = settings.hideNsfwInCatalogFeed.get()

        val uncached = sources.infos.value.filter { info ->
            info.enabled &&
                info.id !in coveredIds &&
                info.id !in globallyHidden &&
                contentPref.allows(info.isNsfw) &&
                (!hideNsfw || !info.isNsfw) &&
                (selectedIds == null || info.id in selectedIds) &&
                (formatFilter == null || info.content.name.equals(formatFilter, ignoreCase = true)) &&
                (info.capabilities.popular || info.capabilities.latest)
        }
        if (uncached.isEmpty()) return@withContext 0

        val cursorKey = formatFilter ?: "ALL"
        val start = (softRotationCursor[cursorKey] ?: 0) % uncached.size
        val rotated = (uncached.drop(start) + uncached.take(start)).take(GenreFilterPlanner.MAX_TARGETS_PER_EXPAND)
        softRotationCursor[cursorKey] = start + rotated.size

        val semaphore = Semaphore(EXPAND_CONCURRENCY)
        val fetched = coroutineScope {
            rotated.map { info ->
                async {
                    semaphore.withPermit {
                        val src = sources.get(info.id) ?: return@withPermit info to emptyList<SItem>()
                        val items = runCatching {
                            catalog.sourceCall(
                                sourceId = info.id,
                                timeoutMs = EXPAND_TIMEOUT_MS,
                                attempts = 1,
                                stage = "rec_soft_rotate",
                            ) {
                                if (info.capabilities.popular) src.getPopular(1).items else src.getLatest(1).items
                            }
                        }.getOrDefault(emptyList())
                        info to items
                    }
                }
            }.awaitAll()
        }

        if ((dao.getProfileState()?.generation ?: 0L) != startGen || settings.incognito.get()) {
            return@withContext 0
        }

        var totalAdded = 0
        for ((info, items) in fetched) {
            if (items.isNotEmpty()) {
                totalAdded += ingestor.ingest(source = info, items = items, origin = CandidatePoolIngestor.ORIGIN_HUB)
            }
        }
        totalAdded
    }

    override suspend fun enrichBriefCandidates(workIdentities: List<String>): EnrichDetailsOutcome =
        withContext(Dispatchers.IO) {
            if (workIdentities.isEmpty() || settings.incognito.get() || !settings.recommendationsEnabled.get()) {
                return@withContext EnrichDetailsOutcome(0, 0)
            }
            if (network?.isOnline == false || settings.dataSaver.get()) {
                return@withContext EnrichDetailsOutcome(0, 0)
            }

            val startGen = dao.getProfileState()?.generation ?: 0L
            val candidates = workIdentities.distinct().chunked(500).flatMap { dao.getCandidatesByIdentities(it) }
            // Enforce max 6 total, max 2 per source.
            val selected = ArrayList<RecCandidatePoolEntity>(MAX_ENRICH_TOTAL)
            val perSourceCount = HashMap<Long, Int>()
            for (c in candidates) {
                if (selected.size >= MAX_ENRICH_TOTAL) break
                val count = perSourceCount[c.sourceId] ?: 0
                if (count >= MAX_ENRICH_PER_SOURCE) continue
                perSourceCount[c.sourceId] = count + 1
                selected.add(c)
            }

            val infoById = sources.infos.value.associateBy { it.id }
            val enriched = AtomicInteger(0)
            val failed = AtomicInteger(0)

            // 1 concurrent per source by grouping sequentially per sourceId.
            val bySource = selected.groupBy { it.sourceId }
            val semaphore = Semaphore(EXPAND_CONCURRENCY)
            coroutineScope {
                bySource.map { (sourceId, rows) ->
                    async {
                        semaphore.withPermit {
                            val src = sources.get(sourceId) ?: return@withPermit
                            val info = infoById[sourceId] ?: return@withPermit
                            for (row in rows) {
                                val stub = SItem(
                                    url = row.url,
                                    title = row.title,
                                    author = row.author,
                                    description = row.description,
                                    genres = decodeGenres(row.genresJson),
                                    thumbnailUrl = row.coverUrl,
                                    type = runCatching { SourceContent.valueOf(row.content) }.getOrDefault(SourceContent.MANGA),
                                    language = row.language,
                                )
                                val detail = runCatching {
                                    catalog.sourceCall(
                                        sourceId = sourceId,
                                        timeoutMs = EXPAND_TIMEOUT_MS,
                                        attempts = 1,
                                        stage = "rec_enrich_details",
                                    ) {
                                        src.getDetails(stub)
                                    }
                                }.getOrNull()
                                if (detail != null) {
                                    if ((dao.getProfileState()?.generation ?: 0L) == startGen && !settings.incognito.get()) {
                                        ingestor.ingest(
                                            source = info,
                                            items = listOf(detail.copy(initialized = true)),
                                            origin = CandidatePoolIngestor.ORIGIN_ENRICH,
                                        )
                                        enriched.incrementAndGet()
                                    }
                                } else {
                                    failed.incrementAndGet()
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            EnrichDetailsOutcome(enrichedCount = enriched.get(), failedCount = failed.get())
        }

    private suspend fun seedPoolFromHubFeedCache(sourceById: Map<Long, SourceInfo>) {
        val cachedShelves = runCatching { db.hubFeedCache().all() }.getOrDefault(emptyList())
        for (shelf in cachedShelves) {
            val info = sourceById[shelf.sourceId] ?: continue
            val items = runCatching { json.decodeFromString<List<SItem>>(shelf.itemsJson) }.getOrDefault(emptyList())
            if (items.isNotEmpty()) {
                ingestor.ingest(
                    source = info,
                    items = items,
                    origin = CandidatePoolIngestor.ORIGIN_HUB,
                    contextId = shelf.configFingerprint,
                    nowMs = shelf.fetchedAtMs,
                )
            }
        }
    }

    private suspend fun captureSignalSnapshots(nowMs: Long) {
        dao.clearSignalSnapshots()
        val books = dao.getBooksWithRatings()
        val catalogItems = dao.getRelevantCatalogItemsWithRatings()
        val snapshots = ArrayList<RecSignalSnapshotEntity>(books.size + catalogItems.size)
        for (b in books) {
            val score = b.score100 ?: (if (b.rating > 0) b.rating * 20 else 0)
            if (score > 0 || b.tierId != null || b.favorite) {
                snapshots.add(
                    RecSignalSnapshotEntity(
                        workIdentity = WorkIdentityResolver.forLocal(b.fileHash, b.uri),
                        score100 = score,
                        tierId = b.tierId,
                        isLocalFavorite = b.favorite,
                        capturedAtMs = nowMs,
                    ),
                )
            }
        }
        for (c in catalogItems) {
            val score = c.score100 ?: 0
            if (score > 0 || c.tierId != null) {
                snapshots.add(
                    RecSignalSnapshotEntity(
                        workIdentity = WorkIdentityResolver.forCatalog(c.sourceId, c.url),
                        score100 = score,
                        tierId = c.tierId,
                        isLocalFavorite = false,
                        capturedAtMs = nowMs,
                    ),
                )
            }
        }
        if (snapshots.isNotEmpty()) dao.upsertSignalSnapshots(snapshots)
    }

    private suspend fun updateDisabledInterval(kind: String, enabled: Boolean, nowMs: Long) {
        db.withTransaction {
            val open = dao.getOpenDisabledInterval(kind)
            if (!enabled) {
                if (open == null) {
                    dao.insertDisabledInterval(RecDisabledIntervalEntity(kind = kind, startMs = nowMs, endMs = null))
                }
            } else if (open != null) {
                dao.closeDisabledInterval(open.id, nowMs)
            }
            dao.pruneOldDisabledIntervals(nowMs - TasteProfileBuilder.HISTORY_WINDOW_MS * 2)
        }
    }

    private suspend fun loadSemanticEmbeddingsIfAvailable(
        profile: TasteProfile,
        candidates: List<app.yomu.domain.recommendations.RecommendationCandidate>,
        nowMs: Long,
    ): Pair<Map<String, FloatArray>, Map<String, FloatArray>> {
        val version = embedder.modelVersion ?: return emptyMap<String, FloatArray>() to emptyMap()
        if (!embedder.isAvailable || profile.positiveExamples.isEmpty()) {
            return emptyMap<String, FloatArray>() to emptyMap()
        }

        val posMap = HashMap<String, FloatArray>()
        for (ex in profile.positiveExamples.take(12)) {
            val desc = ex.description?.takeIf { it.length >= 24 } ?: continue
            getOrComputeVector(version, desc, null, nowMs)?.let { posMap[ex.workIdentity] = it }
        }
        if (posMap.isEmpty()) return emptyMap<String, FloatArray>() to emptyMap()

        val candMap = HashMap<String, FloatArray>()
        for (c in candidates.take(60)) {
            val desc = c.description?.takeIf { it.length >= 24 } ?: continue
            getOrComputeVector(version, desc, c.primaryVariant.language, nowMs)?.let { candMap[c.workIdentity] = it }
        }
        return candMap to posMap
    }

    private suspend fun getOrComputeVector(
        modelVersion: String,
        text: String,
        language: String?,
        nowMs: Long,
    ): FloatArray? {
        val lang = language?.lowercase(Locale.ROOT).orEmpty()
        val hash = sha256("$modelVersion|$lang|$text")
        val cached = dao.getSemanticVectors(modelVersion, listOf(hash)).firstOrNull()
        if (cached != null) {
            dao.touchSemanticVector(hash, nowMs)
            return bytesToFloatArray(cached.vectorBytes)
        }
        val vec = runCatching { embedder.embed(text, language) }.getOrNull() ?: return null
        val bytes = floatArrayToBytes(vec)
        dao.upsertSemanticVector(
            RecSemanticVectorEntity(
                textHash = hash,
                modelVersion = modelVersion,
                language = lang,
                vectorBytes = bytes,
                lastUsedAtMs = nowMs,
                byteSize = bytes.size,
            ),
        )
        // Enforce 32 MiB LRU cap.
        if (dao.totalSemanticVectorBytes() > MAX_VECTOR_CACHE_BYTES) {
            dao.deleteOldestSemanticVectors(128)
        }
        return vec
    }

    private fun toLocalVariant(
        book: RecBookProjection,
        workIdentity: String,
        tags: List<String>,
    ): EditionVariant {
        val isAudio = book.format.equals("AUDIO", ignoreCase = true) ||
            book.format.equals("MP3", ignoreCase = true) ||
            book.format.equals("M4B", ignoreCase = true)
        return EditionVariant(
            variantKey = WorkIdentityResolver.variantKey(LOCAL_LIBRARY_SOURCE_ID, book.uri, book.id),
            workIdentity = workIdentity,
            sourceId = LOCAL_LIBRARY_SOURCE_ID,
            sourceName = "Library",
            url = book.uri,
            title = book.title,
            author = book.authorsText.takeIf { it.isNotBlank() },
            language = book.language,
            content = when {
                isAudio -> SourceContent.AUDIO.name
                book.isManga -> SourceContent.MANGA.name
                else -> SourceContent.BOOK.name
            },
            coverUrl = book.coverPath,
            description = book.description,
            genres = tags,
            isNsfw = false,
            isPinnedSource = false,
            availability = EditionAvailability.ON_DEVICE,
            isLocal = true,
            localBookId = book.id,
            seriesKey = book.seriesName?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() },
            volumeNumber = book.seriesIndex,
            fetchedAtMs = book.addedAt,
        )
    }

    private fun RecTagPreferenceEntity.toDomain(): TagPreference? {
        val parsed = runCatching { TagPreferenceState.valueOf(state) }.getOrNull() ?: return null
        return TagPreference(
            tagKey = tagKey,
            state = parsed,
            isCanonicalGenre = isCanonicalGenre,
            sourceScopeId = sourceScopeId,
            updatedAt = updatedAt,
        )
    }

    private fun decodeGenres(raw: String): List<String> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    private fun decodeExternalIds(raw: String): List<ExternalLinkId> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching { json.decodeFromString<List<ExternalLinkId>>(raw) }.getOrDefault(emptyList())
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun floatArrayToBytes(arr: FloatArray): ByteArray {
        val buf = ByteBuffer.allocate(arr.size * 4)
        for (v in arr) buf.putFloat(v)
        return buf.array()
    }

    private fun bytesToFloatArray(bytes: ByteArray): FloatArray {
        val buf = ByteBuffer.wrap(bytes)
        val out = FloatArray(bytes.size / 4)
        for (i in out.indices) out[i] = buf.float
        return out
    }

    companion object {
        const val LOCAL_LIBRARY_SOURCE_ID = -1001L
        private const val KIND_RECOMMENDATIONS = "RECOMMENDATIONS"
        private const val KIND_HISTORY = "HISTORY"
        private const val EXPAND_CONCURRENCY = 2
        private const val EXPAND_TIMEOUT_MS = 12_000L
        private const val SOURCES_READY_TIMEOUT_MS = 4_000L
        private const val WARM_TAGS_TIMEOUT_MS = 4_000L
        private const val MAX_ENRICH_TOTAL = 6
        private const val MAX_ENRICH_PER_SOURCE = 2
        private const val MAX_VECTOR_CACHE_BYTES = 32L * 1024L * 1024L
    }
}
