package app.yomu.feature.settings

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Typeface
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import app.yomu.core.ui.components.VisibilitySlashIcon
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.Files
import app.yomu.core.common.ScreenErrors
import app.yomu.core.common.Share
import app.yomu.core.common.TimeFormat
import app.yomu.core.datastore.AppSettings
import app.yomu.core.datastore.AppSettings.Companion.defaultSelectionActions
import app.yomu.core.datastore.SecretState
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ChoiceDialog
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.EmptyState
import app.yomu.core.ui.components.ExpressiveSlider
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.LocalSettingsStyle
import app.yomu.core.ui.components.LocalSheetDismiss
import app.yomu.core.ui.components.PreferenceHeader
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSwitch
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.model.CustomAction
import app.yomu.domain.model.SelectionAction
import app.yomu.feature.annotations.icon
import app.yomu.feature.annotations.label
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.DateFormat
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import app.yomu.core.ui.R as CoreR

// region Small controls

/** Slider that keeps its value locally while dragging and commits it when the drag ends. */
@Composable
internal fun SliderSettingRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    label: (Float) -> String,
    icon: ImageVector? = null,
    summary: String? = null,
    onCommit: (Float) -> Unit,
) {
    var local by remember(value) { mutableFloatStateOf(value) }
    val settingsStyle = LocalSettingsStyle.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = if (settingsStyle) Dimens.m else Dimens.l, vertical = Dimens.s),
        verticalArrangement = Arrangement.spacedBy(Dimens.xxs),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            if (icon != null) SettingsIcon(icon)
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(label(local), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.fillMaxWidth().padding(start = if (icon != null) 48.dp else 0.dp)) {
            ExpressiveSlider(
                value = local,
                onValueChange = { local = it },
                valueRange = range,
                valueLabel = label,
                steps = steps,
                onValueChangeFinished = { onCommit(local) },
            )
            if (!summary.isNullOrBlank()) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun SecretInputDialog(title: String, initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    var visible by remember { mutableStateOf(false) }
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                GlassTextField(
                    value = text,
                    onValueChange = { text = it },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        GlassIconButton(onClick = { visible = !visible }) {
    VisibilitySlashIcon(
        hidden = !visible,
        contentDescription = stringResource(if (visible) R.string.set_secret_hide else R.string.set_secret_show),
    )
}
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.set_secret_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { GlassButton(accent = true, onClick = { onConfirm(text) }) { Text(stringResource(CoreR.string.save)) } },
        dismissButton = {
            val hide = LocalSheetDismiss.current ?: onDismiss
            YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.cancel)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeDialog(hour: Int, minute: Int, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(hour, minute, is24Hour = android.text.format.DateFormat.is24HourFormat(context))
    YomuDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state) },
        confirmButton = { GlassButton(accent = true, onClick = { onConfirm(state.hour, state.minute) }) { Text(stringResource(CoreR.string.ok)) } },
        dismissButton = {
            val hide = LocalSheetDismiss.current ?: onDismiss
            YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.cancel)) }
        },
    )
}

// endregion

// region Selection actions

@Composable
internal fun OrderedSetting(
    title: String,
    icon: ImageVector,
    index: Int,
    lastIndex: Int,
    checked: Boolean,
    onMove: (Int) -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().settingsListSurface().padding(horizontal = Dimens.m, vertical = Dimens.s)) {
        val stacked = maxWidth < 310.dp || LocalDensity.current.fontScale > 1.25f
        val controls: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(onClick = { onMove(-1) }, enabled = index > 0) {
                    Icon(Icons.Filled.ArrowUpward, stringResource(R.string.set_move_up))
                }
                GlassIconButton(onClick = { onMove(1) }, enabled = index < lastIndex) {
                    Icon(Icons.Filled.ArrowDownward, stringResource(R.string.set_move_down))
                }
                YomuSwitch(checked, onCheckedChange, Modifier.semantics { contentDescription = title })
            }
        }
        Column {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsIcon(icon)
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (!stacked) controls()
            }
            if (stacked) Box(Modifier.align(Alignment.End)) { controls() }
        }
    }
}

