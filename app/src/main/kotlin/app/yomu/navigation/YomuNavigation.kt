package app.yomu.navigation

import android.os.Bundle
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.yomu.MainEvent
import app.yomu.MainViewModel
import app.yomu.defaultNavTabs
import app.yomu.R
import app.yomu.core.common.ErrorLog
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SettingsJson
import app.yomu.core.ui.components.FloatingNavBarDefaults
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.network.DataSaver
import app.yomu.core.network.TrafficMeter
import app.yomu.core.ui.components.DataSaverIndicator
import app.yomu.core.ui.components.DataSaverQuickDialog
import app.yomu.core.ui.components.IncognitoIndicator
import app.yomu.core.ui.components.LocalNavAnimatedScope
import app.yomu.core.ui.components.LocalNavActionDiameter
import app.yomu.core.ui.components.LocalNavBarHidden
import app.yomu.core.ui.components.LocalNavBarInset
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.NavResumeAction
import app.yomu.core.ui.components.NavTab
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.item
import app.yomu.core.ui.components.yomuCoverDetailEnter
import app.yomu.core.ui.components.yomuCoverDetailExit
import app.yomu.core.ui.components.yomuCoverDetailPopEnter
import app.yomu.core.ui.components.yomuCoverDetailPopExit
import app.yomu.core.ui.components.yomuImmersiveEnter
import app.yomu.core.ui.components.yomuImmersiveExit
import app.yomu.core.ui.components.yomuImmersivePopEnter
import app.yomu.core.ui.components.yomuImmersivePopExit
import app.yomu.core.ui.components.yomuModalEnter
import app.yomu.core.ui.components.yomuModalExit
import app.yomu.core.ui.components.yomuModalPopEnter
import app.yomu.core.ui.components.yomuModalPopExit
import app.yomu.core.ui.components.yomuPopEnter
import app.yomu.core.ui.components.yomuPopExit
import app.yomu.core.ui.components.yomuPushEnter
import app.yomu.core.ui.components.yomuPushExit
import app.yomu.data.audio.YouTubeAuth
import app.yomu.data.repository.toJson
import app.yomu.data.source.SourceManager
import app.yomu.domain.model.BookFormat
import app.yomu.domain.model.BookReaderSettings
import app.yomu.domain.model.TextReaderSettings
import app.yomu.domain.repository.BookRepository
import app.yomu.feature.annotations.AnnotationsScreen
import app.yomu.feature.audio.AudioController
import app.yomu.feature.audio.AudioPlayerScreen
import app.yomu.feature.audio.NowPlayingBar
import app.yomu.feature.catalog.BrowseArgs
import app.yomu.feature.catalog.CatalogHomeViewModel
import app.yomu.feature.catalog.CatalogSmartFeedScreen
import app.yomu.feature.catalog.CatalogSmartFeedViewModel
import app.yomu.feature.catalog.ExtensionsScreen
import app.yomu.feature.catalog.GlobalSearchScreen
import app.yomu.feature.catalog.MetadataMatchScreen
import app.yomu.feature.catalog.OnlineLibraryPane
import app.yomu.feature.catalog.SearchArgs
import app.yomu.feature.catalog.SourceBrowseScreen
import app.yomu.feature.catalog.SourceBrowseViewModel
import app.yomu.feature.catalog.SourceConnectionScreen
import app.yomu.feature.catalog.SourceConnectionViewModel
import app.yomu.feature.catalog.ConnectionMethod
import app.yomu.feature.catalog.SourceSettingsScreen
import app.yomu.feature.catalog.TitleScreen
import app.yomu.feature.catalog.TitleViewModel
import app.yomu.feature.catalog.TrackerTitleScreen
import app.yomu.feature.catalog.UpcomingScreen
import app.yomu.feature.catalog.WebViewScreen
import app.yomu.feature.dictionary.DictionariesScreen
import app.yomu.feature.dictionary.DictionaryScreen
import app.yomu.feature.dictionary.ReviewScreen
import app.yomu.feature.downloads.DownloadsScreen
import app.yomu.feature.editor.EditorScreen
import app.yomu.feature.library.BookDetailsScreen
import app.yomu.feature.library.LibraryScreen
import app.yomu.feature.library.LibraryViewModel
import app.yomu.feature.library.OnlineLibrary
import app.yomu.feature.reader.DocxLayoutScreen
import app.yomu.feature.reader.ReaderArgs
import app.yomu.feature.reader.ReaderScreen
import app.yomu.feature.reader.ReadingStatsScreen
import app.yomu.core.ui.components.AppUpdateBadgeState
import app.yomu.core.ui.components.LocalAppUpdateBadge
import app.yomu.core.ui.components.LocalRatingController
import app.yomu.core.ui.components.YomuTextToolbarHost
import app.yomu.feature.settings.AppUpdates
import app.yomu.feature.settings.CatalogUpdateBanner
import app.yomu.feature.settings.SettingsLinks
import app.yomu.feature.settings.SettingsScreen
import app.yomu.feature.settings.SettingsSection
import app.yomu.feature.settings.UpdateDialog
import app.yomu.feature.translator.LanguagePacksScreen
import app.yomu.feature.translator.TranslationSheet
import app.yomu.feature.translator.TranslationViewModel
import app.yomu.profile.ProfileScreen
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The screens of the [NavTab]s, all inside [HomeRoute] (see [TabsHost]); [trailName] names them in crash reports. */
enum class TopLevel(val tab: NavTab, val trailName: String) {
    LIBRARY(NavTab.LIBRARY, "Library tab"),
    HISTORY(NavTab.HISTORY, "Journal tab"),
    CATALOG(NavTab.CATALOG, "Catalog tab"),
    DICTIONARY(NavTab.DICTIONARY, "Dictionary tab"),
    SETTINGS(NavTab.SETTINGS, "Settings tab"),
    ;

    companion object {
        fun of(tab: NavTab): TopLevel = entries.first { it.tab == tab }
    }
}

/**
 * A destination in the crash reports (1.9.0): the name of its route and its numeric arguments (ids), never texts such
 * as search queries, addresses or positions in a book.
 */
internal fun trailName(destination: NavDestination, arguments: Bundle?): String {
    val name = destination.route?.substringBefore('/')?.substringBefore('?')?.substringAfterLast('.') ?: "?"
    val ids = arguments?.keySet().orEmpty().sorted().mapNotNull { key ->
        @Suppress("DEPRECATION")
        when (val value = arguments?.get(key)) {
            is Long -> value.takeIf { it >= 0 }?.let { "$key=$it" }
            is Int -> value.takeIf { it >= 0 }?.let { "$key=$it" }
            else -> null
        }
    }
    return (listOf(name) + ids).joinToString(" ")
}

@Composable
private fun ReportStartupDestination(onHome: Boolean, reader: Boolean, tabs: TabsState) {
    val activity = androidx.activity.compose.LocalActivity.current as? androidx.activity.ComponentActivity ?: return
    if (activity.fullyDrawnReporter.isFullyDrawnReported) return
    app.yomu.core.ui.components.StartupFrame(
        when {
            reader -> "readerRoute"
            !onHome -> "destination"
            tabs.selected != TopLevel.LIBRARY -> "otherTab"
            else -> null
        },
    )
}

/**
 * App shell: adaptive navigation (bottom bar / rail) for the top-level tabs and all other screens on top.
 * [tabs] are the tabs of the bar in the user's order; the first one is the screen the app opens with. Hidden tabs keep
 * their destinations (the library still links to the catalog and the settings).
 */
