package app.yomu.sources.opds

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GoogleBooksSourceTest {
    @Test
    fun `public domain volumes keep metadata and permitted downloads`() {
        val root = Json.parseToJsonElement(
            """{
              "items": [{
                "id": "vol-1",
                "volumeInfo": {
                  "title": "The Secret Garden",
                  "authors": ["Frances Hodgson Burnett"],
                  "description": "A classic.",
                  "categories": ["Juvenile Fiction"],
                  "language": "en",
                  "imageLinks": {"thumbnail": "http://books.example/cover.jpg"}
                },
                "accessInfo": {
                  "publicDomain": true,
                  "epub": {"isAvailable": true, "downloadLink": "https://books.example/book.epub"},
                  "pdf": {"isAvailable": true, "downloadLink": "https://books.example/book.pdf"}
                }
              }]
            }""",
        ).jsonObject

        val item = GoogleBooksSource.parse(root["items"]!!.jsonArray).single()
        assertEquals("The Secret Garden", item.title)
        assertEquals("Frances Hodgson Burnett", item.author)
        assertEquals("https://books.google.com/books?id=vol-1", item.url)
        assertEquals("https://books.example/cover.jpg", item.thumbnailUrl)
        assertEquals(listOf("application/epub+zip", "application/pdf"), item.links.map { it.mimeType })
        assertTrue(item.links.all { it.url.startsWith("https://") })
    }

    @Test
    fun `non public volumes do not expose guessed download links`() {
        val root = Json.parseToJsonElement(
            """{"items":[{"id":"paid","volumeInfo":{"title":"Paid"},"accessInfo":{"publicDomain":false,"epub":{"downloadLink":"https://example/paid.epub"}}}]}""",
        ).jsonObject
        val item = GoogleBooksSource.parse(root["items"]!!.jsonArray).single()
        assertTrue(item.links.isEmpty())
    }
}
