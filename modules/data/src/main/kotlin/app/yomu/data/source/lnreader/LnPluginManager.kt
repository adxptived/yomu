package app.yomu.data.source.lnreader

import android.content.Context
import android.util.AtomicFile
import app.yomu.data.importing.readBounded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

@Serializable
data class LnPluginManifest(
    val id: String,
    val name: String,
    val version: String = "",
    val language: String = "",
    val settings: Map<String, String> = emptyMap(),
    val url: String = "",
    val iconUrl: String = "",
    val site: String = "",
    val sha256: String = "",
    val repoUrl: String = "",
    /** Content type served by this JS plugin: NOVEL (default LNReader), BOOK, AUDIO, or MANGA. */
    val content: String = "NOVEL",
) {
    fun sourceContent(): app.yomu.source.SourceContent = when (content.trim().uppercase()) {
        "BOOK", "BOOKS" -> app.yomu.source.SourceContent.BOOK
        "AUDIO", "AUDIOBOOK", "AUDIOBOOKS" -> app.yomu.source.SourceContent.AUDIO
        "MANGA", "COMIC", "COMICS" -> app.yomu.source.SourceContent.MANGA
        else -> app.yomu.source.SourceContent.NOVEL
    }
}

data class LnPlugin(val manifest: LnPluginManifest, val directory: File)

