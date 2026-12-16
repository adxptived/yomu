package app.yomu.feature.reader

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.core.ui.components.PreferenceSlider
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.glassFinish
import app.yomu.domain.model.CommonReaderSettings
import app.yomu.domain.model.SearchHit
import app.yomu.domain.reader.TtsVoiceSlots
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import java.util.Locale
import kotlin.math.roundToInt
import app.yomu.core.ui.R as CoreR

/** Full-text search inside the open book with a list of hits; a tap jumps to the hit and highlights it. */
@Composable
internal fun SearchSheet(
    state: SearchState,
    initial: String,
    onSearch: (String) -> Unit,
    onHit: (SearchHit) -> Unit,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val matchesQuery = query.trim() == state.query
    val submit: (String) -> Unit = {
        if (it.isNotBlank()) {
            keyboard?.hide()
            onSearch(it.trim())
        }
    }
    LaunchedEffect(Unit) {
        if (initial.isNotBlank() && initial != state.query) onSearch(initial.trim())
        if (initial.isBlank()) runCatching { focus.requestFocus() }
    }
    YomuSheet(onDismiss = onDismiss) {
        Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { SheetTitle(stringResource(R.string.reader_search)) }
            GlassIconButton(onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(CoreR.string.close)) }
        }
        SearchField(
            query = query,
            onQueryChange = {
                query = it
                if (it.isBlank()) onClear()
            },
            placeholder = stringResource(R.string.reader_search_hint),
            modifier = Modifier.padding(horizontal = 16.dp),
            onSearch = submit,
            focusRequester = focus,
            trailing = {
                if (query.isNotBlank() && !matchesQuery) {
                    GlassIconButton(onClick = { submit(query) }) { Icon(Icons.Default.Search, stringResource(CoreR.string.search)) }
                }
            },
        )
        if (matchesQuery && state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
        if (matchesQuery && state.query.isNotBlank() && (state.done || state.hits.isNotEmpty())) {
            Text(
                pluralStringResource(R.plurals.reader_search_results, state.hits.size, state.hits.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (matchesQuery && state.done && state.hits.isEmpty() && state.query.isNotBlank()) {
            EmptyLine(stringResource(R.string.reader_search_none))
        }
        val highlight = SpanStyle(
            fontWeight = FontWeight.Bold,
            background = MaterialTheme.colorScheme.primaryContainer,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(horizontal = 16.dp)
                .clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f)),
        ) {
            items(if (matchesQuery) state.hits else emptyList(), key = { "${it.chapter}:${it.occurrence}:${it.matchStart}" }) { hit ->
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    overlineContent = {
                        val chapter = hit.chapterTitle ?: stringResource(R.string.reader_chapter_n, hit.chapter + 1)
                        Text(chapter, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    headlineContent = {
                        Text(snippet(hit, highlight), maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    },
                    modifier = Modifier.clickable(role = Role.Button) { onHit(hit) },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * The compact "3 of 12" bar shown on the page after a result is opened: previous, next, the whole list and close.
 * It stays until the reader closes it, changes the query or jumps elsewhere with the slider.
 */
@Composable
internal fun SearchMatchBar(
    state: SearchState,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onList: () -> Unit,
    onClose: () -> Unit,
) {
    val current = state.current ?: return
    // With a single hit, previous/next have no destination. Disable them rather
    // than leaving apparently active controls that silently do nothing.
    val canNavigateMatches = state.hits.size > 1
    Surface(
        shape = CircleShape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.glassFinish(GlassFinishRole.Menu, CircleShape).heightIn(min = 56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(onClick = onPrev, enabled = canNavigateMatches) {
                Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.reader_match_prev))
            }
            Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.reader_match_n_of, (state.active ?: 0) + 1, state.hits.size),
                    style = MaterialTheme.typography.labelLarge,
                )
                current.chapterTitle?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            GlassIconButton(onClick = onNext, enabled = canNavigateMatches) {
                Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.reader_match_next))
            }
            GlassIconButton(onClick = onList) {
                Icon(Icons.AutoMirrored.Filled.FormatListBulleted, stringResource(R.string.reader_match_list))
            }
            GlassIconButton(onClick = onClose) {
                Icon(Icons.Default.Close, stringResource(R.string.reader_match_close))
            }
        }
    }
}

/** Every place the reader jumped from, newest first: one tap returns to it without another search. */
@Composable
internal fun RecentJumpsSheet(history: List<JumpBack>, onOpen: (JumpBack) -> Unit, onDismiss: () -> Unit) {
    YomuSheet(onDismiss = onDismiss) {
        Row(Modifier.fillMaxWidth().padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { SheetTitle(stringResource(R.string.reader_recent_jumps)) }
            GlassIconButton(onClick = onDismiss) { Icon(Icons.Default.Close, stringResource(CoreR.string.close)) }
        }
        if (history.isEmpty()) {
            EmptyLine(stringResource(R.string.reader_recent_jumps_empty))
        } else {
            Text(
                stringResource(R.string.reader_recent_jumps_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(horizontal = 16.dp)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f)),
            ) {
                items(history) { jump ->
                    val place = jump.locator
                    val chapter = place.chapterTitle?.takeIf { it.isNotBlank() }
                    val page = stringResource(R.string.reader_page_n, jump.page)
                    PreferenceItem(
                        title = chapter ?: page,
                        summary = if (chapter == null) null else page,
                        icon = Icons.Outlined.History,
                        onClick = { onOpen(jump) },
                        trailing = {
                            Text(
                                stringResource(R.string.reader_progress_percent, (place.totalProgression * 100).toInt().coerceIn(0, 100)),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun snippet(hit: SearchHit, style: SpanStyle): AnnotatedString = buildAnnotatedString {
    val s = hit.snippet
    val start = hit.matchStart.coerceIn(0, s.length)
    val end = (hit.matchStart + hit.matchLength).coerceIn(start, s.length)
    append(s.substring(0, start))
    withStyle(style) { append(s.substring(start, end)) }
    append(s.substring(end))
}

/** Read aloud controls: play / pause / stop, speed, pitch, voice and sleep timer. */
@Composable
internal fun TtsSheet(vm: ReaderViewModel, common: CommonReaderSettings, onDismiss: () -> Unit) {
    val active by vm.ttsActive.collectAsStateWithLifecycle()
    val playing by vm.tts.playing.collectAsStateWithLifecycle()
    val timer by vm.sleepTimer.collectAsStateWithLifecycle()
    val remaining by vm.sleepRemainingMs.collectAsStateWithLifecycle()
    val languageVoices by vm.ttsLanguageVoices.collectAsStateWithLifecycle()
    val activeLang = remember(vm.currentTtsLanguage()) { TtsVoiceSlots.normalizeLanguage(vm.currentTtsLanguage()) }
    val slotVoices = languageVoices[activeLang].orEmpty()
    val context = LocalContext.current
    var voicesOpen by remember { mutableStateOf(false) }
    var rulesOpen by remember { mutableStateOf(false) }
    if (rulesOpen) {
        TtsRulesSheet(vm, onDismiss = { rulesOpen = false })
        return
    }
    YomuSheet(onDismiss = onDismiss) {
        SheetTitle(stringResource(R.string.reader_tts))
        TextButton(onClick = { rulesOpen = true }) { Text(stringResource(R.string.tts_rules)) }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val isPlaying = active && playing
            GlassIconButton(
                onClick = { when { !active -> vm.startTts(); playing -> vm.pauseTts(); else -> vm.resumeTts() } },
                modifier = Modifier.size(72.dp),
            ) {
                Icon(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    stringResource(if (isPlaying) R.string.tts_pause else R.string.tts_play),
                    Modifier.size(36.dp),
                )
            }
            GlassIconButton(onClick = vm::stopTts, enabled = active, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.Stop, stringResource(R.string.tts_stop))
            }
        }
        PreferenceSlider(
            title = stringResource(R.string.tts_speed),
            value = common.ttsSpeed,
            range = 0.5f..2.5f,
            onValueChange = { v -> vm.updateCommon { it.copy(ttsSpeed = (v * 10).roundToInt() / 10f) } },
            valueLabel = { String.format(Locale.getDefault(), "%.1f×", it) },
            steps = 19,
        )
        PreferenceSlider(
            title = stringResource(R.string.tts_pitch),
            value = common.ttsPitch,
            range = 0.5f..2f,
            onValueChange = { v -> vm.updateCommon { it.copy(ttsPitch = (v * 10).roundToInt() / 10f) } },
            valueLabel = { String.format(Locale.getDefault(), "%.1f", it) },
            steps = 14,
        )
        val voiceSummary = slotVoices.firstOrNull()?.let { primary ->
            if (slotVoices.size > 1) "$activeLang: $primary (+${slotVoices.size - 1})" else "$activeLang: $primary"
        } ?: common.ttsVoice ?: stringResource(R.string.tts_voice_default)
        PreferenceItem(
            title = stringResource(R.string.tts_voice),
            summary = voiceSummary,
            icon = Icons.Outlined.RecordVoiceOver,
            onClick = { voicesOpen = true },
        )
        PreferenceItem(
            title = stringResource(R.string.tts_install_voices),
            summary = stringResource(R.string.tts_install_voices_summary),
            icon = Icons.Default.Download,
            onClick = { openTtsVoiceInstall(context) },
        )
        PreferenceItem(
            title = stringResource(R.string.tts_sample),
            summary = stringResource(R.string.tts_sample_summary),
            icon = Icons.Default.PlayArrow,
            enabled = !active,
            onClick = vm::previewTts,
        )
        Text(
            stringResource(R.string.tts_sleep),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SleepTimer.entries.forEach { t ->
                YomuFilterChip(selected = timer == t, onClick = { vm.setSleepTimer(t) }, label = { Text(sleepLabel(t)) })
            }
        }
        remaining?.let { ms ->
            val totalSec = (ms / 1000).coerceAtLeast(0)
            Text(
                stringResource(R.string.tts_remaining, "%d:%02d".format(totalSec / 60, totalSec % 60)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
    if (voicesOpen) {
        TtsLanguageVoicesDialog(
            activeLanguage = activeLang,
            slots = languageVoices,
            loadVoices = vm::allTtsVoices,
            onSelectPrimary = vm::selectLanguageVoice,
            onToggleFallback = vm::toggleLanguageFallbackVoice,
            onInstallData = { openTtsVoiceInstall(context) },
            onDismiss = { voicesOpen = false },
        )
    }
}

@Composable
private fun TtsLanguageVoicesDialog(
    activeLanguage: String,
    slots: Map<String, List<String>>,
    loadVoices: suspend () -> List<Voice>,
    onSelectPrimary: (String, String?) -> Unit,
    onToggleFallback: (String, String) -> Unit,
    onInstallData: () -> Unit,
    onDismiss: () -> Unit,
) {
    var allVoices by remember { mutableStateOf<List<Voice>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selectedLang by remember(activeLanguage) { mutableStateOf(activeLanguage) }
    LaunchedEffect(Unit) {
        allVoices = loadVoices()
        loading = false
    }
    val languages = remember(activeLanguage, allVoices) {
        buildList {
            add(activeLanguage)
            allVoices.map { TtsVoiceSlots.normalizeLanguage(it.locale.language) }
                .filter { it != TtsVoiceSlots.DEFAULT_LANGUAGE && it !in this }
                .sorted()
                .forEach(::add)
        }
    }
    val voicesForLang = remember(selectedLang, allVoices) {
        allVoices.filter {
            selectedLang == TtsVoiceSlots.DEFAULT_LANGUAGE ||
                TtsVoiceSlots.normalizeLanguage(it.locale.language) == selectedLang
        }
    }
    val configured = slots[selectedLang].orEmpty()
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tts_voice)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    languages.forEach { code ->
                        val label = Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).ifBlank { code }
                        YomuFilterChip(
                            selected = selectedLang == code,
                            onClick = { selectedLang = code },
                            label = { Text(label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                when {
                    loading -> Text(stringResource(R.string.tts_voices_loading), style = MaterialTheme.typography.bodyMedium)
                    voicesForLang.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.tts_voices_none), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = onInstallData) { Text(stringResource(R.string.tts_install_voices)) }
                    }
                    else -> app.yomu.core.ui.components.YomuCard(Modifier.fillMaxWidth()) {
                        val rowColors = ListItemDefaults.colors(containerColor = Color.Transparent)
                        ListItem(
                            colors = rowColors,
                            headlineContent = { Text(stringResource(R.string.tts_voice_default)) },
                            trailingContent = {
                                if (configured.isEmpty()) Text("✓", color = MaterialTheme.colorScheme.primary)
                            },
                            modifier = Modifier.clickable(role = Role.Button) { onSelectPrimary(selectedLang, null) },
                        )
                        voicesForLang.forEach { voice ->
                            app.yomu.core.ui.components.SheetRowDivider()
                            val isPrimary = configured.firstOrNull() == voice.name
                            val inSlot = voice.name in configured
                            ListItem(
                                colors = rowColors,
                                headlineContent = { Text(voiceLabel(voice), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                supportingContent = if (isPrimary) {
                                    { Text(stringResource(R.string.tts_voice_primary), color = MaterialTheme.colorScheme.primary) }
                                } else null,
                                trailingContent = {
                                    YomuCheckbox(
                                        checked = inSlot,
                                        onCheckedChange = { onToggleFallback(selectedLang, voice.name) },
                                    )
                                },
                                modifier = Modifier.clickable(role = Role.Button) { onSelectPrimary(selectedLang, voice.name) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { GlassButton(accent = true, onClick = onInstallData) { Text(stringResource(R.string.tts_install_voices)) } },
        dismissButton = { YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(CoreR.string.close)) } },
    )
}

private fun openTtsVoiceInstall(context: Context) {
    val installIntent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(installIntent) }.isFailure) {
        val settingsIntent = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(settingsIntent) }
    }
}

private fun voiceLabel(v: Voice): String {
    val quality = if (v.isNetworkConnectionRequired) " ☁" else ""
    return "${v.locale.getDisplayName(Locale.getDefault())} · ${v.name}$quality"
}

@Composable
private fun sleepLabel(t: SleepTimer): String = when (t) {
    SleepTimer.OFF -> stringResource(R.string.tts_sleep_off)
    SleepTimer.END_OF_CHAPTER -> stringResource(R.string.tts_sleep_chapter)
    else -> stringResource(R.string.tts_sleep_min, t.minutes)
}

/** Footnote content shown in a popup instead of jumping to the end of the chapter. */
@Composable
internal fun FootnoteDialog(html: String, onDismiss: () -> Unit) {
    val text = remember(html) { runCatching { AnnotatedString.fromHtml(html) }.getOrElse { AnnotatedString(html) } }
    YomuDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null) },
        title = { Text(stringResource(R.string.reader_footnote)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
        },
        confirmButton = { YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(CoreR.string.close)) } },
    )
}

/** Full-screen illustration viewer with pinch zoom, double tap and panning. */
@Composable
internal fun ImageViewerDialog(model: Any, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            ZoomableAsyncImage(
                model = model,
                contentDescription = stringResource(R.string.reader_image),
                modifier = Modifier.fillMaxSize(),
            )
            GlassIconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
                Icon(Icons.Default.Close, stringResource(CoreR.string.close), tint = Color.White)
            }
        }
    }
}

/** Asked when a PDF is protected with a password. */
@Composable
internal fun PasswordDialog(onSubmit: (String) -> Unit, onDismiss: () -> Unit) {
    var value by rememberSaveable { mutableStateOf("") }
    var visible by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    YomuDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Lock, null) },
        title = { Text(stringResource(R.string.reader_password_title)) },
        text = {
            Column {
                Text(stringResource(R.string.reader_password_text), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                GlassTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(stringResource(R.string.reader_password_hint)) },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (value.isNotEmpty()) onSubmit(value) }),
                    trailingIcon = {
                        GlassIconButton(onClick = { visible = !visible }) {
                            Icon(
                                if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                stringResource(if (visible) R.string.reader_password_hide else R.string.reader_password_show),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = { GlassButton(accent = true, onClick = { onSubmit(value) }, enabled = value.isNotEmpty()) { Text(stringResource(R.string.reader_open)) } },
        dismissButton = { YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) } },
    )
}

/** Shown once when the last page of a book is reached. */
@Composable
internal fun FinishedDialog(onBack: () -> Unit, onDismiss: () -> Unit) {
    YomuDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Celebration, null) },
        title = { Text(stringResource(R.string.reader_finished_title)) },
        text = { Text(stringResource(R.string.reader_finished_text)) },
        confirmButton = { GlassButton(accent = true, onClick = onBack) { Text(stringResource(R.string.reader_finished_back)) } },
        dismissButton = { YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.reader_finished_stay)) } },
    )
}

@Composable
private fun EmptyLine(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
