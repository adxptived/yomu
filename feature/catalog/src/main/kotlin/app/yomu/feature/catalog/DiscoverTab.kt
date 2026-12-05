package app.yomu.feature.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.datastore.AppSettings
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.LocalHideCovers
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.data.catalog.MetadataRepository
import app.yomu.domain.catalog.DiscoverFilters
import app.yomu.domain.catalog.DiscoverOrder
import app.yomu.domain.tracking.TrackSearchResult
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import app.yomu.core.ui.R as CoreR

/** Public browsing lives within the catalog and does not change the reader's library or tracker lists. */
@Composable
internal fun DiscoverTab(topInset: Dp, onUpdates: () -> Unit, onOpenTitle: (Long) -> Unit) {
    val metadata = koinInject<MetadataRepository>()
    val settings = koinInject<AppSettings>()
    val showBanner by settings.discoverHiddenCarousels.flow.collectAsStateWithLifecycle(initialValue = false)
    val rotate by settings.discoverBannerAutoRotate.flow.collectAsStateWithLifecycle(initialValue = false)
    val style by settings.discoverBannerStyle.flow.collectAsStateWithLifecycle(initialValue = "CARD")
    var order by rememberSaveable { mutableStateOf(DiscoverOrder.TRENDING) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<TrackSearchResult>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(order, retry) {
        failed = false
        results = null
        try {
            results = metadata.browseDiscover(order)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    val filters = DiscoverFilters(include = setOfNotNull(genre))
    val filtered = results.orEmpty().filter { filters.accepts(it.tags.toSet()) }
    val genres = results.orEmpty().flatMap { it.tags }.distinct().sorted()
    val reduceMotion = LocalReduceMotion.current
    var heroIndex by remember(order, genre, results) { mutableIntStateOf(0) }
    LaunchedEffect(rotate, reduceMotion, showBanner, filtered.size) {
        if (rotate && !reduceMotion && !showBanner && filtered.size > 1) {
            while (true) {
                delay(6500)
                heroIndex = (heroIndex + 1) % minOf(5, filtered.size)
            }
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset + 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DiscoverOrder.entries.forEach { sort ->
                    FilterChip(
                        selected = sort == order,
                        onClick = { order = sort; genre = null },
                        label = { Text(stringResource(sort.label())) },
                    )
                }
            }
        }
        if (genres.isNotEmpty()) item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(genres, key = { it }) { value ->
                    FilterChip(value == genre, { genre = if (value == genre) null else value }, label = { Text(value) })
                }
            }
        }
        if (!showBanner) filtered.getOrNull(heroIndex)?.let { title ->
            item { DiscoverHero(title, style) { onOpenTitle(title.remoteId) } }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onUpdates) { Text(stringResource(R.string.catalog_tab_updates)) }
                TextButton(onClick = { filtered.randomOrNull()?.let { onOpenTitle(it.remoteId) } }, enabled = filtered.isNotEmpty()) {
                    Text(stringResource(R.string.discover_surprise))
                }
            }
        }
        when {
            failed -> item {
                Text(stringResource(R.string.discover_error))
                TextButton(onClick = { retry++ }) { Text(stringResource(CoreR.string.retry)) }
            }
            results == null -> item {
                Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) { ExpressiveLoadingIndicator() }
            }
            filtered.isEmpty() -> item { Text(stringResource(R.string.discover_empty)) }
            else -> items(filtered, key = { it.remoteId }) { title ->
                Card(onClick = { onOpenTitle(title.remoteId) }) {
                    ListItem(
                        headlineContent = { Text(title.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(title.tags.take(3).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingContent = {
                            if (!LocalHideCovers.current && title.coverUrl != null) {
                                AsyncImage(title.coverUrl, null, Modifier.size(44.dp, 62.dp), contentScale = ContentScale.Crop)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverHero(title: TrackSearchResult, style: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        when (style) {
            "PANELS" -> Row(verticalAlignment = Alignment.CenterVertically) {
                if (!LocalHideCovers.current) AsyncImage(title.coverUrl, null, Modifier.size(108.dp, 145.dp), contentScale = ContentScale.Crop)
                HeroLabel(title, Modifier.weight(1f))
            }
            "SPOTLIGHT" -> Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.BottomStart) {
                if (!LocalHideCovers.current) AsyncImage(title.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .30f)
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
