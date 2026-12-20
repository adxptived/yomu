package app.yomu.feature.catalog

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassPress
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.isDarkScheme
import app.yomu.domain.catalog.SourceGrouping
import java.util.Locale

/**
 * Persistent horizontal quick-access strip under the catalog header:
 * `[All]` (Source Hub) -> pinned or recent [GroupedSource] pills -> `[+]`.
 */
@Composable
internal fun PinnedSourcesRail(
    mode: CatalogMode,
    railSources: List<GroupedSource>,
    onSelectAll: () -> Unit,
    onSelectSource: (GroupedSource) -> Unit,
    onAddSource: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClickSource: ((GroupedSource) -> Unit)? = null,
) {
    val activeGroupKey = (mode as? CatalogMode.SourceScope)?.groupKey
    val listState = rememberLazyListState()
    val reduceMotion = LocalReduceMotion.current

    LaunchedEffect(activeGroupKey, railSources) {
        val targetIndex = if (activeGroupKey == null) {
            0
        } else {
            val sourceIdx = railSources.indexOfFirst { it.groupKey == activeGroupKey }
            if (sourceIdx >= 0) sourceIdx + 1 else return@LaunchedEffect
        }
        val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == targetIndex }
        if (!visible) {
            if (reduceMotion) listState.scrollToItem(targetIndex)
            else listState.animateScrollToItem(targetIndex)
        }
    }

    val fadeStart = listState.canScrollBackward
    val fadeEnd = listState.canScrollForward

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
        LazyRow(
            state = listState,
            modifier = modifier
                .fillMaxWidth()
                .testTag("pinned-sources-rail")
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    if (fadeStart || fadeEnd) {
                        val edgePx = 16.dp.toPx()
                        val w = size.width.coerceAtLeast(1f)
                        val startStop = (edgePx / w).coerceIn(0f, 0.25f)
                        val endStop = (1f - startStop).coerceIn(0.75f, 1f)
                        val brush = Brush.horizontalGradient(
                            0f to if (fadeStart) Color.Transparent else Color.Black,
                            startStop to Color.Black,
                            endStop to Color.Black,
                            1f to if (fadeEnd) Color.Transparent else Color.Black,
                        )
                        drawRect(brush = brush, blendMode = BlendMode.DstIn)
                    }
                },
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
                        icon = ActionIcons.Add,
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

            if (railSources.isNotEmpty()) {
                item(key = "quick-add-source") {
                    val addLabel = stringResource(R.string.connection_title)
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .glassPress(interaction)
                            .glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred)
                            .clickable(interaction, LocalIndication.current, role = Role.Button, onClick = onAddSource)
                            .semantics { contentDescription = addLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            ActionIcons.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RailPillSurface(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    content: @Composable (contentColor: Color) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val source = remember { MutableInteractionSource() }
    val fillColor by animateColorAsState(
        targetValue = if (selected) {
            scheme.primaryContainer.copy(alpha = if (dark) 0.56f else 0.78f)
        } else {
            Color.Transparent
        },
        animationSpec = motionSpec(),
        label = "rail-pill-fill",
    )
    val rimColor by animateColorAsState(
        targetValue = if (selected) {
            scheme.primary.copy(alpha = if (dark) 0.58f else 0.48f)
        } else {
            Color.Transparent
        },
        animationSpec = motionSpec(),
        label = "rail-pill-rim",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        animationSpec = motionSpec(),
        label = "rail-pill-content",
    )
    val clickMod = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = source,
            indication = LocalIndication.current,
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(source, LocalIndication.current, role = Role.Button, onClick = onClick)
    }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .glassPress(source)
            .glassFinish(GlassFinishRole.Search, CircleShape, GlassBackdrop.AlreadyBlurred)
            .background(fillColor)
            .then(
                if (selected || rimColor.alpha > 0f) {
                    Modifier.border(BorderStroke(1.dp, rimColor), CircleShape)
                } else {
                    Modifier
                },
            )
            .then(clickMod),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content(contentColor)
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
    RailPillSurface(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.semantics { this.selected = selected },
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
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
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
    val scheme = MaterialTheme.colorScheme
    val langBadge = if (group.variants.size > 1) shortLanguageCode(group.active.lang) else null
    val cd = if (group.variants.size > 1) {
        "${group.title}, ${langLabel(group.active.lang, single = true)}"
    } else {
        group.title
    }
    RailPillSurface(
        selected = selected,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier.semantics { contentDescription = cd; this.selected = selected },
    ) { contentColor ->
        Row(
            modifier = Modifier.padding(start = 8.dp, end = Dimens.m, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val iconShape = RoundedCornerShape(6.dp)
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(iconShape)
                    .border(
                        width = 0.5.dp,
                        color = scheme.onSurface.copy(alpha = if (selected) 0.22f else 0.12f),
                        shape = iconShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                SourceIcon(group.active, size = 20.dp)
            }
            Text(
                text = group.title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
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
                                contentColor.copy(alpha = 0.14f)
                            } else {
                                scheme.onSurface.copy(alpha = 0.09f)
                            },
                        )
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = langBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp,
                        ),
                        color = contentColor,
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
