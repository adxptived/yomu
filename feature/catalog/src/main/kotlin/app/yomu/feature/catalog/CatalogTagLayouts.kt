package app.yomu.feature.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.yomuCardBorder
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.catalog.SearchTagItem
import app.yomu.domain.catalog.CanonicalGenreGroup
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.catalog.SearchTagsLayout

internal fun SearchTagsLayout.icon(): ImageVector = when (this) {
    SearchTagsLayout.GROUPS -> Icons.Outlined.Category
    SearchTagsLayout.GRID -> Icons.Filled.GridView
    SearchTagsLayout.CHIPS -> Icons.Outlined.Sell
    SearchTagsLayout.LIST -> Icons.AutoMirrored.Outlined.ViewList
}

internal fun SearchTagsLayout.labelRes(): Int = when (this) {
    SearchTagsLayout.GROUPS -> R.string.search_tags_layout_groups
    SearchTagsLayout.GRID -> R.string.search_tags_layout_grid
    SearchTagsLayout.CHIPS -> R.string.search_tags_layout_chips
    SearchTagsLayout.LIST -> R.string.search_tags_layout_list
}

internal fun CanonicalGenreGroup.labelRes(): Int = when (this) {
    CanonicalGenreGroup.CORE -> R.string.catalog_genre_group_core
    CanonicalGenreGroup.THEMES -> R.string.catalog_genre_group_themes
    CanonicalGenreGroup.AUDIENCE -> R.string.catalog_genre_group_audience
}

@Composable
internal fun compactTagControls(): Boolean {
    val config = LocalConfiguration.current
    return config.screenWidthDp < 380 * config.fontScale
}

@Composable
internal fun SearchTagsLayoutSwitcher(
    layout: SearchTagsLayout,
    onSelect: (SearchTagsLayout) -> Unit,
    modifier: Modifier = Modifier,
) {
    val compact = compactTagControls()
    val tabs = SearchTagsLayout.entries.map { mode ->
        YomuSegmentedTab(
            key = mode.name,
            label = stringResource(mode.labelRes()),
            icon = if (compact) null else mode.icon(),
        )
    }
    YomuSegmentedTabs(
        tabs = tabs,
        selectedKey = layout.name,
        onSelect = { key ->
            SearchTagsLayout.entries.firstOrNull { it.name == key }?.let(onSelect)
        },
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
    )
}

internal fun groupCanonicalGenres(keys: List<String>): List<Pair<CanonicalGenreGroup, List<String>>> {
    if (keys.isEmpty()) return emptyList()
    val byGroup = keys.groupBy { GenreMatcher.groupOf(it) }
    return CanonicalGenreGroup.entries.mapNotNull { group ->
        byGroup[group]?.takeIf { it.isNotEmpty() }?.let { group to it }
    }
}

private val GENERIC_TAG_GROUP_NAMES = setOf(
    "genre", "genres", "tag", "tags", "all tags", "other", "other tags", "misc", "general",
    "жанр", "жанры", "тег", "теги", "тэг", "тэги", "метки", "прочее", "другое", "другие теги",
)

private val NORMALIZED_TAG_GROUP_TITLES = mapOf(
    "theme" to "Themes",
    "themes" to "Themes",
    "category" to "Categories",
    "categories" to "Categories",
    "warning" to "Warnings",
    "warnings" to "Warnings",
    "trope" to "Tropes",
    "tropes" to "Tropes",
)

internal fun groupSourceTagItems(
    items: List<SearchTagItem>,
    otherLabel: String,
): List<Pair<String, List<SearchTagItem>>> {
    if (items.isEmpty()) return emptyList()
    val initialBuckets = LinkedHashMap<String, MutableList<SearchTagItem>>()
    for (item in items) {
        val rawGroup = item.group?.trim().orEmpty()
        val lower = rawGroup.lowercase()
        val bucketName = when {
            lower.isEmpty() || lower in GENERIC_TAG_GROUP_NAMES -> otherLabel
            else -> NORMALIZED_TAG_GROUP_TITLES[lower]
                ?: rawGroup.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
        }
        initialBuckets.getOrPut(bucketName) { mutableListOf() }.add(item)
    }

    val mergedBuckets = LinkedHashMap<String, MutableList<SearchTagItem>>()
    for ((name, groupItems) in initialBuckets) {
        val targetName = if (name != otherLabel && groupItems.size <= 2) otherLabel else name
        mergedBuckets.getOrPut(targetName) { mutableListOf() }.addAll(groupItems)
    }

    return mergedBuckets.entries
        .sortedWith(
            compareBy<Map.Entry<String, MutableList<SearchTagItem>>> { it.key == otherLabel }
                .thenByDescending { it.value.size }
                .thenBy { it.key.lowercase() },
        )
        .map { (name, groupItems) -> name to groupItems.sortedBy { it.label.lowercase() } }
}

