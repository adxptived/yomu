package app.yomu.data.source.lnreader

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Parses the public LNReader plugins.min.json index without trusting optional fields. */
object LnRepositoryParser {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    fun parse(raw: String, repoBaseUrl: String? = null): List<LnPluginManifest> {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val entries = when (root) {
            is JsonArray -> root
            is JsonObject -> root["plugins"] as? JsonArray ?: root["sources"] as? JsonArray ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        val base = repoBaseUrl?.trim()?.toHttpUrlOrNull()
        val normalizedRepo = base?.toString().orEmpty()
        return entries.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = item.string("id") ?: item.string("slug") ?: return@mapNotNull null
            if (!isLnPluginId(id)) return@mapNotNull null
            val rawUrl = item.string("url") ?: item.string("path")
            val rawIcon = item.string("iconUrl") ?: item.string("icon")
            val rawSite = item.string("site")
            LnPluginManifest(
                id = id,
                name = item.string("name") ?: id,
                version = item.string("version") ?: "",
                language = item.string("lang") ?: item.string("language") ?: "",
                settings = emptyMap(),
                url = resolveSafeUrl(rawUrl, base),
                iconUrl = resolveSafeUrl(rawIcon, base),
                site = resolveSafeUrl(rawSite, base),
                sha256 = item.string("sha256")?.lowercase().orEmpty(),
                repoUrl = normalizedRepo,
                content = (item.string("content") ?: item.string("type") ?: "NOVEL").uppercase(),
            )
        }.distinctBy { it.id }
    }

    private fun resolveSafeUrl(candidate: String?, base: okhttp3.HttpUrl?): String {
        val raw = candidate?.trim()?.takeIf { it.isNotEmpty() } ?: return ""
        val resolved = if ("://" in raw || base == null) raw else base.resolve(raw)?.toString().orEmpty()
        return if (resolved.isNotBlank() && LnHttpBridge.isSafeUrl(resolved)) resolved else ""
    }

    private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
}
