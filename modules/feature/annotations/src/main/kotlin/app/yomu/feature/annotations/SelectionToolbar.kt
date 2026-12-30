package app.yomu.feature.annotations

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import app.yomu.core.ui.components.animateMotionFloat
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.YomuStarOutline
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.ShortText
import androidx.compose.material.icons.automirrored.filled.Subject
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassPopupWindow
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.glassFinish
import app.yomu.domain.model.CustomAction
import app.yomu.domain.model.HighlightColor
import app.yomu.domain.model.HighlightStyle
import app.yomu.domain.model.SelectionAction
import app.yomu.domain.model.SelectionActionConfig

/** Icon and label of every selection action (also used by the settings screen to reorder them). */
fun SelectionAction.icon(): ImageVector = when (this) {
    SelectionAction.HIGHLIGHT -> Icons.Default.BorderColor
    SelectionAction.UNDERLINE -> Icons.Default.FormatUnderlined
    SelectionAction.STRIKE -> Icons.Default.FormatStrikethrough
    SelectionAction.NOTE -> Icons.Default.EditNote
    SelectionAction.QUOTE -> Icons.Default.FormatQuote
    SelectionAction.MEANING -> Icons.AutoMirrored.Filled.MenuBook
    SelectionAction.TRANSLATE -> Icons.Default.Translate
    SelectionAction.SAVE_WORD -> YomuStarOutline
    SelectionAction.COPY -> Icons.Default.ContentCopy
    SelectionAction.SHARE -> Icons.Default.Share
    SelectionAction.SHARE_IMAGE -> Icons.Default.Image
    SelectionAction.SEARCH_BOOK -> Icons.AutoMirrored.Filled.ManageSearch
    SelectionAction.SEARCH_WEB -> Icons.Default.Public
    SelectionAction.SPEAK -> Icons.AutoMirrored.Filled.VolumeUp
    SelectionAction.SELECT_SENTENCE -> Icons.AutoMirrored.Filled.ShortText
    SelectionAction.SELECT_PARAGRAPH -> Icons.AutoMirrored.Filled.Subject
    SelectionAction.BOOKMARK -> ActionIcons.BookmarkFilled
    SelectionAction.DICTIONARY -> Icons.AutoMirrored.Filled.MenuBook
    SelectionAction.CUSTOM -> Icons.AutoMirrored.Filled.OpenInNew
}

fun SelectionAction.label(): Int = when (this) {
    SelectionAction.HIGHLIGHT -> R.string.action_highlight
    SelectionAction.UNDERLINE -> R.string.action_underline
    SelectionAction.STRIKE -> R.string.action_strike
    SelectionAction.NOTE -> R.string.action_note
    SelectionAction.QUOTE -> R.string.action_quote
    SelectionAction.MEANING -> R.string.action_meaning
    SelectionAction.TRANSLATE -> R.string.action_translate
    SelectionAction.SAVE_WORD -> R.string.action_save_word
    SelectionAction.COPY -> R.string.action_copy
    SelectionAction.SHARE -> R.string.action_share
    SelectionAction.SHARE_IMAGE -> R.string.action_share_image
    SelectionAction.SEARCH_BOOK -> R.string.action_search_book
    SelectionAction.SEARCH_WEB -> R.string.action_search_web
    SelectionAction.SPEAK -> R.string.action_speak
    SelectionAction.SELECT_SENTENCE -> R.string.action_sentence
    SelectionAction.SELECT_PARAGRAPH -> R.string.action_paragraph
    SelectionAction.BOOKMARK -> R.string.action_bookmark
    SelectionAction.DICTIONARY -> R.string.action_dictionary
    SelectionAction.CUSTOM -> R.string.action_custom
}

fun SelectionAction.shortLabel(): Int = when (this) {
    SelectionAction.HIGHLIGHT -> R.string.action_highlight
    SelectionAction.UNDERLINE -> R.string.action_underline
    SelectionAction.STRIKE -> R.string.action_strike
    SelectionAction.NOTE -> R.string.action_note
    SelectionAction.QUOTE -> R.string.action_quote_short
    SelectionAction.MEANING -> R.string.action_meaning
    SelectionAction.TRANSLATE -> R.string.action_translate
    SelectionAction.SAVE_WORD -> R.string.action_save_word_short
    SelectionAction.COPY -> R.string.action_copy
    SelectionAction.SHARE -> R.string.action_share
    SelectionAction.SHARE_IMAGE -> R.string.action_share_image_short
    SelectionAction.SEARCH_BOOK -> R.string.action_search_book_short
    SelectionAction.SEARCH_WEB -> R.string.action_search_web_short
    SelectionAction.SPEAK -> R.string.action_speak_short
    SelectionAction.SELECT_SENTENCE -> R.string.action_sentence_short
    SelectionAction.SELECT_PARAGRAPH -> R.string.action_paragraph_short
    SelectionAction.BOOKMARK -> R.string.action_bookmark
    SelectionAction.DICTIONARY -> R.string.action_dictionary_short
    SelectionAction.CUSTOM -> R.string.action_custom_short
}

/**
 * Places the selection toolbar outside [anchor] so it never covers the highlighted text or
 * Android's bottom selection handles: prefers above, falls back to below, and for very tall
 * multi-line selections pins to whichever side of the screen has more room.
 */
