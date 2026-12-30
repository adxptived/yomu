package app.yomu.feature.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.catalog.CatalogRepository
import app.yomu.domain.recommendations.EditionVariant
import app.yomu.domain.recommendations.EnrichDetailsOutcome
import app.yomu.domain.recommendations.ExpandSearchOutcome
import app.yomu.domain.recommendations.ExpandSearchPlan
import app.yomu.domain.recommendations.RecommendationFeedSnapshot
import app.yomu.domain.recommendations.RecommendationItem
import app.yomu.domain.recommendations.RecommendationProfileSummary
import app.yomu.domain.recommendations.RecommendationScorer
import app.yomu.domain.recommendations.RecommendationTagOption
import app.yomu.domain.recommendations.RecommendationsRepository
import app.yomu.domain.recommendations.SourcePickerEntry
import app.yomu.domain.recommendations.TagPreference
import app.yomu.domain.recommendations.TagPreferenceState
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecommendationsUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val enabled: Boolean = true,
    val incognito: Boolean = false,
    val offline: Boolean = false,
    val onlyOnDevice: Boolean = false,
    val hideCovers: Boolean = false,
    val profileSummary: RecommendationProfileSummary = RecommendationProfileSummary(),
    val tagPreferences: List<TagPreference> = emptyList(),
    val quickGenreKeys: List<String> = emptyList(),
    val availableSourceTags: List<RecommendationTagOption> = emptyList(),
    val loadingSourceTags: Boolean = false,
    val snapshot: RecommendationFeedSnapshot? = null,
    val heroIndex: Int = 0,
    val selectedFormat: SourceContent? = null,
    val availableFormats: List<SourceContent> = emptyList(),
    val selectedGenreKey: String? = null,
    val sourcePickerEntries: List<SourcePickerEntry> = emptyList(),
    val expandPlan: ExpandSearchPlan? = null,
    val expanding: Boolean = false,
    val lastExpandOutcome: ExpandSearchOutcome? = null,
    val enriching: Boolean = false,
    val lastEnrichOutcome: EnrichDetailsOutcome? = null,
    val streamQueue: List<RecommendationItem> = emptyList(),
) {
    val activeHero: RecommendationItem?
        get() {
            val snap = snapshot ?: return null
            val pool = listOfNotNull(snap.hero) + snap.heroAlternatives
            if (pool.isEmpty()) return null
            return pool[heroIndex % pool.size]
        }

    val hasHeroAlternatives: Boolean
        get() {
            val snap = snapshot ?: return false
            return (listOfNotNull(snap.hero) + snap.heroAlternatives).size > 1
        }

    val showFirstRunOnboarding: Boolean
        get() = !loading && enabled && !incognito &&
            !profileSummary.onboardingCompleted &&
            snapshot?.hasProfileSignals == false &&
            profileSummary.anchoredWorksCount == 0 &&
            profileSummary.likedCount == 0

    val showProfileHintBanner: Boolean
        get() = !loading && enabled && !incognito &&
            !profileSummary.bannerDismissed &&
            (snapshot?.hasProfileSignals == true)
}

sealed interface RecommendationSnackbarEvent {
    data class WorkHidden(val workIdentity: String, val title: String, val wasAnchored: Boolean) : RecommendationSnackbarEvent
    data class Bookmarked(val title: String) : RecommendationSnackbarEvent
    data class AnchorUpdated(val title: String, val anchored: Boolean) : RecommendationSnackbarEvent
    data class TagHidden(val tagKey: String) : RecommendationSnackbarEvent
    data class Message(val text: String) : RecommendationSnackbarEvent
}

/**
 * Isolated ViewModel for the Catalog's 3rd tab ("Recommendations" / "For you") and Stream mode.
 * Kept strictly separate from [CatalogSmartFeedViewModel] per architecture spec.
 */
