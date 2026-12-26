package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.EditorActionBar
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.topBarCorner
import app.yomu.core.ui.components.topBarRow
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.catalog.WebViewScreen
import app.yomu.feature.dictionary.ReviewScreen
import app.yomu.feature.dictionary.ReviewViewModel
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w411dp-h800dp-xhdpi")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalRoborazziApi::class)
class TopBarAlignmentTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun reviewHeader() {
        try {
            val model = GlobalContext.get().get<ReviewViewModel>()
            compose.setContent {
                YomuTheme(ThemeConfig(mode = ThemeMode.LIGHT)) {
                    ReviewScreen(model, onBack = {})
                }
            }
            compose.onNodeWithText("Review").assertIsDisplayed()
            captureScreenRoboImage("build/outputs/roborazzi/yomu_review_header.png")
        } finally {
            stopKoin()
        }
    }

    @Test fun browser() = checkBrowser(1f)

    @Test
    @Config(qualifiers = "ru-w320dp-h800dp-xhdpi")
    fun browserNarrow() = checkBrowser(2f)

    private fun checkBrowser(scale: Float) {
        RuntimeEnvironment.setFontScale(scale)
        try {
            val host = "a-very-long-domain.example.org"
            compose.setContent {
                YomuTheme(forceDark = scale > 1f) {
                    // A non-HTTP scheme exercises the real toolbar without contacting a site.
                    WebViewScreen("test://$host/path") {}
                }
            }
            compose.waitForIdle()
            captureScreenRoboImage("build/outputs/roborazzi/browser-$scale.png")
            // WebView can restore the device locale when a new window opens.
            val controls = listOf(
                compose.onNode(hasContentDescription("Close") or hasContentDescription("Закрыть")),
                compose.onNodeWithText(host),
                compose.onNode(hasContentDescription("Reload") or hasContentDescription("Перезагрузить")),
                compose.onNode(hasContentDescription("More") or hasContentDescription("Ещё")),
            )
            val bounds = controls.map { it.assertIsDisplayed().getUnclippedBoundsInRoot() }
            bounds.zipWithNext().forEach { (left, right) ->
                check(left.right < right.left) { "Overlapping browser controls: $bounds" }
            }
            controls.forEach { it.assertTouchHeightIsEqualTo(48.dp) }
            controls.last().performClick()
            val hide = hasText("Hide toolbar") or hasText("Скрыть панель")
            compose.awaitNode(hide, timeoutMillis = 10_000)
            compose.mainClock.advanceTimeBy(600)
            compose.onNode(hide).performClick()
            compose.mainClock.advanceTimeBy(600)
            controls[1].assertDoesNotExist()
            compose.onNode(hasContentDescription("Show toolbar") or hasContentDescription("Показать панель")).performClick()
            compose.mainClock.advanceTimeBy(600)
            controls.forEach { it.assertIsDisplayed() }
        } finally {
            RuntimeEnvironment.setFontScale(1f)
            stopKoin()
        }
    }

    @Test fun standard() = compare("Chapter 1", "standard")

    @Test
    @Config(qualifiers = "ru-w320dp-h800dp-xhdpi")
    fun narrow() {
        RuntimeEnvironment.setFontScale(2f)
        try {
            compare("Глава первая с длинным названием", "narrow")
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h800dp-xhdpi")
    fun actionGallery() {
        val rows = listOf(
            listOf(ActionIcons.Back, ActionIcons.Adjust, ActionIcons.Search, ActionIcons.More),
            listOf(ActionIcons.Close, ActionIcons.Edit, ActionIcons.Delete, ActionIcons.Check),
            listOf(ActionIcons.Add, ActionIcons.Download, ActionIcons.Bookmark, ActionIcons.BookmarkFilled),
        )
        compose.setContent {
            Column {
                for (mode in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) {
                    YomuTheme(ThemeConfig(mode = mode)) {
                        for ((i, icons) in rows.withIndex()) {
                            TopAppBar(
                                title = { TopBarTitle(listOf("Библиотека", "Выбрано 12", "Глава 4")[i]) },
                                navigationIcon = {
                                    GlassIconButton({}) { Icon(icons.first(), "$mode-$i-0") }
                                },
                                actions = {
                                    icons.drop(1).forEachIndexed { index, glyph ->
                                        GlassIconButton({}, enabled = i != 1 || index != 0) {
                                            Icon(glyph, "$mode-$i-${index + 1}")
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/yomu_actions_320.png")
        for (i in rows.indices) {
            for (j in rows[i].indices) {
                compose.onNodeWithContentDescription("${ThemeMode.DARK}-$i-$j")
                    .assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
            }
        }
    }

    @Test
    @Config(qualifiers = "ru-w320dp-h600dp-xhdpi")
    fun narrowEditor() {
        RuntimeEnvironment.setFontScale(2f)
        try {
            editor("compact", stacked = true)
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    @Test
    @Config(qualifiers = "en-w640dp-h480dp-xhdpi")
    fun wideEditor() = editor("wide", stacked = false)

    private fun editor(name: String, stacked: Boolean) {
        compose.setContent {
            YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                EditorActionBar(
                    actionCount = 5,
                    title = {
                        Text(
                            if (stacked) "Глава первая с длинным названием" else "Chapter one",
                            Modifier.testTag("editor-title"), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = { GlassIconButton({}) { Icon(ActionIcons.Back, "back") } },
                    actions = {
                        for (glyph in listOf(ActionIcons.Edit, ActionIcons.Adjust, ActionIcons.Search, ActionIcons.More)) {
                            GlassIconButton({}) { Icon(glyph, null) }
                        }
                        GlassIconButton({}) { Icon(ActionIcons.Check, "save") }
                    },
                )
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/editor_top_bar_$name.png")
        val save = compose.onNodeWithContentDescription("save").assertTouchWidthIsEqualTo(48.dp)
        val back = compose.onNodeWithContentDescription("back").assertTouchWidthIsEqualTo(48.dp)
        val title = compose.onNodeWithTag("editor-title").fetchSemanticsNode().boundsInRoot
        assertEquals(back.fetchSemanticsNode().boundsInRoot.center.y, save.fetchSemanticsNode().boundsInRoot.center.y)
        assertEquals(stacked, title.top >= save.fetchSemanticsNode().boundsInRoot.bottom)
    }

    private fun compare(title: String, name: String) {
        var clicks = 0
        compose.setContent {
            Column {
                YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                    TopAppBar(
                        modifier = Modifier.testTag("material"),
                        title = {},
                        navigationIcon = {
                            GlassIconButton({}) { Icon(ActionIcons.Back, "back1") }
                        },
                        actions = { GlassIconButton({}) { Icon(ActionIcons.Bookmark, "end1") } },
                    )
                }
                YomuTheme(ThemeConfig(mode = ThemeMode.LIGHT)) {
                    Row(
                        Modifier.testTag("custom").background(MaterialTheme.colorScheme.background)
                            .fillMaxWidth().topBarRow(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton({ clicks++ }) { Icon(ActionIcons.Back, "back2") }
                        Text(
                            title, Modifier.weight(1f).padding(horizontal = Dimens.m),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        GlassIconButton({}) { Icon(ActionIcons.Bookmark, "end2") }
                    }
                }
                YomuTheme(ThemeConfig(mode = ThemeMode.DARK, amoled = true)) {
                    Box(Modifier.testTag("overlay").fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                        GlassIconButton({}, Modifier.align(Alignment.TopStart).topBarCorner()) {
                            Icon(ActionIcons.Back, "back3", tint = MaterialTheme.colorScheme.onSurface)
                        }
                        GlassIconButton({}, Modifier.align(Alignment.TopEnd).topBarCorner()) {
                            Icon(ActionIcons.Bookmark, "end3", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/yomu_top_bar_$name.png")
        fun center(bar: String, icon: String) =
            compose.onNodeWithContentDescription(icon).fetchSemanticsNode().boundsInRoot.center -
                compose.onNodeWithTag(bar).fetchSemanticsNode().boundsInRoot.topLeft
        for (icon in listOf("back", "end")) {
            assertEquals(center("material", icon + "1"), center("custom", icon + "2"))
            assertEquals(center("material", icon + "1"), center("overlay", icon + "3"))
        }
        compose.onNodeWithContentDescription("back2").performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }
}
