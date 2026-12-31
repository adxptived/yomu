package app.yomu.core.ui.components

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuItem
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import app.yomu.core.ui.R
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** Global handler to translate selected text from any SelectionContainer or text field. */
val LocalTextTranslate = compositionLocalOf<((String) -> Unit)?> { null }

private data class LegacyTextToolbarRequest(
    val rect: Rect,
    val onCopyRequested: (() -> Unit)?,
    val onPasteRequested: (() -> Unit)?,
    val onCutRequested: (() -> Unit)?,
    val onSelectAllRequested: (() -> Unit)?,
)

private class ActiveContextMenu(
    val dataProvider: TextContextMenuDataProvider,
    val session: TextContextMenuSession,
)

/**
 * Provides custom [LocalTextContextMenuToolbarProvider] (Compose 1.10+) and [LocalTextToolbar]
 * rendered with Yomu's non-focusable [RadialMenu] so that text selection handles remain retained
 * while the menu is open, and adds a Translate action wired to [onTranslate].
 */
@Composable
fun YomuTextToolbarHost(
    onTranslate: ((String) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val translateHandler by rememberUpdatedState(onTranslate)

    var hostCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var activeMenu by remember { mutableStateOf<ActiveContextMenu?>(null) }
    var legacyRequest by remember { mutableStateOf<LegacyTextToolbarRequest?>(null) }

    val contextMenuProvider = remember {
        object : TextContextMenuProvider {
            override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
                var continuation: CancellableContinuation<Unit>? = null
                val session = object : TextContextMenuSession {
                    override fun close() {
                        val cont = continuation
                        continuation = null
                        if (cont != null && cont.isActive) {
                            cont.resume(Unit)
                        }
                    }
                }
                val entry = ActiveContextMenu(dataProvider, session)
                activeMenu = entry
                try {
                    suspendCancellableCoroutine<Unit> { cont ->
                        continuation = cont
                        cont.invokeOnCancellation {
                            if (activeMenu === entry) activeMenu = null
                        }
                    }
                } finally {
                    if (activeMenu === entry) activeMenu = null
                }
            }
        }
    }

    val legacyToolbar = remember {
        object : TextToolbar {
            override val status: TextToolbarStatus
                get() = if (legacyRequest != null) TextToolbarStatus.Shown else TextToolbarStatus.Hidden

            override fun showMenu(
                rect: Rect,
                onCopyRequested: (() -> Unit)?,
                onPasteRequested: (() -> Unit)?,
                onCutRequested: (() -> Unit)?,
                onSelectAllRequested: (() -> Unit)?,
            ) {
                if (onCopyRequested == null && onPasteRequested == null && onCutRequested == null && onSelectAllRequested == null) {
                    legacyRequest = null
                    return
                }
                legacyRequest = LegacyTextToolbarRequest(
                    rect = rect,
                    onCopyRequested = onCopyRequested,
                    onPasteRequested = onPasteRequested,
                    onCutRequested = onCutRequested,
                    onSelectAllRequested = onSelectAllRequested,
                )
            }

            override fun hide() {
                legacyRequest = null
            }
        }
    }

    fun copyAndTranslate(triggerCopy: () -> Unit) {
        val currentTranslate = translateHandler ?: return
        scope.launch {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val before = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
            triggerCopy()
            var selected: String? = null
            // Compose LocalClipboard writes asynchronously on a coroutine; poll briefly.
            repeat(8) { attempt ->
                val current = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                if (!current.isNullOrBlank() && (current != before || attempt >= 2)) {
                    selected = current
                    return@repeat
                }
                delay(25L)
            }
            selected?.takeIf { it.isNotBlank() }?.let { currentTranslate(it) }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { hostCoords = it },
    ) {
        CompositionLocalProvider(
            LocalTextContextMenuToolbarProvider provides contextMenuProvider,
            LocalTextToolbar provides legacyToolbar,
            LocalTextTranslate provides onTranslate,
        ) {
            content()
        }

        val menu = activeMenu
        val coords = hostCoords
        if (menu != null && coords != null && coords.isAttached) {
            val data = menu.dataProvider.data()
            val translateLabel = stringResource(R.string.translate)
            val menuItems = data.components
                .filterIsInstance<TextContextMenuItem>()
                .distinctBy { it.label }
            val copyItem = menuItems.firstOrNull { it.key == TextContextMenuKeys.CopyKey }

            val quickItems = buildList {
                menuItems.forEachIndexed { idx, item ->
                    val icon = when (item.key) {
                        TextContextMenuKeys.CopyKey -> Icons.Default.ContentCopy
                        TextContextMenuKeys.CutKey -> Icons.Default.ContentCut
                        TextContextMenuKeys.PasteKey -> Icons.Default.ContentPaste
                        TextContextMenuKeys.SelectAllKey -> Icons.Default.SelectAll
                        else -> Icons.AutoMirrored.Filled.OpenInNew
                    }
                    add(
                        QuickMenuItem(
                            key = "ctx_${item.key}_$idx",
                            icon = icon,
                            label = item.label,
                        ) {
                            item.onClick(menu.session)
                        },
                    )
                    if (item === copyItem && translateHandler != null) {
                        add(
                            QuickMenuItem(
                                key = "ctx_translate",
                                icon = Icons.Default.Translate,
                                label = translateLabel,
                            ) {
                                val noOpSession = object : TextContextMenuSession {
                                    override fun close() = Unit
                                }
                                copyAndTranslate { item.onClick(noOpSession) }
                                menu.session.close()
                            },
                        )
                    }
                }
            }

            if (quickItems.isNotEmpty()) {
                val localBounds = menu.dataProvider.contentBounds(coords)
                val topLeft = coords.localToWindow(localBounds.topLeft)
                val windowBounds = Rect(topLeft, localBounds.size)
                FloatingTextActionBar(
                    bounds = windowBounds,
                    items = quickItems,
                    onDismiss = { menu.session.close() },
                )
            }
        } else {
            val active = legacyRequest
            if (active != null) {
                val copyLabel = stringResource(R.string.copy)
                val translateLabel = stringResource(R.string.translate)
                val cutLabel = stringResource(android.R.string.cut)
                val pasteLabel = stringResource(android.R.string.paste)
                val selectAllLabel = stringResource(android.R.string.selectAll)
                val items = buildList {
                    active.onCopyRequested?.let { onCopy ->
                        add(QuickMenuItem("copy", Icons.Default.ContentCopy, copyLabel) { onCopy() })
                        if (translateHandler != null) {
                            add(QuickMenuItem("translate", Icons.Default.Translate, translateLabel) { copyAndTranslate(onCopy) })
                        }
                    }
                    active.onCutRequested?.let { onCut ->
                        add(QuickMenuItem("cut", Icons.Default.ContentCut, cutLabel) { onCut() })
                    }
                    active.onPasteRequested?.let { onPaste ->
                        add(QuickMenuItem("paste", Icons.Default.ContentPaste, pasteLabel) { onPaste() })
                    }
                    active.onSelectAllRequested?.let { onSelectAll ->
                        add(QuickMenuItem("select_all", Icons.Default.SelectAll, selectAllLabel) { onSelectAll() })
                    }
                }
                if (items.isNotEmpty()) {
                    FloatingTextActionBar(
                        bounds = active.rect,
                        items = items,
                        onDismiss = { legacyRequest = null },
                    )
                }
            }
        }
    }
}

/**
 * Compact non-focusable Liquid Glass floating toolbar for text selection (Copy, Translate, Select all, etc.).
 * Keeps native text selection handles intact without popping up the full radial wheel over descriptions.
 */
@Composable
private fun FloatingTextActionBar(
    bounds: Rect,
    items: List<QuickMenuItem>,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val marginPx = with(density) { 12.dp.roundToPx() }
    val aboveGapPx = with(density) { 12.dp.roundToPx() }
    val belowGapPx = with(density) { 28.dp.roundToPx() }
    val topSafePx = with(density) { 48.dp.roundToPx() }

    val positionProvider = remember(bounds, marginPx, aboveGapPx, belowGapPx, topSafePx) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
                val x = (bounds.center.x.roundToInt() - popupContentSize.width / 2).coerceIn(marginPx, maxX)
                val aboveY = bounds.top.roundToInt() - popupContentSize.height - aboveGapPx
                val belowY = bounds.bottom.roundToInt() + belowGapPx
                val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(topSafePx)
                val y = if (aboveY >= topSafePx) aboveY else belowY.coerceIn(topSafePx, maxY)
                return IntOffset(x, y)
            }
        }
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = false, clippingEnabled = false),
    ) {
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .glassDropdownFinish(CircleShape)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(CircleShape)
                            .clickable {
                                item.onClick()
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            item.icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            item.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
