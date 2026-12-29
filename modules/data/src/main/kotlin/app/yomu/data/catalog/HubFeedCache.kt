package app.yomu.data.catalog

import android.content.Context
import app.yomu.core.database.HubFeedCacheEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.data.source.SourceInfo
import app.yomu.source.SItem
import app.yomu.source.SourceCapabilities
import app.yomu.source.SourceContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Row key for a single shelf in Room and in memory. Does NOT include enabledSourceIds. */
data class HubShelfKey(
    val sourceId: Long,
    val browseTab: String,
    val configFingerprint: String = "",
)

/** In-memory representation of a cached hub shelf. */
data class HubCachedShelf(
    val items: List<SItem>,
    val fetchedAtMs: Long,
    val fromCache: Boolean,
)

/** Showcase-level key used to store/restore lightweight source metadata for cold-start frame 1. */
@Serializable
data class HubShowcaseKey(
    val contentPreference: String,
    val hideNsfwEffective: Boolean,
    val languages: List<String>,
    val hubContentFilter: String?,
)

@Serializable
data class CachedSourceMeta(
    val id: Long,
    val name: String,
    val lang: String,
    val content: String,
    val kind: String,
    val pinned: Boolean,
    val enabled: Boolean,
    val supportsPopular: Boolean,
    val supportsLatest: Boolean,
    val supportsSearch: Boolean,
    val configurable: Boolean = false,
    val isNsfw: Boolean = false,
    val logo: String? = null,
    val extensionPkg: String? = null,
    val extensionName: String? = null,
    val lastUsedAt: Long = 0,
    val webUrl: String? = null,
    val externalExtension: Boolean = false,
) {
    fun toSourceInfo(): SourceInfo = SourceInfo(
        id = id,
        name = name,
        lang = lang,
        content = runCatching { SourceContent.valueOf(content) }.getOrDefault(SourceContent.MANGA),
        kind = runCatching { SourceInfo.Kind.valueOf(kind) }.getOrDefault(SourceInfo.Kind.BUILT_IN),
        pinned = pinned,
        enabled = enabled,
        capabilities = SourceCapabilities(
            popular = supportsPopular,
            latest = supportsLatest,
            search = supportsSearch,
        ),
        configurable = configurable,
        extensionPkg = extensionPkg,
        lastUsedAt = lastUsedAt,
        extensionName = extensionName,
        isNsfw = isNsfw,
        logo = logo,
        webUrl = webUrl,
        externalExtension = externalExtension,
    )

    companion object {
        fun from(info: SourceInfo): CachedSourceMeta = CachedSourceMeta(
            id = info.id,
            name = info.name,
            lang = info.lang,
            content = info.content.name,
            kind = info.kind.name,
            pinned = info.pinned,
            enabled = info.enabled,
            supportsPopular = info.capabilities.popular,
            supportsLatest = info.capabilities.latest,
            supportsSearch = info.capabilities.search,
            configurable = info.configurable,
            isNsfw = info.isNsfw,
            logo = info.logo,
            extensionPkg = info.extensionPkg,
            extensionName = info.extensionName,
            lastUsedAt = info.lastUsedAt,
            webUrl = info.webUrl,
            externalExtension = info.externalExtension,
        )
    }
}

@Serializable
private data class HubSnapshotEnvelope(
    val key: HubShowcaseKey,
    val sources: List<CachedSourceMeta>,
    val savedAtMs: Long,
)

/**
 * Koin-scoped persistent stale-while-revalidate cache for Discover hub shelves and
 * cold-start source metadata. Kept as a DI singleton (never a Kotlin `object`) so tests stay isolated.
 */
