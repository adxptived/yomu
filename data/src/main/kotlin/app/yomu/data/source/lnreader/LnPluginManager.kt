package app.yomu.data.source.lnreader

import android.content.Context
import android.util.AtomicFile
import app.yomu.data.importing.readBounded
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/** Stores code and metadata as an immutable revision behind a single atomic pointer. */
class LnPluginManager(context: Context, private val validator: suspend (String) -> Boolean) {
    private val root = File(context.applicationContext.filesDir.canonicalFile, "lnplugins")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Synchronized
    fun code(pluginId: String): String = activeDirectory(pluginDirectory(pluginId))
        .child("index.js").inputStream().use { it.readBounded(MAX_SOURCE_BYTES).decodeToString() }

    /** Scan metadata only. The JS runtime is not started, and index.js is never read here. */
    @Synchronized
    fun initialize(): List<LnPlugin> = root.listFiles().orEmpty().sortedBy { it.name }.mapNotNull { candidate ->
        if (!candidate.isDirectory || !isLnPluginId(candidate.name)) return@mapNotNull null
        runCatching {
            val directory = activeDirectory(pluginDirectory(candidate.name))
            val manifest = directory.child("plugin.json").inputStream().use {
                json.decodeFromString<LnPluginManifest>(it.readBounded(MAX_METADATA_BYTES).decodeToString())
            }
            if (manifest.id == candidate.name && directory.child("index.js").isFile) LnPlugin(manifest, directory) else null
        }.getOrNull()
    }

    fun parseRepositoryIndex(raw: String): List<LnPluginManifest> = LnRepositoryParser.parse(raw)

    suspend fun install(manifest: LnPluginManifest, source: String): LnPlugin = withContext(Dispatchers.IO) {
        require(isLnPluginId(manifest.id)) { "Invalid plugin id" }
        val code = source.encodeToByteArray()
        val metadata = json.encodeToString(manifest).encodeToByteArray()
        require(code.size <= MAX_SOURCE_BYTES && metadata.size <= MAX_METADATA_BYTES) { "Plugin is too large" }
        require(validator(source)) { "Plugin validation failed" }
        publish(manifest, code, metadata)
    }

    @Synchronized
    private fun publish(manifest: LnPluginManifest, source: ByteArray, metadata: ByteArray): LnPlugin {
        val directory = pluginDirectory(manifest.id).apply { mkdirs() }
        val revision = Files.createTempDirectory(directory.toPath(), REVISION_PREFIX).toFile()
        try {
            revision.child("index.js").writeDurably(source)
            revision.child("plugin.json").writeDurably(metadata)
            val pointer = directory.child("current").toPath()
            val next = Files.createTempFile(directory.toPath(), ".current-", ".new")
            try {
                next.toFile().writeDurably(revision.name.encodeToByteArray())
                Files.move(next, pointer, java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(next)
            }
        } catch (failure: Exception) {
            revision.deleteRecursively()
            throw failure
        }
        directory.listFiles().orEmpty().forEach { previous ->
            if (previous != revision && REVISION_NAME.matches(previous.name) && previous.canonicalFile == previous) {
                previous.deleteRecursively()
            }
        }
        return LnPlugin(manifest, revision)
    }

    @Synchronized
    fun settings(pluginId: String): Map<String, String> {
        val file = AtomicFile(pluginDirectory(pluginId).child("settings.json"))
        return runCatching {
            file.openRead().use { json.decodeFromString<Map<String, String>>(it.readBounded(MAX_METADATA_BYTES).decodeToString()) }
        }.getOrDefault(emptyMap())
    }

    @Synchronized
    fun saveSettings(pluginId: String, values: Map<String, String>) {
        val directory = pluginDirectory(pluginId)
        require(activeDirectory(directory).child("index.js").isFile) { "Plugin is not installed" }
        val bytes = json.encodeToString(values).encodeToByteArray()
        require(bytes.size <= MAX_METADATA_BYTES) { "Plugin settings are too large" }
        AtomicFile(directory.child("settings.json")).write(bytes)
    }

    @Synchronized
    fun remove(pluginId: String): Boolean = pluginDirectory(pluginId).deleteRecursively()

    private fun pluginDirectory(pluginId: String): File {
        require(isLnPluginId(pluginId)) { "Invalid plugin id" }
        require(root.canonicalFile == root) { "Invalid plugin root" }
        return root.child(pluginId)
    }

    private fun activeDirectory(directory: File): File {
        val pointer = AtomicFile(directory.child("current"))
        val name = try {
            pointer.openRead().use { it.readBounded(128).decodeToString() }
        } catch (_: FileNotFoundException) {
            return directory // Previous installs wrote the two files at the plugin root.
        }
        require(REVISION_NAME.matches(name)) { "Invalid plugin revision" }
        return directory.child(name)
    }

    private fun File.child(name: String): File = File(this, name).also {
        require(it.canonicalFile == it) { "Invalid plugin path" }
    }

    private fun File.writeDurably(bytes: ByteArray) = outputStream().use { stream ->
        stream.write(bytes)
        stream.fd.sync()
    }

    private fun AtomicFile.write(bytes: ByteArray) {
        val stream = startWrite()
        try {
            stream.write(bytes)
            finishWrite(stream)
        } catch (failure: Exception) {
            failWrite(stream)
            throw failure
        }
    }

    private companion object {
        const val REVISION_PREFIX = "revision-"
        val REVISION_NAME = Regex("${REVISION_PREFIX}[A-Za-z0-9._-]+")
        const val MAX_SOURCE_BYTES = 2L * 1024 * 1024
        const val MAX_METADATA_BYTES = 64L * 1024
    }
}

private val PLUGIN_ID = Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{1,63}")
internal fun isLnPluginId(id: String): Boolean = PLUGIN_ID.matches(id)
