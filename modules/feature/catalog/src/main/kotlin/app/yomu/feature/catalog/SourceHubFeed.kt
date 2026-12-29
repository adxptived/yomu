package app.yomu.feature.catalog

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuPullToRefresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.BookGridItem
import app.yomu.core.ui.components.BookListItem
import app.yomu.core.ui.components.CoverImage
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonBox
import app.yomu.core.ui.components.SkeletonGroup
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.YomuCompactCard
import app.yomu.core.ui.components.YomuOptions
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.YomuSectionHeader
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassCardPress
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.components.yomuCardBorder
import app.yomu.core.ui.theme.Dimens
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.yomu.data.catalog.HistoryEntry
import app.yomu.data.source.SourceInfo
import app.yomu.source.SItem
import app.yomu.source.SourceContent
import app.yomu.source.Status

/**
 * Source-only Catalog Hub (`All` mode): top auto-rotating Hero Carousel, optional Concept A content-type pill bar,
 * optional continue/updates strip, fresh releases shelf, and feed sections sourced strictly from active [CatalogSource] instances.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourceHubFeed(
    ready: Boolean,
    heroSlides: List<HeroSlide>,
    freshReleases: List<HeroSlide> = emptyList(),
    sections: List<SourceFeedSection>,
    offline: Boolean = false,
    onOpenDownloads: () -> Unit = {},
    availableTypes: List<SourceContent>,
    selectedType: SourceContent?,
    refreshing: Boolean,
    topInset: Dp,
    listState: LazyListState = rememberLazyListState(),
    favoriteUrlsBySource: Map<Long, Set<String>> = emptyMap(),
    continueItem: HistoryEntry? = null,
    unreadUpdatesCount: Int = 0,
    onRefresh: () -> Unit,
    onShuffleHero: () -> Unit = {},
    onSelectType: (SourceContent?) -> Unit,
    onOpenHeroSlide: (HeroSlide) -> Unit,
    onLongClickHeroSlide: (HeroSlide) -> Unit = {},
    onToggleLibraryHeroSlide: ((HeroSlide) -> Unit)? = null,
    onGenreClick: ((String) -> Unit)? = null,
    onOpenSource: (SourceFeedSection) -> Unit,
    onOpenItem: (Long, SItem) -> Unit,
    onLongClickItem: (SourceInfo, SItem) -> Unit,
    buildItemWheelActions: ((SourceInfo, SItem, () -> Unit) -> List<RadialAction>)? = null,
    onReadContinue: (HistoryEntry) -> Unit = {},
    onLongClickContinue: (HistoryEntry) -> Unit = {},
    onOpenUpdates: () -> Unit = {},
    onRetrySection: (SourceFeedSection) -> Unit,
    onOpenSources: () -> Unit,
    onAddSource: () -> Unit,
    headerItems: (LazyListScope.() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val offlineFailures = remember(offline, sections) {
        if (!offline) emptyList() else sections.filter { it.items.isEmpty() && !it.loading && it.error.isConnectivityFailure() }
    }
    val visibleSections = remember(sections, offlineFailures) {
        if (offlineFailures.isEmpty()) sections else sections - offlineFailures.toSet()
    }
    val heroKeys = remember(heroSlides) {
        heroSlides.mapTo(HashSet()) { "${it.source.id}:${it.item.url}" }
    }
    val byStatus = remember(sections) {
        val seen = HashMap<Long, MutableSet<String>>()
        val shelves = HashMap<Int, MutableList<Pair<SourceInfo, SItem>>>()
        for (section in sections) {
            val urls = seen.getOrPut(section.source.id) { HashSet() }
            for (item in section.items) {
                // First occurrence wins even when another feed disagrees about status.
                if (!urls.add(item.url)) continue
                if (item.status == Status.ONGOING || item.status == Status.COMPLETED) {
                    shelves.getOrPut(item.status) { ArrayList() }.add(section.source to item)
                }
            }
        }
        shelves
    }
    var openStatus by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Int?>(null) }
    openStatus?.let { status ->
        val entries = byStatus[status].orEmpty()
        YomuSheet(onDismiss = { openStatus = null }) {
            val sheetWheel = rememberRadialWheelController()
            val sheetHaptic = rememberHaptic()
            Box(Modifier.fillMaxWidth().radialHost(sheetWheel)) {
                Column(Modifier.fillMaxWidth()) {
                    SheetTitle(stringResource(statusShelfLabel(status)))
                    LazyColumn(contentPadding = PaddingValues(bottom = Dimens.l)) {
                        items(entries, key = { (source, item) -> "${source.id}:${item.url}" }) { (source, item) ->
                            val inLib = item.url in favoriteUrlsBySource[source.id].orEmpty()
                            BookListItem(
                                title = item.title,
                                subtitle = source.name,
                                cover = item.thumbnailUrl,
                                progress = 0f,
                                meta = if (inLib) stringResource(R.string.in_library) else null,
                                onClick = { openStatus = null; onOpenItem(source.id, item) },
                                onLongClick = {
                                    if (buildItemWheelActions != null) {
                                        sheetHaptic.perform()
                                        sheetWheel.open(
                                            buildItemWheelActions(source, item) { openStatus = null },
                                            item.title,
                                        )
                                    } else {
                                        openStatus = null
                                        onLongClickItem(source, item)
                                    }
                                },
                                modifier = Modifier.padding(horizontal = Dimens.xs).clip(RoundedCornerShape(16.dp)),
                            )
                        }
                    }
                }
                sheetWheel.state?.let { w ->
                    RadialMenu(state = w, dragSelect = sheetWheel.dragSelect, onDismiss = sheetWheel::dismiss)
                }
            }
        }
    }
    val feedBackdrop = rememberHazeState()
    YomuPullToRefresh(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        indicatorTopPadding = topInset,
        backdrop = feedBackdrop,
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().hazeSource(feedBackdrop).testTag("catalog-discover"),
            state = listState,
            contentPadding = PaddingValues(top = topInset + Dimens.s, bottom = navBarBottomPadding(Dimens.xl)),
            verticalArrangement = Arrangement.spacedBy(Dimens.l),
        ) {
            // Keep the first key stable while the carousel loads above the other shelves.
            item(key = "hero-carousel") {
                if (heroSlides.isNotEmpty()) {
                    CatalogHeroCarousel(
                        slides = heroSlides,
                        onOpenSlide = onOpenHeroSlide,
                        favoriteUrlsBySource = favoriteUrlsBySource,
                        onLongClickSlide = onLongClickHeroSlide,
                        onToggleLibrary = onToggleLibraryHeroSlide,
                        onGenreClick = onGenreClick,
                        onShuffle = onShuffleHero,
                    )
                } else if (sections.any { it.loading }) {
                    CatalogHeroSkeleton()
                }
            }

            if (availableTypes.size >= 2) {
                item(key = "content-types") {
                    ShelfFormats(
                        types = availableTypes,
                        selected = selectedType,
                        onSelect = onSelectType,
                    )
                }
            }

            if (continueItem != null || unreadUpdatesCount > 0) {
                item(key = "quick-resume") {
                    QuickResumeStrip(
                        continueItem = continueItem,
                        unreadUpdatesCount = unreadUpdatesCount,
                        onReadContinue = onReadContinue,
                        onLongClickContinue = onLongClickContinue,
                        onOpenUpdates = onOpenUpdates,
                    )
                }
            }

            headerItems?.invoke(this)

            if (freshReleases.isNotEmpty()) {
                item(key = "fresh-releases") {
                    FreshReleasesShelf(
                        slides = freshReleases,
                        favoriteUrlsBySource = favoriteUrlsBySource,
                        onOpenSlide = onOpenHeroSlide,
                        onLongClickSlide = onLongClickHeroSlide,
                    )
                }
            }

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
                    if (offlineFailures.isNotEmpty()) {
                        item(key = "hub-offline") {
                            EmptyState(
                                title = stringResource(CoreR.string.error_no_network),
                                actionLabel = stringResource(CoreR.string.retry),
                                onAction = { offlineFailures.forEach(onRetrySection) },
                                secondaryActionLabel = stringResource(R.string.catalog_downloads),
                                onSecondaryAction = onOpenDownloads,
                                modifier = Modifier.fillParentMaxWidth(),
                            )
                        }
                    }
                    items(visibleSections, key = { "src-${it.source.id}-${it.browseTab}" }) { section ->
                        SourceFeedSectionBlock(
                            section = section,
                            inLibrary = favoriteUrlsBySource[section.source.id].orEmpty(),
                            heroKeys = heroKeys,
                            onOpenSource = { onOpenSource(section) },
                            onOpenItem = { item -> onOpenItem(section.source.id, item) },
                            onLongClickItem = { item -> onLongClickItem(section.source, item) },
                            onRetry = { onRetrySection(section) },
                        )
                    }
                }
            }

            listOf(Status.ONGOING, Status.COMPLETED).forEach { status ->
                val allStatus = byStatus[status].orEmpty()
                val deduped = allStatus.asSequence().filterNot { (source, item) -> "${source.id}:${item.url}" in heroKeys }.take(8).toList()
                val entries = deduped.ifEmpty { allStatus.take(8) }
                if (entries.isNotEmpty()) item(key = "status-$status") {
                    Column {
                        YomuSectionHeader(
                            title = stringResource(statusShelfLabel(status)),
                            actionLabel = stringResource(R.string.catalog_all),
                            onAction = { openStatus = status },
                        )
                        val shelf = rememberLazyListState()
                        LazyRow(
                            state = shelf,
                            contentPadding = PaddingValues(horizontal = Dimens.l),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                        ) {
                            items(entries, key = { (source, item) -> "${source.id}:${item.url}" }) { (source, item) ->
                                Box(Modifier.width(112.dp).catalogCardSwipe(shelf, plainCover = true)) {
                                    val inLib = item.url in favoriteUrlsBySource[source.id].orEmpty()
                                    BookGridItem(
                                        title = item.title,
                                        subtitle = source.name,
                                        cover = item.thumbnailUrl,
                                        progress = 0f,
                                        badge = if (inLib) "✓" else null,
                                        onClick = { onOpenItem(source.id, item) },
                                        onLongClick = { onLongClickItem(source, item) },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickResumeStrip(
    continueItem: HistoryEntry?,
    unreadUpdatesCount: Int,
    onReadContinue: (HistoryEntry) -> Unit,
    onLongClickContinue: (HistoryEntry) -> Unit,
    onOpenUpdates: () -> Unit,
) {
    val configuration = LocalConfiguration.current
    val stacked = continueItem != null && unreadUpdatesCount > 0 &&
        (configuration.screenWidthDp < 340 || configuration.fontScale >= 1.3f)

    val continueCard: @Composable (Modifier) -> Unit = { cardModifier ->
        if (continueItem != null) {
            val interaction = remember { MutableInteractionSource() }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = yomuCardBorder(),
                modifier = cardModifier
                    .glassCardPress(interaction)
                    .clip(MaterialTheme.shapes.medium)
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = { onReadContinue(continueItem) },
                        onLongClick = { onLongClickContinue(continueItem) },
                    ).catalogCardSwipe(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.m, vertical = Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    CoverImage(
                        continueItem.coverUrl,
                        continueItem.entryTitle,
                        Modifier.size(width = 36.dp, height = 50.dp).clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.catalog_continue_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = continueItem.entryTitle,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = continueItem.chapter.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    val updatesPill: @Composable () -> Unit = {
        if (unreadUpdatesCount > 0) {
            GlassPill(
                onClick = onOpenUpdates,
                selected = true,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Dimens.m, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.NewReleases, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = pluralStringResource(R.plurals.catalog_updates_badge, unreadUpdatesCount, unreadUpdatesCount),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }

    if (stacked) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            continueCard(Modifier.fillMaxWidth())
            updatesPill()
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (continueItem != null) {
                continueCard(Modifier.weight(1f))
            }
            updatesPill()
        }
    }
}

@Composable
private fun FreshReleasesShelf(
    slides: List<HeroSlide>,
    favoriteUrlsBySource: Map<Long, Set<String>>,
    onOpenSlide: (HeroSlide) -> Unit,
    onLongClickSlide: (HeroSlide) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        YomuSectionHeader(
            title = stringResource(R.string.catalog_fresh_shelf_title),
            icon = Icons.Outlined.NewReleases,
            count = slides.size,
            accentBadge = true,
        )
        val shelf = rememberLazyListState()
        LazyRow(
            state = shelf,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = Dimens.l),
            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            items(slides, key = { "fresh-${it.source.id}:${it.item.url}" }) { slide ->
                Box(Modifier.width(118.dp).catalogCardSwipe(shelf, plainCover = true)) {
                    val inLib = slide.item.url in favoriteUrlsBySource[slide.source.id].orEmpty()
                    BookGridItem(
                        title = slide.item.title,
                        subtitle = slide.group.title,
                        cover = slide.item.thumbnailUrl,
                        progress = 0f,
                        badge = if (inLib) "✓" else null,
                        onClick = { onOpenSlide(slide) },
                        onLongClick = { onLongClickSlide(slide) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfFormats(
    types: List<SourceContent>,
    selected: SourceContent?,
    onSelect: (SourceContent?) -> Unit,
) {
    val formatLabel = stringResource(R.string.catalog_shelf_filter)
    val formats = listOf(null) + types
    YomuSegmentedTabs(
        tabs = formats.map { type ->
            YomuSegmentedTab(
                key = type?.name ?: "ALL",
                label = stringResource(type?.hubLabelRes() ?: R.string.catalog_all),
            )
        },
        selectedKey = selected?.name ?: "ALL",
        onSelect = { key -> onSelect(formats.firstOrNull { (it?.name ?: "ALL") == key }) },
        modifier = Modifier.padding(horizontal = Dimens.l).semantics {
            contentDescription = formatLabel
        },
        contentPadding = PaddingValues(0.dp),
        glass = true,
    )
}

@Composable
private fun SourceFeedSectionBlock(
    section: SourceFeedSection,
    inLibrary: Set<String>,
    heroKeys: Set<String>,
    onOpenSource: () -> Unit,
    onOpenItem: (SItem) -> Unit,
    onLongClickItem: (SItem) -> Unit,
    onRetry: () -> Unit,
) {
    val shownItems = remember(section.items, heroKeys, section.source.id) {
        if (section.items.size >= 6 && heroKeys.isNotEmpty()) {
            section.items.filterNot { "${section.source.id}:${it.url}" in heroKeys }.ifEmpty { section.items }
        } else {
            section.items
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        val badgeText = stringResource(
            when {
                section.fromCache -> R.string.catalog_cached_badge
                section.browseTab == BrowseTab.LATEST -> R.string.browse_latest
                else -> R.string.browse_popular
            },
        )
        YomuSectionHeader(
            title = section.group.title,
            modifier = Modifier.testTag("hub-section-header-${section.source.id}-${section.browseTab}"),
            leading = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = yomuCardBorder(),
                ) {
                    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                        SourceIcon(section.source, size = 18.dp)
                    }
                }
            },
            countLabel = badgeText,
            accentBadge = section.browseTab == BrowseTab.LATEST && !section.fromCache,
            actionLabel = stringResource(R.string.catalog_all),
            onAction = onOpenSource,
        )

        when {
            section.loading && section.items.isEmpty() -> SkeletonGroup {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = Dimens.l),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                    userScrollEnabled = false,
                ) {
                    items(4) {
                        Column(Modifier.width(112.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SkeletonBox(Modifier.fillMaxWidth().aspectRatio(2f / 3f))
                            SkeletonBox(Modifier.fillMaxWidth(0.88f).height(12.dp))
                            SkeletonBox(Modifier.fillMaxWidth(0.58f).height(10.dp))
                        }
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
                        GlassPill(onClick = onRetry) {
                            Text(
                                text = stringResource(CoreR.string.retry),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                            )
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
                val shelf = rememberLazyListState()
                LazyRow(
                    state = shelf,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = Dimens.l),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                ) {
                    items(shownItems, key = { "${section.source.id}:${it.url}" }) { item ->
                        Box(Modifier.width(112.dp).catalogCardSwipe(shelf, plainCover = true)) {
                            BookGridItem(
                                title = item.title,
                                subtitle = item.author,
                                cover = item.thumbnailUrl,
                                progress = 0f,
                                badge = if (item.url in inLibrary) "✓" else null,
                                onClick = { onOpenItem(item) },
                                onLongClick = { onLongClickItem(item) },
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
