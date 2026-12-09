package app.yomu.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import kotlinx.coroutines.launch

@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (String) -> Unit = {},
    focusRequester: FocusRequester = remember { FocusRequester() },
    trailing: @Composable (() -> Unit)? = null,
) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth().focusRequester(focusRequester),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.clear)) }
                }
                trailing?.invoke()
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
    )
}

data class ChipItem(val label: String, val selected: Boolean, val onClick: () -> Unit, val icon: ImageVector? = null)

@Composable
fun FilterChipsRow(items: List<ChipItem>, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(horizontal = Dimens.l)) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
    ) {
        items.forEach { item ->
            FilterChip(
                selected = item.selected,
                onClick = item.onClick,
                label = { Text(item.label) },
                leadingIcon = item.icon?.let { { Icon(it, contentDescription = null) } },
                shape = CircleShape,
            )
        }
    }
}

/** Animated dismiss action provided inside [YomuSheet] so buttons smoothly slide the sheet away. */
val LocalSheetDismiss = compositionLocalOf<(() -> Unit)?> { null }

/** Bottom sheet used instead of centred dialogs (one-handed use). */
@Composable
fun YomuSheet(onDismiss: () -> Unit, skipPartial: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartial)
    val scope = rememberCoroutineScope()
    val dismiss = remember(state, onDismiss) {
        {
            scope.launch {
                try {
                    state.hide()
                } finally {
                    onDismiss()
                }
            }
            Unit
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        CompositionLocalProvider(LocalSheetDismiss provides dismiss) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = Dimens.l), content = content)
        }
    }
}

@Composable
fun SheetTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = Dimens.xl, vertical = Dimens.s))
}

@Composable
fun SheetAction(icon: ImageVector, label: String, destructive: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.touch).clickable(onClick = onClick).padding(horizontal = Dimens.xl, vertical = Dimens.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.l),
    ) {
        val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        Icon(icon, contentDescription = null, tint = color)
        Text(label, color = color, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun ConfirmDialog(title: String, text: String?, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    YomuAlertDialog(
        title = title,
        onDismiss = onDismiss,
        text = text?.let { body -> { Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        confirmButton = { requestClose ->
            TextButton(onClick = { requestClose(onConfirm) }) { Text(confirmLabel) }
        },
        dismissButton = { requestClose ->
            TextButton(onClick = requestClose) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String = "",
    label: String? = null,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    YomuAlertDialog(
        title = title,
        onDismiss = onDismiss,
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = label?.let { { Text(it) } },
                singleLine = singleLine,
                minLines = if (singleLine) 1 else 4,
                keyboardOptions = keyboardOptions,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { requestClose ->
            TextButton(onClick = { requestClose { onConfirm(value.trim()) } }, enabled = value.isNotBlank()) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { requestClose ->
            TextButton(onClick = requestClose) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
fun <T> ChoiceDialog(title: String, options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit, onDismiss: () -> Unit, message: String? = null) {
    YomuAlertDialog(
        title = title,
        onDismiss = onDismiss,
        text = {
            Column {
                if (message != null) {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = Dimens.s),
                    )
                }
                // Long lists (translation languages, TTS voices, chapters) must be scrollable: with a plain Column the
                // items below the dialog edge were unreachable.
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(options) { (value, label) ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = Dimens.touch)
                                .selectable(selected = value == selected, role = Role.RadioButton, onClick = { onSelect(value); onDismiss() }),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = value == selected, onClick = null)
                            Text(label, modifier = Modifier.padding(start = Dimens.m))
                        }
                    }
                }
            }
        },
        confirmButton = { requestClose ->
            TextButton(onClick = { requestClose(null) }) { Text(stringResource(R.string.close)) }
        },
    )
}

/** Shows a snackbar with an Undo action; [onUndo] runs when the user taps it. */
suspend fun SnackbarHostState.showUndo(message: String, undoLabel: String, onUndo: () -> Unit) {
    val r = showSnackbar(message, actionLabel = undoLabel, withDismissAction = true, duration = SnackbarDuration.Long)
    if (r == SnackbarResult.ActionPerformed) onUndo()
}

// ---- Preference items (settings screens, reader sheets) ----

@Composable
fun PreferenceHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Dimens.l, end = Dimens.l, top = Dimens.l, bottom = Dimens.xs),
    )
}

/** Icon of a setting in a soft accent-tinted circle. */
@Composable
fun PrefIcon(icon: ImageVector, enabled: Boolean = true) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 0.14f else 0.06f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

@Composable
fun PreferenceItem(title: String, summary: String? = null, icon: ImageVector? = null, enabled: Boolean = true, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = Dimens.l, vertical = Dimens.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.l),
    ) {
        if (icon != null) PrefIcon(icon, enabled)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
            if (!summary.isNullOrBlank()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing?.invoke()
    }
}

@Composable
fun PreferenceSwitch(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, summary: String? = null, icon: ImageVector? = null, enabled: Boolean = true) {
    val haptic = rememberHaptic()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .selectable(selected = checked, enabled = enabled, role = Role.Switch, onClick = { haptic.toggle(!checked); onCheckedChange(!checked) })
            .padding(horizontal = Dimens.l, vertical = Dimens.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.l),
    ) {
        if (icon != null) PrefIcon(icon, enabled)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.4f))
            if (!summary.isNullOrBlank()) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.5f))
            }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun PreferenceSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    valueLabel: (Float) -> String,
    steps: Int = 0,
    icon: ImageVector? = null,
    summary: String? = null,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s)) {
        // The thumb follows the finger in local state; the setting is written once, when the finger lifts. Writing on
        // every frame used to hit DataStore and re-layout the reader for each movement.
        var local by remember(value) { androidx.compose.runtime.mutableFloatStateOf(value) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.l)) {
            if (icon != null) PrefIcon(icon)
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(valueLabel(local), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        if (!summary.isNullOrBlank()) {
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val haptic = rememberHaptic()
        ExpressiveSlider(
            value = local,
            onValueChange = { v -> local = v; if (steps > 0 && v != value) haptic.tick() },
            onValueChangeFinished = { onValueChange(local) },
            valueRange = range,
            valueLabel = valueLabel,
            steps = steps,
        )
    }
}

@Composable
fun <T> PreferenceChoice(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, icon: ImageVector? = null, summary: String? = null) {
    var open by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == selected }?.second
    // A description replaces the value under the title, so the value moves to the end of the row.
    val trailing = if (summary != null && current != null) {
        @Composable {
            Text(current, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
    } else {
        null
    }
    PreferenceItem(title, summary ?: current, icon, onClick = { open = true }, trailing = trailing)
    if (open) ChoiceDialog(title, options, selected, onSelect, onDismiss = { open = false })
}
