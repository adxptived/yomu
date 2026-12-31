package app.yomu.feature.catalog

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.FilterActionOverlay
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.YomuStarOutline
import app.yomu.core.ui.components.YomuStar
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.minimumInteractiveComponentSize
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.glassBarControl
import app.yomu.core.ui.components.glassIndication
import app.yomu.core.ui.components.motionSpec
import androidx.compose.foundation.layout.height
import androidx.compose.material3.VerticalDivider
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.glassFinish
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Scaffold
import androidx.compose.ui.input.pointer.pointerInput
import app.yomu.core.ui.components.barBackdrop
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.GlassIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

// Source-specific labels have no reliable rating outside a loaded tag snapshot.
internal fun Set<String>.visibleSearchTags(conceal: Boolean): Set<String> =
    if (!conceal) this else filterTo(linkedSetOf()) { GenreMatcher.findGenre(GenreMatcher.tagName(it)) != null }

internal fun matchingGenres(query: String): List<String> {
    val needle = GenreMatcher.normalize(query)
    return GenreMatcher.CANONICAL_GENRES.filter { genre ->
        GenreMatcher.aliasesFor(genre.key).any { needle in it }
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
            val adult = entry.adult || adultTag.containsMatchIn(clean) || adultTag.containsMatchIn(entry.group.orEmpty())
            if (hideAdult && adult) continue
            if (GenreMatcher.findGenre(clean) != null) continue
            val norm = GenreMatcher.normalize(clean)
            if (norm.isEmpty()) continue
            val group = entry.group?.trim()?.takeIf { it.isNotEmpty() }
            val existing = byNorm[norm]
            byNorm[norm] = if (existing == null) {
                entry.copy(label = clean, group = group, adult = adult)
            } else {
                existing.copy(
                    group = if (existing.adult == adult) existing.group ?: group else if (adult) existing.group else group,
                    sourceCount = maxOf(existing.sourceCount, entry.sourceCount),
                    adult = existing.adult && adult,
                )
            }
        }
    }
    return byNorm.values.sortedBy { it.label.lowercase() }
}

