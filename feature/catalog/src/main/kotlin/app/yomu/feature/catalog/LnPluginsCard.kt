package app.yomu.feature.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSheet
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuFilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.data.source.lnreader.LnPlugin
import app.yomu.data.source.lnreader.LnPluginManifest
import app.yomu.core.ui.R as CoreR

private val CONCURRENCY_OPTIONS = listOf(1, 2, 4, 6)
private val DELAY_OPTIONS_MS = listOf(0L, 250L, 500L, 1000L)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LnPluginsSection(
    plugins: List<LnPlugin>,
    savedRepos: Set<String>,
    repoPreview: LnRepoPreview?,
    installing: Map<String, Float?>,
    concurrency: Int,
    delayMs: Long,
    onLoadRepo: (String) -> Unit,
    onSaveRepo: (String) -> Unit,
    onRemoveRepo: (String) -> Unit,
    onDismissPreview: () -> Unit,
    onRequestInstall: (LnPluginManifest) -> Unit,
    onOpenSettings: (LnPlugin) -> Unit,
    onRemovePlugin: (String) -> Unit,
    onConcurrencyChange: (Int) -> Unit,
    onDelayChange: (Long) -> Unit,
) {
    var repoInput by rememberSaveable { mutableStateOf("") }
    val installedIds = remember(plugins) { plugins.map { it.manifest.id }.toSet() }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.ln_section_title), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.VerifiedUser, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(R.string.ln_section_security),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            GlassTextField(
                value = repoInput,
                onValueChange = { repoInput = it },
                label = { Text(stringResource(R.string.ln_repo_url_label)) },
                placeholder = { Text(stringResource(R.string.ln_repo_url_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onGo = { if (repoInput.isNotBlank()) onLoadRepo(repoInput) }),
                trailingIcon = {
                    if (repoInput.isNotEmpty()) {
                        GlassIconButton(onClick = { repoInput = ""; onDismissPreview() }) {
                            Icon(Icons.Default.Close, stringResource(CoreR.string.clear))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YomuSecondaryButton(
                    onClick = { onLoadRepo(repoInput) },
                    enabled = repoInput.isNotBlank() && repoPreview !is LnRepoPreview.Loading,
                ) {
                    Text(stringResource(R.string.ln_repo_load))
                }
                if (repoInput.isNotBlank() && repoInput.trim() !in savedRepos) {
                    YomuSecondaryButton(onClick = { onSaveRepo(repoInput) }) {
                        Text(stringResource(R.string.ln_repo_save))
                    }
                }
            }

            if (savedRepos.isNotEmpty()) {
                Text(
                    stringResource(R.string.ln_repo_saved_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                savedRepos.sorted().forEach { url ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                repoInput = url
                                onLoadRepo(url)
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(url, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                        }
                        GlassIconButton(onClick = { onRemoveRepo(url) }) {
                            Icon(Icons.Default.Delete, stringResource(R.string.ln_remove_repo))
                        }
                    }
                }
            }

            when (repoPreview) {
                is LnRepoPreview.Loading -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExpressiveLoadingIndicator(Modifier.size(18.dp))
                    Text(stringResource(R.string.ln_repo_loading), style = MaterialTheme.typography.bodySmall)
                }
                is LnRepoPreview.Failed -> Text(
                    repoPreview.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                is LnRepoPreview.Ready -> {
                    if (repoPreview.plugins.isEmpty()) {
                        Text(stringResource(R.string.ln_repo_empty), style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(
                            pluralStringResource(R.plurals.ln_repo_count, repoPreview.plugins.size, repoPreview.plugins.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        repoPreview.plugins.take(MAX_PREVIEW_PLUGINS).forEach { manifest ->
                            val busyProgress = installing[manifest.id]
                            val isInstalling = manifest.id in installing
                            val isInstalled = manifest.id in installedIds
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "${manifest.name} ${manifest.version}".trim(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val meta = listOfNotNull(
                                            manifest.language.takeIf { it.isNotBlank() },
                                            manifest.site.takeIf { it.isNotBlank() },
                                        ).joinToString(" · ")
                                        if (meta.isNotBlank()) {
                                            Text(
                                                meta,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    when {
                                        isInstalling -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                            ExpressiveLoadingIndicator(Modifier.size(20.dp))
                                        }
                                        isInstalled -> Text(
                                            stringResource(R.string.ln_installed_badge),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        else -> TextButton(
                                            onClick = { onRequestInstall(manifest) },
                                            enabled = manifest.url.isNotBlank(),
                                        ) {
                                            Text(stringResource(R.string.ln_install))
                                        }
                                    }
                                }
                                if (isInstalling && busyProgress != null) {
                                    LinearProgressIndicator(
                                        progress = { busyProgress.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                    }
                }
                null -> Unit
            }

            HorizontalDivider()

            if (plugins.isEmpty()) {
                Text(stringResource(R.string.ln_none_installed), style = MaterialTheme.typography.bodyMedium)
            } else {
                plugins.forEach { plugin ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${plugin.manifest.name} ${plugin.manifest.version}".trim(),
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (plugin.manifest.language.isNotBlank()) {
                                Text(
                                    langLabel(plugin.manifest.language),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        GlassIconButton(onClick = { onOpenSettings(plugin) }) {
                            Icon(Icons.Outlined.Settings, stringResource(R.string.ln_plugin_settings))
                        }
                        GlassIconButton(onClick = { onRemovePlugin(plugin.manifest.id) }) {
                            Icon(Icons.Default.Delete, stringResource(R.string.ln_remove_plugin))
                        }
                    }
                }
            }

            HorizontalDivider()

            Text(stringResource(R.string.ln_network_title), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.ln_network_concurrency, concurrency), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CONCURRENCY_OPTIONS.forEach { option ->
                    YomuFilterChip(
                        selected = concurrency == option,
                        onClick = { onConcurrencyChange(option) },
                        label = { Text("$option") },
                    )
                }
            }
            Text(stringResource(R.string.ln_network_delay, delayMs), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DELAY_OPTIONS_MS.forEach { ms ->
                    YomuFilterChip(
                        selected = delayMs == ms,
                        onClick = { onDelayChange(ms) },
                        label = { Text("$ms ms") },
                    )
                }
            }
        }
    }
}

@Composable
fun LnPluginInstallConfirmDialog(
    manifest: LnPluginManifest,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ln_install_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${manifest.name} (${manifest.version.ifBlank { manifest.id }})", style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(
                        R.string.ln_install_confirm_warning,
                        manifest.url.ifBlank { manifest.repoUrl },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (manifest.sha256.isNotBlank()) {
                    Text(
                        stringResource(R.string.ln_install_sha256, manifest.sha256.take(16)),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        },
        confirmButton = {
            GlassButton(accent = true, onClick = onConfirm) { Text(stringResource(R.string.ln_install_action)) }
        },
        dismissButton = {
            YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LnPluginSettingsDialog(
    plugin: LnPlugin,
    initial: Map<String, String>,
    onSave: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit,
) {
    YomuSheet(onDismiss = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            LnPluginSettingsPanel(
                pluginName = plugin.manifest.name,
                initial = initial,
                onSave = onSave,
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
fun LnPluginSettingsPanel(
    pluginName: String,
    initial: Map<String, String>,
    onSave: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var entries by remember(initial) { mutableStateOf(initial) }
    var newKey by rememberSaveable { mutableStateOf("") }
    var newValue by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth().padding(20.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(pluginName, style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.ln_plugin_settings),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (entries.isEmpty()) {
            Text(stringResource(R.string.ln_plugin_settings_empty), style = MaterialTheme.typography.bodySmall)
        } else {
            entries.keys.sorted().forEach { key ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTextField(
                        value = entries[key].orEmpty(),
                        onValueChange = { entries = entries + (key to it) },
                        label = { Text(key) },
                        modifier = Modifier.weight(1f),
                    )
                    GlassIconButton(onClick = { entries = entries - key }) {
                        Icon(Icons.Default.Delete, stringResource(CoreR.string.delete))
                    }
                }
            }
        }

        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextField(
                value = newKey,
                onValueChange = { newKey = it },
                label = { Text(stringResource(R.string.ln_plugin_key)) },
                modifier = Modifier.weight(1f),
            )
            GlassTextField(
                value = newValue,
                onValueChange = { newValue = it },
                label = { Text(stringResource(R.string.ln_plugin_value)) },
                modifier = Modifier.weight(1f),
            )
            GlassIconButton(
                onClick = {
                    val trimmed = newKey.trim()
                    if (trimmed.isNotEmpty()) {
                        entries = entries + (trimmed to newValue)
                        newKey = ""
                        newValue = ""
                    }
                },
                enabled = newKey.trim().isNotEmpty(),
            ) {
                Icon(Icons.Default.Add, stringResource(R.string.ln_plugin_add_setting))
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) }
            Spacer(Modifier.width(8.dp))
            GlassButton(accent = true, onClick = {
                val out = entries.toMutableMap()
                val pendingKey = newKey.trim()
                if (pendingKey.isNotEmpty()) out[pendingKey] = newValue
                onSave(out)
            }) {
                Text(stringResource(CoreR.string.save))
            }
        }
    }
}

private const val MAX_PREVIEW_PLUGINS = 25
