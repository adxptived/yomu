package app.yomu

import android.app.Presentation
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.yomu.data.book.ArchivePageSource
import app.yomu.data.book.Containers
import app.yomu.data.book.DirContainer
import app.yomu.data.book.EpubBuilder
import app.yomu.data.book.EpubMeta
import app.yomu.data.book.EpubParser
import app.yomu.data.book.Fb2Converter
import app.yomu.data.book.PageSources
import app.yomu.data.book.PdfSource
import app.yomu.data.book.Xhtml
import app.yomu.data.download.ResumablePageFetcher
import app.yomu.domain.model.BookFormat
import app.yomu.domain.model.Locator
import app.yomu.domain.model.ScaleType
import app.yomu.domain.model.TextReaderSettings
import app.yomu.domain.catalog.ChapterDisplay
import app.yomu.domain.catalog.ChapterOrder
import app.yomu.domain.reader.ImageSize
import app.yomu.domain.reader.MangaFit
import app.yomu.domain.reader.MangaPage
import app.yomu.feature.reader.epub.EpubController
import app.yomu.feature.reader.epub.EpubTarget
import app.yomu.feature.reader.epub.EpubTextDocument
import app.yomu.feature.reader.epub.EpubWebView
import app.yomu.core.database.BookEntity
import app.yomu.core.database.CatalogItemEntity
import app.yomu.core.database.ChapterEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.data.catalog.CatalogRepository
import app.yomu.data.library.CoverStore
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.data.source.SourceManager
import app.yomu.core.datastore.AppSettings
import androidx.room.Room
import app.yomu.feature.reader.manga.SplitPageTransformation
import app.yomu.feature.reader.pdf.PdfController
import app.yomu.source.CatalogSource
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.Page
import app.yomu.source.SourceContent
import coil3.decode.DataSource
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.request.transformations
import coil3.size.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.ServerSocket
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.system.measureNanoTime
import kotlin.system.measureTimeMillis

/**
 * On-device verification & microbenchmark suite for the reader optimization pass on real hardware
 * (Xiaomi Mi 9T Pro / Snapdragon 855, real UFS storage, WebView, PDFium, Coil, BitmapRegionDecoder).
 */
