package app.yomu.feature.dictionary

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassPopupWindow
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.yomu.core.common.AppError
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.UiState
import app.yomu.core.common.runCatchingApp
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.SettingsJson
import app.yomu.core.ui.R as UiR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.BookmarkAnimatedIcon
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.SkeletonBox
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.dictionary.DictionaryRepository
import app.yomu.data.glossary.GlossaryRepository
import app.yomu.data.repository.BookRepositoryImpl
import app.yomu.data.repository.WordRepositoryImpl
import app.yomu.data.translation.TranslationService
import app.yomu.domain.glossary.GlossaryEntry
import app.yomu.domain.glossary.GlossaryIndex
import app.yomu.domain.glossary.GlossaryKind
import app.yomu.domain.model.BookReaderSettings
import app.yomu.domain.model.DictEntry
import app.yomu.domain.model.Locator
import app.yomu.domain.model.LookupResult
import app.yomu.domain.model.Word
import app.yomu.domain.translation.CloudConsentRequest
import app.yomu.domain.translation.CloudConsentRequired
import app.yomu.domain.translation.TextShield
import app.yomu.domain.translation.TranslationPrivacy
import app.yomu.feature.translator.CloudTranslationConsentDialog
import app.yomu.feature.translator.Speaker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LookupRequest(
    val word: String,
    val sentence: String? = null,
    val lang: String? = null,
    val bookId: Long? = null,
    val bookTitle: String? = null,
    val locator: Locator? = null,
)

data class WordLookupUi(
    val request: LookupRequest? = null,
    val result: UiState<LookupResult> = UiState.Loading,
    val translation: String? = null,
    val translating: Boolean = false,
    val translationFrom: String? = null,
    val translationTo: String? = null,
    val translationEngine: String? = null,
    val glossaryEntry: GlossaryEntry? = null,
    val savedId: Long? = null,
    val pendingConsent: CloudConsentRequest? = null,
)

