package app.yomu.feature.reader.epub

import app.yomu.domain.model.TextReaderSettings
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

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
}
