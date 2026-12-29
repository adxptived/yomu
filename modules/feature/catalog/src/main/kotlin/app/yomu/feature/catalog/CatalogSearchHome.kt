package app.yomu.feature.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.GlassIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.theme.Dimens

internal fun LazyListScope.queryHistory(
    history: List<String>,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
) {
    if (history.isEmpty()) return
    item("recent-header") {
        Row(Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.s), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.browse_recent), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            YomuTextButton(onClick = onClear) { Text(stringResource(R.string.catalog_clear_queries)) }
        }
    }
    items(history, key = { "recent:$it" }) { query ->
        Row(
            Modifier.fillMaxWidth().padding(start = Dimens.l, end = Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).heightIn(min = Dimens.touch).clickable { onPick(query) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Icon(Icons.Outlined.History, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(query, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            GlassIconButton(onClick = { onRemove(query) }) {
                Icon(ActionIcons.Close, stringResource(R.string.catalog_remove_query, query),
                    Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
