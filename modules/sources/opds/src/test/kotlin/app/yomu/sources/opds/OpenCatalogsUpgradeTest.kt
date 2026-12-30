package app.yomu.sources.opds

import app.yomu.source.Filter
import app.yomu.source.FilterList
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OpenCatalogsUpgradeTest {
    @Test
    fun `OpdsSource sends X-API-Key only on same origin`() {
        val src = OpdsSource(
            name = "Komga",
            feedUrl = "https://books.example.org:25600/opds/v1.2/catalog",
            apiKey = "secret-key",
            apiKeyHeader = "X-API-Key",
        )
        assertEquals("secret-key", src.downloadHeaders("https://books.example.org:25600/opds/v1.2/book/1")["X-API-Key"])
        assertNull(src.downloadHeaders("https://cdn.other.org/book.epub")["X-API-Key"])

        val bearer = OpdsSource(
            name = "Bearer",
            feedUrl = "https://books.example.org/opds",
            apiKey = "tok123",
            apiKeyHeader = "Authorization",
        )
        assertEquals("Bearer tok123", bearer.downloadHeaders("https://books.example.org/file.epub")["Authorization"])
    }

    @Test
    fun `GutenbergSource passes language filter and falls back to OPDS when Gutendex fails`() = runBlocking {
        MockWebServer().use { gutendex ->
            MockWebServer().use { opdsServer ->
                gutendex.enqueue(MockResponse().setResponseCode(500))
                val opdsXml = """
                    <?xml version="1.0" encoding="utf-8"?>
                    <feed xmlns="http://www.w3.org/2005/Atom">
                      <title>Gutenberg OPDS</title>
                      <entry>
                        <title>Fallback Book</title>
                        <id>urn:book:1</id>
                        <link rel="http://opds-spec.org/acquisition" type="application/epub+zip" href="/ebooks/1.epub"/>
                      </entry>
                    </feed>
                """.trimIndent()
                opdsServer.enqueue(MockResponse().setBody(opdsXml).setHeader("Content-Type", "application/atom+xml"))

                val fallback = OpdsSource("Project Gutenberg", opdsServer.url("/opds").toString())
                val src = GutenbergSource(gutendex.url("").toString().trimEnd('/'), fallbackOpds = fallback)

                val filters = src.getFilterList()
                (filters.first() as Filter.Select).state = 1 // Russian -> ru
                val page = src.search("", filters, 1)

                val firstReq = gutendex.takeRequest().path.orEmpty()
                assertTrue(firstReq.contains("languages=ru"), "Expected languages=ru in $firstReq")
                assertEquals(1, page.items.size)
                assertEquals("Fallback Book", page.items.first().title)
            }
        }
    }

    @Test
    fun `LibriVoxSource supports Russian language filter`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setBody(
                    """{"books":[{"id":"42","title":"Война и мир","language":"Russian","url_librivox":"https://librivox.org/42","url_rss":"https://librivox.org/rss/42"}]}""",
                ),
            )
            val src = LibriVoxSource(server.url("").toString().trimEnd('/'))
            val filters = src.getFilterList()
            (filters.first() as Filter.Select).state = 1 // Russian
            val page = src.search("", filters, 1)
            val path = server.takeRequest().path.orEmpty()
            assertTrue(path.contains("language=Russian"), "Expected language=Russian in $path")
            assertEquals(1, page.items.size)
            assertEquals("Война и мир", page.items.first().title)
        }
    }

    @Test
    fun `WikisourceSource browses featured categorymembers instead of random`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setBody(
                    """{"continue":{"cmcontinue":"page|123"},"query":{"categorymembers":[{"title":"Евгений Онегин"}]}}""",
                ),
            )
            val src = WikisourceSource(lang = "ru", apiBase = server.url("").toString().trimEnd('/'))
            val page = src.getPopular(1)
            val path = server.takeRequest().path.orEmpty()
            assertTrue(path.contains("list=categorymembers"), "Expected categorymembers in $path")
            assertTrue(page.hasNextPage)
            assertEquals("Евгений Онегин", page.items.single().title)
        }
    }

    @Test
    fun `GoogleBooksSource queries free-ebooks filter`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"totalItems":0,"items":[]}"""))
            val src = GoogleBooksSource(server.url("/volumes").toString())
            src.getPopular(1)
            val path = server.takeRequest().path.orEmpty()
            assertTrue(path.contains("filter=free-ebooks"), "Expected filter=free-ebooks in $path")
        }
    }

    @Test
    fun `GutenbergSource getDownloadLinks uses persisted memo offline and falls back to gutenberg direct links when Gutendex fails`() = runBlocking {
        MockWebServer().use { gutendex ->
            MockWebServer().use { opdsServer ->
                val listJson = """
                    {"results":[{"id":2554,"title":"Crime and Punishment","authors":[{"name":"Dostoevsky, Fyodor"}],
                    "subjects":["Crime -- Psychological aspects -- Fiction"],
                    "languages":["en"],
                    "formats":{"application/epub+zip":"https://www.gutenberg.org/ebooks/2554.epub3.images","text/plain; charset=utf-8":"https://www.gutenberg.org/files/2554/2554-0.txt"}}]}
                """.trimIndent()
                gutendex.enqueue(MockResponse().setBody(listJson).setHeader("Content-Type", "application/json"))
                val fallback = OpdsSource("Project Gutenberg", opdsServer.url("/opds").toString())
                val src = GutenbergSource(gutendex.url("").toString().trimEnd('/'), fallbackOpds = fallback)

                val page = src.getPopular(1)
                val item = page.items.single()
                assertEquals("https://www.gutenberg.org/ebooks/2554", src.webUrl(item))

                // Simulate DB round-trip (transient links dropped, memo preserved): resolves offline without hitting Gutendex!
                val fromDb = item.copy(links = emptyList())
                val memoLinks = src.getDownloadLinks(fromDb)
                assertEquals(2, memoLinks.size)
                assertEquals(1, gutendex.requestCount)

                // Simulate legacy DB item with no memo while Gutendex is down (500): falls back to direct gutenberg.org links!
                gutendex.enqueue(MockResponse().setResponseCode(500))
                val legacyFromDb = item.copy(links = emptyList(), memo = null)
                val fallbackLinks = src.getDownloadLinks(legacyFromDb)
                assertTrue(fallbackLinks.any { it.url == "https://www.gutenberg.org/ebooks/2554.epub3.images" })
            }
        }
    }

    @Test
    fun `LibriVoxSource and GoogleBooksSource persist links in memo across DB round-trip`() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setBody(
                    """{"books":[{"id":"42","title":"Война и мир","language":"Russian","url_librivox":"https://librivox.org/42","url_rss":"https://librivox.org/rss/42","url_zip_file":"https://archive.org/download/42.zip"}]}""",
                ).setHeader("Content-Type", "application/json"),
            )
            val lv = LibriVoxSource(server.url("").toString().trimEnd('/'))
            val item = lv.getPopular(1).items.single()
            // Drop transient links (simulating DB reload) — must resolve from memo without extra HTTP request.
            val links = lv.getDownloadLinks(item.copy(links = emptyList()))
            assertEquals(2, links.size)
            assertEquals(1, server.requestCount)

            // Legacy DB item with only {"id":"42"} and server down — still derives RSS feed link.
            server.enqueue(MockResponse().setResponseCode(500))
            val legacyLinks = lv.getDownloadLinks(item.copy(links = emptyList(), memo = """{"id":"42"}"""))
            assertTrue(legacyLinks.any { it.url.endsWith("/rss/42") })
        }

        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setBody(
                    """{"totalItems":1,"items":[{"id":"abc123","volumeInfo":{"title":"Test Book","language":"en"},"accessInfo":{"publicDomain":true,"epub":{"downloadLink":"https://books.google.com/dl/abc123.epub"}}}]}""",
                ).setHeader("Content-Type", "application/json"),
            )
            val gb = GoogleBooksSource(server.url("/volumes").toString())
            val item = gb.getPopular(1).items.single()
            val links = gb.getDownloadLinks(item.copy(links = emptyList()))
            assertEquals(1, links.size)
            assertEquals("https://books.google.com/dl/abc123.epub", links.single().url)
            assertEquals(1, server.requestCount)
        }
    }
}
