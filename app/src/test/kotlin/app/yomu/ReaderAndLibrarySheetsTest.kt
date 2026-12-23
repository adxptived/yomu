@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package app.yomu

import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import app.yomu.core.ui.components.TabOption
import app.yomu.core.ui.components.TabsPickerSheet
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.domain.model.TocItem
import app.yomu.feature.reader.TocSheet
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xhdpi", application = android.app.Application::class)
class ReaderAndLibrarySheetsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun clearingSearchRestoresTheCurrentNestedChapter() {
        val titles = listOf("Правила игры", "Основные понятия", "Пространство возможностей",
            "Детерминизм", "Взаимодействие механик", "Информация", "Симметрия", "Баланс сложности")
        val chapters = List(36) { i -> TocItem(titles.getOrNull(i - 17) ?: "Раздел ${i + 1}", i, level = i % 3) }
        compose.setContent {
            YomuTheme(forceDark = true, reduceMotionOverride = true) {
                TocSheet(
                    toc = chapters, currentChapter = 20, bookmarks = emptyList(), highlights = emptyList(),
                    onToc = {}, onLocator = {}, onDeleteBookmark = {}, onOpenAll = null, onDismiss = {},
                )
            }
        }
        compose.onNode(hasSetTextAction()).performTextInput("35")
        compose.onNodeWithText("Раздел 35").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNodeWithText("Детерминизм").assertIsDisplayed().assertIsSelected()
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/reader_contents_nested.png")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(34)
        compose.onNodeWithText("Раздел 35").assertIsDisplayed()
        compose.onNodeWithText("Закладки (0)").performClick()
        compose.onNodeWithText("Закладки (0)").assertIsSelected()
        compose.onNodeWithText("Оглавление").performClick()
        compose.onNodeWithText("Оглавление").assertIsSelected()
        compose.mainClock.advanceTimeBy(600)
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/reader_contents_return.png")
        compose.onNodeWithText("Раздел 35").assertIsDisplayed()
    }

    @Test
    fun wholeRowTogglesTheTabAndKeepsMixedSelectionSeparate() {
        val reading = mutableStateOf(false)
        compose.setContent {
            YomuTheme(forceDark = true, reduceMotionOverride = true) {
                TabsPickerSheet(
                    title = "Добавить в библиотеку",
                    confirmLabel = androidx.compose.ui.res.stringResource(app.yomu.core.ui.R.string.add),
                    subtitle = "Выберите вкладки",
                    tabs = listOf(
                        TabOption(1L, "Читаю", ToggleableState(reading.value)),
                        TabOption(2L, "В планах", ToggleableState.Indeterminate),
                        TabOption(3L, "Прочитано", ToggleableState.Off),
                    ),
                    onToggle = { if (it == 1L) reading.value = !reading.value },
                    onCreate = {}, onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("Читаю").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithText("Прочитано").assertIsOff()
        compose.onNodeWithText("Добавить").assertIsDisplayed()
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/library_tabs_picker.png")
    }
}
