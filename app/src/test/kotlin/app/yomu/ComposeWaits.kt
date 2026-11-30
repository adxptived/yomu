package app.yomu

import android.os.Looper
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import app.yomu.core.datastore.AppSettings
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
    waitUntilAtLeastOneExists(matcher, 1_000)
}

/** Runs the queued platform tasks and one second of the Compose clock (the animations of a tab switch). */
fun ComposeContentTestRule.settlePlatform() {
    Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    mainClock.advanceTimeBy(1_000)
    waitForIdle()
}

/**
 * Restores the library state a screen test depends on. The settings store outlives a single test method in a Gradle
 * test JVM, so a hidden shelf, a saved filter or a smart shelf left by an earlier screen can hide the fixtures of the
 * next one — that is how the library and book-page screenshot tests failed only on CI.
 */
fun resetLibraryState() {
    val settings = GlobalContext.get().get<AppSettings>()
    runBlocking {
        settings.libraryShelfHidden.set(false)
        settings.libraryShelfBelow.set(false)
        settings.libraryFilter.reset()
        settings.libraryTypes.reset()
        settings.libraryQuerySpec.reset()
        settings.libraryShelves.reset()
        settings.librarySort.set(LibrarySort.LAST_READ)
        settings.libraryAscending.set(false)
    }
}
