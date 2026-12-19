package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.style.TextOverflow
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.topBarCorner
import app.yomu.core.ui.components.topBarRow
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.ThemeMode
import app.yomu.core.ui.theme.YomuTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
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

    private fun compare(title: String, name: String) {
        var clicks = 0
        compose.setContent {
            Column {
                YomuTheme(ThemeConfig(mode = ThemeMode.DARK)) {
                    TopAppBar(
                        modifier = Modifier.testTag("material"),
                        title = {},
                        navigationIcon = {
                            GlassIconButton({}) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "back1") }
                        },
                        actions = { GlassIconButton({}) { Icon(Icons.Default.BookmarkBorder, "end1") } },
                    )
                }
                YomuTheme(ThemeConfig(mode = ThemeMode.LIGHT)) {
                    Row(
                        Modifier.testTag("custom").background(MaterialTheme.colorScheme.background)
                            .fillMaxWidth().topBarRow(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton({ clicks++ }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "back2") }
                        Text(
                            title, Modifier.weight(1f).padding(horizontal = Dimens.m),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        GlassIconButton({}) { Icon(Icons.Default.BookmarkBorder, "end2") }
                    }
                }
                YomuTheme(ThemeConfig(mode = ThemeMode.DARK, amoled = true)) {
                    Box(Modifier.testTag("overlay").fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                        GlassIconButton({}, Modifier.align(Alignment.TopStart).topBarCorner()) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "back3", tint = MaterialTheme.colorScheme.onSurface)
                        }
                        GlassIconButton({}, Modifier.align(Alignment.TopEnd).topBarCorner()) {
                            Icon(Icons.Default.BookmarkBorder, "end3", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/top_bar_$name.png")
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