/** Quick lookup used by the reader: offline dictionaries first, then online, plus a short machine translation. */
class WordLookupViewModel(
    private val dict: DictionaryRepository,
    private val words: WordRepositoryImpl,
    private val translation: TranslationService,
    private val settings: AppSettings,
    val speaker: Speaker,
    private val glossary: GlossaryRepository,
    private val books: BookRepositoryImpl,
) : ViewModel() {
    private val _state = MutableStateFlow(WordLookupUi())
    val state: StateFlow<WordLookupUi> = _state
    private var job: Job? = null

    private suspend fun shieldFor(bookId: Long?): TextShield {
        val rules = glossary.shieldRules(bookId)
        val book = bookId?.let { books.getBook(it) }
        val retainHonorifics = book?.readerSettingsJson?.let { raw ->
            runCatching { SettingsJson.decodeFromString(BookReaderSettings.serializer(), raw).retainHonorifics }.getOrDefault(false)
        } ?: false
        return TextShield(rules, retainHonorifics)
    }

    fun lookup(request: LookupRequest) {
        job?.cancel()
        _state.value = WordLookupUi(request = request, translating = true)
        job = viewModelScope.launch(ScreenErrors) {
            // Incognito: no online calls or dictionary history, but on-device ML Kit stays available offline.
            val online = !settings.incognito.get()
            val tr = async {
                try {
                    val shield = shieldFor(request.bookId)
                    translation.translate(
                        request.word,
                        request.lang,
                        null,
                        engineId = if (online) null else "mlkit",
                        shield = shield,
                    )
                } catch (required: CloudConsentRequired) {
                    if (online) _state.update { it.copy(pendingConsent = required.request) }
                    null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
            val gloss = async {
                runCatching {
                    val key = GlossaryIndex.normalize(request.word)
                    val entries = glossary.all()
                    entries.firstOrNull { e ->
                        (e.bookId == request.bookId || e.bookId == null) &&
                            GlossaryIndex.keys(e).contains(key)
                    }
                }.getOrNull()
            }
            val saved = words.find(request.word, request.lang)
            _state.update { it.copy(savedId = saved?.id) }
            val r = runCatchingApp { dict.lookup(request.word, request.lang, allowOnline = online, record = online) }
            _state.update { s ->
                s.copy(
                    result = r.fold({ if (it.entries.isEmpty()) UiState.Empty else UiState.Data(it) }, { UiState.Error(AppError.from(it)) }),
                    glossaryEntry = gloss.await(),
                )
            }
            val t = tr.await()
            val engineName = t?.let { res -> translation.engines.firstOrNull { it.id == res.engineId }?.displayName ?: res.engineId }
            _state.update {
                it.copy(
                    translating = false,
                    translation = t?.translated?.takeIf { x -> !x.equals(request.word, ignoreCase = true) },
                    translationFrom = t?.from ?: request.lang,
                    translationTo = t?.to,
                    translationEngine = engineName,
                )
            }
        }
    }

    /** Teaches the translator a custom glossary translation for this word (book-scoped when inside a book). */
    fun saveToGlossary(customTranslation: String, note: String? = null) {
        val req = _state.value.request ?: return
        val clean = customTranslation.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(ScreenErrors) {
            val existing = _state.value.glossaryEntry
            val now = System.currentTimeMillis()
            val entry = GlossaryIndex.sanitizeEditorEntry(
                GlossaryEntry(
                    id = existing?.id ?: 0L,
                    bookId = existing?.bookId ?: req.bookId,
                    locator = existing?.locator ?: req.locator,
                    term = existing?.term ?: req.word,
                    aliases = existing?.aliases.orEmpty(),
                    kind = existing?.kind ?: GlossaryKind.TERM,
                    note = note?.trim()?.ifBlank { null } ?: existing?.note,
                    translation = clean,
                    createdAt = existing?.createdAt?.takeIf { it > 0 } ?: now,
                    updatedAt = now,
                ),
            )
            val id = glossary.save(entry)
            _state.update {
                it.copy(
                    glossaryEntry = entry.copy(id = id),
                    translation = clean,
                )
            }
        }
    }

    fun speakTranslation() {
        val s = _state.value
        val text = s.translation ?: return
        speaker.speak(text, s.translationTo)
    }

    /** Saves the word with context, or removes it when already saved. Returns true when saved. */
    fun toggleSave() {
        val s = _state.value
        val req = s.request ?: return
        viewModelScope.launch(ScreenErrors) {
            if (s.savedId != null) {
                words.delete(listOf(s.savedId))
                _state.update { it.copy(savedId = null) }
            } else {
                val entry = (s.result as? UiState.Data)?.value?.entries?.firstOrNull()
                val id = words.save(
                    Word(
                        term = (s.result as? UiState.Data)?.value?.matched ?: req.word,
                        lang = req.lang,
                        translation = s.translation,
                        definition = entry?.definitions?.take(3)?.joinToString("; "),
                        context = req.sentence,
                        bookId = req.bookId,
                        bookTitle = req.bookTitle,
                        locator = req.locator,
                    ),
                )
                _state.update { it.copy(savedId = id) }
            }
        }
    }

    fun speak() {
        val req = _state.value.request ?: return
        speaker.speak(req.word, req.lang)
    }

    fun approveConsent(request: CloudConsentRequest, privacy: TranslationPrivacy) {
        val current = _state.value
        val req = current.request ?: return
        if (current.pendingConsent != request) return
        viewModelScope.launch(ScreenErrors) {
            translation.approve(request, privacy)
            _state.update { it.copy(pendingConsent = null) }
            val translated = runCatchingApp {
                val shield = shieldFor(req.bookId)
                translation.translate(req.word, req.lang, null, shield = shield).translated
            }.getOrNull()
            _state.update { s ->
                s.copy(translation = translated?.takeIf { !it.equals(req.word, ignoreCase = true) } ?: s.translation)
            }
        }
    }

    fun dismissConsent() {
        _state.update { it.copy(pendingConsent = null) }
    }
}

private class NearAnchor(private val anchor: Rect?, private val margin: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        if (anchor == null) return IntOffset((windowSize.width - popupContentSize.width) / 2, windowSize.height - popupContentSize.height - margin * 4)
        val x = (anchor.center.x - popupContentSize.width / 2f).toInt().coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val below = anchor.bottom.toInt() + margin
        val y = if (below + popupContentSize.height < windowSize.height - margin) below else (anchor.top.toInt() - popupContentSize.height - margin).coerceAtLeast(margin)
        return IntOffset(x, y)
    }
}

/** Mini dictionary & quick-translation panel shown next to the highlighted word. */
@Composable
fun WordPopup(
    viewModel: WordLookupViewModel,
    anchor: Rect?,
    onDismiss: () -> Unit,
    onTranslate: (String) -> Unit,
    onOpenDictionary: (String) -> Unit,
    onHighlight: (() -> Unit)? = null,
    onSearchWeb: ((String) -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val req = state.request ?: return
    val haptic = rememberHaptic()
    val incognito = LocalIncognito.current
    val provider = remember(anchor) { NearAnchor(anchor, 24) }
    var showTeach by remember(req.word) { mutableStateOf(false) }
    var teachDraft by remember(req.word, state.translation, state.glossaryEntry?.translation) {
        mutableStateOf(state.glossaryEntry?.translation ?: state.translation.orEmpty())
    }
    state.pendingConsent?.let { consent ->
        CloudTranslationConsentDialog(
            request = consent,
            onApprove = { viewModel.approveConsent(consent, it) },
            onDismiss = viewModel::dismissConsent,
        )
    }
    GlassPopupWindow(popupPositionProvider = provider, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        val colors = MaterialTheme.colorScheme
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceContainerHigh,
            border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.28f)),
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = Dimens.m)
                .widthIn(min = 280.dp, max = 384.dp)
                .heightIn(max = 390.dp),
        ) {
            Column(Modifier.padding(top = Dimens.m, bottom = Dimens.xs)) {
                // 1. Clean header: word + phonetic/POS on the left, calm icon actions on the right
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = Dimens.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val matched = (state.result as? UiState.Data)?.value?.matched
                    val first = (state.result as? UiState.Data)?.value?.entries?.firstOrNull()
                    Column(Modifier.weight(1f)) {
                        Text(
                            matched ?: req.word,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sub = listOfNotNull(first?.reading, first?.ipa?.let { "/$it/" }, first?.partOfSpeech).joinToString(" · ")
                        if (sub.isNotBlank()) {
                            Text(
                                sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    GlassIconButton(onClick = viewModel::speak) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeUp,
                            stringResource(R.string.dict_speak),
                            Modifier.size(20.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                    GlassIconButton(onClick = { haptic.perform(); viewModel.toggleSave() }) {
                        BookmarkAnimatedIcon(
                            bookmarked = state.savedId != null,
                            contentDescription = stringResource(if (state.savedId != null) R.string.dict_unsave else R.string.dict_save),
                            tint = if (state.savedId != null) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                    GlassIconButton(onClick = onDismiss) {
                        Icon(
                            ActionIcons.Close,
                            stringResource(UiR.string.close),
                            Modifier.size(20.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }

                // 2. Hero translation directly in typography (no heavy nested purple card)
                if (state.translating || state.translation != null) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = Dimens.xs, bottom = Dimens.s),
                    ) {
                        if (state.translating && state.translation == null) {
                            SkeletonBox(Modifier.fillMaxWidth(0.55f).height(18.dp))
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SelectionContainer(Modifier.weight(1f)) {
                                    Text(
                                        state.translation.orEmpty(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primary,
                                    )
                                }
                                GlassIconButton(
                                    onClick = viewModel::speakTranslation,
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.VolumeUp,
                                        stringResource(R.string.dict_speak),
                                        Modifier.size(18.dp),
                                        tint = colors.primary.copy(alpha = 0.85f),
                                    )
                                }
                            }
                            val meta = buildList {
                                val from = state.translationFrom?.uppercase()
                                val to = state.translationTo?.uppercase()
                                if (from != null && to != null) add("$from → $to")
                                state.translationEngine?.let { add(it) }
                                if (state.glossaryEntry != null) add(stringResource(R.string.dict_tab_glossary))
                            }.joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(
                                    meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // 3. Optional inline Teach term row (compact, no bulky capsule button)
                if (showTeach) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = Dimens.s, bottom = Dimens.s),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        GlassTextField(
                            value = teachDraft,
                            onValueChange = { teachDraft = it },
                            placeholder = { Text(stringResource(R.string.dict_teach_hint)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        GlassIconButton(
                            enabled = teachDraft.isNotBlank(),
                            onClick = {
                                haptic.perform()
                                viewModel.saveToGlossary(teachDraft)
                                showTeach = false
                            },
                        ) {
                            Icon(
                                ActionIcons.Check,
                                stringResource(UiR.string.save),
                                tint = if (teachDraft.isNotBlank()) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.4f),
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = colors.outlineVariant.copy(alpha = 0.25f),
                    modifier = Modifier.padding(horizontal = 18.dp),
                )

                // 4. Scrollable dictionary definitions (clean and uncluttered)
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = Dimens.s),
                ) {
                    when (val r = state.result) {
                        UiState.Loading -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SkeletonBox(Modifier.fillMaxWidth(0.9f).height(14.dp))
                            SkeletonBox(Modifier.fillMaxWidth(0.6f).height(14.dp))
                        }
                        UiState.Empty -> {
                            req.sentence?.takeIf { it.isNotBlank() && it.length > req.word.length + 4 }?.let { sentence ->
                                val accentColor = colors.primary
                                val highlighted = remember(sentence, req.word, accentColor) {
                                    buildAnnotatedString {
                                        val idx = sentence.indexOf(req.word, ignoreCase = true)
                                        if (idx >= 0) {
                                            append(sentence.substring(0, idx))
                                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = accentColor)) {
                                                append(sentence.substring(idx, idx + req.word.length))
                                            }
                                            append(sentence.substring(idx + req.word.length))
                                        } else {
                                            append(sentence)
                                        }
                                    }
                                }
                                Text(
                                    highlighted,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontStyle = FontStyle.Italic,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            } ?: if (state.translation == null && !state.translating) {
                                Text(stringResource(R.string.dict_not_found), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                            } else Unit
                        }
                        is UiState.Error -> Text(app.yomu.core.ui.components.errorMessage(r.error), color = colors.error)
                        is UiState.Data -> r.value.entries.take(3).forEach { EntryBlock(it, compact = true) }
                    }
                }

                HorizontalDivider(
                    color = colors.outlineVariant.copy(alpha = 0.25f),
                    modifier = Modifier.padding(horizontal = 18.dp),
                )

                // 5. Single clean footer bar: primary "Translate" text button + uniform quick-action icons
                val context = LocalContext.current
                var copied by remember(req.word, state.translation) { mutableStateOf(false) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = Dimens.s, end = Dimens.s, top = Dimens.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    YomuTextButton(
                        onClick = { onTranslate(req.sentence?.takeIf { it.length < 600 } ?: req.word) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = Dimens.xs),
                    ) {
                        Icon(Icons.Default.Translate, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            stringResource(R.string.dict_translate),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    GlassIconButton(
                        onClick = {
                            val clipText = state.translation?.let { "${req.word} — $it" } ?: req.word
                            val cm = context.getSystemService(ClipboardManager::class.java)
                            val clip = ClipData.newPlainText(req.word, clipText).apply {
                                if (incognito && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                                }
                            }
                            cm?.setPrimaryClip(clip)
                            haptic.perform()
                            copied = true
                        },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                            stringResource(UiR.string.copy),
                            Modifier.size(18.dp),
                            tint = if (copied) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                    GlassIconButton(
                        onClick = { showTeach = !showTeach },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            Icons.Default.School,
                            stringResource(R.string.dict_teach_term),
                            Modifier.size(18.dp),
                            tint = if (showTeach || state.glossaryEntry != null) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                    if (onHighlight != null) {
                        GlassIconButton(
                            onClick = { haptic.perform(); onHighlight() },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                Icons.Default.BorderColor,
                                stringResource(R.string.dict_highlight),
                                Modifier.size(18.dp),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                    }
                    if (onSearchWeb != null) {
                        GlassIconButton(
                            onClick = { onSearchWeb(req.word) },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                Icons.Default.Search,
                                stringResource(R.string.dict_web_search),
                                Modifier.size(18.dp),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                    }
                    GlassIconButton(
                        onClick = { onOpenDictionary(req.word) },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            stringResource(R.string.dict_more),
                            Modifier.size(18.dp),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** One dictionary entry: part of speech, numbered definitions and examples. */
@Composable
fun EntryBlock(entry: DictEntry, compact: Boolean = false) {
    Column(Modifier.padding(vertical = Dimens.xs)) {
        if (!compact) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(entry.headword, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                val sub = listOfNotNull(entry.reading, entry.ipa?.let { "/$it/" }).joinToString(" ")
                if (sub.isNotBlank()) Text("  $sub", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            entry.partOfSpeech?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary, fontStyle = FontStyle.Italic) }
        } else if (entry.partOfSpeech != null && entry.dictionary.isNotBlank()) {
            Text(entry.dictionary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SelectionContainer {
            Column {
                val defs = if (compact) entry.definitions.take(4) else entry.definitions
                defs.forEachIndexed { i, d ->
                    Text(if (defs.size > 1) "${i + 1}. $d" else d, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
                }
                val ex = if (compact) entry.examples.take(2) else entry.examples
                ex.forEach { e ->
                    Text("— $e", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp, start = 8.dp))
                }
            }
        }
        if (!compact && entry.dictionary.isNotBlank()) {
            Text(entry.dictionary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
