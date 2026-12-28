package app.yomu.feature.catalog

import androidx.compose.material.icons.outlined.FileOpen
import app.yomu.core.ui.components.FilterSheetBody
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.Language
import org.koin.androidx.compose.koinViewModel
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.yomu.core.ui.components.CircleIconButton
import app.yomu.core.ui.components.ActionIcons
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.YomuPullToRefresh
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import app.yomu.core.ui.components.GlassTopBarBackground
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetAction
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.components.yomuCardBorder
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.catalog.HistoryEntry
import app.yomu.data.source.SourceInfo
import app.yomu.domain.catalog.HistoryFilter
import app.yomu.domain.catalog.SourcesListLayout
import app.yomu.source.Filter
import app.yomu.source.FilterList

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun SourcesManagerContent(
    state: CatalogSmartFeedUiState,
    viewModel: CatalogSmartFeedViewModel,
    topInset: Dp,
    editing: Boolean,
    selected: Set<Long>,
    showBulk: Boolean,
    showFilters: Boolean,
    showLanguages: Boolean,
    onToggleSelect: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onShowBulk: (Boolean) -> Unit,
    onShowFilters: (Boolean) -> Unit,
    onShowLanguages: (Boolean) -> Unit,
    onAtTopChanged: (Boolean) -> Unit,
    onSelectGroup: (GroupedSource) -> Unit,
    onConnect: (String?, ConnectionMethod?) -> Unit,
    snackbar: SnackbarHostState,
    onPickFolder: () -> Unit,
    onReviewUpdates: (String?) -> Unit,
    addRepository: Boolean,
    onRepositoryShown: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenWebView: (String) -> Unit,
    onOpenSourceSettings: (Long) -> Unit,
    onOpenGuide: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val query by viewModel.sourceQuery.collectAsStateWithLifecycle()
    val sort by viewModel.sourceSort.collectAsStateWithLifecycle()
    val filter by viewModel.sourceFilter.collectAsStateWithLifecycle()
    val langs by viewModel.languages.collectAsStateWithLifecycle()
    val allLangs by viewModel.allLanguages.collectAsStateWithLifecycle()
    val languageCounts by viewModel.languageCounts.collectAsStateWithLifecycle()
    val health by viewModel.health.collectAsStateWithLifecycle()
    val pending by viewModel.pendingExtensions.collectAsStateWithLifecycle()
    val checkingSources by viewModel.checkingSources.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshingSources.collectAsStateWithLifecycle()
    val sourcesLayout by viewModel.sourcesLayout.collectAsStateWithLifecycle()
    val installedAdultSourcesHidden by viewModel.installedAdultSourcesHidden.collectAsStateWithLifecycle()
    val removedBuiltIns by viewModel.removedBuiltIns.collectAsStateWithLifecycle()

    var removeFor by remember { mutableStateOf<SourceInfo?>(null) }
    val listState = rememberLazyListState()
    var linkKind by rememberSaveable { mutableStateOf("auto") }
    var linkText by remember { mutableStateOf("") }
    LaunchedEffect(addRepository, query, editing, state.ready) {
        if (addRepository && query.isBlank() && !editing && state.ready) {
            linkKind = "repo"
            listState.scrollToItem(0)
            onRepositoryShown()
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }
            .distinctUntilChanged()
            .collect { onAtTopChanged(it) }
    }

    val groups = state.allGroups
    val visibleIds = remember(groups) { groups.mapTo(HashSet()) { it.active.id } }
    val selectedVisible = remember(selected, visibleIds) { selected.intersect(visibleIds) }
    fun toggleSelect(id: Long) {
        onToggleSelect(id)
    }

    val configuration = LocalConfiguration.current
    val gridColumns = remember(configuration.screenWidthDp, configuration.fontScale) {
        val width = configuration.screenWidthDp
        when {
            configuration.fontScale >= 1.6f -> 2
            configuration.fontScale >= 1.25f -> if (width >= 500) 3 else 2
            width >= 600 -> 5
            width >= 400 -> 4
            width >= 330 -> 3
            else -> 2
        }
    }
    val cardColumns = remember(configuration.screenWidthDp, configuration.fontScale) {
        val width = configuration.screenWidthDp
        when {
            configuration.fontScale >= 1.6f -> 1
            width >= 600 && configuration.fontScale < 1.25f -> 3
            else -> 2
        }
    }

    val listingCompat = CatalogSourceListing(
        sources = groups.map { it.active },
        excludedCount = state.excludedGroupsCount,
        showingExcluded = state.showingExcludedGroups,
    )
    val filtered = !state.showingExcludedGroups && state.excludedGroupsCount > 0
    val sheetWheel = rememberRadialWheelController()
    val sheetHaptic = rememberHaptic()
    val wheelOpenLabel = stringResource(R.string.ext_open_source)
    val wheelOpenShort = stringResource(R.string.library_open_short)
    val wheelPin = stringResource(R.string.source_pin)
    val wheelPinShort = stringResource(R.string.catalog_wheel_pin_short)
    val wheelUnpin = stringResource(R.string.source_unpin)
    val wheelUnpinShort = stringResource(R.string.catalog_wheel_unpin_short)
    val wheelSettings = stringResource(R.string.source_settings)
    val wheelSettingsShort = stringResource(R.string.catalog_wheel_settings_short)
    val wheelBrowser = stringResource(R.string.source_open_browser)
    val wheelBrowserShort = stringResource(R.string.catalog_wheel_browser_short)
    val wheelCheck = stringResource(R.string.source_check_availability)
    val wheelCheckShort = stringResource(R.string.catalog_wheel_check_short)
    val wheelHide = stringResource(R.string.source_hide)
    val wheelHideShort = stringResource(R.string.catalog_wheel_hide_short)
    val wheelShow = stringResource(R.string.source_unhide)
    val wheelShowShort = stringResource(R.string.catalog_wheel_show_short)
    val wheelDisable = stringResource(R.string.source_disable)
    val wheelEnable = stringResource(R.string.source_enable)
    val wheelFolder = stringResource(R.string.catalog_local_folder)
    val wheelFolderShort = stringResource(R.string.source_wheel_folder_short)
    val wheelHideExtShort = stringResource(R.string.source_wheel_hide_ext_short)
    val wheelShowExtShort = stringResource(R.string.source_wheel_show_ext_short)
    val wheelRemove = stringResource(R.string.source_remove)
    val wheelRemoveShort = stringResource(CoreR.string.delete)
    val resources = LocalResources.current

    fun openSourceWheel(group: GroupedSource) {
        val s = group.active
        sheetHaptic.perform()
        val actions = buildList {
            add(
                RadialAction(Icons.Outlined.Public, wheelOpenLabel, shortLabel = wheelOpenShort) {
                    onSelectGroup(group)
                },
            )
            add(
                RadialAction(
                    if (group.pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                    if (group.pinned) wheelUnpin else wheelPin,
                    shortLabel = if (group.pinned) wheelUnpinShort else wheelPinShort,
                ) { viewModel.setPinned(s.id, !group.pinned) },
            )
            s.extensionPkg?.let { pkg ->
                if (pending.any { it.installed.pkg == pkg }) {
                    add(RadialAction(ActionIcons.Download, resources.getString(R.string.ext_update)) {
                        onReviewUpdates(pkg)
                    })
                }
            }
            if (s.hasSettings) {
                add(
                    RadialAction(ActionIcons.Adjust, wheelSettings, shortLabel = wheelSettingsShort) {
                        onDismiss()
                        onOpenSourceSettings(s.id)
                    },
                )
            }
            s.webUrl?.takeIf { it.isNotBlank() }?.let { url ->
                add(
                    RadialAction(Icons.Filled.OpenInBrowser, wheelBrowser, shortLabel = wheelBrowserShort) {
                        onDismiss()
                        onOpenWebView(url)
                    },
                )
            }
            if (s.kind != SourceInfo.Kind.LOCAL && (s.capabilities.popular || s.capabilities.latest) && s.id !in checkingSources) {
                add(
                    RadialAction(ActionIcons.Refresh, wheelCheck, shortLabel = wheelCheckShort) {
                        viewModel.checkSourceAvailability(s)
                    },
                )
            }
            if (!s.extensionHidden || s.individuallyHidden) {
                add(
                    RadialAction(
                        if (s.individuallyHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        if (s.individuallyHidden) wheelShow else wheelHide,
                        shortLabel = if (s.individuallyHidden) wheelShowShort else wheelHideShort,
                    ) { viewModel.setHidden(s.id, !s.individuallyHidden) },
                )
            }
            add(
                RadialAction(
                    if (s.enabled) Icons.Outlined.Block else Icons.Outlined.CheckCircle,
                    if (s.enabled) wheelDisable else wheelEnable,
                    shortLabel = if (s.enabled) wheelDisable else wheelEnable,
                ) { viewModel.setEnabled(s.id, !s.enabled) },
            )
            if (s.kind == SourceInfo.Kind.LOCAL) {
                add(
                    RadialAction(Icons.Filled.Folder, wheelFolder, shortLabel = wheelFolderShort) {
                        onPickFolder()
                    },
                )
            }
            s.extensionPkg?.let { pkg ->
                val extLabel = resources.getString(
                    if (s.extensionHidden) R.string.source_unhide_extension else R.string.source_hide_extension,
                    s.extensionName ?: pkg,
                )
                add(
                    RadialAction(
                        if (s.extensionHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        extLabel,
                        shortLabel = if (s.extensionHidden) wheelShowExtShort else wheelHideExtShort,
                    ) { viewModel.setExtensionHidden(pkg, !s.extensionHidden) },
                )
            }
            if (s.removable) {
                add(
                    RadialAction(
                        ActionIcons.Delete,
                        wheelRemove,
                        destructive = true,
                        shortLabel = wheelRemoveShort,
                    ) { removeFor = s },
                )
            }
        }
        sheetWheel.open(actions, group.title)
    }

    Box(Modifier.fillMaxSize().radialHost(sheetWheel)) {
        Column(Modifier.fillMaxSize()) {
            if (!state.ready) {
                SkeletonList(Modifier.fillMaxWidth().padding(top = topInset).weight(1f))
                return@Column
            }
            val pinned = remember(groups) { groups.filter { it.pinned } }
            val recent = remember(groups, query, editing) {
                if (editing || query.isNotBlank()) {
                    emptyList()
                } else {
                    groups
                        .filter { !it.pinned && it.active.enabled && !it.active.hidden && it.lastUsedAt > 0L }
                        .sortedByDescending { it.lastUsedAt }
                        .take(5)
                }
            }
            val recentKeys = remember(recent) { recent.mapTo(HashSet()) { it.groupKey } }
            val activeOthers = remember(groups, recentKeys) {
                groups.filter { !it.pinned && it.active.enabled && !it.active.hidden && it.groupKey !in recentKeys }
            }
            val disabledOrHidden = remember(groups) { groups.filter { !it.pinned && (!it.active.enabled || it.active.hidden) } }

            YomuPullToRefresh(
                isRefreshing = refreshing,
                onRefresh = { if (!editing) viewModel.refreshSources() },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = topInset,
                        bottom = app.yomu.core.ui.components.navBarBottomPadding(Dimens.l),
                    ),
                ) {
                    if (!editing && query.isBlank()) {
                        item(key = "add-sources") {
                            SourceActions(
                                kind = linkKind,
                                setKind = { linkKind = it },
                                link = linkText,
                                setLink = { linkText = it },
                                onConnect = onConnect,
                                snackbar = snackbar,
                                onOpenExtensions = onOpenExtensions,
                                onPickFolder = onPickFolder,
                                onOpenGuide = onOpenGuide,
                            )
                        }
                    }
                    item(key = "source-visibility") {
                        if (!editing) {
                            SourceFilterBar(
                                filter = filter,
                                langs = langs,
                                onOpenFilters = { onShowFilters(true) },
                                onOpenLanguages = { onShowLanguages(true) },
                                onUpdate = viewModel::updateSourceFilter,
                                listing = listingCompat,
                                searching = query.isNotBlank(),
                                onToggleExcluded = { viewModel.showExcludedSources(!state.showingExcludedGroups) },
                                compact = true,
                                layoutAction = null,
                                quickAction = {
                                    app.yomu.core.ui.components.ToolbarPill(
                                        icon = if (state.extensionUpdates > 0) ActionIcons.Download else ActionIcons.Refresh,
                                        label = stringResource(if (refreshing) R.string.source_check_running else R.string.catalog_tab_updates),
                                        badge = state.extensionUpdates,
                                        onClick = {
                                            if (!refreshing) {
                                                if (state.extensionUpdates > 0) onReviewUpdates(null) else viewModel.refreshSources()
                                            }
                                        },
                                    )
                                },
                            )
                        }
                    }
                    if (groups.isEmpty() && query.isNotEmpty()) {
                        item(key = "not-found") {
                            EmptyState(
                                title = stringResource(R.string.sources_not_found, query),
                                icon = ActionIcons.Search,
                                actionLabel = stringResource(CoreR.string.clear),
                                onAction = { viewModel.sourceQuery.value = "" },
                                message = if (filtered) stringResource(R.string.source_filter_empty) else null,
                                modifier = Modifier.fillMaxWidth().padding(top = Dimens.xl),
                            )
                        }
                    } else if (groups.isEmpty() && filtered) {
                        item(key = "filtered-empty") {
                            EmptyState(
                                title = stringResource(R.string.source_filter_empty),
                                icon = Icons.Filled.FilterList,
                                modifier = Modifier.fillMaxWidth().padding(top = Dimens.xl),
                            )
                        }
                    } else if (groups.isEmpty()) {
                        item(key = "empty") {
                            EmptyState(
                                title = stringResource(R.string.sources_empty),
                                message = stringResource(R.string.sources_empty_hint),
                                icon = Icons.Outlined.Public,
                                actionLabel = stringResource(R.string.ext_title),
                                onAction = { onOpenExtensions() },
                            )
                        }
                    }

                    fun LazyListScope.groupEntries(sectionKey: String, list: List<GroupedSource>) {
                        when (sourcesLayout) {
                            SourcesListLayout.LIST -> {
                                itemsIndexed(list, key = { _, g -> "list-$sectionKey-${g.groupKey}" }) { index, group ->
                                    val shape = sectionCardShape(index, list.lastIndex)
                                    val rowSelected = group.active.id in selectedVisible
                                    val containerColor = if (rowSelected) {
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    }
                                    YomuCard(
                                        shape = shape,
                                        color = containerColor,
                                        border = if (list.size == 1) yomuCardBorder() else null,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                                    ) {
                                        Column {
                                            if (index > 0) SheetRowDivider()
                                            GroupedSourceRow(
                                                group = group,
                                                health = health[group.active.id],
                                                checking = group.active.id in checkingSources,
                                                editing = editing,
                                                selected = rowSelected,
                                                onOpen = {
                                                    if (editing) toggleSelect(group.active.id) else onSelectGroup(group)
                                                },
                                                onSwitchLanguage = { variant ->
                                                    viewModel.switchGroupLanguage(group.groupKey, variant)
                                                },
                                                onPin = { viewModel.setPinned(group.active.id, !group.pinned) },
                                                onCheckAvailability = { viewModel.checkSourceAvailability(group.active) },
                                                onOpenBrowser = { url -> onDismiss(); onOpenWebView(url) },
                                                onOpenSettings = { onDismiss(); onOpenSourceSettings(group.active.id) },
                                                onToggleEnabled = { viewModel.setEnabled(group.active.id, !group.active.enabled) },
                                                onToggleHidden = { viewModel.setHidden(group.active.id, !group.active.individuallyHidden) },
                                                onToggleExtHidden = { pkg ->
                                                    viewModel.setExtensionHidden(pkg, !group.active.extensionHidden)
                                                },
                                                onPickFolder = onPickFolder,
                                                onRemoveOpds = { removeFor = group.active },
                                                onLongClick = { openSourceWheel(group) },
                                            )
                                        }
                                    }
                                }
                            }
                            SourcesListLayout.COMPACT -> {
                                itemsIndexed(list, key = { _, g -> "compact-$sectionKey-${g.groupKey}" }) { index, group ->
                                    val shape = sectionCardShape(index, list.lastIndex)
                                    val rowSelected = group.active.id in selectedVisible
                                    val containerColor = if (rowSelected) {
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    }
                                    YomuCard(
                                        shape = shape,
                                        color = containerColor,
                                        border = if (list.size == 1) yomuCardBorder() else null,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                                    ) {
                                        Column {
                                            if (index > 0) SheetRowDivider()
                                            GroupedSourceCompactRow(
                                                group = group,
                                                health = health[group.active.id],
                                                checking = group.active.id in checkingSources,
                                                editing = editing,
                                                selected = rowSelected,
                                                onOpen = {
                                                    if (editing) toggleSelect(group.active.id) else onSelectGroup(group)
                                                },
                                                onSwitchLanguage = { variant ->
                                                    viewModel.switchGroupLanguage(group.groupKey, variant)
                                                },
                                                onPin = { viewModel.setPinned(group.active.id, !group.pinned) },
                                                onCheckAvailability = { viewModel.checkSourceAvailability(group.active) },
                                                onOpenBrowser = { url -> onDismiss(); onOpenWebView(url) },
                                                onOpenSettings = { onDismiss(); onOpenSourceSettings(group.active.id) },
                                                onToggleEnabled = { viewModel.setEnabled(group.active.id, !group.active.enabled) },
                                                onToggleHidden = { viewModel.setHidden(group.active.id, !group.active.individuallyHidden) },
                                                onToggleExtHidden = { pkg ->
                                                    viewModel.setExtensionHidden(pkg, !group.active.extensionHidden)
                                                },
                                                onPickFolder = onPickFolder,
                                                onRemoveOpds = { removeFor = group.active },
                                                onLongClick = { openSourceWheel(group) },
                                            )
                                        }
                                    }
                                }
                            }
                            SourcesListLayout.CARDS -> {
                                val chunks = list.chunked(cardColumns)
                                chunks.forEachIndexed { idx, chunk ->
                                    item(key = "cards-$sectionKey-$idx") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Max)
                                                .padding(horizontal = Dimens.l, vertical = Dimens.xs),
                                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                        ) {
                                            chunk.forEach { group ->
                                                GroupedSourceCard(
                                                    group = group,
                                                    health = health[group.active.id],
                                                    checking = group.active.id in checkingSources,
                                                    editing = editing,
                                                    selected = group.active.id in selectedVisible,
                                                    onOpen = {
                                                        if (editing) toggleSelect(group.active.id) else onSelectGroup(group)
                                                    },
                                                    onSwitchLanguage = { variant ->
                                                        viewModel.switchGroupLanguage(group.groupKey, variant)
                                                    },
                                                    onPin = { viewModel.setPinned(group.active.id, !group.pinned) },
                                                    onCheckAvailability = { viewModel.checkSourceAvailability(group.active) },
                                                    onOpenBrowser = { url -> onDismiss(); onOpenWebView(url) },
                                                    onOpenSettings = { onDismiss(); onOpenSourceSettings(group.active.id) },
                                                    onToggleEnabled = { viewModel.setEnabled(group.active.id, !group.active.enabled) },
                                                    onToggleHidden = { viewModel.setHidden(group.active.id, !group.active.individuallyHidden) },
                                                    onToggleExtHidden = { pkg ->
                                                        viewModel.setExtensionHidden(pkg, !group.active.extensionHidden)
                                                    },
                                                    onPickFolder = onPickFolder,
                                                    onRemoveOpds = { removeFor = group.active },
                                                    onLongClick = { openSourceWheel(group) },
                                                    modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 136.dp),
                                                )
                                            }
                                            repeat(cardColumns - chunk.size) { Spacer(Modifier.weight(1f)) }
                                        }
                                    }
                                }
                            }
                            SourcesListLayout.GRID -> {
                                val chunks = list.chunked(gridColumns)
                                chunks.forEachIndexed { idx, chunk ->
                                    item(key = "grid-$sectionKey-$idx") {
                                        YomuCard(
                                            shape = sectionCardShape(idx, chunks.lastIndex),
                                            color = MaterialTheme.colorScheme.surfaceContainer,
                                            border = if (chunks.size == 1) yomuCardBorder() else null,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.s, vertical = Dimens.xs),
                                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                            ) {
                                                chunk.forEach { group ->
                                                    GroupedSourceTile(
                                                        group = group,
                                                        health = health[group.active.id],
                                                        checking = group.active.id in checkingSources,
                                                        editing = editing,
                                                        selected = group.active.id in selectedVisible,
                                                        onOpen = {
                                                            if (editing) toggleSelect(group.active.id) else onSelectGroup(group)
                                                        },
                                                        onMenu = { openSourceWheel(group) },
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                                repeat(gridColumns - chunk.size) { Spacer(Modifier.weight(1f)) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val firstSection = when {
                        pinned.isNotEmpty() -> "pinned"
                        recent.isNotEmpty() -> "recent"
                        activeOthers.isNotEmpty() -> "active"
                        disabledOrHidden.isNotEmpty() -> "more"
                        else -> null
                    }
                    @Composable
                    fun SourceSectionRow(title: String, count: Int, sectionKey: String, accentBadge: Boolean = false) {
                        if (sectionKey == firstSection) {
                            Row(
                                Modifier.fillMaxWidth().padding(top = Dimens.s, end = Dimens.m),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                YomuSectionHeader(
                                    title = title,
                                    count = count,
                                    accentBadge = accentBadge,
                                    modifier = Modifier.weight(1f),
                                )
                                val current = stringResource(sourcesLayout.labelRes())
                                CircleIconButton(
                                    icon = sourcesLayout.icon(),
                                    glyph = { LayoutGlyph(sourcesLayout) },
                                    contentDescription = stringResource(R.string.sources_change_layout),
                                    modifier = Modifier.semantics { stateDescription = current },
                                    size = 36.dp,
                                    onClick = {
                                        val modes = SourcesListLayout.entries
                                        viewModel.setSourcesLayout(modes[(sourcesLayout.ordinal + 1) % modes.size])
                                    },
                                )
                            }
                        } else {
                            YomuSectionHeader(
                                title = title,
                                count = count,
                                accentBadge = accentBadge,
                                modifier = Modifier.padding(top = Dimens.s),
                            )
                        }
                    }

                    if (pinned.isNotEmpty()) {
                        item(key = "h-pinned") {
                            SourceSectionRow(
                                title = stringResource(R.string.catalog_section_pinned),
                                count = pinned.size,
                                sectionKey = "pinned",
                                accentBadge = true,
                            )
                        }
                        groupEntries("pinned", pinned)
                    }
                    if (recent.isNotEmpty()) {
                        item(key = "h-recent") {
                            SourceSectionRow(
                                title = stringResource(R.string.sources_section_recent),
                                count = recent.size,
                                sectionKey = "recent",
                            )
                        }
                        groupEntries("recent", recent)
                    }
                    if (activeOthers.isNotEmpty()) {
                        item(key = "h-active") {
                            SourceSectionRow(
                                title = stringResource(R.string.sources_section_active),
                                count = activeOthers.size,
                                sectionKey = "active",
                            )
                        }
                        groupEntries("active", activeOthers)
                    }
                    if (disabledOrHidden.isNotEmpty()) {
                        item(key = "h-more") {
                            SourceSectionRow(
                                title = stringResource(R.string.sources_section_more),
                                count = disabledOrHidden.size,
                                sectionKey = "more",
                            )
                        }
                        groupEntries("more", disabledOrHidden)
                    }
                    if (!editing && query.isBlank() && removedBuiltIns.isNotEmpty()) {
                        item(key = "h-removed-builtins") {
                            YomuSectionHeader(
                                title = stringResource(R.string.source_removed_builtin_header),
                                count = removedBuiltIns.size,
                                actionLabel = if (removedBuiltIns.size > 1) stringResource(R.string.source_restore_all) else null,
                                onAction = if (removedBuiltIns.size > 1) {
                                    { viewModel.restoreAllBuiltInSources() }
                                } else null,
                                modifier = Modifier.padding(top = Dimens.s),
                            )
                        }
                        itemsIndexed(removedBuiltIns, key = { _, item -> "removed-builtin-${item.id}" }) { index, item ->
                            YomuCard(
                                shape = sectionCardShape(index, removedBuiltIns.lastIndex),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = if (removedBuiltIns.size == 1) yomuCardBorder() else null,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                            ) {
                                Column {
                                    if (index > 0) SheetRowDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .padding(horizontal = Dimens.l, vertical = Dimens.s),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.bodyLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val context = LocalContext.current
                                            Text(
                                                text = listOfNotNull(
                                                    contentLabel(context, item.content),
                                                    languageName(item.lang).takeIf { it.isNotBlank() },
                                                ).joinToString(" · "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        YomuTextButton(
                                            onClick = { viewModel.restoreBuiltInSource(item.id) },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) {
                                            Text(stringResource(R.string.source_restore_action))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        sheetWheel.state?.let { w ->
            RadialMenu(state = w, dragSelect = sheetWheel.dragSelect, onDismiss = sheetWheel::dismiss)
        }
    }

    if (showFilters) {
        SourceFilterSheet(
            filter = filter,
            sort = sort,
            onSort = { viewModel.setSourceSort(it) },
            onUpdate = { viewModel.updateSourceFilter(it) },
            onReset = {
                viewModel.resetSourceFilters()
                onShowFilters(false)
            },
            onUnhideAll = {
                viewModel.unhideAllSources()
                onShowFilters(false)
            },
            layout = sourcesLayout,
            onLayout = viewModel::setSourcesLayout,
            visibilityOptions = {
                if (state.allowAdultSearch) {
                    val conceal by viewModel.concealAdultTags.collectAsStateWithLifecycle(initialValue = true)
                    SheetRowDivider()
                    CheckRow(stringResource(R.string.catalog_hide_nsfw_in_feed), state.hideNsfwInFeed) {
                        viewModel.setHideNsfwInFeed(it)
                    }
                    if (state.hideNsfwInFeed) {
                        SheetRowDivider()
                        CheckRow(stringResource(R.string.conceal_adult_search_tags), conceal) {
                            viewModel.setConcealAdultTags(it)
                        }
                    }
                }
                if (installedAdultSourcesHidden) {
                    YomuTextButton(onClick = { viewModel.showInstalledAdultSources() }) {
                        Text(stringResource(R.string.catalog_show_installed_adult))
                    }
                }
            },
            onDismiss = { onShowFilters(false) },
        )
    }
    if (showLanguages) {
        SourceLanguagesSheet(
            all = allLangs,
            counts = languageCounts,
            selected = langs,
            onToggle = { viewModel.toggleLanguage(it) },
            onAll = { viewModel.clearLanguages() },
            onDefault = { viewModel.defaultLanguages() },
            onDismiss = { onShowLanguages(false) },
        )
    }
    removeFor?.let { s ->
        val messageRes = if (s.kind == SourceInfo.Kind.BUILT_IN) {
            R.string.source_remove_builtin_confirm
        } else {
            R.string.source_remove_confirm
        }
        ConfirmDialog(
            title = stringResource(R.string.source_remove),
            text = stringResource(messageRes, s.name),
            confirmLabel = stringResource(CoreR.string.delete),
            onConfirm = { viewModel.removeSource(s.id) },
            onDismiss = { removeFor = null },
            destructive = true,
        )
    }
    if (showBulk && selectedVisible.isNotEmpty()) {
        val selectedSources = groups.map { it.active }.filter { it.id in selectedVisible }
        SourceBulkActionsSheet(
            selectedCount = selectedVisible.size,
            selectedIds = selectedVisible,
            selectedSources = selectedSources,
            viewModel = viewModel,
            onApplied = { onClearSelection(); onShowBulk(false) },
            onDismiss = { onShowBulk(false) },
        )
    }
}

@Composable
private fun SourceActions(
    kind: String,
    setKind: (String) -> Unit,
    link: String,
    setLink: (String) -> Unit,
    onConnect: (String?, ConnectionMethod?) -> Unit,
    snackbar: SnackbarHostState,
    onOpenExtensions: () -> Unit,
    onPickFolder: () -> Unit,
    onOpenGuide: () -> Unit = {},
) {
    var novelOverride by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var packOverride by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val context = LocalContext.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val detected = remember(link) { SourceConnectionFlow.detectRepoLink(link) }
    val repository = kind == "repo" || (kind == "auto" && detected != null)
    val pack = packOverride ?: (detected?.kind == RepoLinkKind.CATALOG_PACK)
    val novel = if (pack) false else (novelOverride ?: (detected?.kind == RepoLinkKind.LNREADER))
    val method = when (kind) {
        "opds" -> ConnectionMethod.OPDS
        "audio" -> ConnectionMethod.AUDIO_LINK
        else -> null
    }
    var showRepository by rememberSaveable { mutableStateOf(false) }
    val address = detected?.url ?: link.trim()
    fun edit(value: String) {
        setLink(value)
        novelOverride = null
        packOverride = null
        showRepository = false
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.l).padding(bottom = Dimens.xs)) {
        SourceLinkField(
            link = link, onLinkChange = ::edit,
            onPasteClipboard = { readClipboardText(context)?.let(::edit) },
            onSubmitLink = {
                focus.clearFocus()
                if (repository) showRepository = true else onConnect(link.trim().ifEmpty { null }, method)
            },
            method = method,
            repository = repository,
            onPickFolder = onPickFolder,
            onOpenGuide = onOpenGuide,
            typeSelector = {
                YomuSegmentedTabs(
                    tabs = listOf(
                        YomuSegmentedTab("auto", stringResource(R.string.source_auto_detect)),
                        YomuSegmentedTab("repo", stringResource(R.string.source_repo)),
                        YomuSegmentedTab("opds", "OPDS"),
                        YomuSegmentedTab("audio", stringResource(R.string.connection_kind_audio)),
                    ),
                    selectedKey = kind,
                    onSelect = setKind,
                    contentPadding = PaddingValues(0.dp),
                )
            },
        )
        if (showRepository && repository && address.isNotBlank()) {
            val model = koinViewModel<ExtensionsViewModel>()
            val connected by model.connected.collectAsStateWithLifecycle()
            CatalogEventsEffect(model.events, snackbar)
            LaunchedEffect(connected) {
                if (connected != null) {
                    model.connected.value = null
                    edit("")
                    setKind("auto")
                    onOpenExtensions()
                }
            }
            fun dismiss() {
                showRepository = false
                model.dismissPreview()
                model.dismissLnPreview()
                model.dismissPackPreview()
            }
            LaunchedEffect(address, pack, novel) {
                when {
                    pack -> model.previewCatalogPack(address)
                    novel -> model.previewLnRepository(address)
                    else -> model.previewStore(address)
                }
            }
            YomuSheet(onDismiss = ::dismiss) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = Dimens.l)) {
                    SheetTitle(
                        stringResource(R.string.ext_add_repo),
                        subtitle = android.net.Uri.parse(address).host,
                    )
                    Box(Modifier.padding(horizontal = Dimens.l)) {
                        RepositoryEditor(
                            viewModel = model,
                            novelRepo = novel,
                            onNovelChange = { novelOverride = it },
                            onClose = ::dismiss,
                            sharedAddress = address,
                            packRepo = pack,
                            onPackChange = { packOverride = it },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SourcesMenu(
    expanded: Boolean,
    onRefresh: () -> Unit,
    onInstalled: () -> Unit,
    onAvailable: () -> Unit,
    onRepositories: () -> Unit,
    onInstallFile: () -> Unit,
    onEdit: (() -> Unit)?,
    onLanguages: () -> Unit,
    onDisplay: () -> Unit,
    onGuide: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    fun open(action: () -> Unit) {
        onDismiss()
        action()
    }
    YomuDropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        YomuMenuItem(stringResource(R.string.ext_refresh), { open(onRefresh) }, icon = ActionIcons.Refresh)
        YomuMenuItem(stringResource(R.string.ext_installed_tab), { open(onInstalled) }, icon = Icons.Filled.Extension)
        YomuMenuItem(stringResource(R.string.ext_available_tab), { open(onAvailable) }, icon = ActionIcons.Download)
        YomuMenuItem(stringResource(R.string.ext_repos_tab), { open(onRepositories) }, icon = Icons.Filled.Language)
        YomuMenuItem(stringResource(R.string.ext_install_file), { open(onInstallFile) }, icon = Icons.Outlined.FileOpen)
        SheetRowDivider()
        if (onGuide != null) {
            YomuMenuItem(stringResource(R.string.sources_guide_menu), { open(onGuide) }, icon = Icons.AutoMirrored.Outlined.HelpOutline)
        }
        YomuMenuItem(stringResource(R.string.source_filters_title), { open(onDisplay) }, icon = Icons.Filled.FilterList)
        YomuMenuItem(stringResource(R.string.sources_languages_chip), { open(onLanguages) }, icon = Icons.Filled.Translate)
        if (onEdit != null) {
            YomuMenuItem(stringResource(R.string.source_bulk_edit), { open(onEdit) }, icon = ActionIcons.Edit)
        }
    }
}

@Composable
private fun SourceBulkActionsSheet(
    selectedCount: Int,
    selectedIds: Set<Long>,
    selectedSources: List<SourceInfo>,
    viewModel: CatalogSmartFeedViewModel,
    onApplied: () -> Unit,
    onDismiss: () -> Unit,
) {
    YomuSheet(onDismiss = onDismiss) {
        SheetTitle(stringResource(R.string.source_bulk_title, selectedCount))
        val actions = buildList<@Composable () -> Unit> {
            add {
                SheetAction(Icons.Filled.PushPin, stringResource(R.string.source_bulk_pin)) {
                    viewModel.setPinned(selectedIds, true); onApplied()
                }
            }
            add {
                SheetAction(Icons.Outlined.PushPin, stringResource(R.string.source_bulk_unpin)) {
                    viewModel.setPinned(selectedIds, false); onApplied()
                }
            }
            add {
                SheetAction(Icons.Outlined.CheckCircle, stringResource(R.string.source_bulk_enable)) {
                    viewModel.setEnabled(selectedIds, true); onApplied()
                }
            }
            add {
                SheetAction(Icons.Outlined.Block, stringResource(R.string.source_bulk_disable)) {
                    viewModel.setEnabled(selectedIds, false); onApplied()
                }
            }
            add {
                SheetAction(Icons.Outlined.VisibilityOff, stringResource(R.string.source_bulk_hide)) {
                    viewModel.setHidden(selectedIds, true); onApplied()
                }
            }
            val individuallyHidden = selectedSources.filter { it.individuallyHidden }.map { it.id }
            if (individuallyHidden.isNotEmpty()) {
                add {
                    SheetAction(Icons.Outlined.Visibility, stringResource(R.string.source_bulk_show)) {
                        viewModel.setHidden(individuallyHidden, false); onApplied()
                    }
                }
            }
            val hiddenPackages = selectedSources.filter { it.extensionHidden }.mapNotNull { it.extensionPkg }.toSet()
            if (hiddenPackages.isNotEmpty()) {
                add {
                    SheetAction(Icons.Outlined.Visibility, stringResource(R.string.source_bulk_show_extensions)) {
                        viewModel.setExtensionsHidden(hiddenPackages, false); onApplied()
                    }
                }
            }
            val extensionsToHide = selectedSources.filterNot { it.extensionHidden }.mapNotNull { it.extensionPkg }.toSet()
            if (extensionsToHide.isNotEmpty()) {
                add {
                    SheetAction(Icons.Outlined.VisibilityOff, stringResource(R.string.source_bulk_hide_extensions)) {
                        viewModel.setExtensionsHidden(extensionsToHide, true); onApplied()
                    }
                }
            }
        }
        SettingsGroup {
            actions.forEachIndexed { idx, row ->
                if (idx > 0) SheetRowDivider()
                row()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SourceScopeFilterSheet(
    draftFilters: FilterList,
    draftVersion: Int,
    draftEpoch: Int,
    filtersLoading: Boolean,
    templates: List<FilterTemplate>,
    onDraftChanged: () -> Unit,
    onResetDraft: () -> Unit,
    onReloadDraft: () -> Unit,
    libraryRule: SearchRule,
    coverRule: SearchRule,
    onApply: (SearchRule, SearchRule) -> Unit,
    onSaveTemplate: (String) -> Unit,
    onApplyTemplate: (String) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var library by rememberSaveable { mutableStateOf(libraryRule) }
    var covers by rememberSaveable { mutableStateOf(coverRule) }
    var tagQuery by rememberSaveable(draftEpoch) { mutableStateOf("") }
    val searchable = remember(draftEpoch, draftFilters) {
        SourceFilterSchemaMapper.matchingTagPaths(draftFilters, "").size > 1
    }
    val scroll = rememberScrollState()
    LaunchedEffect(tagQuery, draftEpoch) { scroll.scrollTo(0) }
    var savingTemplate by rememberSaveable { mutableStateOf(false) }

    YomuSheet(onDismiss = onDismiss) {
        val heightLimit = LocalConfiguration.current.screenHeightDp.dp * 0.85f
        Column(Modifier.fillMaxWidth().heightIn(max = heightLimit)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = Dimens.l),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Box(Modifier.weight(1f)) { SheetTitle(stringResource(R.string.filters)) }
                YomuTextButton(onClick = {
                    library = SearchRule.OFF
                    covers = SearchRule.OFF
                    if (draftFilters.isNotEmpty()) onResetDraft()
                }) {
                    Icon(Icons.Outlined.RestartAlt, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.filters_reset), Modifier.padding(start = Dimens.xs))
                }
                if (draftFilters.isNotEmpty()) GlassIconButton(onClick = { savingTemplate = true }) {
                    Icon(ActionIcons.Add, stringResource(R.string.filter_template_save))
                }
            }

            if (searchable) {
                SearchField(
                    query = tagQuery,
                    onQueryChange = { tagQuery = it },
                    placeholder = stringResource(R.string.catalog_filter_search_tags),
                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                )
            }

            FilterSheetBody(stringResource(R.string.filters_apply), { onApply(library, covers) }, scroll) {
                Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s)) {
                    if (tagQuery.isBlank()) {
                        SearchGroup(R.string.search_results_group) {
                            SearchRuleTabs(R.string.search_library_group, R.string.catalog_all, R.string.search_hide, R.string.search_only, library) { library = it }
                            SearchRuleTabs(R.string.search_cover_group, R.string.catalog_all, R.string.search_with, R.string.search_without, covers) { covers = it }
                        }
                    }
                    if (templates.isNotEmpty() && tagQuery.isBlank()) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                            templates.forEach { template ->
                                SourceSavedPill(
                                    template.name,
                                    stringResource(R.string.filter_template_delete, template.name),
                                    onPick = { onApplyTemplate(template.name) },
                                    onRemove = { onDeleteTemplate(template.name) },
                                )
                            }
                        }
                    }
                    if (tagQuery.isNotBlank()) {
                        val matches = remember(draftFilters, draftVersion, tagQuery) {
                            SourceFilterSchemaMapper.matchingTagPaths(draftFilters, tagQuery)
                        }
                        if (matches.isEmpty()) {
                            EmptyState(
                                title = stringResource(R.string.filters_nothing_found),
                                icon = ActionIcons.Search,
                                modifier = Modifier.fillMaxWidth().padding(top = Dimens.l),
                            )
                        } else {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                            ) {
                                matches.forEach { tag ->
                                    TagPill(
                                        label = tag.name,
                                        selected = tag.state != Filter.TriState.IGNORE,
                                        excluded = tag.state == Filter.TriState.EXCLUDE,
                                        onClick = {
                                            if (SourceFilterSchemaMapper.cycleQuickTag(draftFilters, tag.path)) onDraftChanged()
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        SourceFiltersContent(
                            filters = draftFilters,
                            version = draftEpoch,
                            onChanged = onDraftChanged,
                            loading = filtersLoading,
                            onReload = onReloadDraft,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    if (savingTemplate) {
        TextInputDialog(
            title = stringResource(R.string.filter_template_save_title),
            onConfirm = { name -> if (name.isNotBlank()) onSaveTemplate(name) },
            onDismiss = { savingTemplate = false },
        )
    }
}

@Composable
internal fun RecentHistorySheet(
    history: List<HistoryEntry>,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onRemoveSelected: (Collection<Long>) -> Unit,
    onMarkRead: (Collection<Long>, Boolean) -> Unit,
    onDownload: (Collection<Long>) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(HistoryFilter()) }
    val shown = remember(history, filter) { history.filter { filter.matches(it.toViewItem()) } }

    YomuSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            SheetTitle(stringResource(R.string.catalog_tab_history))
            FeedTab(
                entries = shown,
                emptyTitle = stringResource(R.string.history_empty),
                emptyIcon = Icons.Outlined.History,
                header = { hasEntries ->
                    if (history.isNotEmpty()) {
                        YomuTextButton(onClick = { confirmClear = true }, modifier = Modifier.padding(horizontal = Dimens.s)) {
                            Icon(Icons.Filled.DeleteSweep, null)
                            Text(stringResource(R.string.history_clear), Modifier.padding(start = Dimens.s))
                        }
                    }
                    if (hasEntries) HistoryFilterRow(filter) { filter = it }
                },
                onClick = { onDismiss(); onReadChapter(it.chapter.id) },
                onOpenTitle = { onDismiss(); onOpenTitle(it.chapter.entryId) },
                onRemove = { onRemove(it.chapter.id) },
                onMarkRead = onMarkRead,
                onDownload = onDownload,
                onRemoveSelected = onRemoveSelected,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.history_clear),
            text = stringResource(R.string.history_clear_confirm),
            confirmLabel = stringResource(CoreR.string.clear),
            onConfirm = onClearAll,
            onDismiss = { confirmClear = false },
            destructive = true,
        )
    }
}

@Composable
internal fun UpdatesSheet(
    updates: List<HistoryEntry>,
    isChecking: Boolean,
    onCheckUpdates: () -> Unit,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    onMarkRead: (Collection<Long>, Boolean) -> Unit,
    onDownload: (Collection<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var filter by remember { mutableStateOf(HistoryFilter()) }
    val shown = remember(updates, filter) { updates.filter { filter.matches(it.toViewItem()) } }

    YomuSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            SheetTitle(stringResource(R.string.catalog_tab_updates))
            FeedTab(
                entries = shown,
                emptyTitle = stringResource(R.string.updates_empty),
                emptyIcon = Icons.Outlined.NewReleases,
                header = { hasEntries ->
                    YomuSecondaryButton(
                        onClick = onCheckUpdates,
                        enabled = !isChecking,
                        modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                    ) {
                        if (isChecking) {
                            ExpressiveLoadingIndicator(Modifier.size(16.dp))
                        } else {
                            Icon(ActionIcons.Refresh, null)
                        }
                        Text(stringResource(R.string.catalog_check_updates), Modifier.padding(start = Dimens.s))
                    }
                    if (hasEntries) HistoryFilterRow(filter) { filter = it }
                },
                onClick = { onDismiss(); onReadChapter(it.chapter.id) },
                onOpenTitle = { onDismiss(); onOpenTitle(it.chapter.entryId) },
                onRemove = null,
                onMarkRead = onMarkRead,
                onDownload = onDownload,
                onRemoveSelected = null,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}