@Composable
internal fun SelectionSection(vm: SettingsViewModel, topInset: Dp = 0.dp) {
    val s = vm.settings
    val actions by s.selectionActions.state()
    val custom by s.customActions.state()
    var editCustom by remember { mutableStateOf<CustomAction?>(null) }
    var deleteCustom by remember { mutableStateOf<CustomAction?>(null) }
    fun move(i: Int, d: Int) = vm.update(s.selectionActions) { list ->
        val j = i + d
        if (j !in list.indices) list else list.toMutableList().also { it.add(j, it.removeAt(i)) }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl))) {
        item(key = "hint") {
            Text(stringResource(R.string.set_selection_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(Dimens.l))
        }
        itemsIndexed(actions, key = { _, a -> a.action.name }) { i, a ->
            OrderedSetting(
                title = stringResource(a.action.label()),
                icon = a.action.icon(),
                index = i,
                lastIndex = actions.lastIndex,
                checked = a.enabled,
                onMove = { move(i, it) },
            ) { on ->
                vm.update(s.selectionActions) { l ->
                    l.map { if (it.action == a.action) it.copy(enabled = on) else it }
                }
            }
        }
        item(key = "reset") { PreferenceItem(stringResource(R.string.set_selection_reset), onClick = { vm.set(s.selectionActions, defaultSelectionActions()) }, icon = settingIcon(R.string.set_selection_reset)) }
        item(key = "custom-h") { PreferenceHeader(stringResource(R.string.set_custom_actions)) }
        item(key = "custom-hint") {
            Text(stringResource(R.string.set_custom_actions_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Dimens.l))
        }
        items(custom, key = { it.id }) { c ->
            YomuListItem(
                modifier = Modifier.settingsListSurface(),
                                headlineContent = { Text(c.label) },
                supportingContent = { Text(c.urlTemplate.ifBlank { c.packageName }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingContent = {
                    Row {
                        GlassIconButton(onClick = { editCustom = c }) { Icon(ActionIcons.Edit, stringResource(CoreR.string.edit)) }
                        GlassIconButton(onClick = { deleteCustom = c }) { Icon(ActionIcons.Delete, stringResource(CoreR.string.delete)) }
                    }
                },
            )
        }
        item(key = "custom-add") {
            PreferenceItem(stringResource(R.string.set_custom_add), icon = ActionIcons.Add, onClick = { editCustom = CustomAction(id = "", label = "") })
        }
    }
    editCustom?.let { c ->
        CustomActionDialog(c, onDismiss = { editCustom = null }) { edited ->
            vm.update(s.customActions) { list ->
                if (c.id.isEmpty()) list + edited.copy(id = UUID.randomUUID().toString()) else list.map { if (it.id == c.id) edited else it }
            }
            vm.update(s.selectionActions) { l -> l.map { if (it.action == SelectionAction.CUSTOM) it.copy(enabled = true) else it } }
            editCustom = null
        }
    }
    deleteCustom?.let { c ->
        ConfirmDialog(stringResource(CoreR.string.delete), c.label, stringResource(CoreR.string.delete), onConfirm = { vm.update(s.customActions) { l -> l.filter { it.id != c.id } } }, onDismiss = { deleteCustom = null }, destructive = true)
    }
}

@Composable
private fun CustomActionDialog(initial: CustomAction, onDismiss: () -> Unit, onSave: (CustomAction) -> Unit) {
    var label by rememberSaveable { mutableStateOf(initial.label) }
    var url by rememberSaveable { mutableStateOf(initial.urlTemplate.ifBlank { if (initial.packageName.isBlank()) "https://" else "" }) }
    var pkg by rememberSaveable { mutableStateOf(initial.packageName) }
    val valid = label.isNotBlank() && ((url.startsWith("http") && "{text}" in url) || pkg.isNotBlank())
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_custom_actions)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                GlassTextField(label, { label = it }, label = { Text(stringResource(R.string.set_custom_label)) }, modifier = Modifier.fillMaxWidth())
                GlassTextField(url, { url = it }, label = { Text(stringResource(R.string.set_custom_url)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
                GlassTextField(pkg, { pkg = it }, label = { Text(stringResource(R.string.set_custom_package)) }, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.set_custom_example), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            GlassButton(accent = true, enabled = valid, onClick = {
                onSave(initial.copy(label = label.trim(), urlTemplate = url.trim().takeIf { it.startsWith("http") && "{text}" in it }.orEmpty(), packageName = pkg.trim()))
            }) { Text(stringResource(CoreR.string.save)) }
        },
        dismissButton = {
            val hide = LocalSheetDismiss.current ?: onDismiss
            YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.cancel)) }
        },
    )
}

