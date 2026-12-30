package app.yomu.domain.model

import app.yomu.domain.reader.HeaderRedundancy
import kotlinx.serialization.Serializable

enum class ReaderTheme(val bg: Long, val fg: Long) {
    LIGHT(0xFFFFFFFF, 0xFF1C1B1F),
    SEPIA(0xFFF4ECD8, 0xFF5B4636),
    GRAY(0xFF4A4A4F, 0xFFE6E6E6),
    DARK(0xFF1E1E1E, 0xFFD9D9D9),
    BLACK(0xFF000000, 0xFFBDBDBD),
    CUSTOM(0xFFFFFFFF, 0xFF000000),
}

/** How paged text moves between pages. */
enum class PageTurnAnimation { SLIDE, FADE, NONE }

enum class TextAlignment { START, JUSTIFY, CENTER }

/** When [TextReaderSettings.autoNight] switches to [TextReaderSettings.nightTheme]. */
enum class AutoNightMode { SYSTEM, SCHEDULE }

@Serializable
data class TextReaderSettings(
    val fontFamily: String = "serif",
    val fontSizePercent: Int = 100,
    val lineHeight: Float = 1.5f,
    val marginHorizontal: Int = 20,
    val marginVertical: Int = 28,
    val paragraphSpacing: Float = 0.4f,
    val indent: Float = 1.2f,
    val align: TextAlignment = TextAlignment.JUSTIFY,
    val hyphenation: Boolean = true,
    val fontWeight: Int = 400,
    val theme: ReaderTheme = ReaderTheme.LIGHT,
    val customBackground: Long = 0xFFFFF8E7,
    val customText: Long = 0xFF222222,
    val paged: Boolean = true,
    /**
     * "Long strip": one continuous scroll that opens the next chapter at the end, like a webtoon feed. Overrides
     * [paged] while it is on.
     */
    val longStrip: Boolean = false,
    /** Two columns when the screen is wider than it is tall. */
    val dualPageLandscape: Boolean = true,
    val verticalText: Boolean = false,
    val rtl: Boolean = false,
    val publisherStyles: Boolean = false,
    val bilingual: Boolean = false,
    val highlightSavedWords: Boolean = false,
    /** Extra space between letters and between words, in em. */
    val letterSpacing: Float = 0f,
    val wordSpacing: Float = 0f,
    val pageAnimation: PageTurnAnimation = PageTurnAnimation.SLIDE,
    /**
     * "Previous chapter"/"Next chapter" pills at the ends of a chapter in continuous scrolling. Off by default:
     * documents read like a PDF get an uninterrupted text, and the bottom bar still moves between chapters.
     */
    val chapterButtons: Boolean = false,
    /** Uses [nightTheme] instead of [theme] while the app is in dark mode. */
    val autoNight: Boolean = false,
    val nightTheme: ReaderTheme = ReaderTheme.DARK,
    val autoNightMode: AutoNightMode = AutoNightMode.SYSTEM,
    /** Local hours of the schedule; [nightFromHour] is inclusive, [nightToHour] exclusive. */
    val nightFromHour: Int = 21,
    val nightToHour: Int = 7,
    val bionicReading: Boolean = false,
    val overscrollChapterPull: Boolean = true,
    val removeHeaderRedundancy: HeaderRedundancy = HeaderRedundancy.OFF,
    val backgroundImageUri: String? = null,
    val backgroundImageBlur: Float = 0f,
    /** Optional user-provided CSS appended after reader theme rules. */
    val customCss: String = "",
) {
    val background: Long get() = if (theme == ReaderTheme.CUSTOM) customBackground else theme.bg
    val foreground: Long get() = if (theme == ReaderTheme.CUSTOM) customText else theme.fg
}

/** Page order of the image reader. Left to right (like a book) is the default since 1.2.0. */
enum class MangaDirection { LTR, RTL, VERTICAL, WEBTOON }
enum class ScaleType { FIT_SCREEN, FIT_WIDTH, FIT_HEIGHT, ORIGINAL }
enum class TapZoneLayout { L_SHAPE, KINDLE, EDGES, LEFT_RIGHT, DISABLED }

/** Colour around and between manga pages. */
enum class MangaBackground(val argb: Long) { BLACK(0xFF000000), GRAY(0xFF2B2B2E), WHITE(0xFFFFFFFF) }

/** Where a page sits after the start zoom. START is the side reading begins at (right for a right-to-left book). */
enum class StartZoomAnchor { CENTER, START, END }

