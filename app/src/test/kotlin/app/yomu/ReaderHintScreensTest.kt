package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.HintStore
import app.yomu.core.ui.components.LocalHintStore
import app.yomu.core.ui.components.OneTimeHint
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.download.DownloadSummary
import app.yomu.domain.model.TapZoneLayout
import app.yomu.feature.reader.manga.TapZonesOverlay
import app.yomu.profile.DownloadsBentoCard
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xhdpi")
class ReaderHintScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun tearDown() = stopKoin()

    @Test fun compactDark() = render(true, 1f)

    @Test
    @Config(qualifiers = "ru-w320dp-h900dp-xhdpi")
    fun largeLight() = render(false, 2f)

    private fun render(dark: Boolean, scale: Float) {
        val dismissed = mutableListOf<String>()
        var toggles = 0
        val store = object : HintStore {
            override suspend fun isShown(key: String) = key in dismissed
            override suspend fun markShown(key: String) { dismissed.add(key) }
        }
        val hint = compose.activity.getString(app.yomu.feature.library.R.string.hint_library_select)
        compose.setContent {
            CompositionLocalProvider(
                LocalHintStore provides store,
                LocalDensity provides Density(LocalDensity.current.density, scale),
            ) {
                YomuTheme(forceDark = dark, reduceMotionOverride = true) {
                    Surface {
                        Column {
                            Box(Modifier.fillMaxWidth().height(240.dp)) {
                                TapZonesOverlay(TapZoneLayout.LEFT_RIGHT, false, false, false, sideFraction = 0.25f)
                            }
                            OneTimeHint("library", hint)
                            DownloadsBentoCard(
                                DownloadSummary(paused = 1, fraction = 0.8f), null,
                                onOpen = { error("Pause action opened the card") },
                                onTogglePause = { toggles++ },
                                modifier = Modifier.padding(12.dp).width(if (scale > 1f) 296.dp else 164.dp).height(if (scale > 1f) 240.dp else 144.dp),
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/hints-$dark.png")
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.activity_downloads_resume)).performClick()
        compose.onNodeWithText(hint).performClick()
        compose.onNodeWithText(hint).assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(listOf("library"), dismissed)
            assertEquals(1, toggles)
        }
    }
}
