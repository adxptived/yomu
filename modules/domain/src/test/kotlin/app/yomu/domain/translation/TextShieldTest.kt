package app.yomu.domain.translation

import app.yomu.domain.glossary.GlossaryKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class TextShieldTest {
    @Test
    fun `protects links before terms and restores altered markers`() {
        val shield = TextShield(listOf(ShieldTerm("example", "sample")))
        val protected = shield.protect("Visit https://example.org/example and example.")
        assertFalse(protected.maskedText.contains("example"))
        assertEquals("Visit https://example.org/example and sample.", shield.restore("Visit q z 0 z q and q z 1 z q.", protected))
    }

    @Test
    fun `respects Latin boundaries and matches CJK anywhere`() {
        val shield = TextShield(listOf(ShieldTerm("Ann", "A"), ShieldTerm("猫", "cat")))
        val protected = shield.protect("Ann Anna 黒猫")
        assertEquals("QZ0ZQ Anna 黒QZ1ZQ", protected.maskedText)
        assertEquals("A Anna 黒cat", shield.restore(protected.maskedText, protected))
    }

    @Test
    fun `custom honorific wins over built-in suffix`() {
        val name = ShieldTerm("Yuki", "Yuki", GlossaryKind.CHARACTER)
        val suffix = ShieldTerm("さん", "-custom", GlossaryKind.HONORIFIC)
        val shield = TextShield(listOf(name, suffix), retainHonorifics = true)
        val protected = shield.protect("Yukiさん")
        assertEquals("Yuki-custom", shield.restore(protected.maskedText, protected))
        assertEquals(shield.fingerprint(), TextShield(listOf(suffix, name), retainHonorifics = true).fingerprint())
        assertNotEquals(shield.fingerprint(), TextShield(listOf(name), retainHonorifics = true).fingerprint())
    }

    @Test
    fun `literal marker and private number survive round trip`() {
        val shield = TextShield(emptyList(), privacy = TranslationPrivacy(redactNumbers = true))
        val protected = shield.protect("QZ1ZQ 1234567")
        assertEquals("QZ0ZQ QZ1ZQ", protected.maskedText)
        assertEquals("QZ1ZQ 1234567", shield.restore(protected.maskedText, protected))
    }

    @Test
    fun `combined alternation matches longest overlapping terms`() {
        val shield = TextShield(
            listOf(
                ShieldTerm("Dark", "Shadow"),
                ShieldTerm("Dark Lord", "Overlord"),
                ShieldTerm("Lord", "Ruler"),
            ),
        )
        val protected = shield.protect("The Dark Lord met a Dark figure and a Lord.")
        assertEquals("The Overlord met a Shadow figure and a Ruler.", shield.restore(protected.maskedText, protected))
    }
}