// endregion

// region Fonts

@Composable
internal fun FontsSection(vm: SettingsViewModel, topInset: Dp = 0.dp) {
    val fonts by vm.fonts.collectAsStateWithLifecycle()
    var delete by remember { mutableStateOf<File?>(null) }
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importFont) }
    LaunchedEffect(Unit) { vm.loadFonts() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl))) {
        item(key = "hint") {
            Text(stringResource(R.string.set_fonts_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(Dimens.l))
        }
        item(key = "add") { PreferenceItem(stringResource(R.string.set_font_import), stringResource(R.string.set_font_import_sum), ActionIcons.Add, onClick = { pick.launch(arrayOf("font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream")) }) }
        if (fonts.isEmpty()) item(key = "empty") { EmptyState(title = stringResource(R.string.set_fonts_empty), icon = Icons.Outlined.FontDownload, modifier = Modifier.fillMaxWidth()) }
        items(fonts, key = { it.name }) { f ->
            val family =
                remember(f) { runCatching { FontFamily(Typeface.createFromFile(f)) }.getOrDefault(FontFamily.Default) }
            YomuListItem(
                modifier = Modifier.settingsListSurface(),
                                headlineContent = { Text(f.nameWithoutExtension) },
                supportingContent = { Text(stringResource(R.string.set_font_preview), fontFamily = family, fontSize = 18.sp) },
                trailingContent = { GlassIconButton(onClick = { delete = f }) { Icon(ActionIcons.Delete, stringResource(CoreR.string.delete)) } },
            )
        }
    }
    delete?.let { f ->
        ConfirmDialog(stringResource(R.string.set_font_delete), f.name, stringResource(CoreR.string.delete), onConfirm = { vm.deleteFont(f) }, onDismiss = { delete = null }, destructive = true)
    }
}

// endregion

// region Error log