private fun selectedTag(key: String, selected: Set<String>): String? {
    if (selected.isEmpty()) return null
    if (key in selected) return key
    if (GenreMatcher.EXCLUDE + key in selected) return GenreMatcher.EXCLUDE + key
    return selected.firstOrNull { GenreMatcher.matchesToken(GenreMatcher.tagName(it), key) }
}

internal fun isTagSelected(keyOrLabel: String, selected: Set<String>) =
    selectedTag(keyOrLabel, selected) != null

internal fun toggleNormalizedTag(
    keyOrLabel: String,
    selected: Set<String>,
    exclude: Boolean = false,
): Set<String> {
    val key = GenreMatcher.tagName(keyOrLabel)
    val old = selectedTag(key, selected)
    val rest = if (old == null) selected else selected - old
    if (old != null && GenreMatcher.isExcluded(old) == exclude) return rest
    return rest + if (exclude) GenreMatcher.EXCLUDE + key else key
}

private fun selectionLabel(key: String, label: String, selected: Set<String>): String =
    if (selectedTag(key, selected)?.let(GenreMatcher::isExcluded) == true) GenreMatcher.EXCLUDE + label else label

internal fun LazyListScope.catalogTagPickerItems(
    layout: SearchTagsLayout,
    canonicalGenres: List<String>,
    sourceTags: List<SearchTagItem>,
    selected: Set<String>,
    tagsLoading: Boolean,
    collapsedGroups: Set<String>,
    onToggleGroup: (String) -> Unit,
    onToggleTag: (String) -> Unit,
    otherGroupLabel: String,
    russianLocale: Boolean,
) {
    when (layout) {
        SearchTagsLayout.GROUPS -> groupedTagPickerItems(
            canonicalGenres = canonicalGenres,
            sourceTags = sourceTags,
            selected = selected,
            tagsLoading = tagsLoading,
            collapsedGroups = collapsedGroups,
            onToggleGroup = onToggleGroup,
            onToggleTag = onToggleTag,
            otherGroupLabel = otherGroupLabel,
            russianLocale = russianLocale,
        )
        SearchTagsLayout.GRID -> gridTagPickerItems(
            canonicalGenres = canonicalGenres,
            sourceTags = sourceTags,
            selected = selected,
            tagsLoading = tagsLoading,
            onToggleTag = onToggleTag,
            russianLocale = russianLocale,
        )
        SearchTagsLayout.CHIPS -> chipsTagPickerItems(
            canonicalGenres = canonicalGenres,
            sourceTags = sourceTags,
            selected = selected,
            tagsLoading = tagsLoading,
            onToggleTag = onToggleTag,
            russianLocale = russianLocale,
        )
        SearchTagsLayout.LIST -> listTagPickerItems(
            canonicalGenres = canonicalGenres,
            sourceTags = sourceTags,
            selected = selected,
            tagsLoading = tagsLoading,
            onToggleTag = onToggleTag,
            russianLocale = russianLocale,
        )
    }
}

