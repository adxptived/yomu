package app.yomu.feature.library

import app.yomu.domain.model.Book
import app.yomu.domain.model.BookFormat
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.LibrarySort
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LibraryWindowTest {
    private fun book(
        id: Long,
        title: String,
        authors: String = "Author",
        added: Long = 0,
        opened: Long? = null,
        progress: Float = 0f,
    ) = Book(
        id = id,
        title = title,
        authors = listOf(authors),
        format = BookFormat.EPUB,
        uri = "file:///b$id.epub",
        addedAt = added,
        lastReadAt = opened,
        progress = progress,
    )

    private fun online(id: Long, title: String, author: String? = "Author", added: Long = 0, lastRead: Long = 0) = CatalogEntry(
        id = id,
        sourceId = 1,
        url = "/t$id",
        title = title,
        author = author,
        addedAt = added,
        lastReadAt = lastRead,
        unread = 0,
        chapterCount = 10,
    )

    @Test
    fun mixedSortPreservesPagingIndicesAndSeparateIdentities() {
        val rows = LibraryWindow(listOf(book(1, "Z"), book(2, "A")), listOf(online(1, "B")),
            LibrarySort.TITLE, true, true, emptySet(), 3, 8)
        assertEquals(9, rows.size)
        assertEquals(listOf("book:2", "online:1", "book:1"), (3..5).map(rows::key))
        assertEquals(listOf(2, 4, -1, 3, 5), (2..6).map(rows::localIndex))
    }

    @Test
    fun pinnedItemsAreUniqueAndCanBeOutsideLoadedPage() {
        val rows = LibraryWindow(listOf(book(1, "Z"), book(2, "A")), listOf(online(1, "B")),
            LibrarySort.TITLE, true, true, setOf("online:1", "book:2", "book:4"), 0, 4,
            listOf(book(2, "A"), book(4, "C")))
        assertEquals(3, rows.pinned.size)
        assertEquals("book:1", rows.key(0))
        assertEquals(2, rows.localIndex(1))
        assertNull(rows.online(0))
    }
}
