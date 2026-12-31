package app.yomu.feature.dictionary

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.AppError
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.Share
import app.yomu.core.common.UiState
import app.yomu.core.common.runCatchingApp
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.stateIn
import app.yomu.data.dictionary.DictionaryRepository
import app.yomu.data.dictionary.DictImportResult
import app.yomu.data.export.AnkiPackageWriter
import app.yomu.data.repository.WordRepositoryImpl
import app.yomu.domain.export.WordExporter
import app.yomu.domain.export.WordFormat
import app.yomu.domain.model.DictionaryInfo
import app.yomu.domain.model.LookupResult
import app.yomu.domain.model.ReviewMode
import app.yomu.domain.model.Word
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

fun startOfToday(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Dictionary search screen: suggestions, results and lookup history. */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class DictionaryViewModel(private val dict: DictionaryRepository, private val words: WordRepositoryImpl, private val settings: AppSettings) : ViewModel() {
    val query = MutableStateFlow("")
    private val _result = MutableStateFlow<UiState<LookupResult>?>(null)
    val result: StateFlow<UiState<LookupResult>?> = _result
    val history: StateFlow<List<String>> = dict.observeHistory().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val dictionaries: StateFlow<List<DictionaryInfo>?> = dict.observeDictionaries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val suggestions: StateFlow<List<String>> = query.flatMapLatest { q ->
        flow {
            emit(emptyList())
            if (q.isNotBlank()) {
                delay(150)
                emit(runCatchingApp { dict.suggest(q.trim()).take(8) }.getOrDefault(emptyList()))
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val dueCount: StateFlow<Int> = words.observeDueCount(System.currentTimeMillis()).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val wordCount: StateFlow<Int> = words.observeCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    private val _savedId = MutableStateFlow<Long?>(null)
    val savedId: StateFlow<Long?> = _savedId
    private var job: Job? = null

    fun setQuery(q: String) {
        if (q == query.value) return
        job?.cancel()
        query.value = q
        _result.value = null
        _savedId.value = null
    }

    fun search(q: String = query.value) {
        val text = q.trim()
        if (text.isEmpty()) return
        query.value = text
        job?.cancel()
        job = viewModelScope.launch(ScreenErrors) {
            _result.value = UiState.Loading
            _savedId.value = null
            _result.value = runCatchingApp {
                val result = dict.lookup(text)
                if (result.entries.isEmpty()) UiState.Empty else {
                    _savedId.value = words.find(result.matched ?: result.query, null)?.id
                    UiState.Data(result)
                }
            }.getOrElse { UiState.Error(AppError.from(it)) }
        }
    }

    fun toggleSave() = viewModelScope.launch(ScreenErrors) {
        val current = _result.value as? UiState.Data ?: return@launch
        val r = current.value
        val id = _savedId.value
        val saved = if (id != null) {
            words.delete(listOf(id))
            null
        } else {
            val e = r.entries.firstOrNull()
            words.save(Word(term = r.matched ?: r.query, definition = e?.definitions?.take(3)?.joinToString("; "), context = e?.examples?.firstOrNull()))
        }
        if (_result.value === current) _savedId.value = saved
    }

    fun saveTranslatedWord(term: String, translation: String, lang: String?) = viewModelScope.launch(ScreenErrors) {
        val clean = term.trim()
        if (clean.isEmpty()) return@launch
        val existing = words.find(clean, null)
        val saved = if (existing != null) {
            words.save(existing.copy(translation = translation.trim().ifBlank { existing.translation }, lang = existing.lang ?: lang))
        } else {
            words.save(Word(term = clean, translation = translation.trim().ifBlank { null }, lang = lang))
        }
        val current = (_result.value as? UiState.Data)?.value
        if (current != null && (current.matched ?: current.query).equals(clean, ignoreCase = true)) {
            _savedId.value = saved
        }
    }

    fun clearHistory() = viewModelScope.launch(ScreenErrors) { dict.clearHistory() }
}

enum class WordSort { DATE, ALPHA, LEVEL, DUE }
enum class LevelFilter(val max: Int?, val min: Int) { ALL(null, 0), NEW(0, 0), LEARNING(3, 1), KNOWN(null, 4) }

sealed interface WordsEvent {
    data class Deleted(val words: List<Word>) : WordsEvent
    data class Imported(val count: Int) : WordsEvent
    data object Exported : WordsEvent
    data class Failed(val error: Throwable) : WordsEvent
}

/** "My words": list, filters, bulk actions, export and import. */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class WordsViewModel(private val context: Context, private val words: WordRepositoryImpl, private val settings: AppSettings) : ViewModel() {
    val query = MutableStateFlow("")
    val tag = MutableStateFlow<String?>(null)
    val level = MutableStateFlow(LevelFilter.ALL)
    val sort = MutableStateFlow(WordSort.DATE)

    /** N04: words of one book only; null shows every saved word. */
    val bookFilter = MutableStateFlow<Long?>(null)
    val selection = MutableStateFlow<Set<Long>>(emptySet())
    val tags: StateFlow<List<String>> = words.observeTags().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Books that have saved words, for the "by book" filter. */
    val booksWithWords: StateFlow<List<Pair<Long, String>>> = words.observeWords("", null, null, null)
        .map { list ->
            list.mapNotNull { w -> w.bookId?.let { id -> id to (w.bookTitle ?: "#$id") } }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dueCount: StateFlow<Int> = words.observeDueCount(System.currentTimeMillis()).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** (new, learning, known) counts across all saved words for the summary card. */
    val levelCounts: StateFlow<Triple<Int, Int, Int>> = words.observeWords("", null, null, null)
        .map { list ->
            Triple(
                list.count { it.level == 0 },
                list.count { it.level in 1..3 },
                list.count { it.level >= 4 },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Triple(0, 0, 0))

    private data class WordFilter(val query: String, val tag: String?, val level: LevelFilter, val bookId: Long?)
    private val events = Channel<WordsEvent>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    private val retry = MutableStateFlow(0)

    val items: StateFlow<UiState<List<Word>>> = retry.flatMapLatest {
        combine(query.debounce(200), tag, level, bookFilter) { q, t, l, b -> WordFilter(q, t, l, b) }
            .flatMapLatest { (q, t, l, b) -> words.observeWords(q, b, t, l.max).map { list -> list.filter { it.level >= l.min } } }
            .combine(sort) { list, s ->
                val sorted = when (s) {
                    WordSort.DATE -> list.sortedByDescending { it.createdAt }
                    WordSort.ALPHA -> list.sortedBy { it.term.lowercase() }
                    WordSort.LEVEL -> list.sortedWith(compareBy<Word> { it.level }.thenBy { it.term.lowercase() })
                    WordSort.DUE -> list.sortedBy { it.srs.dueAt }
                }
                if (sorted.isEmpty()) UiState.Empty else UiState.Data(sorted)
            }
            .catch { emit(UiState.Error(app.yomu.core.common.AppError.from(it))) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    /** "Try again" on the error screen: re-subscribes the database flow. */
    fun retry() {
        retry.value++
    }

    fun toggleSelect(id: Long) = selection.update { if (id in it) it - id else it + id }
    fun clearSelection() { selection.value = emptySet() }
    fun selectAll() {
        val list = (items.value as? UiState.Data)?.value ?: return
        selection.value = list.map { it.id }.toSet()
    }

    fun delete(ids: Set<Long>) = viewModelScope.launch(ScreenErrors) {
        val all = (items.value as? UiState.Data)?.value.orEmpty().filter { it.id in ids }
        words.delete(ids)
        selection.value = emptySet()
        events.send(WordsEvent.Deleted(all))
    }

    fun restore(list: List<Word>) = viewModelScope.launch(ScreenErrors) { list.forEach { words.save(it.copy(id = 0)) } }

    fun addTag(ids: Set<Long>, tag: String) = viewModelScope.launch(ScreenErrors) {
        val t = tag.trim().ifEmpty { return@launch }
        (items.value as? UiState.Data)?.value.orEmpty().filter { it.id in ids }.forEach { w -> words.save(w.copy(tags = (w.tags + t).distinct())) }
        selection.value = emptySet()
    }

    fun update(word: Word) = viewModelScope.launch(ScreenErrors) { words.save(word) }

    /** Copies and downscales a picked gallery image into app-private storage so cards & Anki exports always work. */
    suspend fun saveWordImage(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "word_images").also { it.mkdirs() }
            val dest = File(dir, "w_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}.jpg")
            val maxDim = 960
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return@runCatching null
            var sample = 1
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                while (bounds.outWidth / (sample * 2) >= maxDim || bounds.outHeight / (sample * 2) >= maxDim) {
                    sample *= 2
                }
            }
            val decodeOpts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null
            try {
                val scaled = if (decoded.width > maxDim || decoded.height > maxDim) {
                    val ratio = maxDim.toFloat() / maxOf(decoded.width, decoded.height)
                    android.graphics.Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * ratio).toInt().coerceAtLeast(1),
                        (decoded.height * ratio).toInt().coerceAtLeast(1),
                        true,
                    )
                } else {
                    decoded
                }
                try {
                    dest.outputStream().buffered().use { out ->
                        scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                    }
                } finally {
                    if (scaled !== decoded) scaled.recycle()
                }
            } finally {
                decoded.recycle()
            }
            dest.absolutePath
        }.getOrNull()
    }

    fun resetProgress(word: Word) = viewModelScope.launch(ScreenErrors) { words.save(word.copy(level = 0, srs = app.yomu.domain.model.SrsState(dueAt = System.currentTimeMillis()))) }

    private suspend fun selectedOrAll(): List<Word> {
        val sel = selection.value
        val all = words.all()
        if (sel.isNotEmpty()) return all.filter { it.id in sel }
        val filteredBook = bookFilter.value
        return if (filteredBook != null) all.filter { it.bookId == filteredBook } else all
    }

    private fun ankiDeckName(): String {
        val filteredBook = bookFilter.value ?: return "Yomu"
        val title = booksWithWords.value.firstOrNull { it.first == filteredBook }?.second?.takeIf { it.isNotBlank() }
        return if (title != null) "Yomu::$title" else "Yomu"
    }

    fun export(format: WordFormat, uri: Uri) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp {
            withContext(Dispatchers.IO) {
                val list = selectedOrAll()
                val out = context.contentResolver.openOutputStream(uri, "wt")
                    ?: throw java.io.IOException("Unable to open output stream for $uri")
                out.use { stream ->
                    if (format == WordFormat.ANKI_APKG) {
                        AnkiPackageWriter.write(WordExporter.ankiDeck(list, ankiDeckName()), stream, File(context.cacheDir, "anki"))
                    } else {
                        stream.write(WordExporter.export(list, format).toByteArray())
                    }
                }
            }
        }.onSuccess { events.send(WordsEvent.Exported) }.onFailure { events.send(WordsEvent.Failed(it)) }
    }

    /** Sends a ready night-mode .apkg deck directly to AnkiDroid (or the system share sheet as fallback). */
    fun sendToAnkiDroid() = viewModelScope.launch(ScreenErrors) {
        runCatchingApp {
            val file = withContext(Dispatchers.IO) {
                val deck = WordExporter.ankiDeck(selectedOrAll(), ankiDeckName())
                File(Share.shareDir(context), "yomu-words.apkg").also { target ->
                    target.outputStream().buffered().use { out ->
                        AnkiPackageWriter.write(deck, out, File(context.cacheDir, "anki"))
                    }
                }
            }
            val uri = Share.uriFor(context, file)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/apkg")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                setPackage(ANKIDROID)
            }
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                setPackage(ANKIDROID)
            }
            when {
                viewIntent.resolveActivity(context.packageManager) != null -> context.startActivity(viewIntent)
                sendIntent.resolveActivity(context.packageManager) != null -> context.startActivity(sendIntent)
                else -> context.startActivity(Share.fileIntent(context, file, "application/octet-stream"))
            }
        }.onFailure { events.send(WordsEvent.Failed(it)) }
    }

    fun importCsv(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp {
            withContext(Dispatchers.IO) {
                app.yomu.domain.export.withCsvImport(context.cacheDir, { context.contentResolver.openInputStream(uri) }) { reader ->
                    words.importTransaction {
                        var count = 0
                        WordExporter.importCsv(reader).chunked(64).forEach { batch ->
                            batch.forEach { words.save(it) }
                            count += batch.size
                        }
                        count
                    }
                }
            }
        }.onSuccess { events.send(WordsEvent.Imported(it)) }.onFailure { events.send(WordsEvent.Failed(it)) }
    }

    companion object {
        const val ANKIDROID = "com.ichi2.anki"
    }
}

