package app.yomu.feature.library

import app.yomu.domain.model.Book
import app.yomu.domain.model.BookFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CoverBadgeTest {
    private fun book(format: BookFormat, uri: String) = Book(
        title = "Sample",
        format = format,
        uri = uri,
    )

    @Test
    fun `fileLabel uses recognised audio extension and falls back for manifests and opaque uris`() {
        assertEquals("MP3", book(BookFormat.AUDIO, "file:///books/track.mp3").fileLabel())
        assertEquals("M4B", book(BookFormat.AUDIO, "content://provider/doc/book.m4b?foo=1").fileLabel())
        assertEquals("AUDIO", book(BookFormat.AUDIO, "file:///books/show.yaudio").fileLabel())
        assertEquals("AUDIO", book(BookFormat.AUDIO, "content://provider/document/42").fileLabel())
    }

    @Test
    fun `fileLabel uses recognised document extensions and ignores foreign suffixes`() {
        assertEquals("EPUB", book(BookFormat.EPUB, "file:///books/dune.epub").fileLabel())
        assertEquals("PDF", book(BookFormat.PDF, "file:///books/manual.pdf#page=2").fileLabel())
        assertEquals("DOCX", book(BookFormat.DOCX, "file:///books/notes.docx").fileLabel())
        assertEquals("CBZ", book(BookFormat.CBZ, "file:///books/vol1.unknown").fileLabel())
    }
}
