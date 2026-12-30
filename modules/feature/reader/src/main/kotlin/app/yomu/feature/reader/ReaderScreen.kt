package app.yomu.feature.reader

import app.yomu.core.ui.components.AnimatedCountLabel
import app.yomu.core.ui.components.AnimatedCounter
import app.yomu.core.ui.components.AutoScrollIcon
import app.yomu.core.ui.components.LockLatchIcon
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.SearchLensNudgeIcon
import app.yomu.core.ui.components.actionIconPress
import app.yomu.core.ui.components.rememberActionMotion
import app.yomu.core.ui.components.BookmarkAnimatedIcon
import app.yomu.core.ui.components.MotionContent
import app.yomu.core.ui.components.SettingsGearSpinIcon
import app.yomu.core.ui.components.TocSpreadIcon
import app.yomu.core.ui.components.SearchTransition
import app.yomu.core.ui.components.searchRevealContent
import app.yomu.core.ui.components.CancelableSearchField
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.text.font.FontWeight
import app.yomu.core.ui.components.ChipItem
import app.yomu.core.ui.components.FilterChipsRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.ViewAgenda
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.YomuProgressBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.AppError
import app.yomu.core.common.DictionaryLauncher
import app.yomu.core.common.Share
import app.yomu.core.common.UiState
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.ExpressiveSlider
import app.yomu.core.ui.components.FloatingNavBarDefaults
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.PopIcon
import app.yomu.core.ui.components.TopBarHeight
import app.yomu.core.ui.components.topBarRow
import app.yomu.core.ui.components.KeyBus
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.LocalSettingsStyle
import app.yomu.core.ui.components.OneTimeHint
import app.yomu.core.ui.components.PreferenceHeader
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.core.ui.components.PulseClickable
import app.yomu.core.ui.components.LiquidActionDock
import app.yomu.core.ui.components.QuickActionMenu
import app.yomu.core.ui.components.QuickMenuItem
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialState
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonBox
import app.yomu.core.ui.components.SkeletonGroup
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.LocalDimTopBars
import app.yomu.core.ui.components.LocalGlassBacking
import app.yomu.core.ui.components.glassBarControl
import app.yomu.core.ui.theme.isDarkScheme
import app.yomu.core.ui.components.copyText
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassPanelPull
import app.yomu.core.ui.components.glassFinishedPress
import app.yomu.core.ui.components.glassSelection
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.LocalThemeConfig
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.domain.model.BookFormat
import app.yomu.domain.model.CustomAction
import app.yomu.domain.model.HighlightColor
import app.yomu.domain.model.HighlightStyle
import app.yomu.domain.model.Locator
import app.yomu.domain.model.MangaDirection
import app.yomu.domain.model.PageAction
import app.yomu.domain.model.QuickActions
import app.yomu.domain.model.QuickMenuStyle
import app.yomu.domain.model.ReaderBarAction
import app.yomu.domain.model.ReaderBarActions
import app.yomu.domain.model.SelectionAction
import app.yomu.domain.model.TapZoneLayout
import app.yomu.domain.model.WebSearchEngine
import app.yomu.feature.annotations.NoteDialog
import app.yomu.feature.annotations.QuoteImage
import app.yomu.feature.annotations.SelectionMenu
import app.yomu.feature.annotations.icon
import app.yomu.feature.annotations.label
import app.yomu.feature.annotations.shortLabel
import app.yomu.feature.dictionary.LookupRequest
import app.yomu.feature.dictionary.WordLookupViewModel
import app.yomu.feature.dictionary.WordPopup
import app.yomu.feature.reader.epub.EpubReaderView
import app.yomu.feature.reader.manga.MangaReaderView
import app.yomu.feature.reader.pdf.PdfReaderView
import app.yomu.feature.translator.CloudTranslationConsentDialog
import app.yomu.feature.translator.TranslationSheet
import app.yomu.feature.translator.TranslationViewModel
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel

internal enum class ReaderSheet { NONE, TOC, SEARCH, SETTINGS, TTS, PAGES, JUMPS, MORE }

