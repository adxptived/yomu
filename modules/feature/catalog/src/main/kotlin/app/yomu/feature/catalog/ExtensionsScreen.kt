package app.yomu.feature.catalog

import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.MotionContent
import androidx.compose.animation.AnimatedContent
import app.yomu.core.ui.components.yomuAnimateContentSize
import androidx.compose.animation.core.tween
import app.yomu.core.ui.components.FilterSheetBody
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.LocalReduceMotion
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Badge
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.YomuCircularProgress
import app.yomu.core.ui.components.YomuListItem
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.SearchableBarTitle
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.TabCrossfade
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.CopyActionButton
import app.yomu.core.ui.components.CopyIconButton
import app.yomu.core.ui.components.copyText
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.source.AvailableExtension
import app.yomu.data.source.AvailablePackEntry
import app.yomu.data.source.BrokenReason
import app.yomu.data.source.CatalogPackProtocol
import app.yomu.data.source.CatalogPackRepoState
import app.yomu.data.source.ContentWarning
import app.yomu.data.source.ExtensionStatus
import app.yomu.data.source.ExtensionUpdate
import app.yomu.data.source.InstalledExtension
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.StoreState
import app.yomu.data.source.lnreader.LnPlugin
import app.yomu.data.source.lnreader.LnPluginManifest
import app.yomu.source.SourceContent
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

private enum class ExtensionScopeFilter { ALL, BOOKS_AUDIO, MANGA, NOVELS }

