package app.yomu.feature.reader.pdf

import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PdfReflowHighlightTest {

    private val bg = Color(0x55FFD54F)
    private val fg = Color(0xFF111111)

    @Test
    fun `highlights exact sentence match inside paragraph`() {
        val paragraph = "First sentence here. Active TTS sentence! Last sentence."
        val result = highlightReflowParagraph(paragraph, "Active TTS sentence!", bg, fg)

        assertEquals(paragraph, result.text)
        assertEquals(1, result.spanStyles.size)
        val span = result.spanStyles.single()
        assertEquals("Active TTS sentence!", paragraph.substring(span.start, span.end))
        assertEquals(bg, span.item.background)
        assertEquals(fg, span.item.color)
    }

    @Test
    fun `highlights match across line breaks using whitespace normalization`() {
        val paragraph = "Lead in.\nActive\n  TTS\tsentence!\nTrail out."
        val result = highlightReflowParagraph(paragraph, "active tts sentence!", bg, fg)

        assertEquals(1, result.spanStyles.size)
        val span = result.spanStyles.single()
        assertEquals("Active\n  TTS\tsentence!", paragraph.substring(span.start, span.end))
    }

    @Test
    fun `returns plain annotated string when sentence is blank or absent`() {
        val paragraph = "Only unrelated text here."
        assertTrue(highlightReflowParagraph(paragraph, null, bg, fg).spanStyles.isEmpty())
        assertTrue(highlightReflowParagraph(paragraph, "   ", bg, fg).spanStyles.isEmpty())
        assertTrue(highlightReflowParagraph(paragraph, "Missing phrase", bg, fg).spanStyles.isEmpty())
    }
}
