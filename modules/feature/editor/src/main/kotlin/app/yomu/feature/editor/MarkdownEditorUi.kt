package app.yomu.feature.editor

import android.content.Intent
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.IntegrationInstructions
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.EditorActionBar
import app.yomu.core.ui.components.ExpandVisibility
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.LiquidActionDock
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.RequireWebView
import app.yomu.core.ui.components.SearchCloseMorphIcon
import app.yomu.core.ui.components.SearchField
import app.yomu.core.ui.components.UndoRedoArrowIcon
import app.yomu.core.ui.components.VisibilitySlashIcon
import app.yomu.core.ui.components.WebViewLocaleFix
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.actionIconPress
import app.yomu.core.ui.components.pressPulse
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.navEdgeBackdrop
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.book.MarkdownConverter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import android.graphics.Color as AndroidColor
import app.yomu.core.ui.R as CoreR

/**
 * Distraction-free native Markdown editor styled in Yomu's Liquid Glass design language:
 * - Clean top bar with direct Preview toggle, Search, Save, and overflow menu
 * - Live prose typography with subtle Markdown styling (headings, bold, italic, code, quotes, links, frontmatter)
 * - Floating glass bottom formatting dock right above the keyboard (with Undo/Redo and heading picker)
 * - Compact collapsible Find & Replace bar with match count
 * - Full-screen themed HTML Preview
 */
