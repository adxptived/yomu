package app.yomu.feature.reader.epub

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.yomu.core.ui.components.WebViewLocaleFix
import app.yomu.data.book.EpubPaths
import app.yomu.domain.model.Highlight
import app.yomu.domain.model.HighlightStyle
import app.yomu.domain.model.TextReaderSettings
import app.yomu.domain.model.WordTapGesture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import timber.log.Timber
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLDecoder
import kotlin.coroutines.resume

@Serializable
data class EpubProgress(
    val page: Int = 0,
    val pages: Int = 1,
    val progression: Float = 0f,
    val offset: Int = 0,
    val total: Int = 0,
    /** Chapter these offsets belong to; -1 when the runtime does not say (fixed-layout, old documents). */
    val chapter: Int = -1,
    /** 0-based page of the whole document (whole-book mode), -1 when the runtime does not know it. */
    val bookPage: Int = -1,
    /** Pages of the whole document (whole-book mode), 0 when unknown. */
    val bookPages: Int = 0,
    /** Character offset and length of the whole document, for an exact "time left". */
    val bookOffset: Int = 0,
    val bookTotal: Int = 0,
    /** Viewport fraction of a scrolling whole book. Text offsets remain the persisted locator. */
    val bookScrollProgression: Float? = null,
    val loadNonce: Int = 0,
)

/** Page starts of all chapters after a layout (whole-book mode); index = chapter. */
@Serializable
data class EpubLayout(val pages: Int = 0, val starts: List<Int> = emptyList())

@Serializable
data class EpubSelection(
    val text: String = "",
    /** Chapter the offsets belong to; -1 when the selection is in the single document that was loaded. */
    val chapter: Int = -1,
    val start: Int = 0,
    val end: Int = 0,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
    val sentence: String = "",
)

@Serializable
data class EpubWord(
    val word: String = "",
    val chapter: Int = -1,
    val start: Int = 0,
    val end: Int = 0,
    val tail: String = "",
    val sentence: String = "",
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
)

@Serializable
data class EpubBlock(val i: Int, val start: Int, val end: Int, val text: String, val translated: Boolean = false)

@Serializable
data class EpubSentence(val start: Int, val end: Int, val text: String)

@Serializable
data class EpubSentencePick(
    val mode: String = "",
    val chapter: Int = -1,
    val start: Int = 0,
    val end: Int = 0,
    val text: String = "",
)

@Serializable
private data class TapRect(val id: Long = 0, val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f)

@Serializable
private data class ReadyInfo(val pages: Int = 1, val total: Int = 0, val starts: List<Int> = emptyList(), val loadNonce: Int = 0)

/** Callbacks from the reader runtime. All of them are delivered on the main thread. */
interface EpubListener {
    fun onReady(chapter: Int) {}
    fun onLayout(layout: EpubLayout) {}
    fun onProgress(chapter: Int, progress: EpubProgress) {}
    fun onTap(x: Float, y: Float) {}
    fun onSelection(selection: EpubSelection?) {}
    fun onWord(word: EpubWord) {}
    fun onExternalLink(url: String) {}
    fun onImage(model: Any) {}
    fun onFootnote(html: String) {}
    fun onHighlightTap(id: Long, x: Float, y: Float) {}
    fun onEdgeReached(forward: Boolean) {}
    fun onChapterPull(forward: Boolean?, progress: Float) {}
    fun onChapterPullCommit(forward: Boolean) {}
    fun onSentencePick(pick: EpubSentencePick) {}
    fun onPinchFontScale(ratio: Float) {}
}

/** Where to position the chapter after it is loaded. */
sealed interface EpubTarget {
    data class Offset(val offset: Int) : EpubTarget
    data class Progression(val value: Float) : EpubTarget
    data class Anchor(val id: String) : EpubTarget
}

