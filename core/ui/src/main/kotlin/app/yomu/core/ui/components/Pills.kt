package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens

/** One pill of a [PillTabRow]: [count] is drawn after the label in a lighter tone. */
data class PillTab(val key: String, val label: String, val count: Int? = null, val icon: ImageVector? = null)

/**
 * A row of rounded tabs (the library's All · Online · user tabs): the selected one is highlighted with neutral glass, the
 * others sit on a soft surface. [onLongPress] opens a tab's actions, [onAdd] draws a trailing "+" pill. The row
 * scrolls the selected tab into view when it is selected or restored.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PillTabRow(
    tabs: List<PillTab>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: ((String) -> Unit)? = null,
    addLabel: String? = null,
    onAdd: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = Dimens.l),
) {
    val selectedTab = remember(selected) { BringIntoViewRequester() }
    var selectedPlaced by remember(selected) { mutableStateOf(false) }
    LaunchedEffect(selectedTab, selectedPlaced) {
        if (selectedPlaced) selectedTab.bringIntoView()
    }
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), overscrollEffect = null).padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val interaction = remember(tab.key) { MutableInteractionSource() }
            val isSelected = tab.key == selected
            val selection by animateMotionFloat(if (isSelected) 1f else 0f, "pill-tab-lift")
            val accentInk = glassAccentContentColor()
            val fg by animateColorAsState(
                targetValue = if (isSelected) accentInk else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = motionSpec(tween(YomuMotion.SELECTION_MOVE_MS, easing = GlassEase)),
                label = "pill-tab-fg",
            )
            val longPress = onLongPress?.let { { it(tab.key) } }
            val spoken = tab.count?.let { "${tab.label} ($it)" } ?: tab.label
            val reveal = if (isSelected) {
                Modifier.bringIntoViewRequester(selectedTab).onPlaced { selectedPlaced = true }
            } else {
                Modifier
            }
            Row(
                reveal.minimumInteractiveComponentSize().heightIn(min = 36.dp)
                    .graphicsLayer { translationY = -1.5.dp.toPx() * 4f * selection * (1f - selection) }
                    .glassBarControl(
                        interaction,
                        role = if (isSelected) GlassFinishRole.Tool else GlassFinishRole.Search,
                        accent = isSelected,
                    )
                    .combinedClickable(interaction, glassIndication(), onClick = { onSelect(tab.key) }, onLongClick = longPress)
                    .clearAndSetSemantics {
                        text = AnnotatedString(spoken)
                        role = Role.Tab
                        this.selected = isSelected
                        onClick { onSelect(tab.key); true }
                        if (longPress != null) onLongClick { longPress(); true }
                    }
                    .padding(horizontal = Dimens.m, vertical = Dimens.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tab.icon?.let { Icon(it, null, Modifier.size(18.dp).selectionLift(isSelected), tint = fg) }
                Text(
                    tab.label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium,
                    ),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 180.dp),
                )
                tab.count?.let {
                    AnimatedCounter(
                        count = it,
                        style = MaterialTheme.typography.labelMedium,
                        color = fg.copy(alpha = 0.78f),
                    )
                }
            }
        }
        if (onAdd != null) {
            val addInteraction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .minimumInteractiveComponentSize()
                    .size(36.dp)
                    .glassBarControl(addInteraction, GlassFinishRole.Tool)
                    .combinedClickable(interactionSource = addInteraction, indication = glassIndication(), onClick = onAdd)
                    .semantics { addLabel?.let { contentDescription = it }; role = Role.Button },
                contentAlignment = Alignment.Center,
            ) {
                Icon(ActionIcons.Add, null, Modifier.size(20.dp).actionIconPress(addInteraction), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Interaction source of the enclosing [GlassPill], so icons inside react to presses without adding a second target. */
val LocalGlassPillInteraction = androidx.compose.runtime.compositionLocalOf<MutableInteractionSource?> { null }

