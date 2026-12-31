package app.yomu.feature.catalog

import androidx.compose.material.icons.filled.PushPin
import app.yomu.core.ui.components.layoutChangeMotion
import app.yomu.core.ui.components.PinTiltIcon
import app.yomu.core.ui.components.RefreshSpinIcon
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.turnOnChange
import app.yomu.core.ui.components.FilterSheetBody
import app.yomu.core.ui.components.ActionIcons
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.activity.compose.BackHandler
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.YomuListItem
import app.yomu.core.ui.components.YomuTextButton

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Badge
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassDockCapsule
import app.yomu.core.ui.components.LocalInsideSheet
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuSecondaryButton
import androidx.compose.material3.Icon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.components.BookGridItem
import app.yomu.core.ui.components.BookListItem
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.PillTab
import app.yomu.core.ui.components.PillTabRow
import app.yomu.core.ui.components.PulseClickable
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.RemovableChip
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetSectionHeader
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.TabActionsSheet
import app.yomu.core.ui.components.TabOption
import app.yomu.core.ui.components.TabsPickerSheet
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.GlassPill
import androidx.compose.foundation.layout.FlowRow
import app.yomu.core.ui.components.ToolbarPill
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.catalog.HistoryEntry
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceInfo
import app.yomu.domain.catalog.LibraryDisplay
import app.yomu.domain.catalog.LibrarySortMode
import app.yomu.domain.catalog.SourceSortMode
import app.yomu.domain.model.BookCollection
import app.yomu.domain.model.CatalogEntry
import app.yomu.source.SourceContent
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.yomu.core.ui.R as CoreR

