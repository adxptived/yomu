package app.yomu.feature.translator

import app.yomu.core.common.UiState
import app.yomu.data.glossary.GlossaryRepository
import app.yomu.data.translation.TranslationService
import app.yomu.domain.translation.TranslationResult
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationViewModelTest {
    @Test
    fun `clear and language changes cancel slow translations and glossary failures are retryable`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val slow = CompletableDeferred<TranslationResult>()
            val expected = TranslationResult("text", "result", "de", "en", "test")
            val service = mockk<TranslationService>()
            every { service.engines } returns emptyList()
            coEvery { service.targetLanguage() } returns "en"
            coEvery { service.translate("text", null, "en", null, any()) } coAnswers { slow.await() }
            coEvery { service.translate("text", "de", "en", null, any()) } returns expected
            val settings = mockk<app.yomu.core.datastore.AppSettings>(relaxed = true)
            coEvery { settings.translationContext.get() } returns ""
            val glossary = mockk<GlossaryRepository>()
            coEvery { glossary.shieldRules(null) } returns emptyList()
            val vm = TranslationViewModel(service, settings, mockk(), glossary)
            vm.start("text")
            assertEquals(UiState.Loading, vm.state.value.result)
            vm.start(" ")
            assertEquals(UiState.Empty, vm.state.value.result)
            vm.start("text")
            coEvery { glossary.shieldRules(null) } throws java.io.IOException("offline")
            vm.setFrom("de")
            assertTrue(vm.state.value.result is UiState.Error)
            coEvery { glossary.shieldRules(null) } returns emptyList()
            vm.retry()
            slow.complete(expected.copy(translated = "stale"))
            assertEquals(UiState.Data(expected), vm.state.value.result)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
