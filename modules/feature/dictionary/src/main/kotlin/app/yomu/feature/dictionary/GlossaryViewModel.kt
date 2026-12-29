package app.yomu.feature.dictionary

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.runCatchingApp
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SettingsJson
import app.yomu.core.datastore.stateIn
import app.yomu.data.glossary.GlossaryRepository
import app.yomu.data.index.FulltextIndexRepository
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.domain.glossary.GlossaryEntry
import app.yomu.domain.glossary.GlossaryIndex
import app.yomu.domain.glossary.GlossaryKind
import app.yomu.domain.index.IndexedHit
import app.yomu.domain.index.IndexPlan
import app.yomu.domain.model.BookReaderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class GlossaryExportFormat(val mime: String, val extension: String) {
    JSON("application/json", "json"),
    CSV("text/csv", "csv"),
    TSV("text/tab-separated-values", "tsv"),
}

sealed interface GlossaryEvent {
    data object Exported : GlossaryEvent
    data class Imported(val added: Int, val merged: Int, val skipped: Int) : GlossaryEvent
    data object ImportEmpty : GlossaryEvent
    data class Failed(val error: Throwable) : GlossaryEvent
}

/** Glossary notes plus the opt-in text index, both owned by the Dictionary destination. */
@OptIn(ExperimentalCoroutinesApi::class)
class GlossaryViewModel(
    private val glossary: GlossaryRepository,
    private val index: FulltextIndexRepository,
    settings: AppSettings,
    private val bookRepo: BookRepositoryImpl,
    private val context: Context,
) : ViewModel() {
    val query = MutableStateFlow("")
    val bookFilter = MutableStateFlow<Long?>(null)
    val kindFilter = MutableStateFlow<GlossaryKind?>(null)
    val searchQuery = MutableStateFlow("")

    private val _books = MutableStateFlow<List<Pair<Long, String>>>(emptyList())
    val books: StateFlow<List<Pair<Long, String>>> = _books
    private val _booksWithEntries = MutableStateFlow<List<Pair<Long, String>>>(emptyList())
    val booksWithEntries: StateFlow<List<Pair<Long, String>>> = _booksWithEntries

    val entries: StateFlow<List<GlossaryEntry>> = combine(glossary.observe(), bookFilter, kindFilter, query) { all, book, kind, q ->
        all.filter { book == null || it.bookId == book }
            .filter { kind == null || it.kind == kind }
            .filter { GlossaryIndex.matches(it, q) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val retainHonorifics: StateFlow<Boolean> = bookFilter.flatMapLatest { id ->
        if (id == null) {
            flowOf(false)
        } else {
            bookRepo.observeBook(id).map { book ->
                book?.readerSettingsJson?.let { raw ->
                    runCatching { SettingsJson.decodeFromString(BookReaderSettings.serializer(), raw).retainHonorifics }.getOrDefault(false)
                } ?: false
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val events = Channel<GlossaryEvent>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    val hitsList = MutableStateFlow<List<IndexedHit>>(emptyList())

    val plan: StateFlow<IndexPlan> = index.plan
    val estimate = index.estimate
    val indexEnabled = settings.fulltextIndex.stateIn(viewModelScope)

    init {
        reloadBooks()
    }

    private fun reloadBooks() = viewModelScope.launch(ScreenErrors) {
        _books.value = glossary.books()
        _booksWithEntries.value = glossary.booksWithEntries()
    }

    fun save(entry: GlossaryEntry) = viewModelScope.launch(ScreenErrors) {
        val now = System.currentTimeMillis()
        val clean = GlossaryIndex.sanitizeEditorEntry(entry)
        glossary.save(if (clean.id == 0L) clean.copy(createdAt = now, updatedAt = now) else clean.copy(updatedAt = now))
        reloadBooks()
    }

    fun delete(id: Long) = viewModelScope.launch(ScreenErrors) {
        glossary.delete(id)
        reloadBooks()
    }

    /** Persists per-book honorific retention for the currently selected book filter. */
    fun setRetainHonorifics(enabled: Boolean) = viewModelScope.launch(ScreenErrors) {
        val id = bookFilter.value ?: return@launch
        val book = bookRepo.getBook(id) ?: return@launch
        val current = book.readerSettingsJson?.let { raw ->
            runCatching { SettingsJson.decodeFromString(BookReaderSettings.serializer(), raw) }.getOrNull()
        } ?: BookReaderSettings()
        val updated = current.copy(retainHonorifics = enabled)
        val json = if (updated.text == null && updated.manga == null && updated.pdf == null && !updated.retainHonorifics) {
            null
        } else {
            SettingsJson.encodeToString(BookReaderSettings.serializer(), updated)
        }
        bookRepo.saveReaderSettings(id, json)
    }

    /** Exports glossary entries (scoped by current [bookFilter] when selected) to [uri]. */
    fun exportTo(format: GlossaryExportFormat, uri: Uri) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp {
            val content = withContext(Dispatchers.IO) {
                when (format) {
                    GlossaryExportFormat.JSON -> {
                        val book = bookFilter.value
                        val list = if (book == null) glossary.all() else glossary.all().filter { it.bookId == book }
                        GlossaryIndex.export(list)
                    }
                    GlossaryExportFormat.CSV -> glossary.exportDelimited(bookFilter.value, ',')
                    GlossaryExportFormat.TSV -> glossary.exportDelimited(bookFilter.value, '\t')
                }
            }
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(content) }
                    ?: error("Cannot open output stream")
            }
        }.onSuccess { events.send(GlossaryEvent.Exported) }
            .onFailure { events.send(GlossaryEvent.Failed(it)) }
    }

    private val pending = MutableStateFlow<GlossaryRepository.Preview?>(null)
    val importPreview: StateFlow<GlossaryRepository.Preview?> = pending
    private var previewJob: kotlinx.coroutines.Job? = null

    fun dismissImport() {
        previewJob?.cancel()
        pending.value = null
    }

    fun importFrom(uri: Uri, replace: Boolean) {
        dismissImport()
        val target = bookFilter.value
        previewJob = viewModelScope.launch(ScreenErrors) {
            try {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            require(bytes.size() + n <= 8 * 1024 * 1024) { "Glossary exceeds 8 MiB" }
                            bytes.write(buffer, 0, n)
                        }
                        bytes.toString("UTF-8")
                    } ?: error("Cannot open input stream")
                }
                val parsed = withContext(Dispatchers.Default) { GlossaryIndex.parseImport(raw) }
                if (parsed.entries.isEmpty()) events.send(GlossaryEvent.ImportEmpty)
                else pending.value = glossary.preview(parsed, target, replace)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                events.send(GlossaryEvent.Failed(e))
            }
        }
    }

    fun confirmImport(preview: GlossaryRepository.Preview) {
        if (!pending.compareAndSet(preview, null)) return
        viewModelScope.launch(ScreenErrors) {
            runCatchingApp { glossary.confirm(preview) }
                .onSuccess {
                    reloadBooks()
                    events.send(GlossaryEvent.Imported(it.added, it.merged, it.skipped + preview.rejected))
                }
                .onFailure { events.send(GlossaryEvent.Failed(it)) }
        }
    }

    fun estimate() = viewModelScope.launch(ScreenErrors) { index.estimate() }

    fun rebuild() = viewModelScope.launch(ScreenErrors) { index.rebuild() }

    fun cancel() = index.cancel()

    fun searchIndexed() = viewModelScope.launch(ScreenErrors) {
        hitsList.value = index.search(searchQuery.value, bookFilter.value)
    }

    fun clearIndex() = viewModelScope.launch(ScreenErrors) { index.clear() }
}