@Serializable
data class MangaSettings(
    val direction: MangaDirection = MangaDirection.LTR,
    val scale: ScaleType = ScaleType.FIT_SCREEN,
    val dualPageLandscape: Boolean = true,
    /**
     * A cover is one page of its own, not the left half of a two-page spread. Separate from [dualPageLandscape]:
     * whether spreads are shown at all and whether the first one starts at the cover are different questions.
     */
    val coverAlone: Boolean = true,
    /**
     * Shows a wide scan as two halves, one after the other. The physical page never changes: progress, a bookmark and
     * a tracker page still refer to it. Off by default; it is for pages scanned as one wide image.
     */
    val splitPages: app.yomu.domain.reader.PageSplit = app.yomu.domain.reader.PageSplit.OFF,
    val cropBorders: Boolean = false,
    /** Turns a landscape scan a quarter turn so it fills a portrait screen. Off by default. */
    val rotateWidePages: Boolean = false,
    /** A page opens at this zoom (1 = fit). Applied once when the page appears; a pinch still overrides it. */
    val startZoom: Float = 1f,
    /** A page opens at the zoom that fills the width when the fitted one leaves wide margins. */
    val smartFit: Boolean = false,
    /** Which part of the page a start zoom shows. */
    val startZoomAnchor: StartZoomAnchor = StartZoomAnchor.CENTER,
    val tapZones: TapZoneLayout = TapZoneLayout.L_SHAPE,
    /**
     * The old single inversion switch. It swapped the resolved action; the per-axis switches mirror the tap instead.
     * Kept so settings written before them still mean what they meant: a true value counts as [invertTapZonesX].
     */
    val invertTapZones: Boolean = false,
    val invertTapZonesX: Boolean = false,
    val invertTapZonesY: Boolean = false,
    val volumeKeys: Boolean = false,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val grayscale: Boolean = false,
    val invert: Boolean = false,
    /** A new page opens at the zoom level of the previous one; the zoom-lock button toggles it while reading. */
    val zoomLock: Boolean = false,
    val preload: Int = 3,
    val showPageNumber: Boolean = true,
    val background: MangaBackground = MangaBackground.BLACK,
    /** Slide animation when pages are turned by a tap or a key (off = instant turns). */
    val pageAnimation: Boolean = true,
    /** Volume up turns forward instead of back. */
    val invertVolumeKeys: Boolean = false,
    /** Webtoon mode: empty space on both sides of the strip, percent of the screen width (0..30). */
    val webtoonSidePadding: Int = 0,
    /** Webtoon mode: small gap between pages instead of a seamless strip. */
    val webtoonGaps: Boolean = false,
    /** Double tap zooms the webtoon strip. */
    val webtoonDoubleTapZoom: Boolean = true,
    /** Zoom factor used by double-tap in both paged and strip modes (default 1.5x). */
    val doubleTapZoom: Float = 1.5f,
    /** Insert a clean blank separator page between chapters in paged mode instead of a transition card. */
    val blankPageBetweenChapters: Boolean = false,
    /** Page swipe friction multiplier (0.5 = light, 1.0 = normal, 2.0 = firm). */
    val swipeFriction: Float = 1.0f,
    /**
     * Shows where to tap for a few seconds when a manga opens. Off by default since 1.8.0: the overlay covered the
     * first page every time. A new name on purpose, so the "on" stored by earlier versions is not carried over (the
     * old key is ignored when the settings are read); the preview button in the settings still shows the zones.
     */
    val showTapZonesOnOpen: Boolean = false,
) {
    val hasImageFilters: Boolean get() = brightness != 0f || contrast != 1f || grayscale || invert

    /** The effective axes: the old switch counts as an X inversion, as it did for a left/right layout. */
    val zonesInvertedX: Boolean get() = invertTapZonesX || invertTapZones
    val zonesInvertedY: Boolean get() = invertTapZonesY
}

enum class PdfMode { PAGED, SCROLL, DUAL }

