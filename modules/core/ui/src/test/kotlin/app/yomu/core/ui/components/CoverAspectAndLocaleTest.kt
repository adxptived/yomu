package app.yomu.core.ui.components

import androidx.core.os.LocaleListCompat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class CoverAspectAndLocaleTest {
    @BeforeEach
    @AfterEach
    fun resetState() {
        CoverAspectCache.clear()
        WebViewLocaleFix.applicationLocalesProvider = null
    }

    @Test
    fun coverAspectCacheRecordsValidRatiosAndDetectsPredominantlyWideSources() {
        CoverAspectCache.record("https://img.example/invalid1", Float.NaN, sourceId = 10L)
        CoverAspectCache.record("https://img.example/invalid2", -1f, sourceId = 10L)
        CoverAspectCache.record("   ", 1.5f, sourceId = 10L)
        assertNull(CoverAspectCache.ratioOf("https://img.example/invalid1"))
        assertFalse(CoverAspectCache.isPredominantlyWide(10L))

        CoverAspectCache.record("https://img.example/1.jpg", 1.45f, sourceId = 10L)
        CoverAspectCache.record("https://img.example/2.jpg", 1.50f, sourceId = 10L)
        assertFalse(CoverAspectCache.isPredominantlyWide(10L))

        CoverAspectCache.record("https://img.example/3.jpg", 1.30f, sourceId = 10L)
        assertTrue(CoverAspectCache.isPredominantlyWide(10L))
        assertEquals(1.45f, CoverAspectCache.ratioOf("https://img.example/1.jpg"))

        CoverAspectCache.record("https://img.example/p1.jpg", 0.7f, sourceId = 20L)
        CoverAspectCache.record("https://img.example/p2.jpg", 0.7f, sourceId = 20L)
        CoverAspectCache.record("https://img.example/p3.jpg", 1.4f, sourceId = 20L)
        assertFalse(CoverAspectCache.isPredominantlyWide(20L))

        CoverAspectCache.clear()
        assertFalse(CoverAspectCache.isPredominantlyWide(10L))
        assertNull(CoverAspectCache.ratioOf("https://img.example/1.jpg"))
    }

    @Test
    fun webViewLocaleFixDesiredLocalesReadsCustomApplicationProvider() {
        val ru = LocaleListCompat.forLanguageTags("ru-RU")
        WebViewLocaleFix.applicationLocalesProvider = { ru }
        assertEquals("ru-RU", WebViewLocaleFix.desiredLocales().toLanguageTags())
    }
}
