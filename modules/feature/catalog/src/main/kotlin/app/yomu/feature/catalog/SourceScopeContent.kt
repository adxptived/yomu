package app.yomu.feature.catalog

import app.yomu.core.ui.components.layoutChangeMotion
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.paging.filter
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.ViewAgenda
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.YomuListItem
import app.yomu.core.ui.components.YomuPullToRefresh
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import app.yomu.core.common.AppError
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.BookListItem
import app.yomu.core.ui.components.CircleIconButton
import app.yomu.core.ui.components.CoverAspectCache
import app.yomu.core.ui.components.CoverCache
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonGrid
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.ToolbarPill
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCompactCard
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassCardPress
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.pressPulse
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor
import app.yomu.data.source.SourceInfo
import app.yomu.domain.catalog.SourceViewLayout
import app.yomu.domain.model.CatalogEntry
import app.yomu.source.SItem
import app.yomu.source.SourceCapabilities
import app.yomu.source.SourceContent
import app.yomu.source.Status
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Source Scope browsing view inside Smart Feed: contextual Inline Filter Bar + infinite source grid/list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourceScopeContent(
    state: CatalogSmartFeedUiState,
    feedSlot: SourceFeedSlot?,
    inLibrary: Set<String>,
    resultRules: CatalogResultFilters = CatalogResultFilters(),
    topInset: Dp,
    resetScrollTrigger: Int,
    onResetAllFilters: () -> Unit,
    onClearSearch: () -> Unit,
    onScrollSettled: (sourceId: Long, index: Int, offset: Int) -> Unit,
    onOpenItem: (SItem) -> Unit,
    onLongClickItem: (SItem) -> Unit,
    onOpenNavigation: (sourceId: Long, url: String, title: String) -> Unit,
    onOpenWebView: (String) -> Unit,
    modifier: Modifier = Modifier,
    onAtTopChanged: (Boolean) -> Unit = {},
    cachedItems: List<CatalogEntry> = emptyList(),
    enrichedItems: Map<String, SItem> = emptyMap(),
    sourceWebUrl: String? = null,
    sourceName: String = "",
    onRequestDetailPreview: (Long, SItem) -> Unit = { _, _ -> },
    onOpenCachedEntry: (Long) -> Unit = {},
    onLongClickCachedEntry: ((CatalogEntry) -> Unit)? = null,
    onOpenSourcesManager: () -> Unit = {},
    onSearchOtherSources: () -> Unit = {},
) {
    if (feedSlot != null) {
        key(feedSlot.sourceId, feedSlot.key, resultRules) {
            val saved = if (resultRules.hideLibrary || resultRules.libraryOnly) inLibrary else emptySet()
            val items = remember(feedSlot.flow, resultRules, saved) {
                if (resultRules.count == 0 || feedSlot.locallyFiltered) feedSlot.flow else feedSlot.flow.map { page ->
                    page.filter { it.isNavigation || resultRules.accepts(it.url, it.thumbnailUrl, saved) }
                }
            }.collectAsLazyPagingItems()
            SourceScopeFeedList(
                sourceId = feedSlot.sourceId,
                items = items,
                viewLayout = state.viewLayout,
                inLibrary = inLibrary,
                topInset = topInset,
                hasActiveFilters = resultRules.count > 0 || (state.sourceSchema?.activeCount ?: 0) > 0 && !state.filtersPausedForSearch,
                hasQuery = state.searchQuery.isNotBlank(),
                initialScrollIndex = state.initialScrollIndex,
                initialScrollOffset = state.initialScrollOffset,
                resetScrollTrigger = resetScrollTrigger,
                cachedItems = cachedItems,
                enrichedItems = enrichedItems,
                sourceWebUrl = sourceWebUrl,
                sourceName = sourceName,
                onScrollSettled = onScrollSettled,
                onAtTopChanged = onAtTopChanged,
                onResetAllFilters = onResetAllFilters,
                onClearSearch = onClearSearch,
                onOpenItem = onOpenItem,
                onLongClickItem = onLongClickItem,
                onRequestDetailPreview = onRequestDetailPreview,
                onOpenNavigation = onOpenNavigation,
                onOpenWebView = onOpenWebView,
                onOpenCachedEntry = onOpenCachedEntry,
                onLongClickCachedEntry = onLongClickCachedEntry,
                onOpenSourcesManager = onOpenSourcesManager,
                onSearchOtherSources = onSearchOtherSources,
                modifier = modifier.fillMaxSize(),
            )
        }
    } else {
        Column(modifier = modifier.fillMaxSize().padding(top = topInset)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (state.viewLayout.isListMode()) SkeletonList(Modifier.fillMaxSize()) else SkeletonGrid(Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
internal fun SourceScopeToolbar(
    state: CatalogSmartFeedUiState,
    onOpenFilters: () -> Unit,
    resultCount: Int = 0,
    onRemoveActiveFilter: (List<Int>) -> Unit,
    onResetAllFilters: () -> Unit,
    onSelectSortMode: (BrowseTab) -> Unit,
    onSelectFilterSort: (path: List<Int>, index: Int, ascending: Boolean) -> Unit,
    onSwitchLanguage: (groupKey: String, variant: SourceInfo) -> Unit,
    onCycleViewLayout: () -> Unit,
    onClearSearch: () -> Unit,
    onSearchOtherSources: (() -> Unit)? = null,
) {
    val schema = state.sourceSchema
    val activeGroup = state.activeGroup
    val activeSource = state.activeSource
    val capabilities = state.sourceCapabilities
    val applied = schema?.activeFilters.orEmpty()
    val sortPath = schema?.primarySort?.path
    val activeFilters = remember(applied, sortPath) { applied.toolbarFilters(sortPath) }
    // Keep actions stationary even when the tag strip has been scrolled to its end.
    // Wrap tools onto a second line at large system text sizes while preserving 48 dp touch targets.
    val wrapTools = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
    val searching = state.searchQuery.isNotBlank() || applied.isNotEmpty()
    val sort = schema?.primarySort
    val browseChoices = !searching && capabilities?.latest == true && capabilities.popular
    val languages = activeGroup != null && activeGroup.variants.size > 1 && activeSource != null
    val filtersControl: @Composable () -> Unit = {
        ToolbarPill(
            icon = Icons.Filled.FilterList,
            label = stringResource(R.string.filters),
            onClick = onOpenFilters,
            badge = activeFilters.size + resultCount,
            modifier = if (wrapTools) Modifier else Modifier.widthIn(max = if (languages) 112.dp else 148.dp),
        )
    }
    val sortOrGlobalControl: @Composable () -> Unit = {
        if (browseChoices || !sort?.values.isNullOrEmpty()) {
            InlineSortPill(
                browseMode = state.sourceBrowseMode,
                capabilities = capabilities,
                primarySort = sort,
                onResetSort = if (applied.any { it.path == sortPath }) {
                    { sort?.let { onRemoveActiveFilter(it.path) } }
                } else null,
                hasActiveFilters = searching,
                onSelectBrowseMode = onSelectSortMode,
                onSelectFilterSort = onSelectFilterSort,
            )
        } else if (state.searchQuery.isNotBlank() && onSearchOtherSources != null) {
            GlassPill(onClick = onSearchOtherSources) {
                Row(
                    Modifier.heightIn(min = 36.dp).padding(horizontal = Dimens.m, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.Language, null, Modifier.size(16.dp))
                    Text(
                        stringResource(R.string.catalog_search_scope_global),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    val layoutControl: @Composable () -> Unit = {
        val (icon, cdRes) = when (state.viewLayout) {
            SourceViewLayout.GRID_3 -> Icons.Filled.ViewModule to R.string.catalog_layout_grid3
            SourceViewLayout.GRID_2 -> Icons.Filled.GridView to R.string.catalog_layout_grid2
            SourceViewLayout.DETAILED_LIST -> Icons.Outlined.ViewAgenda to R.string.catalog_layout_detailed_list
            SourceViewLayout.LIST -> Icons.AutoMirrored.Outlined.ViewList to R.string.catalog_layout_list
        }
        val cd = stringResource(cdRes)
        if (wrapTools) {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dimens.touch) {
                GlassIconButton(onClick = onCycleViewLayout) {
                    Icon(icon, contentDescription = cd)
                }
            }
        } else {
            CircleIconButton(
                icon = icon,
                contentDescription = cd,
                onClick = onCycleViewLayout,
                size = 36.dp,
            )
        }
    }
    if (wrapTools) {
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.m, top = 2.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            filtersControl()
            sortOrGlobalControl()
            if (languages) {
                InlineLanguagePill(activeGroup, activeSource) { onSwitchLanguage(activeGroup.groupKey, it) }
            }
            layoutControl()
        }
    } else {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
            Row(
                Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.m, top = 2.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                filtersControl()
                Box(Modifier.weight(1f)) { sortOrGlobalControl() }
                if (languages) {
                    InlineLanguagePill(activeGroup, activeSource) { onSwitchLanguage(activeGroup.groupKey, it) }
                }
                layoutControl()
            }
        }
    }
    if (state.filtersPausedForSearch) FiltersPausedBanner(onClearSearch)
    if (activeFilters.isEmpty()) return
    // An applied filter moves to the front, even after browsing the last quick tags.
    key(activeSource?.id) {
        val strip = androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(activeFilters) {
            if (strip.firstVisibleItemIndex != 0 || strip.firstVisibleItemScrollOffset != 0) strip.scrollToItem(0)
        }
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides if (wrapTools) Dimens.touch else 36.dp) {
            LazyRow(
                state = strip,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Dimens.l, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (activeFilters.size > 1) {
                    item(key = "reset") {
                        CircleIconButton(
                            icon = Icons.Outlined.FilterAltOff,
                            contentDescription = stringResource(R.string.filters_reset_all),
                            onClick = onResetAllFilters,
                            size = 36.dp,
                        )
                    }
                }
                items(activeFilters, key = { "tag-${it.path}" }) { active ->
                    Box(motionItem().widthIn(max = 220.dp)) {
                        TagPill(
                            label = active.label,
                            selected = true,
                            excluded = active.kind == ActiveFilter.Kind.EXCLUDE,
                            removable = true,
                            onClick = { onRemoveActiveFilter(active.path) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineSortPill(
    browseMode: BrowseTab,
    capabilities: SourceCapabilities?,
    primarySort: SourceFilterField.Sort?,
    onResetSort: (() -> Unit)?,
    hasActiveFilters: Boolean,
    onSelectBrowseMode: (BrowseTab) -> Unit,
    onSelectFilterSort: (List<Int>, Int, Boolean) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val supportsLatest = !hasActiveFilters && capabilities?.latest == true
    val supportsPopular = !hasActiveFilters && capabilities?.popular != false
    val label = when {
        primarySort != null && (hasActiveFilters || !supportsLatest) -> {
            val sel = primarySort.selection
            val name = sel?.let { primarySort.values.getOrNull(it.index) } ?: primarySort.name
            val dir = sel?.let { if (it.ascending) " ↑" else " ↓" }.orEmpty()
            name + dir
        }
        browseMode == BrowseTab.LATEST && supportsLatest -> stringResource(R.string.browse_latest)
        else -> stringResource(R.string.browse_popular)
    }

    Box {
        GlassPill(onClick = { expanded = true }) {
            Row(Modifier.heightIn(min = 36.dp).padding(start = Dimens.m, end = Dimens.s, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(18.dp))
            }
        }
        YomuDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (supportsPopular) {
                YomuMenuItem(
                    text = stringResource(R.string.browse_popular),
                    icon = Icons.Filled.Whatshot, selected = browseMode == BrowseTab.POPULAR && !hasActiveFilters,
                    onClick = {
                        expanded = false
                        onSelectBrowseMode(BrowseTab.POPULAR)
                    },
                )
            }
            if (supportsLatest) {
                YomuMenuItem(
                    text = stringResource(R.string.browse_latest),
                    icon = Icons.Filled.Schedule, selected = browseMode == BrowseTab.LATEST && !hasActiveFilters,
                    onClick = {
                        expanded = false
                        onSelectBrowseMode(BrowseTab.LATEST)
                    },
                )
            }
            if (onResetSort != null) {
                YomuMenuItem(
                    text = stringResource(R.string.filters_reset),
                    icon = ActionIcons.Refresh,
                    onClick = { expanded = false; onResetSort() },
                )
            }
            primarySort?.let { sortField ->
                sortField.values.forEachIndexed { idx, option ->
                    val current = sortField.selection
                    val isSelected = current?.index == idx
                    YomuMenuItem(
                        text = option, icon = ActionIcons.Adjust, selected = isSelected,
                        trailing = if (isSelected) {
                            {
                                Icon(
                                    if (current.ascending) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                                    null,
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            expanded = false
                            val nextAsc = if (isSelected) !current.ascending else false
                            onSelectFilterSort(sortField.path, idx, nextAsc)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineLanguagePill(
    group: GroupedSource,
    activeSource: SourceInfo,
    onSwitchLanguage: (SourceInfo) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val code = shortLanguageCode(activeSource.lang)
    Box {
        GlassPill(onClick = { open = true }) {
            Row(Modifier.heightIn(min = 36.dp).padding(start = Dimens.s, end = Dimens.xs, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(code, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(16.dp))
            }
        }
        if (group.variants.size <= 6) {
            YomuDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                group.variants.forEach { variant ->
                    val selected = variant.id == activeSource.id
                    YomuMenuItem(
                        text = langLabel(variant.lang, single = true),
                        selected = selected,
                        onClick = {
                            open = false
                            if (!selected) onSwitchLanguage(variant)
                        },
                    )
                }
            }
        }
    }
    if (open && group.variants.size > 6) {
        var query by remember { mutableStateOf("") }
        val filtered = remember(group.variants, query) {
            val q = query.trim()
            if (q.isEmpty()) group.variants
            else group.variants.filter {
                val label = java.util.Locale.forLanguageTag(it.lang).displayName
                label.contains(q, ignoreCase = true) || it.lang.contains(q, ignoreCase = true)
            }
        }
        YomuSheet(onDismiss = { open = false }) {
            SheetTitle(stringResource(R.string.source_filter_languages_title))
            SearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.source_filter_languages_search),
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
            ) {
                items(filtered, key = { it.id }) { variant ->
                    val selected = variant.id == activeSource.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                open = false
                                if (!selected) onSwitchLanguage(variant)
                            }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = Dimens.l, vertical = Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                    ) {
                        Icon(
                            Icons.Filled.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = langLabel(variant.lang, single = true),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(
                                ActionIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    SheetRowDivider()
                }
            }
        }
    }
}

@Composable
private fun FiltersPausedBanner(onClearSearch: () -> Unit) {
    YomuCompactCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l, vertical = Dimens.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = Dimens.m, end = Dimens.s, top = Dimens.s, bottom = Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Text(
                text = stringResource(R.string.catalog_filters_paused_search),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            GlassPill(onClick = onClearSearch) {
                Text(
                    text = stringResource(R.string.catalog_clear_search),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceScopeFeedList(
    sourceId: Long,
    items: LazyPagingItems<SItem>,
    viewLayout: SourceViewLayout,
    inLibrary: Set<String>,
    topInset: Dp,
    hasActiveFilters: Boolean,
    hasQuery: Boolean,
    initialScrollIndex: Int,
    initialScrollOffset: Int,
    resetScrollTrigger: Int,
    cachedItems: List<CatalogEntry>,
    enrichedItems: Map<String, SItem>,
    sourceWebUrl: String?,
    sourceName: String,
    onScrollSettled: (sourceId: Long, index: Int, offset: Int) -> Unit,
    onAtTopChanged: (Boolean) -> Unit,
    onResetAllFilters: () -> Unit,
    onClearSearch: () -> Unit,
    onOpenItem: (SItem) -> Unit,
    onLongClickItem: (SItem) -> Unit,
    onRequestDetailPreview: (Long, SItem) -> Unit,
    onOpenNavigation: (Long, String, String) -> Unit,
    onOpenWebView: (String) -> Unit,
    onOpenCachedEntry: (Long) -> Unit,
    onLongClickCachedEntry: ((CatalogEntry) -> Unit)?,
    onOpenSourcesManager: () -> Unit,
    onSearchOtherSources: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hideCovers = LocalHideCovers.current
    val configuration = LocalConfiguration.current
    val refresh = items.loadState.refresh
    val empty = items.itemCount == 0
    val refreshState = rememberPullToRefreshState()
    val isListLayout = viewLayout.isListMode()
    val cachedByUrl = remember(cachedItems) { cachedItems.associateBy { it.url } }
    var aspectMeasureTick by remember(sourceId) { mutableIntStateOf(0) }
    val sourceWide = remember(sourceId, aspectMeasureTick) { CoverAspectCache.isPredominantlyWide(sourceId) }
    val onAspectMeasured: (Float) -> Unit = {
        if (!sourceWide && CoverAspectCache.isPredominantlyWide(sourceId)) {
            aspectMeasureTick++
        }
    }

    val gridState = rememberSaveable(sourceId, saver = LazyGridState.Saver) {
        LazyGridState(initialScrollIndex, initialScrollOffset)
    }
    val listState = rememberSaveable(sourceId, saver = LazyListState.Saver) {
        LazyListState(initialScrollIndex, initialScrollOffset)
    }

    val reduceMotion = LocalReduceMotion.current
    LaunchedEffect(resetScrollTrigger, reduceMotion) {
        if (resetScrollTrigger > 0) {
            if (isListLayout) {
                if (reduceMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
            } else {
                if (reduceMotion) gridState.scrollToItem(0) else gridState.animateScrollToItem(0)
            }
        }
    }

    LaunchedEffect(gridState, sourceId, isListLayout) {
        if (!isListLayout) {
            snapshotFlow { gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0 }
                .distinctUntilChanged()
                .collect { onAtTopChanged(it) }
        }
    }
    LaunchedEffect(listState, sourceId, isListLayout) {
        if (isListLayout) {
            snapshotFlow { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 }
                .distinctUntilChanged()
                .collect { onAtTopChanged(it) }
        }
    }
    // During a fling observe only its running flag, not every change in pixel offset.
    val reportSettled by rememberUpdatedState(onScrollSettled)
    LaunchedEffect(gridState, listState, sourceId, isListLayout) {
        snapshotFlow {
            if (isListLayout) {
                if (listState.isScrollInProgress) null
                else listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            } else {
                if (gridState.isScrollInProgress) null
                else gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
            }
        }.collect { position ->
            if (position != null) reportSettled(sourceId, position.first, position.second)
        }
    }

    LaunchedEffect(items.itemCount, hideCovers) {
        if (!hideCovers) CoverCache.warm(context, items.itemSnapshotList.items.asSequence().map { it.thumbnailUrl }.asIterable())
    }

    var settled by remember(items) { mutableStateOf(false) }
    LaunchedEffect(refresh) { if (refresh !is LoadState.Loading) settled = true }

    val onClick: (SItem) -> Unit = { item ->
        if (item.isNavigation) onOpenNavigation(sourceId, item.url, item.title) else onOpenItem(item)
    }
    val onLongClick: (SItem) -> Unit = { item ->
        if (!item.isNavigation) {
            onLongClickItem(item)
        }
    }

    when {
        empty && refresh is LoadState.Error -> {
            val err = AppError.from(refresh.error)
            val browserUrl = (err as? AppError.NeedsWebView)?.url ?: sourceWebUrl?.takeIf { it.isNotBlank() }
            SourceFallbackColumn(
                topInset = topInset,
                cachedItems = cachedItems,
                modifier = modifier,
                onOpenCachedEntry = onOpenCachedEntry,
                onLongClickCachedEntry = onLongClickCachedEntry,
            ) {
                SourceUnavailableCard(
                    title = if (sourceName.isNotBlank()) {
                        stringResource(R.string.catalog_source_unavailable_title, sourceName)
                    } else {
                        stringResource(R.string.catalog_source_unavailable_generic)
                    },
                    detail = errorMessage(context, err),
                    browserLabel = if (browserUrl != null) {
                        stringResource(if (err is AppError.NeedsWebView) CoreR.string.open_webview else R.string.source_open_browser)
                    } else {
                        null
                    },
                    onRetry = { items.retry() },
                    onOpenBrowser = browserUrl?.let { url -> { onOpenWebView(url) } },
                    onOpenSourcesManager = onOpenSourcesManager,
                    onSearchOtherSources = if (hasQuery) onSearchOtherSources else null,
                    error = refresh.error,
                )
            }
        }
        empty && refresh is LoadState.NotLoading && items.loadState.append.endOfPaginationReached -> {
            if (!hasActiveFilters && !hasQuery) {
                val browserUrl = sourceWebUrl?.takeIf { it.isNotBlank() }
                SourceFallbackColumn(
                    topInset = topInset,
                    cachedItems = cachedItems,
                    modifier = modifier,
                    onOpenCachedEntry = onOpenCachedEntry,
                    onLongClickCachedEntry = onLongClickCachedEntry,
                ) {
                    SourceUnavailableCard(
                        title = stringResource(R.string.catalog_source_no_results),
                        detail = stringResource(R.string.catalog_source_empty_fallback_hint),
                        isError = false,
                        browserLabel = if (browserUrl != null) stringResource(R.string.source_open_browser) else null,
                        onRetry = { items.refresh() },
                        onOpenBrowser = browserUrl?.let { url -> { onOpenWebView(url) } },
                        onOpenSourcesManager = onOpenSourcesManager,
                        onSearchOtherSources = null,
                    )
                }
            } else {
                val actionLabel = if (hasActiveFilters) stringResource(R.string.chapter_filters_reset) else stringResource(R.string.catalog_clear_search)
                val onAction = if (hasActiveFilters) onResetAllFilters else onClearSearch
                Column(modifier.fillMaxSize().padding(top = topInset)) {
                    EmptyState(
                        title = stringResource(R.string.catalog_source_no_results),
                        icon = Icons.Outlined.SearchOff,
                        actionLabel = actionLabel,
                        onAction = onAction,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
        empty -> {
            Column(modifier.fillMaxSize().padding(top = topInset)) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (isListLayout) SkeletonList(Modifier.fillMaxSize()) else SkeletonGrid(Modifier.fillMaxSize())
                }
            }
        }
        else -> YomuPullToRefresh(
            isRefreshing = settled && refresh is LoadState.Loading,
            onRefresh = {
                CoverCache.refresh(context, items.itemSnapshotList.items.map { it.thumbnailUrl })
                items.refresh()
            },
            state = refreshState,
            indicatorTopPadding = topInset,
            modifier = modifier.fillMaxSize().layoutChangeMotion(viewLayout),
        ) {
            if (isListLayout) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl)),
                ) {
                    items(count = items.itemCount, key = { i -> items.safeKey(i) }) { i ->
                        val item = if (i in 0 until items.itemCount) items[i] else null
                        if (item != null) {
                            if (item.isNavigation) {
                                YomuListItem(
                                    headlineContent = { Text(item.title) },
                                    supportingContent = item.description?.takeIf { it.isNotBlank() }?.let { d ->
                                        { Text(d, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                                    },
                                    leadingContent = { Icon(Icons.Filled.Folder, null) },
                                    modifier = motionItem().clickable { onClick(item) }.catalogCardSwipe(),
                                )
                            } else {
                                val merged = mergeCatalogItemMetadata(
                                    item = item,
                                    cached = cachedByUrl[item.url],
                                    enriched = enrichedItems[detailPreviewKey(sourceId, item.url)],
                                )
                                if (viewLayout == SourceViewLayout.DETAILED_LIST) {
                                    LaunchedEffect(sourceId, item.url, viewLayout) {
                                        if (merged.description.isNullOrBlank() || merged.genres.isEmpty()) {
                                            onRequestDetailPreview(sourceId, item)
                                        }
                                    }
                                    CatalogDetailedListCard(
                                        item = merged,
                                        chapterCount = cachedByUrl[item.url]?.chapterCount,
                                        sourceId = sourceId,
                                        inLibrary = item.url in inLibrary,
                                        predominantlyWide = sourceWide,
                                        onAspectMeasured = onAspectMeasured,
                                        onClick = { onClick(item) },
                                        onLongClick = { onLongClick(item) },
                                        modifier = motionItem(),
                                    )
                                } else {
                                    BookListItem(
                                        title = merged.title,
                                        subtitle = merged.author ?: merged.artist ?: merged.genres.take(2).joinToString(" · "),
                                        cover = merged.thumbnailUrl,
                                        progress = 0f,
                                        meta = sourceListMetadata(merged, item.url in inLibrary, cachedByUrl[item.url]?.chapterCount),
                                        onClick = { onClick(item) },
                                        onLongClick = { onLongClick(item) },
                                        modifier = motionItem().catalogCardSwipe(plainCover = true),
                                    )
                                }
                            }
                        }
                    }
                    item(key = "footer") { ScopeAppendFooter(items) }
                }
            } else {
                val baseColumns = if (viewLayout == SourceViewLayout.GRID_2) 2 else 3
                val cols = if (configuration.fontScale >= 1.6f) baseColumns.coerceAtMost(2) else baseColumns
                LazyVerticalGrid(
                    columns = GridCells.Fixed(cols),
                    state = gridState,
                    contentPadding = PaddingValues(
                        start = Dimens.m,
                        top = topInset,
                        end = Dimens.m,
                        bottom = navBarBottomPadding(Dimens.xl),
                    ),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                    verticalArrangement = Arrangement.spacedBy(Dimens.m),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(count = items.itemCount, key = { i -> items.safeKey(i) }) { i ->
                        val item = if (i in 0 until items.itemCount) items[i] else null
                        if (item != null) {
                            CatalogGridItem(
                                item = item,
                                sourceId = sourceId,
                                inLibrary = item.url in inLibrary,
                                predominantlyWide = sourceWide,
                                onAspectMeasured = onAspectMeasured,
                                onClick = { onClick(item) },
                                onLongClick = { onLongClick(item) },
                                modifier = motionItem(),
                            )
                        }
                    }
                    item(key = "footer", span = { GridItemSpan(maxLineSpan) }) { ScopeAppendFooter(items) }
                }
            }
        }
    }
}

private fun LazyPagingItems<SItem>.safeKey(index: Int): Any =
    if (index in 0 until itemCount) peek(index)?.url?.let { "item-$it" } ?: "empty-$index" else "empty-$index"

@Composable
private fun ScopeAppendFooter(items: LazyPagingItems<SItem>) {
    val append = items.loadState.append
    when (append) {
        is LoadState.Loading -> Box(
            modifier = Modifier.fillMaxWidth().padding(Dimens.l),
            contentAlignment = Alignment.Center,
        ) {
            ExpressiveLoadingIndicator(Modifier.size(28.dp))
        }
        is LoadState.Error -> Column(
            modifier = Modifier.fillMaxWidth().padding(Dimens.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.browse_append_error, errorMessage(append.error)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            YomuTextButton(onClick = { items.retry() }) {
                Text(stringResource(CoreR.string.retry))
            }
        }
        else -> Spacer(Modifier.size(Dimens.xs))
    }
}

internal fun SourceViewLayout.isListMode(): Boolean =
    this == SourceViewLayout.LIST || this == SourceViewLayout.DETAILED_LIST

@Composable
internal fun sourceListMetadata(item: SItem, inLibrary: Boolean, chapterCount: Int? = null): String =
    listOfNotNull(
        chapterSummary(chapterCount, item.lastChapter),
        statusLabel(LocalContext.current, item.status),
        if (inLibrary) stringResource(R.string.in_library) else null,
        item.links.map { it.formatLabel }.distinct().joinToString(", ").ifBlank { null },
    ).joinToString(" · ")

@Composable
private fun chapterSummary(count: Int?, last: String?): String? = when {
    count != null && count > 0 -> androidx.compose.ui.res.pluralStringResource(R.plurals.chapters_count, count, count)
    !last.isNullOrBlank() -> stringResource(R.string.source_last_chapter, last)
    else -> null
}

internal fun mergeCatalogItemMetadata(
    item: SItem,
    cached: CatalogEntry?,
    enriched: SItem? = null,
): SItem {
    val author = enriched?.author?.takeIf { it.isNotBlank() }
        ?: cached?.author?.takeIf { it.isNotBlank() }
        ?: item.author
    val artist = enriched?.artist?.takeIf { it.isNotBlank() }
        ?: cached?.artist?.takeIf { it.isNotBlank() }
        ?: item.artist
    val description = enriched?.description?.takeIf { it.isNotBlank() }
        ?: cached?.description?.takeIf { it.isNotBlank() }
        ?: item.description
    val genres = when {
        enriched != null && enriched.genres.isNotEmpty() -> enriched.genres
        cached != null && cached.genres.isNotEmpty() -> cached.genres
        else -> item.genres
    }
    val status = when {
        enriched != null && enriched.status != Status.UNKNOWN -> enriched.status
        cached != null && cached.status != Status.UNKNOWN -> cached.status
        else -> item.status
    }
    val cover = enriched?.thumbnailUrl?.takeIf { it.isNotBlank() }
        ?: cached?.coverUrl?.takeIf { it.isNotBlank() }
        ?: item.thumbnailUrl
    return item.copy(
        lastChapter = enriched?.lastChapter ?: item.lastChapter,
        author = author,
        artist = artist,
        description = description,
        genres = genres,
        status = status,
        thumbnailUrl = cover,
    )
}

@Composable
internal fun CatalogGridItem(
    item: SItem,
    sourceId: Long,
    inLibrary: Boolean,
    predominantlyWide: Boolean,
    onAspectMeasured: (Float) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val coverAspect = when {
        item.type == SourceContent.AUDIO -> 16f / 10f
        predominantlyWide -> 4f / 3f
        else -> 2f / 3f
    }
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .clip(MaterialTheme.shapes.small)
            .pressPulse(interaction, scaleOnPress = true, pulseShape = MaterialTheme.shapes.small)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ).catalogCardSwipe()
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(
                    item.title,
                    item.author?.takeIf { it.isNotBlank() },
                ).joinToString(", ")
            }
            .padding(Dimens.xs),
    ) {
        Box(Modifier.fillMaxWidth()) {
            CoverImage(
                model = item.thumbnailUrl,
                title = item.title,
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.Crop,
                aspect = coverAspect,
                sourceId = sourceId,
                onAspectMeasured = onAspectMeasured,
            )
            if (inLibrary) {
                Surface(
                    color = yomuAccentContainerColor(),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                ) {
                    Text(
                        text = "✓",
                        style = MaterialTheme.typography.labelSmall,
                        color = yomuAccentContentColor(),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.author.isNullOrBlank()) {
                Text(
                    text = item.author.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun CatalogDetailedListCard(
    item: SItem,
    sourceId: Long,
    inLibrary: Boolean,
    predominantlyWide: Boolean,
    onAspectMeasured: (Float) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    chapterCount: Int? = null,
) {
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val wide = predominantlyWide || item.type == SourceContent.AUDIO
    val coverWidth = if (wide) 108.dp else 88.dp
    val coverAspect = if (item.type == SourceContent.AUDIO) 16f / 10f else if (wide) 4f / 3f else 2f / 3f
    val statusText = statusLabel(context, item.status)
    val metaLine = listOfNotNull(
        chapterSummary(chapterCount, item.lastChapter),
        item.author?.takeIf { it.isNotBlank() },
        statusText,
    ).joinToString(" · ")
    val genres = remember(item.genres) {
        item.genres.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(4)
    }
    val cleanDesc = remember(item.description) {
        item.description?.takeIf { it.isNotBlank() }?.let {
            HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
        }.orEmpty()
    }

    YomuCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l, vertical = Dimens.xs)
            .glassCardPress(interaction)
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ).catalogCardSwipe(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Dimens.m),
            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(coverWidth)
                    .clip(RoundedCornerShape(12.dp)),
            ) {
                CoverImage(
                    model = item.thumbnailUrl,
                    title = item.title,
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.Crop,
                    aspect = coverAspect,
                    sourceId = sourceId,
                    onAspectMeasured = onAspectMeasured,
                )
                if (inLibrary) {
                    Surface(
                        color = yomuAccentContainerColor(),
                        contentColor = yomuAccentContentColor(),
                        shape = CircleShape,
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.in_library),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (metaLine.isNotEmpty()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (genres.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        genres.forEach { genre ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ) {
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
                if (cleanDesc.isNotEmpty()) {
                    Text(
                        text = cleanDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceFallbackColumn(
    topInset: Dp,
    cachedItems: List<CatalogEntry>,
    onOpenCachedEntry: (Long) -> Unit,
    onLongClickCachedEntry: ((CatalogEntry) -> Unit)? = null,
    modifier: Modifier = Modifier,
    fallbackCard: @Composable () -> Unit,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl)),
        verticalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        item(key = "fallback-card") {
            Box(Modifier.padding(horizontal = Dimens.l)) {
                fallbackCard()
            }
        }
        if (cachedItems.isNotEmpty()) {
            item(key = "cached-header") {
                Text(
                    text = stringResource(R.string.catalog_source_cached_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                )
            }
            items(cachedItems, key = { "cached-${it.id}" }) { entry ->
                BookListItem(
                    title = entry.title,
                    subtitle = entry.author,
                    cover = entry.coverUrl,
                    progress = 0f,
                    meta = listOfNotNull(
                        chapterSummary(entry.chapterCount, null),
                        statusLabel(LocalContext.current, entry.status),
                        if (entry.favorite) stringResource(R.string.in_library) else null,
                    ).joinToString(" · "),
                    onClick = { onOpenCachedEntry(entry.id) },
                    onLongClick = onLongClickCachedEntry?.let { cb -> { cb(entry) } },
                )
            }
        }
    }
}

@Composable
private fun SourceUnavailableCard(
    title: String,
    detail: String,
    browserLabel: String?,
    onRetry: () -> Unit,
    onOpenBrowser: (() -> Unit)?,
    onOpenSourcesManager: () -> Unit,
    onSearchOtherSources: (() -> Unit)?,
    isError: Boolean = true,
    error: Throwable? = null,
) {
    val context = LocalContext.current
    var showLog by rememberSaveable(error?.message) { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val errorLog = remember(error, showLog, context) {
        if (showLog && error != null) app.yomu.core.ui.components.formatErrorLog(context, error) else null
    }
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1500)
            copied = false
        }
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.xl, vertical = Dimens.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            Surface(
                shape = CircleShape,
                color = if (isError) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                },
                modifier = Modifier.size(56.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            GlassButton(
                onClick = onRetry,
                accent = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(ActionIcons.Refresh, null, Modifier.size(18.dp))
                Spacer(Modifier.width(Dimens.xs))
                Text(stringResource(CoreR.string.retry))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                verticalAlignment = Alignment.Top,
            ) {
                if (browserLabel != null && onOpenBrowser != null) {
                    SourceErrorSecondaryAction(
                        icon = Icons.Outlined.Language,
                        label = browserLabel,
                        onClick = onOpenBrowser,
                        modifier = Modifier.weight(1f),
                    )
                }
                SourceErrorSecondaryAction(
                    icon = Icons.Outlined.Explore,
                    label = stringResource(R.string.catalog_other_sources),
                    onClick = onOpenSourcesManager,
                    modifier = Modifier.weight(1f),
                )
                if (onSearchOtherSources != null) {
                    SourceErrorSecondaryAction(
                        icon = ActionIcons.Search,
                        label = stringResource(R.string.catalog_search_all_sources),
                        onClick = onSearchOtherSources,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (error != null) {
                    SourceErrorSecondaryAction(
                        icon = Icons.Outlined.Info,
                        label = stringResource(if (showLog) CoreR.string.error_hide_details else CoreR.string.error_details),
                        selected = showLog,
                        onClick = { showLog = !showLog },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (error != null) {
                androidx.compose.animation.AnimatedVisibility(visible = showLog) {
                    val logText = errorLog.orEmpty()
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = Dimens.m, end = Dimens.s, top = Dimens.xs, bottom = Dimens.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    stringResource(CoreR.string.error_details),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) {
                                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Error details", logText))
                                            copied = true
                                        }
                                        .padding(horizontal = Dimens.s, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        if (copied) ActionIcons.Check else Icons.Outlined.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        stringResource(if (copied) CoreR.string.copied else CoreR.string.copy),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            androidx.compose.material3.HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            )
                            androidx.compose.foundation.text.selection.SelectionContainer {
                                Text(
                                    text = logText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 12,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = Dimens.m, vertical = Dimens.s),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceErrorSecondaryAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .heightIn(min = Dimens.touch)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Dimens.xxs, vertical = Dimens.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = tint)
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
