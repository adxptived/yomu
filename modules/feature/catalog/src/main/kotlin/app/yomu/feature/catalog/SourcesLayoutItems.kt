package app.yomu.feature.catalog

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material3.LocalContentColor
import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.PinTiltIcon
import app.yomu.core.ui.components.actionIconPress
import app.yomu.core.ui.components.motionSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.YomuListItem
import app.yomu.core.ui.components.glassAccentContentColor
import app.yomu.core.ui.components.glassBarControl
import app.yomu.core.ui.components.glassIndication
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.yomu.core.ui.R as CoreR
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassPill
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.PulseClickable
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDropdownMenu
import app.yomu.core.ui.components.YomuMenuItem
import app.yomu.core.ui.components.YomuSegmentedTab
import app.yomu.core.ui.components.YomuSegmentedTabs
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.yomuCardBorder
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.source.SourceHealth
import app.yomu.data.source.SourceInfo
import app.yomu.domain.catalog.SourcesListLayout

internal fun SourcesListLayout.icon(): ImageVector = when (this) {
    SourcesListLayout.LIST -> Icons.Outlined.ViewAgenda
    SourcesListLayout.COMPACT -> Icons.AutoMirrored.Outlined.ViewList
    SourcesListLayout.CARDS -> Icons.Filled.GridView
    SourcesListLayout.GRID -> Icons.Filled.Apps
}

internal fun SourcesListLayout.labelRes(): Int = when (this) {
    SourcesListLayout.LIST -> R.string.sources_layout_list
    SourcesListLayout.COMPACT -> R.string.sources_layout_compact
    SourcesListLayout.CARDS -> R.string.sources_layout_cards
    SourcesListLayout.GRID -> R.string.sources_layout_grid
}

@Composable
internal fun SourcesLayoutSwitcher(
    layout: SourcesListLayout,
    onSelect: (SourcesListLayout) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = SourcesListLayout.entries.map { mode ->
        YomuSegmentedTab(
            key = mode.name,
            label = stringResource(mode.labelRes()),
            icon = mode.icon(),
        )
    }
    YomuSegmentedTabs(
        tabs = tabs,
        selectedKey = layout.name,
        onSelect = { key ->
            SourcesListLayout.entries.firstOrNull { it.name == key }?.let(onSelect)
        },
        modifier = modifier,
    )
}

@Composable
private fun sourceKindLabel(kind: SourceInfo.Kind): String = when (kind) {
    SourceInfo.Kind.BUILT_IN -> stringResource(R.string.source_kind_builtin)
    SourceInfo.Kind.EXTENSION -> stringResource(R.string.source_kind_extension)
    SourceInfo.Kind.OPDS -> "OPDS"
    SourceInfo.Kind.SERVER -> stringResource(R.string.source_kind_server)
    SourceInfo.Kind.LOCAL -> stringResource(R.string.source_kind_local)
}