/** One outline for the fill, selection and ripple. Keep Material touch padding outside the glass. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlassPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accent: Boolean = false,
    contentColor: Color = if (accent) glassAccentContentColor() else MaterialTheme.colorScheme.onSurface,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val highlight by animateColorAsState(
        if (selected && !accent) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f) else Color.Transparent,
        motionSpec(tween(YomuMotion.SELECTION_MOVE_MS, easing = GlassEase)),
        label = "glass-pill-selection",
    )
    val clickMod = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = source,
            indication = glassIndication(),
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(source, glassIndication(), role = Role.Button, onClick = onClick)
    }
    Box(
        modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .glassBarControl(
                source = source,
                role = if (accent) GlassFinishRole.Tool else GlassFinishRole.Search,
                accent = accent,
                highlight = highlight,
            )
            .then(clickMod),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalGlassPillInteraction provides source,
        ) { content() }
    }
}

/** A rounded toolbar button with an icon and a label (Filter · Sort); [badge] > 0 shows a small counter. */
@Composable
fun ToolbarPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Int = 0,
    leading: (@Composable () -> Unit)? = null,
    ellipsize: Boolean = true,
) {
    val active = badge > 0
    GlassPill(
        onClick = onClick,
        selected = active,
        accent = active,
        modifier = modifier,
    ) {
        val pillInteraction = LocalGlassPillInteraction.current
        val iconMotion = if (pillInteraction != null) Modifier.actionIconPress(pillInteraction) else Modifier
        Row(
            Modifier.yomuAnimateContentSize(YomuMotion.SELECTION_MOVE_MS)
                .padding(start = Dimens.m, end = if (active) Dimens.s else Dimens.l, top = Dimens.s, bottom = Dimens.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(iconMotion, contentAlignment = Alignment.Center) {
                if (leading != null) leading() else Icon(icon, null, Modifier.size(18.dp))
            }
            Text(
                label,
                if (ellipsize) Modifier.weight(1f, fill = false) else Modifier,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            if (active) {
                val ink = LocalContentColor.current
                Box(
                    Modifier.defaultMinSize(20.dp, 20.dp).clip(CircleShape).background(ink.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedCounter(
                        count = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = ink,
                    )
                }
            }
        }
    }
}

/** A round tonal icon button (screen headers). [size] keeps the touch target at 48 dp even when the visual is smaller. */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    size: androidx.compose.ui.unit.Dp = Dimens.touch - 4.dp,
    glyph: (@Composable () -> Unit)? = null,
) {
    GlassPill(
        onClick = onClick,
        selected = highlighted,
        contentColor = if (highlighted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.minimumInteractiveComponentSize().size(size).semantics { this.contentDescription = contentDescription },
    ) {
        val pillInteraction = LocalGlassPillInteraction.current
        val iconMotion = if (pillInteraction != null) Modifier.actionIconPress(pillInteraction) else Modifier
        Box(iconMotion, contentAlignment = Alignment.Center) {
            if (glyph != null) glyph() else Icon(icon, null, Modifier.size(if (size >= Dimens.touch) 22.dp else 20.dp))
        }
    }
}

/** An active filter shown under the toolbar; tapping it removes the filter. */
@Composable
fun RemovableChip(label: String, onRemove: () -> Unit, removeLabel: String = stringResource(R.string.clear)) {
    GlassPill(
        onClick = onRemove,
        modifier = Modifier.semantics { contentDescription = "$label, $removeLabel" },
    ) {
        val pillInteraction = LocalGlassPillInteraction.current
        val iconMotion = if (pillInteraction != null) Modifier.actionIconPress(pillInteraction) else Modifier
        Row(Modifier.padding(start = Dimens.m, end = Dimens.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Text(label, Modifier.widthIn(max = 220.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(ActionIcons.Close, null, Modifier.size(16.dp).then(iconMotion))
        }
    }
}

/** A tab in [TabsPickerSheet]: on, off, or partly on (only some of the chosen items are in it). */
data class TabOption(val id: Long, val name: String, val state: ToggleableState)

/**
 * Multi-select list of the library tabs with a "New tab" row. The caller owns the selection: [onToggle] flips a tab,
 * [onCreate] makes a new one (callers usually tick it right away). [onConfirm] defaults to closing the sheet.
 */
@Composable
fun TabsPickerSheet(
    title: String,
    tabs: List<TabOption>,
    onToggle: (Long) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    confirmLabel: String? = null,
    onConfirm: (() -> Unit)? = null,
) {
    var creating by remember { mutableStateOf(false) }
    YomuSheet(onDismiss = onDismiss) {
        val sheetDismiss = LocalSheetDismiss.current ?: onDismiss
        FilterSheetBody(
            actionLabel = confirmLabel ?: stringResource(R.string.done),
            onAction = { onConfirm?.invoke() ?: sheetDismiss() },
        ) {
            SheetTitle(title, trailing = {
            GlassIconButton(onClick = sheetDismiss) {
                Icon(ActionIcons.Close, stringResource(R.string.close))
            }
        })
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.l).padding(bottom = Dimens.s),
                )
            }
            if (tabs.isEmpty()) {
                Text(
                    stringResource(R.string.tabs_none_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.s),
                )
            } else {
                SettingsGroup {
                    tabs.forEachIndexed { index, t ->
                        if (index > 0) SheetRowDivider()
                        val active = t.state != ToggleableState.Off
                        val colors = MaterialTheme.colorScheme
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = Dimens.touch)
                                .clip(MaterialTheme.shapes.medium)
                                .triStateToggleable(state = t.state, role = Role.Checkbox, onClick = { onToggle(t.id) })
                                .padding(horizontal = Dimens.m, vertical = Dimens.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                        ) {
                            Box(
                                Modifier.size(36.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (active) Icons.Outlined.FolderOpen else Icons.Outlined.Folder,
                                    null, Modifier.size(20.dp),
                                    tint = if (active) colors.primary else colors.onSurfaceVariant,
                                )
                            }
                            Text(t.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            TabChoiceMark(t.state)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Dimens.l)
                    .heightIn(min = Dimens.touch)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button) { creating = true }
                    .padding(horizontal = Dimens.xs, vertical = Dimens.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Icon(ActionIcons.Add, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.tabs_new), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (creating) {
        TextInputDialog(
            title = stringResource(R.string.tabs_new),
            label = stringResource(R.string.tabs_name),
            onConfirm = onCreate,
            onDismiss = { creating = false },
        )
    }
}

/** Long-press actions of a library tab: rename, move left or right, delete (with a confirmation). */
@Composable
fun TabActionsSheet(
    name: String,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onRename: (String) -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var dismissSheet: () -> Unit = onDismiss
    YomuSheet(onDismiss = onDismiss) {
        dismissSheet = LocalSheetDismiss.current ?: onDismiss
        SheetTitle(name, trailing = {
            GlassIconButton(onClick = dismissSheet) {
                Icon(ActionIcons.Close, stringResource(R.string.close))
            }
        })
        SettingsGroup {
            SheetAction(ActionIcons.Edit, stringResource(R.string.rename), showChevron = true) { renaming = true }
            if (canMoveLeft) {
                SheetRowDivider()
                SheetAction(ActionIcons.Back, stringResource(R.string.tabs_move_left)) { onMove(-1); dismissSheet() }
            }
            if (canMoveRight) {
                SheetRowDivider()
                SheetAction(ActionIcons.Forward, stringResource(R.string.tabs_move_right)) { onMove(1); dismissSheet() }
            }
        }
        SettingsGroup {
            SheetAction(ActionIcons.Delete, stringResource(R.string.tabs_delete), destructive = true) { deleting = true }
        }
    }
    if (renaming) {
        TextInputDialog(
            title = stringResource(R.string.rename),
            initial = name,
            label = stringResource(R.string.tabs_name),
            onConfirm = { onRename(it); dismissSheet() },
            onDismiss = { renaming = false },
        )
    }
    if (deleting) {
        ConfirmDialog(
            title = stringResource(R.string.tabs_delete),
            text = stringResource(R.string.tabs_delete_text, name),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = { onDelete(); dismissSheet() },
            onDismiss = { deleting = false },
            destructive = true,
        )
    }
}

/** Tri-state of a tab for [chosen] items of which [inTab] are already in it. */
fun tabState(inTab: Int, chosen: Int): ToggleableState = when {
    chosen <= 0 || inTab <= 0 -> ToggleableState.Off
    inTab >= chosen -> ToggleableState.On
    else -> ToggleableState.Indeterminate
}
