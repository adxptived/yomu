package app.yomu.feature.catalog

import app.yomu.core.ui.components.MotionContent
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.runtime.getValue
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.mutableIntStateOf
import app.yomu.core.ui.components.RefreshSpinIcon
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.topLevelContentInsets
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.TravelExplore
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.YomuListItem
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.UiState
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.BookGridItem
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.TabCrossfade
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassCardPress
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.components.yomuCardBorder
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.catalog.MigrationCategory
import app.yomu.data.catalog.MigrationPlan
import app.yomu.data.catalog.SearchRanking
import app.yomu.data.catalog.SearchTagItem
import app.yomu.data.catalog.SearchTagSnapshot
import app.yomu.data.source.SourceManager
import app.yomu.domain.model.ExternalMetadata
import app.yomu.domain.model.MetadataProvider
import app.yomu.domain.tracking.TrackService

/** Searches every enabled source at once; in migration mode picking a result moves the reading state there. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchScreen(
    viewModel: GlobalSearchViewModel,
    onBack: () -> Unit,
    onOpenTitle: (Long) -> Unit,
    onOpenSource: (sourceId: Long, query: String) -> Unit,
    focusSearchOnOpen: Boolean = true,
    onOpenDiscoverTitle: (TrackService, Long) -> Unit = { _, _ -> },
    onOpenWebView: ((String) -> Unit)? = null,
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val content by viewModel.content.collectAsStateWithLifecycle()
    val selectedGenres by viewModel.selectedGenres.collectAsStateWithLifecycle()
    val activeQuery by viewModel.activeQuery.collectAsStateWithLifecycle()
    val mode by viewModel.mode.collectAsStateWithLifecycle()
    val languages by viewModel.searchLanguages.collectAsStateWithLifecycle()
    val languageCounts by viewModel.languageCounts.collectAsStateWithLifecycle()
    var showLanguages by remember { mutableStateOf(false) }
    var openOptions by remember { mutableStateOf(false) }
    var showAllGenres by remember { mutableStateOf(false) }
    var strictTags by rememberSaveable { mutableStateOf(false) }
    val rawResults by viewModel.results.collectAsStateWithLifecycle()
    val results = rawResults?.let {
        CatalogResultFilters(strictTags = strictTags).rememberResults(it, emptyMap(), selectedGenres)
    }
    val discoverResults by viewModel.discoverResults.collectAsStateWithLifecycle()
    val migrating by viewModel.migrating.collectAsStateWithLifecycle()
    val migrationPlan by viewModel.migrationPlan.collectAsStateWithLifecycle()
    val migrationCategories by viewModel.migrationCategories.collectAsStateWithLifecycle()
    val infos by viewModel.sourceInfos.collectAsStateWithLifecycle()
    val onlyWithResults by viewModel.onlyWithResults.collectAsStateWithLifecycle()
    val favoriteTags by viewModel.tagFavorites.tags.collectAsStateWithLifecycle()
    val searchTagsLayout by viewModel.searchTagsLayout.collectAsStateWithLifecycle()
    val conceal by viewModel.concealAdultTags.collectAsStateWithLifecycle(initialValue = true)
    val hideAdult by viewModel.hideAdult.collectAsStateWithLifecycle()
    val health by viewModel.health.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val focus = remember { FocusRequester() }
    val haptic = rememberHaptic()
    val wheel = rememberRadialWheelController()
    val wheelOpen = stringResource(R.string.title_open)
    val wheelOpenShort = stringResource(R.string.library_open_short)
    val wheelFindInSources = stringResource(R.string.global_search_find_in_sources)
    val wheelSearchShort = stringResource(R.string.catalog_wheel_search_short)
    val wheelOpenSource = stringResource(R.string.catalog_wheel_source)
    val wheelSourceShort = stringResource(R.string.catalog_wheel_source_short)
    val wheelBrowser = stringResource(R.string.title_open_browser)
    val wheelBrowserShort = stringResource(R.string.catalog_wheel_browser_short)
    CatalogEventsEffect(viewModel.events, snackbar, onOpenTitle)

    val topBarBackdrop = rememberHazeState()
    Box(Modifier.fillMaxSize().radialHost(wheel, enabled = viewModel.migrateFrom == null)) {
    Scaffold(
        contentWindowInsets = topLevelContentInsets(),
        topBar = {
            GlassTopBarBackground(topBarBackdrop) {
                Column(Modifier.fillMaxWidth()) {
                    TopAppBar(
                        colors = glassTopBarColors(),
                        title = { Text(stringResource(if (viewModel.migrateFrom != null) R.string.migrate_title else R.string.global_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        navigationIcon = { GlassIconButton(onClick = onBack) { Icon(ActionIcons.Back, stringResource(CoreR.string.back)) } },
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.m, top = Dimens.xxs, bottom = Dimens.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        SearchField(
                            query = query,
                            onQueryChange = { viewModel.query.value = it },
                            placeholder = stringResource(R.string.global_search_hint),
                            modifier = Modifier.weight(1f),
                            onSearch = {
                                viewModel.recordSearch(query)
                                viewModel.submit()
                            },
                            focusRequester = focus,
                        )
                        CatalogFilterButton(selectedGenres.size + content.count + listOf(onlyWithResults, strictTags).count { it }) {
                            openOptions = false
                            showAllGenres = true
                        }
                    }
                    if (viewModel.migrateFrom == null) {
                        YomuSegmentedTabs(
                            tabs = listOf(
                                YomuSegmentedTab(GlobalSearchMode.SOURCES.name, stringResource(R.string.global_search_mode_sources)),
                                YomuSegmentedTab(GlobalSearchMode.DISCOVER.name, stringResource(R.string.global_search_mode_discover)),
                            ),
                            selectedKey = mode.name,
                            onSelect = { viewModel.setMode(GlobalSearchMode.valueOf(it)) },
                        )
                    }
                    val sourceMode = viewModel.migrateFrom != null || mode == GlobalSearchMode.SOURCES
                    GenreFilterRow(
                        leadingFilter = {
                            if (sourceMode) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
                                        GlassPill(onClick = { showLanguages = true }) {
                                            Row(
                                                Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(Icons.Filled.Translate, null, Modifier.size(16.dp))
                                                Text(
                                                    languagesSummary(languages),
                                                    Modifier.widthIn(max = 140.dp),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    ActiveSearchFilters(content, CatalogResultFilters(strictTags = strictTags), onlyWithResults) {
                                        openOptions = true
                                        showAllGenres = true
                                    }
                                }
                            }
                        },
                        favorites = favoriteTags,
                        onFavorite = viewModel.tagFavorites::toggle,
                        selectedGenres = if (viewModel.migrateFrom == null) selectedGenres.visibleSearchTags(hideAdult || conceal) else emptySet(),
                        onToggleGenre = { viewModel.applyGenres(selectedGenres - it) },
                        onExclude = { viewModel.applyGenres(toggleNormalizedTag(it, selectedGenres, true)) },
                    )
                    if (sourceMode) {
                        val all = results.orEmpty()
                        val answered = all.count { !it.loading }
                        Box(Modifier.fillMaxWidth().padding(horizontal = Dimens.l).height(3.dp)) {
                            when {
                                migrating -> YomuProgressBar(Modifier.fillMaxWidth(), height = 2.dp)
                                answered < all.size -> YomuProgressBar(
                                    progress = answered.toFloat() / all.size,
                                    modifier = Modifier.fillMaxWidth(),
                                    height = 2.dp,
                                )
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = topBarBackdrop) },
    ) { padding ->
        val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
        val sides = Modifier.padding(
            start = padding.calculateStartPadding(direction),
            end = padding.calculateEndPadding(direction),
        )
        val activePane = if (viewModel.migrateFrom == null && mode == GlobalSearchMode.DISCOVER) 1 else 0
        Box(Modifier.fillMaxSize().hazeSource(topBarBackdrop)) {
        TabCrossfade(activePane) { pane ->
            if (pane == 1) {
                when (val dState = discoverResults) {
                    null -> {
                        LaunchedEffect(Unit) { if (focusSearchOnOpen && query.isEmpty() && selectedGenres.isEmpty()) runCatching { focus.requestFocus() } }
                        EmptyState(
                            title = stringResource(R.string.global_search_empty),
                            message = stringResource(R.string.global_search_discover_hint),
                            icon = Icons.Outlined.TravelExplore,
                            modifier = sides.fillMaxSize().padding(top = padding.calculateTopPadding()),
                        )
                    }
                    is UiState.Loading -> Box(
                        sides.fillMaxSize().padding(top = padding.calculateTopPadding()),
                        contentAlignment = Alignment.Center,
                    ) { ExpressiveLoadingIndicator() }
                    is UiState.Error -> ErrorState(
                        error = dState.error,
                        modifier = sides.fillMaxSize().padding(top = padding.calculateTopPadding()),
                        onRetry = viewModel::retryDiscover,
                    )
                    is UiState.Empty -> EmptyState(
                        title = stringResource(R.string.global_search_discover_empty),
                        icon = Icons.Outlined.TravelExplore,
                        modifier = sides.fillMaxSize().padding(top = padding.calculateTopPadding()),
                    )
                    is UiState.Data -> LazyColumn(
                        sides.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = Dimens.l,
                            end = Dimens.l,
                            top = padding.calculateTopPadding() + Dimens.s,
                            bottom = navBarBottomPadding(Dimens.xl),
                        ),
                        verticalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        items(dState.value, key = { "${it.provider}:${it.id}" }) { item ->
                            GlobalDiscoverCard(
                                item = item,
                                onOpen = {
                                    val service = when (item.providerKind) {
                                        MetadataProvider.ANILIST -> TrackService.ANILIST
                                        MetadataProvider.SHIKIMORI -> TrackService.SHIKIMORI
                                        MetadataProvider.MYANIMELIST -> TrackService.MYANIMELIST
                                        else -> null
                                    }
                                    if (service != null) {
                                        onOpenDiscoverTitle(service, item.id)
                                    } else {
                                        viewModel.searchInSources(item.title)
                                    }
                                },
                                onFindInSources = { viewModel.searchInSources(item.title) },
                                onLongClick = if (viewModel.migrateFrom == null) {
                                    {
                                        haptic.perform()
                                        val openAction = {
                                            val service = when (item.providerKind) {
                                                MetadataProvider.ANILIST -> TrackService.ANILIST
                                                MetadataProvider.SHIKIMORI -> TrackService.SHIKIMORI
                                                MetadataProvider.MYANIMELIST -> TrackService.MYANIMELIST
                                                else -> null
                                            }
                                            if (service != null) {
                                                onOpenDiscoverTitle(service, item.id)
                                            } else {
                                                viewModel.searchInSources(item.title)
                                            }
                                        }
                                        val actions = listOf(
                                            RadialAction(Icons.AutoMirrored.Outlined.MenuBook, wheelOpen, shortLabel = wheelOpenShort, onClick = openAction),
                                            RadialAction(ActionIcons.Search, wheelFindInSources, shortLabel = wheelSearchShort) {
                                                viewModel.searchInSources(item.title)
                                            },
                                        )
                                        wheel.open(actions, item.title)
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            } else {
                val list = results
                val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
                val hideInLibrary by viewModel.hideInLibrary.collectAsStateWithLifecycle()
                val libraryTitles by viewModel.libraryTitles.collectAsStateWithLifecycle()
                if (list == null) {
                    LaunchedEffect(Unit) { if (focusSearchOnOpen && query.isEmpty() && selectedGenres.isEmpty()) runCatching { focus.requestFocus() } }
                    Column(sides.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                        if (recentSearches.isNotEmpty()) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    stringResource(CoreR.string.search_recent),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                YomuTextButton(onClick = viewModel::clearRecentSearches) {
                                    Text(stringResource(CoreR.string.clear))
                                }
                            }
                            androidx.compose.foundation.layout.FlowRow(
                                Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                            ) {
                                recentSearches.forEach { term ->
                                    app.yomu.core.ui.components.YomuAssistChip(
                                        onClick = {
                                            viewModel.query.value = term
                                            viewModel.submit()
                                        },
                                        label = { Text(term, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                        }
                        EmptyState(
                            title = stringResource(R.string.global_search_empty),
                            message = stringResource(if (viewModel.migrateFrom != null) R.string.migrate_hint else R.string.global_search_empty_hint),
                            icon = Icons.Outlined.TravelExplore,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    val filteredList = remember(list, hideInLibrary, libraryTitles) {
                        if (!hideInLibrary || libraryTitles.isEmpty()) list
                        else list.map { r ->
                            r.copy(items = r.items.filterNot { it.title.trim().lowercase() in libraryTitles })
                        }
                    }
                    val shown = if (onlyWithResults) filteredList.filter { it.loading || it.error != null || it.items.isNotEmpty() } else filteredList
                    val answered = list.count { !it.loading }
                    LazyColumn(
                        sides.fillMaxSize(),
                        contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = navBarBottomPadding(Dimens.xl)),
                    ) {
                        if (list.isNotEmpty()) {
                            item(key = "hide-in-library") {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                ) {
                                    app.yomu.core.ui.components.YomuFilterChip(
                                        selected = hideInLibrary,
                                        onClick = { viewModel.hideInLibrary.value = !hideInLibrary },
                                        label = { Text(stringResource(CoreR.string.search_hide_in_library)) },
                                    )
                                }
                            }
                        }
                        if (list.isEmpty()) item(key = "no-sources") { EmptyState(title = stringResource(R.string.sources_empty), modifier = Modifier.fillMaxWidth()) }
                        if (list.isNotEmpty()) {
                            item(key = "summary") {
                                Text(
                                    stringResource(R.string.global_search_progress, answered, list.size, list.sumOf { it.items.size }),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                                )
                            }
                        }
                        if (list.isNotEmpty() && shown.isEmpty()) {
                            item(key = "nothing") { EmptyState(title = stringResource(R.string.global_search_nothing), modifier = Modifier.fillMaxWidth().padding(top = Dimens.xl)) }
                        }
                        items(shown, key = { it.sourceId }) { r ->
                            Column(Modifier.fillMaxWidth().padding(vertical = Dimens.s)) {
                                Row(
                                    Modifier.fillMaxWidth()
                                        .clickable { onOpenSource(r.sourceId, activeQuery) }
                                        .padding(start = Dimens.l, end = Dimens.s, top = Dimens.xxs, bottom = Dimens.xxs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    infos[r.sourceId]?.let { info -> SourceIcon(info, Modifier.padding(end = Dimens.m), size = 32.dp) }
                                    Column(Modifier.weight(1f)) {
                                        Text(r.sourceName, style = MaterialTheme.typography.titleSmall)
                                        val base = when {
                                            r.loading -> stringResource(R.string.global_search_loading)
                                            r.error != null -> errorMessage(r.error!!)
                                            r.items.isEmpty() -> stringResource(R.string.browse_nothing)
                                            else -> stringResource(R.string.global_search_found, r.items.size)
                                        }
                                        val unstable = !r.loading && health[r.sourceId]?.unstable == true
                                        val status = if (unstable) base + " · " + stringResource(R.string.source_unstable) else base
                                        Text(
                                            status,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (r.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = if (r.error != null) 3 else 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (r.loading || r.error != null) {
                                        MotionContent(r.loading, Modifier.size(48.dp), label = "source-retry") { loading ->
                                            if (loading) ExpressiveLoadingIndicator(Modifier.size(20.dp))
                                            else {
                                                var retryTrigger by remember { mutableIntStateOf(0) }
                                                GlassIconButton(enabled = !r.loading, onClick = { retryTrigger++; viewModel.retry(r.sourceId) }) {
                                                    RefreshSpinIcon(spinning = false, trigger = retryTrigger, contentDescription = stringResource(CoreR.string.retry))
                                                }
                                            }
                                        }
                                    }
                                    GlassIconButton(onClick = { onOpenSource(r.sourceId, activeQuery) }) {
                                        Icon(ActionIcons.ChevronRight, stringResource(R.string.global_search_open_source))
                                    }
                                }
                                if (r.items.isNotEmpty()) {
                                    LazyRow(
                                        state = rememberSaveable(r.items.firstOrNull()?.url, saver = LazyListState.Saver) { LazyListState() },
                                        contentPadding = PaddingValues(horizontal = Dimens.l), horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                                        items(r.items, key = { it.url }) { item ->
                                            val subtitle = if (viewModel.migrateFrom != null) {
                                                val language = item.language ?: infos[r.sourceId]?.lang
                                                listOfNotNull(
                                                    language?.takeIf { it.isNotBlank() }?.let { langLabel(it) },
                                                    when (SearchRanking.score(item.title, activeQuery)) {
                                                        0 -> stringResource(R.string.migrate_match_exact_title)
                                                        1, 2, 3 -> stringResource(R.string.migrate_match_similar_title)
                                                        else -> null
                                                    },
                                                ).joinToString(" · ").ifBlank { item.author }
                                            } else item.author
                                            Box(Modifier.width(112.dp)) {
                                                BookGridItem(
                                                    title = item.title,
                                                    subtitle = subtitle,
                                                    cover = item.thumbnailUrl,
                                                    progress = 0f,
                                                    onClick = { if (!migrating) viewModel.open(r.sourceId, item) },
                                                    onLongClick = if (viewModel.migrateFrom == null && !migrating) {
                                                        {
                                                            haptic.perform()
                                                            val itemUrl = item.url.takeIf {
                                                                it.startsWith("http://") || it.startsWith("https://")
                                                            } ?: infos[r.sourceId]?.webUrl?.trimEnd('/')?.let { base ->
                                                                "$base/${item.url.trimStart('/')}"
                                                            }
                                                            val actions = buildList {
                                                                add(
                                                                    RadialAction(Icons.AutoMirrored.Outlined.MenuBook, wheelOpen, shortLabel = wheelOpenShort) {
                                                                        viewModel.open(r.sourceId, item)
                                                                    },
                                                                )
                                                                add(
                                                                    RadialAction(Icons.Outlined.Public, wheelOpenSource, shortLabel = wheelSourceShort) {
                                                                        onOpenSource(r.sourceId, activeQuery)
                                                                    },
                                                                )
                                                                if (itemUrl != null && onOpenWebView != null) {
                                                                    add(
                                                                        RadialAction(Icons.Filled.OpenInBrowser, wheelBrowser, shortLabel = wheelBrowserShort) {
                                                                            onOpenWebView(itemUrl)
                                                                        },
                                                                    )
                                                                }
                                                            }
                                                            wheel.open(actions, item.title)
                                                        }
                                                    } else {
                                                        null
                                                    },
                                                )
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
    }

    if (showLanguages) {
        SourceLanguagesSheet(
            all = remember(languageCounts) {
                languageCounts.keys.filter { it.isNotBlank() && it != "all" }.sortedBy(::languageName)
            },
            counts = languageCounts,
            selected = languages,
            onToggle = { viewModel.toggleSearchLanguage(it) },
            onAll = { viewModel.setSearchLanguages(setOf(SourceManager.ALL_LANGUAGES)) },
            onDefault = { viewModel.setSearchLanguages(emptySet()) },
            onDismiss = { showLanguages = false },
        )
    }

    if (showAllGenres) {
        var type by remember { mutableStateOf(content) }
        var strict by remember { mutableStateOf(strictTags) }
        var onlyMatches by remember { mutableStateOf(onlyWithResults) }
        var tagSnapshot by remember(type, languages, hideAdult) { mutableStateOf(SearchTagSnapshot()) }
        LaunchedEffect(type, languages, hideAdult, viewModel.migrateFrom) {
            if (viewModel.migrateFrom == null) {
                viewModel.observeSuggestedTags(type, languages, hideAdult).collect { tagSnapshot = it }
            }
        }
        CatalogFiltersSheet(
            startWithOptions = openOptions,
            showGenres = viewModel.migrateFrom == null,
            optionCount = type.count + listOf(onlyMatches, strict).count { it },
            showOptions = viewModel.migrateFrom != null || mode == GlobalSearchMode.SOURCES,
            hideAdult = hideAdult,
            concealAdult = conceal,
            tagItems = tagSnapshot.tags + remember(rawResults, infos, type) {
                rawResults.orEmpty().flatMap { row ->
                    if (infos[row.sourceId]?.let { !type.accepts(it.content) } == true) return@flatMap emptyList()
                    val adult = infos[row.sourceId]?.isNsfw != false
                    row.items.flatMap { item -> item.genres.map { SearchTagItem(it, adult = adult) } }
                }
            },
            tagsLoading = tagSnapshot.loading,
            favorites = favoriteTags,
            onFavorite = viewModel.tagFavorites::toggle,
            tagsLayout = searchTagsLayout,
            onSelectTagsLayout = viewModel::setSearchTagsLayout,
            options = {
                SearchTypeOptions(type) { type = it }
                SearchGroup(R.string.search_sources_group) {
                    SearchLanguages(languagesSummary(languages)) { showLanguages = true }
                }
                SearchGroup(R.string.search_results_group) {
                    if (viewModel.migrateFrom == null) StrictTagOption(strict) { strict = it }
                    SearchCheck(R.string.global_search_only_results, Icons.Filled.FilterList, onlyMatches) { onlyMatches = it }
                }
            },
            selected = selectedGenres,
            onClear = { type = SearchFormats(); onlyMatches = false; strict = false },
            onApply = { keys ->
                showAllGenres = false
                strictTags = strict
                viewModel.setOnlyWithResults(onlyMatches)
                if (type != content || keys != selectedGenres) viewModel.setContent(type, keys)
            },
            onDismiss = { showAllGenres = false },
        )
    }

    migrationPlan?.let { plan ->
        MigrationPreviewDialog(
            plan = plan,
            categories = migrationCategories,
            busy = migrating,
            onToggle = viewModel::toggleMigrationCategory,
            onApply = viewModel::applyMigration,
            onCancel = viewModel::cancelMigration,
        )
    }
    wheel.state?.let { w ->
        RadialMenu(state = w, dragSelect = wheel.dragSelect, onDismiss = wheel::dismiss)
    }
    }
}

/** The preview of a source migration: what will move, how sure the matching is, and what stays behind. */
@Composable
private fun MigrationPreviewDialog(
    plan: MigrationPlan,
    categories: Set<MigrationCategory>,
    busy: Boolean,
    onToggle: (MigrationCategory) -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit,
) {
    YomuDialog(
        onDismissRequest = { if (!busy) onCancel() },
        title = { Text(stringResource(R.string.migrate_preview_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(stringResource(R.string.migrate_preview_target, plan.fromTitle, plan.targetTitle), style = MaterialTheme.typography.titleSmall)
                plan.targetChapterCount?.let { count ->
                    Text(stringResource(R.string.migrate_target_chapter_count, count), style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    stringResource(R.string.migrate_preview_counts, plan.exact.size, plan.likely.size, plan.ambiguous.size, plan.missing.size),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (plan.matched.any { !it.pagePositionSafe }) {
                    Text(
                        stringResource(R.string.migrate_preview_page_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    stringResource(R.string.migrate_preview_old_kept),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MigrationCategory.entries.forEach { category ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onToggle(category) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YomuCheckbox(checked = category in categories, onCheckedChange = { onToggle(category) })
                        Text(migrationCategoryLabel(category))
                    }
                }
            }
        },
        confirmButton = {
            GlassButton(accent = true, onClick = onApply, enabled = !busy) { Text(stringResource(R.string.migrate_apply)) }
        },
        dismissButton = {
            YomuSecondaryButton(onClick = onCancel, enabled = !busy) { Text(stringResource(R.string.migrate_cancel)) }
        },
    )
}

@Composable
private fun migrationCategoryLabel(category: MigrationCategory): String = when (category) {
    MigrationCategory.PROGRESS -> stringResource(R.string.migrate_category_progress)
    MigrationCategory.BOOKMARKS -> stringResource(R.string.migrate_category_bookmarks)
    MigrationCategory.TABS -> stringResource(R.string.migrate_category_tabs)
    MigrationCategory.FAVORITE -> stringResource(R.string.migrate_category_favorite)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlobalDiscoverCard(
    item: ExternalMetadata,
    onOpen: () -> Unit,
    onFindInSources: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = yomuCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .glassCardPress(interaction)
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onOpen,
                onLongClick = onLongClick,
            ),
    ) {
        YomuListItem(
                        leadingContent = {
                if (!LocalHideCovers.current) {
                    CoverImage(item.coverUrl, item.title, Modifier.size(width = 44.dp, height = 62.dp))
                }
            },
            headlineContent = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
                val supporting = buildList {
                    if (item.subtitle.isNotBlank()) add(item.subtitle)
                    if (item.tags.isNotEmpty()) add(item.tags.take(3).joinToString(" · "))
                }.joinToString(" · ")
                if (supporting.isNotBlank()) {
                    Text(supporting, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            },
            trailingContent = {
                GlassIconButton(onClick = onFindInSources) {
                    Icon(ActionIcons.Search, stringResource(R.string.global_search_find_in_sources))
                }
            },
        )
    }
}
