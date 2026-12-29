package app.yomu.feature.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ChapterUrlResolverTest {

    @Test
    fun `keeps absolute http and https urls`() {
        assertEquals(
            "https://example.org/read/12",
            resolveChapterUrl("https://example.org/read/12", "https://example.org/book/1", "https://example.org"),
        )
        assertEquals(
            "http://localhost:8080/ch/1",
            resolveChapterUrl("http://localhost:8080/ch/1", null, null),
        )
    }

    @Test
    fun `resolves root-relative and relative chapter paths against entry or source base`() {
        assertEquals(
            "https://novel.example/chapters/42",
            resolveChapterUrl("/chapters/42", "https://novel.example/series/99", "https://novel.example"),
        )
        assertEquals(
            "https://novel.example/series/99/chapter-2.html",
            resolveChapterUrl("chapter-2.html", "https://novel.example/series/99", "https://novel.example"),
        )
        assertEquals(
            "https://fallback.example/ch/5",
            resolveChapterUrl("/ch/5", "/series/99", "https://fallback.example"),
        )
    }

    @Test
    fun `rejects empty and non-http schemes`() {
        assertNull(resolveChapterUrl("", "https://example.org", null))
        assertNull(resolveChapterUrl("javascript:alert(1)", "https://example.org", null))
        assertNull(resolveChapterUrl("file:///etc/passwd", "https://example.org", null))
        assertNull(resolveChapterUrl("/relative-without-base", null, null))
    }
}
