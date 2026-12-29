package app.yomu.feature.dictionary

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.UiState
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.CopyIconButton
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ErrorState
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.BookmarkAnimatedIcon
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuOptions
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.copyToClipboard
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.feature.translator.Speaker
import app.yomu.feature.translator.TranslationSheet
import app.yomu.feature.translator.TranslationViewModel
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** Top-level "Dictionary" destination: lookup with history, and the saved words list. */
@Composable
fun DictionaryScreen(
    viewModel: DictionaryViewModel,
    wordsViewModel: WordsViewModel,
    onOpenDictionaries: () -> Unit,
    onStartReview: () -> Unit,
    onOpenBook: (Long, app.yomu.domain.model.Locator?, String) -> Unit,
    initialQuery: String? = null,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var quickTranslate by rememberSaveable { mutableStateOf<String?>(null) }
    val glossaryViewModel: GlossaryViewModel = koinViewModel()
    androidx.compose.runtime.LaunchedEffect(initialQuery) { if (!initialQuery.isNullOrBlank()) { tab = 0; viewModel.search(initialQuery) } }
    val topBarBackdrop = rememberHazeState()
    Scaffold(
        contentWindowInsets = topLevelContentInsets(),
        topBar = {
            GlassTopBarBackground(topBarBackdrop) { Column {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = { TopBarTitle(stringResource(R.string.dict_title)) },
                    actions = {
                        GlassIconButton(onClick = { quickTranslate = viewModel.query.value.trim() }) {
                            Icon(Icons.Default.Translate, stringResource(R.string.dict_quick_translate))
                        }
                        GlassIconButton(onClick = onOpenDictionaries) { Icon(Icons.AutoMirrored.Filled.LibraryBooks, stringResource(R.string.dicts_title)) }
                    },
                )
                YomuOptions(
                    labels = listOf(
                        stringResource(R.string.dict_tab_lookup),
                        stringResource(R.string.dict_tab_words),
                        stringResource(R.string.dict_tab_glossary),
                    ),
                    selectedIndex = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.padding(start = Dimens.l, end = Dimens.l, bottom = Dimens.xs),
                )
            } }
        },
    ) { padding ->
        TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(topBarBackdrop), drawBehindTopBar = true) {
            val topInset = padding.calculateTopPadding()
            app.yomu.core.ui.components.TabCrossfade(tab) { pane ->
                when (pane) {
                    0 -> LookupTab(viewModel, onStartReview, onOpenDictionaries, topInset = topInset)
                    1 -> WordsContent(wordsViewModel, onOpenBook, onStartReview = onStartReview, topInset = topInset)
                    else -> GlossaryContent(glossaryViewModel, onOpenBook, topInset = topInset)
                }
            }
        }
    }
    quickTranslate?.let { initial ->
        val trVm: TranslationViewModel = koinViewModel()
        TranslationSheet(
            viewModel = trVm,
            text = initial,
            onDismiss = { quickTranslate = null },
            onSaveWord = { term, tr, lang -> viewModel.saveTranslatedWord(term, tr, lang) },
        )
    }
}

