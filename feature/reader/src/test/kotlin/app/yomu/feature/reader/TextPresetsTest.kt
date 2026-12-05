package app.yomu.feature.reader

import app.yomu.domain.model.TextReaderSettings
import org.junit.jupiter.api.Assertions.assertEquals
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
}
