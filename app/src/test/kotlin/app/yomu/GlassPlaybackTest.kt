package app.yomu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.theme.ThemeConfig
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.audio.NowPlayingBar
import app.yomu.feature.audio.PlayerSnapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-xhdpi")
class GlassPlaybackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun tearDown() = stopKoin()

    @Test
    fun lightControls() = controls(dark = false)

    @Test
    fun darkControls() = controls(dark = true)

    @Test
    fun amoledControls() = controls(dark = true, amoled = true)

    private fun controls(dark: Boolean, amoled: Boolean = false) {
        val seeks = mutableListOf<Long>()
        val player = PlayerSnapshot(
            bookId = 1, bookTitle = "Map of the Tides", trackTitle = "Arrival", artworkUri = null,
            isPlaying = false, isBuffering = false, playWhenReady = false, track = 0, trackCount = 1,
            positionMs = 60_000, durationMs = 300_000, speed = 1f, sleepAt = 0, sleepEndOfChapter = false,
            skipSilence = false, error = null,
        )
        compose.setContent {
            YomuTheme(ThemeConfig(amoled = amoled), forceDark = dark, reduceMotionOverride = true) {
                Surface {
                    Column {
                        YomuMenuItem("First", onClick = {}, icon = Icons.Default.PlayArrow, selected = true)
                        YomuMenuItem("Second", onClick = {}, icon = Icons.Default.PlayArrow)
                        NowPlayingBar(player, onOpen = {}, onToggle = {}, onStop = {}, onSeek = { seeks.add(it) })
                    }
                }
            }
        }
        compose.onNodeWithText("First").assertIsSelected()
        val first = compose.onNodeWithText("First", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val second = compose.onNodeWithText("Second", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals(first.left, second.left)
        val title = compose.onAllNodesWithText(player.bookTitle, useUnmergedTree = true).onLast().assertIsDisplayed().getUnclippedBoundsInRoot()
        val seek = compose.onNodeWithContentDescription("Seek in the track").assertIsDisplayed()
        val bounds = seek.getUnclippedBoundsInRoot()
        // Progress bar spans the full width of the mini player (320dp viewport minus 16dp horizontal margins = 288dp).
        assertTrue(bounds.top >= title.bottom && bounds.right - bounds.left >= 280.dp)
        seek.performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        compose.runOnIdle { assertEquals(listOf(150_000L), seeks) }
    }
}
