package app.yomu.domain.reader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class TtsVoiceSlotsTest {
    @Test
    fun `normalizeLanguage keeps primary subtag and falls back to default`() {
        assertEquals("en", TtsVoiceSlots.normalizeLanguage("en-US"))
        assertEquals("ja", TtsVoiceSlots.normalizeLanguage("JA_jp"))
        assertEquals(TtsVoiceSlots.DEFAULT_LANGUAGE, TtsVoiceSlots.normalizeLanguage("   "))
        assertEquals(TtsVoiceSlots.DEFAULT_LANGUAGE, TtsVoiceSlots.normalizeLanguage(null))
    }

    @Test
    fun `decode and encode preserve ordered unique voices and tolerate legacy strings and invalid json`() {
        assertEquals(emptyMap<String, List<String>>(), TtsVoiceSlots.decode("not json"))
        val decoded = TtsVoiceSlots.decode("""{"EN_US":["v1","v2","v1"," "],"ja":"ja-x-local","invalid":42}""")
        assertEquals(listOf("v1", "v2"), decoded["en"])
        assertEquals(listOf("ja-x-local"), decoded["ja"])
        val encoded = TtsVoiceSlots.encode(decoded)
        assertEquals(decoded, TtsVoiceSlots.decode(encoded))
    }

    @Test
    fun `selectVoice promotes primary and keeps fallback while toggleVoice adds and removes slots`() {
        var slots = TtsVoiceSlots.toggleVoice(emptyMap(), "en-GB", "en-b")
        slots = TtsVoiceSlots.toggleVoice(slots, "en", "en-a")
        assertEquals(listOf("en-b", "en-a"), slots["en"])

        slots = TtsVoiceSlots.selectVoice(slots, "en", "en-a")
        assertEquals(listOf("en-a", "en-b"), slots["en"])

        slots = TtsVoiceSlots.toggleVoice(slots, "en", "en-b")
        assertEquals(listOf("en-a"), slots["en"])

        slots = TtsVoiceSlots.selectVoice(slots, "en", null)
        assertNull(slots["en"])
    }

    @Test
    fun `resolveVoice picks first available language slot then default then fallback`() {
        val slots = mapOf(
            "ja" to listOf("ja-missing", "ja-local"),
            "default" to listOf("def-voice"),
        )
        assertEquals("ja-local", TtsVoiceSlots.resolveVoice(slots, "ja-JP", setOf("ja-local", "def-voice"), "legacy"))
        assertEquals("def-voice", TtsVoiceSlots.resolveVoice(slots, "fr", setOf("def-voice", "legacy"), "legacy"))
        assertEquals("legacy", TtsVoiceSlots.resolveVoice(slots, "de", setOf("legacy"), "legacy"))
        assertEquals("ja-missing", TtsVoiceSlots.resolveVoice(slots, "ja", emptySet(), "legacy"))
        assertNull(TtsVoiceSlots.resolveVoice(slots, "ja", setOf("other"), "missing"))
    }
}
