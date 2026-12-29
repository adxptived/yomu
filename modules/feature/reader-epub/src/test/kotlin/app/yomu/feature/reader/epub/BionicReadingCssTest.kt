package app.yomu.feature.reader.epub

import app.yomu.domain.model.TextReaderSettings
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class BionicReadingCssTest {

    @Test
    fun `yomu-bio weight scales above body weight for high-weight contrast`() {
        val w400 = ReaderCss.build(TextReaderSettings(fontWeight = 400), emptyList(), 0xFF6750A4)
        val w500 = ReaderCss.build(TextReaderSettings(fontWeight = 500), emptyList(), 0xFF6750A4)
        val w700 = ReaderCss.build(TextReaderSettings(fontWeight = 700), emptyList(), 0xFF6750A4)

        assertTrue(w400.contains(".yomu-bio{font-weight:700!important;}"))
        assertTrue(w500.contains(".yomu-bio{font-weight:800!important;}"))
        assertTrue(w700.contains(".yomu-bio{font-weight:900!important;}"))
    }

    @Test
    fun `reader runtime wordAt aggregates across split bionic nodes and setConfig preserves selection`() {
        val js = listOf(
            File("src/main/assets/yomu/reader.js"),
            File("feature/reader-epub/src/main/assets/yomu/reader.js"),
        ).first { it.isFile }.readText()

        val wordAtStart = js.indexOf("function wordAt(x, y)")
        val wordAtEnd = js.indexOf("// ---------------------------------------------------------------- touch", wordAtStart)
        val wordAtBody = js.substring(wordAtStart, wordAtEnd)

        assertTrue(wordAtBody.contains("blockBounds(globalIdx)"))
        assertTrue(wordAtBody.contains("textBetween(bb.start, bb.end)"))
        assertTrue(wordAtBody.contains("rangeFor(start, end)"))

        val setConfigStart = js.indexOf("setConfig: function")
        val setConfigEnd = js.indexOf("setHighlights: function", setConfigStart)
        val setConfigBody = js.substring(setConfigStart, setConfigEnd)

        assertTrue(setConfigBody.contains("selectionInfo()"))
        assertTrue(setConfigBody.contains("select(prevSel.start, prevSel.end)"))
        assertTrue(setConfigBody.contains("drawAll()"))
    }
}
