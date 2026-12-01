package app.yomu

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.yomu.core.common.UiState
import app.yomu.core.database.BookEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.feature.reader.DocxLayoutViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DocxLayoutCacheTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun tearDown() { stopKoin() }

    @Test fun failedRebuildKeepsTheCompletedLayoutAndCleansStaging() {
        val context: Context = RuntimeEnvironment.getApplication()
        val koin = GlobalContext.get()
        val file = File.createTempFile("layout-cache-", ".docx", context.cacheDir)
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("word/document.xml"))
                zip.write("<w:document><w:body><w:p><w:r><w:t>Report</w:t></w:r></w:p></w:body></w:document>".toByteArray())
                zip.closeEntry()
            }
            val id = runBlocking {
                koin.get<YomuDatabase>().books().insert(
                    BookEntity(
                        title = "Report", sortTitle = "report", authorsText = "", seriesName = null, seriesId = null,
                        seriesIndex = null, language = "en", description = null, publisher = null, format = "DOCX",
                        uri = Uri.fromFile(file).toString(), isLinked = false, fileSize = file.length(), fileHash = null,
                        coverPath = null, status = "NEW", isManga = false, addedAt = 1, lastReadAt = null,
                        progress = 0f, readerSettingsJson = null,
                    ),
                )
            }
            compose.setContent { Box(Modifier) }
            val vm = compose.runOnIdle { DocxLayoutViewModel(id, context, koin.get(), koin.get(), koin.get()) }
            compose.waitUntil(timeoutMillis = 15_000) {
                compose.settlePlatform()
                vm.state.value is UiState.Data
            }
            val cache = (vm.state.value as UiState.Data<File>).value
            val index = File(cache, "index.html")
            val original = index.readText()

            file.writeText("invalid DOCX")
            compose.runOnIdle { vm.load() }
            compose.waitUntil(timeoutMillis = 15_000) {
                compose.settlePlatform()
                vm.state.value is UiState.Error
            }

            assertEquals(original, index.readText())
            assertTrue(cache.parentFile!!.listFiles().orEmpty().none { it.name.startsWith(".pending-") })
        } finally {
            file.delete()
        }
    }
}