data class ReviewCard(val word: Word, val mode: ReviewMode)

data class ReviewUi(
    val loading: Boolean = true,
    val queue: List<ReviewCard> = emptyList(),
    val index: Int = 0,
    val flipped: Boolean = false,
    val reviewedToday: Int = 0,
    val goal: Int = 20,
    val known: Int = 0,
    val unknown: Int = 0,
    val practice: Boolean = false,
    val canUndo: Boolean = false,
) {
    val current: ReviewCard? get() = queue.getOrNull(index)
    val finished: Boolean get() = !loading && current == null
}

/** Spaced-repetition session (SM-2) mixing the enabled card modes with 4-grade ratings and Undo. */
class ReviewViewModel(private val words: WordRepositoryImpl, private val settings: AppSettings) : ViewModel() {
    private data class UndoEntry(
        val previousState: ReviewUi,
        val previousWord: Word,
    )

    private val _state = MutableStateFlow(ReviewUi())
    val state: StateFlow<ReviewUi> = _state
    private var modes: List<ReviewMode> = ReviewMode.entries
    private val undoStack = ArrayDeque<UndoEntry>()

    init {
        load(practice = false)
    }

    fun load(practice: Boolean) = viewModelScope.launch(ScreenErrors) {
        undoStack.clear()
        _state.update { it.copy(loading = true) }
        modes = settings.reviewModes.get().mapNotNull { m -> ReviewMode.entries.firstOrNull { it.name == m } }.ifEmpty { listOf(ReviewMode.WORD_TO_TRANSLATION) }
        val goal = settings.dailyGoal.get()
        val today = words.reviewedToday(startOfToday())
        val now = System.currentTimeMillis()
        val list = if (practice) words.all().sortedBy { it.level }.take(20).shuffled() else words.dueWords(now, 100)
        _state.value = ReviewUi(loading = false, queue = list.map { ReviewCard(it, pickMode(it)) }, reviewedToday = today, goal = goal, practice = practice)
    }

