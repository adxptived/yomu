package app.yomu.compat.tachiyomi

import kotlinx.serialization.MissingFieldException
import kotlinx.serialization.Serializable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ExtensionJsonTest {
    @Serializable
    private data class Envelope(val comic: Comic)

    @Serializable
    private data class Comic(val title: String, val description: String = "")

    private val json = TachiyomiCompat.extensionJson()

    @Test
    fun `null and absent descriptions use the extension default without losing comic metadata`() {
        val absent = json.decodeFromString<Envelope>("""{"comic":{"title":"Example"}}""")
        val explicitNull = json.decodeFromString<Envelope>("""{"comic":{"title":"Example","description":null}}""")
        val withText = json.decodeFromString<Envelope>("""{"comic":{"title":"Example","description":"Summary"}}""")
        assertEquals(Comic("Example"), absent.comic)
        assertEquals(absent, explicitNull)
        assertEquals("Summary", withText.comic.description)
    }

    @Test
    fun `required fields are still required`() {
        assertThrows<MissingFieldException> { json.decodeFromString<Envelope>("""{"comic":{}}""") }
    }
}
