package app.yomu.feature.catalog

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.runCatchingApp
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.stateIn
import app.yomu.core.ui.components.errorMessage
import app.yomu.data.source.AvailableExtension
import app.yomu.data.source.AvailablePackEntry
import app.yomu.data.source.CatalogPack
import app.yomu.data.source.CatalogPackManager
import app.yomu.data.source.CatalogPackRepoState
import app.yomu.data.source.ExtensionException
import app.yomu.data.source.ExtensionManager
import app.yomu.data.source.ExtensionStatus
import app.yomu.data.source.ExtensionUpdate
import app.yomu.data.source.InstalledExtension
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.SourceManager
import app.yomu.data.source.StoreInfo
import app.yomu.data.source.StoreState
import app.yomu.data.source.lnreader.LnHttpBridge
import app.yomu.data.source.lnreader.LnPlugin
import app.yomu.data.source.lnreader.LnPluginManager
import app.yomu.data.source.lnreader.LnPluginManifest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/** State of previewing an LNReader `plugins.min.json` repository URL. */
sealed interface LnRepoPreview {
    val url: String
    data class Loading(override val url: String) : LnRepoPreview
    data class Ready(override val url: String, val plugins: List<LnPluginManifest>) : LnRepoPreview
    data class Failed(override val url: String, val message: String) : LnRepoPreview
}

/** A language section of the available extensions list. */
data class ExtensionGroup(val lang: String, val items: List<AvailableExtension>)

/** State of the "add store" dialog. */
sealed interface StorePreview {
    val input: String
    data class Loading(override val input: String) : StorePreview
    data class Ready(override val input: String, val info: StoreInfo, val count: Int, val nsfwCount: Int) : StorePreview
    data class Failed(override val input: String, val message: Int, val detail: String?) : StorePreview
}

/** State of previewing a `yomu-catalog-pack-v1` JSON catalog pack URL. */
sealed interface CatalogPackPreview {
    val url: String
    data class Loading(override val url: String) : CatalogPackPreview
    data class Ready(override val url: String, val pack: CatalogPack) : CatalogPackPreview
    data class Failed(override val url: String, val message: String) : CatalogPackPreview
}

