package app.yomu.feature.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.ScreenErrors
import app.yomu.core.database.TrackEntity
import app.yomu.data.catalog.TrackerPageSource
import app.yomu.domain.model.TrackerPage
import app.yomu.domain.model.TrackerPerson
import app.yomu.domain.model.TrackerRecommendation
import app.yomu.domain.model.TrackerSection
import app.yomu.domain.model.TrackerTitleDetails
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One pageable block of the tracker title page: loading, a page of items, or an error with a retry. */
sealed interface TrackerSectionState<out T> {
    data object Loading : TrackerSectionState<Nothing>
    data class Ready<T>(
        val items: List<T>,
        val page: Int,
        val hasMore: Boolean,
        val loadingMore: Boolean = false,
        val moreError: Throwable? = null,
    ) : TrackerSectionState<T>
    data class Failed(val error: Throwable) : TrackerSectionState<Nothing>
}

sealed interface TrackerDetailsState {
    data object Loading : TrackerDetailsState
    data class Ready(
        val details: TrackerTitleDetails,
        /** The local online title linked to this tracker title, if any. */
        val localItemId: Long?,
        /** The reader's own entry: shown only with a working account. */
        val track: TrackEntity?,
        val localBookId: Long? = null,
    ) : TrackerDetailsState

    data class Failed(val error: Throwable) : TrackerDetailsState
}

/**
 * The tracker title page (C3): public details first, then the provider's own characters, staff and recommendations,
 * one page at a time. Private fields (status, progress, score) come from the reader's link and never from the public
 * page. A section error is kept per section, so "Retry" reloads only what failed.
 */