    private fun pickMode(w: Word): ReviewMode {
        val usable = modes.filter { m ->
            when (m) {
                ReviewMode.CLOZE -> w.context?.contains(w.term, ignoreCase = true) == true
                ReviewMode.TRANSLATION_TO_WORD -> !w.translation.isNullOrBlank() || !w.definition.isNullOrBlank()
                ReviewMode.WORD_TO_TRANSLATION -> true
            }
        }.ifEmpty { listOf(ReviewMode.WORD_TO_TRANSLATION) }
        return usable.random()
    }

    fun flip() = _state.update { it.copy(flipped = !it.flipped) }

    fun answer(knew: Boolean) = answerGrade(if (knew) app.yomu.domain.srs.ReviewGrade.GOOD else app.yomu.domain.srs.ReviewGrade.AGAIN)

    fun answerGrade(grade: app.yomu.domain.srs.ReviewGrade) {
        val s = _state.value
        val card = s.current ?: return
        val knew = grade != app.yomu.domain.srs.ReviewGrade.AGAIN
        viewModelScope.launch(ScreenErrors) {
            undoStack.addLast(UndoEntry(s, card.word))
            val updated = words.reviewGrade(card.word, grade, card.mode)
            _state.update { st ->
                val queue = if (!knew && !st.practice) st.queue + ReviewCard(updated, pickMode(updated)) else st.queue
                st.copy(
                    queue = queue,
                    index = st.index + 1,
                    flipped = false,
                    reviewedToday = st.reviewedToday + 1,
                    known = st.known + if (knew) 1 else 0,
                    unknown = st.unknown + if (knew) 0 else 1,
                    canUndo = undoStack.isNotEmpty(),
                )
            }
        }
    }

