package app.yomu.feature.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.source.lnreader.LnPlugin
import app.yomu.data.source.lnreader.LnPluginManifest

private val CONCURRENCY_OPTIONS = listOf(1, 2, 4, 6)
private val DELAY_OPTIONS_MS = listOf(0L, 250L, 500L, 1000L)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LnNetworkSettings(
    concurrency: Int,
    delayMs: Long,
    onConcurrencyChange: (Int) -> Unit,
    onDelayChange: (Long) -> Unit,
) {
    YomuCard(modifier = Modifier.fillMaxWidth().padding(Dimens.l)) {
        Column(Modifier.padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.ln_network_title), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.ln_network_concurrency, concurrency), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                CONCURRENCY_OPTIONS.forEach { option ->
                    YomuFilterChip(
                        selected = concurrency == option,
                        onClick = { onConcurrencyChange(option) },
                        label = { Text("$option") },
                    )
                }
            }
            Text(stringResource(R.string.ln_network_delay, delayMs), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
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
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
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
        YomuCard(
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l),
        ) {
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        ) {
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
            Spacer(Modifier.width(Dimens.s))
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
