package app.yomu.feature.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.datastore.CatalogSearchPreset
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.catalog.SearchTagItem
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.catalog.SearchTagsLayout
import app.yomu.source.SourceContent

internal fun matchingGenres(query: String): List<String> {
    val needle = query.trim()
    return GenreMatcher.CANONICAL_GENRES.filter { g ->
        g.en.contains(needle, true) || g.ru.contains(needle, true) || g.aliases.any { it.contains(needle, true) }
    }.map { it.key }
}

private val adultTag = Regex("""\b(adult|nsfw|hentai|smut|erotica|porn|sex|sexual|хентай|эротика|порно)\b|18\+""", RegexOption.IGNORE_CASE)
private val tagSlug = Regex("^[a-z0-9]+(?:-[a-z0-9]+){3,}$")

internal fun extraTags(tags: List<String>, hideAdult: Boolean = false): List<String> =
    extraTagItems(emptyList(), tags, hideAdult).map { it.label }

internal fun extraTagItems(
    tagItems: List<SearchTagItem>,
    extraLabels: List<String> = emptyList(),
    hideAdult: Boolean = false,
): List<SearchTagItem> {
    val combined = tagItems.asSequence() + extraLabels.asSequence().map { SearchTagItem(it, group = null, sourceCount = 0) }
    val byNorm = LinkedHashMap<String, SearchTagItem>()
    for (entry in combined) {
        for (rawPart in entry.label.split(',', '/', '|')) {
            val clean = rawPart.trim()
            if (clean.isEmpty() || !clean.any(Char::isLetter) || tagSlug.matches(clean) || clean.equals("and", true)) continue
            if (hideAdult && adultTag.containsMatchIn(clean)) continue
            if (GenreMatcher.findGenre(clean) != null) continue
            val norm = GenreMatcher.normalize(clean)
            if (norm.isEmpty()) continue
            val group = entry.group?.trim()?.takeIf { it.isNotEmpty() }
            val existing = byNorm[norm]
            if (existing == null) {
                byNorm[norm] = SearchTagItem(label = clean, group = group, sourceCount = entry.sourceCount)
            } else if (existing.group == null && group != null) {
                byNorm[norm] = existing.copy(
                    group = group,
                    sourceCount = maxOf(existing.sourceCount, entry.sourceCount),
                )
            } else if (entry.sourceCount > existing.sourceCount) {
                byNorm[norm] = existing.copy(sourceCount = entry.sourceCount)
            }
        }
    }
    return byNorm.values.sortedBy { it.label.lowercase() }
}