/** Mihon-style extension manager: installed (updates, trust, errors), available by language, LNReader novel plugins, and repositories. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    viewModel: ExtensionsViewModel,
    onBack: () -> Unit,
    onOpenSourceSettings: (Long) -> Unit = {},
    addStoreUrl: String? = null,
    openRepositories: Boolean = false,
    openAvailable: Boolean = false,
    adding: Boolean = false,
    installFile: Boolean = false,
    openInstalled: Boolean = false,
    embedded: Boolean = false,
    inlineTop: androidx.compose.ui.unit.Dp? = null,
    connectedRepo: String? = null,
    onRepoConsumed: () -> Unit = {},
    onImport: (String) -> Unit = {},
    onRepositories: () -> Unit = {},
    onGuide: () -> Unit = {},
    onAddSource: () -> Unit = {},
    onOpenSource: (Long) -> Unit = {},
) {
    val total by viewModel.installedTotal.collectAsStateWithLifecycle()
    val queue by viewModel.queue.state.collectAsStateWithLifecycle()
    val running = queue.any { it.phase == UpdatePhase.INSTALLING }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var collapsed by rememberSaveable { mutableStateOf(listOf<String>()) }
    val toggle: (String) -> Unit = { key ->
        collapsed = if (key in collapsed) collapsed - key else collapsed + key
    }
    val installations by viewModel.installed.collectAsStateWithLifecycle()
    val groups by viewModel.available.collectAsStateWithLifecycle()
    val updates by viewModel.updates.collectAsStateWithLifecycle()
    val stores by viewModel.stores.collectAsStateWithLifecycle()
    val installing by viewModel.installing.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val nsfw by viewModel.showNsfw.collectAsStateWithLifecycle()

    val languages by viewModel.languages.collectAsStateWithLifecycle()
    val allLanguages by viewModel.allLanguages.collectAsStateWithLifecycle()
    val hiddenExtensions by viewModel.hiddenExtensions.collectAsStateWithLifecycle()
    val sourceInfos by viewModel.sourceInfos.collectAsStateWithLifecycle()
    val lnFilteredInstalled by viewModel.lnFilteredInstalled.collectAsStateWithLifecycle()
    val lnAvailable by viewModel.lnAvailable.collectAsStateWithLifecycle()
    val lnRepos by viewModel.lnRepos.collectAsStateWithLifecycle()
    val pausedLn by viewModel.pausedLn.collectAsStateWithLifecycle()
    val lnStatus by viewModel.lnStatus.collectAsStateWithLifecycle()
    val lnInstalling by viewModel.lnInstalling.collectAsStateWithLifecycle()
    val lnConcurrency by viewModel.lnConcurrency.collectAsStateWithLifecycle()
    val lnDelayMs by viewModel.lnDelayMs.collectAsStateWithLifecycle()
    val packRepos by viewModel.packRepos.collectAsStateWithLifecycle()
    val packAvailable by viewModel.packAvailable.collectAsStateWithLifecycle()
    val packInstalling by viewModel.packInstalling.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val preferences by viewModel.views.collectAsStateWithLifecycle(initialValue = null)
    val initialTab = when {
        openRepositories || addStoreUrl != null -> 2
        openAvailable -> 1
        openInstalled || installFile -> 0
        else -> preferences?.startTab?.coerceIn(0, 2) ?: 0
    }
    var selectedTab by rememberSaveable { mutableStateOf<Int?>(null) }
    val tab = selectedTab ?: initialTab
    val searchState = when (tab) {
        0 -> viewModel.query
        1 -> viewModel.availableQuery
        else -> viewModel.repositoryQuery
    }
    val query by searchState.collectAsStateWithLifecycle()
    val scopes = listOf(
        rememberSaveable { mutableStateOf(ExtensionScopeFilter.ALL) },
        rememberSaveable { mutableStateOf(ExtensionScopeFilter.ALL) },
        rememberSaveable { mutableStateOf(ExtensionScopeFilter.ALL) },
    )
    var scopeFilter by scopes[tab]
    var searching by listOf(
        rememberSaveable { mutableStateOf(false) },
        rememberSaveable { mutableStateOf(false) },
        rememberSaveable { mutableStateOf(false) },
    )[tab]
    val installedState = rememberLazyListState()
    val availableState = rememberLazyListState()
    var viewOpen by remember { mutableStateOf(false) }
    var networkOpen by remember { mutableStateOf(false) }
    var removePlugin by remember { mutableStateOf<String?>(null) }
    var removeNovel by remember { mutableStateOf<String?>(null) }
    var removePack by remember { mutableStateOf<CatalogPackRepoState?>(null) }
    var packRepo by rememberSaveable { mutableStateOf(false) }
    var addingRepo by rememberSaveable { mutableStateOf(adding) }
    BackHandler(enabled = searching) {
        searching = false
        searchState.value = ""
    }
    var showMenu by remember { mutableStateOf(false) }
    var trustFor by remember { mutableStateOf<InstalledExtension?>(null) }
    var trustAll by remember { mutableStateOf<List<InstalledExtension>?>(null) }
    var uninstallFor by remember { mutableStateOf<InstalledExtension?>(null) }
    var detailsFor by remember { mutableStateOf<String?>(null) }
    val justInstalled by viewModel.installedPackage.collectAsStateWithLifecycle()
    LaunchedEffect(justInstalled, installations) {
        val pkg = justInstalled ?: return@LaunchedEffect
        if (viewModel.query.value.isNotBlank()) viewModel.query.value = ""
        if (installations.any { it.pkg == pkg }) {
            detailsFor = pkg
            viewModel.installedPackage.value = null
        }
    }
    val connected by viewModel.connected.collectAsStateWithLifecycle()
    val provider by viewModel.provider.collectAsStateWithLifecycle()
    val compatible by viewModel.compatibleOnly.collectAsStateWithLifecycle()
    val safe by viewModel.safeOnly.collectAsStateWithLifecycle()
    var storeDetails by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var availableDetails by remember { mutableStateOf<AvailableExtension?>(null) }
    var novelRepo by rememberSaveable { mutableStateOf(false) }
    var removeStore by remember { mutableStateOf<StoreState?>(null) }
    var filterOpen by remember { mutableStateOf(false) }
    var pickLanguages by remember { mutableStateOf(false) }
    var confirmLnInstall by remember { mutableStateOf<LnPluginManifest?>(null) }
    var lnSettingsFor by remember { mutableStateOf<LnPlugin?>(null) }
    val reposListState = rememberLazyListState()
    val uiScope = rememberCoroutineScope()
    val pickApk =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::installFromFile) }
    fun selectFile() {
        pickApk.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream"))
    }
    var fileRequested by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(installFile) {
        if (installFile && !fileRequested) {
            fileRequested = true
            selectFile()
        }
    }
    CatalogEventsEffect(viewModel.events, snackbar)

    fun browse(url: String) {
        viewModel.provider.value = url
        viewModel.availableQuery.value = ""
        scopes[1].value = ExtensionScopeFilter.ALL
        selectedTab = 1
        uiScope.launch { availableState.scrollToItem(0) }
    }
    LaunchedEffect(connectedRepo) {
        if (connectedRepo != null) {
            browse(connectedRepo)
            onRepoConsumed()
        }
    }
    fun providerDisplayName(url: String): String =
        repoDisplayName(
            url = url,
            customName = stores.firstOrNull { it.url == url }?.name?.takeIf { it.isNotBlank() }
                ?: packRepos.firstOrNull { it.url == url }?.name?.takeIf { it.isNotBlank() },
        )
    val repoAddedTemplate = stringResource(R.string.ext_repo_added_snackbar)
    val browseActionLabel = stringResource(R.string.ext_available_tab)
    LaunchedEffect(connected) {
        connected?.let { url ->
            viewModel.connected.value = null
            viewModel.repositoryDraft.value = ""
            addingRepo = false
            val result = snackbar.showSnackbar(
                message = String.format(repoAddedTemplate, providerDisplayName(url)),
                actionLabel = browseActionLabel,
                withDismissAction = true,
            )
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                browse(url)
            }
        }
    }
    var handled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(addStoreUrl) {
        val handoff = ExtensionRepoHandoff.consume()
        val targetUrl = handoff?.url ?: addStoreUrl?.trim()?.takeIf { !handled && it.isNotEmpty() }
        if (targetUrl != null) {
            handled = true
            selectedTab = 2
            val isPack = handoff?.kind == RepoLinkKind.CATALOG_PACK ||
                targetUrl.substringBefore('?').substringBefore('#').lowercase().let {
                    it.endsWith("/catalog-pack.json") || it.endsWith("/catalog-pack.min.json") || it.endsWith("/catalogs.json")
                }
            val isLn = !isPack && (handoff?.kind == RepoLinkKind.LNREADER ||
                targetUrl.substringBefore('?').substringBefore('#').lowercase().let {
                    it.endsWith("/plugins.min.json") || it.endsWith("/plugins.json")
                })
            addingRepo = true
            packRepo = isPack
            novelRepo = isLn
            viewModel.repositoryDraft.value = targetUrl
            when {
                isPack -> viewModel.previewCatalogPack(targetUrl)
                isLn -> viewModel.previewLnRepository(targetUrl)
                else -> viewModel.previewStore(targetUrl)
            }
        }
    }

    val openNovelRepos: () -> Unit = {
        addingRepo = true
        novelRepo = true
        selectedTab = 2
    }
    fun openRepoForPreview(url: String, kind: RepoLinkKind) {
        if (inlineTop != null) {
            ExtensionRepoHandoff.set(url, kind)
            onRepositories()
        } else {
            val isPack = kind == RepoLinkKind.CATALOG_PACK
            val isLn = kind == RepoLinkKind.LNREADER
            selectedTab = 2
            addingRepo = true
            novelRepo = isLn
            packRepo = isPack
            viewModel.repositoryDraft.value = url
            uiScope.launch { reposListState.scrollToItem(0) }
            when {
                isPack -> viewModel.previewCatalogPack(url)
                isLn -> viewModel.previewLnRepository(url)
                else -> viewModel.previewStore(url)
            }
        }
    }
    val ordered = preferences?.appearance(tab) ?: app.yomu.core.datastore.SourceAppearance()
    val installed = if (ordered.descending) installations.asReversed() else installations
    val available = if (ordered.descending) groups.asReversed() else groups
    val availableMangaCount = remember(available) { available.sumOf { it.items.size } }
    val filteredPacks = remember(packAvailable, query, provider) {
        packAvailable.filter { item ->
            (provider == null || item.repoUrl == provider) &&
                (query.isBlank() || item.entry.name.contains(query, true) || item.entry.description.orEmpty().contains(query, true) || item.repoName.contains(query, true))
        }
    }
    val installedBooksAudioCount = remember(installed, lnFilteredInstalled) {
        installed.count { ext -> ext.sources.any { it.content == SourceContent.BOOK || it.content == SourceContent.AUDIO } } +
            lnFilteredInstalled.count { it.manifest.sourceContent() == SourceContent.BOOK || it.manifest.sourceContent() == SourceContent.AUDIO }
    }
    val availableBooksAudioCount = remember(available, lnAvailable, filteredPacks) {
        filteredPacks.size +
            available.sumOf { g -> g.items.count { it.content == SourceContent.BOOK || it.content == SourceContent.AUDIO } } +
            lnAvailable.count { it.sourceContent() == SourceContent.BOOK || it.sourceContent() == SourceContent.AUDIO }
    }

    val visibleUpdates = remember(updates, installed) {
        val visible = installed.filter { it.status != ExtensionStatus.UNTRUSTED }.mapTo(hashSetOf()) { it.pkg }
        updates.filter { it.installed.pkg in visible }.distinctBy { it.installed.pkg }
    }
    if (selecting || queueOpen) {
        ExtensionUpdateDialog(viewModel.batches, visibleUpdates, queueOpen) {
            selecting = false
            queueOpen = false
        }
    }

    BackHandler(enabled = embedded && detailsFor != null) { detailsFor = null }
    SourceViewHost(tab, viewOpen, { viewOpen = false }) {
        val topBarBackdrop = rememberHazeState()
        val embeddedDetail = if (embedded && inlineTop == null) detailsFor?.let { pkg -> installed.firstOrNull { it.pkg == pkg } } else null
        AnimatedContent(targetState = embeddedDetail, label = "extension-detail") { detailExt ->
            if (detailExt != null) {
                androidx.compose.material3.Surface(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                        ExtensionDetailsContent(
                            ext = detailExt,
                            update = updates.firstOrNull { it.installed.pkg == detailExt.pkg },
                            onBack = { detailsFor = null },
                            onOpenSettings = { id -> detailsFor = null; onOpenSourceSettings(id) },
                            onOpenSource = { id -> detailsFor = null; onOpenSource(id) },
                            onUpdate = viewModel::update,
                            onTrust = { trustFor = detailExt },
                            onUntrust = { viewModel.untrust(detailExt) },
                            onUninstall = { detailsFor = null; uninstallFor = detailExt },
                            hidden = detailExt.pkg in hiddenExtensions,
                            onHide = { viewModel.setExtensionHidden(detailExt.pkg, it) },
                            infos = sourceInfos,
                            showSources = nsfw || !detailExt.isNsfw,
                            onShowContent = { viewModel.setShowNsfw(true) },
                            onPinSource = viewModel::setSourcePinned,
                            onEnableSource = viewModel::setSourceEnabled,
                            onHideSource = viewModel::setSourceHidden,
                        )
                    }
                }
            } else {
        Scaffold(
            // The "add repository" button stays above the floating bar; the lists run on under it.
            contentWindowInsets = if (inlineTop != null) androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0) else topLevelContentInsets(),
            topBar = {
                GlassTopBarBackground(topBarBackdrop) {
                    Column {
                        if (inlineTop != null && tab == 1) {
                            val detectedTopRepo = remember(query) { SourceConnectionFlow.detectRepoLink(query) }
                            val address = query.trim().takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
                            Row(
                                Modifier.fillMaxWidth().padding(top = inlineTop, start = Dimens.l, end = Dimens.l),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                            ) {
                                app.yomu.core.ui.components.SearchField(
                                    query, { searchState.value = it }, stringResource(R.string.workspace_name_link),
                                    Modifier.weight(1f),
                                    onSearch = {
                                        when {
                                            detectedTopRepo != null -> {
                                                searchState.value = ""
                                                openRepoForPreview(detectedTopRepo.url, detectedTopRepo.kind)
                                            }
                                            address != null -> onImport(address)
                                        }
                                    },
                                    trailing = {
                                        androidx.compose.material3.IconButton(onClick = { filterOpen = true }) {
                                            Icon(ActionIcons.Adjust, stringResource(R.string.ext_filters))
                                        }
                                    },
                                )
                                GlassButton(onClick = {
                                    if (detectedTopRepo != null) {
                                        searchState.value = ""
                                        openRepoForPreview(detectedTopRepo.url, detectedTopRepo.kind)
                                    } else {
                                        onImport(address.orEmpty())
                                    }
                                }) {
                                    Text(stringResource(R.string.workspace_import))
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.s),
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                YomuTextButton(onClick = onRepositories, modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        provider?.let { stringResource(R.string.ext_repos_tab) + " · " + providerDisplayName(it) }
                                            ?: stringResource(R.string.ext_repos_tab),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                YomuTextButton(onClick = onGuide) { Text(stringResource(R.string.sources_guide_title)) }
                            }
                        } else TopAppBar(
                            windowInsets = androidx.compose.material3.TopAppBarDefaults.windowInsets,
                            colors = glassTopBarColors(),
                            title = {
                                val hint = stringResource(R.string.ext_search_hint)
                                SearchableBarTitle(
                                    searching = searching,
                                    onOpen = { searching = true },
                                    onClose = { searching = false; searchState.value = "" },
                                    query = query,
                                    onQueryChange = { searchState.value = it },
                                    placeholder = hint,
                                    searchLabel = hint,
                                    title = {
                                        TopBarTitle(stringResource(when (tab) {
                                            0 -> R.string.ext_installed_tab
                                            1 -> R.string.ext_available_tab
                                            else -> R.string.ext_repos_tab
                                        }))
                                    },
                                ) {
                                    if (!embedded) GlassIconButton(onClick = {
                                        if (tab == 2) {
                                            addingRepo = true
                                            uiScope.launch { reposListState.scrollToItem(0) }
                                        } else onAddSource()
                                    }) {
                                        Icon(ActionIcons.Add, stringResource(if (tab == 2) R.string.ext_add_repo else R.string.connection_title))
                                    }
                                    GlassIconButton(onClick = { viewOpen = true }) {
                                        Icon(ActionIcons.Adjust, stringResource(R.string.source_view))
                                    }
                                    if (!embedded) Box {
                                        GlassIconButton(onClick = { showMenu = true }) {
                                            MoreActionIcon(expanded = showMenu, contentDescription = stringResource(CoreR.string.more))
                                        }
                                        YomuDropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                            YomuMenuItem(stringResource(R.string.ext_installed_tab), { selectedTab = 0; showMenu = false }, icon = Icons.Filled.Extension)
                                            YomuMenuItem(stringResource(R.string.ext_available_tab), { selectedTab = 1; showMenu = false }, icon = ActionIcons.Download)
                                            YomuMenuItem(stringResource(R.string.ext_repos_tab), { selectedTab = 2; showMenu = false }, icon = Icons.Filled.Public)
                                        }
                                    }
                                }
                            },
                            navigationIcon = {
                                GlassIconButton(onClick = onBack) {
                                    Icon(ActionIcons.Back, stringResource(CoreR.string.back))
                                }
                            },
                        )
                        if (refreshing || installing.isNotEmpty() || lnInstalling.isNotEmpty()) {
                            YomuProgressBar(Modifier.fillMaxWidth())
                        } else {
                            Spacer(Modifier.height(4.dp))
                        }

                    }
                }
            },
            snackbarHost = { YomuSnackbarHost(snackbar, backdrop = topBarBackdrop) },
        ) { padding ->
            val topInset = padding.calculateTopPadding()
            TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(topBarBackdrop), drawBehindTopBar = true) {
                TabCrossfade(tab) { pane ->
                    when (pane) {
                        0 -> LazyColumn(
                            state = installedState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl)),
                        ) {
                            item(key = "installed-scope-filter") {
                                val shown = when (scopeFilter) {
                                    ExtensionScopeFilter.BOOKS_AUDIO -> installedBooksAudioCount
                                    ExtensionScopeFilter.MANGA -> installed.size
                                    ExtensionScopeFilter.NOVELS -> lnFilteredInstalled.size
                                    ExtensionScopeFilter.ALL -> installed.size + lnFilteredInstalled.size
                                }
                                FlowRow(
                                    Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                ) {
                                    YomuAssistChip(
                                        onClick = { if (!refreshing) viewModel.refresh() },
                                        leadingIcon = { Icon(ActionIcons.Refresh, null, Modifier.size(18.dp)) },
                                        label = { Text(stringResource(if (refreshing) R.string.source_check_running else R.string.ext_refresh)) },
                                    )
                                    YomuAssistChip(
                                        onClick = { selectFile() },
                                        leadingIcon = { Icon(Icons.Outlined.FileOpen, null, Modifier.size(18.dp)) },
                                        label = { Text(stringResource(R.string.ext_install_file)) },
                                    )
                                }
                                SectionHeader(stringResource(R.string.ext_package_summary, shown, total, updates.size))
                                if (queue.isNotEmpty()) {
                                    YomuTextButton(onClick = { queueOpen = true }) {
                                        Text(stringResource(R.string.ext_queue) + " · " +
                                            queue.count { it.phase == UpdatePhase.DONE } + "/" + queue.size)
                                    }
                                }
                                ExtensionScopeFilterBar(
                                    selected = scopeFilter,
                                    booksAudioCount = installedBooksAudioCount,
                                    mangaCount = installed.size,
                                    novelCount = lnFilteredInstalled.size,
                                    onSelect = { scopeFilter = it },
                                )
                            }
                            val installedVisible = if (scopeFilter == ExtensionScopeFilter.BOOKS_AUDIO) {
                                installed.filter { ext -> ext.sources.any { it.content == SourceContent.BOOK || it.content == SourceContent.AUDIO } }
                            } else installed
                            val lnInstalledVisible = if (scopeFilter == ExtensionScopeFilter.BOOKS_AUDIO) {
                                lnFilteredInstalled.filter { it.manifest.sourceContent() == SourceContent.BOOK || it.manifest.sourceContent() == SourceContent.AUDIO }
                            } else lnFilteredInstalled
                            if (scopeFilter != ExtensionScopeFilter.NOVELS) {
                                installedTab(
                                    installed = installedVisible,
                                    updates = visibleUpdates,
                                    running = running,
                                    collapsed = collapsed,
                                    toggle = toggle,
                                    installing = installing,
                                    query = query,
                                    showEmptyState = scopeFilter == ExtensionScopeFilter.MANGA || (lnInstalledVisible.isEmpty() && installedVisible.isEmpty()),
                                    onUpdate = viewModel::update,
                                    onUpdateAll = { selecting = true },
                                    onTrust = { trustFor = it },
                                    onTrustAll = { trustAll = it },
                                    onUninstall = { uninstallFor = it },
                                    onOpen = { detailsFor = it.pkg },
                                    onBrowse = { selectedTab = 1 },
                                    onOpenSource = onOpenSource,
                                    infos = sourceInfos,
                                    allowAdult = nsfw,
                                    hidden = hiddenExtensions,
                                )
                            }
                            if (scopeFilter != ExtensionScopeFilter.MANGA) {
                                lnInstalledTabSection(
                                    plugins = if (ordered.descending) lnInstalledVisible.asReversed() else lnInstalledVisible,
                                    query = query,
                                    onlyNovels = scopeFilter == ExtensionScopeFilter.NOVELS,
                                    onOpenSettings = { lnSettingsFor = it },
                                    onRemovePlugin = { removePlugin = it },
                                    onManageRepos = openNovelRepos,
                                )
                            }
                        }

                        1 -> {
                            val detectedQueryRepo = remember(query) { SourceConnectionFlow.detectRepoLink(query) }
                            LaunchedEffect(detectedQueryRepo?.url) {
                                if (detectedQueryRepo != null) availableState.scrollToItem(0)
                            }
                            LazyColumn(
                            state = availableState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl)),
                        ) {
                            if (detectedQueryRepo != null) {
                                item(key = "detected-repo-link") {
                                    val kindLabel = when (detectedQueryRepo.kind) {
                                        RepoLinkKind.LNREADER -> "LNReader"
                                        RepoLinkKind.TACHIYOMI -> "APK"
                                        RepoLinkKind.CATALOG_PACK -> stringResource(R.string.ext_repo_tab_pack)
                                    }
                                    YomuCard(
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                                    ) {
                                        YomuListItem(
                                            leadingContent = { Icon(Icons.Outlined.Storage, null, tint = MaterialTheme.colorScheme.primary) },
                                            headlineContent = { Text(stringResource(R.string.ext_quick_add_repo_title, kindLabel)) },
                                            supportingContent = {
                                                Text(
                                                    detectedQueryRepo.url,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                            },
                                            trailingContent = {
                                                YomuSecondaryButton(onClick = {
                                                    searchState.value = ""
                                                    openRepoForPreview(detectedQueryRepo.url, detectedQueryRepo.kind)
                                                }) { Text(stringResource(CoreR.string.add)) }
                                            },
                                        )
                                    }
                                }
                            }
                            if (inlineTop == null) item(key = "available-scope-filter") {
                                ExtensionScopeFilterBar(
                                    selected = scopeFilter,
                                    booksAudioCount = availableBooksAudioCount,
                                    mangaCount = availableMangaCount,
                                    novelCount = lnAvailable.size,
                                    onSelect = { scopeFilter = it },
                                )
                            }
                            if (inlineTop == null) item(key = "filters") {
                                val count = listOf(provider != null, safe, compatible,
                                    scopeFilter != ExtensionScopeFilter.ALL, languages != ExtensionsViewModel.defaultLanguages()).count { it }
                                YomuTextButton(onClick = { filterOpen = true }, modifier = Modifier.padding(horizontal = Dimens.m)) {
                                    Text(stringResource(R.string.ext_filters) + " · " + count)
                                    provider?.let { Text(" · " + providerDisplayName(it), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                            }
                            if ((scopeFilter == ExtensionScopeFilter.ALL || scopeFilter == ExtensionScopeFilter.BOOKS_AUDIO) && filteredPacks.isNotEmpty()) {
                                packAvailableTabSection(
                                    entries = if (ordered.descending) filteredPacks.asReversed() else filteredPacks,
                                    installing = packInstalling,
                                    onInstall = viewModel::installPackEntry,
                                )
                            }
                            val lnAvailableVisible = if (scopeFilter == ExtensionScopeFilter.BOOKS_AUDIO) {
                                lnAvailable.filter { it.sourceContent() == SourceContent.BOOK || it.sourceContent() == SourceContent.AUDIO }
                            } else lnAvailable
                            if (scopeFilter != ExtensionScopeFilter.MANGA) {
                                lnAvailableTabSection(
                                    available = if (ordered.descending) lnAvailableVisible.asReversed() else lnAvailableVisible,
                                    installing = lnInstalling,
                                    query = query,
                                    onlyNovels = scopeFilter == ExtensionScopeFilter.NOVELS,
                                    onInstall = { confirmLnInstall = it },
                                    onManageRepos = openNovelRepos,
                                )
                            }
                            val availableVisible = if (scopeFilter == ExtensionScopeFilter.BOOKS_AUDIO) {
                                available.mapNotNull { g ->
                                    val filtered = g.items.filter { it.content == SourceContent.BOOK || it.content == SourceContent.AUDIO }
                                    if (filtered.isEmpty()) null else g.copy(items = filtered)
                                }
                            } else available
                            if (scopeFilter != ExtensionScopeFilter.NOVELS) {
                                if (stores.isEmpty() && packRepos.isEmpty()) {
                                    if (scopeFilter == ExtensionScopeFilter.MANGA || (lnAvailableVisible.isEmpty() && filteredPacks.isEmpty())) {
                                        item(key = "no-repos-empty") {
                                            EmptyState(
                                                title = stringResource(R.string.ext_no_repos),
                                                message = stringResource(R.string.ext_no_repos_hint),
                                                icon = Icons.Outlined.Storage,
                                                actionLabel = stringResource(R.string.ext_add_repo),
                                                onAction = { if (inlineTop != null) onRepositories() else selectedTab = 2 },
                                            )
                                        }
                                        val emptySuggested = RECOMMENDED_STORES.filter { rec ->
                                            val inScope = when (rec.kind) {
                                                RecommendedStoreKind.APK -> scopeFilter in listOf(ExtensionScopeFilter.ALL, ExtensionScopeFilter.MANGA)
                                                RecommendedStoreKind.LNREADER -> scopeFilter in listOf(ExtensionScopeFilter.ALL, ExtensionScopeFilter.NOVELS)
                                            }
                                            val alreadyAdded = when (rec.kind) {
                                                RecommendedStoreKind.APK -> stores.any { rec.matches(it.url) }
                                                RecommendedStoreKind.LNREADER -> lnRepos.any { rec.matches(it) }
                                            }
                                            inScope && !alreadyAdded
                                        }
                                        if (emptySuggested.isNotEmpty()) {
                                            item(key = "empty-rec-h") { SectionHeader(stringResource(R.string.ext_rec_title)) }
                                            items(emptySuggested, key = { "empty-rec-" + it.url }) { rec ->
                                                YomuListItem(
                                                    leadingContent = { Icon(Icons.Outlined.Storage, null, tint = MaterialTheme.colorScheme.primary) },
                                                    headlineContent = { Text(rec.name) },
                                                    supportingContent = { Text(stringResource(rec.description), style = MaterialTheme.typography.bodySmall) },
                                                    trailingContent = {
                                                        YomuSecondaryButton(onClick = {
                                                            openRepoForPreview(rec.url, rec.repoLinkKind())
                                                        }) { Text(stringResource(CoreR.string.add)) }
                                                    },
                                                )
                                            }
                                            item(key = "empty-rec-note") {
                                                Text(
                                                    stringResource(R.string.ext_rec_note),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                                                )
                                            }
                                        }
                                    }
                                } else if (availableVisible.isEmpty() && filteredPacks.isEmpty() && !refreshing) {
                                    item(key = "avail-empty") {
                                        EmptyState(
                                            title = stringResource(if (query.isBlank()) R.string.ext_nothing_available else R.string.ext_no_results),
                                            icon = Icons.Outlined.Language,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }
                                availableVisible.forEach { group ->
                                    val key = "h-" + group.lang
                                    if (group.lang.isNotEmpty()) item(key = key) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(langLabel(group.lang) + " · " + group.items.size, Modifier.weight(1f).padding(start = Dimens.l))
                                            GroupToggle(key, collapsed, toggle)
                                        }
                                    }
                                    if (key in collapsed) return@forEach
                                    items(if (ordered.descending) group.items.asReversed() else group.items, key = { "a-" + it.storeUrl + "|" + it.pkg }, contentType = { "package" }) { a ->
                                        AvailableRow(a, installing.containsKey(a.pkg), installing[a.pkg], multiStore = stores.size > 1, onDetails = { availableDetails = a }) {
                                        if (inlineTop != null) availableDetails = a else viewModel.install(a)
                                        }
                                    }
                                }
                            }
                        }
                        }

                        else -> {
                            val manga = stores.filter { it.name.contains(query, true) || it.url.substringBefore('?').contains(query, true) }
                                .sortedBy { it.name.lowercase() }.let { if (ordered.descending) it.asReversed() else it }
                            val novels = lnRepos.filter { it.substringBefore('?').contains(query, true) }
                                .sorted().let { if (ordered.descending) it.asReversed() else it }
                            val packs = packRepos.filter { it.name.contains(query, true) || it.url.substringBefore('?').contains(query, true) }
                                .sortedBy { it.name.lowercase() }.let { if (ordered.descending) it.asReversed() else it }
                            LazyColumn(
                                state = reposListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(96.dp)),
                            ) {
                                item(key = "add") {
                                    if (addingRepo) {
                                        RepositoryEditor(
                                            viewModel = viewModel,
                                            novelRepo = novelRepo,
                                            onNovelChange = { novelRepo = it },
                                            onClose = { addingRepo = false },
                                            packRepo = packRepo,
                                            onPackChange = { packRepo = it },
                                        )
                                    } else {
                                        GlassButton(onClick = { addingRepo = true }, accent = true,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                            Text("+ " + stringResource(R.string.ext_add_repo))
                                        }
                                    }
                                }
                                if (stores.isNotEmpty() || lnRepos.isNotEmpty() || packRepos.isNotEmpty()) item(key = "repo-filter") {
                                    ExtensionScopeFilterBar(scopeFilter, packs.size, manga.size, novels.size) { scopeFilter = it }
                                }
                                if ((scopeFilter == ExtensionScopeFilter.ALL || scopeFilter == ExtensionScopeFilter.BOOKS_AUDIO) && packs.isNotEmpty()) {
                                    if (ordered.grouped) item(key = "packs-h") { SectionHeader(stringResource(R.string.ext_repo_section_packs)) }
                                    items(packs, key = { "pack-${it.url}" }, contentType = { "pack-store" }) { pack ->
                                        YomuListItem(
                                            headlineContent = { Text(pack.name) },
                                            supportingContent = {
                                                val meta = buildList {
                                                    add("OPDS / RSS")
                                                    pack.entryCount?.let { add(pluralStringResource(R.plurals.ext_pack_entry_count, it, it)) }
                                                    pack.error?.let { add(it) }
                                                }.joinToString(" · ")
                                                Text(meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            },
                                            modifier = Modifier.sourceRowSize().clickable { browse(pack.url) },
                                            trailingContent = {
                                                GlassIconButton(onClick = { removePack = pack }) {
                                                    Icon(ActionIcons.Delete, stringResource(CoreR.string.delete))
                                                }
                                            },
                                        )
                                    }
                                }
                                if ((scopeFilter == ExtensionScopeFilter.ALL || scopeFilter == ExtensionScopeFilter.MANGA) && manga.isNotEmpty()) {
                                    if (ordered.grouped) item(key = "tachi-h") { SectionHeader(stringResource(R.string.ext_repo_section_tachi)) }
                                    items(manga, key = { "apk-" + it.url }, contentType = { "store" }) { store ->
                                        StoreRow(store, onDetails = { storeDetails = store.url to false }, onRemove = { removeStore = store })
                                    }
                                }
                                if ((scopeFilter == ExtensionScopeFilter.ALL || scopeFilter == ExtensionScopeFilter.NOVELS) && novels.isNotEmpty()) {
                                    if (ordered.grouped) item(key = "ln-h") { SectionHeader(stringResource(R.string.ext_repo_section_ln)) }
                                    items(novels, key = { "js-$it" }, contentType = { "novel-store" }) { url ->
                                        YomuListItem(
                                            headlineContent = { Text(repoDisplayName(url)) },
                                            supportingContent = {
                                                val status = lnStatus[url]
                                                RepositoryStatus("LNReader", url in pausedLn, status?.count, status?.syncedAt, status?.failed == true)
                                            },
                                            modifier = Modifier.sourceRowSize().clickable {
                                                storeDetails = url to true
                                            },
                                            trailingContent = {
                                                GlassIconButton(onClick = { removeNovel = url }) {
                                                    Icon(ActionIcons.Delete, stringResource(CoreR.string.delete))
                                                }
                                            },
                                        )
                                    }
                                }
                                item(key = "repo-warning") {
                                    YomuCard(
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                                    ) {
                                        Row(Modifier.padding(Dimens.l), horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                                            Icon(Icons.Outlined.VerifiedUser, null, tint = MaterialTheme.colorScheme.primary)
                                            Text(stringResource(R.string.ext_repo_warning), style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                                val suggested = if (addingRepo) {
                                    emptyList()
                                } else RECOMMENDED_STORES.filter { rec ->
                                    val inScope = when (rec.kind) {
                                        RecommendedStoreKind.APK -> scopeFilter in listOf(ExtensionScopeFilter.ALL, ExtensionScopeFilter.MANGA)
                                        RecommendedStoreKind.LNREADER -> scopeFilter in listOf(ExtensionScopeFilter.ALL, ExtensionScopeFilter.NOVELS)
                                    }
                                    val alreadyAdded = when (rec.kind) {
                                        RecommendedStoreKind.APK -> stores.any { rec.matches(it.url) }
                                        RecommendedStoreKind.LNREADER -> lnRepos.any { rec.matches(it) }
                                    }
                                    inScope && !alreadyAdded &&
                                        (rec.name.contains(query.trim(), true) || rec.url.contains(query.trim(), true))
                                }
                                if (suggested.isEmpty() && query.isNotBlank() && manga.isEmpty() &&
                                    novels.isEmpty() && packs.isEmpty() && !addingRepo
                                ) {
                                    item(key = "repo-no-results") {
                                        Text(
                                            stringResource(R.string.ext_no_results),
                                            modifier = Modifier.padding(Dimens.l),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (suggested.isNotEmpty()) {
                                    item(key = "rec-h") { SectionHeader(stringResource(R.string.ext_rec_title)) }
                                    items(suggested, key = { "rec-" + it.url }) { rec ->
                                        YomuListItem(
                                            leadingContent = { Icon(Icons.Outlined.Storage, null, tint = MaterialTheme.colorScheme.primary) },
                                            headlineContent = { Text(rec.name) },
                                            supportingContent = { Text(stringResource(rec.description), style = MaterialTheme.typography.bodySmall) },
                                            trailingContent = {
                                                YomuSecondaryButton(onClick = {
                                                    val isLn = rec.kind == RecommendedStoreKind.LNREADER
                                                    addingRepo = true
                                                    novelRepo = isLn
                                                    packRepo = false
                                                    uiScope.launch { reposListState.scrollToItem(0) }
                                                    viewModel.repositoryDraft.value = rec.url
                                                    if (isLn) viewModel.previewLnRepository(rec.url) else viewModel.previewStore(rec.url)
                                                }) { Text(stringResource(CoreR.string.add)) }
                                            },
                                        )
                                    }
                                    item(key = "rec-note") {
                                        Text(
                                            stringResource(R.string.ext_rec_note),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                                        )
                                    }
                                }
                                item(key = "network") {
                                    YomuTextButton(onClick = { networkOpen = true }, modifier = Modifier.padding(horizontal = Dimens.m)) {
                                        Icon(Icons.Filled.Public, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(Dimens.s))
                                        Text(stringResource(R.string.ln_network_title))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
            }
        }
    }

    removePack?.let { pack ->
        ConfirmDialog(
            title = stringResource(CoreR.string.delete),
            text = stringResource(R.string.ext_pack_remove_confirm, pack.name),
            confirmLabel = stringResource(CoreR.string.delete),
            onConfirm = {
                viewModel.removeCatalogPack(pack.url)
                removePack = null
            },
            onDismiss = { removePack = null },
            destructive = true,
        )
    }
    storeDetails?.let { (url, novel) ->
        val store = stores.firstOrNull { it.url == url && !novel }
        val paused = if (novel) url in pausedLn else store?.paused == true
        val context = LocalContext.current
        val uri = android.net.Uri.parse(url)
        val publicUrl = uri.buildUpon().encodedAuthority(uri.encodedAuthority?.substringAfterLast('@'))
            .clearQuery().fragment(null).build().toString()
        YomuSheet(onDismiss = { storeDetails = null }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Dimens.l)) {
                Text(publicUrl, style = MaterialTheme.typography.titleMedium)
                YomuTextButton(enabled = !paused, onClick = { browse(url); storeDetails = null }) { Text(stringResource(R.string.ext_available_tab)) }
                CopyActionButton(text = publicUrl, label = publicUrl)
                YomuTextButton(enabled = !paused, onClick = { viewModel.refreshRepository(url, novel); storeDetails = null }) {
                    Text(stringResource(R.string.ext_refresh))
                }
                YomuTextButton(onClick = { viewModel.setPaused(url, novel, !paused); storeDetails = null }) {
                    Text(stringResource(if (paused) R.string.source_enable else R.string.source_disable))
                }
                YomuTextButton(onClick = {
                    if (novel) removeNovel = url else removeStore = store
                    storeDetails = null
                }) { Text(stringResource(CoreR.string.delete)) }
            }
        }
    }
    availableDetails?.let { item ->
        YomuSheet(onDismiss = { availableDetails = null }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Dimens.l)) {
                val choices = remember(item) { item.languages.sortedWith(ExtensionsViewModel.languageOrder()) }
                var selected by remember(item) {
                    mutableStateOf(item.languages.intersect(languages).ifEmpty { item.languages })
                }
                SheetTitle(item.name, subtitle = item.pkg + " · " + item.versionName)
                Text(item.storeName + " · " + android.net.Uri.parse(item.storeUrl).host.orEmpty())
                stores.firstOrNull { it.url == item.storeUrl }?.signingKey?.let {
                    Text(stringResource(R.string.ext_repo_key, it.take(16)), style = MaterialTheme.typography.bodySmall)
                }
                if (choices.size > 1) {
                    Text(
                        stringResource(R.string.workspace_enable),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Dimens.m, bottom = Dimens.xs),
                    )
                    SettingsGroup {
                        choices.forEach { lang ->
                            CheckRow(langLabel(lang), lang in selected) { enabled ->
                                selected = if (enabled) selected + lang else selected - lang
                            }
                        }
                    }
                } else {
                    item.sources.forEach { Text(it.name + " · " + android.net.Uri.parse(it.baseUrl).host.orEmpty()) }
                }
                Text(stringResource(R.string.ext_repo_warning), Modifier.padding(vertical = Dimens.m),
                    style = MaterialTheme.typography.bodySmall)
                if (item.isSupported) {
                    GlassButton(
                        onClick = { viewModel.install(item, if (choices.size > 1) selected else emptySet()); availableDetails = null },
                        enabled = selected.isNotEmpty() && item.pkg !in installing,
                        modifier = Modifier.fillMaxWidth(),
                        accent = true,
                    ) {
                        Text(stringResource(R.string.ext_install))
                    }
                } else Text(stringResource(R.string.ext_unsupported))
            }
        }
    }
    if (!embedded || inlineTop != null) detailsFor?.let { pkg ->
        val ext = installed.firstOrNull { it.pkg == pkg }
        if (ext == null) {
            detailsFor = null
        } else {
            ExtensionDetailsSheet(
                ext = ext,
                update = updates.firstOrNull { it.installed.pkg == pkg },
                onDismiss = { detailsFor = null },
                onOpenSettings = { id -> detailsFor = null; onOpenSourceSettings(id) },
                onOpenSource = { id -> detailsFor = null; onOpenSource(id) },
                onUpdate = viewModel::update,
                onTrust = { trustFor = ext },
                onUntrust = { viewModel.untrust(ext) },
                onUninstall = { detailsFor = null; uninstallFor = ext },
                hidden = ext.pkg in hiddenExtensions,
                onHide = { viewModel.setExtensionHidden(ext.pkg, it) },
                infos = sourceInfos,
                showSources = nsfw || !ext.isNsfw,
                onShowContent = { viewModel.setShowNsfw(true) },
                onPinSource = viewModel::setSourcePinned,
                onEnableSource = viewModel::setSourceEnabled,
                onHideSource = viewModel::setSourceHidden,
            )
        }
    }
    trustFor?.let { u ->
        YomuDialog(
            onDismissRequest = { trustFor = null },
            icon = { PackageIcon(u.icon, u.name, size = 48.dp) },
            title = { Text(stringResource(R.string.ext_trust_title, u.name)) },
            text = { Text(stringResource(R.string.ext_trust_text, u.pkg, u.signatureHash.take(16))) },
            confirmButton = { GlassButton(accent = true, onClick = { viewModel.trust(u); trustFor = null }) { Text(stringResource(R.string.ext_trust)) } },
            dismissButton = { YomuSecondaryButton(onClick = { trustFor = null }) { Text(stringResource(CoreR.string.cancel)) } },
        )
    }
    trustAll?.let { list ->
        val names = list.take(8).joinToString("\n") { "• " + it.name } +
            if (list.size > 8) "\n" + stringResource(R.string.ext_trust_all_more, (list.size - 8).toString()) else ""
        YomuDialog(
            onDismissRequest = { trustAll = null },
            icon = { Icon(Icons.Outlined.GppMaybe, null, tint = MaterialTheme.colorScheme.tertiary) },
            title = { Text(pluralStringResource(R.plurals.ext_trust_all_title, list.size, list.size)) },
            text = { Text(stringResource(R.string.ext_trust_all_text, names)) },
            confirmButton = {
                GlassButton(accent = true, onClick = { viewModel.trustAll(list); trustAll = null }) {
                    Text(stringResource(R.string.ext_trust_all))
                }
            },
            dismissButton = { YomuSecondaryButton(onClick = { trustAll = null }) { Text(stringResource(CoreR.string.cancel)) } },
        )
    }
    uninstallFor?.let { ext ->
        ConfirmDialog(
            title = stringResource(R.string.ext_uninstall),
            text = ext.name,
            confirmLabel = stringResource(R.string.ext_uninstall),
            onConfirm = { viewModel.uninstall(ext) },
            onDismiss = { uninstallFor = null },
            destructive = true,
        )
    }
    if (networkOpen) {
        YomuSheet({ networkOpen = false }) {
            LnNetworkSettings(lnConcurrency, lnDelayMs, viewModel::setLnConcurrency, viewModel::setLnDelayMs)
        }
    }
    removePlugin?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.ln_remove_plugin),
            text = lnFilteredInstalled.firstOrNull { it.manifest.id == id }?.manifest?.name ?: id,
            confirmLabel = stringResource(CoreR.string.delete),
            onConfirm = { viewModel.removeLnPlugin(id) },
            onDismiss = { removePlugin = null },
            destructive = true,
        )
    }
    removeNovel?.let { url ->
        ConfirmDialog(
            title = stringResource(R.string.ext_remove_repo),
            text = stringResource(R.string.ext_remove_repo_text),
            confirmLabel = stringResource(CoreR.string.delete),
            onConfirm = { viewModel.removeLnRepository(url) },
            onDismiss = { removeNovel = null },
            destructive = true,
        )
    }
    removeStore?.let { s ->
        ConfirmDialog(
            title = stringResource(R.string.ext_remove_repo),
            text = s.name + "\n\n" + stringResource(R.string.ext_remove_repo_text),
            confirmLabel = stringResource(CoreR.string.delete),
            onConfirm = { viewModel.removeStore(s.url) },
            onDismiss = { removeStore = null },
            destructive = true,
        )
    }
    if (filterOpen && !pickLanguages) {
        YomuSheet(onDismiss = { filterOpen = false }) {
            FilterSheetBody(stringResource(CoreR.string.done), { filterOpen = false }) {
                SheetTitle(stringResource(R.string.ext_filters), trailing = {
                    YomuTextButton(onClick = {
                        viewModel.provider.value = null
                        viewModel.safeOnly.value = false
                        viewModel.compatibleOnly.value = false
                        scopes[1].value = ExtensionScopeFilter.ALL
                        viewModel.resetLanguages()
                    }) { Text(stringResource(R.string.filters_reset)) }
                })
                Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.l)) {
                    ExtensionScopeFilterBar(scopes[1].value, availableBooksAudioCount, availableMangaCount, lnAvailable.size, inset = 0.dp) { scopes[1].value = it }
                    LanguageChips(languages, onClick = { pickLanguages = true })
                    ViewSwitch(R.string.ext_compatible, compatible) { viewModel.compatibleOnly.value = !compatible }
                    if (nsfw) ViewSwitch(R.string.ext_show_nsfw, !safe) { viewModel.safeOnly.value = !safe }
                    if (stores.isNotEmpty() || lnRepos.isNotEmpty() || packRepos.isNotEmpty()) {
                        Text(stringResource(R.string.ext_repos_tab), style = MaterialTheme.typography.titleSmall)
                    }
                    (stores.map { it.url } + lnRepos + packRepos.map { it.url }).distinct().forEach { url ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = Dimens.touch).clickable(role = Role.Checkbox) {
                                viewModel.provider.value = if (provider == url) null else url
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            YomuCheckbox(checked = provider == url, onCheckedChange = null)
                            val address = android.net.Uri.parse(url)
                            Text(address.host.orEmpty() + address.path.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    if (pickLanguages) {
        LanguagesDialog(
            all = (allLanguages + languages).distinct().sortedWith(ExtensionsViewModel.languageOrder()).sortedBy { it !in languages },
            selected = languages,
            onToggle = viewModel::toggleLanguage,
            onReset = viewModel::resetLanguages,
            onDismiss = { pickLanguages = false },
        )
    }
    confirmLnInstall?.let { pending ->
        LnPluginInstallConfirmDialog(
            manifest = pending,
            onConfirm = {
                confirmLnInstall = null
                viewModel.installLnPlugin(pending)
            },
            onDismiss = { confirmLnInstall = null },
        )
    }
    lnSettingsFor?.let { plugin ->
        LnPluginSettingsDialog(
            plugin = plugin,
            initial = viewModel.lnPluginSettings(plugin.manifest.id),
            onSave = { updated ->
                viewModel.saveLnPluginSettings(plugin.manifest.id, plugin.manifest.name, updated)
                lnSettingsFor = null
            },
            onDismiss = { lnSettingsFor = null },
        )
    }
}

@Composable
internal fun ExtensionUpdateDialog(
    batches: ExtensionUpdates,
    visibleUpdates: List<ExtensionUpdate>,
    showQueue: Boolean = false,
    onDismiss: () -> Unit,
) {
    val queue by batches.queue.state.collectAsStateWithLifecycle()
    val updates by batches.updates.collectAsStateWithLifecycle()
    val installing by batches.installing.collectAsStateWithLifecycle()
    val running = queue.any { it.phase == UpdatePhase.INSTALLING }
    var queueOpen by rememberSaveable { mutableStateOf(showQueue || running) }
    if (!queueOpen) {
        var selected by rememberSaveable { mutableStateOf(visibleUpdates.map { it.installed.pkg }) }
        val targets = visibleUpdates.filter { it.installed.pkg in selected }
        YomuDialog(
            onDismissRequest = { onDismiss() },
            title = { Text(stringResource(R.string.ext_updates_header)) },
            text = {
                LazyColumn {
                    items(visibleUpdates, key = { it.installed.pkg }) { update ->
                        val pkg = update.installed.pkg
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = Dimens.touch).clickable(role = Role.Checkbox) {
                                selected = if (pkg in selected) selected - pkg else selected + pkg
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            YomuCheckbox(checked = pkg in selected, onCheckedChange = null)
                            Text(update.installed.name + " · " + update.available.versionName)
                        }
                    }
                }
            },
            confirmButton = {
                YomuTextButton(enabled = targets.isNotEmpty() && !running, onClick = {
                    queueOpen = true
                    batches.start(targets)
                }) { Text(stringResource(R.string.ext_update) + " · " + targets.size) }
            },
            dismissButton = { YomuTextButton(onClick = { onDismiss() }) { Text(stringResource(CoreR.string.cancel)) } },
        )
    } else {
        val failed = queue.filter { it.phase == UpdatePhase.FAILED }.map { it.pkg }
        val retry = updates.filter { it.installed.pkg in failed && it.installed.status != ExtensionStatus.UNTRUSTED }
        YomuDialog(
            onDismissRequest = { onDismiss() },
            title = { Text(stringResource(R.string.ext_queue)) },
            text = {
                LazyColumn {
                    items(queue, key = { it.pkg }) { entry ->
                        YomuListItem(
                            headlineContent = { Text(entry.name) },
                            supportingContent = {
                                Text(stringResource(when (entry.phase) {
                                    UpdatePhase.WAITING -> R.string.ext_waiting
                                    UpdatePhase.INSTALLING -> R.string.ext_updating
                                    UpdatePhase.DONE -> CoreR.string.done
                                    UpdatePhase.FAILED -> R.string.ext_failed
                                }))
                            },
                            trailingContent = {
                                when (entry.phase) {
                                    UpdatePhase.WAITING -> YomuTextButton(onClick = { batches.queue.cancel(entry.pkg) }) {
                                        Text(stringResource(CoreR.string.cancel))
                                    }
                                    UpdatePhase.INSTALLING -> InstallProgress(installing[entry.pkg])
                                    else -> Unit
                                }
                            },
                        )
                    }
                }
            },
            confirmButton = { YomuTextButton(onClick = { onDismiss() }) { Text(stringResource(CoreR.string.done)) } },
            dismissButton = {
                if (!running && retry.isNotEmpty()) YomuTextButton(onClick = { batches.start(retry) }) {
                    Text(stringResource(CoreR.string.retry) + " · " + retry.size)
                }
            },
        )
    }
}

@Composable
private fun ExtensionScopeFilterBar(
    selected: ExtensionScopeFilter,
    booksAudioCount: Int,
    mangaCount: Int,
    novelCount: Int,
    inset: androidx.compose.ui.unit.Dp = Dimens.l,
    onSelect: (ExtensionScopeFilter) -> Unit,
) {
    YomuSegmentedTabs(
        tabs = listOf(
            YomuSegmentedTab(ExtensionScopeFilter.ALL.name, stringResource(R.string.ext_scope_all), count = mangaCount + novelCount + booksAudioCount),
            YomuSegmentedTab(ExtensionScopeFilter.BOOKS_AUDIO.name, stringResource(R.string.ext_scope_books_audio), count = booksAudioCount),
            YomuSegmentedTab(ExtensionScopeFilter.MANGA.name, stringResource(R.string.ext_scope_manga), count = mangaCount),
            YomuSegmentedTab(ExtensionScopeFilter.NOVELS.name, stringResource(R.string.ext_scope_novels), count = novelCount),
        ),
        selectedKey = selected.name,
        onSelect = { onSelect(ExtensionScopeFilter.valueOf(it)) },
        contentPadding = PaddingValues(horizontal = inset, vertical = Dimens.xs),
    )
}

private fun LazyListScope.packAvailableTabSection(
    entries: List<AvailablePackEntry>,
    installing: Set<String>,
    onInstall: (AvailablePackEntry) -> Unit,
) {
    item(key = "pack-available-h") {
        SectionHeader(stringResource(R.string.ext_pack_available_header))
    }
    items(entries, key = { "pack-entry-${it.repoUrl}|${it.entry.url}" }, contentType = { "pack-entry" }) { item ->
        val busy = item.entry.url in installing
        val protocolLabel = if (item.entry.protocol == CatalogPackProtocol.RSS) "RSS" else "OPDS"
        val authSuffix = if (item.entry.requiresAuth) " · " + stringResource(R.string.ext_pack_requires_auth) else ""
        val subtitle = buildList {
            add("$protocolLabel · ${item.entry.lang}$authSuffix")
            item.entry.description?.let { add(it) }
        }.joinToString(" — ")
        YomuListItem(
            headlineContent = { Text(item.entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(subtitle, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            trailingContent = {
                if (busy) {
                    ExpressiveLoadingIndicator(Modifier.size(24.dp))
                } else {
                    GlassIconButton(onClick = { onInstall(item) }) {
                        Icon(ActionIcons.Download, stringResource(CoreR.string.add))
                    }
                }
            },
        )
    }
}

private fun LazyListScope.lnInstalledTabSection(
    plugins: List<LnPlugin>,
    query: String,
    onlyNovels: Boolean,
    onOpenSettings: (LnPlugin) -> Unit,
    onRemovePlugin: (String) -> Unit,
    onManageRepos: () -> Unit,
) {
    if (plugins.isNotEmpty()) {
        item(key = "ln-installed-h") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.s, top = Dimens.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.ext_ln_installed_header) + " · " + plugins.size,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                YomuTextButton(onClick = onManageRepos) {
                    Text(stringResource(R.string.ext_ln_manage_repos))
                }
            }
        }
        items(plugins, key = { "ln-inst-${it.manifest.id}" }, contentType = { "plugin" }) { plugin ->
            val view = LocalSourceView.current
            YomuCard(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xxs),
            ) {
                YomuListItem(
                                        leadingContent = if (view.logo) {{ PackageIcon(null, plugin.manifest.name) }} else null,
                    modifier = Modifier.sourceRowSize(),
                    headlineContent = {
                        Text(
                            text = if (view.version) "${plugin.manifest.name} ${plugin.manifest.version}".trim() else plugin.manifest.name,
                            maxLines = if (view.expanded) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = {
                        val meta = listOfNotNull(
                            plugin.manifest.language.takeIf { view.language && it.isNotBlank() }?.let { if (view.expanded) langLabel(it) else it.uppercase() },
                            plugin.manifest.site.takeIf { view.expanded && it.isNotBlank() },
                            repoDisplayName(plugin.manifest.repoUrl).takeIf { view.repository },
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GlassIconButton(onClick = { onOpenSettings(plugin) }) {
                                Icon(Icons.Outlined.Settings, stringResource(R.string.ln_plugin_settings))
                            }
                            GlassIconButton(onClick = { onRemovePlugin(plugin.manifest.id) }) {
                                Icon(ActionIcons.Delete, stringResource(R.string.ln_remove_plugin))
                            }
                        }
                    },
                )
            }
        }
    } else if (onlyNovels) {
        item(key = "ln-discover-card") {
            LnDiscoverCard(
                hintRes = if (onlyNovels && query.isNotBlank()) R.string.ext_no_results else R.string.ext_ln_discover_hint,
                onManageRepos = onManageRepos,
            )
        }
    }
}

private fun LazyListScope.lnAvailableTabSection(
    available: List<LnPluginManifest>,
    installing: Map<String, Float?>,
    query: String,
    onlyNovels: Boolean,
    onInstall: (LnPluginManifest) -> Unit,
    onManageRepos: () -> Unit,
) {
    if (available.isNotEmpty()) {
        item(key = "ln-avail-h") {
            SectionHeader(stringResource(R.string.ext_ln_installed_header) + " · " + available.size)
        }
        items(available, key = { "ln-avail-${it.repoUrl}|${it.id}" }, contentType = { "plugin" }) { manifest ->
            val view = LocalSourceView.current
            val isInstalling = manifest.id in installing
            YomuCard(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xxs),
            ) {
                YomuListItem(
                                        leadingContent = if (view.logo) {{
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                            if (manifest.iconUrl.isNotBlank()) {
                                AsyncImage(manifest.iconUrl, null, Modifier.fillMaxSize())
                            } else {
                                PackageIcon(null, manifest.name)
                            }
                        }
                    }} else null,
                    modifier = Modifier.sourceRowSize(),
                    headlineContent = {
                        Text(if (view.version) "${manifest.name} ${manifest.version}".trim() else manifest.name, maxLines = if (view.expanded) 2 else 1, overflow = TextOverflow.Ellipsis)
                    },
                    supportingContent = {
                        val meta = listOfNotNull(
                            manifest.language.takeIf { view.language && it.isNotBlank() }?.let { if (view.expanded) langLabel(it) else it.uppercase() },
                            manifest.site.takeIf { view.expanded && it.isNotBlank() },
                            repoDisplayName(manifest.repoUrl).takeIf { view.repository },
                        ).joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    trailingContent = {
                        if (isInstalling) {
                            Box(Modifier.size(Dimens.touch), contentAlignment = Alignment.Center) {
                                ExpressiveLoadingIndicator(Modifier.size(20.dp))
                            }
                        } else {
                            YomuSecondaryButton(onClick = { onInstall(manifest) }) {
                                Text(stringResource(R.string.ln_install))
                            }
                        }
                    },
                )
            }
        }
    } else if (onlyNovels) {
        if (onlyNovels && query.isNotBlank()) {
            item(key = "ln-avail-no-results") {
                EmptyState(
                    title = stringResource(R.string.ext_no_results),
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            item(key = "ln-avail-discover") {
                LnDiscoverCard(
                    hintRes = R.string.ext_ln_available_hint,
                    onManageRepos = onManageRepos,
                )
            }
        }
    }
}

@Composable
private fun LnDiscoverCard(
    hintRes: Int,
    onManageRepos: () -> Unit,
) {
    YomuCard(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
    ) {
        Column(Modifier.fillMaxWidth().padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                Icon(Icons.AutoMirrored.Outlined.MenuBook, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xxs)) {
                    Text(stringResource(R.string.ext_ln_discover_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(hintRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            YomuSecondaryButton(onClick = onManageRepos, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.ext_ln_manage_repos))
            }
        }
    }
}

private fun LazyListScope.installedTab(
    installed: List<InstalledExtension>,
    updates: List<ExtensionUpdate>,
    installing: Map<String, Float?>,
    query: String,
    showEmptyState: Boolean = true,
    onUpdate: (ExtensionUpdate) -> Unit,
    onUpdateAll: () -> Unit,
    running: Boolean,
    collapsed: List<String>,
    toggle: (String) -> Unit,
    onTrust: (InstalledExtension) -> Unit,
    onTrustAll: (List<InstalledExtension>) -> Unit,
    onUninstall: (InstalledExtension) -> Unit,
    onOpen: (InstalledExtension) -> Unit,
    onBrowse: () -> Unit,
    infos: Map<Long, SourceInfo>,
    allowAdult: Boolean,
    onOpenSource: (Long) -> Unit,
    hidden: Set<String> = emptySet(),
) {
    val updatePkgs = updates.map { it.installed.pkg }.toSet()
    if (installed.isEmpty()) {
        if (showEmptyState) {
            item(key = "installed-empty") {
                EmptyState(
                    title = stringResource(if (query.isBlank()) R.string.ext_none_installed else R.string.ext_no_results),
                    message = if (query.isBlank()) stringResource(R.string.ext_none_installed_hint) else null,
                    icon = Icons.Filled.Extension,
                    actionLabel = if (query.isBlank()) stringResource(R.string.ext_available_tab) else null,
                    onAction = onBrowse,
                )
            }
        }
        return
    }
    val untrusted = installed.filter { it.status == ExtensionStatus.UNTRUSTED }
    if (untrusted.isNotEmpty()) {
        item(key = "untrusted-h") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ext_attention), Modifier.weight(1f).padding(start = Dimens.l))
                GroupToggle("attention", collapsed, toggle)
            }
        }
        if ("attention" !in collapsed) item(key = "trust-warning") { UntrustedHeader(untrusted.size, onTrustAll = { onTrustAll(untrusted) }) }
        if ("attention" !in collapsed) items(untrusted, key = { "i-" + it.pkg }, contentType = { "installed" }) { u ->
            InstalledRow(u, onClick = { onOpen(u) }) {
                YomuSecondaryButton(onClick = { onTrust(u) }, contentPadding = PaddingValues(horizontal = Dimens.m)) {
                    Text(stringResource(R.string.ext_trust))
                }
                GlassIconButton(onClick = { onUninstall(u) }) { Icon(ActionIcons.Delete, stringResource(R.string.ext_uninstall)) }
            }
        }
        item(key = "untrusted-d") { HorizontalDivider(Modifier.padding(vertical = Dimens.s)) }
    }
    if (updates.isNotEmpty()) {
        item(key = "updates-h") {
            Row(
                Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.s, top = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.ext_updates_header) + " · " + updates.size,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                YomuTextButton(onClick = onUpdateAll, enabled = !running) { Text(stringResource(R.string.ext_update_all) + " · " + updates.size) }
                GroupToggle("updates", collapsed, toggle)
            }
        }
        if ("updates" !in collapsed) items(updates, key = { "i-" + it.installed.pkg }, contentType = { "installed" }) { u ->
            InstalledRow(u.installed, next = u.available.versionName, onClick = { onOpen(u.installed) }) {
                if (installing.containsKey(u.installed.pkg)) {
                    InstallProgress(installing[u.installed.pkg])
                } else {
                    YomuSecondaryButton(enabled = !running, onClick = { onUpdate(u) }) { Text(stringResource(R.string.ext_update)) }
                }
            }
        }
        item(key = "updates-d") { HorizontalDivider(Modifier.padding(vertical = Dimens.s)) }
    }
    val rest = installed.filter { it.status != ExtensionStatus.UNTRUSTED && it.pkg !in updatePkgs }
    if (rest.isNotEmpty()) item(key = "rest-h") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ext_lang_other) + " · " + rest.size, Modifier.weight(1f).padding(start = Dimens.l))
            GroupToggle("rest", collapsed, toggle)
        }
    }
    if ("rest" !in collapsed) items(rest, key = { "i-" + it.pkg }, contentType = { "installed" }) { ext ->
        InstalledRow(ext, onClick = { onOpen(ext) }, hidden = ext.pkg in hidden) {
            val single = ext.sources.singleOrNull()
            if (single != null && ext.status == ExtensionStatus.LOADED &&
                infos[single.id]?.extensionPkg == ext.pkg && (allowAdult || !ext.isNsfw)
            ) {
                YomuSecondaryButton(onClick = { onOpenSource(single.id) }) {
                    Text(stringResource(R.string.ext_open_source))
                }
            } else {
                GlassIconButton(onClick = { onOpen(ext) }) {
                    Icon(ActionIcons.ChevronRight, stringResource(R.string.ext_source_settings))
                }
            }
        }
    }
}

@Composable
private fun GroupToggle(key: String, collapsed: List<String>, toggle: (String) -> Unit) {
    YomuTextButton(onClick = { toggle(key) }) {
        Text(stringResource(if (key in collapsed) R.string.ext_expand else R.string.ext_collapse))
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.l, top = Dimens.l, bottom = Dimens.xs),
    )
}

@Composable
private fun LanguageChips(selected: Set<String>, onClick: () -> Unit) {
    val labels = selected.sortedWith(ExtensionsViewModel.languageOrder()).map { langLabel(it) }
    YomuCard(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
    ) {
        Row(Modifier.padding(horizontal = Dimens.l, vertical = Dimens.m), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Translate, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(Dimens.m))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ext_languages), style = MaterialTheme.typography.labelLarge)
                Text(labels.joinToString(", "), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ExtIcon(ext: InstalledExtension, size: androidx.compose.ui.unit.Dp = 40.dp) = PackageIcon(ext.icon, ext.name, size = size)

@Composable
private fun WarningBadge(w: ContentWarning) {
    when (w) {
        ContentWarning.NSFW -> Badge(containerColor = MaterialTheme.colorScheme.error) { Text(stringResource(R.string.ext_nsfw)) }
        ContentWarning.MIXED -> Badge(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ) {
            Text(stringResource(R.string.ext_mixed))
        }
        ContentWarning.SAFE -> Unit
    }
}

@Composable
private fun installedSummary(ext: InstalledExtension, next: String?): String {
    val view = LocalSourceView.current
    val langs = ext.sources.map { it.lang }.distinct()
    return listOfNotNull(
        ext.versionName.takeIf { view.version && it.isNotBlank() }?.let { if (next != null && view.expanded) "$it → $next" else it },
        when {
            !view.language -> null
            langs.size == 1 -> if (view.expanded) langLabel(langs.first()) else langs.first().uppercase()
            langs.size > 1 -> stringResource(R.string.ext_lang_multi) + " (" + langs.size + ")"
            else -> null
        },
        when {
            !view.expanded -> null
            ext.isBundled -> stringResource(R.string.ext_bundled)
            !ext.isPrivate -> stringResource(R.string.ext_system)
            else -> null
        },
        ext.storeName.takeIf { view.repository && view.expanded },
    ).joinToString(" · ")
}

@Composable
private fun Modifier.sourceRowSize(): Modifier =
    this.yomuAnimateContentSize(160)
        .heightIn(min = if (LocalSourceView.current.expanded) 88.dp else 56.dp)

@Composable
private fun InstalledRow(ext: InstalledExtension, onClick: () -> Unit, hidden: Boolean = false, next: String? = null, trailing: @Composable () -> Unit) {
    val stackActions = LocalDensity.current.fontScale >= 1.3f
    YomuListItem(
        modifier = Modifier.clickable(onClick = onClick).sourceRowSize().alpha(if (hidden) 0.6f else 1f),
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(ext.name, maxLines = if (stackActions || LocalSourceView.current.expanded) 2 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                WarningBadge(ext.contentWarning)
            }
        },
        supportingContent = {
            when (ext.status) {
                ExtensionStatus.BROKEN -> Text(
                    brokenText(ext, short = true),
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                ExtensionStatus.UNTRUSTED -> Text(
                    listOfNotNull(ext.versionName.ifBlank { null }, stringResource(R.string.ext_untrusted_short, ext.signatureHash.take(8).uppercase()))
                        .joinToString(" · "),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                ExtensionStatus.LOADED -> Text(
                    listOfNotNull(installedSummary(ext, next), if (hidden) stringResource(R.string.ext_hidden) else null).joinToString(" · "),
                    maxLines = if (stackActions) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (stackActions) Row(Modifier.padding(top = Dimens.xs)) { trailing() }
        },
        leadingContent = if (LocalSourceView.current.logo) {{ ExtIcon(ext) }} else null,
        trailingContent = if (stackActions) null else trailing,
    )
}

/** Why an extension cannot be loaded; [short] is the one-line version for lists (details are in the sheet). */
@Composable
private fun brokenText(ext: InstalledExtension, short: Boolean = false): String = when (ext.brokenReason) {
    BrokenReason.UNSUPPORTED_LIB -> stringResource(R.string.ext_broken_lib, ext.libVersion?.toString() ?: ext.error ?: "?")
    BrokenReason.NEWER_API -> stringResource(R.string.ext_broken_api)
    BrokenReason.UNSIGNED -> stringResource(R.string.ext_broken_unsigned)
    BrokenReason.MALFORMED -> stringResource(R.string.ext_broken_malformed)
    BrokenReason.NO_CATALOG -> stringResource(R.string.ext_broken_no_catalog)
    BrokenReason.FAILED -> stringResource(if (short) R.string.ext_broken_failed_short else R.string.ext_broken_failed_explain)
    null -> stringResource(R.string.ext_broken_hint)
}

