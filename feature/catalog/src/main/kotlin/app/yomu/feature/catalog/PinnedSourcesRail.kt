package app.yomu.feature.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.catalog.SourceGrouping
import java.util.Locale

/**
 * Slim horizontal quick-access strip under the compact search bar:
 * `[All]` (Source Hub) -> pinned or recent [GroupedSource] pills -> `[Sources]` & `[+]` triggers.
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
    onLongClickSource: ((GroupedSource) -> Unit)? = null,
) {
    val activeGroupKey = (mode as? CatalogMode.SourceScope)?.groupKey
    LazyRow(
        modifier = modifier.fillMaxWidth().testTag("pinned-sources-rail"),
        contentPadding = PaddingValues(horizontal = Dimens.l, vertical = 2.dp),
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
                    onLongClick = onLongClickSource?.let { cb -> { cb(group) } },
                )
            }
        }

        item(key = "sources-manager") {
            val label = stringResource(R.string.catalog_tab_sources)
            GlassPill(onClick = onOpenSourcesManager) {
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
                        Icon(Icons.Filled.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = label,
                        modifier = Modifier.widthIn(max = 180.dp),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (railSources.isNotEmpty()) {
            item(key = "quick-add-source") {
                val addLabel = stringResource(R.string.connection_title)
                GlassPill(
                    onClick = onAddSource,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { contentDescription = addLabel },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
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
    val content = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val ringColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
    GlassPill(
        onClick = onClick,
        selected = selected,
        contentColor = content,
        modifier = Modifier
            .activePillRing(selected, ringColor)
            .semantics { this.selected = selected },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Dimens.m, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                modifier = Modifier.widthIn(max = 180.dp),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SourceRailChip(
    group: GroupedSource,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val content = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val ringColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
    val langBadge = if (group.variants.size > 1) shortLanguageCode(group.active.lang) else null
    val cd = if (group.variants.size > 1) {
        "${group.title}, ${langLabel(group.active.lang, single = true)}"
    } else {
        group.title
    }
    GlassPill(
        onClick = onClick,
        selected = selected,
        contentColor = content,
        onLongClick = onLongClick,
        modifier = Modifier
            .activePillRing(selected, ringColor)
            .semantics { contentDescription = cd; this.selected = selected },
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = Dimens.m, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SourceIcon(group.active, size = 20.dp)
            Text(
                text = group.title,
                style = MaterialTheme.typography.labelLarge,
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
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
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

private fun Modifier.activePillRing(selected: Boolean, color: Color): Modifier =
    if (!selected) {
        this
    } else {
        drawWithContent {
            drawContent()
            val stroke = 1.5.dp.toPx()
            val half = stroke / 2f
            val r = (size.height - stroke).coerceAtLeast(0f) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(half, half),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(stroke),
            )
        }
    }

internal fun shortLanguageCode(lang: String): String = when {
    SourceGrouping.isMultiLang(lang) -> "ML"
    lang.equals("other", ignoreCase = true) -> "??"
    else -> lang.replace('_', '-').substringBefore('-').take(2).uppercase(Locale.ROOT)
}
