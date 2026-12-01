package app.yomu.data.translation

import app.yomu.domain.translation.TranslationException
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class BookTranslationModelTest {
    private val service = mockk<TranslationService>()
    private val translator = BookTranslator(mockk(), mockk(), service, mockk())

    @Test
    fun modelCheckFailureReachesTheCaller() = runBlocking {
        val failure = TranslationException("Model check failed", TranslationException.Kind.MODEL_CHECK_FAILED)
        coEvery { service.translate(any(), null, "en", "mlkit") } throws failure
        val doc = Jsoup.parse("<p>Ein Buch</p>")

        val result = runCatching { translator.translateDocument(doc, "en", false, "mlkit") }

        assertSame(failure, result.exceptionOrNull())
        assertEquals("Ein Buch", doc.selectFirst("p")?.text())
    }

    @Test
    fun cancellationReachesTheCaller() = runBlocking {
        val cancellation = CancellationException("Stopped")
        coEvery { service.translate(any(), null, "en", "mlkit") } throws cancellation
        val doc = Jsoup.parse("<p>Ein Buch</p>")

        val result = runCatching { translator.translateDocument(doc, "en", false, "mlkit") }

        assertSame(cancellation, result.exceptionOrNull())
    }
}
