package app.yomu.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.yomu.core.common.SecretCipher
import app.yomu.domain.catalog.ChapterDisplay
import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.catalog.LibraryDisplay
import app.yomu.domain.catalog.SearchTagsLayout
import app.yomu.domain.catalog.SourceListFilter
import app.yomu.domain.catalog.SourceSortMode
import app.yomu.domain.catalog.SourceViewLayout
import app.yomu.domain.catalog.SourcesListLayout
import app.yomu.domain.library.LibraryQuerySpecData
import app.yomu.domain.library.SavedQueryShelf
import app.yomu.domain.model.CommonReaderSettings
import app.yomu.domain.model.CustomAction
import app.yomu.domain.model.DictionaryApp
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.LibraryFilter
import app.yomu.domain.model.LibrarySort
import app.yomu.domain.model.MangaDirection
import app.yomu.domain.model.MangaSettings
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.model.RatingScale
import app.yomu.domain.model.PdfSettings
import app.yomu.domain.model.ReaderBarActionConfig
import app.yomu.domain.model.ReaderBarActions
import app.yomu.domain.model.SelectionAction
import app.yomu.domain.model.SelectionActionConfig
import app.yomu.domain.model.TextReaderSettings
import app.yomu.domain.model.WebSearchEngine
import app.yomu.domain.model.WordTapGesture
import app.yomu.domain.translation.TranslationMode
import kotlinx.coroutines.flow.first
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/**
 * A settings file that cannot be read (cut short by a crash or a full disk) is replaced with defaults instead of
 * making every start of the app fail.
 */
private val Context.yomuStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

val SettingsJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; isLenient = true }

enum class LibraryCoverBadge { ICON, TYPE, FORMAT, ICON_FORMAT, NONE }

/** Display layouts for works in the Library tab (2 grid styles + 2 list styles, matching Sources). */
enum class LibraryLayout {
    GRID,
    COMPACT_GRID,
    DETAILED_LIST,
    LIST;

    val isGrid: Boolean get() = this == GRID || this == COMPACT_GRID
}

/** How Continue reading, Recent titles and Pinned items are arranged above the main Library list. */
enum class LibraryHeaderStyle {
    /** Unified compact card combining Continue reading with a switchable Pinned / Recent rail. */
    FOCUS,
    /** Classic separate hero Continue reading card, recent covers row, and separate Pinned section. */
    SEPARATE,
}

enum class NavContinueMode { RECENT, BOOKS, MANGA_AND_NOVELS, AUDIO }

