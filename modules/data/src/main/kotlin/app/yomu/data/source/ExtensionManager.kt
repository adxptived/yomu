package app.yomu.data.source

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import app.yomu.compat.tachiyomi.TachiyomiCompat
import app.yomu.core.database.ExtensionRepoEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.data.source.tachiyomi.ExtensionClassLoader
import app.yomu.data.source.tachiyomi.TachiyomiSource
import app.yomu.source.CatalogSource
import app.yomu.source.EXTENSION_API_VERSION
import app.yomu.source.Source
import app.yomu.source.SourceFactory
import app.yomu.source.await
import dalvik.system.PathClassLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import eu.kanade.tachiyomi.source.CatalogueSource as TCatalogueSource
import eu.kanade.tachiyomi.source.Source as TSource
import eu.kanade.tachiyomi.source.SourceFactory as TSourceFactory

enum class ExtensionFormat { YOMU, TACHIYOMI, TSUNDOKU }

enum class ExtensionStatus { LOADED, UNTRUSTED, BROKEN }

/** An extension package found on the device (installed system-wide or kept privately by Yomu). */
data class InstalledExtension(
    val pkg: String,
    val name: String,
    val versionName: String,
    val versionCode: Long,
    val format: ExtensionFormat,
    val libVersion: Double?,
    val lang: String,
    val contentWarning: ContentWarning,
    val signatures: List<String>,
    val isPrivate: Boolean,
    val isBundled: Boolean,
    val status: ExtensionStatus,
    val brokenReason: BrokenReason? = null,
    val error: String? = null,
    val sources: List<CatalogSource> = emptyList(),
    val storeName: String? = null,
    val icon: Drawable? = null,
    internal val apkPath: String? = null,
) {
    /**
     * The signature shown to the user and remembered when they trust the extension: every current signer, sorted.
     * A trust entry recorded before this change held one signer and still matches through the per-signer check.
     */
    val signatureHash: String get() = signatures.sorted().joinToString(",").ifEmpty { "unsigned" }
    val isNsfw: Boolean get() = contentWarning == ContentWarning.NSFW
}

enum class BrokenReason { UNSUPPORTED_LIB, NEWER_API, UNSIGNED, MALFORMED, NO_CATALOG, FAILED }

data class ExtensionUpdate(val installed: InstalledExtension, val available: AvailableExtension)

/**
 * The result of updating several extensions: the ones that now run, and the ones that did not — each with its cause.
 * A batch is never reported as "done" when only some of it was installed.
 */
data class ExtensionUpdateReport(val updated: List<String> = emptyList(), val failed: List<ExtensionFailure> = emptyList()) {
    data class ExtensionFailure(val name: String, val reason: ExtensionException.Reason?, val detail: String?)

    val isPartial: Boolean get() = failed.isNotEmpty() && updated.isNotEmpty()
    val attempted: Int get() = updated.size + failed.size
}

/** A configured store as the UI shows it. */
data class StoreState(
    val url: String,
    val name: String,
    val badge: String?,
    val signingKey: String?,
    val website: String?,
    val addedAt: Long,
    val extensionCount: Int?,
    val error: String?,
    val paused: Boolean = false,
    val lastSync: Long? = null,
)

/** Why an install or store operation was refused; the UI turns the reason into a message. */
class ExtensionException(val reason: Reason, detail: String? = null, cause: Throwable? = null) :
    Exception(detail ?: reason.name, cause) {
    enum class Reason {
        NOT_AN_APK, NOT_AN_EXTENSION, PACKAGE_MISMATCH, UNSIGNED, SIGNATURE_MISMATCH, DOWNGRADE, UNSUPPORTED_LIB,
        STORE_EXISTS, STORE_SAME_KEY, STORE_INVALID, STORE_KEY_CHANGED, DOWNLOAD_FAILED,
    }
}

/**
 * Finds, installs, trusts and loads catalog extensions.
 *
 * Two formats are understood:
 * - Yomu extensions (meta-data `yomu.extension.class`, Yomu source API),
 * - Tachiyomi/Mihon extensions (extensions-lib 1.4 / 1.6, feature `tachiyomi.extension`): they run on the
 *   compatibility layer of `:compat:tachiyomi` and appear as ordinary Yomu sources through [TachiyomiSource].
 *
 * Extensions are either installed on the system (shared) or downloaded from a store into private storage and loaded
 * from there, without the system installer. Code from an unknown signer is never loaded until the user trusts it;
 * extensions signed with the key of a configured store are trusted automatically, like in Mihon.
 */