@Composable
internal fun MarkdownEditor(
    viewModel: EditorViewModel,
    status: EditorStatus,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
) {
    val state by viewModel.markdown.collectAsStateWithLifecycle()
    val md = state ?: return
    val exports = listOf(ExportType.MD, ExportType.EPUB, ExportType.TXT, ExportType.PDF)
    val onExport = rememberExportLauncher(viewModel, exports)
    val haptic = rememberHaptic()

    var previewMode by rememberSaveable { mutableStateOf(false) }
    var value by remember { mutableStateOf(TextFieldValue(viewModel.currentMarkdownText() ?: md.text)) }
    var lastCommittedVersion by remember { mutableStateOf(md.version) }
    var findOpen by remember { mutableStateOf(false) }
    var replaceOpen by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    BackHandler(enabled = findOpen) {
        findOpen = false
        replaceOpen = false
    }

    // Sync from ViewModel on Undo / Redo / initial load.
    LaunchedEffect(md.version) {
        if (md.version != lastCommittedVersion) {
            lastCommittedVersion = md.version
            if (value.text != md.text) {
                val pos = value.selection.start.coerceIn(0, md.text.length)
                value = TextFieldValue(md.text, TextRange(pos))
            }
        }
    }

    // Debounced commit into disk History so typing stays smooth while undo/redo captures edits cleanly.
    LaunchedEffect(value.text) {
        if (value.text != md.text) {
            viewModel.stageMarkdown(value.text)
            delay(700)
            viewModel.commitMarkdown(value.text)
        }
    }

    fun flushNow() {
        if (value.text != md.text) {
            viewModel.stageMarkdown(value.text)
            viewModel.commitMarkdown(value.text)
        }
    }

    fun applyEdit(next: TextFieldValue) {
        haptic.perform()
        value = next
        viewModel.stageMarkdown(next.text)
        viewModel.commitMarkdown(next.text)
    }

    val matchOffsets = remember(value.text, findQuery) {
        if (findQuery.isEmpty()) emptyList()
        else buildList {
            var idx = value.text.indexOf(findQuery, 0, ignoreCase = true)
            while (idx >= 0) {
                add(idx)
                idx = value.text.indexOf(findQuery, idx + findQuery.length, ignoreCase = true)
            }
        }
    }
    val currentMatchIndex = remember(matchOffsets, value.selection) {
        val pos = matchOffsets.indexOfFirst { it == value.selection.min }
        if (pos >= 0) pos + 1 else 0
    }

    fun findMatch(forward: Boolean) {
        if (findQuery.isEmpty()) return
        val text = value.text
        val idx = if (forward) {
            text.indexOf(findQuery, value.selection.max, ignoreCase = true).takeIf { it >= 0 }
                ?: text.indexOf(findQuery, 0, ignoreCase = true)
        } else {
            text.lastIndexOf(findQuery, (value.selection.min - 1).coerceAtLeast(0), ignoreCase = true)
                .takeIf { it >= 0 && it < value.selection.min }
                ?: text.lastIndexOf(findQuery, ignoreCase = true)
        }
        if (idx >= 0) {
            value = value.copy(selection = TextRange(idx, idx + findQuery.length))
        }
    }

    fun replaceSelection() {
        if (findQuery.isEmpty()) return
        val text = value.text
        val sel = value.selection
        val selected = text.substring(sel.min, sel.max)
        if (selected.equals(findQuery, ignoreCase = true)) {
            val updated = text.replaceRange(sel.min, sel.max, replaceText)
            applyEdit(TextFieldValue(updated, TextRange(sel.min, sel.min + replaceText.length)))
        } else {
            findMatch(forward = true)
        }
    }

    fun replaceAll() {
        if (findQuery.isEmpty()) return
        val updated = value.text.replace(findQuery, replaceText, ignoreCase = true)
        if (updated != value.text) {
            applyEdit(TextFieldValue(updated, TextRange(0)))
        }
    }

    val wordCount = remember(value.text) {
        if (value.text.isBlank()) 0 else value.text.trim().split(Regex("\\s+")).size
    }
    val shortStats = stringResource(R.string.editor_md_words_short, wordCount)
    val subtitle = if (status.dirty) "${stringResource(R.string.editor_unsaved)} · $shortStats" else shortStats
    val backdrop = rememberHazeState()

    Scaffold(
        topBar = {
            GlassTopBarBackground(backdrop) {
                Column {
                    EditorActionBar(
                        actionCount = if (previewMode) 2 else 3,
                        title = {
                            Column {
                                Text(
                                    md.title.ifBlank { stringResource(R.string.editor_title) },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (status.dirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        navigationIcon = {
                            GlassIconButton(onClick = { flushNow(); onBack() }) {
                                Icon(ActionIcons.Back, stringResource(CoreR.string.back))
                            }
                        },
                        actions = {
                            if (!previewMode) {
                                GlassIconButton(onClick = { findOpen = !findOpen }) {
                                    SearchCloseMorphIcon(
                                        isClose = findOpen,
                                        contentDescription = stringResource(R.string.editor_md_find_replace),
                                        tint = if (findOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            GlassIconButton(
                                onClick = { flushNow(); viewModel.saveToBook() },
                                enabled = status.dirty && !status.busy,
                            ) {
                                Icon(
                                    Icons.Default.Save,
                                    stringResource(R.string.editor_save_to_book),
                                    tint = if (status.dirty && !status.busy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box {
                                GlassIconButton(onClick = { menuOpen = true }) {
                                    MoreActionIcon(expanded = menuOpen, contentDescription = stringResource(CoreR.string.more))
                                }
                                YomuDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    SaveMenuItems(
                                        viewModel = viewModel,
                                        exports = exports,
                                        onExport = { type -> flushNow(); onExport(type) },
                                        onDiscard = { confirmDiscard = true },
                                        dismiss = { menuOpen = false },
                                    )
                                }
                            }
                        },
                    )
                    if (!previewMode) {
                        ExpandVisibility(visible = findOpen) {
                            MarkdownFindReplaceBar(
                                query = findQuery,
                                replace = replaceText,
                                replaceOpen = replaceOpen,
                                matchCount = matchOffsets.size,
                                currentMatch = currentMatchIndex,
                                onQueryChange = { findQuery = it },
                                onReplaceChange = { replaceText = it },
                                onToggleReplace = { replaceOpen = !replaceOpen },
                                onPrev = { findMatch(forward = false) },
                                onNext = { findMatch(forward = true) },
                                onReplace = ::replaceSelection,
                                onReplaceAll = ::replaceAll,
                            )
                        }
                    }
                    if (status.busy) {
                        val p = status.progress
                        if (p != null) YomuProgressBar(progress = p, modifier = Modifier.fillMaxWidth())
                        else YomuProgressBar(Modifier.fillMaxWidth())
                    }
                }
            }
        },
        snackbarHost = { YomuSnackbarHost(snackbar, backdrop = backdrop) },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (!previewMode) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .hazeSource(backdrop)
                        .verticalScroll(rememberScrollState()),
                ) {
                    MarkdownProseEditor(
                        value = value,
                        onValueChange = {
                            value = it
                            if (it.text != md.text) viewModel.stageMarkdown(it.text)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 20.dp,
                                end = 20.dp,
                                top = padding.calculateTopPadding() + 12.dp,
                                bottom = 96.dp,
                            ),
                    )
                }
            } else {
                MarkdownHtmlPreview(
                    markdown = value.text,
                    topPaddingDp = padding.calculateTopPadding().value.toInt(),
                    onToggleTask = { idx ->
                        val updated = MarkdownEdits.toggleTask(value.text, idx)
                        if (updated != value.text) {
                            applyEdit(TextFieldValue(updated, TextRange(value.selection.start.coerceIn(0, updated.length))))
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(backdrop),
                )
            }

            // Floating Liquid Glass bottom dock (Edit mode: formatting strip + Preview; Preview mode: persistent Edit button in same spot).
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navEdgeBackdrop(backdrop)
                    .padding(horizontal = Dimens.m, vertical = Dimens.s),
            ) {
                if (!previewMode) {
                    MarkdownFloatingDock(
                        value = value,
                        backdrop = backdrop,
                        canUndo = status.canUndo && !status.busy,
                        canRedo = status.canRedo && !status.busy,
                        onUndo = { flushNow(); viewModel.undo() },
                        onRedo = { flushNow(); viewModel.redo() },
                        onPreview = { flushNow(); previewMode = true },
                        onApply = ::applyEdit,
                    )
                } else {
                    val editLabel = stringResource(R.string.editor_md_tab_edit)
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(52.dp)
                            .clip(CircleShape)
                            .glassFinish(GlassFinishRole.Dock, CircleShape, GlassBackdrop.Capture(backdrop))
                            .clickable(role = Role.Button, onClickLabel = editLabel) { previewMode = false },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = editLabel,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.editor_discard_changes),
            text = stringResource(R.string.editor_discard_text),
            confirmLabel = stringResource(R.string.editor_discard_edits),
            destructive = true,
            onConfirm = {
                confirmDiscard = false
                viewModel.close(keepDraft = false)
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
private fun MarkdownProseEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val transformation = remember(scheme) {
        MarkdownProseTransformation(
            heading = scheme.onSurface,
            accent = scheme.primary,
            muted = scheme.onSurfaceVariant.copy(alpha = 0.65f),
            quote = scheme.onSurfaceVariant,
            codeBg = scheme.surfaceContainerHighest.copy(alpha = 0.7f),
            codeFg = scheme.onSurface,
        )
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = TextStyle(
            fontFamily = FontFamily.Default,
            fontSize = 16.sp,
            lineHeight = 25.sp,
            color = scheme.onSurface,
        ),
        cursorBrush = SolidColor(scheme.primary),
        visualTransformation = transformation,
        modifier = modifier,
    )
}

/**
 * Live prose visual styling for raw Markdown (zero-offset-shift, Android ICU safe).
 * Renders headings larger & bold, dims syntax tokens (`#`, `**`, `>`), highlights inline & fenced code,
 * and subtly tones down YAML frontmatter so the writing canvas feels like a document, not raw source code.
 */
private class MarkdownProseTransformation(
    private val heading: Color,
    private val accent: Color,
    private val muted: Color,
    private val quote: Color,
    private val codeBg: Color,
    private val codeFg: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (text.length > MAX_LENGTH) return TransformedText(text, OffsetMapping.Identity)
        val b = AnnotatedString.Builder(text)
        val s = text.text

        // Subtle YAML frontmatter block at start of file
        val fm = FRONTMATTER.find(s)
        if (fm != null && fm.range.first == 0) {
            b.addStyle(
                SpanStyle(color = muted, fontFamily = FontFamily.Monospace, fontSize = 0.84.em),
                fm.range.first,
                fm.range.last + 1,
            )
        }
        val bodyStart = fm?.range?.last?.plus(1) ?: 0

        // Headings (# / ## / ###)
        HEADING.findAll(s, bodyStart).forEach { m ->
            val hashes = m.groups[1]!!
            val level = hashes.value.length
            val size = when (level) {
                1 -> 1.42.em
                2 -> 1.24.em
                3 -> 1.12.em
                else -> 1.05.em
            }
            b.addStyle(SpanStyle(color = heading, fontWeight = FontWeight.Bold, fontSize = size), m.range.first, m.range.last + 1)
            b.addStyle(SpanStyle(color = muted, fontWeight = FontWeight.Normal), hashes.range.first, hashes.range.last + 1)
        }

        // Blockquotes
        QUOTE.findAll(s, bodyStart).forEach { m ->
            b.addStyle(SpanStyle(color = quote, fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
        }

        // Fenced code blocks & inline code
        CODE_BLOCK.findAll(s, bodyStart).forEach { m ->
            b.addStyle(
                SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 0.88.em, color = codeFg, background = codeBg),
                m.range.first,
                m.range.last + 1,
            )
        }
        INLINE_CODE.findAll(s, bodyStart).forEach { m ->
            b.addStyle(
                SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 0.9.em, color = codeFg, background = codeBg),
                m.range.first,
                m.range.last + 1,
            )
        }

        // Bold (**text**)
        BOLD.findAll(s, bodyStart).forEach { m ->
            b.addStyle(SpanStyle(fontWeight = FontWeight.Bold), m.range.first, m.range.last + 1)
            b.addStyle(SpanStyle(color = muted, fontWeight = FontWeight.Normal), m.range.first, m.range.first + 2)
            b.addStyle(SpanStyle(color = muted, fontWeight = FontWeight.Normal), m.range.last - 1, m.range.last + 1)
        }

        // Italic (*text*)
        ITALIC.findAll(s, bodyStart).forEach { m ->
            b.addStyle(SpanStyle(fontStyle = FontStyle.Italic), m.range.first, m.range.last + 1)
            b.addStyle(SpanStyle(color = muted), m.range.first, m.range.first + 1)
            b.addStyle(SpanStyle(color = muted), m.range.last, m.range.last + 1)
        }

        // Strikethrough (~~text~~)
        STRIKE.findAll(s, bodyStart).forEach { m ->
            b.addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = muted), m.range.first, m.range.last + 1)
        }

        // Links ([label](url))
        LINK.findAll(s, bodyStart).forEach { m ->
            val label = m.groups[1]
            b.addStyle(SpanStyle(color = muted), m.range.first, m.range.last + 1)
            if (label != null) {
                b.addStyle(
                    SpanStyle(color = accent, textDecoration = TextDecoration.Underline),
                    label.range.first,
                    label.range.last + 1,
                )
            }
        }

        return TransformedText(b.toAnnotatedString(), OffsetMapping.Identity)
    }

    companion object {
        private const val MAX_LENGTH = 150_000
        private val FRONTMATTER = Regex("\\A---\\n[\\s\\S]*?\\n---(?=\\n|\\z)")
        private val HEADING = Regex("(?m)^\\s{0,3}(#{1,6})\\s+.*$")
        private val QUOTE = Regex("(?m)^\\s{0,3}>.*$")
        private val CODE_BLOCK = Regex("```[\\s\\S]*?```")
        private val INLINE_CODE = Regex("`[^`\\n]+`")
        private val BOLD = Regex("\\*\\*[^*\\n]+\\*\\*|__[^_\\n]+__")
        private val ITALIC = Regex("(?<!\\*)\\*[^*\\n]+\\*(?!\\*)")
        private val STRIKE = Regex("~~[^~\\n]+~~")
        private val LINK = Regex("!?\\[([^\\]\\n]+)\\]\\([^)\\n]+\\)")
    }
}

@Composable
private fun MarkdownFloatingDock(
    value: TextFieldValue,
    backdrop: HazeState,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPreview: () -> Unit,
    onApply: (TextFieldValue) -> Unit,
) {
    var headingMenu by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    LiquidActionDock(
        diameter = 52.dp,
        backdrop = GlassBackdrop.Capture(backdrop),
        onAction = onPreview,
        action = {
            VisibilitySlashIcon(
                hidden = false,
                contentDescription = stringResource(R.string.editor_md_tab_preview),
                tint = scheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        },
    ) {
        var undoTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        var redoTrigger by remember { androidx.compose.runtime.mutableIntStateOf(0) }
        Row(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DockIconAction(
                icon = Icons.AutoMirrored.Filled.Undo,
                label = stringResource(CoreR.string.undo),
                enabled = canUndo,
                onClick = { undoTrigger += 1; onUndo() },
                glyph = { tint -> UndoRedoArrowIcon(redo = false, trigger = undoTrigger, tint = tint, modifier = Modifier.size(20.dp)) },
            )
            DockIconAction(
                icon = Icons.AutoMirrored.Filled.Redo,
                label = stringResource(R.string.editor_redo),
                enabled = canRedo,
                onClick = { redoTrigger += 1; onRedo() },
                glyph = { tint -> UndoRedoArrowIcon(redo = true, trigger = redoTrigger, tint = tint, modifier = Modifier.size(20.dp)) },
            )
            VerticalDivider(
                Modifier
                    .height(22.dp)
                    .padding(horizontal = 4.dp),
                color = scheme.outlineVariant.copy(alpha = 0.5f),
            )
            Row(
                Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState(), overscrollEffect = null)
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val fadeWidth = 22.dp.toPx()
                        if (size.width > fadeWidth) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startX = size.width - fadeWidth,
                                    endX = size.width,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    DockIconAction(
                        icon = Icons.Default.Title,
                        label = stringResource(R.string.editor_md_fmt_heading),
                        onClick = { headingMenu = true },
                    )
                    YomuDropdownMenu(expanded = headingMenu, onDismissRequest = { headingMenu = false }) {
                        YomuMenuItem(
                            text = stringResource(R.string.editor_md_fmt_h1),
                            textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            onClick = { headingMenu = false; onApply(MarkdownEdits.setHeading(value, 1)) },
                        )
                        YomuMenuItem(
                            text = stringResource(R.string.editor_md_fmt_h2),
                            textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            onClick = { headingMenu = false; onApply(MarkdownEdits.setHeading(value, 2)) },
                        )
                        YomuMenuItem(
                            text = stringResource(R.string.editor_md_fmt_h3),
                            textStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            onClick = { headingMenu = false; onApply(MarkdownEdits.setHeading(value, 3)) },
                        )
                        HorizontalDivider()
                        YomuMenuItem(
                            text = stringResource(R.string.editor_md_fmt_paragraph),
                            onClick = { headingMenu = false; onApply(MarkdownEdits.setHeading(value, 0)) },
                        )
                    }
                }
                DockIconAction(Icons.Default.FormatBold, stringResource(R.string.editor_md_fmt_bold)) {
                    onApply(MarkdownEdits.wrap(value, "**", "**", "bold"))
                }
                DockIconAction(Icons.Default.FormatItalic, stringResource(R.string.editor_md_fmt_italic)) {
                    onApply(MarkdownEdits.wrap(value, "*", "*", "italic"))
                }
                DockIconAction(Icons.Default.FormatStrikethrough, stringResource(R.string.editor_md_fmt_strike)) {
                    onApply(MarkdownEdits.wrap(value, "~~", "~~", "text"))
                }
                DockIconAction(Icons.Default.Code, stringResource(R.string.editor_md_fmt_code)) {
                    onApply(MarkdownEdits.wrap(value, "`", "`", "code"))
                }
                DockIconAction(Icons.Default.IntegrationInstructions, stringResource(R.string.editor_md_fmt_code_block)) {
                    onApply(MarkdownEdits.wrap(value, "\n```\n", "\n```\n", "code"))
                }
                DockIconAction(Icons.Default.FormatQuote, stringResource(R.string.editor_md_fmt_quote)) {
                    onApply(MarkdownEdits.prefixLine(value, "> "))
                }
                DockIconAction(Icons.AutoMirrored.Filled.FormatListBulleted, stringResource(R.string.editor_md_fmt_ul)) {
                    onApply(MarkdownEdits.prefixLine(value, "- "))
                }
                DockIconAction(Icons.Default.FormatListNumbered, stringResource(R.string.editor_md_fmt_ol)) {
                    onApply(MarkdownEdits.prefixLine(value, "1. "))
                }
                DockIconAction(Icons.Default.CheckBox, stringResource(R.string.editor_md_fmt_task)) {
                    onApply(MarkdownEdits.prefixLine(value, "- [ ] "))
                }
                DockIconAction(Icons.Default.Link, stringResource(R.string.editor_md_fmt_link)) {
                    onApply(MarkdownEdits.wrap(value, "[", "](https://)", "link"))
                }
                DockIconAction(Icons.Default.TableChart, stringResource(R.string.editor_md_fmt_table)) {
                    onApply(MarkdownEdits.insertBlock(value, "| Column 1 | Column 2 |\n| --- | --- |\n| Cell 1 | Cell 2 |"))
                }
                DockIconAction(Icons.Default.HorizontalRule, stringResource(R.string.editor_md_fmt_hr)) {
                    onApply(MarkdownEdits.insertBlock(value, "---"))
                }
                Spacer(Modifier.width(16.dp))
            }
        }
    }
}

@Composable
private fun DockIconAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    glyph: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .pressPulse(interaction, enabled = enabled, scaleOnPress = true, pulseShape = CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(if (enabled) Modifier.actionIconPress(interaction) else Modifier, contentAlignment = Alignment.Center) {
            if (glyph != null) glyph(tint)
            else Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun MarkdownFindReplaceBar(
    query: String,
    replace: String,
    replaceOpen: Boolean,
    matchCount: Int,
    currentMatch: Int,
    onQueryChange: (String) -> Unit,
    onReplaceChange: (String) -> Unit,
    onToggleReplace: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReplace: () -> Unit,
    onReplaceAll: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.l, vertical = Dimens.xs),
        verticalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            SearchField(
                query = query,
                onQueryChange = onQueryChange,
                placeholder = stringResource(R.string.editor_md_find_hint),
                modifier = Modifier.weight(1f),
            )
            if (query.isNotEmpty()) {
                Text(
                    "$currentMatch/$matchCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
            GlassIconButton(onClick = onPrev, enabled = matchCount > 0) {
                Icon(Icons.Default.KeyboardArrowUp, stringResource(R.string.editor_find_prev))
            }
            GlassIconButton(onClick = onNext, enabled = matchCount > 0) {
                Icon(Icons.Default.KeyboardArrowDown, stringResource(R.string.editor_find_next))
            }
            GlassIconButton(onClick = onToggleReplace) {
                Icon(
                    Icons.Default.FindReplace,
                    stringResource(R.string.editor_md_replace),
                    tint = if (replaceOpen) scheme.primary else scheme.onSurface,
                )
            }
        }
        ExpandVisibility(visible = replaceOpen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                GlassTextField(
                    value = replace,
                    onValueChange = onReplaceChange,
                    placeholder = { Text(stringResource(R.string.editor_md_replace_hint)) },
                    singleLine = true,
                    onClear = if (replace.isNotEmpty()) { { onReplaceChange("") } } else null,
                    modifier = Modifier.weight(1f),
                )
                GlassButton(accent = true, onClick = onReplace, enabled = matchCount > 0) {
                    Text(stringResource(R.string.editor_md_replace))
                }
                YomuTextButton(onClick = onReplaceAll, enabled = matchCount > 0) {
                    Text(stringResource(R.string.editor_md_replace_all))
                }
            }
        }
    }
}

@Composable
private fun MarkdownHtmlPreview(
    markdown: String,
    topPaddingDp: Int,
    onToggleTask: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bgHex = remember(colors.background) { toCssHex(colors.background.toArgb()) }
    val fgHex = remember(colors.onSurface) { toCssHex(colors.onSurface.toArgb()) }
    val linkHex = remember(colors.primary) { toCssHex(colors.primary.toArgb()) }
    val onPrimaryHex = remember(colors.onPrimary) { toCssHex(colors.onPrimary.toArgb()) }
    val latestToggle = rememberUpdatedState(onToggleTask)
    val webState = remember { PreviewWebState() }
    val html = remember(markdown, bgHex, fgHex, linkHex, onPrimaryHex, topPaddingDp) {
        val rawBody = MarkdownConverter.toHtml(markdown)
        var taskIdx = 0
        val body = TASK_CHECKBOX_HTML.replace(rawBody) { m ->
            val checked = m.value.contains("checked")
            val cls = if (checked) "task-box checked" else "task-box"
            val mark = if (checked) "✓" else ""
            val idx = taskIdx++
            "<a class=\"$cls\" href=\"yomu-task://$idx\">$mark</a>"
        }
        """
        <!DOCTYPE html>
        <html>
        <head>
        <meta charset="utf-8"/>
        <meta name="viewport" content="width=device-width, initial-scale=1"/>
        <style>
          body { margin: 0; padding: ${topPaddingDp + 12}px 20px 96px; background: $bgHex; color: $fgHex; font-family: sans-serif; font-size: 16px; line-height: 1.65; word-wrap: break-word; }
          a { color: $linkHex; }
          h1, h2, h3, h4, h5, h6 { line-height: 1.3; margin-top: 1.2em; margin-bottom: 0.45em; }
          pre { background: rgba(128,128,128,0.14); padding: 12px 14px; border-radius: 10px; overflow-x: auto; font-size: 0.88em; }
          code { font-family: monospace; background: rgba(128,128,128,0.14); padding: 2px 5px; border-radius: 5px; font-size: 0.9em; }
          pre code { background: transparent; padding: 0; }
          blockquote { border-left: 3px solid $linkHex; margin: 0.9em 0; padding: 2px 0 2px 14px; opacity: 0.85; }
          table { border-collapse: collapse; width: 100%; margin: 14px 0; font-size: 0.92em; }
          th, td { border: 1px solid rgba(128,128,128,0.35); padding: 7px 10px; }
          th { background: rgba(128,128,128,0.1); font-weight: 600; }
          hr { border: 0; border-top: 1px solid rgba(128,128,128,0.35); margin: 20px 0; }
          img { max-width: 100%; height: auto; border-radius: 8px; }
          li.task-item { list-style: none; margin-left: -1.3em; margin-bottom: 6px; }
          a.task-box { display: inline-flex; align-items: center; justify-content: center; width: 20px; height: 20px; margin-right: 8px; vertical-align: middle; border-radius: 6px; border: 1.5px solid rgba(128,128,128,0.55); text-decoration: none; font-size: 13px; font-weight: 700; color: transparent; }
          a.task-box.checked { background: $linkHex; border-color: $linkHex; color: $onPrimaryHex; }
        </style>
        </head>
        <body>$body</body>
        </html>
        """.trimIndent()
    }
    RequireWebView(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebViewLocaleFix.guardLocale(ctx) { WebView(ctx) }.apply {
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    settings.apply {
                        javaScriptEnabled = false
                        allowFileAccess = false
                        allowContentAccess = false
                        @Suppress("DEPRECATION")
                        allowFileAccessFromFileURLs = false
                        @Suppress("DEPRECATION")
                        allowUniversalAccessFromFileURLs = false
                        blockNetworkLoads = true
                        domStorageEnabled = false
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val uri = request?.url ?: return true
                            val scheme = uri.scheme?.lowercase()
                            return when {
                                scheme == "yomu-task" -> {
                                    val idx = uri.host?.toIntOrNull()
                                    if (idx != null) latestToggle.value(idx)
                                    true
                                }
                                scheme == "http" || scheme == "https" || scheme == "mailto" -> {
                                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                    true
                                }
                                scheme == null || (scheme == "about" && !uri.fragment.isNullOrEmpty()) -> false
                                else -> true
                            }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            val y = webState.pendingScrollY
                            if (y != null && view != null) {
                                webState.pendingScrollY = null
                                view.post { view.scrollTo(0, y) }
                            }
                        }
                    }
                    WebViewLocaleFix.restoreIfReset(ctx)
                }
            },
            update = { webView ->
                if (webState.lastHtml != html) {
                    if (webState.lastHtml != null) {
                        webState.pendingScrollY = webView.scrollY
                    }
                    webState.lastHtml = html
                    webView.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                }
            },
            onRelease = { webView ->
                webView.destroy()
            },
        )
    }
}

private class PreviewWebState(
    var lastHtml: String? = null,
    var pendingScrollY: Int? = null,
)

private val TASK_CHECKBOX_HTML = Regex("<input\\s+type=\"checkbox\"[^>]*/>")

private fun toCssHex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)

/** Pure text manipulation helpers for the Markdown formatting dock (unit-tested). */
internal object MarkdownEdits {
    fun wrap(value: TextFieldValue, prefix: String, suffix: String, placeholder: String): TextFieldValue {
        val text = value.text
        val start = value.selection.min
        val end = value.selection.max
        // Toggle off if selection is already wrapped with prefix/suffix
        if (start >= prefix.length && end + suffix.length <= text.length &&
            text.substring(start - prefix.length, start) == prefix &&
            text.substring(end, end + suffix.length) == suffix
        ) {
            val inner = text.substring(start, end)
            val updated = text.replaceRange(start - prefix.length, end + suffix.length, inner)
            val nextStart = start - prefix.length
            return TextFieldValue(updated, TextRange(nextStart, nextStart + inner.length))
        }
        val selected = text.substring(start, end)
        val inner = selected.ifEmpty { placeholder }
        val replacement = "$prefix$inner$suffix"
        val updated = text.replaceRange(start, end, replacement)
        val selStart = start + prefix.length
        return TextFieldValue(updated, TextRange(selStart, selStart + inner.length))
    }

    fun setHeading(value: TextFieldValue, level: Int): TextFieldValue {
        val text = value.text
        val cursor = value.selection.min
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
        val line = text.substring(lineStart, lineEnd)
        val stripped = line.replace(Regex("^\\s{0,3}#{1,6}\\s+"), "")
        val prefix = if (level in 1..6) "#".repeat(level) + " " else ""
        val replacement = prefix + stripped
        val updated = text.replaceRange(lineStart, lineEnd, replacement)
        val delta = replacement.length - line.length
        val nextCursor = (cursor + delta).coerceIn(lineStart, lineStart + replacement.length)
        return TextFieldValue(updated, TextRange(nextCursor))
    }

    fun prefixLine(value: TextFieldValue, prefix: String): TextFieldValue {
        val text = value.text
        val cursor = value.selection.min
        val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val updated = text.substring(0, lineStart) + prefix + text.substring(lineStart)
        val nextCursor = cursor + prefix.length
        return TextFieldValue(updated, TextRange(nextCursor))
    }

    fun insertBlock(value: TextFieldValue, block: String): TextFieldValue {
        val text = value.text
        val pos = value.selection.max
        val lead = if (pos == 0 || text[pos - 1] == '\n') "" else "\n\n"
        val trail = if (pos >= text.length || text[pos] == '\n') "\n" else "\n\n"
        val insertion = "$lead$block$trail"
        val updated = text.replaceRange(value.selection.min, pos, insertion)
        val nextPos = value.selection.min + insertion.length
        return TextFieldValue(updated, TextRange(nextPos))
    }

    /** Toggles the [taskIndex]-th GFM task checkbox (`- [ ]` <-> `- [x]`), ignoring fenced code blocks and frontmatter. */
    fun toggleTask(markdown: String, taskIndex: Int): String {
        if (taskIndex < 0) return markdown
        val lines = markdown.split('\n').toMutableList()
        var i = 0
        if (lines.firstOrNull()?.trim() == "---") {
            val endFm = lines.drop(1).indexOfFirst { it.trim() == "---" || it.trim() == "..." }
            if (endFm >= 0) i = endFm + 2
        }
        var fenceChar: Char? = null
        var fenceLen = 0
        var seen = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trimStart()
            val fc = fenceChar
            if (fc == null) {
                val open = FENCE_OPEN.matchEntire(trimmed)
                if (open != null) {
                    fenceChar = open.groupValues[1][0]
                    fenceLen = open.groupValues[1].length
                    i++
                    continue
                }
            } else {
                if (trimmed.length >= fenceLen && trimmed.takeWhile { it == fc }.length >= fenceLen &&
                    trimmed.dropWhile { it == fc }.isBlank()
                ) {
                    fenceChar = null
                    fenceLen = 0
                }
                i++
                continue
            }
            val m = TASK_LINE.matchEntire(line)
            if (m != null) {
                if (seen == taskIndex) {
                    val nextMark = if (m.groupValues[2] == " ") "x" else " "
                    lines[i] = m.groupValues[1] + nextMark + m.groupValues[3]
                    return lines.joinToString("\n")
                }
                seen++
            }
            i++
        }
        return markdown
    }

    private val FENCE_OPEN = Regex("^(`{3,}|~{3,}).*$")
    private val TASK_LINE = Regex("^((?:\\s*>\\s*)*\\s*[-*+]\\s+\\[)([ xX])(\\]\\s*.*)$")
}
