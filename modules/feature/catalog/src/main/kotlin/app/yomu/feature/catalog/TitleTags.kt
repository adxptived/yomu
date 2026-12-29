package app.yomu.feature.catalog

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import app.yomu.core.ui.components.FilterActionOverlay
import dev.chrisbanes.haze.hazeSource
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassButton
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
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
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.LocalSheetDismiss
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.glassAccent
import app.yomu.core.ui.components.glassAccentContentColor
import app.yomu.core.ui.components.glassCardPress
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.glassIndication
import app.yomu.core.ui.theme.Dimens
import java.util.Locale
import app.yomu.core.ui.R as CoreR

private val tagWhitespace = Regex("[\\s\\p{Z}]+")
private val tagHorizontalPadding = 12.dp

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
    favorites: Set<String> = emptySet(),
    onFavorite: ((String) -> Unit)? = null,
    onSearchTags: ((Set<String>) -> Unit)? = null,
    modifier: Modifier = Modifier.padding(horizontal = Dimens.l),
) {
    val normalized = remember(tags) { normalizeTitleTags(tags) }
    if (normalized.isEmpty()) return
    var showAll by rememberSaveable { mutableStateOf(false) }
    var firstTag by rememberSaveable { mutableStateOf<String?>(null) }
    val saved = remember(favorites) { favorites.mapTo(hashSetOf(), ::favoriteId) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.title_tags), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (onSearchTags != null) {
                YomuTextButton(onClick = { firstTag = null; showAll = true }) {
                    Icon(ActionIcons.Search, null, Modifier.size(18.dp))
                    Text(pluralStringResource(R.plurals.title_tags_all, normalized.size, normalized.size), Modifier.padding(start = Dimens.s))
                }
            }
        }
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
                                saved = favoriteId(tag) in saved,
                                onClick = if (onSearchTags != null) {
                                    { firstTag = tag; showAll = true }
                                } else onTagClick?.let { cb -> { cb(tag) } },
                                onLongClick = if (onFavorite != null) {
                                    { onFavorite(tag) }
                                } else null,
                            )
                        }
                    }
                }
                if (preview.overflow && onSearchTags == null) {
                    YomuTextButton(onClick = { showAll = true }, modifier = Modifier.heightIn(min = Dimens.touch)) {
                        Text(pluralStringResource(R.plurals.title_tags_all, normalized.size, normalized.size))
                    }
                }
            }
        }
    }
    if (showAll) TitleTagsSheet(
        normalized, onDismiss = { showAll = false }, onTagClick = onTagClick,
        favorites = favorites, onFavorite = onFavorite, onSearchTags = onSearchTags, firstTag = firstTag,
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CompactTag(
    text: String,
    saved: Boolean,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val shape = CircleShape
    val interaction = remember { MutableInteractionSource() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = app.yomu.core.ui.components.rememberHaptic()
    val favoritedMsg = stringResource(app.yomu.core.ui.R.string.tag_favorited)
    val unfavoritedMsg = stringResource(app.yomu.core.ui.R.string.tag_unfavorited)
    val textColor = if (saved) glassAccentContentColor() else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .glassCardPress(interaction)
            .clip(shape)
            .then(
                if (saved) Modifier.glassAccent(shape)
                else Modifier.glassFinish(GlassFinishRole.Search, shape),
            )
            .combinedClickable(
                interactionSource = interaction,
                indication = glassIndication(),
                role = Role.Button,
                onClick = { onClick?.invoke() },
                onLongClick = {
                    haptic.perform()
                    if (onLongClick != null) {
                        onLongClick()
                        android.widget.Toast.makeText(
                            context,
                            if (saved) unfavoritedMsg else favoritedMsg,
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        app.yomu.core.ui.components.copyText(context, text, text)
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = tagHorizontalPadding, vertical = 8.dp),
        )
    }
}

@Composable
private fun TitleTagsSheet(
    tags: List<String>,
    onDismiss: () -> Unit,
    firstTag: String?,
    onTagClick: ((String) -> Unit)? = null,
    favorites: Set<String> = emptySet(),
    onFavorite: ((String) -> Unit)? = null,
    onSearchTags: ((Set<String>) -> Unit)? = null,
) {
    var selection by rememberSaveable { mutableStateOf(setOfNotNull(firstTag?.let(::tagKey))) }
    val saved = remember(favorites) { favorites.mapTo(hashSetOf(), ::favoriteId) }
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(tags, query) { tags.filter { it.contains(query.trim(), ignoreCase = true) } }
    YomuSheet(onDismiss = onDismiss, skipPartial = true) {
        val close = LocalSheetDismiss.current ?: onDismiss
        Column(Modifier.fillMaxHeight(0.85f), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            Row(Modifier.fillMaxWidth().padding(start = Dimens.xl, end = Dimens.s), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    pluralStringResource(R.plurals.title_tags_all, tags.size, tags.size),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                GlassIconButton(onClick = close) { Icon(ActionIcons.Close, stringResource(CoreR.string.close)) }
            }
            if (onSearchTags != null) {
                Text(stringResource(R.string.tag_select_hint), Modifier.padding(horizontal = Dimens.l),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.title_tags_search),
                modifier = Modifier.padding(horizontal = Dimens.l),
            )
            FilterActionOverlay(
                modifier = Modifier.weight(1f),
                action = { backdrop ->
                    if (onSearchTags != null) {
                        GlassButton(
                            onClick = { onDismiss(); onSearchTags(selection) },
                            modifier = Modifier.fillMaxWidth(),
                            accent = true, enabled = selection.isNotEmpty(),
                            backdrop = backdrop,
                        ) {
                            Icon(ActionIcons.Search, null, Modifier.size(20.dp))
                            Text(stringResource(R.string.tag_search_count, selection.size), Modifier.padding(start = Dimens.s))
                        }
                    }
                },
            ) { bottom, backdrop ->
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().hazeSource(backdrop),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = bottom),
                ) {
                    if (filtered.isEmpty()) item {
                        Text(stringResource(R.string.title_tags_empty), modifier = Modifier.padding(Dimens.xl))
                    }
                    items(filtered, key = { it }) { tag ->
                        val key = tagKey(tag)
                        TagChoice(
                            label = tag,
                            active = key in selection,
                            excluded = false,
                            saved = favoriteId(key) in saved,
                            onClick = {
                                if (onSearchTags != null) {
                                    selection = if (key in selection) selection - key else selection + key
                                } else if (onTagClick != null) {
                                    close()
                                    onTagClick(tag)
                                }
                            },
                            onFavorite = onFavorite?.let { toggle -> { toggle(key) } },
                        )
                    }
                }
            }
        }
    }
}