@Serializable
data class CropMargins(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {
    val isEmpty: Boolean get() = left == 0f && top == 0f && right == 0f && bottom == 0f
}

@Serializable
data class PdfSettings(
    val mode: PdfMode = PdfMode.SCROLL,
    val night: Boolean = false,
    val autoCrop: Boolean = false,
    val manualCrop: CropMargins = CropMargins(),
    val reflow: Boolean = false,
    /** Display-only image adjustments for scans: contrast around 1, optional grayscale. */
    val contrast: Float = 1f,
    val grayscale: Boolean = false,
    val zoomLock: Boolean = false,
    val fitWidth: Boolean = false,
    /** Zoom factor used by double-tap in both paged and scroll PDF modes (default 1.5x). */
    val doubleTapZoom: Float = 1.5f,
)

enum class ScreenTimeout(val minutes: Int) { SYSTEM(0), MIN_2(2), MIN_5(5), MIN_10(10), MIN_30(30), ALWAYS(-1) }
enum class ReaderOrientation { AUTO, PORTRAIT, LANDSCAPE, LOCKED }

@Serializable
data class CommonReaderSettings(
    /** -1 = follow system brightness, otherwise 0..1. */
    val brightness: Float = -1f,
    val warmFilter: Float = 0f,
    val screenTimeout: ScreenTimeout = ScreenTimeout.MIN_10,
    val orientation: ReaderOrientation = ReaderOrientation.AUTO,
    val fullscreen: Boolean = true,
    val drawUnderCutout: Boolean = true,
    val autoHideMenuSeconds: Int = 0,
    val tapToTurn: Boolean = true,
    val volumeKeys: Boolean = false,
    val autoScrollSpeed: Int = 30,
    val ttsSpeed: Float = 1f,
    val ttsPitch: Float = 1f,
    val ttsVoice: String? = null,
    /** Thin line at the bottom of text and PDF pages with the page number and progress while the menu is hidden. */
    val footer: Boolean = true,
    val footerClock: Boolean = true,
    val footerChapter: Boolean = true,
    /** Vertical drag on the left screen edge changes brightness, on the right edge the warm filter. Off by default. */
    val edgeGestures: Boolean = false,
    /** Which of the two edge swipes are active; both can be switched off independently. */
    val edgeBrightness: Boolean = true,
    val edgeWarm: Boolean = true,
    val textTapZones: TapZoneLayout = TapZoneLayout.LEFT_RIGHT,
    /** PDF tap zones; null keeps the text scheme, which is what every existing installation meant. */
    val pdfTapZones: TapZoneLayout? = null,
    /** Optional vertical page slider on one side; off by default. */
    val navigator: app.yomu.domain.reader.NavigatorSide = app.yomu.domain.reader.NavigatorSide.OFF,
    /** Multiplier for page-turn animations: 1 = the normal duration, 2 = twice as fast, 0.5 = half speed. */
    val animationSpeed: Float = 1f,
    /** Software flash after every N physical pages for an E-ink screen; 0 = off. Vendor refresh is never assumed. */
    val flashEveryPages: Int = 0,
    val transparentBars: Boolean = true,
    /** Independent of blur. Existing profiles inherit the app theme unless explicitly opted in. */
    val barsFollowPage: Boolean = false,
    /** Ask whether to peek or move reading progress when jumping more than one chapter away. */
    val confirmChapterJump: Boolean = true,
    /** Eye-rest reminder interval in minutes while reading (0 = off). */
    val eyeReminderMinutes: Int = 0,
) {
    /** The scheme a PDF tap uses: its own, or the text one. */
    fun pdfZones(): TapZoneLayout = pdfTapZones ?: textTapZones
}

/** A named set of text settings (built-in or saved by the user). */
@Serializable
data class TextPreset(val name: String, val settings: TextReaderSettings)

/** Settings stored for one particular book; null fields fall back to global defaults. */
@Serializable
data class BookReaderSettings(
    val text: TextReaderSettings? = null,
    val manga: MangaSettings? = null,
    val pdf: PdfSettings? = null,
    val retainHonorifics: Boolean = false,
)

/** Actions of the selection toolbar. Order and visibility are configurable. */
enum class SelectionAction {
    HIGHLIGHT, UNDERLINE, STRIKE, NOTE, QUOTE, MEANING, TRANSLATE, SAVE_WORD, COPY, SHARE, SHARE_IMAGE,
    SEARCH_BOOK, SEARCH_WEB, SPEAK, SELECT_SENTENCE, SELECT_PARAGRAPH, BOOKMARK, DICTIONARY, CUSTOM,
}

/** External dictionary apps that can receive a selected word; [packageNames] are tried in order. */
enum class DictionaryApp(val packageNames: List<String>) {
    SYSTEM(emptyList()),
    LINGVO(listOf("com.abbyy.mobile.lingvo.market")),
    COLORDICT(listOf("com.socialnmobile.colordict", "com.socialnmobile.colordict.free")),
    GOLDENDICT(listOf("org.goldendict.android", "org.goldendict.android.free")),
}

@Serializable
data class SelectionActionConfig(val action: SelectionAction, val enabled: Boolean = true)

@Serializable
data class CustomAction(
    val id: String,
    val label: String,
    /** URL template with {text}, or empty when [packageName] is used. */
    val urlTemplate: String = "",
    val packageName: String = "",
)

enum class WordTapGesture { OFF, SINGLE_TAP, DOUBLE_TAP }

enum class WebSearchEngine(val template: String) {
    GOOGLE("https://www.google.com/search?q={text}"),
    DUCKDUCKGO("https://duckduckgo.com/?q={text}"),
    YANDEX("https://yandex.ru/search/?text={text}"),
    WIKIPEDIA("https://{lang}.wikipedia.org/w/index.php?search={text}"),
    CUSTOM(""),
}
