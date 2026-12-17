package app.yomu.feature.catalog

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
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
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.CircleIconButton
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.PulseClickable
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetAction
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuInputChip
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.components.yomuCardBorder
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.catalog.HistoryEntry
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceInfo
import app.yomu.data.source.SourceManager
import app.yomu.domain.catalog.HistoryFilter
import app.yomu.domain.catalog.NsfwFilter
import app.yomu.domain.catalog.SourceListFilter
import app.yomu.source.Filter
import app.yomu.source.FilterList
import app.yomu.source.SourceContent

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun SourcesManagerSheet(
    state: CatalogSmartFeedUiState,
    viewModel: CatalogSmartFeedViewModel,
    onSelectGroup: (GroupedSource) -> Unit,
    onAddSource: () -> Unit,
    onPickFolder: () -> Unit,
    onOpenExtensions: () -> Unit,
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
    val grid by viewModel.sourceGrid.collectAsStateWithLifecycle()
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
    val columns = remember(configuration.screenWidthDp, configuration.fontScale) {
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

    YomuSheet(onDismiss = onDismiss) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.88f).radialHost(sheetWheel)) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = Dimens.m),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Box(Modifier.weight(1f)) {
                        SheetTitle(stringResource(R.string.catalog_sources_manage_title))
                    }
                    if (!editing) {
                        CircleIconButton(
                            icon = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.connection_title),
                            onClick = { onDismiss(); onAddSource() },
                        )
                    }
                    if (editing || groups.isNotEmpty()) {
                        CircleIconButton(
                            icon = if (editing) Icons.Filled.Check else Icons.Outlined.Edit,
                            contentDescription = stringResource(if (editing) R.string.source_bulk_done else R.string.source_bulk_edit),
                            onClick = { editing = !editing },
                        )
                    }
                    if (!editing && groups.isNotEmpty()) {
                        CircleIconButton(
                            icon = if (grid) Icons.AutoMirrored.Outlined.ViewList else Icons.Filled.GridView,
                            contentDescription = stringResource(if (grid) R.string.sources_show_list else R.string.sources_show_grid),
                            onClick = { viewModel.setSourceGrid(!grid) },
                        )
                    }
                }

                if (!state.ready) {
                    SkeletonList(Modifier.fillMaxWidth().weight(1f))
                    return@Column
                }

                SearchField(
                    query = query,
                    onQueryChange = { viewModel.sourceQuery.value = it },
                    placeholder = stringResource(R.string.sources_search_hint),
                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                )

                if (!editing) {
                    QuickAddActionsStrip(
                        extensionUpdates = state.extensionUpdates,
                        onAddLink = { onDismiss(); onAddSource() },
                        onOpenExtensions = { onDismiss(); onOpenExtensions() },
                        onPickFolder = onPickFolder,
                    )
                }

                InlineSourceFiltersStrip(
                    filter = filter,
                    langs = langs,
                    onUpdate = { viewModel.updateSourceFilter(it) },
                    onOpenLanguages = { viewModel.showExcludedSources(false); showLanguages = true },
                    onOpenFilters = { viewModel.showExcludedSources(false); showFilters = true },
                )

                SourceActiveFilterChips(
                    filter = filter,
                    showingExcluded = listingCompat.showingExcluded,
                    includeContent = false,
                    onUpdate = { viewModel.updateSourceFilter(it) },
                )

                SourceExcludedNoticeRow(
                    listing = listingCompat,
                    searching = query.isNotBlank(),
                    onToggleExcluded = { viewModel.showExcludedSources(!state.showingExcludedGroups) },
                )

                if (!editing && state.canToggleNsfwInFeed) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = Dimens.touch)
                            .clickable { viewModel.setHideNsfwInFeed(!state.hideNsfwInFeed) }
                            .padding(horizontal = Dimens.l, vertical = Dimens.xs),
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
                }

                if (!editing && installedAdultSourcesHidden) {
                    TextButton(
                        onClick = { viewModel.showInstalledAdultSources() },
                        modifier = Modifier.padding(horizontal = Dimens.l),
                    ) {
                        Text(stringResource(R.string.catalog_show_installed_adult))
                    }
                }

                if (editing && groups.isNotEmpty()) {
                    SourceBulkBar(
                        selected = selectedVisible.size,
                        onSelectAll = { selected = visibleIds },
                        onClear = { selected = emptySet() },
                        onActions = { showBulk = true },
                    )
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
                        contentPadding = PaddingValues(bottom = Dimens.l),
                    ) {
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
                                    onAction = { onDismiss(); onOpenExtensions() },
                                )
                            }
                        }

                        fun LazyListScope.groupEntries(sectionKey: String, list: List<GroupedSource>) {
                            if (!grid) {
                                itemsIndexed(list, key = { _, g -> "$sectionKey-${g.groupKey}" }) { index, group ->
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
                            } else {
                                val chunks = list.chunked(columns)
                                chunks.forEachIndexed { idx, chunk ->
                                    item(key = "g-$sectionKey-$idx") {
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
                                                repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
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
            sheetWheel.state?.let { w ->
                RadialMenu(state = w, dragSelect = sheetWheel.dragSelect, onDismiss = sheetWheel::dismiss)
            }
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
private fun QuickAddActionsStrip(
    extensionUpdates: Int,
    onAddLink: () -> Unit,
    onOpenExtensions: () -> Unit,
    onPickFolder: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Dimens.l, vertical = Dimens.xs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QuickActionStripPill(
            icon = Icons.Filled.Add,
            label = stringResource(R.string.sources_quick_add_link),
            onClick = onAddLink,
        )
        GlassPill(onClick = onOpenExtensions) {
            Row(
                modifier = Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BadgedBox(
                    badge = {
                        if (extensionUpdates > 0) {
                            Badge(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ) {
                                Text(extensionUpdates.coerceAtMost(99).toString())
                            }
                        }
                    },
                ) {
                    Icon(Icons.Filled.Extension, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                }
                Text(stringResource(R.string.sources_quick_add_extensions), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
        QuickActionStripPill(
            icon = Icons.Filled.Folder,
            label = stringResource(R.string.sources_quick_add_folder),
            onClick = onPickFolder,
        )
    }
}

@Composable
private fun QuickActionStripPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    GlassPill(onClick = onClick) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun InlineSourceFiltersStrip(
    filter: SourceListFilter,
    langs: Set<String>,
    onUpdate: ((SourceListFilter) -> SourceListFilter) -> Unit,
    onOpenLanguages: () -> Unit,
    onOpenFilters: () -> Unit,
) {
    val context = LocalContext.current
    val allLanguages = SourceManager.ALL_LANGUAGES in langs || langs.isEmpty()
    val extraFilterCount = listOf(
        filter.kinds.isNotEmpty(),
        filter.nsfw != NsfwFilter.ALL,
        filter.pinnedOnly,
        filter.hideDisabled,
        filter.hideUnstable,
        filter.showHidden,
    ).count { it }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Dimens.l, end = Dimens.m, top = Dimens.xxs, bottom = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val allSelected = filter.content.isEmpty()
            YomuFilterChip(
                selected = allSelected,
                onClick = { onUpdate { it.copy(content = emptySet()) } },
                label = { Text(stringResource(R.string.content_all)) },
            )
            SourceContent.entries.forEach { content ->
                val label = if (content == SourceContent.AUDIO) {
                    stringResource(R.string.catalog_type_audio)
                } else {
                    contentLabel(context, content)
                }
                YomuFilterChip(
                    selected = content.name in filter.content,
                    onClick = { onUpdate { it.copy(content = it.content.toggled(content.name)) } },
                    label = { Text(label) },
                )
            }
            GlassPill(
                onClick = onOpenLanguages,
                selected = !allLanguages,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Dimens.m, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (allLanguages) stringResource(R.string.sources_languages_chip) else languagesSummary(langs),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 140.dp),
                    )
                }
            }
        }
        GlassIconButton(onClick = onOpenFilters) {
            BadgedBox(
                badge = {
                    if (extraFilterCount > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Text(extraFilterCount.toString())
                        }
                    }
                },
            ) {
                Icon(Icons.Filled.FilterList, contentDescription = stringResource(R.string.source_filters))
            }
        }
    }
}

private fun sectionCardShape(index: Int, lastIndex: Int): Shape {
    val top = if (index == 0) 24.dp else 0.dp
    val bottom = if (index == lastIndex) 24.dp else 0.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupedSourceRow(
    group: GroupedSource,
    health: SourceHealth?,
    checking: Boolean,
    editing: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onSwitchLanguage: (SourceInfo) -> Unit,
    onPin: () -> Unit,
    onCheckAvailability: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleEnabled: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleExtHidden: (String) -> Unit,
    onPickFolder: () -> Unit,
    onRemoveOpds: () -> Unit,
    onLongClick: () -> Unit,
) {
    val s = group.active
    val details = listOfNotNull(
        if (group.variants.size <= 1) {
            s.lang.takeIf { it.isNotBlank() && s.kind != SourceInfo.Kind.LOCAL }?.let { langLabel(it, single = true) }
        } else {
            pluralStringResource(R.plurals.catalog_source_languages_count, group.variants.size, group.variants.size)
        },
        if (!s.enabled) stringResource(R.string.source_disabled) else null,
        if (s.hidden) stringResource(R.string.source_hidden) else null,
    )
    val lastError = health?.lastError
    val warning = when {
        checking -> null
        lastError != null -> errorMessage(lastError)
        health?.slow == true -> stringResource(R.string.source_slow)
        else -> null
    }
    val availability = when {
        checking -> stringResource(R.string.source_check_running)
        s.kind != SourceInfo.Kind.LOCAL && warning == null && (health?.lastSuccessAt ?: 0L) > 0L ->
            stringResource(R.string.source_responding)
        else -> null
    }
    val subtitle = (details + listOfNotNull(availability)).joinToString(" · ")
    val errorColor = MaterialTheme.colorScheme.error
    val slowColor = MaterialTheme.colorScheme.tertiary
    var langMenuOpen by remember { mutableStateOf(false) }
    var rowMenuOpen by remember(s.id) { mutableStateOf(false) }

    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                Text(
                    text = group.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f, fill = false),
                )
                when {
                    checking -> CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                    lastError != null -> Box(Modifier.size(8.dp).clip(CircleShape).background(errorColor))
                    health?.slow == true -> Box(Modifier.size(8.dp).clip(CircleShape).background(slowColor))
                }
            }
        },
        supportingContent = {
            Column(Modifier.padding(top = Dimens.xs), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    SourceContentBadge(s)
                    if (s.kind != SourceInfo.Kind.LOCAL && s.lang.isNotBlank() && group.variants.size <= 1) {
                        SourceBadge(
                            shortLanguageCode(s.lang),
                            MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    SourceKindBadge(s.kind)
                    if (group.isNsfw) {
                        SourceBadge(
                            stringResource(R.string.ext_nsfw),
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                if (subtitle.isNotEmpty() || warning != null) {
                    Text(
                        buildAnnotatedString {
                            append(subtitle)
                            if (warning != null) {
                                if (subtitle.isNotEmpty()) append(" · ")
                                withStyle(SpanStyle(color = errorColor)) { append(warning) }
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        leadingContent = { SourceIcon(s) },
        trailingContent = {
            if (editing) {
                YomuCheckbox(checked = selected, onCheckedChange = null)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (group.variants.size > 1) {
                        Box {
                            YomuAssistChip(
                                onClick = { langMenuOpen = true },
                                label = { Text(shortLanguageCode(s.lang), maxLines = 1) },
                                trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(16.dp)) },
                            )
                            YomuDropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                                group.variants.forEach { variant ->
                                    val isSelected = variant.id == s.id
                                    YomuMenuItem(
                                        text = langLabel(variant.lang, single = true),
                                        icon = Icons.Filled.Translate,
                                        selected = isSelected,
                                        onClick = {
                                            langMenuOpen = false
                                            if (!isSelected) onSwitchLanguage(variant)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    GlassIconButton(onClick = onPin) {
                        Icon(
                            if (group.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            stringResource(if (group.pinned) R.string.source_unpin else R.string.source_pin),
                            tint = if (group.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box {
                        GlassIconButton(onClick = { rowMenuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, stringResource(CoreR.string.more))
                        }
                        YomuDropdownMenu(expanded = rowMenuOpen, onDismissRequest = { rowMenuOpen = false }) {
                            YomuMenuItem(
                                text = stringResource(R.string.ext_open_source),
                                icon = Icons.Outlined.Public,
                                onClick = { rowMenuOpen = false; onOpen() },
                            )
                            YomuMenuItem(
                                text = stringResource(if (group.pinned) R.string.source_unpin else R.string.source_pin),
                                icon = if (group.pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                                onClick = { rowMenuOpen = false; onPin() },
                            )
                            if (s.hasSettings) {
                                YomuMenuItem(
                                    text = stringResource(R.string.source_settings),
                                    icon = Icons.Outlined.Tune,
                                    onClick = { rowMenuOpen = false; onOpenSettings() },
                                )
                            }
                            s.webUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                YomuMenuItem(
                                    text = stringResource(R.string.source_open_browser),
                                    icon = Icons.Filled.OpenInBrowser,
                                    onClick = { rowMenuOpen = false; onOpenBrowser(url) },
                                )
                            }
                            if (s.kind != SourceInfo.Kind.LOCAL && (s.capabilities.popular || s.capabilities.latest) && !checking) {
                                YomuMenuItem(
                                    text = stringResource(R.string.source_check_availability),
                                    icon = Icons.Filled.Refresh,
                                    onClick = { rowMenuOpen = false; onCheckAvailability() },
                                )
                            }
                            YomuMenuItem(
                                text = stringResource(if (s.enabled) R.string.source_disable else R.string.source_enable),
                                icon = if (s.enabled) Icons.Outlined.Block else Icons.Outlined.CheckCircle,
                                onClick = { rowMenuOpen = false; onToggleEnabled() },
                            )
                            if (!s.extensionHidden || s.individuallyHidden) {
                                YomuMenuItem(
                                    text = stringResource(if (s.individuallyHidden) R.string.source_unhide else R.string.source_hide),
                                    icon = if (s.individuallyHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                    onClick = { rowMenuOpen = false; onToggleHidden() },
                                )
                            }
                            s.extensionPkg?.let { pkg ->
                                YomuMenuItem(
                                    text = stringResource(
                                        if (s.extensionHidden) R.string.source_unhide_extension else R.string.source_hide_extension,
                                        s.extensionName ?: pkg,
                                    ),
                                    icon = if (s.extensionHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                    onClick = { rowMenuOpen = false; onToggleExtHidden(pkg) },
                                )
                            }
                            if (s.kind == SourceInfo.Kind.LOCAL) {
                                YomuMenuItem(
                                    text = stringResource(R.string.catalog_local_folder),
                                    icon = Icons.Filled.Folder,
                                    onClick = { rowMenuOpen = false; onPickFolder() },
                                )
                            }
                            if (s.kind == SourceInfo.Kind.OPDS) {
                                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                                YomuMenuItem(
                                    text = stringResource(R.string.source_remove),
                                    icon = Icons.Filled.Delete,
                                    destructive = true,
                                    onClick = { rowMenuOpen = false; onRemoveOpds() },
                                )
                            }
                        }
                    }
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.touch)
            .alpha(if (s.enabled && !s.hidden) 1f else 0.55f)
            .combinedClickable(onClick = onOpen, onLongClick = if (editing) onOpen else onLongClick),
    )
}

@Composable
private fun GroupedSourceTile(
    group: GroupedSource,
    health: SourceHealth?,
    checking: Boolean,
    editing: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = group.active
    val unavailable = !s.enabled || s.hidden
    val language = if (s.kind == SourceInfo.Kind.LOCAL) null else langLabel(s.lang, single = true)
    val badge = if (language == null) null else shortLanguageCode(s.lang)
    val badgeFontSize = with(LocalDensity.current) { 8.dp.toSp() }
    val badgeRowWidth = if (LocalConfiguration.current.fontScale >= 1.25f) 108.dp else 80.dp

    PulseClickable(
        onClick = onOpen,
        onLongClick = if (editing) onOpen else onMenu,
        onClickLabel = stringResource(R.string.ext_open_source),
        onLongClickLabel = stringResource(CoreR.string.more),
        shape = MaterialTheme.shapes.large,
        scaleOnPress = true,
        modifier = modifier
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f) else Color.Transparent)
            .alpha(if (unavailable) 0.55f else 1f)
            .semantics { if (language != null) contentDescription = "${group.title}, $language" },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = Dimens.s, horizontal = Dimens.xxs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                Box(Modifier.align(Alignment.BottomCenter)) {
                    SourceIcon(s, size = 56.dp)
                    when {
                        checking -> CircularProgressIndicator(Modifier.align(Alignment.BottomEnd).size(14.dp), strokeWidth = 2.dp)
                        health?.lastError != null -> Box(
                            Modifier.align(Alignment.BottomEnd)
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error),
                        )
                        health?.slow == true -> Icon(
                            Icons.Outlined.HourglassEmpty,
                            stringResource(R.string.source_slow),
                            Modifier.align(Alignment.BottomEnd).size(16.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(2.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (badge != null) {
                        Box(
                            Modifier.align(Alignment.TopEnd)
                                .offset(x = 3.dp, y = 1.dp)
                                .size(19.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clearAndSetSemantics {},
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                badge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = badgeFontSize,
                                    lineHeight = badgeFontSize,
                                    letterSpacing = 0.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
                Row(
                    Modifier.align(Alignment.TopCenter).widthIn(max = badgeRowWidth).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    when {
                        editing -> YomuCheckbox(checked = selected, onCheckedChange = null)
                        group.pinned -> Icon(
                            Icons.Filled.PushPin,
                            stringResource(R.string.catalog_section_pinned),
                            Modifier.size(16.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(2.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        else -> Spacer(Modifier.size(16.dp))
                    }
                }
            }
            Text(
                group.title,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
            )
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
    schema: SourceFilterSchema?,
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
    var tagQuery by rememberSaveable { mutableStateOf("") }
    var savingTemplate by rememberSaveable { mutableStateOf(false) }

    YomuSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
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
                GlassButton(accent = true, onClick = onApply) {
                    Text(stringResource(R.string.filters_apply))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.l),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YomuAssistChip(
                    onClick = { savingTemplate = true },
                    label = { Text(stringResource(R.string.filter_template_save)) },
                    leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(FilterChipDefaults.IconSize)) },
                )
                templates.forEach { template ->
                    YomuInputChip(
                        selected = false,
                        onClick = { onApplyTemplate(template.name) },
                        label = {
                            Text(
                                template.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 180.dp),
                            )
                        },
                        trailingIcon = {
                            GlassIconButton(onClick = { onDeleteTemplate(template.name) }) {
                                Icon(
                                    Icons.Filled.Close,
                                    stringResource(R.string.filter_template_delete, template.name),
                                    Modifier.size(18.dp),
                                )
                            }
                        },
                    )
                }
            }

            if (schema?.supportsTagSearch == true) {
                SearchField(
                    query = tagQuery,
                    onQueryChange = { tagQuery = it },
                    placeholder = stringResource(R.string.catalog_filter_search_tags),
                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.l, vertical = Dimens.s),
            ) {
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
                                val included = tag.state == Filter.TriState.INCLUDE
                                val excluded = tag.state == Filter.TriState.EXCLUDE
                                YomuFilterChip(
                                    selected = included || excluded,
                                    onClick = {
                                        if (SourceFilterSchemaMapper.cycleQuickTag(draftFilters, tag.path)) {
                                            onDraftChanged()
                                        }
                                    },
                                    leadingIcon = when {
                                        included -> { { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) } }
                                        excluded -> { { Icon(Icons.Filled.Close, null, Modifier.size(FilterChipDefaults.IconSize)) } }
                                        else -> null
                                    },
                                    colors = if (excluded) {
                                        FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                                            selectedLeadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    } else {
                                        null
                                    },
                                    label = { Text(tag.name) },
                                    shape = CircleShape,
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