/** Drives the WebView: loads chapters, applies settings and exposes the runtime API to Kotlin. */
class EpubController(
    private val context: Context,
    val document: TextDocument,
    private val fontsDir: File,
    /** One HTML document for the whole book (see [BookHtml]); null keeps the per-chapter engine. */
    private val wholeBookHtml: File? = null,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile private var forcePerChapter = false

    /** True when every chapter is a section of the loaded document: pages cross chapters without a reload. */
    val wholeBook: Boolean
        get() = !forcePerChapter && wholeBookHtml != null && !settings.verticalText && (settings.paged || settings.longStrip)

    /** True when the whole book is laid out as pages: the bottom slider and the page chip are exact. */
    val pagedBook: Boolean get() = wholeBook && settings.paged && !settings.verticalText && !settings.longStrip
    private val main = Handler(Looper.getMainLooper())
    @Volatile var listener: EpubListener? = null
    var webView: EpubWebView? = null
        private set
    var webViewGeneration by mutableIntStateOf(0)
        private set

    @Volatile private var chapterIo: Int = 0
    var chapter by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(true)
        private set
    var progress by mutableStateOf(EpubProgress())
        private set

    @Volatile var settings: TextReaderSettings = TextReaderSettings()
        private set
    @Volatile var columns = 1
    @Volatile var wordTap = WordTapGesture.DOUBLE_TAP
    @Volatile var accent: Long = 0xFF6750A4
    @Volatile var reduceMotion = false

    /** Multiplier for page-turn animations (1 = the normal duration). */
    @Volatile var animationSpeed = 1f
        private set

    /** Keeps the bottom margin free for the reader's status line (page, clock). */
    @Volatile var footerSpace = false
    @Volatile var prevLabel = "‹"
    @Volatile var nextLabel = "›"
    @Volatile var hasPrevChapter: Boolean? = null
    @Volatile var hasNextChapter: Boolean? = null
    @Volatile private var pendingTarget: EpubTarget? = null
    @Volatile private var pendingWholeBookJump: Pair<Int, EpubTarget>? = null
    @Volatile private var openStartedAtMs: Long = 0L
    @Volatile var openTraceId: Long = 0L
    @Volatile var openTraceStartMs: Long = 0L

    /** The chapter the WebView actually shows: [chapter] may already point at the next one while it loads. */
    private var loadedChapter = 0
    /** Chapters the long-strip document holds inline right now (inclusive), or an empty range before the first report. */
    private var stripFrom = 0
    private var stripTo = 0
    private var highlights: List<Highlight> = emptyList()
    private var savedWords: List<String> = emptyList()
    private var nonce = 0
    /** Path of the document the reader itself loaded; the long strip's own fetched chapters are rendered without the
     *  chapter manifest, which only the live document needs. */
    @Volatile private var mainPath = ""

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    fun attach(view: EpubWebView) {
        // A re-created composition attaches a new view before the old one is released: keep the newest.
        webView?.takeIf { it !== view }?.let { detach(it) }
        webView = view
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false
            setGeolocationEnabled(false)
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            textZoom = 100
            loadWithOverviewMode = false
            useWideViewPort = false
            mediaPlaybackRequiresUserGesture = true
        }
        view.isVerticalScrollBarEnabled = false
        view.isHorizontalScrollBarEnabled = false
        view.overScrollMode = View.OVER_SCROLL_NEVER
        view.setBackgroundColor(if (settings.backgroundImageUri != null) android.graphics.Color.TRANSPARENT else settings.background.toInt())
        view.addJavascriptInterface(Bridge(), "YomuBridge")
        view.webViewClient = Client()
        WebViewLocaleFix.restoreIfReset(view.context)
    }

    /**
     * Releases [view] only if it is still the attached one. A late [onDispose] of an old composition must not
     * destroy a WebView that a newer composition has already attached.
     */
    fun detach(view: EpubWebView) {
        if (webView !== view) return
        webView = null
        view.stopLoading()
        view.removeJavascriptInterface("YomuBridge")
        view.destroy()
    }

    private val pendingEvals = java.util.Collections.synchronizedSet(HashSet<kotlinx.coroutines.CancellableContinuation<String?>>())
    private val footnoteDocCache = android.util.LruCache<Int, Document>(4)
    private data class ChapterTemplateKey(val index: Int, val headerRedundancy: app.yomu.domain.reader.HeaderRedundancy)
    private val chapterTemplateCache = android.util.LruCache<ChapterTemplateKey, String>(4)
    private val inFlightTemplates = java.util.concurrent.ConcurrentHashMap<ChapterTemplateKey, Deferred<String?>>()
    private val prepScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var fontCache: Pair<Long, List<File>> = -1L to emptyList()

    /**
     * Pre-reads, parses and sanitizes chapter [index] in background so [serve] only splices the lightweight
     * per-load CSP/config/CSS head when WebView requests it (running in parallel with WebView inflation or
     * while reading the current chapter).
     */
    fun prewarmChapter(index: Int) {
        if (wholeBook || index !in 0 until document.chapterCount) return
        val mode = settings.removeHeaderRedundancy
        val key = ChapterTemplateKey(index, mode)
        if (chapterTemplateCache.get(key) != null) return
        inFlightTemplates.computeIfAbsent(key) {
            prepScope.async {
                try {
                    val path = document.chapterPath(index)
                    val raw = document.chapterHtml(index)
                    buildChapterTemplate(raw, path, index, mode).also { chapterTemplateCache.put(key, it) }
                } catch (_: Throwable) {
                    null
                } finally {
                    inFlightTemplates.remove(key)
                }
            }
        }
    }

    /** Releases listener, pending JS eval continuations and main-thread callbacks when the owning ViewModel clears. */
    fun close() {
        listener = null
        prepScope.cancel()
        inFlightTemplates.clear()
        chapterTemplateCache.evictAll()
        main.removeCallbacksAndMessages(null)
        val pending = synchronized(pendingEvals) { pendingEvals.toList().also { pendingEvals.clear() } }
        for (cont in pending) {
            if (cont.isActive) runCatching { cont.resume(null) }
        }
        footnoteDocCache.evictAll()
    }

    private fun customFonts(): List<File> {
        val mtime = fontsDir.lastModified()
        val cached = fontCache
        if (mtime != cached.first) {
            val files = fontsDir.listFiles()?.filter { it.isFile }.orEmpty()
            fontCache = mtime to files
            return files
        }
        return cached.second
    }

    fun css(): String = if (document.isFixedLayout(chapterIo)) {
        String.format(java.util.Locale.ROOT, ":root{--yomu-accent:#%06X;--yomu-blend:multiply;}", accent and 0xFFFFFF)
    } else ReaderCss.build(settings, customFonts(), accent)

    private fun config(target: EpubTarget?, index: Int = chapterIo, stripChapters: Boolean = true): String = buildJsonObject {
        val fixed = document.isFixedLayout(index)
        put("fixed", fixed)
        put("paged", fixed || (settings.paged && !settings.verticalText && !settings.longStrip))
        put("strip", !fixed && settings.longStrip)
        put("vertical", !fixed && settings.verticalText)
        put("rtl", settings.rtl || document.rtl)
        put("columns", columns)
        put("marginH", settings.marginHorizontal)
        put("marginV", settings.marginVertical)
        put("footer", footerSpace)
        put("wordTap", wordTap.name)
        put("lang", document.language ?: "")
        put("reduceMotion", reduceMotion)
        put("bionic", settings.bionicReading)
        put("overscrollPull", settings.overscrollChapterPull)
        put("pageAnimation", settings.pageAnimation.name)
        put("animationSpeed", animationSpeed.coerceIn(0.25f, 3f))
        put("chapterButtons", settings.chapterButtons)
        put("chapter", index)
        put("chapterCount", document.chapterCount)
        put("loadNonce", nonce)
        put("hasPrev", index > 0 || (hasPrevChapter == true))
        put("hasNext", index < document.chapterCount - 1 || (hasNextChapter == true))
        put("prevLabel", prevLabel)
        put("nextLabel", nextLabel)
        // Every chapter is already a section of the loaded document: offsets are translated per section and pages are
        // counted over the whole book.
        put("book", wholeBook)
        // The long strip fetches neighbouring chapters itself; it needs to know where they are and which ones can be
        // inlined (fixed-layout and image-only chapters stay pages of their own).
        if (!wholeBook && stripChapters && settings.longStrip && !fixed && !settings.verticalText) {
            put(
                "chapters",
                buildJsonArray {
                    for (i in 0 until document.chapterCount) {
                        add(
                            buildJsonObject {
                                put("path", document.chapterPath(i))
                                put("fixed", document.isFixedLayout(i))
                                put("image", document.isImageChapter(i))
                            },
                        )
                    }
                },
            )
        }
        if (target != null) {
            put(
                "target",
                buildJsonObject {
                    when (target) {
                        is EpubTarget.Offset -> put("offset", target.offset)
                        is EpubTarget.Progression -> put("progression", target.value)
                        is EpubTarget.Anchor -> put("anchor", target.id)
                    }
                },
            )
        }
    }.toString()

    /**
     * A partial or stalled layout may still report offset zero. Retry the original request; if whole-book layout
     * stalled, fall back to per-chapter mode so the current chapter opens immediately.
     */
    fun retryLayout() {
        if (!loading) return
        if (wholeBook) {
            forcePerChapter = true
            Timber.i("EPUB retry: falling back to per-chapter mode (chapter=%d/%d)", chapter, document.chapterCount)
        }
        val jump = pendingWholeBookJump
        pendingWholeBookJump = null
        if (jump != null) {
            open(jump.first, jump.second)
        } else {
            open(chapter, pendingTarget)
        }
    }

    /** Loads [index] and positions it at [target]. */
    fun open(index: Int, target: EpubTarget? = null) {
        val view = webView ?: return
        chapter = index.coerceIn(0, (document.chapterCount - 1).coerceAtLeast(0))
        chapterIo = chapter
        stripFrom = if (wholeBook) 0 else chapter
        stripTo = if (wholeBook) (document.chapterCount - 1).coerceAtLeast(0) else chapter
        pendingTarget = target
        pendingWholeBookJump = null
        loading = true
        nonce++
        openStartedAtMs = android.os.SystemClock.elapsedRealtime()
        view.setBackgroundColor(if (settings.backgroundImageUri != null) android.graphics.Color.TRANSPARENT else settings.background.toInt())
        if (wholeBook) {
            view.loadUrl("https://$HOST/$BOOK_PATH?v=$nonce")
        } else {
            mainPath = document.chapterPath(chapter)
            view.loadUrl("https://$HOST/${encodePath(mainPath)}?v=$nonce")
        }
        WebViewLocaleFix.restoreIfReset(view.context)
    }

    fun updateSettings(value: TextReaderSettings, relayout: Boolean = true) {
        if (value == settings && relayout) return
        // Only switches that alter the DOM structure (wholeBook <-> per-chapter, longStrip section wrapping,
        // or HTML header-redundancy stripping) require reloading the WebView document.
        // Paged <-> scroll and vertical text reflow cleanly in place via yomu.setConfig without a blank reload.
        val domReloadNeeded = value.longStrip != settings.longStrip ||
            value.removeHeaderRedundancy != settings.removeHeaderRedundancy
        val wasWholeBook = wholeBook
        settings = value
        webView?.setBackgroundColor(if (value.backgroundImageUri != null) android.graphics.Color.TRANSPARENT else value.background.toInt())
        if (!relayout) return
        if (wasWholeBook != wholeBook || (domReloadNeeded && !wholeBook)) {
            open(chapter, EpubTarget.Offset(progress.offset))
        } else {
            // Reflow in place without reloading the WebView document.
            js("yomu.setConfig(${config(null)}, ${JsonPrimitive(css())})")
        }
    }

    fun updateWordTap(value: WordTapGesture) {
        if (value == wordTap) return
        wordTap = value
        js("if(yomu.setOption){yomu.setOption('wordTap',${JsonPrimitive(value.name)})}else{yomu.setConfig(${config(null)}, ${JsonPrimitive(css())})}")
    }

    fun refreshConfig() = js("yomu.setConfig(${config(null)}, ${JsonPrimitive(css())})")

    /** Changes the page-turn animation speed and applies it to the open document without a reload. */
    fun updateAnimationSpeed(value: Float) {
        val v = value.coerceIn(0.25f, 3f)
        if (v == animationSpeed) return
        animationSpeed = v
        js("if(yomu.setOption){yomu.setOption('animSpeed',$v)}else{yomu.setConfig(${config(null)}, ${JsonPrimitive(css())})}")
    }

    /** Number of text columns (2 for a landscape spread); reflows the current chapter at the same offset. */
    fun updateColumns(value: Int) {
        val v = value.coerceIn(1, 2)
        if (v == columns) return
        columns = v
        refreshConfig()
    }

    fun next() = js("yomu.next()")
    fun prev() = js("yomu.prev()")

    /** Jump to a 0-based page or viewport step of a whole-book document. */
    fun goToPage(page: Int) = js("yomu.goToPage(${page.coerceAtLeast(0)})")

    /** Whole-book scrolling mode: jump to a 0..1 progression of the whole document. */
    fun goToProgression(value: Float) = js("yomu.goToProgression($value)")

    fun nextChapter() {
        // The whole book and the long strip already hold the neighbouring chapters: moving is a scroll, not a load.
        if (sectioned()) {
            js("yomu.chapterStep(1)")
            return
        }
        if (chapter < document.chapterCount - 1) open(chapter + 1, EpubTarget.Progression(0f))
    }

    fun prevChapter(toEnd: Boolean = false) {
        if (sectioned()) {
            js("yomu.chapterStep(-1)")
            return
        }
        if (chapter > 0) open(chapter - 1, EpubTarget.Progression(if (toEnd) 1f else 0f))
    }

    /** True when the loaded document holds several chapters as sections and can scroll between them. */
    private fun sectioned(): Boolean = !loading && (wholeBook || isStripMode())

    /** True when the chapter on screen is part of the long feed: fixed-layout pages are always loaded one at a time. */
    private fun isStripMode(): Boolean =
        settings.longStrip && !settings.verticalText && !loading && !document.isFixedLayout(chapter)

    fun goTo(index: Int, target: EpubTarget) {
        val clamped = index.coerceIn(0, (document.chapterCount - 1).coerceAtLeast(0))
        // While a whole-book document is still laying out, keep the latest requested chapter and apply it on ready
        // instead of restarting the entire WebView on every tap.
        if (wholeBook && loading) {
            pendingWholeBookJump = clamped to target
            chapter = clamped
            chapterIo = clamped
            pendingTarget = target
            return
        }
        if (sectioned() && clamped in stripFrom..stripTo) {
            val spec = buildJsonObject {
                when (target) {
                    is EpubTarget.Offset -> put("offset", target.offset)
                    is EpubTarget.Progression -> put("progression", target.value)
                    is EpubTarget.Anchor -> put("anchor", target.id)
                }
            }
            val currentNonce = nonce
            main.post {
                val view = webView ?: return@post
                view.evaluateJavascript("(function(){return window.yomu?yomu.goToChapter($clamped,$spec):false})()") { raw ->
                    if (currentNonce != nonce) return@evaluateJavascript
                    if (raw != "true") {
                        // Section was missing from the loaded document: fall back to opening that chapter directly.
                        if (wholeBook) forcePerChapter = true
                        open(clamped, target)
                    }
                }
            }
            return
        }
        if (clamped == chapter && !loading) {
            when (target) {
                is EpubTarget.Offset -> js("yomu.goToOffset(${target.offset})")
                is EpubTarget.Progression -> js("yomu.goToProgression(${target.value})")
                is EpubTarget.Anchor -> js("yomu.goToAnchor(${JsonPrimitive(target.id)})")
            }
        } else {
            open(clamped, target)
        }
    }

    /** Navigates to an href relative to the current chapter (TOC entries and internal links). */
    fun goToHref(href: String, base: String = document.chapterPath(chapter)) {
        val path = EpubPaths.resolve(base, href)
        val anchor = href.substringAfter('#', "").takeIf { it.isNotEmpty() }?.let(::decodePath)
        val index = document.chapterIndexOf(path)
        if (index >= 0) goTo(index, anchor?.let { EpubTarget.Anchor(it) } ?: EpubTarget.Progression(0f))
    }

    fun setHighlights(list: List<Highlight>) {
        highlights = list
        pushHighlights()
    }

    private fun pushHighlights() {
        // A document that holds several chapters (whole book or long strip) gets every highlight, the runtime maps
        // each to its section. One chapter at a time otherwise, as before.
        val strip = settings.longStrip || wholeBook
        val arr = buildJsonArray {
            highlights.filter { it.locator.offset != null && (strip || it.locator.chapter == chapter) }.forEach { h ->
                add(
                    buildJsonObject {
                        put("id", h.id)
                        put("chapter", h.locator.chapter)
                        put("start", h.locator.offset ?: 0)
                        put("end", h.locator.endOffset ?: ((h.locator.offset ?: 0) + h.text.length))
                        put("color", h.color.cssHex)
                        put(
                            "style",
                            when (h.style) {
                                HighlightStyle.HIGHLIGHT -> "highlight"
                                HighlightStyle.UNDERLINE -> "underline"
                                HighlightStyle.STRIKETHROUGH -> "strike"
                            },
                        )
                        put("note", !h.note.isNullOrBlank())
                    },
                )
            }
        }
        js("yomu.setHighlights($arr)")
    }

    fun setSavedWords(words: List<String>) {
        savedWords = words
        pushWords()
    }

    private fun pushWords() {
        val list = if (settings.highlightSavedWords) savedWords else emptyList()
        js("yomu.setSavedWords(${JsonArray(list.map { JsonPrimitive(it) })})")
    }

    fun mark(kind: String, start: Int?, end: Int?, scroll: Boolean = true) =
        if (start == null) js("yomu.mark('$kind', null)") else js("yomu.mark('$kind', $start, ${end ?: start}, $scroll)")

    fun clearSelection() = js("yomu.clearSelection()")
    fun select(start: Int, end: Int) = js("yomu.select($start, $end)")
    fun expand(paragraph: Boolean) = js("yomu.expand('${if (paragraph) "paragraph" else "sentence"}')")
    fun insertTranslation(index: Int, text: String) = js("yomu.insertTranslation($index, ${JsonPrimitive(text)})")
    fun commitTranslations() = js("yomu.commitTranslations()")
    fun removeTranslations() = js("yomu.removeTranslations()")
    fun scrollStep(px: Int) = js("yomu.scrollStep($px)")
    fun setPickMode(mode: String) = js("yomu.setPickMode(${JsonPrimitive(mode)})")
    fun setAutoScroll(pxPerSec: Float) = js("yomu.setAutoScroll($pxPerSec)")

    suspend fun blocks(from: Int? = null): List<EpubBlock> =
        eval("yomu.blocks(${from ?: "null"})")?.let { runCatching { json.decodeFromString<List<EpubBlock>>(it) }.getOrNull() }.orEmpty()

    suspend fun sentences(from: Int): List<EpubSentence> =
        eval("yomu.sentences($from)")?.let { runCatching { json.decodeFromString<List<EpubSentence>>(it) }.getOrNull() }.orEmpty()

    suspend fun visibleText(): String = eval("yomu.visibleText()").orEmpty()

    suspend fun scrollBookmarkFractions(locators: List<app.yomu.domain.model.Locator>): List<Float> {
        if (locators.isEmpty()) return emptyList()
        val positions = buildJsonArray {
            for (locator in locators) add(buildJsonObject {
                put("chapter", locator.chapter)
                locator.offset?.let { put("offset", it) }
                put("progression", locator.progression)
            })
        }
        return eval("yomu.scrollBookmarkFractions($positions)")
            ?.let { runCatching { json.decodeFromString<List<Float>>(it) }.getOrNull() }.orEmpty()
    }

    suspend fun text(start: Int, end: Int): String = eval("yomu.text($start, $end)").orEmpty()

    private fun js(code: String) {
        main.post { webView?.evaluateJavascript("if(window.yomu){$code}", null) }
    }

    /** Evaluates an expression returning a string and decodes the JSON string literal produced by the WebView. */
    private suspend fun eval(expr: String): String? = suspendCancellableCoroutine { cont ->
        pendingEvals.add(cont)
        cont.invokeOnCancellation { pendingEvals.remove(cont) }
        val posted = main.post {
            if (!cont.isActive) {
                pendingEvals.remove(cont)
                return@post
            }
            val view = webView
            if (view == null) {
                if (pendingEvals.remove(cont) && cont.isActive) cont.resume(null)
                return@post
            }
            view.evaluateJavascript("(function(){try{return window.yomu?$expr:null}catch(e){return null}})()") { raw ->
                if (!pendingEvals.remove(cont) || !cont.isActive) return@evaluateJavascript
                val value = runCatching {
                    if (raw == null || raw == "null") null else json.decodeFromString<String>(raw)
                }.getOrNull()
                if (cont.isActive) runCatching { cont.resume(value) }
            }
        }
        if (!posted) {
            if (pendingEvals.remove(cont) && cont.isActive) cont.resume(null)
        }
    }

    // ------------------------------------------------------------------ serving
    private fun encodePath(path: String): String = path.split('/').joinToString("/") { android.net.Uri.encode(it) }

    private fun buildChapterTemplate(
        raw: String,
        path: String,
        index: Int,
        headerRedundancy: app.yomu.domain.reader.HeaderRedundancy,
    ): String {
        val doc: Document = Jsoup.parse(raw, "https://$HOST/$path")
        doc.outputSettings().prettyPrint(false).syntax(Document.OutputSettings.Syntax.html)
        sanitizeChapter(doc)
        val html = doc.selectFirst("html")
        if (html != null && html.attr("lang").isBlank() && html.attr("xml:lang").isBlank()) document.language?.let { html.attr("lang", it) }
        val head = doc.head()
        if (index >= 0 && !document.appliesHeaderCleaning && headerRedundancy != app.yomu.domain.reader.HeaderRedundancy.OFF) {
            ChapterHtmlHeaderCleaner.clean(doc, document.chapterNumber(index), document.chapterTitle(index), headerRedundancy)
        }
        val fixed = index >= 0 && document.isFixedLayout(index)
        val viewport = head.select("meta[name]").firstOrNull { it.attr("name").equals("viewport", true) }?.attr("content").orEmpty()
        if (fixed) html?.attr("data-yomu-fixed", "true")
        head.select("meta[name]").filter { it.attr("name").equals("viewport", true) }.forEach { it.remove() }
        if (fixed) head.appendElement("meta").attr("name", "yomu-fixed-viewport").attr("content", viewport)
        head.prependChild(org.jsoup.nodes.Comment(HEAD_START_COMMENT))
        head.appendChild(org.jsoup.nodes.Comment(HEAD_END_COMMENT))
        return "<!DOCTYPE html>" + doc.outerHtml()
    }

    private fun renderFromTemplate(template: String, path: String, index: Int): String {
        // Only the reader's own script (with this document's nonce), its styles and the book's own resources may load;
        // everything else in the document is blocked by the policy as well as by serve().
        val nonce = java.util.UUID.randomUUID().toString().replace("-", "")
        val headStart = "<meta http-equiv=\"Content-Security-Policy\" content=\"${CSP.replace(NONCE, nonce)}\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, minimum-scale=1, maximum-scale=5, user-scalable=yes\">"
        val headEnd = buildString {
            append("<link rel=\"stylesheet\" href=\"/__yomu/reader.css\">")
            append("<style id=\"yomu-user\">").append(css()).append("</style>")
            append("<script nonce=\"").append(nonce).append("\">window.__yomuConfig=")
                .append(config(pendingTarget, index, stripChapters = path == mainPath)).append(";</script>")
            append("<script src=\"/__yomu/reader.js\"></script>")
        }
        val startIdx = template.indexOf(HEAD_START_MARKER)
        val endIdx = template.indexOf(HEAD_END_MARKER)
        if (startIdx < 0 || endIdx < 0 || endIdx < startIdx) return template
        return buildString(template.length + headStart.length + headEnd.length) {
            append(template, 0, startIdx)
            append(headStart)
            append(template, startIdx + HEAD_START_MARKER.length, endIdx)
            append(headEnd)
            append(template, endIdx + HEAD_END_MARKER.length, template.length)
        }
    }

    private fun renderChapter(index: Int, path: String): String {
        val mode = settings.removeHeaderRedundancy
        val key = ChapterTemplateKey(index, mode)
        val cached = chapterTemplateCache.get(key)
        val template = cached ?: inFlightTemplates[key]?.let { deferred ->
            runCatching { runBlocking { deferred.await() } }.getOrNull()
        } ?: run {
            val raw = runBlocking(Dispatchers.IO) { document.chapterHtml(index) }
            buildChapterTemplate(raw, path, index, mode).also { chapterTemplateCache.put(key, it) }
        }
        return renderFromTemplate(template, path, index)
    }

    private fun assetBytes(name: String): ByteArray =
        assetCache.computeIfAbsent(name) {
            context.assets.open("yomu/$it").use { stream -> stream.readBytes() }
        }

    /** Streams the cached whole-book HTML file while replacing [BookHtml.MARKER] on the fly (no triple heap copy). */
    private fun openBookStream(): java.io.InputStream {
        val file = wholeBookHtml ?: return ByteArrayInputStream(ByteArray(0))
        val nonce = java.util.UUID.randomUUID().toString().replace("-", "")
        val head = buildString {
            append("<meta http-equiv=\"Content-Security-Policy\" content=\"").append(CSP.replace(NONCE, nonce)).append("\">")
            append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, minimum-scale=1, maximum-scale=5, user-scalable=yes\">")
            append("<link rel=\"stylesheet\" href=\"/__yomu/reader.css\">")
            append("<style id=\"yomu-user\">").append(css()).append("</style>")
            append("<script nonce=\"").append(nonce).append("\">window.__yomuConfig=")
                .append(config(pendingTarget, chapter, stripChapters = false)).append(";</script>")
            append("<script nonce=\"").append(nonce).append("\" src=\"/__yomu/reader.js\"></script>")
        }
        val marker = BookHtml.MARKER.toByteArray(Charsets.UTF_8)
        val replacement = head.toByteArray(Charsets.UTF_8)
        return ReplacingInputStream(file.inputStream().buffered(), marker, replacement)
    }

    /** Single-pass streaming replacement of the first occurrence of [marker] without any fixed header-size limit. */
    private class ReplacingInputStream(
        private val source: java.io.InputStream,
        private val marker: ByteArray,
        private val replacement: ByteArray,
    ) : java.io.InputStream() {
        private var replaced = false
        private val lookahead = ByteArray(marker.size)
        private var laStart = 0
        private var laCount = 0
        private var repPos = 0
        private var emittingRep = false
        private var eof = false

        override fun read(): Int {
            val single = ByteArray(1)
            val n = read(single, 0, 1)
            return if (n <= 0) -1 else single[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            var written = 0
            while (written < len) {
                if (emittingRep) {
                    val copy = minOf(len - written, replacement.size - repPos)
                    System.arraycopy(replacement, repPos, b, off + written, copy)
                    repPos += copy
                    written += copy
                    if (repPos >= replacement.size) {
                        emittingRep = false
                        replaced = true
                    }
                    continue
                }
                if (replaced) {
                    val n = source.read(b, off + written, len - written)
                    if (n == -1) return if (written == 0) -1 else written
                    written += n
                    continue
                }
                // Fill lookahead up to marker.size
                while (!eof && laCount < marker.size) {
                    val next = source.read()
                    if (next == -1) {
                        eof = true
                    } else {
                        lookahead[(laStart + laCount) % marker.size] = next.toByte()
                        laCount++
                    }
                }
                if (laCount == marker.size && matchesMarker()) {
                    laStart = 0
                    laCount = 0
                    repPos = 0
                    emittingRep = true
                    continue
                }
                if (laCount > 0) {
                    b[off + written] = lookahead[laStart]
                    laStart = (laStart + 1) % marker.size
                    laCount--
                    written++
                } else {
                    return if (written == 0) -1 else written
                }
            }
            return written
        }

        private fun matchesMarker(): Boolean {
            for (i in marker.indices) {
                if (lookahead[(laStart + i) % marker.size] != marker[i]) return false
            }
            return true
        }

        override fun close() {
            source.close()
        }
    }

    private fun mime(path: String): String = when (path.substringAfterLast('.').lowercase()) {
        "css" -> "text/css"
        "js" -> "application/javascript"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "avif" -> "image/avif"
        "svg" -> "image/svg+xml"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "xhtml", "html", "htm" -> "text/html"
        "mp3" -> "audio/mpeg"
        "mp4" -> "video/mp4"
        else -> "application/octet-stream"
    }

    private fun decodePath(raw: String): String =
        runCatching { URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8") }.getOrDefault(raw)

    private fun serve(request: WebResourceRequest): WebResourceResponse? {
        val url = request.url
        // A book may only reach its own packaged resources. External images, trackers and scripts of the document are
        // answered here instead of being handed to the network.
        if (url.host != HOST) return blocked(url.scheme)
        val path = decodePath(url.encodedPath.orEmpty().removePrefix("/"))
        return try {
            when {
                path == BOOK_PATH && wholeBookHtml != null -> {
                    WebResourceResponse("text/html", "UTF-8", openBookStream())
                }
                path.startsWith("__yomu/") -> {
                    val name = path.removePrefix("__yomu/")
                    WebResourceResponse(mime(name), "UTF-8", ByteArrayInputStream(assetBytes(name)))
                }
                path.startsWith("__fonts/") -> {
                    val f = File(fontsDir, path.removePrefix("__fonts/").substringAfterLast('/'))
                    if (f.exists()) WebResourceResponse(mime(f.name), null, f.inputStream()) else notFound()
                }
                document.chapterIndexOf(path) >= 0 && (request.isForMainFrame || !document.isImageChapter(document.chapterIndexOf(path))) -> {
                    val index = document.chapterIndexOf(path)
                    WebResourceResponse("text/html", "UTF-8", ByteArrayInputStream(renderChapter(index, path).toByteArray()))
                }
                else -> document.openResource(path)?.let { WebResourceResponse(mime(path), null, it) } ?: notFound()
            }
        } catch (e: Throwable) {
            // Also errors (a huge or deeply nested chapter): WebView threads must not take the app down.
            Timber.w(e, "Cannot serve $path")
            notFound()
        }
    }

    private fun notFound() = WebResourceResponse("text/plain", "UTF-8", 404, "Not found", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    /** Answers http(s) requests that leave the book with an empty 403 instead of letting the WebView fetch them. */
    private fun blocked(scheme: String?): WebResourceResponse? =
        if (scheme == "http" || scheme == "https") {
            WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        } else {
            null
        }

    private inner class Client : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? = serve(request)

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url
            if (url.host == HOST) {
                val path = decodePath(url.encodedPath.orEmpty().removePrefix("/"))
                val index = document.chapterIndexOf(path)
                val fragment = url.encodedFragment?.let { decodePath(it) } ?: url.fragment
                if (index >= 0) goTo(index, fragment?.let { EpubTarget.Anchor(it) } ?: EpubTarget.Progression(0f))
                return true
            }
            listener?.onExternalLink(url.toString())
            return true
        }

        override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
            Timber.w("EpubWebView render process gone (didCrash=%s)", detail.didCrash())
            main.post {
                if (webView === view) {
                    webView = null
                    loading = true
                    runCatching {
                        view.stopLoading()
                        view.removeJavascriptInterface("YomuBridge")
                        view.destroy()
                    }
                    webViewGeneration++
                }
            }
            return true
        }
    }

    private inner class Bridge {
        /** Runs a callback of reader.js on the main thread; a failing callback is logged instead of closing the app. */
        private fun ui(block: () -> Unit) = main.post { runCatching(block).onFailure { Timber.e(it, "Reader callback failed") } }

        @JavascriptInterface
        fun onReady(data: String) = ui {
            val info = runCatching { json.decodeFromString<ReadyInfo>(data) }.getOrNull()
            if (info != null && info.loadNonce != 0 && info.loadNonce != nonce) return@ui
            val now = android.os.SystemClock.elapsedRealtime()
            val elapsedMs = if (openStartedAtMs > 0L) now - openStartedAtMs else -1L
            val totalMs = if (openTraceStartMs > 0L) now - openTraceStartMs else -1L
            Timber.d(
                "EPUB ready[%d]: attempt=%d wholeBook=%s chapter=%d/%d pages=%d openToReadyMs=%d totalMs=%d",
                openTraceId, nonce, wholeBook, chapter, document.chapterCount, info?.pages ?: 0, elapsedMs, totalMs,
            )
            loadedChapter = chapter
            loading = false
            pushHighlights()
            pushWords()
            // The whole book has no chapters to load: the layout (page count and chapter starts) is final right here.
            if (wholeBook && info != null && info.starts.isNotEmpty()) listener?.onLayout(EpubLayout(info.pages, info.starts))
            listener?.onReady(chapter)
            // Prewarm adjacent chapters in per-chapter mode so turning chapters avoids ZIP/Jsoup/sanitize latency.
            if (!wholeBook) {
                prewarmChapter(chapter + 1)
                prewarmChapter(chapter - 1)
            }
            val jump = pendingWholeBookJump
            if (jump != null) {
                pendingWholeBookJump = null
                goTo(jump.first, jump.second)
            }
        }

        /** Page starts after a reflow (font, margins, columns, screen): the page chip and the chapter ticks. */
        @JavascriptInterface
        fun onLayout(data: String) = ui {
            if (!wholeBook) return@ui
            runCatching { json.decodeFromString<EpubLayout>(data) }.getOrNull()?.let { listener?.onLayout(it) }
        }

        @JavascriptInterface
        fun onProgress(data: String) = ui {
            runCatching { json.decodeFromString<EpubProgress>(data) }.getOrNull()?.let {
                if (it.loadNonce != 0 && it.loadNonce != nonce) return@let
                // While a new chapter loads, the document being replaced still reports its own position: that must not
                // pull the app back to the chapter it is leaving.
                if (loading && it.chapter >= 0 && it.chapter != chapter) return@let
                progress = it
                // A document that holds several chapters reports the one the reader is looking at; the page follows it,
                // so the title, the contents and "chapter N of M" stay true while crossing a chapter boundary.
                if ((settings.longStrip || wholeBook) && it.chapter >= 0) {
                    if (it.chapter != chapter) {
                        chapter = it.chapter
                        chapterIo = it.chapter
                    }
                    listener?.onProgress(it.chapter, it)
                } else {
                    // A late report of the previous chapter must not be saved with the number of the new one.
                    // When loadNonce matches the current load, this report is guaranteed to belong to `chapter`
                    // even when reader.js emits onProgress right before onReady updates loadedChapter.
                    val reportedChapter = if (it.loadNonce != 0 && it.loadNonce == nonce) {
                        loadedChapter = chapter
                        chapter
                    } else {
                        loadedChapter
                    }
                    listener?.onProgress(reportedChapter, it)
                }
            }
        }

        @JavascriptInterface
        fun onStripRange(from: Int, to: Int) = ui {
            if (!settings.longStrip && !wholeBook) return@ui
            val changed = from != stripFrom || to != stripTo
            stripFrom = from.coerceAtLeast(0)
            stripTo = to.coerceAtLeast(from)
            // The inserted chapters can bring highlights that were sent before those sections existed.
            if (changed) pushHighlights()
        }

        @JavascriptInterface
        fun onTap(x: Float, y: Float) = ui { listener?.onTap(x, y) }

        @JavascriptInterface
        fun onSelection(data: String) = ui { listener?.onSelection(runCatching { json.decodeFromString<EpubSelection>(data) }.getOrNull()) }

        @JavascriptInterface
        fun onSelectionCleared() = ui { listener?.onSelection(null) }

        @JavascriptInterface
        fun onWord(data: String) = ui { runCatching { json.decodeFromString<EpubWord>(data) }.getOrNull()?.let { listener?.onWord(it) } }

        @JavascriptInterface
        fun onLink(url: String) = ui {
            val uri = android.net.Uri.parse(url)
            if (uri.host == HOST) {
                val path = decodePath(uri.encodedPath.orEmpty().removePrefix("/"))
                val index = document.chapterIndexOf(path)
                val anchor = (uri.encodedFragment?.let(::decodePath) ?: uri.fragment)?.let { EpubTarget.Anchor(it) }
                when {
                    index >= 0 -> goTo(index, anchor ?: EpubTarget.Progression(0f))
                    // A fragment of the whole-book document: an anchor of the chapter on screen.
                    wholeBook && anchor != null -> goTo(chapter, anchor)
                }
            } else {
                listener?.onExternalLink(url)
            }
        }

        @JavascriptInterface
        fun onImage(src: String) = ui {
            val uri = android.net.Uri.parse(src)
            val model: Any = if (uri.host == HOST) {
                val path = decodePath(uri.encodedPath.orEmpty().removePrefix("/"))
                document.resource(path) ?: return@ui
            } else {
                src
            }
            listener?.onImage(model)
        }

        @JavascriptInterface
        fun onFootnote(html: String) = ui { listener?.onFootnote(html) }

        @JavascriptInterface
        fun footnote(href: String): String = runCatching { footnoteHtml(href) }.onFailure { Timber.w(it, "Footnote $href") }.getOrDefault("")

        private fun footnoteHtml(href: String): String {
            val currentChapter = chapterIo
            val path = EpubPaths.resolve(document.chapterPath(currentChapter), href)
            val id = decodePath(href.substringAfter('#', ""))
            val index = document.chapterIndexOf(path)
            if (index < 0 || id.isEmpty()) return ""
            val doc = footnoteDocCache.get(index) ?: run {
                val raw = runBlocking(Dispatchers.IO) { document.chapterHtml(index) }
                Jsoup.parse(raw).also { footnoteDocCache.put(index, it) }
            }
            val el = doc.getElementById(id) ?: return ""
            val holder = if (el.tagName() == "a") el.closest("li,p,aside,div,dd") ?: el.parent() ?: el else el
            return stripFootnoteBacklinks(holder.clone())
        }

        private fun stripFootnoteBacklinks(el: org.jsoup.nodes.Element): String {
            el.select("a[href]").forEach { link ->
                val text = link.text().trim().lowercase()
                val role = (link.attr("epub:type") + " " + link.attr("role")).lowercase()
                if (
                    role.contains("backlink") ||
                    text in setOf("↩", "↩︎", "↑", "⤴", "back", "[back]", "return", "назад", "[назад]") ||
                    text.startsWith("↩")
                ) {
                    link.remove()
                }
            }
            return el.html().trim()
        }

        @JavascriptInterface
        fun onEdge(direction: String) = ui { listener?.onEdgeReached(direction == "next") }

        @JavascriptInterface
        fun onPull(direction: String, progress: Float) = ui {
            val forward = when (direction) {
                "next" -> true
                "prev" -> false
                else -> null
            }
            listener?.onChapterPull(forward, progress.coerceIn(0f, 1f))
        }

        @JavascriptInterface
        fun onPullCommit(direction: String) = ui {
            if (direction == "next" || direction == "prev") {
                listener?.onChapterPullCommit(direction == "next")
            }
        }

        @JavascriptInterface
        fun onSentencePick(payload: String) = ui {
            runCatching { json.decodeFromString<EpubSentencePick>(payload) }
                .getOrNull()
                ?.let { listener?.onSentencePick(it) }
        }

        @JavascriptInterface
        fun onPinchFontScale(ratio: Float) = ui {
            if (ratio.isFinite() && ratio > 0f) listener?.onPinchFontScale(ratio)
        }

        /** A strip neighbour that cannot be inlined (fixed layout, image-only): open it as its own page. */
        @JavascriptInterface
        fun onChapterEdge(next: Boolean) = ui {
            // The whole book already holds every chapter: it is a scroll, never a page load.
            if (wholeBook) {
                val target = chapter + if (next) 1 else -1
                if (target in 0 until document.chapterCount) goTo(target, EpubTarget.Progression(0f))
                return@ui
            }
            val target = chapter + if (next) 1 else -1
            if (target in 0 until document.chapterCount) open(target, EpubTarget.Progression(if (next) 0f else 1f))
        }

        @JavascriptInterface
        fun onHighlightTap(data: String) = ui {
            runCatching { json.decodeFromString<TapRect>(data) }.getOrNull()?.let { listener?.onHighlightTap(it.id, it.left, it.top) }
        }

        @JavascriptInterface
        fun log(message: String) = Timber.d("reader.js: $message")
    }

    companion object {
        const val HOST = "book.yomu"

        /** URL of the cached whole-book document, served from [BookHtml]'s file. */
        const val BOOK_PATH = "__book/book.html"
        private const val NONCE = "__yomu_nonce__"
        private val MARKER_TOKEN = java.util.UUID.randomUUID().toString().replace("-", "")
        private val HEAD_START_COMMENT = "__YOMU_HS_${MARKER_TOKEN}__"
        private val HEAD_END_COMMENT = "__YOMU_HE_${MARKER_TOKEN}__"
        private val HEAD_START_MARKER = "<!--$HEAD_START_COMMENT-->"
        private val HEAD_END_MARKER = "<!--$HEAD_END_COMMENT-->"
        private val assetCache = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()

        /** Content policy of a rendered chapter: own packaged resources only, plus this document's config script. */
        private const val CSP = "default-src 'none'; img-src 'self' data: blob:; style-src 'self' 'unsafe-inline'; " +
            "font-src 'self' data:; media-src 'self'; connect-src 'self'; script-src 'self' 'nonce-$NONCE'; " +
            "frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'"
    }
}