/** Stores code and metadata as an immutable revision behind a single atomic pointer. */
class LnPluginManager(
    context: Context,
    private val httpBridge: LnHttpBridge? = null,
    private val validator: suspend (String) -> Boolean,
) {
    private val root = File(context.applicationContext.filesDir.canonicalFile, "lnplugins")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _plugins = MutableStateFlow<List<LnPlugin>>(emptyList())
    val plugins: StateFlow<List<LnPlugin>> = _plugins.asStateFlow()

    init {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
            _plugins.value = initialize()
        }
    }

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

    private data class CachedRepoIndex(val plugins: List<LnPluginManifest>, val fetchedAtMs: Long)
    private val repoIndexCache = java.util.concurrent.ConcurrentHashMap<String, CachedRepoIndex>()

    fun parseRepositoryIndex(raw: String, repoBaseUrl: String? = null): List<LnPluginManifest> =
        LnRepositoryParser.parse(raw, repoBaseUrl = repoBaseUrl)

    suspend fun fetchRepositoryIndex(repoUrl: String, force: Boolean = false): List<LnPluginManifest> {
        val bridge = requireNotNull(httpBridge) { "LN HTTP bridge is not configured" }
        LnHttpBridge.validateUrl(repoUrl)
        val now = System.currentTimeMillis()
        if (!force) {
            repoIndexCache[repoUrl]?.takeIf { now - it.fetchedAtMs < REPO_CACHE_TTL_MS }?.let { return it.plugins }
        }
        val raw = bridge.fetchText(repoUrl)
        val parsed = LnRepositoryParser.parse(raw, repoBaseUrl = repoUrl)
        repoIndexCache[repoUrl] = CachedRepoIndex(parsed, now)
        return parsed
    }

    suspend fun installFromUrl(
        manifest: LnPluginManifest,
        onProgress: (Float?) -> Unit = {},
    ): LnPlugin = withContext(Dispatchers.IO) {
        val bridge = requireNotNull(httpBridge) { "LN HTTP bridge is not configured" }
        require(isLnPluginId(manifest.id)) { "Invalid plugin id" }
        require(manifest.url.isNotBlank()) { "Plugin download URL is missing" }
        LnHttpBridge.validateUrl(manifest.url)

        onProgress(0.2f)
        val bytes = bridge.fetchBytes(manifest.url, maxBytes = MAX_SOURCE_BYTES)
        onProgress(0.6f)

        val expectedHash = manifest.sha256.trim().lowercase()
        if (expectedHash.isNotEmpty()) {
            val actualHash = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            if (actualHash != expectedHash) {
                throw SecurityException("Plugin checksum mismatch")
            }
        }

        onProgress(0.85f)
        val installed = install(manifest, bytes.decodeToString())
        onProgress(1.0f)
        installed
    }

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
            directory.child("current").writeAtomically(".current-", revision.name.encodeToByteArray())
        } catch (failure: Exception) {
            revision.deleteRecursively()
            throw failure
        }
        directory.listFiles().orEmpty().forEach { previous ->
            if (previous != revision && REVISION_NAME.matches(previous.name) && previous.canonicalFile == previous) {
                previous.deleteRecursively()
            }
        }
        _plugins.value = initialize()
        return LnPlugin(manifest, revision)
    }

    @Synchronized
    fun settings(pluginId: String): Map<String, String> = readMapFile(pluginId, "settings.json")

    @Synchronized
    fun saveSettings(pluginId: String, values: Map<String, String>) {
        writeMapFile(pluginId, "settings.json", values, ".settings-")
        _plugins.value = initialize()
    }

    /** Plugin runtime state storage (`@libs/storage` session/state namespace). */
    @Synchronized
    fun stateStorage(pluginId: String): Map<String, String> = readMapFile(pluginId, "state.json")

    @Synchronized
    fun saveStateStorage(pluginId: String, values: Map<String, String>) {
        writeMapFile(pluginId, "state.json", values, ".state-")
    }

    /** Plugin WebView login storage (`@libs/storage` web namespace). */
    @Synchronized
    fun webStorage(pluginId: String): Map<String, String> = readMapFile(pluginId, "web.json")

    @Synchronized
    fun saveWebStorage(pluginId: String, values: Map<String, String>) {
        writeMapFile(pluginId, "web.json", values, ".web-")
    }

    /** Merge each operation with the latest map, even when two pages load concurrently. */
    @Synchronized
    internal fun mutateStorage(plugin: LnPlugin, namespace: String, op: String, key: String, value: kotlinx.serialization.json.JsonElement?) {
        val id = plugin.manifest.id
        check(activeDirectory(pluginDirectory(id)) == plugin.directory) { "Plugin revision changed" }
        val file = when (namespace) {
            "db" -> "settings.json"
            "state" -> "state.json"
            "web" -> "web.json"
            else -> error("Unknown storage namespace")
        }
        val values = readMapFile(id, file).toMutableMap()
        when (op) {
            "clear" -> values.clear()
            "delete" -> values.remove(key)
            "set" -> values[key] = if (namespace == "db" && value is kotlinx.serialization.json.JsonPrimitive) value.content else value.toString()
            else -> error("Unknown storage operation")
        }
        writeMapFile(id, file, values, ".storage-")
    }

    private fun readMapFile(pluginId: String, fileName: String): Map<String, String> {
        val file = AtomicFile(pluginDirectory(pluginId).child(fileName))
        return runCatching {
            file.openRead().use { json.decodeFromString<Map<String, String>>(it.readBounded(MAX_METADATA_BYTES).decodeToString()) }
        }.getOrDefault(emptyMap())
    }

    private fun writeMapFile(pluginId: String, fileName: String, values: Map<String, String>, tmpPrefix: String) {
        val directory = pluginDirectory(pluginId)
        require(activeDirectory(directory).child("index.js").isFile) { "Plugin is not installed" }
        val bytes = json.encodeToString(values).encodeToByteArray()
        require(bytes.size <= MAX_METADATA_BYTES) { "Plugin storage is too large" }
        directory.child(fileName).writeAtomically(tmpPrefix, bytes)
    }

    @Synchronized
    fun remove(pluginId: String): Boolean {
        val removed = pluginDirectory(pluginId).deleteRecursively()
        _plugins.value = initialize()
        return removed
    }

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

    private fun File.writeAtomically(prefix: String, bytes: ByteArray) {
        val parent = parentFile?.apply { mkdirs() } ?: error("Missing parent directory")
        val next = Files.createTempFile(parent.toPath(), prefix, ".tmp")
        try {
            next.toFile().writeDurably(bytes)
            try {
                Files.move(next, toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(next, toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(next)
        }
    }

    private companion object {
        const val REVISION_PREFIX = "revision-"
        val REVISION_NAME = Regex("${REVISION_PREFIX}[A-Za-z0-9._-]+")
        const val MAX_SOURCE_BYTES = 2L * 1024 * 1024
        const val MAX_METADATA_BYTES = 64L * 1024
        const val REPO_CACHE_TTL_MS = 15L * 60_000L
    }
}

private val PLUGIN_ID = Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{1,63}")
internal fun isLnPluginId(id: String): Boolean = PLUGIN_ID.matches(id)
