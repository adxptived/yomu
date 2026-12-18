package app.yomu.compat.tachiyomi

import eu.kanade.tachiyomi.source.online.resolvePageImage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PageImageUrlTest {
    @Test
    fun `relative images preserve the site path and signed query`() {
        val base = "https://example.org/reader"
        assertEquals("https://example.org/reader/data/p.jpg?s=a%2Fb", resolvePageImage(base, "data/p.jpg?s=a%2Fb").toString())
        assertEquals("https://example.org/data/p.jpg", resolvePageImage(base, "/data/p.jpg").toString())
        assertEquals("https://cdn.example.org/p.jpg", resolvePageImage(base, "//cdn.example.org/p.jpg").toString())
    }
}