class RecommendationsViewModel(
    private val repo: RecommendationsRepository,
    private val catalog: CatalogRepository,
    private val settings: AppSettings,
    private val network: NetworkMonitor?,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RecommendationsUiState())
    val uiState: StateFlow<RecommendationsUiState> = _uiState.asStateFlow()

    private val _events = Channel<RecommendationSnackbarEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var reloadJob: Job? = null
    private var expandJob: Job? = null
    private var enrichJob: Job? = null
    private var sourceTagsJob: Job? = null
    @Volatile
    private var preserveStreamQueueOnNextReload: Boolean = false
    @Volatile
    private var autoBootstrappedPool: Boolean = false

    init {
        viewModelScope.launch {
            combine(
                settings.recommendationsEnabled.flow,
                settings.incognito.flow,
                settings.hideCovers.flow,
                repo.observeProfileSummary(),
                repo.observeTagPreferences(),
            ) { enabled, incognito, hideCovers, summary, tags ->
                ConfigTuple(enabled, incognito, hideCovers, summary, tags)
            }.distinctUntilChanged().collect { cfg ->
                if (cfg.incognito || !cfg.enabled) {
                    reloadJob?.cancel()
                    expandJob?.cancel()
                    enrichJob?.cancel()
                }
                val offline = network?.isOnline == false
                _uiState.update {
                    it.copy(
                        enabled = cfg.enabled,
                        incognito = cfg.incognito,
                        offline = offline,
                        hideCovers = cfg.hideCovers,
                        profileSummary = cfg.summary,
                        tagPreferences = cfg.tags,
                        expandPlan = if (cfg.incognito || !cfg.enabled) null else it.expandPlan,
                        expanding = if (cfg.incognito || !cfg.enabled) false else it.expanding,
                        enriching = if (cfg.incognito || !cfg.enabled) false else it.enriching,
                    )
                }
                if (cfg.enabled && !cfg.incognito) {
                    reloadSnapshot()
                } else {
                    _uiState.update { it.copy(loading = false, refreshing = false, snapshot = null, streamQueue = emptyList()) }
                }
            }
        }
        // Reactively rebuild whenever candidate pool grows (e.g. Discover hub finishes loading) or catalog
        // filters (language, content preference, hidden sources) change.
        viewModelScope.launch {
            combine(
                repo.observeCandidatePoolCount(),
                settings.contentPreference.flow,
                settings.hideNsfwInCatalogFeed.flow,
                settings.catalogLanguages.flow,
                settings.hiddenSources.flow,
            ) { poolCount, contentPref, hideNsfw, langs, hiddenSources ->
                FilterEnvTuple(poolCount, contentPref.name, hideNsfw, langs, hiddenSources)
            }.distinctUntilChanged().drop(1).collect {
                val st = _uiState.value
                if (st.enabled && !st.incognito) {
                    reloadSnapshot()
                }
            }
        }
    }

    fun loadSourceTags(russian: Boolean) {
        if (sourceTagsJob?.isActive == true) return
        sourceTagsJob = viewModelScope.launch {
            _uiState.update { it.copy(loadingSourceTags = true) }
            val tags = runCatching { repo.getAvailableSourceTags(russian) }.getOrDefault(emptyList())
            _uiState.update { it.copy(availableSourceTags = tags, loadingSourceTags = false) }
        }
    }

    fun reloadSnapshot(softRotate: Boolean = false) {
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            val current = _uiState.value
            if (!current.enabled || current.incognito) return@launch
            val isOffline = network?.isOnline == false
            _uiState.update {
                it.copy(
                    loading = it.snapshot == null,
                    refreshing = softRotate,
                    offline = isOffline,
                )
            }
            if (softRotate && !isOffline) {
                runCatching { repo.softRotateUncachedSources(current.selectedFormat?.name) }
            }
            var snapshot = runCatching {
                repo.buildFeedSnapshot(
                    formatFilter = current.selectedFormat?.name,
                    genreFilter = current.selectedGenreKey,
                    offlineMode = isOffline,
                    onlyOnDevice = current.onlyOnDevice,
                )
            }.getOrNull()

            // Auto-bootstrap once when the pool is still empty on first open so users never see an empty tab
            // while Discover hub hasn't cached shelves yet.
            val emptyFeed = snapshot == null ||
                (snapshot.hero == null && snapshot.primaryItems.isEmpty() && snapshot.shelves.isEmpty())
            if (emptyFeed && !softRotate && !autoBootstrappedPool && !isOffline && current.selectedGenreKey == null) {
                autoBootstrappedPool = true
                val added = runCatching { repo.softRotateUncachedSources(current.selectedFormat?.name) }.getOrDefault(0)
                if (added > 0) {
                    snapshot = runCatching {
                        repo.buildFeedSnapshot(
                            formatFilter = current.selectedFormat?.name,
                            genreFilter = current.selectedGenreKey,
                            offlineMode = false,
                            onlyOnDevice = current.onlyOnDevice,
                        )
                    }.getOrNull()
                }
            }

            // A profile edit can invalidate the query twice. Never publish a cancelled
            // refresh as an empty feed or tear down the list while a retry is pending.
            ensureActive()
            if (snapshot == null) {
                _uiState.update { it.copy(loading = false, refreshing = false) }
                return@launch
            }
            val pickerEntries = runCatching { repo.getSourcePickerEntries() }.getOrDefault(current.sourcePickerEntries)
            ensureActive()
            val formats = pickerEntries
                .filter { !it.isLocalLibrary }
                .mapNotNull { runCatching { SourceContent.valueOf(it.content) }.getOrNull() }
                .distinct()
                .sortedBy { it.ordinal }

            val profile = runCatching { repo.loadTasteProfile() }.getOrNull()
            val manualLikes = _uiState.value.tagPreferences
                .filter { it.state == TagPreferenceState.LIKED }
                .map { it.tagKey }
            val inferredLikes = profile?.genreWeights?.entries
                ?.sortedByDescending { it.value }
                ?.map { it.key }
                .orEmpty()
            val quickGenres = (manualLikes + inferredLikes).distinct().take(8)

            val keepStreamQueue = preserveStreamQueueOnNextReload
            preserveStreamQueueOnNextReload = false
            _uiState.update {
                it.copy(
                    loading = false,
                    refreshing = false,
                    snapshot = snapshot,
                    heroIndex = 0,
                    availableFormats = formats,
                    sourcePickerEntries = pickerEntries,
                    quickGenreKeys = quickGenres,
                    streamQueue = if (keepStreamQueue && it.streamQueue.isNotEmpty()) {
                        it.streamQueue
                    } else {
                        snapshot.streamQueue
                    },
                )
            }
        }
    }

    fun selectFormat(format: SourceContent?) {
        if (_uiState.value.selectedFormat == format) return
        _uiState.update { it.copy(selectedFormat = format) }
        reloadSnapshot()
    }

    fun selectGenre(genreKey: String?) {
        if (_uiState.value.selectedGenreKey == genreKey) return
        _uiState.update { it.copy(selectedGenreKey = genreKey) }
        reloadSnapshot()
    }

    fun shuffleHero() {
        _uiState.update { st ->
            val snap = st.snapshot ?: return@update st
            val total = (listOfNotNull(snap.hero) + snap.heroAlternatives).size
            if (total <= 1) st else st.copy(heroIndex = (st.heroIndex + 1) % total)
        }
    }

    fun toggleOnlyOnDevice() {
        _uiState.update { it.copy(onlyOnDevice = !it.onlyOnDevice) }
        reloadSnapshot()
    }

    fun skipOnboarding() {
        viewModelScope.launch {
            repo.markOnboardingCompleted()
        }
    }

    fun dismissProfileBanner() {
        viewModelScope.launch {
            repo.dismissProfileHintBanner()
        }
    }

    fun enableRecommendations() {
        viewModelScope.launch {
            settings.recommendationsEnabled.set(true)
            repo.onRecommendationsEnabledChanged(true)
        }
    }

    fun exitIncognito() {
        viewModelScope.launch {
            settings.incognito.set(false)
        }
    }

    fun saveTagPreferences(preferences: List<TagPreference>) {
        viewModelScope.launch {
            // Reset temporary active genre filter to "All" after changing preferences (per spec).
            _uiState.update { it.copy(selectedGenreKey = null) }
            repo.saveTagPreferences(preferences)
        }
    }

    fun hideTag(tagKey: String) {
        viewModelScope.launch {
            repo.setTagPreference(tagKey, TagPreferenceState.EXCLUDED)
            _events.send(RecommendationSnackbarEvent.TagHidden(tagKey))
        }
    }

    fun hideWork(item: RecommendationItem) {
        viewModelScope.launch {
            val wasAnchored = item.isAnchored
            preserveStreamQueueOnNextReload = true
            repo.hideWork(
                workIdentity = item.workIdentity,
                title = item.primaryVariant.title,
                sourceName = item.primaryVariant.sourceName,
            )
            // Optimistically remove from both snapshot and streamQueue immediately so UI never flickers.
            _uiState.update { st ->
                st.copy(
                    snapshot = st.snapshot?.withoutWork(item.workIdentity),
                    streamQueue = st.streamQueue.filterNot { it.workIdentity == item.workIdentity },
                )
            }
            _events.send(RecommendationSnackbarEvent.WorkHidden(item.workIdentity, item.primaryVariant.title, wasAnchored))
        }
    }

    fun undoHideWork(workIdentity: String, wasAnchored: Boolean) {
        viewModelScope.launch {
            repo.unhideWork(workIdentity, restoreAnchor = wasAnchored)
            reloadSnapshot()
        }
    }

    fun toggleAnchor(item: RecommendationItem, streamCurrentIndex: Int? = null) {
        viewModelScope.launch {
            val newAnchored = !item.isAnchored
            if (streamCurrentIndex != null) {
                preserveStreamQueueOnNextReload = true
            }
            repo.setAnchor(item.workIdentity, newAnchored)
            if (streamCurrentIndex != null) {
                // Recompute only the tail of the stream queue so the current card stays put!
                val updatedProfile = repo.loadTasteProfile()
                val queue = _uiState.value.streamQueue
                val updatedHead = queue.mapIndexed { idx, qItem ->
                    if (idx == streamCurrentIndex) qItem.copy(isAnchored = newAnchored) else qItem
                }
                val candMap = updatedHead.associate { qItem ->
                    qItem.workIdentity to app.yomu.domain.recommendations.RecommendationCandidate(
                        workIdentity = qItem.workIdentity,
                        primaryVariant = qItem.primaryVariant,
                        variants = qItem.variants,
                        mergedGenres = qItem.mergedGenres,
                        title = qItem.primaryVariant.title,
                        author = qItem.primaryVariant.author,
                        description = qItem.primaryVariant.description,
                        content = qItem.primaryVariant.content,
                    )
                }
                val recomputed = RecommendationScorer.recomputeStreamTail(
                    currentQueue = updatedHead,
                    currentIndex = streamCurrentIndex,
                    updatedProfile = updatedProfile,
                    candidatesByIdentity = candMap,
                    bookmarkedWorkIdentities = updatedHead.filter { it.isBookmarked }.map { it.workIdentity }.toSet(),
                    offlineMode = _uiState.value.offline,
                )
                _uiState.update { st ->
                    st.copy(
                        snapshot = st.snapshot?.withAnchor(item.workIdentity, newAnchored),
                        streamQueue = recomputed,
                    )
                }
            } else {
                _uiState.update { st ->
                    st.copy(
                        snapshot = st.snapshot?.withAnchor(item.workIdentity, newAnchored),
                        streamQueue = st.streamQueue.map {
                            if (it.workIdentity == item.workIdentity) it.copy(isAnchored = newAnchored) else it
                        },
                    )
                }
            }
            _events.send(RecommendationSnackbarEvent.AnchorUpdated(item.primaryVariant.title, newAnchored))
        }
    }

    fun bookmarkItem(item: RecommendationItem) {
        val variant = item.primaryVariant
        if (variant.isLocal) return
        viewModelScope.launch {
            runCatching {
                val entryId = catalog.upsert(
                    variant.sourceId,
                    SItem(
                        url = variant.url,
                        title = variant.title,
                        author = variant.author,
                        description = variant.description,
                        genres = variant.genres,
                        thumbnailUrl = variant.coverUrl,
                        type = runCatching { SourceContent.valueOf(variant.content) }.getOrDefault(SourceContent.MANGA),
                        language = variant.language,
                    ),
                )
                val newBookmarked = !item.isBookmarked
                catalog.setFavorite(entryId, newBookmarked)
                _uiState.update { st ->
                    st.copy(
                        snapshot = st.snapshot?.withBookmarked(item.workIdentity, newBookmarked),
                        streamQueue = st.streamQueue.map {
                            if (it.workIdentity == item.workIdentity) it.copy(isBookmarked = newBookmarked) else it
                        },
                    )
                }
                if (newBookmarked) {
                    _events.send(RecommendationSnackbarEvent.Bookmarked(variant.title))
                }
            }
        }
    }

    fun openVariant(
        variant: EditionVariant,
        onOpenTitle: (Long) -> Unit,
        onOpenBook: (Long) -> Unit,
    ) {
        viewModelScope.launch {
            if (variant.isLocal && variant.localBookId != null) {
                onOpenBook(variant.localBookId!!)
                return@launch
            }
            runCatching {
                val entryId = catalog.upsert(
                    variant.sourceId,
                    SItem(
                        url = variant.url,
                        title = variant.title,
                        author = variant.author,
                        description = variant.description,
                        genres = variant.genres,
                        thumbnailUrl = variant.coverUrl,
                        type = runCatching { SourceContent.valueOf(variant.content) }.getOrDefault(SourceContent.MANGA),
                        language = variant.language,
                    ),
                )
                onOpenTitle(entryId)
            }
        }
    }

    fun selectManualEdition(workIdentity: String, variantKey: String) {
        viewModelScope.launch {
            repo.selectManualEdition(workIdentity, variantKey)
            reloadSnapshot()
        }
    }

    fun refreshSourcePickerEntries() {
        viewModelScope.launch {
            val entries = runCatching { repo.getSourcePickerEntries() }.getOrDefault(emptyList())
            _uiState.update { it.copy(sourcePickerEntries = entries) }
        }
    }

    fun saveSourceSelection(
        selectedSourceIds: Set<Long>,
        includeLocalLibrary: Boolean,
        allAvailableSelected: Boolean,
    ) {
        viewModelScope.launch {
            repo.saveSourceSelection(selectedSourceIds, includeLocalLibrary, allAvailableSelected)
        }
    }

    fun prepareExpandSearch(genreKey: String? = null) {
        viewModelScope.launch {
            val effectiveGenre = genreKey ?: _uiState.value.selectedGenreKey
            val plan = repo.planExpandSearch(effectiveGenre, _uiState.value.selectedFormat?.name)
            _uiState.update { it.copy(expandPlan = plan, lastExpandOutcome = null) }
        }
    }

    fun dismissExpandSearch() {
        expandJob?.cancel()
        _uiState.update { it.copy(expandPlan = null, expanding = false) }
    }

    fun confirmExpandSearch() {
        val plan = _uiState.value.expandPlan ?: return
        expandJob?.cancel()
        expandJob = viewModelScope.launch {
            _uiState.update { it.copy(expanding = true) }
            val outcome = runCatching { repo.executeExpandSearch(plan) }.getOrNull()
            _uiState.update {
                it.copy(
                    expanding = false,
                    expandPlan = null,
                    lastExpandOutcome = outcome,
                )
            }
            if (outcome != null && outcome.addedCount > 0) {
                reloadSnapshot()
                _events.send(RecommendationSnackbarEvent.Message("+${outcome.addedCount}"))
            } else if (outcome != null && outcome.failedSources.isNotEmpty()) {
                _events.send(RecommendationSnackbarEvent.Message(outcome.failedSources.values.first()))
            }
        }
    }

    fun enrichBriefCandidates(identities: List<String>) {
        if (identities.isEmpty()) return
        enrichJob?.cancel()
        enrichJob = viewModelScope.launch {
            _uiState.update { it.copy(enriching = true) }
            val outcome = runCatching { repo.enrichBriefCandidates(identities) }.getOrNull()
            _uiState.update { it.copy(enriching = false, lastEnrichOutcome = outcome) }
            if (outcome != null && outcome.enrichedCount > 0) {
                reloadSnapshot()
                _events.send(RecommendationSnackbarEvent.Message("+${outcome.enrichedCount}"))
            }
        }
    }

    fun recordImpression(workIdentity: String) {
        viewModelScope.launch {
            repo.recordImpression(workIdentity)
        }
    }

    private fun RecommendationFeedSnapshot.withoutWork(workIdentity: String): RecommendationFeedSnapshot {
        val nextAlternatives = heroAlternatives.filterNot { it.workIdentity == workIdentity }
        val nextHero = if (hero?.workIdentity == workIdentity) nextAlternatives.firstOrNull() else hero
        val finalAlternatives = if (hero?.workIdentity == workIdentity) nextAlternatives.drop(1) else nextAlternatives
        return copy(
            hero = nextHero,
            heroAlternatives = finalAlternatives,
            primaryItems = primaryItems.filterNot { it.workIdentity == workIdentity },
            shelves = shelves.mapNotNull { shelf ->
                val filtered = shelf.items.filterNot { it.workIdentity == workIdentity }
                if (filtered.isEmpty()) null else shelf.copy(items = filtered)
            },
            streamQueue = streamQueue.filterNot { it.workIdentity == workIdentity },
        )
    }

    private fun RecommendationFeedSnapshot.withBookmarked(workIdentity: String, bookmarked: Boolean): RecommendationFeedSnapshot {
        fun RecommendationItem.upd() = if (this.workIdentity == workIdentity) copy(isBookmarked = bookmarked) else this
        return copy(
            hero = hero?.upd(),
            heroAlternatives = heroAlternatives.map { it.upd() },
            primaryItems = primaryItems.map { it.upd() },
            shelves = shelves.map { s -> s.copy(items = s.items.map { it.upd() }) },
            streamQueue = streamQueue.map { it.upd() },
        )
    }

    private fun RecommendationFeedSnapshot.withAnchor(workIdentity: String, anchored: Boolean): RecommendationFeedSnapshot {
        fun RecommendationItem.upd() = if (this.workIdentity == workIdentity) copy(isAnchored = anchored) else this
        return copy(
            hero = hero?.upd(),
            heroAlternatives = heroAlternatives.map { it.upd() },
            primaryItems = primaryItems.map { it.upd() },
            shelves = shelves.map { s -> s.copy(items = s.items.map { it.upd() }) },
            streamQueue = streamQueue.map { it.upd() },
        )
    }

    private data class ConfigTuple(
        val enabled: Boolean,
        val incognito: Boolean,
        val hideCovers: Boolean,
        val summary: RecommendationProfileSummary,
        val tags: List<TagPreference>,
    )

    private data class FilterEnvTuple(
        val poolCount: Int,
        val contentPref: String,
        val hideNsfw: Boolean,
        val languages: Set<String>,
        val hiddenSources: Set<String>,
    )
}
