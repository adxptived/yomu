package app.yomu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The images used by README.md. The gallery walks the real app with demo books and manga so the screenshots show the
 * current build without any personal library data. Output: app/build/outputs/roborazzi/readme_*.png.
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

    private fun awaitText(text: String, timeout: Long = 20_000) = compose.awaitText(text, timeout)

    private fun clickTab(label: String) {
        val nodes = compose.onAllNodes(
            hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
        )
        nodes[nodes.fetchSemanticsNodes().size - 1].performClick()
    }

    private fun writeDemoManga(file: File, coverResource: String) {
        val coverBytes = checkNotNull(javaClass.classLoader?.getResourceAsStream("readme_covers/$coverResource")) {
            "Missing demo cover resource: $coverResource"
        }.use { it.readBytes() }
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("page001.jpg"))
            zip.write(coverBytes)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("page002.jpg"))
            zip.write(coverBytes)
            zip.closeEntry()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun libraryWithDemoBooks() {
        val welcome = hasText("Welcome to Yomu")
        val libraryTab = hasText("Library") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        compose.awaitNode(welcome or libraryTab)
        if (compose.onAllNodes(welcome).fetchSemanticsNodes().isNotEmpty()) {
            compose.onAllNodesWithText("Skip")[0].performClick()
        }
        awaitText("Your library is empty")

        val importer = GlobalContext.get().get<ImportService>()
        val books = listOf(
            Triple("Field Notes", "Mara Ellison", 23),
            Triple("The Quiet Sea", "Hana Mori", 55),
            Triple("A Small Blue Book", "Anna Petrova", 71),
        )
        books.forEachIndexed { index, (title, author, _) ->
            val file = File(compose.activity.cacheDir, "demo-$index.epub")
            EpubBuilder(EpubMeta(title = title, authors = listOf(author), language = "en")).apply {
                addChapter("Chapter 1", "<h2>Chapter 1</h2><p>Some text for the screenshot.</p>")
                addChapter("Chapter 2", "<p>Another chapter.</p>")
            }.writeTo(file)
            val outcome = runBlocking { importer.importLocalFile(file, file.name) }
            check(outcome is ImportOutcome.Added) { "import failed: $outcome" }
        }

        val manga = listOf(
            "One Piece" to "one_piece.jpg",
            "Berserk" to "berserk.jpg",
            "Vagabond" to "vagabond.jpg",
        )
        manga.forEach { (title, cover) ->
            val file = File(compose.activity.cacheDir, "$title.cbz")
            writeDemoManga(file, cover)
            val outcome = runBlocking { importer.importLocalFile(file, file.name) }
            check(outcome is ImportOutcome.Added) { "manga import failed: $outcome" }
        }

        clickTab("Library")
        awaitText("One Piece")
        compose.mainClock.advanceTimeBy(1_500)
        val hint = compose.onAllNodesWithText("Got it")
        if (hint.fetchSemanticsNodes().isNotEmpty()) {
            hint[0].performClick()
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(700)
        }
        shot("readme_library")

        // Activity / Journal with clean demo data (no "Smoke Test Book").
        clickTab("Activity")
        awaitText("Activity")
        compose.mainClock.advanceTimeBy(1_000)
        shot("readme_journal")

        // Catalog on the offline-safe Sources tab (no "No internet connection" cards).
        clickTab("Catalog")
        awaitText("Sources")
        compose.onAllNodes(hasText("Sources") and hasClickAction())[0].performClick()
        awaitText("Internet Archive")
        compose.mainClock.advanceTimeBy(1_200)
        shot("readme_catalog")
    }
}