@Composable
fun YomuNavigation(main: MainViewModel, reduceMotion: Boolean, navLabels: Boolean = true, tabs: List<NavTab> = defaultNavTabs) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val shown = remember(tabs) { tabs.ifEmpty { defaultNavTabs }.map(TopLevel::of) }
    // The tab the app opens with is fixed for the lifetime of the screen: a new order applies from the next start.
    val tabsState = rememberSaveable(saver = TabsState.Saver) { TabsState(shown.first()) }
    val onHome = entry?.destination?.hasRoute(HomeRoute::class) == true
    if (app.yomu.core.ui.components.LocalReportLibraryFrame.current && entry != null) {
        ReportStartupDestination(onHome, entry?.destination?.hasRoute(ReaderRoute::class) == true, tabsState)
    }
    // Reading, editing and metadata matching take the full work area. Other destinations retain tab navigation.
    val onMetadataMatch = entry?.destination?.hasRoute(MetadataMatchRoute::class) == true
    val immersive = onMetadataMatch || entry?.destination?.isImmersiveRoute() == true
    val context = LocalContext.current
    val resources = LocalResources.current

    // The screen on display for the crash reports, set before the new screen is composed (a crash there names it).
    DisposableEffect(nav, tabsState) {
        val listener = NavController.OnDestinationChangedListener { _, destination, arguments ->
            ErrorLog.screen(if (destination.hasRoute(HomeRoute::class)) tabsState.selected.trailName else trailName(destination, arguments))
        }
        nav.addOnDestinationChangedListener(listener)
        onDispose { nav.removeOnDestinationChangedListener(listener) }
    }

    LaunchedEffect(main, nav) {
        main.events.collect { e ->
            when (e) {
                is MainEvent.OpenBook -> nav.navigate(ReaderRoute(bookId = e.bookId))
                is MainEvent.OpenBookDetails -> nav.navigate(BookDetailsRoute(e.bookId))
                is MainEvent.Lookup -> nav.navigate(LookupRoute(e.text))
                is MainEvent.AddExtensionStore -> nav.navigate(ExtensionsRoute(addStore = e.url))
                MainEvent.OpenDownloads -> nav.navigate(DownloadsRoute) { launchSingleTop = true }
                MainEvent.OpenCatalog -> {
                    nav.returnHome()
                    tabsState.select(TopLevel.CATALOG)
                }
                is MainEvent.OpenChapter -> nav.navigate(ReaderRoute(chapterId = e.chapterId)) { launchSingleTop = true }
                is MainEvent.OpenTitle -> nav.navigate(TitleRoute(e.entryId)) { launchSingleTop = true }
                is MainEvent.AddSource -> nav.openSourceWizard(e.url)
                MainEvent.OpenStats -> nav.navigate(StatsRoute) { launchSingleTop = true }
                MainEvent.OpenReview -> nav.navigate(ReviewRoute) { launchSingleTop = true }
                MainEvent.OpenSearch -> nav.navigate(GlobalSearchRoute()) { launchSingleTop = true }
                is MainEvent.Imported -> {
                    val text = when {
                        e.error != null && e.added == 0 -> errorMessage(context, e.error)
                        else -> resources.getQuantityString(R.plurals.import_result, e.added, e.added) +
                            if (e.failed > 0) " · " + resources.getString(R.string.import_failed_count, e.failed) else ""
                    }
                    Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val adaptive = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfo())
    val appUpdates: AppUpdates = koinInject()
    val update by main.updateAvailable.collectAsStateWithLifecycle()
    val updateDialog by appUpdates.dialog.collectAsStateWithLifecycle()
    val openUpdates by main.openUpdates.collectAsStateWithLifecycle()
    val latest by main.continueReading.collectAsStateWithLifecycle()
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, appUpdates) {
        var firstStart = true
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                // MainViewModel already runs a 5-second deferred check on cold start; skip the immediate first ON_START.
                if (firstStart) firstStart = false else appUpdates.checkIfDue()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val updateBadgeState = update?.let { version ->
        remember(version, appUpdates) {
            AppUpdateBadgeState(version = version, onClick = appUpdates::openDetails)
        }
    }
    val tabLabels = shown.map { androidx.compose.ui.res.stringResource(it.tab.label) }
    val hasUpdate = update != null
    val items = remember(shown, tabLabels, hasUpdate) {
        shown.mapIndexed { idx, top ->
            app.yomu.core.ui.components.NavItem(
                label = tabLabels[idx],
                icon = top.tab.icon,
                selectedIcon = top.tab.selectedIcon,
                badge = top.tab == NavTab.SETTINGS && hasUpdate,
                tab = top.tab,
            )
        }
    }
    // A top-level screen can hide the bar for a while (the library's own bar for selected books takes its place).
    val barHidden = remember { mutableStateOf(false) }
    // The floating bar is drawn over the top-level screens; they leave this much room at the bottom of their lists.
    val navBarsBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val barInset = if (adaptive == NavigationSuiteType.NavigationBar) FloatingNavBarDefaults.height(navLabels) + navBarsBottom else 0.dp
    val incognito by main.incognito.collectAsStateWithLifecycle()
    val resume = remember(latest, incognito, main) {
        latest?.takeUnless { incognito }?.let { item ->
            NavResumeAction(
                title = item.title,
                onResume = { main.continueLatest(item) },
                onDetails = { main.continueLatest(item, details = true) },
                progress = if (item.finished) 1f else item.progress,
            )
        }
    }
    // On the tabs themselves, the library's own bar for selected books can replace the dock for a while.
    val barVisible = !immersive && (!onHome || !barHidden.value)
    val imeDensity = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val imeOpen by remember(imeDensity, imeInsets) {
        androidx.compose.runtime.derivedStateOf { imeInsets.getBottom(imeDensity) > 0 }
    }
    val showIncognito = incognito && barVisible && !imeOpen
    val dataSaverState by DataSaver.state.collectAsStateWithLifecycle()
    val showDataSaver = dataSaverState.active && barVisible && !imeOpen
    var dataSaverQuickOpen by remember { mutableStateOf(false) }
    val navBackdrop = rememberHazeState()
    // Replaying a live WebView into the dock's blur layer
    // can leave the actual page blank on alternating frames.
    val captureBackdrop = entry?.destination?.let {
        it.hasRoute<WebViewRoute>() || it.hasRoute<DocxLayoutRoute>() || it.hasRoute<ReaderRoute>()
    } != true
    // Playing audio has a mini player unless the current destination needs the whole work area.
    val audio: AudioController = koinInject()
    // The position is not part of this state (it changes every second): the bar reads it on its own, so only the bar
    // recomposes while the numbers move.
    val nowPlaying by audio.nowPlaying.collectAsStateWithLifecycle(null)
    val playing = nowPlaying?.takeIf {
        !onMetadataMatch &&
            entry?.destination?.hasRoute(ReaderRoute::class) != true &&
            entry?.destination?.hasRoute(EditorRoute::class) != true
    }
    var tierNavRequest by remember { mutableStateOf(TierListNavRequest()) }
    val ratingController = rememberAppRatingController(
        db = koinInject(),
        settings = main.settings,
        onOpenTierList = { workKey ->
            tierNavRequest = TierListNavRequest(nonce = tierNavRequest.nonce + 1, focusWorkKey = workKey)
            nav.returnHome()
            tabsState.select(TopLevel.HISTORY)
        },
    )
    val errorActions = remember(nav) {
        app.yomu.core.ui.components.ErrorActionHandlers(
            onOpenWebView = { url -> nav.openBrowser(url) },
            onOpenNetworkSettings = { nav.navigate(SettingsSectionRoute("NETWORK")) { launchSingleTop = true } },
            onOpenExtensions = { nav.navigate(ExtensionsRoute(installed = true)) { launchSingleTop = true } },
        )
    }
    var globalTranslateText by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalAppUpdateBadge provides updateBadgeState,
        LocalRatingController provides ratingController,
        app.yomu.core.ui.components.LocalErrorActions provides errorActions,
    ) {
    YomuTextToolbarHost(onTranslate = { globalTranslateText = it }) {
    Box(Modifier.fillMaxSize()) {
        // The mini player floats above the navigation bar; the screens leave room for it in their lists.
        val density = LocalDensity.current
        var miniHeight by remember(density) { mutableStateOf(MINI_PLAYER_ROOM) }
        var lastPlaying by remember { mutableStateOf(playing) }
        var miniSwipedAway by remember { mutableStateOf(false) }
        var wasPlaying by remember { mutableStateOf(playing != null) }
        if (playing != null && !wasPlaying) {
            miniSwipedAway = false
        }
        wasPlaying = playing != null
        if (playing != null) lastPlaying = playing
        val miniVisible = playing != null && !miniSwipedAway
        val dock = if (adaptive == NavigationSuiteType.NavigationBar && (barVisible || onHome)) barInset else navBarsBottom
        val playerRoom = if (miniVisible) miniHeight else 0.dp
        var indicatorHeight by remember(density) { mutableStateOf(52.dp) }
        val indicatorRoom = if (showIncognito || showDataSaver) indicatorHeight else 0.dp
        Shell(adaptive, onHome, barVisible, barHidden, items, shown, navLabels, tabsState, barInset + playerRoom + indicatorRoom, nav, reduceMotion, main, resume, navBackdrop, captureBackdrop, tierNavRequest)
        androidx.compose.animation.AnimatedVisibility(
            visible = miniVisible,
            modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 520.dp).padding(
                // Above the bar; a tab with its own bottom bar (library selection) keeps the same room, so
                // the mini player never sits on top of those actions.
                bottom = dock,
            ).onSizeChanged { if (it.height > 0) miniHeight = with(density) { it.height.toDp() } },
            enter = if (reduceMotion) {
                EnterTransition.None
            } else {
                slideInVertically(YomuMotion.spatialSpring()) { it / 2 } +
                    scaleIn(YomuMotion.spatialSpring(), initialScale = 0.94f) +
                    fadeIn(tween(200, easing = GlassEase))
            },
            exit = if (reduceMotion || miniSwipedAway) {
                ExitTransition.None
            } else {
                slideOutVertically(YomuMotion.fastSpatialSpring()) { it / 2 } +
                    scaleOut(YomuMotion.fastSpatialSpring(), targetScale = 0.94f) +
                    fadeOut(tween(160, easing = GlassEase))
            },
        ) {
            lastPlaying?.let { np ->
                MiniPlayer(
                    audio, np,
                    onOpen = { nav.navigate(ReaderRoute(bookId = np.bookId)) { launchSingleTop = true } },
                    onSwipeUp = { nav.navigate(ReaderRoute(bookId = np.bookId)) { launchSingleTop = true } },
                    onSwipeDown = {
                        miniSwipedAway = true
                        audio.stop()
                    },
                    backdrop = navBackdrop.takeIf { captureBackdrop && adaptive == NavigationSuiteType.NavigationBar && barVisible },
                    translucentFallback = !captureBackdrop || !barVisible,
                )
            }
        }
        AnimatedVisibility(
            visible = showDataSaver,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = dock + playerRoom),
            enter = if (reduceMotion) {
                EnterTransition.None
            } else {
                fadeIn(tween(240, easing = GlassEase)) + scaleIn(tween(240, easing = GlassEase), initialScale = 0.85f)
            },
            exit = if (reduceMotion) {
                ExitTransition.None
            } else {
                fadeOut(tween(180, easing = GlassEase)) + scaleOut(tween(180, easing = GlassEase), targetScale = 0.85f)
            },
        ) {
            DataSaverIndicator(
                onClick = { dataSaverQuickOpen = true },
                backdrop = navBackdrop.takeIf { captureBackdrop && adaptive == NavigationSuiteType.NavigationBar && barVisible },
                translucentFallback = !captureBackdrop || !barVisible,
                modifier = Modifier.onSizeChanged { if (it.height > 0) indicatorHeight = with(density) { it.height.toDp() } },
            )
        }
        if (dataSaverQuickOpen) {
            val traffic by TrafficMeter.stats.collectAsStateWithLifecycle()
            LaunchedEffect(Unit) { TrafficMeter.refresh() }
            DataSaverQuickDialog(
                mode = dataSaverState.mode.name,
                preset = dataSaverState.preset.name,
                sessionBytes = traffic.sessionTotal,
                onSelectMode = main::setDataSaverMode,
                onSelectPreset = main::applyDataSaverPreset,
                onOpenSettings = { nav.navigate(SettingsSectionRoute("NETWORK")) },
                onDismiss = { dataSaverQuickOpen = false },
            )
        }
        AnimatedVisibility(
            visible = showIncognito,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = dock + playerRoom),
            enter = if (reduceMotion) {
                EnterTransition.None
            } else {
                fadeIn(tween(240, easing = GlassEase)) + scaleIn(tween(240, easing = GlassEase), initialScale = 0.85f)
            },
            exit = if (reduceMotion) {
                ExitTransition.None
            } else {
                fadeOut(tween(180, easing = GlassEase)) + scaleOut(tween(180, easing = GlassEase), targetScale = 0.85f)
            },
        ) {
            IncognitoIndicator(
                onTurnOff = { main.setIncognito(false) },
                backdrop = navBackdrop.takeIf { captureBackdrop && adaptive == NavigationSuiteType.NavigationBar && barVisible },
                translucentFallback = !captureBackdrop || !barVisible,
                modifier = Modifier.onSizeChanged { if (it.height > 0) indicatorHeight = with(density) { it.height.toDp() } },
            )
        }
        // Retained tabs and both settings panes can be composed together. Only the shell owns this window.
        updateDialog?.let { release -> UpdateDialog(release, appUpdates) }
        globalTranslateText?.let { textToTranslate ->
            val trVm: TranslationViewModel = koinViewModel()
            TranslationSheet(
                viewModel = trVm,
                text = textToTranslate,
                onDismiss = { globalTranslateText = null },
                onOpenPacks = {
                    globalTranslateText = null
                    nav.navigate(LanguagePacksRoute) { launchSingleTop = true }
                },
            )
        }
    }
    }
    }
}