/** Extensions screen: installed (with updates, untrusted and broken ones), available by language, and repositories. */
class ExtensionsViewModel(
    private val context: Context,
    private val extensions: ExtensionManager,
    private val settings: AppSettings,
    private val sources: SourceManager,
    private val lnPlugins: LnPluginManager? = null,
    internal val batches: ExtensionUpdates = ExtensionUpdates(extensions, app.yomu.core.common.AppScope()),
    private val catalogPacks: CatalogPackManager? = null,
) : ViewModel() {
    val packRepos: StateFlow<List<CatalogPackRepoState>> = catalogPacks?.repos ?: MutableStateFlow(emptyList())
    val packAvailable: StateFlow<List<AvailablePackEntry>> = catalogPacks?.available ?: MutableStateFlow(emptyList())
    private val _packPreview = MutableStateFlow<CatalogPackPreview?>(null)
    val packPreview: StateFlow<CatalogPackPreview?> = _packPreview.asStateFlow()
    private var packPreviewJob: Job? = null
    private val _packInstalling = MutableStateFlow<Set<String>>(emptySet())
    val packInstalling: StateFlow<Set<String>> = _packInstalling.asStateFlow()

    fun previewCatalogPack(input: String) {
        val url = input.trim()
        if (url.isEmpty()) return
        val manager = catalogPacks ?: return
        packPreviewJob?.cancel()
        _packPreview.value = CatalogPackPreview.Loading(url)
        packPreviewJob = viewModelScope.launch(ScreenErrors) {
            _packPreview.value = try {
                val pack = manager.preview(url)
                ensureActive()
                CatalogPackPreview.Ready(url, pack)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                CatalogPackPreview.Failed(url, errorMessage(context, e))
            }
        }
    }

    fun dismissPackPreview() {
        packPreviewJob?.cancel()
        _packPreview.value = null
    }

    fun saveCatalogPack(input: String) = viewModelScope.launch(ScreenErrors) {
        val manager = catalogPacks ?: return@launch
        val url = input.trim()
        if (url.isEmpty()) return@launch
        runCatchingApp {
            val pack = manager.addPack(url)
            connected.value = pack.url
            dismissPackPreview()
            _events.send(CatalogEvent.Message(R.string.ext_pack_added, pack.name))
        }.onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun removeCatalogPack(url: String) = viewModelScope.launch(ScreenErrors) {
        val manager = catalogPacks ?: return@launch
        runCatchingApp {
            manager.removePack(url, removeInstalledSources = false)
            _events.send(CatalogEvent.Message(R.string.ext_pack_removed))
        }.onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun installPackEntry(item: AvailablePackEntry) = viewModelScope.launch(ScreenErrors) {
        val manager = catalogPacks ?: return@launch
        val key = item.entry.url
        if (key in _packInstalling.value) return@launch
        _packInstalling.update { it + key }
        try {
            manager.installEntry(item)
                .onSuccess { _events.send(CatalogEvent.Message(R.string.ext_installed, item.entry.name)) }
                .onFailure { _events.send(CatalogEvent.Failure(it)) }
        } finally {
            _packInstalling.update { it - key }
        }
    }
    val lnInstalled: StateFlow<List<LnPlugin>> = lnPlugins?.plugins ?: MutableStateFlow(emptyList())
    val lnRepos: StateFlow<Set<String>> = settings.lnReaderRepos.flow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    val pausedLn = settings.pausedLnRepos.flow.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    private val activeLn = combine(settings.lnReaderRepos.flow, settings.pausedLnRepos.flow) { repos, paused ->
        repos - paused
    }.distinctUntilChanged()
    data class IndexStatus(val count: Int? = null, val syncedAt: Long? = null, val failed: Boolean = false)
    private val _lnStatus = MutableStateFlow<Map<String, IndexStatus>>(emptyMap())
    val lnStatus = _lnStatus.asStateFlow()
    val lnConcurrency: StateFlow<Int> = settings.lnReaderConcurrency.stateIn(viewModelScope)
    val lnDelayMs: StateFlow<Long> = settings.lnReaderDelayMs.stateIn(viewModelScope)

    private val _lnRepoPreview = MutableStateFlow<LnRepoPreview?>(null)
    val lnRepoPreview: StateFlow<LnRepoPreview?> = _lnRepoPreview.asStateFlow()
    private var lnPreviewJob: Job? = null

    private val _lnRepoCatalogs = MutableStateFlow<Map<String, List<LnPluginManifest>>>(emptyMap())

    private val _lnInstalling = MutableStateFlow<Map<String, Float?>>(emptyMap())
    val lnInstalling: StateFlow<Map<String, Float?>> = _lnInstalling.asStateFlow()

    fun previewLnRepository(input: String) {
        val url = input.trim()
        if (url.isEmpty()) return
        val manager = lnPlugins ?: return
        lnPreviewJob?.cancel()
        _lnRepoPreview.value = LnRepoPreview.Loading(url)
        lnPreviewJob = viewModelScope.launch(ScreenErrors) {
            _lnRepoPreview.value = try {
                val plugins = manager.fetchRepositoryIndex(url)
                ensureActive()
                LnRepoPreview.Ready(url, plugins)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                LnRepoPreview.Failed(url, errorMessage(context, e))
            }
        }
    }

    fun dismissLnPreview() {
        lnPreviewJob?.cancel()
        _lnRepoPreview.value = null
    }

    fun saveLnRepository(input: String) = viewModelScope.launch(ScreenErrors) {
        val url = input.trim()
        val checked = lnRepoPreview.value as? LnRepoPreview.Ready ?: return@launch
        if (url != checked.url || checked.plugins.isEmpty()) return@launch
        _lnRepoPreview.value = null
        runCatchingApp {
            LnHttpBridge.validateUrl(url)
            // The activeLn collector may run before the DataStore update resumes.
            // Stage the checked index first. lnAvailable only exposes saved URLs.
            _lnRepoCatalogs.update { it + (url to checked.plugins) }
            try {
                settings.lnReaderRepos.update { it + url }
            } catch (failure: Exception) {
                _lnRepoCatalogs.update { if (it[url] === checked.plugins) it - url else it }
                throw failure
            }
            _lnStatus.update { it + (url to IndexStatus(checked.plugins.size, System.currentTimeMillis())) }
            connected.value = url
            dismissLnPreview()
        }.onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun removeLnRepository(url: String) = viewModelScope.launch(ScreenErrors) {
        settings.lnReaderRepos.update { it - url }
        settings.pausedLnRepos.update { it - url }
        _lnStatus.update { it - url }
        _lnRepoCatalogs.update { it - url }
    }

    fun setPaused(url: String, novel: Boolean, paused: Boolean) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp {
            if (novel) {
                settings.pausedLnRepos.update { if (paused) it + url else it - url }
                if (paused) _lnRepoCatalogs.update { it - url }
            } else extensions.setStorePaused(url, paused)
        }.onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun refreshRepository(url: String, novel: Boolean) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp {
            if (novel) refreshLnRepos(listOf(url), force = true) else extensions.refreshStores(url)
        }.onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun installLnPlugin(manifest: LnPluginManifest) = viewModelScope.launch(ScreenErrors) {
        val manager = lnPlugins ?: return@launch
        _lnInstalling.update { it + (manifest.id to 0f) }
        try {
            manager.installFromUrl(manifest) { progress ->
                _lnInstalling.update { it + (manifest.id to progress) }
            }
            _events.send(CatalogEvent.Message(R.string.ln_plugin_installed, manifest.name))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _events.send(CatalogEvent.Failure(e))
        } finally {
            _lnInstalling.update { it - manifest.id }
        }
    }

    fun removeLnPlugin(id: String) = viewModelScope.launch(ScreenErrors) {
        val name = lnInstalled.value.firstOrNull { it.manifest.id == id }?.manifest?.name ?: id
        if (lnPlugins?.remove(id) == true) {
            _events.send(CatalogEvent.Message(R.string.ln_plugin_removed, name))
        }
    }

    fun lnPluginSettings(id: String): Map<String, String> = lnPlugins?.settings(id).orEmpty()

    fun saveLnPluginSettings(id: String, name: String, values: Map<String, String>) = viewModelScope.launch(ScreenErrors) {
        val manager = lnPlugins ?: return@launch
        runCatchingApp { manager.saveSettings(id, values) }
            .onSuccess { _events.send(CatalogEvent.Message(R.string.ln_plugin_settings_saved, name)) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun setLnConcurrency(value: Int) = viewModelScope.launch(ScreenErrors) {
        settings.lnReaderConcurrency.set(value.coerceIn(1, 6))
    }

    fun setLnDelayMs(value: Long) = viewModelScope.launch(ScreenErrors) {
        settings.lnReaderDelayMs.set(value.coerceIn(0L, 2_000L))
    }

    /** Extensions whose sources are all hidden from the catalog and the global search. */
    val hiddenExtensions: StateFlow<Set<String>> = settings.hiddenExtensions.stateIn(viewModelScope)

    /** Pin, on/off and hidden state of every source, for the settings of an extension's sources. */
    val sourceInfos: StateFlow<Map<Long, SourceInfo>> = sources.infos.map { l -> l.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun setExtensionHidden(pkg: String, hidden: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setExtensionHidden(pkg, hidden) }
    fun setSourceHidden(id: Long, hidden: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setHidden(id, hidden) }
    fun setSourcePinned(id: Long, pinned: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setPinned(id, pinned) }
    fun setSourceEnabled(id: Long, enabled: Boolean) = viewModelScope.launch(ScreenErrors) { sources.setEnabled(id, enabled) }

    private val _events = Channel<CatalogEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val query = MutableStateFlow("")
    val availableQuery = MutableStateFlow("")
    // Draft URLs can include query tokens. Keep them only for this ViewModel's lifetime.
    val repositoryDraft = MutableStateFlow("")
    val provider = MutableStateFlow<String?>(null)
    val compatibleOnly = MutableStateFlow(false)
    val safeOnly = MutableStateFlow(false)
    val connected = MutableStateFlow<String?>(null)
    val repositoryQuery = MutableStateFlow("")
    val views = settings.sourceViews.flow


    /** Adult extensions are hidden under [ContentPreference.SAFE]; the old switch is replaced by that preference. */
    val showNsfw: StateFlow<Boolean> = settings.contentPreference.flow
        .map { it != app.yomu.domain.catalog.ContentPreference.SAFE }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val installing: StateFlow<Map<String, Float?>> = extensions.installing
    val refreshing: StateFlow<Boolean> = extensions.refreshing
    val stores: StateFlow<List<StoreState>> = extensions.stores
    val updates: StateFlow<List<ExtensionUpdate>> = extensions.updates

    /** Languages the available list is filtered by (the default set when the user has not chosen any). */
    val languages: StateFlow<Set<String>> = settings.extensionLanguages.flow
        .map { set -> set.ifEmpty { defaultLanguages() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, defaultLanguages())

    val installed: StateFlow<List<InstalledExtension>> = combine(extensions.installed, query) { list, q ->
        val term = q.trim()
        list.filter { term.isBlank() || it.name.contains(term, true) || it.pkg.contains(term, true) || it.storeName.orEmpty().contains(term, true) || it.sources.any { src -> src.name.contains(term, true) } }
            .sortedWith(compareBy<InstalledExtension> { it.status != ExtensionStatus.UNTRUSTED }.thenBy { it.name.lowercase() })
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val lnFilteredInstalled: StateFlow<List<LnPlugin>> = combine(lnInstalled, query) { list, q ->
        val term = q.trim()
        list.filter {
            term.isBlank() ||
                it.manifest.name.contains(term, true) ||
                it.manifest.id.contains(term, true) ||
                it.manifest.language.contains(term, true)
        }.sortedBy { it.manifest.name.lowercase() }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val lnAvailable: StateFlow<List<LnPluginManifest>> = combine(
        _lnRepoCatalogs,
        activeLn,
        lnInstalled,
        availableQuery,
        provider,
    ) { catalogs, repositories, installedList, q, store ->
        val installedIds = installedList.mapTo(HashSet()) { it.manifest.id }
        val term = q.trim()
        catalogs.asSequence()
            .filter { it.key in repositories && (store == null || it.key == store) }
            .flatMap { (url, plugins) -> plugins.asSequence().map { it.copy(repoUrl = url) } }
            .filter { it.id !in installedIds && it.url.isNotBlank() }
            .distinctBy { it.repoUrl to it.id }
            .filter {
                term.isBlank() ||
                    it.name.contains(term, true) ||
                    it.id.contains(term, true) ||
                    it.language.contains(term, true) ||
                    it.site.contains(term, true) || it.repoUrl.contains(term, true)
            }
            .sortedBy { it.name.lowercase() }
            .toList()
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Every language that any store offers, for the language picker. */
    val allLanguages: StateFlow<List<String>> = extensions.available.map { list ->
        list.map { it.lang }.distinct().sortedWith(languageOrder())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val filters = combine(views, provider, compatibleOnly, safeOnly, languages) { prefs, url, supported, safe, langs ->
        PackageFilters(langs, prefs.appearance(1).grouped, url, supported, safe)
    }

    val available = combine(
        extensions.available, extensions.installed, availableQuery, showNsfw, filters,
    ) { all, installed, q, nsfw, options ->
        options.select(all, installed.mapTo(hashSetOf()) { it.pkg }, q, nsfw)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val installedTotal = combine(extensions.installed, lnInstalled) { packages, plugins ->
        packages.size + plugins.size
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _preview = MutableStateFlow<StorePreview?>(null)
    val preview: StateFlow<StorePreview?> = _preview.asStateFlow()
    private var previewJob: Job? = null

    init {
        viewModelScope.launch(ScreenErrors) {
            if (extensions.installed.value.isEmpty()) extensions.reload()
            if (System.currentTimeMillis() - extensions.lastStoreRefreshAt > STORE_REFRESH_MS) refreshStores()
        }
        viewModelScope.launch(ScreenErrors) {
            activeLn.collect { urls ->
                val missing = urls.filter { it !in _lnRepoCatalogs.value }
                if (missing.isNotEmpty()) refreshLnRepos(missing)
            }
        }
        viewModelScope.launch(ScreenErrors) {
            catalogPacks?.refreshAll()
        }
    }

    fun refresh() = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { extensions.reload() }
        refreshStores()
        val savedLn = lnRepos.value - pausedLn.value
        if (savedLn.isNotEmpty()) refreshLnRepos(savedLn, force = true)
        runCatchingApp { catalogPacks?.refreshAll(force = true) }
    }

    private suspend fun refreshLnRepos(urls: Collection<String>, force: Boolean = false) {
        val manager = lnPlugins ?: return
        urls.forEach { url ->
            if (url in settings.pausedLnRepos.get() || url !in settings.lnReaderRepos.get()) return@forEach
            val result = runCatchingApp { manager.fetchRepositoryIndex(url, force = force) }
            if (url in settings.pausedLnRepos.get() || url !in settings.lnReaderRepos.get()) return@forEach
            result.onSuccess { plugins ->
                _lnRepoCatalogs.update { it + (url to plugins) }
                _lnStatus.update { it + (url to IndexStatus(plugins.size, System.currentTimeMillis())) }
            }.onFailure {
                _lnStatus.update { states -> states + (url to (states[url] ?: IndexStatus()).copy(failed = true)) }
                _events.send(CatalogEvent.Failure(it))
            }
        }
    }

    private suspend fun refreshStores() {
        runCatchingApp { extensions.refreshStores() }.onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    private val pendingLanguages = mutableMapOf<String, Set<String>>()
    internal val installedPackage = MutableStateFlow<String?>(null)

    // Match the loaded package, never arbitrary source IDs from a remote index.
    private suspend fun applyLanguages(ext: InstalledExtension) {
        val chosen = pendingLanguages[ext.pkg] ?: return
        if (ext.status != ExtensionStatus.LOADED) return
        pendingLanguages.remove(ext.pkg)
        val (visible, hidden) = ext.sources.partition { it.lang in chosen }
        if (visible.isEmpty()) return
        val show = visible.map { it.id.toString() }.toSet()
        val hide = hidden.map { it.id.toString() }.toSet()
        settings.hiddenSources.update { (it + hide) - show }
    }

    fun install(ext: AvailableExtension, selected: Set<String> = emptySet()) = viewModelScope.launch(ScreenErrors) {
        run(ext.name) { extensions.install(ext) }?.let { pkg ->
            if (selected.isNotEmpty()) pendingLanguages[pkg] = selected
            extensions.installed.value.firstOrNull { it.pkg == pkg }?.let { applyLanguages(it) }
            installedPackage.value = pkg
            _events.send(CatalogEvent.Message(R.string.ext_installed, ext.name))
        }
    }

    fun update(update: ExtensionUpdate) = viewModelScope.launch(ScreenErrors) {
        run(update.installed.name) { extensions.install(update.available) }
            ?.let { _events.send(CatalogEvent.Message(R.string.ext_updated, update.installed.name)) }
    }

    internal val queue get() = batches.queue

    /** Removes the trust of an extension; it stops loading until trusted again, nothing is deleted. */
    fun untrust(ext: InstalledExtension) = viewModelScope.launch(ScreenErrors) {
        runCatchingApp { extensions.untrust(listOf(ext)) }
            .onSuccess { _events.send(CatalogEvent.Message(R.string.ext_untrusted, ext.name)) }
            .onFailure { _events.send(CatalogEvent.Failure(it)) }
    }

    fun installFromFile(uri: Uri) = viewModelScope.launch(ScreenErrors) {
        run(null) { extensions.installFromUri(uri) }?.let { pkg ->
            installedPackage.value = pkg
            val ext = extensions.installed.value.firstOrNull { it.pkg == pkg }
            _events.send(CatalogEvent.Message(R.string.ext_installed, ext?.name ?: pkg))
        }
    }

    fun uninstall(ext: InstalledExtension) = viewModelScope.launch(ScreenErrors) {
        pendingLanguages.remove(ext.pkg)
        if (!extensions.uninstall(ext)) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${ext.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } else {
            _events.send(CatalogEvent.Message(R.string.ext_removed, ext.name))
        }
    }

    fun trust(ext: InstalledExtension) = viewModelScope.launch(ScreenErrors) {
        extensions.trust(ext)
        val now = extensions.installed.value.firstOrNull { it.pkg == ext.pkg }
        if (now != null) applyLanguages(now)
        when (now?.status) {
            ExtensionStatus.LOADED -> _events.send(CatalogEvent.Message(R.string.ext_trusted_one, now.name))
            ExtensionStatus.BROKEN -> _events.send(CatalogEvent.Message(R.string.ext_broken_after_trust, now.error ?: now.name))
            else -> Unit
        }
    }

    /** Trusts every extension in [list] (the ones the user saw in the "Trust all" dialog) at once. */
    fun trustAll(list: List<InstalledExtension>) = viewModelScope.launch(ScreenErrors) {
        if (list.isEmpty()) return@launch
        extensions.trust(list)
        val pkgs = list.map { it.pkg }.toSet()
        extensions.installed.value.filter { it.pkg in pkgs }.forEach { applyLanguages(it) }
        val failed = extensions.installed.value.filter { it.pkg in pkgs && it.status == ExtensionStatus.BROKEN }
        if (failed.isEmpty()) {
            _events.send(CatalogEvent.Message(R.string.ext_trusted_all))
        } else {
            _events.send(CatalogEvent.Message(R.string.ext_broken_after_trust, failed.joinToString { it.name }))
        }
    }

    /** The menu's quick toggle: it moves between hiding and listing adult extensions, never all the way to "show". */
    fun setShowNsfw(value: Boolean) = viewModelScope.launch(ScreenErrors) {
        settings.contentPreference.set(
            if (value) app.yomu.domain.catalog.ContentPreference.MIXED else app.yomu.domain.catalog.ContentPreference.SAFE,
        )
    }

    fun toggleLanguage(lang: String) = viewModelScope.launch(ScreenErrors) {
        settings.extensionLanguages.update { current ->
            val base = current.ifEmpty { defaultLanguages() }
            (if (lang in base) base - lang else base + lang).ifEmpty { setOf(lang) }
        }
    }

    fun resetLanguages() = viewModelScope.launch(ScreenErrors) { settings.extensionLanguages.set(emptySet()) }

    // region stores

    /** Starts checking a store address; the dialog shows its name and size before anything is saved. */
    fun previewStore(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        previewJob?.cancel()
        _preview.value = StorePreview.Loading(text)
        previewJob = viewModelScope.launch(ScreenErrors) {
            _preview.value = try {
                val (info, list) = extensions.preview(text)
                ensureActive()
                StorePreview.Ready(text, info, list.size, list.count { it.isNsfw })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val res = messageFor(e)
                if (res != null) {
                    StorePreview.Failed(text, res, e.message)
                } else {
                    // Network and HTTP problems: say what happened instead of "not a repository".
                    StorePreview.Failed(text, R.string.ext_store_unreachable, errorMessage(context, e))
                }
            }
        }
    }

    fun dismissPreview() {
        previewJob?.cancel()
        _preview.value = null
    }

    fun confirmStore() = viewModelScope.launch(ScreenErrors) {
        val p = _preview.value as? StorePreview.Ready ?: return@launch
        _preview.value = null
        run(null) { extensions.addStore(p.input) }?.let {
            connected.value = it.url
            _events.send(CatalogEvent.Message(R.string.ext_store_added, it.name))
        }
    }

    fun removeStore(url: String) = viewModelScope.launch(ScreenErrors) { extensions.removeStore(url) }

    // endregion

    /** Runs an extension operation and reports failures; returns null when it failed. */
    private suspend fun <T> run(name: String?, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        val res = messageFor(e)
        if (res != null) _events.send(CatalogEvent.Message(res, name ?: e.message)) else _events.send(CatalogEvent.Failure(e))
        null
    }

    private fun messageFor(e: Throwable): Int? = when ((e as? ExtensionException)?.reason) {
        ExtensionException.Reason.NOT_AN_APK -> R.string.ext_err_not_apk
        ExtensionException.Reason.NOT_AN_EXTENSION -> R.string.ext_err_not_extension
        ExtensionException.Reason.PACKAGE_MISMATCH -> R.string.ext_err_package
        ExtensionException.Reason.UNSIGNED -> R.string.ext_err_unsigned
        ExtensionException.Reason.SIGNATURE_MISMATCH -> R.string.ext_err_signature
        ExtensionException.Reason.DOWNGRADE -> R.string.ext_err_downgrade
        ExtensionException.Reason.UNSUPPORTED_LIB -> R.string.ext_err_lib
        ExtensionException.Reason.STORE_EXISTS -> R.string.ext_store_exists
        ExtensionException.Reason.STORE_SAME_KEY -> R.string.ext_store_same_key
        ExtensionException.Reason.STORE_INVALID -> R.string.ext_store_invalid
        ExtensionException.Reason.STORE_KEY_CHANGED -> R.string.ext_store_key_changed
        ExtensionException.Reason.DOWNLOAD_FAILED -> R.string.ext_err_download
        null -> null
    }

    companion object {
        private const val STORE_REFRESH_MS = 10 * 60 * 1000L

        fun defaultLanguages(): Set<String> = setOf(Locale.getDefault().language, "en", "all")

        /** Device language first, then multilingual, English and the rest alphabetically by name. */
        fun languageOrder(): Comparator<String> {
            val device = Locale.getDefault().language
            return compareBy<String> { lang ->
                when {
                    lang == device || lang.startsWith("$device-") -> 0
                    lang == "all" || lang == "multi" -> 1
                    lang == "en" -> 2
                    else -> 3
                }
            }.thenBy { languageName(it).lowercase() }
        }
    }
}
