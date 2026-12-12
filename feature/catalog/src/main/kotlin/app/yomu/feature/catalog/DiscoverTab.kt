package app.yomu.feature.catalog

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import app.yomu.core.ui.components.YomuFilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import app.yomu.core.ui.components.YomuSecondaryButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.UiState
import app.yomu.core.ui.components.AnimatedCoverPlaceholder
import app.yomu.core.ui.components.BookListItem
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.source.AvailableExtension
import app.yomu.domain.catalog.DiscoverOrder
import app.yomu.domain.model.CatalogEntry
import app.yomu.domain.tracking.TrackSearchResult
import app.yomu.domain.tracking.TrackService
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import app.yomu.core.ui.R as CoreR

private const val HERO_ROTATE_INTERVAL_MS = 6_000L

/** Public browsing lives within the catalog and does not change the reader's library or tracker lists. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverTab(
    topInset: Dp,
    onUpdates: () -> Unit,
    onOpenTitle: (Long) -> Unit,
    onOpenCatalogTitle: (Long) -> Unit = {},
    onFindInSources: (String) -> Unit = {},
    onOpenExtensions: () -> Unit = {},
    onShowMessage: ((String) -> Unit)? = null,
    viewModel: DiscoverViewModel = koinViewModel(),
    showUpdatesButton: Boolean = true,
    headerItems: (LazyListScope.() -> Unit)? = null,
    onRefreshExtra: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    onOpenTrackerTitle: (TrackService, Long) -> Unit = { _, id -> onOpenTitle(id) },
    onOpenSources: (() -> Unit)? = null,
    onOpenLibrary: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reduceMotion = LocalReduceMotion.current
    val refreshState = rememberPullToRefreshState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DiscoverEvent.OpenTrackerTitle -> onOpenTrackerTitle(event.service, event.remoteId)
                is DiscoverEvent.OpenCatalogTitle -> onOpenCatalogTitle(event.entryId)
                is DiscoverEvent.OpenGlobalSearch -> onFindInSources(event.query)
                is DiscoverEvent.Message -> onShowMessage?.invoke(errorMessage(context, event.error))
            }
        }
    }

    val activeItems = state.filtered(state.order)
    var heroIndex by remember(state.order, activeItems.size) { mutableIntStateOf(0) }
    LaunchedEffect(state.autoRotate, activeItems.size, state.order, reduceMotion) {
        if (state.autoRotate && activeItems.size > 1 && !reduceMotion) {
            while (true) {
                delay(HERO_ROTATE_INTERVAL_MS)
                heroIndex = (heroIndex + 1) % activeItems.size
            }
        }
    }

    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = {
            viewModel.refresh()
            onRefreshExtra?.invoke()
        },
        state = refreshState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = refreshState,
                isRefreshing = state.refreshing,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = topInset),
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset + 12.dp, bottom = navBarBottomPadding(16.dp)),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            headerItems?.invoke(this)
            item(key = "sort-row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DiscoverOrder.entries, key = { it.name }) { sort ->
                        YomuFilterChip(
                            selected = sort == state.order,
                            onClick = { viewModel.setOrder(sort) },
                            label = { Text(stringResource(sort.label())) },
                        )
                    }
                }
            }

            if (state.availableGenres.isNotEmpty() || state.includeTags.isNotEmpty() || state.excludeTags.isNotEmpty()) {
                item(key = "genres-row") {
                    DiscoverGenreFilterRow(
                        genres = state.availableGenres,
                        include = state.includeTags,
                        exclude = state.excludeTags,
                        onCycle = viewModel::cycleTag,
                        onClear = viewModel::clearTagFilters,
                    )
                }
            }

            state.activeFallbackService?.let { provider ->
                item(key = "fallback-provider-banner") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = Dimens.m, end = Dimens.xs, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            Text(
                                text = stringResource(R.string.catalog_discover_fallback_provider, provider.displayName),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TextButton(onClick = { viewModel.retryAll() }) {
                                Text(stringResource(CoreR.string.retry))
                            }
                        }
                    }
                }
            }

            if (state.isSectionVisible(DiscoverSection.HERO)) {
                activeItems.getOrNull(heroIndex)?.let { heroTitle ->
                    item(key = "hero") {
                        DiscoverHero(heroTitle, state.bannerStyle) {
                            onOpenTrackerTitle(heroTitle.service, heroTitle.remoteId)
                        }
                    }
                }
            }

            item(key = "actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (showUpdatesButton) {
                        YomuSecondaryButton(onClick = onUpdates) {
                            Icon(Icons.Outlined.NewReleases, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.catalog_tab_updates))
                        }
                    }
                    YomuSecondaryButton(
                        onClick = viewModel::surpriseMe,
                        enabled = !state.surprising,
                    ) {
                        if (state.surprising) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Casino, null, Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.discover_surprise))
                    }
                }
            }

            when (val current = state.activeSectionState) {
                is UiState.Loading -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                        ExpressiveLoadingIndicator()
                    }
                }
                is UiState.Error -> {
                    item(key = "error") {
                        DiscoverFallbackCard(
                            detail = errorMessage(context, current.error),
                            onRetry = { viewModel.retryAll() },
                            onOpenSources = onOpenSources,
                            onOpenLibrary = onOpenLibrary,
                        )
                    }
                    if (state.fallbackCatalogItems.isNotEmpty()) {
                        item(key = "fallback-saved-header") {
                            Text(
                                text = stringResource(R.string.catalog_discover_saved_title),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(top = Dimens.xs),
                            )
                        }
                        items(state.fallbackCatalogItems, key = { "saved-${it.id}" }) { entry ->
                            DiscoverSavedFallbackRow(
                                entry = entry,
                                onClick = { onOpenCatalogTitle(entry.id) },
                            )
                        }
                    }
                }
                is UiState.Empty -> item(key = "empty") {
                    val hasFilters = state.includeTags.isNotEmpty() || state.excludeTags.isNotEmpty()
                    EmptyState(
                        title = stringResource(R.string.discover_empty),
                        actionLabel = if (hasFilters) stringResource(R.string.discover_clear_filters) else null,
                        onAction = if (hasFilters) viewModel::clearTagFilters else null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is UiState.Data -> Unit
            }

            DiscoverOrder.entries.filter { it != state.order }.forEach { otherOrder ->
                val section = otherOrder.toDiscoverSection()
                val carouselItems = state.filtered(otherOrder)
                if (state.isSectionVisible(section) && carouselItems.isNotEmpty()) {
                    item(key = "carousel-${otherOrder.name}") {
                        DiscoverCarouselBlock(
                            title = stringResource(otherOrder.label()),
                            items = carouselItems,
                            onOpenTitle = { onOpenTrackerTitle(it.service, it.remoteId) },
                            onSeeAll = {
                                viewModel.setOrder(otherOrder)
                                scope.launch {
                                    if (reduceMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
                                }
                            },
                        )
                    }
                }
            }

            if (state.isSectionVisible(DiscoverSection.RECOMMENDED_EXTENSIONS)) {
                item(key = "recommended-extensions") {
                    RecommendedExtensionsBlock(
                        extensions = state.recommendedExtensions,
                        installingPkgs = state.installingPkgs,
                        hasStores = state.hasExtensionStores,
                        onInstall = viewModel::installExtension,
                        onManage = onOpenExtensions,
                    )
                }
            }

            val currentData = state.activeSectionState as? UiState.Data
            if (currentData != null) {
                item(key = "active-section-header") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(state.order.label()),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = pluralStringResource(R.plurals.discover_titles_count, currentData.value.size, currentData.value.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(currentData.value, key = { "${it.service.id}-${it.remoteId}" }) { title ->
                    DiscoverResultCard(
                        title = title,
                        onClick = { onOpenTrackerTitle(title.service, title.remoteId) },
                        onFindInSources = { onFindInSources(title.title) },
                    )
                }
                if (state.activeLoadingMore || state.activeLoadMoreError != null || state.activeHasMore) {
                    item(key = "load-more") {
                        when {
                            state.activeLoadingMore -> Box(
                                Modifier.fillMaxWidth().padding(vertical = Dimens.s),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                            state.activeLoadMoreError != null -> Row(
                                Modifier.fillMaxWidth().padding(vertical = Dimens.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                            ) {
                                Text(
                                    errorMessage(context, state.activeLoadMoreError!!),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TextButton(onClick = { viewModel.loadMore() }) {
                                    Text(stringResource(R.string.tracker_page_retry))
                                }
                            }
                            state.activeHasMore -> Box(
                                Modifier.fillMaxWidth().padding(vertical = Dimens.xs),
                                contentAlignment = Alignment.Center,
                            ) {
                                YomuSecondaryButton(onClick = { viewModel.loadMore() }) {
                                    Text(stringResource(R.string.tracker_page_load_more))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverGenreFilterRow(
    genres: List<String>,
    include: Set<String>,
    exclude: Set<String>,
    onCycle: (String) -> Unit,
    onClear: () -> Unit,
) {
    val orderedGenres = remember(genres, include, exclude) {
        val active = genres.filter { it in include || it in exclude }
        val rest = genres.filterNot { it in include || it in exclude }
        active + rest
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (include.isNotEmpty() || exclude.isNotEmpty()) {
            item(key = "clear-filters") {
                YomuFilterChip(
                    selected = false,
                    onClick = onClear,
                    leadingIcon = { Icon(Icons.Outlined.Clear, null, Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.discover_clear_filters)) },
                )
            }
        }
        items(orderedGenres, key = { it }) { value ->
            val included = value in include
            val excluded = value in exclude
            val cd = when {
                excluded -> stringResource(R.string.discover_filter_exclude_cd, value)
                included -> stringResource(R.string.discover_filter_include_cd, value)
                else -> value
            }
            YomuFilterChip(
                selected = included || excluded,
                onClick = { onCycle(value) },
                modifier = Modifier.semantics { contentDescription = cd },
                leadingIcon = when {
                    included -> { { Icon(Icons.Outlined.Add, null, Modifier.size(16.dp)) } }
                    excluded -> { { Icon(Icons.Outlined.Close, null, Modifier.size(16.dp)) } }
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
                label = { Text(value) },
            )
        }
    }
}

@Composable
private fun DiscoverCarouselBlock(
    title: String,
    items: List<TrackSearchResult>,
    onOpenTitle: (TrackSearchResult) -> Unit,
    onSeeAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onSeeAll) {
                Text(stringResource(R.string.tracker_page_more))
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items.take(12), key = { it.remoteId }) { item ->
                ElevatedCard(onClick = { onOpenTitle(item) }, modifier = Modifier.width(100.dp)) {
                    Column {
                        Box(Modifier.fillMaxWidth()) {
                            CoverImage(item.coverUrl, item.title, Modifier.fillMaxWidth())
                            item.score?.let { score ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Icon(Icons.Filled.Star, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                                        Text("${score.toInt()}%", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelMedium,
                            minLines = 2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendedExtensionsBlock(
    extensions: List<AvailableExtension>,
    installingPkgs: Set<String>,
    hasStores: Boolean,
    onInstall: (AvailableExtension) -> Unit,
    onManage: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.discover_recommended_extensions),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onManage) {
                Text(stringResource(R.string.discover_extensions_manage))
            }
        }
        if (extensions.isEmpty()) {
            OutlinedCard(onClick = onManage, modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Extension, null) },
                    headlineContent = { Text(stringResource(R.string.discover_extension_browse_stores)) },
                    supportingContent = {
                        if (!hasStores) {
                            Text(stringResource(R.string.discover_extension_add_store_hint))
                        }
                    },
                )
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(extensions, key = { it.pkg }) { ext ->
                    val busy = ext.pkg in installingPkgs
                    ElevatedCard(Modifier.width(188.dp)) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(ext.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${langLabel(ext.lang)} · v${ext.versionName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TextButton(onClick = { onInstall(ext) }, enabled = !busy) {
                                Text(
                                    stringResource(
                                        if (busy) R.string.discover_extension_installing else R.string.discover_extension_install,
                                    ),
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
private fun DiscoverResultCard(
    title: TrackSearchResult,
    onClick: () -> Unit,
    onFindInSources: () -> Unit,
) {
    Card(onClick = onClick) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Dimens.m, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            CoverImage(title.coverUrl, title.title, Modifier.width(48.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xxs)) {
                Text(title.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = formatDiscoverMeta(title)
                if (meta != null) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val tags = title.tags.take(3).joinToString(" · ")
                if (tags.isNotEmpty()) {
                    Text(
                        tags,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            GlassIconButton(onClick = onFindInSources) {
                Icon(Icons.Outlined.Search, stringResource(R.string.global_search_find_in_sources))
            }
        }
    }
}

@Composable
private fun DiscoverHero(title: TrackSearchResult, style: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        when (style) {
            "PANELS" -> Row(
                Modifier.padding(Dimens.m),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                if (!LocalHideCovers.current) {
                    CoverImage(title.coverUrl, title.title, Modifier.width(96.dp).clip(MaterialTheme.shapes.medium))
                }
                HeroLabel(title, Modifier.weight(1f), showDescription = true)
            }
            "SPOTLIGHT" -> Box(Modifier.fillMaxWidth().height(196.dp), contentAlignment = Alignment.BottomStart) {
                if (!LocalHideCovers.current) {
                    if (title.coverUrl != null) {
                        AsyncImage(title.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        AnimatedCoverPlaceholder(title.title, Modifier.fillMaxSize())
                    }
                }
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.35f to Color.Black.copy(alpha = 0.25f),
                            1f to Color.Black.copy(alpha = 0.84f),
                        ),
                    ),
                )
                HeroLabel(title, Modifier.fillMaxWidth(), lightOnDark = !LocalHideCovers.current, showDescription = false)
            }
            else -> Column {
                if (!LocalHideCovers.current && title.coverUrl != null) {
                    Box(Modifier.fillMaxWidth().height(124.dp)) {
                        AnimatedCoverPlaceholder(title.title, Modifier.fillMaxSize())
                        AsyncImage(title.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                HeroLabel(title, showDescription = true)
            }
        }
    }
}

@Composable
private fun HeroLabel(
    title: TrackSearchResult,
    modifier: Modifier = Modifier,
    lightOnDark: Boolean = false,
    showDescription: Boolean = false,
) {
    val primaryColor = if (lightOnDark) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (lightOnDark) Color.White.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant
    val accentColor = if (lightOnDark) Color.White else MaterialTheme.colorScheme.primary
    Column(modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(Dimens.xxs)) {
        Text(
            title.title,
            style = MaterialTheme.typography.headlineSmall,
            color = primaryColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = formatDiscoverMeta(title)
        if (meta != null) {
            Text(meta, style = MaterialTheme.typography.labelLarge, color = accentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val tags = title.tags.take(3).joinToString(" · ")
        if (tags.isNotEmpty()) {
            Text(tags, style = MaterialTheme.typography.bodySmall, color = secondaryColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (showDescription) {
            title.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondaryColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = Dimens.xxs),
                )
            }
        }
    }
}

@Composable
private fun formatDiscoverMeta(title: TrackSearchResult): String? {
    val score = title.score?.let { "★ ${it.toInt()}%" }
    val format = when (title.format?.uppercase()) {
        "MANGA" -> stringResource(R.string.content_manga)
        "NOVEL", "LIGHT_NOVEL" -> stringResource(R.string.tracker_format_novel)
        else -> title.format?.lowercase()?.replace('_', ' ')?.replaceFirstChar { it.titlecase() }
    }
    return listOfNotNull(score, title.year?.toString(), format).joinToString(" · ").takeIf { it.isNotEmpty() }
}

private fun DiscoverOrder.label() = when (this) {
    DiscoverOrder.TRENDING -> R.string.discover_trending
    DiscoverOrder.POPULAR -> R.string.discover_popular
    DiscoverOrder.NEW -> R.string.discover_new
}

private fun DiscoverOrder.toDiscoverSection(): DiscoverSection = when (this) {
    DiscoverOrder.TRENDING -> DiscoverSection.TRENDING
    DiscoverOrder.POPULAR -> DiscoverSection.POPULAR
    DiscoverOrder.NEW -> DiscoverSection.NEW
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoverFallbackCard(
    detail: String,
    onRetry: () -> Unit,
    onOpenSources: (() -> Unit)?,
    onOpenLibrary: (() -> Unit)?,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.catalog_discover_unavailable_title),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Text(
                text = stringResource(R.string.catalog_discover_unavailable_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                GlassButton(onClick = onRetry) {
                    Text(stringResource(CoreR.string.retry))
                }
                if (onOpenSources != null) {
                    YomuSecondaryButton(onClick = onOpenSources) {
                        Text(stringResource(R.string.catalog_tab_sources))
                    }
                }
                if (onOpenLibrary != null) {
                    TextButton(onClick = onOpenLibrary) {
                        Text(stringResource(R.string.catalog_tab_library))
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverSavedFallbackRow(
    entry: CatalogEntry,
    onClick: () -> Unit,
) {
    BookListItem(
        title = entry.title,
        subtitle = entry.author,
        cover = entry.coverUrl,
        progress = 0f,
        meta = if (entry.favorite) stringResource(R.string.in_library) else "",
        onClick = onClick,
    )
}
