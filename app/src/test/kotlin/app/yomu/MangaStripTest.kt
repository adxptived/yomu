package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import app.yomu.data.book.PageSource
import app.yomu.domain.model.MangaDirection
import app.yomu.domain.reader.ImageSize
import app.yomu.feature.reader.manga.MangaController
import app.yomu.feature.reader.manga.MangaListener
import app.yomu.feature.reader.manga.MangaReaderView
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi", application = IsolatedSettingsApplication::class)
class MangaStripTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun tearDown() = stopKoin()

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun repeatedEndScrollLeavesMenuUnderReaderControl() {
        val controller = MangaController(object : PageSource {
            override val count = 3
            override fun name(index: Int) = index.toString()
            override suspend fun file(index: Int): File = awaitCancellation()
            override fun close() = Unit
        })
        controller.settings = controller.settings.copy(direction = MangaDirection.WEBTOON)
        repeat(3) { controller.noteSize(it, ImageSize(360, 900)) }
        var opens = 0
        val listener = object : MangaListener {
            override fun onMenu() { opens++ }
        }
        compose.setContent { MangaReaderView(controller, listener, false, false, false) }
        val strip = compose.onNode(hasScrollAction())
        repeat(10) {
            strip.performScrollToIndex(0)
            strip.performScrollToIndex(3)
            compose.onNodeWithText("End of available chapters").assertIsDisplayed()
            compose.onNodeWithText("You finished the book!").assertDoesNotExist()
            compose.runOnIdle { assertEquals(0, opens) }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/webtoon_end.png")
        compose.onNodeWithText("Menu").performClick()
        compose.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun tallPendingPageKeepsItsSpaceAndFailedPreloadDoesNotStopScrolling() {
        val controller = MangaController(object : PageSource {
            override val count = 8
            override fun name(index: Int) = index.toString()
            override suspend fun file(index: Int): File {
                if (index == 1) throw IOException("offline")
                awaitCancellation()
            }
            override fun close() = Unit
        })
        controller.settings = controller.settings.copy(direction = MangaDirection.WEBTOON, preload = 2)
        controller.noteSize(0, ImageSize(360, 1600))
        val visited = mutableListOf<Int>()
        val listener = object : MangaListener {
            override fun onPageChanged(page: Int) { visited.add(page) }
        }
        compose.setContent { MangaReaderView(controller, listener, false, false, false) }
        compose.waitForIdle()
        val strip = compose.onNode(hasScrollAction())
        strip.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 1200f) }
        // At xhdpi this moves past the old 400dp spinner but stays inside the actual 1600dp page.
        compose.runOnIdle { assertEquals(listOf(0), visited) }
        strip.performScrollToIndex(3)
        compose.runOnIdle { assertEquals(3, visited.last()) }
    }
}
