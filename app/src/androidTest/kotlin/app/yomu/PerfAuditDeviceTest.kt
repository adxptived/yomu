package app.yomu

import android.app.Presentation
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.pdf.PdfDocument
import android.hardware.display.DisplayManager
import android.media.ExifInterface
import android.media.ImageReader
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.yomu.core.database.BookEntity
import app.yomu.core.database.IndexedTextEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.network.DataSaver
import app.yomu.core.network.DohProvider
import app.yomu.core.network.NetworkClients
import app.yomu.core.network.ResolvingDns
import app.yomu.core.network.TrafficMeter
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.book.ArchivePageSource
import app.yomu.data.book.Containers
import app.yomu.data.book.DocxConverter
import app.yomu.data.book.EpubBuilder
import app.yomu.data.book.EpubMeta
import app.yomu.data.book.EpubParser
import app.yomu.data.book.Fb2Converter
import app.yomu.data.book.PdfSource
import app.yomu.data.book.ResourceContainer
import app.yomu.data.book.TextDecoding
import app.yomu.data.book.TxtConverter
import app.yomu.data.book.pdf.ByteArrayPdfBytes
import app.yomu.data.book.pdf.MarkupKind
import app.yomu.data.book.pdf.PdfAnnotationWriter
import app.yomu.data.book.pdf.PdfFile
import app.yomu.data.book.pdf.PdfMarkup
import app.yomu.data.book.pdf.PdfName
import app.yomu.data.book.pdf.PdfNumber
import app.yomu.data.book.readImageSizeWithExif
import app.yomu.data.index.FulltextIndexRepository
import app.yomu.domain.model.BookFormat
import app.yomu.domain.model.PdfSettings
import app.yomu.domain.model.WordTapGesture
import app.yomu.domain.reader.ImageSize
import app.yomu.domain.reader.TtsRule
import app.yomu.domain.reader.TtsRules
import app.yomu.domain.translation.ShieldTerm
import app.yomu.domain.translation.TextShield
import app.yomu.feature.reader.epub.BookHtml
import app.yomu.feature.reader.epub.EpubController
import app.yomu.feature.reader.epub.EpubTextDocument
import app.yomu.feature.reader.epub.EpubWebView
import app.yomu.feature.reader.manga.CropBordersTransformation
import app.yomu.feature.reader.pdf.PdfController
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowRgb565
import coil3.size.Size
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.ServerSocket
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.system.measureNanoTime
import kotlin.system.measureTimeMillis

/**
 * On-device verification and microbenchmark suite for the Phases 0–7 network, traffic,
 * and multi-reader optimizations running on real Android hardware (WebView, Pdfium, Coil, SQLite, OkHttp).
 */