@RunWith(AndroidJUnit4::class)
class ReaderOptimizationBenchDeviceTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun archiveFolderAndCacheOpenBenchmarks(): Unit = runBlocking {
        val root = File(context.cacheDir, "bench-archive-${System.nanoTime()}").apply { mkdirs() }
        try {
            // 1. Create a realistic 1200x1800 manga page JPEG (~120-200 KB).
            val pageBytes = createMangaJpegBytes(1200, 1800)

            // 2. Benchmark PageSources.cacheDirFor with 20 sibling chapter directories (800 files).
            val pagesRoot = File(context.cacheDir, "pages").apply { mkdirs() }
            val syntheticSiblings = (1..20).map { d ->
                File(pagesRoot, "bench_sib_${System.nanoTime()}_$d").apply {
                    mkdirs()
                    repeat(40) { f -> File(this, "%05d.jpg".format(Locale.ROOT, f)).writeBytes(ByteArray(256)) }
                }
            }
            try {
                val asyncOpenUs = measureNanoTime {
                    PageSources.cacheDirFor(context, "bench_target_${System.nanoTime()}")
                } / 1_000L
                val syncWalkMs = measureTimeMillis {
                    var total = 0L
                    syntheticSiblings.forEach { d -> total += d.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
                    assertTrue(total > 0)
                }
                Log.i(TAG, "CACHE_DIR: cacheDirFor(async)=${asyncOpenUs}us vs syncWalk800Files=${syncWalkMs}ms")
            } finally {
                syntheticSiblings.forEach { it.deleteRecursively() }
                pagesRoot.listFiles()?.filter { it.name.startsWith("bench_target_") }?.forEach { it.deleteRecursively() }
            }

            // 3. DirContainer zero-copy ArchivePageSource (16 pages).
            val mangaFolder = File(root, "folder").apply { mkdirs() }
            val folderCache = File(root, "folder-cache").apply { mkdirs() }
            repeat(16) { i -> File(mangaFolder, "%03d.jpg".format(Locale.ROOT, i)).writeBytes(pageBytes) }

            DirContainer(mangaFolder).use { container ->
                val entries = Containers.imageEntries(container)
                ArchivePageSource(container, entries, folderCache).use { source ->
                    val peek16Us = measureNanoTime {
                        for (i in 0 until 16) assertNotNull(source.peekFile(i))
                    } / 1_000L
                    val file16Us = measureNanoTime {
                        for (i in 0 until 16) assertTrue(source.file(i).length() == pageBytes.size.toLong())
                    } / 1_000L
                    assertEquals("Zero-copy folder must not copy into cacheDir", 0, folderCache.listFiles()?.size ?: 0)
                    source.invalidate(0)
                    assertTrue("invalidate() must preserve original folder file", File(mangaFolder, "000.jpg").exists())
                    Log.i(TAG, "FOLDER_ZERO_COPY: 16pages peek=${peek16Us}us file=${file16Us}us copiedFiles=0")
                }
            }

            // 4. ZipContainer CBZ extraction: sequential vs concurrent (4-way parallel) on 16 pages.
            val cbz = File(root, "chapter.cbz")
            ZipOutputStream(cbz.outputStream().buffered()).use { zip ->
                repeat(16) { i ->
                    zip.putNextEntry(ZipEntry("%03d.jpg".format(Locale.ROOT, i)))
                    zip.write(pageBytes)
                    zip.closeEntry()
                }
            }
            val seqCache = File(root, "cbz-seq").apply { mkdirs() }
            val parCache = File(root, "cbz-par").apply { mkdirs() }
            val seqMs = Containers.open(context, Uri.fromFile(cbz), BookFormat.CBZ).use { c ->
                ArchivePageSource(c, Containers.imageEntries(c), seqCache).use { s ->
                    measureTimeMillis {
                        for (i in 0 until 16) assertEquals(pageBytes.size.toLong(), s.file(i).length())
                    }
                }
            }
            val parMs = Containers.open(context, Uri.fromFile(cbz), BookFormat.CBZ).use { c ->
                ArchivePageSource(c, Containers.imageEntries(c), parCache).use { s ->
                    measureTimeMillis {
                        (0 until 16).map { i -> async(Dispatchers.IO) { s.file(i) } }.awaitAll()
                            .forEach { assertEquals(pageBytes.size.toLong(), it.length()) }
                    }
                }
            }
            Log.i(TAG, "CBZ_EXTRACT_16x${pageBytes.size / 1024}KB: sequential=${seqMs}ms parallel=${parMs}ms")
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun epubPrewarmResourceAndConverterBenchmarks(): Unit = runBlocking {
        val root = File(context.cacheDir, "bench-epub-${System.nanoTime()}").apply { mkdirs() }
        try {
            // 1. EpubBuilder DEFAULT_COMPRESSION vs BEST_SPEED on a 60-chapter EPUB.
            val sharedCss = buildString {
                repeat(150) { i -> append(".c$i { margin: 0.4em 0; line-height: 1.5; text-indent: 1.2em; }\n") }
            }
            val builder = EpubBuilder(EpubMeta(title = "60-Ch Per-Chapter Novel", authors = listOf("Bench"), language = "en")).apply {
                css = sharedCss
                repeat(60) { ch ->
                    val body = (1..35).joinToString("") { p ->
                        "<p class=\"c${p % 25}\">Chapter ${ch + 1} paragraph $p: Fast per-chapter prewarming and resource caching benchmark on real Android WebView hardware.</p>"
                    }
                    addChapter("Chapter ${ch + 1}", "<h1>Chapter ${ch + 1}</h1>$body", alreadyXhtml = true)
                }
            }
            val epubDefault = File(root, "default.epub")
            val epubFast = File(root, "fast.epub")
            val writeDefaultMs = measureTimeMillis { builder.writeTo(epubDefault, Deflater.DEFAULT_COMPRESSION) }
            val writeFastMs = measureTimeMillis { builder.writeTo(epubFast, Deflater.BEST_SPEED) }

            val parseMs = measureTimeMillis {
                repeat(5) {
                    Containers.open(context, Uri.fromFile(epubFast), BookFormat.EPUB).use { c ->
                        val pkg = EpubParser.parse(c, needCover = false)
                        assertEquals(60, pkg.spine.size)
                        assertEquals(60, pkg.toc.size)
                    }
                }
            }

            // 2. Real WebView benchmark in per-chapter mode (60 chapters > BookHtml.MAX_CHAPTERS=30):
            //    - Initial open with prewarmChapter(0) running before attach
            //    - Chapter 0 -> Chapter 1 turn (already prewarmed in background after onReady!)
            //    - Chapter 1 -> Chapter 25 cold jump (not prewarmed)
            val doc = EpubTextDocument.open(Containers.open(context, Uri.fromFile(epubFast), BookFormat.EPUB))
            try {
                // Verify CSS resource cache hit speed.
                val cssColdUs = measureNanoTime { assertNotNull(doc.resource("OEBPS/styles.css")) } / 1_000L
                val cssHitUs = measureNanoTime {
                    repeat(50) { assertNotNull(doc.openResource("OEBPS/styles.css")?.close()) }
                } / 50_000L

                withContext(Dispatchers.Main) {
                    val sink = ImageReader.newInstance(1080, 2340, PixelFormat.RGBA_8888, 2)
                    sink.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, Handler(Looper.getMainLooper()))
                    val display = context.getSystemService(DisplayManager::class.java).createVirtualDisplay(
                        "Yomu bench epub", 1080, 2340, 440, sink.surface,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
                    )
                    val window = Presentation(context, display.display)
                    val controller = EpubController(context, doc, File(root, "fonts").apply { mkdirs() }, wholeBookHtml = null)
                    // Start prewarming chapter 0 BEFORE WebView inflation, just like ReaderViewModel.openBook!
                    controller.prewarmChapter(0)
                    val view = EpubWebView(window.context)
                    try {
                        window.setContentView(view)
                        window.show()
                        val t0 = System.nanoTime()
                        controller.attach(view)
                        controller.open(0)
                        withTimeout(15_000) { while (controller.loading) delay(10) }
                        val openPrewarmedMs = (System.nanoTime() - t0) / 1_000_000L

                        // Allow onReady()'s background prewarmChapter(1) a brief moment to finish.
                        delay(80)
                        val t1 = System.nanoTime()
                        controller.open(1)
                        withTimeout(15_000) { while (controller.loading) delay(10) }
                        val prewarmedTurnMs = (System.nanoTime() - t1) / 1_000_000L

                        val t2 = System.nanoTime()
                        controller.open(25)
                        withTimeout(15_000) { while (controller.loading) delay(10) }
                        val coldJumpMs = (System.nanoTime() - t2) / 1_000_000L

                        Log.i(
                            TAG,
                            "EPUB_PER_CHAPTER(60ch): writeDefault=${writeDefaultMs}ms(${epubDefault.length() / 1024}KB) " +
                                "writeFast=${writeFastMs}ms(${epubFast.length() / 1024}KB) parse5x=${parseMs}ms " +
                                "cssCold=${cssColdUs}us cssCacheHit=${cssHitUs}us " +
                                "openPrewarmed=${openPrewarmedMs}ms turnPrewarmed=${prewarmedTurnMs}ms jumpCold=${coldJumpMs}ms",
                        )
                    } finally {
                        controller.detach(view)
                        controller.close()
                        window.dismiss()
                        display.release()
                        sink.close()
                    }
                }
            } finally {
                doc.close()
            }

            // 3. Large FB2 (300 chapters) + Xhtml.escape fast path.
            val fb2Bytes = buildString {
                append("""<?xml version="1.0" encoding="utf-8"?><FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0"><description><title-info><book-title>Large FB2</book-title><lang>ru</lang></title-info></description><body>""")
                repeat(300) { i ->
                    append("<section><title><p>Глава ${i + 1}</p></title>")
                    repeat(10) { p -> append("<p>Абзац $p главы ${i + 1}: <emphasis>проверка</emphasis> скорости <strong>конвертации</strong> FB2.</p>") }
                    append("</section>")
                }
                append("</body></FictionBook>")
            }.toByteArray()
            val fb2Ms = measureTimeMillis {
                val conv = Fb2Converter.convert(fb2Bytes, "large.fb2")
                assertEquals(300, conv.builder.chapters.size)
            }
            val cleanStr = "Clean paragraph text without HTML entities ".repeat(10)
            assertTrue(Xhtml.escape(cleanStr) === cleanStr)
            Log.i(TAG, "FB2_300CH: convert=${fb2Ms}ms size=${fb2Bytes.size / 1024}KB")
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun mangaCoilCacheHitAndWebtoonTileBenchmarks(): Unit = runBlocking {
        val root = File(context.cacheDir, "bench-manga-${System.nanoTime()}").apply { mkdirs() }
        try {
            // 1. Wide spread JPEG (2400x1600) -> verify split-page preloader & view share the exact Coil memory cache hit!
            val spreadFile = File(root, "spread.jpg").apply { writeBytes(createMangaJpegBytes(2400, 1600)) }
            val halfTarget = MangaFit.decodeSize(1200, 1600, 1080, 2340, ScaleType.FIT_SCREEN)!!
            val half = MangaPage(0, half = 0, split = true)
            val preloadReq = ImageRequest.Builder(context)
                .data(spreadFile)
                .diskCachePolicy(CachePolicy.DISABLED)
                .allowRgb565(true)
                .transformations(SplitPageTransformation(secondHalf = half.isSecondHalf))
                .size(Size(halfTarget.width * 2, halfTarget.height))
                .build()
            val coldSplitMs = measureTimeMillis {
                val res = context.imageLoader.execute(preloadReq) as SuccessResult
                assertEquals(DataSource.DISK, res.dataSource)
            }
            // Identical request from PageImage must hit Coil MEMORY_CACHE!
            val memHitUs = measureNanoTime {
                val res = context.imageLoader.execute(preloadReq) as SuccessResult
                assertEquals("Preloaded split page must hit Coil MEMORY_CACHE", DataSource.MEMORY_CACHE, res.dataSource)
            } / 1_000L

            // 2. Tall Webtoon strip (1000x12000) -> BitmapRegionDecoder tiled decode benchmark.
            val tallFile = File(root, "webtoon_tall.jpg").apply { writeBytes(createMangaJpegBytes(1000, 12000)) }
            val pageSize = ImageSize(1000, 12000)
            val ranges = MangaFit.tileRanges(pageSize.height, 4096)
            assertEquals(3, ranges.size)
            var tiles: List<Bitmap>? = null
            val tileDecodeMs = measureTimeMillis {
                val decoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    BitmapRegionDecoder.newInstance(tallFile.absolutePath)
                } else {
                    @Suppress("DEPRECATION")
                    BitmapRegionDecoder.newInstance(tallFile.absolutePath, false)
                }
                try {
                    val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
                    tiles = ranges.map { band ->
                        decoder.decodeRegion(Rect(0, band.first, pageSize.width, band.last + 1), opts)!!
                    }
                } finally {
                    decoder.recycle()
                }
            }
            val totalTileKB = tiles!!.sumOf { it.allocationByteCount } / 1024
            tiles!!.forEach { it.recycle() }

            Log.i(
                TAG,
                "MANGA_COIL+TILES: splitCold=${coldSplitMs}ms splitMemHit=${memHitUs}us " +
                    "webtoon1000x12000_3tiles=${tileDecodeMs}ms(${totalTileKB}KB RGB_565)",
            )
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun pdfPriorityReflowAndInvertBenchmarks(): Unit = runBlocking {
        val root = File(context.cacheDir, "bench-pdf-${System.nanoTime()}").apply { mkdirs() }
        val pdfFile = File(root, "bench.pdf")
        try {
            val pdfDoc = PdfDocument()
            val paint = Paint().apply { textSize = 13f; color = Color.BLACK }
            try {
                repeat(15) { i ->
                    val page = pdfDoc.startPage(PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
                    repeat(28) { line ->
                        page.canvas.drawText("Page ${i + 1} line ${line + 1}: On-device PDFium render, reflow & invert benchmark.", 36f, 44f + line * 26f, paint)
                    }
                    pdfDoc.finishPage(page)
                }
                pdfFile.outputStream().use { pdfDoc.writeTo(it) }
            } finally {
                pdfDoc.close()
            }

            PdfSource.open(context, Uri.fromFile(pdfFile)).use { pdf ->
                val controller = PdfController(pdf)
                val renderMs = measureTimeMillis {
                    val bmp = controller.bitmap(0, 1080, highPriority = true)
                    assertEquals(Bitmap.Config.RGB_565, bmp.config)
                }
                // Reflow optimization: lines(1) warms texts[1] so text(1) is a ~0ms cache hit!
                val linesMs = measureTimeMillis { assertTrue(pdf.lines(1).isNotEmpty()) }
                val textCachedUs = measureNanoTime { assertTrue(pdf.text(1).isNotBlank()) } / 1_000L

                // Batched 64-row invert() benchmark on 1080x1527 ARGB_8888 bitmap.
                val nightBmp = Bitmap.createBitmap(1080, 1527, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
                val invertMs = try {
                    measureTimeMillis { PdfSource.invert(nightBmp) }
                } finally {
                    nightBmp.recycle()
                }
                assertEquals(Color.rgb(18, 18, 18), Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(Color.WHITE)
                    PdfSource.invert(this)
                }.let { b -> b.getPixel(0, 0).also { b.recycle() } })

                Log.i(
                    TAG,
                    "PDF_OPT: render1080_RGB565=${renderMs}ms reflowLines=${linesMs}ms " +
                        "reflowTextCacheHit=${textCachedUs}us invert1080x1527_64rowBatch=${invertMs}ms",
                )
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun onlinePageFetcherBenchmarks(): Unit = runBlocking {
        val root = File(context.cacheDir, "bench-fetch-${System.nanoTime()}").apply { mkdirs() }
        val payload = createMangaJpegBytes(900, 1300)
        val server = ServerSocket(0)
        val thread = Thread {
            while (!server.isClosed) {
                val sock = runCatching { server.accept() }.getOrNull() ?: break
                try {
                    val reader = sock.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val header = "HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: ${payload.size}\r\nConnection: close\r\n\r\n"
                    sock.getOutputStream().apply {
                        write(header.toByteArray())
                        write(payload)
                        flush()
                    }
                } finally {
                    runCatching { sock.close() }
                }
            }
        }.apply { isDaemon = true; start() }

        try {
            val client = OkHttpClient()
            val fakeSource = object : CatalogSource {
                override val id = 1L
                override val name = "Bench"
                override val lang = "en"
                override val content = SourceContent.MANGA
                override val supportsLatest = false
                override suspend fun getPopular(page: Int) = ItemsPage(emptyList(), false)
                override suspend fun getLatest(page: Int) = ItemsPage(emptyList(), false)
                override suspend fun search(query: String, filters: FilterList, page: Int) = ItemsPage(emptyList(), false)
            }
            val url = "http://127.0.0.1:${server.localPort}/page.jpg"
            val totalMs = measureTimeMillis {
                repeat(20) { i ->
                    val out = File(root, "%05d.img".format(Locale.ROOT, i))
                    val ext = ResumablePageFetcher.fetch(context, client, fakeSource, Page(i, imageUrl = url), out, attempts = 1)
                    assertEquals("jpg", ext)
                    assertEquals(payload.size.toLong(), out.length())
                }
            }
            Log.i(TAG, "ONLINE_FETCHER: 20x${payload.size / 1024}KB=${totalMs}ms avg=${totalMs / 20}ms/page")
        } finally {
            runCatching { server.close() }
            thread.join(500)
            root.deleteRecursively()
        }
    }

    @Test
    fun epubFontAndModeSwitchBenchmarks(): Unit = runBlocking {
        val root = File(context.cacheDir, "bench-epub-mode-${System.nanoTime()}").apply { mkdirs() }
        try {
            val epub = File(root, "mode.epub")
            EpubBuilder(EpubMeta(title = "Mode Switch Bench", authors = listOf("Bench"), language = "en")).apply {
                repeat(4) { ch ->
                    val body = (1..60).joinToString("") { p ->
                        "<p>Chapter ${ch + 1} paragraph $p: Fast font switching and paged-to-scroll-to-vertical reflow benchmark verifying zero reload and accurate offset preservation.</p>"
                    }
                    addChapter("Chapter ${ch + 1}", "<h1>Chapter ${ch + 1}</h1>$body", alreadyXhtml = true)
                }
            }.writeTo(epub, Deflater.BEST_SPEED)

            val doc = EpubTextDocument.open(Containers.open(context, Uri.fromFile(epub), BookFormat.EPUB))
            try {
                withContext(Dispatchers.Main) {
                    val sink = ImageReader.newInstance(1080, 2340, PixelFormat.RGBA_8888, 2)
                    sink.setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, Handler(Looper.getMainLooper()))
                    val display = context.getSystemService(DisplayManager::class.java).createVirtualDisplay(
                        "Yomu bench mode", 1080, 2340, 440, sink.surface,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
                    )
                    val window = Presentation(context, display.display)
                    val controller = EpubController(context, doc, File(root, "fonts").apply { mkdirs() }, wholeBookHtml = null)
                    val view = EpubWebView(window.context)
                    try {
                        window.setContentView(view)
                        window.show()
                        controller.attach(view)
                        controller.open(0, EpubTarget.Progression(0.35f))
                        withTimeout(15_000) { while (controller.loading) delay(10) }
                        delay(80)
                        val startOffset = controller.progress.offset
                        assertTrue("Initial offset should be inside the chapter", startOffset > 200)

                        // 1. Rapid burst of 5 font family + size changes in place (must NOT trigger WebView reload).
                        val fonts = listOf("sans-serif", "georgia", "literata", "roboto", "serif")
                        val fontBurstMs = measureTimeMillis {
                            fonts.forEachIndexed { i, family ->
                                controller.updateSettings(
                                    controller.settings.copy(fontFamily = family, fontSizePercent = 100 + (i % 3) * 10),
                                )
                                assertTrue("Font switch must not reload WebView", !controller.loading)
                            }
                            delay(120)
                        }
                        val afterFontOffset = controller.progress.offset

                        // 2. Paged -> Scroll -> Vertical -> Paged in-place switches (zero WebView reloads!).
                        val pagedToScrollMs = measureTimeMillis {
                            controller.updateSettings(controller.settings.copy(paged = false))
                            assertTrue("Paged -> Scroll must reflow in place without WebView reload", !controller.loading)
                            delay(80)
                        }
                        val scrollToVerticalMs = measureTimeMillis {
                            controller.updateSettings(controller.settings.copy(paged = false, verticalText = true))
                            assertTrue("Scroll -> Vertical must reflow in place without WebView reload", !controller.loading)
                            delay(80)
                        }
                        val verticalToPagedMs = measureTimeMillis {
                            controller.updateSettings(controller.settings.copy(paged = true, verticalText = false))
                            assertTrue("Vertical -> Paged must reflow in place without WebView reload", !controller.loading)
                            delay(100)
                        }
                        val finalOffset = controller.progress.offset
                        val drift = kotlin.math.abs(finalOffset - startOffset)
                        Log.i(
                            TAG,
                            "EPUB_MODE_SWITCH: 5xFontBurst=${fontBurstMs}ms pagedToScroll=${pagedToScrollMs}ms " +
                                "scrollToVertical=${scrollToVerticalMs}ms verticalToPaged=${verticalToPagedMs}ms " +
                                "startOff=$startOffset afterFontOff=$afterFontOffset finalOff=$finalOffset drift=$drift",
                        )
                        assertTrue("Offset drift after font + mode switches should stay bounded ($drift)", drift < 600)
                    } finally {
                        controller.detach(view)
                        controller.close()
                        window.dismiss()
                        display.release()
                        sink.close()
                    }
                }
            } finally {
                doc.close()
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun detailScreenTransitionBenchmarks(): Unit = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, YomuDatabase::class.java).allowMainThreadQueries().build()
        try {
            val booksRepo = BookRepositoryImpl(context, db, CoverStore(context))
            val now = System.currentTimeMillis()
            val bookId = booksRepo.insert(
                BookEntity(
                    title = "Benchmark Novel",
                    sortTitle = "benchmark novel",
                    authorsText = "Author",
                    seriesName = null,
                    seriesId = null,
                    seriesIndex = null,
                    language = "en",
                    description = null,
                    publisher = null,
                    format = BookFormat.EPUB.name,
                    uri = "file:///tmp/bench.epub",
                    isLinked = false,
                    fileSize = 1024L,
                    fileHash = null,
                    coverPath = null,
                    status = "READING",
                    isManga = false,
                    addedAt = now,
                    lastReadAt = now,
                    progress = 0.42f,
                    readerSettingsJson = null,
                ),
                authors = listOf("Author"),
                tags = listOf("Fantasy"),
            )
            booksRepo.saveProgress(bookId, Locator(chapter = 3, progression = 0.42f, totalProgression = 0.42f, offset = 1234))

            val coldBookUs = measureNanoTime {
                assertNotNull(booksRepo.getBook(bookId))
                assertNotNull(booksRepo.getProgress(bookId))
            } / 1_000L
            val frame0BookUs = measureNanoTime {
                assertNotNull(booksRepo.peekBook(bookId))
                assertNotNull(booksRepo.peekProgress(bookId))
            } / 1_000L

            // Seed a catalog title with 500 chapters (200 read, chapter 201 in progress on page 7).
            val entryId = db.catalog().insert(
                CatalogItemEntity(
                    sourceId = 1L,
                    url = "/manga/bench",
                    title = "500-Chapter Manga",
                    author = "Mangaka",
                    artist = "Mangaka",
                    description = "Desc",
                    genres = "Action,Fantasy",
                    status = 1,
                    coverUrl = "https://example.com/c.jpg",
                    type = "MANGA",
                    favorite = true,
                    categoryId = null,
                    addedAt = now,
                    lastUpdateAt = now,
                    initialized = true,
                ),
            )
            val chapterEntities = (1..500).map { i ->
                ChapterEntity(
                    itemId = entryId,
                    url = "/ch/$i",
                    name = "Chapter $i",
                    number = i.toFloat(),
                    uploadDate = now - (500 - i) * 60_000L,
                    sourceOrder = 500 - i,
                    scanlator = if (i % 2 == 0) "Group A" else "Group B",
                    read = i <= 200,
                    bookmarked = false,
                    lastPageRead = if (i == 201) 7 else 0,
                    lastReadAt = if (i <= 201) now - (201 - i) * 1000L else null,
                    downloaded = false,
                    localPath = null,
                    fetchedAt = now,
                    isNew = false,
                )
            }
            db.catalog().insertChapters(chapterEntities)

            val settings = AppSettings(context)
            val sourceManager = org.koin.core.context.GlobalContext.get().get<SourceManager>()
            val catalogRepo = CatalogRepository(context, db, sourceManager, settings, { OkHttpClient() })
            val coldCatalogUs = measureNanoTime {
                assertNotNull(catalogRepo.entry(entryId))
                assertEquals(500, catalogRepo.chapters(entryId).size)
                catalogRepo.chapterDisplay(entryId)
            } / 1_000L
            val frame0CatalogUs = measureNanoTime {
                assertNotNull(catalogRepo.peekEntry(entryId))
                assertEquals(500, catalogRepo.peekChapters(entryId)?.size)
                assertNotNull(catalogRepo.peekChapterDisplay(entryId))
            } / 1_000L

            val cachedChapters = catalogRepo.peekChapters(entryId)!!
            val display = catalogRepo.peekChapterDisplay(entryId) ?: ChapterDisplay()
            var continueName: String? = null
            val computeContinueUs = measureNanoTime {
                val displayed = display.apply(cachedChapters)
                assertEquals(500, displayed.size)
                continueName = ChapterOrder.continueWith(ChapterOrder.reading(cachedChapters))?.name
            } / 1_000L
            assertEquals("Chapter 201", continueName)

            Log.i(
                TAG,
                "DETAIL_TRANSITION: bookCold=${coldBookUs}us bookFrame0=${frame0BookUs}us " +
                    "title500ChCold=${coldCatalogUs}us title500ChFrame0=${frame0CatalogUs}us " +
                    "continue500Ch=${computeContinueUs}us target=$continueName",
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun coverRgb565AndWebViewWarmupBenchmarks(): Unit = runBlocking {
        val root = File(context.cacheDir, "bench-cover-${System.nanoTime()}").apply { mkdirs() }
        try {
            val coverFile = File(root, "cover.jpg").apply { writeBytes(createMangaJpegBytes(600, 900)) }
            val loader = context.imageLoader

            val argbReq = ImageRequest.Builder(context)
                .data(coverFile)
                .size(Size(360, 540))
                .allowHardware(false)
                .allowRgb565(false)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.DISABLED)
                .build()
            val rgb565Req = ImageRequest.Builder(context)
                .data(coverFile)
                .size(Size(360, 540))
                .allowHardware(false)
                .allowRgb565(true)
                .memoryCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.DISABLED)
                .build()

            var argbBytes = 0L
            val argbUs = measureNanoTime {
                val res = loader.execute(argbReq) as SuccessResult
                argbBytes = res.image.size
            } / 1_000L

            var rgb565Bytes = 0L
            val rgb565Us = measureNanoTime {
                val res = loader.execute(rgb565Req) as SuccessResult
                rgb565Bytes = res.image.size
            } / 1_000L

            assertTrue("RGB_565 cover should use less RAM than ARGB_8888 ($rgb565Bytes vs $argbBytes)", rgb565Bytes < argbBytes)

            val colorPrewarmUs = measureNanoTime {
                app.yomu.core.ui.components.prewarmCoverColor(context, coverFile)
            } / 1_000L
            val colorCacheHitUs = measureNanoTime {
                app.yomu.core.ui.components.prewarmCoverColor(context, coverFile)
            } / 1_000L

            val webViewWarmUs = withContext(Dispatchers.Main) {
                measureNanoTime {
                    app.yomu.core.ui.components.WebViewWarmup.warmNow(context)
                } / 1_000L
            }
            assertTrue("WebViewWarmup should mark warmed=true on real device", app.yomu.core.ui.components.WebViewWarmup.warmed)

            Log.i(
                TAG,
                "COVER_RGB565+WARMUP: argb=${argbUs}us(${argbBytes / 1024}KB) rgb565=${rgb565Us}us(${rgb565Bytes / 1024}KB) " +
                    "colorCold=${colorPrewarmUs}us colorHit=${colorCacheHitUs}us webViewWarm=${webViewWarmUs}us",
            )
        } finally {
            root.deleteRecursively()
        }
    }

    private fun createMangaJpegBytes(w: Int, h: Int): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val p = Paint().apply { color = Color.DKGRAY; strokeWidth = 4f }
        for (y in 40 until h step 160) {
            c.drawRect(60f, y.toFloat(), (w - 60).toFloat(), (y + 100).toFloat(), p)
        }
        return ByteArrayOutputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
            bmp.recycle()
            out.toByteArray()
        }
    }

    private companion object {
        const val TAG = "YomuReaderBench"
    }
}
