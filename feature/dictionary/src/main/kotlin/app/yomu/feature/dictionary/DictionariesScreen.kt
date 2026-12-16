package app.yomu.feature.dictionary

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.YomuDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import app.yomu.core.ui.components.YomuSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.PreferenceSwitch
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.YomuFab
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.dictionary.DictImportResult
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.yomu.domain.model.DictFormat
import app.yomu.domain.model.DictionaryInfo
import app.yomu.core.ui.R as UiR

@Composable
fun DictionariesScreen(viewModel: DictionariesViewModel, onBack: () -> Unit) {
    val list by viewModel.dictionaries.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val importReport by viewModel.importReport.collectAsStateWithLifecycle()
    val online by viewModel.online.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf<DictionaryInfo?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { viewModel.import(it) }
    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { snackbar.showSnackbar(errorMessage(context, it)) }
    }
    val topBarBackdrop = rememberHazeState()
    Scaffold(
        // The import button stays above the floating bar; the list runs on under it.
        contentWindowInsets = topLevelContentInsets(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            GlassTopBarBackground(topBarBackdrop) { TopAppBar(
                colors = glassTopBarColors(),
                title = { Text(stringResource(R.string.dicts_title)) },
                navigationIcon = { GlassIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(UiR.string.back)) } },
            ) }
        },
        floatingActionButton = {
            if (!list.isNullOrEmpty() && !importing) {
                YomuFab(
                    text = stringResource(R.string.dicts_import),
                    icon = Icons.Default.Add,
                    onClick = { picker.launch(arrayOf("*/*")) },
                )
            }
        },
    ) { padding ->
        TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(topBarBackdrop)) {
        Column(Modifier.fillMaxSize()) {
            if (importing) {
                Column(Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s)) {
                    Text(progress?.let { stringResource(R.string.dicts_importing, it.name, it.entries) } ?: stringResource(R.string.dicts_preparing), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = Dimens.xs))
                }
            }
            PreferenceSwitch(stringResource(R.string.dicts_online), online, viewModel::setOnline, summary = stringResource(R.string.dicts_online_summary))
            val l = list
            when {
                l == null -> SkeletonList()
                l.isEmpty() -> EmptyState(
                    stringResource(R.string.dicts_empty_title),
                    message = stringResource(R.string.dicts_formats),
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                    actionLabel = stringResource(R.string.dicts_import),
                    onAction = { if (!importing) picker.launch(arrayOf("*/*")) },
                )
                else -> LazyColumn(contentPadding = PaddingValues(bottom = navBarBottomPadding(96.dp))) {
                    itemsIndexed(l, key = { _, d -> d.id }) { i, d ->
                        ListItem(
                            modifier = motionItem(),
                            headlineContent = { Text(d.name) },
                            supportingContent = {
                                Text(
                                    listOfNotNull(
                                        d.format.label(),
                                        listOfNotNull(d.sourceLang, d.targetLang).joinToString("→").takeIf { it.isNotBlank() },
                                        stringResource(R.string.dicts_entries, d.entryCount),
                                    ).joinToString(" · "),
                                )
                            },
                            leadingContent = { YomuSwitch(checked = d.enabled, onCheckedChange = { viewModel.setEnabled(d.id, it) }, modifier = Modifier.semantics { contentDescription = d.name }) },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    GlassIconButton(enabled = i > 0, onClick = { viewModel.move(d.id, -1) }) { Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.dicts_move_up)) }
                                    GlassIconButton(enabled = i < l.lastIndex, onClick = { viewModel.move(d.id, 1) }) { Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.dicts_move_down)) }
                                    GlassIconButton(onClick = { confirm = d }) { Icon(Icons.Default.Delete, stringResource(UiR.string.delete)) }
                                }
                            },
                        )
                    }
                    item {
                        Card(Modifier.fillMaxWidth().padding(Dimens.l), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Text(stringResource(R.string.dicts_formats), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(Dimens.m))
                        }
                    }
                }
            }
        }
        }
    }
    importReport?.let { report ->
        YomuDialog(
            onDismissRequest = viewModel::dismissImportReport,
            title = { Text(stringResource(R.string.dicts_import_result)) },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(report) { result ->
                        Column {
                            Text(result.name, style = MaterialTheme.typography.titleSmall)
                            when (result) {
                                is DictImportResult.Imported ->
                                    Text(pluralStringResource(R.plurals.dicts_import_entries, result.entries, result.entries))
                                is DictImportResult.Failed -> Text(
                                    stringResource(R.string.dicts_import_failed, errorMessage(context, result.error)),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                GlassButton(accent = true, onClick = viewModel::dismissImportReport) { Text(stringResource(UiR.string.done)) }
            },
        )
    }
    confirm?.let { d ->
        ConfirmDialog(
            title = stringResource(R.string.dicts_delete_title, d.name),
            text = stringResource(R.string.dicts_delete_text),
            confirmLabel = stringResource(UiR.string.delete),
            onConfirm = { viewModel.delete(d.id); confirm = null },
            onDismiss = { confirm = null },
            destructive = true,
        )
    }
}

fun DictFormat.label(): String = when (this) {
    DictFormat.STARDICT -> "StarDict"
    DictFormat.DSL -> "DSL"
    DictFormat.WIKTIONARY -> "Wiktionary"
    DictFormat.JMDICT -> "JMdict"
    DictFormat.ONLINE -> "Online"
}