@Composable
private fun LookupTab(
    viewModel: DictionaryViewModel,
    onStartReview: () -> Unit,
    onOpenDictionaries: () -> Unit,
    topInset: Dp = 0.dp,
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val due by viewModel.dueCount.collectAsStateWithLifecycle()
    val wordCount by viewModel.wordCount.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val incognito = LocalIncognito.current
    val keyboard = LocalSoftwareKeyboardController.current
    val submit: (String) -> Unit = { text ->
        keyboard?.hide()
        viewModel.search(text)
    }
    val dicts by viewModel.dictionaries.collectAsStateWithLifecycle()
    val saved by viewModel.savedId.collectAsStateWithLifecycle()
    val speaker: Speaker = koinInject()
    var translate by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        // The same filled pill as the other search fields (settings, catalog).
        SearchField(
            query = query,
            onQueryChange = viewModel::setQuery,
            placeholder = stringResource(R.string.dict_search_hint),
            onSearch = submit,
            modifier = Modifier.padding(start = Dimens.l, end = Dimens.l, top = topInset + Dimens.s, bottom = Dimens.s),
        )
        val r = result
        when {
            r == null && query.isNotBlank() -> LazyColumn(contentPadding = PaddingValues(bottom = navBarBottomPadding())) {
                val term = query.trim()
                item(key = "actions-card") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                    ) {
                        Column {
                            YomuListItem(
                                shape = androidx.compose.ui.graphics.RectangleShape,
                                headlineContent = { Text(stringResource(R.string.dict_search_for, term)) },
                                leadingContent = { Icon(ActionIcons.Search, null) },
                                onClick = { submit(term) },
                            )
                            HorizontalDivider(
                                Modifier.padding(start = 56.dp, end = Dimens.l),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            )
                            YomuListItem(
                                shape = androidx.compose.ui.graphics.RectangleShape,
                                headlineContent = { Text(stringResource(R.string.dict_translate_for, term)) },
                                leadingContent = { Icon(Icons.Default.Translate, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = { keyboard?.hide(); translate = term },
                            )
                        }
                    }
                }
                val filteredSuggestions = suggestions.filterNot { it.equals(term, ignoreCase = true) }
                if (filteredSuggestions.isNotEmpty()) {
                    item(key = "suggestions-card") {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                        ) {
                            Column {
                                filteredSuggestions.forEachIndexed { idx, suggestion ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            Modifier.padding(start = 56.dp, end = Dimens.l),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                        )
                                    }
                                    YomuListItem(
                                        shape = androidx.compose.ui.graphics.RectangleShape,
                                        headlineContent = { Text(suggestion) },
                                        leadingContent = { Icon(Icons.AutoMirrored.Outlined.MenuBook, null) },
                                        onClick = { submit(suggestion) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            r == null -> LazyColumn(contentPadding = PaddingValues(bottom = navBarBottomPadding(Dimens.xl))) {
                item(key = "quick-actions") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        YomuAssistChip(
                            onClick = { translate = "" },
                            leadingIcon = { Icon(Icons.Default.Translate, null, Modifier.size(18.dp)) },
                            label = { Text(stringResource(R.string.dict_quick_translate)) },
                        )
                        YomuAssistChip(
                            onClick = onOpenDictionaries,
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.LibraryBooks, null, Modifier.size(18.dp)) },
                            label = {
                                val count = dicts?.size ?: 0
                                Text(
                                    if (count > 0) "${stringResource(R.string.dicts_title)} ($count)"
                                    else stringResource(R.string.dicts_import),
                                )
                            },
                        )
                    }
                }
                if (wordCount > 0) {
                    item(key = "review-card") {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                        ) {
                            YomuListItem(
                                shape = androidx.compose.ui.graphics.RectangleShape,
                                headlineContent = { Text(stringResource(R.string.review_title), style = MaterialTheme.typography.titleSmall) },
                                supportingContent = { Text(pluralStringResource(R.plurals.review_due, due, due)) },
                                leadingContent = { Icon(Icons.Default.School, null, tint = MaterialTheme.colorScheme.primary) },
                                trailingContent = {
                                    YomuAssistChip(
                                        onClick = onStartReview,
                                        label = { Text(stringResource(R.string.review_start)) },
                                    )
                                },
                                onClick = onStartReview,
                            )
                        }
                    }
                }
                if (history.isNotEmpty()) {
                    item(key = "history-header") {
                        Row(Modifier.padding(start = Dimens.l, end = Dimens.s, top = Dimens.m), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.dict_history), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            YomuTextButton(onClick = viewModel::clearHistory) { Text(stringResource(app.yomu.core.ui.R.string.clear)) }
                        }
                    }
                    item(key = "history-card") {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
                        ) {
                            Column {
                                history.take(50).forEachIndexed { idx, h ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            Modifier.padding(start = 56.dp, end = Dimens.l),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                        )
                                    }
                                    YomuListItem(
                                        shape = androidx.compose.ui.graphics.RectangleShape,
                                        headlineContent = { Text(h) },
                                        leadingContent = { Icon(Icons.Default.History, null) },
                                        onClick = { submit(h) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            r is UiState.Loading -> SkeletonList()
            r is UiState.Empty -> LazyColumn(contentPadding = PaddingValues(bottom = navBarBottomPadding(Dimens.s))) {
                item {
                    EmptyState(
                        title = stringResource(R.string.dict_not_found),
                        message = stringResource(R.string.dict_not_found_hint),
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        actionLabel = stringResource(R.string.dict_translate),
                        onAction = { translate = query },
                    )
                }
                if (dicts?.isEmpty() == true) {
                    item {
                        YomuTextButton(onClick = onOpenDictionaries, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.dicts_import))
                        }
                    }
                }
            }
            r is UiState.Error -> ErrorState(r.error, onRetry = { viewModel.search() })
            r is UiState.Data -> LazyColumn(contentPadding = PaddingValues(start = Dimens.l, end = Dimens.l, top = Dimens.s, bottom = navBarBottomPadding(Dimens.s))) {
                item {
                    val word = r.value.matched ?: r.value.query
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(word, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        CopyIconButton(
                            text = word,
                            label = word,
                            sensitive = incognito,
                            contentDescription = stringResource(app.yomu.core.ui.R.string.copy),
                        )
                        GlassIconButton(onClick = { speaker.speak(word, null) }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, stringResource(R.string.dict_speak))
                        }
                        GlassIconButton(onClick = { translate = word }) { Icon(Icons.Default.Translate, stringResource(R.string.dict_translate)) }
                        GlassIconButton(onClick = viewModel::toggleSave) {
                            BookmarkAnimatedIcon(
                                bookmarked = saved != null,
                                contentDescription = stringResource(if (saved != null) R.string.dict_unsave else R.string.dict_save),
                                tint = if (saved != null) MaterialTheme.colorScheme.primary else androidx.compose.material3.LocalContentColor.current,
                            )
                        }
                    }
                    if (r.value.online) Text(stringResource(R.string.dict_online_source), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(Dimens.s))
                }
                items(r.value.entries) { e ->
                    YomuCard(
                        Modifier.fillMaxWidth().padding(vertical = Dimens.xs),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(2.dp)) { EntryBlock(e) }
                    }
                }
            }
        }
    }
    translate?.let { t ->
        val trVm: TranslationViewModel = koinViewModel()
        TranslationSheet(
            viewModel = trVm,
            text = t,
            onDismiss = { translate = null },
            onSaveWord = { term, tr, lang -> viewModel.saveTranslatedWord(term, tr, lang) },
        )
    }
}