@Composable
internal fun SourceBulkBar(selected: Int, onSelectAll: () -> Unit, onClear: () -> Unit, onActions: () -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        Text(
            stringResource(R.string.source_bulk_selected, selected),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        GlassPill(onClick = onSelectAll) {
            Text(
                stringResource(R.string.source_bulk_select_all),
                Modifier.padding(horizontal = Dimens.m),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (selected > 0) {
            GlassIconButton(onClick = onClear) {
                Icon(ActionIcons.Close, stringResource(R.string.source_bulk_clear))
            }
            GlassPill(onClick = onActions, selected = true) {
                Text(
                    stringResource(R.string.source_bulk_actions),
                    Modifier.padding(horizontal = Dimens.m),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SourceRow(
    s: SourceInfo,
    health: SourceHealth?,
    checking: Boolean,
    editing: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    menuExpanded: Boolean,
    onMenu: () -> Unit,
    onPin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val details = listOfNotNull(
        s.lang.takeIf { it.isNotBlank() && s.kind != SourceInfo.Kind.LOCAL }?.let { langLabel(it, single = true) },
        if (!s.enabled) stringResource(R.string.source_disabled) else null,
        if (s.hidden) stringResource(R.string.source_hidden) else null,
    )
    val lastError = health?.lastError
    val warning = when {
        checking -> null
        lastError != null -> errorMessage(lastError)
        health?.slow == true -> stringResource(R.string.source_slow)
        else -> null
    }
    val availability = when {
        checking -> stringResource(R.string.source_check_running)
        s.kind != SourceInfo.Kind.LOCAL && warning == null && (health?.lastSuccessAt ?: 0L) > 0L -> stringResource(R.string.source_responding)
        else -> null
    }
    val subtitle = (details + listOfNotNull(availability)).joinToString(" · ")
    val errorColor = MaterialTheme.colorScheme.error
    YomuListItem(
        containerColor = if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
        else MaterialTheme.colorScheme.surfaceContainer,
        headlineContent = {
            Text(s.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        },
        supportingContent = {
            Column(Modifier.padding(top = Dimens.xs), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    SourceContentBadge(s)
                    SourceKindBadge(s.kind)
                    if (s.isNsfw) {
                        SourceBadge(stringResource(R.string.ext_nsfw), MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
                if (subtitle.isNotEmpty() || warning != null) {
                    Text(
                        buildAnnotatedString {
                            append(subtitle)
                            if (warning != null) {
                                if (subtitle.isNotEmpty()) append(" · ")
                                withStyle(SpanStyle(color = errorColor)) { append(warning) }
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        // Language, kind and the availability of long names wrap instead of hiding behind an ellipsis.
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        leadingContent = { SourceIcon(s) },
        trailingContent = {
            if (editing) {
                YomuCheckbox(checked = selected, onCheckedChange = null)
            } else {
                val actions: @Composable () -> Unit = {
                    GlassIconButton(onClick = onPin) {
                        PinTiltIcon(
                            pinned = s.pinned,
                            contentDescription = stringResource(if (s.pinned) R.string.source_unpin else R.string.source_pin),
                            tint = if (s.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    GlassIconButton(onClick = onMenu) { MoreActionIcon(expanded = menuExpanded, contentDescription = stringResource(CoreR.string.more)) }
                }
                if (LocalDensity.current.fontScale >= 1.35f) {
                    Column { actions() }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) { actions() }
                }
            }
        },
        modifier = modifier
            .padding(horizontal = Dimens.m, vertical = Dimens.xxs)
            .clip(MaterialTheme.shapes.large)
            .alpha(if (s.enabled && !s.hidden) 1f else 0.55f)
            .combinedClickable(onClick = onOpen, onLongClick = if (editing) onOpen else onMenu),
    )
}

/**
 * A source as a big icon with a two-line name (B1). Long press opens the same menu as a row, which is also how TalkBack
 * reaches pin, settings and the other actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SourceTile(
    s: SourceInfo,
    health: SourceHealth?,
    checking: Boolean,
    editing: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unavailable = !s.enabled || s.hidden
    val language = if (s.kind == SourceInfo.Kind.LOCAL) null else langLabel(s.lang, single = true)
    val badge = when {
        language == null -> null
        s.lang in setOf("", "all", "multi") -> "ML"
        s.lang == "other" -> "??"
        else -> s.lang.replace('_', '-').substringBefore('-').take(2).uppercase(java.util.Locale.ROOT)
    }
    // A square chip that keeps its physical size at any font scale: the language is spoken by the tile itself
    // ("name, full language"), so the visual code stays a small 2-3 letter mark on the icon.
    val badgeFontSize = with(LocalDensity.current) { 8.dp.toSp() }
    val badgeRowWidth = if (LocalConfiguration.current.fontScale >= 1.25f) 108.dp else 80.dp
    val openLabel = stringResource(R.string.ext_open_source)
    PulseClickable(
        onClick = onOpen,
        onLongClick = if (editing) onOpen else onMenu,
        onClickLabel = openLabel,
        onLongClickLabel = stringResource(CoreR.string.more),
        shape = MaterialTheme.shapes.large,
        scaleOnPress = true,
        modifier = modifier
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f) else Color.Transparent)
            .alpha(if (unavailable) 0.55f else 1f)
            .semantics { if (language != null) contentDescription = "${s.name}, $language" },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = Dimens.s, horizontal = Dimens.xxs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                Box(Modifier.align(Alignment.BottomCenter)) {
                    SourceIcon(s, size = 56.dp)
                    when {
                        checking -> ExpressiveLoadingIndicator(Modifier.align(Alignment.BottomEnd).size(14.dp))
                        health?.slow == true -> Icon(
                            Icons.Outlined.HourglassEmpty,
                            stringResource(R.string.source_slow),
                            Modifier.align(Alignment.BottomEnd).size(16.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(2.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (badge != null) {
                        Box(
                            Modifier.align(Alignment.TopEnd)
                                .offset(x = 3.dp, y = 1.dp)
                                .size(19.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clearAndSetSemantics {},
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                badge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = badgeFontSize,
                                    lineHeight = badgeFontSize,
                                    letterSpacing = 0.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
                Row(
                    Modifier.align(Alignment.TopCenter).widthIn(max = badgeRowWidth).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    when {
                        editing -> YomuCheckbox(checked = selected, onCheckedChange = null)
                        s.pinned -> Icon(
                            Icons.Filled.PushPin,
                            stringResource(R.string.catalog_section_pinned),
                            Modifier.size(16.dp).clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(2.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        else -> Spacer(Modifier.size(16.dp))
                    }
                }
            }
            Text(
                s.name,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
            )
        }
    }
}

/** A language section that folds away; the multilingual one starts open and remembers its state. */
@Composable
private fun CollapsibleHeader(text: String, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(start = Dimens.l, end = Dimens.l, top = Dimens.l, bottom = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        Icon(
            Icons.Filled.ExpandMore,
            null, Modifier.turnOnChange(open),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/** "Manga" / "Novels" / "Books" / "Audiobooks" in a colour of its own: the kind of a source is seen at once. */
@Composable
internal fun SourceContentBadge(s: SourceInfo) {
    val (label, icon) = when {
        s.audio -> stringResource(R.string.content_audiobooks) to Icons.Filled.Headphones
        s.content == SourceContent.MANGA -> contentLabel(LocalContext.current, s.content) to ActionIcons.Manga
        else -> contentLabel(LocalContext.current, s.content) to ActionIcons.Book
    }
    SourceBadge(label, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface, icon)
}

@Composable
internal fun SourceKindBadge(kind: SourceInfo.Kind) {
    val label = when (kind) {
        SourceInfo.Kind.BUILT_IN -> stringResource(R.string.source_kind_builtin)
        SourceInfo.Kind.EXTENSION -> stringResource(R.string.source_kind_extension)
        SourceInfo.Kind.OPDS -> "OPDS"
        SourceInfo.Kind.SERVER -> stringResource(R.string.source_kind_server)
        SourceInfo.Kind.LOCAL -> stringResource(R.string.source_kind_local)
    }
    SourceBadge(label, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun SourceBadge(text: String, container: Color, content: Color, icon: ImageVector? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(container)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(12.dp), tint = content)
        Text(text, style = MaterialTheme.typography.labelSmall, color = content, maxLines = 1)
    }
}

@Composable
private fun ListHeader(text: String, modifier: Modifier = Modifier) {
    SheetSectionHeader(text, modifier.padding(top = Dimens.s))
}

@Composable
internal fun LibraryTab(
    favorites: List<CatalogEntry>,
    total: Int,
    display: LibraryDisplay,
    tabs: List<BookCollection>,
    tabMembers: Map<Long, Set<Long>>,
    viewModel: CatalogHomeViewModel,
    onOpenTitle: (Long) -> Unit,
    onBrowse: () -> Unit,
    query: String = "",
    showTabs: Boolean = true,
    gridState: LazyGridState = rememberLazyGridState(),
    onRead: ((Long) -> Unit)? = null,
    topInset: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f),
) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val wheel = rememberRadialWheelController()
    var tab by rememberSaveable { mutableStateOf<Long?>(null) }
    var tabsFor by remember { mutableStateOf<CatalogEntry?>(null) }
    var createTab by remember { mutableStateOf(false) }
    var editTab by remember { mutableStateOf<BookCollection?>(null) }
    var showFilters by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    // A deleted tab falls back to "All".
    if (tab != null && tabs.none { it.id == tab }) tab = null

    if (total == 0) {
        EmptyState(
            title = stringResource(R.string.online_library_empty),
            message = stringResource(R.string.online_library_empty_hint),
            icon = Icons.Outlined.CollectionsBookmark,
            actionLabel = stringResource(R.string.catalog_tab_sources),
            onAction = onBrowse,
            modifier = Modifier.fillMaxSize().padding(top = topInset),
        )
        return
    }
    val openLabel = stringResource(R.string.library_open_short)
    val libraryPins by viewModel.libraryPins.collectAsStateWithLifecycle()
    val tabsLabel = stringResource(R.string.tabs_action)
    val tabsShort = stringResource(R.string.library_tabs_short)
    val downloadLabel = stringResource(R.string.library_download_unread)
    val downloadShort = stringResource(R.string.library_download_short)
    val removeLabel = stringResource(R.string.title_remove_from_library)
    val removeShort = stringResource(R.string.library_remove_short)

    val pinLabel = stringResource(R.string.lib_pin)
    val unpinLabel = stringResource(R.string.lib_unpin)
    fun openEntryWheel(e: CatalogEntry) {
        haptic.perform()
        val actions = buildList {
            add(RadialAction(Icons.Outlined.Info, openLabel, shortLabel = openLabel) { onOpenTitle(e.id) })
            val key = "online:${e.id}"
            val pinned = key in libraryPins
            add(RadialAction(Icons.Default.PushPin, if (pinned) unpinLabel else pinLabel) {
                viewModel.togglePin(key)
            })
            add(RadialAction(Icons.Filled.Bookmarks, tabsLabel, shortLabel = tabsShort) { tabsFor = e })
            if (e.unread > 0) {
                add(
                    RadialAction(ActionIcons.Download, downloadLabel, shortLabel = downloadShort) {
                        viewModel.downloadUnread(listOf(e.id))
                    },
                )
            }
            add(
                RadialAction(ActionIcons.Delete, removeLabel, destructive = true, shortLabel = removeShort) {
                    haptic.confirm()
                    viewModel.removeFromLibrary(listOf(e.id))
                },
            )
        }
        wheel.open(actions, e.title)
    }

    val q = query.trim()
    val activeTab = tab.takeIf { showTabs }
    val shown = remember(favorites, activeTab, tabMembers, q, libraryPins) {
        favorites.filter { e ->
            (activeTab == null || tabMembers[e.id]?.contains(activeTab) == true) &&
                (q.isEmpty() || e.title.contains(q, ignoreCase = true) || e.author?.contains(q, ignoreCase = true) == true)
        }.sortedByDescending { "online:${it.id}" in libraryPins }
    }
    val resetOnlineFilters: () -> Unit = {
        viewModel.updateLibraryDisplay { it.copy(unreadOnly = false, downloadedOnly = false, completedOnly = false) }
    }
    val controls: @Composable () -> Unit = {
        if (showTabs) {
            PillTabRow(
                tabs = listOf(PillTab("all", stringResource(R.string.category_all), total)) +
                    tabs.map { t -> PillTab(t.id.toString(), t.name, tabMembers.values.count { t.id in it }) },
                selected = activeTab?.toString() ?: "all",
                onSelect = { key -> tab = key.toLongOrNull() },
                onLongPress = { key -> key.toLongOrNull()?.let { id -> editTab = tabs.firstOrNull { it.id == id } } },
                addLabel = stringResource(CoreR.string.tabs_new),
                onAdd = { createTab = true },
                modifier = Modifier.padding(top = Dimens.s),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = if (shown.isEmpty()) Dimens.l else Dimens.xs, vertical = Dimens.s),
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val active = listOf(display.unreadOnly, display.downloadedOnly, display.completedOnly).count { it }
            ToolbarPill(Icons.Filled.FilterList, stringResource(R.string.library_filter_short), onClick = { showFilters = true }, badge = active)
            Box {
                ToolbarPill(
                    if (display.descending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                    librarySortLabel(display.sort),
                    onClick = { showSortMenu = true },
                )
                YomuDropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                    LibrarySortMode.entries.forEach { mode ->
                        val selected = display.sort == mode
                        YomuMenuItem(
                            text = librarySortLabel(mode),
                            icon = if (selected) (if (display.descending) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward) else null,
                            selected = selected,
                            onClick = {
                                showSortMenu = false
                                viewModel.setLibrarySort(mode)
                            },
                        )
                    }
                }
            }
        }
        if (display.isFiltered) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = if (shown.isEmpty()) Dimens.l else Dimens.xs)
                    .padding(bottom = Dimens.s),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (display.unreadOnly) {
                    RemovableChip(
                        label = stringResource(R.string.library_filter_unread_short),
                        onRemove = { viewModel.updateLibraryDisplay { it.copy(unreadOnly = false) } },
                    )
                }
                if (display.downloadedOnly) {
                    RemovableChip(
                        label = stringResource(R.string.library_filter_downloaded_short),
                        onRemove = { viewModel.updateLibraryDisplay { it.copy(downloadedOnly = false) } },
                    )
                }
                if (display.completedOnly) {
                    RemovableChip(
                        label = stringResource(R.string.library_filter_completed),
                        onRemove = { viewModel.updateLibraryDisplay { it.copy(completedOnly = false) } },
                    )
                }
                YomuTextButton(onClick = resetOnlineFilters) {
                    Text(stringResource(R.string.filters_reset_all))
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().radialHost(wheel)) {
        if (shown.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(top = topInset)) {
                controls()
                if (display.isFiltered) {
                    EmptyState(
                        title = stringResource(R.string.library_filtered_empty),
                        actionLabel = stringResource(R.string.chapter_filters_reset),
                        onAction = resetOnlineFilters,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (q.isNotEmpty()) {
                    EmptyState(title = stringResource(R.string.online_library_nothing_found), icon = ActionIcons.Search, modifier = Modifier.fillMaxSize())
                } else {
                    EmptyState(
                        title = stringResource(R.string.tab_empty_online),
                        message = stringResource(R.string.tab_empty_online_hint),
                        icon = Icons.Outlined.CollectionsBookmark,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(Dimens.gridMin),
                contentPadding = PaddingValues(start = Dimens.m, end = Dimens.m, top = topInset, bottom = navBarBottomPadding(96.dp)),
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "library-tools", span = { GridItemSpan(maxLineSpan) }) { Column { controls() } }
                items(shown, key = { it.id }) { e ->
                    BookGridItem(
                        title = e.title,
                        subtitle = e.author ?: contentLabel(context, e.type),
                        cover = e.coverUrl,
                        progress = 0f,
                        badge = if (e.unread > 0) e.unread.toString() else null,
                        modifier = motionItem(),
                        onClick = { onOpenTitle(e.id) },
                        onDoubleClick = onRead?.let { read -> { read(e.id) } },
                        onLongClick = { openEntryWheel(e) },
                    )
                }
            }
        }
    }

    if (showFilters) {
        OnlineLibraryFilterSheet(display, viewModel, onDismiss = { showFilters = false })
    }
    wheel.state?.let { w ->
        RadialMenu(state = w, dragSelect = wheel.dragSelect, onDismiss = wheel::dismiss)
    }
    tabsFor?.let { e ->
        val member = tabMembers[e.id].orEmpty()
        TabsPickerSheet(
            title = stringResource(R.string.tabs_pick_title),
            subtitle = e.title,
            tabs = tabs.map { TabOption(it.id, it.name, if (it.id in member) ToggleableState.On else ToggleableState.Off) },
            onToggle = { id -> viewModel.setTab(listOf(e.id), id, id !in member) },
            onCreate = { name -> viewModel.createTab(name, listOf(e.id)) },
            onDismiss = { tabsFor = null },
        )
    }
    if (createTab) {
        TextInputDialog(
            title = stringResource(CoreR.string.tabs_new),
            label = stringResource(CoreR.string.tabs_name),
            onConfirm = { viewModel.createTab(it) },
            onDismiss = { createTab = false },
        )
    }
    editTab?.let { t ->
        val index = tabs.indexOfFirst { it.id == t.id }
        TabActionsSheet(
            name = t.name,
            canMoveLeft = index > 0,
            canMoveRight = index in 0 until tabs.lastIndex,
            onRename = { viewModel.renameTab(t.id, it) },
            onMove = { viewModel.moveTab(t.id, it) },
            onDelete = { viewModel.deleteTab(t.id); if (tab == t.id) tab = null },
            onDismiss = { editTab = null },
        )
    }
}

@Composable
internal fun sourceSortLabel(mode: SourceSortMode): String = stringResource(
    when (mode) {
        SourceSortMode.RECENT -> R.string.source_sort_recent
        SourceSortMode.NAME -> R.string.source_sort_name
        SourceSortMode.LANGUAGE -> R.string.source_sort_language
    },
)

@Composable
private fun librarySortLabel(mode: LibrarySortMode): String = stringResource(
    when (mode) {
        LibrarySortMode.LAST_UPDATE -> R.string.library_sort_last_update
        LibrarySortMode.TITLE -> R.string.library_sort_title
        LibrarySortMode.UNREAD -> R.string.library_sort_unread
        LibrarySortMode.LAST_READ -> R.string.library_sort_last_read
        LibrarySortMode.DATE_ADDED -> R.string.library_sort_date_added
        LibrarySortMode.CHAPTERS -> R.string.library_sort_chapters
    },
)

/** Yomu Glass filter sheet for the online library. */
@Composable
private fun OnlineLibraryFilterSheet(display: LibraryDisplay, viewModel: CatalogHomeViewModel, onDismiss: () -> Unit) {
    val rows: List<Triple<Int, Boolean, (Boolean) -> Unit>> = listOf(
        Triple(R.string.library_filter_unread, display.unreadOnly) { v -> viewModel.updateLibraryDisplay { it.copy(unreadOnly = v) } },
        Triple(R.string.library_filter_downloaded, display.downloadedOnly) { v -> viewModel.updateLibraryDisplay { it.copy(downloadedOnly = v) } },
        Triple(R.string.library_filter_completed, display.completedOnly) { v -> viewModel.updateLibraryDisplay { it.copy(completedOnly = v) } },
    )
    YomuSheet(onDismiss = onDismiss) {
        FilterSheetBody(stringResource(CoreR.string.done), onDismiss) {
            SheetTitle(stringResource(R.string.library_filter_short), trailing = {
                YomuTextButton(onClick = { viewModel.updateLibraryDisplay { it.copy(unreadOnly = false, downloadedOnly = false, completedOnly = false) } }, enabled = display.isFiltered) {
                    Text(stringResource(R.string.filters_reset))
                }
            })
            SettingsGroup {
                rows.forEachIndexed { idx, (label, checked, onChange) ->
                    if (idx > 0) SheetRowDivider()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Dimens.touch)
                            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
                            .padding(horizontal = Dimens.l),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        YomuCheckbox(checked = checked, onCheckedChange = null)
                        Text(stringResource(label), Modifier.padding(start = Dimens.m))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FeedTab(
    entries: List<HistoryEntry>,
    emptyTitle: String,
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    /** [hasEntries] lets the header hide its filters over an empty list. */
    header: @Composable (hasEntries: Boolean) -> Unit,
    onClick: (HistoryEntry) -> Unit,
    onOpenTitle: (HistoryEntry) -> Unit,
    onRemove: ((HistoryEntry) -> Unit)?,
    onMarkRead: (Collection<Long>, Boolean) -> Unit,
    onDownload: (Collection<Long>) -> Unit,
    onRemoveSelected: ((Collection<Long>) -> Unit)?,
    topInset: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f),
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    // Chapter ids are the record identity: the same chapter read again is a second history row, one selection.
    var selection by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var grouping by rememberSaveable { mutableStateOf(app.yomu.domain.catalog.HistoryGrouping.DATE) }
    LaunchedEffect(entries) {
        val present = entries.map { it.chapter.id }.toSet()
        selection = selection.intersect(present)
    }
    val selecting = selection.isNotEmpty()
    val sections = remember(entries, grouping) {
        val byId = entries.associateBy { it.chapter.id }
        app.yomu.domain.catalog.HistoryView.group(entries.map { it.toViewItem() }, grouping)
            .map { section -> section.label to section.items.mapNotNull { byId[it.chapterId] } }
    }
    fun toggle(id: Long) {
        selection = if (id in selection) selection - id else selection + id
    }
    if (entries.isEmpty()) {
        Box(
            modifier.padding(top = topInset, bottom = navBarBottomPadding(Dimens.xl)),
        ) {
            Column(Modifier.fillMaxWidth().align(Alignment.TopStart)) {
                header(false)
            }
            EmptyState(
                title = emptyTitle,
                icon = emptyIcon,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        return
    }
    BackHandler(enabled = selecting) { selection = emptySet() }
    val backdrop = rememberHazeState()
    val bottom = if (LocalInsideSheet.current) Dimens.xs else navBarBottomPadding(Dimens.xs)
    Box(modifier) {
        LazyColumn(
            Modifier.fillMaxSize().hazeSource(backdrop),
            contentPadding = PaddingValues(top = topInset, bottom = bottom + if (selecting) 72.dp else Dimens.xl),
        ) {
            item(key = "header") { header(true) }
            // The grouping and the filters mean nothing over an empty list: they only pushed the empty state down.
            if (entries.isNotEmpty()) {
                item(key = "grouping") {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.l, vertical = Dimens.xs),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.hist_group_by), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        app.yomu.domain.catalog.HistoryGrouping.entries.forEach { mode ->
                            YomuFilterChip(
                                selected = grouping == mode,
                                onClick = { grouping = mode },
                                label = { Text(stringResource(if (mode == app.yomu.domain.catalog.HistoryGrouping.DATE) R.string.hist_group_date else R.string.hist_group_title)) },
                            )
                        }
                    }
                }
            }
            sections.forEach { (label, sectionEntries) ->
                item(key = "section-$label") {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                    )
                }
                items(sectionEntries, key = { "${it.chapter.id}-${it.readAt}" }) { h ->
                    BookListItem(
                        title = h.entryTitle,
                        subtitle = h.chapter.name,
                        cover = h.coverUrl,
                        progress = 0f,
                        modifier = motionItem(),
                        selected = h.chapter.id in selection,
                        selectionMode = selecting,
                        meta = listOfNotNull(
                            relativeTime(h.readAt).ifBlank { null },
                            if (h.chapter.downloaded) stringResource(R.string.chapter_downloaded) else null,
                            if (h.chapter.read) stringResource(R.string.chapter_read) else null,
                        ).joinToString(" · "),
                        onClick = { if (selecting) toggle(h.chapter.id) else onClick(h) },
                        onLongClick = { toggle(h.chapter.id) },
                        trailing = if (selecting) null else {
                            {
                                Row {
                                    GlassIconButton(onClick = { onOpenTitle(h) }) { Icon(Icons.Outlined.CollectionsBookmark, stringResource(R.string.title_open)) }
                                    if (onRemove != null) GlassIconButton(onClick = { onRemove(h) }) { Icon(ActionIcons.Delete, stringResource(CoreR.string.delete)) }
                                }
                            }
                        },
                    )
                }
            }
        }
        if (selecting) {
            CatalogSelectionBar(GlassBackdrop.Capture(backdrop), Modifier.align(Alignment.BottomCenter).padding(bottom = bottom)) {
                GlassIconButton(onClick = { selection = emptySet() }) { Icon(ActionIcons.Close, stringResource(CoreR.string.close)) }
                Text(
                    stringResource(R.string.feed_selected, selection.size),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
                GlassIconButton(onClick = { onMarkRead(selection, true); selection = emptySet() }) {
                    Icon(ActionIcons.Check, stringResource(R.string.feed_mark_read))
                }
                GlassIconButton(onClick = { onDownload(selection); selection = emptySet() }) {
                    Icon(ActionIcons.Download, stringResource(R.string.feed_download))
                }
                if (onRemoveSelected != null) {
                    GlassIconButton(onClick = { onRemoveSelected(selection); selection = emptySet() }) {
                        Icon(ActionIcons.Delete, stringResource(R.string.feed_remove_history))
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogSelectionBar(backdrop: GlassBackdrop, modifier: Modifier, actions: @Composable () -> Unit) {
    GlassDockCapsule(backdrop, modifier.padding(horizontal = Dimens.s)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(Dimens.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) { actions() }
    }

}

/** One feed row in the filters' terms: read state, download and bookmark are independent questions. */
internal fun app.yomu.data.catalog.HistoryEntry.toViewItem() = app.yomu.domain.catalog.HistoryViewItem(
    chapterId = chapter.id,
    titleId = chapter.entryId,
    title = entryTitle,
    chapter = chapter.name,
    at = readAt,
    read = chapter.read,
    downloaded = chapter.downloaded,
    bookmarked = chapter.bookmarked,
)

/** Read/unread, downloaded and bookmarked filters of the updates and history feeds. */
@Composable
internal fun HistoryFilterRow(filter: app.yomu.domain.catalog.HistoryFilter, onChange: (app.yomu.domain.catalog.HistoryFilter) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.l, vertical = Dimens.xs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            app.yomu.domain.catalog.HistoryReadFilter.ALL to R.string.hist_filter_all,
            app.yomu.domain.catalog.HistoryReadFilter.READ to R.string.hist_filter_read,
            app.yomu.domain.catalog.HistoryReadFilter.UNREAD to R.string.hist_filter_unread,
        ).forEach { (value, label) ->
            YomuFilterChip(
                selected = filter.read == value,
                onClick = { onChange(filter.copy(read = value)) },
                label = { Text(stringResource(label)) },
            )
        }
        YomuFilterChip(
            selected = filter.downloadedOnly,
            onClick = { onChange(filter.copy(downloadedOnly = !filter.downloadedOnly)) },
            label = { Text(stringResource(R.string.hist_filter_downloaded)) },
        )
        YomuFilterChip(
            selected = filter.bookmarkedOnly,
            onClick = { onChange(filter.copy(bookmarkedOnly = !filter.bookmarkedOnly)) },
            label = { Text(stringResource(R.string.hist_filter_bookmarked)) },
        )
    }
}

@Composable
private fun UpdatesFeedPane(
    viewModel: CatalogHomeViewModel,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    topInset: androidx.compose.ui.unit.Dp,
) {
    val loaded by viewModel.updatesLoaded.collectAsStateWithLifecycle()
    UpdatesFeedContent(
        updates = loaded,
        onCheckUpdates = viewModel::checkUpdates,
        onMarkRead = viewModel::setChaptersRead,
        onDownload = viewModel::downloadChapters,
        onReadChapter = onReadChapter,
        onOpenTitle = onOpenTitle,
        topInset = topInset,
    )
}

@Composable
private fun UpdatesFeedContent(
    updates: List<HistoryEntry>?,
    onCheckUpdates: () -> Unit,
    onMarkRead: (Collection<Long>, Boolean) -> Unit,
    onDownload: (Collection<Long>) -> Unit,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    topInset: androidx.compose.ui.unit.Dp,
) {
    if (updates == null) {
        SkeletonList(Modifier.fillMaxSize().padding(top = topInset))
        return
    }
    var filter by remember { mutableStateOf(app.yomu.domain.catalog.HistoryFilter()) }
    val shown = remember(updates, filter) { updates.filter { filter.matches(it.toViewItem()) } }
    FeedTab(
        entries = shown,
        emptyTitle = stringResource(R.string.updates_empty),
        emptyIcon = Icons.Outlined.NewReleases,
        topInset = topInset,
        header = {
            var checkTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
            YomuSecondaryButton(onClick = { checkTrigger += 1; onCheckUpdates() }, modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s)) {
                RefreshSpinIcon(spinning = false, trigger = checkTrigger, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.catalog_check_updates), Modifier.padding(start = Dimens.s))
            }
            if (updates.isNotEmpty()) HistoryFilterRow(filter) { filter = it }
        },
        onClick = { onReadChapter(it.chapter.id) },
        onOpenTitle = { onOpenTitle(it.chapter.entryId) },
        onRemove = null,
        onMarkRead = onMarkRead,
        onDownload = onDownload,
        onRemoveSelected = null,
    )
}

@Composable
fun ActivityUpdatesPane(
    viewModel: UpdatesViewModel,
    snackbar: SnackbarHostState,
    onReadChapter: (Long) -> Unit,
    onOpenTitle: (Long) -> Unit,
    topInset: androidx.compose.ui.unit.Dp,
) {
    val loaded by viewModel.updatesLoaded.collectAsStateWithLifecycle()
    CatalogEventsEffect(viewModel.events, snackbar, onOpenTitle)
    UpdatesFeedContent(
        updates = loaded,
        onCheckUpdates = viewModel::checkUpdates,
        onMarkRead = viewModel::setChaptersRead,
        onDownload = viewModel::downloadChapters,
        onReadChapter = onReadChapter,
        onOpenTitle = onOpenTitle,
        topInset = topInset,
    )
}
