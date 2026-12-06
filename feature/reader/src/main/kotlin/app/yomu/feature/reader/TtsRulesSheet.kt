package app.yomu.feature.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SettingsJson
import app.yomu.domain.reader.TtsRule
import app.yomu.domain.reader.TtsRules
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import app.yomu.core.ui.R as CoreR

private val RuleList = ListSerializer(TtsRule.serializer())

internal fun decodeTtsRules(raw: String): List<TtsRule> =
    runCatching { SettingsJson.decodeFromString(RuleList, raw) }.getOrDefault(emptyList())

@Composable
internal fun TtsRulesSheet(vm: ReaderViewModel, onDismiss: () -> Unit) {
    val active by vm.ttsActive.collectAsStateWithLifecycle()
    TtsRulesDialog(
        settings = vm.settings,
        allowSample = !active,
        onSample = { vm.tts.speakSample(it) },
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TtsRulesDialog(
    settings: AppSettings,
    allowSample: Boolean,
    onSample: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf<Int?>(null) }
    BasicAlertDialog(onDismissRequest = { if (editing != null) editing = null else onDismiss() }) {
        TtsRulesPanel(
            settings = settings,
            allowSample = allowSample,
            onSample = onSample,
            onDismiss = onDismiss,
            editing = editing,
            onEditingChange = { editing = it },
        )
    }
}

@Composable
fun TtsRulesPanel(
    settings: AppSettings,
    allowSample: Boolean,
    onSample: (String) -> Unit,
    onDismiss: () -> Unit,
    editing: Int? = null,
    onEditingChange: ((Int?) -> Unit)? = null,
) {
    var skip by remember { mutableStateOf(false) }
    var internalEditing by remember { mutableStateOf<Int?>(null) }
    val index = if (onEditingChange != null) editing else internalEditing
    val setEditing: (Int?) -> Unit = onEditingChange ?: { internalEditing = it }
    val pref = if (skip) settings.ttsSkipRulesJson else settings.ttsPronunciationRulesJson
    val raw by pref.flow.collectAsStateWithLifecycle(initialValue = "[]")
    val rules = remember(raw) { decodeTtsRules(raw) }
    val scope = rememberCoroutineScope()
    var rule by remember(index, skip) {
        mutableStateOf(
            if (index != null) rules.getOrNull(index)?.copy(isSkip = skip) ?: TtsRule("", isSkip = skip)
            else TtsRule("", isSkip = skip),
        )
    }
    val valid = remember(rule.pattern, rule.wholeWord, rule.caseSensitive) { TtsRules.isValid(rule) }

    Surface(
        shape = AlertDialogDefaults.shape,
        color = AlertDialogDefaults.containerColor,
        tonalElevation = AlertDialogDefaults.TonalElevation,
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                stringResource(
                    if (index == null) R.string.tts_rules
                    else if (rule.isSkip) R.string.tts_rules_skip
                    else R.string.tts_rules_pronunciation,
                ),
                style = MaterialTheme.typography.headlineSmall,
                color = AlertDialogDefaults.titleContentColor,
            )
            if (index == null) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!skip, { skip = false }, label = { Text(stringResource(R.string.tts_rules_pronunciation)) })
                        FilterChip(skip, { skip = true }, label = { Text(stringResource(R.string.tts_rules_skip)) })
                    }
                    if (rules.isEmpty()) Text(stringResource(R.string.tts_rules_empty))
                    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                        rules.forEachIndexed { i, item ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { setEditing(i) }, modifier = Modifier.weight(1f)) {
                                    Text(if (skip) item.pattern else "${item.pattern} → ${item.replacement}", maxLines = 2)
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        pref.update { current -> SettingsJson.encodeToString(RuleList, decodeTtsRules(current).filterIndexed { j, _ -> i != j }) }
                                    }
                                }) { Text(stringResource(R.string.tts_rules_remove)) }
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        rule.pattern,
                        { rule = rule.copy(pattern = it) },
                        singleLine = true,
                        label = { Text(stringResource(R.string.tts_rules_pattern)) },
                        isError = rule.pattern.isNotBlank() && !valid,
                        supportingText = { Text(stringResource(if (rule.pattern.isNotBlank() && !valid) R.string.tts_rules_invalid else R.string.tts_rules_regex_hint)) },
                    )
                    if (!rule.isSkip) {
                        OutlinedTextField(
                            rule.replacement,
                            { rule = rule.copy(replacement = it) },
                            singleLine = true,
                            label = { Text(stringResource(R.string.tts_rules_replacement)) },
                        )
                    }
                    RuleOption(R.string.tts_rules_whole_word, rule.wholeWord) { rule = rule.copy(wholeWord = it) }
                    RuleOption(R.string.tts_rules_case_sensitive, rule.caseSensitive) { rule = rule.copy(caseSensitive = it) }
                    RuleOption(R.string.tts_rules_enabled, rule.enabled) { rule = rule.copy(enabled = it) }
                    if (!rule.isSkip) {
                        TextButton(enabled = allowSample && valid && rule.replacement.isNotBlank(), onClick = { onSample(rule.replacement) }) {
                            Text(stringResource(R.string.tts_rules_test))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { if (index != null) setEditing(null) else onDismiss() }) {
                    Text(stringResource(if (index != null) CoreR.string.cancel else CoreR.string.close))
                }
                if (index == null) {
                    TextButton(onClick = { setEditing(-1) }) { Text(stringResource(R.string.tts_rules_add)) }
                } else {
                    TextButton(
                        onClick = {
                            val saved = rule
                            scope.launch {
                                pref.update { current ->
                                    val mutable = decodeTtsRules(current).toMutableList()
                                    if (index in mutable.indices) mutable[index] = saved else mutable.add(saved)
                                    SettingsJson.encodeToString(RuleList, mutable)
                                }
                                setEditing(null)
                            }
                        },
                        enabled = valid,
                    ) { Text(stringResource(CoreR.string.save)) }
                }
            }
        }
    }
}

@Composable
private fun RuleOption(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = null)
        Text(stringResource(label))
    }
}
