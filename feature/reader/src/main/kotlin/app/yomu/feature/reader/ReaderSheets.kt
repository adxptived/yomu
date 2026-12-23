package app.yomu.feature.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SheetEmptyState
import app.yomu.core.ui.components.SheetListCard
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuOptions
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.yomuTabTransition
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.model.Bookmark
import app.yomu.domain.model.Highlight
import app.yomu.domain.model.Locator
import app.yomu.domain.model.TocItem
import app.yomu.core.ui.R as CoreR

@Composable
internal fun TocSheet(
    toc: List<TocItem>,
    currentChapter: Int,
    bookmarks: List<Bookmark>,
    highlights: List<Highlight>,
    onToc: (TocItem) -> Unit,
    onLocator: (Locator) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onOpenAll: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    YomuSheet(onDismiss = onDismiss) {
        // Keep each scroll anchor while AnimatedContent disposes the outgoing list.
        val currentIndex = remember(toc, currentChapter) {
            toc.indexOfLast { it.chapter <= currentChapter }.coerceAtLeast(0)
        }
        val contents = rememberLazyListState(initialFirstVisibleItemIndex = (currentIndex - 3).coerceAtLeast(0))
        val matches = rememberLazyListState()
        val bookmarkList = rememberLazyListState()
        val highlightList = rememberLazyListState()
        LaunchedEffect(query) {
            if (query.isNotBlank()) matches.scrollToItem(0)
        }
        // Capture the anchor before the outgoing tab is resized to the incoming viewport.
        var anchor by remember { mutableStateOf<Pair<Int, Int>?>(null) }
        YomuOptions(
            labels = listOf(
                stringResource(R.string.reader_toc),
                stringResource(R.string.reader_bookmarks_n, bookmarks.size),
                stringResource(R.string.reader_highlights_n, highlights.size),
            ),
            selectedIndex = tab,
            onSelect = { next ->
                val list = if (query.isBlank()) contents else matches
                if (tab == 0 && next != 0) {
                    anchor = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
                } else if (tab != 0 && next == 0) {
                    anchor?.let { (index, offset) -> list.requestScrollToItem(index, offset) }
                }
                tab = next
            },
            modifier = Modifier.padding(horizontal = Dimens.l),
        )
        ExpandVisibility(visible = tab == 0 && toc.size >= 12) {
            // A book with hundreds of sections needs the same find-by-title as the title screen's chapter list.
            SearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.reader_toc_search),
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
            )
        }
        val maxSheetHeight by animateDpAsState(
            targetValue = if (toc.size >= 12) 448.dp else 560.dp,
            animationSpec = motionSpec(tween(YomuMotion.EXPAND_MS, easing = GlassEase)),
            label = "toc-sheet-height",
        )
        val reduce = LocalReduceMotion.current
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val shiftPx = with(LocalDensity.current) { 14.dp.roundToPx() }
        SheetListCard(
            Modifier.weight(1f, fill = false)
                .heightIn(min = 200.dp, max = maxSheetHeight),
        ) {
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.fillMaxWidth(),
                transitionSpec = { yomuTabTransition(targetState >= initialState, rtl, reduce, shiftPx) },
                label = "toc-sheet-tabs",
            ) { activeTab ->
                when (activeTab) {
                    0 -> if (toc.isEmpty()) {
                        SheetEmpty(Icons.AutoMirrored.Filled.FormatListBulleted, stringResource(R.string.reader_toc_empty))
                    } else {
                        val shown = remember(toc, query) {
                            if (query.isBlank()) {
                                toc.indices.toList()
                            } else {
                                toc.indices.filter { toc[it].title.contains(query.trim(), ignoreCase = true) }
                            }
                        }
                        val listState = if (query.isBlank()) contents else matches
                        if (shown.isEmpty()) {
                            SheetEmpty(Icons.AutoMirrored.Filled.FormatListBulleted, stringResource(R.string.reader_toc_search_none))
                        } else {
                            LazyColumn(state = listState) {
                                items(shown.size) { at ->
                                    val item = toc[shown[at]]
                                    val current = shown[at] == currentIndex
                                    val marks = bookmarks.count { it.locator.chapter == item.chapter }
                                    val colors = MaterialTheme.colorScheme
                                    val root = item.level == 0
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clip(MaterialTheme.shapes.medium)
                                            .semantics { selected = current }
                                            .clickable(role = Role.Button) { onToc(item) }
                                            .heightIn(min = 56.dp)
                                            .drawBehind {
                                                val x = if (layoutDirection == LayoutDirection.Ltr) 21.dp.toPx() else size.width - 21.dp.toPx()
                                                val point = Offset(x, center.y)
                                                val line = colors.onSurface.copy(alpha = 0.13f)
                                                val radius = (if (current) 8 else if (root) 5 else 3).dp.toPx()
                                                if (at > 0) drawLine(line, Offset(x, 0f), point.copy(y = center.y - radius), 1.dp.toPx())
                                                if (at < shown.lastIndex) drawLine(line, point.copy(y = center.y + radius), Offset(x, size.height), 1.dp.toPx())
                                                if (current) drawCircle(colors.primary.copy(alpha = 0.18f), 11.dp.toPx(), point)
                                                drawCircle(
                                                    when {
                                                        current -> colors.primary
                                                        root -> colors.onSurfaceVariant
                                                        else -> colors.onSurfaceVariant.copy(alpha = 0.5f)
                                                    },
                                                    if (current) 5.dp.toPx() else radius,
                                                    point,
                                                )
                                            }
                                            .padding(start = 42.dp, end = Dimens.l, top = Dimens.xs, bottom = Dimens.xs),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            item.title.ifBlank { stringResource(R.string.reader_chapter_n, item.chapter + 1) },
                                            Modifier.weight(1f),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (current || root) FontWeight.SemiBold else FontWeight.Normal,
                                            color = when {
                                                current -> colors.primary
                                                root -> colors.onSurface
                                                else -> colors.onSurfaceVariant
                                            },
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        )
                                        if (current) {
                                            Text(
                                                stringResource(R.string.reader_map_here),
                                                Modifier.padding(start = Dimens.s)
                                                    .background(colors.primary.copy(alpha = 0.12f), CircleShape)
                                                    .padding(horizontal = Dimens.s, vertical = Dimens.xs),
                                                color = colors.primary,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                        if (marks > 0) {
                                            GlassIconButton(onClick = { tab = 1 }) {
                                                Icon(Icons.Outlined.Bookmarks, stringResource(R.string.reader_bookmarks_n, marks))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> if (bookmarks.isEmpty()) {
                        SheetEmpty(Icons.Outlined.Bookmarks, stringResource(R.string.reader_bookmarks_empty))
                    } else {
                        LazyColumn(state = bookmarkList) {
                            itemsIndexed(bookmarks, key = { _, b -> b.id }) { idx, b ->
                                if (idx > 0) SheetRowDivider()
                                ListItem(
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    headlineContent = { Text(b.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = {
                                        Text(listOfNotNull(b.locator.chapterTitle, "${(b.locator.totalProgression * 100).toInt()}%").joinToString(" · "))
                                    },
                                    trailingContent = {
                                        GlassIconButton(onClick = { onDeleteBookmark(b) }) { Icon(ActionIcons.Delete, stringResource(CoreR.string.delete)) }
                                    },
                                    modifier = Modifier.clickable(role = Role.Button) { onLocator(b.locator) },
                                )
                            }
                        }
                    }
                    else -> if (highlights.isEmpty()) {
                        SheetEmpty(Icons.Outlined.BorderColor, stringResource(R.string.reader_highlights_empty))
                    } else {
                        LazyColumn(state = highlightList) {
                            itemsIndexed(highlights, key = { _, h -> h.id }) { idx, h ->
                                if (idx > 0) SheetRowDivider()
                                ListItem(
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    leadingContent = { Box(Modifier.size(14.dp).background(Color(h.color.argb), CircleShape)) },
                                    headlineContent = { Text(h.text, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = h.note?.takeIf { it.isNotBlank() }?.let { n -> { Text(n, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
                                    modifier = Modifier.clickable(role = Role.Button) { onLocator(h.locator) },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (onOpenAll != null && tab != 0) {
            YomuSecondaryButton(
                onClick = onOpenAll,
                modifier = Modifier.align(Alignment.End).padding(horizontal = Dimens.l, vertical = Dimens.xs),
            ) {
                Icon(Icons.Outlined.Bookmarks, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.reader_all_annotations))
            }
        }
    }
}

@Composable
private fun SheetEmpty(icon: ImageVector, text: String) {
    SheetEmptyState(icon = icon, message = text)
}
