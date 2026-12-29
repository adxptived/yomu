package app.yomu.feature.catalog

import androidx.compose.foundation.layout.Column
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
            Text(stringResource(R.string.source_view), style = MaterialTheme.typography.titleLarge)
            Column(Modifier.heightIn(min = if (appearance.expanded) 88.dp else 56.dp).padding(vertical = 8.dp)) {
                if (screen == SourceViews.WIZARD) {
                    Text(stringResource(R.string.connection_card_opds_title))
                    if (appearance.expanded) Text(
                        stringResource(R.string.connection_card_opds_hint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Text(if (appearance.logo) "◎  Yomu" else "Yomu")
                    val metadata = listOfNotNull(
                        "EN".takeIf { appearance.language },
                        "1.2".takeIf { appearance.version },
                        "example.org".takeIf { appearance.repository && appearance.expanded },
                    ).joinToString(" · ")
                    if (metadata.isNotEmpty()) Text(metadata, style = MaterialTheme.typography.bodySmall)
                }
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
                ViewSwitch(R.string.source_logo, appearance.logo) { edit { copy(logo = !logo) } }
                ViewSwitch(R.string.source_view_language, appearance.language) { edit { copy(language = !language) } }
                ViewSwitch(R.string.source_version, appearance.version) { edit { copy(version = !version) } }
                ViewSwitch(R.string.source_repo, appearance.repository) { edit { copy(repository = !repository) } }
                ViewSwitch(R.string.source_group, appearance.grouped) { edit { copy(grouped = !grouped) } }
                ViewSwitch(R.string.source_desc, appearance.descending) { edit { copy(descending = !descending) } }
                YomuTextButton(onClick = { update { it.copy(startTab = screen) } }, enabled = views.startTab != screen) {
                    Text(stringResource(R.string.source_start))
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
internal fun ViewSwitch(label: Int, checked: Boolean, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f))
        YomuSwitch(checked, { toggle() })
    }
}