/**
 * Removes everything in a chapter that can run code or reach the network on its own: scripts, nested documents,
 * plugins, forms, inline event handlers and `javascript:` addresses. The book's own text, images and links stay.
 * Removing `<script>` alone is not enough: `<img onerror=…>` and `<iframe>` run code too.
 */
internal fun sanitizeChapter(doc: Document) {
    doc.select(
        "script, iframe, frame, frameset, object, embed, applet, base, form, " +
            "link[rel=import], link[rel=preload], link[rel=prefetch], link[rel=dns-prefetch], link[rel=manifest], " +
            "meta[http-equiv=refresh]",
    ).remove()
    for (el in doc.allElements) {
        // Collect first: removing an attribute while iterating the set is not safe. Most elements have nothing to
        // remove, so no list is allocated for them.
        var remove: MutableList<String>? = null
        for (attr in el.attributes()) {
            val key = attr.key.lowercase()
            val value = attr.value.trim().lowercase()
            if (key.startsWith("on") || key == "srcdoc" || key == "formaction" ||
                value.startsWith("javascript:") || value.startsWith("vbscript:") || value.startsWith("data:text/html")
            ) {
                (remove ?: ArrayList<String>(2).also { remove = it }).add(attr.key)
            }
        }
        remove?.forEach { el.removeAttr(it) }
    }
}

/** WebView that keeps the text selection but hides the system floating toolbar (Yomu shows its own). */
class EpubWebView(context: Context) : WebView(context) {
    init {
        WebViewLocaleFix.restoreIfReset(context)
    }

    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? =
        super.startActionMode(SilentCallback(callback), type)

    override fun startActionMode(callback: ActionMode.Callback?): ActionMode? = super.startActionMode(SilentCallback(callback))

    private class SilentCallback(private val wrapped: ActionMode.Callback?) : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            val r = wrapped?.onCreateActionMode(mode, menu) ?: true
            menu.clear()
            return r
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            val r = wrapped?.onPrepareActionMode(mode, menu) ?: true
            menu.clear()
            return r
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean = false
        override fun onDestroyActionMode(mode: ActionMode) {
            wrapped?.onDestroyActionMode(mode)
        }

        override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
            (wrapped as? ActionMode.Callback2)?.onGetContentRect(mode, view, outRect) ?: super.onGetContentRect(mode, view, outRect)
        }
    }
}