class TrackerTitleViewModel(
    val service: TrackService,
    val remoteId: Long,
    private val metadata: TrackerPageSource,
) : ViewModel() {
    private val _details = MutableStateFlow<TrackerDetailsState>(TrackerDetailsState.Loading)
    val details: StateFlow<TrackerDetailsState> = _details.asStateFlow()

    private val _characters = MutableStateFlow<TrackerSectionState<TrackerPerson>>(TrackerSectionState.Loading)
    val characters: StateFlow<TrackerSectionState<TrackerPerson>> = _characters.asStateFlow()

    private val _staff = MutableStateFlow<TrackerSectionState<TrackerPerson>>(TrackerSectionState.Loading)
    val staff: StateFlow<TrackerSectionState<TrackerPerson>> = _staff.asStateFlow()

    private val _recommendations = MutableStateFlow<TrackerSectionState<TrackerRecommendation>>(TrackerSectionState.Loading)
    val recommendations: StateFlow<TrackerSectionState<TrackerRecommendation>> = _recommendations.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _savingTrack = MutableStateFlow(false)
    val savingTrack: StateFlow<Boolean> = _savingTrack.asStateFlow()

    val signedIn: Boolean get() = metadata.signedIn(service)

    fun saveEntry(status: TrackStatus, lastChapterRead: Float, score: Float, onResult: (Boolean) -> Unit = {}) {
        val current = _details.value as? TrackerDetailsState.Ready ?: return
        if (!signedIn || _savingTrack.value) return
        _savingTrack.value = true
        viewModelScope.launch(ScreenErrors) {
            try {
                val existing = current.track
                val entry = TrackEntry(
                    service = service,
                    remoteId = remoteId,
                    libraryId = existing?.libraryId ?: 0L,
                    title = existing?.title?.ifBlank { current.details.title } ?: current.details.title,
                    url = existing?.url?.ifBlank { current.details.url } ?: current.details.url,
                    status = status,
                    score = score.coerceIn(0f, 10f),
                    lastChapterRead = lastChapterRead.coerceAtLeast(0f),
                    totalChapters = existing?.totalChapters?.takeIf { it > 0 } ?: (current.details.chapters ?: 0),
                    startedAt = existing?.startedAt ?: 0L,
                    finishedAt = existing?.finishedAt ?: 0L,
                )
                val saved = metadata.saveTrackEntry(service, entry)
                if (saved != null) {
                    val latest = _details.value as? TrackerDetailsState.Ready
                    if (latest != null) _details.value = latest.copy(track = saved)
                    onResult(true)
                } else {
                    onResult(false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                onResult(false)
            } finally {
                _savingTrack.value = false
            }
        }
    }

    private var loadJob: Job? = null
    private val sectionJobs = mutableMapOf<TrackerSection, Job>()

    init {
        load()
    }

    fun load() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch(ScreenErrors) {
            fetchDetails(showLoading = true)
        }
    }

    fun refresh() {
        if (loadJob?.isActive == true || _refreshing.value) return
        _refreshing.value = true
        loadJob = viewModelScope.launch(ScreenErrors) {
            try {
                fetchDetails(showLoading = _details.value !is TrackerDetailsState.Ready)
            } finally {
                _refreshing.value = false
            }
        }
    }

    private suspend fun fetchDetails(showLoading: Boolean) {
        if (showLoading) _details.value = TrackerDetailsState.Loading
        runCatching {
            kotlinx.coroutines.withTimeout(15_000L) {
                metadata.trackerTitle(service, remoteId)
            }
        }
            .onSuccess { title ->
                if (title == null) {
                    if (showLoading) {
                        _details.value = TrackerDetailsState.Failed(IllegalStateException("${service.displayName}: title not found"))
                    }
                    return
                }
                val local = runCatching { metadata.localItemId(service, remoteId) }.getOrNull()
                val track = if (signedIn) runCatching { metadata.trackFor(service, remoteId) }.getOrNull() else null
                val book = if (local == null) runCatching { metadata.localBookId(service, remoteId) }.getOrNull() else null
                _details.value = TrackerDetailsState.Ready(title, local, track, book)
                if (TrackerSection.CHARACTERS in title.sections) {
                    val bundled = title.initialCharacters
                    if (bundled != null) _characters.value = TrackerSectionState.Ready(bundled.items, 1, bundled.hasMore)
                    else loadSection(TrackerSection.CHARACTERS, page = 1)
                }
                if (TrackerSection.STAFF in title.sections) {
                    val bundled = title.initialStaff
                    if (bundled != null) _staff.value = TrackerSectionState.Ready(bundled.items, 1, bundled.hasMore)
                    else loadSection(TrackerSection.STAFF, page = 1)
                }
                if (TrackerSection.RECOMMENDATIONS in title.sections) {
                    val bundled = title.initialRecommendations
                    if (bundled != null) _recommendations.value = TrackerSectionState.Ready(bundled.items, 1, bundled.hasMore)
                    else loadSection(TrackerSection.RECOMMENDATIONS, page = 1)
                }
            }
            .onFailure {
                if (it is CancellationException) throw it
                if (showLoading) _details.value = TrackerDetailsState.Failed(it)
            }
    }

    /** The sections a provider can answer, for the screen to show only those. */
    fun sections(): Set<TrackerSection> = (_details.value as? TrackerDetailsState.Ready)?.details?.sections.orEmpty()

    fun loadSection(section: TrackerSection, page: Int = 1) = fetchSection(section, append = page > 1)

    fun more(section: TrackerSection) = fetchSection(section, append = true)

    private fun fetchSection(section: TrackerSection, append: Boolean) {
        when (section) {
            TrackerSection.CHARACTERS -> fetch(section, _characters, append, { it.id }) { metadata.trackerPeople(service, remoteId, section, it) }
            TrackerSection.STAFF -> fetch(section, _staff, append, { it.id }) { metadata.trackerPeople(service, remoteId, section, it) }
            TrackerSection.RECOMMENDATIONS -> fetch(section, _recommendations, append, { it.id }) {
                metadata.trackerRecommendations(service, remoteId, it)
            }
        }
    }

    private fun <T> fetch(
        section: TrackerSection,
        state: MutableStateFlow<TrackerSectionState<T>>,
        append: Boolean,
        keyOf: (T) -> Long,
        request: suspend (Int) -> TrackerPage<T>,
    ) {
        val shown = if (append) state.value as? TrackerSectionState.Ready ?: return else null
        if (shown != null && (!shown.hasMore || shown.loadingMore)) return
        val page = (shown?.page ?: 0) + 1
        state.value = shown?.copy(loadingMore = true, moreError = null) ?: TrackerSectionState.Loading
        sectionJobs.remove(section)?.cancel()
        sectionJobs[section] = viewModelScope.launch(ScreenErrors) {
            state.value = try {
                val result = kotlinx.coroutines.withTimeout(15_000L) { request(page) }
                val existing = shown?.items.orEmpty()
                val merged = (existing + result.items).distinctBy(keyOf)
                val hasMore = result.hasMore && (existing.isEmpty() || merged.size > existing.size)
                TrackerSectionState.Ready(merged, page, hasMore)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                shown?.copy(loadingMore = false, moreError = e) ?: TrackerSectionState.Failed(e)
            }
        }
    }
}
