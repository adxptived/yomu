package app.yomu

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.IntentCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.CrashReport
import app.yomu.core.common.ErrorLog
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.runCatchingApp
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.NavContinueMode
import app.yomu.core.datastore.SecretState
import app.yomu.core.ui.components.HintStore
import app.yomu.core.ui.components.LauncherIcons
import app.yomu.core.ui.components.NavTab
import app.yomu.core.ui.theme.Accent
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.data.library.ImportOutcome
import app.yomu.data.library.ImportService
import app.yomu.data.repository.ReadingHistoryItem
import app.yomu.data.repository.ReadingHistoryRepository
import app.yomu.data.work.Notifications
import app.yomu.feature.audio.AudioSessionActivity
import app.yomu.feature.settings.AppUpdates
import app.yomu.profile.ProfileTrackingViewModel
import app.yomu.profile.ProfileViewModel
import app.yomu.profile.RatingsViewModel
import app.yomu.ui.WhatsNew
import app.yomu.ui.whatsNewSince
import app.yomu.widget.ContinueWidgets
import app.yomu.widget.NewChaptersWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.bind
import org.koin.dsl.module

val appModule = module {
    single { app.yomu.core.common.AppScope() }
    single { AppLockController(get()) }
    single { AutoSync(androidContext(), get()) }
    single { app.yomu.data.backup.GitHubOAuthConfig(BuildConfig.GITHUB_CLIENT_ID) }
    single {
        app.yomu.data.backup.AppFolderOAuthConfig(
            BuildConfig.DROPBOX_CLIENT_ID,
            BuildConfig.ONEDRIVE_CLIENT_ID,
            BuildConfig.GDRIVE_CLIENT_ID,
        )
    }
    // OAuth client ids of the tracking services, set at build time (docs/TRACKING.md); the user can enter their own.
    single {
        app.yomu.data.tracking.TrackerKeys(
            anilistClientId = BuildConfig.ANILIST_CLIENT_ID,
            malClientId = BuildConfig.MAL_CLIENT_ID,
            shikimoriClientId = BuildConfig.SHIKIMORI_CLIENT_ID,
            shikimoriClientSecret = BuildConfig.SHIKIMORI_CLIENT_SECRET,
        )
    }
    single<HintStore> { SettingsHintStore(get()) }
    single { AppLauncherIcons(androidContext()) } bind LauncherIcons::class
    viewModel { MainViewModel(get(), get(), get(), get(), get()) }
    // The audiobook notification opens the player of its book (through the widget action that opens a book).
    single<AudioSessionActivity> {
        AudioSessionActivity { context, bookId ->
            val intent = android.content.Intent(context, YomuActivity::class.java)
                .setAction(ContinueWidgets.ACTION_OPEN_BOOK)
                .putExtra(ContinueWidgets.EXTRA_ID, bookId)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
            android.app.PendingIntent.getActivity(context, 0, intent, android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
    viewModel { ProfileViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { ProfileTrackingViewModel(get(), get(), get()) }
    viewModel {
        val db: app.yomu.core.database.YomuDatabase = get()
        RatingsViewModel(db.ratings(), db.books(), db.catalog(), get())
    }
}

/** One-time hints ("tap a word", "tap zones") remembered in the settings. */
class SettingsHintStore(private val settings: AppSettings) : HintStore {
    override suspend fun isShown(key: String): Boolean = key in settings.shownHints.get()
    override suspend fun markShown(key: String) = settings.shownHints.update { it + key }
}

/**
 * The lock is on when the user turned it on and a PIN hash is stored. A hash that cannot be read still counts: it is
 * not "no PIN", and opening the app without asking would silently turn the lock off on a device whose Keystore key is
 * lost or still locked after a restart. The lock screen offers the way out (a retry or a data-preserving reset).
 */
internal fun shouldLock(appLock: Boolean, pin: SecretState): Boolean = appLock && pin !is SecretState.Empty

/**
 * App lock state. The app is locked on a cold start and after it was in the background for longer than the
 * configured timeout (0 = any time it leaves the screen).
 */
class AppLockController(private val settings: AppSettings) : DefaultLifecycleObserver {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _locked = MutableStateFlow<Boolean?>(null)

    /** `null` until the settings are read. */
    val locked: StateFlow<Boolean?> = _locked.asStateFlow()

    @Volatile private var enabled = false

    @Volatile private var timeoutMs = 0L
    private var backgroundAt = 0L

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start() {
        scope.launch {
            settings.appLock.flow
                .flatMapLatest { on ->
                    if (!on) flowOf(false)
                    else settings.pinHash.secretState.map { pin -> shouldLock(true, pin) }
                }
                .flowOn(Dispatchers.IO)
                .collect { on ->
                    if (_locked.value == null) _locked.value = on
                    if (!on) _locked.value = false
                    enabled = on
                }
        }
        scope.launch { settings.lockTimeoutSeconds.flow.collect { timeoutMs = it * 1000L } }
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    override fun onStop(owner: LifecycleOwner) {
        backgroundAt = SystemClock.elapsedRealtime()
    }

    override fun onStart(owner: LifecycleOwner) {
        val away = SystemClock.elapsedRealtime() - backgroundAt
        if (enabled && backgroundAt > 0 && away >= maxOf(timeoutMs, MIN_AWAY_MS)) _locked.value = true
    }

    fun unlock() {
        _locked.value = false
    }

    private companion object {
        /** Ignore very short trips (permission dialogs, the biometric prompt itself). */
        const val MIN_AWAY_MS = 1_500L
    }
}

internal val defaultNavTabs = NavTab.visible(emptyList(), AppSettings.DEFAULT_HIDDEN_NAV_TABS)

data class AppUiState(
    val theme: ThemeConfig,
    val haptics: Boolean,
    val reduceMotion: Boolean,
    val dimTopBars: Boolean,
    val onboardingDone: Boolean,
    val secureScreen: Boolean,
    /** Names under every navigation icon (otherwise only under the selected one). */
    val navLabels: Boolean = false,
    /** Tabs of the navigation bar in the user's order; the first one opens at start. */
    val navTabs: List<NavTab> = defaultNavTabs,
)

sealed interface MainEvent {
    data class OpenBook(val bookId: Long) : MainEvent
    data class OpenBookDetails(val bookId: Long) : MainEvent
    data class Lookup(val text: String) : MainEvent
    data class Imported(val added: Int, val failed: Int, val error: Throwable?) : MainEvent

    /** "Add to Mihon/Tachiyomi" links of extension repositories (tachiyomi://add-repo?url=…, mihon://extension-store?url=…). */
    data class AddExtensionStore(val url: String) : MainEvent

    /** A tap on a download notification. */
    data object OpenDownloads : MainEvent
    data object OpenCatalog : MainEvent

    /** An online chapter to read (the "Continue reading" widget). */
    data class OpenChapter(val chapterId: Long) : MainEvent
    data class OpenTitle(val entryId: Long) : MainEvent

    /** A link shared to Yomu: the connection wizard opens on it instead of guessing what the link is. */
    data class AddSource(val url: String) : MainEvent

    /** Deep links from home-screen widgets. */
    data object OpenStats : MainEvent
    data object OpenReview : MainEvent
    data object OpenSearch : MainEvent
}

/**
 * Global UI settings, handling of incoming intents ("Open with", "Share", "Look up"), "What's new", the report of a
 * crash of the previous run and the update check.
 */
class MainViewModel(
    val settings: AppSettings,
    private val importer: ImportService,
    private val updates: AppUpdates,
    private val history: ReadingHistoryRepository,
    private val lock: AppLockController,
) : ViewModel() {
    private val restoreDecision = MutableStateFlow(false)
    val startupChecked = restoreDecision.asStateFlow()

    val state: StateFlow<AppUiState?> = combine(
        combine(settings.themeMode.flow, settings.dynamicColor.flow, settings.amoled.flow, settings.accent.flow, settings.accentCustom.flow) { mode, dynamic, amoled, accent, custom ->
            ThemeConfig(
                mode = runCatching { ThemeMode.valueOf(mode) }.getOrDefault(ThemeMode.DARK),
                dynamicColor = dynamic,
                amoled = amoled,
                accent = runCatching { Accent.valueOf(accent) }.getOrDefault(Accent.YOMU),
                customColor = custom,
            )
        }.combine(settings.vividGlassButtons.flow) { theme, vivid -> theme.copy(vividGlassButtons = vivid) },
        combine(settings.haptics.flow, settings.reduceMotion.flow, settings.dimTopBars.flow, ::Triple),
        combine(settings.navLabels.flow, settings.navTabOrder.flow, settings.navTabsHidden.flow) { labels, order, hidden ->
            labels to NavTab.visible(order, hidden)
        },
        settings.onboardingDone.flow, settings.secureScreen.flow,
    ) { theme, (haptics, reduce, dimTopBars), (labels, tabs), onboarding, secure -> AppUiState(theme, haptics, reduce, dimTopBars, onboarding, secure, labels, tabs) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _events = Channel<MainEvent>(Channel.BUFFERED)
    private val incomingIntents = Channel<Intent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()
    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing.asStateFlow()

    private val _whatsNew = MutableStateFlow<List<WhatsNew>>(emptyList())

    /** Releases for the "What's new" sheet, once after an update; empty the rest of the time. */
    val whatsNew: StateFlow<List<WhatsNew>> = _whatsNew.asStateFlow()

    private val _crash = MutableStateFlow<CrashReport?>(null)

    /**
     * The report of a crash of this version that the user has not seen yet (1.9.0): the app offers to send it once,
     * after the restart. Reports stay on the device unless the user shares one.
     */
    val crash: StateFlow<CrashReport?> = _crash.asStateFlow()

    /** Version of a newer release found by a check: a dot on the Settings tab. */
    val updateAvailable: StateFlow<String?> = updates.available.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Incognito mode is indicated above the navigation dock. */
    val incognito: StateFlow<Boolean> = settings.incognito.flow.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val continueReading: StateFlow<ReadingHistoryItem?> = combine(
        settings.navContinue.flow, settings.navContinueMode.flow, settings.incognito.flow, lock.locked,
    ) { enabled, mode, privateMode, locked -> mode.takeIf { enabled && !privateMode && locked == false } }
        .flatMapLatest { mode ->
            when (mode) {
                null -> flowOf(null)
                NavContinueMode.RECENT -> history.observeRecent(1).map { it.firstOrNull() }
                else -> history.observe().map { latestForShortcut(it, mode) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun continueLatest(item: ReadingHistoryItem, details: Boolean = false) = viewModelScope.launch(ScreenErrors) {
        if (!canContinue(item)) return@launch
        val event = item.bookId?.let { if (details) MainEvent.OpenBookDetails(it) else MainEvent.OpenBook(it) }
            ?: item.catalogItemId?.let { id ->
                val chapter = if (details) null else withContext(Dispatchers.IO) { history.resumeChapter(id, item.chapterId) }
                if (chapter == null) MainEvent.OpenTitle(id) else MainEvent.OpenChapter(chapter)
            }
        if (event != null && canContinue(item)) _events.send(event)
    }

    private suspend fun canContinue(item: ReadingHistoryItem): Boolean =
        lock.locked.value == false && !settings.incognito.get() && settings.navContinue.get() &&
            latestForShortcut(listOf(item), settings.navContinueMode.get()) != null && continueReading.value == item

    /** The "new chapters" widget asked for the updates feed: the catalog opens on it once, then clears this. */
    private val _openUpdates = MutableStateFlow(false)
    val openUpdates: StateFlow<Boolean> = _openUpdates.asStateFlow()

    fun updatesOpened() {
        _openUpdates.value = false
    }

    fun setIncognito(on: Boolean) = viewModelScope.launch(ScreenErrors) { settings.incognito.set(on) }

    fun setDataSaverMode(mode: String) = viewModelScope.launch(ScreenErrors) { settings.setDataSaverMode(mode) }

    fun applyDataSaverPreset(preset: String) = viewModelScope.launch(ScreenErrors) { settings.applyDataSaverPreset(preset) }

    val hideCovers: StateFlow<Boolean> = settings.hideCovers.flow.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    init {
        viewModelScope.launch(ScreenErrors) {
            for (intent in incomingIntents) {
                lock.locked.first { it == false }
                runCatchingApp { dispatchIntent(intent) }.onFailure { ErrorLog.handled(it) }
            }
        }
        viewModelScope.launch(ScreenErrors) {
            val code = BuildConfig.VERSION_CODE.toLong()
            val seen = settings.whatsNewSeen.get()
            if (seen >= code) return@launch
            // A new installation: everything is new, onboarding tells about it.
            val releases = if (settings.onboardingDone.get()) whatsNewSince(seen, code) else emptyList()
            if (releases.isEmpty()) settings.whatsNewSeen.set(code) else _whatsNew.value = releases
        }
        viewModelScope.launch(ScreenErrors) {
            val report = withContext(Dispatchers.IO) { ErrorLog.lastCrash(BuildConfig.VERSION_NAME) } ?: return@launch
            if (report.time > settings.crashSeenAt.get()) _crash.value = report
        }
        viewModelScope.launch(ScreenErrors) {
            // Off by default; when on, it waits until the first screen has settled.
            delay(UPDATE_CHECK_DELAY_MS)
            updates.checkIfDue()
        }
        viewModelScope.launch(ScreenErrors) {
            if (!settings.openLastBookOnStartup.get() || settings.incognito.get()) return@launch
            if (!settings.onboardingDone.get()) return@launch
            lock.locked.first { it == false }
            val latest = withContext(Dispatchers.IO) {
                history.observe().first().firstOrNull()
            } ?: return@launch
            val event = latest.bookId?.let { MainEvent.OpenBook(it) }
                ?: latest.catalogItemId?.let { id ->
                    val chapter = withContext(Dispatchers.IO) { history.resumeChapter(id, latest.chapterId) }
                    if (chapter == null) MainEvent.OpenTitle(id) else MainEvent.OpenChapter(chapter)
                }
            if (event != null) _events.send(event)
        }.invokeOnCompletion { restoreDecision.value = true }
    }

    fun dismissWhatsNew() {
        _whatsNew.value = emptyList()
        viewModelScope.launch(ScreenErrors) { settings.whatsNewSeen.set(BuildConfig.VERSION_CODE.toLong()) }
    }

    /** The crash report was sent, copied or closed: it is not offered again. */
    fun dismissCrash() {
        val report = _crash.value ?: return
        _crash.value = null
        viewModelScope.launch(ScreenErrors) { settings.crashSeenAt.set(report.time) }
    }

    fun handleIntent(intent: Intent?) {
        if (intent != null) incomingIntents.trySend(Intent(intent))
    }

    private fun dispatchIntent(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { data ->
                val store = storeLink(data)
                val source = sourceLink(data)
                when {
                    store != null -> _events.trySend(MainEvent.AddExtensionStore(store))
                    source != null -> _events.trySend(MainEvent.AddSource(source))
                    data.scheme == "tachiyomi" || data.scheme == "mihon" || data.scheme == "yomu" || data.scheme == "lnreader" -> Unit
                    else -> importAndOpen(listOf(data))
                }
            }
            Intent.ACTION_SEND -> {
                val stream = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                when {
                    stream != null -> importAndOpen(listOf(stream))
                    // A shared link opens the connection wizard: it recognises a catalogue, a feed, an audio file or
                    // a web page that advertises one, and only saves after the reader confirms what was found.
                    URL_IN_TEXT.containsMatchIn(text) -> {
                        // A browser shares "Title\nhttps://…": only the address itself belongs in the wizard field.
                        val url = URL_IN_TEXT.find(text)?.value?.trimEnd('.', ',', ')', ']', '>', ';') ?: text
                        _events.trySend(MainEvent.AddSource(url))
                    }
                    text.isNotEmpty() -> _events.trySend(MainEvent.Lookup(text.take(MAX_LOOKUP)))
                }
            }
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.takeIf { it.isNotEmpty() }?.let { importAndOpen(it) }
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() }?.let { _events.trySend(MainEvent.Lookup(it.take(MAX_LOOKUP))) }
            Notifications.ACTION_OPEN_DOWNLOADS -> _events.trySend(MainEvent.OpenDownloads)
            // Rows of the "Continue reading" widget.
            ContinueWidgets.ACTION_OPEN_BOOK -> intent.getLongExtra(ContinueWidgets.EXTRA_ID, -1).takeIf { it > 0 }
                ?.let { _events.trySend(MainEvent.OpenBook(it)) }
            ContinueWidgets.ACTION_OPEN_ONLINE -> intent.getLongExtra(ContinueWidgets.EXTRA_ID, -1).takeIf { it > 0 }?.let { openOnline(it) }
            // Rows of the "New chapters" widget open the chapter itself.
            NewChaptersWidgets.ACTION_OPEN_CHAPTER -> intent.getLongExtra(NewChaptersWidgets.EXTRA_ID, -1).takeIf { it > 0 }
                ?.let { _events.trySend(MainEvent.OpenChapter(it)) }
            // The header of that widget opens the updates feed of the catalog.
            NewChaptersWidgets.ACTION_OPEN_UPDATES -> {
                _openUpdates.value = true
                _events.trySend(MainEvent.OpenCatalog)
            }
            // Deep links from Streak, Flashcard, and Quick Hub widgets.
            app.yomu.widget.WidgetIntents.ACTION_OPEN_STATS -> _events.trySend(MainEvent.OpenStats)
            app.yomu.widget.WidgetIntents.ACTION_OPEN_REVIEW -> _events.trySend(MainEvent.OpenReview)
            app.yomu.widget.WidgetIntents.ACTION_OPEN_SEARCH -> _events.trySend(MainEvent.OpenSearch)
        }
    }

    /** An online title of the widget: the chapter to continue with, or the title page when it has no chapters yet. */
    private fun openOnline(itemId: Long) = viewModelScope.launch(ScreenErrors) {
        val chapter = withContext(Dispatchers.IO) { history.resumeChapter(itemId, null) }
        _events.send(if (chapter != null) MainEvent.OpenChapter(chapter) else MainEvent.OpenTitle(itemId))
    }

    private fun importAndOpen(uris: List<Uri>) = viewModelScope.launch(ScreenErrors) {
        _importing.value = true
        // Access to shared files is temporary, so they are always copied into the library.
        val results = runCatching { importer.import(uris, link = false) }
            .onFailure { if (it is kotlinx.coroutines.CancellationException) { _importing.value = false; throw it } }
            .getOrElse { e -> listOf(ImportOutcome.Failed("", e)) }
        _importing.value = false
        val opened = results.mapNotNull {
            when (it) {
                is ImportOutcome.Added -> it.bookId
                is ImportOutcome.Duplicate -> it.bookId
                is ImportOutcome.Failed -> null
            }
        }
        val failed = results.filterIsInstance<ImportOutcome.Failed>()
        if (uris.size == 1 && opened.size == 1) {
            _events.send(MainEvent.OpenBook(opened.first()))
        } else {
            _events.send(MainEvent.Imported(results.count { it is ImportOutcome.Added }, failed.size, failed.firstOrNull()?.error))
        }
        if (uris.size == 1 && failed.isNotEmpty()) _events.send(MainEvent.Imported(0, 1, failed.first().error))
    }

    fun finishOnboarding(openCatalog: Boolean = false) = viewModelScope.launch(ScreenErrors) {
        settings.onboardingDone.set(true)
        if (openCatalog) _events.send(MainEvent.OpenCatalog)
    }

    companion object {
        private const val MAX_LOOKUP = 200
        private const val UPDATE_CHECK_DELAY_MS = 5_000L
        private val URL_IN_TEXT = Regex("""(?:https?|opds(?:\+https?)?|tachiyomi|mihon|lnreader|yomu)://\S+""", RegexOption.IGNORE_CASE)

        /** The repository address of an extension-store deep link, or null. */
        fun storeLink(data: Uri): String? {
            val scheme = data.scheme?.lowercase()
            val host = data.host?.lowercase()
            val isStore = (scheme == "tachiyomi" && host == "add-repo") ||
                (scheme == "mihon" && (host == "extension-store" || host == "add-repo")) ||
                (scheme == "yomu" && host == "add-repo")
            if (!isStore) return null
            return data.getQueryParameter("url")?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        }

        /** The normalized source URL of an `opds://`, `opds+http(s)://`, `lnreader://`, or `yomu://add-source` deep link. */
        fun sourceLink(data: Uri): String? {
            val scheme = data.scheme?.lowercase() ?: return null
            return when (scheme) {
                "opds" -> data.toString().replaceFirst(Regex("^opds://", RegexOption.IGNORE_CASE), "https://")
                "opds+http" -> data.toString().replaceFirst(Regex("^opds\\+http://", RegexOption.IGNORE_CASE), "http://")
                "opds+https" -> data.toString().replaceFirst(Regex("^opds\\+https://", RegexOption.IGNORE_CASE), "https://")
                "lnreader" -> data.getQueryParameter("url")?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                    ?: data.toString().replaceFirst(Regex("^lnreader://", RegexOption.IGNORE_CASE), "https://")
                "yomu" -> if (data.host?.equals("add-source", ignoreCase = true) == true) {
                    data.getQueryParameter("url")?.trim().orEmpty()
                } else null
                else -> null
            }
        }
    }
}

internal fun latestForShortcut(items: List<ReadingHistoryItem>, mode: NavContinueMode): ReadingHistoryItem? =
    items.firstOrNull { item ->
        when (mode) {
            NavContinueMode.RECENT -> item.bookId != null || item.catalogItemId != null
            NavContinueMode.BOOKS -> item.bookId != null && !item.isAudio && !item.isManga
            NavContinueMode.MANGA_AND_NOVELS -> !item.isAudio && (item.catalogItemId != null || item.isManga)
            NavContinueMode.AUDIO -> item.isAudio
        }
    }
