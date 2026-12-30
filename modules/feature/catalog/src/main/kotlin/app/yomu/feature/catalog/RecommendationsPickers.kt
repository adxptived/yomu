package app.yomu.feature.catalog

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassOverlayHost
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.navEdgeBackdrop
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.TopBarHeight
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.pressPulse
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.catalog.CanonicalGenreGroup
import app.yomu.domain.catalog.GenreMatcher
import app.yomu.domain.recommendations.SourcePickerEntry
import app.yomu.domain.recommendations.TagPreference
import app.yomu.domain.recommendations.TagPreferenceState
import app.yomu.source.SourceContent
import java.util.Locale

private enum class SourcePickerTab { ALL, PINNED, SELECTED }
private enum class GenreEditorTab { ALL, LIKED, EXCLUDED }

/**
 * Fullscreen modal window for the Recommendations source picker ("Откуда подбирать").
 * Rendered in a dedicated fullscreen [Dialog] so it never collides with the Catalog topbar
 * or the floating bottom navigation bar.
 */
@Composable
internal fun RecommendationsSourcePickerOverlay(
    entries: List<SourcePickerEntry>,
    initialSelectedIds: Set<Long>,
    initialManualMode: Boolean,
    initialIncludeLocal: Boolean,
    onApply: (selectedIds: Set<Long>, includeLocal: Boolean, allSelected: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val remoteEntries = remember(entries) { entries.filter { !it.isLocalLibrary } }
        val allRemoteIds = remember(remoteEntries) { remoteEntries.map { it.sourceId }.toSet() }

        var draftSelectedIds by remember(initialSelectedIds, initialManualMode, allRemoteIds) {
            mutableStateOf(if (initialManualMode) initialSelectedIds.intersect(allRemoteIds) else allRemoteIds)
        }
        var draftIncludeLocal by remember(initialIncludeLocal) { mutableStateOf(initialIncludeLocal) }
        var query by rememberSaveable { mutableStateOf("") }
        var tab by rememberSaveable { mutableStateOf(SourcePickerTab.ALL) }
        var formatFilter by rememberSaveable { mutableStateOf<String?>(null) }
        var langFilter by rememberSaveable { mutableStateOf<String?>(null) }

        val availableFormats = remember(remoteEntries) {
            remoteEntries.map { it.content }.distinct().sorted()
        }
        val availableLangs = remember(remoteEntries) {
            remoteEntries.map { it.lang.uppercase(Locale.ROOT) }.filter { it.isNotBlank() }.distinct().sorted()
        }

        val filtered = remember(entries, query, tab, formatFilter, langFilter, draftSelectedIds, draftIncludeLocal) {
            val q = query.trim().lowercase(Locale.ROOT)
            entries.filter { entry ->
                val isSelected = if (entry.isLocalLibrary) draftIncludeLocal else entry.sourceId in draftSelectedIds
                val matchesTab = when (tab) {
                    SourcePickerTab.ALL -> true
                    SourcePickerTab.PINNED -> entry.pinned
                    SourcePickerTab.SELECTED -> isSelected
                }
                val matchesQuery = q.isEmpty() || entry.name.lowercase(Locale.ROOT).contains(q)
                val matchesFormat = formatFilter == null || entry.isLocalLibrary || entry.content.equals(formatFilter, ignoreCase = true)
                val matchesLang = langFilter == null || entry.isLocalLibrary || entry.lang.equals(langFilter, ignoreCase = true)
                matchesTab && matchesQuery && matchesFormat && matchesLang
            }
        }

        val selectedCount = draftSelectedIds.size + if (draftIncludeLocal) 1 else 0
        val totalCount = entries.size
        val coveredSelectedCount = remember(remoteEntries, draftSelectedIds, draftIncludeLocal) {
            remoteEntries.count { it.sourceId in draftSelectedIds && it.hasCachedCards } + if (draftIncludeLocal) 1 else 0
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            GlassOverlayHost {
                val backdrop = rememberHazeState()
                val density = LocalDensity.current
                var topBarHeightPx by remember { mutableIntStateOf(0) }
                var bottomBarHeightPx by remember { mutableIntStateOf(0) }
                val topBarPadding = with(density) { topBarHeightPx.toDp() }.coerceAtLeast(TopBarHeight)
                val bottomBarPadding = with(density) { bottomBarHeightPx.toDp() }.coerceAtLeast(104.dp)

                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 640.dp),
                    ) {
                        if (filtered.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .hazeSource(backdrop)
                                    .padding(
                                        start = Dimens.xl,
                                        end = Dimens.xl,
                                        top = topBarPadding + Dimens.m,
                                        bottom = bottomBarPadding + Dimens.m,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(Dimens.s),
                                ) {
                                    Text(
                                        text = stringResource(R.string.rec_sources_no_matches),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    YomuTextButton(
                                        onClick = {
                                            query = ""
                                            tab = SourcePickerTab.ALL
                                            formatFilter = null
                                            langFilter = null
                                        },
                                    ) {
                                        Text(stringResource(R.string.rec_clear_filters))
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .hazeSource(backdrop),
                                contentPadding = PaddingValues(
                                    top = topBarPadding + Dimens.xs,
                                    bottom = bottomBarPadding + Dimens.m,
                                ),
                            ) {
                            items(filtered, key = { it.sourceId }) { entry ->
                                val checked = if (entry.isLocalLibrary) draftIncludeLocal else entry.sourceId in draftSelectedIds
                                val toggle = {
                                    if (entry.isLocalLibrary) {
                                        draftIncludeLocal = !draftIncludeLocal
                                    } else {
                                        draftSelectedIds = if (entry.sourceId in draftSelectedIds) {
                                            draftSelectedIds - entry.sourceId
                                        } else {
                                            draftSelectedIds + entry.sourceId
                                        }
                                    }
                                }
                                val rowInteraction = remember(entry.sourceId) { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .pressPulse(rowInteraction, scaleOnPress = false)
                                        .clickable(
                                            interactionSource = rowInteraction,
                                            indication = null,
                                            role = Role.Checkbox,
                                            onClick = toggle,
                                        )
                                        .padding(horizontal = Dimens.l, vertical = Dimens.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = entry.name.take(1).uppercase(Locale.ROOT),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(Dimens.xxs),
                                        ) {
                                            Text(
                                                text = if (entry.isLocalLibrary) stringResource(R.string.rec_source_library_name) else entry.name,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (entry.pinned) {
                                                Icon(
                                                    Icons.Filled.PushPin,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                        val subtitle = buildList {
                                            if (entry.isLocalLibrary) {
                                                add(stringResource(R.string.rec_on_device))
                                            } else {
                                                if (entry.lang.isNotBlank()) add(entry.lang.uppercase(Locale.ROOT))
                                                val fmtLabel = runCatching { SourceContent.valueOf(entry.content).hubLabelRes() }
                                                    .getOrNull()?.let { stringResource(it) } ?: entry.content
                                                add(fmtLabel)
                                                if (entry.supportsGenreSearch) add(stringResource(R.string.rec_supports_genre_search))
                                            }
                                        }.joinToString(" · ")
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    YomuCheckbox(
                                        checked = checked,
                                        onCheckedChange = null,
                                    )
                                }
                            }
                        }
                    }

                        // Transparent Liquid Glass top bar
                        GlassTopBarBackground(
                            state = backdrop,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .onSizeChanged { if (it.height > 0) topBarHeightPx = it.height },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(bottom = Dimens.xs),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = TopBarHeight)
                                        .padding(start = Dimens.l, end = Dimens.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.rec_sources_picker_title),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    GlassIconButton(onClick = onDismiss) {
                                        Icon(
                                            ActionIcons.Close,
                                            contentDescription = stringResource(R.string.rec_close),
                                        )
                                    }
                                }

                                SearchField(
                                    query = query,
                                    onQueryChange = { query = it },
                                    placeholder = stringResource(R.string.rec_sources_search_hint),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Dimens.l),
                                )

                                Spacer(Modifier.height(Dimens.s))

                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = Dimens.l),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                ) {
                                    item {
                                        YomuFilterChip(
                                            selected = tab == SourcePickerTab.ALL,
                                            onClick = { tab = SourcePickerTab.ALL },
                                            label = { Text(stringResource(R.string.catalog_all)) },
                                        )
                                    }
                                    item {
                                        YomuFilterChip(
                                            selected = tab == SourcePickerTab.PINNED,
                                            onClick = { tab = SourcePickerTab.PINNED },
                                            label = { Text(stringResource(R.string.rec_sources_tab_pinned)) },
                                        )
                                    }
                                    item {
                                        YomuFilterChip(
                                            selected = tab == SourcePickerTab.SELECTED,
                                            onClick = { tab = SourcePickerTab.SELECTED },
                                            label = { Text(stringResource(R.string.rec_sources_tab_selected)) },
                                        )
                                    }
                                }

                                if (availableFormats.size > 1 || availableLangs.size > 1) {
                                    Spacer(Modifier.height(Dimens.xs))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = Dimens.l),
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                    ) {
                                        items(availableFormats, key = { "fmt:$it" }) { fmt ->
                                            val label = runCatching { SourceContent.valueOf(fmt).hubLabelRes() }
                                                .getOrNull()?.let { stringResource(it) } ?: fmt
                                            YomuFilterChip(
                                                selected = formatFilter == fmt,
                                                onClick = { formatFilter = if (formatFilter == fmt) null else fmt },
                                                label = { Text(label) },
                                            )
                                        }
                                        items(availableLangs.take(12), key = { "lang:$it" }) { lang ->
                                            YomuFilterChip(
                                                selected = langFilter == lang,
                                                onClick = { langFilter = if (langFilter == lang) null else lang },
                                                label = { Text(lang) },
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Dimens.l, vertical = Dimens.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.rec_found_count, filtered.size),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                        if (filtered.size < entries.size && filtered.isNotEmpty()) {
                                            YomuTextButton(
                                                onClick = {
                                                    val matchedIds = filtered.filter { !it.isLocalLibrary }.map { it.sourceId }.toSet()
                                                    val matchedLocal = filtered.any { it.isLocalLibrary }
                                                    draftSelectedIds = matchedIds
                                                    draftIncludeLocal = matchedLocal
                                                },
                                            ) {
                                                Text(stringResource(R.string.rec_only_these))
                                            }
                                        }
                                        val allFilteredSelected = filtered.isNotEmpty() && filtered.all { entry ->
                                            if (entry.isLocalLibrary) draftIncludeLocal else entry.sourceId in draftSelectedIds
                                        }
                                        YomuTextButton(
                                            onClick = {
                                                val targetRemoteIds = filtered.filter { !it.isLocalLibrary }.map { it.sourceId }.toSet()
                                                val hasLocal = filtered.any { it.isLocalLibrary }
                                                if (allFilteredSelected) {
                                                    draftSelectedIds = draftSelectedIds - targetRemoteIds
                                                    if (hasLocal) draftIncludeLocal = false
                                                } else {
                                                    draftSelectedIds = draftSelectedIds + targetRemoteIds
                                                    if (hasLocal) draftIncludeLocal = true
                                                }
                                            },
                                        ) {
                                            Text(
                                                stringResource(
                                                    if (allFilteredSelected) R.string.rec_deselect_all else R.string.rec_select_all,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Transparent Liquid Glass bottom bar
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .navEdgeBackdrop(backdrop)
                                .onSizeChanged { if (it.height > 0) bottomBarHeightPx = it.height }
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(horizontal = Dimens.l, vertical = Dimens.m),
                            verticalArrangement = Arrangement.spacedBy(Dimens.s),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred)
                                    .padding(horizontal = Dimens.m, vertical = Dimens.xxs),
                            ) {
                                Text(
                                    text = stringResource(R.string.rec_sources_coverage, coveredSelectedCount, selectedCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            GlassButton(
                                onClick = {
                                    val allSelected = draftSelectedIds == allRemoteIds && draftIncludeLocal
                                    onApply(draftSelectedIds, draftIncludeLocal, allSelected)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                accent = true,
                                backdrop = backdrop,
                            ) {
                                Text(stringResource(R.string.rec_apply_sources, selectedCount, totalCount))
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class GenreEditorItem(
    val key: String,
    val label: String,
    val isCanonical: Boolean,
    val group: CanonicalGenreGroup?,
    val sourceCount: Int = 0,
)

/**
 * Fullscreen modal window for Genres & Tags preferences ("Жанры и теги").
 * Displays combined canonical genres AND real tags collected across enabled sources, candidate pool, and library.
 * Uses grouped rounded cards and compact segmented `+` / `−` pills (with 48dp accessible touch areas).
 */
@Composable
internal fun RecommendationsGenresEditorOverlay(
    initialPreferences: List<TagPreference>,
    extraBookTags: List<String> = emptyList(),
    sourceTags: List<app.yomu.domain.recommendations.RecommendationTagOption> = emptyList(),
    loadingSourceTags: Boolean = false,
    onApply: (List<TagPreference>) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val russian = isRussianLocale()

        var draftStates by remember(initialPreferences) {
            mutableStateOf(initialPreferences.associate { it.tagKey to it.state })
        }
        var query by rememberSaveable { mutableStateOf("") }
        var tab by rememberSaveable { mutableStateOf(GenreEditorTab.ALL) }

        val allTagItems = remember(extraBookTags, sourceTags, initialPreferences, russian) {
            val sourceCountByKey = sourceTags.associate { it.canonicalKey to it.sourceCount }
            val canonical = GenreMatcher.CANONICAL_GENRES.map { g ->
                GenreEditorItem(
                    key = g.key,
                    label = if (russian) g.ru else g.en,
                    isCanonical = true,
                    group = GenreMatcher.groupOf(g.key),
                    sourceCount = sourceCountByKey[g.key] ?: 0,
                )
            }
            val knownKeys = canonical.mapTo(HashSet()) { it.key }
            val mergedNonCanonical = LinkedHashMap<String, GenreEditorItem>()
            for (tag in sourceTags) {
                if (tag.isCanonicalGenre || tag.canonicalKey in knownKeys) continue
                mergedNonCanonical[tag.canonicalKey] = GenreEditorItem(
                    key = tag.canonicalKey,
                    label = tag.displayLabel,
                    isCanonical = false,
                    group = null,
                    sourceCount = tag.sourceCount,
                )
            }
            for (raw in extraBookTags + initialPreferences.filter { !it.isCanonicalGenre }.map { it.tagKey }) {
                val key = GenreMatcher.normalize(raw)
                if (key.isEmpty() || key in knownKeys || key in mergedNonCanonical) continue
                mergedNonCanonical[key] = GenreEditorItem(
                    key = key,
                    label = raw.trim().replaceFirstChar { c -> c.titlecase() },
                    isCanonical = false,
                    group = null,
                    sourceCount = 0,
                )
            }
            val custom = mergedNonCanonical.values.sortedWith(
                compareByDescending<GenreEditorItem> { it.sourceCount }
                    .thenBy { it.label.lowercase(Locale.ROOT) },
            )
            canonical + custom
        }

        val filtered = remember(allTagItems, query, tab, draftStates) {
            val q = query.trim().lowercase(Locale.ROOT)
            allTagItems.filter { item ->
                val st = draftStates[item.key] ?: TagPreferenceState.NEUTRAL
                val matchesTab = when (tab) {
                    GenreEditorTab.ALL -> true
                    GenreEditorTab.LIKED -> st == TagPreferenceState.LIKED
                    GenreEditorTab.EXCLUDED -> st == TagPreferenceState.EXCLUDED
                }
                val matchesQuery = q.isEmpty() ||
                    item.label.lowercase(Locale.ROOT).contains(q) ||
                    item.key.contains(q) ||
                    (item.isCanonical && GenreMatcher.aliasesFor(item.key).any { it.contains(q) })
                matchesTab && matchesQuery
            }
        }

        val grouped = remember(filtered) {
            val order = listOf(CanonicalGenreGroup.CORE, CanonicalGenreGroup.THEMES, CanonicalGenreGroup.AUDIENCE, null)
            order.mapNotNull { g ->
                val items = filtered.filter { it.group == g }
                if (items.isEmpty()) null else g to items
            }
        }

        val likedCount = draftStates.values.count { it == TagPreferenceState.LIKED }
        val excludedCount = draftStates.values.count { it == TagPreferenceState.EXCLUDED }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            GlassOverlayHost {
                val backdrop = rememberHazeState()
                val density = LocalDensity.current
                var topBarHeightPx by remember { mutableIntStateOf(0) }
                var bottomBarHeightPx by remember { mutableIntStateOf(0) }
                val topBarPadding = with(density) { topBarHeightPx.toDp() }.coerceAtLeast(TopBarHeight)
                val bottomBarPadding = with(density) { bottomBarHeightPx.toDp() }.coerceAtLeast(80.dp)

                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 640.dp),
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .hazeSource(backdrop),
                            contentPadding = PaddingValues(
                                start = Dimens.l,
                                end = Dimens.l,
                                top = topBarPadding + Dimens.xs,
                                bottom = bottomBarPadding + Dimens.m,
                            ),
                            verticalArrangement = Arrangement.spacedBy(Dimens.m),
                        ) {
                        grouped.forEach { (group, groupItems) ->
                            item(key = "group_card:${group?.name ?: "OTHER"}") {
                                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                    Text(
                                        text = stringResource(
                                            when (group) {
                                                CanonicalGenreGroup.CORE -> R.string.catalog_genre_group_core
                                                CanonicalGenreGroup.THEMES -> R.string.catalog_genre_group_themes
                                                CanonicalGenreGroup.AUDIENCE -> R.string.catalog_genre_group_audience
                                                null -> R.string.catalog_tag_group_other
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = Dimens.xs),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.fillMaxWidth()) {
                                            groupItems.forEachIndexed { idx, item ->
                                                val current = draftStates[item.key] ?: TagPreferenceState.NEUTRAL
                                                GenrePreferenceRow(
                                                    label = item.label,
                                                    sourceCount = item.sourceCount,
                                                    state = current,
                                                    onStateChange = { next ->
                                                        draftStates = if (next == TagPreferenceState.NEUTRAL) {
                                                            draftStates - item.key
                                                        } else {
                                                            draftStates + (item.key to next)
                                                        }
                                                    },
                                                )
                                                if (idx < groupItems.lastIndex) {
                                                    HorizontalDivider(
                                                        modifier = Modifier.padding(horizontal = Dimens.m),
                                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                        // Transparent Liquid Glass top bar
                        GlassTopBarBackground(
                            state = backdrop,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .onSizeChanged { if (it.height > 0) topBarHeightPx = it.height },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(bottom = Dimens.s),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = TopBarHeight)
                                        .padding(start = Dimens.l, end = Dimens.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.rec_genres_tags),
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (likedCount > 0 || excludedCount > 0) {
                                        YomuTextButton(onClick = { draftStates = emptyMap() }) {
                                            Text(stringResource(R.string.rec_reset_draft))
                                        }
                                    }
                                    GlassIconButton(onClick = onDismiss) {
                                        Icon(ActionIcons.Close, contentDescription = stringResource(R.string.rec_close))
                                    }
                                }

                                SearchField(
                                    query = query,
                                    onQueryChange = { query = it },
                                    placeholder = stringResource(R.string.rec_genres_search_hint),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Dimens.l),
                                )

                                Spacer(Modifier.height(Dimens.s))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Dimens.l),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                ) {
                                    YomuFilterChip(
                                        selected = tab == GenreEditorTab.ALL,
                                        onClick = { tab = GenreEditorTab.ALL },
                                        label = { Text(stringResource(R.string.catalog_all)) },
                                    )
                                    YomuFilterChip(
                                        selected = tab == GenreEditorTab.LIKED,
                                        onClick = { tab = GenreEditorTab.LIKED },
                                        label = {
                                            Text(
                                                if (likedCount > 0) "${stringResource(R.string.rec_genres_tab_liked)} · $likedCount"
                                                else stringResource(R.string.rec_genres_tab_liked),
                                            )
                                        },
                                    )
                                    YomuFilterChip(
                                        selected = tab == GenreEditorTab.EXCLUDED,
                                        onClick = { tab = GenreEditorTab.EXCLUDED },
                                        label = {
                                            Text(
                                                if (excludedCount > 0) "${stringResource(R.string.rec_genres_tab_excluded)} · $excludedCount"
                                                else stringResource(R.string.rec_genres_tab_excluded),
                                            )
                                        },
                                    )
                                }

                                if (loadingSourceTags) {
                                    Spacer(Modifier.height(Dimens.s))
                                    androidx.compose.material3.LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = Dimens.l),
                                    )
                                }
                            }
                        }

                        // Transparent Liquid Glass bottom bar
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .navEdgeBackdrop(backdrop)
                                .onSizeChanged { if (it.height > 0) bottomBarHeightPx = it.height }
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(horizontal = Dimens.l, vertical = Dimens.m),
                        ) {
                            GlassButton(
                                onClick = {
                                    val prefs = draftStates.entries
                                        .filter { it.value != TagPreferenceState.NEUTRAL }
                                        .map { (k, st) ->
                                            TagPreference(
                                                tagKey = k,
                                                state = st,
                                                isCanonicalGenre = GenreMatcher.findGenre(k) != null,
                                            )
                                        }
                                    onApply(prefs)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                accent = true,
                                backdrop = backdrop,
                            ) {
                                Text(stringResource(R.string.rec_apply_genres, likedCount, excludedCount))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Sleek genre row with a compact segmented `+` / `−` pill capsule (36dp visual height, 48dp touch area).
 */
@Composable
private fun GenrePreferenceRow(
    label: String,
    sourceCount: Int = 0,
    state: TagPreferenceState,
    onStateChange: (TagPreferenceState) -> Unit,
) {
    val isLiked = state == TagPreferenceState.LIKED
    val isExcluded = state == TagPreferenceState.EXCLUDED
    val likeDesc = stringResource(R.string.rec_cd_like_tag, label)
    val excludeDesc = stringResource(R.string.rec_cd_exclude_tag, label)
    val activeStateDesc = stringResource(R.string.rec_state_selected)
    val inactiveStateDesc = stringResource(R.string.rec_state_not_selected)

    val reduceMotion = LocalReduceMotion.current
    val animDur = if (reduceMotion) 0 else 180
    val labelColor by animateColorAsState(
        targetValue = when {
            isLiked -> MaterialTheme.colorScheme.primary
            isExcluded -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(animDur),
        label = "genre-label-color",
    )
    val likeBg by animateColorAsState(
        targetValue = if (isLiked) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(animDur),
        label = "genre-like-bg",
    )
    val excludeBg by animateColorAsState(
        targetValue = if (isExcluded) MaterialTheme.colorScheme.errorContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(animDur),
        label = "genre-exclude-bg",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable {
                // Tapping the row toggles Like <-> Neutral for effortless one-hand selection.
                onStateChange(if (isLiked) TagPreferenceState.NEUTRAL else TagPreferenceState.LIKED)
            }
            .padding(start = Dimens.m, end = Dimens.s, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isLiked) FontWeight.Medium else FontWeight.Normal,
                    textDecoration = if (isExcluded) TextDecoration.LineThrough else TextDecoration.None,
                ),
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (sourceCount > 0) {
                Text(
                    text = "· $sourceCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    maxLines = 1,
                )
            }
        }

        // Compact segmented +/- pill capsule inside 48dp accessible touch height
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(36.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(36.dp)
                        .background(likeBg)
                        .clickable(role = Role.Button) {
                            onStateChange(if (isLiked) TagPreferenceState.NEUTRAL else TagPreferenceState.LIKED)
                        }
                        .semantics {
                            contentDescription = likeDesc
                            stateDescription = if (isLiked) activeStateDesc else inactiveStateDesc
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Filled.Check else Icons.Filled.Add,
                        contentDescription = null,
                        tint = if (isLiked) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                VerticalDivider(
                    modifier = Modifier.height(20.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                )
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(36.dp)
                        .background(excludeBg)
                        .clickable(role = Role.Button) {
                            onStateChange(if (isExcluded) TagPreferenceState.NEUTRAL else TagPreferenceState.EXCLUDED)
                        }
                        .semantics {
                            contentDescription = excludeDesc
                            stateDescription = if (isExcluded) activeStateDesc else inactiveStateDesc
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = null,
                        tint = if (isExcluded) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
