package app.yomu.feature.dictionary

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ChipItem
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.FilterChipsRow
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.rememberCollapsibleSearchHeader
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.glossary.GlossaryEntry
import app.yomu.domain.glossary.GlossaryIndex
import app.yomu.domain.glossary.GlossaryKind
import app.yomu.domain.index.IndexPlan
import app.yomu.domain.index.IndexPlans
import app.yomu.domain.index.IndexState
import app.yomu.domain.index.TextSearchKind
import app.yomu.domain.model.Locator
import kotlinx.coroutines.launch

/** Glossary notes and the opt-in index panel, hosted by the Dictionary destination. */
@Composable
fun GlossaryContent(
    viewModel: GlossaryViewModel,
    onOpenBook: (Long, Locator?, String) -> Unit,
    topInset: Dp = 0.dp,
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val bookFilter by viewModel.bookFilter.collectAsStateWithLifecycle()
    val kindFilter by viewModel.kindFilter.collectAsStateWithLifecycle()
    val retainHonorifics by viewModel.retainHonorifics.collectAsStateWithLifecycle()
    val books by viewModel.books.collectAsStateWithLifecycle()
    val booksWithEntries by viewModel.booksWithEntries.collectAsStateWithLifecycle()
    val plan by viewModel.plan.collectAsStateWithLifecycle()
    val estimate by viewModel.estimate.collectAsStateWithLifecycle()
    val enabled by viewModel.indexEnabled.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val hits by viewModel.hitsList.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val incognito = LocalIncognito.current
    val exportedText = stringResource(R.string.gloss_exported)
    val importEmptyText = stringResource(R.string.gloss_import_empty)

    val exporters = GlossaryExportFormat.entries.associateWith { format ->
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) { uri ->
            uri?.let { viewModel.exportTo(format, it) }
        }
    }
    var importReplace by remember { mutableStateOf(false) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importFrom(it, replace = importReplace) }
    }

    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            val msg = when (event) {
                GlossaryEvent.Exported -> exportedText
                GlossaryEvent.ImportEmpty -> importEmptyText
                is GlossaryEvent.Imported -> resources.getString(R.string.gloss_import_result, event.added, event.merged, event.skipped)
                is GlossaryEvent.Failed -> errorMessage(context, event.error)
            }
            scope.launch { snackbar.showSnackbar(msg) }
        }
    }

    var editing by remember { mutableStateOf<GlossaryEntry?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<GlossaryEntry?>(null) }
    var bookMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }

    val searchHeader = rememberCollapsibleSearchHeader("glossary-search")
    val hasActiveFilter = query.isNotBlank() || bookFilter != null || kindFilter != null
    val headerVisible = hasActiveFilter || !searchHeader.compact
    LaunchedEffect(hasActiveFilter) {
        if (hasActiveFilter) searchHeader.expand()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().nestedScroll(searchHeader)) {
            ExpandVisibility(visible = headerVisible) {
                Column(Modifier.fillMaxWidth().padding(top = topInset)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = Dimens.xs)) {
                        SearchField(
                            query = query,
                            onQueryChange = { viewModel.query.value = it },
                            placeholder = stringResource(R.string.gloss_search),
                            modifier = Modifier.weight(1f).padding(start = Dimens.l, top = Dimens.s, bottom = Dimens.s),
                        )
                        Box {
                            GlassIconButton(onClick = { bookMenu = true }) {
                                Icon(Icons.Default.Book, stringResource(R.string.gloss_filter_book))
                            }
                            YomuDropdownMenu(expanded = bookMenu, onDismissRequest = { bookMenu = false }) {
                                YomuMenuItem(
                                    text = stringResource(R.string.gloss_all_books),
                                    icon = Icons.AutoMirrored.Filled.LibraryBooks,
                                    selected = bookFilter == null,
                                    onClick = { bookMenu = false; viewModel.bookFilter.value = null },
                                )
                                booksWithEntries.forEach { (id, title) ->
                                    YomuMenuItem(
                                        text = title,
                                        icon = Icons.Default.Book,
                                        selected = bookFilter == id,
                                        onClick = { bookMenu = false; viewModel.bookFilter.value = id },
                                    )
                                }
                            }
                        }
                        Box {
                            GlassIconButton(onClick = { moreMenu = true }) {
                                MoreActionIcon(expanded = moreMenu, contentDescription = stringResource(app.yomu.core.ui.R.string.more))
                            }
                            YomuDropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                                if (!incognito) {
                                    YomuMenuItem(
                                        text = stringResource(R.string.gloss_export_json), icon = Icons.Default.FileDownload,
                                        onClick = {
                                            moreMenu = false
                                            exporters[GlossaryExportFormat.JSON]?.launch("glossary.json")
                                        },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.gloss_export_csv), icon = Icons.Default.FileDownload,
                                        onClick = {
                                            moreMenu = false
                                            exporters[GlossaryExportFormat.CSV]?.launch("glossary.csv")
                                        },
                                    )
                                    YomuMenuItem(
                                        text = stringResource(R.string.gloss_export_tsv), icon = Icons.Default.FileDownload,
                                        onClick = {
                                            moreMenu = false
                                            exporters[GlossaryExportFormat.TSV]?.launch("glossary.tsv")
                                        },
                                    )
                                    HorizontalDivider()
                                }
                                YomuMenuItem(
                                    text = stringResource(R.string.gloss_import_merge), icon = Icons.Default.FileUpload,
                                    onClick = {
                                        moreMenu = false
                                        importReplace = false
                                        importer.launch(arrayOf("*/*"))
                                    },
                                )
                                YomuMenuItem(
                                    text = stringResource(R.string.gloss_import_replace), icon = Icons.Default.FileUpload,
                                    onClick = {
                                        moreMenu = false
                                        importReplace = true
                                        importer.launch(arrayOf("*/*"))
                                    },
                                )
                            }
                        }
                    }
                    val kindChips = listOf(ChipItem(stringResource(R.string.gloss_kind_all), kindFilter == null, onClick = {
                        viewModel.kindFilter.value = null
                    })) + GlossaryKind.entries.map { k ->
                        ChipItem(stringResource(kindLabel(k)), kindFilter == k, onClick = {
                            viewModel.kindFilter.value = if (kindFilter == k) null else k
                        })
                    }
                    FilterChipsRow(kindChips, modifier = Modifier.padding(bottom = Dimens.xs))
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = if (headerVisible) 0.dp else topInset, bottom = navBarBottomPadding(88.dp)),
            ) {
            if (bookFilter != null) {
                item {
                    YomuListItem(
                        headlineContent = { Text(stringResource(R.string.gloss_retain_honorifics)) },
                        supportingContent = { Text(stringResource(R.string.gloss_retain_honorifics_summary)) },
                        trailingContent = {
                            YomuSwitch(checked = retainHonorifics, onCheckedChange = viewModel::setRetainHonorifics)
                        },
                                                modifier = Modifier.clickable { viewModel.setRetainHonorifics(!retainHonorifics) },
                    )
                }
            }
            item {
                IndexPanel(
                    viewModel = viewModel,
                    plan = plan,
                    enabled = enabled,
                    estimateSections = estimate.sections,
                    estimateBooks = estimate.books,
                    searchQuery = searchQuery,
                    hits = hits,
                    onOpenBook = onOpenBook,
                )
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.gloss_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    YomuTextButton(onClick = { adding = true }) { Text(stringResource(R.string.gloss_add)) }
                }
            }
            if (entries.isEmpty()) {
                item {
                    EmptyState(
                        title = stringResource(R.string.gloss_empty_title),
                        message = stringResource(R.string.gloss_empty_text),
                        icon = Icons.Default.Book,
                    )
                }
            }
            items(entries, key = { it.id }) { entry ->
                YomuListItem(
                    headlineContent = { Text(entry.term, maxLines = 1) },
                    supportingContent = {
                        Column {
                            entry.translation?.takeIf(String::isNotBlank)?.let { translated ->
                                Text("→ $translated", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            if (entry.aliases.isNotEmpty()) {
                                Text(entry.aliases.joinToString(", "), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            entry.note?.let { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                            Text(stringResource(kindLabel(entry.kind)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    trailingContent = {
                        Row {
                            if (entry.bookId != null && entry.locator != null) {
                                GlassIconButton(onClick = { onOpenBook(entry.bookId!!, entry.locator, "g:${entry.id}:${entry.updatedAt}") }) {
                                    Icon(Icons.Default.Book, stringResource(R.string.gloss_open_book))
                                }
                            }
                            GlassIconButton(onClick = { deleting = entry }) { Icon(ActionIcons.Delete, stringResource(app.yomu.core.ui.R.string.delete)) }
                        }
                    },
                                        modifier = Modifier.clickable { editing = entry },
                )
            }
        }
        }
        YomuSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = navBarBottomPadding(Dimens.m)))
    }

    if (adding || editing != null) {
        GlossaryEditDialog(
            initial = editing,
            books = books,
            defaultBookId = bookFilter,
            onSave = { entry ->
                viewModel.save(entry)
                editing = null
                adding = false
            },
            onDismiss = { editing = null; adding = false },
        )
    }
    val importPreview by viewModel.importPreview.collectAsStateWithLifecycle()
    importPreview?.let { preview ->
        val target = preview.target?.let { id -> books.firstOrNull { it.first == id }?.second ?: "#$id" }
            ?: stringResource(R.string.gloss_all_books)
        val action = if (preview.replace) R.string.gloss_import_replace else R.string.gloss_import_merge
        YomuDialog(
            onDismissRequest = viewModel::dismissImport,
            title = { Text(stringResource(action)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(stringResource(R.string.gloss_import_target, target, preview.removed, preview.rejected))
                    Text(stringResource(R.string.gloss_import_result, preview.added, preview.merged, preview.skipped))
                    if (preview.singleColumn) Text(stringResource(R.string.gloss_import_column))
                    if (preview.conflicts > 0) Text(stringResource(R.string.gloss_import_conflict, preview.conflicts))
                }
            },
            confirmButton = {
                GlassButton(destructive = preview.replace, onClick = { viewModel.confirmImport(preview) }) {
                    Text(stringResource(if (preview.conflicts > 0) R.string.gloss_import_reassign else action))
                }
            },
            dismissButton = {
                YomuSecondaryButton(onClick = viewModel::dismissImport) { Text(stringResource(app.yomu.core.ui.R.string.cancel)) }
            },
        )
    }
    deleting?.let { entry ->
        YomuDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.gloss_delete_title)) },
            text = { Text(stringResource(R.string.gloss_delete_text, entry.term)) },
            confirmButton = {
                GlassButton(destructive = true, onClick = { viewModel.delete(entry.id); deleting = null }) {
                    Text(stringResource(app.yomu.core.ui.R.string.delete))
                }
            },
            dismissButton = { YomuSecondaryButton(onClick = { deleting = null }) { Text(stringResource(app.yomu.core.ui.R.string.cancel)) } },
        )
    }
}

