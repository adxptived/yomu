package app.yomu

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.yomu.core.common.AppError
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.feature.catalog.WebViewLinkActionsSheet
import app.yomu.feature.reader.ChapterPullPill
import app.yomu.feature.reader.ChapterPullState
import app.yomu.feature.reader.ReaderBackgroundStorage
import app.yomu.feature.settings.SettingsLinks
import app.yomu.feature.settings.SettingsScreen
import app.yomu.feature.settings.SettingsSection
import app.yomu.feature.settings.SettingsViewModel
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = IsolatedSettingsApplication::class)
class ReaderPhase3UiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun tearDown() {
        stopKoin()
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun slowLayoutKeepsThePageCoveredUntilReadyAndAllowsRetry() {
        val ready = androidx.compose.runtime.mutableStateOf(false)
        var retries = 0
        compose.setContent {
            YomuTheme(forceDark = true) {
                app.yomu.feature.reader.TextLayoutWait(
                    ready.value,
                    androidx.compose.ui.graphics.Color.White,
                    androidx.compose.ui.graphics.Color.Black,
                ) { retries++ }
            }
        }
        compose.onNodeWithText("Retry").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(6_000)
        compose.onNodeWithText("Laying out the pages…").assertIsDisplayed()
        val retryShot = File.createTempFile("retry-button-", ".png", compose.activity.cacheDir)
        try {
            compose.onNodeWithText("Retry").captureRoboImage(retryShot, RoborazziOptions(taskType = RoborazziTaskType.Record))
            val image = checkNotNull(BitmapFactory.decodeFile(retryShot.absolutePath))
            val pixels = IntArray(image.width * image.height)
            image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            assertTrue("Retry must have dark ink on white paper", pixels.any { px ->
                androidx.compose.ui.graphics.Color(px).luminance() < 0.18f
            })
        } finally {
            retryShot.delete()
        }
        compose.onNodeWithText("Retry").performClick()
        compose.runOnIdle { assertEquals(1, retries) }
        compose.onNodeWithText("Retry").assertDoesNotExist()
        compose.runOnUiThread { ready.value = true }
        compose.mainClock.advanceTimeBy(6_000)
        compose.onNodeWithText("Laying out the pages…").assertDoesNotExist()
        compose.onNodeWithText("Retry").assertDoesNotExist()
    }

    @Test
    fun chapterPullPillDisplaysNeighborTitleAndReleasePromptWhenReady() {
        val state = androidx.compose.runtime.mutableStateOf(
            ChapterPullState(forward = true, progress = 0.55f, targetTitle = "Chapter 13", ready = false),
        )
        compose.setContent {
            YomuTheme {
                ChapterPullPill(state.value)
            }
        }
        compose.onNodeWithText("Next chapter").assertIsDisplayed()
        compose.onNodeWithText("Chapter 13").assertIsDisplayed()

        compose.runOnUiThread {
            state.value = ChapterPullState(forward = true, progress = 1f, targetTitle = "Chapter 13", ready = true)
        }
        compose.awaitText("Release for next chapter")
    }

    @Test
    fun backgroundStorageIsolatesScopesCleansStaleFilesRejectsOversizedAndBlurs() {
        val context: Context = compose.activity
        val cacheDir = context.cacheDir
        val smallSrc = File(cacheDir, "tiny-bg.png")
        val bmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(Color.rgb(64, 128, 192))
        FileOutputStream(smallSrc).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val book1Uri1 = runBlocking {
            ReaderBackgroundStorage.importImage(context, Uri.fromFile(smallSrc), "book_11")
        }
        val book1File1 = File(Uri.parse(book1Uri1).path!!)
        assertTrue(book1File1.isFile)

        val globalUri = runBlocking {
            ReaderBackgroundStorage.importImage(context, Uri.fromFile(smallSrc), "global")
        }
        assertTrue(File(Uri.parse(globalUri).path!!).isFile)
        assertTrue(book1File1.isFile)

        // Ensure different timestamp filename and clean replacement within scope book_11
        Thread.sleep(5)
        val book1Uri2 = runBlocking {
            ReaderBackgroundStorage.importImage(context, Uri.fromFile(smallSrc), "book_11", previousUri = book1Uri1)
        }
        assertFalse(book1File1.exists())
        assertTrue(File(Uri.parse(book1Uri2).path!!).isFile)
        assertTrue(File(Uri.parse(globalUri).path!!).isFile)

        ReaderBackgroundStorage.deleteForBook(context, 11L)
        assertFalse(File(Uri.parse(book1Uri2).path!!).exists())
        assertTrue(File(Uri.parse(globalUri).path!!).isFile)

        // Oversized input (> 16 MiB) must be rejected cleanly
        val hugeFile = File(cacheDir, "huge-bg.bin")
        hugeFile.outputStream().use { out ->
            val chunk = ByteArray(1024 * 1024)
            repeat(17) { out.write(chunk) }
        }
        var rejected = false
        runCatching {
            runBlocking {
                ReaderBackgroundStorage.importImage(context, Uri.fromFile(hugeFile), "global")
            }
        }.onFailure { err ->
            rejected = err is AppError.ImportTooLarge
        }
        assertTrue(rejected)
        hugeFile.delete()
        smallSrc.delete()

        val blurred = ReaderBackgroundStorage.blurBitmap(bmp, radius = 8)
        assertEquals(Bitmap.Config.ARGB_8888, blurred.config)
        assertTrue(blurred.width > 0 && blurred.height > 0)
        bmp.recycle()
        blurred.recycle()
    }

    @Test
    fun settingsReaderShowsBionicOverscrollAndHeaderRedundancyControls() {
        compose.setContent {
            YomuTheme {
                SettingsScreen(
                    viewModel = koinViewModel<SettingsViewModel>(),
                    links = SettingsLinks(),
                    initialSection = SettingsSection.READER,
                )
            }
        }
        compose.awaitText("Pull to change chapter")
        compose.onNode(hasText("Pull to change chapter")).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Bionic reading")).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Remove repeated headers")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun webViewLinkActionsSheetInvokesOpenCopyAndShareCallbacks() {
        var opened = false
        var copied = false
        var shared = false
        compose.setContent {
            YomuTheme {
                WebViewLinkActionsSheet(
                    url = "https://example.org/chapter/1",
                    onOpenBrowser = { opened = true },
                    onCopy = { copied = true },
                    onShare = { shared = true },
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("Link actions").assertIsDisplayed()
        compose.onNodeWithText("https://example.org/chapter/1").assertIsDisplayed()
        compose.onNodeWithText("Open in browser").performClick()
        compose.onNodeWithText("Copy link").performClick()
        compose.onNodeWithText("Share link").performClick()
        assertTrue(opened && copied && shared)
    }
}
