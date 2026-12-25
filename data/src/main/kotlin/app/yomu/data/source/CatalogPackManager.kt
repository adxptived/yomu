package app.yomu.data.source

import app.yomu.core.database.ExtensionRepoEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.data.audio.AudioSubscriptionRepository
import app.yomu.data.importing.readBounded
import app.yomu.source.SourceContent
import app.yomu.source.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.IOException

enum class CatalogPackProtocol { OPDS, RSS }

data class CatalogPackEntry(
    val id: String,
    val name: String,
    val lang: String,
    val content: SourceContent,
    val protocol: CatalogPackProtocol,
    val url: String,
    val description: String? = null,
    val requiresAuth: Boolean = false,
)

data class CatalogPack(
    val url: String,
    val name: String,
    val website: String? = null,
    val description: String? = null,
    val entries: List<CatalogPackEntry>,
)

data class CatalogPackRepoState(
    val url: String,
    val name: String,
    val website: String? = null,
    val addedAt: Long,
    val entryCount: Int? = null,
    val error: String? = null,
)

data class AvailablePackEntry(
    val repoUrl: String,
    val repoName: String,
    val entry: CatalogPackEntry,
)

/**
 * Parses lightweight `yomu-catalog-pack-v1` JSON repositories containing curated OPDS catalogs and RSS podcast feeds
 * so users can install legal book and audiobook catalogs in one tap without bundling URLs inside the app.
 */
object CatalogPackParser {
    const val SCHEMA_V1 = "yomu-catalog-pack-v1"
    const val MAX_PACK_BYTES = 256L * 1024L

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    @Serializable
    private data class PackDto(
        val schema: String = "",
        val name: String = "",
        val website: String? = null,
        val description: String? = null,
        val entries: List<EntryDto> = emptyList(),
    )

    @Serializable
    private data class EntryDto(
        val id: String = "",
        val name: String = "",
        val lang: String = "all",
        val content: String = "BOOK",
        val protocol: String = "OPDS",
        val url: String = "",
        val description: String? = null,
        val requiresAuth: Boolean = false,
    )

    fun normalizePackUrl(raw: String): String {
        var u = raw.trim().replace(Regex("""\s+"""), "").removeSuffix("/")
        if (!u.startsWith("http://", ignoreCase = true) && !u.startsWith("https://", ignoreCase = true)) {
            u = "https://" + u.removePrefix("//")
        }
        Regex("""^https://github\.com/([^/]+)/([^/]+)/(?:tree|blob)/([^/]+)/?(.*)$""").find(u)?.let { m ->
            val owner = m.groupValues[1]
            val repo = m.groupValues[2]
            val branch = m.groupValues[3]
            val rest = m.groupValues[4]
            u = "https://raw.githubusercontent.com/$owner/$repo/$branch" + if (rest.isNotEmpty()) "/$rest" else ""
        }
        if (u.startsWith("http://", ignoreCase = true)) {
            val host = runCatching { java.net.URI(u).host }.getOrNull()
            val loopback = host == "localhost" || host == "127.0.0.1" || host == "::1" || host?.startsWith("127.") == true
            if (!loopback) throw IOException("Catalog packs must use https://")
        }
        val last = u.substringAfterLast('/')
        return if (last.contains('.') && !u.substringAfter("://").substringBefore('/').endsWith(last)) {
            u
        } else {
            "$u/catalog-pack.json"
        }
    }

    fun parse(raw: String, sourceUrl: String): CatalogPack {
        if (raw.toByteArray(Charsets.UTF_8).size > MAX_PACK_BYTES) {
            throw IOException("Catalog pack exceeds ${MAX_PACK_BYTES / 1024} KiB limit")
        }
        val dto = json.decodeFromString(PackDto.serializer(), raw)
        if (dto.schema != SCHEMA_V1) {
            throw IOException("Unsupported catalog pack schema: ${dto.schema.ifBlank { "missing" }}")
        }
        val entries = dto.entries.mapNotNull { item ->
            val url = item.url.trim()
            val parsedUrl = url.toHttpUrlOrNull() ?: return@mapNotNull null
            if (parsedUrl.scheme != "http" && parsedUrl.scheme != "https") return@mapNotNull null
            if (parsedUrl.encodedUsername.isNotEmpty() || parsedUrl.encodedPassword.isNotEmpty()) return@mapNotNull null
            val name = item.name.trim().ifBlank { return@mapNotNull null }
            val protocol = when (item.protocol.trim().uppercase()) {
                "OPDS" -> CatalogPackProtocol.OPDS
                "RSS", "PODCAST" -> CatalogPackProtocol.RSS
                else -> return@mapNotNull null
            }
            val content = when (item.content.trim().uppercase()) {
                "AUDIO", "AUDIOBOOK", "AUDIOBOOKS" -> SourceContent.AUDIO
                "MANGA", "COMICS" -> SourceContent.MANGA
                "NOVEL", "NOVELS" -> SourceContent.NOVEL
                else -> if (protocol == CatalogPackProtocol.RSS) SourceContent.AUDIO else SourceContent.BOOK
            }
            CatalogPackEntry(
                id = item.id.trim().ifBlank { url },
                name = name,
                lang = item.lang.trim().ifBlank { "all" },
                content = content,
                protocol = protocol,
                url = url,
                description = item.description?.trim()?.takeIf { it.isNotEmpty() },
                requiresAuth = item.requiresAuth,
            )
        }.distinctBy { it.url }

        val host = sourceUrl.toHttpUrlOrNull()?.host ?: sourceUrl
        return CatalogPack(
            url = sourceUrl,
            name = dto.name.trim().ifBlank { host },
            website = dto.website?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") },
            description = dto.description?.trim()?.takeIf { it.isNotEmpty() },
            entries = entries,
        )
    }
}