@Composable
private fun IndexPanel(
    viewModel: GlossaryViewModel,
    plan: IndexPlan,
    enabled: Boolean,
    estimateSections: Int,
    estimateBooks: Int,
    searchQuery: String,
    hits: List<app.yomu.domain.index.IndexedHit>,
    onOpenBook: (Long, Locator?, String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    YomuCard(Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s)) {
        Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.gloss_index_title), style = MaterialTheme.typography.titleSmall)
                    Text(indexStateLabel(plan), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(
                    if (expanded) Icons.Default.Remove else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ExpandVisibility(visible = expanded || plan.running) {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    if (!enabled) {
                        Text(stringResource(R.string.gloss_index_disabled), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ExpandVisibility(visible = plan.running && plan.fraction != null) {
                        YomuProgressBar(progress = plan.fraction ?: 0f, modifier = Modifier.fillMaxWidth())
                    }
                    if (estimateSections > 0) {
                        val booksStr = androidx.compose.ui.res.pluralStringResource(R.plurals.gloss_index_books, estimateBooks, estimateBooks)
                        val piecesStr = androidx.compose.ui.res.pluralStringResource(R.plurals.gloss_index_pieces, estimateSections, estimateSections)
                        Text(
                            stringResource(R.string.gloss_index_estimate, booksStr, piecesStr),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (enabled) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                            if (!plan.running) {
                                app.yomu.core.ui.components.YomuAssistChip(
                                    onClick = { viewModel.estimate() },
                                    label = { Text(stringResource(R.string.gloss_index_estimate_btn)) },
                                )
                                app.yomu.core.ui.components.YomuAssistChip(
                                    onClick = { viewModel.rebuild() },
                                    label = { Text(stringResource(R.string.gloss_index_rebuild)) },
                                )
                            } else {
                                app.yomu.core.ui.components.YomuAssistChip(
                                    onClick = { viewModel.cancel() },
                                    label = { Text(stringResource(R.string.gloss_index_cancel)) },
                                )
                            }
                        }
                    } else if (plan.running) {
                        app.yomu.core.ui.components.YomuAssistChip(
                            onClick = { viewModel.cancel() },
                            label = { Text(stringResource(R.string.gloss_index_cancel)) },
                        )
                    }
                    ExpandVisibility(visible = enabled) {
                        Column {
                            SearchField(
                                query = searchQuery,
                                onQueryChange = { viewModel.searchQuery.value = it },
                                placeholder = stringResource(R.string.gloss_index_search),
                                onSearch = { viewModel.searchIndexed() },
                                modifier = Modifier.fillMaxWidth().padding(top = Dimens.s),
                            )
                            // Never call a heading search "fulltext": say what is actually searchable.
                            if (IndexPlans.searchKind(enabled, plan) == TextSearchKind.HEADING) {
                                Text(stringResource(R.string.gloss_index_heading_only), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else if (hits.isNotEmpty()) {
                                Text(stringResource(R.string.gloss_index_results), style = MaterialTheme.typography.titleSmall)
                                hits.take(20).forEach { hit ->
                                    YomuListItem(
                                        headlineContent = { Text(hit.text, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                        supportingContent = {
                                            Text(
                                                if (hit.key.startsWith("O:") || hit.key.startsWith("T:")) {
                                                    stringResource(R.string.gloss_index_open_saved)
                                                } else {
                                                    stringResource(R.string.gloss_index_source, hit.source)
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        },
                                        modifier = Modifier.clickable { onOpenBook(hit.bookId, null, "i:${hit.key}") },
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

@Composable
private fun indexStateLabel(plan: IndexPlan): String = when (plan.state) {
    IndexState.IDLE -> stringResource(R.string.gloss_index_state_idle)
    IndexState.ESTIMATING -> stringResource(R.string.gloss_index_state_estimating)
    IndexState.RUNNING -> stringResource(R.string.gloss_index_state_running, plan.progress.done, plan.progress.total)
    IndexState.CANCELLED -> stringResource(R.string.gloss_index_state_cancelled)
    IndexState.DONE -> stringResource(R.string.gloss_index_state_done, plan.estimate.sections)
    IndexState.FAILED -> stringResource(R.string.gloss_index_state_failed, plan.error.orEmpty())
}

private fun kindLabel(kind: GlossaryKind) = when (kind) {
    GlossaryKind.CHARACTER -> R.string.gloss_kind_character
    GlossaryKind.TERM -> R.string.gloss_kind_term
    GlossaryKind.PLACE -> R.string.gloss_kind_place
    GlossaryKind.HONORIFIC -> R.string.gloss_kind_honorific
}

@Composable
private fun GlossaryEditDialog(
    initial: GlossaryEntry?,
    books: List<Pair<Long, String>>,
    defaultBookId: Long?,
    onSave: (GlossaryEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    var term by rememberSaveable { mutableStateOf(initial?.term.orEmpty()) }
    var aliases by rememberSaveable { mutableStateOf(initial?.aliases?.joinToString(", ").orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(initial?.kind ?: GlossaryKind.TERM) }
    var note by rememberSaveable { mutableStateOf(initial?.note.orEmpty()) }
    var translation by rememberSaveable { mutableStateOf(initial?.translation.orEmpty()) }
    // When adding from a book-filtered list, scope the new entry to that book by default. Editing an existing
    // unscoped entry still keeps it unscoped because its explicit value wins over the filter.
    var bookId by rememberSaveable(initial?.id, defaultBookId) { mutableStateOf(initial?.bookId ?: defaultBookId) }
    var bookMenu by remember { mutableStateOf(false) }
    val bookTitle = books.firstOrNull { it.first == bookId }?.second
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.gloss_add else R.string.gloss_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                GlassTextField(term, { term = it }, label = { Text(stringResource(R.string.gloss_term)) }, modifier = Modifier.fillMaxWidth())
                GlassTextField(aliases, { aliases = it }, label = { Text(stringResource(R.string.gloss_aliases)) }, modifier = Modifier.fillMaxWidth())
                GlassTextField(
                    translation, { translation = it }, label = { Text(stringResource(R.string.gloss_translation)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.gloss_kind), style = MaterialTheme.typography.labelMedium)
                FilterChipsRow(
                    GlossaryKind.entries.map { k -> ChipItem(stringResource(kindLabel(k)), kind == k, { kind = k }) },
                    contentPadding = PaddingValues(0.dp),
                )
                Box {
                    GlassTextField(
                        value = bookTitle ?: stringResource(R.string.gloss_no_book),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.gloss_book)) },
                        trailingIcon = { GlassIconButton(onClick = { bookMenu = true }) {
                            Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.gloss_book))
                        } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    YomuDropdownMenu(expanded = bookMenu, onDismissRequest = { bookMenu = false }) {
                        YomuMenuItem(
                            text = stringResource(R.string.gloss_no_book), icon = Icons.Default.Remove, selected = bookId == null,
                            onClick = { bookMenu = false; bookId = null },
                        )
                        books.forEach { (id, title) ->
                            YomuMenuItem(text = title, icon = Icons.Default.Book, selected = bookId == id, onClick = { bookMenu = false; bookId = id })
                        }
                    }
                }
                GlassTextField(
                    note,
                    { note = it },
                    singleLine = false,
                    minLines = 4,
                    maxLines = 8,
                    label = { Text(stringResource(R.string.gloss_note)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            GlassButton(modifier = Modifier.fillMaxWidth(), accent = true, enabled = term.isNotBlank(), onClick = {
                val now = System.currentTimeMillis()
                onSave(
                    GlossaryIndex.sanitizeEditorEntry(
                        (initial ?: GlossaryEntry(term = "")).copy(
                            term = term,
                            aliases = aliases.split(','),
                            kind = kind,
                            note = note,
                            translation = translation,
                            bookId = bookId,
                            createdAt = if (initial == null) now else initial.createdAt,
                            updatedAt = now,
                        ),
                    ),
                )
            }) { Text(stringResource(app.yomu.core.ui.R.string.save)) }
        },
        dismissButton = { GlassButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(stringResource(app.yomu.core.ui.R.string.cancel)) } },
        equalActions = true,
    )
}