private class AboveAnchor(
    private val anchor: Rect,
    private val aboveGapPx: Int,
    private val belowGapPx: Int,
    private val topSafePx: Int,
    private val bottomSafePx: Int,
    private val sidePadPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - sidePadPx).coerceAtLeast(sidePadPx)
        val x = (anchor.center.x - popupContentSize.width / 2f).toInt().coerceIn(sidePadPx.coerceAtMost(maxX), maxX)
        val selTop = anchor.top.toInt().coerceIn(0, windowSize.height)
        val selBottom = anchor.bottom.toInt().coerceIn(selTop, windowSize.height)
        val maxY = (windowSize.height - popupContentSize.height - bottomSafePx).coerceAtLeast(0)
        val minY = topSafePx.coerceAtMost(maxY)

        val aboveY = selTop - popupContentSize.height - aboveGapPx
        val belowY = selBottom + belowGapPx
        val spaceAbove = (selTop - minY).coerceAtLeast(0)
        val spaceBelow = (windowSize.height - bottomSafePx - selBottom).coerceAtLeast(0)

        val y = when {
            aboveY >= minY -> aboveY
            belowY <= maxY -> belowY
            spaceAbove >= spaceBelow -> minY
            else -> maxY
        }
        return IntOffset(x, y)
    }
}

/**
 * Floating toolbar shown over a text selection. The first row offers the highlight colours, the second
 * row the configured actions in the user's order.
 */
@Composable
fun SelectionToolbar(
    anchor: Rect,
    actions: List<SelectionActionConfig>,
    customActions: List<CustomAction>,
    currentColor: HighlightColor?,
    onHighlight: (HighlightColor, HighlightStyle) -> Unit,
    onAction: (SelectionAction) -> Unit,
    onCustom: (CustomAction) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    onOpenRadial: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val provider = remember(anchor, density) {
        with(density) {
            AboveAnchor(
                anchor = anchor,
                aboveGapPx = 16.dp.roundToPx(),
                belowGapPx = 38.dp.roundToPx(),
                topSafePx = 48.dp.roundToPx(),
                bottomSafePx = 24.dp.roundToPx(),
                sidePadPx = 8.dp.roundToPx(),
            )
        }
    }
    val shape = MaterialTheme.shapes.extraLarge
    GlassPopupWindow(popupPositionProvider = provider, onDismissRequest = onDismiss, properties = PopupProperties(focusable = false)) {
        Surface(
            shape = shape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 0.dp,
            modifier = Modifier.widthIn(max = 408.dp).padding(horizontal = 8.dp),
        ) {
            Column(Modifier.glassFinish(GlassFinishRole.Dock, shape, GlassBackdrop.AlreadyBlurred).padding(vertical = 6.dp)) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HighlightColor.entries.forEach { c ->
                        val name = stringResource(c.label())
                        val mark = animateMotionFloat(if (c == currentColor) 1f else 0f, "selection-swatch")
                        Box(
                            Modifier.size(48.dp).clickable { onHighlight(c, HighlightStyle.HIGHLIGHT) }
                                .semantics { contentDescription = name; selected = c == currentColor },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(28.dp).graphicsLayer {
                                    scaleX = 1f + .22f * mark.value
                                }.background(Color(c.argb), CircleShape)
                                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = .14f), CircleShape),
                            )
                            Icon(ActionIcons.Check, null, Modifier.size(18.dp).graphicsLayer {
                                alpha = mark.value
                                scaleX = .6f + .4f * mark.value
                                scaleY = scaleX
                            }, tint = Color.Black)
                        }
                    }
                    if (onDelete != null || onOpenRadial != null) {
                        Spacer(Modifier.weight(1f))
                    }
                    if (onOpenRadial != null) {
                        GlassIconButton(onClick = onOpenRadial) {
                            Icon(Icons.Default.Apps, stringResource(R.string.action_radial), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (onDelete != null) {
                        GlassIconButton(onClick = onDelete) {
                            Icon(ActionIcons.Delete, stringResource(R.string.action_delete_highlight))
                        }
                    }
                }
                androidx.compose.material3.HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                )
                val incognito = LocalIncognito.current
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    actions.filter {
                        it.enabled &&
                            it.action != SelectionAction.CUSTOM &&
                            (!incognito || (it.action != SelectionAction.SHARE && it.action != SelectionAction.SHARE_IMAGE))
                    }.forEach { cfg ->
                        val label = stringResource(cfg.action.label())
                        GlassIconButton(onClick = {
                            when (cfg.action) {
                                SelectionAction.HIGHLIGHT -> onHighlight(currentColor ?: HighlightColor.YELLOW, HighlightStyle.HIGHLIGHT)
                                SelectionAction.UNDERLINE -> onHighlight(currentColor ?: HighlightColor.BLUE, HighlightStyle.UNDERLINE)
                                SelectionAction.STRIKE -> onHighlight(currentColor ?: HighlightColor.PINK, HighlightStyle.STRIKETHROUGH)
                                else -> onAction(cfg.action)
                            }
                        }) { Icon(cfg.action.icon(), label) }
                    }
                    if (actions.any { it.enabled && it.action == SelectionAction.CUSTOM }) {
                        customActions.forEach { ca ->
                            Surface(
                                onClick = { onCustom(ca) },
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.padding(6.dp),
                            ) { Text(ca.label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) }
                        }
                    }
                }
            }
        }
    }
}

fun HighlightColor.label(): Int = when (this) {
    HighlightColor.YELLOW -> R.string.color_yellow
    HighlightColor.GREEN -> R.string.color_green
    HighlightColor.BLUE -> R.string.color_blue
    HighlightColor.PINK -> R.string.color_pink
    HighlightColor.PURPLE -> R.string.color_purple
}