/** All user settings of the app, backed by Preferences DataStore. Every value is exposed as a [Pref] with a Flow. */
class AppSettings(
    private val store: DataStore<Preferences>,
    private val secretCipher: SecretCipher = SecretCipher(ALIAS),
) {
    constructor(context: Context, secretCipher: SecretCipher = SecretCipher(ALIAS)) :
        this(context.applicationContext.yomuStore, secretCipher)

    private fun bool(name: String, default: Boolean) = Pref(store, booleanPreferencesKey(name), default, { it }, { it })
    private fun int(name: String, default: Int) = Pref(store, intPreferencesKey(name), default, { it }, { it })
    private fun long(name: String, default: Long) = Pref(store, longPreferencesKey(name), default, { it }, { it })
    private fun float(name: String, default: Float) = Pref(store, floatPreferencesKey(name), default, { it }, { it })
    private fun string(name: String, default: String) = Pref(store, stringPreferencesKey(name), default, { it }, { it })
    private fun secret(name: String): SecretPref = SecretPref(store, stringPreferencesKey(name), secretCipher)
    private fun stringSet(name: String, default: Set<String> = emptySet()) = Pref(store, stringSetPreferencesKey(name), default, { it }, { it })
    private inline fun <reified E : Enum<E>> enum(name: String, default: E) =
        Pref(store, stringPreferencesKey(name), default, { v -> enumValues<E>().firstOrNull { it.name == v } }, { it.name })
    private fun <T> json(name: String, default: T, serializer: KSerializer<T>) =
        Pref(store, stringPreferencesKey(name), default, { SettingsJson.decodeFromString(serializer, it) }, { SettingsJson.encodeToString(serializer, it) })

    // Appearance
    /** SYSTEM, LIGHT or DARK (names of core.ui ThemeMode). */
    /** Dark by default since 1.5.0 (graphite and lavender); "SYSTEM" follows the phone. */
    val themeMode = string("theme_mode", "DARK")

    /** Material You colours. Off by default since 1.2.0: the app uses its own palette ([accent] YOMU). */
    val dynamicColor = bool("dynamic_color", false)
    /** Re-tint book details and audio player buttons from the cover palette (default off: keep app accent). */
    val coverAccentColors = bool("cover_accent_colors", false)
    val vividGlassButtons = bool("vivid_glass_buttons", false)
    val amoled = bool("amoled", false)
    val accent = string("accent", "YOMU")

    /**
     * Mihon parity (0.21.3): SYSTEM follows the device locale, HOUR_12 / HOUR_24 force the clock. New UI must use
     * `app.yomu.core.common.TimeFormat` instead of a bare DateFormat whenever it shows a time to the user.
     */
    val timeFormat = string("time_format", "SYSTEM")

    /** ARGB colour of the "custom" accent (1.5.0). */
    val accentCustom = long("accent_custom", 0xFF8F7FD6)

    /**
     * Allow larger, two-line navigation labels. Compact labels keep the same preference key as
     * 2.5.0 so existing choices of bar height are preserved.
     */
    val navLabels = bool("nav_labels", false)
    val navContinue = bool("nav_continue", true)
    val navContinueMode = enum("nav_continue_mode", NavContinueMode.RECENT)

    /** Tabs of the navigation bar in the user's order (names of core.ui NavTab); empty: the default order (1.6.0). */
    val navTabOrder = json("nav_tab_order", emptyList(), ListSerializer(String.serializer()))

    /** Tabs hidden from the navigation bar (names of core.ui NavTab; Settings can't be hidden) (1.6.0). */
    val navTabsHidden = stringSet("nav_tabs_hidden", DEFAULT_HIDDEN_NAV_TABS)
    val haptics = bool("haptics", true)
    val dimTopBars = bool("dim_top_bars", false)
    val reduceMotion = bool("reduce_motion", false)
    val openLastBookOnStartup = bool("open_last_book_on_startup", false)
    val recentLibrarySearches = json("recent_library_searches", emptyList(), ListSerializer(String.serializer()))
    val recentCatalogSearches = json("recent_catalog_searches", emptyList(), ListSerializer(String.serializer()))
    val onboardingDone = bool("onboarding_done", false)
    val shownHints = stringSet("shown_hints")

    // Library
    val libraryCoverBadge = enum("library_cover_badge", LibraryCoverBadge.ICON)
    val libraryGrid = bool("library_grid", true)
    val libraryLayout = enum("library_layout", LibraryLayout.GRID)
    val libraryHeaderStyle = enum("library_header_style", LibraryHeaderStyle.FOCUS)
    val gridColumns = int("grid_columns", 0)
    val libraryShowAuthor = bool("library_show_author", true)
    val libraryShowProgress = bool("library_show_progress", true)
    val libraryShowUnreadBadge = bool("library_show_unread_badge", true)

    /** Persist the Library tile layout and keep the legacy grid boolean in sync in one write. */
    suspend fun setLibraryLayout(layout: LibraryLayout) {
        store.editOffMain { prefs ->
            libraryLayout.updateIn(prefs) { layout }
            libraryGrid.updateIn(prefs) { layout.isGrid }
        }
    }
    /** Formats, statuses, tag, language and favorites of the library filter; kept between launches. */
    val libraryFilter = json("library_filter", LibraryFilter(), LibraryFilter.serializer())
    /** "Type" groups of the library filter (names of the library module's FormatGroup). */
    val libraryTypes = stringSet("library_types")
    val librarySort = enum("library_sort", LibrarySort.LAST_READ)
    val libraryAscending = bool("library_ascending", false)
    /** The same filters as the versioned query spec (L05); the legacy keys above stay for upgrades. */
    val libraryQuerySpec = json("library_query_spec", LibraryQuerySpecData(), LibraryQuerySpecData.serializer())
    /** Smart shelves: a saved query that new matching books join automatically. */
    val libraryShelves = json("library_shelves", emptyList(), ListSerializer(SavedQueryShelf.serializer()))
    val showContinueReading = bool("show_continue", true)

    /** The "From the catalog" row on the library home: hidden, or moved under the books. */
    val libraryShelfHidden = bool("library_shelf_hidden", true)
    val libraryPins = stringSet("library_pins")
    val libraryRecentRow = bool("library_recent_row", true)
    val libraryCompactPins = bool("library_compact_pins", true)
    val libraryMovingControls = bool("library_moving_controls", true)
    val libraryUnified = bool("library_unified", true)
    val personalMarks = json(
        "catalog_personal_marks",
        emptyMap<String, app.yomu.domain.model.PersonalMark>(),
        MapSerializer(String.serializer(), app.yomu.domain.model.PersonalMark.serializer()),
    )
    val libraryShelfBelow = bool("library_shelf_below", false)

    /** Covers are replaced by their generated placeholder everywhere in the app (and the home-screen widget). */
    val hideCovers = bool("hide_covers", false)

    /** COPY or LINK. */
    val importMode = string("import_mode", "COPY")
    val scanFolders = stringSet("scan_folders")
    val autoScan = bool("auto_scan", true)
    val autoScanHours = int("auto_scan_hours", 12)

    /** The last library scan (JSON of domain `ScanReport`); empty = never recorded. */
    val scanLastReport = string("scan_last_report", "")
    val askDeleteFiles = bool("ask_delete_files", true)

    // Reader defaults
    val textSettings = json("text_settings", TextReaderSettings(), TextReaderSettings.serializer())
    val mangaSettings = json("manga_settings", MangaSettings(), MangaSettings.serializer())
    val pdfSettings = json("pdf_settings", PdfSettings(), PdfSettings.serializer())
    val commonReader = json("common_reader", CommonReaderSettings(), CommonReaderSettings.serializer())
    val selectionActions =
        json("selection_actions", defaultSelectionActions(), ListSerializer(SelectionActionConfig.serializer()))
    val customActions = json("custom_actions", emptyList(), ListSerializer(CustomAction.serializer()))
    val wordTap = enum("word_tap", WordTapGesture.DOUBLE_TAP)
    val ttsPronunciationRulesJson = string("tts_pronunciation_rules_json", "[]")
    val ttsSkipRulesJson = string("tts_skip_rules_json", "[]")
    val ttsLanguageVoicesJson = string("tts_language_voices_json", "{}")
    val paperPressIndicationEnabled = bool("paper_press_indication_enabled", true)
    val discoverBannerStyle = string("discover_banner_style", "CARD")
    val discoverBannerAutoRotate = bool("discover_banner_auto_rotate", false)
    val discoverHiddenCarousels = bool("discover_hidden_carousels", false)
    val discoverDisabledCarousels = stringSet("discover_disabled_carousels")
    val alwaysOpenInBrowser = bool("always_open_in_browser", false)
    val lnReaderConcurrency = int("ln_reader_concurrency", 2)
    val lnReaderDelayMs = long("ln_reader_delay_ms", 250)
    val lnReaderRepos = stringSet("ln_reader_repos")
    val pausedLnRepos = stringSet("paused_ln_repos")
    val pausedApkRepos = stringSet("paused_apk_repos")

    /** Open a Word document in the printed-page layout instead of the reflowable reader. */
    val docxPageLayout = bool("docx_page_layout", false)
    val webSearch = enum("web_search", WebSearchEngine.GOOGLE)
    val customSearchUrl = string("custom_search_url", "")
    /** App that receives a selected word from the "dictionary" action; SYSTEM opens the system text-processing chooser. */
    val dictionaryApp = enum("dictionary_app", DictionaryApp.SYSTEM)
    val showReadingStats = bool("reading_stats", true)

    // Profile blocks (Settings → Profile)
    val profileShowStats = bool("profile_show_stats", true)
    val profileShowMilestones = bool("profile_show_milestones", true)
    val profileShowTop = bool("profile_show_top", true)
    val profileShowRecent = bool("profile_show_recent", true)
    val profileShowShare = bool("profile_show_share", true)
    /** User's chosen primary rating system (Tier list, 1–5 stars, 1–10, 1–100). */
    val primaryRatingScale = enum("primary_rating_scale", RatingScale.STARS_5)

    // Translation
    val translationMode = enum("translation_mode", TranslationMode.OFFLINE_FIRST)

    /** google, deepl, libre, llm */
    val onlineEngine = string("online_engine", "google")

    /** Empty = device language. */
    val targetLang = string("target_lang", "")

    /** Empty = auto detect. */
    val sourceLang = string("source_lang", "")
    val deeplKey = secret("deepl_key")
    val libreUrl = string("libre_url", "https://libretranslate.com")
    val libreKey = secret("libre_key")
    val llmUrl = string("llm_url", "https://api.openai.com/v1")
    val llmKey = secret("llm_key")
    val llmModel = string("llm_model", "gpt-4o-mini")
    val llmPrompt = string("llm_prompt", DEFAULT_LLM_PROMPT)
    val translationContext = string("translation_context", "")
    val translationCache = bool("translation_cache", true)
    val modelsWifiOnly = bool("models_wifi_only", true)
    val ocrLanguage = string("ocr_language", "ja")

    // Dictionary
    val onlineDictionary = bool("online_dictionary", true)
    val dictionaryLang = string("dictionary_lang", "")

    /** N04: opt-in index of saved text/OCR. Off by default: no index rows are built until the user asks. */
    val fulltextIndex = bool("fulltext_index", false)

    // Vocabulary and SRS
    val dailyGoal = int("daily_goal", 20)
    val reminderEnabled = bool("reminder_enabled", false)
    val reminderHour = int("reminder_hour", 19)
    val reminderMinute = int("reminder_minute", 0)

    // Notifications
    /** Kinds of notifications switched off (names of data.work.NotifyKind); they still appear in the in-app list. */
    val notifyDisabled = stringSet("notify_disabled")

    /** Opt-in notifications for newly discovered RSS/podcast episodes (off by default). */
    val notifyAudioEpisodes = bool("notify_audio_episodes", false)

    /** Quiet hours: notifications arrive without sound or vibration from [quietFrom] to [quietTo] (hours). */
    val quietHours = bool("quiet_hours", false)
    val quietFrom = int("quiet_from", 22)
    val quietTo = int("quiet_to", 8)
    /** Hide notification text on the lock screen; the shade keeps the full text. */
    val notifyPrivacy = bool("notify_privacy", false)
    val reviewModes = stringSet("review_modes", setOf("WORD_TO_TRANSLATION", "TRANSLATION_TO_WORD", "CLOZE"))

    // Catalog
    val updateIntervalHours = int("update_interval_hours", 6)
    val updateWifiOnly = bool("update_wifi_only", true)

    /** UpdateRestriction names: only titles that match one of them are checked automatically. Empty = all. */
    val updateRestrictions = stringSet("update_restrictions")

    /** Library shelf ids excluded from automatic updates (stored as strings; long sets do not exist in DataStore). */
    val updateExcludedShelves = stringSet("update_excluded_shelves")

    /** The last finished update run (JSON of domain `UpdateRunReport`); empty = never recorded. */
    val updateLastRun = string("update_last_run", "")
    val showNsfw = bool("show_nsfw", false)

    /** Safe / mixed / adult content; [showNsfw] is the old switch this replaces. */
    val contentPreference = enum("content_preference", ContentPreference.MIXED)

    /** A User-Agent for every request without its own; empty means the built-in browser-like one. */
    val userAgent = string("user_agent", "")

    /** DNS-over-HTTPS provider name (`DohProvider`); empty or unknown = the system resolver. */
    val dnsProvider = string("dns_provider", "")

    /**
     * Preserve a saved choice from the old switch. With neither setting saved, use the default of [contentPreference].
     */
    suspend fun migrateContentPreference() {
        val key = stringPreferencesKey("content_preference")
        val legacyKey = booleanPreferencesKey("show_nsfw")
        val current = store.data.first()
        if (key in current || current[legacyKey] == null) return
        store.editOffMain { prefs ->
            val legacy = prefs[legacyKey]
            if (key !in prefs && legacy != null) prefs[key] = ContentPreference.fromLegacyShowNsfw(legacy).name
        }
    }
    val catalogLanguages = stringSet("catalog_languages")
    val incognito = bool("incognito", false)
    val trustedExtensions = stringSet("trusted_extensions")
    /** Extension install backend: PRIVATE (default), PACKAGE_INSTALLER, or SHIZUKU. */
    val extensionInstallMode = string("extension_install_mode", "PRIVATE")
    /** Silently check and update trusted extensions in the background. */
    val autoUpdateExtensions = bool("auto_update_extensions", false)
    val autoUpdateExtensionsWifiOnly = bool("auto_update_extensions_wifi_only", true)
    /** Automatically download verified GitHub app updates in the background over Wi-Fi. */
    val autoDownloadAppUpdatesWifi = bool("auto_download_app_updates_wifi", false)
    /** Pull higher remote tracker progress back into local chapter read state (Reverse Tracking). */
    val trackReverseSync = bool("track_reverse_sync", false)
    /** Carry over local Yomu ratings (0–100 → 0–10) to trackers when linking or pushing ratings. */
    val trackSyncRatings = bool("track_sync_ratings", true)
    /** Preferred title language for tracker search & results (AUTO, ROMAJI, ENGLISH, NATIVE, RUSSIAN). */
    val trackTitleLanguage = string("track_title_language", "AUTO")

    /**
     * The trust of the extensions that were already installed when this build first ran. Up to 2.15 an extension
     * that was installed on the device but had no trust entry (a store removed later, an install from another app)
     * silently vanished from the catalog; 2.16 trusts those packages once, so they are listed again. Installs made
     * after this run keep the explicit trust flow.
     */
    val extensionTrustMigrated = bool("extension_trust_migrated", false)

    /** Bundled extensions the user uninstalled: they are not copied back on the next start. */
    val removedBundledExtensions = stringSet("removed_bundled_extensions")

    /** Built-in sources (ids) removed by the user: excluded from catalog and search until restored. */
    val removedBuiltInSources = stringSet("removed_builtin_sources")

    /** Content types prioritized in the Discover hub before specific sources are pinned or used. */
    val preferredContentTypes = stringSet("preferred_content_types")

    /** Sources (ids) the user hid from the catalog and the global search. */
    val hiddenSources = stringSet("hidden_sources")

    /** Extensions (package names) whose sources are all hidden from the catalog and the global search. */
    val hiddenExtensions = stringSet("hidden_extensions")

    /** Languages shown in the list of available extensions; empty = device language, English and multilingual. */
    val extensionLanguages = stringSet("extension_languages")

    /** Chapter list sort and filters of titles without their own (see "Use for all titles" on the title page). */
    val chapterDisplayDefault = json("chapter_display_default", ChapterDisplay(), ChapterDisplay.serializer())

    /** Sort and filters of the online library tab. */
    val libraryDisplay = json("catalog_library_display", LibraryDisplay(), LibraryDisplay.serializer())
    val sourceSort = enum("source_sort", SourceSortMode.RECENT)

    /** Filters of the source list besides the languages (1.8.0). */
    val catalogSourceFilter = json("catalog_source_filter", SourceListFilter(), SourceListFilter.serializer())

    /** Sources as a grid of icons instead of rows (B1); the choice survives restarts. */
    val catalogSourcesGrid = bool("catalog_sources_grid", false)

    /** Preferred display mode on the Sources tab (list, compact rows, 2-column cards, icon grid). */
    val sourceViews = json("source_views", SourceViews(), SourceViews.serializer())
    val catalogSourcesLayout = enum("catalog_sources_layout", SourcesListLayout.CARDS)

    /** Preferred layout for Genres and tags in catalog search filters (groups, grid, chips, list). */
    val catalogSearchTagsLayout = enum("catalog_search_tags_layout", SearchTagsLayout.GROUPS)

    /** Persist the Sources tab layout and keep the legacy grid boolean in sync in one write. */
    suspend fun setCatalogSourcesLayout(layout: SourcesListLayout) {
        store.editOffMain { prefs ->
            catalogSourcesLayout.updateIn(prefs) { layout }
            catalogSourcesGrid.updateIn(prefs) { layout == SourcesListLayout.GRID }
        }
    }

    /** Personalized Recommendations tab & learning toggle (mutable profile state lives in Room). */
    val recommendationsEnabled = bool("recommendations_enabled", true)
    /** Whether visible reading/audio sessions contribute to taste profile. */
    val recommendationsUseHistory = bool("recommendations_use_history", true)

    /** Hides 18+ sources from Pinned Sources Rail and adult entries from Global Discover even under MIXED. */
    val concealAdultSearchTags = bool("conceal_adult_search_tags", false)
    val hideNsfwInCatalogFeed = bool("hide_nsfw_in_catalog_feed", false)

    /** Selected language variant per deduplicated [SourceGroup.groupKey]. */
    val catalogGroupLanguages = json("catalog_group_languages", emptyMap(), MapSerializer(String.serializer(), String.serializer()))

    /** Preferred layout in Smart Feed Source Scope (3-col grid, 2-col grid, or list). */
    val catalogSourceViewLayout = enum("catalog_source_view_layout", SourceViewLayout.GRID_3)

    /** Global search hides sources without results. */
    val globalSearchOnlyResults = bool("global_search_only_results", false)

    val favoriteSearchTags = stringSet("favorite_search_tags")
    val catalogSearchPresets = json("catalog_search_presets", emptyList(), ListSerializer(CatalogSearchPreset.serializer()))
    /** Recent searches in a source (newest first, at most 10). */
    val sourceSearchHistory = json("source_search_history", emptyList(), ListSerializer(String.serializer()))

    /** Recently shown catalog spotlight keys ("sourceId:url"), device-local so top picks stay fresh across launches. */
    val catalogHeroRecentKeys = stringSet("catalog_hero_recent_keys")

    // Downloads
    val downloadWifiOnly = bool("download_wifi_only", false)
    val maxParallelDownloads = int("max_parallel_downloads", 2)
    val autoDeleteRead = bool("auto_delete_read", false)

    /** Keep this many newest downloads of every title (0 = no such rule). */
    val downloadKeepLast = int("download_keep_last", 0)

    /** Storage cap for downloaded chapters in megabytes (0 = no cap). */
    val downloadMaxMb = int("download_max_mb", 0)

    /** Shelves whose downloads are never removed automatically (ids as strings). */
    val downloadProtectedShelves = stringSet("download_protected_shelves")
    val packCbz = bool("pack_cbz", true)

    /** Queue new chapters of library titles found by the update check. */
    val autoDownloadNew = bool("auto_download_new", false)
    /** Shelf ids automatic downloads are limited to (stored as strings); empty = every shelf. */
    val autoDownloadShelves = stringSet("auto_download_shelves")

    /** While reading a library title, keep this many next chapters downloaded (0 = off). */
    val downloadAhead = int("download_ahead", 0)

    /** Automatic retries of a download after network errors, timeouts and server errors. */
    val downloadRetries = int("download_retries", 3)

    /** Pages of one chapter downloaded at the same time (1..6). */
    val pageDownloadThreads = int("page_download_threads", 3)

    // Network and traffic
    /** On mobile data: fewer pages preloaded, no automatic downloads (new chapters, chapters ahead). */
    val dataSaver = bool("data_saver", false)

    /** Data saver activation mode: OFF, MOBILE_ONLY, ALWAYS (empty = fall back to legacy [dataSaver]). */
    val dataSaverMode = string("data_saver_mode", "")

    /** Data saver preset: BALANCED, STRICT, CUSTOM. */
    val dataSaverPreset = string("data_saver_preset", "BALANCED")

    /** Cover policy when data saver is active: ALWAYS, WIFI_ONLY, CACHE_ONLY (empty = fall back to [coversOnMobile]). */
    val dataSaverCovers = string("data_saver_covers", "")

    /** Reader preload cap when data saver is active: STANDARD, ONE_PAGE, OFF. */
    val dataSaverPreload = string("data_saver_preload", "ONE_PAGE")

    /** Prefer compressed images (MangaDex data-saver, Save-Data: on, smaller cover decode) while data saver is active. */
    val dataSaverLowQuality = bool("data_saver_low_quality", true)

    /** Pause automatic downloads, background metadata auto-match, and hub warmups while data saver is active. */
    val dataSaverPauseBackground = bool("data_saver_pause_background", true)

    /** Covers are loaded over mobile data (otherwise only covers already cached are shown there). */
    val coversOnMobile = bool("covers_on_mobile", true)

    /** Ask before opening a chapter that is not downloaded while on mobile data. */
    val warnMobileReading = bool("warn_mobile_reading", false)

    /** Mihon parity: preload the next manga chapter pages only on Wi-Fi (off: any network). */
    val readerPreloadWifiOnly = bool("reader_preload_wifi_only", false)

    /** Mihon parity: vertical chapter navigator for the long-strip reader (off by default). */
    val verticalChapterNavigator = bool("vertical_chapter_navigator", false)
    val skipFractionalChapters = bool("skip_fractional_chapters", false)

    // Backup and sync
    val autoBackupHours = int("auto_backup_hours", 0)
    val backupFolder = string("backup_folder", "")
    val backupKeep = int("backup_keep", 5)
    val lastBackupAt = long("last_backup_at", 0)
    val lastAutoBackupAt = long("last_auto_backup_at", 0)
    val lastAutoBackupError = string("last_auto_backup_error", "")
    val autoBackupDocIds = stringSet("auto_backup_doc_ids", emptySet())
    val syncFolder = string("sync_folder", "")
    val syncEnabled = bool("sync_enabled", false)
    val lastSyncAt = long("last_sync_at", 0)

    /** FOLDER (a folder picked with the system file picker) or WEBDAV (2.0.0). */
    val syncBackend = string("sync_backend", "FOLDER")

    /** Folder address on a WebDAV server, for example https://webdav.yandex.ru/Yomu. */
    val webdavUrl = string("webdav_url", "")
    val webdavUser = string("webdav_user", "")
    val webdavPassword = secret("webdav_password")

    /** GitHub personal access token with access to [githubRepo] (contents: read and write). */
    val githubToken = secret("github_token")
    val dropboxRefreshToken = secret("dropbox_refresh_token")
    val onedriveRefreshToken = secret("onedrive_refresh_token")
    val gdriveRefreshToken = secret("gdrive_refresh_token")
    val dropboxPendingAuth = secret("dropbox_pending_auth")
    val onedrivePendingAuth = secret("onedrive_pending_auth")
    val gdrivePendingAuth = secret("gdrive_pending_auth")
    val dropboxAccountJson = string("dropbox_account_json", "")
    val onedriveAccountJson = string("onedrive_account_json", "")
    val gdriveAccountJson = string("gdrive_account_json", "")
    val dropboxRevoked = bool("dropbox_revoked", false)
    val onedriveRevoked = bool("onedrive_revoked", false)
    val gdriveRevoked = bool("gdrive_revoked", false)

    /** owner/name of the (private) repository that holds the sync files. */
    val githubRepo = string("github_repo", "")

    /** Sync when the app starts and when it goes to the background (2.0.0). */
    val syncOnStart = bool("sync_on_start", true)
    val syncOnExit = bool("sync_on_exit", true)
    val syncIntervalHours = int("sync_interval_hours", 6)

    /** Online library, chapter marks and tabs (2.0.0). */
    val syncCatalog = bool("sync_catalog", true)

    /** Opt-in copy of book files through WebDAV (not shared folders). */
    val syncBookFiles = bool("sync_book_files", false)

    /**
     * Glossary notes (N04). Opt-in: like book files, it starts sharing notes the user may consider private with
     * the other devices on the sync target. Off by default; the merge keeps the shared records untouched while off.
     */
    val syncGlossary = bool("sync_glossary", false)

    /** Deleted highlights, notes, bookmarks, words, glossary notes and online titles are deleted on the other devices too (2.0.0). */
    val syncDeletions = bool("sync_deletions", true)

    /** Granular sync (what takes part): reading positions and statuses, highlights with notes, bookmarks, words, tracker links. */
    val syncProgress = bool("sync_progress", true)
    val syncAnnotations = bool("sync_annotations", true)
    val syncBookmarks = bool("sync_bookmarks", true)
    val syncWords = bool("sync_words", true)
    val syncTrackLinks = bool("sync_track_links", true)

    /** Automatic syncs over a network target wait for Wi-Fi (or another unmetered network). */
    val syncWifiOnly = bool("sync_wifi_only", false)

    /** Result of the last sync attempt: empty = success, otherwise the error text. */
    val lastSyncError = string("last_sync_error", "")

    // Tracking (2.0.0)
    /** Move the entries on MyAnimeList, AniList and Shikimori forward when chapters are read. */
    val trackAutoUpdate = bool("track_auto_update", true)

    // Long-press menus (2.0.0)
    /**
     * Radial long-press menus work like a game wheel: the ring appears under the finger, dragging highlights an
     * action and lifting the finger runs it. Off: every action is a button that runs on a tap.
     */
    val radialDrag = bool("radial_menu_drag", true)
    /** Labels shown on radial wheel buttons: concise 1–2 word labels (default), icons only, or full labels. */
    val radialLabelStyle = enum("radial_label_style", app.yomu.domain.model.RadialLabelStyle.SHORT)

    val pageMenuStyle = enum("page_menu_style", app.yomu.domain.model.QuickMenuStyle.RADIAL)
    val selectionMenuStyle = enum("selection_menu_style", app.yomu.domain.model.QuickMenuStyle.BAR)
    val pageActions =
        json("page_actions", app.yomu.domain.model.QuickActions.defaultPageActions, ListSerializer(app.yomu.domain.model.PageActionConfig.serializer()))

    /** Commands of the reader's bottom bar: order and visibility, the "More" sheet keeps every function. */
    val readerBarActions = json("reader_bar_actions", ReaderBarActions.defaults, ListSerializer(ReaderBarActionConfig.serializer()))

    /** The shelf the home-screen "Shelf" widget shows; 0 = the whole online library. */
    val widgetShelfId = long("widget_shelf_id", 0)
    /** Home-screen widget visual style: MATERIAL (default solid), GLASS (Yomu Glass), CLEAR (light transparent). */
    val widgetStyle = string("widget_style", "MATERIAL")
    val widgetAudioLayout = string("widget_audio_layout", "TRANSPORT")
    val widgetAudioCoverBackground = bool("widget_audio_cover_background", false)
    val widgetShowCovers = bool("widget_show_covers", true)
    val widgetShowPercent = bool("widget_show_percent", true)
    val widgetShowBadges = bool("widget_show_badges", true)

    /** Confirmed external metadata per online title (entry id → provider match); shown over the source's own fields. */
    val metadataLinks = json(
        "metadata_links",
        emptyMap<Long, ExternalMetadata>(),
        MapSerializer(Long.serializer(), ExternalMetadata.serializer()),
    )

    /** Source entries where the user explicitly reset or dismissed external metadata auto-matching. */
    val metadataAutoMatchDismissed = stringSet("metadata_auto_match_dismissed", emptySet())

    /** The network may finish after a manual selection or reset. Check both inside the same edit. */
    suspend fun setAutomaticMetadataLink(entryId: Long, match: ExternalMetadata) {
        store.editOffMain { prefs ->
            if (prefs[incognito.key] != true && entryId.toString() !in prefs[metadataAutoMatchDismissed.key].orEmpty()) {
                metadataLinks.updateIn(prefs) { links ->
                    if (entryId in links) links else links + (entryId to match)
                }
            }
        }
    }

    /** A manual link and its auto-match policy are one write; a failed save changes neither. */
    suspend fun setManualMetadataLink(entryId: Long, match: ExternalMetadata?) {
        val key = entryId.toString()
        store.editOffMain { prefs ->
            metadataLinks.updateIn(prefs) { if (match == null) it - entryId else it + (entryId to match) }
            metadataAutoMatchDismissed.updateIn(prefs) { if (match == null) it + key else it - key }
        }
    }

    /** Preferred metadata provider for manga and for novels (C1); both default to AniList as before. */
    val metadataProviderManga = enum("metadata_provider_manga", MetadataProvider.ANILIST)
    val metadataProviderNovel = enum("metadata_provider_novel", MetadataProvider.ANILIST)

    // PDF annotations (2.0.0)
    /** Highlights and notes of PDF books are also written into the PDF file (as standard annotations). */
    val pdfWriteAnnotations = bool("pdf_write_annotations", true)

    // Security
    val appLock = bool("app_lock", false)
    val lockBiometric = bool("lock_biometric", true)
    val pinHash = secret("pin_hash")
    val lockTimeoutSeconds = int("lock_timeout", 0)
    val secureScreen = bool("secure_screen", false)

    // Advanced
    val verboseLogging = bool("verbose_logging", false)
    val readingSpeedCpm = float("reading_speed_cpm", 0f)

    /** User text presets of the reader (JSON list of TextPreset). */
    val readerPresetsJson = string("reader_presets_json", "[]")

    /** Daily reading goal shown in the history and statistics. */
    val dailyGoalMinutes = int("daily_goal_minutes", 20)

    // Profile (1.8.0): the name and avatar of the profile tab and of the shared statistics card. Exported with the
    // other settings, so a backup restores the profile on a new phone.
    /** Name shown in the profile; "" = not set (the profile says "Reader"). */
    val profileName = string("profile_name", "")

    /** Emoji used as the avatar; "" = the first letter of [profileName]. */
    val profileAvatar = string("profile_avatar", "")

    // App updates (GitHub Releases) and "What's new"
    /** Look for a new version once a day at start. Off by default: the app only goes online when asked to. */
    val updateAutoCheck = bool("update_auto_check", false)

    /** When the last update check finished, for the daily check. */
    val updateCheckedAt = long("update_checked_at", 0)

    /** Version of the newest release found by the last check ("" = none): the dot on Settings while it is newer. */
    val updateLatest = string("update_latest", "")

    /** Mihon parity: release tag the user chose to skip; the update dot/check stay quiet for this version. */
    val skipUpdateVersion = string("skip_update_version", "")

    /** Version whose catalog banner the user closed with its cross; a newer release brings the banner back. */
    val updateDismissedVersion = string("update_dismissed_version", "")

    /** When the last successful check finished: the release dialog shows it after a later failure. */
    val updateLastSuccessAt = long("update_last_success_at", 0)

    /** Earliest moment of the next request (interval after a success, short backoff after a failure). */
    val updateNextAttemptAt = long("update_next_attempt_at", 0)

    /** Per-title state of the "link a tracker" hint (C2): "<itemId>:<time>" or "<itemId>:forever". */
    val trackPromptState = stringSet("track_prompt_state")
    val trackPromptCompletedTitles = stringSet("track_prompt_completed_titles")

    /** "The furthest progress wins" (D2): the maximum of Yomu and the linked services moves the laggards. */
    val trackAlignProgress = bool("track_align_progress", false)

    /** versionCode whose "What's new" the user has seen; 0 = none yet. */
    val whatsNewSeen = long("whats_new_seen", 0)

    /** Time of the newest crash report the user was told about at start (1.9.0); 0 = none. */
    val crashSeenAt = long("crash_seen_at", 0)

    /** Keys that are never exported to a backup or sync file. */
    private val privateKeys = setOf(
        "pin_hash", "deepl_key", "libre_key", "llm_key", "webdav_password", "github_token",
        "dropbox_refresh_token", "onedrive_refresh_token", "dropbox_pending_auth", "onedrive_pending_auth",
    )

    /** State of this installation, not a preference: never exported, and a backup never overwrites it. */
    private val deviceKeys =
        setOf(
            "update_checked_at", "update_latest", "whats_new_seen", "crash_seen_at", "last_sync_error", "extension_trust_migrated",
            "update_dismissed_version", "update_last_success_at", "update_next_attempt_at",
            "dropbox_account_json", "onedrive_account_json", "gdrive_account_json",
            "dropbox_revoked", "onedrive_revoked", "gdrive_revoked",
            "catalog_hero_recent_keys",
        )

    /** Exports all stored preferences as typed JSON (used by backup). Secrets are skipped unless [includeSecrets]. */
    suspend fun exportJson(includeSecrets: Boolean = false): JsonObject {
        val prefs = store.data.first().asMap()
        val map = LinkedHashMap<String, JsonElement>()
        for ((k, v) in prefs) {
            if (!includeSecrets && k.name in privateKeys) continue
            if (k.name in deviceKeys) continue
            map[k.name] = when (v) {
                is Boolean -> JsonObject(mapOf("t" to JsonPrimitive("b"), "v" to JsonPrimitive(v)))
                is Int -> JsonObject(mapOf("t" to JsonPrimitive("i"), "v" to JsonPrimitive(v)))
                is Long -> JsonObject(mapOf("t" to JsonPrimitive("l"), "v" to JsonPrimitive(v)))
                is Float -> JsonObject(mapOf("t" to JsonPrimitive("f"), "v" to JsonPrimitive(v)))
                is Double -> JsonObject(mapOf("t" to JsonPrimitive("d"), "v" to JsonPrimitive(v)))
                is String -> JsonObject(mapOf("t" to JsonPrimitive("s"), "v" to JsonPrimitive(v)))
                is Set<*> -> JsonObject(mapOf("t" to JsonPrimitive("ss"), "v" to JsonArray(v.map { JsonPrimitive(it.toString()) })))
                else -> continue
            }
        }
        return JsonObject(map)
    }

    /** Level of the one-time upgrades of stored values that already ran, see [migrate]. */
    private val migrationLevel = int(MIGRATION_KEY, 0)

    /**
     * One-time upgrades of stored values, run at start and after a settings import.
     * 1: manga reads left to right by default (1.2.0). Older versions stored their right-to-left default
     * together with any other manga setting, so the stored direction is switched once; per-book choices stay.
     * 2: secrets written as plaintext are encrypted with the Keystore key; retried on every start until it succeeds.
     */
    suspend fun migrate() {
        val level = migrationLevel.get()
        if (level < 1) {
            if (store.data.first()[mangaSettings.key] != null) {
                mangaSettings.update { if (it.direction == MangaDirection.RTL) it.copy(direction = MangaDirection.LTR) else it }
            }
        }
        // Level 2 used to encrypt the secrets written by older versions right here. That step no longer depends on the
        // level: a Keystore that was unavailable during the upgrade must be retried at the next start.
        encryptLegacySecrets()
        if (level < 3) {
            // Calmer 2.5.0 defaults: reading does not take over the screen brightness, screen-edge brightness/warm
            // gestures and volume-key page turns start off, and the navigation bar shows no labels. Applied once to
            // stored values as well; anything the user changes after this upgrade is kept.
            val prefs = store.data.first()
            if (prefs[navLabels.key] != null) navLabels.set(false)
            if (prefs[commonReader.key] != null) {
                commonReader.update {
                    it.copy(brightness = -1f, edgeGestures = false, edgeBrightness = false, edgeWarm = false, volumeKeys = false)
                }
            }
            if (prefs[mangaSettings.key] != null) mangaSettings.update { it.copy(volumeKeys = false) }
        }
        if (level < MIGRATION_LEVEL) migrationLevel.set(MIGRATION_LEVEL)
    }

    /**
     * Encrypts secrets stored as plaintext by older versions. A missing Keystore does not lose the value: it is left as
     * left as is and the next start tries again. The write re-reads the stored value under the DataStore lock, so a
     * save that lands while the migration runs wins; it is already encrypted and the migration leaves it alone.
     */
    private suspend fun encryptLegacySecrets() {
        val legacy = store.data.first()
        val pending = privateKeys.any { name ->
            val raw = legacy[stringPreferencesKey(name)]
            raw != null && raw.isNotEmpty() && !SecretCipher.isEncoded(raw)
        }
        if (!pending) return
        store.editOffMain { prefs ->
            privateKeys.forEach { name ->
                val key = stringPreferencesKey(name)
                val raw = prefs[key] ?: return@forEach
                if (raw.isEmpty() || SecretCipher.isEncoded(raw)) return@forEach
                secretCipher.encode(raw)?.let { prefs[key] = it }
            }
        }
    }

    suspend fun importJson(obj: JsonObject) {
        store.editOffMain { p ->
            // A backup of an older version has not seen the newer upgrades: run them again for its values.
            if (MIGRATION_KEY !in obj) p.remove(intPreferencesKey(MIGRATION_KEY))
            for ((name, el) in obj) {
                if (name in privateKeys || name in deviceKeys) continue
                val o = runCatching { el.jsonObject }.getOrNull() ?: continue
                val type = o["t"]?.jsonPrimitive?.content ?: continue
                val v = o["v"] ?: continue
                runCatching {
                    when (type) {
                        "b" -> p[booleanPreferencesKey(name)] = v.jsonPrimitive.boolean
                        "i" -> p[intPreferencesKey(name)] = v.jsonPrimitive.int
                        "l" -> p[longPreferencesKey(name)] = v.jsonPrimitive.long
                        "f" -> p[floatPreferencesKey(name)] = v.jsonPrimitive.float
                        "d" -> p[doublePreferencesKey(name)] = v.jsonPrimitive.double
                        "s" -> p[stringPreferencesKey(name)] = v.jsonPrimitive.content
                        "ss" -> p[stringSetPreferencesKey(name)] = v.jsonArray.map { it.jsonPrimitive.content }.toSet()
                    }
                }
            }
        }
        migrate()
    }

    suspend fun resetAll() {
        store.editOffMain { it.clear() }
    }

    /** Atomically switches the Data Saver mode (`OFF`, `MOBILE_ONLY`, `ALWAYS`) and mirrors legacy `dataSaver`. */
    suspend fun setDataSaverMode(mode: String) {
        val normalized = mode.uppercase()
        store.editOffMain { p ->
            p[dataSaverMode.key] = normalized
            p[dataSaver.key] = normalized != "OFF"
            if (normalized != "OFF" && p[dataSaverCovers.key].isNullOrEmpty()) {
                val preset = (p[dataSaverPreset.key] ?: "BALANCED").uppercase()
                val defaultCover = if (preset == "STRICT") "CACHE_ONLY" else "WIFI_ONLY"
                p[dataSaverCovers.key] = defaultCover
                p[coversOnMobile.key] = false
            }
        }
    }

    /** Applies a Telegram-style Data Saver preset (`BALANCED` or `STRICT`) and mirrors legacy `coversOnMobile`. */
    suspend fun applyDataSaverPreset(preset: String) {
        val normalized = preset.uppercase()
        store.editOffMain { p ->
            p[dataSaverPreset.key] = normalized
            when (normalized) {
                "STRICT" -> {
                    p[dataSaverCovers.key] = "CACHE_ONLY"
                    p[coversOnMobile.key] = false
                    p[dataSaverPreload.key] = "OFF"
                    p[dataSaverLowQuality.key] = true
                    p[dataSaverPauseBackground.key] = true
                }
                "BALANCED" -> {
                    p[dataSaverCovers.key] = "WIFI_ONLY"
                    p[coversOnMobile.key] = false
                    p[dataSaverPreload.key] = "ONE_PAGE"
                    p[dataSaverLowQuality.key] = true
                    p[dataSaverPauseBackground.key] = true
                }
            }
        }
    }

    /** Updates an individual Data Saver policy knob and marks the preset as `CUSTOM`. */
    suspend fun setDataSaverCovers(policy: String) {
        val normalized = policy.uppercase()
        store.editOffMain { p ->
            p[dataSaverCovers.key] = normalized
            p[coversOnMobile.key] = normalized == "ALWAYS"
            p[dataSaverPreset.key] = "CUSTOM"
        }
    }

    suspend fun setDataSaverPreload(policy: String) {
        store.editOffMain { p ->
            p[dataSaverPreload.key] = policy.uppercase()
            p[dataSaverPreset.key] = "CUSTOM"
        }
    }

    suspend fun setDataSaverLowQuality(enabled: Boolean) {
        store.editOffMain { p ->
            p[dataSaverLowQuality.key] = enabled
            p[dataSaverPreset.key] = "CUSTOM"
        }
    }

    suspend fun setDataSaverPauseBackground(enabled: Boolean) {
        store.editOffMain { p ->
            p[dataSaverPauseBackground.key] = enabled
            p[dataSaverPreset.key] = "CUSTOM"
        }
    }

    companion object {
        val DEFAULT_HIDDEN_NAV_TABS = setOf("DICTIONARY")

        private const val MIGRATION_KEY = "settings_migration"
        private const val MIGRATION_LEVEL = 3

        /** The Android Keystore alias of the settings secrets: the file is useless without this key. */
        const val ALIAS = "yomu_settings_secrets"

        const val DEFAULT_LLM_PROMPT =
            "Translate the following text from {from} to {to}. Keep the meaning, tone and formatting. Reply with the translation only.\n\n{text}"

        fun defaultSelectionActions(): List<SelectionActionConfig> = listOf(
            SelectionAction.HIGHLIGHT, SelectionAction.NOTE, SelectionAction.MEANING, SelectionAction.TRANSLATE,
            SelectionAction.SAVE_WORD, SelectionAction.COPY, SelectionAction.QUOTE, SelectionAction.SHARE,
            SelectionAction.UNDERLINE, SelectionAction.STRIKE, SelectionAction.SEARCH_BOOK, SelectionAction.SEARCH_WEB,
            SelectionAction.SPEAK, SelectionAction.SELECT_SENTENCE, SelectionAction.SELECT_PARAGRAPH,
            SelectionAction.SHARE_IMAGE, SelectionAction.BOOKMARK, SelectionAction.DICTIONARY, SelectionAction.CUSTOM,
        ).map { SelectionActionConfig(it, enabled = it != SelectionAction.CUSTOM) }
    }
}


@kotlinx.serialization.Serializable
data class CatalogSearchPreset(
    val name: String,
    val tags: Set<String> = emptySet(),
    val format: String? = null,
    val pinned: Boolean = false,
    val hideLibrary: Boolean = false,
    val withCover: Boolean = false,
    val alphabetical: Boolean = false,
    val strictTags: Boolean = false,
    val formats: Set<String> = emptySet(),
    val excludedFormats: Set<String> = emptySet(),
    val unpinnedOnly: Boolean = false,
    val libraryOnly: Boolean = false,
    val withoutCover: Boolean = false,
    val descending: Boolean = false,
)
