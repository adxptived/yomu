package app.yomu.data.source.lnreader

import android.content.Context
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class LnPluginManifest(
    val id: String,
    val name: String,
    val version: String = "",
    val language: String = "",
    val settings: Map<String, String> = emptyMap(),
)

data class LnPlugin(val manifest: LnPluginManifest, val directory: File)

/** File lifecycle for LNReader plugins; execution is deliberately delegated to a separate sandbox host. */
class LnPluginManager(context: Context, private val validator: suspend (String) -> Boolean) {
    private val root = File(context.applicationContext.filesDir, "lnplugins")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun code(pluginId: String): String {
        require(ID.matches(pluginId)) { "Invalid plugin id" }
        val dir = File(root, pluginId).canonicalFile
        require(dir.parentFile == root.canonicalFile) { "Invalid plugin directory" }
        return File(dir, "index.js").readText()
    }

    fun initialize(): List<LnPlugin> = root.listFiles()?.asSequence()
        ?.filter(File::isDirectory)
        ?.mapNotNull { dir ->
            runCatching {
                val manifest = File(dir, "plugin.json").takeIf(File::isFile)?.readText()?.let { json.decodeFromString<LnPluginManifest>(it) }
                if (manifest != null && File(dir, "index.js").isFile) LnPlugin(manifest, dir) else null
            }.getOrNull()
        }?.toList().orEmpty()

    fun parseRepositoryIndex(raw: String): List<LnPluginManifest> = LnRepositoryParser.parse(raw)

    suspend fun install(manifest: LnPluginManifest, source: String): LnPlugin {
        require(ID.matches(manifest.id)) { "Invalid plugin id" }
        require(source.length <= MAX_SOURCE_BYTES) { "Plugin is too large" }
        require(validator(source)) { "Plugin validation failed" }
        root.mkdirs()
        val dir = File(root, manifest.id).apply { mkdirs() }
        val jsTemp = File(dir, "index.js.new")
        val manifestTemp = File(dir, "plugin.json.new")
        jsTemp.writeText(source)
        manifestTemp.writeText(json.encodeToString(manifest))
        check(jsTemp.renameTo(File(dir, "index.js"))) { "Could not publish plugin code" }
        check(manifestTemp.renameTo(File(dir, "plugin.json"))) { "Could not publish plugin manifest" }
        return LnPlugin(manifest, dir)
    }

    fun settings(pluginId: String): Map<String, String> {
        require(ID.matches(pluginId)) { "Invalid plugin id" }
        val dir = File(root, pluginId).canonicalFile
        require(dir.parentFile == root.canonicalFile) { "Invalid plugin directory" }
        val file = File(dir, "settings.json")
        return if (file.isFile) runCatching { json.decodeFromString<Map<String, String>>(file.readText()) }.getOrDefault(emptyMap()) else emptyMap()
    }

    fun saveSettings(pluginId: String, values: Map<String, String>) {
        require(ID.matches(pluginId)) { "Invalid plugin id" }
        val dir = File(root, pluginId).canonicalFile
        require(dir.parentFile == root.canonicalFile) { "Invalid plugin directory" }
        dir.mkdirs()
        File(dir, "settings.json.new").writeText(json.encodeToString(values))
        check(File(dir, "settings.json.new").renameTo(File(dir, "settings.json"))) { "Could not publish plugin settings" }
    }

    fun remove(pluginId: String): Boolean {
        require(ID.matches(pluginId)) { "Invalid plugin id" }
        val dir = File(root, pluginId)
        return dir.canonicalFile.parentFile == root.canonicalFile && dir.canonicalFile.name == pluginId && dir.deleteRecursively()
    }

    companion object {
        private val ID = Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{1,63}")
        private const val MAX_SOURCE_BYTES = 2 * 1024 * 1024
    }
}
