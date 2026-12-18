package app.yomu.feature.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.theme.Dimens
import app.yomu.source.SourceContent

@Composable
internal fun SearchHeading(text: String) {
    Text(
        text, Modifier.padding(start = Dimens.xs, top = Dimens.l, bottom = Dimens.s),
        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
internal fun SearchTypeOptions(selected: SearchFormats, onSelect: (SearchFormats) -> Unit) {
    SearchHeading(stringResource(R.string.search_format_group))
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        (listOf(null) + SourceContent.entries).forEach { type ->
            val excluded = type != null && type in selected.excluded
            val active = if (type == null) selected.allowed == null else type in selected.included || excluded
            val exclusion = stringResource(R.string.search_excluded_state)
            GlassPill(
                onClick = {
                    onSelect(if (type == null) SearchFormats(pins = selected.pins) else selected.toggle(type, false))
                },
                onLongClick = if (type == null) null else ({ onSelect(selected.toggle(type, true)) }),
                modifier = Modifier.semantics {
                    this.selected = active
                    if (excluded) stateDescription = exclusion
                },
                selected = active,
                contentColor = when {
                    excluded -> MaterialTheme.colorScheme.error
                    active -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            ) {
                Text(
                    stringResource(type?.hubLabelRes() ?: R.string.catalog_all),
                    Modifier.padding(horizontal = Dimens.m, vertical = Dimens.xs),
                    style = MaterialTheme.typography.labelLarge,
                    textDecoration = if (excluded) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                )
            }
        }
    }
    Text(stringResource(R.string.search_format_tip), Modifier.padding(start = Dimens.xs),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun SearchRuleTabs(label: Int, neutral: Int, positive: Int, inverse: Int, rule: SearchRule, onChange: (SearchRule) -> Unit) {
    Text(stringResource(label), Modifier.padding(start = Dimens.l, top = Dimens.m, bottom = Dimens.xs),
        style = MaterialTheme.typography.bodyMedium)
    YomuSegmentedTabs(
        tabs = listOf(
            YomuSegmentedTab(SearchRule.OFF.name, stringResource(neutral)),
            YomuSegmentedTab(SearchRule.ON.name, stringResource(positive)),
            YomuSegmentedTab(SearchRule.INVERSE.name, stringResource(inverse)),
        ),
        selectedKey = rule.name, onSelect = { onChange(SearchRule.valueOf(it)) },
        contentPadding = PaddingValues(horizontal = Dimens.m),
    )
}

@Composable
internal fun filterLabels(formats: SearchFormats, results: CatalogResultFilters): List<String> {
    val labels = mutableListOf<String>()
    for (type in SourceContent.entries) {
        if (type in formats.included) labels += stringResource(type.hubLabelRes())
        if (type in formats.excluded) labels += stringResource(R.string.search_excluding, stringResource(type.hubLabelRes()))
    }
    if (formats.pins == SearchRule.ON) labels += stringResource(R.string.catalog_search_pinned_only)
    if (formats.pins == SearchRule.INVERSE) labels += stringResource(R.string.search_unpinned)
    if (results.strictTags) labels += stringResource(R.string.search_strict_tags)
    if (results.hideLibrary) labels += stringResource(R.string.catalog_hide_library)
    if (results.libraryOnly) labels += stringResource(R.string.search_library_only)
    if (results.coversOnly) labels += stringResource(R.string.catalog_with_cover)
    if (results.withoutCover) labels += stringResource(R.string.search_without_cover)
    if (results.alphabetical) labels += stringResource(R.string.search_az)
    if (results.descending) labels += stringResource(R.string.search_za)
    return labels
}

@Composable
internal fun ActiveSearchFilters(
    formats: SearchFormats, results: CatalogResultFilters, onlyMatches: Boolean = false, onClick: () -> Unit,
) {
    val labels = filterLabels(formats, results).toMutableList()
    if (onlyMatches) labels += stringResource(R.string.global_search_only_results)
    if (labels.isEmpty()) return
    val sorting = labels.size == 1 && (results.alphabetical || results.descending)
    val primary = MaterialTheme.colorScheme.primary
    val preview = labels.take(if (labels.take(2).sumOf { it.length } <= 18) 2 else 1)
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
        GlassPill(
            onClick = onClick,
            contentColor = primary,
            modifier = Modifier.semantics { stateDescription = labels.joinToString(", ") },
        ) {
            Row(
                Modifier.padding(horizontal = Dimens.m, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (sorting) Icons.Outlined.SwapVert else Icons.Filled.Tune, null, Modifier.size(16.dp))
                Text(
                    preview.joinToString(" · "), Modifier.weight(1f, fill = false),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge,
                )
                if (labels.size > preview.size) {
                    Text("+${labels.size - preview.size}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
internal fun SearchGroup(label: Int, content: @Composable ColumnScope.() -> Unit) {
    SearchHeading(stringResource(label))
    YomuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = Dimens.xs), content = content)
    }
}

@Composable
internal fun SearchLanguages(summary: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.touch).clickable(onClick = onClick).padding(horizontal = Dimens.l),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        Icon(Icons.Outlined.Translate, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.global_search_languages, summary), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun StrictTagOption(checked: Boolean, onChange: (Boolean) -> Unit) {
    SearchCheck(R.string.search_strict_tags, Icons.Outlined.LocalOffer, checked, R.string.search_strict_tags_hint, onChange)
}

@Composable
internal fun SearchCheck(label: Int, icon: ImageVector, checked: Boolean, hint: Int? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.touch)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = Dimens.l, vertical = Dimens.s),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        Icon(icon, null, Modifier.size(20.dp),
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
            if (hint != null) Text(stringResource(hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        YomuSwitch(checked = checked, onCheckedChange = null)
    }
}