@Composable
internal fun CatalogFiltersSheet(
    showGenres: Boolean,
    showOptions: Boolean,
    presets: List<CatalogSearchPreset> = emptyList(),
    allowPresets: Boolean = false,
    hideAdult: Boolean = false,
    onSave: (String, Set<String>) -> Unit = { _, _ -> },
    onLoad: (CatalogSearchPreset) -> Unit = {},
    onDelete: (String) -> Unit = {},
    optionCount: Int = 0,
    options: @Composable () -> Unit,
    selected: Set<String>,
    tags: List<String> = emptyList(),
    tagItems: List<SearchTagItem> = emptyList(),
    tagsLoading: Boolean = false,
    tagsLayout: SearchTagsLayout = SearchTagsLayout.GROUPS,
    onSelectTagsLayout: (SearchTagsLayout) -> Unit = {},
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit,
) {
    var draft by remember { mutableStateOf(selected) }
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(if (showGenres) "genres" else "options") }
    var saveDialog by remember { mutableStateOf(false) }
    var collapsedGroups by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val russian = isRussianLocale()
    val toggle: (String) -> Unit = { key -> draft = toggleNormalizedTag(key, draft) }
    val toggleGroup: (String) -> Unit = { groupKey ->
        collapsedGroups = if (groupKey in collapsedGroups) collapsedGroups - groupKey else collapsedGroups + groupKey
    }
    val allTags = remember(tagItems, tags, selected, hideAdult) {
        extraTagItems(tagItems, tags + selected, hideAdult)
    }
    val filteredTags = remember(query, allTags) {
        val needle = GenreMatcher.normalize(query)
        if (needle.isEmpty()) allTags else allTags.filter { GenreMatcher.normalize(it.label).contains(needle) }
    }
    val filtered = remember(query) { matchingGenres(query) }
    val tagList = rememberLazyListState()
    LaunchedEffect(query, tagsLayout) { tagList.scrollToItem(0) }
    val otherGroupLabel = stringResource(R.string.catalog_tag_group_other)

    YomuSheet(onDismiss = onDismiss) {
        val focus = LocalFocusManager.current
        Column(Modifier.fillMaxWidth().fillMaxHeight(if (showGenres) 0.88f else 0.58f).padding(horizontal = Dimens.l)) {
            if (showGenres && showOptions) {
                YomuSegmentedTabs(
                    tabs = buildList {
                        add(YomuSegmentedTab("genres", stringResource(R.string.catalog_find_genres_tags)))
                        add(YomuSegmentedTab("options", stringResource(R.string.source_filters)))
                        if (allowPresets) add(YomuSegmentedTab("saved", stringResource(R.string.catalog_saved_filters)))
                    },
                    selectedKey = tab,
                    onSelect = { focus.clearFocus(); tab = it },
                    contentPadding = PaddingValues(0.dp),
                )
            } else {
                Text(
                    stringResource(if (showGenres) R.string.catalog_find_genres_tags else R.string.source_filters),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            if (tab == "saved" && allowPresets) {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = Dimens.m)) {
                    item {
                        GlassButton(
                            onClick = { saveDialog = true },
                            enabled = draft.isNotEmpty() || optionCount > 0,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.filter_template_save)) }
                        Text(
                            stringResource(R.string.catalog_saved_hint), Modifier.padding(vertical = Dimens.m),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(presets, key = { it.name }) { preset ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                Modifier.weight(1f).clickable {
                                    draft = preset.tags
                                    onLoad(preset)
                                    query = ""
                                    tab = if (draft.isEmpty()) "options" else "genres"
                                }.padding(vertical = Dimens.m),
                            ) {
                                Text(preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                val labels = preset.tags.map { GenreMatcher.displayName(it, russian) }.toMutableList()
                                SourceContent.entries.firstOrNull { it.name == preset.format }?.let {
                                    labels.add(stringResource(it.hubLabelRes()))
                                }
                                if (preset.pinned) labels.add(stringResource(R.string.catalog_search_pinned_only))
                                if (preset.hideLibrary) labels.add(stringResource(R.string.catalog_hide_library))
                                if (preset.withCover) labels.add(stringResource(R.string.catalog_with_cover))
                                if (preset.alphabetical) labels.add(stringResource(R.string.catalog_order_titles))
                                Text(labels.joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDelete(preset.name) }) {
                                Icon(Icons.Outlined.Delete, stringResource(R.string.filter_template_delete, preset.name))
                            }
                        }
                    }
                }
                if (saveDialog) {
                    TextInputDialog(
                        title = stringResource(R.string.filter_template_save_title),
                        onConfirm = { name -> onSave(name.trim(), draft); saveDialog = false },
                        onDismiss = { saveDialog = false },
                    )
                }
            } else if (tab == "genres") {
                SearchField(
                    query,
                    { query = it },
                    stringResource(R.string.catalog_find_genre_hint),
                    modifier = Modifier.padding(top = Dimens.s),
                    onSearch = { focus.clearFocus() },
                )
                SearchTagsLayoutSwitcher(
                    layout = tagsLayout,
                    onSelect = { next -> focus.clearFocus(); onSelectTagsLayout(next) },
                    modifier = Modifier.padding(top = Dimens.s),
                )
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                    if (draft.isEmpty()) {
                        Text(
                            stringResource(R.string.catalog_find_genre_match_all),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        GenreFilterRow(draft, toggle)
                    }
                }
                LazyColumn(Modifier.weight(1f), state = tagList, contentPadding = PaddingValues(vertical = Dimens.xs)) {
                    val custom = query.trim()
                    val canAddCustom = custom.isNotEmpty() && GenreMatcher.findGenre(custom) == null &&
                        !(hideAdult && adultTag.containsMatchIn(custom)) &&
                        filteredTags.none { GenreMatcher.normalize(it.label) == GenreMatcher.normalize(custom) } &&
                        draft.none { GenreMatcher.normalize(it) == GenreMatcher.normalize(custom) }
                    if (canAddCustom) {
                        item("custom") {
                            YomuCard(
                                onClick = { toggle(custom); query = ""; focus.clearFocus() },
                                modifier = Modifier.fillMaxWidth().padding(bottom = Dimens.s),
                            ) {
                                Text(
                                    stringResource(R.string.catalog_find_custom_tag, custom),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.m),
                                )
                            }
                        }
                    }
                    if (filtered.isEmpty() && filteredTags.isEmpty() && !tagsLoading && query.isNotBlank()) {
                        item("empty-tag-search") {
                            Text(
                                text = stringResource(R.string.catalog_search_genres_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = Dimens.m),
                            )
                        }
                    } else {
                        catalogTagPickerItems(
                            layout = tagsLayout,
                            canonicalGenres = filtered,
                            sourceTags = filteredTags,
                            selected = draft,
                            tagsLoading = tagsLoading,
                            collapsedGroups = collapsedGroups,
                            onToggleGroup = toggleGroup,
                            onToggleTag = toggle,
                            otherGroupLabel = otherGroupLabel,
                            russianLocale = russian,
                        )
                    }
                }
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = Dimens.m)) {
                    item { Text(stringResource(R.string.catalog_find_format_sources), style = MaterialTheme.typography.titleMedium) }
                    item { Column { options() } }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = Dimens.s),
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { query = ""; draft = emptySet(); onClear() }) {
                    Text(stringResource(R.string.filters_reset))
                }
                GlassButton(onClick = { onApply(if (showGenres) draft else selected) }, modifier = Modifier.weight(1f), accent = true) {
                    val active = optionCount + if (showGenres) draft.size else 0
                    val count = if (active > 0) " · $active" else ""
                    Text(stringResource(R.string.filters_apply) + count)
                }
            }
        }
    }
}
