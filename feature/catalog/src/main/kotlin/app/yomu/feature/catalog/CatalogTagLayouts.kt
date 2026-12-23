package app.yomu.feature.catalog

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.rotate
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassBarControl
import app.yomu.core.ui.components.glassIndication
import app.yomu.core.ui.components.motionSpec

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.selected
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.glassSelection
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import app.yomu.core.ui.components.GlassIconButton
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.YomuCard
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
internal fun SearchTagsLayoutSwitcher(
    layout: SearchTagsLayout,
    onSelect: (SearchTagsLayout) -> Unit,
) {
    val modes = SearchTagsLayout.entries
    GlassIconButton(onClick = { onSelect(modes[(layout.ordinal + 1) % modes.size]) }) {
        Icon(layout.icon(), stringResource(layout.labelRes()))
    }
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

internal fun selectedTag(key: String, selected: Set<String>): String? {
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

// Group counts visit every source tag, including those currently off screen.
private class TagSelection(private val keys: Set<String>) {
    private val normalized = keys.associateBy { GenreMatcher.normalize(GenreMatcher.tagName(it)) }

    operator fun get(label: String): String? {
        if (keys.isEmpty()) return null
        if (label in keys) return label
        val excluded = GenreMatcher.EXCLUDE + label
        if (excluded in keys) return excluded
        return GenreMatcher.aliasesFor(label).firstNotNullOfOrNull(normalized::get)
    }
}

private fun selectionLabel(key: String, label: String, selected: TagSelection): String =
    if (selected[key]?.let(GenreMatcher::isExcluded) == true) GenreMatcher.EXCLUDE + label else label

internal fun LazyListScope.catalogTagPickerItems(
    layout: SearchTagsLayout,
    canonicalGenres: List<String>,
    sourceTags: List<SearchTagItem>,
    selected: Set<String>,
    tagsLoading: Boolean,
    collapsedGroups: Set<String>,
    onToggleGroup: (String) -> Unit,
    onToggleTag: (String, Boolean) -> Unit,
    otherGroupLabel: String,
    russianLocale: Boolean,
) {
    val selection = TagSelection(selected)
    when (layout) {
        SearchTagsLayout.GROUPS -> groupedTagPickerItems(
            canonicalGenres = canonicalGenres,
            sourceTags = sourceTags,
            selected = selection,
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
            selected = selection,
            tagsLoading = tagsLoading,
            onToggleTag = onToggleTag,
            russianLocale = russianLocale,
        )
        SearchTagsLayout.CHIPS -> chipsTagPickerItems(
            canonicalGenres = canonicalGenres,
            sourceTags = sourceTags,
            selected = selection,
            tagsLoading = tagsLoading,
            onToggleTag = onToggleTag,
            russianLocale = russianLocale,
        )
        SearchTagsLayout.LIST -> listTagPickerItems(
            canonicalGenres = canonicalGenres,
            sourceTags = sourceTags,
            selected = selection,
            tagsLoading = tagsLoading,
            onToggleTag = onToggleTag,
            russianLocale = russianLocale,
        )
    }
}

private fun LazyListScope.groupedTagPickerItems(
    canonicalGenres: List<String>,
    sourceTags: List<SearchTagItem>,
    selected: TagSelection,
    tagsLoading: Boolean,
    collapsedGroups: Set<String>,
    onToggleGroup: (String) -> Unit,
    onToggleTag: (String, Boolean) -> Unit,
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
            val selectedCount = keys.count { selected[it] != null }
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
                    bottomPadding = if (idx == chunks.lastIndex) Dimens.m else 0.dp,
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
                val selectedCount = itemsInGroup.count { selected[it.label] != null }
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
                        bottomPadding = if (idx == chunks.lastIndex) Dimens.m else 0.dp,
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
    selected: TagSelection,
    tagsLoading: Boolean,
    onToggleTag: (String, Boolean) -> Unit,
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
                        selected = selected[key] != null,
                        onClick = { onToggleTag(key, false) },
                        onLongClick = { onToggleTag(key, true) },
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
                            selected = selected[tag.label] != null,
                            onClick = { onToggleTag(tag.label, false) },
                            onLongClick = { onToggleTag(tag.label, true) },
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
    selected: TagSelection,
    tagsLoading: Boolean,
    onToggleTag: (String, Boolean) -> Unit,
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
    selected: TagSelection,
    tagsLoading: Boolean,
    onToggleTag: (String, Boolean) -> Unit,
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
                selected = selected[key] != null,
                shape = sectionCardShape(idx, canonicalGenres.lastIndex),
                showDivider = idx < canonicalGenres.lastIndex,
                onClick = { onToggleTag(key, false) },
                onLongClick = { onToggleTag(key, true) },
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
                    selected = selected[item.label] != null,
                    shape = sectionCardShape(idx, sourceTags.lastIndex),
                    showDivider = idx < sourceTags.lastIndex,
                    onClick = { onToggleTag(item.label, false) },
                    onLongClick = { onToggleTag(item.label, true) },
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
            .padding(top = topPadding, bottom = Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count > 0) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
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
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motionSpec(tween(220)),
        label = "tag-group-chevron",
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (expanded) 0.dp else Dimens.m)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.touch)
                .padding(horizontal = Dimens.l, vertical = Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = totalCount.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
                imageVector = Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(chevronRotation),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GenreFilterRow(
    selectedGenres: Set<String>,
    onToggleGenre: (String) -> Unit,
    modifier: Modifier = Modifier.padding(horizontal = Dimens.l),
    favorites: Set<String> = emptySet(),
    onFavorite: ((String) -> Unit)? = null,
    leadingFilter: (@Composable () -> Unit)? = null,
    onExclude: (String) -> Unit = onToggleGenre,
) {
    if (selectedGenres.isEmpty() && leadingFilter == null) return
    val russian = isRussianLocale()
    var expanded by rememberSaveable { mutableStateOf(false) }
    if (expanded) {
        SelectedTagsSheet(selectedGenres, favorites, false, onToggleGenre, onExclude, onFavorite) { expanded = false }
    }
    FlowRow(
        modifier = modifier.fillMaxWidth().heightIn(max = 120.dp).verticalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        leadingFilter?.invoke()
        if (selectedGenres.size > 3) {
            val excluded = selectedGenres.count(GenreMatcher::isExcluded)
            GlassPill(onClick = { expanded = true }, modifier = Modifier) {
                Row(
                    Modifier.padding(horizontal = Dimens.m, vertical = Dimens.s),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.tag_included_count, selectedGenres.size - excluded),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        stringResource(R.string.tag_excluded_count, excluded),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(Icons.Filled.ExpandMore, stringResource(R.string.tag_selected), Modifier.size(18.dp))
                }
            }
            return@FlowRow
        }
        selectedGenres.forEach { key ->
            TagPill(
                label = GenreMatcher.displayName(GenreMatcher.tagName(key), russian),
                selected = true,
                excluded = GenreMatcher.isExcluded(key),
                removable = true,
                onClick = { onToggleGenre(key) },
                onLongClick = { onExclude(key) },
            )
        }
    }
}

@Composable
internal fun TagPill(
    label: String,
    selected: Boolean,
    excluded: Boolean,
    removable: Boolean = false,
    overCovers: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val status = stringResource(if (excluded) R.string.tags_exclude else R.string.tags_include)
    val state = Modifier.semantics {
        this.selected = selected
        if (selected) stateDescription = status
    }
    if (removable) {
        val tint = animateColorAsState(
            when {
                excluded -> scheme.error
                selected -> scheme.primary
                else -> scheme.onSurfaceVariant
            },
            animationSpec = motionSpec(),
            label = "tag-ink",
        ).value
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
            GlassPill(onClick = onClick, onLongClick = onLongClick, modifier = state, contentColor = tint) {
                Row(
                    Modifier.padding(start = Dimens.m, end = Dimens.s, top = 6.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge)
                    Icon(ActionIcons.Close, null, Modifier.size(15.dp), tint = tint.copy(alpha = 0.78f))
                }
            }
        }
    } else if (overCovers) {
        val interaction = remember { MutableInteractionSource() }
        val fg = animateColorAsState(
            when {
                excluded -> scheme.onErrorContainer
                selected -> scheme.onPrimaryContainer
                else -> scheme.onSurface
            },
            animationSpec = motionSpec(),
            label = "tag-glass-fg",
        ).value
        val overlay = animateColorAsState(
            when {
                excluded -> scheme.errorContainer.copy(alpha = 0.85f)
                selected -> scheme.primaryContainer.copy(alpha = 0.85f)
                else -> androidx.compose.ui.graphics.Color.Transparent
            },
            animationSpec = motionSpec(),
            label = "tag-glass-overlay",
        ).value
        val rimBorder = when {
            excluded -> BorderStroke(1.dp, scheme.error.copy(alpha = 0.65f))
            selected -> BorderStroke(1.dp, scheme.primary.copy(alpha = 0.65f))
            else -> null
        }
        Box(
            state
                .minimumInteractiveComponentSize()
                .heightIn(min = 36.dp)
                .glassBarControl(interaction, highlight = overlay)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = glassIndication(),
                    role = Role.Checkbox,
                    onClick = onClick,
                    onLongClickLabel = if (onLongClick != null) stringResource(R.string.tags_exclude) else null,
                    onLongClick = onLongClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                TagMark(selected, excluded, fg)
                Text(
                    label,
                    color = fg,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    } else {
        val fg = animateColorAsState(
            when {
                excluded -> scheme.onErrorContainer
                selected -> scheme.onPrimaryContainer
                else -> scheme.onSurface
            },
            animationSpec = motionSpec(),
            label = "tag-ink",
        ).value
        val fill = animateColorAsState(
            when {
                excluded -> scheme.errorContainer
                selected -> scheme.primaryContainer
                else -> scheme.surfaceContainerHigh
            },
            animationSpec = motionSpec(),
            label = "tag-fill",
        ).value
        val chipBorder = when {
            excluded -> BorderStroke(1.dp, scheme.error.copy(alpha = 0.65f))
            selected -> BorderStroke(1.dp, scheme.primary.copy(alpha = 0.65f))
            else -> BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f))
        }
        Box(
            state.minimumInteractiveComponentSize().heightIn(min = 40.dp).clip(CircleShape).combinedClickable(
                role = Role.Checkbox,
                onClick = onClick,
                onLongClickLabel = if (onLongClick != null) stringResource(R.string.tags_exclude) else null,
                onLongClick = onLongClick,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = fill,
                border = chipBorder,
                modifier = Modifier.heightIn(min = 34.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    TagMark(selected, excluded, fg)
                    Text(
                        label,
                        color = fg,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagChipCardChunk(
    items: List<Pair<String, String>>,
    selected: TagSelection,
    shape: Shape,
    isFirst: Boolean,
    isLast: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onToggle: (String, Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = Dimens.l,
                    end = Dimens.l,
                    top = if (isFirst) Dimens.s else Dimens.xs,
                    bottom = if (isLast) Dimens.m else 0.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items.forEach { (key, label) ->
                val match = selected[key]
                TagPill(
                    label = label,
                    selected = match != null,
                    excluded = match != null && GenreMatcher.isExcluded(match),
                    onClick = { onToggle(key, false) },
                    onLongClick = { onToggle(key, true) },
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
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val excluded = GenreMatcher.isExcluded(label)
    val containerColor = when {
        excluded -> MaterialTheme.colorScheme.errorContainer
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        excluded -> MaterialTheme.colorScheme.onErrorContainer
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = when {
        excluded -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f))
        selected -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
        else -> yomuCardBorder(alpha = 0.28f)
    }
    Surface(
        modifier = modifier
            .heightIn(min = Dimens.touch)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                role = Role.Checkbox, onClick = onClick,
                onLongClickLabel = stringResource(R.string.tags_exclude), onLongClick = onLongClick,
            ),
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
                    imageVector = if (GenreMatcher.isExcluded(label)) Icons.Filled.Block else ActionIcons.Check,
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
    onLongClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                role = Role.Checkbox, onClick = onClick,
                onLongClickLabel = stringResource(R.string.tags_exclude), onLongClick = onLongClick,
            ),
        shape = shape,
        color = when {
            GenreMatcher.isExcluded(label) -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
            selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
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
                        GenreMatcher.isExcluded(label) -> Icons.Filled.Block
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

@Composable
private fun TagMark(selected: Boolean, excluded: Boolean, ink: Color) {
    val draw = animateFloatAsState(if (selected) 1f else 0f, motionSpec(tween(180)), label = "tag-mark")
    val minus = animateFloatAsState(if (excluded) 1f else 0f, motionSpec(tween(180)), label = "tag-minus")
    Canvas(Modifier.size(15.dp)) {
        val t = draw.value
        if (t == 0f) return@Canvas
        val u = size.width / 16f
        val m = minus.value
        val start = Offset(2f, 8f) * u
        val joint = Offset(6f, 12f - 4f * m) * u
        val end = Offset(14f, 4f + 4f * m) * u
        drawLine(ink, start, start + (joint - start) * (t * 3).coerceAtMost(1f), 2 * u, StrokeCap.Round)
        if (t > 1f / 3) drawLine(ink, joint, joint + (end - joint) * ((3 * t - 1) / 2), 2 * u, StrokeCap.Round)
    }
}
