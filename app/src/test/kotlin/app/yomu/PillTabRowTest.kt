package app.yomu

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.PillTab
import app.yomu.core.ui.components.PillTabRow
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class PillTabRowTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val screenshots = TemporaryFolder()

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun selectedTabIsPaintedWhenMoreTabsOverflow() {
        val accent = Color(0xff663399)
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = accent)) {
                Box(Modifier.width(200.dp).background(Color.White)) {
                    PillTabRow(
                        tabs = listOf(PillTab("all", "All")) + (1..6).map { PillTab("$it", "Collection $it") },
                        selected = "all",
                        onSelect = {},
                    )
                }
            }
        }

        val selectedFile = screenshots.newFile("selected-tab.png")
        val unselectedFile = screenshots.newFile("unselected-tab.png")
        compose.onNodeWithText("All").captureRoboImage(selectedFile, RoborazziOptions(taskType = RoborazziTaskType.Record))
        compose.onNodeWithText("Collection 1").captureRoboImage(unselectedFile, RoborazziOptions(taskType = RoborazziTaskType.Record))
        val selectedImage = checkNotNull(BitmapFactory.decodeFile(selectedFile.absolutePath))
        val unselectedImage = checkNotNull(BitmapFactory.decodeFile(unselectedFile.absolutePath))
        val selectedPixels = IntArray(selectedImage.width * selectedImage.height)
        selectedImage.getPixels(selectedPixels, 0, selectedImage.width, 0, 0, selectedImage.width, selectedImage.height)
        val unselectedPixels = IntArray(unselectedImage.width * unselectedImage.height)
        unselectedImage.getPixels(unselectedPixels, 0, unselectedImage.width, 0, 0, unselectedImage.width, unselectedImage.height)
        val white = Color.White.toArgb()
        assertTrue(
            "The selected tab is present in semantics but its fill is missing on screen",
            selectedPixels.count { it != white } > selectedPixels.size / 4,
        )
        fun meanLuma(pixels: IntArray): Double = pixels.sumOf { px ->
            android.graphics.Color.red(px) + android.graphics.Color.green(px) + android.graphics.Color.blue(px)
        }.toDouble() / pixels.size.coerceAtLeast(1)
        assertTrue(
            "The selected tab fill must be visibly darker than an unselected pill",
            meanLuma(selectedPixels) < meanLuma(unselectedPixels),
        )
    }

    @Test
    fun selectedTabStartsVisibleWhenItIsAtTheEndOfTheRow() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(200.dp)) {
                    PillTabRow(
                        tabs = (1..6).map { PillTab("$it", "Collection $it") } + PillTab("last", "Last"),
                        selected = "last",
                        onSelect = {},
                    )
                }
            }
        }

        compose.onNodeWithText("Last").assertIsDisplayed()
    }
}
