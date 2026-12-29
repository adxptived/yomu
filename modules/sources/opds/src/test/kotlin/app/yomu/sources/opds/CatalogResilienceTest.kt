package app.yomu.sources.opds

import app.yomu.source.FilterList
import app.yomu.source.HttpStatusException
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertTrue

class CatalogResilienceTest {
    @Test
    fun archiveSkipsMalformedRowsAndAcceptsMixedMetadata() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().body(
                """{"response":{"docs":[null,{},{"identifier":"book","title":"Title","creator":[],"language":[null,"en"]}]}}""",
            ).build())
            server.enqueue(MockResponse.Builder().body(
                """{"files":[null,{"format":"EPUB"},{"format":"EPUB","name":"book.epub"}]}""",
            ).build())
            val source = InternetArchiveSource(server.url("/").toString().trimEnd('/'))
            val item = source.getPopular(1).items.single()
            assertNull(item.author)
            assertEquals("en", item.language)
            assertEquals("Title", item.title)
            assertEquals("book.epub", source.getDownloadLinks(item).single().url.substringAfterLast('/'))
        }
    }

    @Test
    fun librivoxReportsOutageButKeepsPartialResults() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val source = LibriVoxSource(server.url("/").toString().trimEnd('/'))
            repeat(3) { server.enqueue(MockResponse.Builder().code(502).build()) }
            server.enqueue(MockResponse.Builder().body("""{"books":[{"id":1,"title":"Found"}]}""").build())
            assertTrue(runCatching { source.search("A", FilterList(), 1) }.exceptionOrNull() is HttpStatusException)
            assertEquals("Found", source.search("A", FilterList(), 1).items.single().title)
        }
    }
}
