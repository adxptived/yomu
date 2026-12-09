package app.yomu.feature.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.catalog.SourceGrouping
import java.util.Locale

/**
 * Slim horizontal quick-access strip under the compact search bar:
 * `[All]` (Source Hub) -> `[Updates]` pill -> pinned or recent [GroupedSource] pills -> `[Sources]` manager sheet trigger.
 */
@Composable
internal fun PinnedSourcesRail(
    mode: CatalogMode,
    railSources: List<GroupedSource>,
    extensionUpdates: Int,
    onSelectAll: () -> Unit,
    onSelectSource: (GroupedSource) -> Unit,
    onOpenSourcesManager: () -> Unit,
    onAddSource: () -> Unit,
    modifier: Modifier = Modifier,
    unreadUpdatesCount: Int = 0,
    isCheckingUpdates: Boolean = false,
    onOpenUpdates: () -> Unit = {},
) {
    val activeGroupKey = (mode as? CatalogMode.SourceScope)?.groupKey
    LazyRow(
        modifier = modifier.fillMaxWidth().testTag("pinned-sources-rail"),
        contentPadding = PaddingValues(horizontal = Dimens.l, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all") {
            RailActionChip(
                icon = Icons.Filled.Explore,
                label = stringResource(R.string.catalog_all),
                selected = mode is CatalogMode.Discover,
                onClick = onSelectAll,
            )
        }

        item(key = "updates") {
            UpdatesRailChip(
                unreadCount = unreadUpdatesCount,
                checking = isCheckingUpdates,
                onClick = onOpenUpdates,
            )
        }

        if (railSources.isEmpty()) {
            item(key = "add-source") {
                RailActionChip(
                    icon = Icons.Filled.Add,
                    label = stringResource(R.string.connection_title),
                    selected = false,
                    onClick = onAddSource,
                )
            }
        } else {
            items(railSources, key = { it.groupKey }) { group ->
                val selected = activeGroupKey == group.groupKey
                SourceRailChip(
                    group = group,
                    selected = selected,
                    onClick = { onSelectSource(group) },
                )
            }
        }

        item(key = "sources-manager") {
            val label = stringResource(R.string.catalog_tab_sources)
            Surface(
                onClick = onOpenSourcesManager,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 36.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Dimens.m, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BadgedBox(
                        badge = {
                            if (extensionUpdates > 0) {
                                Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ) {
                                    Text(extensionUpdates.coerceAtMost(99).toString())
                                }
                            }
                        },
                    ) {
                        Icon(Icons.Filled.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun RailActionChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 36.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.m, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun UpdatesRailChip(
    unreadCount: Int,
    checking: Boolean,
    onClick: () -> Unit,
) {
    val highlighted = unreadCount > 0
    val container = if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (highlighted) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = Modifier.minimumInteractiveComponentSize().heightIn(min = 36.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.m, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (checking) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Outlined.NewReleases, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Text(stringResource(R.string.catalog_tab_updates), style = MaterialTheme.typography.labelMedium, maxLines = 1)
            if (unreadCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = unreadCount.coerceAtMost(99).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceRailChip(
    group: GroupedSource,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val langBadge = if (group.variants.size > 1) shortLanguageCode(group.active.lang) else null
    val cd = if (group.variants.size > 1) {
        "${group.title}, ${langLabel(group.active.lang, single = true)}"
    } else {
        group.title
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .semantics { contentDescription = cd },
    ) {
        Row(
            modifier = Modifier.padding(start = 5.dp, end = Dimens.m, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SourceIcon(group.active, size = 20.dp)
            Text(
                text = group.title,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 148.dp),
            )
            if (langBadge != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = langBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = content,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

internal fun shortLanguageCode(lang: String): String = when {
    SourceGrouping.isMultiLang(lang) -> "ML"
    lang.equals("other", ignoreCase = true) -> "??"
    else -> lang.replace('_', '-').substringBefore('-').take(2).uppercase(Locale.ROOT)
}
