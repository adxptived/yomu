package app.yomu.data.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class PdfToEpubConverterTest {
    private fun line(text: String, top: Float, bottom: Float = top + 12f, left: Float = 50f, right: Float = 400f) =
        PdfLine(text = text, left = left, top = top, right = right, bottom = bottom)

    @Test
    fun `strips repeated headers joins cross-page paragraphs and splits by outline`() {
        val pages = listOf(
            PdfToEpubConverter.PageLines(
                listOf(
                    line("Running Book Header 1", 10f),
                    line("The adventure began on a cold winter mor-", 60f),
                    line("Footer Page 1", 760f),
                ),
                pageWidth = 500f,
            ),
            PdfToEpubConverter.PageLines(
                listOf(
                    line("Running Book Header 2", 10f),
                    line("ning when the wind howled through the pines.", 60f),
                    line("Footer Page 2", 760f),
                ),
                pageWidth = 500f,
            ),
            PdfToEpubConverter.PageLines(
                listOf(
                    line("Running Book Header 3", 10f),
                    line("Chapter Two opens with a bright sunrise.", 60f),
                    line("Footer Page 3", 760f),
                ),
                pageWidth = 500f,
            ),
            PdfToEpubConverter.PageLines(
                listOf(
                    line("Running Book Header 4", 10f),
                    line("Everyone gathered in the courtyard.", 60f),
                    line("Footer Page 4", 760f),
                ),
                pageWidth = 500f,
            ),
        )

        val out = ByteArrayOutputStream()
        val chapters = PdfToEpubConverter.convert(
            pages = pages,
            meta = EpubMeta(title = "Reflowed Book", authors = listOf("Jane Doe")),
            out = out,
            outline = listOf(
                PdfToEpubConverter.OutlineChapter("Chapter 1", startPage = 0),
                PdfToEpubConverter.OutlineChapter("Chapter 2", startPage = 2),
            ),
        )
        assertEquals(2, chapters)

        val contents = HashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                if (e.name.endsWith(".xhtml")) contents[e.name] = zis.readBytes().decodeToString()
            }
        }
        val ch1 = contents["OEBPS/text/ch0001.xhtml"]!!
        assertTrue(ch1.contains("cold winter morning when the wind howled"))
        assertFalse(ch1.contains("Running Book Header"))
        assertFalse(ch1.contains("Footer Page"))

        val ch2 = contents["OEBPS/text/ch0002.xhtml"]!!
        assertTrue(ch2.contains("Chapter Two opens"))
        assertTrue(ch2.contains("courtyard"))
    }

    @Test
    fun `throws ScannedPdfException when no text layer exists`() {
        val emptyPages = listOf(PdfToEpubConverter.PageLines(emptyList(), 500f))
        val err = runCatching {
            PdfToEpubConverter.convert(emptyPages, EpubMeta(title = "Scan"), ByteArrayOutputStream())
        }.exceptionOrNull()
        assertTrue(err is ScannedPdfException)
    }
}
