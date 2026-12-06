package app.yomu.feature.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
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
    var skip by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Int?>(null) }
    val active by vm.ttsActive.collectAsStateWithLifecycle()
    val pref = if (skip) vm.settings.ttsSkipRulesJson else vm.settings.ttsPronunciationRulesJson
    val raw by pref.flow.collectAsStateWithLifecycle(initialValue = "[]")
    val rules = remember(raw) { decodeTtsRules(raw) }
    val scope = rememberCoroutineScope()
    val index = editing
    if (index != null) {
        TtsRuleEditor(
            initial = rules.getOrNull(index)?.copy(isSkip = skip) ?: TtsRule("", isSkip = skip),
            allowSample = !active,
            onSample = { vm.tts.speakSample(it) },
            onSave = { rule ->
                scope.launch {
                    pref.update { current ->
                        val mutable = decodeTtsRules(current).toMutableList()
                        if (index in mutable.indices) mutable[index] = rule else mutable.add(rule)
                        SettingsJson.encodeToString(RuleList, mutable)
                    }
                    editing = null
                }
            },
            onDismiss = { editing = null },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tts_rules)) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!skip, { skip = false }, label = { Text(stringResource(R.string.tts_rules_pronunciation)) })
                    FilterChip(skip, { skip = true }, label = { Text(stringResource(R.string.tts_rules_skip)) })
                }
                if (rules.isEmpty()) Text(stringResource(R.string.tts_rules_empty))
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    rules.forEachIndexed { i, rule ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { editing = i }, modifier = Modifier.weight(1f)) {
                                Text(if (skip) rule.pattern else "${rule.pattern} → ${rule.replacement}", maxLines = 2)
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
        },
        confirmButton = { TextButton(onClick = { editing = -1 }) { Text(stringResource(R.string.tts_rules_add)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CoreR.string.close)) } },
    )
}

@Composable
private fun TtsRuleEditor(
    initial: TtsRule,
    allowSample: Boolean,
    onSample: (String) -> Unit,
    onSave: (TtsRule) -> Unit,
    onDismiss: () -> Unit,
) {
    var rule by remember(initial) { mutableStateOf(initial) }
    val valid = remember(rule.pattern, rule.wholeWord, rule.caseSensitive) { TtsRules.isValid(rule) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (rule.isSkip) R.string.tts_rules_skip else R.string.tts_rules_pronunciation)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(rule.pattern, { rule = rule.copy(pattern = it) }, singleLine = true,
                    label = { Text(stringResource(R.string.tts_rules_pattern)) }, isError = rule.pattern.isNotBlank() && !valid,
                    supportingText = { Text(stringResource(if (rule.pattern.isNotBlank() && !valid) R.string.tts_rules_invalid else R.string.tts_rules_regex_hint)) })
                if (!rule.isSkip) {
                    OutlinedTextField(rule.replacement, { rule = rule.copy(replacement = it) }, singleLine = true,
                        label = { Text(stringResource(R.string.tts_rules_replacement)) })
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
        },
        confirmButton = { TextButton(onClick = { onSave(rule) }, enabled = valid) { Text(stringResource(CoreR.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) } },
    )
}

@Composable
private fun RuleOption(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = null)
        Text(stringResource(label))
    }
}
