package app.yomu.feature.reader

import androidx.compose.ui.text.font.FontWeight
import app.yomu.domain.model.TextReaderSettings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TextPresetsTest {
    @Test
    fun `preset keeps background image and reader flags`() {
        val current = TextReaderSettings(backgroundImageUri = "content://reader/background", backgroundImageBlur = 0.6f, bionicReading = true, overscrollChapterPull = false)
        val updated = TextPresets.apply(current, TextReaderSettings(fontSizePercent = 140), withColors = true)
        assertEquals(current.backgroundImageUri, updated.backgroundImageUri)
        assertEquals(current.backgroundImageBlur, updated.backgroundImageBlur)
        assertEquals(current.bionicReading, updated.bionicReading)
        assertEquals(current.overscrollChapterPull, updated.overscrollChapterPull)
        assertEquals(140, updated.fontSizePercent)
    }

    @Test
    fun `formatBionicPreview preserves exact text offsets and raises bold weight`() {
        val sample = "Reading books quietly."
        val annotated400 = formatBionicPreview(sample, 400)
        val annotated700 = formatBionicPreview(sample, 700)

        assertEquals(sample, annotated400.text)
        assertEquals(sample.length, annotated400.length)
        assertEquals(3, annotated400.spanStyles.size)
        assertTrue(annotated400.spanStyles.all { it.item.fontWeight == FontWeight(700) })
        assertTrue(annotated700.spanStyles.all { it.item.fontWeight == FontWeight(900) })
    }
}