/** Room the mini player needs above the floating navigation bar (cover row and the seek line). */
private val MINI_PLAYER_ROOM = 74.dp

/** The mini player alone collects the moving position, so the rest of the shell does not recompose every second. */
@Composable
private fun MiniPlayer(
    audio: AudioController,
    np: app.yomu.feature.audio.PlayerSnapshot,
    onOpen: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
    translucentFallback: Boolean = false,
) {
    val live by audio.miniState.collectAsStateWithLifecycle(np)
    NowPlayingBar(
        live?.takeIf { it.bookId == np.bookId } ?: np,
        onOpen = onOpen,
        onToggle = audio::togglePlay,
        onStop = audio::stop,
        onSeek = audio::seekTo,
        onSwipeUp = onSwipeUp,
        onSwipeDown = onSwipeDown,
        modifier = modifier,
        backdrop = backdrop,
        translucentFallback = translucentFallback,
    )
}

@Composable
private fun Shell(
    adaptive: NavigationSuiteType,
    onHome: Boolean,
    barVisible: Boolean,
    barHidden: androidx.compose.runtime.MutableState<Boolean>,
    items: List<app.yomu.core.ui.components.NavItem>,
    shown: List<TopLevel>,
    navLabels: Boolean,
    tabsState: TabsState,
    barInset: androidx.compose.ui.unit.Dp,
    nav: NavHostController,
    reduceMotion: Boolean,
    main: MainViewModel,
    resume: NavResumeAction?,
    backdrop: HazeState,
    captureContent: Boolean,
    tierNavRequest: TierListNavRequest,
) {
    NavShell(
        captureContent = captureContent,
        backdrop = backdrop,
        type = adaptive,
        visible = barVisible,
        items = items,
        // Observe selection in the dock, leaving the navigation graph and player outside this invalidation.
        selected = { shown.indexOf(tabsState.selected) },
        showLabels = navLabels,
        resume = resume,
        onSelect = { index ->
            shown.getOrNull(index)?.let { target ->
                // From a detail screen the tab goes back to the tabs: switching the hidden tab alone would leave the
                // same screen on top and make the tap look dead.
                nav.returnHome()
                if (onHome && tabsState.selected == target) tabsState.reselect(target) else tabsState.select(target)
            }
        },
        // A press already composes a tab never opened: by the time the finger lifts, it is ready to be shown.
        onPress = { index -> shown.getOrNull(index)?.let(tabsState::prepare) },
    ) {
        CompositionLocalProvider(
            LocalNavActionDiameter provides FloatingNavBarDefaults.pillHeight(navLabels),
            LocalNavBarHidden provides barHidden,
            LocalTabBarInset provides barInset,
            // Every screen draws under the floating bar and leaves room for it in its lists, FABs and snackbars.
            LocalNavBarInset provides if (barVisible) barInset else 0.dp,
        ) {
            YomuNavHost(nav, reduceMotion, tabsState, main, shown, tierNavRequest)
        }
    }
}

