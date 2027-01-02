package app.yomu.data.catalog

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class BookInfoLookupTest {

    @Test
    fun scoreCandidate_acceptsExactAndAuthorMatches_rejectsUnrelated() {
        val exact = BookInfoLookup.scoreCandidate(
            queryTitle = "Dune",
            queryAuthor = "Frank Herbert",
            candidateTitle = "Dune",
            candidateAuthors = listOf("Frank Herbert"),
        )
        val unrelated = BookInfoLookup.scoreCandidate(
            queryTitle = "Dune",
            queryAuthor = "Frank Herbert",
            candidateTitle = "Cooking with Herbs",
            candidateAuthors = listOf("Jane Doe"),
        )
        assertTrue("Exact match should score high ($exact)", exact >= 1.2f)
        assertEquals(0f, unrelated, 0.001f)
    }

    @Test
    fun normalizeAuthor_convertsInvertedGutenbergFormat() {
        assertEquals("Leo Tolstoy", BookInfoLookup.normalizeAuthor("Tolstoy, Leo, graf"))
        assertEquals("Фрэнк Герберт", BookInfoLookup.normalizeAuthor("Фрэнк Герберт"))
    }

    @Test
    fun mergeScoredInfos_combinesBestFieldsAcrossProviders() {
        val google = BookInfoLookup.ScoredInfo(
            info = BookOnlineInfo(
                provider = "Google Books",
                title = "Дюна",
                authors = listOf("Фрэнк Герберт"),
                year = 2020,
                pages = 704,
                publisher = "АСТ",
                description = "Подробное описание великого научно-фантастического романа о планете Арракис.",
                coverUrl = "https://books.google.com/thumb.jpg",
                isbn = "9785171183660",
                language = "ru",
            ),
            score = 1.3f,
            coverPriority = 1,
        )
        val apple = BookInfoLookup.ScoredInfo(
            info = BookOnlineInfo(
                provider = "Apple Books",
                title = "Дюна",
                authors = listOf("Фрэнк Герберт"),
                year = 2021,
                rating = 4.8f,
                ratingsCount = 1250,
                coverUrl = "https://is1-ssl.mzstatic.com/600x600bb.jpg",
                subjects = listOf("Фантастика"),
            ),
            score = 1.28f,
            coverPriority = 3,
        )
        val fantlab = BookInfoLookup.ScoredInfo(
            info = BookOnlineInfo(
                provider = "FantLab",
                title = "Дюна",
                authors = listOf("Фрэнк Герберт"),
                year = 1965,
                rating = 4.3f,
                ratingsCount = 9820,
                series = "Хроники Дюны",
                subjects = listOf("Роман", "Фантастика"),
            ),
            score = 1.35f,
            coverPriority = 2,
        )

        val merged = BookInfoLookup.mergeScoredInfos(listOf(google, apple, fantlab))
        assertNotNull(merged)
        merged!!
        assertEquals("FantLab · Google Books", merged.provider)
        assertEquals(1965, merged.year)
        assertEquals(704, merged.pages)
        assertEquals("АСТ", merged.publisher)
        assertEquals("Хроники Дюны", merged.series)
        assertEquals(4.3f, merged.rating)
        assertEquals(9820, merged.ratingsCount)
        assertEquals("https://is1-ssl.mzstatic.com/600x600bb.jpg", merged.coverUrl)
        assertEquals("9785171183660", merged.isbn)
        assertTrue(merged.description!!.contains("Арракис"))
        assertEquals(listOf("Роман", "Фантастика"), merged.subjects)
    }

    @Test
    fun diskCache_persistsAndHydratesNewInstance() = runBlocking {
        val tmp = File.createTempFile("book_meta_test", ".json")
        tmp.delete()
        try {
            val infoJson = """
                [{"key":"dune|frank herbert","info":{"provider":"Google Books","title":"Dune","year":1965,"pages":688},"atMs":${System.currentTimeMillis()}}]
            """.trimIndent()
            tmp.writeText(infoJson)

            val lookup = BookInfoLookup(client = { OkHttpClient() }, cacheFile = tmp)
            val result = lookup.lookup("Dune", "Frank Herbert")
            assertNotNull(result)
            assertEquals("Dune", result!!.title)
            assertEquals(1965, result.year)
            assertEquals(688, result.pages)
            // Synchronous peek now hits memory cache immediately
            assertEquals(result, lookup.peek("Dune", "Frank Herbert"))
            assertNull(lookup.peek("Nonexistent Book", "Nobody"))
        } finally {
            tmp.delete()
        }
    }

    /** Sends every provider request to the local MockWebServer regardless of the original host. */
    private fun localClient(server: MockWebServer, readTimeoutMs: Long = 200L): OkHttpClient =
        OkHttpClient.Builder()
            .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val mapped = server.url(original.url.encodedPath).newBuilder()
                    .encodedQuery(original.url.encodedQuery)
                    .build()
                chain.proceed(original.newBuilder().url(mapped).build())
            }
            .build()

    private fun jsonResponse(body: String) = MockResponse()
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    private fun awaitDiskPersist(file: File) {
        val deadline = System.currentTimeMillis() + 1_000
        while (System.currentTimeMillis() < deadline) {
            val text = runCatching { file.readText() }.getOrNull()
            if (text != null && text.trimStart().startsWith("[") && "corrupt" !in text) return
            Thread.sleep(10)
        }
    }

    @Test
    fun diskCache_corruptFileDoesNotCrashPeekOrLookup() = runBlocking {
        val tmp = File.createTempFile("book_meta_corrupt", ".json")
        tmp.writeText("{corrupt[json")
        val server = MockWebServer()
        server.start()
        try {
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = MockResponse().setResponseCode(503)
            }
            val lookup = BookInfoLookup(client = { localClient(server) }, cacheFile = tmp)
            assertNull(lookup.peek("Dune", "Frank Herbert"))
            assertNull(lookup.lookup("Dune", "Frank Herbert"))
            assertNull(lookup.peek("Dune", "Frank Herbert"))
            awaitDiskPersist(tmp)
        } finally {
            runCatching { server.shutdown() }
            tmp.delete()
        }
    }

    @Test
    fun lookup_degradesGracefullyWhenEveryProviderFails() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.requestUrl!!.encodedPath) {
                    "/books/v1/volumes" -> MockResponse().setResponseCode(503)
                    "/search" -> jsonResponse("{not valid json")
                    "/search.json" -> MockResponse().setResponseCode(503)
                    "/search-works.json" -> jsonResponse("<html>not json</html>")
                    else -> MockResponse().setResponseCode(404)
                }
            }
            val lookup = BookInfoLookup(client = { localClient(server) })
            val started = System.currentTimeMillis()
            val result = lookup.lookup("Dune", "Frank Herbert")
            val elapsed = System.currentTimeMillis() - started
            assertNull(result)
            assertTrue("lookup took ${elapsed}ms", elapsed < 2_000)
            assertTrue("expected provider requests", server.requestCount >= 3)
        } finally {
            runCatching { server.shutdown() }
        }
    }

    @Test
    fun lookup_returnsValidProviderResultWhenSiblingProvidersStallOrFail() = runBlocking {
        val googleDune = """
            {"items":[{"volumeInfo":{"title":"Dune","authors":["Frank Herbert"],"publishedDate":"1965-08-01",
            "pageCount":688,"publisher":"Chilton Books","averageRating":4.5,"ratingsCount":1000,
            "categories":["Fiction"],"description":"A desert planet and its spice.",
            "imageLinks":{"thumbnail":"http://books.google.com/cover.jpg"},
            "infoLink":"https://books.google.com/books?id=1","language":"en",
            "industryIdentifiers":[{"type":"ISBN_13","identifier":"9780441172719"}]}}]}
        """.trimIndent()
        val server = MockWebServer()
        server.start()
        try {
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = when (request.requestUrl!!.encodedPath) {
                    "/books/v1/volumes" -> jsonResponse(googleDune)
                    "/search" -> MockResponse().setResponseCode(500)
                    // Stalls past the client's 200ms read timeout.
                    "/search.json" -> jsonResponse("{}").setHeadersDelay(400, TimeUnit.MILLISECONDS)
                    "/search-works.json" -> MockResponse().setResponseCode(500)
                    else -> MockResponse().setResponseCode(404)
                }
            }
            val lookup = BookInfoLookup(client = { localClient(server) })
            val started = System.currentTimeMillis()
            val info = lookup.lookup("Dune", "Frank Herbert")
            val elapsed = System.currentTimeMillis() - started
            assertNotNull(info)
            info!!
            assertEquals("Google Books", info.provider)
            assertEquals("Dune", info.title)
            assertEquals(listOf("Frank Herbert"), info.authors)
            assertEquals(1965, info.year)
            assertEquals(688, info.pages)
            assertEquals("9780441172719", info.isbn)
            assertEquals("https://books.google.com/cover.jpg", info.coverUrl)
            assertTrue("lookup took ${elapsed}ms", elapsed < 2_000)
        } finally {
            runCatching { server.shutdown() }
        }
    }
}
