package app.yomu.feature.catalog

import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.YomuStarOutline
import app.yomu.core.ui.components.YomuStar
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import app.yomu.core.common.ScreenErrors
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.stateIn
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.catalog.GenreMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal fun tagKey(value: String): String {
    val name = GenreMatcher.tagName(value).trim()
    return GenreMatcher.findGenre(name)?.key ?: name
}

internal fun favoriteId(value: String) = GenreMatcher.normalize(tagKey(value))

internal fun toggleFavoriteTag(current: Set<String>, value: String): Set<String> {
    val key = tagKey(value)
    if (key.isBlank()) return current
    val existing = current.firstOrNull { favoriteId(it) == favoriteId(key) }
    return if (existing == null) current + key else current - existing
}

internal class TagFavorites(private val settings: AppSettings, private val scope: CoroutineScope) {
    val tags = settings.favoriteSearchTags.stateIn(scope)

    fun toggle(key: String) {
        scope.launch(ScreenErrors) {
            settings.favoriteSearchTags.update { toggleFavoriteTag(it, key) }
        }
    }
}

@Composable
internal fun TagChoice(
    label: String,
    active: Boolean,
    excluded: Boolean,
    saved: Boolean,
    onClick: () -> Unit,
    onFavorite: (() -> Unit)?,
    onExclude: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().combinedClickable(
            role = Role.Checkbox,
            onClick = onClick,
            onLongClickLabel = if (onExclude == null) null else stringResource(R.string.tags_exclude),
            onLongClick = onExclude,
        ).semantics { selected = active }.padding(start = Dimens.l, end = Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        Icon(
            when {
                excluded -> Icons.Filled.Block
                active -> Icons.Filled.CheckCircle
                else -> Icons.Filled.RadioButtonUnchecked
            },
            if (excluded) stringResource(R.string.tags_exclude) else null,
            tint = when {
                excluded -> colors.error
                active -> colors.primary
                else -> colors.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp),
        )
        Text(label, Modifier.weight(1f).padding(vertical = Dimens.m), style = MaterialTheme.typography.bodyLarge)
        if (onFavorite != null) {
            GlassIconButton(onClick = onFavorite, modifier = Modifier.size(36.dp)) {
                Icon(
                    if (saved) YomuStar else YomuStarOutline,
                    stringResource(if (saved) R.string.tag_unsave else R.string.tag_save, label),
                    modifier = Modifier.size(19.dp),
                    tint = if (saved) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.78f),
                )
            }
        }
    }
}

@Composable
internal fun SelectedTagsSheet(
    selected: Set<String>,
    favorites: Set<String>,
    showFavorites: Boolean,
    onToggle: (String) -> Unit,
    onExclude: (String) -> Unit,
    onFavorite: ((String) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val russian = isRussianLocale()
    val tags = if (showFavorites) (selected + favorites).distinctBy(::favoriteId) else selected.toList()
    val saved = favorites.mapTo(hashSetOf(), ::favoriteId)
    YomuSheet(onDismiss = onDismiss) {
        Row(Modifier.padding(horizontal = Dimens.l), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (showFavorites) R.string.tag_favorites else R.string.tag_selected),
                Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
            )
            GlassIconButton(onClick = onDismiss) {
                Icon(ActionIcons.Close, stringResource(app.yomu.core.ui.R.string.close))
            }
        }
        if (tags.isEmpty()) {
            Text(stringResource(R.string.tag_no_favorites), Modifier.padding(Dimens.l))
        } else {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
                items(tags, key = { it }) { tag ->
                    val name = tagKey(tag)
                    val match = selectedTag(name, selected)
                    TagChoice(
                        label = GenreMatcher.displayName(name, russian),
                        active = match != null,
                        excluded = match?.let(GenreMatcher::isExcluded) == true,
                        saved = favoriteId(name) in saved,
                        onClick = { onToggle(match ?: name) },
                        onFavorite = onFavorite?.let { toggle -> { toggle(name) } },
                        onExclude = { onExclude(match ?: name) },
                    )
                }
            }
        }
    }
}
