package app.yomu.feature.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.UiState
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.data.source.AvailableExtension
import app.yomu.domain.catalog.DiscoverOrder
import app.yomu.domain.tracking.TrackSearchResult
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel

private const val HERO_ROTATE_INTERVAL_MS = 6_000L

/** Public browsing lives within the catalog and does not change the reader's library or tracker lists. */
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
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reduceMotion = LocalReduceMotion.current

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DiscoverEvent.OpenTrackerTitle -> onOpenTitle(event.remoteId)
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

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset + 12.dp, bottom = navBarBottomPadding(16.dp)),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "sort-row") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DiscoverOrder.entries, key = { it.name }) { sort ->
                    FilterChip(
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

        if (state.isSectionVisible(DiscoverSection.HERO)) {
            activeItems.getOrNull(heroIndex)?.let { heroTitle ->
                item(key = "hero") {
                    DiscoverHero(heroTitle, state.bannerStyle) { onOpenTitle(heroTitle.remoteId) }
                }
            }
        }

        item(key = "actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onUpdates) {
                    Icon(Icons.Outlined.NewReleases, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.catalog_tab_updates))
                }
                OutlinedButton(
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

        DiscoverOrder.entries.filter { it != state.order }.forEach { otherOrder ->
            val section = otherOrder.toDiscoverSection()
            val carouselItems = state.filtered(otherOrder)
            if (state.isSectionVisible(section) && carouselItems.isNotEmpty()) {
                item(key = "carousel-${otherOrder.name}") {
                    DiscoverCarouselBlock(
                        title = stringResource(otherOrder.label()),
                        items = carouselItems,
                        onOpenTitle = { onOpenTitle(it.remoteId) },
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

        when (val current = state.activeSectionState) {
            is UiState.Loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                    ExpressiveLoadingIndicator()
                }
            }
            is UiState.Error -> item(key = "error") {
                ErrorState(
                    error = current.error,
                    modifier = Modifier.fillMaxWidth(),
                    onRetry = { viewModel.retry(state.order) },
                )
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
            is UiState.Data -> items(current.value, key = { it.remoteId }) { title ->
                DiscoverResultCard(
                    title = title,
                    onClick = { onOpenTitle(title.remoteId) },
                    onFindInSources = { onFindInSources(title.title) },
                )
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
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (include.isNotEmpty() || exclude.isNotEmpty()) {
            item(key = "clear-filters") {
                FilterChip(
                    selected = false,
                    onClick = onClear,
                    leadingIcon = { Icon(Icons.Outlined.Clear, null, Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.discover_clear_filters)) },
                )
            }
        }
        items(genres, key = { it }) { value ->
            val included = value in include
            val excluded = value in exclude
            val cd = when {
                excluded -> stringResource(R.string.discover_filter_exclude_cd, value)
                included -> stringResource(R.string.discover_filter_include_cd, value)
                else -> value
            }
            FilterChip(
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
                    FilterChipDefaults.filterChipColors()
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
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items.take(12), key = { it.remoteId }) { item ->
                ElevatedCard(onClick = { onOpenTitle(item) }, modifier = Modifier.width(124.dp)) {
                    Column {
                        if (!LocalHideCovers.current && item.coverUrl != null) {
                            AsyncImage(
                                model = item.coverUrl,
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth().height(152.dp),
                                contentScale = ContentScale.Crop,
                            )
                        }
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp),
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        ListItem(
            headlineContent = { Text(title.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(title.tags.take(3).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = {
                if (!LocalHideCovers.current && title.coverUrl != null) {
                    AsyncImage(title.coverUrl, null, Modifier.size(44.dp, 62.dp), contentScale = ContentScale.Crop)
                }
            },
            trailingContent = {
                IconButton(onClick = onFindInSources) {
                    Icon(Icons.Outlined.Search, stringResource(R.string.global_search_find_in_sources))
                }
            },
        )
    }
}

@Composable
private fun DiscoverHero(title: TrackSearchResult, style: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        when (style) {
            "PANELS" -> Row(verticalAlignment = Alignment.CenterVertically) {
                if (!LocalHideCovers.current) {
                    AsyncImage(title.coverUrl, null, Modifier.size(108.dp, 145.dp), contentScale = ContentScale.Crop)
                }
                HeroLabel(title, Modifier.weight(1f))
            }
            "SPOTLIGHT" -> Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.BottomStart) {
                if (!LocalHideCovers.current) {
                    AsyncImage(title.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .30f)
                }
                HeroLabel(title)
            }
            else -> Column {
                if (!LocalHideCovers.current && title.coverUrl != null) {
                    AsyncImage(title.coverUrl, null, Modifier.fillMaxWidth().height(116.dp), contentScale = ContentScale.Crop)
                }
                HeroLabel(title)
            }
        }
    }
}

@Composable
private fun HeroLabel(title: TrackSearchResult, modifier: Modifier = Modifier) {
    Column(modifier.padding(16.dp)) {
        Text(title.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(title.tags.take(3).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
    }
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
