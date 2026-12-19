package app.yomu.data.source

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.room.withTransaction
import app.yomu.core.common.SecretCipher
import app.yomu.core.database.SourceEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.audio.YouTubeSource
import app.yomu.data.source.lnreader.LnCatalogSource
import app.yomu.data.source.lnreader.LnJsHost
import app.yomu.data.source.lnreader.LnPlugin
import app.yomu.data.source.lnreader.LnPluginManager
import app.yomu.data.source.lnreader.LnPluginRuntime
import app.yomu.data.source.tachiyomi.TachiyomiSource
import app.yomu.source.CapabilitySource
import app.yomu.source.CatalogSource
import app.yomu.source.ConfigurableSource
import app.yomu.source.HttpSource
import app.yomu.source.Source
import app.yomu.source.SourceCapabilities
import app.yomu.source.SourceContent
import app.yomu.sources.local.LocalSource
import app.yomu.sources.mangadex.MangaDexFactory
import app.yomu.sources.mangadex.MangaDexSource
import app.yomu.sources.novels.NovelBinSource
import app.yomu.sources.novels.RanobeLibSource
import app.yomu.sources.opds.GutenbergSource
import app.yomu.sources.opds.BuiltInSourceProviders
import app.yomu.sources.opds.InternetArchiveSource
import app.yomu.sources.opds.LibriVoxSource
import app.yomu.sources.opds.OpdsSource
import app.yomu.sources.opds.OpenLibrarySource
import app.yomu.sources.opds.WikisourceSource
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.IOException
import java.util.Locale

/** Source metadata shown in the catalog tab. */
data class SourceInfo(
    val id: Long,
    val name: String,
    val lang: String,
    val content: SourceContent,
    val kind: Kind,
    val pinned: Boolean,
    val enabled: Boolean,
    /** What the source can do, from its own report or inferred from its old flags. */
    val capabilities: SourceCapabilities,
    val configurable: Boolean,
    val extensionPkg: String? = null,
    val lastUsedAt: Long = 0,
    /** Has its own settings screen (Tachiyomi/Mihon extension preferences). */
    val hasSettings: Boolean = false,
    val extensionName: String? = null,
    val isNsfw: Boolean = false,
    /** Icon of the extension package that provides the source. */
    val icon: Drawable? = null,
    /** Key of the logo bundled for a built-in source ([LOGO_MANGADEX], …), shown when there is no [icon]. */
    val logo: String? = null,
    /** Hidden by the user, alone or with its whole extension: not listed in the catalog nor asked by global search. */
    val hidden: Boolean = false,
    /** Home page of the source, when it has one (for "Open in browser"). */
    val webUrl: String? = null,
    val extensionHidden: Boolean = false,
    val individuallyHidden: Boolean = false,
    val externalExtension: Boolean = false,
) {
    /** Kept as the shape the source list already reads; the value comes from [capabilities]. */
    val supportsLatest: Boolean get() = capabilities.latest

    /** Serves audiobooks (YouTube videos and LibriVox recordings): shown as "Audiobooks" in the source list. */
    val audio: Boolean get() = content == SourceContent.AUDIO
    enum class Kind { BUILT_IN, OPDS, LOCAL, EXTENSION }

    companion object {
        const val LOGO_MANGADEX = "mangadex"
        const val LOGO_GUTENBERG = "gutenberg"
        const val LOGO_ARCHIVE = "archive"
        const val LOGO_OPEN_LIBRARY = "openlibrary"
        const val LOGO_WIKISOURCE = "wikisource"
    }
}

