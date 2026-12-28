package app.yomu.feature.translator

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.Share
import app.yomu.core.common.UiState
import app.yomu.core.ui.R as UiR
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.BookmarkAnimatedIcon
import app.yomu.core.ui.components.CopyIconButton
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.SkeletonBox
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.turnOnChange
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.translation.CommonLanguages
import app.yomu.domain.translation.TranslationException

/**
 * Bottom sheet with the translation of [text]: pinned language bar, scrollable source/result,
 * pinned action bar and edge-to-edge engine selector.
 * [onSaveWord] receives (term, translation, sourceLanguage).
 */
@Composable
fun TranslationSheet(
    viewModel: TranslationViewModel,
    text: String,
    sourceLang: String? = null,
    bookId: Long? = null,
    retainHonorifics: Boolean = false,
    onDismiss: () -> Unit,
    onSaveWord: ((String, String, String?) -> Unit)? = null,
    onOpenPacks: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val incognito = LocalIncognito.current
    var sourceExpanded by remember(text) { mutableStateOf(false) }
    var editingSource by remember(text) { mutableStateOf(text.isBlank()) }
    var draftSource by remember(text) { mutableStateOf(text.trim()) }
    var showContextPanel by remember { mutableStateOf(false) }
    var contextDraft by remember(state.contextNote) { mutableStateOf(state.contextNote) }
    var showTeachPanel by remember { mutableStateOf(false) }
    var teachTermDraft by remember(text) { mutableStateOf(if (text.trim().length <= 48) text.trim() else "") }
    var teachTranslationDraft by remember(text) { mutableStateOf("") }

    LaunchedEffect(text, bookId, retainHonorifics) {
        if (text != state.source || bookId != state.bookId || retainHonorifics != state.retainHonorifics) {
            draftSource = text.trim()
            viewModel.start(text, sourceLang, bookId, retainHonorifics)
        }
    }
    state.consent?.let { request ->
        CloudTranslationConsentDialog(
            request = request,
            onApprove = { viewModel.approveCloud(request, it) },
            onDismiss = viewModel::declineCloud,
            onDownloadOffline = if (state.engineId == null) viewModel::downloadModels else null,
        )
    }
    YomuSheet(onDismiss = { viewModel.speaker.stop(); onDismiss() }) {
        val reduceMotion = LocalReduceMotion.current
        val scrollState = rememberScrollState()
        val density = LocalDensity.current
        var topBarHeight by remember { mutableStateOf(56.dp) }
        var bottomBarHeight by remember { mutableStateOf(116.dp) }

        LaunchedEffect(showContextPanel, showTeachPanel) {
            if (showContextPanel || showTeachPanel) {
                kotlinx.coroutines.delay(50)
                if (reduceMotion) scrollState.scrollTo(scrollState.maxValue)
                else scrollState.animateScrollTo(scrollState.maxValue)
            }
        }

        Box(Modifier.fillMaxWidth().heightIn(min = 280.dp, max = 560.dp)) {
            // Scrollable content flows under transparent top & bottom glass bars with soft edge fade (DESIGN.md)
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val topFadePx = (topBarHeight + 12.dp).toPx().coerceAtMost(size.height * 0.35f)
                        val bottomFadePx = (bottomBarHeight + 12.dp).toPx().coerceAtMost(size.height * 0.35f)
                        if (size.height > 0f) {
                            val topStop = (topBarHeight.toPx() / size.height).coerceIn(0f, 0.3f)
                            val topEnd = (topFadePx / size.height).coerceIn(topStop, 0.4f)
                            val bottomStart = (1f - bottomFadePx / size.height).coerceIn(0.6f, 1f)
                            val bottomStop = (1f - bottomBarHeight.toPx() / size.height).coerceIn(bottomStart, 1f)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    topStop to Color.Transparent,
                                    topEnd to Color.Black,
                                    bottomStart to Color.Black,
                                    bottomStop to Color.Transparent,
                                    1f to Color.Transparent,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    }
                    .then(
                        if (reduceMotion) Modifier
                        else Modifier.animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                    )
                    .verticalScroll(scrollState)
                    .padding(
                        start = Dimens.l,
                        end = Dimens.l,
                        top = topBarHeight + Dimens.s,
                        bottom = bottomBarHeight + Dimens.m,
                    ),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                // Source card — calm tonal surface, plain icons (no double glass)
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(start = Dimens.m, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.s)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.tr_source_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    viewModel.speaker.speak(state.source, state.from ?: (state.result as? UiState.Data)?.value?.from)
                                },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.VolumeUp,
                                    stringResource(R.string.tr_speak_source),
                                    Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (editingSource) {
                                        editingSource = false
                                        if (draftSource.trim() != state.source) viewModel.updateSource(draftSource.trim())
                                    } else {
                                        draftSource = state.source
                                        editingSource = true
                                    }
                                },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    if (editingSource) ActionIcons.Check else Icons.Default.Edit,
                                    stringResource(R.string.tr_edit_source),
                                    Modifier.size(18.dp),
                                    tint = if (editingSource) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (editingSource) {
                            Column(
                                Modifier.fillMaxWidth().padding(end = Dimens.s),
                                verticalArrangement = Arrangement.spacedBy(Dimens.s),
                            ) {
                                GlassTextField(
                                    value = draftSource,
                                    onValueChange = { draftSource = it },
                                    placeholder = { Text(stringResource(R.string.tr_input_hint)) },
                                    singleLine = false,
                                    minLines = 3,
                                    maxLines = 6,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                GlassButton(
                                    onClick = {
                                        val clean = draftSource.trim()
                                        if (clean.isNotEmpty()) {
                                            editingSource = false
                                            viewModel.updateSource(clean)
                                        }
                                    },
                                    enabled = draftSource.isNotBlank(),
                                    accent = true,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(stringResource(R.string.tr_translate_action))
                                }
                            }
                        } else {
                            SelectionContainer {
                                Text(
                                    state.source,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = if (sourceExpanded) Int.MAX_VALUE else 4,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(end = Dimens.s),
                                )
                            }
                            if (state.source.length > 180) {
                                YomuTextButton(
                                    onClick = { sourceExpanded = !sourceExpanded },
                                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                                ) {
                                    Text(stringResource(if (sourceExpanded) R.string.tr_show_less else R.string.tr_show_more))
                                }
                            }
                        }
                    }
                }

                // Translation result / loading / same-language / error
                if (!editingSource || state.result !is UiState.Empty) {
                Box(Modifier.fillMaxWidth().heightIn(min = if (state.source.isBlank()) 0.dp else 84.dp)) {
                    when {
                        state.sameLanguage -> Text(
                            stringResource(R.string.tr_same_language),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        state.result is UiState.Empty -> {}
                        state.result is UiState.Loading -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SkeletonBox(Modifier.fillMaxWidth(0.92f).height(16.dp))
                            SkeletonBox(Modifier.fillMaxWidth(0.76f).height(16.dp))
                            SkeletonBox(Modifier.fillMaxWidth(0.54f).height(16.dp))
                        }
                        state.result is UiState.Error -> {
                            val r = state.result as UiState.Error
                            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                val downloadError = state.modelDownloadError
                                val missingModel = state.translationError == TranslationException.Kind.MODEL_MISSING
                                val missingNames = state.missingModels.joinToString(", ") { Languages.name(it) }
                                Text(
                                    when {
                                        downloadError != null -> modelDownloadErrorMessage(context, downloadError)
                                        missingModel && missingNames.isNotBlank() -> stringResource(R.string.tr_missing_models_named, missingNames)
                                        missingModel -> stringResource(R.string.tr_model_missing)
                                        state.translationError == TranslationException.Kind.QUOTA_EXCEEDED ->
                                            stringResource(R.string.tr_quota_exceeded)
                                        state.translationError == TranslationException.Kind.MODEL_CHECK_FAILED ->
                                            stringResource(R.string.tr_model_check_failed)
                                        else -> errorMessage(r.error)
                                    },
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.s), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                    if (missingModel) {
                                        YomuAssistChip(
                                            onClick = { if (!state.downloading) viewModel.downloadModels() },
                                            leadingIcon = { Icon(ActionIcons.Download, null, Modifier.size(18.dp)) },
                                            label = { Text(stringResource(R.string.tr_download_models)) },
                                        )
                                        if (onOpenPacks != null) {
                                            YomuTextButton(onClick = onOpenPacks) { Text(stringResource(R.string.packs_title)) }
                                        }
                                    }
                                    YomuAssistChip(
                                        onClick = viewModel::retry,
                                        label = { Text(stringResource(UiR.string.retry)) },
                                    )
                                }
                                if (state.downloading) YomuProgressBar(Modifier.fillMaxWidth())
                            }
                        }
                        state.result is UiState.Data -> {
                            val r = (state.result as UiState.Data).value
                            val contentAlpha by animateFloatAsState(
                                targetValue = if (state.refreshing) 0.45f else 1f,
                                animationSpec = tween(durationMillis = if (reduceMotion) 0 else 160),
                                label = "translation-refresh-alpha",
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                                if (state.refreshing) {
                                    YomuProgressBar(Modifier.fillMaxWidth().padding(bottom = Dimens.xs))
                                }
                                SelectionContainer {
                                    Text(
                                        r.translated,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.alpha(contentAlpha),
                                    )
                                }
                                val engineName = state.engines.firstOrNull { it.id == r.engineId }?.name ?: r.engineId
                                val metaParts = buildList {
                                    add(engineName)
                                    if (r.fromCache) add(stringResource(R.string.tr_cached))
                                    else state.latencyMs?.let { add("${it} ms") }
                                    if (state.contextNote.isNotBlank()) add(stringResource(R.string.tr_context_active))
                                    if (state.glossaryCount > 0) add(stringResource(R.string.tr_glossary_count, state.glossaryCount))
                                }
                                Text(
                                    metaParts.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.alpha(contentAlpha),
                                )
                            }
                        }
                    }
                }
                }

                // Optional context / style prompt panel for teaching the translator
                if (showContextPanel) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                            Text(
                                stringResource(R.string.tr_context_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            GlassTextField(
                                value = contextDraft,
                                onValueChange = { contextDraft = it },
                                placeholder = { Text(stringResource(R.string.tr_context_hint)) },
                                singleLine = false,
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                YomuTextButton(onClick = {
                                    contextDraft = ""
                                    viewModel.setContextNote("")
                                    showContextPanel = false
                                }) {
                                    Text(stringResource(R.string.tr_context_clear))
                                }
                                Spacer(Modifier.weight(1f))
                                GlassButton(
                                    accent = true,
                                    onClick = {
                                        viewModel.setContextNote(contextDraft)
                                        showContextPanel = false
                                    },
                                ) {
                                    Text(stringResource(UiR.string.save))
                                }
                            }
                        }
                    }
                }

                // Optional quick "Teach term / Add to glossary" panel
                if (showTeachPanel) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                            Text(
                                stringResource(R.string.tr_add_glossary),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            GlassTextField(
                                value = teachTermDraft,
                                onValueChange = { teachTermDraft = it },
                                placeholder = { Text(stringResource(R.string.tr_teach_term_hint)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            GlassTextField(
                                value = teachTranslationDraft,
                                onValueChange = { teachTranslationDraft = it },
                                placeholder = { Text(stringResource(R.string.tr_teach_translation_hint)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                GlassButton(
                                    accent = true,
                                    enabled = teachTermDraft.isNotBlank() && teachTranslationDraft.isNotBlank(),
                                    onClick = {
                                        viewModel.teachTerm(teachTermDraft, teachTranslationDraft)
                                        teachTranslationDraft = ""
                                        showTeachPanel = false
                                    },
                                ) {
                                    Text(stringResource(UiR.string.save))
                                }
                            }
                        }
                    }
                }
            }

            // 1. Transparent floating top language bar
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { topBarHeight = with(density) { it.height.toDp() } }
                    .padding(horizontal = Dimens.l, vertical = Dimens.xxs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                val detected = (state.result as? UiState.Data)?.value?.from
                LanguageButton(
                    current = state.from,
                    label = state.from?.let { Languages.name(it) }
                        ?: (stringResource(R.string.tr_auto) + (detected?.let { " (" + Languages.name(it) + ")" } ?: "")),
                    options = listOf<String?>(null) + CommonLanguages,
                    downloaded = state.downloadedModels,
                    onSelect = viewModel::setFrom,
                    modifier = Modifier.weight(1f),
                )
                var swapped by remember { mutableStateOf(false) }
                GlassIconButton(onClick = { swapped = !swapped; viewModel.swap() }) {
                    Icon(Icons.Default.SwapHoriz, stringResource(R.string.tr_swap), Modifier.turnOnChange(swapped, duration = 210))
                }
                LanguageButton(
                    current = state.to,
                    label = Languages.name(state.to),
                    options = CommonLanguages,
                    downloaded = state.downloadedModels,
                    onSelect = { it?.let(viewModel::setTo) },
                    modifier = Modifier.weight(1f),
                )
            }

            // 3. Transparent floating bottom bar: clean actions row + engine dropdown / Context / Teach row (zero clipping)
            val translated = (state.result as? UiState.Data)?.value
            val canSaveAsWord = onSaveWord != null && state.source.length <= 120
            var engineMenuOpen by remember { mutableStateOf(false) }
            val currentEngineLabel = state.engineId?.let { id ->
                state.engines.firstOrNull { it.id == id }?.let { e ->
                    e.name + if (!e.configured) " ⚠" else ""
                }
            } ?: stringResource(R.string.tr_engine_auto)

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { bottomBarHeight = with(density) { it.height.toDp() } }
                    .padding(horizontal = Dimens.l, vertical = Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassIconButton(
                        enabled = translated != null,
                        onClick = { translated?.let { viewModel.speaker.speak(it.translated, it.to) } },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, stringResource(R.string.tr_speak_translation))
                    }
                    CopyIconButton(
                        text = translated?.translated.orEmpty(),
                        enabled = translated != null,
                        sensitive = incognito,
                        contentDescription = stringResource(UiR.string.copy),
                    )
                    if (!incognito) {
                        GlassIconButton(
                            enabled = translated != null,
                            onClick = { translated?.let { Share.shareText(context, it.source + "\n\n" + it.translated) } },
                        ) {
                            Icon(Icons.Default.Share, stringResource(UiR.string.share))
                        }
                    }
                    if (canSaveAsWord) {
                        val saveWord = onSaveWord
                        var wordSaved by remember(translated?.source, translated?.translated) { mutableStateOf(false) }
                        GlassIconButton(
                            enabled = translated != null,
                            onClick = {
                                translated?.let {
                                    wordSaved = true
                                    saveWord(it.source, it.translated, it.from)
                                }
                            },
                        ) {
                            BookmarkAnimatedIcon(
                                bookmarked = wordSaved,
                                contentDescription = stringResource(R.string.tr_save_word),
                                tint = if (wordSaved) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    GlassIconButton(
                        enabled = state.source.isNotBlank() && !state.refreshing,
                        onClick = viewModel::retranslateFresh,
                    ) {
                        Icon(Icons.Default.Refresh, stringResource(R.string.tr_retranslate))
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        YomuAssistChip(
                            onClick = { engineMenuOpen = true },
                            label = {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        currentEngineLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp))
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        YomuDropdownMenu(
                            expanded = engineMenuOpen,
                            onDismissRequest = { engineMenuOpen = false },
                            modifier = Modifier.heightIn(max = 320.dp),
                        ) {
                            YomuMenuItem(
                                text = stringResource(R.string.tr_engine_auto),
                                selected = state.engineId == null,
                                onClick = { engineMenuOpen = false; viewModel.setEngine(null) },
                            )
                            state.engines.forEach { e ->
                                YomuMenuItem(
                                    text = e.name + if (!e.configured) " ⚠" else "",
                                    selected = state.engineId == e.id,
                                    onClick = { engineMenuOpen = false; viewModel.setEngine(e.id) },
                                )
                            }
                        }
                    }
                    YomuFilterChip(
                        selected = showContextPanel || state.contextNote.isNotBlank(),
                        onClick = { showContextPanel = !showContextPanel; if (showContextPanel) showTeachPanel = false },
                        leadingIcon = { Icon(Icons.Default.AutoAwesome, null, Modifier.size(16.dp)) },
                        label = { Text(stringResource(R.string.tr_context_chip), maxLines = 1, softWrap = false) },
                    )
                    YomuFilterChip(
                        selected = showTeachPanel,
                        onClick = {
                            if (!showTeachPanel && teachTranslationDraft.isBlank() && translated != null && translated.translated.length <= 48) {
                                teachTranslationDraft = translated.translated
                            }
                            showTeachPanel = !showTeachPanel
                            if (showTeachPanel) showContextPanel = false
                        },
                        leadingIcon = { Icon(Icons.Default.School, null, Modifier.size(16.dp)) },
                        label = { Text(stringResource(R.string.tr_teach_chip), maxLines = 1, softWrap = false) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageButton(
    current: String?,
    label: String,
    options: List<String?>,
    downloaded: Set<String>,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        YomuAssistChip(
            onClick = { open = true },
            label = {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        YomuDropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 360.dp)) {
            val auto = stringResource(R.string.tr_auto)
            val offlineLabel = stringResource(R.string.tr_offline_ready)
            options.forEach { code ->
                val baseName = code?.let { Languages.name(it) } ?: auto
                val text = if (code != null && code in downloaded) "$baseName · $offlineLabel" else baseName
                // DESIGN.md: plain text + checkmark for uniform value lists (no repeated icon).
                YomuMenuItem(
                    text = text,
                    selected = code == current,
                    onClick = { open = false; onSelect(code) },
                )
            }
        }
    }
}
