package app.yomu.feature.dictionary

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import java.io.File
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontStyle
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import app.yomu.core.common.UiState
import app.yomu.core.ui.R as UiR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ChipItem
import app.yomu.core.ui.components.CopyActionButton
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.ExpressiveMenu
import app.yomu.core.ui.components.ExpressiveMenuItem
import app.yomu.core.ui.components.FilterChipsRow
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.SwipeAction
import app.yomu.core.ui.components.SwipeActionsBox
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.copyToClipboard
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.rememberCollapsibleSearchHeader
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.export.WordFormat
import app.yomu.domain.model.Locator
import app.yomu.domain.model.Word
import kotlinx.coroutines.launch

fun LevelFilter.label(): Int = when (this) {
    LevelFilter.ALL -> R.string.words_level_all
    LevelFilter.NEW -> R.string.words_level_new
    LevelFilter.LEARNING -> R.string.words_level_learning
    LevelFilter.KNOWN -> R.string.words_level_known
}

fun WordSort.label(): Int = when (this) {
    WordSort.DATE -> R.string.words_sort_date
    WordSort.ALPHA -> R.string.words_sort_alpha
    WordSort.LEVEL -> R.string.words_sort_level
    WordSort.DUE -> R.string.words_sort_due
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WordsContent(
    viewModel: WordsViewModel,
    onOpenBook: (Long, Locator?, String) -> Unit,
    onStartReview: () -> Unit = {},
    topInset: Dp = 0.dp,
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val level by viewModel.level.collectAsStateWithLifecycle()
    val tag by viewModel.tag.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val bookFilter by viewModel.bookFilter.collectAsStateWithLifecycle()
    val booksWithWords by viewModel.booksWithWords.collectAsStateWithLifecycle()
    val dueCount by viewModel.dueCount.collectAsStateWithLifecycle()
    val levelCounts by viewModel.levelCounts.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val filtered = query.isNotBlank() || tag != null || level != LevelFilter.ALL || bookFilter != null
    val clearFilters = {
        viewModel.query.value = ""
        viewModel.tag.value = null
        viewModel.level.value = LevelFilter.ALL
        viewModel.bookFilter.value = null
    }
    BackHandler(enabled = selection.isNotEmpty(), onBack = viewModel::clearSelection)
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val incognito = LocalIncognito.current
    var menu by remember { mutableStateOf(false) }
    var selectionMenu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var bookMenu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Word?>(null) }
    var tagDialog by rememberSaveable { mutableStateOf(false) }
    var exportDialog by rememberSaveable { mutableStateOf(false) }
    val exporters = WordFormat.entries.associateWith { f ->
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(f.mime)) { it?.let { u -> viewModel.export(f, u) } }
    }
    val importCsv =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(viewModel::importCsv) }
    val deletedMsg = stringResource(R.string.words_deleted)
    val undo = stringResource(UiR.string.undo)
    val exported = stringResource(R.string.words_exported)
    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { e ->
            when (e) {
                is WordsEvent.Deleted -> scope.launch {
                    if (snackbar.showSnackbar(deletedMsg, undo, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) viewModel.restore(e.words)
                }
                is WordsEvent.Imported -> scope.launch { snackbar.showSnackbar(resources.getString(R.string.words_imported, e.count)) }
                WordsEvent.Exported -> scope.launch { snackbar.showSnackbar(exported) }
                is WordsEvent.Failed -> scope.launch { snackbar.showSnackbar(errorMessage(context, e.error)) }
            }
        }
    }
    val searchHeader = rememberCollapsibleSearchHeader("words-search")
    val headerVisible = selection.isNotEmpty() || filtered || !searchHeader.compact
    LaunchedEffect(selection.isNotEmpty(), filtered) {
        if (selection.isNotEmpty() || filtered) searchHeader.expand()
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().nestedScroll(searchHeader)) {
            val reduceMotion = LocalReduceMotion.current
            ExpandVisibility(visible = headerVisible) {
            AnimatedContent(
                targetState = selection.isNotEmpty(),
                transitionSpec = {
                    if (reduceMotion) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        (fadeIn(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase)) +
                            slideInVertically(tween(YomuMotion.EXPAND_MS, easing = GlassEase)) { if (targetState) -it / 4 else it / 4 }) togetherWith
                            (fadeOut(tween(YomuMotion.CONTENT_EXIT_MS, easing = GlassEase)) +
                                slideOutVertically(tween(YomuMotion.COLLAPSE_MS, easing = GlassEase)) { if (targetState) it / 4 else -it / 4 })
                    }
                },
                label = "words-selection-bar",
            ) { selecting ->
            if (selecting) {
                Row(
                    Modifier.fillMaxWidth().padding(start = Dimens.s, end = Dimens.s, top = topInset),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(onClick = viewModel::clearSelection) { Icon(ActionIcons.Close, stringResource(UiR.string.cancel)) }
                    Text(
                        stringResource(R.string.words_selected, selection.size),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    GlassIconButton(onClick = viewModel::selectAll) { Icon(Icons.Default.SelectAll, stringResource(UiR.string.select_all)) }
                    GlassIconButton(onClick = { viewModel.delete(selection) }) { Icon(ActionIcons.Delete, stringResource(UiR.string.delete)) }
                    Box {
                        GlassIconButton(onClick = { selectionMenu = true }) { MoreActionIcon(expanded = selectionMenu, contentDescription = stringResource(UiR.string.more)) }
                        ExpressiveMenu(
                            expanded = selectionMenu,
                            onDismissRequest = { selectionMenu = false },
                            items = buildList {
                                add(
                                    ExpressiveMenuItem(
                                        label = stringResource(R.string.words_add_tag),
                                        icon = Icons.AutoMirrored.Filled.Label,
                                    ) { tagDialog = true },
                                )
                                if (!incognito) {
                                    add(
                                        ExpressiveMenuItem(
                                            label = stringResource(R.string.words_export),
                                            icon = Icons.Default.FileDownload,
                                        ) { exportDialog = true },
                                    )
                                }
                            },
                        )
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = topInset, end = Dimens.xs)) {
                    SearchField(
                        query,
                        { viewModel.query.value = it },
                        stringResource(R.string.words_search),
                        Modifier.weight(1f).padding(start = Dimens.l, top = Dimens.s, bottom = Dimens.s),
                    )
                    Box {
                        GlassIconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.words_sort)) }
                        YomuDropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            WordSort.entries.forEach { s ->
                                YomuMenuItem(
                                    text = stringResource(s.label()),
                                    selected = s == sort,
                                    icon = when (s) {
                                        WordSort.DATE -> Icons.Default.Event
                                        WordSort.ALPHA -> Icons.Default.SortByAlpha
                                        WordSort.LEVEL -> Icons.Default.School
                                        WordSort.DUE -> Icons.Default.Schedule
                                    },
                                    onClick = { sortMenu = false; viewModel.sort.value = s },
                                )
                            }
                        }
                    }
                    if (booksWithWords.isNotEmpty()) {
                        Box {
                            GlassIconButton(onClick = { bookMenu = true }) {
                                Icon(Icons.Default.Book, stringResource(R.string.words_filter_book))
                            }
                            YomuDropdownMenu(expanded = bookMenu, onDismissRequest = { bookMenu = false }) {
                                YomuMenuItem(
                                    text = stringResource(R.string.words_all_books),
                                    icon = Icons.AutoMirrored.Filled.LibraryBooks, selected = bookFilter == null,
                                    onClick = { bookMenu = false; viewModel.bookFilter.value = null },
                                )
                                booksWithWords.forEach { (id, title) ->
                                    YomuMenuItem(
                                        text = title,
                                        icon = Icons.Default.Book, selected = bookFilter == id,
                                        onClick = { bookMenu = false; viewModel.bookFilter.value = id },
                                    )
                                }
                            }
                        }
                    }
                    Box {
                        GlassIconButton(onClick = { menu = true }) { MoreActionIcon(expanded = menu, contentDescription = stringResource(UiR.string.more)) }
                        YomuDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (!incognito) {
                                YomuMenuItem(
                                    text = stringResource(R.string.words_send_ankidroid),
                                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                                    onClick = { menu = false; viewModel.sendToAnkiDroid() },
                                )
                                YomuMenuItem(
                                    text = stringResource(R.string.words_export_apkg),
                                    icon = Icons.Default.FileDownload,
                                    onClick = { menu = false; exporters.getValue(WordFormat.ANKI_APKG).launch("yomu-words.apkg") },
                                )
                                YomuMenuItem(
                                    text = stringResource(R.string.words_export_anki),
                                    icon = Icons.Default.FileDownload,
                                    onClick = { menu = false; exporters.getValue(WordFormat.ANKI_TSV).launch("yomu-words-anki.tsv") },
                                )
                                HorizontalDivider(
                                    Modifier.padding(vertical = Dimens.xs),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                )
                            }
                            YomuMenuItem(
                                text = stringResource(R.string.words_add),
                                icon = ActionIcons.Add,
                                onClick = { menu = false; editing = Word(term = "") },
                            )
                            if (!incognito) {
                                YomuMenuItem(
                                    text = stringResource(R.string.words_export),
                                    icon = Icons.Default.FileDownload,
                                    onClick = { menu = false; exportDialog = true },
                                )
                            }
                            YomuMenuItem(
                                text = stringResource(R.string.words_import_csv),
                                icon = Icons.Default.FileUpload,
                                onClick = { menu = false; importCsv.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) },
                            )
                        }
                    }
                }
                val chips = buildList {
                    booksWithWords.firstOrNull { it.first == bookFilter }?.let { (_, title) ->
                        add(ChipItem(title, selected = true, onClick = { viewModel.bookFilter.value = null }, icon = ActionIcons.Close))
                    }
                    LevelFilter.entries.forEach { l -> add(ChipItem(stringResource(l.label()), level == l, { viewModel.level.value = l })) }
                    tags.forEach { t -> add(ChipItem("#$t", tag == t, { viewModel.tag.value = if (tag == t) null else t })) }
                }
                FilterChipsRow(chips)
                }
            }
            }
            }
            when (val s = items) {
                UiState.Loading -> SkeletonList()
                UiState.Empty -> EmptyState(
                    title = stringResource(if (filtered) R.string.words_no_results else R.string.words_empty_title),
                    message = if (filtered) null else stringResource(R.string.words_empty_text),
                    icon = Icons.Outlined.Spellcheck,
                    actionLabel = stringResource(if (filtered) UiR.string.clear else R.string.words_add),
                    onAction = if (filtered) clearFilters else ({ editing = Word(term = "") }),
                )
                is UiState.Error -> ErrorState(s.error, onRetry = viewModel::retry)
                is UiState.Data -> LazyColumn(
                    contentPadding = PaddingValues(top = if (headerVisible) Dimens.xs else topInset, bottom = navBarBottomPadding(88.dp)),
                    verticalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    if (selection.isEmpty() && !filtered) {
                        item(key = "review-summary-card") {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
                            ) {
                                Column(
                                    Modifier.padding(Dimens.l),
                                    verticalArrangement = Arrangement.spacedBy(Dimens.s),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                                        Icon(Icons.Default.School, null, tint = MaterialTheme.colorScheme.primary)
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                pluralStringResource(R.plurals.review_due, dueCount, dueCount),
                                                style = MaterialTheme.typography.titleSmall,
                                            )
                                            Text(
                                                stringResource(
                                                    R.string.words_stats_summary,
                                                    levelCounts.first,
                                                    levelCounts.second,
                                                    levelCounts.third,
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                                    ) {
                                        YomuAssistChip(
                                            onClick = onStartReview,
                                            leadingIcon = { Icon(Icons.Default.School, null, Modifier.size(18.dp)) },
                                            label = { Text(stringResource(R.string.review_title)) },
                                        )
                                        if (!incognito) {
                                            YomuAssistChip(
                                                onClick = viewModel::sendToAnkiDroid,
                                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)) },
                                                label = { Text(stringResource(R.string.words_anki_quick)) },
                                            )
                                        }
                                        YomuAssistChip(
                                            onClick = { editing = Word(term = "") },
                                            leadingIcon = { Icon(ActionIcons.Add, null, Modifier.size(18.dp)) },
                                            label = { Text(stringResource(R.string.words_add)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    items(s.value, key = { it.id }) { w ->
                        val selected = w.id in selection
                        SwipeActionsBox(
                            modifier = motionItem().padding(horizontal = Dimens.l),
                            end = SwipeAction.destructive(stringResource(UiR.string.delete)) { viewModel.delete(setOf(w.id)) },
                            enabled = selection.isEmpty(),
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                YomuListItem(
                                    shape = androidx.compose.ui.graphics.RectangleShape,
                                    containerColor = Color.Transparent,
                                    leadingContent = w.imagePath?.let { path ->
                                        {
                                            AsyncImage(
                                                model = File(path),
                                                contentDescription = w.term,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(10.dp)),
                                            )
                                        }
                                    },
                                    headlineContent = {
                                        Text(w.term, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    },
                                    supportingContent = {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            (w.translation ?: w.definition)?.let {
                                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                            w.context?.let {
                                                Text(
                                                    it,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    },
                                    trailingContent = { LevelIndicator(w.level) },
                                    modifier = Modifier.combinedClickable(
                                        onClick = { if (selection.isNotEmpty()) viewModel.toggleSelect(w.id) else editing = w },
                                        onLongClick = { viewModel.toggleSelect(w.id) },
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
        YomuSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = navBarBottomPadding()))
    }
    editing?.let { w ->
        WordEditDialog(
            word = w,
            onPickImage = viewModel::saveWordImage,
            onSave = { viewModel.update(it); editing = null },
            onReset = { viewModel.resetProgress(w); editing = null },
            onOpenBook = if (w.bookId != null) ({ editing = null; onOpenBook(w.bookId!!, w.locator, "w:${w.id}:${w.createdAt}") }) else null,
            onDelete = { viewModel.delete(setOf(w.id)); editing = null },
            onDismiss = { editing = null },
        )
    }
    if (exportDialog) {
        WordExportDialog(
            onPick = { f ->
                exportDialog = false
                val name = when (f) {
                    WordFormat.ANKI_TSV -> "yomu-words-anki"
                    WordFormat.QUIZLET -> "yomu-words-quizlet"
                    else -> "yomu-words"
                }
                exporters.getValue(f).launch("$name.${f.extension}")
            },
            onDismiss = { exportDialog = false },
        )
    }
    if (tagDialog) {
        TextInputDialog(
            title = stringResource(R.string.words_add_tag),
            onConfirm = { viewModel.addTag(selection, it); tagDialog = false },
            onDismiss = { tagDialog = false },
        )
    }
}

/** Five-step knowledge meter with color-coded stage badge and matching-width progress bar. */
@Composable
fun LevelIndicator(level: Int) {
    val colors = MaterialTheme.colorScheme
    val (bg, fg) = when {
        level >= 4 -> colors.secondaryContainer to colors.onSecondaryContainer
        level >= 1 -> colors.tertiaryContainer to colors.onTertiaryContainer
        else -> colors.primaryContainer.copy(alpha = 0.7f) to colors.onPrimaryContainer
    }
    val label = stringResource(R.string.words_level_value, level)
    Column(
        modifier = Modifier.width(IntrinsicSize.Max),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Surface(shape = RoundedCornerShape(50), color = bg, modifier = Modifier.fillMaxWidth()) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
        YomuProgressBar(progress = level / 5f, modifier = Modifier.fillMaxWidth().height(5.dp))
    }
}

@Composable
private fun WordEditDialog(
    word: Word,
    onPickImage: suspend (android.net.Uri) -> String?,
    onSave: (Word) -> Unit,
    onReset: () -> Unit,
    onOpenBook: (() -> Unit)?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val incognito = LocalIncognito.current
    val scope = rememberCoroutineScope()
    var term by rememberSaveable { mutableStateOf(word.term) }
    var translation by rememberSaveable { mutableStateOf(word.translation.orEmpty()) }
    var definition by rememberSaveable { mutableStateOf(word.definition.orEmpty()) }
    var contextText by rememberSaveable { mutableStateOf(word.context.orEmpty()) }
    var tags by rememberSaveable { mutableStateOf(word.tags.joinToString(", ")) }
    var imagePath by rememberSaveable { mutableStateOf(word.imagePath) }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch { onPickImage(uri)?.let { imagePath = it } }
        }
    }
    val isNew = word.id == 0L
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.words_add else R.string.words_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                imagePath?.let { path ->
                    WordImagePreview(path = path, contentDescription = term, maxHeight = 200.dp)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    YomuAssistChip(
                        onClick = { imagePicker.launch("image/*") },
                        leadingIcon = { Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.size(18.dp)) },
                        label = { Text(stringResource(if (imagePath == null) R.string.words_add_image else R.string.words_change_image)) },
                    )
                    if (imagePath != null) {
                        YomuTextButton(onClick = { imagePath = null }) {
                            Text(stringResource(R.string.words_remove_image), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                GlassTextField(term, { term = it }, label = { Text(stringResource(R.string.words_term)) }, modifier = Modifier.fillMaxWidth())
                GlassTextField(translation, { translation = it }, singleLine = false, label = { Text(stringResource(R.string.words_translation)) }, modifier = Modifier.fillMaxWidth())
                GlassTextField(definition, { definition = it }, singleLine = false, label = { Text(stringResource(R.string.words_definition)) }, modifier = Modifier.fillMaxWidth())
                GlassTextField(contextText, { contextText = it }, singleLine = false, label = { Text(stringResource(R.string.words_context)) }, modifier = Modifier.fillMaxWidth())
                GlassTextField(tags, { tags = it }, label = { Text(stringResource(R.string.words_tags)) }, modifier = Modifier.fillMaxWidth())
                word.bookTitle?.let { Text(stringResource(R.string.words_from_book, it), style = MaterialTheme.typography.bodySmall) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    val copySummary = listOfNotNull(
                        term.trim().takeIf { it.isNotEmpty() },
                        translation.trim().takeIf { it.isNotEmpty() } ?: definition.trim().takeIf { it.isNotEmpty() },
                    ).joinToString(" — ")
                    if (copySummary.isNotEmpty()) {
                        CopyActionButton(
                            text = copySummary,
                            label = term,
                            sensitive = incognito,
                        )
                    }
                    if (onOpenBook != null) YomuTextButton(onClick = onOpenBook) { Text(stringResource(R.string.words_open_book)) }
                    if (!isNew) {
                        YomuTextButton(onClick = onReset) { Text(stringResource(R.string.words_reset)) }
                        YomuTextButton(onClick = onDelete) { Text(stringResource(UiR.string.delete), color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        },
        confirmButton = {
            GlassButton(accent = true, enabled = term.isNotBlank(), onClick = {
                onSave(
                    word.copy(
                        term = term.trim(),
                        translation = translation.trim().ifBlank { null },
                        definition = definition.trim().ifBlank { null },
                        context = contextText.trim().ifBlank { null },
                        tags = tags.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        imagePath = imagePath,
                    ),
                )
            }) { Text(stringResource(UiR.string.save)) }
        },
        dismissButton = { YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(UiR.string.cancel)) } },
    )
}

/** Full-frame word image preview (no cropping) with tap-to-view fullscreen dialog. */
@Composable
internal fun WordImagePreview(
    path: String,
    contentDescription: String,
    maxHeight: Dp = 220.dp,
    modifier: Modifier = Modifier,
) {
    var fullscreen by remember(path) { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .clip(shape)
            .clickable { fullscreen = true },
    ) {
        AsyncImage(
            model = File(path),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight),
        )
    }
    if (fullscreen) {
        Dialog(
            onDismissRequest = { fullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { fullscreen = false }
                    .padding(Dimens.l),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = File(path),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                GlassIconButton(
                    onClick = { fullscreen = false },
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = Dimens.xl),
                ) {
                    Icon(ActionIcons.Close, stringResource(UiR.string.close))
                }
            }
        }
    }
}

/** Formats of the word export, the Anki deck first. */
@Composable
private fun WordExportDialog(onPick: (WordFormat) -> Unit, onDismiss: () -> Unit) {
    val order =
        listOf(WordFormat.ANKI_APKG, WordFormat.ANKI_TSV, WordFormat.CSV, WordFormat.QUIZLET, WordFormat.JSON, WordFormat.MARKDOWN)
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.words_export_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                order.forEach { f ->
                    val (title, summary) = when (f) {
                        WordFormat.ANKI_APKG -> R.string.words_export_apkg to R.string.words_export_apkg_sum
                        WordFormat.ANKI_TSV -> R.string.words_export_anki to R.string.words_export_anki_sum
                        WordFormat.CSV -> R.string.words_export_csv to R.string.words_export_csv_sum
                        WordFormat.QUIZLET -> R.string.words_export_quizlet to R.string.words_export_quizlet_sum
                        WordFormat.JSON -> R.string.words_export_json to R.string.words_export_json_sum
                        WordFormat.MARKDOWN -> R.string.words_export_md to R.string.words_export_md_sum
                    }
                    YomuListItem(
                        headlineContent = { Text(stringResource(title)) },
                        supportingContent = { Text(stringResource(summary)) },
                                                modifier = Modifier.clickable { onPick(f) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(UiR.string.cancel)) } },
    )
}
