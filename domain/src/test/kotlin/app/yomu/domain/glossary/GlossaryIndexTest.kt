package app.yomu.domain.glossary

import app.yomu.domain.model.Locator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GlossaryIndexTest {
    @Test fun ignoredRenameDoesNotCaptureAnUnrelatedRow() {
        val current = GlossaryEntry(term = "Alpha", updatedAt = 10)
        val stale = GlossaryEntry(term = "Beta", aliases = listOf("Alpha"), updatedAt = 1)
        val separate = GlossaryEntry(term = "Beta", updatedAt = 20)
        val result = GlossaryIndex.merge(listOf(current), listOf(stale, separate))
        assertEquals(listOf("Alpha", "Beta"), result.entries.map { it.term })
    }

    @Test fun largeMultilineTablePreservesRowsAndAliases() {
        val rows = List(10_000) { GlossaryEntry(term = "Term $it", aliases = listOf("Alias $it"), note = "line, one\nline two") }
        val parsed = GlossaryIndex.parseImport(GlossaryIndex.exportDelimited(rows))
        assertEquals(0, parsed.rejected)
        assertEquals(rows.last().note, parsed.entries.last().note)
        val result = GlossaryIndex.merge(rows, parsed.entries)
        assertEquals(0, result.added)
        assertEquals(rows.size, result.total)
    }

    @Test
    fun `normalization ignores case accents and extra whitespace`() {
        assertEquals("elena", GlossaryIndex.normalize("  ÉLENA  "))
        assertEquals("der zauberer", GlossaryIndex.normalize("Der\tZauberer"))
        assertEquals("霧島", GlossaryIndex.normalize("霧島"))
    }

    @Test
    fun `identity is any normalized name inside one book`() {
        val a = GlossaryEntry(id = 1, bookId = 7, term = "Elena", aliases = listOf("Lena"))
        val b = GlossaryEntry(id = 2, bookId = 7, term = "Léna")
        val otherBook = b.copy(bookId = 8)
        assertTrue(GlossaryIndex.sameIdentity(a, b))
        assertFalse(GlossaryIndex.sameIdentity(a, otherBook))
        assertEquals(setOf("elena", "lena"), GlossaryIndex.keys(a))
    }

    @Test
    fun `editor sanitizer trims values and removes duplicate aliases`() {
        val clean = GlossaryIndex.sanitizeEditorEntry(
            GlossaryEntry(
                term = "  Elena  ",
                aliases = listOf("Elena", " lena ", "LÉNA", "", " Elena "),
                translation = " Елена ",
                note = "\n  The queen  \n",
            ),
        )

        assertEquals("Elena", clean.term)
        assertEquals(listOf("lena"), clean.aliases)
        assertEquals("Елена", clean.translation)
        assertEquals("The queen", clean.note)
    }

    @Test
    fun `merge keeps stable identities and never duplicates an alias`() {
        val local = listOf(
            GlossaryEntry(id = 10, bookId = 7, term = "Elena", aliases = listOf("Lena"), note = "local", updatedAt = 100),
        )
        val incoming = listOf(
            GlossaryEntry(id = 900, bookId = 7, term = "Léna", note = "imported", updatedAt = 200),
            GlossaryEntry(id = 901, bookId = 7, term = "Elena", note = "older", updatedAt = 50),
            GlossaryEntry(id = 902, bookId = 8, term = "Elena", note = "another book", updatedAt = 300),
        )
        val result = GlossaryIndex.merge(local, incoming)
        assertEquals(2, result.total)
        assertEquals(1, result.merged)
        assertEquals(1, result.skipped)
        val merged = result.entries.first { it.bookId == 7L }
        assertEquals(10L, merged.id) // stable local identity survives an update
        assertEquals("imported", merged.note)
        assertEquals("another book", result.entries.first { it.bookId == 8L }.note)
    }

    @Test
    fun `replace starts empty and still deduplicates the incoming list`() {
        val incoming = listOf(
            GlossaryEntry(id = 1, bookId = 3, term = "Romeo", updatedAt = 1),
            GlossaryEntry(id = 2, bookId = 3, term = "  Romeo ", updatedAt = 2),
        )
        val result = GlossaryIndex.merge(listOf(GlossaryEntry(id = 99, term = "old")), incoming, replace = true)
        assertEquals(1, result.total)
        assertEquals(1L, result.entries.single().id) // the first identity is kept; the newer note content wins
        assertEquals(2L, result.entries.single().updatedAt)
    }

    @Test
    fun `export and import round trip every field including the locator`() {
        val entries = listOf(
            GlossaryEntry(
                id = 5, bookId = 11, locator = Locator(chapter = 3, progression = 0.25f, text = "here"),
                term = "Hamlet", aliases = listOf("Prince"), kind = GlossaryKind.CHARACTER,
                note = "The Danish prince", createdAt = 10, updatedAt = 20,
            ),
            GlossaryEntry(id = 6, term = "Elsinore", kind = GlossaryKind.PLACE),
        )
        val restored = GlossaryIndex.import(GlossaryIndex.export(entries))
        assertEquals(entries, restored)
    }

    @Test
    fun `a broken element does not discard the whole import and an unknown kind falls back`() {
        val json = """[{"id":1,"term":"A","kind":"CREATURE"},42,{"id":2,"term":"B","kind":"PLACE"}]"""
        val restored = GlossaryIndex.import(json)
        assertEquals(2, restored.size)
        assertEquals(GlossaryKind.TERM, restored[0].kind)
        assertEquals(GlossaryKind.PLACE, restored[1].kind)
        assertTrue(GlossaryIndex.import("not json").isEmpty())
    }

    @Test
    fun `matching searches aliases and notes`() {
        val entry = GlossaryEntry(term = "Elena", aliases = listOf("Lena"), note = "The queen", translation = "Елена")
        assertTrue(GlossaryIndex.matches(entry, "léna"))
        assertTrue(GlossaryIndex.matches(entry, "queen"))
        assertTrue(GlossaryIndex.matches(entry, "еле"))
        assertFalse(GlossaryIndex.matches(entry, "king"))
    }

    @Test
    fun `merge timestamp tie preserves missing translation from incoming entry`() {
        val local = listOf(GlossaryEntry(id = 4, bookId = 2, term = "Kuro", note = "hero", translation = null, updatedAt = 100))
        val incoming = listOf(GlossaryEntry(id = 99, bookId = 2, term = "Kuro", note = "ignored", translation = "Куро", updatedAt = 100))
        val merged = GlossaryIndex.merge(local, incoming).entries.single()
        assertEquals(4L, merged.id)
        assertEquals("hero", merged.note)
        assertEquals("Куро", merged.translation)
    }

    @Test
    fun `csv and tsv export and import round trip quotes commas newlines and honorifics`() {
        val entries = listOf(
            GlossaryEntry(
                term = "Lord \"A\", Jr.",
                translation = "Лорд, «А»",
                kind = GlossaryKind.CHARACTER,
                aliases = listOf("A", "Lord A"),
                note = "Line 1\nLine 2",
            ),
            GlossaryEntry(
                term = "-san",
                translation = "-сан",
                kind = GlossaryKind.HONORIFIC,
            ),
        )
        val csv = GlossaryIndex.exportDelimited(entries, ',')
        val fromCsv = GlossaryIndex.importAny(csv)
        assertEquals(2, fromCsv.size)
        assertEquals("Lord \"A\", Jr.", fromCsv[0].term)
        assertEquals("Лорд, «А»", fromCsv[0].translation)
        assertEquals(GlossaryKind.CHARACTER, fromCsv[0].kind)
        assertEquals(listOf("A", "Lord A"), fromCsv[0].aliases)
        assertEquals("Line 1\nLine 2", fromCsv[0].note)
        assertEquals(GlossaryKind.HONORIFIC, fromCsv[1].kind)
        assertEquals("-сан", fromCsv[1].translation)

        val tsv = GlossaryIndex.exportDelimited(entries, '\t')
        val fromTsv = GlossaryIndex.importAny(tsv)
        assertEquals(2, fromTsv.size)
        assertEquals(GlossaryKind.HONORIFIC, fromTsv[1].kind)
        assertEquals("Line 1\nLine 2", fromTsv[0].note)
    }
}