class ExtensionManager(
    private val context: Context,
    private val db: YomuDatabase,
    private val settings: AppSettings,
    private val client: () -> OkHttpClient,
) {
    private val storesApi = ExtensionStores(client)
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    private val _installed = MutableStateFlow<List<InstalledExtension>>(emptyList())
    val installed: StateFlow<List<InstalledExtension>> = _installed.asStateFlow()

    private val _available = MutableStateFlow<List<AvailableExtension>>(emptyList())
    val available: StateFlow<List<AvailableExtension>> = _available.asStateFlow()

    private val _stores = MutableStateFlow<List<StoreState>>(emptyList())
    val stores: StateFlow<List<StoreState>> = _stores.asStateFlow()

    private val _updates = MutableStateFlow<List<ExtensionUpdate>>(emptyList())
    val updates: StateFlow<List<ExtensionUpdate>> = _updates.asStateFlow()

    /** Package → download progress 0..1 (null while the size is unknown). */
    private val _installing = MutableStateFlow<Map<String, Float?>>(emptyMap())
    val installing: StateFlow<Map<String, Float?>> = _installing.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    @Volatile
    var lastStoreRefreshAt: Long = 0
        private set

    private val storeCache = java.util.concurrent.ConcurrentHashMap<String, Pair<StoreInfo, List<AvailableExtension>>>()
    private val previewCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Pair<StoreInfo, List<AvailableExtension>>>>()
    private val storeErrors = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val syncedAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val installMutex = Mutex()
    private var bundledChecked = false

    /** Class loaders of loaded extensions, closed when a package is replaced or removed (they hold open dex files). */
    private val loaders = java.util.concurrent.ConcurrentHashMap<String, ClassLoader>()
    private fun closeLoader(pkg: String) {
        loaders.remove(pkg)?.let { runCatching { (it as? java.io.Closeable)?.close() } }
    }

    private val privateDir: File get() = File(context.filesDir, "extensions").also { it.mkdirs() }

    init {
        val app = context.applicationContext
        val changes = Channel<Unit>(Channel.CONFLATED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != Intent.ACTION_PACKAGE_REPLACED && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                changes.trySend(Unit)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        // These package lifecycle actions are protected Android broadcasts.
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (change in changes) {
                runCatching { reload() }.onFailure { Timber.w(it, "Refreshing installed extensions after a package change") }
            }
        }
    }

    // region loading

    /** Scans system and private extensions and (re)loads the trusted ones. */
    suspend fun reload() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!bundledChecked) {
                bundledChecked = true
                runCatching { installBundled() }.onFailure { Timber.w(it, "Bundled extensions") }
            }
            val pm = context.packageManager
            var trusted = settings.trustedExtensions.get()
            val storeKeys = db.sources().reposByKind(REPO_KIND_MIHON).mapNotNull { it.signingKey?.lowercase() }.toSet()
            val bundledPkgs = bundledIndex().map { it.pkg }.toSet()
            val previous = _installed.value.associateBy { it.pkg }

            val shared = runCatching { pm.getInstalledPackages(PACKAGE_FLAGS) }.getOrDefault(emptyList())
                .filter { formatOf(it) != null }
                .associateBy { it.packageName }
            val private = privateFiles().mapNotNull { f ->
                archiveInfo(pm, f)?.takeIf { formatOf(it) != null }?.let { it to f }
            }.associateBy { it.first.packageName }

            // A package that was installed before this build may have no trust entry: an old store was removed, the
            // extension was installed by Mihon/F-Droid, or an update changed the signer. Such extensions used to show
            // in the catalog; trust what is already on the device once and keep the explicit flow for new installs.
            if (!settings.extensionTrustMigrated.get()) {
                val entries = (shared.values + private.values.map { it.first }).mapNotNull { info ->
                    signaturesOf(info).sorted().joinToString(",").takeIf { it.isNotEmpty() }
                        ?.let { "${info.packageName}:$it" }
                }.toSet()
                if (entries.isNotEmpty()) settings.trustedExtensions.update { it + entries }
                settings.extensionTrustMigrated.set(true)
                trusted = settings.trustedExtensions.get()
            }

            val pkgs = (shared.keys + private.keys).toList()
            val out = if (pkgs.size <= 1) {
                pkgs.mapNotNull { pkg ->
                    val s = shared[pkg]
                    val p = private[pkg]
                    val (info, file) = when {
                        s != null && p != null -> if (versionCodeOf(s) >= versionCodeOf(p.first)) s to null else p
                        s != null -> s to null
                        else -> p!!
                    }
                    runCatching { inspect(pm, info, file, trusted, storeKeys, pkg in bundledPkgs, previous[pkg]) }
                        .onFailure { Timber.e(it, "Extension $pkg") }
                        .getOrNull()
                }
            } else {
                // Parallelize APK inspection & DEX loading across up to 4 IO workers to cut cold catalog startup.
                val gate = Semaphore(4)
                coroutineScope {
                    pkgs.map { pkg ->
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                val s = shared[pkg]
                                val p = private[pkg]
                                val (info, file) = when {
                                    s != null && p != null -> if (versionCodeOf(s) >= versionCodeOf(p.first)) s to null else p
                                    s != null -> s to null
                                    else -> p!!
                                }
                                runCatching { inspect(pm, info, file, trusted, storeKeys, pkg in bundledPkgs, previous[pkg]) }
                                    .onFailure { Timber.e(it, "Extension $pkg") }
                                    .getOrNull()
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
            }.sortedBy { it.name.lowercase() }
            val loadedPkgs = out.asSequence().filter { it.status == ExtensionStatus.LOADED }.map { it.pkg }.toSet()
            loaders.keys.filter { it !in loadedPkgs }.forEach { closeLoader(it) }
            _installed.value = out
            computeUpdates()
        }
    }

    private fun inspect(
        pm: PackageManager,
        info: PackageInfo,
        file: File?,
        trusted: Set<String>,
        storeKeys: Set<String>,
        bundled: Boolean,
        previous: InstalledExtension?,
    ): InstalledExtension {
        val app = info.applicationInfo
        val meta = app?.metaData
        val format = formatOf(info)!!
        val label = app?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() } ?: info.packageName
        val name = when (format) {
            ExtensionFormat.TACHIYOMI -> meta?.getString(T_META_NAME) ?: label.substringAfter("Tachiyomi: ")
            ExtensionFormat.YOMU -> label.removePrefix("Yomu: ")
            ExtensionFormat.TSUNDOKU -> label.removePrefix("Tsundoku: ")
        }
        val versionCode = versionCodeOf(info)
        val signatures = signaturesOf(info)
        val warning = contentWarningOf(format, meta)
        val libVersion = if (format == ExtensionFormat.TACHIYOMI) libVersionOf(info) else null
        val store = storeCache.values.map { it.first }.firstOrNull { st -> st.signingKey != null && st.signingKey in signatures }
        val icon = app?.let { runCatching { pm.getApplicationIcon(it) }.getOrNull() }
        val base = InstalledExtension(
            pkg = info.packageName, name = name, versionName = info.versionName.orEmpty(), versionCode = versionCode,
            format = format, libVersion = libVersion, lang = "", contentWarning = warning, signatures = signatures,
            isPrivate = file != null, isBundled = bundled, status = ExtensionStatus.BROKEN, storeName = store?.name,
            icon = icon, apkPath = file?.path ?: app?.sourceDir,
        )
        fun broken(reason: BrokenReason, error: String? = null) = base.copy(status = ExtensionStatus.BROKEN, brokenReason = reason, error = error)

        if (app == null || meta == null || info.versionName.isNullOrEmpty()) return broken(BrokenReason.MALFORMED)
        if (format == ExtensionFormat.TACHIYOMI && (libVersion == null || !TachiyomiCompat.isLibVersionSupported(libVersion))) {
            return broken(BrokenReason.UNSUPPORTED_LIB, libVersion?.toString())
        }
        if (format == ExtensionFormat.YOMU && meta.getInt(Y_META_API, 1) > EXTENSION_API_VERSION) return broken(BrokenReason.NEWER_API)
        if (signatures.isEmpty()) return broken(BrokenReason.UNSIGNED)
        // Trust is decided by the certificates that signed these APK contents, never by the rotation history:
        // a package signed with a revoked or compromised key that is only part of the history must not load.
        val isTrusted = signatures.any { it in storeKeys } ||
            "${info.packageName}:${base.signatureHash}" in trusted ||
            signatures.all { "${info.packageName}:$it" in trusted }
        if (!isTrusted) return base.copy(status = ExtensionStatus.UNTRUSTED)

        // Nothing changed since the last scan: keep the already created sources (and their HTTP clients).
        if (previous != null && previous.status == ExtensionStatus.LOADED && previous.versionCode == versionCode &&
            previous.isPrivate == base.isPrivate && previous.apkPath == base.apkPath
        ) {
            return previous.copy(storeName = store?.name, isBundled = bundled)
        }

        val path = file?.path ?: app.sourceDir
        val (sources, langs) = try {
            val sources = when (format) {
                ExtensionFormat.TACHIYOMI -> loadTachiyomi(
                    info,
                    meta.getString(T_META_CLASS) ?: meta.getString(T_NOVEL_META_CLASS),
                    path,
                )
                ExtensionFormat.YOMU -> loadYomu(info, meta.getString(Y_META_CLASS), path, app)
                ExtensionFormat.TSUNDOKU -> loadTsundoku(info, path)
            }
            if (sources.isEmpty()) {
                closeLoader(info.packageName)
                return broken(BrokenReason.NO_CATALOG)
            }
            sources to sources.map { it.lang }.toSet()
        } catch (t: Throwable) {
            closeLoader(info.packageName)
            Timber.e(t, "Extension ${info.packageName} failed to load")
            return broken(BrokenReason.FAILED, generateSequence(t) { it.cause }.last().let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" })
        }
        return base.copy(
            status = ExtensionStatus.LOADED,
            sources = sources,
            lang = when (langs.size) { 0 -> ""; 1 -> langs.first(); else -> "all" },
        )
    }

    private fun loadTsundoku(info: PackageInfo, apkPath: String): List<CatalogSource> {
        val manifest = app.yomu.data.source.tsundoku.TsundokuCompat.parseManifest(info) ?: return emptyList()
        val loader = PathClassLoader(apkPath, javaClass.classLoader)
        loaders[info.packageName] = loader
        return manifest.classNames.mapNotNull { className ->
            runCatching {
                val instance = Class.forName(className, false, loader).getDeclaredConstructor().newInstance()
                app.yomu.data.source.tsundoku.TsundokuCompat.adapt(info.packageName, instance)
            }.onFailure { Timber.w(it, "Failed to load Tsundoku class %s", className) }.getOrNull()
        }
    }

    private fun classNames(info: PackageInfo, value: String?): List<String> =
        value.orEmpty().split(';').map { it.trim() }.filter { it.isNotEmpty() }
            .map { if (it.startsWith(".")) info.packageName + it else it }
            .ifEmpty { throw IllegalStateException("Missing source class") }

    private fun loadTachiyomi(info: PackageInfo, classes: String?, path: String): List<CatalogSource> {
        check(TachiyomiCompat.isInitialized) { "Tachiyomi compatibility layer is not initialized" }
        closeLoader(info.packageName)
        val loader = ExtensionClassLoader(path, context.classLoader)
        loaders[info.packageName] = loader
        return classNames(info, classes).flatMap { cls ->
            val clazz = loadExtensionClassWithFallback(cls, loader)
            when (val obj = clazz.getDeclaredConstructor().newInstance()) {
                is TSourceFactory -> obj.createSources()
                is TSource -> listOf(obj)
                else -> throw IllegalStateException("Unknown source class type: ${obj.javaClass.name}")
            }
        }.filterIsInstance<TCatalogueSource>().map { TachiyomiSource(it, info.packageName) }
    }

    private fun loadExtensionClassWithFallback(className: String, loader: ClassLoader): Class<*> = try {
        Class.forName(className, false, loader)
    } catch (e: ClassNotFoundException) {
        val rewritten = rewriteTsundokuClassName(className) ?: throw e
        Class.forName(rewritten, false, loader)
    }

    private fun loadYomu(info: PackageInfo, classes: String?, path: String, app: ApplicationInfo): List<CatalogSource> {
        closeLoader(info.packageName)
        val loader = PathClassLoader(path, app.nativeLibraryDir, context.classLoader)
        loaders[info.packageName] = loader
        return classNames(info, classes).flatMap { cls ->
            when (val obj = Class.forName(cls, false, loader).getDeclaredConstructor().newInstance()) {
                is SourceFactory -> obj.createSources()
                is Source -> listOf(obj)
                else -> emptyList()
            }
        }.filterIsInstance<CatalogSource>()
    }

    private fun privateFiles(): List<File> =
        privateDir.listFiles { f -> f.isFile && (f.extension == PRIVATE_EXT || f.extension == "apk") }.orEmpty().toList()

    private fun archiveInfo(pm: PackageManager, file: File): PackageInfo? =
        runCatching { pm.getPackageArchiveInfo(file.path, PACKAGE_FLAGS) }.getOrNull()?.also {
            it.applicationInfo?.sourceDir = file.path
            it.applicationInfo?.publicSourceDir = file.path
        }

    // endregion

    // region trust

    /** Trusts the signing key of [ext] for this package and loads it. */
    suspend fun trust(ext: InstalledExtension) = trust(listOf(ext))

    /** Trusts the signing keys of [exts] for their packages and loads them with a single rescan. */
    suspend fun trust(exts: List<InstalledExtension>) {
        if (exts.isEmpty()) return
        val pkgs = exts.map { it.pkg }.toSet()
        settings.trustedExtensions.update { set ->
            set.filterNot { it.substringBeforeLast(':') in pkgs }.toSet() + exts.map { "${it.pkg}:${it.signatureHash}" }
        }
        reload()
    }

    /**
     * Forgets the trust of [exts]: their code stops loading until the user trusts the signature again. Nothing is
     * deleted and the extension stays listed, so the decision is reversible.
     */
    suspend fun untrust(exts: List<InstalledExtension>) {
        if (exts.isEmpty()) return
        val pkgs = exts.map { it.pkg }.toSet()
        settings.trustedExtensions.update { set -> set.filterNot { it.substringBeforeLast(':') in pkgs }.toSet() }
        reload()
    }

    /**
     * Updates every listed extension and reports each result: one broken store entry or one refused signature does not
     * hide the extensions that did update.
     */
    suspend fun updateAll(updates: List<ExtensionUpdate>): ExtensionUpdateReport {
        val updated = mutableListOf<String>()
        val failed = mutableListOf<ExtensionUpdateReport.ExtensionFailure>()
        updates.forEach { update ->
            try {
                install(update.available, reloadAfter = false)
                updated += update.installed.name
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: ExtensionException) {
                failed += ExtensionUpdateReport.ExtensionFailure(update.installed.name, e.reason, e.message)
            } catch (e: Throwable) {
                failed += ExtensionUpdateReport.ExtensionFailure(update.installed.name, null, e.message)
            }
        }
        if (updated.isNotEmpty()) reload()
        return ExtensionUpdateReport(updated, failed)
    }

    // endregion

    // region stores

    /** Downloads a store index without adding it, for the confirmation dialog. */
    suspend fun preview(input: String): Pair<StoreInfo, List<AvailableExtension>> = withContext(Dispatchers.IO) {
        val url = storesApi.normalize(input)
        try {
            storesApi.fetch(url).also { result ->
                previewCache[url] = System.currentTimeMillis() to result
                previewCache[result.first.url] = System.currentTimeMillis() to result
            }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw ExtensionException(ExtensionException.Reason.STORE_INVALID, e.message, e)
        }
    }

    suspend fun addStore(input: String): StoreInfo = withContext(Dispatchers.IO) {
        val normalized = storesApi.normalize(input)
        val cached = previewCache.remove(normalized)?.takeIf { System.currentTimeMillis() - it.first < PREVIEW_TTL_MS }?.second
        val (info, list) = cached ?: preview(normalized)
        previewCache.remove(info.url)
        val existing = db.sources().reposByKind(REPO_KIND_MIHON)
        if (existing.any { it.url == info.url || it.url == info.indexUrl }) throw ExtensionException(ExtensionException.Reason.STORE_EXISTS)
        if (info.signingKey != null && existing.any { it.signingKey.equals(info.signingKey, ignoreCase = true) }) {
            throw ExtensionException(ExtensionException.Reason.STORE_SAME_KEY, existing.first { it.signingKey.equals(info.signingKey, true) }.name)
        }
        db.sources().upsertRepo(ExtensionRepoEntity(info.url, info.name, System.currentTimeMillis(), info.signingKey, info.website, info.badge))
        storeCache[info.url] = info to list
        syncedAt[info.url] = System.currentTimeMillis()
        storeErrors.remove(info.url)
        publishStores()
        reload()
        info
    }

    suspend fun removeStore(url: String) {
        db.sources().deleteRepoByKind(url, REPO_KIND_MIHON)
        settings.pausedApkRepos.update { it - url }
        syncedAt.remove(url)
        storeCache.remove(url)
        storeErrors.remove(url)
        publishStores()
        reload()
    }

    suspend fun setStorePaused(url: String, paused: Boolean) {
        settings.pausedApkRepos.update { if (paused) it + url else it - url }
        publishStores()
        if (!paused) refreshStores(url)
    }

    /** Pausing an index stops discovery and updates without revoking installed packages. */
    suspend fun refreshStores(only: String? = null) = withContext(Dispatchers.IO) {
        _refreshing.value = true
        try {
            val repos = db.sources().reposByKind(REPO_KIND_MIHON)
            val paused = settings.pausedApkRepos.get()
            storeCache.keys.retainAll(repos.map { it.url }.toSet())
            val semaphore = kotlinx.coroutines.sync.Semaphore(4)
            kotlinx.coroutines.coroutineScope {
                repos.filter { it.url !in paused && (only == null || only == it.url) }.map { repo ->
                    launch {
                        semaphore.acquire()
                        try {
                            val (info, list) = storesApi.fetch(repo.url)
                            val pinned = repo.signingKey?.lowercase()
                            val fresh = info.signingKey?.lowercase()
                            if (pinned != null && fresh != pinned) {
                                storeErrors[repo.url] = "KEY_CHANGED"
                                storeCache.remove(repo.url)
                            } else {
                                storeErrors.remove(repo.url)
                                storeCache[repo.url] = info to list
                                syncedAt[repo.url] = System.currentTimeMillis()
                                if (pinned == null && fresh != null || repo.name != info.name) {
                                    db.sources().upsertRepo(repo.copy(name = info.name, signingKey = pinned ?: fresh, website = info.website, badge = info.badge))
                                }
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            Timber.w("Store refresh failed (%s)", e.javaClass.simpleName)
                            storeErrors[repo.url] = e.javaClass.simpleName
                        } finally {
                            semaphore.release()
                        }
                    }
                }.forEach { it.join() }
            }
            if (only == null) lastStoreRefreshAt = System.currentTimeMillis()
            publishStores()
            // Store keys may have changed what is trusted.
            reload()
        } finally {
            _refreshing.value = false
        }
    }

    private suspend fun publishStores() {
        val paused = settings.pausedApkRepos.get()
        val repos = db.sources().reposByKind(REPO_KIND_MIHON).sortedBy { it.addedAt }
        _stores.value = repos.map { r ->
            val cached = storeCache[r.url]
            StoreState(
                url = r.url, name = cached?.first?.name ?: r.name, badge = cached?.first?.badge ?: r.badge,
                signingKey = r.signingKey, website = cached?.first?.website ?: r.website, addedAt = r.addedAt,
                extensionCount = cached?.second?.size, error = storeErrors[r.url],
                paused = r.url in paused, lastSync = syncedAt[r.url],
            )
        }
        _available.value = repos.filterNot { it.url in paused }.flatMap { storeCache[it.url]?.second.orEmpty() }
        computeUpdates()
    }

    private fun computeUpdates() {
        val byPkg = _available.value.groupBy { it.pkg }
        val keys = _stores.value.associate { it.url to it.signingKey?.lowercase() }
        _updates.value = _installed.value.mapNotNull { inst ->
            val candidates = byPkg[inst.pkg].orEmpty().filter { it.versionCode > inst.versionCode && it.isSupported }
            // Only offer versions from a store whose pinned key signed the installed one (or any store when it has no key).
            val best = candidates.filter { a ->
                val key = keys[a.storeUrl]
                if (key != null) key in inst.signatures else true
            }.maxByOrNull { it.versionCode }
            best?.let { ExtensionUpdate(inst, it) }
        }
    }

    // endregion

    // region install

    /** Downloads [ext] from its store and keeps it privately (no system installer needed). */
    suspend fun install(ext: AvailableExtension, reloadAfter: Boolean = true) = withContext(Dispatchers.IO) {
        if (ext.storeUrl in settings.pausedApkRepos.get()) throw ExtensionException(ExtensionException.Reason.STORE_INVALID)
        if (!ext.isSupported) throw ExtensionException(ExtensionException.Reason.UNSUPPORTED_LIB, ext.libVersion?.toString())
        // The package name comes from a remote index: it must never take part in a file path unvalidated.
        if (!PACKAGE.matches(ext.pkg)) throw ExtensionException(ExtensionException.Reason.STORE_INVALID, ext.pkg)
        if (!isSafeApkUrl(ext.apkUrl)) throw ExtensionException(ExtensionException.Reason.STORE_INVALID, ext.apkUrl)
        val pinnedKey = db.sources().reposByKind(REPO_KIND_MIHON).firstOrNull { it.url == ext.storeUrl }?.signingKey?.lowercase()
        _installing.update { it + (ext.pkg to null) }
        val tmp = File.createTempFile("ext-", ".tmp", context.cacheDir)
        try {
            download(ext.apkUrl, tmp) { p -> _installing.update { it + (ext.pkg to p) } }
            installFile(tmp, ext.pkg, trustSigner = pinnedKey != null, expectedSigner = pinnedKey, reloadAfter = reloadAfter)
        } finally {
            tmp.delete()
            _installing.update { it - ext.pkg }
        }
    }

    private fun isSafeApkUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        if (parsed.scheme == "https") return true
        return parsed.scheme == "http" && (parsed.host == "localhost" || parsed.host == "127.0.0.1" || parsed.host == "::1")
    }

    @Suppress("DEPRECATION")
    private fun getSystemPackageInfo(pm: PackageManager, pkg: String): PackageInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PACKAGE_FLAGS.toLong()))
        } else {
            pm.getPackageInfo(pkg, PACKAGE_FLAGS)
        }
    }

    /** Installs an extension APK chosen by the user; it stays untrusted until the user trusts its signer. */
    suspend fun installFromUri(uri: Uri): String = withContext(Dispatchers.IO) {
        val tmp = File(context.cacheDir, "ext-import-${System.nanoTime()}.tmp")
        try {
            (context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")).use { input ->
                tmp.outputStream().use { input.copyTo(it) }
            }
            installFile(tmp, null, trustSigner = false)
        } finally {
            tmp.delete()
        }
    }

    private suspend fun installFile(
        tmp: File,
        expectedPkg: String?,
        trustSigner: Boolean,
        expectedSigner: String? = null,
        reloadAfter: Boolean = true,
    ): String = installMutex.withLock {
        val pm = context.packageManager
        val info = archiveInfo(pm, tmp) ?: throw ExtensionException(ExtensionException.Reason.NOT_AN_APK)
        if (!PACKAGE.matches(info.packageName)) throw ExtensionException(ExtensionException.Reason.NOT_AN_EXTENSION, info.packageName)
        if (formatOf(info) == null) throw ExtensionException(ExtensionException.Reason.NOT_AN_EXTENSION, info.packageName)
        if (expectedPkg != null && info.packageName != expectedPkg) throw ExtensionException(ExtensionException.Reason.PACKAGE_MISMATCH, info.packageName)
        val sigs = signaturesOf(info)
        if (sigs.isEmpty()) throw ExtensionException(ExtensionException.Reason.UNSIGNED)
        if (expectedSigner != null && expectedSigner !in sigs.map { it.lowercase() }) {
            throw ExtensionException(ExtensionException.Reason.SIGNATURE_MISMATCH, info.packageName)
        }
        val dest = File(privateDir, "${info.packageName}.$PRIVATE_EXT")
        val currentPrivate = listOf(dest, File(privateDir, "${info.packageName}.apk")).firstOrNull { it.exists() }?.let { archiveInfo(pm, it) }
        val currentSystem = runCatching { getSystemPackageInfo(pm, info.packageName) }.getOrNull()
        val current = currentPrivate ?: currentSystem
        if (current != null) {
            if (!canUpgrade(current, info)) throw ExtensionException(ExtensionException.Reason.SIGNATURE_MISMATCH, info.packageName)
            if (currentPrivate != null && versionCodeOf(info) < versionCodeOf(currentPrivate)) {
                throw ExtensionException(ExtensionException.Reason.DOWNGRADE, info.versionName)
            }
        }
        if (currentPrivate != null && currentSystem != null && !canUpgrade(currentSystem, info)) {
            throw ExtensionException(ExtensionException.Reason.SIGNATURE_MISMATCH, info.packageName)
        }
        val installMode = ExtensionInstallMode.of(settings.extensionInstallMode.get())
        when (installMode) {
            ExtensionInstallMode.PRIVATE -> {
                writeReadOnly(tmp, dest)
                File(privateDir, "${info.packageName}.apk").takeIf { it.exists() }?.let { it.setWritable(true); it.delete() }
            }
            ExtensionInstallMode.PACKAGE_INSTALLER -> {
                ExtensionInstaller.installWithPackageInstaller(context, tmp)
                listOf(dest, File(privateDir, "${info.packageName}.apk")).forEach { f ->
                    if (f.exists()) { f.setWritable(true); f.delete() }
                }
            }
            ExtensionInstallMode.SHIZUKU -> {
                val shizukuOk = if (ExtensionInstaller.isShizukuReady(context)) {
                    runCatching { ExtensionInstaller.installWithShizuku(context, tmp) }
                        .onFailure { Timber.w(it, "Shizuku install failed for %s, falling back to PackageInstaller", info.packageName) }
                        .isSuccess
                } else {
                    false
                }
                if (!shizukuOk) {
                    ExtensionInstaller.installWithPackageInstaller(context, tmp)
                }
                listOf(dest, File(privateDir, "${info.packageName}.apk")).forEach { f ->
                    if (f.exists()) { f.setWritable(true); f.delete() }
                }
            }
        }
        // A download from a store with a verified signing key is trusted for good, like Mihon: removing the repository
        // later must not turn an already installed extension into an unusable one.
        if (trustSigner) {
            val hash = sigs.sorted().joinToString(",")
            settings.trustedExtensions.update { it + "${info.packageName}:$hash" }
        }
        settings.removedBundledExtensions.update { it - info.packageName }
        if (reloadAfter) reload()
        info.packageName
    }

    /** Android 14+ refuses to load writable dex files, so private extensions are made read-only. */
    private fun writeReadOnly(src: File, dest: File) {
        val part = File.createTempFile(dest.name + ".", ".part", dest.parentFile)
        try {
            src.copyTo(part, overwrite = true)
            if (dest.exists()) dest.setWritable(true)
            // An atomic replace: a kill in between leaves the old extension, never none.
            try {
                java.nio.file.Files.move(part.toPath(), dest.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                if (!part.renameTo(dest)) { part.copyTo(dest, overwrite = true); part.delete() }
            }
            dest.setReadOnly()
        } finally {
            if (part.exists()) part.delete()
        }
    }

    /** Removes a privately kept extension. Returns false for system-installed ones (the caller opens the system uninstaller). */
    suspend fun uninstall(ext: InstalledExtension): Boolean = installMutex.withLock {
        if (!ext.isPrivate) return@withLock false
        withContext(Dispatchers.IO) {
            listOf(File(privateDir, "${ext.pkg}.$PRIVATE_EXT"), File(privateDir, "${ext.pkg}.apk")).forEach { f ->
                if (f.exists()) { f.setWritable(true); f.delete() }
            }
        }
        if (ext.isBundled) settings.removedBundledExtensions.update { it + ext.pkg }
        settings.trustedExtensions.update { set -> set.filterNot { it.startsWith("${ext.pkg}:") }.toSet() }
        closeLoader(ext.pkg)
        reload()
        true
    }

    private suspend fun download(url: String, dest: File, progress: (Float?) -> Unit) {
        val response = try {
            client().newCall(Request.Builder().url(url).build()).await()
        } catch (e: IOException) {
            throw ExtensionException(ExtensionException.Reason.DOWNLOAD_FAILED, e.message, e)
        }
        response.use { r ->
            if (!r.isSuccessful) throw ExtensionException(ExtensionException.Reason.DOWNLOAD_FAILED, "HTTP ${r.code}")
            val total = r.body.contentLength().takeIf { it > 0 }
            var done = 0L
            var lastReport = 0L
            dest.outputStream().use { out ->
                r.body.byteStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total != null && done - lastReport > total / 50) {
                            lastReport = done
                            progress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }
    }

    // endregion

    // region bundled extensions

    @Serializable
    private data class BundledExtension(val pkg: String, val file: String, val versionCode: Long, val signingKey: String)

    private val bundledIndexCache by lazy {
        runCatching {
            context.assets.open("$BUNDLED_DIR/index.json").use { json.decodeFromString<List<BundledExtension>>(it.readBytes().decodeToString()) }
        }.getOrDefault(emptyList())
    }

    private fun bundledIndex(): List<BundledExtension> = bundledIndexCache

    /**
     * Copies the extensions shipped inside the app to private storage the first time (and when the app brings a newer
     * build). They are trusted for their package and signer only; a store with the same key gives updates later.
     */
    private suspend fun installBundled() {
        val pm = context.packageManager
        val removed = settings.removedBundledExtensions.get()
        bundledIndex().forEach { b ->
            if (b.pkg in removed) return@forEach
            val dest = File(privateDir, "${b.pkg}.$PRIVATE_EXT")
            val current = dest.takeIf { it.exists() }?.let { archiveInfo(pm, it) }
            if (current != null && versionCodeOf(current) >= b.versionCode) return@forEach
            val tmp = File(context.cacheDir, "bundled-${b.pkg}.tmp")
            try {
                context.assets.open("$BUNDLED_DIR/${b.file}").use { input -> tmp.outputStream().use { input.copyTo(it) } }
                val info = archiveInfo(pm, tmp) ?: return@forEach
                val sigs = signaturesOf(info)
                if (info.packageName != b.pkg || b.signingKey.lowercase() !in sigs) {
                    Timber.w("Bundled extension ${b.file} does not match its index entry")
                    return@forEach
                }
                if (current != null && !canUpgrade(current, info)) return@forEach
                writeReadOnly(tmp, dest)
                settings.trustedExtensions.update { it + "${b.pkg}:${b.signingKey.lowercase()}" }
            } finally {
                tmp.delete()
            }
        }
    }

    // endregion

    companion object {
        private const val REPO_KIND_MIHON = "MIHON"
        const val Y_META_CLASS = "yomu.extension.class"
        const val Y_META_API = "yomu.extension.api"
        const val Y_META_NSFW = "yomu.extension.nsfw"

        const val T_FEATURE = "tachiyomi.extension"
        const val T_META_CLASS = "tachiyomi.extension.class"
        const val T_META_NSFW = "tachiyomi.extension.nsfw"
        const val T_NOVEL_FEATURE = "tachiyomi.novelextension"
        const val T_NOVEL_META_CLASS = "tachiyomi.novelextension.class"
        const val T_NOVEL_META_NSFW = "tachiyomi.novelextension.nsfw"
        const val T_META_NAME = "tachiyomix.name"
        const val T_META_LIB = "tachiyomix.extensionLib"
        const val T_META_CONTENT_WARNING = "tachiyomix.contentWarning"

        internal fun rewriteTsundokuClassName(className: String): String? = when {
            className.startsWith("app.tsundoku.extension.") ->
                "eu.kanade.tachiyomi.extension." + className.removePrefix("app.tsundoku.extension.")
            else -> null
        }

        private const val PRIVATE_EXT = "ext"
        private const val BUNDLED_DIR = "extensions"

        /** A package name that is safe to use as a file name. */
        private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

        @Suppress("DEPRECATION")
        private val PACKAGE_FLAGS = PackageManager.GET_META_DATA or PackageManager.GET_CONFIGURATIONS or
            if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

        internal fun formatOf(info: PackageInfo): ExtensionFormat? {
            val meta = info.applicationInfo?.metaData
            val features = info.reqFeatures.orEmpty()
            return when {
                meta?.containsKey(Y_META_CLASS) == true -> ExtensionFormat.YOMU
                features.any { it.name == T_FEATURE || it.name == T_NOVEL_FEATURE } ||
                    meta?.containsKey(T_META_CLASS) == true ||
                    meta?.containsKey(T_NOVEL_META_CLASS) == true -> ExtensionFormat.TACHIYOMI
                app.yomu.data.source.tsundoku.TsundokuCompat.parseManifest(info) != null -> ExtensionFormat.TSUNDOKU
                else -> null
            }
        }

        private fun contentWarningOf(format: ExtensionFormat, meta: android.os.Bundle?): ContentWarning = when {
            meta == null -> ContentWarning.SAFE
            format == ExtensionFormat.YOMU -> if (meta.getInt(Y_META_NSFW, 0) == 1) ContentWarning.NSFW else ContentWarning.SAFE
            meta.containsKey(T_META_CONTENT_WARNING) -> when ((meta.get(T_META_CONTENT_WARNING) as? Number)?.toInt()) {
                1 -> ContentWarning.MIXED
                2 -> ContentWarning.NSFW
                else -> ContentWarning.SAFE
            }
            (meta.get(T_META_NSFW) as? Number)?.toInt() == 1 || (meta.get(T_NOVEL_META_NSFW) as? Number)?.toInt() == 1 -> ContentWarning.NSFW
            else -> ContentWarning.SAFE
        }

        /** extensions-lib version: the explicit meta-data, else the first two parts of versionName ("1.4.12" → 1.4). */
        private fun libVersionOf(info: PackageInfo): Double? {
            val raw = info.applicationInfo?.metaData?.get(T_META_LIB)
            val explicit = when (raw) {
                is Number -> raw.toString().toDoubleOrNull()?.takeIf { it != 0.0 }
                is String -> raw.toDoubleOrNull()
                else -> null
            }
            return explicit ?: info.versionName?.substringBeforeLast('.')?.toDoubleOrNull()
        }

        @Suppress("DEPRECATION")
        internal fun versionCodeOf(info: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

        /** SHA-256 fingerprints of the signing certificates (lowercase hex), as stores publish them. */
        @SuppressLint("PackageManagerGetSignatures")
        @Suppress("DEPRECATION")
        internal fun signaturesOf(info: PackageInfo): List<String> {
            val sigs = if (Build.VERSION.SDK_INT >= 28) {
                // apkContentsSigners is the set that actually signed this APK; signingCertificateHistory also
                // contains keys that are no longer in use (rotation), which must not grant trust.
                info.signingInfo?.apkContentsSigners
            } else {
                info.signatures
            }
            return sigs.orEmpty().map { sha256(it.toByteArray()) }
        }

        /** Signers used by earlier versions of the package (rotation); only for validating an upgrade. */
        @SuppressLint("PackageManagerGetSignatures")
        @Suppress("DEPRECATION")
        internal fun signingHistoryOf(info: PackageInfo): List<String> {
            val sigs = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.signingCertificateHistory else info.signatures
            return sigs.orEmpty().map { sha256(it.toByteArray()) }
        }

        /** An update may keep the same signers or rotate to a key recorded in the installed package's history. */
        internal fun canUpgrade(current: PackageInfo, next: PackageInfo): Boolean {
            val old = signaturesOf(current).toSet()
            val new = signaturesOf(next).toSet()
            if (old == new) return true
            if (old.isEmpty() || new.isEmpty()) return false
            val history = signingHistoryOf(current).toSet()
            return new.all { it in history }
        }

        internal fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        private const val PREVIEW_TTL_MS = 5 * 60_000L
    }
}