/** Manages saved `CATALOG_PACK` repositories and installs OPDS/RSS entries from them into Yomu. */
class CatalogPackManager(
    private val db: YomuDatabase,
    private val sources: SourceManager,
    private val subscriptions: AudioSubscriptionRepository,
    private val client: () -> OkHttpClient,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _packs = MutableStateFlow<Map<String, CatalogPack>>(emptyMap())
    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())

    val repos: StateFlow<List<CatalogPackRepoState>> = combine(
        db.sources().observeRepos(),
        _packs,
        _errors,
    ) { rows, packs, errors ->
        rows.filter { it.kind == KIND_CATALOG_PACK }.map { row ->
            CatalogPackRepoState(
                url = row.url,
                name = row.name,
                website = row.website,
                addedAt = row.addedAt,
                entryCount = packs[row.url]?.entries?.size,
                error = errors[row.url],
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _available = MutableStateFlow<List<AvailablePackEntry>>(emptyList())
    val available: StateFlow<List<AvailablePackEntry>> = _available.asStateFlow()

    suspend fun preview(rawUrl: String): CatalogPack = withContext(Dispatchers.IO) {
        val url = CatalogPackParser.normalizePackUrl(rawUrl)
        fetch(url)
    }

    suspend fun addPack(rawUrl: String): CatalogPack = withContext(Dispatchers.IO) {
        val url = CatalogPackParser.normalizePackUrl(rawUrl)
        val pack = fetch(url)
        db.sources().upsertRepo(
            ExtensionRepoEntity(
                url = url,
                name = pack.name,
                addedAt = System.currentTimeMillis(),
                website = pack.website,
                kind = KIND_CATALOG_PACK,
            ),
        )
        _packs.value = _packs.value + (url to pack)
        _errors.value = _errors.value - url
        rebuildAvailable()
        pack
    }

    suspend fun removePack(url: String, removeInstalledSources: Boolean = false) = withContext(Dispatchers.IO) {
        if (removeInstalledSources) {
            db.sources().byOriginRepo(url).forEach { row ->
                runCatching { sources.removeSource(row.id) }
            }
        }
        db.sources().deleteRepo(url)
        _packs.value = _packs.value - url
        _errors.value = _errors.value - url
        rebuildAvailable()
    }

    @Volatile
    private var lastRefreshedAtMs = 0L

    suspend fun refreshAll(force: Boolean = false) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && lastRefreshedAtMs > 0L && now - lastRefreshedAtMs < PACK_CACHE_TTL_MS && _packs.value.isNotEmpty()) {
            return@withContext
        }
        val saved = db.sources().repos().filter { it.kind == KIND_CATALOG_PACK }
        val nextPacks = _packs.value.toMutableMap()
        val nextErrors = mutableMapOf<String, String>()
        saved.forEach { repo ->
            runCatching { fetch(repo.url) }
                .onSuccess { pack ->
                    nextPacks[repo.url] = pack
                    if (pack.name != repo.name || pack.website != repo.website) {
                        db.sources().upsertRepo(repo.copy(name = pack.name, website = pack.website))
                    }
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    Timber.w(err, "Refreshing catalog pack ${repo.url} failed")
                    nextErrors[repo.url] = err.message ?: "Failed to load catalog pack"
                }
        }
        val activeUrls = saved.mapTo(HashSet()) { it.url }
        nextPacks.keys.retainAll(activeUrls)
        _packs.value = nextPacks
        _errors.value = nextErrors
        if (nextErrors.isEmpty()) lastRefreshedAtMs = now
        rebuildAvailable()
    }

    /** Installs one entry from a pack into Yomu (OPDS catalog or RSS podcast subscription). */
    suspend fun installEntry(item: AvailablePackEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            when (item.entry.protocol) {
                CatalogPackProtocol.OPDS -> {
                    sources.addOpds(
                        name = item.entry.name,
                        url = item.entry.url,
                        username = null,
                        password = null,
                        preserveExisting = true,
                        originRepoUrl = item.repoUrl,
                    )
                }
                CatalogPackProtocol.RSS -> {
                    subscriptions.subscribe(item.entry.url, item.entry.name).getOrThrow()
                }
            }
            Unit
        }
    }

    private suspend fun fetch(url: String): CatalogPack {
        val req = Request.Builder().url(url).header("Accept", "application/json, */*;q=0.8").build()
        val raw = client().newCall(req).await().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            response.body.byteStream().use { it.readBounded(CatalogPackParser.MAX_PACK_BYTES).decodeToString() }
        }
        return CatalogPackParser.parse(raw, url)
    }

    private fun rebuildAvailable() {
        _available.value = _packs.value.values.flatMap { pack ->
            pack.entries.map { entry -> AvailablePackEntry(pack.url, pack.name, entry) }
        }
    }

    companion object {
        const val KIND_CATALOG_PACK = "CATALOG_PACK"
        private const val PACK_CACHE_TTL_MS = 15L * 60_000L
    }
}