/**
 * The reader: hosts one of the three engines and the shared chrome (top/bottom bars that auto-hide),
 * selection toolbar, dictionary popup, translation sheet, TOC / search / TTS / settings sheets.
 */
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onBack: () -> Unit,
    onOpenAnnotations: (Long) -> Unit,
    onOpenDictionary: (String) -> Unit,
    onOpenPacks: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenEditor: ((Long) -> Unit)? = null,
    onOpenPageLayout: ((Long) -> Unit)? = null,
    onOpenLinked: ((Long) -> Unit)? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val incognito = LocalIncognito.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val density = LocalDensity.current.density
    SideEffect { viewModel.density = density }

    val content by viewModel.content.collectAsStateWithLifecycle()
    val title by viewModel.title.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val toc by viewModel.toc.collectAsStateWithLifecycle()
    val position by viewModel.position.collectAsStateWithLifecycle()
    val chrome by viewModel.chromeVisible.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val wordTap by viewModel.wordTap.collectAsStateWithLifecycle()
    val footnote by viewModel.footnote.collectAsStateWithLifecycle()
    val image by viewModel.image.collectAsStateWithLifecycle()
    val translateText by viewModel.translateText.collectAsStateWithLifecycle()
    val passwordNeeded by viewModel.passwordNeeded.collectAsStateWithLifecycle()
    val common by viewModel.common.collectAsStateWithLifecycle()
    val textSettings by viewModel.textSettings.collectAsStateWithLifecycle()
    val readerText by viewModel.effectiveText.collectAsStateWithLifecycle()
    val imageCanvas by viewModel.imageCanvas.collectAsStateWithLifecycle()
    val mangaSettings by viewModel.mangaSettings.collectAsStateWithLifecycle()
    val verticalChapterNavigator by viewModel.verticalChapterNavigator.collectAsStateWithLifecycle()
    val pdfSettings by viewModel.pdfSettings.collectAsStateWithLifecycle()
    val perBook by viewModel.perBook.collectAsStateWithLifecycle()
    val retainHonorifics by viewModel.retainHonorifics.collectAsStateWithLifecycle()
    val pendingConsent by viewModel.pendingConsent.collectAsStateWithLifecycle()
    val chapterPull by viewModel.chapterPull.collectAsStateWithLifecycle()
    val wordTapSetting by viewModel.wordTapSetting.collectAsStateWithLifecycle()
    val actions by viewModel.selectionActions.collectAsStateWithLifecycle()
    val selectionCustomActions by viewModel.customActions.collectAsStateWithLifecycle()
    val highlights by viewModel.highlights.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val barConfig by viewModel.barActions.collectAsStateWithLifecycle()
    val navLabels by viewModel.settings.navLabels.flow.collectAsStateWithLifecycle(false)
    val barActions = remember(barConfig) { ReaderBarActions.visible(barConfig) }
    val bookmarkedHere = remember(bookmarks, position) { viewModel.bookmarkHere() != null }
    val hasPrev by viewModel.hasPrevChapter.collectAsStateWithLifecycle()
    val hasNext by viewModel.hasNextChapter.collectAsStateWithLifecycle()
    val ttsActive by viewModel.ttsActive.collectAsStateWithLifecycle()
    val ttsPlaying by viewModel.tts.playing.collectAsStateWithLifecycle()
    val ttsProgress by viewModel.ttsProgress.collectAsStateWithLifecycle()
    val autoScroll by viewModel.autoScroll.collectAsStateWithLifecycle()
    val pickMode by viewModel.pickMode.collectAsStateWithLifecycle()
    val peekMode by viewModel.peekMode.collectAsStateWithLifecycle()
    val pendingChapterJump by viewModel.pendingChapterJump.collectAsStateWithLifecycle()
    val eyeReminderDue by viewModel.eyeReminderDue.collectAsStateWithLifecycle()

    LaunchedEffect(common.eyeReminderMinutes) {
        if (common.eyeReminderMinutes <= 0) return@LaunchedEffect
        EyeReminderClock.onReaderActive()
        while (true) {
            kotlinx.coroutines.delay(15_000L)
            viewModel.onEyeReminderTick(15_000L)
        }
    }
    val bilingual by viewModel.bilingualProgress.collectAsStateWithLifecycle()
    val ocrRunning by viewModel.ocrRunning.collectAsStateWithLifecycle()
    val mangaTranslateProgress by viewModel.mangaTranslateProgress.collectAsStateWithLifecycle()
    val mangaAutoTranslate by viewModel.mangaAutoTranslate.collectAsStateWithLifecycle()
    val ocrLanguage by viewModel.ocrLanguage.collectAsStateWithLifecycle()
    val mangaVisibleRange = ((content as? UiState.Data)?.value as? ReaderContent.Manga)?.controller?.visibleRange
    LaunchedEffect(mangaAutoTranslate, position.chapter, position.bookPage, mangaVisibleRange) {
        val manga = (content as? UiState.Data)?.value as? ReaderContent.Manga
        if (mangaAutoTranslate && manga != null) {
            viewModel.translateMangaVisibleAndAhead()
        }
    }
    val webSearch by viewModel.settings.webSearch.flow.collectAsStateWithLifecycle(WebSearchEngine.GOOGLE)
    val customSearchUrl by viewModel.settings.customSearchUrl.flow.collectAsStateWithLifecycle("")
    val cpm by produceState(1000f) { value = viewModel.readingSpeed() }
    val jumpBack by viewModel.jumpBack.collectAsStateWithLifecycle()
    val jumpHistory by viewModel.jumpHistory.collectAsStateWithLifecycle()
    val linkedEditionId by viewModel.linkedEditionId.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val chapterStarts by viewModel.chapterStarts.collectAsStateWithLifecycle()
    val preparing by viewModel.preparing.collectAsStateWithLifecycle()
    val textReady by viewModel.textReady.collectAsStateWithLifecycle()
    val selectionMenuStyle by viewModel.selectionMenuStyle.collectAsStateWithLifecycle()
    val pageMenu by viewModel.pageMenu.collectAsStateWithLifecycle()
    val pageMenuStyle by viewModel.pageMenuStyle.collectAsStateWithLifecycle()
    val pageActions by viewModel.pageActions.collectAsStateWithLifecycle()
    var savePageAs by remember { mutableStateOf<ReaderEvent.SavePageAs?>(null) }
    val savePageLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            val pending = savePageAs
            savePageAs = null
            if (uri != null && pending != null) viewModel.savePageTo(pending.file, uri)
        }

    var sheet by rememberSaveable { mutableStateOf(ReaderSheet.NONE) }
    var ttsCollapsed by rememberSaveable { mutableStateOf(false) }
    var noteFor by remember { mutableStateOf<ReaderSelection?>(null) }
    var pageNote by remember { mutableStateOf<PageNoteTarget?>(null) }
    var lookup by remember { mutableStateOf<LookupRequest?>(null) }
    var lookupAnchor by remember { mutableStateOf<Rect?>(null) }
    var typing by rememberSaveable { mutableStateOf(false) }
    var searchSeed by rememberSaveable { mutableStateOf("") }
    var seekDrag by remember { mutableStateOf<Float?>(null) }
    var sideSeekDrag by remember(common.navigator, content) { mutableStateOf<Float?>(null) }
    var viewportBounds by remember { mutableStateOf(Rect.Zero) }
    var seekPanelTop by remember { mutableStateOf<Float?>(null) }
    var bottomSliderBounds by remember { mutableStateOf<Rect?>(null) }
    var sideSliderBounds by remember { mutableStateOf<Rect?>(null) }
    var quickPanel by rememberSaveable { mutableStateOf(false) }
    var showTranslationSettings by rememberSaveable { mutableStateOf(false) }
    var tapZonesDone by rememberSaveable { mutableStateOf(false) }
    // Opening the diagram from the menu bypasses the one-time hint.
    var tapZonesForced by rememberSaveable { mutableStateOf(false) }
    var jumpMode by rememberSaveable { mutableStateOf<JumpMode?>(null) }
    var einkFlash by remember { mutableStateOf(false) }
    var lastFlashPage by remember { mutableIntStateOf(-1) }
    var lastInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Written on every pointer event without recomposing the reader (35 state reads) for each finger movement.
    val interactionClock = remember { java.util.concurrent.atomic.AtomicLong(0L) }
    val snackbar = remember { SnackbarHostState() }
    val configuration = LocalConfiguration.current
    val landscape = configuration.screenWidthDp > configuration.screenHeightDp
    LaunchedEffect(landscape) { viewModel.setLandscape(landscape) }
    val data = (content as? UiState.Data)?.value
    // Page luminance controls the status icons. The toolbar palette is an independent preference.
    val view = LocalView.current
    val readingBackground = when (data) {
        is ReaderContent.Text -> Color(readerText.background)
        is ReaderContent.Pdf -> when {
            pdfSettings.reflow -> Color(readerText.background)
            pdfSettings.night -> Color.Black
            else -> Color.White
        }
        is ReaderContent.Manga -> Color(mangaSettings.background.argb)
        null -> if (imageCanvas) Color.Black else Color(readerText.background)
    }
    val readingLight = readingBackground.luminance() > 0.18f
    val chromeLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val window = LocalActivity.current?.window
    val paperControls = data is ReaderContent.Text && common.transparentBars
    val statusLight = if (chrome && !quickPanel && !common.transparentBars) chromeLight else readingLight
    DisposableEffect(window, view, statusLight, chromeLight, chrome) {
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = statusLight
        onDispose { controller?.isAppearanceLightStatusBars = chromeLight }
    }
    // The settings sample shows the open page, not a generic paragraph; it is read once when the sheet opens.
    val previewSnippet by produceState<String?>(null, sheet, data, textReady) {
        value = if (sheet == ReaderSheet.SETTINGS && data is ReaderContent.Text && textReady) viewModel.visibleSnippet() else null
    }
    val bookLang = viewModel.book?.language
    val author = viewModel.book?.authors?.joinToString()

    // Less frequent commands stay grouped in the More sheet.
    val moreMenu: @Composable (dismiss: () -> Unit) -> Unit = { dismiss ->
        // Voice and scrolling
        MoreGroup(stringResource(R.string.rmore_voice)) {
            if (data is ReaderContent.Text || data is ReaderContent.Pdf) {
                MoreAction(Icons.Default.Headphones, stringResource(R.string.reader_tts)) {
                    dismiss()
                    if (!ttsActive) viewModel.startTts()
                    sheet = ReaderSheet.TTS
                }
            }
            MoreAction(if (autoScroll) Icons.Default.Pause else Icons.Default.SlowMotionVideo, stringResource(R.string.reader_autoscroll)) {
                dismiss(); viewModel.toggleAutoScroll(); viewModel.chromeVisible.value = false
            }
            if (data is ReaderContent.Text) {
                MoreAction(Icons.Outlined.EditNote, stringResource(R.string.reader_pick_highlight)) {
                    dismiss(); viewModel.setPickMode("highlight")
                }
            }
        }
        // Translate and dictionary
        MoreGroup(stringResource(R.string.rmore_translate)) {
            MoreAction(Icons.Default.Translate, stringResource(R.string.reader_translate_page)) {
                dismiss(); viewModel.translatePage()
            }
            if (data is ReaderContent.Manga) {
                MoreAction(
                    Icons.Default.Translate,
                    stringResource(R.string.reader_manga_translate_chapter),
                ) { dismiss(); viewModel.translateMangaChapter() }
                MoreAction(
                    Icons.Default.Translate,
                    stringResource(if (mangaAutoTranslate) R.string.reader_manga_auto_translate_on else R.string.reader_manga_auto_translate),
                ) { dismiss(); viewModel.toggleMangaAutoTranslate() }
                MoreAction(
                    Icons.Outlined.ViewAgenda,
                    stringResource(R.string.reader_manga_toggle_overlay),
                ) { dismiss(); viewModel.toggleMangaOverlays() }
                val ocrLangLabel = when (ocrLanguage) {
                    "ja" -> "日本語"
                    "zh" -> "中文"
                    "ko" -> "한국어"
                    else -> "Latin"
                }
                MoreAction(
                    Icons.Outlined.Language,
                    stringResource(R.string.reader_manga_ocr_lang, ocrLangLabel),
                ) { viewModel.cycleOcrLanguage() }
                MoreAction(
                    Icons.Default.Translate,
                    stringResource(R.string.reader_manga_vision_translate),
                ) { dismiss(); viewModel.translateMangaPageWithVision() }
            }
            if (data is ReaderContent.Text) {
                MoreAction(
                    Icons.Outlined.ViewAgenda,
                    stringResource(if (textSettings.bilingual) R.string.reader_bilingual_on else R.string.reader_bilingual),
                ) { dismiss(); viewModel.toggleBilingual() }
            }
            MoreAction(Icons.AutoMirrored.Outlined.MenuBook, stringResource(R.string.reader_dictionary)) {
                dismiss(); onOpenDictionary("")
            }
            MoreAction(Icons.Outlined.Language, stringResource(R.string.reader_language_packs)) { dismiss(); onOpenPacks() }
            MoreAction(Icons.Outlined.Tune, stringResource(R.string.reader_translation_settings)) { dismiss(); showTranslationSettings = true }
            if (viewModel.isOnline) {
                MoreAction(Icons.Outlined.Language, stringResource(R.string.reader_open_browser)) {
                    dismiss(); viewModel.openCurrentChapterInBrowser()
                }
            }
        }
        // Notes and annotations
        if (viewModel.bookId > 0) {
            MoreGroup(stringResource(R.string.rmore_notes)) {
                MoreAction(Icons.Outlined.EditNote, stringResource(R.string.reader_annotations)) {
                    dismiss(); onOpenAnnotations(viewModel.bookId)
                }
                MoreAction(Icons.AutoMirrored.Outlined.NoteAdd, stringResource(R.string.reader_page_note)) {
                    dismiss(); pageNote = viewModel.pageNoteTarget()
                }
            }
        }
        // Page
        if (data is ReaderContent.Pdf || data is ReaderContent.Manga) {
            MoreGroup(stringResource(R.string.rmore_page)) {
                MoreAction(Icons.Outlined.TouchApp, stringResource(R.string.reader_page_actions)) {
                    dismiss(); viewModel.showCurrentPageActions()
                }
                MoreAction(Icons.Default.GridView, stringResource(R.string.reader_pages)) {
                    dismiss(); sheet = ReaderSheet.PAGES
                }
            }
        }
        // Everything else
        MoreGroup(stringResource(R.string.rmore_other)) {
            if (jumpHistory.isNotEmpty()) {
                MoreAction(Icons.Outlined.History, stringResource(R.string.reader_recent_jumps)) { dismiss(); sheet = ReaderSheet.JUMPS }
            }
            MoreAction(Icons.Outlined.BarChart, stringResource(R.string.reader_stats)) { dismiss(); onOpenStats() }
            // The gesture scheme can be shown again: no screen must be the only way to a function.
            MoreAction(Icons.Outlined.TouchApp, stringResource(R.string.reader_how_to_control)) {
                dismiss()
                tapZonesDone = false
                tapZonesForced = true
                if (data is ReaderContent.Manga) viewModel.previewTapZones() else viewModel.chromeVisible.value = false
            }
            if (onOpenPageLayout != null && viewModel.bookId > 0 && viewModel.book?.format == BookFormat.DOCX) {
                MoreAction(Icons.Outlined.Description, stringResource(R.string.reader_page_layout)) {
                    dismiss(); onOpenPageLayout(viewModel.bookId)
                }
            }
            if (onOpenEditor != null && viewModel.bookId > 0 && !viewModel.isOnline) {
                MoreAction(ActionIcons.Edit, stringResource(R.string.reader_edit_book)) {
                    dismiss(); onOpenEditor(viewModel.bookId)
                }
            }
            val linkedEdition = linkedEditionId
            if (onOpenLinked != null && linkedEdition != null) {
                MoreAction(Icons.AutoMirrored.Outlined.MenuBook, stringResource(R.string.reader_open_linked)) {
                    dismiss(); onOpenLinked(linkedEdition)
                }
            }
        }
    }

    // One haptic tick per chapter turn, whether by page turn, buttons or TTS. Skips the initial open.
    val chapterId by viewModel.chapterId.collectAsStateWithLifecycle()
    val pageBatchExport by viewModel.pageBatchExport.collectAsStateWithLifecycle()
    var pendingPageExport by rememberSaveable { mutableStateOf<IntArray?>(null) }
    var pendingExportChapter by rememberSaveable { mutableStateOf(-1L) }
    val pageFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val pages = pendingPageExport
        pendingPageExport = null
        if (uri != null && pages != null) viewModel.saveSelectedPages(uri, pages, pendingExportChapter)
    }
    val exportPages: (IntArray) -> Unit = { pages ->
        if (pendingPageExport == null) {
            pendingPageExport = pages
            pendingExportChapter = chapterId
            pageFolderLauncher.launch(null)
        }
    }
    LaunchedEffect(Unit) {
        var lastChapter = -1
        var lastId = -1L
        var baselineAt = 0L
        snapshotFlow { Triple(content is UiState.Data, position.chapter, chapterId) }.collect { (ready, ch, id) ->
            if (!ready) { lastChapter = -1; baselineAt = 0L; return@collect }
            val now = System.currentTimeMillis()
            if (baselineAt == 0L) baselineAt = now
            val settled = now - baselineAt > 1_500
            val turned = if (lastId != -1L) id != lastId else lastChapter != -1 && settled && kotlin.math.abs(ch - lastChapter) == 1
            if (turned) haptic.tick()
            if (lastId == -1L || id != lastId) baselineAt = now
            lastChapter = ch
            lastId = id
        }
    }

    val appDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    LaunchedEffect(appDark) { viewModel.setAppDark(appDark) }

    // Live value of an edge swipe; written to the settings once, when the finger lifts.
    var edge by remember { mutableStateOf<EdgeAdjust?>(null) }
    var edgeShown by remember { mutableStateOf(false) }
    var edgeHold by remember { mutableStateOf<EdgeAdjust?>(null) }
    val liveCommon = edgeHold?.let { if (it.brightness) common.copy(brightness = it.value) else common.copy(warmFilter = it.value) } ?: common
    val context0 = LocalContext.current
    LaunchedEffect(edgeHold) { if (edgeShown && edgeHold == null) { delay(700); edgeShown = false } }

    ReaderWindowEffects(liveCommon, chrome || sheet != ReaderSheet.NONE, lastInteraction)

    // Auto-hide is opt-in. Changing the delay cancels any timer already in flight.
    LaunchedEffect(chrome, typing, common.autoHideMenuSeconds, lastInteraction, sheet, quickPanel, jumpMode, seekDrag != null, selection != null, wordTap != null) {
        if (jumpMode != null) return@LaunchedEffect
        val busy = typing || selection != null || wordTap != null
        if (chrome && sheet == ReaderSheet.NONE && !quickPanel && seekDrag == null && !busy && common.autoHideMenuSeconds > 0) {
            delay(common.autoHideMenuSeconds * 1000L)
            viewModel.chromeVisible.value = false
        }
    }
    LaunchedEffect(chrome) { if (!chrome) { quickPanel = false; typing = false } }
    // A page menu carries a physical page and engine capability snapshot. Never leave it attached to the previous
    // controller while a chapter/window replacement is settling, otherwise a tap can run an action on stale content.
    LaunchedEffect(data, position.chapter, position.page) { viewModel.pageMenu.value = null }
    // The "back" offer is a hint, not a permanent button: after a jump it fades by itself.
    LaunchedEffect(jumpBack) {
        if (jumpBack != null) {
            delay(6_000)
            viewModel.dismissJumpBack()
        }
    }
    // Android Back closes the layer that is actually on top: the match bar, then the chrome, then the book. Sheets,
    // dialogs and menus are separate windows and dismiss themselves before this handler is reached.
    // "You stopped here": one quiet mark after the saved place is confirmed for the first time in this session. A new
    // book, an unread one and a book opened at the very beginning stay silent.
    var resumeFrom by remember { mutableStateOf<Int?>(null) }
    var resumeChecked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(data, textReady, position.bookPage, resumeChecked) {
        if (resumeChecked || data == null || (data is ReaderContent.Text && !textReady)) return@LaunchedEffect
        val saved = viewModel.book?.progress ?: 0f
        if (saved < 0.02f) {
            resumeChecked = true
            return@LaunchedEffect
        }
        if (position.bookPage <= 1) return@LaunchedEffect
        resumeChecked = true
        resumeFrom = position.bookPage
    }
    LaunchedEffect(resumeFrom, position.bookPage, chrome, sheet, jumpBack) {
        val page = resumeFrom ?: return@LaunchedEffect
        if (page == position.bookPage && !chrome && sheet == ReaderSheet.NONE && jumpBack == null) delay(6_000)
        resumeFrom = null
    }
    BackHandler(enabled = sheet == ReaderSheet.NONE && (chrome || searchState.active != null || jumpBack != null || resumeFrom != null)) {
        when {
            quickPanel -> quickPanel = false
            searchState.active != null -> viewModel.clearSearch()
            resumeFrom != null -> resumeFrom = null
            jumpBack != null -> viewModel.dismissJumpBack()
            else -> viewModel.chromeVisible.value = false
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.onPause() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    // Manga have their own volume key switch (on by default) and may turn forward with volume up.
    val isManga = data is ReaderContent.Manga
    val volumeKeys = if (isManga) mangaSettings.volumeKeys else common.volumeKeys
    val volumeForward = isManga && mangaSettings.invertVolumeKeys
    DisposableEffect(volumeKeys, volumeForward) {
        KeyBus.volumeHandler = if (volumeKeys) { up -> if (up != volumeForward) viewModel.prevPage() else viewModel.nextPage(); true } else null
        onDispose { KeyBus.volumeHandler = null }
    }
    // Hardware page-turners and D-pad arrows page through the same bus; the direction comes from the book, so a
    // right-to-left manga turns the other way. Outside the reader nobody is registered, so the keys stay with the
    // platform and with whatever is playing.
    val readerRtl = isManga && mangaSettings.direction == MangaDirection.RTL
    DisposableEffect(data != null, readerRtl) {
        KeyBus.pageHandler = { forward -> if (forward) viewModel.nextPage() else viewModel.prevPage(); true }
        KeyBus.rtl = readerRtl
        onDispose {
            KeyBus.pageHandler = null
            KeyBus.rtl = false
        }
    }
    LaunchedEffect(wordTap) {
        val w = wordTap ?: return@LaunchedEffect
        lookup = LookupRequest(w.word, w.sentence, bookLang, viewModel.bookId.takeIf { it > 0 }, title, w.locator)
        lookupAnchor = w.anchor
        viewModel.wordTap.value = null
    }
    // Word documents: offer the print layout once per document.
    val pageLayoutBook = viewModel.book?.takeIf { data != null && onOpenPageLayout != null && it.format == BookFormat.DOCX && it.id > 0 }
    LaunchedEffect(pageLayoutBook?.id) {
        val b = pageLayoutBook ?: return@LaunchedEffect
        if (!viewModel.takePageLayoutHint(b.id)) return@LaunchedEffect
        delay(800)
        val r = snackbar.showSnackbar(
            resources.getString(R.string.reader_page_layout_hint),
            resources.getString(R.string.reader_page_layout_open),
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        if (r == SnackbarResult.ActionPerformed) onOpenPageLayout?.invoke(b.id)
    }
    LaunchedEffect(Unit) {
        viewModel.eventFlow.collect { e ->
            suspend fun undoable(message: String, onUndo: () -> Unit) {
                snackbar.currentSnackbarData?.dismiss()
                val r = snackbar.showSnackbar(message, resources.getString(CoreR.string.undo), withDismissAction = true, duration = SnackbarDuration.Short)
                if (r == SnackbarResult.ActionPerformed) onUndo()
            }
            when (e) {
                is ReaderEvent.BookmarkAdded -> { haptic.perform(); launch { undoable(resources.getString(R.string.reader_bookmark_added)) { viewModel.undoBookmark(e) } } }
                is ReaderEvent.BookmarkRemoved -> launch { undoable(resources.getString(R.string.reader_bookmark_removed)) { viewModel.undoBookmark(e) } }
                is ReaderEvent.HighlightDeleted -> launch { undoable(resources.getString(R.string.reader_highlight_deleted)) { viewModel.restoreHighlight(e.highlight) } }
                is ReaderEvent.WordSaved -> { haptic.perform(); launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(resources.getString(R.string.reader_word_saved, e.term)) } }
                is ReaderEvent.Message -> launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(resources.getString(e.res)) }
                is ReaderEvent.Error -> if (e.error !is kotlinx.coroutines.CancellationException) {
                    launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(errorMessage(context, e.error)) }
                }
                is ReaderEvent.OpenUrl -> Share.openUrl(context, e.url)
                is ReaderEvent.OpenChapterExternally -> {
                    if (!Share.openUrl(context, e.url)) viewModel.openOnlineEmbedded(e.chapterId) else onBack()
                }
                is ReaderEvent.OpenBook -> onOpenLinked?.invoke(e.id)
                is ReaderEvent.PageNote -> pageNote = PageNoteTarget(e.locator, e.page)
                is ReaderEvent.SavePageAs -> {
                    savePageAs = e
                    runCatching { savePageLauncher.launch(e.name) }
                }
            }
        }
    }

    fun webSearchUrl(text: String): String {
        val template = if (webSearch == WebSearchEngine.CUSTOM) customSearchUrl.ifBlank { WebSearchEngine.GOOGLE.template } else webSearch.template
        val lang = bookLang?.take(2) ?: Locale.getDefault().language
        return template.replace("{text}", URLEncoder.encode(text, "UTF-8")).replace("{lang}", lang)
    }

    fun runCustom(action: CustomAction, text: String) {
        if (action.packageName.isNotBlank()) {
            val process = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").setPackage(action.packageName)
                .putExtra(Intent.EXTRA_PROCESS_TEXT, text).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            val ok = runCatching { context.startActivity(process.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            if (!ok) runCatching {
                context.startActivity(Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(action.packageName).putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { scope.launch { snackbar.showSnackbar(resources.getString(R.string.reader_app_not_found)) } }
        } else if (action.urlTemplate.isNotBlank()) {
            Share.openUrl(context, action.urlTemplate.replace("{text}", URLEncoder.encode(text, "UTF-8")))
        }
        viewModel.clearSelection()
    }

    fun onAction(action: SelectionAction, sel: ReaderSelection) {
        when (action) {
            SelectionAction.HIGHLIGHT, SelectionAction.UNDERLINE, SelectionAction.STRIKE, SelectionAction.CUSTOM -> Unit
            SelectionAction.NOTE -> noteFor = sel
            SelectionAction.QUOTE -> { haptic.perform(); viewModel.highlight(HighlightColor.YELLOW, HighlightStyle.HIGHLIGHT, quote = true) }
            SelectionAction.MEANING -> {
                lookup = LookupRequest(sel.text, sel.sentence.ifBlank { null }, bookLang, viewModel.bookId.takeIf { it > 0 }, title,
                    Locator(chapter = sel.chapter, offset = sel.start, endOffset = sel.end, text = sel.text))
                lookupAnchor = sel.anchor
            }
            SelectionAction.TRANSLATE -> { viewModel.translateText.value = sel.text }
            SelectionAction.SAVE_WORD -> viewModel.saveSelectionAsWord()
            SelectionAction.COPY -> {
                copyText(context, sel.text, sensitive = incognito)
                viewModel.clearSelection()
            }
            SelectionAction.SHARE -> {
                if (!incognito) {
                    val quote = buildString {
                        append('“').append(sel.text.trim()).append('”')
                        append("\n— ").append(listOfNotNull(author?.ifBlank { null }, title.ifBlank { null }).joinToString(", "))
                    }
                    Share.shareText(context, quote, resources.getString(CoreR.string.share))
                }
                viewModel.clearSelection()
            }
            SelectionAction.SHARE_IMAGE -> {
                if (!incognito) {
                    val dark = Color(readerText.background).luminance() < 0.5f
                    scope.launch { runCatching { QuoteImage.share(context, sel.text.trim(), title, author, dark, resources.getString(CoreR.string.share)) } }
                }
                viewModel.clearSelection()
            }
            SelectionAction.SEARCH_BOOK -> {
                searchSeed = sel.text.trim().take(100)
                viewModel.search(searchSeed)
                sheet = ReaderSheet.SEARCH
                viewModel.clearSelection()
            }
            SelectionAction.SEARCH_WEB -> {
                Share.openUrl(context, webSearchUrl(sel.text.trim()))
                viewModel.clearSelection()
            }
            SelectionAction.SPEAK -> viewModel.speakSelection(sel.text)
            SelectionAction.SELECT_SENTENCE -> viewModel.expandSelection(paragraph = false)
            SelectionAction.SELECT_PARAGRAPH -> viewModel.expandSelection(paragraph = true)
            SelectionAction.BOOKMARK -> { viewModel.toggleBookmark(); viewModel.clearSelection() }
            SelectionAction.DICTIONARY -> {
                val opened = DictionaryLauncher.lookup(context, sel.text, viewModel.dictionaryApp().packageNames)
                if (!opened) scope.launch { snackbar.showSnackbar(resources.getString(R.string.reader_app_not_found)) }
                viewModel.clearSelection()
            }
        }
    }

    val displayControls: @Composable () -> Unit = {
        ReaderQuickPanel(
            content = data,
            common = common,
            text = textSettings.takeIf { data is ReaderContent.Text },
            manga = mangaSettings.takeIf { data is ReaderContent.Manga },
            pdf = pdfSettings.takeIf { data is ReaderContent.Pdf },
            perBook = perBook,
            vm = viewModel,
            onOpenAll = { quickPanel = false; sheet = ReaderSheet.SETTINGS },
            onClose = { quickPanel = false },
        )
    }

    val showControlsLabel = stringResource(R.string.reader_show_controls)
    val reduceMotion = LocalReduceMotion.current
    val bars = updateTransition(chrome && !quickPanel && data != null, label = "Reader bars")
    val readerBackdrop = rememberHazeState()
    // Recording a hardware WebView into Haze can blank the whole page when the bars appear.
    val backdrop = readerBackdrop.takeIf { common.transparentBars && data !is ReaderContent.Text }
    val visibleBars = bars.currentState || bars.targetState
    // Bypass the WebView software snapshot during continuous/long-strip scrolling so Chromium stays 100% stall-free.
    val paperPreview = if (paperControls && visibleBars && textReady && readerText.paged && !readerText.longStrip) {
        rememberPaperPreview(
            data.controller.webView, position.bookPage, position.chapter, readerText, viewportBounds,
        )
    } else null
    val pageColor = readingBackground
    val pageBackdrop = if (backdrop != null && (visibleBars || pageMenu != null)) {
        Modifier.hazeSource(readerBackdrop).background(pageColor)
    } else {
        Modifier
    }
    val radialWheel = rememberRadialWheelController()
    val normalizedPageActions = remember(pageActions) { QuickActions.normalize(pageActions) }
    val canLockZoom = data is ReaderContent.Pdf || data is ReaderContent.Manga
    val zoomLocked = if (data is ReaderContent.Pdf) pdfSettings.zoomLock else mangaSettings.zoomLock
    val zoomLabel = stringResource(if (zoomLocked) R.string.reader_zoom_lock_on else R.string.reader_zoom_lock_off)
    val zoomAction = stringResource(if (zoomLocked) R.string.reader_unlock_zoom else R.string.reader_lock_zoom)
    val zoomIcon = if (zoomLocked) Icons.Filled.Lock else Icons.Filled.LockOpen
    val toggleZoom: () -> Unit = {
        if (data is ReaderContent.Pdf) viewModel.updatePdf { it.copy(zoomLock = !it.zoomLock) }
        else viewModel.updateManga { it.copy(zoomLock = !it.zoomLock) }
    }
    val pageMenuEntries = pageMenu?.let { req ->
        normalizedPageActions
            .filter { it.enabled && (!incognito || it.action != PageAction.SHARE) && viewModel.isPageActionSupported(it.action, req.context) }
            .map { cfg ->
                QuickMenuItem(
                    key = cfg.action.name,
                    icon = cfg.action.icon(),
                    label = stringResource(cfg.action.label()),
                    shortLabel = stringResource(cfg.action.shortLabel()),
                ) {
                    haptic.perform(); viewModel.runPageAction(req.context, cfg.action)
                }
            } + if (canLockZoom) {
                listOf(QuickMenuItem("zoom-lock", zoomIcon, zoomAction) {
                    viewModel.pageMenu.value = null
                    toggleZoom()
                })
            } else emptyList()
    }.orEmpty()
    val pageMenuWheel = pageMenu?.takeIf { pageMenuStyle == QuickMenuStyle.RADIAL && pageMenuEntries.isNotEmpty() }?.let { req ->
        val wheelTitle = stringResource(R.string.reader_page_n, req.page + 1)
        remember(req, pageMenuEntries.map { it.key to it.label }, wheelTitle, radialWheel.dragSelect) {
            RadialState(
                anchor = if (req.anchor.isSpecified) req.anchor else radialWheel.pressWindowOffset(),
                actions = pageMenuEntries.map { item ->
                    RadialAction(
                        icon = item.icon,
                        label = item.label,
                        destructive = item.destructive,
                        tint = item.tint,
                        onClick = item.onClick,
                        shortLabel = item.shortLabel,
                    )
                },
                title = wheelTitle,
            ).also {
                it.dragging = radialWheel.dragSelect && req.anchor.isSpecified && radialWheel.isFingerDown
            }
        }
    }
    LaunchedEffect(pageMenu) {
        if (pageMenu != null) haptic.perform()
    }
    Box(
        Modifier
            .fillMaxSize()
            .radialHost(
                controller = radialWheel,
                enabled = pageMenuStyle == QuickMenuStyle.RADIAL || selectionMenuStyle == QuickMenuStyle.RADIAL,
                activeState = { pageMenuWheel },
            )
            .onGloballyPositioned { viewportBounds = it.boundsInRoot() }
            // Loading, errors and "no text" use the page colours too: no black flash before a light page, readable messages.
            .background(pageColor)
            // With the chrome hidden, a central tap is invisible to TalkBack: its actions menu offers the same command.
            .semantics {
                if (!chrome) {
                    customActions = listOf(
                        CustomAccessibilityAction(showControlsLabel) {
                            viewModel.chromeVisible.value = true
                            true
                        },
                    )
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        val now = System.currentTimeMillis()
                        // Once a second is enough to keep the screen on and the panels open; per-event writes made
                        // every finger movement recompose the whole reader.
                        if (now - interactionClock.get() > 1_000) {
                            interactionClock.set(now)
                            lastInteraction = now
                        }
                    }
                }
            }
            .edgeAdjust(
                enabled = common.edgeGestures && (common.edgeBrightness || common.edgeWarm) && (data is ReaderContent.Text || data is ReaderContent.Pdf) && !chrome && sheet == ReaderSheet.NONE && selection == null,
                allowBrightness = common.edgeBrightness,
                allowWarm = common.edgeWarm,
                startValue = { brightness ->
                    if (!brightness) common.warmFilter
                    else if (common.brightness > -0.9f) common.brightness
                    else runCatching { Settings.System.getInt(context0.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
                },
                onChange = { edge = it; edgeHold = it; edgeShown = true },
                onEnd = { v ->
                    scope.launch {
                        viewModel.updateCommon { if (v.brightness) it.copy(brightness = v.value) else it.copy(warmFilter = v.value) }.join()
                        delay(200)
                        edgeHold = null
                    }
                },
            ),
    ) {
        val stateColor = if (imageCanvas) Color(0xFFE3E3E3) else Color(readerText.foreground)
        when (val s = content) {
            UiState.Loading -> Box(Modifier.fillMaxSize()) {
                ReaderSkeleton(stateColor)
                // The first open of a book lays out the whole publication as one document: say so, with progress.
                preparing?.let { p ->
                    Column(
                        Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(stringResource(R.string.reader_preparing_pages), color = stateColor, style = MaterialTheme.typography.bodyMedium)
                        YomuProgressBar(progress = p.coerceIn(0f, 1f), modifier = Modifier.widthIn(max = 260.dp))
                    }
                }
            }
            UiState.Empty -> CompositionLocalProvider(LocalContentColor provides stateColor) {
                EmptyState(stringResource(R.string.reader_no_text))
            }
            is UiState.Error -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                // A moved or deleted file, or a permission lost after reinstalling: let the user point at it again.
                val relinkFile =
                    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.relink(uri) }
                val relinkTree =
                    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) viewModel.relink(uri) }
                val offlineError = s.error as? AppError.OfflineChapter
                if (offlineError != null) {
                    ErrorState(offlineError, onRetry = { viewModel.redownloadChapter(offlineError) },
                        retryLabel = stringResource(R.string.reader_redownload_chapter),
                        secondaryLabel = stringResource(CoreR.string.back), onSecondary = onBack)
                } else if (viewModel.canRelink(s.error)) {
                    ErrorState(
                        s.error,
                        onRetry = { if (viewModel.isFolderBook()) relinkTree.launch(null) else relinkFile.launch(arrayOf("*/*")) },
                        retryLabel = stringResource(R.string.reader_relink),
                        secondaryLabel = stringResource(CoreR.string.back),
                        onSecondary = onBack,
                    )
                } else {
                    ErrorState(s.error, onRetry = viewModel::retry, secondaryLabel = stringResource(CoreR.string.back), onSecondary = onBack)
                }
            }
            is UiState.Data -> Box(Modifier.matchParentSize().then(pageBackdrop)) {
                if (data is ReaderContent.Text && textSettings.backgroundImageUri != null) {
                    val uri = textSettings.backgroundImageUri
                    val blur = textSettings.backgroundImageBlur
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        AsyncImage(
                            model = uri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize().blur((blur * 32f).dp),
                        )
                    } else {
                        val blurred by produceState<ImageBitmap?>(null, uri, blur) {
                            value = if (blur <= 0.01f || uri == null) {
                                null
                            } else {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        val path = Uri.parse(uri).path ?: return@runCatching null
                                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                        BitmapFactory.decodeFile(path, bounds)
                                        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                                        val opts = BitmapFactory.Options().apply {
                                            inSampleSize = ReaderBackgroundStorage.calculateInSampleSize(bounds.outWidth, bounds.outHeight, 320)
                                        }
                                        val raw = BitmapFactory.decodeFile(path, opts) ?: return@runCatching null
                                        val radius = (blur * 24f).toInt().coerceAtLeast(1)
                                        val result = ReaderBackgroundStorage.blurBitmap(raw, radius)
                                        raw.recycle()
                                        result.asImageBitmap()
                                    }.getOrNull()
                                }
                            }
                        }
                        if (blurred != null) {
                            Image(
                                bitmap = blurred!!,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                        } else {
                            AsyncImage(
                                model = uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                    }
                    Box(Modifier.matchParentSize().background(Color(readerText.background).copy(alpha = 0.72f)))
                }
                when (val c = s.value) {
                    is ReaderContent.Text -> key(c.controller) {
                        EpubReaderView(
                            c.controller,
                            overlay = {
                                TextLayoutWait(
                                    textReady,
                                    Color(readerText.background),
                                    Color(readerText.foreground),
                                    c.controller::retryLayout,
                                )
                            },
                            onAttached = { viewModel.onWebViewAttached(c.controller) },
                        )
                    }
                    is ReaderContent.Pdf -> key(c.controller) {
                        PdfReaderView(c.controller, viewModel, readerText, landscape)
                    }
                    is ReaderContent.Manga -> key(c.controller) {
                        MangaReaderView(
                            c.controller,
                            viewModel,
                            landscape,
                            hasPrev,
                            hasNext,
                            animationSpeed = common.animationSpeed,
                            preloadAllowed = viewModel::mayPreload,
                            verticalChapterNavigator = verticalChapterNavigator,
                            chromeVisible = visibleBars,
                        )
                    }
                }
            }
        }

        if (liveCommon.warmFilter > 0f) {
            Box(Modifier.matchParentSize().background(Color(0xFFFF8A1F).copy(alpha = (liveCommon.warmFilter * 0.35f).coerceIn(0f, 0.35f))))
        }
        if (liveCommon.brightness in -0.9f..-0.001f) {
            val dimAlpha = ((-liveCommon.brightness / -DIM_MIN) * 0.65f).coerceIn(0f, 0.65f)
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = dimAlpha)))
        }

        EdgeAdjustPill(edge, edgeShown, Modifier.align(Alignment.Center))

        bilingual?.let { p ->
            YomuProgressBar(progress = p, modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).statusBarsPadding())
        }

        if (data is ReaderContent.Manga && !chrome && sheet == ReaderSheet.NONE && resumeFrom == null) {
            // Below the tap zones that are shown on opening, so it doesn't cover their labels.
            OneTimeHint(
                "manga_gestures", stringResource(R.string.hint_manga_gestures),
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = Dimens.xl).widthIn(max = 420.dp),
            )
        } else if (data != null && data !is ReaderContent.Manga && (data !is ReaderContent.Text || textReady) &&
            !chrome && sheet == ReaderSheet.NONE && resumeFrom == null
        ) {
            // Order: tap-zone diagram, then selection/menu text hint, then edge gestures.
            if (!tapZonesDone) {
                ReaderTapZonesHint(
                    layout = if (data is ReaderContent.Text && common.tapToTurn) common.textTapZones else TapZoneLayout.DISABLED,
                    rtl = textSettings.rtl || (data as? ReaderContent.Text)?.controller?.document?.rtl == true,
                    edgeGestures = common.edgeGestures,
                    onDone = { tapZonesDone = true; tapZonesForced = false },
                    force = tapZonesForced,
                )
            } else {
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (common.footer) Dimens.touch else Dimens.xl)) {
                    ReaderControlsTheme(common.barsFollowPage, readingLight) {
                        OneTimeHint(
                            "reader_gestures", stringResource(R.string.hint_reader_gestures), Modifier.widthIn(max = 420.dp),
                            after = "reader_tap_zones",
                        )
                        if (common.edgeGestures && (data is ReaderContent.Text || data is ReaderContent.Pdf)) {
                            OneTimeHint(
                                "reader_edge_gestures", stringResource(R.string.hint_reader_edges),
                                Modifier.widthIn(max = 420.dp), after = "reader_gestures",
                            )
                        }
                    }
                }
            }
        }

        // Status line while reading: page, progress, chapter, clock.
        if (tapZonesDone && common.footer && sheet == ReaderSheet.NONE && ((data is ReaderContent.Text && textReady) || data is ReaderContent.Pdf)) {
            AnimatedVisibility(
                visible = !chrome,
                enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(240, easing = GlassEase)),
                exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(150, easing = GlassEase)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                ReaderFooter(
                    position = position,
                    color = Color(readerText.foreground).copy(alpha = 0.6f),
                    backgroundColor = if (data is ReaderContent.Text) Color(readerText.background) else Color.Transparent,
                    showClock = common.footerClock,
                    showChapter = common.footerChapter,
                    horizontalPadding = readerText.marginHorizontal.coerceIn(12, 48),
                    pill = data is ReaderContent.Pdf,
                    minutesLeft = if (data is ReaderContent.Text && position.charsLeftInBook > 0) {
                        (position.charsLeftInBook / cpm).toInt().takeIf { it in 1..6000 }
                    } else {
                        null
                    },
                )
            }
        }

        // N03: an optional software flash, only on the configured cadence and never on the first page or over a sheet.
        LaunchedEffect(position.bookPage, common.flashEveryPages) {
            val every = common.flashEveryPages
            val page = position.bookPage
            if (every > 0 && lastFlashPage > 0 && page != lastFlashPage &&
                app.yomu.domain.reader.EinkPreset.flashDue(page, every) && sheet == ReaderSheet.NONE
            ) {
                // A quick page turn cancels this effect while it waits; the preset removes the layer in `finally`.
                app.yomu.domain.reader.EinkPreset.flash { einkFlash = it }
            }
            lastFlashPage = page
        }
        if (einkFlash && sheet == ReaderSheet.NONE) {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }

        // Optional vertical page slider. It commits only on release, so a slow page cannot pull the thumb back.
        if (data != null && sheet == ReaderSheet.NONE && common.navigator != app.yomu.domain.reader.NavigatorSide.OFF) {
            val pages = position.bookPages.coerceAtLeast(1)
            VerticalNavigator(
                side = common.navigator,
                progress = position.seekFraction,
                current = position.bookPage,
                total = pages,
                onCommit = { fraction -> viewModel.goToPage(navigatorPage(fraction, pages)) },
                onDrag = { sideSeekDrag = it },
                modifier = Modifier
                    .align(navigatorAlignment(common.navigator))
                    .padding(horizontal = 2.dp)
                    .onGloballyPositioned { sideSliderBounds = it.boundsInRoot() },
            )
        }

        val sidePreview = sideSeekDrag.takeIf { sheet == ReaderSheet.NONE }
        val drag = sidePreview ?: seekDrag
        var verticalPreview by remember { mutableStateOf(false) }
        if (drag != null) verticalPreview = sidePreview != null
        val sliderBounds = if (verticalPreview) sideSliderBounds else bottomSliderBounds
        var lastDrag by remember(data) { mutableStateOf<Float?>(null) }
        if (drag != null && lastDrag != drag) lastDrag = drag
        val previewVisibility = animateFloatAsState(
            if (drag != null) 1f else 0f, motionSpec(tween(160, easing = GlassEase)), label = "seek-bubble",
        )
        if (lastDrag != null && sliderBounds != null && (drag != null || previewVisibility.value > 0f)) {
            val v = drag ?: lastDrag!!
            val preview = viewModel.seekPreview(v, cpm)
            val manga = (data as? ReaderContent.Manga)?.controller
            val page = manga?.globalOfCurrent(preview.page - 1)
            val thumbnail by produceState<File?>(null, manga, page, position.chapterTitle) {
                value = null
                if (manga != null && page != null) {
                    delay(150)
                    value = try {
                        manga.previewFile(page)
                    } catch (_: java.io.IOException) {
                        null
                    }
                }
            }
            val reversed = (manga != null && mangaSettings.direction == MangaDirection.RTL) ||
                LocalLayoutDirection.current == LayoutDirection.Rtl
            AnchoredSeekPreview(
                preview, v, thumbnail, sliderBounds, viewportBounds, seekPanelTop,
                vertical = verticalPreview, reversed = reversed,
                modifier = Modifier.matchParentSize().graphicsLayer {
                    alpha = previewVisibility.value
                    translationY = 6.dp.toPx() * (1f - alpha)
                },
            )
        }

        if (data != null) {
            BookmarkRibbon(
                bookmarked = bookmarkedHere,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = Dimens.l),
            )
        }

        // ---------------------------------------------------------------- top bar
        val barDensity = LocalDensity.current
        bars.AnimatedVisibility(
            visible = { it },
            enter = if (reduceMotion) {
                EnterTransition.None
            } else {
                slideInVertically(tween(160, easing = YomuMotion.EmphasizedDecelerate)) { with(barDensity) { -4.dp.roundToPx() } } +
                    fadeIn(tween(160, easing = GlassEase))
            },
            exit = if (reduceMotion) {
                ExitTransition.None
            } else {
                slideOutVertically(tween(160, easing = YomuMotion.EmphasizedAccelerate)) { with(barDensity) { -4.dp.roundToPx() } } +
                    fadeOut(tween(160, easing = GlassEase))
            },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ReaderControlsTheme(common.barsFollowPage, readingLight) {
                ReaderTopBar(
                    backdrop = backdrop,
                    transparent = common.transparentBars,
                    paper = readingBackground,
                    preview = paperPreview,
                    title = title,
                    subtitle = when {
                        !viewModel.isOnline && data !is ReaderContent.Manga &&
                            position.total >= 1f && position.bookPages > 0 && !position.approximate ->
                            stringResource(R.string.reader_end_of_book)
                        position.bookPages > 0 && position.chapterCount > 1 &&
                            position.chapterTitle?.trim()?.matches(Regex("^Page\\s+\\d+$", RegexOption.IGNORE_CASE)) == true ->
                            stringResource(R.string.reader_chapter_of, position.chapter + 1, position.chapterCount)
                        else -> position.chapterTitle
                    },
                    bookmarked = bookmarkedHere,
                    onBack = onBack,
                    onBookmark = { haptic.perform(); viewModel.toggleBookmark() },
                )
            }
        }

        LaunchedEffect(chapterPull?.ready) {
            if (chapterPull?.ready == true) haptic.perform()
        }
        chapterPull?.takeIf { !it.forward }?.let { pull ->
            ReaderControlsTheme(common.barsFollowPage, readingLight) {
                ChapterPullPill(
                    pull,
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = TopBarHeight),
                    backdrop = backdrop,
                    surfaceModifier = Modifier.paperPanel(paperPreview, RoundedCornerShape(24.dp)),
                )
            }
        }

        // ---------------------------------------------------------------- bottom area
        val barsShown = chrome && !quickPanel && data != null
        val overlayNavPadding = if (barsShown) Modifier else Modifier.navigationBarsPadding().padding(bottom = Dimens.s)
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            ReaderControlsTheme(common.barsFollowPage, readingLight) {
                Column(overlayNavPadding.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    YomuSnackbarHost(
                        snackbar,
                        Modifier.align(Alignment.CenterHorizontally),
                        backdrop = backdrop,
                        surfaceModifier = Modifier.paperPanel(paperPreview, RoundedCornerShape(26.dp)),
                    )
                    chapterPull?.takeIf { it.forward }?.let { pull ->
                        ChapterPullPill(
                            pull,
                            Modifier.align(Alignment.CenterHorizontally),
                            backdrop = backdrop,
                            surfaceModifier = Modifier.paperPanel(paperPreview, RoundedCornerShape(24.dp)),
                        )
                    }
                    if (preview) {
                        MiniPill(
                            Modifier.align(Alignment.CenterHorizontally),
                            backdrop = backdrop,
                            surfaceModifier = Modifier.paperPanel(paperPreview, CircleShape),
                        ) {
                            Text(stringResource(R.string.reader_chapter_preview), Modifier.padding(start = 12.dp))
                            YomuTextButton(onClick = viewModel::continueFromPreview, enabled = data != null) {
                                Text(stringResource(R.string.reader_continue_from_preview))
                            }
                        }
                    }
                    if (ttsActive && sheet != ReaderSheet.TTS) {
                        val sleepLeft by viewModel.sleepRemainingMs.collectAsStateWithLifecycle()
                        TtsMiniPlayerOverlay(
                            playing = ttsPlaying,
                            collapsed = ttsCollapsed,
                            chapterTitle = position.chapterTitle ?: title,
                            progress = ttsProgress,
                            onPlayPause = { if (ttsPlaying) viewModel.pauseTts() else viewModel.resumeTts() },
                            onPrevious = viewModel::previousTtsSentence,
                            onNext = viewModel::nextTtsSentence,
                            onStop = viewModel::stopTts,
                            onExpand = { ttsCollapsed = false },
                            onCollapse = { ttsCollapsed = true },
                            onSettings = { sheet = ReaderSheet.TTS },
                            speed = common.ttsSpeed,
                            onSpeed = { speed -> viewModel.updateCommon { it.copy(ttsSpeed = speed) } },
                            sleepRemainingMs = sleepLeft,
                            onSleepAddFive = { viewModel.extendSleepTimerMinutes(5) },
                            onSleepOff = { viewModel.setSleepTimer(SleepTimer.OFF) },
                            onPickSentence = if (data is ReaderContent.Text) {
                                { viewModel.setPickMode("tts") }
                            } else null,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                    if (pickMode.isNotEmpty()) {
                        MiniPill(
                            Modifier.align(Alignment.CenterHorizontally),
                            backdrop = backdrop,
                            surfaceModifier = Modifier.paperPanel(paperPreview, CircleShape),
                        ) {
                            Text(
                                text = stringResource(
                                    if (pickMode == "tts") R.string.reader_pick_tts_hint else R.string.reader_pick_highlight_hint,
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(start = 14.dp, end = 6.dp),
                            )
                            GlassIconButton(onClick = viewModel::clearPickMode) {
                                Icon(Icons.Default.Stop, stringResource(CoreR.string.done))
                            }
                        }
                    }
                    if (peekMode) {
                        MiniPill(
                            Modifier.align(Alignment.CenterHorizontally),
                            backdrop = backdrop,
                            surfaceModifier = Modifier.paperPanel(paperPreview, CircleShape),
                        ) {
                            Text(
                                text = stringResource(R.string.reader_peeking_banner),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(start = 14.dp, end = 4.dp),
                            )
                            YomuTextButton(onClick = viewModel::exitPeekAndReturn) {
                                Text(stringResource(R.string.reader_peeking_return))
                            }
                        }
                    }
                    pendingChapterJump?.let { target ->
                        ChapterJumpDialog(
                            targetTitle = target.title.ifBlank { "#${target.chapter + 1}" },
                            onPeek = viewModel::confirmChapterJumpPeek,
                            onMoveProgress = viewModel::confirmChapterJumpMove,
                            onDismiss = viewModel::dismissChapterJump,
                        )
                    }
                    if (eyeReminderDue && common.eyeReminderMinutes > 0) {
                        EyeReminderOverlay(
                            intervalMinutes = common.eyeReminderMinutes,
                            onRested = viewModel::dismissEyeReminderRested,
                            onSnooze = viewModel::snoozeEyeReminder,
                        )
                    }
                    if (autoScroll) {
                        MiniPill(
                            Modifier.align(Alignment.CenterHorizontally),
                            backdrop = backdrop,
                            surfaceModifier = Modifier.paperPanel(paperPreview, CircleShape),
                        ) {
                            AnimatedCountLabel(
                                count = common.autoScrollSpeed,
                                formatted = stringResource(R.string.reader_autoscroll_speed, common.autoScrollSpeed),
                                modifier = Modifier.padding(horizontal = 12.dp),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            GlassIconButton(onClick = { viewModel.updateCommon { it.copy(autoScrollSpeed = (it.autoScrollSpeed - 5).coerceAtLeast(5)) } }) {
                                Icon(ActionIcons.Minus, stringResource(R.string.reader_autoscroll_slower))
                            }
                            GlassIconButton(onClick = { viewModel.updateCommon { it.copy(autoScrollSpeed = (it.autoScrollSpeed + 5).coerceAtMost(200)) } }) {
                                Icon(ActionIcons.Add, stringResource(R.string.reader_autoscroll_faster))
                            }
                            GlassIconButton(onClick = viewModel::stopAutoScroll) { Icon(Icons.Default.Stop, stringResource(R.string.reader_autoscroll_stop)) }
                        }
                    }
                    AnimatedVisibility(
                        visible = ocrRunning || mangaTranslateProgress != null,
                        enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(180, easing = GlassEase)),
                        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(150, easing = GlassEase)),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(bottom = if (!chrome && data is ReaderContent.Manga) 44.dp else 0.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            tonalElevation = 0.dp,
                            shadowElevation = 2.dp,
                            modifier = Modifier.padding(Dimens.s),
                        ) {
                            Row(
                                Modifier.padding(
                                    start = 16.dp,
                                    end = if (mangaTranslateProgress != null) 6.dp else 16.dp,
                                    top = 8.dp,
                                    bottom = 8.dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                ExpressiveLoadingIndicator(Modifier.size(16.dp))
                                val prog = mangaTranslateProgress
                                Text(
                                    if (prog != null) stringResource(R.string.reader_manga_translating_chapter, prog.first, prog.second)
                                    else stringResource(R.string.reader_ocr_running),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (prog != null) {
                                    GlassIconButton(onClick = viewModel::cancelMangaChapterTranslation) {
                                        Icon(ActionIcons.Close, stringResource(CoreR.string.close), Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                    resumeFrom?.let { page ->
                        AnimatedVisibility(
                            visible = seekDrag == null,
                            enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(200, easing = GlassEase)),
                            exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(180, easing = GlassEase)),
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        ) {
                            MiniPill(
                                backdrop = backdrop,
                                surfaceModifier = Modifier.paperPanel(paperPreview, CircleShape),
                            ) {
                                Text(
                                    stringResource(R.string.reader_resumed_at, page),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(start = 12.dp),
                                )
                                GlassIconButton(onClick = { resumeFrom = null }) {
                                    Icon(ActionIcons.Close, stringResource(CoreR.string.close))
                                }
                            }
                        }
                    }
                    // The result of a search stays on the page: previous / next / all results, without reopening the sheet.
                    AnimatedVisibility(
                        visible = searchState.active != null && sheet == ReaderSheet.NONE && seekDrag == null,
                        enter = if (reduceMotion) {
                            EnterTransition.None
                        } else {
                            fadeIn(tween(180, easing = GlassEase)) +
                                slideInVertically(tween(200, easing = YomuMotion.EmphasizedDecelerate)) { it / 2 }
                        },
                        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(140, easing = GlassEase)),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        SearchMatchBar(
                            state = searchState,
                            onPrev = { viewModel.stepHit(-1) },
                            onNext = { viewModel.stepHit(1) },
                            onList = { searchSeed = searchState.query; sheet = ReaderSheet.SEARCH },
                            onClose = viewModel::clearSearch,
                        )
                    }
                    val jump = jumpBack
                    AnimatedVisibility(
                        visible = chrome && data != null && jump != null && seekDrag == null,
                        enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(200, easing = GlassEase)),
                        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(150, easing = GlassEase)),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        JumpBackChip(page = jump?.page ?: 0, onBack = viewModel::jumpBack, onDismiss = viewModel::dismissJumpBack)
                    }
                }
            }
            bars.AnimatedVisibility(
                visible = { it },
                enter = if (reduceMotion) {
                    EnterTransition.None
                } else {
                    slideInVertically(tween(220, easing = YomuMotion.EmphasizedDecelerate)) { with(barDensity) { 6.dp.roundToPx() } } +
                        fadeIn(tween(220, easing = GlassEase))
                },
                exit = if (reduceMotion) {
                    ExitTransition.None
                } else {
                    slideOutVertically(tween(160, easing = YomuMotion.EmphasizedAccelerate)) { with(barDensity) { 6.dp.roundToPx() } } +
                        fadeOut(tween(160, easing = GlassEase))
                },
            ) {
                val pdfController = (data as? ReaderContent.Pdf)?.controller
                val mangaController = (data as? ReaderContent.Manga)?.controller
                val textController = (data as? ReaderContent.Text)?.controller
                val viewportBookmarkMarks by produceState(
                    emptyList<Float>(), textController, bookmarks, position.viewportSeek, textReady, chapterStarts, position.bookPages,
                ) {
                    value = if (position.viewportSeek && textReady && textController != null) {
                        textController.scrollBookmarkFractions(bookmarks.map { it.locator })
                    } else {
                        emptyList()
                    }
                }
                val spread = pdfController?.visiblePages(position.page)?.takeIf { it.first < it.last }
                    ?: mangaController?.localVisibleRange?.takeIf { it.first < it.last }
                ReaderControlsTheme(common.barsFollowPage, readingLight) {
                    Column(Modifier.fillMaxWidth()) {
                        if (canLockZoom && sheet == ReaderSheet.NONE && !quickPanel) {
                            val zoomInteraction = remember { MutableInteractionSource() }
                            val zoomTint by androidx.compose.animation.animateColorAsState(
                                targetValue = if (zoomLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                animationSpec = motionSpec(tween(YomuMotion.SELECTION_COLOR_MS, easing = GlassEase)),
                                label = "zoom-lock-tint",
                            )
                            Surface(
                                onClick = toggleZoom,
                                interactionSource = zoomInteraction,
                                shape = CircleShape,
                                color = Color.Transparent,
                                modifier = Modifier.align(Alignment.End).padding(end = Dimens.l, bottom = Dimens.s)
                                    .size(Dimens.touch)
                                    .glassFinishedPress(zoomInteraction, GlassFinishRole.Tool, backdrop?.let { GlassBackdrop.Capture(it) } ?: GlassBackdrop.AlreadyBlurred),
                            ) {
                                Box(Modifier.actionIconPress(zoomInteraction), contentAlignment = Alignment.Center) {
                                    LockLatchIcon(
                                        locked = zoomLocked,
                                        contentDescription = zoomLabel,
                                        modifier = Modifier.size(22.dp),
                                        tint = zoomTint,
                                    )
                                }
                            }
                        }
                        val focus = remember { FocusRequester() }
                        var draft by rememberSaveable { mutableStateOf("") }
                        BackHandler(typing) { typing = false }
                        SearchTransition(typing, focus, openMillis = 320, alignment = Alignment.BottomCenter) { input ->
                            if (input) {
                                val searchGlass = backdrop?.let { GlassBackdrop.Capture(it) } ?: GlassBackdrop.AlreadyBlurred
                                val submitSearch: (String) -> Unit = { q ->
                                    if (q.isNotBlank()) {
                                        typing = false
                                        searchSeed = q.trim()
                                        sheet = ReaderSheet.SEARCH
                                    }
                                }
                                CancelableSearchField(
                                    query = draft,
                                    onQueryChange = { draft = it },
                                    placeholder = stringResource(R.string.reader_search),
                                    focusRequester = focus,
                                    onCancel = { typing = false },
                                    glass = searchGlass,
                                    underlay = if (backdrop == null) {
                                        Modifier.paperPanel(paperPreview, CircleShape, readingBackground.takeIf { paperControls })
                                    } else {
                                        Modifier
                                    },
                                    trailing = if (draft.isNotBlank()) {
                                        {
                                            Box(
                                                Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .clickable(role = Role.Button) { submitSearch(draft) },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    ActionIcons.Search,
                                                    stringResource(CoreR.string.search),
                                                    Modifier.size(20.dp),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    onSearch = submitSearch,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .imePadding()
                                        .padding(horizontal = Dimens.l, vertical = Dimens.s),
                                )
                            } else ReaderBottomBar(
                                navLabels = navLabels,
                                backdrop = backdrop,
                                paper = readingBackground.takeIf { paperControls },
                                preview = paperPreview,
                                position = position,
                                marks = if (position.viewportSeek) viewportBookmarkMarks else remember(bookmarks) { bookmarks.map { it.locator.totalProgression } },
                                chapterMarks = chapterStarts,
                                isText = data is ReaderContent.Text,
                                pageArrows = pdfController != null || (data is ReaderContent.Manga && !viewModel.isOnline),
                                isOnlineManga = data is ReaderContent.Manga && viewModel.isOnline,
                                spread = spread,
                                reversed = data is ReaderContent.Manga && mangaSettings.direction == MangaDirection.RTL,
                                canPrev = pdfController?.canTurnPage(false) ?: (position.chapter > 0 || hasPrev),
                                canNext = pdfController?.canTurnPage(true) ?: (position.chapter < position.chapterCount - 1 || hasNext),
                                cpm = cpm,
                                onDrag = { seekDrag = it },
                                onPanelTop = { seekPanelTop = it },
                                onSliderBounds = { bottomSliderBounds = it },
                                onSeek = viewModel::seekTotal,
                                onSeekFailed = { scope.launch { snackbar.showSnackbar(resources.getString(R.string.reader_seek_failed)) } },
                                onGoToPage = { jumpMode = it },
                                onPrevChapter = viewModel::prevChapter,
                                onNextChapter = viewModel::nextChapter,
                                bookmarked = bookmarkedHere,
                                autoScroll = autoScroll,
                                actions = barActions,
                                moreExpanded = sheet == ReaderSheet.MORE,
                                onMore = { sheet = ReaderSheet.MORE },
                                onBarAction = { action ->
                                    when (action) {
                                        ReaderBarAction.CHAPTERS -> sheet = ReaderSheet.TOC
                                        ReaderBarAction.SEARCH -> { draft = searchState.query; typing = true }
                                        ReaderBarAction.DISPLAY -> quickPanel = !quickPanel
                                        ReaderBarAction.BOOKMARK -> { haptic.perform(); viewModel.toggleBookmark() }
                                        ReaderBarAction.AUTOSCROLL -> { viewModel.toggleAutoScroll(); viewModel.chromeVisible.value = false }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // ---------------------------------------------------------------- overlays
        val sel = selection
        var radialSelectionOverride by remember(sel?.text) { mutableStateOf(false) }
        if (sel != null && noteFor == null && lookup == null && translateText == null) {
            val currentColor = sel.highlightId?.let { id -> highlights.firstOrNull { it.id == id }?.color }
            ReaderControlsTheme(onPaper = common.barsFollowPage, light = readingLight) {
                SelectionMenu(
                    style = if (radialSelectionOverride) QuickMenuStyle.RADIAL else selectionMenuStyle,
                    anchor = sel.anchor,
                    actions = actions,
                    customActions = selectionCustomActions,
                    currentColor = currentColor,
                    onHighlight = { color, style -> haptic.perform(); viewModel.highlight(color, style) },
                    onAction = { onAction(it, sel) },
                    onCustom = { runCustom(it, sel.text) },
                    onDelete = sel.highlightId?.let { { viewModel.deleteHighlight() } },
                    onDismiss = { radialSelectionOverride = false; viewModel.clearSelection() },
                    onOpenRadial = { radialSelectionOverride = true },
                )
            }
        }
        pageMenu?.let { req ->
            ReaderControlsTheme(onPaper = common.barsFollowPage, light = readingLight) {
                QuickActionMenu(
                    radial = pageMenuStyle == QuickMenuStyle.RADIAL,
                    anchor = req.anchor,
                    items = pageMenuEntries,
                    onDismiss = { viewModel.pageMenu.value = null },
                    title = stringResource(R.string.reader_page_n, req.page + 1),
                    dragSelect = radialWheel.dragSelect,
                    state = pageMenuWheel,
                    backdrop = backdrop,
                )
            }
        }
    }

    if (chrome && quickPanel && data != null) {
        // Keep outside taps modal, but show the actual paper colour and brightness while adjusting them.
        YomuSheet(onDismiss = { quickPanel = false }, previewBackground = readingBackground) {
            CompositionLocalProvider(LocalSettingsStyle provides true) { displayControls() }
        }
    }

    noteFor?.let { sel ->
        val key = remember(sel) { viewModel.noteDraftKey(sel) }
        NoteDialog(
            initial = remember(sel) { viewModel.noteOfSelection(sel).orEmpty() },
            quote = sel.text,
            draft = remember(key) { viewModel.noteDraft(key) },
            onDraft = { viewModel.saveNoteDraft(sel, it) },
            onSave = { viewModel.saveNote(sel, it) },
            onDelete = sel.highlightId?.let { id ->
                {
                    viewModel.discardNoteDraft(key)
                    viewModel.deleteHighlight(id)
                    noteFor = null
                }
            },
            onDismiss = { noteFor = null; viewModel.clearSelection() },
        )
    }

    pageNote?.let { target ->
        NoteDialog(
            initial = "",
            quote = null,
            draft = remember(target) { viewModel.pageNoteDraft(target) },
            onDraft = { viewModel.savePageNoteDraft(target, it) },
            onSave = { viewModel.addPageNote(target, it) },
            onDelete = null,
            onDismiss = { pageNote = null },
        )
    }

    lookup?.let { req ->
        val wordVm: WordLookupViewModel = koinViewModel()
        LaunchedEffect(req) { wordVm.lookup(req) }
        WordPopup(
            viewModel = wordVm,
            anchor = lookupAnchor,
            onDismiss = { lookup = null; viewModel.clearSelection() },
            onTranslate = { lookup = null; viewModel.translateText.value = it },
            onOpenDictionary = { lookup = null; viewModel.clearSelection(); onOpenDictionary(it) },
            onHighlight = if (selection != null && viewModel.bookId > 0) {
                {
                    viewModel.highlight(HighlightColor.YELLOW, HighlightStyle.HIGHLIGHT)
                    lookup = null
                }
            } else null,
            onSearchWeb = { query ->
                lookup = null
                viewModel.clearSelection()
                Share.openUrl(context, webSearchUrl(query))
            },
        )
    }

    translateText?.let { text ->
        val trVm: TranslationViewModel = koinViewModel()
        TranslationSheet(
            viewModel = trVm,
            text = text,
            sourceLang = bookLang,
            bookId = viewModel.bookId.takeIf { it > 0 },
            retainHonorifics = retainHonorifics,
            onDismiss = { viewModel.translateText.value = null; viewModel.clearSelection() },
            onSaveWord = { term, translated, lang -> viewModel.saveWord(term, translated, lang) },
            onOpenPacks = onOpenPacks,
        )
    }

    if (showTranslationSettings) {
        val trMode by viewModel.translationMode.collectAsStateWithLifecycle()
        val trEngine by viewModel.onlineEngine.collectAsStateWithLifecycle()
        val trTarget by viewModel.targetLanguage.collectAsStateWithLifecycle()
        val trCtx by viewModel.translationContext.collectAsStateWithLifecycle()
        var draftMode by remember(trMode) { mutableStateOf(trMode) }
        var draftEngine by remember(trEngine) { mutableStateOf(trEngine) }
        var draftTarget by remember(trTarget) { mutableStateOf(trTarget) }
        var draftOcr by remember(ocrLanguage) { mutableStateOf(ocrLanguage) }
        var draftCtx by remember(trCtx) { mutableStateOf(trCtx) }
        YomuSheet(onDismiss = { showTranslationSettings = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.l, vertical = Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Text(
                    stringResource(R.string.reader_translation_settings),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(stringResource(R.string.reader_tr_engine), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilterChipsRow(
                    listOf(
                        ChipItem("Google", draftEngine == "google" && draftMode != app.yomu.domain.translation.TranslationMode.OFFLINE_ONLY, { draftEngine = "google"; draftMode = app.yomu.domain.translation.TranslationMode.ONLINE_ONLY }),
                        ChipItem("DeepL", draftEngine == "deepl" && draftMode != app.yomu.domain.translation.TranslationMode.OFFLINE_ONLY, { draftEngine = "deepl"; draftMode = app.yomu.domain.translation.TranslationMode.ONLINE_ONLY }),
                        ChipItem("LLM / AI", draftEngine == "llm" && draftMode != app.yomu.domain.translation.TranslationMode.OFFLINE_ONLY, { draftEngine = "llm"; draftMode = app.yomu.domain.translation.TranslationMode.ONLINE_ONLY }),
                        ChipItem("ML Kit", draftMode == app.yomu.domain.translation.TranslationMode.OFFLINE_ONLY, { draftMode = app.yomu.domain.translation.TranslationMode.OFFLINE_ONLY }),
                        ChipItem("Libre", draftEngine == "libre" && draftMode != app.yomu.domain.translation.TranslationMode.OFFLINE_ONLY, { draftEngine = "libre"; draftMode = app.yomu.domain.translation.TranslationMode.ONLINE_ONLY }),
                    ),
                    contentPadding = PaddingValues(0.dp),
                )
                Text(stringResource(R.string.reader_tr_target_lang), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilterChipsRow(
                    listOf("ru" to "Русский", "en" to "English", "uk" to "Українська", "de" to "Deutsch", "fr" to "Français", "es" to "Español", "ja" to "日本語").map { (code, name) ->
                        ChipItem(name, draftTarget.equals(code, ignoreCase = true), { draftTarget = code })
                    },
                    contentPadding = PaddingValues(0.dp),
                )
                if (data is ReaderContent.Manga) {
                    Text(stringResource(R.string.reader_manga_ocr_lang, draftOcr.uppercase()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilterChipsRow(
                        listOf("ja" to "日本語", "zh" to "中文", "ko" to "한국어", "latin" to "Latin").map { (code, name) ->
                            ChipItem(name, draftOcr == code, { draftOcr = code })
                        },
                        contentPadding = PaddingValues(0.dp),
                    )
                }
                Text(stringResource(R.string.reader_tr_context_label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                app.yomu.core.ui.components.GlassTextField(
                    value = draftCtx,
                    onValueChange = { draftCtx = it },
                    placeholder = { Text(stringResource(R.string.reader_tr_context_hint)) },
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                app.yomu.core.ui.components.GlassButton(
                    accent = true,
                    onClick = {
                        viewModel.updateTranslationSettings(
                            mode = draftMode,
                            engine = draftEngine,
                            targetLang = draftTarget,
                            ocrLang = draftOcr,
                            contextNote = draftCtx,
                            retranslateVisible = data is ReaderContent.Manga,
                        )
                        showTranslationSettings = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(if (data is ReaderContent.Manga) R.string.reader_tr_apply_retranslate else CoreR.string.save))
                }
                Spacer(Modifier.height(Dimens.m))
            }
        }
    }

    pendingConsent?.let { request ->
        CloudTranslationConsentDialog(
            request = request,
            onApprove = { viewModel.approveConsent(request, it) },
            onDismiss = viewModel::dismissConsent,
        )
    }

    val markedPages = remember(bookmarks) { bookmarks.map { it.locator.chapter }.toSet() }
    when (sheet) {
        ReaderSheet.NONE -> Unit
        ReaderSheet.TOC -> TocSheet(
            toc = toc,
            currentChapter = position.chapter,
            bookmarks = bookmarks,
            highlights = highlights,
            onToc = { viewModel.goToToc(it); sheet = ReaderSheet.NONE },
            onLocator = { viewModel.goToLocator(it); sheet = ReaderSheet.NONE },
            onDeleteBookmark = viewModel::deleteBookmark,
            onOpenAll = if (viewModel.bookId > 0) ({ sheet = ReaderSheet.NONE; onOpenAnnotations(viewModel.bookId) }) else null,
            onDismiss = { sheet = ReaderSheet.NONE },
        )
        ReaderSheet.SEARCH -> {
            SearchSheet(
                state = searchState,
                initial = searchSeed.ifBlank { searchState.query },
                onSearch = viewModel::search,
                onHit = { viewModel.openHit(it); sheet = ReaderSheet.NONE },
                onDismiss = { sheet = ReaderSheet.NONE; searchSeed = "" },
                onClear = viewModel::clearSearch,
            )
        }
        ReaderSheet.JUMPS -> RecentJumpsSheet(
            history = jumpHistory,
            onOpen = { viewModel.openJump(it); sheet = ReaderSheet.NONE },
            onDismiss = { sheet = ReaderSheet.NONE },
        )
        ReaderSheet.SETTINGS -> data?.let { c ->
            ReaderSettingsSheet(
                viewModel, c, textSettings, mangaSettings, pdfSettings, common, perBook, wordTapSetting,
                onDismiss = { sheet = ReaderSheet.NONE },
                previewText = readerText,
                previewSnippet = previewSnippet,
            )
        }
        ReaderSheet.TTS -> TtsSheet(viewModel, common, onDismiss = { sheet = ReaderSheet.NONE })
        ReaderSheet.MORE -> YomuSheet(onDismiss = { sheet = ReaderSheet.NONE }) {
            SheetTitle(stringResource(R.string.reader_tools))
            CompositionLocalProvider(LocalSettingsStyle provides true) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    moreMenu { sheet = ReaderSheet.NONE }
                }
            }
        }
        ReaderSheet.PAGES -> when (val c = data) {
            is ReaderContent.Pdf -> PagesSheet(
                count = c.controller.pageCount,
                current = position.page,
                onPick = { viewModel.goToPage(it + 1); sheet = ReaderSheet.NONE },
                onDismiss = { sheet = ReaderSheet.NONE },
                marked = markedPages,
                export = pageBatchExport,
                onStartSelection = viewModel::clearPageBatchResult,
                onExport = exportPages,
            ) { index -> PdfPageThumb(c.controller, index) }
            is ReaderContent.Manga -> PagesSheet(
                count = c.controller.localCount,
                current = position.page,
                onPick = { viewModel.goToPage(it + 1); sheet = ReaderSheet.NONE },
                onDismiss = { sheet = ReaderSheet.NONE },
                marked = if (viewModel.isOnline) emptySet() else markedPages,
                chapter = chapterId,
                export = pageBatchExport,
                onStartSelection = viewModel::clearPageBatchResult,
                onExport = exportPages,
            ) { index ->
                MangaPageThumb(
                    c.controller,
                    c.controller.globalOfCurrent(index),
                    previewOnly = app.yomu.core.network.DataSaver.active,
                )
            }
            else -> Unit
        }
    }

    footnote?.let { html -> FootnoteDialog(html) { viewModel.footnote.value = null } }
    image?.let { model -> ImageViewerDialog(model) { viewModel.image.value = null } }
    if (passwordNeeded) PasswordDialog(onSubmit = viewModel::submitPassword, onDismiss = onBack)
    if (data != null) jumpMode?.let { mode ->
        GoToPageDialog(
            initialMode = mode,
            reverseThumbnails = data is ReaderContent.Manga &&
                (mangaSettings.direction == MangaDirection.RTL) != (LocalLayoutDirection.current == LayoutDirection.Rtl),
            thumbnail = when (val book = data) {
                is ReaderContent.Manga -> { index ->
                    MangaPageThumb(book.controller, book.controller.globalOfCurrent(index), previewOnly = true)
                }
                is ReaderContent.Pdf -> { index -> PdfPageThumb(book.controller, index) }
                else -> null
            },
            onHistory = if (jumpHistory.isEmpty()) null else {
                { jumpMode = null; sheet = ReaderSheet.JUMPS }
            },
            page = position.bookPage,
            pages = position.bookPages.coerceAtLeast(1),
            approximate = position.approximate,
            percent = (position.seekFraction * 100).toInt().coerceIn(0, 100),
            onPage = { viewModel.goToPage(it); jumpMode = null },
            onPercent = { viewModel.seekTotal(it); jumpMode = null },
            onDismiss = { jumpMode = null },
        )
    }
}

@Composable
private fun ReaderControlsTheme(onPaper: Boolean, light: Boolean, content: @Composable () -> Unit) {
    if (onPaper) {
        YomuTheme(LocalThemeConfig.current, forceDark = !light) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
        }
    } else if (light == isDarkScheme()) {
        // Keep the page visible between controls. Only the glass gets the app's backing.
        val backing = MaterialTheme.colorScheme.background.copy(alpha = 0.64f)
        CompositionLocalProvider(LocalGlassBacking provides backing, content = content)
    } else {
        content()
    }
}

@Composable
internal fun ReaderBarSurface(
    backdrop: HazeState?,
    transparent: Boolean = backdrop != null,
    paper: Color = Color.Transparent,
    preview: PaperPreview? = null,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dim = LocalDimTopBars.current
    Surface(
        color = if (transparent) Color.Transparent else if (dim) colors.surfaceContainer else colors.background,
        contentColor = colors.onSurface,
        tonalElevation = if (transparent || !dim) 0.dp else 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        // Fade the blur below the buttons. Keep the document colour independent of the app theme.
        val edge = when {
            !transparent -> Modifier
            backdrop == null -> Modifier.paperEdge(preview, paper, dim)
            else -> {
                val base = if (paper == Color.Transparent) colors.background else paper
            val edgeMask = remember { Brush.verticalGradient(0.76f to Color.Black, 1f to Color.Transparent) }
                Modifier.hazeEffect(backdrop) {
                    backgroundColor = base
                    blurRadius = 22.dp
                    mask = edgeMask
                tints = if (dim) listOf(HazeTint(base.copy(alpha = 0.32f))) else emptyList()
                fallbackTint = HazeTint(base.copy(alpha = if (dim) 0.48f else 0.22f))
                    noiseFactor = 0f
                }
            }
        }
        Box(
            edge
                .padding(bottom = if (transparent) Dimens.l else 0.dp),
        ) { content() }
    }
}

@Composable
internal fun ReaderTopBar(
    backdrop: HazeState?,
    transparent: Boolean,
    paper: Color,
    preview: PaperPreview?,
    title: String,
    subtitle: String?,
    bookmarked: Boolean,
    onBack: () -> Unit,
    onBookmark: () -> Unit,
) {
    ReaderBarSurface(backdrop, transparent, paper, preview) {
        val subtitleText = subtitle?.takeIf { it.isNotBlank() && !title.trim().contains(it.trim(), ignoreCase = true) }
        Row(
            Modifier.fillMaxWidth().topBarRow(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            val backMotion = rememberActionMotion()
            GlassIconButton(onClick = { backMotion.play(); onBack() }) {
                Icon(
                    ActionIcons.Back,
                    stringResource(CoreR.string.back),
                    Modifier.graphicsLayer { translationX = (-3).dp.toPx() * backMotion.progress },
                )
            }
            if (transparent) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    Column(
                        Modifier
                            .heightIn(min = 40.dp)
                            .glassBarControl(remember { MutableInteractionSource() }, GlassFinishRole.Tool)
                            .padding(horizontal = Dimens.m, vertical = if (subtitleText != null) 5.dp else 8.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            title,
                            style = if (subtitleText != null) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitleText != null) MotionContent(
                            subtitleText, label = "chapter-name",
                        ) { chapter ->
                            Text(
                                chapter,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                Column(
                    Modifier.weight(1f).padding(horizontal = Dimens.xs),
                ) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (subtitleText != null) MotionContent(
                        subtitleText, label = "chapter-name",
                    ) { chapter ->
                        Text(
                            chapter,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            val bookmarkLabel =
                stringResource(if (bookmarked) R.string.reader_remove_bookmark else R.string.reader_add_bookmark)
            GlassIconButton(onClick = onBookmark, modifier = Modifier.semantics { stateDescription = bookmarkLabel }) {
                BookmarkAnimatedIcon(
                    bookmarked = bookmarked,
                    contentDescription = bookmarkLabel,
                    tint = if (bookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ReaderBottomBar(
    navLabels: Boolean,
    backdrop: HazeState?,
    paper: Color?,
    preview: PaperPreview?,
    position: ReaderPosition,
    marks: List<Float>,
    /** Chapter boundaries on the slider, 0..1 of the book. */
    chapterMarks: List<Float>,
    isText: Boolean,
    pageArrows: Boolean,
    isOnlineManga: Boolean,
    spread: IntRange?,
    /** Right-to-left manga: the slider starts on the right, like the pages. */
    reversed: Boolean,
    canPrev: Boolean,
    canNext: Boolean,
    cpm: Float,
    onDrag: (Float?) -> Unit,
    onPanelTop: (Float) -> Unit,
    onSliderBounds: (Rect) -> Unit,
    onSeek: (Float) -> Unit,
    onSeekFailed: () -> Unit,
    onGoToPage: (JumpMode) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    bookmarked: Boolean,
    autoScroll: Boolean,
    actions: List<ReaderBarAction>,
    moreExpanded: Boolean,
    onMore: () -> Unit,
    onBarAction: (ReaderBarAction) -> Unit,
) {
    val material = when {
        backdrop != null -> GlassBackdrop.Capture(backdrop)
        paper != null -> GlassBackdrop.AlreadyBlurred
        else -> GlassBackdrop.Solid
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(top = Dimens.xs, bottom = Dimens.m),
        contentAlignment = Alignment.Center,
    ) {
        val margin = FloatingNavBarDefaults.sideMargin(maxWidth, hasRoundAction = true)
        Column(
            Modifier.padding(horizontal = margin).widthIn(max = FloatingNavBarDefaults.maxWidth).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            val panelOrigin = remember { mutableStateOf(Offset.Zero) }
            val sliderBounds = remember { mutableStateOf(Rect.Zero) }
            val showLabels = navLabels && actions.size <= 3 && LocalDensity.current.fontScale < 1.35f
            val diameter = FloatingNavBarDefaults.pillHeight(navLabels)
            LiquidActionDock(
                diameter = diameter,
                backdrop = material,
                onAction = onMore,
                action = { MoreActionIcon(expanded = moreExpanded, contentDescription = stringResource(CoreR.string.more)) },
                underlay = Modifier.paperPanel(preview, CircleShape, paper),
                panelShape = MaterialTheme.shapes.extraLarge,
                panelSpacing = Dimens.s,
                panelUnderlay = Modifier.paperPanel(preview, MaterialTheme.shapes.extraLarge, paper),
                panelModifier = Modifier.onGloballyPositioned {
                    val bounds = it.boundsInRoot()
                    panelOrigin.value = bounds.topLeft
                    onPanelTop(bounds.top)
                },
                panelAccept = { point ->
                    position.bookPages <= 1 || !sliderBounds.value.contains(panelOrigin.value + point)
                },
                panel = {
                    Column(
                        Modifier.fillMaxWidth()
                            // Taps between tools must not turn the page underneath the floating dock.
                            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    ) {
                var dragging by remember { mutableStateOf<Float?>(null) }
                var pending by remember { mutableStateOf<PendingReaderSeek?>(null) }
                val interactionSource = remember { MutableInteractionSource() }
                val reportDrag by rememberUpdatedState(onDrag)
                val seekFailed by rememberUpdatedState(onSeekFailed)
                LaunchedEffect(interactionSource) {
                    interactionSource.interactions.collect {
                        if (it is DragInteraction.Cancel) {
                            dragging = null
                            reportDrag(null)
                        }
                    }
                }
                DisposableEffect(Unit) { onDispose { reportDrag(null) } }
                LaunchedEffect(pending) {
                    if (pending != null) {
                        delay(3_000)
                        pending = null
                        seekFailed()
                    }
                }
                LaunchedEffect(pending, position.seekFraction, position.seekPageCount) {
                    val target = pending?.fraction ?: return@LaunchedEffect
                    val tolerance = if (position.seekPageCount > 0) 0.0001f else 0.02f
                    if (kotlin.math.abs(position.seekFraction - target) <= tolerance) pending = null
                }
                val targetFraction = (dragging ?: pending?.fraction ?: position.seekFraction).coerceIn(0f, 1f)
                val animatedFraction by animateFloatAsState(
                    targetValue = targetFraction,
                    animationSpec = spring(dampingRatio = 1f, stiffness = 420f),
                    label = "reader-seek-smooth",
                )
                val shown = if (dragging != null || LocalReduceMotion.current) targetFraction else animatedFraction
                val percent = (targetFraction * 100).toInt().coerceIn(0, 100)
                val progressLabel = stringResource(R.string.reader_progress_percent, percent)
                val scopeLabel = if (isOnlineManga) stringResource(R.string.reader_chapter_progress, percent) else progressLabel
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val prevMotion = rememberActionMotion()
                    GlassIconButton(onClick = { prevMotion.play(); onPrevChapter() }, enabled = canPrev) {
                        Icon(Icons.Default.SkipPrevious, stringResource(if (pageArrows) R.string.reader_prev_page else R.string.reader_prev_chapter),
                            Modifier.graphicsLayer { translationX = (-3).dp.toPx() * prevMotion.progress },
                        )
                    }
                    Row(
                        Modifier.weight(1f).padding(horizontal = Dimens.s),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (position.bookPages > 0) {
                            val numberAlpha = animateFloatAsState(
                                if (dragging == null) 1f else 0f, motionSpec(tween(if (dragging == null) 160 else 80)),
                                label = "seek-number",
                            )
                            PageChip(
                                position.bookPage, position.bookPages, position.approximate, { onGoToPage(JumpMode.PAGE) },
                                modifier = Modifier.weight(1f, fill = false).graphicsLayer { alpha = numberAlpha.value }, spread = spread,
                            )
                        } else {
                            Text(
                                stringResource(R.string.reader_page_of, position.page + 1, position.pages.coerceAtLeast(1)),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f, fill = false),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (position.bookPages > 1) {
                            val action = stringResource(R.string.reader_go_to_percent)
                            ReaderPositionButton(
                                onClick = { onGoToPage(JumpMode.PERCENT) },
                                modifier = Modifier.semantics { contentDescription = action },
                            ) {
                                AnimatedCountLabel(
                                    count = percent,
                                    formatted = scopeLabel,
                                    modifier = Modifier.widthIn(min = Dimens.touch).padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center),
                                )
                            }
                        } else {
                            Text(scopeLabel, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                    }
                    val nextMotion = rememberActionMotion()
                    GlassIconButton(onClick = { nextMotion.play(); onNextChapter() }, enabled = canNext) {
                        Icon(Icons.Default.SkipNext, stringResource(if (pageArrows) R.string.reader_next_page else R.string.reader_next_chapter),
                            Modifier.graphicsLayer { translationX = (3).dp.toPx() * nextMotion.progress },
                        )
                    }
                }
                if (position.bookPages > 1) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        if (chapterMarks.isNotEmpty()) {
                            // Chapter starts, so the book's structure is visible on the track.
                            val tick = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            Canvas(Modifier.matchParentSize().padding(horizontal = 10.dp)) {
                                val w = 1.dp.toPx()
                                // Dense chapter ticks should not merge into an opaque strip.
                                if (chapterMarks.size * 8.dp.toPx() > size.width) return@Canvas
                                var last = Float.NaN
                                chapterMarks.forEach { m ->
                                    val x = size.width * m.coerceIn(0f, 1f).let { if (reversed) 1f - it else it }
                                    if (last.isNaN() || kotlin.math.abs(x - last) >= 6.dp.toPx()) {
                                        drawRect(tick, topLeft = Offset(x - w / 2, size.height / 2 - 6.dp.toPx()), size = Size(w, 12.dp.toPx()))
                                        last = x
                                    }
                                }
                            }
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides if (reversed) LayoutDirection.Rtl else LocalLayoutDirection.current) {
                            ExpressiveSlider(
                                value = shown,
                                valueRange = 0f..1f,
                                valueLabel = { scopeLabel },
                                showValueBadge = false,
                                onValueChange = { dragging = it; onDrag(it) },
                                onValueChangeFinished = {
                                    val v = dragging
                                    dragging = null
                                    if (v != null) {
                                        val target = if (position.seekPageCount > 0) {
                                            pageSeekFraction(pageAtSeekFraction(v, position.seekPageCount), position.seekPageCount)
                                        } else {
                                            v
                                        }
                                        pending = PendingReaderSeek(target)
                                        onSeek(target)
                                    }
                                    onDrag(null)
                                },
                                interactionSource = interactionSource,
                                modifier = Modifier.fillMaxWidth()
                                    .onGloballyPositioned {
                                        sliderBounds.value = it.boundsInRoot()
                                        onSliderBounds(sliderBounds.value)
                                    }
                                    .semantics { contentDescription = scopeLabel },
                            )
                        }
                        if (marks.isNotEmpty()) {
                            // Bookmarks as small ticks above the track.
                            val tick = MaterialTheme.colorScheme.tertiary
                            Canvas(Modifier.matchParentSize().padding(horizontal = 10.dp)) {
                                val w = 3.dp.toPx()
                                val h = 8.dp.toPx()
                                marks.forEach { m ->
                                    val x = size.width * m.coerceIn(0f, 1f).let { if (reversed) 1f - it else it }
                                    drawRect(tick, topLeft = Offset(x - w / 2, 2.dp.toPx()), size = Size(w, h))
                                }
                            }
                        }
                    }
                }
                // Chapter and page details of a book; comics and PDFs have the page chip above and no chapter of their own.
                if (isText) {
                    val chapterMin = (position.charsLeftInChapter / cpm.coerceAtLeast(1f)).toInt()
                    val info = buildList {
                        val minutesLeft = (position.charsLeftInBook / cpm.coerceAtLeast(1f)).toInt()
                        if (minutesLeft in 1..6000) add(stringResource(R.string.reader_left_book, formatMinutes(minutesLeft)))
                        if (position.chapterCount > 1) add(stringResource(R.string.reader_chapter_of, position.chapter + 1, position.chapterCount))
                        if (position.pages > 1) add(stringResource(R.string.reader_page_in_chapter, position.page + 1, position.pages))
                        if (position.charsLeftInChapter > 0 && position.chapterCount > 1) {
                            add(stringResource(R.string.reader_left_chapter, formatMinutes(chapterMin)))
                        }
                    }.joinToString(" · ")
                    if (info.isNotEmpty()) {
                        Text(info, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.s).padding(bottom = Dimens.s),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
                },
            ) {
                BoxWithConstraints(
                    Modifier.fillMaxWidth().height(diameter).padding(horizontal = Dimens.xs),
                ) {
                    val itemWidth = (maxWidth / actions.size).coerceAtLeast(Dimens.touch)
                    val canScrub = actions.size > 1 && maxWidth >= Dimens.touch * actions.size
                    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                    val haptic = rememberHaptic()
                    val latestActions by rememberUpdatedState(actions)
                    val latestOnBarAction by rememberUpdatedState(onBarAction)
                    var scrubIndex by remember(actions.size) { mutableStateOf<Int?>(null) }
                    val pillX by animateFloatAsState(
                        targetValue = (scrubIndex ?: 0).toFloat(),
                        animationSpec = motionSpec(YomuMotion.navBarSpring()),
                        label = "reader-dock-scrub-x",
                    )
                    val pillAlpha by animateFloatAsState(
                        targetValue = if (scrubIndex != null) 1f else 0f,
                        animationSpec = motionSpec(tween(140, easing = GlassEase)),
                        label = "reader-dock-scrub-alpha",
                    )
                    val pillWidthPx = with(LocalDensity.current) { itemWidth.toPx() }
                    val selectionColor = MaterialTheme.colorScheme.glassSelection()
                    val dockScroll = rememberScrollState()
                    Box(
                        Modifier
                            .height(diameter)
                            .let { base ->
                                if (!canScrub) {
                                    base
                                } else {
                                    base.pointerInput(actions.size, rtl) {
                                        val slop = viewConfiguration.touchSlop
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                            var scrubbing = false
                                            var lastIdx = -1
                                            fun slotAt(x: Float): Int {
                                                val count = latestActions.size.coerceAtLeast(1)
                                                val slot = (size.width.toFloat() / count).coerceAtLeast(1f)
                                                val relX = if (rtl) size.width - x else x
                                                return (relX / slot).toInt().coerceIn(0, count - 1)
                                            }
                                            try {
                                                while (true) {
                                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!change.pressed) {
                                                        if (scrubbing) {
                                                            change.consume()
                                                            val idx = scrubIndex
                                                            scrubIndex = null
                                                            if (idx != null) {
                                                                latestActions.getOrNull(idx)?.let { action ->
                                                                    haptic.perform()
                                                                    latestOnBarAction(action)
                                                                }
                                                            }
                                                        }
                                                        break
                                                    }
                                                    val dx = change.position.x - down.position.x
                                                    val dy = change.position.y - down.position.y
                                                    if (!scrubbing) {
                                                        if (kotlin.math.abs(dy) > slop && kotlin.math.abs(dy) > kotlin.math.abs(dx)) {
                                                            break
                                                        }
                                                        if (kotlin.math.abs(dx) >= slop && kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
                                                            scrubbing = true
                                                            val idx = slotAt(change.position.x)
                                                            lastIdx = idx
                                                            scrubIndex = idx
                                                            haptic.tick()
                                                        }
                                                    }
                                                    if (scrubbing) {
                                                        change.consume()
                                                        val idx = slotAt(change.position.x)
                                                        if (idx != lastIdx) {
                                                            lastIdx = idx
                                                            scrubIndex = idx
                                                            haptic.tick()
                                                        }
                                                    }
                                                }
                                            } finally {
                                                scrubIndex = null
                                            }
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (canScrub) {
                            Box(
                                Modifier
                                    .size(width = itemWidth, height = diameter - Dimens.s)
                                    .graphicsLayer {
                                        translationX = (if (rtl) -1f else 1f) * pillX * pillWidthPx
                                        alpha = pillAlpha
                                    }
                                    .clip(CircleShape)
                                    .background(selectionColor, CircleShape),
                            )
                        }
                        Row(
                            Modifier.height(diameter).horizontalScroll(dockScroll),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            actions.forEach { action ->
                                val label = stringResource(action.label(bookmarked, autoScroll))
                                ChromeButton(
                                    action = action,
                                    icon = action.icon(bookmarked, autoScroll),
                                    bookmarked = bookmarked,
                                    autoScroll = autoScroll,
                                    label = label,
                                    caption = if (action == ReaderBarAction.SEARCH) stringResource(CoreR.string.search) else label,
                                    showLabel = showLabels,
                                    onClick = { onBarAction(action) },
                                    modifier = Modifier.size(width = itemWidth, height = diameter - Dimens.s),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun formatMinutes(min: Int): String =
    if (min >= 60) stringResource(R.string.reader_hours_minutes, min / 60, min % 60) else stringResource(R.string.reader_minutes, min.coerceAtLeast(1))

@Composable
private fun ChromeButton(
    action: ReaderBarAction,
    icon: ImageVector,
    bookmarked: Boolean,
    autoScroll: Boolean,
    label: String,
    caption: String,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val feedback = rememberActionMotion()
    var tapTrigger by remember { mutableStateOf(0) }
    PulseClickable(
        onClick = { tapTrigger += 1; feedback.play(); onClick() },
        modifier = modifier.clip(CircleShape).semantics { contentDescription = label },
        shape = CircleShape,
        scaleOnPress = true,
    ) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val iconSize = FloatingNavBarDefaults.iconSize(showLabel)
            when (action) {
                ReaderBarAction.DISPLAY -> SettingsGearSpinIcon(trigger = tapTrigger, modifier = Modifier.size(iconSize))
                ReaderBarAction.CHAPTERS -> TocSpreadIcon(trigger = tapTrigger, modifier = Modifier.size(iconSize))
                ReaderBarAction.BOOKMARK -> BookmarkAnimatedIcon(
                    bookmarked = bookmarked,
                    modifier = Modifier.size(iconSize),
                    tint = if (bookmarked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                )
                ReaderBarAction.AUTOSCROLL -> AutoScrollIcon(
                    active = autoScroll,
                    modifier = Modifier.size(iconSize),
                    tint = if (autoScroll) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                )
                ReaderBarAction.SEARCH -> SearchLensNudgeIcon(trigger = tapTrigger, modifier = Modifier.size(iconSize))
            }
            if (showLabel) {
                Spacer(Modifier.height(2.dp))
                Text(
                    caption, modifier = Modifier.clearAndSetSemantics {}, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun MoreGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    PreferenceHeader(title)
    SettingsGroup(content = content)
}

@Composable
private fun MoreAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    PreferenceItem(title = label, icon = icon, onClick = onClick)
}

private class PendingReaderSeek(val fraction: Float)

@Composable
private fun AnchoredSeekPreview(
    preview: SeekPreview,
    fraction: Float,
    thumbnail: File?,
    track: Rect,
    viewport: Rect,
    panelTop: Float?,
    vertical: Boolean,
    reversed: Boolean,
    modifier: Modifier,
) {
    Layout(
        content = { SeekPreviewCard(preview, fraction, thumbnail = thumbnail) },
        modifier = modifier,
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val gap = 8.dp.roundToPx()
        val trackOnLeft = track.center.x <= viewport.center.x
        val innerEdge = ((if (trackOnLeft) track.right else track.left) - viewport.left).toInt()
        val sideRoom = if (trackOnLeft) width - innerEdge else innerEdge
        val availableWidth = if (vertical) sideRoom else width
        val availableHeight = if (vertical) height else seekPreviewRoom(track.top, panelTop, viewport.top)
        val card = measurables.single().measure(
            constraints.copy(
                minWidth = 0,
                minHeight = 0,
                maxWidth = (availableWidth - gap * 2).coerceIn(0, width),
                maxHeight = (availableHeight - gap * 2).coerceIn(0, height),
            ),
        )
        val x: Int
        val y: Int
        if (vertical) {
            val inset = 8.dp.toPx() + 10f
            val thumb = seekTrackPoint(track.top + inset, track.bottom - inset, fraction, false)
            x = (if (trackOnLeft) innerEdge + gap else innerEdge - gap - card.width)
                .coerceIn(0, width - card.width)
            y = seekPreviewOffset((thumb - viewport.top).toInt(), card.height, height, gap)
        } else {
            val inset = 10.dp.toPx().coerceAtMost(track.width / 2f)
            val thumb = seekTrackPoint(track.left + inset, track.right - inset, fraction, reversed)
            x = seekPreviewOffset((thumb - viewport.left).toInt(), card.width, width, gap)
            y = (availableHeight - gap - card.height).coerceIn(0, height - card.height)
        }
        layout(width, height) { card.place(x, y) }
    }
}

@Composable
private fun MiniPill(
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
    surfaceModifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val finishBackdrop = backdrop?.let { GlassBackdrop.Capture(it) } ?: GlassBackdrop.AlreadyBlurred
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(Dimens.s),
    ) {
        Row(
            modifier = surfaceModifier
                .glassFinish(GlassFinishRole.Dock, CircleShape, finishBackdrop)
                .padding(horizontal = Dimens.s, vertical = Dimens.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) { content() }
    }
}

@Composable
fun TextLayoutWait(ready: Boolean, background: Color, foreground: Color, onRetry: () -> Unit) {
    if (ready) return
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(slow) {
        if (!slow) {
            delay(5_000)
            slow = true
        }
    }
    Box(
        Modifier.fillMaxSize().background(background)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ExpressiveLoadingIndicator()
            Text(stringResource(R.string.reader_preparing_pages), color = foreground, style = MaterialTheme.typography.bodyMedium)
            if (slow) {
                ReaderControlsTheme(onPaper = true, light = background.luminance() > 0.18f) {
                    app.yomu.core.ui.components.YomuSecondaryButton(onClick = {
                        slow = false
                        onRetry()
                    }) { Text(stringResource(CoreR.string.retry)) }
                }
            }
        }
    }
}

@Composable
private fun ReaderSkeleton(textColor: Color) = SkeletonGroup {
    // Lines tinted with the theme's text colour, so a dark theme doesn't flash bright bars while the book opens.
    val base = textColor.copy(alpha = 0.12f)
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp)) {
        SkeletonBox(Modifier.fillMaxWidth(0.6f).height(28.dp), base)
        Spacer(Modifier.height(24.dp))
        repeat(14) { i ->
            SkeletonBox(Modifier.fillMaxWidth(if (i % 5 == 4) 0.55f else 1f).height(14.dp), base)
            Spacer(Modifier.height(12.dp))
        }
    }
}
