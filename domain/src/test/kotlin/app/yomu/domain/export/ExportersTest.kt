package app.yomu.domain.export

import app.yomu.domain.model.Word
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExportersTest {
    @Test
    fun interruptedProviderNeverEntersWriterAndRetryCleansUp(@org.junit.jupiter.api.io.TempDir cache: java.io.File) {
        val broken = object : java.io.InputStream() {
            var offset = 0
            override fun read(): Int = "cat,dog\n".getOrNull(offset++)?.code ?: throw java.io.IOException("offline")
        }
        org.junit.jupiter.api.assertThrows<java.io.IOException> {
            kotlinx.coroutines.runBlocking { withCsvImport(cache, { broken }) { error("premature write") } }
        }
        assertTrue(cache.list()!!.isEmpty())
        val word = kotlinx.coroutines.runBlocking {
            withCsvImport(cache, { "cat,dog".byteInputStream() }) { WordExporter.importCsv(it).single() }
        }
        assertEquals("cat", word.term)
        assertTrue(cache.list()!!.isEmpty())
    }

    @Test
    fun streamBoundaryAndTruncation() {
        val csv = "\uFEFFword,translation\r\nbook,\"one,\n\"\"two\"\"\""
        val size = csv.toByteArray().size
        val words = ImportInput(csv.byteInputStream(), size).reader().use { WordExporter.importCsv(it).toList() }
        assertEquals("one,\n\"two\"", words.single().translation)
        org.junit.jupiter.api.assertThrows<java.io.IOException> {
            ImportInput((csv + "x").byteInputStream(), size).reader().use { WordExporter.importCsv(it).toList() }
        }
        org.junit.jupiter.api.assertThrows<java.io.IOException> { Csv.parse(csv.dropLast(1)) }
    }

    @Test
    fun `csv quoting roundtrip`() {
        val cells = listOf("plain", "with, comma", "with \"quotes\"", "multi\nline", "")
        val line = cells.joinToString(",") { Csv.quote(it) }
        assertEquals(listOf(cells), Csv.parse(line + "\r\n"))
        assertEquals(listOf(listOf("a", "b")), Csv.parse("\uFEFFa,b\n\n"))
    }

    @Test
    fun `word csv export can be imported back`() {
        val words = listOf(
            Word(term = "cat", translation = "кошка", context = "The cat, \"Tom\", slept.", lang = "en", tags = listOf("animals", "a1")),
            Word(term = "dog", definition = "a domestic animal"),
        )
        val imported = WordExporter.importCsv(WordExporter.export(words, WordFormat.CSV))
        assertEquals(2, imported.size)
        assertEquals("кошка", imported[0].translation)
        assertEquals("The cat, \"Tom\", slept.", imported[0].context)
        assertEquals(listOf("animals", "a1"), imported[0].tags)
        assertEquals("en", imported[0].lang)
        assertEquals("a domestic animal", imported[1].definition)
    }

    @Test
    fun `headerless csv is read as word, translation, context`() {
        val imported = WordExporter.importCsv("hund,собака,Der Hund bellt\n")
        assertEquals(1, imported.size)
        assertEquals("hund", imported[0].term)
        assertEquals("собака", imported[0].translation)
        assertEquals("Der Hund bellt", imported[0].context)
    }

    @Test
    fun `quizlet json and markdown word exports`() {
        val words = listOf(Word(term = "cat", translation = "кошка", definition = "a pet", context = "a | cat", bookTitle = "B"))
        assertEquals("cat\tкошка; a pet\n", WordExporter.export(words, WordFormat.QUIZLET))
        val json = WordExporter.export(words, WordFormat.JSON)
        assertTrue(json.contains("\"word\": \"cat\"") && json.contains("\"translation\": \"кошка\""))
        val md = WordExporter.export(words, WordFormat.MARKDOWN).lines()
        assertEquals("| **cat** | кошка; a pet | a \\| cat | B |", md[2])
    }

    @Test
    fun `anki deck notes escape html and bold the word`() {
        val deck = WordExporter.ankiDeck(listOf(Word(term = "a<b", translation = "x", context = "say A<B now", tags = listOf("my tag"))))
        val note = deck.notes.single()
        assertEquals(listOf("a&lt;b", "x", "say <b>A&lt;B</b> now", ""), note.fields)
        assertEquals(listOf("my_tag", "yomu"), note.tags)
        assertEquals(deck.type.fields.size, note.fields.size)
    }

    @Test
    fun `anki export has header and tags`() {
        val tsv = WordExporter.export(listOf(Word(term = "cat", translation = "кошка", context = "a cat")), WordFormat.ANKI_TSV)
        assertTrue(tsv.startsWith("#separator:tab"))
        assertTrue(tsv.contains("cat\tкошка<br><i>a <b>cat</b></i>\tyomu"))
    }

    @Test
    fun `readwise csv parsing`() {
        val csv = "Highlight,Title,Author,URL,Note,Location,Date\n\"Quote, with comma\",Book,Me,,My note,500,2024-01-01T00:00:00Z\n"
        val h = AnnotationExporter.parseReadwiseCsv(csv).single()
        assertEquals("Quote, with comma", h.text)
        assertEquals("Book", h.title)
        assertEquals("My note", h.note)
        assertEquals(0.5f, h.location)
    }
}