@RunWith(AndroidJUnit4::class)
class PerfAuditDeviceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun epubAndWebViewBenchmarks(): Unit = runBlocking {
        val dir = File(context.cacheDir, "perf-epub-${System.nanoTime()}").apply { mkdirs() }
        val epubFile = File(dir, "book.epub")
        try {
            // Build a 40-chapter EPUB with a shared 8 KB stylesheet + cover image + inline chapter images.
            val sharedCss = buildString {
                repeat(200) { i -> append(".cls$i { margin: 0.5em 0; text-indent: 1.2em; line-height: 1.5; }\n") }
            }
            val coverBmp = Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
            val coverBytes = ByteArrayOutputStream().apply {
                coverBmp.compress(Bitmap.CompressFormat.JPEG, 85, this)
                coverBmp.recycle()
            }.toByteArray()

            val builder = EpubBuilder(
                EpubMeta(
                    title = "Perf Audit Novel",
                    authors = listOf("Audit Author"),
                    language = "en",
                ),
            ).apply {
                css = sharedCss
                coverHref = addResource("cover.jpg", "image/jpeg", coverBytes)
                repeat(40) { ch ->
                    val paragraphs = (1..30).joinToString("") { p ->
                        "<p class=\"cls${p % 20}\">Chapter ${ch + 1} paragraph $p: The quick brown fox jumps over the lazy dog while reading fast on Android hardware.</p>"
                    }
                    addChapter(
                        title = "Chapter ${ch + 1}",
                        bodyHtml = "<h1>Chapter ${ch + 1}</h1>$paragraphs",
                        alreadyXhtml = true,
                    )
                }
            }
            val writeMs = measureTimeMillis { epubFile.outputStream().buffered().use { builder.write(it) } }

            // Verify ZipEntry.STORED for pre-compressed cover image.
            ZipFile(epubFile).use { zip ->
                val imgEntry = zip.entries().toList().first { it.name.endsWith(".jpg") }
                assertEquals(ZipEntry.STORED, imgEntry.method)
            }

            // Benchmark EpubParser needCover=true vs needCover=false.
            val parseWithCoverMs = measureTimeMillis {
                repeat(5) {
                    Containers.open(context, Uri.fromFile(epubFile), BookFormat.EPUB).use { c ->
                        val pkg = EpubParser.parse(c, needCover = true)
                        assertNotNull(pkg.coverPath)
                    }
                }
            }
            val parseNoCoverMs = measureTimeMillis {
                repeat(5) {
                    Containers.open(context, Uri.fromFile(epubFile), BookFormat.EPUB).use { c ->
                        val pkg = EpubParser.parse(c, needCover = false)
                        assertNull(pkg.coverPath)
                    }
                }
            }

            // Benchmark BookHtml v4 (shared stylesheet stays single <link>, not 40x inlined).
            val doc = EpubTextDocument.open(Containers.open(context, Uri.fromFile(epubFile), BookFormat.EPUB))
            try {
                val bookId = 900_000L + (System.nanoTime() and 0xFFFF)
                val sourceKey = BookHtml.sourceKey(context, Uri.fromFile(epubFile))
                val buildMs = measureTimeMillis {
                    val prepared = BookHtml.prepare(context, bookId, sourceKey, doc)
                    assertNotNull(prepared)
                    val html = prepared!!.readText()
                    assertTrue("Shared stylesheet should be linked once", html.contains("styles.css"))
                    // Shared CSS (8 KB) must not be duplicated 40x (~320 KB of inline style bloat).
                    assertTrue("BookHtml size should stay compact: ${html.length}", html.length < 320_000)
                }
                val cacheHitMs = measureTimeMillis {
                    val prepared = BookHtml.prepare(context, bookId, sourceKey, doc)
                    assertNotNull(prepared)
                }
                val preparedFile = BookHtml.prepare(context, bookId, sourceKey, doc)!!

                // Real WebView benchmark on VirtualDisplay: open latency + 2500 saved words + lazy bionic.
                withContext(Dispatchers.Main) {
                    val sink = ImageReader.newInstance(1080, 2376, PixelFormat.RGBA_8888, 2)
                    sink.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, Handler(Looper.getMainLooper()))
                    val display = context.getSystemService(DisplayManager::class.java).createVirtualDisplay(
                        "Yomu perf epub", 1080, 2376, 420, sink.surface,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
                    )
                    val window = Presentation(context, display.display)
                    val view = EpubWebView(window.context)
                    val controller = EpubController(context, doc, File(dir, "fonts").apply { mkdirs() }, wholeBookHtml = preparedFile)
                    try {
                        window.setContentView(view)
                        window.show()
                        val openStart = System.nanoTime()
                        controller.attach(view)
                        controller.open(0)
                        withTimeout(15_000) {
                            while (controller.loading || controller.progress.total == 0) delay(15)
                        }
                        val firstPaintMs = (System.nanoTime() - openStart) / 1_000_000L

                        // Apply 2500 saved words (tests O(1) Set matcher in reader.js).
                        val savedWords = (1..2500).map { "word$it" } + listOf("quick", "brown", "android", "hardware")
                        val savedWordsMs = measureTimeMillis {
                            controller.setSavedWords(savedWords)
                            delay(280) // allow 220ms scroll-settle debounce + JS pass
                        }

                        // Toggle bionic reading (lazy visible chapters only).
                        val bionicMs = measureTimeMillis {
                            controller.updateSettings(controller.settings.copy(bionicReading = true))
                            delay(150)
                        }

                        // Toggle wordTap via fast setOption() path without layout reset.
                        val optionMs = measureTimeMillis {
                            controller.updateWordTap(WordTapGesture.SINGLE_TAP)
                            delay(80)
                        }
                        assertTrue("Progress total pages should be positive", controller.progress.total > 0)

                        Log.i(
                            TAG,
                            "EPUB+WebView: write=${writeMs}ms parse5x(cover)=${parseWithCoverMs}ms parse5x(noCover)=${parseNoCoverMs}ms " +
                                "bookHtmlBuild=${buildMs}ms bookHtmlCache=${cacheHitMs}ms webViewFirstPaint=${firstPaintMs}ms " +
                                "savedWords2500=${savedWordsMs}ms bionicToggle=${bionicMs}ms setOption=${optionMs}ms pages=${controller.progress.total}",
                        )
                    } finally {
                        controller.detach(view)
                        window.dismiss()
                        display.release()
                        sink.close()
                    }
                }
            } finally {
                doc.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun pdfReaderAndAnnotationsBenchmarks(): Unit = runBlocking {
        val dir = File(context.cacheDir, "perf-pdf-${System.nanoTime()}").apply { mkdirs() }
        val pdfFile = File(dir, "sample.pdf")
        try {
            val pdfDoc = PdfDocument()
            val paint = Paint().apply { textSize = 14f; color = Color.BLACK }
            try {
                repeat(25) { i ->
                    val page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
                    repeat(20) { line ->
                        page.canvas.drawText("Page ${i + 1} line ${line + 1}: Performance audit benchmark text for Pdfium rectsBatch.", 36f, 48f + line * 32f, paint)
                    }
                    pdfDoc.finishPage(page)
                }
                pdfFile.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }

            val rawBytes = pdfFile.readBytes()

            // 1. PdfAnnotationWriter.read() fast-path on unmodified PDF vs full PdfFile.load().
            val fastReadUs = measureNanoTime {
                repeat(20) { assertTrue(PdfAnnotationWriter.read(ByteArrayPdfBytes(rawBytes)).isEmpty()) }
            } / 20_000L
            val fullLoadUs = measureNanoTime {
                repeat(20) { PdfFile(ByteArrayPdfBytes(rawBytes)).load().pages() }
            } / 20_000L

            // 2. Arabic locale XRef integrity check on device.
            val prevLocale = Locale.getDefault()
            try {
                Locale.setDefault(Locale("ar", "EG"))
                val markup = PdfMarkup(
                    id = PdfAnnotationWriter.ID_PREFIX + "dev-1",
                    page = 0,
                    kind = MarkupKind.HIGHLIGHT,
                    rects = listOf(floatArrayOf(36f, 780f, 300f, 800f)),
                    rgb = 0xFFE066,
                    opacity = 0.5f,
                    contents = "Device Arabic locale test",
                    created = 1_700_000_000_000,
                    modified = 1_700_000_000_000,
                    extra = mapOf("Start" to PdfNumber.of(0), "End" to PdfNumber.of(10), "Style" to PdfName("HIGHLIGHT")),
                )
                val inc = PdfAnnotationWriter.increment(ByteArrayPdfBytes(rawBytes), listOf(markup))
                assertNotNull(inc)
                val found = PdfAnnotationWriter.read(ByteArrayPdfBytes(rawBytes + inc!!))
                assertEquals(listOf(markup.id), found.map { it.id })
            } finally {
                Locale.setDefault(prevLocale)
            }

            // 3. PdfSource render RGB_565 + GPU night mode cache reuse + rectsBatch speedup.
            val pdf = PdfSource.open(context, Uri.fromFile(pdfFile))
            try {
                val controller = PdfController(pdf)
                val coldRenderMs = measureTimeMillis {
                    val bmp = controller.bitmap(0, 1080)
                    assertEquals(Bitmap.Config.RGB_565, bmp.config)
                }
                // Switch night mode ON: GPU ColorMatrix means peekBitmap() stays a 0ms cache hit!
                controller.settings = PdfSettings(night = true)
                val nightHitUs = measureNanoTime {
                    val peeked = controller.peekBitmap(0, 1080)
                    assertNotNull("GPU night mode must reuse cached RGB_565 bitmap without re-render", peeked)
                } / 1_000L

                val text = pdf.text(0)
                assertTrue(text.length > 200)
                val ranges = (0 until 20).map { i -> (i * 10) to 8 }
                val separateMs = measureTimeMillis {
                    repeat(5) { ranges.forEach { (s, len) -> pdf.rects(0, s, len) } }
                }
                val batchedMs = measureTimeMillis {
                    repeat(5) {
                        val res = pdf.rectsBatch(0, ranges)
                        assertEquals(20, res.size)
                    }
                }

                Log.i(
                    TAG,
                    "PDF: coldRender1080_RGB565=${coldRenderMs}ms nightSwitchPeek=${nightHitUs}us " +
                        "rects20x5_separate=${separateMs}ms rects20x5_batched=${batchedMs}ms " +
                        "annotFastRead=${fastReadUs}us fullPdfLoad=${fullLoadUs}us",
                )
            } finally {
                pdf.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun mangaArchiveExifAndCoilBenchmarks(): Unit = runBlocking {
        val dir = File(context.cacheDir, "perf-manga-${System.nanoTime()}").apply { mkdirs() }
        val cbz = File(dir, "pages.cbz")
        val cache = File(dir, "page-cache").apply { mkdirs() }
        try {
            // Create a 1200x1800 JPEG with white borders and EXIF ROTATE_90.
            val rawJpg = File(dir, "sample.jpg")
            val bmp = Bitmap.createBitmap(1200, 1800, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            val dark = Paint().apply { color = Color.rgb(30, 30, 30) }
            canvas.drawRect(120f, 180f, 1080f, 1620f, dark)
            // Stray corner mark in 1 corner to verify 4-corner median crop still trims borders.
            canvas.drawRect(0f, 0f, 2f, 2f, dark)
            rawJpg.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }

            val exif = ExifInterface(rawJpg.path)
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            exif.saveAttributes()

            val exifSize = readImageSizeWithExif(rawJpg)
            assertEquals(ImageSize(1800, 1200), exifSize)

            // CropBordersTransformation benchmark on 1200x1800 bitmap.
            val cropTransform = CropBordersTransformation()
            var cropped: Bitmap
            val cropMs = measureTimeMillis {
                cropped = cropTransform.transform(bmp, Size.ORIGINAL)
            }
            assertTrue("Expected borders trimmed: ${cropped.width}x${cropped.height}", cropped.width < 1100 && cropped.height < 1700)
            if (cropped !== bmp) cropped.recycle()
            bmp.recycle()

            // Package 10 pages into CBZ.
            val jpgBytes = rawJpg.readBytes()
            ZipOutputStream(cbz.outputStream().buffered()).use { zip ->
                repeat(10) { i ->
                    zip.putNextEntry(ZipEntry("%03d.jpg".format(Locale.ROOT, i)))
                    zip.write(jpgBytes)
                    zip.closeEntry()
                }
            }

            // Benchmark ArchivePageSource cold unpack vs frame-0 peekFile().
            val container = Containers.open(context, Uri.fromFile(cbz), BookFormat.CBZ)
            val source = ArchivePageSource(container, container.entries.sorted(), cache)
            try {
                assertNull(source.peekFile(0))
                val coldUnpackMs = measureTimeMillis { source.file(0) }
                val peekUs = measureNanoTime {
                    repeat(100) { assertNotNull(source.peekFile(0)) }
                } / 100_000L

                // Coil decode with RGB_565 + diskCachePolicy(DISABLED).
                val pageFile = source.peekFile(0)!!
                val req = ImageRequest.Builder(context)
                    .data(pageFile)
                    .diskCachePolicy(CachePolicy.DISABLED)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .allowRgb565(true)
                    .size(Size(1080, 1620))
                    .build()
                var decodedCfg: Bitmap.Config? = null
                var decodedBytes = 0
                val coilDecodeMs = measureTimeMillis {
                    val result = context.imageLoader.execute(req) as SuccessResult
                    val b = result.image.toBitmap()
                    decodedCfg = b.config
                    decodedBytes = b.allocationByteCount
                }
                assertTrue(
                    "Expected HARDWARE or RGB_565 bitmap config, got $decodedCfg",
                    decodedCfg == Bitmap.Config.RGB_565 || decodedCfg == Bitmap.Config.HARDWARE,
                )

                Log.i(
                    TAG,
                    "MANGA: coldUnpack=${coldUnpackMs}ms peekFile=${peekUs}us crop1200x1800=${cropMs}ms " +
                        "coilDecode=${coilDecodeMs}ms(${decodedCfg}) bitmapKB=${decodedBytes / 1024} exifRotated=${exifSize}",
                )
            } finally {
                source.close()
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun convertersAndFulltextSqlBenchmarks(): Unit = runBlocking {
        // 1. Converters: DOCX (w:sdt + w:ins + 500 paragraphs), FB2, TXT (Shift_JIS + large chapter splitting).
        val docxXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
            append("""<w:sdt><w:sdtContent><w:p><w:r><w:t>SDT Header</w:t></w:r></w:p></w:sdtContent></w:sdt>""")
            repeat(500) { i ->
                append("""<w:p><w:r><w:t>Paragraph $i </w:t></w:r><w:ins><w:r><w:t>tracked</w:t></w:r></w:ins></w:p>""")
            }
            append("</w:body></w:document>")
        }.toByteArray()
        val docxMs = measureTimeMillis {
            val conv = DocxConverter.convert(
                object : ResourceContainer {
                    override val entries = listOf("word/document.xml")
                    override val entrySet = setOf("word/document.xml")
                    override fun open(path: String) = if (path == "word/document.xml") ByteArrayInputStream(docxXml) else null
                    override fun close() = Unit
                },
                "bench.docx",
            )
            assertTrue(conv.builder.chapters.single().xhtml.contains("SDT Header"))
            assertTrue(conv.builder.chapters.single().xhtml.contains("tracked"))
        }

        val fb2 = buildString {
            append("""<?xml version="1.0" encoding="utf-8"?><FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0"><description><title-info><book-title>FB2 Bench</book-title><lang>ru</lang></title-info></description><body>""")
            repeat(200) { i ->
                append("<section><title><p>Глава $i</p></title><p>Текст главы $i для замера скорости парсинга FB2 на телефоне.</p></section>")
            }
            append("</body></FictionBook>")
        }.toByteArray()
        val fb2Ms = measureTimeMillis {
            val conv = Fb2Converter.convert(fb2, "bench.fb2")
            assertEquals(200, conv.builder.chapters.size)
        }

        val shiftJisSample = "吾輩は猫である。名前はまだ無い。".repeat(200)
        val shiftJisBytes = shiftJisSample.toByteArray(charset("Shift_JIS"))
        val sjisMs = measureTimeMillis {
            assertEquals(shiftJisSample, TextDecoding.decode(shiftJisBytes))
        }

        val hugeTxt = ("Chapter 1\n\n" + "A fairly long paragraph of prose text for chapter splitting test.\n\n".repeat(1500)).toByteArray()
        val txtMs = measureTimeMillis {
            val conv = TxtConverter.convert(hugeTxt, "huge.txt")
            assertTrue("Oversized TXT chapter should be split", conv.builder.chapters.size > 1)
        }

        // 2. Real SQLite Fulltext externalStats() aggregate vs SELECT * on 3000 rows.
        val dbName = "perf-fts-${System.nanoTime()}"
        val db = Room.databaseBuilder(context, YomuDatabase::class.java, dbName).build()
        try {
            val bookId = db.books().insert(
                BookEntity(
                    title = "FTS Bench", sortTitle = "fts bench", authorsText = "", seriesName = null,
                    seriesId = null, seriesIndex = null, language = "en", description = null, publisher = null,
                    format = "EPUB", uri = "file:///fts", isLinked = false, fileSize = 100, fileHash = null,
                    coverPath = null, status = "READING", isManga = false, addedAt = 1, lastReadAt = null,
                    progress = 0f, readerSettingsJson = null,
                ),
            )
            val payload = "Lorem ipsum dolor sit amet consectetur adipiscing elit. ".repeat(20)
            val rows = (1..3000).map { i ->
                val isOcr = i % 5 == 0
                IndexedTextEntity(
                    key = "${if (isOcr) "O:" else "T:"}$bookId:ch-$i",
                    bookId = bookId,
                    sectionId = "ch-$i",
                    text = payload,
                    source = if (isOcr) "OCR" else "TEXT",
                    updatedAt = 1L,
                )
            }
            db.indexedText().upsertAll(rows)

            val selectAllMs = measureTimeMillis {
                repeat(5) {
                    val all = db.indexedText().all()
                    assertEquals(3000, all.size)
                }
            }
            val sqlAggregateMs = measureTimeMillis {
                repeat(5) {
                    val stats = db.indexedText().externalStats()
                    assertEquals(3000, stats.sections)
                    assertEquals(600, stats.ocrSections)
                }
            }
            val repo = FulltextIndexRepository(db)
            val estimateMs = measureTimeMillis {
                val est = repo.estimate()
                assertEquals(3000, est.sections)
                assertEquals(600, est.ocrSections)
            }

            Log.i(
                TAG,
                "CONVERTERS+SQL: docx500=${docxMs}ms fb2_200=${fb2Ms}ms sjis=${sjisMs}ms txtSplit=${txtMs}ms " +
                    "fts5xSelectAll=${selectAllMs}ms fts5xSqlAggregate=${sqlAggregateMs}ms estimate=${estimateMs}ms",
            )
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun networkTrafficDnsShieldAndTtsBenchmarks(): Unit = runBlocking {
        // 1. Local HTTP server for real OkHttp + TrafficMeter + HTTP cache verification.
        val bodyPayload = "A".repeat(32_768).toByteArray()
        var serverHits = 0
        val server = ServerSocket(0)
        val serverThread = Thread {
            while (!server.isClosed) {
                val sock = runCatching { server.accept() }.getOrNull() ?: break
                try {
                    serverHits++
                    val reader = sock.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val header = "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nCache-Control: public, max-age=3600\r\nContent-Length: ${bodyPayload.size}\r\nConnection: close\r\n\r\n"
                    sock.getOutputStream().apply {
                        write(header.toByteArray())
                        write(bodyPayload)
                        flush()
                    }
                } finally {
                    runCatching { sock.close() }
                }
            }
        }.apply { isDaemon = true; start() }

        try {
            val clients = NetworkClients(context)
            val url = "http://127.0.0.1:${server.localPort}/perf-cache-${System.nanoTime()}"
            val before = TrafficMeter.snapshot().total
            val firstMs = measureTimeMillis {
                clients.client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    assertEquals(200, r.code)
                    assertEquals(bodyPayload.size, r.body.bytes().size)
                }
            }
            val afterFirst = TrafficMeter.snapshot().total
            val cachedMs = measureTimeMillis {
                clients.client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    assertEquals(200, r.code)
                    assertEquals(bodyPayload.size, r.body.bytes().size)
                }
            }
            val afterSecond = TrafficMeter.snapshot().total
            assertEquals("Second cached request should not hit network server", 1, serverHits)
            assertTrue("First request must count >= 32KB wire traffic", afterFirst - before >= bodyPayload.size)
            assertEquals("Cache hit must consume 0 wire bytes", afterFirst, afterSecond)

            // 2. ResolvingDns: verify public vs private filtering & cache clear.
            val dns = ResolvingDns({ DohProvider.CLOUDFLARE }, { clients.client })
            assertTrue(dns.isPublicName("mangadex.org"))
            assertFalse(dns.isPublicName("nas.local"))
            assertFalse(dns.isPublicName("box.ts.net"))
            dns.clearCache()

            // 3. DataSaver system & app flag responsiveness.
            val prevEnabled = DataSaver.enabled
            val prevMetered = TrafficMeter.isMetered
            try {
                TrafficMeter.isMetered = { true }
                DataSaver.enabled = true
                assertTrue(DataSaver.active)
                DataSaver.enabled = false
                assertFalse(DataSaver.active)
            } finally {
                DataSaver.enabled = prevEnabled
                TrafficMeter.isMetered = prevMetered
            }

            // 4. TextShield combined alternation regex on 1000 glossary terms over 20 KB text.
            val terms = (1..1000).map { ShieldTerm("TermNumber$it", "Translated$it") }
            val shield = TextShield(terms)
            val sampleText = (1..200).joinToString(" ") { "Hero met TermNumber${it * 3} and TermNumber${it * 5} in the ancient citadel." }
            val shieldMs = measureTimeMillis {
                repeat(10) {
                    val p = shield.protect(sampleText)
                    val restored = shield.restore(p.maskedText, p)
                    assertTrue(restored.contains("Translated3"))
                }
            }

            // 5. TtsRules ReDoS budget on real ARM64 CPU.
            val redosInput = "a".repeat(32) + "c"
            val redosMs = measureTimeMillis {
                val out = TtsRules.apply(redosInput, listOf(TtsRule("/(a+)+b/", "x")))
                assertEquals(redosInput, out.text)
            }
            assertTrue("ReDoS budget must stay bounded (<1000ms), was ${redosMs}ms", redosMs < 1_000L)

            Log.i(
                TAG,
                "NETWORK+SERVICES: http32KB_miss=${firstMs}ms(+${afterFirst - before}B) http32KB_cache=${cachedMs}ms(+0B) " +
                    "textShield1000x10=${shieldMs}ms ttsRedosBudget=${redosMs}ms",
            )
        } finally {
            runCatching { server.close() }
            serverThread.join(500)
        }
    }

    private companion object {
        const val TAG = "YomuPerfBench"
    }
}
