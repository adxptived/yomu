package app.yomu.feature.reader

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.outlined.FindInPage
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.YomuProgressBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.AppError
import app.yomu.core.common.Files
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.Share
import app.yomu.core.common.UiState
import app.yomu.core.common.runCatchingApp
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.RequireWebView
import app.yomu.core.ui.components.WebViewLocaleFix
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.book.Containers
import app.yomu.data.book.docx.DocxLayout
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.domain.model.BookFormat
import app.yomu.domain.model.CommonReaderSettings
import app.yomu.domain.model.Locator
import app.yomu.domain.model.ReadingStatus
import app.yomu.domain.reader.TtsVoiceSlots
import app.yomu.domain.repository.StatsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.net.URLDecoder
import java.text.BreakIterator
import kotlin.math.abs
import kotlin.math.roundToInt
import app.yomu.core.ui.R as CoreR

/** Progress fraction (0..1) for a 1-based page out of [pages]. A 1-page document is 100% read once opened. */
internal fun docxProgressFraction(page: Int, pages: Int): Float =
    if (pages <= 1) 1f else (page.coerceIn(1, pages) - 1).toFloat() / (pages - 1)

/** 1-based page corresponding to [fraction] (0..1) in a document with [pages] pages. */
internal fun docxPageForFraction(fraction: Float, pages: Int): Int =
    if (pages <= 1) 1 else (1 + (fraction.coerceIn(0f, 1f) * (pages - 1)).roundToInt()).coerceIn(1, pages)

/**
 * Decides whether to restore the print layout from the shared book progress ([savedProgress]) instead of the
 * local print-layout page cache ([prefPage]/[prefProgress]).
 */
internal fun shouldRestoreDocxFromBookProgress(
    savedProgress: Float?,
    prefPage: Int,
    prefProgress: Float,
): Boolean {
    if (savedProgress == null) return false
    if (prefPage <= 0 || prefProgress < 0f) return savedProgress > 0f
    return abs(savedProgress - prefProgress) > 0.02f
}

/**
 * Print layout of a Word document: the pages as Word prints them (page size, margins, headers and footers, footnotes, tables), rendered
 * by [DocxLayout] and paginated in a WebView by assets/docx/paginate.js. The reflowable reader stays the main way to read; this view is
 * for documents where the layout matters (forms, contracts, tables).
 */
