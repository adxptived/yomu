package app.yomu.feature.annotations

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuOptions
import app.yomu.core.ui.components.YomuSecondaryButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.YomuTheme
import kotlinx.coroutines.launch
import app.yomu.core.ui.R as UiR

private enum class NoteStatus { IDLE, SAVING, SAVED, ERROR }

/**
 * Markdown note editor with a live preview tab. [quote] is shown above the editor for context.
 *
 * [onSave] suspends and reports whether the note was really written: the dialog shows "Saving…" and closes only on
 * success, so a failed write never looks like a saved note. [draft] is text restored from an earlier session (closing,
 * rotation or a killed process); [onDraft] receives the text with a debounce while typing, so Back keeps it.
 */
@Composable
fun NoteDialog(
    initial: String,
    quote: String?,
    onSave: suspend (String) -> Boolean,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    draft: String? = null,
    onDraft: ((String) -> Unit)? = null,
) {
    val restored = draft?.takeIf { it.isNotBlank() && it.trim() != initial.trim() }
    var text by rememberSaveable(initial, draft) { mutableStateOf(restored ?: initial) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var status by remember { mutableStateOf(NoteStatus.IDLE) }
    val scope = rememberCoroutineScope()
    val changed = text.trim() != initial.trim()
    fun close() {
        if (onDraft != null && changed) onDraft(text)
        onDismiss()
    }
    // A draft, written after a short pause in typing; not a saved note and not every keystroke on disk.
    LaunchedEffect(text) {
        if (onDraft == null || !changed) return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        onDraft(text)
    }
    YomuDialog(
        onDismissRequest = ::close,
        title = { Text(stringResource(R.string.note_title)) },
        text = {
            Column {
                if (!quote.isNullOrBlank()) {
                    Text(
                        "“" + quote.take(400) + "”",
                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        modifier = Modifier.padding(bottom = Dimens.s),
                    )
                }
                YomuOptions(
                    labels = listOf(
                        stringResource(R.string.note_edit),
                        stringResource(R.string.note_preview),
                    ),
                    selectedIndex = tab,
                    onSelect = { tab = it },
                )
                if (tab == 0) {
                    GlassTextField(
                        singleLine = false,
                        value = text,
                        onValueChange = { text = it },
                        placeholder = { Text(stringResource(R.string.note_hint)) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp).padding(top = Dimens.s),
                    )
                } else {
                    Column(Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 360.dp).verticalScroll(rememberScrollState()).padding(top = Dimens.s)) {
                        if (text.isBlank()) {
                            Text(stringResource(R.string.note_empty_preview), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            MarkdownText(text)
                        }
                    }
                }
                val message = when {
                    status == NoteStatus.SAVING -> stringResource(R.string.note_saving)
                    status == NoteStatus.ERROR -> stringResource(R.string.note_save_failed)
                    restored != null -> stringResource(R.string.note_draft_restored)
                    else -> null
                }
                if (message != null) {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status == NoteStatus.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Dimens.s),
                    )
                }
                if (onDelete != null) {
                    YomuSecondaryButton(
                        onClick = onDelete,
                        modifier = Modifier.padding(top = Dimens.s),
                    ) { Text(stringResource(UiR.string.delete), color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            GlassButton(
                accent = true,
                enabled = status != NoteStatus.SAVING,
                onClick = {
                    status = NoteStatus.SAVING
                    scope.launch {
                        val ok = runCatching { onSave(text.trim()) }.getOrDefault(false)
                        status = if (ok) NoteStatus.SAVED else NoteStatus.ERROR
                        if (ok) onDismiss()
                    }
                },
            ) { Text(stringResource(UiR.string.save)) }
        },
        dismissButton = {
            YomuSecondaryButton(onClick = ::close) { Text(stringResource(UiR.string.cancel)) }
        },
    )
}

/** Lightweight Markdown renderer: headings, lists, quotes, bold, italic, code, links and [[wikilinks]]. */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    val colors = MaterialTheme.colorScheme
    val annotated =
        remember(markdown, colors) { Markdown.render(markdown, colors.primary, colors.surfaceVariant, colors.onSurfaceVariant) }
    Text(annotated, modifier = modifier, style = MaterialTheme.typography.bodyMedium, maxLines = maxLines)
}

object Markdown {
    private val inline =
        Regex("""\*\*(.+?)\*\*|__(.+?)__|\*(.+?)\*|_(.+?)_|`(.+?)`|\[\[(.+?)]]|\[(.+?)]\((\S+?)\)|~~(.+?)~~""")

    fun render(md: String, link: Color, codeBg: Color, muted: Color): AnnotatedString = buildAnnotatedString {
        val lines = md.replace("\r\n", "\n").split('\n')
        lines.forEachIndexed { i, raw ->
            val line = raw.trimEnd()
            when {
                line.startsWith("### ") -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontSize = 1.1.em)) { inline(line.drop(4), link, codeBg) }
                line.startsWith("## ") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 1.2.em)) { inline(line.drop(3), link, codeBg) }
                line.startsWith("# ") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 1.35.em)) { inline(line.drop(2), link, codeBg) }
                line.startsWith("> ") -> withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = muted)) { append("▍ "); inline(line.drop(2), link, codeBg) }
                line.matches(Regex("""^\s*[-*+] \[[ xX]] .*""")) -> {
                    val checked = line.contains("[x]") || line.contains("[X]")
                    append(if (checked) "☑ " else "☐ ")
                    inline(line.substringAfter("] "), link, codeBg)
                }
                line.matches(Regex("""^\s*[-*+] .*""")) -> {
                    val indent = line.takeWhile { it == ' ' }.length / 2
                    append("  ".repeat(indent) + "• ")
                    inline(line.trimStart().drop(2), link, codeBg)
                }
                line.matches(Regex("""^\s*\d+[.)] .*""")) -> {
                    val num = line.trimStart().takeWhile { it.isDigit() }
                    append("$num. ")
                    inline(line.trimStart().substringAfter(' '), link, codeBg)
                }
                line == "---" || line == "***" -> append("────────")
                else -> inline(line, link, codeBg)
            }
            if (i < lines.lastIndex) append('\n')
        }
    }

    private fun AnnotatedString.Builder.inline(text: String, link: Color, codeBg: Color) {
        var last = 0
        for (m in inline.findAll(text)) {
            append(text.substring(last, m.range.first))
            val g = m.groupValues
            when {
                g[1].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { inline(g[1], link, codeBg) }
                g[2].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { inline(g[2], link, codeBg) }
                g[3].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { inline(g[3], link, codeBg) }
                g[4].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { inline(g[4], link, codeBg) }
                g[5].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) { append(g[5]) }
                g[6].isNotEmpty() -> withStyle(SpanStyle(color = link)) { append(g[6].substringAfter('|')) }
                g[7].isNotEmpty() -> withLink(LinkAnnotation.Url(g[8], TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline)))) { append(g[7]) }
                g[9].isNotEmpty() -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(g[9]) }
            }
            last = m.range.last + 1
        }
        append(text.substring(last))
    }
}

@Preview
@Composable
private fun MarkdownPreview() {
    YomuTheme { MarkdownText("# Title\nSome **bold** and *italic* text with `code`.\n- item one\n- [x] done\n> a quote\n[link](https://example.org)") }
}
