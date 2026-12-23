package app.yomu.feature.annotations

import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.asFastScrollTarget
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.YomuStarOutline
import app.yomu.core.ui.components.YomuStar
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.Share
import app.yomu.core.common.UiState
import app.yomu.core.ui.components.CancelableSearchField
import app.yomu.core.ui.components.ChipItem
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.FilterChipsRow
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.OneTimeHint
import app.yomu.core.ui.components.SearchTransition
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetAction
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.SwipeAction
import app.yomu.core.ui.components.SwipeActionsBox
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.YomuBadge
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.YomuTab
import app.yomu.core.ui.components.copyText
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.yomuTabTransition
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.export.AnnotationFormat
import app.yomu.domain.model.HighlightColor
import app.yomu.domain.model.HighlightStyle
import app.yomu.domain.model.Locator
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import app.yomu.core.ui.R as UiR

fun AnnotationFormat.label(): Int = when (this) {
    AnnotationFormat.MARKDOWN -> R.string.export_markdown
    AnnotationFormat.JSON -> R.string.export_json
    AnnotationFormat.HTML -> R.string.export_html
    AnnotationFormat.TXT -> R.string.export_txt
    AnnotationFormat.READWISE_CSV -> R.string.export_readwise
    AnnotationFormat.ANKI_TSV -> R.string.export_anki_tsv
    AnnotationFormat.ANKI_APKG -> R.string.export_anki_apkg
}

fun HighlightStyle.label(): Int = when (this) {
    HighlightStyle.HIGHLIGHT -> R.string.style_highlight
    HighlightStyle.UNDERLINE -> R.string.style_underline
    HighlightStyle.STRIKETHROUGH -> R.string.style_strike
}

