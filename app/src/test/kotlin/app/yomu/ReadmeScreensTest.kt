package app.yomu

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.yomu.data.book.EpubBuilder
import app.yomu.data.book.EpubMeta
import app.yomu.data.library.ImportOutcome
import app.yomu.data.library.ImportService
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The images used by README.md. The gallery walks the real app with demo books so the screenshots show the current
 * build instead of a fixture from an older release. Output: app/build/outputs/roborazzi/readme_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class ReadmeScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<YomuActivity>()

    @After
    fun tearDown() {
        stopKoin()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(700)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @OptIn(ExperimentalTestApi::class)
    private fun awaitText(text: String, timeout: Long = 20_000) {
        compose.waitUntilAtLeastOneExists(hasText(text, substring = true), timeout)
    }

    private fun clickTab(label: String) {
        val nodes = compose.onAllNodes(
            hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
        )
        nodes[nodes.fetchSemanticsNodes().size - 1].performClick()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun libraryWithDemoBooks() {
        val welcome = hasText("Welcome to Yomu")
        val libraryTab = hasText("Library") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        compose.waitUntilAtLeastOneExists(welcome or libraryTab, 20_000)
        if (compose.onAllNodes(welcome).fetchSemanticsNodes().isNotEmpty()) {
            compose.onAllNodesWithText("Skip")[0].performClick()
        }
        awaitText("Your library is empty")

        val books = listOf(
            Triple("North of Everything", "Mara Ellison", 42),
            Triple("The Long Road Home", "Ilya Volkov", 18),
            Triple("A Small Blue Book", "Anna Petrova", 71),
            Triple("Collected Short Stories", "Sam Reed", 8),
            Triple("The Quiet Sea", "Hana Mori", 55),
            Triple("Field Notes", "Mara Ellison", 23),
        )
        books.forEachIndexed { index, (title, author, _) ->
            val file = File(compose.activity.cacheDir, "demo-$index.epub")
            EpubBuilder(EpubMeta(title = title, authors = listOf(author), language = "en")).apply {
                addChapter("Chapter 1", "<h2>Chapter 1</h2><p>Some text for the screenshot.</p>")
                addChapter("Chapter 2", "<p>Another chapter.</p>")
            }.writeTo(file)
            val outcome = runBlocking { GlobalContext.get().get<ImportService>().importLocalFile(file, file.name) }
            check(outcome is ImportOutcome.Added) { "import failed: $outcome" }
        }

        clickTab("Library")
        awaitText("North of Everything")
        compose.mainClock.advanceTimeBy(1_500)
        val hint = compose.onAllNodesWithText("Got it")
        if (hint.fetchSemanticsNodes().isNotEmpty()) {
            hint[0].performClick()
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(700)
        }
        shot("readme_library")
    }
}