@Composable
private fun InstallProgress(progress: Float?) {
    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        if (progress != null && progress > 0f) {
            YomuCircularProgress(progress = progress, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
        } else {
            ExpressiveLoadingIndicator(Modifier.size(28.dp))
        }
    }
}

/** Calm (not alarming) explanation above the extensions that wait for the user's trust. */
@Composable
private fun UntrustedHeader(count: Int, onTrustAll: () -> Unit) {
    YomuCard(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
    ) {
        Column(Modifier.padding(start = Dimens.l, end = Dimens.l, top = Dimens.l, bottom = if (count > 1) Dimens.s else Dimens.l)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                Icon(Icons.Outlined.GppMaybe, null)
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    Text(pluralStringResource(R.plurals.ext_untrusted_title, count, count), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.ext_untrusted_section_hint), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (count > 1) {
                YomuTextButton(onClick = onTrustAll, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.ext_trust_all)) }
            }
        }
    }
}

@Composable
private fun AvailableRow(a: AvailableExtension, busy: Boolean, progress: Float?, multiStore: Boolean, onDetails: () -> Unit, onInstall: () -> Unit) {
    val view = LocalSourceView.current
    YomuListItem(
        modifier = Modifier.clickable(onClick = onDetails).sourceRowSize(),
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(a.name, maxLines = if (view.expanded) 2 else 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                WarningBadge(a.contentWarning)
            }
        },
        supportingContent = {
            val langs = a.languages
            Text(
                listOfNotNull(
                    a.versionName.takeIf { view.version && it.isNotBlank() },
                    if (!view.language) null else if (langs.size > 1) stringResource(R.string.ext_lang_multi) + " (" + langs.size + ")" else a.lang.uppercase(),
                    if (view.repository && (multiStore || view.expanded)) a.storeName else null,
                ).joinToString(" · "),
                maxLines = if (view.expanded) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = if (view.logo) {{
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                if (a.iconUrl != null) AsyncImage(a.iconUrl, null, Modifier.fillMaxSize())
                else Icon(Icons.Filled.Extension, null, tint = MaterialTheme.colorScheme.primary)
            }
        }} else null,
        trailingContent = {
            MotionContent(busy, label = "install-extension") { installing ->
                when {
                    installing -> InstallProgress(progress)
                    !a.isSupported -> Text(
                        stringResource(R.string.ext_unsupported),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> YomuSecondaryButton(onClick = { if (!busy) onInstall() }) { Text(stringResource(R.string.ext_install)) }
                }
            }
        },
    )
}

@Composable
private fun RepositoryStatus(type: String, paused: Boolean, count: Int?, sync: Long?, failed: Boolean) {
    val expanded = LocalSourceView.current.expanded
    val summary = listOfNotNull(
        type,
        when {
            paused -> stringResource(R.string.source_disabled)
            failed -> stringResource(R.string.ext_failed)
            sync != null -> stringResource(CoreR.string.done)
            else -> null
        },
        if (expanded && count != null) stringResource(R.string.ext_repo_count, count.toString()) else null,
        if (expanded && sync != null) java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.SHORT, java.text.DateFormat.SHORT,
        ).format(java.util.Date(sync)) else null,
    )
    Text(summary.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun StoreRow(s: StoreState, onDetails: () -> Unit, onRemove: () -> Unit) {
    val uri = LocalUriHandler.current
    YomuListItem(
        modifier = Modifier.clickable(onClick = onDetails).sourceRowSize(),
        headlineContent = { Text(s.name.ifBlank { android.net.Uri.parse(s.url).host.orEmpty() }) },
        supportingContent = {
            Column {
                RepositoryStatus("APK · " + android.net.Uri.parse(s.url).host.orEmpty(), s.paused, s.extensionCount, s.lastSync, s.error != null)
                val info = listOfNotNull(
                    s.signingKey?.let { stringResource(R.string.ext_repo_key, it.take(12)) },
                ).joinToString(" · ")
                if (LocalSourceView.current.expanded && info.isNotEmpty()) Text(info, style = MaterialTheme.typography.bodySmall)
                s.error?.let { err ->
                    Text(
                        if (err == "KEY_CHANGED") stringResource(R.string.ext_store_key_changed) else stringResource(R.string.ext_repo_error, err),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                s.website?.takeIf { it.startsWith("http") }?.let { site ->
                    YomuTextButton(onClick = { runCatching { uri.openUri(site) } }, contentPadding = PaddingValues(0.dp)) {
                        Text(stringResource(R.string.ext_repo_website))
                    }
                }
            }
        },
        leadingContent = {
            Icon(
                if (s.error != null) Icons.Outlined.ErrorOutline else Icons.Outlined.Storage,
                null,
                tint = if (s.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        },
        trailingContent = { GlassIconButton(onClick = onRemove) { Icon(ActionIcons.Delete, stringResource(CoreR.string.delete)) } },
    )
}

@Composable
internal fun RepositoryEditor(
    viewModel: ExtensionsViewModel,
    novelRepo: Boolean,
    onNovelChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    sharedAddress: String? = null,
    packRepo: Boolean = false,
    onPackChange: (Boolean) -> Unit = {},
) {
    val draft by viewModel.repositoryDraft.collectAsStateWithLifecycle()
    val lnRepoPreview by viewModel.lnRepoPreview.collectAsStateWithLifecycle()
    val packPreview by viewModel.packPreview.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val lnRepos by viewModel.lnRepos.collectAsStateWithLifecycle()
    val packRepos by viewModel.packRepos.collectAsStateWithLifecycle()
    val savedPackUrls = remember(packRepos) { packRepos.mapTo(HashSet()) { it.url } }
    AddStoreCard(
        text = sharedAddress ?: draft,
        sharedField = sharedAddress != null,
        onEdit = {
            viewModel.repositoryDraft.value = it
            viewModel.dismissPreview()
            viewModel.dismissLnPreview()
            viewModel.dismissPackPreview()
        },
        preview = preview,
        novel = novelRepo,
        pack = packRepo,
        lnPreview = lnRepoPreview,
        packPreview = packPreview,
        saved = lnRepos,
        savedPacks = savedPackUrls,
        onMode = { isNovel, isPack ->
            onNovelChange(isNovel)
            onPackChange(isPack)
            viewModel.dismissPreview()
            viewModel.dismissLnPreview()
            viewModel.dismissPackPreview()
        },
        onCheck = { address, isNovel, isPack ->
            when {
                isPack -> viewModel.previewCatalogPack(address)
                isNovel -> viewModel.previewLnRepository(address)
                else -> viewModel.previewStore(address)
            }
        },
        onConfirm = { url ->
            when {
                packRepo -> viewModel.saveCatalogPack(url)
                novelRepo -> viewModel.saveLnRepository(url)
                else -> viewModel.confirmStore()
            }
        },
        onDismiss = {
            viewModel.dismissPreview()
            viewModel.dismissLnPreview()
            viewModel.dismissPackPreview()
            viewModel.repositoryDraft.value = ""
            onClose()
        },
    )
}

/**
 * Adding a repository, right in the tab: paste the address, the check shows the name, the size and the signing key,
 * and one button goes from "Check" to "Add". The old modal dialog is gone: the field sits where the eyes already are.
 */
@Composable
private fun AddStoreCard(
    sharedField: Boolean,
    text: String,
    onEdit: (String) -> Unit,
    preview: StorePreview?,
    onCheck: (String, Boolean, Boolean) -> Unit,
    novel: Boolean,
    pack: Boolean,
    lnPreview: LnRepoPreview?,
    packPreview: CatalogPackPreview?,
    saved: Set<String>,
    savedPacks: Set<String>,
    onMode: (Boolean, Boolean) -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val ready = (preview as? StorePreview.Ready)?.takeIf { !novel && !pack && it.input == text.trim() }
    val ln = lnPreview?.takeIf { novel && !pack && it.url == text.trim() }
    val packState = packPreview?.takeIf { pack && it.url == text.trim() }
    val alreadySaved = (ln is LnRepoPreview.Ready && ln.url in saved) ||
        (packState is CatalogPackPreview.Ready && packState.pack.url in savedPacks)
    val accepted = ready != null ||
        (ln is LnRepoPreview.Ready && ln.plugins.isNotEmpty() && text.trim() !in saved) ||
        (packState is CatalogPackPreview.Ready && packState.pack.entries.isNotEmpty() && packState.pack.url !in savedPacks)
    val canCheck = text.trim().length >= 4 &&
        preview !is StorePreview.Loading &&
        ln !is LnRepoPreview.Loading && ln !is LnRepoPreview.Ready &&
        packState !is CatalogPackPreview.Loading && packState !is CatalogPackPreview.Ready
    val submit = {
        when {
            accepted -> onConfirm(text.trim())
            canCheck -> onCheck(text, novel, pack)
        }
    }
    if (sharedField && text.isBlank()) return
    val content: @Composable () -> Unit = {
        Column(
            Modifier.padding(if (sharedField) 0.dp else Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            YomuSegmentedTabs(
                tabs = listOf(
                    YomuSegmentedTab("apk", "APK"),
                    YomuSegmentedTab("novel", "LNReader"),
                    YomuSegmentedTab("pack", stringResource(R.string.ext_repo_tab_pack)),
                ),
                selectedKey = when {
                    pack -> "pack"
                    novel -> "novel"
                    else -> "apk"
                },
                onSelect = { key ->
                    val nextNovel = key == "novel"
                    val nextPack = key == "pack"
                    if (nextNovel != novel || nextPack != pack) onMode(nextNovel, nextPack)
                },
                contentPadding = PaddingValues(0.dp),
            )
            if (!sharedField) GlassTextField(
                value = text,
                onValueChange = { next ->
                    val link = SourceConnectionFlow.detectRepoLink(next)
                    val trimmedNext = next.trim()
                    if (link != null && trimmedNext != text.trim()) {
                        val nextNovel = link.kind == RepoLinkKind.LNREADER
                        val nextPack = link.kind == RepoLinkKind.CATALOG_PACK
                        val modeChanged = nextNovel != novel || nextPack != pack
                        if (modeChanged) onMode(nextNovel, nextPack)
                        val isPaste = next.length - text.length > 1
                        onEdit(if (isPaste) link.url else next)
                        if (isPaste || modeChanged) {
                            onCheck(link.url, nextNovel, nextPack)
                        }
                    } else {
                        onEdit(next)
                    }
                },
                label = { Text(stringResource(R.string.ext_repo_url)) },
                placeholder = {
                    Text(
                        stringResource(
                            when {
                                pack -> R.string.ext_repo_url_hint_pack
                                novel -> R.string.ext_repo_url_hint_ln
                                else -> R.string.ext_repo_url_hint
                            },
                        ),
                    )
                },
                supportingText = {
                    Text(
                        stringResource(
                            when {
                                pack -> R.string.ext_repo_url_help_pack
                                novel -> R.string.ext_repo_url_help_ln
                                else -> R.string.ext_repo_url_help
                            },
                        ),
                    )
                },
                isError = (preview is StorePreview.Failed && preview.input == text.trim()) ||
                    packState is CatalogPackPreview.Failed,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                trailingIcon = {
                    if (text.isEmpty()) {
                        InlineFieldIconButton(
                            onClick = {
                                clipboardText(context)?.trim()?.takeIf { it.isNotEmpty() }?.let { pasted ->
                                    val link = SourceConnectionFlow.detectRepoLink(pasted)
                                    val nextNovel = link?.let { it.kind == RepoLinkKind.LNREADER } ?: novel
                                    val nextPack = link?.let { it.kind == RepoLinkKind.CATALOG_PACK } ?: pack
                                    if (link != null) onMode(nextNovel, nextPack)
                                    val address = link?.url ?: pasted
                                    onEdit(address)
                                    onCheck(address, nextNovel, nextPack)
                                }
                            },
                            contentDescription = stringResource(R.string.ext_repo_paste),
                            icon = Icons.Filled.ContentPaste,
                        )
                    } else {
                        InlineFieldIconButton(
                            onClick = { onEdit("") },
                            contentDescription = stringResource(CoreR.string.clear),
                            icon = ActionIcons.Close,
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            when {
                packState is CatalogPackPreview.Ready -> Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(Modifier.fillMaxWidth().padding(Dimens.m), horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                        Icon(Icons.Outlined.VerifiedUser, null)
                        Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                            Text(
                                "${packState.pack.name} · " + pluralStringResource(
                                    R.plurals.ext_pack_entry_count,
                                    packState.pack.entries.size,
                                    packState.pack.entries.size,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            if (packState.pack.url in savedPacks) {
                                Text(
                                    stringResource(R.string.ext_repo_already_added),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
                packState is CatalogPackPreview.Failed -> Text(packState.message, color = MaterialTheme.colorScheme.error)
                ln is LnRepoPreview.Ready -> Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(Modifier.fillMaxWidth().padding(Dimens.m), horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                        Icon(Icons.Outlined.VerifiedUser, null)
                        Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                            Text(
                                repoDisplayName(ln.url) + " · " + pluralStringResource(R.plurals.ln_repo_count, ln.plugins.size, ln.plugins.size),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            if (ln.url in saved) {
                                Text(
                                    stringResource(R.string.ext_repo_already_added),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            } else {
                                Text(
                                    stringResource(R.string.ln_section_security),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
                ln is LnRepoPreview.Failed -> Text(ln.message, color = MaterialTheme.colorScheme.error)
                packState is CatalogPackPreview.Loading || ln is LnRepoPreview.Loading || (preview is StorePreview.Loading && preview.input == text.trim()) -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    ExpressiveLoadingIndicator(Modifier.size(20.dp))
                    Text(stringResource(R.string.ext_repo_checking), style = MaterialTheme.typography.bodyMedium)
                }
                ready != null -> Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(Modifier.fillMaxWidth().padding(Dimens.m), horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                        Icon(Icons.Outlined.VerifiedUser, null)
                        Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                            Text(
                                pluralStringResource(R.plurals.ext_repo_found_count, ready.count, ready.info.name, ready.count),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            if (ready.nsfwCount > 0) {
                                Text(
                                    stringResource(R.string.ext_repo_found_nsfw, ready.nsfwCount.toString()),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            val key = ready.info.signingKey
                            if (key != null) {
                                Text(
                                    stringResource(R.string.ext_repo_key, key.take(16)),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            } else {
                                Text(stringResource(R.string.ext_repo_no_key), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                preview is StorePreview.Failed && preview.input == text.trim() -> Text(
                    stringResource(preview.message, preview.detail.orEmpty()),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                else -> Unit
            }
            val primaryAction: @Composable () -> Unit = {
                GlassButton(
                    accent = true, onClick = { submit() }, enabled = accepted || canCheck,
                    modifier = if (sharedField) Modifier.fillMaxWidth() else Modifier,
                ) {
                    Text(
                        stringResource(
                            when {
                                accepted -> R.string.ext_add_repo
                                alreadySaved -> R.string.ext_repo_already_added_short
                                else -> R.string.ext_repo_check
                            },
                        ),
                    )
                }
            }
            if (!sharedField && (text.isNotEmpty() || preview != null)) {
                app.yomu.core.ui.components.GlassActionRow(
                    secondary = {
                        YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) }
                    },
                    primary = primaryAction,
                )
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    primaryAction()
                }
            }
        }
    }
    if (sharedField) {
        Box(Modifier.fillMaxWidth().padding(top = Dimens.s)) { content() }
    } else {
        YomuCard(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
        ) { content() }
    }
}

private fun clipboardText(context: Context): String? = runCatching {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
}.getOrNull()

@Composable
private fun LanguagesDialog(all: List<String>, selected: Set<String>, onToggle: (String) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit) {
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ext_languages)) },
        text = {
            YomuCard(Modifier.fillMaxWidth()) {
                LazyColumn {
                    itemsIndexed(all, key = { _, lang -> lang }) { idx, lang ->
                        if (idx > 0) SheetRowDivider()
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = Dimens.touch)
                                .clickable(role = Role.Checkbox) { onToggle(lang) }
                                .padding(horizontal = Dimens.m, vertical = Dimens.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            YomuCheckbox(checked = lang in selected, onCheckedChange = null)
                            Text(langLabel(lang), Modifier.padding(start = Dimens.s))
                        }
                    }
                }
            }
        },
        confirmButton = { GlassButton(accent = true, onClick = onDismiss) { Text(stringResource(CoreR.string.done)) } },
        dismissButton = { YomuSecondaryButton(onClick = onReset) { Text(stringResource(R.string.ext_languages_reset)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtensionDetailsSheet(
    ext: InstalledExtension,
    update: ExtensionUpdate?,
    onDismiss: () -> Unit,
    onOpenSettings: (Long) -> Unit,
    onOpenSource: (Long) -> Unit,
    onUpdate: (ExtensionUpdate) -> Unit,
    onTrust: () -> Unit,
    onUntrust: () -> Unit,
    onUninstall: () -> Unit,
    hidden: Boolean,
    onHide: (Boolean) -> Unit,
    infos: Map<Long, SourceInfo>,
    showSources: Boolean,
    onShowContent: () -> Unit,
    onPinSource: (Long, Boolean) -> Unit,
    onEnableSource: (Long, Boolean) -> Unit,
    onHideSource: (Long, Boolean) -> Unit,
) {
    YomuSheet(onDismiss) {
        ExtensionDetailsContent(
            ext = ext,
            update = update,
            onBack = null,
            onOpenSettings = onOpenSettings,
            onOpenSource = onOpenSource,
            onUpdate = onUpdate,
            onTrust = onTrust,
            onUntrust = onUntrust,
            onUninstall = onUninstall,
            hidden = hidden,
            onHide = onHide,
            infos = infos,
            showSources = showSources,
            onShowContent = onShowContent,
            onPinSource = onPinSource,
            onEnableSource = onEnableSource,
            onHideSource = onHideSource,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtensionDetailsContent(
    ext: InstalledExtension,
    update: ExtensionUpdate?,
    onBack: (() -> Unit)?,
    onOpenSettings: (Long) -> Unit,
    onOpenSource: (Long) -> Unit,
    onUpdate: (ExtensionUpdate) -> Unit,
    onTrust: () -> Unit,
    onUntrust: () -> Unit,
    onUninstall: () -> Unit,
    hidden: Boolean,
    onHide: (Boolean) -> Unit,
    infos: Map<Long, SourceInfo>,
    showSources: Boolean,
    onShowContent: () -> Unit,
    onPinSource: (Long, Boolean) -> Unit,
    onEnableSource: (Long, Boolean) -> Unit,
    onHideSource: (Long, Boolean) -> Unit,
) {
    val sourceRows = remember(ext.sources) {
        ext.sources.distinctBy { it.id }.sortedWith(compareBy(ExtensionsViewModel.languageOrder()) { it.lang })
    }
        LazyColumn(Modifier.fillMaxWidth()) {
            if (onBack != null) {
                item("extension-back-header") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = Dimens.s, vertical = Dimens.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton(onClick = onBack) {
                            Icon(ActionIcons.Back, stringResource(CoreR.string.back))
                        }
                        Text(
                            stringResource(R.string.ext_installed_tab),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            item("extension-summary") {
                Column {
                    Row(
                        Modifier.padding(horizontal = Dimens.l),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                    ) {
                        ExtIcon(ext)
                        Column(Modifier.weight(1f)) {
                            Text(ext.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                installedSummary(ext, null),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        WarningBadge(ext.contentWarning)
                    }
                    Spacer(Modifier.height(Dimens.m))
                    when (ext.status) {
                        ExtensionStatus.BROKEN -> BrokenDetails(ext)
                        ExtensionStatus.UNTRUSTED -> Text(
                            stringResource(R.string.ext_untrusted_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Dimens.l).padding(bottom = Dimens.m),
                        )
                        ExtensionStatus.LOADED -> Unit
                    }
                    FlowRow(Modifier.padding(horizontal = Dimens.l), horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        if (update != null) {
                            YomuSecondaryButton(onClick = { onUpdate(update) }) {
                                Text(stringResource(R.string.ext_update) + " → " + update.available.versionName)
                            }
                        }
                        if (ext.status == ExtensionStatus.UNTRUSTED) {
                            YomuSecondaryButton(onClick = onTrust) { Text(stringResource(R.string.ext_trust)) }
                        }
                        if (ext.status == ExtensionStatus.LOADED) {
                            YomuSecondaryButton(onClick = onUntrust) { Text(stringResource(R.string.ext_untrust)) }
                        }
                        YomuSecondaryButton(onClick = onUninstall) { Text(stringResource(R.string.ext_uninstall)) }
                    }
                    Spacer(Modifier.height(Dimens.s))
                    SettingsGroup {
                        YomuListItem(
                                                        modifier = Modifier.clickable(role = Role.Switch) { onHide(!hidden) },
                            leadingContent = { Icon(Icons.Outlined.VisibilityOff, null) },
                            headlineContent = { Text(stringResource(R.string.ext_hide_switch)) },
                            supportingContent = { Text(stringResource(R.string.ext_hide_switch_sum)) },
                            trailingContent = { YomuSwitch(checked = hidden, onCheckedChange = null) },
                        )
                    }
                }
            }
            if (sourceRows.isNotEmpty()) {
                item("sources-heading") { SectionHeader(stringResource(R.string.ext_sources) + " · " + sourceRows.size) }
                if (!showSources) {
                    item("safe-content") {
                        Column(Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s)) {
                            Text(
                                stringResource(R.string.ext_sources_safe_mode),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            YomuTextButton(onClick = onShowContent, contentPadding = PaddingValues(0.dp)) {
                                Text(stringResource(R.string.ext_show_nsfw))
                            }
                        }
                    }
                } else {
                    itemsIndexed(sourceRows, key = { _, src -> src.id }) { idx, src ->
                        if (idx > 0) SheetRowDivider()
                        val registered = infos[src.id]
                        val info = registered?.takeIf { it.extensionPkg == ext.pkg }
                        if (info == null) {
                            // A row with no registered source says why: untrusted, broken, an ID owned by another
                            // package (the registry keeps the first owner) or the safe-content setting.
                            val reason = when {
                                ext.status == ExtensionStatus.UNTRUSTED -> stringResource(R.string.ext_source_untrusted)
                                ext.status == ExtensionStatus.BROKEN -> stringResource(R.string.ext_source_broken)
                                registered != null -> stringResource(
                                    R.string.ext_source_conflict,
                                    registered.extensionName ?: registered.extensionPkg ?: registered.name,
                                )
                                else -> stringResource(R.string.ext_source_safe)
                            }
                            YomuListItem(
                                headlineContent = { Text(src.name) },
                                supportingContent = { Text(reason) },
                            )
                        } else {
                            ExtensionSourceRow(
                                info = info,
                                onOpen = { onOpenSource(src.id) },
                                onSettings = { onOpenSettings(src.id) },
                                onPin = { onPinSource(src.id, !info.pinned) },
                                onEnable = { onEnableSource(src.id, !info.enabled) },
                                onHide = { onHideSource(src.id, !info.individuallyHidden) },
                                extensionName = ext.name,
                            )
                        }
                    }
                }
            }
            item("extension-metadata") {
                Column {
                    Spacer(Modifier.height(Dimens.s))
                    HorizontalDivider()
                    DetailLine(stringResource(R.string.ext_details_version), "${ext.versionName} (${ext.versionCode})")
                    ext.libVersion?.let { DetailLine(stringResource(R.string.ext_details_lib), it.toString()) }
                    DetailLine(stringResource(R.string.ext_details_package), ext.pkg)
                    ext.storeName?.let { DetailLine(stringResource(R.string.ext_details_store), it) }
                    DetailLine(
                        stringResource(R.string.ext_details_signature),
                        ext.signatureHash.chunked(4).take(8).joinToString(" ") + "…",
                    )
                    DetailLine(
                        stringResource(R.string.ext_details_location),
                        when {
                            ext.isBundled -> stringResource(R.string.ext_bundled)
                            ext.isPrivate -> stringResource(R.string.ext_private)
                            else -> stringResource(R.string.ext_system)
                        },
                    )
                    Spacer(Modifier.height(Dimens.xl))
                }
            }
        }
}

@Composable
private fun ExtensionSourceRow(
    info: SourceInfo,
    onOpen: () -> Unit,
    onSettings: () -> Unit,
    onPin: () -> Unit,
    onEnable: () -> Unit,
    onHide: () -> Unit,
    extensionName: String? = null,
) {
    var showMenu by remember(info.id) { mutableStateOf(false) }
    val openLabel = stringResource(R.string.ext_open_source)
    val language = langLabel(info.lang, single = true)
    YomuListItem(
        modifier = Modifier.clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen),
        leadingContent = { SourceIcon(info, size = 36.dp) },
        headlineContent = { Text(language, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val details = listOfNotNull(
                info.name.takeIf { !it.equals(extensionName, ignoreCase = true) },
                stringResource(R.string.catalog_section_pinned).takeIf { info.pinned },
                stringResource(R.string.source_disabled).takeUnless { info.enabled },
                stringResource(R.string.source_hidden).takeIf { info.hidden },
            ).joinToString(" · ")
            if (details.isNotEmpty()) {
                Text(details, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(ActionIcons.ChevronRight, contentDescription = null)
                Box {
                    GlassIconButton(onClick = { showMenu = true }) { MoreActionIcon(expanded = showMenu, contentDescription = stringResource(CoreR.string.more)) }
                    YomuDropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        if (info.hasSettings) {
                            YomuMenuItem(
                                text = stringResource(R.string.ext_source_settings),
                                icon = Icons.Filled.Settings,
                                onClick = { showMenu = false; onSettings() },
                            )
                        }
                        YomuMenuItem(
                            text = stringResource(if (info.pinned) R.string.source_unpin else R.string.source_pin),
                            icon = Icons.Outlined.PushPin,
                            onClick = { showMenu = false; onPin() },
                        )
                        YomuMenuItem(
                            text = stringResource(if (info.enabled) R.string.source_disable else R.string.source_enable),
                            icon = if (info.enabled) Icons.Outlined.Block else Icons.Outlined.CheckCircle,
                            onClick = { showMenu = false; onEnable() },
                        )
                        if (!info.extensionHidden || info.individuallyHidden) {
                            YomuMenuItem(
                                text = stringResource(if (info.individuallyHidden) R.string.source_unhide else R.string.source_hide),
                                icon = if (info.individuallyHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                onClick = { showMenu = false; onHide() },
                            )
                        }
                    }
                }
            }
        },
    )
}

/** Explanation of a broken extension and, for start failures, the technical error to copy for its authors. */
@Composable
private fun BrokenDetails(ext: InstalledExtension) {
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = Dimens.l).padding(bottom = Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
            Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
            Text(brokenText(ext), style = MaterialTheme.typography.bodyMedium)
        }
        val error = ext.error?.takeIf { ext.brokenReason == BrokenReason.FAILED && it.isNotBlank() }
        if (error != null) {
            YomuCard(
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(start = Dimens.m, top = Dimens.s, end = Dimens.xs, bottom = Dimens.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.ext_error_details),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        CopyIconButton(
                            text = "${ext.name} ${ext.versionName} (${ext.pkg})\n$error",
                            contentDescription = stringResource(CoreR.string.copy),
                        )
                    }
                    Text(
                        error.take(1200),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(end = Dimens.s, bottom = Dimens.s),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(120.dp),
        )
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}
