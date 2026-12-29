package app.yomu.feature.library

import app.yomu.domain.library.LibrarySearchQuery
import app.yomu.domain.library.matches
import app.yomu.domain.model.Book
import app.yomu.domain.model.BookFormat
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.model.ContentType
import app.yomu.domain.model.PersonalMark
import app.yomu.domain.model.ReadingStatus
import app.yomu.domain.model.LibraryFilter
import app.yomu.domain.model.LibrarySort
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The adapters feed the pure expression with the fields each item type actually has. */
class LibrarySearchWiringTest {
    @Test
    fun explicitStatusOverridesUnreadCountsWithoutAddingAFavourite() {
        val item = CatalogEntry(sourceId = 5, url = "/one", title = "One", unread = 12)
        val finished = item.copy(personal = PersonalMark(4, ReadingStatus.FINISHED))
        val dropped = item.copy(id = 2, url = "/two", personal = PersonalMark(2, ReadingStatus.DROPPED))
        assertFalse(finished.favorite)
        assertEquals(finished.personalKey, finished.copy(id = 42).personalKey)
        assertFalse(finished.personalKey == finished.copy(sourceId = 6).personalKey)
        val query = LibrarySearchAndSort("", LibrarySearchQuery.parse(""), LibrarySort.RATING, false)
        val titles = listOf(dropped, finished)
        assertEquals(listOf(finished, dropped), titles.forLibrary(LibraryFilter(), emptySet(), query, emptyMap()))
        val filter = LibraryFilter(statuses = unfinishedStatuses)
        assertEquals(listOf(dropped), titles.forLibrary(filter, emptySet(), query, emptyMap()))
    }

    @Test
    fun `online-only select all excludes hidden local books despite empty SQL formats`() {
        assertTrue(FormatGroup.ONLINE.formats.isEmpty())
        assertFalse(setOf(FormatGroup.ONLINE).includesLocalBooks())
        assertTrue(setOf(FormatGroup.ONLINE, FormatGroup.PDF).includesLocalBooks())
        assertTrue(emptySet<FormatGroup>().includesLocalBooks())
    }

    private fun book(
        title: String = "Dune",
        authors: List<String> = listOf("Frank Herbert"),
        tags: List<String> = listOf("scifi"),
        addedAt: Long = 1_600_000_000_000L,
    ) = Book(title = title, authors = authors, tags = tags, addedAt = addedAt, format = BookFormat.EPUB, uri = "file:///dune")

    @Test
    fun `a local book exposes title author genre and date to the expression`() {
        val b = book()
        assertTrue(LibrarySearchQuery.parse("title:dune && genre:scifi && added:>2020-01-01").expression.matches(b.toSearchFields()))
        assertFalse(LibrarySearchQuery.parse("author:asimov").expression.matches(b.toSearchFields()))
        assertTrue(LibrarySearchQuery.parse("-author:asimov").expression.matches(b.toSearchFields()))
    }

    @Test
    fun `an online title exposes artist source unread and update to the expression`() {
        val e = CatalogEntry(id = 1, sourceId = 42, url = "u", title = "Frieren", artist = "Yamada", unread = 3, lastUpdateAt = 1_700_000_000_000L)
        val fields = e.toSearchFields()
        assertTrue(LibrarySearchQuery.parse("artist:yamada && source:42 && unread:>0").expression.matches(fields))
        assertTrue(LibrarySearchQuery.parse("nextupdate:>2020-01-01").expression.matches(fields))
        assertFalse(LibrarySearchQuery.parse("unread:>5").expression.matches(fields))
    }

    @Test
    fun `online titles keep their structured filters while an advanced search runs`() {
        val keep = CatalogEntry(id = 1, sourceId = 5, url = "u", title = "Dune", author = "Herbert", unread = 3)
        val drop = CatalogEntry(id = 2, sourceId = 5, url = "u", title = "Dune", author = "Herbert", unread = 0)
        val other = CatalogEntry(id = 3, sourceId = 6, url = "u", title = "Other", author = "Nobody", unread = 3)
        val q = LibrarySearchAndSort("ignored", LibrarySearchQuery.parse("unread:>0"), LibrarySort.ADDED, false)
        val shown = listOf(keep, drop, other).forLibrary(LibraryFilter(), emptySet(), q, emptyMap())
        // Both keep (3 unread) and other (3 unread) satisfy unread:>0; drop has none.
        assertEquals(listOf(1L, 3L), shown.map { it.id })
    }