class HubFeedCache(
    private val context: Context?,
    private val db: YomuDatabase?,
    private val onShelfPersisted: (suspend (HubShelfKey, List<SItem>, Long) -> Unit)? = null,
) {
    private val memory = ConcurrentHashMap<HubShelfKey, HubCachedShelf>()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }
    private val snapshotFile: File?
        get() = context?.filesDir?.let { File(it, SNAPSHOT_FILE_NAME) }

    fun getMemory(key: HubShelfKey): HubCachedShelf? = memory[key]

    fun putMemory(key: HubShelfKey, shelf: HubCachedShelf) {
        memory[key] = shelf
    }

    suspend fun hydrateFromDisk(): Int = withContext(Dispatchers.IO) {
        val dao = db?.hubFeedCache() ?: return@withContext 0
        val rows = runCatching { dao.all() }.getOrElse {
            Timber.w(it, "Failed to hydrate hub_feed_cache")
            return@withContext 0
        }
        var loaded = 0
        for (row in rows) {
            val items = runCatching { json.decodeFromString<List<SItem>>(row.itemsJson) }.getOrNull() ?: continue
            if (items.isEmpty()) continue
            val key = HubShelfKey(row.sourceId, row.browseTab, row.configFingerprint)
            if (memory.putIfAbsent(key, HubCachedShelf(items, row.fetchedAtMs, fromCache = true)) == null) {
                loaded++
            }
        }
        loaded
    }

    suspend fun persistShelf(
        key: HubShelfKey,
        items: List<SItem>,
        fetchedAtMs: Long,
        incognito: Boolean,
    ) {
        if (incognito) return
        val sanitized = items.map { item ->
            val desc = item.description
            if (desc != null && desc.length > MAX_DESCRIPTION_CHARS) {
                item.copy(description = desc.take(MAX_DESCRIPTION_CHARS))
            } else {
                item
            }
        }
        memory[key] = HubCachedShelf(sanitized, fetchedAtMs, fromCache = false)
        val dao = db?.hubFeedCache() ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = json.encodeToString(sanitized)
                dao.upsert(
                    HubFeedCacheEntity(
                        sourceId = key.sourceId,
                        browseTab = key.browseTab,
                        configFingerprint = key.configFingerprint,
                        itemsJson = payload,
                        fetchedAtMs = fetchedAtMs,
                    ),
                )
                onShelfPersisted?.invoke(key, sanitized, fetchedAtMs)
            }.onFailure { Timber.w(it, "Failed to persist hub shelf %s", key) }
        }
    }

    suspend fun loadSourceSnapshot(expectedKey: HubShowcaseKey? = null): List<SourceInfo> = withContext(Dispatchers.IO) {
        val file = snapshotFile ?: return@withContext emptyList()
        if (!file.isFile) return@withContext emptyList()
        val envelope = runCatching {
            json.decodeFromString<HubSnapshotEnvelope>(file.readText())
        }.getOrNull() ?: return@withContext emptyList()
        if (expectedKey != null && envelope.key != expectedKey) return@withContext emptyList()
        envelope.sources.map { it.toSourceInfo() }
    }

    suspend fun saveSourceSnapshot(
        key: HubShowcaseKey,
        sources: List<SourceInfo>,
        savedAtMs: Long,
        incognito: Boolean,
    ) {
        if (incognito || sources.isEmpty()) return
        withContext(Dispatchers.IO) {
            val file = snapshotFile ?: return@withContext
            runCatching {
                val envelope = HubSnapshotEnvelope(
                    key = key,
                    sources = sources.map(CachedSourceMeta::from),
                    savedAtMs = savedAtMs,
                )
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(json.encodeToString(envelope))
                if (!tmp.renameTo(file)) {
                    file.writeText(tmp.readText())
                    tmp.delete()
                }
            }.onFailure { Timber.w(it, "Failed to persist hub source snapshot") }
        }
    }

    suspend fun invalidateSource(sourceId: Long) {
        memory.keys.removeIf { it.sourceId == sourceId }
        val dao = db?.hubFeedCache() ?: return
        withContext(Dispatchers.IO) {
            runCatching { dao.deleteBySource(sourceId) }
        }
    }

    suspend fun invalidateAll() {
        memory.clear()
        withContext(Dispatchers.IO) {
            snapshotFile?.let { runCatching { it.delete() } }
            db?.hubFeedCache()?.let { dao -> runCatching { dao.deleteAll() } }
        }
    }

    companion object {
        const val MAX_DESCRIPTION_CHARS = 500
        private const val SNAPSHOT_FILE_NAME = "hub_snapshot_meta.json"
    }
}
