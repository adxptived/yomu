package app.yomu.feature.reader.epub

import app.yomu.domain.model.TocItem
import app.yomu.domain.reader.HeaderRedundancy
import kotlinx.coroutines.runBlocking
import org.jsoup.Jsoup
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ChapterHtmlHeaderCleanerTest {

    @Test
    fun `removes repeated headings and leading br lines without touching prose`() {
        val doc = Jsoup.parse(
            "<html><body><h1>Chapter 12</h1><h2>The Return</h2><p>First sentence here.</p></body></html>",
        )
        val changed = ChapterHtmlHeaderCleaner.clean(doc, "12", "The Return", HeaderRedundancy.BOTH)

        assertTrue(changed)
        assertEquals("First sentence here.", doc.body().text())
        assertTrue(doc.select("h1, h2").isEmpty())
    }

    @Test
    fun `trims redundant header lines separated by br inside first paragraph`() {
        val doc = Jsoup.parse(
            "<html><body><p>12<br/>The Return<br/>Body continues here.</p></body></html>",
        )
        val changed = ChapterHtmlHeaderCleaner.clean(doc, "12", "The Return", HeaderRedundancy.BOTH)

        assertTrue(changed)
        assertEquals("Body continues here.", doc.selectFirst("p")?.text())
    }

    @Test
    fun `never strips chapter down to an empty body`() {
        val doc = Jsoup.parse("<html><body><h1>The Return</h1></body></html>")
        val changed = ChapterHtmlHeaderCleaner.clean(doc, "12", "The Return", HeaderRedundancy.BOTH)

        assertFalse(changed)
        assertEquals("The Return", doc.body().text())
    }

    @Test
    fun `whole book builder cleans repeated chapter headers when enabled`() = runBlocking {
        val doc = object : TextDocument {
            override val title = "Book"
            override val language = "en"
            override val rtl = false
            override val chapterCount = 1
            override val toc = listOf(TocItem("The Return", 0))
            override fun chapterPath(index: Int) = "OEBPS/ch12.xhtml"
            override fun chapterIndexOf(path: String) = if (path == "OEBPS/ch12.xhtml") 0 else -1
            override fun chapterTitle(index: Int) = "The Return"
            override fun chapterNumber(index: Int) = "12"
            override fun weight(index: Int) = 100L
            override suspend fun chapterHtml(index: Int) =
                "<html><body><h1>Chapter 12</h1><h2>The Return</h2><p>Actual prose.</p></body></html>"
            override fun resource(path: String): ByteArray? = null
            override fun close() = Unit
        }

        val html = requireNotNull(BookHtml.build(doc, HeaderRedundancy.BOTH))
        assertFalse(html.contains("Chapter 12"), html)
        assertFalse(html.contains("<h2>The Return</h2>"), html)
        assertTrue(html.contains("Actual prose."), html)
    }
}
