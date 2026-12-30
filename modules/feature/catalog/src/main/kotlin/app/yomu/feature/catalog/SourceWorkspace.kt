package app.yomu.feature.catalog

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.components.*
import app.yomu.core.ui.theme.Dimens

internal enum class SourcePane(val label: Int) {
    MINE(R.string.workspace_mine),
    ADD(R.string.workspace_add),
    UPDATES(R.string.workspace_update),
    MANAGE(R.string.workspace_manage);

    val showsSources get() = this == MINE || this == MANAGE
}

@Composable
internal fun SourcePaneHeader(
    pane: SourcePane,
    updates: Int,
    onPane: (SourcePane) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    onFilters: () -> Unit,
    editing: Boolean,
    onEdit: () -> Unit,
    onInstalled: () -> Unit,
) {
    val mineLabel = stringResource(SourcePane.MINE.label)
    val addLabel = stringResource(SourcePane.ADD.label)
    val updateLabel = stringResource(SourcePane.UPDATES.label)
    val manageLabel = stringResource(SourcePane.MANAGE.label)
    val tabs = remember(mineLabel, addLabel, updateLabel, manageLabel, updates) {
        listOf(
            YomuSegmentedTab(SourcePane.MINE.name, mineLabel),
            YomuSegmentedTab(SourcePane.ADD.name, addLabel),
            YomuSegmentedTab(SourcePane.UPDATES.name, updateLabel, updates.takeIf { it > 0 }),
            YomuSegmentedTab(SourcePane.MANAGE.name, manageLabel),
        )
    }
    Column(Modifier.fillMaxWidth().padding(end = Dimens.l)) {
        YomuSegmentedTabs(
            tabs = tabs,
            selectedKey = pane.name,
            onSelect = { if (it != pane.name) onPane(SourcePane.valueOf(it)) },
            contentPadding = PaddingValues(0.dp),
            glass = true,
        )
        if (pane.showsSources) {
            Row(
                Modifier.fillMaxWidth().padding(top = Dimens.xs),
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchField(query, onQuery, stringResource(R.string.catalog_tab_sources), Modifier.weight(1f),
                    trailing = {
                        IconButton(onClick = onFilters) {
                            Icon(ActionIcons.Adjust, stringResource(R.string.source_filters_title))
                        }
                    },
                )
                if (pane == SourcePane.MANAGE) {
                    if (!editing) GlassIconButton(onClick = onInstalled) {
                        Icon(Icons.Filled.Extension, stringResource(R.string.workspace_installed))
                    }
                    YomuTextButton(onClick = onEdit) {
                        Text(stringResource(if (editing) R.string.source_bulk_done else R.string.workspace_select))
                    }
                }
            }
        }
    }
}

@Composable
internal fun SourceImportSheet(
    kind: String,
    onKind: (String) -> Unit,
    address: String,
    onAddress: (String) -> Unit,
    onDismiss: () -> Unit,
    onConnect: (String?, ConnectionMethod?) -> Unit,
    onFolder: () -> Unit,
    onFile: () -> Unit,
    onGuide: () -> Unit,
    onConnected: (String) -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    YomuSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = Dimens.l)) {
            SheetTitle(stringResource(R.string.workspace_import))
            SourceActions(kind, onKind, address, onAddress, onConnect, snackbar, onConnected, onFolder, onGuide)
            SettingsGroup {
                SheetAction(Icons.Outlined.FileOpen, stringResource(R.string.ext_install_file)) { onFile() }
                SheetRowDivider()
                SheetAction(ActionIcons.Add, stringResource(R.string.catalog_local_folder)) { onFolder() }
            }
            SnackbarHost(snackbar)
        }
    }
}

@Composable
internal fun SourceUpdatesPane(
    viewModel: CatalogSmartFeedViewModel,
    inset: Dp,
    onInstalled: () -> Unit,
    onReview: (String?) -> Unit,
) {
    val pending by viewModel.pendingExtensions.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshingSources.collectAsStateWithLifecycle()
    val updates = remember(pending) { pending.distinctBy { it.installed.pkg } }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = inset, bottom = navBarBottomPadding(Dimens.l)),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.l), verticalAlignment = Alignment.CenterVertically) {
                YomuTextButton(onClick = { if (!refreshing) viewModel.refreshSources() }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(if (refreshing) R.string.source_check_running else R.string.workspace_check))
                }
                if (updates.isNotEmpty()) GlassButton(onClick = { onReview(null) }, accent = true, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.ext_update_all))
                }
            }
        }
        items(updates, key = { it.installed.pkg }) { update ->
            YomuListItem(
                headlineContent = { Text(update.installed.name) },
                supportingContent = { Text(update.installed.versionName + " → " + update.available.versionName) },
                trailingContent = {
                    GlassIconButton(onClick = { onReview(update.installed.pkg) }) {
                        Icon(ActionIcons.Download, stringResource(R.string.ext_update))
                    }
                },
            )
        }
        item {
            if (updates.isEmpty() && !refreshing) {
                Text(stringResource(R.string.workspace_current), Modifier.padding(Dimens.l))
            }
            SettingsGroup {
                SheetAction(Icons.Filled.Extension, stringResource(R.string.workspace_installed)) { onInstalled() }
            }
        }
    }
}

