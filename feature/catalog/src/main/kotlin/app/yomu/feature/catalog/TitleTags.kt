package app.yomu.feature.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.LocalSheetDismiss
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.theme.Dimens
import java.util.Locale
import app.yomu.core.ui.R as CoreR

private val tagWhitespace = Regex("[\\s\\p{Z}]+")
private val tagHorizontalPadding = 8.dp

internal fun normalizeTitleTags(tags: List<String>): List<String> = tags
    .map { it.replace(tagWhitespace, " ").trim() }
    .filter { it.isNotEmpty() }
    .distinctBy { it.lowercase(Locale.ROOT) }

internal data class TagPreview(val rows: List<IntRange>, val overflow: Boolean)

/** Packs a prefix into two rows. An oversized label takes one row on its own and is ellipsized. */
internal fun tagPreview(count: Int, maxWidth: Int, gap: Int, widthOf: (Int) -> Int): TagPreview {
    val rows = mutableListOf<IntRange>()
    var start = 0
    var used = 0
    var truncated = false
    for (index in 0 until count) {
        val natural = widthOf(index)
        val width = natural.coerceAtMost(maxWidth)
        if (index > start && used + gap + width > maxWidth) {
            rows += start until index
            if (rows.size == 2) return TagPreview(rows, overflow = true)
            start = index
            used = 0
        }
        truncated = truncated || natural > maxWidth
        used += width + if (index > start) gap else 0
    }
    if (start < count) rows += start until count
    return TagPreview(rows, overflow = truncated)
}

@Composable
fun TitleTags(
    tags: List<String>,
    onTagClick: ((String) -> Unit)? = null,
) {
    val normalized = remember(tags) { normalizeTitleTags(tags) }
    if (normalized.isEmpty()) return
    var showAll by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        Text(stringResource(R.string.title_tags), style = MaterialTheme.typography.titleMedium)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val measurer = rememberTextMeasurer()
            val style = MaterialTheme.typography.labelMedium
            val density = LocalDensity.current
            val width = constraints.maxWidth
            val preview = remember(normalized, width, density, style, measurer) {
                with(density) {
                    tagPreview(normalized.size, width, Dimens.xs.roundToPx()) { index ->
                        measurer.measure(normalized[index], style = style, softWrap = false, maxLines = 1).size.width +
                            tagHorizontalPadding.roundToPx() * 2
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                preview.rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                        row.forEach { idx ->
                            val tag = normalized[idx]
                            CompactTag(
                                text = tag,
                                onClick = onTagClick?.let { cb -> { cb(tag) } },
                            )
                        }
                    }
                }
                if (preview.overflow) {
                    TextButton(onClick = { showAll = true }, modifier = Modifier.heightIn(min = Dimens.touch)) {
                        Text(pluralStringResource(R.plurals.title_tags_all, normalized.size, normalized.size))
                    }
                }
            }
        }
    }
    if (showAll) TitleTagsSheet(normalized, onDismiss = { showAll = false }, onTagClick = onTagClick)
}

@Composable
private fun CompactTag(
    text: String,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(6.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = if (onClick != null) {
            Modifier.clip(shape).clickable(role = Role.Button, onClick = onClick)
        } else {
            Modifier
        },
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = tagHorizontalPadding, vertical = 4.dp),
        )
    }
}

@Composable
private fun TitleTagsSheet(
    tags: List<String>,
    onDismiss: () -> Unit,
    onTagClick: ((String) -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(tags, query) { tags.filter { it.contains(query.trim(), ignoreCase = true) } }
    YomuSheet(onDismiss = onDismiss, skipPartial = true) {
        val close = LocalSheetDismiss.current ?: onDismiss
        Column(Modifier.fillMaxHeight(0.9f), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            Row(Modifier.fillMaxWidth().padding(start = Dimens.xl, end = Dimens.s), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    pluralStringResource(R.plurals.title_tags_all, tags.size, tags.size),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                GlassIconButton(onClick = close) { Icon(Icons.Filled.Close, stringResource(CoreR.string.close)) }
            }
            SearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.title_tags_search),
                modifier = Modifier.padding(horizontal = Dimens.l),
            )
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                if (filtered.isEmpty()) item {
                    Text(stringResource(R.string.title_tags_empty), modifier = Modifier.padding(Dimens.xl))
                }
                items(filtered, key = { it }) { tag ->
                    Text(
                        tag,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (onTagClick != null) {
                                    Modifier.clickable(role = Role.Button) {
                                        close()
                                        onTagClick(tag)
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = Dimens.xl, vertical = Dimens.s),
                    )
                }
            }
        }
    }
}
