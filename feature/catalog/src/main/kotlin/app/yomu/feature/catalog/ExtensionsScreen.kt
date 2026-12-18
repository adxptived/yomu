package app.yomu.feature.catalog

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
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
import app.yomu.core.ui.components.CancelableSearchField
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.SearchTransition
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.TabCrossfade
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.copyText
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.source.AvailableExtension
import app.yomu.data.source.BrokenReason
import app.yomu.data.source.ContentWarning
import app.yomu.data.source.ExtensionStatus
import app.yomu.data.source.ExtensionUpdate
import app.yomu.data.source.InstalledExtension
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.StoreState
import app.yomu.data.source.lnreader.LnPlugin
import app.yomu.data.source.lnreader.LnPluginManifest
import app.yomu.data.source.tachiyomi.TachiyomiSource
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

private enum class ExtensionScopeFilter { ALL, MANGA, NOVELS }

/** Mihon-style extension manager: installed (updates, trust, errors), available by language, LNReader novel plugins, and repositories. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    viewModel: ExtensionsViewModel,
    onBack: () -> Unit,
    onOpenSourceSettings: (Long) -> Unit = {},
    addStoreUrl: String? = null,
    openRepositories: Boolean = false,
    onOpenSource: (Long) -> Unit = {},
) {
    val installed by viewModel.installed.collectAsStateWithLifecycle()
    val available by viewModel.available.collectAsStateWithLifecycle()
    val updates by viewModel.updates.collectAsStateWithLifecycle()
    val stores by viewModel.stores.collectAsStateWithLifecycle()
    val installing by viewModel.installing.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val nsfw by viewModel.showNsfw.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val languages by viewModel.languages.collectAsStateWithLifecycle()
    val allLanguages by viewModel.allLanguages.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val hiddenExtensions by viewModel.hiddenExtensions.collectAsStateWithLifecycle()
    val sourceInfos by viewModel.sourceInfos.collectAsStateWithLifecycle()
    val lnInstalled by viewModel.lnInstalled.collectAsStateWithLifecycle()
    val lnFilteredInstalled by viewModel.lnFilteredInstalled.collectAsStateWithLifecycle()
    val lnAvailable by viewModel.lnAvailable.collectAsStateWithLifecycle()
    val lnRepos by viewModel.lnRepos.collectAsStateWithLifecycle()
    val lnRepoPreview by viewModel.lnRepoPreview.collectAsStateWithLifecycle()
    val lnInstalling by viewModel.lnInstalling.collectAsStateWithLifecycle()
    val lnConcurrency by viewModel.lnConcurrency.collectAsStateWithLifecycle()
    val lnDelayMs by viewModel.lnDelayMs.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(if (openRepositories || addStoreUrl != null) 2 else 0) }
    var scopeFilter by rememberSaveable { mutableStateOf(ExtensionScopeFilter.ALL) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    BackHandler(enabled = searching) {
        searching = false
        viewModel.query.value = ""
    }
    var showMenu by remember { mutableStateOf(false) }
    var trustFor by remember { mutableStateOf<InstalledExtension?>(null) }
    var trustAll by remember { mutableStateOf<List<InstalledExtension>?>(null) }
    var uninstallFor by remember { mutableStateOf<InstalledExtension?>(null) }
    var detailsFor by remember { mutableStateOf<String?>(null) }
    var addStoreInitial by rememberSaveable { mutableStateOf(addStoreUrl.orEmpty()) }
    var initialLnRepo by rememberSaveable { mutableStateOf("") }
    var removeStore by remember { mutableStateOf<StoreState?>(null) }
    var pickLanguages by remember { mutableStateOf(false) }
    var confirmLnInstall by remember { mutableStateOf<LnPluginManifest?>(null) }
    var lnSettingsFor by remember { mutableStateOf<LnPlugin?>(null) }
    var jumpToNovelsPending by rememberSaveable { mutableStateOf(false) }
    var jumpToMangaRepoPending by rememberSaveable { mutableStateOf(false) }
    val reposListState = rememberLazyListState()
    val uiScope = rememberCoroutineScope()
    val pickApk =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::installFromFile) }
    CatalogEventsEffect(viewModel.events, snackbar)

    LaunchedEffect(addStoreUrl) {
        val handoff = ExtensionRepoHandoff.consume()
        val targetUrl = addStoreUrl?.trim()?.takeIf { it.isNotEmpty() } ?: handoff?.url
        if (targetUrl != null) {
            tab = 2
            val isLn = handoff?.kind == RepoLinkKind.LNREADER ||
                targetUrl.substringBefore('?').substringBefore('#').lowercase().let {
                    it.endsWith("/plugins.min.json") || it.endsWith("/plugins.json")
                }
            if (isLn) {
                initialLnRepo = targetUrl
                viewModel.previewLnRepository(targetUrl)
            } else {
                addStoreInitial = targetUrl
                jumpToMangaRepoPending = true
                viewModel.previewStore(targetUrl)
            }
        }
    }

    val openNovelRepos: () -> Unit = {
        jumpToNovelsPending = true
        tab = 2
    }
    val availableMangaCount = remember(available) { available.sumOf { it.items.size } }

    val topBarBackdrop = rememberHazeState()
    Scaffold(
        // The "add repository" button stays above the floating bar; the lists run on under it.
        contentWindowInsets = topLevelContentInsets(),
        topBar = {
            GlassTopBarBackground(topBarBackdrop) {
                Column {
                    TopAppBar(
                        colors = glassTopBarColors(),
                        title = {
                            SearchTransition(searching, searchFocus) { active ->
                                if (active) {
                                    CancelableSearchField(
                                        query,
                                        { viewModel.query.value = it },
                                        stringResource(R.string.ext_search_hint),
                                        focusRequester = searchFocus,
                                        onCancel = { searching = false; viewModel.query.value = "" },
                                    )
                                } else {
                                    Text(stringResource(R.string.ext_title))
                                }
                            }
                        },
                        navigationIcon = {
                            GlassIconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreR.string.back))
                            }
                        },
                        actions = actions@{
                            if (searching) return@actions
                            GlassIconButton(onClick = { searching = true }) {
                                Icon(Icons.Filled.Search, stringResource(R.string.ext_search_hint))
                            }
                            GlassIconButton(onClick = { viewModel.refresh() }, enabled = !refreshing) {
                                Icon(Icons.Filled.Refresh, stringResource(R.string.ext_refresh))
                            }
                            GlassIconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Filled.MoreVert, stringResource(CoreR.string.more))
                            }
                            YomuDropdownMenu(showMenu, onDismissRequest = { showMenu = false }) {
                                YomuMenuItem(
                                    text = stringResource(R.string.ext_languages),
                                    icon = Icons.Filled.Translate,
                                    onClick = { pickLanguages = true; showMenu = false },
                                )
                                YomuMenuItem(
                                    text = stringResource(R.string.ext_install_file),
                                    icon = Icons.Outlined.FileOpen,
                                    onClick = {
                                        showMenu = false
                                        pickApk.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream"))
                                    },
                                )
                                YomuMenuItem(
                                    text = stringResource(R.string.ext_show_nsfw),
                                    icon = Icons.Outlined.VisibilityOff,
                                    trailing = { YomuCheckbox(checked = nsfw, onCheckedChange = null) },
                                    onClick = { viewModel.setShowNsfw(!nsfw); showMenu = false },
                                )
                            }
                        },
                    )
                    if (refreshing || installing.isNotEmpty() || lnInstalling.isNotEmpty()) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        Spacer(Modifier.height(4.dp))
                    }
                    YomuSegmentedTabs(
                        tabs = listOf(
                            YomuSegmentedTab("0", stringResource(R.string.ext_installed_tab), updates.size.takeIf { it > 0 }),
                            YomuSegmentedTab("1", stringResource(R.string.ext_available_tab)),
                            YomuSegmentedTab("2", stringResource(R.string.ext_repos_tab)),
                        ),
                        selectedKey = tab.toString(),
                        onSelect = { tab = it.toInt() },
                    )
                }
            }
        },
        snackbarHost = { YomuSnackbarHost(snackbar) },
    ) { padding ->
        val topInset = padding.calculateTopPadding()
        TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(topBarBackdrop), drawBehindTopBar = true) {
            TabCrossfade(tab) { pane ->
                when (pane) {
                    0 -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl)),
                    ) {
                        item(key = "installed-scope-filter") {
                            ExtensionScopeFilterBar(
                                selected = scopeFilter,
                                mangaCount = installed.size,
                                novelCount = lnFilteredInstalled.size,
                                onSelect = { scopeFilter = it },
                            )
                        }
                        if (scopeFilter != ExtensionScopeFilter.NOVELS) {
                            installedTab(
                                installed = installed,
                                updates = updates,
                                installing = installing,
                                query = query,
                                showEmptyState = scopeFilter == ExtensionScopeFilter.MANGA || lnFilteredInstalled.isEmpty(),
                                onUpdate = viewModel::update,
                                onUpdateAll = viewModel::updateAll,
                                onTrust = { trustFor = it },
                                onTrustAll = { trustAll = it },
                                onUninstall = { uninstallFor = it },
                                onOpen = { detailsFor = it.pkg },
                                onBrowse = { tab = 1 },
                                hidden = hiddenExtensions,
                                onHide = { ext, hide -> viewModel.setExtensionHidden(ext.pkg, hide) },
                            )
                        }
                        if (scopeFilter != ExtensionScopeFilter.MANGA) {
                            lnInstalledTabSection(
                                plugins = lnFilteredInstalled,
                                query = query,
                                onlyNovels = scopeFilter == ExtensionScopeFilter.NOVELS,
                                onOpenSettings = { lnSettingsFor = it },
                                onRemovePlugin = viewModel::removeLnPlugin,
                                onManageRepos = openNovelRepos,
                            )
                        }
                    }

                    1 -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl)),
                    ) {
                        item(key = "available-scope-filter") {
                            ExtensionScopeFilterBar(
                                selected = scopeFilter,
                                mangaCount = availableMangaCount,
                                novelCount = lnAvailable.size,
                                onSelect = { scopeFilter = it },
                            )
                        }
                        if (scopeFilter != ExtensionScopeFilter.MANGA) {
                            lnAvailableTabSection(
                                available = lnAvailable,
                                installing = lnInstalling,
                                hasRepos = lnRepos.isNotEmpty(),
                                query = query,
                                onlyNovels = scopeFilter == ExtensionScopeFilter.NOVELS,
                                onInstall = { confirmLnInstall = it },
                                onManageRepos = openNovelRepos,
                            )
                        }
                        if (scopeFilter != ExtensionScopeFilter.NOVELS) {
                            item(key = "lang-chips") {
                                LanguageChips(languages, onClick = { pickLanguages = true })
                            }
                            if (stores.isEmpty()) {
                                if (scopeFilter == ExtensionScopeFilter.MANGA || lnAvailable.isEmpty()) {
                                    item(key = "no-repos-empty") {
                                        EmptyState(
                                            title = stringResource(R.string.ext_no_repos),
                                            message = stringResource(R.string.ext_no_repos_hint),
                                            icon = Icons.Outlined.Storage,
                                            actionLabel = stringResource(R.string.ext_add_repo),
                                            onAction = { tab = 2 },
                                        )
                                    }
                                }
                            } else if (available.isEmpty() && !refreshing) {
                                item(key = "avail-empty") {
                                    EmptyState(
                                        title = stringResource(if (query.isBlank()) R.string.ext_nothing_available else R.string.ext_no_results),
                                        icon = Icons.Outlined.Language,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            available.forEach { group ->
                                item(key = "h-" + group.lang) { SectionHeader(langLabel(group.lang) + " · " + group.items.size) }
                                items(group.items, key = { "a-" + it.storeUrl + it.pkg }) { a ->
                                    AvailableRow(a, installing.containsKey(a.pkg), installing[a.pkg], multiStore = stores.size > 1) {
                                        viewModel.install(a)
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (jumpToNovelsPending) {
                            LaunchedEffect(reposListState) {
                                reposListState.animateScrollToItem(1)
                                jumpToNovelsPending = false
                            }
                        }
                        if (jumpToMangaRepoPending) {
                            LaunchedEffect(reposListState) {
                                reposListState.animateScrollToItem(3)
                                jumpToMangaRepoPending = false
                            }
                        }
                        LazyColumn(
                            state = reposListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(96.dp)),
                        ) {
                            item(key = "repo-jump-pills") {
                                RepositoryJumpBar(
                                    mangaRepoCount = stores.size,
                                    novelRepoCount = lnRepos.size,
                                    onJumpNovels = { uiScope.launch { reposListState.animateScrollToItem(1) } },
                                    onJumpManga = { uiScope.launch { reposListState.animateScrollToItem(3) } },
                                )
                            }
                            item(key = "ln-h") {
                                SectionHeader(stringResource(R.string.ext_repo_section_ln) + " · " + lnRepos.size)
                            }
                            item(key = "ln-js") {
                                LnPluginsSection(
                                    plugins = lnInstalled,
                                    savedRepos = lnRepos,
                                    repoPreview = lnRepoPreview,
                                    installing = lnInstalling,
                                    concurrency = lnConcurrency,
                                    delayMs = lnDelayMs,
                                    onLoadRepo = viewModel::previewLnRepository,
                                    onSaveRepo = viewModel::saveLnRepository,
                                    onRemoveRepo = viewModel::removeLnRepository,
                                    onDismissPreview = viewModel::dismissLnPreview,
                                    onRequestInstall = { confirmLnInstall = it },
                                    onOpenSettings = { lnSettingsFor = it },
                                    onRemovePlugin = viewModel::removeLnPlugin,
                                    onConcurrencyChange = viewModel::setLnConcurrency,
                                    onDelayChange = viewModel::setLnDelayMs,
                                    initialRepoUrl = initialLnRepo,
                                )
                            }
                            item(key = "tachi-h") {
                                SectionHeader(stringResource(R.string.ext_repo_section_tachi) + " · " + stores.size)
                            }
                            // Adding a repository right in the tab: paste a link, see the name, size and key, add — no dialog.
                            item(key = "add") {
                                AddStoreCard(
                                    initial = addStoreInitial,
                                    preview = preview,
                                    onCheck = viewModel::previewStore,
                                    onConfirm = { viewModel.confirmStore(); addStoreInitial = "" },
                                    onDismiss = { viewModel.dismissPreview(); addStoreInitial = "" },
                                )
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
                            if (stores.isEmpty()) {
                                item(key = "repos-empty") {
                                    EmptyState(
                                        title = stringResource(R.string.ext_no_repos),
                                        message = stringResource(R.string.ext_no_repos_hint),
                                        icon = Icons.Outlined.Storage,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            items(stores, key = { it.url }) { s -> StoreRow(s, onRemove = { removeStore = s }) }
                            val suggested = RECOMMENDED_STORES.filter { rec -> stores.none { rec.matches(it.url) } }
                            if (suggested.isNotEmpty()) {
                                item(key = "rec-h") { SectionHeader(stringResource(R.string.ext_rec_title)) }
                                items(suggested, key = { "rec-" + it.url }) { rec ->
                                    ListItem(
                                        leadingContent = { Icon(Icons.Outlined.Storage, null, tint = MaterialTheme.colorScheme.primary) },
                                        headlineContent = { Text(rec.name) },
                                        supportingContent = { Text(stringResource(rec.description), style = MaterialTheme.typography.bodySmall) },
                                        trailingContent = {
                                            YomuSecondaryButton(onClick = {
                                                addStoreInitial = rec.url
                                                viewModel.previewStore(rec.url)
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
                        }
                    }
                }
            }
        }
    }

    detailsFor?.let { pkg ->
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
    if (pickLanguages) {
        LanguagesDialog(
            all = (allLanguages + languages).distinct().sortedWith(ExtensionsViewModel.languageOrder()),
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
private fun ExtensionScopeFilterBar(
    selected: ExtensionScopeFilter,
    mangaCount: Int,
    novelCount: Int,
    onSelect: (ExtensionScopeFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Dimens.l, vertical = Dimens.xs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val total = mangaCount + novelCount
        YomuFilterChip(
            selected = selected == ExtensionScopeFilter.ALL,
            onClick = { onSelect(ExtensionScopeFilter.ALL) },
            label = { Text("${stringResource(R.string.ext_scope_all)} · $total") },
        )
        YomuFilterChip(
            selected = selected == ExtensionScopeFilter.MANGA,
            onClick = { onSelect(ExtensionScopeFilter.MANGA) },
            label = { Text("${stringResource(R.string.ext_scope_manga)} · $mangaCount") },
        )
        YomuFilterChip(
            selected = selected == ExtensionScopeFilter.NOVELS,
            onClick = { onSelect(ExtensionScopeFilter.NOVELS) },
            label = { Text("${stringResource(R.string.ext_scope_novels)} · $novelCount") },
        )
    }
}

@Composable
private fun RepositoryJumpBar(
    mangaRepoCount: Int,
    novelRepoCount: Int,
    onJumpNovels: () -> Unit,
    onJumpManga: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Dimens.l, vertical = Dimens.xs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassPill(onClick = onJumpNovels) {
            Row(
                modifier = Modifier.padding(horizontal = Dimens.m, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.AutoMirrored.Outlined.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("${stringResource(R.string.ext_repos_jump_novels)} · $novelRepoCount", style = MaterialTheme.typography.labelLarge)
            }
        }
        GlassPill(onClick = onJumpManga) {
            Row(
                modifier = Modifier.padding(horizontal = Dimens.m, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.size(16.dp))
                Text("${stringResource(R.string.ext_repos_jump_manga)} · $mangaRepoCount", style = MaterialTheme.typography.labelLarge)
            }
        }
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
                TextButton(onClick = onManageRepos) {
                    Text(stringResource(R.string.ext_ln_manage_repos))
                }
            }
        }
        items(plugins, key = { "ln-inst-${it.manifest.id}" }) { plugin ->
            YomuCard(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xxs),
            ) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { PackageIcon(null, plugin.manifest.name) },
                    headlineContent = {
                        Text(
                            text = "${plugin.manifest.name} ${plugin.manifest.version}".trim(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    supportingContent = {
                        val meta = listOfNotNull(
                            plugin.manifest.language.takeIf { it.isNotBlank() }?.let { langLabel(it) },
                            plugin.manifest.site.takeIf { it.isNotBlank() },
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
                                Icon(Icons.Default.Delete, stringResource(R.string.ln_remove_plugin))
                            }
                        }
                    },
                )
            }
        }
    } else if (onlyNovels || query.isBlank()) {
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
    hasRepos: Boolean,
    query: String,
    onlyNovels: Boolean,
    onInstall: (LnPluginManifest) -> Unit,
    onManageRepos: () -> Unit,
) {
    if (available.isNotEmpty()) {
        item(key = "ln-avail-h") {
            SectionHeader(stringResource(R.string.ext_ln_installed_header) + " · " + available.size)
        }
        items(available, key = { "ln-avail-${it.id}" }) { manifest ->
            val isInstalling = manifest.id in installing
            YomuCard(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xxs),
            ) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                            if (manifest.iconUrl.isNotBlank()) {
                                AsyncImage(manifest.iconUrl, null, Modifier.fillMaxSize())
                            } else {
                                PackageIcon(null, manifest.name)
                            }
                        }
                    },
                    headlineContent = {
                        Text("${manifest.name} ${manifest.version}".trim(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    supportingContent = {
                        val meta = listOfNotNull(
                            manifest.language.takeIf { it.isNotBlank() }?.let { langLabel(it) },
                            manifest.site.takeIf { it.isNotBlank() },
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
    } else if (onlyNovels || !hasRepos) {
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
    onTrust: (InstalledExtension) -> Unit,
    onTrustAll: (List<InstalledExtension>) -> Unit,
    onUninstall: (InstalledExtension) -> Unit,
    onOpen: (InstalledExtension) -> Unit,
    onBrowse: () -> Unit,
    hidden: Set<String> = emptySet(),
    onHide: (InstalledExtension, Boolean) -> Unit = { _, _ -> },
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
                if (updates.size > 1) TextButton(onClick = onUpdateAll) { Text(stringResource(R.string.ext_update_all)) }
            }
        }
        items(updates, key = { "u-" + it.installed.pkg }) { u ->
            InstalledRow(u.installed, onClick = { onOpen(u.installed) }) {
                if (installing.containsKey(u.installed.pkg)) {
                    InstallProgress(installing[u.installed.pkg])
                } else {
                    YomuSecondaryButton(onClick = { onUpdate(u) }) { Text(stringResource(R.string.ext_update)) }
                }
            }
        }
        item(key = "updates-d") { HorizontalDivider(Modifier.padding(vertical = Dimens.s)) }
    }
    val untrusted = installed.filter { it.status == ExtensionStatus.UNTRUSTED }
    if (untrusted.isNotEmpty()) {
        item(key = "untrusted-h") { UntrustedHeader(untrusted.size, onTrustAll = { onTrustAll(untrusted) }) }
        items(untrusted, key = { "t-" + it.pkg }) { u ->
            InstalledRow(u, onClick = { onOpen(u) }) {
                YomuSecondaryButton(onClick = { onTrust(u) }, contentPadding = PaddingValues(horizontal = Dimens.m)) {
                    Text(stringResource(R.string.ext_trust))
                }
                GlassIconButton(onClick = { onUninstall(u) }) { Icon(Icons.Outlined.Delete, stringResource(R.string.ext_uninstall)) }
            }
        }
        item(key = "untrusted-d") { HorizontalDivider(Modifier.padding(vertical = Dimens.s)) }
    }
    val rest = installed.filter { it.status != ExtensionStatus.UNTRUSTED && it.pkg !in updatePkgs }
    items(rest, key = { "i-" + it.pkg }) { ext ->
        InstalledRow(ext, onClick = { onOpen(ext) }, hidden = ext.pkg in hidden) {
            val isHidden = ext.pkg in hidden
            GlassIconButton(onClick = { onHide(ext, !isHidden) }) {
                Icon(
                    if (isHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    stringResource(if (isHidden) R.string.ext_unhide else R.string.ext_hide),
                    tint = if (isHidden) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (ext.sources.any { (it as? TachiyomiSource)?.hasPreferences == true }) {
                GlassIconButton(onClick = { onOpen(ext) }) { Icon(Icons.Filled.Settings, stringResource(R.string.ext_source_settings)) }
            }
            GlassIconButton(onClick = { onUninstall(ext) }) { Icon(Icons.Outlined.Delete, stringResource(R.string.ext_uninstall)) }
        }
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
private fun installedSummary(ext: InstalledExtension): String {
    val langs = ext.sources.map { it.lang }.distinct()
    return listOfNotNull(
        ext.versionName.ifBlank { null },
        when {
            langs.size == 1 -> langLabel(langs.first())
            langs.size > 1 -> stringResource(R.string.ext_lang_multi) + " (" + langs.size + ")"
            else -> null
        },
        when {
            ext.isBundled -> stringResource(R.string.ext_bundled)
            !ext.isPrivate -> stringResource(R.string.ext_system)
            else -> null
        },
        ext.storeName,
    ).joinToString(" · ")
}

@Composable
private fun InstalledRow(ext: InstalledExtension, onClick: () -> Unit, hidden: Boolean = false, trailing: @Composable () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick).alpha(if (hidden) 0.6f else 1f),
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(ext.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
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
                    listOfNotNull(installedSummary(ext), if (hidden) stringResource(R.string.ext_hidden) else null).joinToString(" · "),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingContent = { ExtIcon(ext) },
        trailingContent = { Row(verticalAlignment = Alignment.CenterVertically) { trailing() } },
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
            CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
        } else {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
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
                TextButton(onClick = onTrustAll, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.ext_trust_all)) }
            }
        }
    }
}

@Composable
private fun AvailableRow(a: AvailableExtension, busy: Boolean, progress: Float?, multiStore: Boolean, onInstall: () -> Unit) {
    ListItem(
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                WarningBadge(a.contentWarning)
            }
        },
        supportingContent = {
            val langs = a.languages
            Text(
                listOfNotNull(
                    a.versionName.ifBlank { null },
                    if (langs.size > 1) stringResource(R.string.ext_lang_multi) + " (" + langs.size + ")" else null,
                    if (multiStore) a.storeName else null,
                ).joinToString(" · "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                if (a.iconUrl != null) AsyncImage(a.iconUrl, null, Modifier.fillMaxSize())
                else Icon(Icons.Filled.Extension, null, tint = MaterialTheme.colorScheme.primary)
            }
        },
        trailingContent = {
            when {
                busy -> InstallProgress(progress)
                !a.isSupported -> Text(
                    stringResource(R.string.ext_unsupported),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                else -> YomuSecondaryButton(onClick = onInstall) { Text(stringResource(R.string.ext_install)) }
            }
        },
    )
}

@Composable
private fun StoreRow(s: StoreState, onRemove: () -> Unit) {
    val uri = LocalUriHandler.current
    ListItem(
        headlineContent = { Text(s.name.ifBlank { s.url }) },
        supportingContent = {
            Column {
                Text(s.url, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val info = listOfNotNull(
                    s.extensionCount?.let { stringResource(R.string.ext_repo_count, it.toString()) },
                    s.signingKey?.let { stringResource(R.string.ext_repo_key, it.take(12)) },
                ).joinToString(" · ")
                if (info.isNotEmpty()) Text(info, style = MaterialTheme.typography.bodySmall)
                s.error?.let { err ->
                    Text(
                        if (err == "KEY_CHANGED") stringResource(R.string.ext_store_key_changed) else stringResource(R.string.ext_repo_error, err),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                s.website?.takeIf { it.startsWith("http") }?.let { site ->
                    TextButton(onClick = { runCatching { uri.openUri(site) } }, contentPadding = PaddingValues(0.dp)) {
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
        trailingContent = { GlassIconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, stringResource(CoreR.string.delete)) } },
    )
}

/**
 * Adding a repository, right in the tab: paste the address, the check shows the name, the size and the signing key,
 * and one button goes from "Check" to "Add". The old modal dialog is gone: the field sits where the eyes already are.
 */
