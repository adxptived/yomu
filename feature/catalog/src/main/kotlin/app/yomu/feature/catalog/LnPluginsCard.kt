package app.yomu.feature.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.yomu.data.source.lnreader.LnPlugin

@Composable
internal fun InstalledLnPluginsCard(plugins: List<LnPlugin>, onRemove: (String) -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("LN (JS)", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            Text("JavaScript plugins run in an isolated host and can access configured network bridges.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
            if (plugins.isEmpty()) Text("No JavaScript plugins installed")
            plugins.forEach { plugin ->
                Row(Modifier.fillMaxWidth()) {
                    Text("${plugin.manifest.name} ${plugin.manifest.version}".trim(), Modifier.weight(1f))
                    IconButton(onClick = { onRemove(plugin.manifest.id) }) { Icon(Icons.Default.Delete, "Remove plugin") }
                }
            }
        }
    }
}