@Composable
private fun YomuNavHost(nav: NavHostController, reduceMotion: Boolean, tabs: TabsState, main: MainViewModel, shown: List<TopLevel>, tierNavRequest: TierListNavRequest) {
    val back: () -> Unit = { nav.popBackStack() }
    val openUpdates by main.openUpdates.collectAsStateWithLifecycle()
    val reduceState = rememberUpdatedState(reduceMotion)
    val rtlState = rememberUpdatedState(LocalLayoutDirection.current == LayoutDirection.Rtl)
    NavHost(
        navController = nav,
        startDestination = HomeRoute,
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        enterTransition = { yomuPushEnter(rtlState.value, reduceState.value) },
        exitTransition = {
            when {
                targetState.destination.hasRoute(BookDetailsRoute::class) -> yomuCoverDetailExit(reduceState.value)
                targetState.destination.isImmersiveRoute() -> yomuImmersiveExit(reduceState.value)
                targetState.destination.isModalRoute() -> yomuModalExit(reduceState.value)
                else -> yomuPushExit(rtlState.value, reduceState.value)
            }
        },
        popEnterTransition = {
            when {
                initialState.destination.hasRoute(BookDetailsRoute::class) -> yomuCoverDetailPopEnter(reduceState.value)
                initialState.destination.isImmersiveRoute() -> yomuImmersivePopEnter(reduceState.value)
                initialState.destination.isModalRoute() -> yomuModalPopEnter(reduceState.value)
                else -> yomuPopEnter(rtlState.value, reduceState.value)
            }
        },
        popExitTransition = { yomuPopExit(rtlState.value, reduceState.value) },
    ) {
        // ---------------------------------------------------------------- tabs
        val settingsLinks = SettingsLinks(
            onOpenDictionaries = { nav.navigate(DictionariesRoute) },
            onOpenLanguagePacks = { nav.navigate(LanguagePacksRoute) },
            onOpenExtensions = { nav.navigate(ExtensionsRoute()) },
            onOpenDownloads = { nav.navigate(DownloadsRoute) },
            onOpenStats = { nav.navigate(StatsRoute) },
            onOpenYouTubeLogin = { nav.openBrowser(YouTubeAuth.SIGN_IN_URL) },
        )
        screen<HomeRoute>(reduceState) {
            val wide = windowWidthDp() >= TWO_PANE_MIN_WIDTH_DP.dp
            PrepareHomeTabs(tabs, shown, compact = !wide)
            var settingsPane by rememberSaveable { mutableStateOf(SettingsSection.APPEARANCE.name) }
            TabsHost(tabs, reduceMotion, tabOrder = shown) { tab ->
                CompositionLocalProvider(LocalNavBarInset provides LocalTabBarInset.current) {
                    when (tab) {
                        TopLevel.LIBRARY -> LibraryTab(nav, tabs)
                        TopLevel.HISTORY -> ProfileScreen(
                            viewModel = koinViewModel(),
                            historyViewModel = koinViewModel(),
                            statsViewModel = koinViewModel(),
                            onOpenBook = { nav.navigate(ReaderRoute(bookId = it)) },
                            onBookDetails = { nav.navigate(BookDetailsRoute(it)) },
                            onOpenTrackerPage = { service, id -> nav.navigate(TrackerTitleRoute(service.id, id)) },
                            onReadChapter = { nav.navigate(ReaderRoute(chapterId = it)) },
                            onOpenTitle = { nav.navigate(TitleRoute(it)) },
                            onOpenSettings = { section ->
                                if (wide) {
                                    settingsPane = section.name
                                    tabs.select(TopLevel.SETTINGS)
                                } else {
                                    nav.navigate(SettingsSectionRoute(section.name))
                                }
                            },
                            onOpenDownloads = { nav.navigate(DownloadsRoute) },
                            // The library-wide list: annotations of every book, not only the one just read.
                            onOpenNotes = { nav.navigate(AnnotationsRoute(bookId = -1)) },
                            onOpenLibrary = { tabs.select(TopLevel.LIBRARY) },
                            onOpenCatalog = { tabs.select(TopLevel.CATALOG) },
                            tierNavRequest = tierNavRequest,
                        )
                        TopLevel.CATALOG -> {
                            CatalogSmartFeedScreen(
                                tabSelected = tabs.selected == TopLevel.CATALOG,
                                viewModel = koinViewModel(),
                                updateBanner = { CatalogUpdateBanner(koinInject<AppUpdates>()) },
                                openUpdatesTab = openUpdates,
                                onUpdatesTabOpened = main::updatesOpened,
                                onOpenNavigation = { sourceId, url, title ->
                                    nav.navigate(SourceRoute(sourceId, navUrl = url, navTitle = title))
                                },
                                onOpenTitle = { nav.navigate(TitleRoute(it)) },
                                onReadChapter = { nav.navigate(ReaderRoute(chapterId = it)) },
                                onConnect = { link, method -> nav.openSourceWizard(link, method) },
                                onOpenDownloads = { nav.navigate(DownloadsRoute) },
                                onOpenLibrary = { tabs.select(TopLevel.LIBRARY) },
                                onOpenWebView = { nav.openBrowser(it) },
                                onOpenSourceSettings = { nav.navigate(SourceSettingsRoute(it)) },
                                onAddSource = { nav.openSourceWizard() },
                                onOpenUpdatesPlan = { nav.navigate(UpcomingRoute) },
                                onOpenBook = { nav.navigate(BookDetailsRoute(it)) },
                                onOpenRecommendationsSettings = {
                                    nav.navigate(SettingsSectionRoute("RECOMMENDATIONS")) { launchSingleTop = true }
                                },
                                onOpenDiscoverTitle = { id ->
                                    nav.navigate(TrackerTitleRoute(app.yomu.domain.tracking.TrackService.ANILIST.id, id))
                                },
                                onOpenTrackerTitle = { service, id ->
                                    nav.navigate(TrackerTitleRoute(service.id, id))
                                },
                            )
                        }
                        TopLevel.DICTIONARY -> DictionaryScreen(
                            viewModel = koinViewModel(),
                            wordsViewModel = koinViewModel(),
                            onOpenDictionaries = { nav.navigate(DictionariesRoute) },
                            onStartReview = { nav.navigate(ReviewRoute) },
                            onOpenBook = { id, locator, reference -> nav.navigate(ReaderRoute(bookId = id, locator = locator?.toJson(), positionReference = reference)) },
                        )
                        TopLevel.SETTINGS -> if (wide) {
                            SettingsTwoPane(
                                selected = SettingsSection.entries.firstOrNull { it.name == settingsPane } ?: SettingsSection.APPEARANCE,
                                onSelect = { settingsPane = it.name },
                                links = settingsLinks,
                            )
                        } else {
                            SettingsScreen(viewModel = koinViewModel(), links = settingsLinks)
                        }
                    }
                }
            }
        }
        screen<SettingsSectionRoute>(reduceState) { entry ->
            val section = entry.toRoute<SettingsSectionRoute>().section
            SettingsScreen(
                viewModel = koinViewModel(),
                links = settingsLinks,
                onBack = back,
                initialSection = SettingsSection.entries.firstOrNull { it.name == section },
            )
        }

        // ---------------------------------------------------------------- library & reading
        screen<BookDetailsRoute>(reduceState, ScreenTransitionStyle.COVER_DETAIL) { entry ->
            val r = entry.toRoute<BookDetailsRoute>()
            BookDetailsScreen(
                viewModel = koinViewModel { parametersOf(r.bookId) },
                onBack = back,
                onRead = { nav.navigate(ReaderRoute(bookId = it.id)) },
                onOpenEditor = { nav.navigate(EditorRoute(it.id)) },
                onOpenAnnotations = { nav.navigate(AnnotationsRoute(it.id)) },
                onOpenPageLayout = { nav.navigate(DocxLayoutRoute(it.id)) },
                onOpenTrackerPage = { service, id -> nav.navigate(TrackerTitleRoute(service.id, id)) },
            )
        }
        screen<ReaderRoute>(reduceState, ScreenTransitionStyle.IMMERSIVE) { entry ->
            val r = entry.toRoute<ReaderRoute>()
            // Audiobooks open in the player; everything else in the reader.
            val books: BookRepository = koinInject()
            val appSettings: AppSettings = koinInject()
            // Only wait for the DB lookup when opening a local book without explicit textMode/locator;
            // online chapters and explicit textMode bypass the lookup immediately with zero blank frames.
            val checkLayout = r.bookId >= 0 && !r.textMode && r.locator == null && r.positionReference == null && r.chapterId < 0
            val routeDecision by produceState<Pair<Boolean, Boolean>?>(
                initialValue = if (r.bookId < 0 || r.chapterId >= 0 || r.textMode) false to false else null,
                key1 = r,
            ) {
                if (r.bookId < 0 || r.chapterId >= 0 || r.textMode) return@produceState
                val book = runCatching { books.getBook(r.bookId) }.getOrNull()
                val audio = book?.format?.isAudio == true
                val docx = if (checkLayout && !audio && book?.format == BookFormat.DOCX) {
                    val bookText = book.readerSettingsJson?.let { json ->
                        runCatching { SettingsJson.decodeFromString(BookReaderSettings.serializer(), json) }.getOrNull()?.text
                    }
                    val text = bookText ?: runCatching { appSettings.textSettings.get() }.getOrDefault(TextReaderSettings())
                    text.paged && !text.longStrip && runCatching { appSettings.docxPageLayout.get() }.getOrDefault(false)
                } else {
                    false
                }
                value = audio to docx
            }
            val isAudio = routeDecision?.first
            val docxPages = routeDecision?.second
            when {
                isAudio == null || docxPages == null -> Unit
                isAudio == true -> AudioPlayerScreen(
                    koinViewModel { parametersOf(r.bookId) },
                    back,
                    onYouTubeSignIn = { nav.openBrowser(YouTubeAuth.SIGN_IN_URL) },
                    onOpenLinked = { nav.navigate(ReaderRoute(bookId = it)) { launchSingleTop = true } },
                )
                docxPages == true -> DocxLayoutScreen(
                    koinViewModel { parametersOf(r.bookId) }, back,
                    onOpenText = {
                        nav.navigate(ReaderRoute(bookId = r.bookId, textMode = true)) {
                            popUpTo<ReaderRoute> { inclusive = true }
                        }
                    },
                )
                else -> ReaderScreen(
                    viewModel = koinViewModel { parametersOf(ReaderArgs(bookId = r.bookId, locatorJson = r.locator, chapterId = r.chapterId, positionReference = r.positionReference, preview = r.preview)) },
                    onBack = back,
                    onOpenAnnotations = { nav.navigate(AnnotationsRoute(it)) },
                    onOpenDictionary = { nav.navigate(LookupRoute(it)) },
                    onOpenPacks = { nav.navigate(LanguagePacksRoute) },
                    onOpenStats = { nav.navigate(StatsRoute) },
                    onOpenEditor = { nav.navigate(EditorRoute(it)) },
                    onOpenPageLayout = { nav.navigate(DocxLayoutRoute(it)) },
                    onOpenLinked = { nav.navigate(ReaderRoute(bookId = it)) { launchSingleTop = true } },
                )
            }
        }
        screen<DocxLayoutRoute>(reduceState, ScreenTransitionStyle.IMMERSIVE) { entry ->
            val r = entry.toRoute<DocxLayoutRoute>()
            DocxLayoutScreen(
                koinViewModel { parametersOf(r.bookId) }, back,
                onOpenText = {
                    val previous = nav.previousBackStackEntry
                    if (previous?.destination?.hasRoute(ReaderRoute::class) == true && previous.toRoute<ReaderRoute>().bookId == r.bookId) {
                        nav.popBackStack()
                    } else {
                        nav.navigate(ReaderRoute(bookId = r.bookId, textMode = true)) {
                            popUpTo<DocxLayoutRoute> { inclusive = true }
                        }
                    }
                },
            )
        }
        screen<AnnotationsRoute>(reduceState) { entry ->
            val r = entry.toRoute<AnnotationsRoute>()
            AnnotationsScreen(
                viewModel = koinViewModel { parametersOf(r.bookId) },
                onBack = back,
                onOpen = { bookId, locator, reference ->
                    // Coming from the reader of the same book: go back to it at the new position.
                    nav.navigate(ReaderRoute(bookId = bookId, locator = locator?.toJson(), positionReference = reference)) {
                        popUpTo<ReaderRoute> { inclusive = true }
                    }
                },
            )
        }
        screen<StatsRoute>(reduceState) { ReadingStatsScreen(koinViewModel(), back) }
        screen<EditorRoute>(reduceState, ScreenTransitionStyle.IMMERSIVE) { entry ->
            val r = entry.toRoute<EditorRoute>()
            EditorScreen(koinViewModel { parametersOf(r.bookId) }, back)
        }

        // ---------------------------------------------------------------- dictionary & translation
        screen<LookupRoute>(reduceState) { entry ->
            val r = entry.toRoute<LookupRoute>()
            DictionaryScreen(
                viewModel = koinViewModel(),
                wordsViewModel = koinViewModel(),
                onOpenDictionaries = { nav.navigate(DictionariesRoute) },
                onStartReview = { nav.navigate(ReviewRoute) },
                onOpenBook = { id, locator, reference -> nav.navigate(ReaderRoute(bookId = id, locator = locator?.toJson(), positionReference = reference)) },
                initialQuery = r.query,
            )
        }
        screen<DictionariesRoute>(reduceState) { DictionariesScreen(koinViewModel(), back) }
        screen<ReviewRoute>(reduceState, ScreenTransitionStyle.IMMERSIVE) { ReviewScreen(koinViewModel(), back) }
        screen<LanguagePacksRoute>(reduceState) { LanguagePacksScreen(koinViewModel(), back) }

        // ---------------------------------------------------------------- catalog
        screen<SourceRoute>(reduceState) { entry ->
            val r = entry.toRoute<SourceRoute>()
            val ready by koinInject<SourceManager>().ready.collectAsStateWithLifecycle()
            if (!ready) {
                SkeletonList(Modifier.fillMaxSize())
                return@screen
            }
            // Wide windows keep the grid and show the tapped title in a pane beside it.
            val twoPane = windowWidthDp() >= 840.dp
            var paneTitle by rememberSaveable { mutableStateOf<Long?>(null) }
            var lastPaneTitle by remember { mutableStateOf<Long?>(null) }
            if (paneTitle != null) lastPaneTitle = paneTitle
            val showPane = twoPane && paneTitle != null
            val reduce = LocalReduceMotion.current
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxSize()) {
                    // OPDS folders have their own navigation URL. Ordinary sources share the Catalog feed.
                    val feed = if (r.navUrl == null) {
                        koinViewModel<CatalogSmartFeedViewModel> { org.koin.core.parameter.parametersOf(true) }
                    } else {
                        null
                    }
                    var opened by remember(feed) { mutableStateOf<Boolean?>(if (feed == null) false else null) }
                    LaunchedEffect(feed) {
                        if (feed != null) opened = feed.openSourceRoute(r.sourceId, r.query, r.tab)
                    }
                    if (opened == null) {
                        SkeletonList(Modifier.fillMaxSize())
                    } else if (opened == true && feed != null) {
                        CatalogSmartFeedScreen(
                            viewModel = feed,
                            onExitSource = back,
                            onOpenTitle = { if (twoPane) paneTitle = it else nav.navigate(TitleRoute(it)) },
                            onOpenNavigation = { id, url, title -> nav.navigate(SourceRoute(id, navUrl = url, navTitle = title)) },
                            onReadChapter = { nav.navigate(ReaderRoute(chapterId = it)) },
                            onConnect = { link, method -> nav.openSourceWizard(link, method) },
                            onAddSource = { nav.openSourceWizard() },
                            onOpenDownloads = { nav.navigate(DownloadsRoute) },
                            onOpenLibrary = { tabs.select(TopLevel.LIBRARY); nav.returnHome() },
                            onOpenWebView = { nav.openBrowser(it) },
                            onOpenSourceSettings = { nav.navigate(SourceSettingsRoute(it)) },
                            onOpenUpdatesPlan = { nav.navigate(UpcomingRoute) },
                            onOpenBook = { nav.navigate(BookDetailsRoute(it)) },
                            onOpenRecommendationsSettings = {
                                nav.navigate(SettingsSectionRoute("RECOMMENDATIONS")) { launchSingleTop = true }
                            },
                        )
                    } else SourceBrowseScreen(
                        viewModel = koinViewModel<SourceBrowseViewModel> { parametersOf(BrowseArgs(r.sourceId, r.query, r.navUrl, r.navTitle, r.tab)) },
                        onBack = back,
                        onOpenTitle = { if (twoPane) paneTitle = it else nav.navigate(TitleRoute(it)) },
                        onOpenNavigation = { sourceId, url, title -> nav.navigate(SourceRoute(sourceId, navUrl = url, navTitle = title)) },
                        onOpenWebView = { nav.openBrowser(it) },
                        // Another language of the source takes the place of this one: Back still leads to the catalog.
                        onSwitchSource = { sourceId, query, tab ->
                            nav.navigate(SourceRoute(sourceId, query = query, tab = tab)) { popUpTo<SourceRoute> { inclusive = true } }
                        },
                    )
                }
                AnimatedVisibility(
                    visible = showPane,
                    enter = if (reduce) EnterTransition.None else expandHorizontally(tween(YomuMotion.SCREEN_ENTER_MS, easing = GlassEase), expandFrom = Alignment.End) + fadeIn(tween(220, easing = GlassEase)),
                    exit = if (reduce) ExitTransition.None else shrinkHorizontally(tween(YomuMotion.SCREEN_EXIT_MS, easing = GlassEase), shrinkTowards = Alignment.End) + fadeOut(tween(160, easing = GlassEase)),
                ) {
                    val activePane = lastPaneTitle
                    if (activePane != null) {
                        Row(Modifier.fillMaxHeight()) {
                            VerticalDivider()
                            AnimatedContent(
                                targetState = activePane,
                                modifier = Modifier.width(440.dp).fillMaxSize(),
                                transitionSpec = {
                                    if (reduce) EnterTransition.None togetherWith ExitTransition.None
                                    else fadeIn(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase)) togetherWith fadeOut(tween(YomuMotion.CONTENT_EXIT_MS, easing = GlassEase))
                                },
                                label = "source-two-pane-title",
                            ) { pane ->
                                key(pane) {
                                    Box(Modifier.fillMaxSize()) {
                                        TitleScreen(
                                            viewModel = koinViewModel(key = "pane-$pane") { parametersOf(pane) },
                                            onBack = { paneTitle = null },
                                            onReadChapter = { nav.navigate(ReaderRoute(chapterId = it)) },
                                            onPreviewChapter = { nav.navigate(ReaderRoute(chapterId = it, preview = true)) },
                                            onOpenSavedEdition = { paneTitle = it },
                                            onReplaceSavedEdition = { from, to -> nav.navigate(GlobalSearchRoute(migrateFrom = from, migrateTo = to)) },
                                            onMigrate = { id, title -> nav.navigate(GlobalSearchRoute(query = title, migrateFrom = id)) },
                                            onOpenWebView = { nav.openBrowser(it) },
                                            onOpenDownloads = { nav.navigate(DownloadsRoute) },
                                            inPane = true,
                                            onOpenBook = { nav.navigate(ReaderRoute(bookId = it)) },
                                            onOpenTrackerPage = { service, id -> nav.navigate(TrackerTitleRoute(service.id, id)) },
                                            onFindInSources = { title -> nav.navigate(GlobalSearchRoute(query = title)) },
                                            onOpenSource = { nav.navigate(SourceRoute(it)) },
                                            onSearchTags = { tags -> nav.navigate(GlobalSearchRoute(tags = tags.toList())) },
                                            onOpenMetadataMatch = { nav.navigate(MetadataMatchRoute(pane, fromPane = true)) { launchSingleTop = true } },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        screen<GlobalSearchRoute>(reduceState) { entry ->
            val r = entry.toRoute<GlobalSearchRoute>()
            val migrate = r.migrateFrom.takeIf { it >= 0 }
            val viewModel: app.yomu.feature.catalog.GlobalSearchViewModel = koinViewModel { parametersOf(SearchArgs(r.query, migrate, r.tags)) }
            LaunchedEffect(viewModel, r.migrateTo) {
                if (r.migrateTo > 0) viewModel.previewExistingMigrationTarget(r.migrateTo)
            }
            GlobalSearchScreen(
                viewModel = viewModel,
                onBack = back,
                onOpenTitle = { id ->
                    if (r.migrateTo > 0 && migrate != null) {
                        nav.navigate(TitleRoute(id)) {
                            popUpTo<GlobalSearchRoute> { inclusive = true }
                            launchSingleTop = true
                        }
                    } else if (migrate != null) {
                        // The old title page is obsolete after a migration.
                        nav.navigate(TitleRoute(id)) { popUpTo<TitleRoute> { inclusive = true } }
                    } else {
                        nav.navigate(TitleRoute(id))
                    }
                },
                onOpenSource = { sourceId, query -> nav.navigate(SourceRoute(sourceId, query = query)) },
                focusSearchOnOpen = r.migrateTo <= 0,
                onOpenDiscoverTitle = { service, id -> nav.navigate(TrackerTitleRoute(service.id, id)) },
                onOpenWebView = { nav.openBrowser(it) },
            )
        }
        screen<TitleRoute>(reduceState, ScreenTransitionStyle.COVER_DETAIL) { entry ->
            val r = entry.toRoute<TitleRoute>()
            TitleScreen(
                viewModel = koinViewModel { parametersOf(r.entryId) },
                onBack = back,
                onReadChapter = { nav.navigate(ReaderRoute(chapterId = it)) },
                onPreviewChapter = { nav.navigate(ReaderRoute(chapterId = it, preview = true)) },
                onOpenSavedEdition = { nav.navigate(TitleRoute(it)) },
                onReplaceSavedEdition = { from, to -> nav.navigate(GlobalSearchRoute(migrateFrom = from, migrateTo = to)) },
                onMigrate = { id, title -> nav.navigate(GlobalSearchRoute(query = title, migrateFrom = id)) },
                onOpenWebView = { nav.openBrowser(it) },
                onOpenDownloads = { nav.navigate(DownloadsRoute) },
                onOpenBook = { nav.navigate(ReaderRoute(bookId = it)) },
                onOpenTrackerPage = { service, id -> nav.navigate(TrackerTitleRoute(service.id, id)) },
                onFindInSources = { title -> nav.navigate(GlobalSearchRoute(query = title)) },
                onOpenSource = { nav.navigate(SourceRoute(it)) },
                onSearchTags = { tags -> nav.navigate(GlobalSearchRoute(tags = tags.toList())) },
                onOpenMetadataMatch = { nav.navigate(MetadataMatchRoute(r.entryId)) { launchSingleTop = true } },
            )
        }
        screen<MetadataMatchRoute>(reduceState, ScreenTransitionStyle.MODAL) { entry ->
            val route = entry.toRoute<MetadataMatchRoute>()
            // Reuse the title's ViewModel, including the per-title key of the wide source pane.
            val owner = remember(entry) { nav.previousBackStackEntry } ?: return@screen
            val title: TitleViewModel = koinViewModel(
                viewModelStoreOwner = owner,
                key = if (route.fromPane) "pane-${route.entryId}" else null,
            ) { parametersOf(route.entryId) }
            MetadataMatchScreen(title, onBack = { if (nav.currentBackStackEntry == entry) back() })
        }
        // C3: a tracker title opens in Yomu too. A confirmed local link goes to its card; otherwise the reader can
        // look for a source of the same title without leaving the app.
        screen<TrackerTitleRoute>(reduceState) { entry ->
            val r = entry.toRoute<TrackerTitleRoute>()
            TrackerTitleScreen(
                viewModel = koinViewModel { parametersOf(r.service, r.remoteId) },
                onBack = back,
                onOpenLocal = { nav.navigate(TitleRoute(it)) },
                onOpenLocalBook = { nav.navigate(BookDetailsRoute(it)) },
                onOpenTrackerTitle = { service, id -> nav.navigate(TrackerTitleRoute(service.id, id)) },
                onFindSource = { title -> nav.navigate(GlobalSearchRoute(query = title)) },
                onOpenWeb = { nav.openBrowser(it) },
            )
        }
        screen<ExtensionsRoute>(reduceState) { entry ->
            val r = entry.toRoute<ExtensionsRoute>()
            ExtensionsScreen(
                viewModel = koinViewModel(),
                onBack = back,
                onOpenSourceSettings = { nav.navigate(SourceSettingsRoute(it)) },
                addStoreUrl = r.addStore,
                openRepositories = r.repositories,
                openAvailable = r.available,
                adding = r.adding,
                installFile = r.installFile,
                openInstalled = r.installed,
                onAddSource = { nav.openSourceWizard() },
                onOpenSource = { nav.navigate(SourceRoute(it)) },
            )
        }
        screen<SourceConnectionRoute>(reduceState, ScreenTransitionStyle.MODAL) { entry ->
            val model = koinViewModel<SourceConnectionViewModel>()
            val wizard = ViewModelProvider(entry)[WizardLink::class.java]
            LaunchedEffect(wizard.method.value) {
                wizard.method.value?.let { method ->
                    model.chooseMethod(method)
                    wizard.address?.let { address ->
                        model.editAddress(address)
                        model.check()
                        wizard.address = null
                    }
                }
                wizard.method.value = null
            }
            SourceConnectionScreen(
                viewModel = model,
                direct = wizard.direct,
                onBack = back,
                onOpenExtensions = { nav.navigate(ExtensionsRoute(available = true)) { launchSingleTop = true } },
                onAddRepository = { nav.navigate(ExtensionsRoute(repositories = true, adding = true)) { launchSingleTop = true } },
                onOpenExtensionsRepo = { nav.navigate(ExtensionsRoute(repositories = true, adding = true)) { launchSingleTop = true } },
                onOpenBrowser = { url -> nav.openBrowser(url) },
                initialLink = ViewModelProvider(entry)[WizardLink::class.java].pending.value,
                onLinkConsumed = { link ->
                    val pending = ViewModelProvider(entry)[WizardLink::class.java].pending
                    if (pending.value == link) pending.value = null
                },
                onSaved = { saved ->
                    // The wizard's own result is the target: the new catalogue opens, an audio link goes straight to
                    // the player, and a subscription opens the book it created. No guessing from the title.
                    val book = saved.bookId
                    val source = saved.sourceId
                    when {
                        book != null && book > 0 -> nav.navigate(ReaderRoute(bookId = book)) {
                            popUpTo<SourceConnectionRoute> { inclusive = true }
                        }
                        source != null && source > 0 -> nav.navigate(SourceRoute(source)) {
                            popUpTo<SourceConnectionRoute> { inclusive = true }
                        }
                        else -> back()
                    }
                },
            )
        }
        screen<UpcomingRoute>(reduceState) {
            UpcomingScreen(
                viewModel = koinViewModel(),
                onBack = back,
                onOpenTitle = { nav.navigate(TitleRoute(it)) },
            )
        }
        screen<SourceSettingsRoute>(reduceState) { entry -> SourceSettingsScreen(entry.toRoute<SourceSettingsRoute>().sourceId, back) }
        // Moving the AndroidView with a modal transition shifts the page during first paint.
        composable<WebViewRoute>(
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
        ) { entry ->
            val browserVm = ViewModelProvider(entry)[BrowserAddress::class.java]
            val address = browserVm.url
            if (address != null) {
                WebViewScreen(address) {
                    val onClosed = browserVm.onClosed
                    browserVm.onClosed = null
                    onClosed?.invoke()
                    if (nav.currentBackStackEntry == entry) back()
                }
            } else {
                // Process recreation drops the address, which may include a temporary sign-in token.
                LaunchedEffect(entry) {
                    if (nav.currentBackStackEntry == entry) back()
                }
            }
        }
        screen<DownloadsRoute>(reduceState) {
            val downloadsVm: app.yomu.feature.downloads.DownloadsViewModel = koinViewModel()
            DownloadsScreen(
                viewModel = downloadsVm,
                onBack = back,
                onOpenTitle = { nav.navigate(TitleRoute(it)) },
                onSolveChallenge = { url, sourceId, taskId ->
                    nav.openBrowser(url) { downloadsVm.resumeAfterSolve(sourceId, taskId) }
                },
            )
        }
    }
}

/**
 * Room the floating bar takes over the top-level screens. A composition local rather than a value captured by the
 * graph builder: a new value (rotation, labels on or off) must not rebuild the navigation graph.
 */
private val LocalTabBarInset = compositionLocalOf { 0.dp }

/**
 * Width of the window the app actually has. A split-screen or free-form window is narrower than the screen, so
 * [androidx.compose.ui.platform.LocalConfiguration.screenWidthDp] would keep a two-pane layout that no longer fits.
 */
@Composable
private fun windowWidthDp(): Dp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }

private fun NavDestination.isImmersiveRoute(): Boolean =
    hasRoute(ReaderRoute::class) || hasRoute(EditorRoute::class) || hasRoute(DocxLayoutRoute::class) || hasRoute(WebViewRoute::class) || hasRoute(ReviewRoute::class)

private fun NavDestination.isModalRoute(): Boolean =
    hasRoute(MetadataMatchRoute::class) || hasRoute(SourceConnectionRoute::class) || hasRoute(WebViewRoute::class)

private enum class ScreenTransitionStyle { STANDARD, COVER_DETAIL, IMMERSIVE, MODAL }

/** A destination that exposes its animation scope for shared cover transitions. */
private inline fun <reified T : Any> NavGraphBuilder.screen(
    reduceMotion: State<Boolean>,
    style: ScreenTransitionStyle = ScreenTransitionStyle.STANDARD,
    crossinline content: @Composable AnimatedContentScope.(androidx.navigation.NavBackStackEntry) -> Unit,
) {
    composable<T>(
        enterTransition = when (style) {
            ScreenTransitionStyle.STANDARD -> null
            ScreenTransitionStyle.COVER_DETAIL -> ({ yomuCoverDetailEnter(reduceMotion.value) })
            ScreenTransitionStyle.IMMERSIVE -> ({ yomuImmersiveEnter(reduceMotion.value) })
            ScreenTransitionStyle.MODAL -> ({ yomuModalEnter(reduceMotion.value) })
        },
        exitTransition = when (style) {
            ScreenTransitionStyle.STANDARD -> null
            ScreenTransitionStyle.COVER_DETAIL -> ({ yomuCoverDetailExit(reduceMotion.value) })
            ScreenTransitionStyle.IMMERSIVE -> ({ yomuImmersiveExit(reduceMotion.value) })
            ScreenTransitionStyle.MODAL -> ({ yomuModalExit(reduceMotion.value) })
        },
        popEnterTransition = when (style) {
            ScreenTransitionStyle.STANDARD -> null
            ScreenTransitionStyle.COVER_DETAIL -> ({ yomuCoverDetailPopEnter(reduceMotion.value) })
            ScreenTransitionStyle.IMMERSIVE -> ({ yomuImmersivePopEnter(reduceMotion.value) })
            ScreenTransitionStyle.MODAL -> ({ yomuModalPopEnter(reduceMotion.value) })
        },
        popExitTransition = when (style) {
            ScreenTransitionStyle.STANDARD -> null
            ScreenTransitionStyle.COVER_DETAIL -> ({ yomuCoverDetailPopExit(reduceMotion.value) })
            ScreenTransitionStyle.IMMERSIVE -> ({ yomuImmersivePopExit(reduceMotion.value) })
            ScreenTransitionStyle.MODAL -> ({ yomuModalPopExit(reduceMotion.value) })
        },
    ) { entry ->
        CompositionLocalProvider(LocalNavAnimatedScope provides this) { content(entry) }
    }
}

/** The library with the titles added with the heart in the catalog: the "Online" tab, a shelf in "All" and the user's tabs. */
@Composable
private fun LibraryTab(nav: NavHostController, tabs: TabsState) {
    val openTitle: (Long) -> Unit = { nav.navigate(TitleRoute(it)) }
    val libraryVm: LibraryViewModel = koinViewModel()
    val online = remember(nav, tabs, libraryVm) {
        OnlineLibrary { snackbar, query, inset, grid ->
            // The combined library already has its own online feed. Build this model only for the online-only pane.
            val catalogVm: CatalogHomeViewModel = koinViewModel()
            OnlineLibraryPane(catalogVm, snackbar, query, inset, grid,
                onOpenTitle = openTitle, onBrowse = { tabs.select(TopLevel.CATALOG) },
                onRead = { libraryVm.continueOnline(it) })
        }
    }
    // Wide windows keep the grid and show the details of the tapped book in a pane beside it.
    val twoPane = windowWidthDp() >= 840.dp
    var paneBook by rememberSaveable { mutableStateOf<Long?>(null) }
    var lastPaneBook by remember { mutableStateOf<Long?>(null) }
    if (paneBook != null) lastPaneBook = paneBook
    val showPane = twoPane && paneBook != null
    val reduce = LocalReduceMotion.current
    val library: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier) {
            LibraryScreen(
                viewModel = libraryVm,
                // Single tap opens details. Double tap and the resume header go straight to the reader.
                onOpenDetails = { if (twoPane) paneBook = it.id else nav.navigate(BookDetailsRoute(it.id)) },
                onOpenEditor = { nav.navigate(EditorRoute(it.id)) },
                onOpenBook = { nav.navigate(ReaderRoute(bookId = it.id)) },
                onFindBooksOnline = { tabs.select(TopLevel.CATALOG) },
                onOpenSettings = { tabs.select(TopLevel.SETTINGS) },
                onOpenTitle = openTitle,
                onReadChapter = { nav.navigate(ReaderRoute(chapterId = it)) },
                onOpenDownloads = { nav.navigate(DownloadsRoute) },
                onAddSource = { nav.openSourceWizard() },
                onOpenSources = { nav.navigate(ExtensionsRoute()) },
                online = online,
                // The pane keeps the list on screen: the book it shows is marked in the list.
                highlightBookId = paneBook,
            )
        }
    }
    Row(Modifier.fillMaxSize()) {
        library(Modifier.weight(1f).fillMaxSize())
        AnimatedVisibility(
            visible = showPane,
            enter = if (reduce) EnterTransition.None else expandHorizontally(tween(YomuMotion.SCREEN_ENTER_MS, easing = GlassEase), expandFrom = Alignment.End) + fadeIn(tween(220, easing = GlassEase)),
            exit = if (reduce) ExitTransition.None else shrinkHorizontally(tween(YomuMotion.SCREEN_EXIT_MS, easing = GlassEase), shrinkTowards = Alignment.End) + fadeOut(tween(160, easing = GlassEase)),
        ) {
            val activePane = lastPaneBook
            if (activePane != null) {
                Row(Modifier.fillMaxHeight()) {
                    VerticalDivider()
                    AnimatedContent(
                        targetState = activePane,
                        modifier = Modifier.width(420.dp).fillMaxSize(),
                        transitionSpec = {
                            if (reduce) EnterTransition.None togetherWith ExitTransition.None
                            else fadeIn(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase)) togetherWith fadeOut(tween(YomuMotion.CONTENT_EXIT_MS, easing = GlassEase))
                        },
                        label = "library-two-pane-details",
                    ) { pane ->
                        key(pane) {
                            Box(Modifier.fillMaxSize()) {
                                BookDetailsScreen(
                                    viewModel = koinViewModel(key = "pane-$pane") { parametersOf(pane) },
                                    onBack = { paneBook = null },
                                    onRead = { nav.navigate(ReaderRoute(bookId = it.id)) },
                                    onOpenEditor = { nav.navigate(EditorRoute(it.id)) },
                                    onOpenAnnotations = { nav.navigate(AnnotationsRoute(it.id)) },
                                    onOpenPageLayout = { nav.navigate(DocxLayoutRoute(it.id)) },
                                    inPane = true,
                                    onOpenTrackerPage = { service, id -> nav.navigate(TrackerTitleRoute(service.id, id)) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal class BrowserAddress : ViewModel() {
    var url: String? = null
    var onClosed: (() -> Unit)? = null
}

internal fun NavHostController.openBrowser(url: String, onClosed: (() -> Unit)? = null) {
    if (currentDestination?.hasRoute<WebViewRoute>() == true) return
    navigate(WebViewRoute)
    val browser = getBackStackEntry<WebViewRoute>()
    val vm = ViewModelProvider(browser)[BrowserAddress::class.java]
    vm.url = url
    vm.onClosed = onClosed
}

// Keep incoming URLs out of the saved navigation arguments.
internal class WizardLink : ViewModel() {
    val pending = mutableStateOf<String?>(null)
    val method = mutableStateOf<ConnectionMethod?>(null)
    var direct = false
    var address: String? = null
}

internal fun NavHostController.openSourceWizard(link: String? = null, method: ConnectionMethod? = null) {
    val current = currentBackStackEntry ?: return
    if (link == null && current.lifecycle.currentState != Lifecycle.State.RESUMED) return
    if (!current.destination.hasRoute<SourceConnectionRoute>()) {
        if (!popBackStack<SourceConnectionRoute>(inclusive = false)) {
            navigate(SourceConnectionRoute) { launchSingleTop = true }
        }
    }
    if (method != null) {
        val wizard = ViewModelProvider(getBackStackEntry<SourceConnectionRoute>())[WizardLink::class.java]
        wizard.direct = true
        wizard.address = link
        wizard.method.value = method
    } else if (link != null) {
        val wizard = getBackStackEntry<SourceConnectionRoute>()
        ViewModelProvider(wizard)[WizardLink::class.java].pending.value = link
    }
}

internal fun NavHostController.returnHome() {
    if (currentDestination?.hasRoute<HomeRoute>() == true) return
    if (!popBackStack(HomeRoute, inclusive = false)) {
        navigate(HomeRoute) {
            popUpTo(graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }
}
