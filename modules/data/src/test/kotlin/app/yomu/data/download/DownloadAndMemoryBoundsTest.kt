package app.yomu.data.download

import app.yomu.core.common.AppError
import app.yomu.data.audio.AudioTags
import app.yomu.data.catalog.NotAnImageException
import app.yomu.data.importing.collectBounded
import app.yomu.source.CatalogSource
import app.yomu.source.FilterList
import app.yomu.source.ItemsPage
import app.yomu.source.Page
import app.yomu.source.SourceContent
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Fast, deterministic tests closing the high-risk network retry, OOM decompression-bomb, and
 * malformed binary header crash gaps in downloads, imports, and audio tag parsing.
 */
class DownloadAndMemoryBoundsTest {
    private val client = OkHttpClient()
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("yomu-bounds").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun fakeSource() = object : CatalogSource {
        override val id = 1L
        override val name = "Fake"
        override val lang = "en"
        override val content = SourceContent.MANGA
        override val supportsLatest = false
        override suspend fun getPopular(page: Int) = ItemsPage(emptyList(), false)
        override suspend fun getLatest(page: Int) = ItemsPage(emptyList(), false)
        override suspend fun search(query: String, filters: FilterList, page: Int) = ItemsPage(emptyList(), false)
        override suspend fun fetchImage(page: Page, imageUrl: String): okhttp3.Response? = null
    }

    @Test
    fun `ResumablePageFetcher retries transient 503 and completes with multi-attempt resume`() = runBlocking {
        val png = Base64.getDecoder()
            .decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")
        val calls = AtomicInteger(0)
        val server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    return when (calls.incrementAndGet()) {
                        1 -> MockResponse.Builder().code(503).build()
                        else -> MockResponse.Builder()
                            .code(200)
                            .setHeader("Content-Type", "image/png")
                            .body(Buffer().write(png))
                            .build()
                    }
                }
            }
            start()
        }
        try {
            val out = File(dir, "000.img")
            val page = Page(0, imageUrl = server.url("/p.png").toString())
            val ext = ResumablePageFetcher.fetch(null, client, fakeSource(), page, out, attempts = 3)
            assertEquals("png", ext)
            assertEquals(2, calls.get())
            assertArrayEquals(png, out.readBytes())
            assertFalse(File(dir, "000.img.part").exists())
            assertFalse(File(dir, "000.img.part.meta").exists())
        } finally {
            server.close()
        }
    }

    @Test
    fun `ResumablePageFetcher rejects HTML error disguised as 200 without leaving corrupt file`() = runBlocking {
        val server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    MockResponse.Builder()
                        .code(200)
                        .setHeader("Content-Type", "text/html; charset=utf-8")
                        .body("<html><body>Access Denied</body></html>")
                        .build()
            }
            start()
        }
        try {
            val out = File(dir, "001.img")
            val page = Page(0, imageUrl = server.url("/blocked.png").toString())
            val err = runCatching {
                ResumablePageFetcher.fetch(null, client, fakeSource(), page, out, attempts = 2)
            }.exceptionOrNull()
            assertTrue("Expected NotAnImageException, got $err", err is NotAnImageException)
            assertFalse(out.exists())
            assertFalse(File(dir, "001.img.part").exists())
        } finally {
            server.close()
        }
    }

    @Test
    fun `collectBounded aborts decompression bomb stream at byte ceiling before OOM`() {
        // Compress 4 MiB of zeros into a tiny ~4 KiB gzip bomb.
        val gzBytes = ByteArrayOutputStream().use { raw ->
            GZIPOutputStream(raw).use { gz ->
                val chunk = ByteArray(64 * 1024)
                repeat(64) { gz.write(chunk) }
            }
            raw.toByteArray()
        }
        assertTrue("Compressed payload should be tiny", gzBytes.size < 16 * 1024)

        val limit = 64L * 1024L
        val err = assertThrows(AppError.ImportTooLarge::class.java) {
            collectBounded(limit) { out ->
                GZIPInputStream(gzBytes.inputStream()).use { gz ->
                    val buf = ByteArray(8 * 1024)
                    while (true) {
                        val n = gz.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                }
            }
        }
        assertEquals(limit, err.limit)
    }

    @Test
    fun `AudioTags handles truncated and overflowing ID3 and Ogg headers without crash or OOM`() {
        // 1. Truncated ID3 header claiming huge tag size (128 MiB) with only 16 bytes in file.
        val hugeId3 = ByteArrayOutputStream().apply {
            write("ID3".toByteArray(Charsets.ISO_8859_1))
            write(byteArrayOf(4, 0, 0))
            // Syncsafe 0x7F 0x7F 0x7F 0x7F (~256 MiB)
            write(byteArrayOf(0x7F, 0x7F, 0x7F, 0x7F))
            // Truncated frame header claiming huge frame size
            write("TIT3".toByteArray(Charsets.ISO_8859_1))
            write(byteArrayOf(0x7F, 0x7F, 0x7F, 0x7F, 0, 0))
        }.toByteArray()

        val id3File = File(dir, "corrupt-id3.mp3").apply { writeBytes(hugeId3) }
        Files.newByteChannel(id3File.toPath(), StandardOpenOption.READ).use { ch ->
            assertNull(AudioTags.description(ch))
        }

        // 2. Truncated Ogg page claiming huge Vorbis vendor/comment length (0x7FFFFFFF).
        val hugeOgg = ByteArrayOutputStream().apply {
            write("OggS".toByteArray(Charsets.ISO_8859_1))
            write(ByteArray(23))
            write(byteArrayOf(3, 'v'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(), 'b'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte()))
            // Little-endian Int.MAX_VALUE vendor string length
            write(byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x7F))
        }.toByteArray()

        val oggFile = File(dir, "corrupt-ogg.ogg").apply { writeBytes(hugeOgg) }
        Files.newByteChannel(oggFile.toPath(), StandardOpenOption.READ).use { ch ->
            assertNull(AudioTags.description(ch))
        }
    }
}
