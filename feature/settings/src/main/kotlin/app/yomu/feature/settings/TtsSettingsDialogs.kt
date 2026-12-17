package app.yomu.feature.settings

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SettingsJson
import app.yomu.core.ui.R as CoreR
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.domain.reader.TtsRule
import app.yomu.domain.reader.TtsRules
import app.yomu.domain.reader.TtsVoiceSlots
import java.util.Locale
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer

private val SettingsTtsRuleList = ListSerializer(TtsRule.serializer())

internal fun decodeSettingsTtsRules(raw: String): List<TtsRule> =
    runCatching { SettingsJson.decodeFromString(SettingsTtsRuleList, raw) }.getOrDefault(emptyList())

internal fun openSystemTtsVoiceInstall(context: Context) {
    val installIntent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(installIntent) }.isFailure) {
        val settingsIntent = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(settingsIntent) }
    }
}

@Composable
internal fun SettingsTtsRulesDialog(settings: AppSettings, onDismiss: () -> Unit) {
    var skip by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Int?>(null) }
    val pref = if (skip) settings.ttsSkipRulesJson else settings.ttsPronunciationRulesJson
    val raw by pref.flow.collectAsStateWithLifecycle(initialValue = "[]")
    val rules = remember(raw) { decodeSettingsTtsRules(raw) }
    val scope = rememberCoroutineScope()
    val index = editing
    var rule by remember(index, skip) {
        mutableStateOf(
            if (index != null) rules.getOrNull(index)?.copy(isSkip = skip) ?: TtsRule("", isSkip = skip)
            else TtsRule("", isSkip = skip),
        )
    }
    val valid = remember(rule.pattern, rule.wholeWord, rule.caseSensitive) { TtsRules.isValid(rule) }

    YomuDialog(
        onDismissRequest = { if (index != null) editing = null else onDismiss() },
        title = {
            Text(
                stringResource(
                    if (index == null) R.string.set_tts_rules
                    else if (rule.isSkip) R.string.set_tts_rules_skip
                    else R.string.set_tts_rules_pronunciation,
                ),
            )
        },
        text = {
            if (index == null) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        YomuFilterChip(!skip, { skip = false }, label = { Text(stringResource(R.string.set_tts_rules_pronunciation)) })
                        YomuFilterChip(skip, { skip = true }, label = { Text(stringResource(R.string.set_tts_rules_skip)) })
                    }
                    if (rules.isEmpty()) Text(stringResource(R.string.set_tts_rules_empty))
                    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                        rules.forEachIndexed { i, item ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { editing = i }, modifier = Modifier.weight(1f)) {
                                    Text(if (skip) item.pattern else "${item.pattern} → ${item.replacement}", maxLines = 2)
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        pref.update { current ->
                                            SettingsJson.encodeToString(
                                                SettingsTtsRuleList,
                                                decodeSettingsTtsRules(current).filterIndexed { j, _ -> i != j },
                                            )
                                        }
                                    }
                                }) { Text(stringResource(R.string.set_tts_rules_remove)) }
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    GlassTextField(
                        value = rule.pattern,
                        onValueChange = { rule = rule.copy(pattern = it) },
                        label = { Text(stringResource(R.string.set_tts_rules_pattern)) },
                        isError = rule.pattern.isNotBlank() && !valid,
                        supportingText = {
                            Text(stringResource(if (rule.pattern.isNotBlank() && !valid) R.string.set_tts_rules_invalid else R.string.set_tts_rules_regex_hint))
                        },
                    )
                    if (!rule.isSkip) {
                        GlassTextField(
                            value = rule.replacement,
                            onValueChange = { rule = rule.copy(replacement = it) },
                            label = { Text(stringResource(R.string.set_tts_rules_replacement)) },
                        )
                    }
                    SettingsTtsRuleCheck(R.string.set_tts_rules_whole_word, rule.wholeWord) { rule = rule.copy(wholeWord = it) }
                    SettingsTtsRuleCheck(R.string.set_tts_rules_case_sensitive, rule.caseSensitive) { rule = rule.copy(caseSensitive = it) }
                    SettingsTtsRuleCheck(R.string.set_tts_rules_enabled, rule.enabled) { rule = rule.copy(enabled = it) }
                }
            }
        },
        confirmButton = {
            if (index == null) {
                GlassButton(accent = true, onClick = { editing = -1 }) { Text(stringResource(R.string.set_tts_rules_add)) }
            } else {
                GlassButton(
                    accent = true,
                    onClick = {
                        val saved = rule
                        scope.launch {
                            pref.update { current ->
                                val mutable = decodeSettingsTtsRules(current).toMutableList()
                                if (index in mutable.indices) mutable[index] = saved else mutable.add(saved)
                                SettingsJson.encodeToString(SettingsTtsRuleList, mutable)
                            }
                            editing = null
                        }
                    },
                    enabled = valid,
                ) { Text(stringResource(CoreR.string.save)) }
            }
        },
        dismissButton = {
            YomuSecondaryButton(onClick = { if (index != null) editing = null else onDismiss() }) {
                Text(stringResource(if (index != null) CoreR.string.cancel else CoreR.string.close))
            }
        },
    )
}

