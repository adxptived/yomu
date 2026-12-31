package app.yomu.feature.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.Files
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.runCatchingApp
import app.yomu.core.database.TrackEntity
import app.yomu.core.datastore.SettingsJson
import app.yomu.data.importing.readBounded
import app.yomu.data.repository.AnnotationRepositoryImpl
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.data.repository.StatsRepositoryImpl
import app.yomu.data.tracking.TrackerManager
import app.yomu.data.translation.BookTranslationWorker
import app.yomu.data.translation.BookTranslator
import app.yomu.data.translation.TranslationService
import app.yomu.domain.model.Book
import app.yomu.domain.model.BookReaderSettings
import app.yomu.domain.model.ReadingStatus
import app.yomu.domain.tracking.TrackEntry
import app.yomu.domain.tracking.TrackQuery
import app.yomu.domain.tracking.TrackQueryType
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.translation.CloudConsentRequest
import app.yomu.domain.translation.CloudConsentRequired
import app.yomu.domain.translation.TranslationPrivacy
import app.yomu.feature.catalog.TrackSearchState
import app.yomu.feature.catalog.TrackingViewModel
import app.yomu.feature.catalog.newQuery
import app.yomu.feature.catalog.rankedResults
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class BookExtras(
    val highlights: Int = 0,
    val notes: Int = 0,
    val bookmarks: Int = 0,
    val readingMs: Long = 0,
    val collections: Set<Long> = emptySet(),
    /** Length of an audio book from its own track list; 0 when unknown (a single file without a tag). */
    val audioDurationMs: Long = 0,
    /** Number of tracks of an audio book whose manifest is loaded; 0 otherwise. */
    val audioTracks: Int = 0,
)

