package app.yomu.data.source.lnreader

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Parses the public LNReader plugins.min.json index without trusting optional fields. */
object LnRepositoryParser {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    fun parse(raw: String): List<LnPluginManifest> {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val entries = when (root) {
            is JsonArray -> root
            is JsonObject -> root["plugins"] as? JsonArray ?: root["sources"] as? JsonArray ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        return entries.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = item.string("id") ?: item.string("slug") ?: return@mapNotNull null
            if (!id.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{1,63}"))) return@mapNotNull null
            LnPluginManifest(
                id = id,
                name = item.string("name") ?: id,
                version = item.string("version") ?: "",
                language = item.string("lang") ?: item.string("language") ?: "",
                settings = emptyMap(),
            )
        }.distinctBy { it.id }
    }

    private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
}
