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

    @Test fun catastrophicRegexIsBoundedWithoutHanging() {
        val evil = TtsRule("/(a+)+b/", "x")
        val input = "a".repeat(32) + "c"
        val start = System.nanoTime()
        val result = TtsRules.apply(input, listOf(evil))
        val elapsedMs = (System.nanoTime() - start) / 1_000_000L
        assertEquals(input, result.text)
        assertTrue(elapsedMs < 2_000L, "ReDoS budget took ${elapsedMs}ms")
    }
}
