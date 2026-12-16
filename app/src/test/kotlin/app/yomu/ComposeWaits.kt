package app.yomu

import android.os.Looper
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import app.yomu.core.datastore.AppSettings
import app.yomu.domain.catalog.ContentPreference
import app.yomu.domain.model.LibrarySort
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext
import org.robolectric.Shadows
import java.time.Duration

/**
 * Waits for [text] while pumping both the Compose clock and the platform looper.
 *
 * A bare [ComposeContentTestRule.waitUntilAtLeastOneExists] only advances frames. The library, history, journal and
 * catalog lists arrive through database flows, and on a loaded CI worker the emission queued on the main looper could
 * sit there for the whole timeout — the screen tests failed on different classes for exactly that reason. Pumping the
 * looper between checks makes the wait independent of what queued the frame.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeContentTestRule.awaitText(text: String, timeoutMillis: Long = 90_000) =
    awaitNode(hasText(text, substring = true), timeoutMillis)

/** [awaitText] for any semantics matcher (an icon, a tab, a combined condition). */
@OptIn(ExperimentalTestApi::class)
fun ComposeContentTestRule.awaitNode(matcher: SemanticsMatcher, timeoutMillis: Long = 90_000) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
        if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
        settlePlatform()
        if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
        mainClock.advanceTimeBy(500)
        Thread.sleep(20)
    }
    try {
        waitUntilAtLeastOneExists(matcher, 1_000)
    } catch (e: Throwable) {
        val tree = runCatching { onRoot(useUnmergedTree = true).printToString() }.getOrElse { "unavailable: $it" }
        throw AssertionError("${e.message}\nSemantics tree:\n$tree", e)
    }
}

/**
 * Waits for [condition] while pumping the Compose clock and the platform looper, for a state that is not a single node
 * (a filtered list, a query result). A bare `waitUntil(5_000)` measures wall clock only: a loaded CI worker can spend
 * it inside the queue without advancing the frame the condition needs.
 */
fun ComposeContentTestRule.awaitCondition(timeoutMillis: Long = 30_000, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (System.currentTimeMillis() < deadline) {
        if (condition()) return
        settlePlatform()
        if (condition()) return
        Thread.sleep(20)
    }
    if (!condition()) throw AssertionError("Condition not met within $timeoutMillis ms")
}

/** Runs the queued platform tasks and one second of the Compose clock (the animations of a tab switch). */
fun ComposeContentTestRule.settlePlatform() {
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    Snapshot.sendApplyNotifications()
    mainClock.advanceTimeBy(1_000)
    waitForIdle()
}

/**
 * Restores the settings a screen test depends on. The settings store outlives a single test method in a Gradle test
 * JVM (it is one DataStore per process pointing at one file), so a hidden shelf, a saved filter, a source or content
 * filter, or a smart shelf left by an earlier screen can hide the fixtures of the next one — that is how the library,
 * book-page and catalog screenshot tests failed only on CI.
 */
fun resetScreenState() {
    val settings = GlobalContext.get().get<AppSettings>()
    runBlocking {
        // Library shelves, filter and order.
        settings.libraryShelfHidden.set(false)
        settings.libraryShelfBelow.set(false)
        settings.libraryFilter.reset()
        settings.libraryTypes.reset()
        settings.libraryQuerySpec.reset()
        settings.libraryShelves.reset()
        settings.librarySort.set(LibrarySort.LAST_READ)
        settings.libraryAscending.set(false)
        // Catalog: sources and content a previous screen may have hidden or filtered.
        settings.catalogSourceFilter.reset()
        settings.catalogLanguages.reset()
        settings.sourceSort.reset()
        settings.hiddenSources.reset()
        settings.hiddenExtensions.reset()
        settings.catalogHeroRecentKeys.reset()
        settings.contentPreference.set(ContentPreference.MIXED)
        settings.showNsfw.set(false)
    }
}
