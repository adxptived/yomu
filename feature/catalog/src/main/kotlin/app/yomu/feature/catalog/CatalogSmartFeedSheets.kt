package app.yomu.feature.catalog

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.VisibilityOff
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.ExpandVisibility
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import app.yomu.core.ui.components.GlassButton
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
import app.yomu.core.ui.components.YomuSwitch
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
    onSelectGroup: (GroupedSource) -> Unit,
    onAddSource: () -> Unit,
    onPickFolder: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenRepositories: () -> Unit,
    onOpenWebView: (String) -> Unit,
    onOpenSourceSettings: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val query by viewModel.sourceQuery.collectAsStateWithLifecycle()
    val sort by viewModel.sourceSort.collectAsStateWithLifecycle()
    val filter by viewModel.sourceFilter.collectAsStateWithLifecycle()
    val langs by viewModel.languages.collectAsStateWithLifecycle()
    val allLangs by viewModel.allLanguages.collectAsStateWithLifecycle()
    val languageCounts by viewModel.languageCounts.collectAsStateWithLifecycle()
    val health by viewModel.health.collectAsStateWithLifecycle()
    val checkingSources by viewModel.checkingSources.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshingSources.collectAsStateWithLifecycle()
    val sourcesLayout by viewModel.sourcesLayout.collectAsStateWithLifecycle()
    val installedAdultSourcesHidden by viewModel.installedAdultSourcesHidden.collectAsStateWithLifecycle()

    var editing by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulk by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var showLanguages by remember { mutableStateOf(false) }
    var removeFor by remember { mutableStateOf<SourceInfo?>(null) }

    val groups = state.allGroups
    val visibleIds = remember(groups) { groups.mapTo(HashSet()) { it.active.id } }
    val selectedVisible = remember(selected, visibleIds) { selected.intersect(visibleIds) }
    BackHandler(enabled = editing && !showBulk) { editing = false }
    LaunchedEffect(visibleIds) {
        selected = selected.intersect(visibleIds)
        if (selected.isEmpty()) showBulk = false
    }
    LaunchedEffect(editing) {
        if (!editing) {
            selected = emptySet()
            showBulk = false
        }
    }
    fun toggleSelect(id: Long) {
        selected = if (id in selected) selected - id else selected + id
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
            if (s.hasSettings) {
                add(
                    RadialAction(Icons.Outlined.Tune, wheelSettings, shortLabel = wheelSettingsShort) {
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
                    RadialAction(Icons.Filled.Refresh, wheelCheck, shortLabel = wheelCheckShort) {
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
            if (s.kind == SourceInfo.Kind.OPDS) {
                add(
                    RadialAction(
                        Icons.Filled.Delete,
                        wheelRemove,
                        destructive = true,
                        shortLabel = wheelRemoveShort,
                    ) { removeFor = s },
                )
            }
        }
        sheetWheel.open(actions, group.title)
    }

    val header = rememberCatalogHeader(editing)
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var focusSearch by remember { mutableStateOf(false) }
    val searching = WindowInsets.ime.getBottom(LocalDensity.current) > 0 || query.isNotBlank()
    val backdrop = rememberHazeState()
    val density = LocalDensity.current
    var headerHeight by remember(density) { mutableStateOf(0.dp) }
    var showMenu by remember { mutableStateOf(false) }
    val canSwipe = !editing && !searching && !showMenu && !showFilters && !showLanguages
    CatalogGestureBox(
        modifier = Modifier.fillMaxSize().radialHost(sheetWheel),
        header = header,
        managing = true,
        enabled = canSwipe,
        onSwitch = onDismiss,
    ) {
        Column(Modifier.fillMaxSize().hazeSource(backdrop)) {
            if (!state.ready) {
                SkeletonList(Modifier.fillMaxWidth().padding(top = headerHeight).weight(1f))
                return@Column
            }
            val pinned = remember(groups) { groups.filter { it.pinned } }
            val activeOthers = remember(groups) { groups.filter { !it.pinned && it.active.enabled && !it.active.hidden } }
            val disabledOrHidden = remember(groups) { groups.filter { !it.pinned && (!it.active.enabled || it.active.hidden) } }

            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = { if (!editing) viewModel.refreshSources() },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = headerHeight + Dimens.s,
                        bottom = app.yomu.core.ui.components.navBarBottomPadding(Dimens.l),
                    ),
                ) {
                    if (!editing && query.isBlank()) {
                        item(key = "add-sources") {
                            SourceActions(
                                extensionUpdates = state.extensionUpdates,
                                onAddLink = onAddSource,
                                onOpenExtensions = onOpenExtensions,
                                onOpenRepositories = onOpenRepositories,
                                onPickFolder = onPickFolder,
                            )
                        }
                    }
                    item(key = "source-visibility") {
                        var showAdultControls by rememberSaveable { mutableStateOf(false) }
                        Column(verticalArrangement = Arrangement.spacedBy(Dimens.xxs)) {
                            SourceExcludedNoticeRow(
                                listing = listingCompat,
                                searching = query.isNotBlank(),
                                onToggleExcluded = { viewModel.showExcludedSources(!state.showingExcludedGroups) },
                            )

                            if (!editing && state.allowAdultSearch) {
                                val conceal by viewModel.concealAdultTags.collectAsStateWithLifecycle(initialValue = true)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 40.dp)
                                        .clickable { showAdultControls = !showAdultControls }
                                        .padding(horizontal = Dimens.l, vertical = Dimens.xxs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                ) {
                                    Icon(
                                        Icons.Outlined.VisibilityOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = stringResource(R.string.ext_nsfw),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = if (state.hideNsfwInFeed) {
                                            stringResource(R.string.source_hidden)
                                        } else {
                                            stringResource(R.string.source_show_all)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                    )
                                    Icon(
                                        if (showAdultControls) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ExpandVisibility(showAdultControls) {
                                    Column(Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xxs)) {
                                        YomuCard(Modifier.fillMaxWidth()) {
                                            Column {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = Dimens.touch)
                                                        .clickable { viewModel.setHideNsfwInFeed(!state.hideNsfwInFeed) }
                                                        .padding(horizontal = Dimens.m, vertical = Dimens.xs),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.catalog_hide_nsfw_in_feed),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    YomuSwitch(
                                                        checked = state.hideNsfwInFeed,
                                                        onCheckedChange = { viewModel.setHideNsfwInFeed(it) },
                                                    )
                                                }
                                                if (state.hideNsfwInFeed) {
                                                    Row(
                                                        Modifier.fillMaxWidth().heightIn(min = Dimens.touch)
                                                            .clickable { viewModel.setConcealAdultTags(!conceal) }
                                                            .padding(horizontal = Dimens.m, vertical = Dimens.xs),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        Text(stringResource(R.string.conceal_adult_search_tags), Modifier.weight(1f).padding(end = Dimens.m), style = MaterialTheme.typography.bodyMedium)
                                                        YomuSwitch(checked = conceal, onCheckedChange = { viewModel.setConcealAdultTags(it) })
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (!editing && installedAdultSourcesHidden) {
                                TextButton(
                                    onClick = { viewModel.showInstalledAdultSources() },
                                    modifier = Modifier.padding(horizontal = Dimens.l),
                                ) {
                                    Text(stringResource(R.string.catalog_show_installed_adult))
                                }
                            }
                        }
                    }
                    if (!editing && groups.isNotEmpty()) {
                        item(key = "source-layout") {
                            SourcesLayoutSwitcher(
                                layout = sourcesLayout,
                                onSelect = viewModel::setSourcesLayout,
                                modifier = Modifier.padding(top = Dimens.xs),
                            )
                        }
                    }
                    if (groups.isEmpty() && query.isNotEmpty()) {
                        item(key = "not-found") {
                            EmptyState(
                                title = stringResource(R.string.sources_not_found, query),
                                icon = Icons.Filled.Search,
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

                    if (pinned.isNotEmpty()) {
                        item(key = "h-pinned") {
                            YomuSectionHeader(
                                title = stringResource(R.string.catalog_section_pinned),
                                count = pinned.size,
                                accentBadge = true,
                                modifier = Modifier.padding(top = Dimens.s),
                            )
                        }
                        groupEntries("pinned", pinned)
                    }
                    if (activeOthers.isNotEmpty()) {
                        item(key = "h-active") {
                            YomuSectionHeader(
                                title = stringResource(R.string.sources_section_active),
                                count = activeOthers.size,
                                modifier = Modifier.padding(top = Dimens.s),
                            )
                        }
                        groupEntries("active", activeOthers)
                    }
                    if (disabledOrHidden.isNotEmpty()) {
                        item(key = "h-more") {
                            YomuSectionHeader(
                                title = stringResource(R.string.sources_section_more),
                                count = disabledOrHidden.size,
                                modifier = Modifier.padding(top = Dimens.s),
                            )
                        }
                        groupEntries("more", disabledOrHidden)
                    }
                }
            }
        }
        GlassTopBarBackground(backdrop, Modifier.align(Alignment.TopCenter)) {
            Column(
                Modifier.fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .onSizeChanged { size ->
                        // Keep the list anchored while the floating search field changes size.
                        headerHeight = maxOf(headerHeight, with(density) { size.height.toDp() })
                    }
                    .statusBarsPadding()
                    .padding(bottom = 8.dp),
            ) {
                CatalogHeaderRows(
                    managing = true,
                    updates = state.extensionUpdates,
                    compact = header.compact && !editing && !searching,
                    showTabs = true,
                    swipeEnabled = canSwipe,
                    onSwitch = onDismiss,
                ) { collapsed, hintModifier ->
                    LaunchedEffect(focusSearch, collapsed) {
                        if (focusSearch && !collapsed) {
                            searchFocus.requestFocus()
                            focusSearch = false
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(end = Dimens.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        if (collapsed) {
                            GlassIconButton(onClick = { header.expand(); focusSearch = true }) {
                                Icon(Icons.Filled.Search, stringResource(R.string.sources_search_hint))
                            }
                        } else SearchField(
                            query = query,
                            onQueryChange = { viewModel.sourceQuery.value = it },
                            placeholder = stringResource(R.string.sources_search_hint),
                            placeholderModifier = hintModifier,
                            modifier = Modifier.weight(1f),
                            focusRequester = searchFocus,
                        )
                        CatalogFilterButton(filter.activeCount) {
                            viewModel.showExcludedSources(false)
                            showFilters = true
                        }
                        Box {
                            GlassIconButton(
                                onClick = { if (editing) editing = false else showMenu = true },
                                modifier = Modifier.testTag("sources-more-button"),
                            ) {
                                Icon(
                                    if (editing) Icons.Filled.Check else Icons.Filled.MoreVert,
                                    stringResource(if (editing) R.string.source_bulk_done else CoreR.string.more),
                                )
                            }
                            YomuDropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                SourcesListLayout.entries.forEach { mode ->
                                    YomuMenuItem(
                                        text = stringResource(mode.labelRes()),
                                        icon = mode.icon(),
                                        selected = sourcesLayout == mode,
                                        onClick = { showMenu = false; viewModel.setSourcesLayout(mode) },
                                    )
                                }
                                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                                if (groups.isNotEmpty()) {
                                    YomuMenuItem(
                                        text = stringResource(R.string.source_bulk_edit),
                                        icon = Icons.Outlined.Edit,
                                        onClick = { showMenu = false; editing = true },
                                    )
                                }
                                YomuMenuItem(
                                    text = stringResource(R.string.sources_languages_chip),
                                    icon = Icons.Filled.Translate,
                                    onClick = { showMenu = false; showLanguages = true },
                                )
                            }
                        }
                    }
                }
                SourceActiveFilterChips(
                    filter = filter,
                    showingExcluded = listingCompat.showingExcluded,
                    includeContent = true,
                    onUpdate = { viewModel.updateSourceFilter(it) },
                )
                if (editing && groups.isNotEmpty()) {
                    SourceBulkBar(
                        selected = selectedVisible.size,
                        onSelectAll = { selected = visibleIds },
                        onClear = { selected = emptySet() },
                        onActions = { showBulk = true },
                    )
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
                showFilters = false
            },
            onUnhideAll = {
                viewModel.unhideAllSources()
                showFilters = false
            },
            layout = sourcesLayout,
            onLayout = viewModel::setSourcesLayout,
            onDismiss = { showFilters = false },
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
            onDismiss = { showLanguages = false },
        )
    }
    removeFor?.let { s ->
        ConfirmDialog(
            title = stringResource(R.string.source_remove),
            text = stringResource(R.string.source_remove_confirm, s.name),
            confirmLabel = stringResource(CoreR.string.delete),
            onConfirm = { viewModel.removeOpds(s.id) },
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
            onApplied = { selected = emptySet(); showBulk = false },
            onDismiss = { showBulk = false },
        )
    }
}

@Composable
private fun SourceActions(
    extensionUpdates: Int,
    onAddLink: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenRepositories: () -> Unit,
    onPickFolder: () -> Unit,
) {
    val extLabel = stringResource(R.string.ext_title)
    LazyRow(
        Modifier.fillMaxWidth().padding(vertical = Dimens.xxs),
        contentPadding = PaddingValues(horizontal = Dimens.l),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "add-link") {
            SourceAction(Icons.Filled.Add, stringResource(R.string.sources_quick_add_link), onAddLink)
        }
        item(key = "extensions") {
            SourceAction(
                Icons.Filled.Extension,
                if (extensionUpdates > 0) "$extLabel · $extensionUpdates" else extLabel,
                onOpenExtensions,
            )
        }
        item(key = "repos") {
            SourceAction(Icons.Outlined.Public, stringResource(R.string.ext_repos_tab), onOpenRepositories)
        }
        item(key = "folder") {
            SourceAction(Icons.Filled.Folder, stringResource(R.string.sources_quick_add_folder), onPickFolder)
        }
    }
}

@Composable
private fun SourceAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
        GlassPill(onClick = onClick, modifier = modifier) {
            Row(
                Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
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
    onApply: () -> Unit,
    onSaveTemplate: (String) -> Unit,
    onApplyTemplate: (String) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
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
                TextButton(onClick = onResetDraft) {
                    Icon(Icons.Outlined.RestartAlt, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.filters_reset), Modifier.padding(start = Dimens.xs))
                }
                GlassIconButton(onClick = { savingTemplate = true }) {
                    Icon(Icons.Filled.Add, stringResource(R.string.filter_template_save))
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

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = Dimens.l, vertical = Dimens.s),
            ) {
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
                            icon = Icons.Filled.Search,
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
            GlassButton(
                accent = true,
                onClick = onApply,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
            ) {
                Text(stringResource(R.string.filters_apply))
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
                        TextButton(onClick = { confirmClear = true }, modifier = Modifier.padding(horizontal = Dimens.s)) {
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
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Refresh, null)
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
