package app.yomu.feature.catalog

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Public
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
    onRepositories: () -> Unit,
) {
    val mineLabel = stringResource(SourcePane.MINE.label)
    val addLabel = stringResource(SourcePane.ADD.label)
    val updateLabel = stringResource(SourcePane.UPDATES.label)
    val tabs = remember(mineLabel, addLabel, updateLabel, updates) {
        listOf(
            YomuSegmentedTab(SourcePane.MINE.name, mineLabel),
            YomuSegmentedTab(SourcePane.ADD.name, addLabel),
            YomuSegmentedTab(SourcePane.UPDATES.name, updateLabel, updates.takeIf { it > 0 }),
        )
    }
    Column(Modifier.fillMaxWidth().padding(end = Dimens.l)) {
        if (pane == SourcePane.MANAGE) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(onClick = { onPane(SourcePane.MINE) }) {
                    Icon(ActionIcons.Back, mineLabel)
                }
                Text(
                    stringResource(SourcePane.MANAGE.label),
                    modifier = Modifier.weight(1f).padding(horizontal = Dimens.s),
                    style = MaterialTheme.typography.titleMedium,
                )
                YomuTextButton(onClick = onEdit) {
                    Text(stringResource(if (editing) R.string.source_bulk_done else R.string.workspace_select))
                }
            }
        } else {
            YomuSegmentedTabs(
                tabs = tabs,
                selectedKey = pane.name,
                onSelect = { if (it != pane.name) onPane(SourcePane.valueOf(it)) },
                contentPadding = PaddingValues(0.dp),
                glass = true,
            )
        }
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
                if (pane == SourcePane.MANAGE && !editing) {
                    GlassIconButton(onClick = onInstalled) {
                        Icon(Icons.Filled.Extension, stringResource(R.string.workspace_installed))
                    }
                }
            }
            if (pane == SourcePane.MINE) {
                Row(
                    Modifier.fillMaxWidth().padding(top = Dimens.xs),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    GlassButton(onClick = onRepositories, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Public, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(Dimens.xs))
                        Text(stringResource(R.string.ext_repos_tab))
                    }
                    GlassButton(onClick = { onPane(SourcePane.MANAGE) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Extension, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(Dimens.xs))
                        Text(stringResource(SourcePane.MANAGE.label))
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
    onRepositories: () -> Unit,
    onReview: (String?) -> Unit,
) {
    val pending by viewModel.pendingExtensions.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshingSources.collectAsStateWithLifecycle()
    val stores by viewModel.extensionStores.collectAsStateWithLifecycle()
    val active = stores.filterNot { it.paused }
    val updates = remember(pending) { pending.distinctBy { it.installed.pkg } }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = inset, bottom = navBarBottomPadding(Dimens.l)),
    ) {
        item("status") {
            val status = when {
                refreshing -> R.string.source_check_running
                stores.isEmpty() -> R.string.source_updates_no_repos
                active.isEmpty() -> R.string.source_updates_paused
                active.any { it.error != null } -> R.string.source_updates_incomplete
                updates.isNotEmpty() -> R.string.ext_updates_header
                else -> R.string.workspace_current
            }
            Column(Modifier.fillMaxWidth().padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                Text(stringResource(status), style = MaterialTheme.typography.titleMedium)
                if (refreshing) YomuProgressBar(Modifier.fillMaxWidth())
                if (active.isEmpty()) {
                    GlassButton(onClick = onRepositories, accent = true) { Text(stringResource(R.string.ext_repos_tab)) }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        YomuTextButton(onClick = { viewModel.refreshSources() }, enabled = !refreshing) {
                            Icon(ActionIcons.Refresh, null)
                            Spacer(Modifier.width(Dimens.s))
                            Text(stringResource(R.string.workspace_check))
                        }
                        if (updates.isNotEmpty()) GlassButton(onClick = { onReview(null) }, accent = true) {
                            Text(stringResource(R.string.ext_update_all))
                        }
                    }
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
            SettingsGroup {
                SheetAction(Icons.Filled.Extension, stringResource(R.string.workspace_installed)) { onInstalled() }
                if (active.isNotEmpty()) {
                    SheetRowDivider()
                    SheetAction(Icons.Filled.Public, stringResource(R.string.ext_repos_tab)) { onRepositories() }
                }
            }
        }
    }
}

