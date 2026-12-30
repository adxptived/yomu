package app.yomu.feature.catalog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import app.yomu.core.ui.components.YomuFilterChip
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.SheetTitle
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SourceAppearance
import app.yomu.core.datastore.SourceViews
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.YomuSheet
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

internal val LocalSourceView = compositionLocalOf { SourceAppearance() }
internal val LocalShortcutOrder = compositionLocalOf { (0..4).toList() }
internal val shortcutLabels = listOf(
    R.string.connection_card_extensions_title, R.string.ext_repos_tab, R.string.connection_card_opds_title,
    R.string.connection_card_audio_title, R.string.connection_card_local_title,
)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun SourceViewHost(screen: Int, editing: Boolean, dismiss: () -> Unit, content: @Composable () -> Unit) {
    val setting = koinInject<AppSettings>().sourceViews
    val views by setting.flow.collectAsStateWithLifecycle(initialValue = SourceViews())
    val appearance = views.appearance(screen)
    val scope = rememberCoroutineScope()
    fun update(change: (SourceViews) -> SourceViews) {
        scope.launch { setting.update { change(it) } }
    }
    fun edit(change: SourceAppearance.() -> SourceAppearance) = update { current ->
        current.copy(screens = current.screens + (screen to current.appearance(screen).change()))
    }
    CompositionLocalProvider(LocalSourceView provides appearance, LocalShortcutOrder provides views.shortcutOrder()) {
        content()
    }
    if (!editing) return
    YomuSheet(dismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SheetTitle(stringResource(R.string.source_view))
            if (screen == SourceViews.WIZARD) {
                Text(stringResource(R.string.connection_card_opds_title))
                if (appearance.expanded) Text(
                    stringResource(R.string.connection_card_opds_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            YomuSegmentedTabs(
                tabs = listOf(
                    YomuSegmentedTab("compact", stringResource(R.string.source_compact)),
                    YomuSegmentedTab("expanded", stringResource(R.string.source_expanded)),
                ),
                selectedKey = if (appearance.expanded) "expanded" else "compact",
                onSelect = { key -> edit { copy(expanded = key == "expanded") } },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            )
            if (screen == SourceViews.WIZARD) {
                Text(stringResource(R.string.source_view_pin))
                views.shortcutOrder().forEach { id ->
                    YomuTextButton(onClick = { update { it.copy(shortcuts = listOf(id) + (it.shortcutOrder() - id)) } }) {
                        Text("↑  " + stringResource(shortcutLabels[id]))
                    }
                }
            } else {
                if (screen != 2) {
                    Text(
                        stringResource(R.string.workspace_row_details),
                        Modifier.padding(top = 16.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailChip(R.string.source_logo, appearance.logo) { edit { copy(logo = !logo) } }
                        DetailChip(R.string.source_view_language, appearance.language) { edit { copy(language = !language) } }
                        DetailChip(R.string.source_version, appearance.version) { edit { copy(version = !version) } }
                        if (appearance.expanded) {
                            DetailChip(R.string.source_repo, appearance.repository) { edit { copy(repository = !repository) } }
                        }
                    }
                }
                if (screen != 0) {
                    ViewSwitch(if (screen == 2) R.string.workspace_group_type else R.string.source_group, appearance.grouped) {
                        edit { copy(grouped = !grouped) }
                    }
                }
                ViewSwitch(R.string.source_desc, appearance.descending) { edit { copy(descending = !descending) } }
                var advanced by rememberSaveable(screen) { mutableStateOf(false) }
                YomuTextButton(onClick = { advanced = !advanced }) {
                    Text(stringResource(if (advanced) R.string.ext_collapse else R.string.workspace_defaults))
                    Icon(if (advanced) ActionIcons.ChevronDown else ActionIcons.ChevronRight, null)
                }
                if (!advanced) return@Column
                if (views.startTab != screen) {
                    YomuTextButton(onClick = { update { it.copy(startTab = screen) } }) {
                        Text(stringResource(R.string.source_start))
                    }
                }
            }
            YomuTextButton(onClick = { update { it.copy(screens = (0..3).associateWith { appearance }) } }) {
                Text(stringResource(R.string.source_apply))
            }
            YomuTextButton(onClick = {
                update { it.copy(screens = it.screens - screen, shortcuts = if (screen == SourceViews.WIZARD) emptyList() else it.shortcuts) }
            }) { Text(stringResource(R.string.source_reset)) }
            YomuTextButton(onClick = { update { SourceViews() } }) { Text(stringResource(R.string.source_reset_all)) }
        }
    }
}

@Composable
private fun DetailChip(label: Int, selected: Boolean, toggle: () -> Unit) {
    YomuFilterChip(
        selected = selected,
        onClick = toggle,
        label = { Text(stringResource(label)) },
        leadingIcon = { Icon(Icons.Filled.Check, null) },
        showLeadingIconOnlyWhenSelected = true,
    )
}

@Composable
internal fun ViewSwitch(label: Int, checked: Boolean, toggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(checked, role = Role.Switch, onValueChange = { toggle() }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        YomuSwitch(checked, null)
    }
}