class BookDetailsViewModel(
    private val bookId: Long,
    private val context: Context,
    private val books: BookRepositoryImpl,
    private val annotations: AnnotationRepositoryImpl,
    private val stats: StatsRepositoryImpl,
    private val translation: TranslationService,
    private val bookTranslator: BookTranslator,
    private val trackers: TrackerManager,
    private val audiobooks: app.yomu.data.audio.AudiobookStore,
    private val subscriptions: app.yomu.data.audio.AudioSubscriptionRepository,
    private val bookInfoLookup: app.yomu.data.catalog.BookInfoLookup? = null,
    private val settings: app.yomu.core.datastore.AppSettings? = null,
) : ViewModel(), TrackingViewModel {
    val pinned: StateFlow<Boolean> = settings?.libraryPins?.flow
        ?.map { "book:$bookId" in it }
        ?.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
        ?: MutableStateFlow(false)

    fun togglePin() = viewModelScope.launch(ScreenErrors) {
        val key = "book:$bookId"
        settings?.libraryPins?.update { if (key in it) it - key else it + key }
    }
    /** null while loading; a deleted book emits [Missing]. Seeded from in-memory snapshot for instant frame-0 display. */
    val book: StateFlow<Book?> = books.observeBook(bookId).map { it ?: MISSING }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), books.peekBook(bookId))
    val retainHonorifics: StateFlow<Boolean> = book.map { current ->
        current?.readerSettingsJson?.let { raw ->
            runCatching { SettingsJson.decodeFromString(BookReaderSettings.serializer(), raw).retainHonorifics }.getOrDefault(false)
        } ?: false
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    private val _pendingConsent = MutableStateFlow<CloudConsentRequest?>(null)
    val pendingConsent: StateFlow<CloudConsentRequest?> = _pendingConsent.asStateFlow()
    private val _onlineInfo = MutableStateFlow<app.yomu.data.catalog.BookOnlineInfo?>(
        books.peekBook(bookId)?.let { b -> bookInfoLookup?.peek(b.title, b.authors.firstOrNull()) },
    )
    val onlineInfo: StateFlow<app.yomu.data.catalog.BookOnlineInfo?> = _onlineInfo.asStateFlow()
    private val _onlineInfoLoading = MutableStateFlow(false)
    val onlineInfoLoading: StateFlow<Boolean> = _onlineInfoLoading.asStateFlow()
    private var autoLookupAttempted = false

    fun lookupOnlineInfo(forceRefresh: Boolean = false, silent: Boolean = false) = viewModelScope.launch(ScreenErrors) {
        val lookup = bookInfoLookup ?: return@launch
        val current = book.value?.takeIf { it.id > 0 } ?: return@launch
        if (_onlineInfoLoading.value) return@launch
        if (!forceRefresh) {
            lookup.peek(current.title, current.authors.firstOrNull())?.let { cached ->
                _onlineInfo.value = cached
                return@launch
            }
        }
        _onlineInfoLoading.value = true
        try {
            val found = lookup.lookup(current.title, current.authors.firstOrNull(), forceRefresh = forceRefresh)
            _onlineInfo.value = found
            if (found == null && !silent) {
                _messages.tryEmit(context.getString(app.yomu.core.ui.R.string.book_info_not_found))
            }
        } finally {
            _onlineInfoLoading.value = false
        }
    }

    fun ensureOnlineInfoLoaded(incognito: Boolean) {
        if (incognito || autoLookupAttempted || _onlineInfo.value != null) return
        val current = book.value?.takeIf { it.id > 0 } ?: return
        autoLookupAttempted = true
        lookupOnlineInfo(forceRefresh = false, silent = true)
    }

    fun applyOnlineInfo() = viewModelScope.launch(ScreenErrors) {
        val info = _onlineInfo.value ?: return@launch
        val current = book.value?.takeIf { it.id > 0 } ?: return@launch
        val updated = current.copy(
            description = current.description?.takeIf { it.isNotBlank() } ?: info.description,
            publisher = current.publisher?.takeIf { it.isNotBlank() } ?: info.publisher,
            language = current.language?.takeIf { it.isNotBlank() } ?: info.language,
            series = current.series?.takeIf { it.isNotBlank() } ?: info.series,
            authors = if (current.authors.isEmpty() && info.authors.isNotEmpty()) info.authors else current.authors,
        )
        if (updated != current) books.update(updated)
        if (info.subjects.isNotEmpty()) {
            val merged = (current.tags + info.subjects.take(5)).distinct()
            if (merged != current.tags) books.setTags(bookId, merged)
        }
        _messages.tryEmit(context.getString(app.yomu.core.ui.R.string.book_info_applied))
    }
    private var retryAfterConsent: (() -> Unit)? = null
    val collections = books.observeCollections().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val savedPosition = book
        .map { b -> b?.takeIf { it.id > 0 }?.let { it.id to it.lastReadAt } }
        .distinctUntilChanged()
        .mapLatest { pair -> pair?.let { books.getProgress(it.first) } }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), books.peekProgress(bookId))
    val allTags = books.observeTags().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val refresh = MutableStateFlow(0)
    /** Length and track count of an audio book, read from its own track list; null for everything else. */
    private val audioInfo: StateFlow<Pair<Long, Int>?> = book
        .map { b -> b?.takeIf { it.id > 0 && it.format.isAudio } }
        .distinctUntilChanged()
        .mapLatest { b ->
            if (b == null) return@mapLatest null
            runCatching { audiobooks.tracks(b) }.getOrNull()?.let { tracks -> tracks.sumOf { it.durationMs } to tracks.size }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val extras: StateFlow<BookExtras> = combine(
        annotations.observeHighlights(bookId), annotations.observeNotes(bookId), annotations.observeBookmarks(bookId), refresh, audioInfo,
    ) { h, n, b, _, audio ->
        BookExtras(
            highlights = h.size,
            notes = n.size,
            bookmarks = b.size,
            readingMs = stats.timeForBook(bookId),
            collections = books.collectionsOf(bookId).toSet(),
            audioDurationMs = audio?.first ?: 0,
            audioTracks = audio?.second ?: 0,
        )
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BookExtras())

    override val localFile: Boolean = true
    override val tracks = trackers.observeBook(bookId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    override val trackerVersion = trackers.store.version

    /** The feed this audiobook is filled from; null when it was added by hand. */
    val subscription: StateFlow<app.yomu.domain.audio.AudioSubscription?> =
        subscriptions.observe().map { list -> list.firstOrNull { it.bookId == bookId } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** "Check now": the manual path around the daily worker. */
    fun refreshSubscription() = viewModelScope.launch(app.yomu.core.common.ScreenErrors) {
        subscription.value?.let { subscriptions.refresh(it.id) }
        refresh.update { it + 1 }
    }

    /** Stops updating the feed; the audiobook and its downloaded episodes stay in the library. */
    fun unsubscribe() = viewModelScope.launch(app.yomu.core.common.ScreenErrors) {
        subscription.value?.let { subscriptions.remove(it.id, deleteBook = false) }
    }
    override val trackSearch = MutableStateFlow<TrackSearchState?>(null)
    private var trackSearchJob: Job? = null
    override fun trackerSignedIn(service: TrackService) = trackers.tracker(service).loggedIn()
    override fun trackerAccountName(service: TrackService): String? = trackers.store.userName(service)
    override fun trackerAccountId(service: TrackService): Long = trackers.store.userId(service)
    override fun refreshTracks() = viewModelScope.launch(ScreenErrors) { runCatchingApp { trackers.refreshBook(bookId) } }
    override fun openTrackSearch(service: TrackService) {
        val query = book.value?.title.orEmpty()
        trackSearch.value = TrackSearchState(service, query)
        searchTrack(query)
    }
    override fun closeTrackSearch() { trackSearchJob?.cancel(); trackSearch.value = null }
    override fun searchTrack(query: String) {
        val state = trackSearch.value ?: return
        trackSearchJob?.cancel()
        val pending = state.newQuery(query)
        trackSearch.value = pending
        if (!pending.loading) return
        trackSearchJob = viewModelScope.launch(ScreenErrors) {
            val q = trackQuery()
            runCatchingApp { trackers.tracker(state.service).search(query.trim()) }.onSuccess { found ->
                val result = pending.rankedResults(q, found)
                if (isActive) trackSearch.compareAndSet(pending, result)
            }.onFailure { error ->
                if (isActive) trackSearch.compareAndSet(pending, pending.copy(loading = false, error = error))
            }
        }
    }

    /** A local book has no tags or year: the matcher ranks by name and, when known, the kind of the file. */
    private fun trackQuery(): TrackQuery {
        val b = book.value ?: return TrackQuery("")
        return TrackQuery(
            title = b.title,
            altTitles = listOfNotNull(b.series?.takeIf { it.isNotBlank() && it != b.title }),
            type = when {
                b.format.isComic || b.isManga -> TrackQueryType.MANGA
                else -> TrackQueryType.UNKNOWN
            },
        )
    }
    override fun bindTrack(result: TrackSearchResult) = viewModelScope.launch(ScreenErrors) {
        val state = trackSearch.value ?: return@launch
        trackSearch.value = state.copy(loading = true, error = null)
        runCatchingApp { trackers.bindBook(bookId, state.service, result) }
            .onSuccess { trackSearch.value = null; _messages.tryEmit(context.getString(app.yomu.feature.catalog.R.string.track_linked, state.service.displayName)) }
            .onFailure { e -> trackSearch.update { it?.copy(loading = false, error = e) } }
    }
    override fun updateTrack(track: TrackEntity, transform: (TrackEntry) -> TrackEntry) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { trackers.edit(track, transform) }
            .onSuccess { if (!it) _messages.tryEmit(context.getString(app.yomu.feature.catalog.R.string.track_pending)) }
            .onFailure { _messages.tryEmit(it.message ?: context.getString(R.string.tracking_error)) }
    }
    override fun unbindTrack(track: TrackEntity, removeRemote: Boolean) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { trackers.unbind(track, removeRemote) }.onFailure { _messages.tryEmit(it.message ?: context.getString(R.string.tracking_error)) }
    }

    fun save(updated: Book) = viewModelScope.launch(ScreenErrors) { books.update(updated) }
    fun setStatus(status: ReadingStatus) = viewModelScope.launch(ScreenErrors) { books.setStatus(listOf(bookId), status) }
    fun setFavorite(value: Boolean) = viewModelScope.launch(ScreenErrors) { books.setFavorite(listOf(bookId), value) }
    fun setRating(value: Int) = viewModelScope.launch(ScreenErrors) { books.setRating(listOf(bookId), value) }
    fun setManga(value: Boolean) = viewModelScope.launch(ScreenErrors) { books.setManga(bookId, value) }
    fun setTags(tags: List<String>) = viewModelScope.launch(ScreenErrors) { books.setTags(bookId, tags) }

    fun toggleCollection(id: Long, member: Boolean) = viewModelScope.launch(ScreenErrors) {
        if (member) books.removeFromCollection(listOf(bookId), id) else books.addToCollection(listOf(bookId), id)
        refresh.value++
    }

    fun setCover(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        withContext(Dispatchers.IO) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBounded(16L * 1024 * 1024) }
                ?: return@withContext
            books.setCover(bookId, bytes)
        }
    }

    /** Re-extracts the embedded cover from the book file, reverting any manually chosen cover. */
    fun resetCover(onResult: (Boolean) -> Unit) = viewModelScope.launch(ScreenErrors) {
        val ok = withContext(Dispatchers.IO) {
            val b = books.getBook(bookId) ?: return@withContext false
            val uri = Uri.parse(b.uri)
            val fileName = uri.lastPathSegment ?: b.title
            val meta = runCatching {
                app.yomu.data.library.MetadataExtractor.extract(context, uri, b.format, fileName)
            }.getOrNull() ?: return@withContext false
            val bytes = meta.cover ?: return@withContext false
            books.setCover(bookId, bytes) != null
        }
        onResult(ok)
    }

    fun delete(deleteFiles: Boolean) = viewModelScope.launch(ScreenErrors) { books.delete(listOf(bookId), deleteFiles) }

    suspend fun defaultTarget(): String = translation.targetLanguage()

    /** Updates per-book honorific retention used when translating this book and its glossary notes. */
    fun setRetainHonorifics(enabled: Boolean) = viewModelScope.launch(ScreenErrors) {
        val current = books.getBook(bookId)?.readerSettingsJson?.let { raw ->
            runCatching { SettingsJson.decodeFromString(BookReaderSettings.serializer(), raw) }.getOrNull()
        } ?: BookReaderSettings()
        val updated = current.copy(retainHonorifics = enabled)
        val json = if (updated.text == null && updated.manga == null && updated.pdf == null && !updated.retainHonorifics) {
            null
        } else {
            SettingsJson.encodeToString(BookReaderSettings.serializer(), updated)
        }
        books.saveReaderSettings(bookId, json)
    }

    fun approveConsent(request: CloudConsentRequest, privacy: TranslationPrivacy) {
        if (_pendingConsent.value != request) return
        val retry = retryAfterConsent
        viewModelScope.launch(ScreenErrors) {
            translation.approve(request, privacy)
            _pendingConsent.value = null
            retryAfterConsent = null
            retry?.invoke()
        }
    }

    fun dismissConsent() {
        _pendingConsent.value = null
        retryAfterConsent = null
    }

    /** [chapters] (indexes of the reading order) limits the translation to them; null translates the whole book. */
    fun translateBook(target: String, bilingual: Boolean, chapters: Set<Int>? = null, engineId: String? = null) {
        viewModelScope.launch(ScreenErrors) {
            try {
                bookTranslator.preflightConsent(bookId, target, engineId, chapters)
                BookTranslationWorker.start(context, bookId, target, bilingual, engineId, chapters)
            } catch (required: CloudConsentRequired) {
                retryAfterConsent = { translateBook(target, bilingual, chapters, engineId) }
                _pendingConsent.value = required.request
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _messages.tryEmit(app.yomu.core.ui.components.errorMessage(context, error))
            }
        }
    }

    /** The book's chapters for choosing what to translate (empty when the file cannot be read). */
    suspend fun translationChapters(): List<BookTranslator.Chapter> = runCatching { bookTranslator.chapters(bookId) }.getOrDefault(emptyList())

    suspend fun translationEstimate(chapters: Set<Int>?): BookTranslator.Estimate =
        runCatching { bookTranslator.estimate(bookId, chapters) }.getOrDefault(BookTranslator.Estimate(0, 0))

    fun translationEngines(): List<Pair<String, String>> = translation.engines.map { it.id to it.displayName }

    /** Intent that shares the original file (app copy through the FileProvider, SAF links directly). */
    suspend fun shareIntent(): Intent? = withContext(Dispatchers.IO) {
        val b = books.getBook(bookId) ?: return@withContext null
        val uri = Uri.parse(b.uri)
        val shareUri = if (uri.scheme == "file") {
            val path = uri.path ?: return@withContext null
            val file = File(path)
            if (file.isDirectory) return@withContext null
            runCatching { FileProvider.getUriForFile(context, context.packageName + ".files", file) }.getOrNull() ?: return@withContext null
        } else {
            uri
        }
        Intent(Intent.ACTION_SEND).setType(Files.mimeOf(b.format.extensions.firstOrNull().orEmpty()))
            .putExtra(Intent.EXTRA_STREAM, shareUri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    companion object {
        val MISSING = Book(id = -1, title = "", format = app.yomu.domain.model.BookFormat.UNKNOWN, uri = "")
    }
}
