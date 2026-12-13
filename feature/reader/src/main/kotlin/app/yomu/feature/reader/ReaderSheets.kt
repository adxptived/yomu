package app.yomu.feature.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.YomuMotion
import app.yomu.core.ui.components.YomuOptions
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.glassSelection
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.yomuTabTransition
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
        YomuOptions(
            labels = listOf(
                stringResource(R.string.reader_toc),
                stringResource(R.string.reader_bookmarks_n, bookmarks.size),
                stringResource(R.string.reader_highlights_n, highlights.size),
            ),
            selectedIndex = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        ExpandVisibility(visible = tab == 0 && toc.size >= 12) {
            // A book with hundreds of sections needs the same find-by-title as the title screen's chapter list.
            SearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.reader_toc_search),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        val maxSheetHeight by animateDpAsState(
            targetValue = if (tab == 0 && toc.size >= 12) 460.dp else 560.dp,
            animationSpec = motionSpec(tween(YomuMotion.EXPAND_MS, easing = GlassEase)),
            label = "toc-sheet-height",
        )
        val reduce = LocalReduceMotion.current
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val shiftPx = with(LocalDensity.current) { 14.dp.roundToPx() }
        Box(
            Modifier.fillMaxWidth().weight(1f, fill = false)
                .heightIn(min = 200.dp, max = maxSheetHeight)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f)),
        ) {
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.fillMaxWidth(),
                transitionSpec = { yomuTabTransition(targetState >= initialState, rtl, reduce, shiftPx) },
                label = "toc-sheet-tabs",
            ) { activeTab ->
                when (activeTab) {
                    0 -> if (toc.isEmpty()) {
                        SheetEmpty(stringResource(R.string.reader_toc_empty))
                    } else {
                        val currentIndex = toc.indexOfLast { it.chapter <= currentChapter }.coerceAtLeast(0)
                        val shown = remember(toc, query) {
                            if (query.isBlank()) {
                                toc.indices.toList()
                            } else {
                                toc.indices.filter { toc[it].title.contains(query.trim(), ignoreCase = true) }
                            }
                        }
                        val listState =
                            rememberLazyListState(initialFirstVisibleItemIndex = (currentIndex - 3).coerceAtLeast(0))
                        LaunchedEffect(query) { if (query.isNotBlank()) listState.scrollToItem(0) }
                        if (shown.isEmpty()) {
                            SheetEmpty(stringResource(R.string.reader_toc_search_none))
                        } else {
                            LazyColumn(state = listState) {
                                items(shown.size) { at ->
                                    val i = shown[at]
                                    val item = toc[i]
                                    val current = i == currentIndex
                                    val marks = bookmarks.count { it.locator.chapter == item.chapter }
                                    ListItem(
                                        colors = ListItemDefaults.colors(
                                            containerColor = if (current) MaterialTheme.colorScheme.glassSelection() else Color.Transparent,
                                        ),
                                        headlineContent = {
                                            Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                                                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                        },
                                        supportingContent = if (current) {
                                            { Text(stringResource(R.string.reader_map_here), style = MaterialTheme.typography.labelSmall) }
                                        } else {
                                            null
                                        },
                                        trailingContent = if (marks > 0) {
                                            {
                                                // The mark opens the bookmark list, where the quoted place can be read before jumping.
                                                GlassIconButton(onClick = { tab = 1 }) {
                                                    Icon(
                                                        Icons.Outlined.Bookmarks,
                                                        stringResource(R.string.reader_bookmarks_n, marks),
                                                        tint = MaterialTheme.colorScheme.tertiary,
                                                    )
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        modifier = Modifier.clip(MaterialTheme.shapes.large).semantics { selected = current }
                                            .clickable { onToc(item) }.padding(start = (item.level * 16).dp),
                                    )
                                }
                            }
                        }
                    }
                    1 -> if (bookmarks.isEmpty()) {
                        SheetEmpty(stringResource(R.string.reader_bookmarks_empty))
                    } else {
                        LazyColumn {
                            items(bookmarks, key = { it.id }) { b ->
                                ListItem(
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    headlineContent = { Text(b.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = {
                                        Text(listOfNotNull(b.locator.chapterTitle, "${(b.locator.totalProgression * 100).toInt()}%").joinToString(" · "))
                                    },
                                    trailingContent = {
                                        GlassIconButton(onClick = { onDeleteBookmark(b) }) { Icon(Icons.Outlined.Delete, stringResource(CoreR.string.delete)) }
                                    },
                                    modifier = Modifier.clickable { onLocator(b.locator) },
                                )
                            }
                        }
                    }
                    else -> if (highlights.isEmpty()) {
                        SheetEmpty(stringResource(R.string.reader_highlights_empty))
                    } else {
                        LazyColumn {
                            items(highlights, key = { it.id }) { h ->
                                ListItem(
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    leadingContent = { Box(Modifier.size(14.dp).background(Color(h.color.argb), CircleShape)) },
                                    headlineContent = { Text(h.text, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = h.note?.takeIf { it.isNotBlank() }?.let { n -> { Text(n, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
                                    modifier = Modifier.clickable { onLocator(h.locator) },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (onOpenAll != null && tab != 0) {
            TextButton(onClick = onOpenAll, modifier = Modifier.align(Alignment.End).padding(8.dp)) {
                Icon(Icons.Outlined.Bookmarks, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.reader_all_annotations))
            }
        }
    }
}

@Composable
private fun SheetEmpty(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
