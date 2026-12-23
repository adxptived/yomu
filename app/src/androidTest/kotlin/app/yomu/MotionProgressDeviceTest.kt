package app.yomu

import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import app.yomu.core.database.BookEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import android.app.Presentation
import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import app.yomu.core.common.UiState
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.repository.AnnotationRepositoryImpl
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.feature.reader.ReaderArgs
import app.yomu.feature.reader.ReaderContent
import app.yomu.feature.reader.ReaderViewModel
import app.yomu.feature.reader.epub.EpubWebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.koin.core.context.GlobalContext


class MotionProgressDeviceTest {
    @Test fun openingControlsDoesNotChangeTheEpubAnchor() = checkBook("EPUB")
    @Test fun openingControlsDoesNotChangeTheDocxAnchor() = checkBook("DOCX")
    @Test fun openingControlsDoesNotChangeThePdfPage() = checkBook("PDF")
    @Test fun openingControlsDoesNotChangeTheMangaPage() = checkBook("CBZ")

    private fun checkBook(format: String) = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "motion-${System.nanoTime()}"
        val file = File(context.cacheDir, "$name.${format.lowercase()}")
        val prefs = File(context.cacheDir, "$name.preferences_pb")
        val scope = CoroutineScope(Dispatchers.IO)
        val settings = AppSettings(PreferenceDataStoreFactory.create(scope = scope) { prefs })
        val db = Room.databaseBuilder(context, YomuDatabase::class.java, name).build()
        try {
            val koin = GlobalContext.get()
            val repo = CatalogRepository(context, db, koin.get(), settings, { error("offline") })
            when (format) {
                "PDF" -> {
                    val pdf = PdfDocument()
                    try {
                        repeat(9) { i ->
                            val page = pdf.startPage(PdfDocument.PageInfo.Builder(320, 480, i + 1).create())
                            page.canvas.drawText("Page $i", 40f, 40f, android.graphics.Paint())
                            pdf.finishPage(page)
                        }
                        file.outputStream().use { pdf.writeTo(it) }
                    } finally {
                        pdf.close()
                    }
                }
                "CBZ" -> ZipOutputStream(file.outputStream()).use { zip ->
                    val page = Bitmap.createBitmap(320, 480, Bitmap.Config.ARGB_8888)
                    repeat(9) { i ->
                        page.eraseColor(android.graphics.Color.rgb(20 * i, 40, 90))
                        zip.putNextEntry(ZipEntry("$i.png"))
                        check(page.compress(Bitmap.CompressFormat.PNG, 100, zip))
                        zip.closeEntry()
                    }
                    page.recycle()
                }
                "DOCX" -> ZipOutputStream(file.outputStream()).use { zip ->
                    fun part(path: String, content: String) {
                        zip.putNextEntry(ZipEntry(path))
                        zip.write(content.toByteArray())
                        zip.closeEntry()
                    }
                    part("[Content_Types].xml", """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""")
                    part("_rels/.rels", """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
                    val body = (1..600).joinToString("") { "<w:p><w:r><w:t>Paragraph $it. A unique sentence for testing the reader anchor and progress.</w:t></w:r></w:p>" }
                    part("word/document.xml", """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$body</w:body></w:document>""")
                }
                else -> fixture(file)
            }
            val id = db.books().insert(
                BookEntity(
                    title = name, sortTitle = name, authorsText = "", seriesName = null, seriesId = null,
                    seriesIndex = null, language = "en", description = null, publisher = null, format = format,
                    uri = file.toURI().toString(), isLinked = false, fileSize = file.length(), fileHash = null,
                    coverPath = null, status = "READING", isManga = format == "CBZ", addedAt = 1, lastReadAt = null,
                    progress = 0f, readerSettingsJson = null,
                ),
            )
            val books = BookRepositoryImpl(context, db, koin.get())
            val first = render(context, books, db, repo, settings, id, advance = true)
            withTimeout(5_000) { while (books.getProgress(id)?.let { it.chapter == first.first && it.offset == first.second } != true) delay(25) }
            val saved = books.getProgress(id)!!
            Log.i("MotionEpub", "$format stored=$saved library=${books.getBook(id)?.progress}")
            val restored = render(context, books, db, repo, settings, id, advance = false)
            assertEquals(first, restored)
            assertEquals(saved.totalProgression, books.getBook(id)!!.progress, .0001f)
        } finally {
            scope.cancel()
            db.close()
            context.deleteDatabase(name)
            file.delete()
            prefs.delete()
        }
        Unit
    }

    private fun fixture(file: File) = ZipOutputStream(file.outputStream()).use { zip ->
        fun entry(path: String, body: String) {
            zip.putNextEntry(ZipEntry(path))
            zip.write(body.toByteArray())
            zip.closeEntry()
        }
        entry("mimetype", "application/epub+zip")
        entry("META-INF/container.xml", """<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""")
        entry("book.opf", """<package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">
            <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>Motion</dc:title><dc:identifier id="uid">motion</dc:identifier><dc:language>en</dc:language></metadata>
            <manifest><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/><item id="b" href="b.xhtml" media-type="application/xhtml+xml"/></manifest>
            <spine><itemref idref="a"/><itemref idref="b"/></spine></package>""")
        for (id in listOf("a", "b")) {
            val paragraphs = (1..600).joinToString("") { "<p>Line $id-$it with a stable reading anchor for testing.</p>" }
            entry("$id.xhtml", """<html xmlns="http://www.w3.org/1999/xhtml"><head><title>$id</title></head><body><h1>$id</h1>$paragraphs</body></html>""")
        }
    }

    private suspend fun render(
        context: Context, books: BookRepositoryImpl, db: YomuDatabase, repo: CatalogRepository,
        settings: AppSettings, id: Long, advance: Boolean,
    ) = withContext(Dispatchers.Main) {
        val koin = GlobalContext.get()
        val sink = ImageReader.newInstance(1080, 2000, PixelFormat.RGBA_8888, 2)
        sink.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, Handler(Looper.getMainLooper()))
        val display = context.getSystemService(DisplayManager::class.java).createVirtualDisplay(
            "Yomu test chapter", 1080, 2000, 420, sink.surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
        )
        try {
            withTimeout(30_000) {
                val store = ViewModelStore()
                val window = Presentation(context, display.display)
                val vm = ViewModelProvider(store, object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T = ReaderViewModel(
                        ReaderArgs(bookId = id), context, books,
                        AnnotationRepositoryImpl(db), koin.get(), koin.get(), settings, repo,
                        koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), SavedStateHandle(),
                    ) as T
                })[ReaderViewModel::class.java]
                try {
                    val state = vm.content.first { it !is UiState.Loading }
                    if (state is UiState.Error) throw state.error
                    val content = (state as UiState.Data).value
                    if (content !is ReaderContent.Text) {
                        // Deliver the same page event as the native reader without touching a user book.
                        if (advance) {
                            when (content) {
                                is ReaderContent.Pdf -> content.controller.page = 4
                                is ReaderContent.Manga -> {
                                    content.controller.page = 4
                                    content.controller.visibleRange = 4..4
                                }
                                else -> error("Unknown page controller")
                            }
                            vm.onPageChanged(4)
                        }
                        val before = vm.position.value
                        assertEquals(4, before.page)
                        assertEquals(9, before.pages)
                        repeat(4) { vm.onMenu(); delay(350) }
                        assertEquals(before, vm.position.value)
                        vm.onPause()
                        delay(400)
                        return@withTimeout before.chapter to null
                    }
                    val controller = content.controller
                    val view = EpubWebView(window.context)
                    window.setContentView(view)
                    window.show()
                    try {
                        controller.attach(view)
                        vm.onWebViewAttached(controller)
                        vm.textReady.first { it }
                        while (controller.progress.total == 0) delay(20)
                        val start = controller.progress.offset
                        if (advance) {
                            controller.goToPage(8)
                            while (controller.progress.offset <= start) delay(20)
                        }

                        delay(600)
                        fun sample(stage: String): Pair<Int, Int> {
                            val position = vm.position.value
                            val offset = controller.progress.offset
                            Log.i("MotionEpub", "$stage chapter=${position.chapter} offset=$offset seek=${position.seekFraction} total=${position.total}")
                            return position.chapter to offset
                        }
                        val before = sample("before")
                        repeat(4) { vm.onMenu(); delay(350) }
                        assertEquals(before, sample("after"))
                        vm.onPause()
                        delay(350)
                        before
                    } finally { controller.detach(view) }
                } finally {
                    window.dismiss()
                    store.clear()
                }
            }
        } finally {
            display.release()
            sink.close()
        }
    }
}