@Composable
fun AnnotationsScreen(
    viewModel: AnnotationsViewModel,
    onBack: () -> Unit,
    onOpen: (bookId: Long, locator: Locator?, reference: String) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val incognito = LocalIncognito.current
    val scope = rememberCoroutineScope()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val items by viewModel.items.collectAsStateWithLifecycle()
    val counts by viewModel.counts.collectAsStateWithLifecycle()
    val bookTitle by viewModel.title.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var searching by rememberSaveable { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    BackHandler(enabled = searching) {
        searching = false
        viewModel.setQuery("")
    }
    var menu by remember { mutableStateOf(false) }
    var exportMenu by remember { mutableStateOf(false) }
    var sheetFor by remember { mutableStateOf<AnnotationEntry?>(null) }
    var noteFor by remember { mutableStateOf<AnnotationEntry?>(null) }
    var renameFor by remember { mutableStateOf<AnnotationEntry.B?>(null) }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    val exporters = AnnotationFormat.entries.associateWith { f ->
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(f.mime)) { uri -> if (uri != null) viewModel.export(f, uri) }
    }
    val importer =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.importReadwise(uri) }

    val deletedMsg = stringResource(R.string.annotations_deleted)
    val undoLabel = stringResource(UiR.string.undo)
    val exportedMsg = stringResource(R.string.annotations_exported)
    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { e ->
            when (e) {
                is AnnotationsEvent.Deleted -> scope.launch {
                    if (snackbar.showSnackbar(deletedMsg, undoLabel, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) viewModel.undoDelete(e.entry)
                }
                is AnnotationsEvent.Imported -> scope.launch { snackbar.showSnackbar(resources.getString(R.string.annotations_imported, e.added, e.skipped)) }
                AnnotationsEvent.Exported -> scope.launch { snackbar.showSnackbar(exportedMsg) }
                is AnnotationsEvent.Failed -> scope.launch {
                    val label = if (e.importing) R.string.annotations_import_failed else R.string.annotations_export_failed
                    snackbar.showSnackbar(resources.getString(label, errorMessage(context, e.error)))
                }
            }
        }
    }

    val topBarBackdrop = rememberHazeState()
    Scaffold(
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = topBarBackdrop) },
        topBar = {
            GlassTopBarBackground(topBarBackdrop) { TopAppBar(
                colors = glassTopBarColors(),
                navigationIcon = { GlassIconButton(onClick = onBack) { Icon(ActionIcons.Back, stringResource(UiR.string.back)) } },
                title = {
                    SearchTransition(searching, searchFocus) { active ->
                        if (active) {
                            CancelableSearchField(
                                filter.query, viewModel::setQuery, stringResource(R.string.annotations_search), searchFocus,
                                onCancel = { searching = false; viewModel.setQuery("") },
                            )
                        } else {
                            Column {
                                TopBarTitle(stringResource(if (viewModel.allBooks) R.string.annotations_all_title else R.string.annotations_title))
                                bookTitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                        }
                    }
                },
                actions = actions@{
                    if (searching) return@actions
                    GlassIconButton(onClick = { searching = true }) {
                        Icon(ActionIcons.Search, stringResource(UiR.string.search))
                    }
                    GlassIconButton(onClick = viewModel::toggleSort) {
                        Icon(Icons.AutoMirrored.Filled.Sort, stringResource(if (filter.sort == AnnotationSort.POSITION) R.string.annotations_sort_date else R.string.annotations_sort_position))
                    }
                    Box {
                        GlassIconButton(onClick = { menu = true }) { Icon(ActionIcons.More, stringResource(UiR.string.more)) }
                        YomuDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            YomuMenuItem(
                                text = stringResource(R.string.annotations_export),
                                icon = Icons.Default.FileDownload,
                                onClick = { menu = false; exportMenu = true },
                            )
                            if (viewModel.allBooks) {
                                YomuMenuItem(
                                    text = stringResource(R.string.annotations_import_readwise),
                                    icon = Icons.Default.FileUpload,
                                    onClick = { menu = false; importer.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) },
                                )
                            }
                        }
                        YomuDropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                            AnnotationFormat.entries.forEach { f ->
                                YomuMenuItem(text = stringResource(f.label()), icon = Icons.Default.FileDownload, onClick = {
                                    exportMenu = false
                                    val base = (bookTitle ?: "yomu-annotations").replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60)
                                    exporters.getValue(f).launch("$base.${f.extension}")
                                })
                            }
                        }
                    }
                },
            ) }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().hazeSource(topBarBackdrop)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState(), overscrollEffect = null)
                    .padding(horizontal = Dimens.l),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnnotationTab.entries.forEach { tab ->
                    YomuTab(
                        selected = filter.tab == tab,
                        onClick = { viewModel.setTab(tab) },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(tab.label()))
                                val n = counts[tab] ?: 0
                                if (n > 0) {
                                    val selectedTab = filter.tab == tab
                                    YomuBadge(
                                        text = n.toString(),
                                        modifier = Modifier.padding(start = 6.dp),
                                        containerColor = if (selectedTab) {
                                            androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.22f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                        },
                                        contentColor = androidx.compose.material3.LocalContentColor.current,
                                    )
                                }
                            }
                        },
                    )
                }
            }
            val hasFilterableItems = (counts[filter.tab] ?: 0) > 0 || filter.color != null || filter.favoritesOnly
            var randomEntry by remember { mutableStateOf<AnnotationEntry?>(null) }
            val currentList = (items as? UiState.Data)?.value.orEmpty()
            ExpandVisibility(visible = (filter.tab == AnnotationTab.HIGHLIGHTS || filter.tab == AnnotationTab.QUOTES) && hasFilterableItems) {
                val chips = buildList {
                    if (currentList.size >= 2) {
                        add(
                            ChipItem(
                                stringResource(UiR.string.annotations_random_quote),
                                false,
                                { randomEntry = currentList.random() },
                                Icons.Default.FormatQuote,
                            ),
                        )
                    }
                    add(ChipItem(stringResource(R.string.annotations_all_colors), filter.color == null, { viewModel.setColor(null) }))
                    HighlightColor.entries.forEach { c ->
                        add(ChipItem(stringResource(c.label()), filter.color == c, { viewModel.setColor(if (filter.color == c) null else c) }, Icons.Default.Palette))
                    }
                    add(ChipItem(stringResource(R.string.annotations_favorites_only), filter.favoritesOnly, viewModel::toggleFavorites, YomuStar))
                }
                FilterChipsRow(chips, Modifier.padding(vertical = Dimens.xs))
            }
            randomEntry?.let { entry ->
                app.yomu.core.ui.components.YomuDialog(
                    onDismissRequest = { randomEntry = null },
                    title = { Text(entry.bookTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                            Text(entry.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    },
                    confirmButton = {
                        app.yomu.core.ui.components.GlassButton(accent = true, onClick = {
                            randomEntry = null
                            onOpen(entry.bookId, entry.locator, "${entry.key.first()}:${entry.key.drop(1)}:${entry.createdAt}")
                        }) { Text(stringResource(UiR.string.go)) }
                    },
                    dismissButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                            if (currentList.size >= 2) {
                                YomuTextButton(onClick = { randomEntry = currentList.filter { it.key != entry.key }.randomOrNull() ?: entry }) {
                                    Text(stringResource(UiR.string.annotations_random_quote))
                                }
                            }
                            YomuTextButton(onClick = { randomEntry = null }) { Text(stringResource(UiR.string.close)) }
                        }
                    },
                )
            }
            val reduce = LocalReduceMotion.current
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val shiftPx = with(LocalDensity.current) { 14.dp.roundToPx() }
            val cachedTabItems = remember(viewModel) { HashMap<AnnotationTab, UiState<List<AnnotationEntry>>>() }
            AnimatedContent(
                targetState = filter.tab,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = { yomuTabTransition(targetState.ordinal >= initialState.ordinal, rtl, reduce, shiftPx) },
                label = "annotations-tabs",
            ) { activeTab ->
                val tabItems = if (activeTab == filter.tab) {
                    cachedTabItems[activeTab] = items
                    items
                } else {
                    cachedTabItems[activeTab] ?: items
                }
                when (val s = tabItems) {
                    UiState.Loading -> SkeletonList()
                    UiState.Empty -> {
                        val filtered = filter.query.isNotBlank() || filter.color != null || filter.favoritesOnly
                        EmptyState(
                            title = stringResource(if (filtered) R.string.annotations_no_results else R.string.annotations_empty_title),
                            message = if (filtered) null else stringResource(if (activeTab == AnnotationTab.BOOKMARKS) R.string.annotations_bookmarks_empty else R.string.annotations_empty_message),
                            icon = if (activeTab == AnnotationTab.BOOKMARKS) ActionIcons.Bookmark else Icons.Default.FormatQuote,
                            actionLabel = if (filtered) stringResource(R.string.annotations_reset_filters) else null,
                            onAction = if (filtered) viewModel::clearFilters else null,
                        )
                    }
                    is UiState.Error -> ErrorState(s.error, onRetry = viewModel::retry)
                    is UiState.Data -> {
                        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                        Box(Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(start = Dimens.l, top = Dimens.s, end = Dimens.l, bottom = navBarBottomPadding(Dimens.s)),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                item(key = "swipe-hint") { OneTimeHint("annotations_swipe", stringResource(R.string.hint_annotations_swipe), Modifier.fillMaxWidth()) }
                                var lastBook: Long? = null
                                s.value.forEach { e ->
                                    if (viewModel.allBooks && filter.sort == AnnotationSort.POSITION && e.bookId != lastBook) {
                                        lastBook = e.bookId
                                        item(key = "header-${e.bookId}-${e.key}") {
                                            Text(
                                                e.bookTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(top = Dimens.m, bottom = Dimens.xs),
                                            )
                                        }
                                    }
                                    item(key = e.key) {
                                        SwipeActionsBox(
                                            modifier = motionItem(),
                                            end = SwipeAction.destructive(stringResource(UiR.string.delete)) { viewModel.delete(e) },
                                        ) {
                                            AnnotationCard(
                                                entry = e,
                                                showBook = viewModel.allBooks && filter.sort == AnnotationSort.DATE,
                                                onClick = { onOpen(e.bookId, e.locator, "${e.key.first()}:${e.key.drop(1)}:${e.createdAt}") },
                                                onLongClick = { sheetFor = e },
                                            )
                                        }
                                    }
                                }
                            }
                            app.yomu.core.ui.components.FastScroller(
                                target = listState.asFastScrollTarget(),
                                contentDescription = stringResource(R.string.annotations_title),
                                modifier = Modifier.align(Alignment.CenterEnd).padding(top = Dimens.s, bottom = navBarBottomPadding(Dimens.s)),
                                label = { null },
                            )
                        }
                    }
                }
            }
        }
    }

    sheetFor?.let { e ->
        var showColors by remember(e) { mutableStateOf(false) }
        YomuSheet(onDismiss = { sheetFor = null }) {
            if (showColors && e is AnnotationEntry.H) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(onClick = { showColors = false }) { Icon(ActionIcons.Back, stringResource(UiR.string.back)) }
                    SheetTitle(stringResource(R.string.action_highlight))
                }
                SettingsGroup {
                    HighlightColor.entries.forEachIndexed { idx, c ->
                        if (idx > 0) SheetRowDivider()
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = Dimens.touch)
                                .clickable(role = Role.Button) { sheetFor = null; viewModel.recolor(e, c) }
                                .padding(horizontal = Dimens.l, vertical = Dimens.m),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.l),
                        ) {
                            Box(Modifier.size(18.dp).clip(CircleShape).background(Color(c.argb)))
                            Text(stringResource(c.label()), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                Spacer(Modifier.height(Dimens.s))
            } else {
                SheetTitle(e.text.take(80))
                val actions = buildList<@Composable () -> Unit> {
                    add {
                        SheetAction(Icons.AutoMirrored.Filled.OpenInNew, stringResource(R.string.annotations_open)) {
                            sheetFor = null
                            onOpen(e.bookId, e.locator, "${e.key.first()}:${e.key.drop(1)}:${e.createdAt}")
                        }
                    }
                    when (e) {
                        is AnnotationEntry.H -> {
                            add {
                                SheetAction(
                                    ActionIcons.Edit,
                                    stringResource(if (e.highlight.note.isNullOrBlank()) R.string.annotations_add_note else R.string.annotations_edit_note),
                                ) { sheetFor = null; noteFor = e }
                            }
                            add { SheetAction(Icons.Default.Palette, stringResource(R.string.action_highlight)) { showColors = true } }
                            add {
                                SheetAction(
                                    if (e.highlight.isFavorite) YomuStar else YomuStarOutline,
                                    stringResource(if (e.highlight.isFavorite) R.string.annotations_unfavorite else R.string.annotations_favorite),
                                ) { sheetFor = null; viewModel.toggleFavorite(e) }
                            }
                            add {
                                SheetAction(
                                    Icons.Default.FormatQuote,
                                    stringResource(if (e.highlight.isQuote) R.string.annotations_unmark_quote else R.string.annotations_mark_quote),
                                ) { sheetFor = null; viewModel.toggleQuote(e) }
                            }
                            if (!incognito) {
                                add {
                                    SheetAction(Icons.Default.Image, stringResource(R.string.action_share_image)) {
                                        sheetFor = null
                                        scope.launch(ScreenErrors) {
                                            QuoteImage.share(
                                                context,
                                                e.text,
                                                e.bookTitle,
                                                viewModel.authorsOf(e.bookId),
                                                dark,
                                                resources.getString(R.string.quote_share_title),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        is AnnotationEntry.N -> add {
                            SheetAction(ActionIcons.Edit, stringResource(R.string.annotations_edit_note)) { sheetFor = null; noteFor = e }
                        }
                        is AnnotationEntry.B -> add {
                            SheetAction(ActionIcons.Edit, stringResource(R.string.annotations_rename_bookmark)) { sheetFor = null; renameFor = e }
                        }
                    }
                    add {
                        SheetAction(Icons.Default.ContentCopy, stringResource(UiR.string.copy)) {
                            sheetFor = null
                            copyText(context, e.shareText(), sensitive = incognito)
                        }
                    }
                    if (!incognito) {
                        add { SheetAction(Icons.Default.Share, stringResource(UiR.string.share)) { sheetFor = null; Share.shareText(context, e.shareText()) } }
                    }
                }
                SettingsGroup {
                    actions.forEachIndexed { idx, row ->
                        if (idx > 0) SheetRowDivider()
                        row()
                    }
                }
                SettingsGroup {
                    SheetAction(ActionIcons.Delete, stringResource(UiR.string.delete), destructive = true) { sheetFor = null; viewModel.delete(e) }
                }
                Spacer(Modifier.height(Dimens.s))
            }
        }
    }

    noteFor?.let { e ->
        val initial = when (e) {
            is AnnotationEntry.H -> e.highlight.note.orEmpty()
            is AnnotationEntry.N -> e.note.text
            is AnnotationEntry.B -> e.bookmark.title
        }
        NoteDialog(
            initial = initial,
            quote = (e as? AnnotationEntry.H)?.highlight?.text,
            draft = remember(e) { viewModel.draft(e) },
            onDraft = { viewModel.saveDraft(e, it) },
            onSave = { viewModel.saveNoteNow(e, it) },
            onDelete = if (initial.isNotBlank()) ({ viewModel.clearDraft(e); viewModel.saveNote(e, ""); noteFor = null }) else null,
            onDismiss = { noteFor = null },
        )
    }

    renameFor?.let { b ->
        TextInputDialog(
            title = stringResource(R.string.annotations_rename_bookmark),
            initial = b.bookmark.title,
            onConfirm = { viewModel.saveNote(b, it); renameFor = null },
            onDismiss = { renameFor = null },
        )
    }

}

private fun AnnotationEntry.shareText(): String = when (this) {
    is AnnotationEntry.H -> buildString {
        append("“").append(highlight.text).append("”")
        if (bookTitle.isNotBlank()) append(" — ").append(bookTitle)
        highlight.note?.takeIf { it.isNotBlank() }?.let { append("\n\n").append(it) }
    }
    is AnnotationEntry.N -> note.text
    is AnnotationEntry.B -> "$text — $bookTitle"
}

fun AnnotationTab.label(): Int = when (this) {
    AnnotationTab.HIGHLIGHTS -> R.string.annotations_tab_highlights
    AnnotationTab.NOTES -> R.string.annotations_tab_notes
    AnnotationTab.BOOKMARKS -> R.string.annotations_tab_bookmarks
    AnnotationTab.QUOTES -> R.string.annotations_tab_quotes
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnnotationCard(entry: AnnotationEntry, showBook: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val h = (entry as? AnnotationEntry.H)?.highlight
    val stripe = h?.let { Color(it.color.argb) } ?: MaterialTheme.colorScheme.outlineVariant
    val colorName = h?.let { stringResource(it.color.label()) + ", " + stringResource(it.style.label()) }
    YomuCard(
        modifier = modifier.fillMaxWidth().padding(vertical = Dimens.xs),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick).heightIn(min = Dimens.touch)
                .then(if (colorName != null) Modifier.semantics { contentDescription = colorName + ". " + entry.text } else Modifier),
        ) {
            Box(Modifier.width(6.dp).fillMaxHeight().heightIn(min = 56.dp).background(stripe))
            Column(Modifier.weight(1f).padding(Dimens.m)) {
                when (entry) {
                    is AnnotationEntry.H -> {
                        Text(
                            entry.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontStyle = if (entry.highlight.isQuote) FontStyle.Italic else FontStyle.Normal,
                                textDecoration = when (entry.highlight.style) {
                                    HighlightStyle.UNDERLINE -> TextDecoration.Underline
                                    HighlightStyle.STRIKETHROUGH -> TextDecoration.LineThrough
                                    HighlightStyle.HIGHLIGHT -> null
                                },
                            ),
                            maxLines = 8,
                            overflow = TextOverflow.Ellipsis,
                        )
                        entry.highlight.note?.takeIf { it.isNotBlank() }?.let {
                            Spacer(Modifier.height(Dimens.s))
                            Row {
                                Box(Modifier.width(2.dp).height(18.dp).background(MaterialTheme.colorScheme.primary))
                                Spacer(Modifier.width(Dimens.s))
                                MarkdownText(it, maxLines = 6)
                            }
                        }
                    }
                    is AnnotationEntry.N -> MarkdownText(entry.note.text, maxLines = 10)
                    is AnnotationEntry.B -> Text(entry.bookmark.title, style = MaterialTheme.typography.bodyLarge, maxLines = 3)
                }
                Spacer(Modifier.height(Dimens.s))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val loc = entry.locator
                    val where = listOfNotNull(
                        if (showBook) entry.bookTitle.takeIf { it.isNotBlank() } else null,
                        loc?.chapterTitle?.takeIf { it.isNotBlank() },
                        loc?.let { "${(it.totalProgression * 100).toInt()}%" },
                        dateFormat.format(Date(entry.createdAt)),
                    ).joinToString(" · ")
                    Text(where, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (h?.isFavorite == true) Icon(YomuStar, stringResource(R.string.annotations_favorites_only), Modifier.padding(start = 4.dp).height(16.dp), tint = MaterialTheme.colorScheme.tertiary)
                }
            }
        }
    }
}