internal fun sectionCardShape(index: Int, lastIndex: Int): Shape {
    val top = if (index == 0) 24.dp else 0.dp
    val bottom = if (index == lastIndex) 24.dp else 0.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

private data class SourceDisplayMeta(
    val languageOrCount: String?,
    val disabledLabel: String?,
    val hiddenLabel: String?,
    val availability: String?,
    val warning: String?,
)

@Composable
private fun sourceDisplayMeta(
    group: GroupedSource,
    health: SourceHealth?,
    checking: Boolean,
): SourceDisplayMeta {
    val s = group.active
    val languageOrCount = if (group.variants.size <= 1) {
        s.lang.takeIf { it.isNotBlank() && s.kind != SourceInfo.Kind.LOCAL }?.let { langLabel(it, single = true) }
    } else {
        pluralStringResource(R.plurals.catalog_source_languages_count, group.variants.size, group.variants.size)
    }
    val disabledLabel = if (!s.enabled) stringResource(R.string.source_disabled) else null
    val hiddenLabel = if (s.hidden) stringResource(R.string.source_hidden) else null
    val lastError = health?.lastError
    val warning = when {
        checking -> null
        lastError != null -> errorMessage(lastError)
        health?.slow == true -> stringResource(R.string.source_slow)
        else -> null
    }
    val availability = when {
        checking -> stringResource(R.string.source_check_running)
        s.kind != SourceInfo.Kind.LOCAL && warning == null && (health?.lastSuccessAt ?: 0L) > 0L ->
            stringResource(R.string.source_responding)
        else -> null
    }
    return SourceDisplayMeta(
        languageOrCount = languageOrCount,
        disabledLabel = disabledLabel,
        hiddenLabel = hiddenLabel,
        availability = availability,
        warning = warning,
    )
}

@Composable
private fun SourceGroupActionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    group: GroupedSource,
    checking: Boolean,
    includeLanguageOptions: Boolean,
    onOpen: () -> Unit,
    onSwitchLanguage: (SourceInfo) -> Unit,
    onPin: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onCheckAvailability: () -> Unit,
    onToggleEnabled: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleExtHidden: (String) -> Unit,
    onPickFolder: () -> Unit,
    onRemoveOpds: () -> Unit,
) {
    val s = group.active
    YomuDropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        YomuMenuItem(
            text = stringResource(R.string.ext_open_source),
            icon = Icons.Outlined.Public,
            onClick = { onDismiss(); onOpen() },
        )
        YomuMenuItem(
            text = stringResource(if (group.pinned) R.string.source_unpin else R.string.source_pin),
            icon = if (group.pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
            onClick = { onDismiss(); onPin() },
        )
        if (includeLanguageOptions && group.variants.size > 1) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            group.variants.forEach { variant ->
                val isSelected = variant.id == s.id
                YomuMenuItem(
                    text = langLabel(variant.lang, single = true),
                    icon = Icons.Filled.Translate,
                    selected = isSelected,
                    onClick = {
                        onDismiss()
                        if (!isSelected) onSwitchLanguage(variant)
                    },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
        }
        if (s.hasSettings) {
            YomuMenuItem(
                text = stringResource(R.string.source_settings),
                icon = ActionIcons.Adjust,
                onClick = { onDismiss(); onOpenSettings() },
            )
        }
        s.webUrl?.takeIf { it.isNotBlank() }?.let { url ->
            YomuMenuItem(
                text = stringResource(R.string.source_open_browser),
                icon = Icons.Filled.OpenInBrowser,
                onClick = { onDismiss(); onOpenBrowser(url) },
            )
        }
        if (s.kind != SourceInfo.Kind.LOCAL && (s.capabilities.popular || s.capabilities.latest) && !checking) {
            YomuMenuItem(
                text = stringResource(R.string.source_check_availability),
                icon = ActionIcons.Refresh,
                onClick = { onDismiss(); onCheckAvailability() },
            )
        }
        YomuMenuItem(
            text = stringResource(if (s.enabled) R.string.source_disable else R.string.source_enable),
            icon = if (s.enabled) Icons.Outlined.Block else Icons.Outlined.CheckCircle,
            onClick = { onDismiss(); onToggleEnabled() },
        )
        if (!s.extensionHidden || s.individuallyHidden) {
            YomuMenuItem(
                text = stringResource(if (s.individuallyHidden) R.string.source_unhide else R.string.source_hide),
                icon = if (s.individuallyHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                onClick = { onDismiss(); onToggleHidden() },
            )
        }
        s.extensionPkg?.let { pkg ->
            YomuMenuItem(
                text = stringResource(
                    if (s.extensionHidden) R.string.source_unhide_extension else R.string.source_hide_extension,
                    s.extensionName ?: pkg,
                ),
                icon = if (s.extensionHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                onClick = { onDismiss(); onToggleExtHidden(pkg) },
            )
        }
        if (s.kind == SourceInfo.Kind.LOCAL) {
            YomuMenuItem(
                text = stringResource(R.string.catalog_local_folder),
                icon = Icons.Filled.Folder,
                onClick = { onDismiss(); onPickFolder() },
            )
        }
        if (s.removable) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            YomuMenuItem(
                text = stringResource(R.string.source_remove),
                icon = ActionIcons.Delete,
                destructive = true,
                onClick = { onDismiss(); onRemoveOpds() },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun GroupedSourceRow(
    group: GroupedSource,
    health: SourceHealth?,
    checking: Boolean,
    editing: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onSwitchLanguage: (SourceInfo) -> Unit,
    onPin: () -> Unit,
    onCheckAvailability: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleEnabled: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleExtHidden: (String) -> Unit,
    onPickFolder: () -> Unit,
    onRemoveOpds: () -> Unit,
    onLongClick: () -> Unit,
) {
    val s = group.active
    val meta = sourceDisplayMeta(group, health, checking)
    val subtitle = listOfNotNull(
        meta.languageOrCount,
        meta.disabledLabel,
        meta.hiddenLabel,
        meta.availability,
    ).joinToString(" · ")
    val errorColor = MaterialTheme.colorScheme.error
    val slowColor = MaterialTheme.colorScheme.tertiary
    var langMenuOpen by remember { mutableStateOf(false) }
    var rowMenuOpen by remember(s.id) { mutableStateOf(false) }

    YomuListItem(
                headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                Text(
                    text = group.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f, fill = false),
                )
                when {
                    checking -> ExpressiveLoadingIndicator(Modifier.size(12.dp))
                    health?.lastError != null -> Box(Modifier.size(8.dp).clip(CircleShape).background(errorColor))
                    health?.slow == true -> Box(Modifier.size(8.dp).clip(CircleShape).background(slowColor))
                }
            }
        },
        supportingContent = {
            Column(Modifier.padding(top = Dimens.xs), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    SourceContentBadge(s)
                    if (s.kind != SourceInfo.Kind.LOCAL && s.lang.isNotBlank() && group.variants.size <= 1) {
                        SourceBadge(
                            shortLanguageCode(s.lang),
                            MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    SourceKindBadge(s.kind)
                    if (group.isNsfw) {
                        SourceBadge(
                            stringResource(R.string.ext_nsfw),
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                if (subtitle.isNotEmpty() || meta.warning != null) {
                    Text(
                        buildAnnotatedString {
                            append(subtitle)
                            if (meta.warning != null) {
                                if (subtitle.isNotEmpty()) append(" · ")
                                withStyle(SpanStyle(color = errorColor)) { append(meta.warning) }
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        leadingContent = { SourceIcon(s) },
        trailingContent = {
            if (editing) {
                YomuCheckbox(checked = selected, onCheckedChange = null)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (group.variants.size > 1) {
                        Box(Modifier.padding(end = Dimens.xxs)) {
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
                                GlassPill(onClick = { langMenuOpen = true }) {
                                    Row(
                                        Modifier.padding(start = Dimens.s, end = Dimens.xxs, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(shortLanguageCode(s.lang), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                        Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(16.dp))
                                    }
                                }
                            }
                            YomuDropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                                group.variants.forEach { variant ->
                                    val isSelected = variant.id == s.id
                                    YomuMenuItem(
                                        text = langLabel(variant.lang, single = true),
                                        selected = isSelected,
                                        onClick = {
                                            langMenuOpen = false
                                            if (!isSelected) onSwitchLanguage(variant)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    GlassIconButton(onClick = onPin) {
                        PinTiltIcon(
                            pinned = group.pinned,
                            contentDescription = stringResource(if (group.pinned) R.string.source_unpin else R.string.source_pin),
                            tint = if (group.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box {
                        GlassIconButton(onClick = { rowMenuOpen = true }) {
                            MoreActionIcon(expanded = rowMenuOpen, contentDescription = stringResource(CoreR.string.more))
                        }
                        SourceGroupActionsMenu(
                            expanded = rowMenuOpen,
                            onDismiss = { rowMenuOpen = false },
                            group = group,
                            checking = checking,
                            includeLanguageOptions = false,
                            onOpen = onOpen,
                            onSwitchLanguage = onSwitchLanguage,
                            onPin = onPin,
                            onOpenSettings = onOpenSettings,
                            onOpenBrowser = onOpenBrowser,
                            onCheckAvailability = onCheckAvailability,
                            onToggleEnabled = onToggleEnabled,
                            onToggleHidden = onToggleHidden,
                            onToggleExtHidden = onToggleExtHidden,
                            onPickFolder = onPickFolder,
                            onRemoveOpds = onRemoveOpds,
                        )
                    }
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.touch)
            .alpha(if (s.enabled && !s.hidden) 1f else 0.55f)
            .combinedClickable(onClick = onOpen, onLongClick = if (editing) onOpen else onLongClick)
            .catalogCardSwipe(),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroupedSourceCompactRow(
    group: GroupedSource,
    health: SourceHealth?,
    checking: Boolean,
    editing: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onSwitchLanguage: (SourceInfo) -> Unit,
    onPin: () -> Unit,
    onCheckAvailability: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleEnabled: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleExtHidden: (String) -> Unit,
    onPickFolder: () -> Unit,
    onRemoveOpds: () -> Unit,
    onLongClick: () -> Unit,
) {
    val s = group.active
    val context = LocalContext.current
    val meta = sourceDisplayMeta(group, health, checking)
    val contentName = if (s.audio) stringResource(R.string.content_audiobooks) else contentLabel(context, s.content)
    val langSummary = when {
        group.variants.size > 1 -> meta.languageOrCount
        s.kind != SourceInfo.Kind.LOCAL && s.lang.isNotBlank() -> shortLanguageCode(s.lang)
        else -> null
    }
    val subtitle = listOfNotNull(
        contentName,
        langSummary,
        sourceKindLabel(s.kind),
        meta.disabledLabel,
        meta.hiddenLabel,
        meta.availability,
    ).joinToString(" · ")
    val errorColor = MaterialTheme.colorScheme.error
    val slowColor = MaterialTheme.colorScheme.tertiary
    var rowMenuOpen by remember(s.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .alpha(if (s.enabled && !s.hidden) 1f else 0.55f)
            .combinedClickable(onClick = onOpen, onLongClick = if (editing) onOpen else onLongClick)
            .catalogCardSwipe()
            .padding(start = Dimens.m, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        SourceIcon(s, size = 32.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                when {
                    checking -> ExpressiveLoadingIndicator(Modifier.size(10.dp))
                    health?.lastError != null -> Box(Modifier.size(7.dp).clip(CircleShape).background(errorColor))
                    health?.slow == true -> Box(Modifier.size(7.dp).clip(CircleShape).background(slowColor))
                }
                if (group.isNsfw) {
                    SourceBadge(
                        stringResource(R.string.ext_nsfw),
                        MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            Text(
                buildAnnotatedString {
                    append(subtitle)
                    if (meta.warning != null) {
                        if (subtitle.isNotEmpty()) append(" · ")
                        withStyle(SpanStyle(color = errorColor)) { append(meta.warning) }
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (editing) {
            Box(Modifier.padding(end = Dimens.s)) {
                YomuCheckbox(checked = selected, onCheckedChange = null)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(onClick = onPin) {
                    PinTiltIcon(
                        pinned = group.pinned,
                        contentDescription = stringResource(if (group.pinned) R.string.source_unpin else R.string.source_pin),
                        modifier = Modifier.size(18.dp),
                        tint = if (group.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    GlassIconButton(onClick = { rowMenuOpen = true }) {
                        MoreActionIcon(
                            rowMenuOpen,
                            stringResource(CoreR.string.more),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    SourceGroupActionsMenu(
                        expanded = rowMenuOpen,
                        onDismiss = { rowMenuOpen = false },
                        group = group,
                        checking = checking,
                        includeLanguageOptions = true,
                        onOpen = onOpen,
                        onSwitchLanguage = onSwitchLanguage,
                        onPin = onPin,
                        onOpenSettings = onOpenSettings,
                        onOpenBrowser = onOpenBrowser,
                        onCheckAvailability = onCheckAvailability,
                        onToggleEnabled = onToggleEnabled,
                        onToggleHidden = onToggleHidden,
                        onToggleExtHidden = onToggleExtHidden,
                        onPickFolder = onPickFolder,
                        onRemoveOpds = onRemoveOpds,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupedSourceCard(
    group: GroupedSource,
    health: SourceHealth?,
    checking: Boolean,
    editing: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onSwitchLanguage: (SourceInfo) -> Unit,
    onPin: () -> Unit,
    onCheckAvailability: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleEnabled: () -> Unit,
    onToggleHidden: () -> Unit,
    onToggleExtHidden: (String) -> Unit,
    onPickFolder: () -> Unit,
    onRemoveOpds: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = group.active
    val meta = sourceDisplayMeta(group, health, checking)
    val errorColor = MaterialTheme.colorScheme.error
    val cardShape = RoundedCornerShape(20.dp)
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    var langMenuOpen by remember { mutableStateOf(false) }
    var rowMenuOpen by remember(s.id) { mutableStateOf(false) }

    val caption = meta.warning
        ?: meta.disabledLabel
        ?: meta.hiddenLabel
        ?: (if (checking) meta.availability else null)
        ?: (if (group.variants.size > 1) meta.languageOrCount else null)
        ?: meta.availability
        ?: meta.languageOrCount

    YomuCard(
        shape = cardShape,
        color = containerColor,
        border = yomuCardBorder(),
        modifier = modifier.alpha(if (s.enabled && !s.hidden) 1f else 0.55f),
    ) {
        PulseClickable(
            onClick = onOpen,
            onLongClick = if (editing) onOpen else onLongClick,
            onClickLabel = stringResource(R.string.ext_open_source),
            onLongClickLabel = stringResource(CoreR.string.more),
            shape = cardShape,
            scaleOnPress = true,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier.catalogCardSwipe().fillMaxSize().padding(Dimens.m),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Box {
                        SourceIcon(s, size = 44.dp)
                        when {
                            checking -> ExpressiveLoadingIndicator(Modifier.align(Alignment.BottomEnd).size(12.dp))
                            health?.lastError != null -> Box(
                                Modifier.align(Alignment.BottomEnd)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(errorColor),
                            )
                            health?.slow == true -> Icon(
                                Icons.Outlined.HourglassEmpty,
                                stringResource(R.string.source_slow),
                                Modifier.align(Alignment.BottomEnd)
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .padding(2.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (editing) {
                        YomuCheckbox(checked = selected, onCheckedChange = null)
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val pinInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .glassBarControl(
                                        source = pinInteraction,
                                        role = GlassFinishRole.Tool,
                                        accent = group.pinned,
                                    )
                                    .clickable(
                                        interactionSource = pinInteraction,
                                        indication = glassIndication(),
                                        role = Role.Button,
                                        onClick = onPin,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                PinTiltIcon(
                                    pinned = group.pinned,
                                    contentDescription = stringResource(if (group.pinned) R.string.source_unpin else R.string.source_pin),
                                    modifier = Modifier.size(17.dp).actionIconPress(pinInteraction),
                                    tint = if (group.pinned) glassAccentContentColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Box {
                                val menuInteraction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .glassBarControl(
                                            source = menuInteraction,
                                            role = GlassFinishRole.Tool,
                                        )
                                        .clickable(
                                            interactionSource = menuInteraction,
                                            indication = glassIndication(),
                                            role = Role.Button,
                                            onClick = { rowMenuOpen = true },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    MoreActionIcon(
                                        rowMenuOpen,
                                        stringResource(CoreR.string.more),
                                        modifier = Modifier.size(17.dp).actionIconPress(menuInteraction),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                SourceGroupActionsMenu(
                                    expanded = rowMenuOpen,
                                    onDismiss = { rowMenuOpen = false },
                                    group = group,
                                    checking = checking,
                                    includeLanguageOptions = true,
                                    onOpen = onOpen,
                                    onSwitchLanguage = onSwitchLanguage,
                                    onPin = onPin,
                                    onOpenSettings = onOpenSettings,
                                    onOpenBrowser = onOpenBrowser,
                                    onCheckAvailability = onCheckAvailability,
                                    onToggleEnabled = onToggleEnabled,
                                    onToggleHidden = onToggleHidden,
                                    onToggleExtHidden = onToggleExtHidden,
                                    onPickFolder = onPickFolder,
                                    onRemoveOpds = onRemoveOpds,
                                )
                            }
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!caption.isNullOrBlank()) {
                        Text(
                            text = caption,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (meta.warning != null) errorColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SourceContentBadge(s)
                    if (group.variants.size > 1) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .clickable { langMenuOpen = true }
                                    .padding(start = 6.dp, end = 3.dp, top = 1.dp, bottom = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = shortLanguageCode(s.lang),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                )
                                Icon(
                                    Icons.Filled.ArrowDropDown,
                                    contentDescription = stringResource(R.string.source_language, langLabel(s.lang, single = true)),
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            YomuDropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                                group.variants.forEach { variant ->
                                    val isSelected = variant.id == s.id
                                    YomuMenuItem(
                                        text = langLabel(variant.lang, single = true),
                                        selected = isSelected,
                                        onClick = {
                                            langMenuOpen = false
                                            if (!isSelected) onSwitchLanguage(variant)
                                        },
                                    )
                                }
                            }
                        }
                    } else if (s.kind != SourceInfo.Kind.LOCAL && s.lang.isNotBlank()) {
                        SourceBadge(
                            shortLanguageCode(s.lang),
                            MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    if (group.isNsfw) {
                        SourceBadge(
                            stringResource(R.string.ext_nsfw),
                            MaterialTheme.colorScheme.errorContainer,
                            MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun GroupedSourceTile(
    group: GroupedSource,
    health: SourceHealth?,
    checking: Boolean,
    editing: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = group.active
    val unavailable = !s.enabled || s.hidden
    val language = if (s.kind == SourceInfo.Kind.LOCAL) null else langLabel(s.lang, single = true)
    val badge = if (language == null) null else shortLanguageCode(s.lang)
    val badgeFontSize = with(LocalDensity.current) { 8.dp.toSp() }
    val nsfwText = if (group.isNsfw) stringResource(R.string.ext_nsfw) else null

    PulseClickable(
        onClick = onOpen,
        onLongClick = if (editing) onOpen else onMenu,
        onClickLabel = stringResource(R.string.ext_open_source),
        onLongClickLabel = stringResource(CoreR.string.more),
        shape = MaterialTheme.shapes.large,
        scaleOnPress = true,
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f) else Color.Transparent)
            .alpha(if (unavailable) 0.55f else 1f)
            .semantics {
                val parts = listOfNotNull(group.title, language, nsfwText)
                contentDescription = parts.joinToString(", ")
            },
    ) {
        Column(
            modifier = Modifier.catalogCardSwipe().fillMaxWidth().padding(vertical = Dimens.s, horizontal = Dimens.xxs),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                Box(Modifier.align(Alignment.BottomCenter)) {
                    SourceIcon(s, size = 56.dp)
                    when {
                        checking -> ExpressiveLoadingIndicator(Modifier.align(Alignment.BottomEnd).size(14.dp))
                        health?.lastError != null -> Box(
                            Modifier.align(Alignment.BottomEnd)
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error),
                        )
                        health?.slow == true -> Icon(
                            Icons.Outlined.HourglassEmpty,
                            stringResource(R.string.source_slow),
                            Modifier.align(Alignment.BottomEnd).size(16.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(2.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!editing && badge != null) {
                        Box(
                            Modifier.align(Alignment.TopEnd)
                                .offset(x = 3.dp, y = 1.dp)
                                .size(19.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clearAndSetSemantics {},
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                badge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = badgeFontSize,
                                    lineHeight = badgeFontSize,
                                    letterSpacing = 0.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    if (!editing && nsfwText != null) {
                        Box(
                            Modifier.align(Alignment.BottomStart)
                                .offset(x = (-3).dp, y = 2.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 3.dp, vertical = 1.dp)
                                .clearAndSetSemantics {},
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                nsfwText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = badgeFontSize,
                                    lineHeight = badgeFontSize,
                                    letterSpacing = 0.sp,
                                ),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
                Row(
                    Modifier.align(Alignment.TopCenter).width(56.dp).offset(x = (-3).dp, y = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    when {
                        editing -> YomuCheckbox(checked = selected, onCheckedChange = null)
                        group.pinned -> Icon(
                            Icons.Filled.PushPin,
                            stringResource(R.string.catalog_section_pinned),
                            Modifier.size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(3.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        else -> Spacer(Modifier.size(20.dp))
                    }
                }
            }
            Text(
                group.title,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun LayoutGlyph(mode: SourcesListLayout) {
    val ink = LocalContentColor.current
    val columns = animateFloatAsState(
        when (mode) {
            SourcesListLayout.LIST -> 0f
            SourcesListLayout.COMPACT -> .3f
            SourcesListLayout.CARDS -> .5f
            SourcesListLayout.GRID -> 1f
        }, motionSpec(tween(640, easing = androidx.compose.animation.core.FastOutSlowInEasing)), label = "source-tiles",
    )
    Canvas(Modifier.size(20.dp)) {
        val u = size.width / 20f
        val t = columns.value
        val third = ((t - .5f) * 2f).coerceAtLeast(0f)
        val split = (t / .3f).coerceAtMost(1f)
        val left = 16f - 13f * split + 4f * ((t - .3f) * 5f).coerceIn(0f, 1f) - 3f * third
        val h = 7f - 3f * third
        repeat(3) { row ->
            val y = 2f + row * (h + 2f)
            val height = if (row == 2) third * h else h
            fun tile(x: Float, w: Float) {
                if (w > 0f && height > 0f) drawRoundRect(
                    ink, Offset(x * u, y * u), Size(w * u, height * u), CornerRadius(u),
                )
            }
            tile(2f, left)
            tile(4f + left, 14f - left - 6f * third)
            tile(18f - 4f * third, 4f * third)
        }
    }
}