@Composable
internal fun ErrorLogSection(vm: SettingsViewModel, topInset: Dp = 0.dp) {
    val context = LocalContext.current
    val logs by vm.logs.collectAsStateWithLifecycle()
    val timeFormat by vm.settings.timeFormat.state()
    var open by remember { mutableStateOf<Pair<File, String>?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { vm.loadLogs() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl))) {
        item(key = "hint") {
            Text(stringResource(R.string.set_error_log_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(Dimens.l))
        }
        if (logs.isEmpty()) {
            item(key = "empty") { EmptyState(title = stringResource(R.string.set_error_log_empty), icon = Icons.Outlined.BugReport, modifier = Modifier.fillMaxWidth()) }
        } else {
            item(key = "actions") {
                Row(Modifier.padding(horizontal = Dimens.l), horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    YomuSecondaryButton(onClick = { shareLogs(context, logs) }) { Icon(Icons.Filled.Share, null); Text(stringResource(R.string.set_share_all), Modifier.padding(start = Dimens.s)) }
                    YomuTextButton(onClick = { confirmClear = true }) { Text(stringResource(CoreR.string.clear)) }
                }
            }
        }
        items(logs, key = { it.name }) { f ->
            YomuListItem(
                                headlineContent = { Text(f.name.substringBefore('_').replaceFirstChar { it.titlecase() }) },
                supportingContent = { Text(TimeFormat.formatDateTime(context, timeFormat, f.lastModified(), DateFormat.MEDIUM) + " · " + Files.humanSize(f.length())) },
                modifier = Modifier.settingsListSurface().clickable { scope.launch(ScreenErrors) { open = f to vm.readLog(f) } },
            )
        }
    }
    open?.let { (f, text) ->
        val sanitized = remember(text) { app.yomu.core.common.ErrorRedaction.redact(text) }
        YomuDialog(
            onDismissRequest = { open = null },
            title = { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                SelectionContainer {
                    Text(sanitized, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()))
                }
            },
            confirmButton = {
                val copiedLabel = stringResource(CoreR.string.copied)
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    YomuTextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("Yomu log", sanitized))
                        android.widget.Toast.makeText(context, copiedLabel, android.widget.Toast.LENGTH_SHORT).show()
                    }) { Text(stringResource(CoreR.string.copy)) }
                    GlassButton(accent = true, onClick = { shareLogs(context, listOf(f)) }) { Text(stringResource(CoreR.string.share)) }
                }
            },
            dismissButton = {
                val hide = LocalSheetDismiss.current ?: { open = null }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.close)) }
            },
        )
    }
    if (confirmClear) {
        ConfirmDialog(stringResource(R.string.set_error_log), stringResource(R.string.set_error_log_clear), stringResource(CoreR.string.clear), onConfirm = vm::clearLogs, onDismiss = { confirmClear = false }, destructive = true)
    }
}

private fun shareLogs(context: Context, files: List<File>) {
    runCatching {
        val out = File(Share.shareDir(context), "yomu-log.txt")
        out.bufferedWriter().use { w ->
            files.forEach { f ->
                w.write("===== ${f.name} =====\n")
                f.bufferedReader().use { it.copyTo(w) }
                w.write("\n\n")
            }
        }
        Share.shareFile(context, out, "text/plain", "Yomu log")
    }.onFailure { error ->
        timber.log.Timber.w(error, "Failed to export error logs")
        android.widget.Toast.makeText(
            context,
            error.message?.takeIf { it.isNotBlank() } ?: context.getString(CoreR.string.error_generic),
            android.widget.Toast.LENGTH_LONG,
        ).show()
    }
}

// endregion

// region Security

/**
 * Salted PBKDF2 hashing of the app lock PIN.
 * New hashes are stored as "2:salt:hash" (Base64) with the current OWASP work factor; older "salt:hash" values
 * (20 000 iterations) still verify, so existing users are not locked out.
 */
object PinHasher {
    /** OWASP 2023 recommendation for PBKDF2-HMAC-SHA256. */
    private const val ITERATIONS = 600_000
    private const val LEGACY_ITERATIONS = 20_000
    private const val VERSION = "2"

    fun hash(pin: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return "$VERSION:${b64(salt)}:${b64(derive(pin, salt, ITERATIONS))}"
    }

    fun verify(pin: String, stored: String): Boolean {
        val parts = stored.split(':')
        if (parts.isEmpty()) return false
        val versioned = parts.size == 3 && parts[0] == VERSION
        val saltIndex = if (versioned) 1 else 0
        if (parts.size != saltIndex + 2) return false
        val salt = runCatching { Base64.getDecoder().decode(parts[saltIndex]) }.getOrNull() ?: return false
        val expected = runCatching { Base64.getDecoder().decode(parts[saltIndex + 1]) }.getOrNull() ?: return false
        val iterations = if (versioned) ITERATIONS else LEGACY_ITERATIONS
        return MessageDigest.isEqual(expected, derive(pin, salt, iterations))
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, iterations, 256)).encoded

    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
}

fun biometricAvailable(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

internal fun Context.findFragmentActivity(): FragmentActivity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is FragmentActivity) return c
        c = c.baseContext
    }
    return null
}