private fun LazyListScope.groupedTagPickerItems(
    canonicalGenres: List<String>,
    sourceTags: List<SearchTagItem>,
    selected: Set<String>,
    tagsLoading: Boolean,
    collapsedGroups: Set<String>,
    onToggleGroup: (String) -> Unit,
    onToggleTag: (String) -> Unit,
    otherGroupLabel: String,
    russianLocale: Boolean,
) {
    val genreGroups = groupCanonicalGenres(canonicalGenres)
    if (genreGroups.isNotEmpty()) {
        item("hdr-genres-groups") {
            TagSectionTitle(
                title = stringResource(R.string.catalog_search_genres_sheet_title),
                count = canonicalGenres.size,
                loading = false,
            )
        }
        genreGroups.forEach { (group, keys) ->
            val groupKey = "genre:${group.name}"
            val expanded = groupKey !in collapsedGroups
            val chunks = if (expanded) keys.chunked(CHIP_CHUNK_SIZE) else emptyList()
            val lastSectionIdx = chunks.size
            val selectedCount = keys.count { isTagSelected(it, selected) }
            item("grp-hdr-$groupKey") {
                TagGroupHeaderCard(
                    title = stringResource(group.labelRes()),
                    totalCount = keys.size,
                    selectedCount = selectedCount,
                    expanded = expanded,
                    shape = sectionCardShape(0, lastSectionIdx),
                    onClick = { onToggleGroup(groupKey) },
                )
            }
            itemsIndexed(chunks, key = { idx, _ -> "grp-chunk-$groupKey-$idx" }) { idx, chunk ->
                TagChipCardChunk(
                    items = chunk.map { it to GenreMatcher.displayName(it, russianLocale) },
                    selected = selected,
                    shape = sectionCardShape(idx + 1, lastSectionIdx),
                    isFirst = false,
                    isLast = idx == chunks.lastIndex,
                    bottomPadding = if (idx == chunks.lastIndex) Dimens.s else 0.dp,
                    onToggle = onToggleTag,
                )
            }
        }
    }

    if (sourceTags.isNotEmpty() || tagsLoading) {
        item("hdr-source-groups") {
            TagSectionTitle(
                title = stringResource(R.string.catalog_find_result_tags),
                count = sourceTags.size,
                loading = tagsLoading,
                topPadding = Dimens.m,
            )
        }
        if (sourceTags.isEmpty()) {
            item("src-loading-placeholder") {
                TagsLoadingCard()
            }
        } else {
            val tagGroups = groupSourceTagItems(sourceTags, otherGroupLabel)
            tagGroups.forEach { (groupName, itemsInGroup) ->
                val groupKey = "source:$groupName"
                val expanded = groupKey !in collapsedGroups
                val chunks = if (expanded) itemsInGroup.chunked(CHIP_CHUNK_SIZE) else emptyList()
                val lastSectionIdx = chunks.size
                val selectedCount = itemsInGroup.count { isTagSelected(it.label, selected) }
                item("grp-hdr-$groupKey") {
                    TagGroupHeaderCard(
                        title = groupName,
                        totalCount = itemsInGroup.size,
                        selectedCount = selectedCount,
                        expanded = expanded,
                        shape = sectionCardShape(0, lastSectionIdx),
                        onClick = { onToggleGroup(groupKey) },
                    )
                }
                itemsIndexed(chunks, key = { idx, _ -> "grp-chunk-$groupKey-$idx" }) { idx, chunk ->
                    TagChipCardChunk(
                        items = chunk.map { it.label to it.label },
                        selected = selected,
                        shape = sectionCardShape(idx + 1, lastSectionIdx),
                        isFirst = false,
                        isLast = idx == chunks.lastIndex,
                        bottomPadding = if (idx == chunks.lastIndex) Dimens.s else 0.dp,
                        onToggle = onToggleTag,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.gridTagPickerItems(
    canonicalGenres: List<String>,
    sourceTags: List<SearchTagItem>,
    selected: Set<String>,
    tagsLoading: Boolean,
    onToggleTag: (String) -> Unit,
    russianLocale: Boolean,
) {
    if (canonicalGenres.isNotEmpty()) {
        item("hdr-genres-grid") {
            TagSectionTitle(
                title = stringResource(R.string.catalog_search_genres_sheet_title),
                count = canonicalGenres.size,
                loading = false,
            )
        }
        val rows = canonicalGenres.chunked(2)
        itemsIndexed(rows, key = { idx, pair -> "grid-g-$idx-${pair.first()}" }) { _, pair ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = Dimens.s),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                pair.forEach { key ->
                    TagGridTile(
                        label = selectionLabel(key, GenreMatcher.displayName(key, russianLocale), selected),
                        subtitle = null,
                        selected = isTagSelected(key, selected),
                        onClick = { onToggleTag(key) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    if (sourceTags.isNotEmpty() || tagsLoading) {
        item("hdr-source-grid") {
            TagSectionTitle(
                title = stringResource(R.string.catalog_find_result_tags),
                count = sourceTags.size,
                loading = tagsLoading,
                topPadding = Dimens.m,
            )
        }
        if (sourceTags.isEmpty()) {
            item("src-grid-loading") { TagsLoadingCard() }
        } else {
            val rows = sourceTags.chunked(2)
            itemsIndexed(rows, key = { idx, pair -> "grid-s-$idx-${pair.first().label}" }) { _, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = Dimens.s),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    pair.forEach { tag ->
                        TagGridTile(
                            label = selectionLabel(tag.label, tag.label, selected),
                            subtitle = tagSubtitle(tag),
                            selected = isTagSelected(tag.label, selected),
                            onClick = { onToggleTag(tag.label) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

private fun LazyListScope.chipsTagPickerItems(
    canonicalGenres: List<String>,
    sourceTags: List<SearchTagItem>,
    selected: Set<String>,
    tagsLoading: Boolean,
    onToggleTag: (String) -> Unit,
    russianLocale: Boolean,
) {
    if (canonicalGenres.isNotEmpty()) {
        item("hdr-genres-chips") {
            TagSectionTitle(
                title = stringResource(R.string.catalog_search_genres_sheet_title),
                count = canonicalGenres.size,
                loading = false,
            )
        }
        val chunks = canonicalGenres.chunked(CHIP_CHUNK_SIZE)
        itemsIndexed(chunks, key = { idx, _ -> "chips-g-$idx" }) { idx, chunk ->
            TagChipCardChunk(
                items = chunk.map { it to GenreMatcher.displayName(it, russianLocale) },
                selected = selected,
                shape = sectionCardShape(idx, chunks.lastIndex),
                isFirst = idx == 0,
                isLast = idx == chunks.lastIndex,
                bottomPadding = if (idx == chunks.lastIndex) Dimens.s else 0.dp,
                onToggle = onToggleTag,
            )
        }
    }

    if (sourceTags.isNotEmpty() || tagsLoading) {
        item("hdr-source-chips") {
            TagSectionTitle(
                title = stringResource(R.string.catalog_find_result_tags),
                count = sourceTags.size,
                loading = tagsLoading,
                topPadding = Dimens.m,
            )
        }
        if (sourceTags.isEmpty()) {
            item("src-chips-loading") { TagsLoadingCard() }
        } else {
            val chunks = sourceTags.chunked(CHIP_CHUNK_SIZE)
            itemsIndexed(chunks, key = { idx, _ -> "chips-s-$idx" }) { idx, chunk ->
                TagChipCardChunk(
                    items = chunk.map { it.label to it.label },
                    selected = selected,
                    shape = sectionCardShape(idx, chunks.lastIndex),
                    isFirst = idx == 0,
                    isLast = idx == chunks.lastIndex,
                    bottomPadding = if (idx == chunks.lastIndex) Dimens.s else 0.dp,
                    onToggle = onToggleTag,
                )
            }
        }
    }
}

private fun LazyListScope.listTagPickerItems(
    canonicalGenres: List<String>,
    sourceTags: List<SearchTagItem>,
    selected: Set<String>,
    tagsLoading: Boolean,
    onToggleTag: (String) -> Unit,
    russianLocale: Boolean,
) {
    if (canonicalGenres.isNotEmpty()) {
        item("hdr-genres-list") {
            TagSectionTitle(
                title = stringResource(R.string.catalog_search_genres_sheet_title),
                count = canonicalGenres.size,
                loading = false,
            )
        }
        itemsIndexed(canonicalGenres, key = { _, key -> "list-g-$key" }) { idx, key ->
            TagChecklistRow(
                label = selectionLabel(key, GenreMatcher.displayName(key, russianLocale), selected),
                subtitle = null,
                selected = isTagSelected(key, selected),
                shape = sectionCardShape(idx, canonicalGenres.lastIndex),
                showDivider = idx < canonicalGenres.lastIndex,
                onClick = { onToggleTag(key) },
            )
        }
    }

    if (sourceTags.isNotEmpty() || tagsLoading) {
        item("hdr-source-list") {
            TagSectionTitle(
                title = stringResource(R.string.catalog_find_result_tags),
                count = sourceTags.size,
                loading = tagsLoading,
                topPadding = Dimens.m,
            )
        }
        if (sourceTags.isEmpty()) {
            item("src-list-loading") { TagsLoadingCard() }
        } else {
            itemsIndexed(sourceTags, key = { _, item -> "list-s-${item.label}" }) { idx, item ->
                TagChecklistRow(
                    label = selectionLabel(item.label, item.label, selected),
                    subtitle = tagSubtitle(item),
                    selected = isTagSelected(item.label, selected),
                    shape = sectionCardShape(idx, sourceTags.lastIndex),
                    showDivider = idx < sourceTags.lastIndex,
                    onClick = { onToggleTag(item.label) },
                )
            }
        }
    }
}

@Composable
private fun TagSectionTitle(
    title: String,
    count: Int,
    loading: Boolean,
    topPadding: androidx.compose.ui.unit.Dp = Dimens.s,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        val text = if (count > 0) stringResource(R.string.catalog_tags_count, title, count) else title
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
            )
        }
    }
}

@Composable
private fun TagsLoadingCard() {
    YomuCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.l, vertical = Dimens.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
                text = stringResource(R.string.catalog_tags_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TagGroupHeaderCard(
    title: String,
    totalCount: Int,
    selectedCount: Int,
    expanded: Boolean,
    shape: Shape,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (expanded) 0.dp else Dimens.s)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = yomuCardBorder(alpha = 0.25f),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .padding(horizontal = Dimens.l, vertical = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Text(
                    text = stringResource(R.string.catalog_tags_count, title, totalCount),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (selectedCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = selectedCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = Dimens.s, vertical = 2.dp),
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagChipCardChunk(
    items: List<Pair<String, String>>,
    selected: Set<String>,
    shape: Shape,
    isFirst: Boolean,
    isLast: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onToggle: (String) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = yomuCardBorder(alpha = 0.25f),
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = Dimens.m,
                    end = Dimens.m,
                    top = if (isFirst) Dimens.s else Dimens.xs,
                    bottom = if (isLast) Dimens.s else 0.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            items.forEach { (key, label) ->
                YomuFilterChip(
                    selected = isTagSelected(key, selected),
                    onClick = { onToggle(key) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = {
                        val text = selectionLabel(key, label, selected)
                        Text(
                            text,
                            color = if (GenreMatcher.isExcluded(text)) MaterialTheme.colorScheme.error else Color.Unspecified,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun TagGridTile(
    label: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val border = if (selected) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
    } else {
        yomuCardBorder(alpha = 0.28f)
    }
    Surface(
        modifier = modifier
            .heightIn(min = Dimens.touch)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Checkbox, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        contentColor = contentColor,
        border = border,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.m, vertical = Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = GenreMatcher.tagName(label),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = if (GenreMatcher.isExcluded(label)) Icons.Filled.Remove else Icons.Filled.Check,
                    contentDescription = stringResource(if (GenreMatcher.isExcluded(label)) R.string.tags_exclude else R.string.tags_include),
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun TagChecklistRow(
    label: String,
    subtitle: String?,
    selected: Boolean,
    shape: Shape,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(role = Role.Checkbox, onClick = onClick),
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer,
        border = yomuCardBorder(alpha = 0.2f),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.touch)
                    .padding(horizontal = Dimens.l, vertical = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Icon(
                    imageVector = when {
                        GenreMatcher.isExcluded(label) -> Icons.Filled.Remove
                        selected -> Icons.Filled.CheckCircle
                        else -> Icons.Outlined.RadioButtonUnchecked
                    },
                    contentDescription = if (GenreMatcher.isExcluded(label)) stringResource(R.string.tags_exclude) else null,
                    tint = when {
                        GenreMatcher.isExcluded(label) -> MaterialTheme.colorScheme.error
                        selected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outline
                    },
                    modifier = Modifier.size(20.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = GenreMatcher.tagName(label),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (showDivider) {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = Dimens.l),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                )
            }
        }
    }
}

@Composable
private fun tagSubtitle(item: SearchTagItem): String? {
    val rawGroup = item.group?.trim().orEmpty()
    val lower = rawGroup.lowercase()
    val cleanGroup = when {
        rawGroup.isEmpty() || lower in GENERIC_TAG_GROUP_NAMES -> null
        else -> NORMALIZED_TAG_GROUP_TITLES[lower]
            ?: rawGroup.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
    }
    val countText = if (item.sourceCount > 0) {
        pluralStringResource(R.plurals.catalog_tag_sources_count, item.sourceCount, item.sourceCount)
    } else {
        null
    }
    return listOfNotNull(cleanGroup, countText).joinToString(" · ").takeIf { it.isNotEmpty() }
}

private const val CHIP_CHUNK_SIZE = 24
