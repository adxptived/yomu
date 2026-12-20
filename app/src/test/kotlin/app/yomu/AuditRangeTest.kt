package app.yomu

import android.content.Context
import androidx.work.Configuration
import androidx.work.WorkManager
import app.yomu.core.database.YomuDatabase
import app.yomu.data.download.DownloadRepository
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Verify both the fallback request and every byte of the published book. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AuditRangeTest {
    private lateinit var server: MockWebServer
    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        // Workers must not race the queue processed by the test itself.
        runCatching { WorkManager.initialize(context, Configuration.Builder().setExecutor { }.build()) }
        server = MockWebServer().apply { start() }
    }

    @After fun tearDown() { server.close(); stopKoin() }

    @Test fun truncatedBodyNeverPublishesAndCanBeRetried(): Unit = runBlocking {
        val koin = GlobalContext.get()
        val settings = koin.get<app.yomu.core.datastore.AppSettings>()
        val original = settings.downloadRetries.get()
        val repo = koin.get<DownloadRepository>()
        val dao = koin.get<YomuDatabase>().downloads()
        val full = "a".repeat(100) + "b".repeat(200)
        try {
            settings.downloadRetries.set(0)
            server.enqueue(MockResponse.Builder().code(200).body(full)
                .onResponseBody(mockwebserver3.SocketEffect.CloseSocket())
                .setHeader("ETag", "\"v1\"").build())
            val id = repo.enqueueBook("Interrupted", server.url("/interrupted.txt").toString(), "text/plain")
            repo.runQueue {}
            // Robolectric reports an offline network. The worker keeps the task queued
            // until connectivity returns, without publishing the partial file.
            val interrupted = dao.get(id)!!
            assertEquals("QUEUED", interrupted.status)
            assertEquals(null, interrupted.destPath)
            assertEquals(1, server.requestCount)
            server.enqueue(MockResponse.Builder().code(200).body(full).build())
            repo.runQueue {}
            val row = dao.get(id)!!
            assertEquals("DONE", row.status)
            assertEquals(full, File(row.destPath!!).readText())
        } finally {
            settings.downloadRetries.set(original)
        }
    }

    @Test fun partialResponse() = checkDownload("bytes 100-199/*")
    @Test fun boundedSegment() = checkDownload("bytes 100-199/300")
    @Test fun missingHeader() = checkDownload(null)
    @Test fun changedVersion() = checkDownload("bytes 100-299/300", version = "v2")
    @Test fun unsatisfiable() = checkDownload(null, status = 416)
    @Test fun wrongBodySize() = checkDownload("bytes 100-299/300", body = "invalid")
    @Test fun validResume() = checkDownload("bytes 100-299/300", fallback = false)
    @Test fun missingValidatorRequestsWholeFile() = checkDownload(null, validator = false)

    private fun checkDownload(
        range: String?,
        status: Int = 206,
        version: String = "v1",
        body: String = "b".repeat(100) + "c".repeat(100),
        validator: Boolean = true,
        fallback: Boolean = true,
    ): Unit = runBlocking {
        val downloads = GlobalContext.get().get<DownloadRepository>()
        val db = GlobalContext.get().get<YomuDatabase>()
        val full = "a".repeat(100) + "b".repeat(100) + "c".repeat(100)
        if (validator) {
            server.enqueue(MockResponse.Builder().code(status)
                .setHeader("Content-Type", "text/plain")
                .setHeader("ETag", "\"$version\"")
                .apply { if (range != null) setHeader("Content-Range", range) }
                .body(body).build())
        }
        server.enqueue(MockResponse.Builder().code(200).setHeader("Content-Type", "text/plain").body(full).build())
        val id = downloads.enqueueBook("Audit", server.url("/audit.txt").toString(), "text/plain")
        File(downloads.booksDir, "task_${id}.part").writeText("a".repeat(100))
        if (validator) File(downloads.booksDir, "task_${id}.validator").writeText("\"v1\"")
        downloads.runQueue { }
        val row = db.downloads().get(id)!!
        assertEquals("DONE", row.status)
        assertEquals(full, File(row.destPath!!).readText())
        assertEquals(if (validator && fallback) 2 else 1, server.requestCount)
        if (validator) {
            val request = server.takeRequest()
            assertEquals("bytes=100-", request.headers["Range"])
            assertEquals("\"v1\"", request.headers["If-Range"])
        }
        if (fallback) assertEquals(null, server.takeRequest().headers["Range"])
    }
}