@Composable
internal fun ColumnScope.SecuritySection(vm: SettingsViewModel) {
    val s = vm.settings
    val context = LocalContext.current
    val lock by s.appLock.state()
    val pinState by s.pinHash.storedSecret()
    // A hash the Keystore cannot open is not a PIN the user can enter: enabling the lock asks for a new one.
    val hasPin = pinState is SecretState.Available
    val bio by s.lockBiometric.state()
    val timeout by s.lockTimeoutSeconds.state()
    var setPin by remember { mutableStateOf(false) }
    val canBio = remember { biometricAvailable(context) }
    var pickTimeout by remember { mutableStateOf(false) }
    val timeoutOptions = listOf(
        0 to stringResource(R.string.set_lock_immediately),
        30 to "30 s",
        60 to stringResource(R.string.set_minutes, 1),
        300 to stringResource(R.string.set_minutes, 5),
        900 to stringResource(R.string.set_minutes, 15),
    )
    SettingsCard {
        PreferenceSwitch(stringResource(R.string.set_app_lock), lock, { on ->
            if (on && !hasPin) setPin = true else vm.set(s.appLock, on)
        }, stringResource(R.string.set_app_lock_sum), icon = settingIcon(R.string.set_app_lock))
        PreferenceItem(stringResource(R.string.set_change_pin), enabled = lock, onClick = { setPin = true }, icon = settingIcon(R.string.set_change_pin))
        PreferenceSwitch(
            stringResource(R.string.set_biometric), bio && canBio, { vm.set(s.lockBiometric, it) },
            if (canBio) null else stringResource(R.string.set_biometric_unavailable), enabled = lock && canBio,
            icon = settingIcon(R.string.set_biometric),
        )
        PreferenceItem(
            stringResource(R.string.set_lock_timeout),
            timeoutOptions.firstOrNull { it.first == timeout }?.second,
            icon = settingIcon(R.string.set_lock_timeout),
            enabled = lock,
            onClick = { pickTimeout = true },
        )
        SwitchPref(vm, s.secureScreen, R.string.set_secure_screen, R.string.set_secure_screen_sum)
    }
    if (pickTimeout) {
        ChoiceDialog(
            stringResource(R.string.set_lock_timeout),
            timeoutOptions,
            timeout,
            onSelect = { vm.set(s.lockTimeoutSeconds, it) },
            onDismiss = { pickTimeout = false },
        )
    }
    if (setPin) {
        PinSetupDialog(onDismiss = { setPin = false }) { p ->
            // 600 000 PBKDF2 rounds take hundreds of milliseconds: computing them in the click handler froze the UI.
            val hash = withContext(Dispatchers.Default) { PinHasher.hash(p) }
            vm.set(s.pinHash, hash) { s.appLock.set(true) }
            setPin = false
        }
    }
}

