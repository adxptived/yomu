package app.yomu.feature.reader

import app.yomu.domain.model.ReaderTheme
import app.yomu.domain.model.TextReaderSettings
import app.yomu.feature.reader.epub.ReaderCss
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelReaderCssTest {
    @Test
    fun darkModePreservesStatusCardsAndAutoTintsDarkOrnaments() {
        val css = ReaderCss.build(
            TextReaderSettings(theme = ReaderTheme.BLACK, publisherStyles = false),
            customFonts = emptyList(),
            accent = 0xFF8F7BD6,
        )
        assertTrue(css.contains(":not(.yomu-status-card)"))
        assertTrue(css.contains("img.yomu-dark-ornament{filter:invert(.92)"))
        assertTrue(css.contains("svg.yomu-dark-ornament"))
    }

    @Test
    fun customCssIsAppendedAndSanitizedAgainstStyleEscapeAndImports() {
        val css = ReaderCss.build(
            TextReaderSettings(
                customCss = "@import url('https://evil.example/x.css'); </style><script>alert(1)</script> p { letter-spacing: 0.02em; }",
            ),
            customFonts = emptyList(),
            accent = 0xFF6750A4,
        )
        assertFalse(css.contains("@import", ignoreCase = true))
        assertFalse(css.contains("</style", ignoreCase = true))
        assertTrue(css.contains("letter-spacing: 0.02em;"))
    }
}