    @Test
    fun `plain online search still uses the substring path`() {
        val keep = CatalogEntry(id = 1, sourceId = 5, url = "u", title = "Dune", author = "Herbert")
        val drop = CatalogEntry(id = 2, sourceId = 5, url = "u", title = "Other", author = "Nobody")
        val q = LibrarySearchAndSort("dune", LibrarySearchQuery.parse("dune"), LibrarySort.ADDED, false)
        assertEquals(listOf(1L), listOf(keep, drop).forLibrary(LibraryFilter(), emptySet(), q, emptyMap()).map { it.id })
    }

    @Test
    fun `the manga filter keeps online manga and drops online novels`() {
        val manga = CatalogEntry(id = 1, sourceId = 5, url = "m", title = "Frieren", type = ContentType.MANGA)
        val novel = CatalogEntry(id = 2, sourceId = 5, url = "n", title = "Novel", type = ContentType.NOVEL)
        val q = LibrarySearchAndSort("", LibrarySearchQuery.parse(""), LibrarySort.TITLE, true)
        val shown = listOf(manga, novel).forLibrary(LibraryFilter(), setOf(FormatGroup.COMICS), q, emptyMap())
        assertEquals(listOf(1L), shown.map { it.id })
    }

    @Test
    fun `the online chip keeps every online kind`() {
        val manga = CatalogEntry(id = 1, sourceId = 5, url = "m", title = "Frieren", type = ContentType.MANGA)
        val novel = CatalogEntry(id = 2, sourceId = 5, url = "n", title = "Novel", type = ContentType.NOVEL)
        val audio = CatalogEntry(id = 3, sourceId = 6, url = "a", title = "Audio", type = ContentType.AUDIO)
        val q = LibrarySearchAndSort("", LibrarySearchQuery.parse(""), LibrarySort.TITLE, true)
        val shown = listOf(manga, novel, audio).forLibrary(LibraryFilter(), setOf(FormatGroup.ONLINE), q, emptyMap())
        assertEquals(listOf(3L, 1L, 2L).sorted(), shown.map { it.id }.sorted())
    }

    @Test
    fun `a content chip plus online still means every online title`() {
        val manga = CatalogEntry(id = 1, sourceId = 5, url = "m", title = "Frieren", type = ContentType.MANGA)
        val novel = CatalogEntry(id = 2, sourceId = 5, url = "n", title = "Novel", type = ContentType.NOVEL)
        val q = LibrarySearchAndSort("", LibrarySearchQuery.parse(""), LibrarySort.TITLE, true)
        val shown = listOf(manga, novel).forLibrary(LibraryFilter(), setOf(FormatGroup.COMICS, FormatGroup.ONLINE), q, emptyMap())
        assertEquals(listOf(1L, 2L), shown.map { it.id })
    }

    @Test
    fun `a local book exposes notes to the expression`() {
        val b = book()
        assertTrue(LibrarySearchQuery.parse("notes:spice").expression.matches(b.toSearchFields("The spice extends life")))
        assertFalse(LibrarySearchQuery.parse("notes:spice").expression.matches(b.toSearchFields(null)))
    }

    @Test
    fun `an online title matches human-readable source names when supplied`() {
        val md = CatalogEntry(id = 1, sourceId = 42, url = "u", title = "Frieren")
        val other = CatalogEntry(id = 2, sourceId = 99, url = "u2", title = "Other")
        val q = LibrarySearchAndSort("source:mangadex", LibrarySearchQuery.parse("source:mangadex"), LibrarySort.TITLE, true)
        val shown = listOf(md, other).forLibrary(LibraryFilter(), emptySet(), q, emptyMap(), mapOf(42L to "MangaDex", 99L to "Gutenberg"))
        assertEquals(listOf(1L), shown.map { it.id })
    }
}