@Composable
private fun AddStoreCard(
    initial: String,
    preview: StorePreview?,
    onCheck: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    // No prefilled "https://": people paste full links, and a prefix only produced "https://https://…".
    var text by rememberSaveable { mutableStateOf(initial) }
    // A prefill from outside (a recommendation, an "Add to Mihon" link) replaces what the field holds.
    LaunchedEffect(initial) {
        if (initial.isNotEmpty() && initial != text) {
            text = initial
            onCheck(initial)
        }
    }
    val ready = (preview as? StorePreview.Ready)?.takeIf { it.input == text.trim() }
    val canCheck = text.trim().length >= 4 && preview !is StorePreview.Loading
    val submit = {
        when {
            ready != null -> onConfirm()
            canCheck -> onCheck(text)
        }
    }
    YomuCard(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
    ) {
        Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            Text(stringResource(R.string.ext_add_repo), style = MaterialTheme.typography.titleMedium)
            GlassTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.ext_repo_url)) },
                placeholder = { Text(stringResource(R.string.ext_repo_url_hint)) },
                supportingText = { Text(stringResource(R.string.ext_repo_url_help)) },
                isError = preview is StorePreview.Failed && preview.input == text.trim(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onGo = { submit() }),
                trailingIcon = {
                    if (text.isEmpty()) {
                        GlassIconButton(onClick = {
                            clipboardText(context)?.trim()?.takeIf { it.isNotEmpty() }?.let { pasted ->
                                text = pasted
                                onCheck(pasted)
                            }
                        }) {
                            Icon(Icons.Filled.ContentPaste, stringResource(R.string.ext_repo_paste))
                        }
                    } else {
                        GlassIconButton(onClick = { text = ""; onDismiss() }) {
                            Icon(Icons.Filled.Close, stringResource(CoreR.string.clear))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            when {
                preview is StorePreview.Loading && preview.input == text.trim() -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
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
                                stringResource(R.string.ext_repo_found, ready.info.name, ready.count.toString()),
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
                else -> Text(
                    stringResource(R.string.ext_repo_popular_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (text.isNotEmpty() || preview != null) {
                    YomuSecondaryButton(onClick = { text = ""; onDismiss() }) { Text(stringResource(CoreR.string.cancel)) }
                }
                GlassButton(accent = true, onClick = { submit() }, enabled = ready != null || canCheck) {
                    Text(stringResource(if (ready != null) R.string.ext_add_repo else R.string.ext_repo_check))
                }
            }
        }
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
    val sourceRows = remember(ext.sources) {
        ext.sources.distinctBy { it.id }.sortedWith(compareBy(ExtensionsViewModel.languageOrder()) { it.lang })
    }
    YomuSheet(onDismiss) {
        LazyColumn(Modifier.fillMaxWidth()) {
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
                                installedSummary(ext),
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
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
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
                            TextButton(onClick = onShowContent, contentPadding = PaddingValues(0.dp)) {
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
                            ListItem(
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
}

@Composable
private fun ExtensionSourceRow(
    info: SourceInfo,
    onOpen: () -> Unit,
    onSettings: () -> Unit,
    onPin: () -> Unit,
    onEnable: () -> Unit,
    onHide: () -> Unit,
) {
    var showMenu by remember(info.id) { mutableStateOf(false) }
    val openLabel = stringResource(R.string.ext_open_source)
    ListItem(
        modifier = Modifier.clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen),
        leadingContent = { SourceIcon(info, size = 36.dp) },
        headlineContent = { Text(info.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                listOfNotNull(
                    langLabel(info.lang),
                    stringResource(R.string.catalog_section_pinned).takeIf { info.pinned },
                    stringResource(R.string.source_disabled).takeUnless { info.enabled },
                    stringResource(R.string.source_hidden).takeIf { info.hidden },
                ).joinToString(" · "),
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                Box {
                    GlassIconButton(onClick = { showMenu = true }) { Icon(Icons.Filled.MoreVert, stringResource(CoreR.string.more)) }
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
                        GlassIconButton(onClick = { copyText(context, "${ext.name} ${ext.versionName} (${ext.pkg})\n$error") }) {
                            Icon(Icons.Outlined.ContentCopy, stringResource(CoreR.string.copy))
                        }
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
