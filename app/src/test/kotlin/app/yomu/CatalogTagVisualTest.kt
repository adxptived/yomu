@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.yomu.core.datastore.CatalogSearchPreset
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.catalog.SearchTagItem
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.catalog.SearchTagsLayout
import app.yomu.feature.catalog.CatalogFiltersSheet
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class CatalogTagVisualTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "en-w411dp-h891dp-xhdpi")
    fun dark() = exercise("dark", narrow = false)

    @Test
    @Config(qualifiers = "ru-w320dp-h640dp-xhdpi")
    fun narrow() = exercise("narrow", narrow = true)

    private fun exercise(prefix: String, narrow: Boolean) {
        val layout = mutableStateOf(SearchTagsLayout.GROUPS)
        val safe = mutableStateOf(false)
        val conceal = mutableStateOf(false)
        val tags = listOf(
            SearchTagItem("Time loop"),
            SearchTagItem("Moonlight", adult = true),
            SearchTagItem("Very long source tag with multiple words", adult = true),
        )
        compose.setContent {
            YomuTheme(forceDark = !narrow, reduceMotionOverride = true) {
                CatalogFiltersSheet(
                    showGenres = true, showOptions = true, allowPresets = true,
                    hideAdult = safe.value, concealAdult = conceal.value,
                    presets = listOf(CatalogSearchPreset("Weekend", setOf("Moonlight", GenreMatcher.EXCLUDE + "action"))),
                    options = {}, selected = emptySet(), tagItems = tags,
                    tagsLayout = layout.value, onSelectTagsLayout = { layout.value = it },
                    onClear = {}, onDismiss = {}, onApply = {},
                )
            }
        }
        fun shot(name: String) {
            compose.waitForIdle()
            compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/tags_${prefix}_$name.png")
        }
        fun click(text: String) = compose.onNodeWithText(text).performClick()
        shot("groups")
        compose.onNodeWithContentDescription(if (narrow) "Исключить" else "Exclude").performClick()
        click(if (narrow) "Экшен" else "Action")
        for (mode in SearchTagsLayout.entries) {
            compose.runOnIdle { layout.value = mode }
            shot("excluded_${mode.name}")
        }
        compose.runOnIdle { conceal.value = true }
        shot("conceal")
        compose.onNodeWithText("Moonlight").assertDoesNotExist()
        click("18+")
        shot("adult")
        compose.onNodeWithText("Moonlight").assertIsDisplayed()
        click(if (narrow) "Мои" else "Saved")
        shot("saved")
        compose.onNodeWithText("Moonlight", substring = true).assertDoesNotExist()
        click("Weekend")
        compose.runOnIdle { safe.value = true }
        shot("safe")
        compose.onNodeWithText("Moonlight").assertDoesNotExist()
    }
}