@Composable
private fun PinSetupDialog(onDismiss: () -> Unit, onConfirm: suspend (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val valid = first.length >= 6 && first == second
    YomuDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.set_pin_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                GlassTextField(first, { v -> first = v.filter { it.isDigit() }.take(12) }, label = { Text(stringResource(R.string.set_pin_new)) }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
                GlassTextField(second, { v -> second = v.filter { it.isDigit() }.take(12) }, label = { Text(stringResource(R.string.set_pin_repeat)) }, isError = second.isNotEmpty() && second != first.take(second.length),
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
                if (saving) YomuProgressBar(Modifier.fillMaxWidth())
                Text(stringResource(R.string.set_pin_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            GlassButton(
                accent = true,
                enabled = valid && !saving,
                onClick = {
                    saving = true
                    scope.launch {
                        try {
                            onConfirm(first)
                        } finally {
                            saving = false
                        }
                    }
                },
            ) { Text(stringResource(CoreR.string.save)) }
        },
        dismissButton = {
            val hide = LocalSheetDismiss.current ?: onDismiss
            YomuSecondaryButton(enabled = !saving, onClick = hide) { Text(stringResource(CoreR.string.cancel)) }
        },
    )
}

/** Full-screen lock shown on start and after the lock timeout: PIN pad plus optional biometric prompt. */
@Composable
fun AppLockScreen(settings: AppSettings, onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var failures by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    val bio by settings.lockBiometric.state()
    val canBio = remember { biometricAvailable(context) }
    val title = stringResource(R.string.lock_title)
    val usePin = stringResource(R.string.lock_use_pin)
    val activity = context.findFragmentActivity()
    val unlock by rememberUpdatedState(onUnlocked)
    var invalidatedKey by remember { mutableStateOf(false) }
    var pendingCipher by remember(activity) { mutableStateOf<Cipher?>(null) }
    // The hash is read separately from the value: a Keystore that cannot open it must not look like "wrong PIN".
    var pinState by remember { mutableStateOf<SecretState?>(null) }
    var checkAttempt by remember { mutableIntStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }
    LaunchedEffect(checkAttempt) {
        var state = settings.pinHash.readSecret()
        // A Keystore that is closed right now is retried once by itself, without a tap from the user.
        if (state == SecretState.Unavailable) {
            delay(UNAVAILABLE_RETRY_MS)
            state = settings.pinHash.readSecret()
        }
        pinState = state
    }
    val prompt = remember(activity) {
        activity?.let {
            BiometricPrompt(it, ContextCompat.getMainExecutor(it), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val expected = pendingCipher
                    pendingCipher = null
                    val cipher = result.cryptoObject?.cipher ?: return
                    if (cipher !== expected) return
                    // The Keystore must authorize the operation for this prompt before releasing the UI lock.
                    if (runCatching { cipher.doFinal(byteArrayOf(1)).isNotEmpty() }.getOrDefault(false)) unlock()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    pendingCipher = null
                }
            })
        }
    }
    DisposableEffect(prompt) {
        onDispose {
            pendingCipher = null
            prompt?.cancelAuthentication()
        }
    }

    fun promptBiometric() {
        if (prompt == null || !bio || !canBio || pendingCipher != null) return
        val cipher = runCatching { BiometricUnlockKey.newCipher() }.getOrElse {
            if (it is KeyPermanentlyInvalidatedException) invalidatedKey = true
            return
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setNegativeButtonText(usePin)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        pendingCipher = cipher
        runCatching { prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher)) }.onFailure { pendingCipher = null }
    }

    LaunchedEffect(bio, canBio) { if (bio && canBio) promptBiometric() }

    // A four-digit PIN has 10 000 combinations: throttling wrong tries is what makes it more than a speed bump.
    suspend fun tryPin(value: String) {
        if (checking) return
        checking = true
        try {
            val stored = settings.pinHash.get()
            // 600 000 PBKDF2 rounds are hundreds of milliseconds on a slow device: never on the main thread.
            if (withContext(Dispatchers.Default) { PinHasher.verify(value, stored) }) {
                pendingCipher = null
                if (invalidatedKey) withContext(Dispatchers.IO) { runCatching { BiometricUnlockKey.remove() } }
                onUnlocked()
            } else {
                error = true
                pin = ""
                failures++
                if (failures > 3) delay(minOf(30_000L, 500L shl (failures - 3).coerceAtMost(6)))
            }
        } finally {
            checking = false
        }
    }

    fun submit() = scope.launch(ScreenErrors) { tryPin(pin) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(Dimens.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Filled.Lock, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(Dimens.l))
            Text(title, style = MaterialTheme.typography.headlineSmall)
            val stored = pinState
            val unreadable = stored == SecretState.Unavailable || stored == SecretState.Lost
            when {
                stored == null -> YomuProgressBar(Modifier.fillMaxWidth(0.4f).padding(vertical = Dimens.l))
                unreadable -> {
                    Text(
                        stringResource(if (stored == SecretState.Lost) R.string.lock_pin_lost else R.string.lock_pin_unavailable),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = Dimens.s),
                    )
                    Spacer(Modifier.size(Dimens.l))
                    // A closed Keystore comes back by itself; a lost key does not, so only that offers the reset.
                    if (stored == SecretState.Lost) {
                        YomuSecondaryButton(onClick = { confirmReset = true }, enabled = !resetting) { Text(stringResource(R.string.lock_reset)) }
                    } else {
                        YomuSecondaryButton(onClick = { checkAttempt++ }, enabled = !resetting) { Text(stringResource(R.string.lock_retry)) }
                    }
                }
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (error) stringResource(R.string.lock_wrong_pin) else stringResource(R.string.lock_enter_pin),
                        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Dimens.s),
                    )
                    Row(Modifier.padding(vertical = Dimens.xl), horizontalArrangement = Arrangement.spacedBy(Dimens.m)) {
                        repeat(maxOf(4, pin.length)) { i ->
                            Box(Modifier.size(14.dp).background(if (i < pin.length) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape))
                        }
                    }
                    // The check runs off the main thread; this line tells the user that the PIN is being checked.
                    if (checking) YomuProgressBar(Modifier.fillMaxWidth(0.4f).padding(bottom = Dimens.m))
                    val keyBackground = MaterialTheme.colorScheme.surfaceVariant
                    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "bio", "0", "del")
                    keys.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.l), modifier = Modifier.padding(vertical = Dimens.xs)) {
                            row.forEach { k ->
                                val usable = !checking && (k != "bio" || (bio && canBio))
                                Box(
                                    Modifier.size(72.dp).background(keyBackground, CircleShape).clickable(enabled = usable) {
                                        error = false
                                        when (k) {
                                            "del" -> pin = pin.dropLast(1)
                                            "bio" -> promptBiometric()
                                            else -> if (pin.length < 12) {
                                                pin += k
                                                // Auto-submit only for the classic four-digit PIN; longer PINs are confirmed
                                                // with OK, otherwise the attempt would be made before the last digit.
                                                if (pin.length == 4) scope.launch(ScreenErrors) { tryPin(pin) }
                                            }
                                        }
                                    },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when (k) {
                                        "del" -> Icon(Icons.AutoMirrored.Filled.Backspace, stringResource(R.string.lock_delete))
                                        "bio" -> if (bio && canBio) Icon(Icons.Filled.Fingerprint, stringResource(R.string.set_biometric))
                                        else -> Text(k, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                                    }
                                }
                            }
                        }
                    }
                    YomuTextButton(onClick = { submit() }, enabled = pin.length >= 4 && !checking, modifier = Modifier.padding(top = Dimens.l)) { Text(stringResource(CoreR.string.ok)) }
                }
            }
        }
        if (confirmReset) {
            ConfirmDialog(
                title = stringResource(R.string.lock_reset_title),
                text = stringResource(R.string.lock_reset_text),
                confirmLabel = stringResource(R.string.lock_reset),
                destructive = true,
                onConfirm = {
                    confirmReset = false
                    resetting = true
                    scope.launch(ScreenErrors) {
                        try {
                            settings.pinHash.reset()
                            settings.appLock.set(false)
                            unlock()
                        } finally {
                            resetting = false
                        }
                    }
                },
                onDismiss = { confirmReset = false },
            )
        }
    }
}

// endregion

/** How long the lock screen waits before it tries a closed Keystore again by itself. */
private const val UNAVAILABLE_RETRY_MS = 1_500L

// region About (the screen itself is in SettingsAbout.kt)

internal val LIBRARIES = listOf(
    "AndroidX, Jetpack Compose, Room, WorkManager, DataStore, Paging" to "Apache 2.0",
    "Kotlin, kotlinx.coroutines, kotlinx.serialization" to "Apache 2.0",
    "Koin" to "Apache 2.0",
    "OkHttp" to "Apache 2.0",
    "Coil" to "Apache 2.0",
    "Telephoto" to "Apache 2.0",
    "Jsoup" to "MIT",
    "PdfiumAndroid (io.legere)" to "Apache 2.0 / BSD (PDFium)",
    "junrar" to "UnRAR license (restricted)",
    "Apache Commons Compress, XZ for Java" to "Apache 2.0 / Public domain",
    "Google ML Kit (Translate, Language ID, Text Recognition)" to "ML Kit Terms of Service",
    "Timber" to "Apache 2.0",
)

// endregion
