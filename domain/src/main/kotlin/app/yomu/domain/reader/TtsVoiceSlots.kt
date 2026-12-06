package app.yomu.domain.reader

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.putJsonArray
import java.util.Locale

/** Per-language TTS voice preferences encoded in `AppSettings.ttsLanguageVoicesJson`. */
object TtsVoiceSlots {
    const val DEFAULT_LANGUAGE = "default"
    private val parser = Json { ignoreUnknownKeys = true; isLenient = true }

    fun normalizeLanguage(raw: String?): String {
        val primary = raw?.trim()?.lowercase(Locale.ROOT)?.substringBefore('-')?.substringBefore('_').orEmpty()
        return primary.ifBlank { DEFAULT_LANGUAGE }
    }

    fun decode(raw: String): Map<String, List<String>> {
        if (raw.isBlank()) return emptyMap()
        val obj = runCatching { parser.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, MutableList<String>>()
        obj.forEach { (rawKey, element) ->
            val key = normalizeLanguage(rawKey)
            val voices = when (element) {
                is JsonArray -> element.mapNotNull { item ->
                    (item as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)
                }
                is JsonPrimitive -> listOfNotNull(element.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf(String::isNotEmpty))
                else -> emptyList()
            }
            if (voices.isNotEmpty()) {
                val bucket = out.getOrPut(key) { mutableListOf() }
                voices.forEach { v -> if (v !in bucket) bucket += v }
            }
        }
        return out
    }

    fun encode(slots: Map<String, List<String>>): String {
        val merged = LinkedHashMap<String, MutableList<String>>()
        slots.forEach { (rawKey, rawVoices) ->
            val key = normalizeLanguage(rawKey)
            val bucket = merged.getOrPut(key) { mutableListOf() }
            rawVoices.map(String::trim).filter(String::isNotEmpty).forEach { v ->
                if (v !in bucket) bucket += v
            }
        }
        return buildJsonObject {
            merged.entries.sortedBy { it.key }.forEach { (key, list) ->
                if (list.isNotEmpty()) {
                    putJsonArray(key) { list.forEach { add(JsonPrimitive(it)) } }
                }
            }
        }.toString()
    }

    /** Promotes [voiceName] as the primary voice for [language], keeping any secondary fallback voices. */
    fun selectVoice(slots: Map<String, List<String>>, language: String?, voiceName: String?): Map<String, List<String>> {
        val key = normalizeLanguage(language)
        val next = LinkedHashMap(slots.mapValues { it.value.distinct() })
        val clean = voiceName?.trim()?.takeIf(String::isNotEmpty)
        if (clean == null) {
            next.remove(key)
        } else {
            next[key] = listOf(clean) + next[key].orEmpty().filterNot { it == clean }
        }
        return next.filterValues { it.isNotEmpty() }
    }

    /** Adds or removes [voiceName] in [language]'s ordered voice list. */
    fun toggleVoice(slots: Map<String, List<String>>, language: String?, voiceName: String): Map<String, List<String>> {
        val clean = voiceName.trim()
        if (clean.isEmpty()) return slots
        val key = normalizeLanguage(language)
        val next = LinkedHashMap(slots)
        val current = next[key].orEmpty()
        val updated = if (clean in current) current.filterNot { it == clean } else (current + clean).distinct()
        if (updated.isEmpty()) next.remove(key) else next[key] = updated
        return next
    }

    /** Resolves the best available voice for [language], checking language slots, default slot, then [fallbackVoice]. */
    fun resolveVoice(
        slots: Map<String, List<String>>,
        language: String?,
        availableVoices: Set<String>,
        fallbackVoice: String? = null,
    ): String? {
        val key = normalizeLanguage(language)
        val ordered = slots[key].orEmpty() + if (key != DEFAULT_LANGUAGE) slots[DEFAULT_LANGUAGE].orEmpty() else emptyList()
        if (availableVoices.isEmpty()) {
            return ordered.firstOrNull() ?: fallbackVoice?.trim()?.takeIf(String::isNotEmpty)
        }
        return ordered.firstOrNull { it in availableVoices } ?: fallbackVoice?.takeIf { it in availableVoices }
    }
}