@Composable
internal fun CatalogFiltersSheet(
    showGenres: Boolean,
    showOptions: Boolean,
    startWithOptions: Boolean = false,
    presets: List<CatalogSearchPreset> = emptyList(),
    allowPresets: Boolean = false,
    hideAdult: Boolean = false,
    concealAdult: Boolean = false,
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
    favorites: Set<String> = emptySet(),
    onFavorite: ((String) -> Unit)? = null,
    onSelectTagsLayout: (SearchTagsLayout) -> Unit = {},
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit,
) {
    var draft by rememberSaveable { mutableStateOf(selected) }
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(if (showGenres && !startWithOptions) "genres" else "options") }
    var saveDialog by remember { mutableStateOf(false) }
    var collapsedGroups by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val russian = isRussianLocale()
    var adultSection by remember(hideAdult, concealAdult) { mutableStateOf(false) }
    val toggle: (String, Boolean) -> Unit = { key, exclude ->
        val current = selectedTag(GenreMatcher.tagName(key), draft)
        draft = if (!exclude && current != null) draft - current else toggleNormalizedTag(key, draft, exclude)
    }
    val toggleGroup: (String) -> Unit = { groupKey ->
        collapsedGroups = if (groupKey in collapsedGroups) collapsedGroups - groupKey else collapsedGroups + groupKey
    }
    val allTags = remember(tagItems, tags, hideAdult) {
        extraTagItems(tagItems, tags, hideAdult)
    }
    val adultCount = remember(allTags) { allTags.count { it.adult } }
    val adultNames = remember(allTags) {
        allTags.filter { it.adult }.mapTo(hashSetOf()) { GenreMatcher.normalize(it.label) }
    }
    val hideAdultFilter = remember { app.yomu.domain.catalog.DiscoverFilters(hideAdult = true) }
    fun isAdultTag(raw: String): Boolean {
        val name = GenreMatcher.tagName(raw)
        return GenreMatcher.normalize(name) in adultNames || !hideAdultFilter.accepts(setOf(name))
    }
    val visibleDraft = remember(draft, concealAdult, hideAdult, adultSection, adultNames) {
        if (hideAdult || (concealAdult && !adultSection)) {
            draft.filterTo(linkedSetOf()) { !isAdultTag(it) }
        } else draft
    }
    val names = remember(allTags) { allTags.associateWith { GenreMatcher.normalize(it.label) } }
    val needle = remember(query) { GenreMatcher.normalize(query) }
    var showFavorites by rememberSaveable { mutableStateOf(false) }
    val visibleFavorites = remember(favorites, hideAdult, concealAdult, adultSection, adultNames) {
        if (!hideAdult && (!concealAdult || adultSection)) favorites else favorites.filterTo(linkedSetOf()) {
            !isAdultTag(it)
        }
    }
    val filteredTags = remember(needle, names, adultSection) {
        allTags.filter { it.adult == adultSection && names.getValue(it).contains(needle) }
    }
    val filtered = remember(query, adultSection) { if (adultSection) emptyList() else matchingGenres(query) }
    val tagList = rememberLazyListState()
    LaunchedEffect(query, tagsLayout, adultSection) { tagList.scrollToItem(0) }
    val otherGroupLabel = stringResource(R.string.catalog_tag_group_other)

    YomuSheet(onDismiss = onDismiss) {
        val focus = LocalFocusManager.current
        if (showFavorites) {
            SelectedTagsSheet(
                visibleDraft, visibleFavorites, true,
                onToggle = { toggle(it, false) }, onExclude = { toggle(it, true) },
                onFavorite = onFavorite, onDismiss = { showFavorites = false },
            )
        }
        // The header and the query share a trailing column, including the button hit area.
        val fieldInset = Dimens.l
        val actionGap = Dimens.s
        Column(Modifier.fillMaxWidth().fillMaxHeight(if (showGenres) 0.88f else 0.58f)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = fieldInset),
                horizontalArrangement = Arrangement.spacedBy(actionGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (showGenres && showOptions) {
                        YomuSegmentedTabs(
                            tabs = buildList {
                                add(
                                    YomuSegmentedTab(
                                        "genres",
                                        stringResource(R.string.catalog_find_genres_tags),
                                        count = visibleDraft.size.takeIf { it > 0 },
                                    ),
                                )
                                add(
                                    YomuSegmentedTab(
                                        "options",
                                        stringResource(R.string.source_filters),
                                        count = optionCount.takeIf { it > 0 },
                                    ),
                                )
                                if (allowPresets) {
                                    add(
                                        YomuSegmentedTab(
                                            "saved",
                                            stringResource(R.string.catalog_saved_filters),
                                            count = presets.size.takeIf { it > 0 },
                                        ),
                                    )
                                }
                            },
                            selectedKey = tab,
                            onSelect = { focus.clearFocus(); tab = it },
                            glass = true,
                            contentPadding = PaddingValues(vertical = Dimens.xs),
                        )
                    } else {
                        Text(
                            stringResource(if (showGenres) R.string.catalog_find_genres_tags else R.string.source_filters),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
                GlassIconButton(
                    onClick = { query = ""; draft = emptySet(); adultSection = false; onClear() },
                    enabled = draft.isNotEmpty() || optionCount > 0 || query.isNotEmpty() || adultSection,
                ) {
                    Icon(Icons.Outlined.RestartAlt, stringResource(R.string.filters_reset))
                }
            }
            FilterActionOverlay(
                modifier = Modifier.weight(1f),
                action = { backdrop ->
                    GlassButton(
                        onClick = { onApply(if (showGenres) draft else selected) },
                        modifier = Modifier.fillMaxWidth(),
                        accent = true,
                        backdrop = backdrop,
                    ) {
                        val active = optionCount + if (showGenres) draft.size else 0
                        val count = if (active > 0) " · $active" else ""
                        Text(stringResource(R.string.filters_apply) + count)
                    }
                },
            ) { footer, backdrop ->
                val reveal = remember { Animatable(1f) }
                val reduce = LocalReduceMotion.current
                val lastTab = remember { mutableStateOf(tab) }
                LaunchedEffect(tab, reduce) {
                    if (!reduce && lastTab.value != tab) {
                        lastTab.value = tab
                        reveal.snapTo(0f)
                        reveal.animateTo(1f, tween(150))
                    } else {
                        lastTab.value = tab
                        reveal.snapTo(1f)
                    }
                }
                val page = Modifier.graphicsLayer {
                    alpha = reveal.value
                    translationX = (1f - reveal.value) * 6.dp.toPx()
                }
                if (tab == "saved" && allowPresets) {
                    LazyColumn(
                        page.fillMaxWidth().fillMaxHeight().hazeSource(backdrop).background(MaterialTheme.colorScheme.surfaceContainerLow),
                        contentPadding = PaddingValues(start = Dimens.l, end = Dimens.l, top = Dimens.m, bottom = footer),
                    ) {
                        item {
                            val count = draft.size + optionCount
                            SearchHeading(stringResource(R.string.search_current_filters) + " · $count")
                            Row(
                                Modifier.fillMaxWidth().clip(CircleShape)
                                    .glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    Modifier.weight(1f).heightIn(min = Dimens.touch)
                                        .clickable(enabled = count > 0) { saveDialog = true }.padding(horizontal = Dimens.s),
                                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val tint = if (count > 0) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                                    Icon(Icons.Outlined.BookmarkAdd, null, Modifier.size(18.dp), tint = tint)
                                    Text(stringResource(R.string.filter_template_save), Modifier.padding(start = Dimens.xs),
                                        color = tint, style = MaterialTheme.typography.labelLarge)
                                }
                                if (onFavorite != null) {
                                    VerticalDivider(Modifier.height(22.dp))
                                    Row(
                                        Modifier.weight(1f).heightIn(min = Dimens.touch)
                                            .clickable { showFavorites = true }.padding(horizontal = Dimens.s),
                                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(if (visibleFavorites.isEmpty()) YomuStarOutline else YomuStar, null,
                                            Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
                                        Text(stringResource(R.string.tag_favorites) + " · " + visibleFavorites.size,
                                            Modifier.padding(start = Dimens.xs), style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                            SearchHeading(stringResource(R.string.search_saved_sets) + " · " + presets.size)
                            if (presets.isEmpty()) {
                                YomuCard(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(Dimens.xl), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                        Icon(Icons.Outlined.Bookmarks, null, tint = MaterialTheme.colorScheme.primary)
                                        Text(stringResource(R.string.search_empty_sets), style = MaterialTheme.typography.titleMedium)
                                        Text(stringResource(R.string.catalog_saved_hint), style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        items(presets, key = { it.name }) { preset ->
                            YomuCard(Modifier.fillMaxWidth().padding(bottom = Dimens.s)) {
                                Row(Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.s),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Column(
                                        Modifier.weight(1f).clickable {
                                            draft = preset.tags
                                            onLoad(preset)
                                            query = ""
                                            tab = if (draft.isEmpty()) "options" else "genres"
                                        }.padding(vertical = Dimens.m),
                                    ) {
                                        Text(preset.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                                        val labels = if ((hideAdult || concealAdult) && preset.tags.isNotEmpty()) {
                                            mutableListOf(stringResource(R.string.tags_summary, preset.tags.size))
                                        } else preset.tags.map { GenreMatcher.displayName(it, russian) }.toMutableList()
                                        labels.addAll(0, filterLabels(SearchFormats.from(preset), CatalogResultFilters(
                                            preset.hideLibrary, preset.withCover, preset.alphabetical, preset.strictTags,
                                            preset.libraryOnly, preset.withoutCover, preset.descending,
                                        )))
                                        Text(labels.joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    GlassIconButton(onClick = { onDelete(preset.name) }) {
                                        Icon(ActionIcons.Delete, stringResource(R.string.filter_template_delete, preset.name), Modifier.size(18.dp))
                                    }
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
                    Scaffold(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets(0),
                        topBar = {
                            val showAdultToggle = adultCount > 0 || adultSection || (!hideAdult && visibleDraft.size < draft.size)
                            Column(
                                // Extend the blur fade below the last row of controls.
                                Modifier.fillMaxWidth().barBackdrop(backdrop)
                                    .padding(start = fieldInset, end = fieldInset, bottom = Dimens.m)
                                    .pointerInput(Unit) {
                                        // Keep taps between controls from reaching obscured tags.
                                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                                    },
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(top = Dimens.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(actionGap),
                                ) {
                                    SearchField(
                                        query,
                                        { query = it },
                                        stringResource(R.string.catalog_find_genre_hint),
                                        modifier = Modifier.weight(1f),
                                        onSearch = { focus.clearFocus() },
                                    )
                                    SearchTagsLayoutSwitcher(tagsLayout) { next ->
                                        focus.clearFocus()
                                        onSelectTagsLayout(next)
                                    }
                                }
                                if (onFavorite != null || showAdultToggle) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(top = Dimens.xs),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                    ) {
                                        if (onFavorite != null) {
                                            val favLabel = stringResource(R.string.tag_favorites)
                                            val favText = if (visibleFavorites.isEmpty()) {
                                                favLabel
                                            } else {
                                                "$favLabel · ${visibleFavorites.size}"
                                            }
                                            GlassPill(
                                                onClick = { focus.clearFocus(); showFavorites = true },
                                                selected = visibleFavorites.isNotEmpty(),
                                                contentColor = if (visibleFavorites.isNotEmpty()) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                modifier = Modifier
                                                    .weight(1f, fill = false)
                                                    .semantics { contentDescription = favLabel },
                                            ) {
                                                Row(
                                                    Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Icon(
                                                        if (visibleFavorites.isEmpty()) YomuStarOutline else YomuStar,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                        tint = MaterialTheme.colorScheme.primary,
                                                    )
                                                    Text(
                                                        text = favText,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        if (showAdultToggle) {
                                            val scheme = MaterialTheme.colorScheme
                                            val action = stringResource(if (adultSection) R.string.tags_general else R.string.tags_reveal)
                                            val source = remember { MutableInteractionSource() }
                                            val activeFill by animateColorAsState(
                                                if (adultSection) scheme.primaryContainer.copy(alpha = 0.88f) else Color.Transparent,
                                                animationSpec = motionSpec(),
                                                label = "adult-pill-fill",
                                            )
                                            val activeInk by animateColorAsState(
                                                if (adultSection) scheme.onPrimaryContainer else scheme.onSurface,
                                                animationSpec = motionSpec(),
                                                label = "adult-pill-ink",
                                            )
                                            val adultRim = if (adultSection) {
                                                BorderStroke(1.dp, scheme.primary.copy(alpha = 0.65f))
                                            } else {
                                                null
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .heightIn(min = 36.dp)
                                                    .glassBarControl(source, highlight = activeFill)
                                                    .toggleable(
                                                        value = adultSection,
                                                        interactionSource = source,
                                                        indication = glassIndication(),
                                                        role = Role.Switch,
                                                    ) { adultSection = it }
                                                    .semantics { contentDescription = action },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Row(
                                                    Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                ) {
                                                    if (adultSection) {
                                                        Icon(
                                                            ActionIcons.Check,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(15.dp),
                                                            tint = activeInk,
                                                        )
                                                    }
                                                    Text(
                                                        if (concealAdult || adultCount == 0) "18+" else "18+ · $adultCount",
                                                        color = activeInk,
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontWeight = if (adultSection) FontWeight.SemiBold else FontWeight.Medium,
                                                        ),
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (visibleDraft.isNotEmpty()) {
                                    GenreFilterRow(
                                        visibleDraft,
                                        { draft = draft - it },
                                        Modifier.padding(top = Dimens.s),
                                        visibleFavorites,
                                        onFavorite,
                                    ) { toggle(it, true) }
                                }
                            }
                        },
                    ) { padding ->
                        LazyColumn(
                            modifier = page.fillMaxWidth().fillMaxHeight().hazeSource(backdrop)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow),
                            state = tagList,
                            contentPadding = PaddingValues(
                                start = Dimens.l, end = Dimens.l,
                                top = padding.calculateTopPadding(), bottom = footer,
                            ),
                        ) {
                            if (query.isBlank()) {
                                item("hold-hint") {
                                    Row(
                                        modifier = Modifier
                                            .padding(bottom = Dimens.s)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.Info,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = stringResource(R.string.tags_hold_exclude),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            val custom = query.trim()
                            val canAddCustom = custom.isNotEmpty() && !GenreMatcher.isExcluded(custom) &&
                                GenreMatcher.findGenre(custom) == null &&
                                !(hideAdult && adultTag.containsMatchIn(custom)) &&
                                needle !in names.values &&
                                !isTagSelected(custom, draft)
                            if (canAddCustom) {
                                item("custom") {
                                    YomuCard(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = Dimens.s).combinedClickable(
                                            onClick = { toggle(custom, false); query = ""; focus.clearFocus() },
                                            onLongClickLabel = stringResource(R.string.tags_exclude),
                                            onLongClick = { toggle(custom, true); query = ""; focus.clearFocus() },
                                        ),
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
                            if (!canAddCustom && filtered.isEmpty() && filteredTags.isEmpty() && !tagsLoading && query.isNotBlank()) {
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
                    }
                } else {
                    LazyColumn(
                        page.fillMaxWidth().fillMaxHeight().hazeSource(backdrop).background(MaterialTheme.colorScheme.surfaceContainerLow),
                        contentPadding = PaddingValues(start = Dimens.l, end = Dimens.l, top = Dimens.m, bottom = footer),
                    ) {
                        item { Column { options() } }
                    }
                }

            }
        }
    }
}
