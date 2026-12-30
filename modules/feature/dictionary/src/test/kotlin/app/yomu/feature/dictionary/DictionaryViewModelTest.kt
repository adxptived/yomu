package app.yomu.feature.dictionary

import app.yomu.core.common.UiState
import app.yomu.core.datastore.AppSettings
import app.yomu.data.dictionary.DictionaryRepository
import app.yomu.data.repository.WordRepositoryImpl
import app.yomu.domain.model.DictEntry
import app.yomu.domain.model.LookupResult
import app.yomu.domain.model.Word
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DictionaryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }
    private fun createVm(
        dict: DictionaryRepository,
        words: WordRepositoryImpl,
    ): DictionaryViewModel {
        every { dict.observeHistory() } returns flowOf(emptyList())
        every { dict.observeDictionaries() } returns flowOf(emptyList())
        every { words.observeDueCount(any()) } returns flowOf(0)
        every { words.observeCount() } returns flowOf(0)
        val settings = mockk<AppSettings>(relaxed = true)
        return DictionaryViewModel(dict, words, settings)
    }

    @Test
    fun `search emits data, empty, and error states and toggles saved word`() = runTest(dispatcher) {
        val dict = mockk<DictionaryRepository>()
        val words = mockk<WordRepositoryImpl>()
        val entry = DictEntry(
            headword = "book",
            reading = null,
            partOfSpeech = "noun",
            ipa = "/bʊk/",
            definitions = listOf("a written work"),
            examples = listOf("She read a book."),
            dictionary = "TestDict",
        )
        coEvery { dict.lookup("book") } returns LookupResult("book", "book", listOf(entry))
        coEvery { dict.lookup("unknown") } returns LookupResult("unknown", null, emptyList())
        coEvery { dict.lookup("boom") } throws IOException("offline")
        coEvery { words.find("book", null) } returns null
        coEvery { words.save(any()) } returns 42L
        coEvery { words.delete(listOf(42L)) } returns Unit

        val vm = createVm(dict, words)

        // Blank search is a no-op
        vm.search("   ")
        assertNull(vm.result.value)

        // Successful lookup
        vm.search("book")
        assertTrue(vm.result.value is UiState.Data)
        assertNull(vm.savedId.value)

        // Toggle save -> saves, then deletes
        vm.toggleSave()
        assertEquals(42L, vm.savedId.value)
        vm.toggleSave()
        assertNull(vm.savedId.value)
        coVerify(exactly = 1) { words.delete(listOf(42L)) }

        // Empty result
        vm.search("unknown")
        assertEquals(UiState.Empty, vm.result.value)

        // Error result
        vm.search("boom")
        assertTrue(vm.result.value is UiState.Error)

        // Changing query clears stale result
        vm.setQuery("next")
        assertNull(vm.result.value)
        assertNull(vm.savedId.value)
    }

    @Test
    fun `saveTranslatedWord updates existing word or inserts new one`() = runTest(dispatcher) {
        val dict = mockk<DictionaryRepository>()
        val words = mockk<WordRepositoryImpl>()
        val existing = Word(id = 7L, term = "cat", translation = "old", lang = "en")
        coEvery { words.find("cat", null) } returns existing
        coEvery { words.save(any()) } returns 7L

        val vm = createVm(dict, words)
        vm.saveTranslatedWord("  cat  ", "кот", "ru")

        coVerify(exactly = 1) {
            words.save(match { it.id == 7L && it.term == "cat" && it.translation == "кот" && it.lang == "en" })
        }
    }
}
