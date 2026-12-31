package app.yomu.navigation

import android.os.Looper
import android.os.MessageQueue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import app.yomu.feature.catalog.CatalogSmartFeedViewModel
import app.yomu.feature.catalog.PrepareCatalogFromDisk
import app.yomu.feature.dictionary.DictionaryViewModel
import app.yomu.feature.library.HistoryViewModel
import app.yomu.feature.library.LibraryViewModel
import app.yomu.feature.library.PrepareLibraryData
import app.yomu.feature.settings.SettingsViewModel
import app.yomu.profile.ProfileViewModel
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal fun preparationOrder(shown: List<TopLevel>, opened: Collection<TopLevel>): List<TopLevel> =
    (listOf(TopLevel.LIBRARY, TopLevel.CATALOG) + shown).distinct().filter { it in shown && it !in opened }

// Let the first destination draw before resolving any of the other tabs' dependencies.
private suspend fun nextIdleFrame() {
    withFrameNanos { }
    suspendCancellableCoroutine { continuation ->
        val queue = Looper.myQueue()
        val handler = MessageQueue.IdleHandler {
            continuation.resume(Unit)
            false
        }
        queue.addIdleHandler(handler)
        continuation.invokeOnCancellation { queue.removeIdleHandler(handler) }
    }
}

internal val LocalHomeEntering = compositionLocalOf { false }

internal suspend fun TabsState.prepareActivityWhenIdle(shown: List<TopLevel>, quietWindow: suspend () -> Boolean) {
    // Fall back to the usual preparation on press if the user is already busy.
    repeat(4) {
        if (!canPrepareActivity(shown)) return
        if (quietWindow()) {
            if (canPrepareActivity(shown)) prepare(TopLevel.HISTORY)
            return
        }
    }
}

internal suspend fun TabsState.prepareSettingsWhenIdle(shown: List<TopLevel>, quietWindow: suspend () -> Boolean) {
    if (canPrepareSettings(shown) && quietWindow() && canPrepareSettings(shown)) prepare(TopLevel.SETTINGS)
}

/** Stagger the first layouts so neither competes with launch or a running transition. */
@Composable
internal fun PrepareHomeTabs(tabs: TabsState, shown: List<TopLevel>, compact: Boolean) {
    if (LocalHomeEntering.current) return
    val stores = viewModel { TabStores() }
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    val prepared = remember(tabs, shown) { mutableStateListOf<TopLevel>() }
    LaunchedEffect(tabs, shown, owner, view, compact) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            for (tab in preparationOrder(shown, tabs.composed)) {
                if (tab in prepared) continue
                nextIdleFrame()
                if (tab !in tabs.composed) prepared.add(tab)
            }
            // A queue idle between animation frames is not enough. Wait for scrolling and the launch reveal to stop.
            suspend fun quietWindow(): Boolean {
                val lastDraw = view.drawingTime
                delay(450)
                nextIdleFrame()
                return view.hasWindowFocus() && view.drawingTime == lastDraw
            }
            tabs.prepareActivityWhenIdle(shown, ::quietWindow)
            if (compact && view.context.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == false) {
                // Let a just-prepared Activity finish its first measure before sampling drawingTime.
                nextIdleFrame()
                tabs.prepareSettingsWhenIdle(shown, ::quietWindow)
            }
        }
    }
    for (tab in prepared) {
        if (tab in tabs.composed) continue
        key(tab) {
            val storeOwner = remember(stores, tab) { TabStoreOwner(stores.of(tab)) }
            CompositionLocalProvider(LocalViewModelStoreOwner provides storeOwner) {
                when (tab) {
                    TopLevel.LIBRARY -> PrepareLibraryData(koinViewModel<LibraryViewModel>())
                    TopLevel.CATALOG -> {
                        val model = koinViewModel<CatalogSmartFeedViewModel> { parametersOf(PrepareCatalogFromDisk) }
                        model.uiState.collectAsStateWithLifecycle()
                        model.heroSlides.collectAsStateWithLifecycle()
                        model.freshReleases.collectAsStateWithLifecycle()
                    }
                    TopLevel.HISTORY -> {
                        koinViewModel<HistoryViewModel>().recent.collectAsStateWithLifecycle()
                        koinViewModel<ProfileViewModel>().state.collectAsStateWithLifecycle()
                    }
                    TopLevel.DICTIONARY -> {
                        val model = koinViewModel<DictionaryViewModel>()
                        model.dictionaries.collectAsStateWithLifecycle()
                        model.history.collectAsStateWithLifecycle()
                    }
                    TopLevel.SETTINGS -> koinViewModel<SettingsViewModel>()
                }
            }
        }
    }
}
