package app.yomu.feature.annotations

import java.io.File
import java.nio.file.Files
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NoteDraftsTest {
    private fun tempFile(): File = Files.createTempDirectory("note-drafts-test").resolve("note_drafts.json").toFile()

    @Test
    fun concurrentEditorsKeepBothDrafts() {
        val file = tempFile()
        val threads = java.util.concurrent.Executors.newFixedThreadPool(4)
        try {
            val tasks = (0 until 20).map { i ->
                threads.submit { NoteDrafts(file).put("k:$i", 1, 0, i, "Note $i") }
            }
            tasks.forEach { it.get() }
            assertEquals(20, NoteDrafts(file).forBook(1).size)
        } finally {
            threads.shutdownNow()
            file.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun ambiguousReadwiseTitlesRequireOneAuthorMatch() {
        fun book(id: Long, author: String) = app.yomu.domain.model.Book(
            id = id, title = "Home", authors = listOf(author), uri = "file:///$id.epub",
            format = app.yomu.domain.model.BookFormat.EPUB,
        )
        val books = listOf(book(1, "A"), book(2, "B"))
        assertNull(matchReadwiseBook(books, ""))
        assertNull(matchReadwiseBook(books, "unknown"))
        assertNull(matchReadwiseBook(books + book(3, "A"), "A"))
        assertEquals(1L, matchReadwiseBook(books, " a ")?.id)
    }

    @Test
    fun `put, get, forBook, and remove persist drafts across instances`() {
        val file = tempFile()
        try {
            val drafts = NoteDrafts(file)
            drafts.put("book:1:ch0:10", bookId = 1L, chapter = 0, offset = 10, text = "First thought")
            drafts.put("book:2:ch1:25", bookId = 2L, chapter = 1, offset = 25, text = "Second thought")

            val reloaded = NoteDrafts(file)
            assertEquals("First thought", reloaded.get("book:1:ch0:10"))
            assertEquals(1, reloaded.forBook(1L).size)
            assertEquals(25, reloaded.draft("book:2:ch1:25")?.offset)

            // Updating with blank text removes the draft.
            reloaded.put("book:1:ch0:10", bookId = 1L, chapter = 0, offset = 10, text = "   ")
            assertNull(NoteDrafts(file).get("book:1:ch0:10"))
            assertTrue(NoteDrafts(file).forBook(1L).isEmpty())

            reloaded.remove("book:2:ch1:25")
            assertNull(NoteDrafts(file).get("book:2:ch1:25"))
        } finally {
            file.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun `caps stored drafts at 50 and tolerates corrupted file`() {
        val file = tempFile()
        try {
            val drafts = NoteDrafts(file)
            repeat(60) { i ->
                drafts.put("k:$i", bookId = 1L, chapter = 0, offset = i, text = "Draft $i")
            }
            val saved = NoteDrafts(file).forBook(1L)
            assertEquals(50, saved.size)
            assertNull(NoteDrafts(file).get("k:0"))
            assertEquals("Draft 59", NoteDrafts(file).get("k:59"))

            file.writeText("{not valid json")
            assertTrue(NoteDrafts(file).forBook(1L).isEmpty())
        } finally {
            file.parentFile?.deleteRecursively()
        }
    }
}
