package app.yomu.feature.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.BookGridItem
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.SkeletonBox
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuCompactCard
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.source.SourceInfo
import app.yomu.source.SItem
import app.yomu.source.Status
import app.yomu.source.SourceContent
import app.yomu.core.ui.R as CoreR

/**
 * Source-only Catalog Hub (`All` mode): top auto-rotating Hero Carousel, optional Concept A content-type pill bar,
 * and feed sections sourced strictly from active [CatalogSource] instances.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourceHubFeed(
    ready: Boolean,
    heroSlides: List<HeroSlide>,
    sections: List<SourceFeedSection>,
    availableTypes: List<SourceContent>,
    selectedType: SourceContent?,
    refreshing: Boolean,
    topInset: Dp,
    listState: LazyListState = rememberLazyListState(),
    onRefresh: () -> Unit,
    onSelectType: (SourceContent?) -> Unit,
    onOpenHeroSlide: (HeroSlide) -> Unit,
    onOpenSource: (SourceFeedSection) -> Unit,
    onOpenItem: (Long, SItem) -> Unit,
    onQuickPreview: (SourceInfo, SItem) -> Unit,
    onRetrySection: (SourceFeedSection) -> Unit,
    onOpenSources: () -> Unit,
    onAddSource: () -> Unit,
    headerItems: (LazyListScope.() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val byStatus = remember(sections) {
        sections.flatMap { section -> section.items.map { item -> section.source to item } }
            .distinctBy { (source, item) -> source.id to item.url }
            .groupBy { (_, item) -> item.status }
    }
    var openStatus by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }
    openStatus?.let { status ->
        val entries = byStatus[status].orEmpty()
        YomuSheet(onDismiss = { openStatus = null }) {
            LazyColumn {
                item { YomuSectionHeader(title = stringResource(statusShelfLabel(status))) }
                items(entries, key = { (source, item) -> "${source.id}:${item.url}" }) { (source, item) ->
                    ListItem(
                        headlineContent = { Text(item.title) },
                        supportingContent = { Text(source.name) },
                        leadingContent = { CoverImage(item.thumbnailUrl, item.title, Modifier.width(40.dp)) },
                        modifier = Modifier.clickable { openStatus = null; onOpenItem(source.id, item) },
                    )
                }
            }
        }
    }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(top = topInset + Dimens.s, bottom = navBarBottomPadding(Dimens.xl)),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            if (heroSlides.isNotEmpty()) {
                item(key = "hero-carousel") {
                    CatalogHeroCarousel(
                        slides = heroSlides,
                        onOpenSlide = onOpenHeroSlide,
                    )
                }
            }

            if (availableTypes.size >= 2) {
                item(key = "content-types") {
                    ShelfFilterMenu(
                        types = availableTypes,
                        selected = selectedType,
                        onSelect = onSelectType,
                    )
                }
            }

            listOf(Status.ONGOING, Status.COMPLETED).forEach { status ->
                val entries = byStatus[status].orEmpty()
                if (entries.isNotEmpty()) item(key = "status-$status") {
                    Column {
                        YomuSectionHeader(
                            title = stringResource(statusShelfLabel(status)),
                            actionLabel = stringResource(R.string.catalog_all),
                            onAction = { openStatus = status },
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = Dimens.l),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                        ) {
                            items(entries.take(8), key = { (source, item) -> "${source.id}:${item.url}" }) { (source, item) ->
                                Box(Modifier.width(112.dp)) {
                                    BookGridItem(
                                        title = item.title, subtitle = source.name, cover = item.thumbnailUrl, progress = 0f,
                                        onClick = { onOpenItem(source.id, item) }, onLongClick = { onQuickPreview(source, item) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            headerItems?.invoke(this)

            when {
                !ready && sections.isEmpty() -> {
                    item(key = "hub-loading") {
                        SkeletonList(Modifier.fillMaxWidth())
                    }
                }
                sections.isEmpty() -> {
                    item(key = "hub-empty") {
                        EmptyState(
                            title = stringResource(R.string.catalog_hub_empty_title),
                            message = stringResource(R.string.catalog_hub_empty_hint),
                            icon = Icons.Outlined.Explore,
                            actionLabel = stringResource(R.string.catalog_tab_sources),
                            onAction = onOpenSources,
                            secondaryActionLabel = stringResource(R.string.connection_title),
                            onSecondaryAction = onAddSource,
                            modifier = Modifier.fillParentMaxWidth(),
                        )
                    }
                }
                else -> {
                    items(sections, key = { "src-${it.source.id}-${it.browseTab}" }) { section ->
                        SourceFeedSectionBlock(
                            section = section,
                            onOpenSource = { onOpenSource(section) },
                            onOpenItem = { item -> onOpenItem(section.source.id, item) },
                            onQuickPreview = { item -> onQuickPreview(section.source, item) },
                            onRetry = { onRetrySection(section) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfFilterMenu(
    types: List<SourceContent>,
    selected: SourceContent?,
    onSelect: (SourceContent?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val active = selected?.takeIf { it in types }
    Box(Modifier.padding(horizontal = Dimens.l)) {
        TextButton(onClick = { expanded = true }) {
            Text(stringResource(active?.hubLabelRes() ?: R.string.catalog_shelf_filter))
        }
        YomuDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            (listOf(null) + types).forEach { type ->
                YomuMenuItem(
                    text = stringResource(type?.hubLabelRes() ?: R.string.catalog_all),
                    selected = type == active,
                    onClick = { expanded = false; onSelect(type) },
                )
            }
        }
    }
}

@Composable
private fun SourceFeedSectionBlock(
    section: SourceFeedSection,
    onOpenSource: () -> Unit,
    onOpenItem: (SItem) -> Unit,
    onQuickPreview: (SItem) -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        YomuSectionHeader(
            title = if (section.fromCache) section.group.title else stringResource(
                R.string.catalog_source_shelf,
                stringResource(if (section.browseTab == BrowseTab.LATEST) R.string.browse_latest else R.string.browse_popular),
                section.group.title,
            ),
            modifier = Modifier.testTag("hub-section-header-${section.source.id}-${section.browseTab}"),
            leading = { SourceIcon(section.source, size = 24.dp) },
            countLabel = if (section.fromCache) stringResource(R.string.catalog_cached_badge) else null,
            actionLabel = stringResource(R.string.catalog_all),
            onAction = onOpenSource,
        )

        when {
            section.loading && section.items.isEmpty() -> {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = Dimens.l),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                    userScrollEnabled = false,
                ) {
                    items(4) {
                        SkeletonBox(Modifier.width(112.dp).aspectRatio(2f / 3f))
                    }
                }
            }
            section.error != null && section.items.isEmpty() -> {
                YomuCompactCard(Modifier.fillMaxWidth().padding(horizontal = Dimens.l)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = Dimens.m, end = Dimens.s, top = Dimens.s, bottom = Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        Text(
                            text = errorMessage(section.error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetry) {
                            Text(stringResource(CoreR.string.retry))
                        }
                    }
                }
            }
            section.items.isEmpty() -> {
                Text(
                    text = stringResource(R.string.catalog_hub_section_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                )
            }
            else -> {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = Dimens.l),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    items(section.items, key = { "${section.source.id}:${it.url}" }) { item ->
                        Box(Modifier.width(112.dp)) {
                            BookGridItem(
                                title = item.title,
                                subtitle = item.author,
                                cover = item.thumbnailUrl,
                                progress = 0f,
                                onClick = { onOpenItem(item) },
                                onLongClick = { onQuickPreview(item) },
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun SourceContent.hubLabelRes(): Int = when (this) {
    SourceContent.MANGA -> R.string.catalog_type_manga
    SourceContent.NOVEL -> R.string.catalog_type_novels
    SourceContent.BOOK -> R.string.catalog_type_books
    SourceContent.AUDIO -> R.string.catalog_type_audio
}

private fun statusShelfLabel(status: Int) = if (status == Status.ONGOING) R.string.status_ongoing else R.string.status_completed