class DocxLayoutViewModel(
    val bookId: Long,
    private val context: Context,
    private val books: BookRepositoryImpl,
    private val stats: StatsRepository,
    val settings: AppSettings,
) : ViewModel() {
    val commonReader = settings.commonReader.flow
    private val _state = MutableStateFlow<UiState<File>>(UiState.Loading)
    val state: StateFlow<UiState<File>> = _state.asStateFlow()
    private val _title = MutableStateFlow("")
    val title: StateFlow<String> = _title.asStateFlow()

    val tts = ReaderTts(context)
    private val _ttsActive = MutableStateFlow(false)
    val ttsActive: StateFlow<Boolean> = _ttsActive.asStateFlow()
    private val _ttsProgress = MutableStateFlow(0 to 0)
    val ttsProgress: StateFlow<Pair<Int, Int>> = _ttsProgress.asStateFlow()
    private var ttsSentences: List<String> = emptyList()
    private var bookLang: String? = null

    /** Current page (1-based) and the number of pages laid out so far. */
    private val _page = MutableStateFlow(0)
    val page: StateFlow<Int> = _page.asStateFlow()
    private val _pages = MutableStateFlow(0)
    val pages: StateFlow<Int> = _pages.asStateFlow()
    private val _laidOut = MutableStateFlow(false)
    val laidOut: StateFlow<Boolean> = _laidOut.asStateFlow()

    private val prefs = context.getSharedPreferences("docx_layout", Context.MODE_PRIVATE)
    private val _jumpEvents = Channel<Int>(Channel.CONFLATED)
    internal val jumpEvents: Flow<Int> = _jumpEvents.receiveAsFlow()
    private val pendingProgress = PendingReaderProgress(bookId)
    private val progressWriteMutex = Mutex()
    private var saveJob: Job? = null
    @Volatile private var pendingRestoreFraction: Float? = null
    @Volatile private var usePrefStartPage = true
    private var sessionStart = 0L
    private var lastActivity = 0L
    private var sessionPages = 0

    init {
        viewModelScope.launch(ScreenErrors) {
            settings.incognito.flow.collect { enabled ->
                if (pendingProgress.setIncognito(enabled) && !enabled && _laidOut.value && _pages.value > 0 && _page.value > 0) {
                    scheduleBookProgress(_page.value, _pages.value)
                }
            }
        }
        tts.onSentence = { i -> _ttsProgress.value = (i + 1) to ttsSentences.size }
        tts.onQueueFinished = { stopTts() }
        tts.onError = { stopTts() }
        viewModelScope.launch(ScreenErrors) {
            var previous: CommonReaderSettings? = null
            settings.commonReader.flow.collect { c ->
                tts.speed = c.ttsSpeed
                tts.pitch = c.ttsPitch
                tts.voiceName = c.ttsVoice
                val changed = previous?.let { it.ttsSpeed != c.ttsSpeed || it.ttsPitch != c.ttsPitch || it.ttsVoice != c.ttsVoice } == true
                if (changed && tts.playing.value) tts.restartCurrent()
                previous = c
            }
        }
        viewModelScope.launch(ScreenErrors) {
            var initialized = false
            combine(settings.ttsPronunciationRulesJson.flow, settings.ttsSkipRulesJson.flow) { pron, skip ->
                decodeTtsRules(pron) + decodeTtsRules(skip)
            }.collect { rules ->
                tts.setRules(rules)
                if (initialized && tts.playing.value) tts.restartCurrent()
                initialized = true
            }
        }
        viewModelScope.launch(ScreenErrors) {
            var initialized = false
            settings.ttsLanguageVoicesJson.flow.collect { raw ->
                val prev = tts.resolveEffectiveVoice()
                tts.languageVoices = TtsVoiceSlots.decode(raw)
                val next = tts.resolveEffectiveVoice()
                if (initialized && tts.playing.value && prev != next) tts.restartCurrent()
                initialized = true
            }
        }
        load()
    }

    fun startTts() {
        val dir = (_state.value as? UiState.Data)?.value ?: return
        viewModelScope.launch(ScreenErrors) {
            val sentences = withContext(Dispatchers.IO) {
                val html = File(dir, INDEX)
                if (!html.isFile) {
                    emptyList()
                } else {
                    val doc = Jsoup.parse(html, "UTF-8")
                    // Exclude hidden templates, footnote stores, headers/footers and scripts from TTS narration.
                    doc.select("template, #fnstore, script, style, .hf").remove()
                    extractSentences(doc.body().text())
                }
            }
            if (sentences.isEmpty()) return@launch
            ttsSentences = sentences
            tts.language = bookLang
            _ttsActive.value = true
            _ttsProgress.value = 0 to sentences.size
            tts.play(sentences)
        }
    }

    fun pauseTts() = tts.pause()
    fun resumeTts() = tts.resume()
    fun previousTtsSentence() = tts.seekSentence(-1)
    fun nextTtsSentence() = tts.seekSentence(1)
    fun setTtsSpeed(speed: Float) = viewModelScope.launch(ScreenErrors) { settings.commonReader.update { it.copy(ttsSpeed = speed) } }

    fun stopTts() {
        _ttsActive.value = false
        tts.stop()
    }

    override fun onCleared() {
        saveJob?.cancel()
        ReaderWrites.scope.launch { runCatching { flushBookProgress() } }
        tts.shutdown()
        super.onCleared()
    }

    private fun extractSentences(text: String): List<String> {
        val out = mutableListOf<String>()
        val it = BreakIterator.getSentenceInstance()
        it.setText(text)
        var start = it.first()
        var end = it.next()
        while (end != BreakIterator.DONE) {
            val s = text.substring(start, end).trim()
            if (s.any(Char::isLetterOrDigit)) out += s
            start = end
            end = it.next()
        }
        return out
    }

    /** Page to show when the WebView is (re)created: the current one, or the one saved last time. */
    fun startPage(): Int = _page.value.takeIf { it > 0 } ?: if (usePrefStartPage) prefs.getInt(key(), 1).coerceAtLeast(1) else 1

    fun load() {
        _state.value = UiState.Loading
        _laidOut.value = false
        viewModelScope.launch(ScreenErrors) {
            _state.value = runCatchingApp { prepare() }.fold(
                onSuccess = { UiState.Data(it) },
                onFailure = { e -> Timber.w(e, "Print layout failed"); UiState.Error(AppError.from(e)) },
            )
        }
    }

    fun canRelink(error: Throwable): Boolean = error is AppError.FileMissing || error is AppError.NoPermission

    fun relink(uri: Uri) {
        _state.value = UiState.Loading
        viewModelScope.launch(ScreenErrors) {
            runCatching { books.relink(bookId, uri) }
            load()
        }
    }

    private suspend fun prepare(): File = withContext(Dispatchers.IO) {
        val book = books.getBook(bookId) ?: throw AppError.FileMissing(null)
        _title.value = book.title
        bookLang = book.language
        if (book.format != BookFormat.DOCX) throw AppError.UnsupportedFormat(book.format.name)
        val savedLocator = books.getProgress(bookId)
        val prefPage = prefs.getInt(key(), 0)
        val prefProgress = prefs.getFloat(progressKey(), -1f)
        if (shouldRestoreDocxFromBookProgress(savedLocator?.totalProgression, prefPage, prefProgress)) {
            pendingRestoreFraction = savedLocator?.totalProgression?.coerceIn(0f, 1f)
            usePrefStartPage = false
        } else {
            pendingRestoreFraction = null
            usePrefStartPage = true
        }
        if (book.status == ReadingStatus.NEW && !settings.incognito.get()) {
            books.setStatus(listOf(bookId), ReadingStatus.READING)
        }
        val uri = Uri.parse(book.uri)
        val root = File(context.cacheDir, "docx-layout")
        val dir = File(root, bookId.toString())
        val installed = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        val stamp = "${book.uri}|${Files.size(context, uri)}|$installed"
        layoutCacheMutex.withLock {
            val stampFile = File(dir, ".stamp")
            if (File(dir, INDEX).exists() && stampFile.exists() && stampFile.readText() == stamp) {
                dir.setLastModified(System.currentTimeMillis())
                return@withLock dir
            }
            if (!root.mkdirs() && !root.isDirectory) throw java.io.IOException("Cannot create DOCX layout cache")
            val stage = java.nio.file.Files.createTempDirectory(root.toPath(), ".pending-").toFile()
            try {
                val media = File(stage, DocxLayout.MEDIA_DIR)
                val result = Containers.open(context, uri, BookFormat.CBZ).use { container ->
                    DocxLayout.render(container) { name, bytes ->
                        ensureActive()
                        File(media, name).apply { parentFile?.mkdirs() }.writeBytes(bytes)
                    }
                }
                ensureActive()
                File(stage, INDEX).writeText(result.html)
                File(stage, ".stamp").writeText(stamp)
                ensureActive()
                if (!dir.deleteRecursively()) throw java.io.IOException("Cannot replace DOCX layout cache")
                java.nio.file.Files.move(stage.toPath(), dir.toPath())
            } finally {
                stage.deleteRecursively()
            }
            // Keep the last 6 completed documents cached to avoid re-running DOCX layout on recently opened files.
            root.listFiles()?.filter { it != dir }?.sortedByDescending { it.lastModified() }?.drop(6)?.forEach { it.deleteRecursively() }
            dir
        }
    }

    // ------------------------------------------------------------------ bridge (called on the WebView's JavaBridge thread)

    internal fun resetLayoutState() {
        _laidOut.value = false
    }

    internal fun onProgress(pages: Int) {
        if (!_laidOut.value) _pages.value = pages
    }

    internal fun onReady(pages: Int) {
        _pages.value = pages
        _laidOut.value = true
        if (pages <= 0) return
        val restoreFraction = pendingRestoreFraction
        pendingRestoreFraction = null
        if (restoreFraction != null) {
            val target = docxPageForFraction(restoreFraction, pages)
            _page.value = target
            saveLocalPage(target, pages)
            _jumpEvents.trySend(target)
            return
        }
        val current = _page.value.takeIf { it > 0 } ?: prefs.getInt(key(), 1).coerceAtLeast(1)
        val clamped = current.coerceIn(1, pages)
        if (clamped != _page.value) {
            _page.value = clamped
            _jumpEvents.trySend(clamped)
        }
        saveLocalPage(clamped, pages)
        scheduleBookProgress(clamped, pages)
        if (clamped >= pages) markFinishedQuietly()
    }

    internal fun onPage(index: Int) {
        val total = _pages.value
        val clamped = if (total > 0) index.coerceIn(1, total) else index.coerceAtLeast(1)
        if (clamped == _page.value) return
        if (_page.value > 0) {
            sessionPages++
            lastActivity = System.currentTimeMillis()
        }
        _page.value = clamped
        if (_laidOut.value && total > 0) {
            if (pendingRestoreFraction != null) return
            saveLocalPage(clamped, total)
            scheduleBookProgress(clamped, total)
            if (clamped >= total) markFinishedQuietly()
        } else if (pendingRestoreFraction == null) {
            prefs.edit().putInt(key(), clamped).apply()
        }
    }

    private fun saveLocalPage(page: Int, pages: Int) {
        if (pages <= 0) return
        prefs.edit()
            .putInt(key(), page.coerceIn(1, pages))
            .putFloat(progressKey(), docxProgressFraction(page, pages))
            .apply()
    }

    private suspend fun recordsReading(): Boolean = !settings.incognito.get()

    private fun scheduleBookProgress(page: Int, pages: Int) {
        if (bookId <= 0 || pages <= 0) return
        val fraction = docxProgressFraction(page, pages)
        // Store progression = 0f with totalProgression = fraction so the reflowable reader resolves it
        // cleanly via doc.locate(totalProgression) regardless of chapter count.
        val locator = Locator(chapter = 0, progression = 0f, totalProgression = fraction)
        if (!pendingProgress.schedule(locator)) return
        saveJob?.cancel()
        saveJob = viewModelScope.launch(ScreenErrors) {
            delay(800)
            flushBookProgress()
        }
    }

    private suspend fun flushBookProgress() = progressWriteMutex.withLock {
        val pending = pendingProgress.take() ?: return@withLock
        withContext(NonCancellable) {
            val allowed: suspend () -> Boolean = { recordsReading() && pendingProgress.isCurrent(pending.generation) }
            try {
                ReaderWrites.commit(bookId, pending.version, allowed) {
                    books.saveProgress(bookId, pending.locator)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                pendingProgress.requeueOnFailure(pending)
                throw e
            }
        }
    }

    private fun markFinishedQuietly() {
        if (bookId <= 0) return
        ReaderWrites.scope.launch(ScreenErrors) {
            ReaderWrites.finish(bookId, {
                recordsReading() && books.getBook(bookId)?.status?.let { it != ReadingStatus.FINISHED } == true
            }) {
                books.setStatus(listOf(bookId), ReadingStatus.FINISHED)
            }
        }
    }

    // ------------------------------------------------------------------ statistics

    fun onResume() {
        sessionStart = System.currentTimeMillis()
        lastActivity = sessionStart
        sessionPages = 0
    }

    fun onPause() {
        saveJob?.cancel()
        ReaderWrites.scope.launch { runCatching { flushBookProgress() } }
        val start = sessionStart
        if (start == 0L) return
        sessionStart = 0L
        val end = minOf(System.currentTimeMillis(), lastActivity + IDLE_MS)
        val duration = end - start
        val pages = sessionPages
        if (duration < 5_000) return
        viewModelScope.launch(ScreenErrors) { withContext(NonCancellable) { runCatching { stats.recordSession(bookId, start, duration, pages, 0, null) } } }
    }

    private fun key() = "page_$bookId"
    private fun progressKey() = "progress_$bookId"

    companion object {
        private val layoutCacheMutex = Mutex()
        internal const val HOST = "docx.yomu"
        internal const val INDEX = "index.html"
        private const val IDLE_MS = 5 * 60_000L
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocxLayoutScreen(viewModel: DocxLayoutViewModel, onBack: () -> Unit, onOpenText: (() -> Unit)? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title by viewModel.title.collectAsStateWithLifecycle()
    val page by viewModel.page.collectAsStateWithLifecycle()
    val pages by viewModel.pages.collectAsStateWithLifecycle()
    val laidOut by viewModel.laidOut.collectAsStateWithLifecycle()
    val ttsActive by viewModel.ttsActive.collectAsStateWithLifecycle()
    val ttsPlaying by viewModel.tts.playing.collectAsStateWithLifecycle()
    val ttsProgress by viewModel.ttsProgress.collectAsStateWithLifecycle()
    var ttsCollapsed by rememberSaveable { mutableStateOf(false) }
    var ttsRulesOpen by rememberSaveable { mutableStateOf(false) }
    val common by viewModel.commonReader.collectAsStateWithLifecycle(initialValue = CommonReaderSettings())
    // As in the EPUB reader, leave the hardware WebView out of the Haze
    // capture layer. Otherwise scrolling can clear the entire document surface.
    val transparent = common.transparentBars && state is UiState.Data
    var web by remember { mutableStateOf<WebView?>(null) }
    var goTo by rememberSaveable { mutableStateOf(false) }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val background = MaterialTheme.colorScheme.surfaceContainerHighest.toArgb()
    val relink = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.relink(uri) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.onPause() }

    Scaffold(
        topBar = {
            ReaderBarSurface(null, transparent = transparent, paper = MaterialTheme.colorScheme.background) {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = {
                        if (transparent) {
                            Column(
                                Modifier
                                    .heightIn(min = 40.dp)
                                    .glassFinish(GlassFinishRole.Search, CircleShape, GlassBackdrop.AlreadyBlurred)
                                    .padding(horizontal = Dimens.m, vertical = 5.dp),
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    stringResource(R.string.layout_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Column {
                                Text(
                                    title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    stringResource(R.string.layout_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        GlassIconButton(onClick = onBack) { Icon(ActionIcons.Back, stringResource(CoreR.string.back)) }
                    },
                    actions = {
                        // The printed pages are view-only; the reflowable reader keeps the dictionary, selection and
                        // notes. One tap back, also when this screen is the one that opens a Word document by default.
                        if (onOpenText != null) {
                            GlassIconButton(onClick = onOpenText) {
                                Icon(Icons.AutoMirrored.Outlined.MenuBook, stringResource(R.string.reader_text_mode))
                            }
                        }
                        if (state is UiState.Data && pages > 0) {
                            GlassIconButton(onClick = { goTo = true }) { Icon(Icons.Outlined.FindInPage, stringResource(R.string.reader_go_to_page)) }
                        }
                        if (state is UiState.Data) {
                            GlassIconButton(onClick = { if (ttsActive) viewModel.stopTts() else viewModel.startTts() }) {
                                Icon(Icons.Default.Headphones, stringResource(R.string.reader_tts))
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        val topInset = padding.calculateTopPadding()
        val documentInset = if (transparent) topInset else 0.dp
        val layoutDirection = LocalLayoutDirection.current
        LaunchedEffect(web, documentInset) {
            web?.evaluateJavascript("window.yomuLayout && yomuLayout.setTopInset(${documentInset.value})", null)
        }
        LaunchedEffect(web, viewModel) {
            val view = web ?: return@LaunchedEffect
            viewModel.jumpEvents.collect { target ->
                view.evaluateJavascript("window.yomuLayout&&yomuLayout.goTo($target)", null)
            }
        }
        Box(
            Modifier.absolutePadding(
                left = padding.calculateLeftPadding(layoutDirection),
                top = topInset - documentInset,
                right = padding.calculateRightPadding(layoutDirection),
                bottom = padding.calculateBottomPadding(),
            ).fillMaxSize(),
        ) {
            when (val s = state) {
                UiState.Loading -> Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ExpressiveLoadingIndicator()
                    Text(stringResource(R.string.layout_preparing), style = MaterialTheme.typography.bodyMedium)
                }
                UiState.Empty -> EmptyState(
                    title = title.ifBlank { stringResource(R.string.layout_subtitle) },
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    actionLabel = stringResource(CoreR.string.back),
                    onAction = onBack,
                    modifier = Modifier.fillMaxSize(),
                )
                is UiState.Error -> {
                    if (viewModel.canRelink(s.error)) {
                        ErrorState(
                            s.error,
                            modifier = Modifier.fillMaxSize(),
                            onRetry = { relink.launch(arrayOf("*/*")) },
                            retryLabel = stringResource(R.string.reader_relink),
                            secondaryLabel = stringResource(CoreR.string.back),
                            onSecondary = onBack,
                        )
                    } else {
                        ErrorState(
                            s.error,
                            modifier = Modifier.fillMaxSize(),
                            onRetry = viewModel::load,
                            secondaryLabel = stringResource(CoreR.string.back),
                            onSecondary = onBack,
                        )
                    }
                }
                is UiState.Data -> {
                    val dir = s.value
                    val context = LocalContext.current
                    var webGeneration by remember(dir) { androidx.compose.runtime.mutableIntStateOf(0) }
                    Box(Modifier.matchParentSize()) {
                        RequireWebView {
                            androidx.compose.runtime.key(webGeneration) {
                                AndroidView(
                                    factory = { ctx ->
                                        viewModel.resetLayoutState()
                                        layoutWebView(
                                            ctx,
                                            dir,
                                            viewModel,
                                            background,
                                            onExternal = { url -> Share.openUrl(context, url) },
                                            onRendererGone = { webGeneration++ },
                                        ).also { view ->
                                            web = view
                                            val query = "?dark=${if (dark) 1 else 0}&top=${documentInset.value}"
                                            view.loadUrl("https://${DocxLayoutViewModel.HOST}/${DocxLayoutViewModel.INDEX}$query#p=${viewModel.startPage()}")
                                            WebViewLocaleFix.restoreIfReset(ctx)
                                        }
                                    },
                                    onRelease = { view ->
                                        if (web === view) web = null
                                        view.stopLoading()
                                        view.removeJavascriptInterface("YomuLayout")
                                        view.destroy()
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                    if (!laidOut) {
                        YomuProgressBar(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = documentInset))
                    }
                    if (pages > 0 || ttsActive) {
                        Column(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.m, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            if (ttsActive) {
                                TtsMiniPlayerOverlay(
                                    playing = ttsPlaying,
                                    collapsed = ttsCollapsed,
                                    chapterTitle = title,
                                    progress = ttsProgress,
                                    onPlayPause = { if (ttsPlaying) viewModel.pauseTts() else viewModel.resumeTts() },
                                    onPrevious = viewModel::previousTtsSentence,
                                    onNext = viewModel::nextTtsSentence,
                                    onStop = viewModel::stopTts,
                                    onExpand = { ttsCollapsed = false },
                                    onCollapse = { ttsCollapsed = true },
                                    onSettings = { ttsRulesOpen = true },
                                    speed = common.ttsSpeed,
                                    onSpeed = viewModel::setTtsSpeed,
                                )
                            }
                            if (pages > 0) {
                                PageChip(
                                    page = page.coerceIn(1, pages),
                                    pages = pages,
                                    approximate = !laidOut,
                                    layoutPreview = true,
                                    onClick = { goTo = true },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (ttsRulesOpen) {
        TtsRulesDialog(
            settings = viewModel.settings,
            allowSample = !ttsActive,
            onSample = { viewModel.tts.speakSample(it) },
            onDismiss = { ttsRulesOpen = false },
        )
    }

    if (goTo && pages > 0) {
        val clampedPage = page.coerceIn(1, pages)
        GoToPageDialog(
            page = clampedPage,
            pages = pages,
            approximate = false,
            percent = (docxProgressFraction(clampedPage, pages) * 100).roundToInt().coerceIn(0, 100),
            onPage = { n -> goTo = false; web?.evaluateJavascript("window.yomuLayout&&yomuLayout.goTo($n)", null) },
            onPercent = { f ->
                goTo = false
                val n = docxPageForFraction(f, pages)
                web?.evaluateJavascript("window.yomuLayout&&yomuLayout.goTo($n)", null)
            },
            onDismiss = { goTo = false },
        )
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
private fun layoutWebView(
    context: Context,
    dir: File,
    viewModel: DocxLayoutViewModel,
    background: Int,
    onExternal: (String) -> Unit,
    onRendererGone: () -> Unit,
): WebView =
    WebViewLocaleFix.guardLocale(context) { WebView(context) }.apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            textZoom = 100
            layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
            mediaPlaybackRequiresUserGesture = true
        }
        overScrollMode = View.OVER_SCROLL_NEVER
        setBackgroundColor(background)
        addJavascriptInterface(LayoutBridge(viewModel), "YomuLayout")
        webViewClient = LayoutClient(context, dir, onExternal, onRendererGone)
    }

private class LayoutBridge(private val viewModel: DocxLayoutViewModel) {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    @JavascriptInterface
    fun onProgress(pages: Int) {
        main.post { viewModel.onProgress(pages) }
    }

    @JavascriptInterface
    fun onReady(pages: Int) {
        main.post { viewModel.onReady(pages) }
    }

    @JavascriptInterface
    fun onPage(index: Int, label: String?) {
        main.post { viewModel.onPage(index) }
    }
}

/** Serves the rendered document from the cache and the layout script, styles and fonts from the assets. */
private class LayoutClient(
    private val context: Context,
    private val dir: File,
    private val onExternal: (String) -> Unit,
    private val onRendererGone: () -> Unit,
) : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val url = request.url
        if (url.host != DocxLayoutViewModel.HOST) return notFound()
        val rawPath = url.encodedPath.orEmpty().removePrefix("/")
        val path = runCatching { URLDecoder.decode(rawPath.replace("+", "%2B"), "UTF-8") }.getOrDefault(rawPath)
        return try {
            when {
                path == DocxLayoutViewModel.INDEX -> WebResourceResponse("text/html", "UTF-8", FileInputStream(File(dir, path)))
                path.startsWith(DocxLayout.MEDIA_DIR + "/") -> {
                    val file = File(dir, path).canonicalFile
                    if (file.path.startsWith(dir.canonicalPath + File.separator) && file.isFile) {
                        WebResourceResponse(mime(path), null, FileInputStream(file))
                    } else {
                        notFound()
                    }
                }
                path == "layout.css" || path == "paginate.js" || (path.startsWith("fonts/") && !path.contains("..")) ->
                    WebResourceResponse(mime(path), if (path.endsWith(".ttf") || path.endsWith(".woff2")) null else "UTF-8", context.assets.open("docx/$path"))
                else -> notFound()
            }
        } catch (e: Exception) {
            Timber.w(e, "Cannot serve $path")
            notFound()
        }
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url
        if (url.host != DocxLayoutViewModel.HOST) {
            val scheme = url.scheme?.lowercase()
            if (scheme == "http" || scheme == "https" || scheme == "mailto" || scheme == "tel") onExternal(url.toString())
        }
        return true
    }

    override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
        Timber.w("DocxLayout WebView render process gone (didCrash=%s)", detail.didCrash())
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            runCatching {
                view.stopLoading()
                view.removeJavascriptInterface("YomuLayout")
                view.destroy()
            }
            onRendererGone()
        }
        return true
    }

    private fun notFound() = WebResourceResponse("text/plain", "UTF-8", 404, "Not found", emptyMap(), java.io.ByteArrayInputStream(ByteArray(0)))

    private fun mime(path: String): String = when (path.substringAfterLast('.').lowercase()) {
        "css" -> "text/css"
        "js" -> "application/javascript"
        "html" -> "text/html"
        "ttf" -> "font/ttf"
        "woff2" -> "font/woff2"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "webp" -> "image/webp"
        "svg" -> "image/svg+xml"
        "tif", "tiff" -> "image/tiff"
        else -> "application/octet-stream"
    }
}
