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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    val wordCount by viewModel.wordCount.collectAsStateWithLifecycle()
    val glossaryViewModel: GlossaryViewModel = koinViewModel()
    androidx.compose.runtime.LaunchedEffect(initialQuery) { if (!initialQuery.isNullOrBlank()) { tab = 0; viewModel.search(initialQuery) } }
    val topBarBackdrop = rememberHazeState()
    val reduce = LocalReduceMotion.current
    Scaffold(
        contentWindowInsets = topLevelContentInsets(),
        topBar = {
            GlassTopBarBackground(topBarBackdrop) { Column {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = { TopBarTitle(stringResource(R.string.dict_title)) },
                    actions = {
                        AnimatedVisibility(
                            visible = tab == 1 && wordCount > 0,
                            enter = if (reduce) {
                                EnterTransition.None
                            } else {
                                fadeIn(tween(200, easing = GlassEase)) + scaleIn(tween(220, easing = GlassEase), initialScale = 0.85f)
                            },
                            exit = if (reduce) {
                                ExitTransition.None
                            } else {
                                fadeOut(tween(150, easing = GlassEase)) + scaleOut(tween(180, easing = GlassEase), targetScale = 0.85f)
                            },
                        ) {
                            GlassIconButton(onClick = onStartReview) { Icon(Icons.Default.School, stringResource(R.string.review_title)) }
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
                    1 -> WordsContent(wordsViewModel, onOpenBook, topInset = topInset)
                    else -> GlossaryContent(glossaryViewModel, onOpenBook, topInset = topInset)
                }
            }
        }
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
                item(key = "lookup") {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.dict_search_for, term)) },
                        leadingContent = { Icon(ActionIcons.Search, null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { submit(term) },
                    )
                }
                items(suggestions.filterNot { it.equals(term, ignoreCase = true) }) { suggestion ->
                    ListItem(
                        headlineContent = { Text(suggestion) },
                        leadingContent = { Icon(Icons.AutoMirrored.Outlined.MenuBook, null) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { submit(suggestion) },
                    )
                }
            }
            r == null -> LazyColumn(contentPadding = PaddingValues(bottom = navBarBottomPadding(Dimens.xl))) {
                if (wordCount > 0) {
                    item {
                        YomuCard(
                            Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.review_title)) },
                                supportingContent = { Text(pluralStringResource(R.plurals.review_due, due, due)) },
                                leadingContent = { Icon(Icons.Default.School, null) },
                                trailingContent = { YomuSecondaryButton(onClick = onStartReview) { Text(stringResource(R.string.review_start)) } },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            )
                        }
                    }
                }
                if (dicts?.isEmpty() == true) {
                    item {
                        YomuCard(Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s)) {
                            Column(Modifier.padding(Dimens.l)) {
                                Text(stringResource(R.string.dict_no_dicts_title), style = MaterialTheme.typography.titleSmall)
                                Text(stringResource(R.string.dict_no_dicts_text), style = MaterialTheme.typography.bodyMedium)
                                TextButton(
                                    onClick = onOpenDictionaries,
                                    contentPadding = PaddingValues(horizontal = 0.dp),
                                ) { Text(stringResource(R.string.dicts_import)) }
                            }
                        }
                    }
                }
                if (history.isNotEmpty()) {
                    item {
                        Row(Modifier.padding(start = Dimens.l, top = Dimens.m), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.dict_history), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = viewModel::clearHistory) { Text(stringResource(app.yomu.core.ui.R.string.clear)) }
                        }
                    }
                    items(history.take(50)) { h ->
                        ListItem(
                            headlineContent = { Text(h) },
                            leadingContent = { Icon(Icons.Default.History, null) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { submit(h) },
                        )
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
                        TextButton(onClick = onOpenDictionaries, modifier = Modifier.fillMaxWidth()) {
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
                            if (saved != null) Icon(ActionIcons.BookmarkFilled, stringResource(R.string.dict_unsave), tint = MaterialTheme.colorScheme.primary)
                            else Icon(ActionIcons.Bookmark, stringResource(R.string.dict_save))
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
        TranslationSheet(trVm, t, onDismiss = { translate = null })
    }
}