/** Registry of all catalog sources: built-in ones, user OPDS catalogs, the local source and loaded extensions. */
class SourceManager(
    private val context: Context,
    private val db: YomuDatabase,
    private val settings: AppSettings,
    private val extensions: ExtensionManager,
    youtube: YouTubeClient,
    private val lnPlugins: LnPluginManager? = null,
    private val lnHost: LnJsHost? = null,
) {
    private val scope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> Timber.e(e, "Source list update failed") })
    private val json = Json { ignoreUnknownKeys = true }
    private val configSerializer = MapSerializer(String.serializer(), String.serializer())

    private val opdsCipher by lazy { SecretCipher("yomu.opds.credentials") }

    /** Installed extension repository URLs and names, for backup export. */
    fun extensionStoreRepos(): List<Pair<String, String>> =
        extensions.stores.value.map { it.url to it.name }

    val local = LocalSource(context)
    private val builtIn: List<CatalogSource> = buildList {
        add(local)
        MangaDexFactory().createSources().filterIsInstance<CatalogSource>().forEach { add(it) }
        BuiltInSourceProviders.createSources().filterIsInstance<CatalogSource>().forEach { add(it) }
        add(YouTubeSource(youtube))
        // Online novels (2.0.0): Mihon extensions are manga only.
        add(RanobeLibSource())
        add(NovelBinSource())
    }
    private val opds = MutableStateFlow<List<OpdsSource>>(emptyList())
    private val scanComplete = MutableStateFlow(false)

    private data class RegisteredSource(val source: CatalogSource, val extension: InstalledExtension? = null)
    private data class Registry(val entries: Map<Long, RegisteredSource>, val ready: Boolean)

    // Resolve source IDs and their owning packages from the same scan. A matching extension replaces a built-in
    // source (e.g. MangaDex) so that existing titles still resolve by ID. Local and personal catalogs keep their IDs.
    private val lnPluginsFlow = lnPlugins?.plugins ?: flowOf(emptyList())

    private val registry = combine(opds, extensions.installed, scanComplete, lnPluginsFlow) { _, _, _, lnList ->
        // Read after the startup flag so a ready registry includes both completed scans.
        val ready = scanComplete.value
        val personal = opds.value
        val installed = extensions.installed.value
        val fromExtensions = buildMap {
            installed.filter { it.status == ExtensionStatus.LOADED }.forEach { ext ->
                ext.sources.forEach { source -> putIfAbsent(source.id, RegisteredSource(source, ext)) }
            }
        }
        val fromLnPlugins = buildMap<Long, RegisteredSource> {
            val host = lnHost
            val mgr = lnPlugins
            if (host != null && mgr != null) {
                lnList.forEach { plugin ->
                    val source = createLnSource(plugin, mgr, host)
                    putIfAbsent(source.id, RegisteredSource(source))
                }
            }
        }
        val entries = buildMap {
            builtIn.filter { it is LocalSource || it.id !in fromExtensions }
                .forEach { put(it.id, RegisteredSource(it)) }
            personal.forEach { putIfAbsent(it.id, RegisteredSource(it)) }
            fromExtensions.forEach { (id, entry) -> putIfAbsent(id, entry) }
            fromLnPlugins.forEach { (id, entry) -> putIfAbsent(id, entry) }
        }
        SourceImageRegistry.registerBaseUrls(entries.values.map(RegisteredSource::source))
        Registry(entries, ready)
    }.stateIn(scope, SharingStarted.Eagerly, Registry(builtIn.associate { it.id to RegisteredSource(it) }, false))

    private fun createLnSource(plugin: LnPlugin, manager: LnPluginManager, host: LnJsHost): LnCatalogSource {
        val pluginId = plugin.manifest.id
        val runtime = LnPluginRuntime(baseUrl = plugin.manifest.site) { fn, args ->
            host.call(manager.code(pluginId), fn, args, manager.settings(pluginId))
        }
        return LnCatalogSource(plugin.manifest, runtime)
    }

    val ready: StateFlow<Boolean> = registry.map { it.ready }.stateIn(scope, SharingStarted.Eagerly, false)
    val sources: StateFlow<List<CatalogSource>> = registry.map { it.entries.values.map(RegisteredSource::source) }
        .stateIn(scope, SharingStarted.Eagerly, builtIn)

    val infos: StateFlow<List<SourceInfo>> = combine(
        registry, db.sources().observe(), settings.hiddenSources.flow, settings.hiddenExtensions.flow, settings.contentPreference.flow,
    ) { registered, rows, hiddenSources, hiddenExtensions, content ->
        val byId = rows.associateBy { it.id }
        registered.entries.mapNotNull { (id, entry) ->
            val (s, ext) = entry
            // One extension property that throws must not terminate this eagerly shared flow (which would freeze the
            // whole catalog until the app restarts): the source is left out of this snapshot instead.
            runCatching {
                val row = byId[id]
                // Safe content: a source of an adult extension is not listed anywhere (the list, global search and the
                // language counts all come from here).
                if (!content.allows(ext?.isNsfw == true)) return@mapNotNull null
                val lnSource = s as? LnCatalogSource
                val extPkg = ext?.pkg ?: lnSource?.let { "ln:${it.pluginId}" }
                val individuallyHidden = id.toString() in hiddenSources
                val extensionHidden = extPkg != null && extPkg in hiddenExtensions
                SourceInfo(
                    id = id, name = s.name, lang = s.lang, content = s.content,
                    kind = when {
                        s is LocalSource -> SourceInfo.Kind.LOCAL
                        s is OpdsSource -> SourceInfo.Kind.OPDS
                        ext != null || lnSource != null -> SourceInfo.Kind.EXTENSION
                        else -> SourceInfo.Kind.BUILT_IN
                    },
                    pinned = row?.pinned ?: false,
                    enabled = row?.enabled ?: true,
                    capabilities = capabilitiesOf(s),
                    configurable = s is ConfigurableSource,
                    extensionPkg = extPkg,
                    lastUsedAt = row?.lastUsedAt ?: 0,
                    hasSettings = (s as? TachiyomiSource)?.hasPreferences == true,
                    extensionName = ext?.name ?: lnSource?.name,
                    isNsfw = ext?.isNsfw == true,
                    icon = ext?.icon,
                    logo = if (ext == null && lnSource == null) logoOf(s) else null,
                    hidden = individuallyHidden || extensionHidden,
                    webUrl = (s.homeUrl ?: (s as? HttpSource)?.baseUrl)?.takeIf { it.isNotBlank() },
                    extensionHidden = extensionHidden,
                    individuallyHidden = individuallyHidden,
                    externalExtension = ext?.isBundled == false || lnSource != null,
                )
            }.onFailure { Timber.w(it, "Source info $id") }.getOrNull()
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /**
     * Languages the catalog lists and the global search queries: the user's choice; until they choose, the device
     * language and English (the bundled extensions alone bring more than a hundred language variants).
     * [ALL_LANGUAGES] means every language.
     */
    val languages: StateFlow<Set<String>> = combine(settings.catalogLanguages.flow, infos) { stored, list ->
        effectiveLanguages(stored, list.map { it.lang })
    }.stateIn(scope, SharingStarted.Eagerly, setOf(ALL_LANGUAGES))

    /** Whether [info] passes the language filter; local folders, own OPDS catalogs and multi-language sources always do. */
    fun isShown(info: SourceInfo, langs: Set<String> = languages.value): Boolean =
        ALL_LANGUAGES in langs || info.kind == SourceInfo.Kind.LOCAL || info.kind == SourceInfo.Kind.OPDS ||
            info.lang.isBlank() || info.lang == "all" || info.lang == "multi" || info.lang in langs

    init {
        scope.launch {
            // Each step on its own: one broken OPDS row or extension must not leave the catalog "not ready" forever.
            try {
                runCatching { reloadOpds() }.onFailure { Timber.e(it, "Loading OPDS catalogs failed") }
                runCatching { db.sources().get(LocalSource.ID)?.configJson?.let { local.configure(decode(it)) } }
                    .onFailure { Timber.e(it, "Configuring the local source failed") }
                runCatching { extensions.reload() }.onFailure { Timber.e(it, "Loading extensions failed") }
            } finally {
                scanComplete.value = true
            }
        }
    }

    private fun logoOf(s: CatalogSource): String? = when (s) {
        is MangaDexSource -> SourceInfo.LOGO_MANGADEX
        is GutenbergSource -> SourceInfo.LOGO_GUTENBERG
        is InternetArchiveSource -> SourceInfo.LOGO_ARCHIVE
        is OpenLibrarySource -> SourceInfo.LOGO_OPEN_LIBRARY
        is WikisourceSource -> SourceInfo.LOGO_WIKISOURCE
        else -> null
    }

    private fun decode(s: String): Map<String, String> = runCatching { json.decodeFromString(configSerializer, s) }.getOrDefault(emptyMap())

    private suspend fun reloadOpds() {
        val rows = db.sources().all().filter { it.kind == KIND_OPDS }
        opds.value = rows.mapNotNull { row ->
            val cfg = row.configJson?.let(::decode) ?: return@mapNotNull null
            val url = cfg["url"] ?: return@mapNotNull null
            val raw = cfg["password"]
            val password = raw?.let(opdsCipher::decode)
            if (raw != null && !SecretCipher.isEncoded(raw)) {
                val encrypted = opdsCipher.encode(raw)
                if (encrypted != null) {
                    val newConfig = json.encodeToString(configSerializer, cfg + ("password" to encrypted))
                    db.sources().replaceConfig(row.id, row.configJson, newConfig)
                }
            }
            OpdsSource(row.name, url, row.lang, cfg["username"], password, storedId = row.id)
        }
    }

    fun get(id: Long): CatalogSource? = registry.value.entries[id]?.source

    /**
     * What [source] can do: what it reports, or what its old flags imply. One place decides, so a screen and a search
     * can never disagree about whether a source supports something.
     */
    fun capabilitiesOf(source: Source): SourceCapabilities =
        (source as? CapabilitySource)?.capabilities ?: SourceCapabilities.infer(source)

    fun getOrStub(id: Long, name: String = "Unknown"): Source = get(id) ?: object : Source {
        override val id = id
        override val name = name
        override val lang = ""
        override val content = SourceContent.MANGA
        override val supportsLatest = false
    }

    suspend fun existingOpds(url: String): Long? {
        val id = OpdsSource("", url.trim()).id
        return db.sources().get(id)?.takeIf { it.kind == KIND_OPDS }?.id
    }

    suspend fun addOpds(name: String, url: String, username: String?, password: String?, preserveExisting: Boolean = false): Long {
        val address = url.trim()
        if (android.net.Uri.parse(address).encodedUserInfo != null) throw IOException("Enter OPDS credentials in the username and password fields")
        val src = OpdsSource(name, address, "all", username, password)
        val encrypted = password?.takeIf { it.isNotBlank() }?.let {
            opdsCipher.encode(it) ?: throw IOException("Could not encrypt the OPDS password with Android Keystore")
        }
        val cfg = buildMap {
            put("url", address)
            username?.takeIf { it.isNotBlank() }?.let { put("username", it) }
            encrypted?.let { put("password", it) }
        }
        val config = json.encodeToString(configSerializer, cfg)
        db.withTransaction {
            val existing = db.sources().get(src.id)
            if (preserveExisting && existing != null) return@withTransaction
            db.sources().upsert(
                existing?.copy(name = name, configJson = config)
                    ?: SourceEntity(src.id, name, "all", KIND_OPDS, pinned = true, enabled = true, configJson = config, lastUsedAt = 0),
            )
        }
        reloadOpds()
        return src.id
    }

    suspend fun removeOpds(id: Long) {
        db.sources().delete(id)
        reloadOpds()
    }

    suspend fun configureLocal(folderUri: String) {
        val cfg = mapOf(LocalSource.KEY_FOLDER to folderUri)
        local.configure(cfg)
        db.sources().upsert(SourceEntity(LocalSource.ID, local.name, local.lang, "local", pinned = true, enabled = true, configJson = json.encodeToString(configSerializer, cfg), lastUsedAt = 0))
    }

    private suspend fun ensureRow(id: Long): SourceEntity {
        db.sources().get(id)?.let { return it }
        val s = get(id)
        val row =
            SourceEntity(id, s?.name ?: "?", s?.lang ?: "", "builtin", pinned = false, enabled = true, configJson = null, lastUsedAt = 0)
        db.sources().upsert(row)
        return row
    }

    suspend fun setPinned(id: Long, pinned: Boolean) {
        ensureRow(id)
        db.sources().setPinned(id, pinned)
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) {
        ensureRow(id)
        db.sources().setEnabled(id, enabled)
    }

    suspend fun setHidden(id: Long, hidden: Boolean) {
        settings.hiddenSources.update { if (hidden) it + id.toString() else it - id.toString() }
    }

    /** Bulk editor of the source list: pins, enables or hides many sources at once. */
    suspend fun setPinned(ids: Collection<Long>, pinned: Boolean) {
        if (ids.isEmpty()) return
        withContext(Dispatchers.IO) {
            ensureRows(ids)
            db.sources().setPinnedAll(ids.toList(), pinned)
        }
    }

    suspend fun setEnabled(ids: Collection<Long>, enabled: Boolean) {
        if (ids.isEmpty()) return
        withContext(Dispatchers.IO) {
            ensureRows(ids)
            db.sources().setEnabledAll(ids.toList(), enabled)
        }
    }

    suspend fun setHidden(ids: Collection<Long>, hidden: Boolean) {
        if (ids.isEmpty()) return
        val keys = ids.map { it.toString() }.toSet()
        settings.hiddenSources.update { if (hidden) it + keys else it - keys }
    }

    /** Rows for sources that were never pinned or disabled (built-ins have no row until the first change). */
    private suspend fun ensureRows(ids: Collection<Long>) {
        val existing = db.sources().all().mapTo(HashSet()) { it.id }
        ids.filterNot { it in existing }.forEach { ensureRow(it) }
    }

    suspend fun setExtensionHidden(pkg: String, hidden: Boolean) {
        setExtensionsHidden(setOf(pkg), hidden)
    }

    suspend fun setExtensionsHidden(packages: Set<String>, hidden: Boolean) {
        settings.hiddenExtensions.update { if (hidden) it + packages else it - packages }
    }

    suspend fun refreshExtensions() = extensions.reload()

    /** Shows every hidden source and extension again. */
    suspend fun unhideAll() {
        settings.hiddenSources.set(emptySet())
        settings.hiddenExtensions.set(emptySet())
    }

    /** When each source was last marked as used in this run (see [touch]). */
    private val touchedAt = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    /**
     * Marks the source as used (the "Recent" order of the catalog). Called for every page that is loaded, so it writes
     * at most once a minute per source: each write made the whole source list be built and sorted again.
     */
    suspend fun touch(id: Long) {
        val now = System.currentTimeMillis()
        val last = touchedAt[id]
        if (last != null && now - last < TOUCH_INTERVAL_MS) return
        touchedAt[id] = now
        ensureRow(id)
        db.sources().touch(id, now)
    }

    companion object {
        const val KIND_OPDS = "opds"
        private const val TOUCH_INTERVAL_MS = 60_000L

        /** Stored in the language filter when the user picked "All languages". */
        const val ALL_LANGUAGES = "*"

        fun effectiveLanguages(stored: Set<String>, available: Collection<String>, device: String = Locale.getDefault().language): Set<String> =
            stored.ifEmpty {
                available.filter { it == "en" || it == device || it.startsWith("$device-") }.toSet().ifEmpty { setOf(ALL_LANGUAGES) }
            }
    }
}