    fun undo() {
        val entry = undoStack.removeLastOrNull() ?: return
        viewModelScope.launch(ScreenErrors) {
            words.save(entry.previousWord)
            _state.value = entry.previousState.copy(flipped = true, canUndo = undoStack.isNotEmpty())
        }
    }
}

/** Installed offline dictionaries: import, enable, order, delete. */
class DictionariesViewModel(private val dict: DictionaryRepository, private val settings: AppSettings) : ViewModel() {
    val dictionaries: StateFlow<List<DictionaryInfo>?> = dict.observeDictionaries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val progress = dict.importProgress
    val online = settings.onlineDictionary.stateIn(viewModelScope)
    private val events = Channel<Throwable>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()
    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing
    private val _importReport = MutableStateFlow<List<DictImportResult>?>(null)
    val importReport: StateFlow<List<DictImportResult>?> = _importReport

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(ScreenErrors) {
            if (!_importing.compareAndSet(false, true)) return@launch
            try {
                runCatchingApp { dict.importReport(uris) }
                    .onSuccess { _importReport.value = it }
                    .onFailure { events.send(it) }
            } finally {
                _importing.value = false
            }
        }
    }

    fun dismissImportReport() { _importReport.value = null }

    fun setEnabled(id: Long, enabled: Boolean) = viewModelScope.launch(ScreenErrors) { dict.setEnabled(id, enabled) }
    fun delete(id: Long) = viewModelScope.launch(ScreenErrors) { dict.delete(id) }
    fun move(id: Long, delta: Int) = viewModelScope.launch(ScreenErrors) {
        val list = dictionaries.value?.toMutableList() ?: return@launch
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@launch
        java.util.Collections.swap(list, i, j)
        dict.reorder(list.map { it.id })
    }
    fun setOnline(v: Boolean) = viewModelScope.launch(ScreenErrors) { settings.onlineDictionary.set(v) }
}
