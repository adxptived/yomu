package app.yomu.feature.dictionary

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.R as UiR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.ExpressiveMenu
import app.yomu.core.ui.components.ExpressiveMenuItem
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.PreferenceSwitch
import app.yomu.core.ui.components.SkeletonList
import app.yomu.core.ui.components.TopBarTitle
import app.yomu.core.ui.components.TopLevelBody
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuFab
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.components.motionItem
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.components.topLevelContentInsets
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.dictionary.DictImportResult
import app.yomu.domain.model.DictFormat
import app.yomu.domain.model.DictionaryInfo
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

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
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = topBarBackdrop) },
        topBar = {
            GlassTopBarBackground(topBarBackdrop) { TopAppBar(
                colors = glassTopBarColors(),
                title = { TopBarTitle(stringResource(R.string.dicts_title)) },
                navigationIcon = { GlassIconButton(onClick = onBack) { Icon(ActionIcons.Back, stringResource(UiR.string.back)) } },
            ) }
        },
        floatingActionButton = {
            if (!list.isNullOrEmpty() && !importing) {
                YomuFab(
                    text = stringResource(R.string.dicts_import),
                    icon = ActionIcons.Add,
                    onClick = { picker.launch(arrayOf("*/*")) },
                )
            }
        },
    ) { padding ->
        TopLevelBody(padding, Modifier.fillMaxSize().hazeSource(topBarBackdrop), drawBehindTopBar = true) {
            val topInset = padding.calculateTopPadding()
            val l = list
            if (l.isNullOrEmpty()) {
                Column(Modifier.fillMaxSize().padding(top = topInset)) {
                    ExpandVisibility(visible = importing) {
                        Column(Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s)) {
                            Text(
                                progress?.let { stringResource(R.string.dicts_importing, it.name, it.entries) }
                                    ?: stringResource(R.string.dicts_preparing),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            YomuProgressBar(Modifier.fillMaxWidth().padding(top = Dimens.xs))
                        }
                    }
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s),
                    ) {
                        PreferenceSwitch(
                            stringResource(R.string.dicts_online),
                            online,
                            viewModel::setOnline,
                            summary = stringResource(R.string.dicts_online_summary),
                        )
                    }
                    if (l != null) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            EmptyState(
                                stringResource(R.string.dicts_empty_title),
                                message = stringResource(R.string.dicts_formats),
                                icon = Icons.AutoMirrored.Outlined.MenuBook,
                                actionLabel = stringResource(R.string.dicts_import),
                                onAction = { if (!importing) picker.launch(arrayOf("*/*")) },
                            )
                        }
                    }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(96.dp))) {
                    item(key = "importing") {
                        ExpandVisibility(visible = importing) {
                            Column(Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s)) {
                                Text(
                                    progress?.let { stringResource(R.string.dicts_importing, it.name, it.entries) }
                                        ?: stringResource(R.string.dicts_preparing),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                YomuProgressBar(Modifier.fillMaxWidth().padding(top = Dimens.xs))
                            }
                        }
                    }
                    item(key = "online-lookup") {
                        PreferenceSwitch(
                            stringResource(R.string.dicts_online),
                            online,
                            viewModel::setOnline,
                            summary = stringResource(R.string.dicts_online_summary),
                        )
                    }
                    itemsIndexed(l, key = { _, d -> d.id }) { i, d ->
                        var rowMenu by remember { mutableStateOf(false) }
                        YomuListItem(
                            modifier = motionItem(),
                                                        headlineContent = { Text(d.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    listOfNotNull(
                                        d.format.label(),
                                        listOfNotNull(d.sourceLang, d.targetLang).joinToString("→").takeIf { it.isNotBlank() },
                                        stringResource(R.string.dicts_entries, d.entryCount),
                                    ).joinToString(" · "),
                                )
                            },
                            leadingContent = {
                                YomuSwitch(
                                    checked = d.enabled,
                                    onCheckedChange = { viewModel.setEnabled(d.id, it) },
                                    modifier = Modifier.semantics { contentDescription = d.name },
                                )
                            },
                            trailingContent = {
                                Box {
                                    GlassIconButton(onClick = { rowMenu = true }) {
                                        MoreActionIcon(expanded = rowMenu, contentDescription = stringResource(UiR.string.more))
                                    }
                                    ExpressiveMenu(
                                        expanded = rowMenu,
                                        onDismissRequest = { rowMenu = false },
                                        items = listOf(
                                            ExpressiveMenuItem(
                                                label = stringResource(R.string.dicts_move_up),
                                                icon = Icons.Default.KeyboardArrowUp,
                                                enabled = i > 0,
                                            ) { viewModel.move(d.id, -1) },
                                            ExpressiveMenuItem(
                                                label = stringResource(R.string.dicts_move_down),
                                                icon = Icons.Default.KeyboardArrowDown,
                                                enabled = i < l.lastIndex,
                                            ) { viewModel.move(d.id, 1) },
                                            ExpressiveMenuItem(
                                                label = stringResource(UiR.string.delete),
                                                icon = ActionIcons.Delete,
                                                destructive = true,
                                            ) { confirm = d },
                                        ),
                                    )
                                }
                            },
                        )
                    }
                    item {
                        YomuCard(
                            Modifier.fillMaxWidth().padding(Dimens.l),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Text(stringResource(R.string.dicts_formats), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(Dimens.m))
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
