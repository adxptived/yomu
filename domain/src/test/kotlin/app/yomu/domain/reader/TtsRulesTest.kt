package app.yomu.domain.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TtsRulesTest {
    @Test fun wholeWordDoesNotChangeLargerWords() {
        val result = TtsRules.apply("cat scatter CAT", listOf(TtsRule("cat", "dog")))
        assertEquals("dog scatter dog", result.text)
    }

    @Test fun regexAndInvalidRegexAreSafe() {
        assertEquals("one two", TtsRules.apply("one 123", listOf(TtsRule("/\\d+/", "two"))).text)
        val invalid = TtsRule("/[/", "x")
        assertFalse(TtsRules.isValid(invalid))
        assertEquals("one", TtsRules.apply("one", listOf(invalid)).text)
    }

    @Test fun skipReturnsEmptyWithoutThrowing() {
        val result = TtsRules.apply("[note]", listOf(TtsRule("[note]", isSkip = true, wholeWord = false)))
        assertTrue(result.skipped)
        assertEquals("", result.text)
    }
}
