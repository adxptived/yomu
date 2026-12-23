@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package app.yomu

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.yomu.core.common.UiState
import app.yomu.core.database.BookEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.ui.theme.YomuTheme
import app.yomu.data.book.PageSource
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.domain.model.MangaDirection
import app.yomu.domain.model.ReadingStatus
import app.yomu.feature.reader.DocxLayoutViewModel
import app.yomu.feature.reader.GoToPageDialog
import app.yomu.feature.reader.PageChip
import app.yomu.feature.reader.ReaderFooter
import app.yomu.feature.reader.ReaderPosition
import app.yomu.feature.reader.manga.MangaController
import app.yomu.feature.reader.manga.MangaListener
import app.yomu.feature.reader.manga.MangaReaderView
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.After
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
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-w411dp-h800dp-xhdpi", application = IsolatedSettingsApplication::class)
class ReaderProgressVisualTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val recordOpts = RoborazziOptions(taskType = RoborazziTaskType.Record)

    @After fun tearDown() { stopKoin() }

    @Test
    fun mangaSpreadPillShowsRangeOnLastSpread() {
        val controller = MangaController(object : PageSource {
            override val count = 6
            override fun name(index: Int) = index.toString()
            override suspend fun file(index: Int): File = awaitCancellation()
            override fun close() = Unit
        })
        controller.settings = controller.settings.copy(
            direction = MangaDirection.LTR,
            dualPageLandscape = true,
            coverAlone = true,
            showPageNumber = true,
        )
        // Spreads with coverAlone: [0], [1,2], [3,4], [5]
        // Use 5 pages: [0], [1,2], [3,4] so the last spread is 4–5 / 5
        val fivePageController = MangaController(object : PageSource {
            override val count = 5
            override fun name(index: Int) = index.toString()
            override suspend fun file(index: Int): File = awaitCancellation()
            override fun close() = Unit
        })
        fivePageController.settings = controller.settings
        fivePageController.page = 3
        compose.setContent {
            YomuTheme(forceDark = true, reduceMotionOverride = true) {
                MangaReaderView(fivePageController, object : MangaListener {}, landscape = true, hasPrevChapter = false, hasNextChapter = false)
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("4–5 / 5").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/progress_manga_spread.png", recordOpts)
    }

    @Test
    fun readerFooterAndPageChipShowConsistentProgress() {
        compose.setContent {
            YomuTheme(forceDark = true, reduceMotionOverride = true) {
                Column(
                    Modifier.fillMaxSize().background(Color(0xFF14161A)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Манга: разворот 4–5 / 5", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    PageChip(page = 4, pages = 5, approximate = false, onClick = {}, spread = 3..4)

                    Text("Книга (скролл до конца): 100%", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Box(Modifier.fillMaxWidth().background(Color(0xFF1E2228)).padding(vertical = 8.dp)) {
                        ReaderFooter(
                            position = ReaderPosition(
                                bookPage = 120,
                                bookPages = 120,
                                approximate = false,
                                seekFraction = 1f,
                                total = 1f,
                                chapterTitle = "Глава 12. Финал",
                            ),
                            color = Color.White.copy(alpha = 0.8f),
                            showClock = false,
                            showChapter = true,
                            horizontalPadding = 16,
                            pill = false,
                        )
                    }

                    Text("DOCX: 3 / 5 (50%)", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    PageChip(page = 3, pages = 5, approximate = false, onClick = {})
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("4–5 из 5").assertIsDisplayed()
        compose.onNodeWithText("120 / 120 · 100%").assertIsDisplayed()
        compose.onNodeWithText("Стр. 3 из 5").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/progress_chips_and_footer.png", recordOpts)
    }

    @Test
    fun docxLayoutSyncsProgressAndSinglePageDialogShows100Percent() {
        val context: Context = RuntimeEnvironment.getApplication()
        val koin = GlobalContext.get()
        val db = koin.get<YomuDatabase>()
        val repo = koin.get<BookRepositoryImpl>()
        val file = File.createTempFile("docx-progress-", ".docx", context.cacheDir)
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write("<w:document><w:body><w:p><w:r><w:t>Test DOCX</w:t></w:r></w:p></w:body></w:document>".toByteArray())
                zip.closeEntry()
            }
            val id = runBlocking {
                db.books().insert(
                    BookEntity(
                        title = "Договор.docx", sortTitle = "договор", authorsText = "", seriesName = null, seriesId = null,
                        seriesIndex = null, language = "ru", description = null, publisher = null, format = "DOCX",
                        uri = Uri.fromFile(file).toString(), isLinked = false, fileSize = file.length(), fileHash = null,
                        coverPath = null, status = "NEW", isManga = false, addedAt = 1, lastReadAt = null,
                        progress = 0f, readerSettingsJson = null,
                    ),
                )
            }
            compose.setContent {
                YomuTheme(forceDark = true, reduceMotionOverride = true) {
                    GoToPageDialog(
                        page = 1,
                        pages = 1,
                        approximate = false,
                        percent = 100,
                        onPage = {},
                        onPercent = {},
                        onDismiss = {},
                    )
                }
            }
            val vm = compose.runOnIdle { DocxLayoutViewModel(id, context, repo, koin.get(), koin.get()) }
            compose.waitUntil(timeoutMillis = 15_000) {
                compose.settlePlatform()
                vm.state.value is UiState.Data
            }
            // Wait for incognito flow initialization inside DocxLayoutViewModel.
            compose.runOnIdle { vm.onReady(5) }
            compose.runOnIdle { vm.onPage(3) }
            compose.runOnIdle { vm.onPause() }
            compose.waitUntil(timeoutMillis = 5_000) {
                val p = runBlocking { repo.getProgress(id)?.totalProgression }
                p != null && kotlin.math.abs(p - 0.5f) < 0.01f
            }
            val midBook = runBlocking { repo.getBook(id) }
            assertEquals(0.5f, midBook!!.progress, 0.01f)
            assertEquals(ReadingStatus.READING, midBook.status)

            compose.runOnIdle { vm.onPage(5) }
            compose.runOnIdle { vm.onPause() }
            compose.waitUntil(timeoutMillis = 5_000) {
                val b = runBlocking { repo.getBook(id) }
                b != null && b.progress >= 0.99f && b.status == ReadingStatus.FINISHED
            }

            compose.onNodeWithText("100%").assertIsDisplayed()
            compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/progress_docx_dialog.png", recordOpts)
        } finally {
            file.delete()
        }
    }
}