@Composable
private fun SettingsTtsRuleCheck(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        YomuCheckbox(checked, onCheckedChange = null)
        Text(stringResource(label))
    }
}

@Composable
internal fun SettingsTtsVoicesDialog(settings: AppSettings, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val raw by settings.ttsLanguageVoicesJson.flow.collectAsStateWithLifecycle(initialValue = "{}")
    val slots = remember(raw) { TtsVoiceSlots.decode(raw) }
    val defaultLang = remember { TtsVoiceSlots.normalizeLanguage(Locale.getDefault().language) }
    var allVoices by remember { mutableStateOf<List<Voice>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        val appContext = context.applicationContext
        engine = TextToSpeech(appContext) { status ->
            val list = if (status == TextToSpeech.SUCCESS) {
                runCatching {
                    engine?.voices.orEmpty().sortedWith(compareBy({ it.locale.language }, { it.name }))
                }.getOrDefault(emptyList())
            } else emptyList()
            allVoices = list
            loading = false
        }
        onDispose {
            runCatching { engine.shutdown() }
        }
    }

    val languages = remember(defaultLang, slots, allVoices) {
        buildList {
            add(defaultLang)
            (slots.keys + allVoices.map { TtsVoiceSlots.normalizeLanguage(it.locale.language) })
                .filter { it != TtsVoiceSlots.DEFAULT_LANGUAGE && it !in this }
                .sorted()
                .forEach(::add)
        }
    }
    var selectedLang by remember(defaultLang) { mutableStateOf(defaultLang) }
    val voicesForLang = remember(selectedLang, allVoices) {
        allVoices.filter {
            selectedLang == TtsVoiceSlots.DEFAULT_LANGUAGE ||
                TtsVoiceSlots.normalizeLanguage(it.locale.language) == selectedLang
        }
    }
    val configured = slots[selectedLang].orEmpty()

    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_tts_voices)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    languages.forEach { code ->
                        val label = Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).ifBlank { code }
                        YomuFilterChip(selected = selectedLang == code, onClick = { selectedLang = code }, label = { Text(label) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                when {
                    loading -> Text(stringResource(R.string.set_tts_voices_loading), style = MaterialTheme.typography.bodyMedium)
                    voicesForLang.isEmpty() -> Text(stringResource(R.string.set_tts_voices_none), style = MaterialTheme.typography.bodyMedium)
                    else -> {
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.set_tts_voice_default)) },
                            trailingContent = { if (configured.isEmpty()) Text("✓", color = MaterialTheme.colorScheme.primary) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable {
                                scope.launch {
                                    settings.ttsLanguageVoicesJson.update { cur ->
                                        TtsVoiceSlots.encode(TtsVoiceSlots.selectVoice(TtsVoiceSlots.decode(cur), selectedLang, null))
                                    }
                                }
                            },
                        )
                        voicesForLang.forEach { voice ->
                            val isPrimary = configured.firstOrNull() == voice.name
                            val inSlot = voice.name in configured
                            val networkTag = if (voice.isNetworkConnectionRequired) " ☁" else ""
                            ListItem(
                                headlineContent = {
                                    Text(
                                        "${voice.locale.getDisplayName(Locale.getDefault())} · ${voice.name}$networkTag",
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = if (isPrimary) {
                                    { Text(stringResource(R.string.set_tts_voice_primary), color = MaterialTheme.colorScheme.primary) }
                                } else null,
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                trailingContent = {
                                    YomuCheckbox(
                                        checked = inSlot,
                                        onCheckedChange = {
                                            scope.launch {
                                                settings.ttsLanguageVoicesJson.update { cur ->
                                                    TtsVoiceSlots.encode(
                                                        TtsVoiceSlots.toggleVoice(TtsVoiceSlots.decode(cur), selectedLang, voice.name),
                                                    )
                                                }
                                            }
                                        },
                                    )
                                },
                                modifier = Modifier.clickable {
                                    scope.launch {
                                        settings.ttsLanguageVoicesJson.update { cur ->
                                            TtsVoiceSlots.encode(
                                                TtsVoiceSlots.selectVoice(TtsVoiceSlots.decode(cur), selectedLang, voice.name),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            GlassButton(accent = true, onClick = { openSystemTtsVoiceInstall(context) }) { Text(stringResource(R.string.set_tts_install)) }
        },
        dismissButton = { YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(CoreR.string.close)) } },
    )
}
