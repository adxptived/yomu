package app.yomu.feature.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.Share
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.ExpandChevronIcon
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.LocalSheetDismiss
import app.yomu.core.ui.components.PreferenceHeader
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.YomuAssistChip
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuFilterChip
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.components.yomuAnimateContentSize
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.tracking.BulkLinkProgress
import app.yomu.data.tracking.BulkLinkReport
import app.yomu.data.tracking.BulkLinkScope
import app.yomu.domain.tracking.TrackService
import app.yomu.domain.tracking.TrackTitleLanguage
import app.yomu.core.ui.R as CoreR

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.TrackingSection(vm: SettingsViewModel) {
    val context = LocalContext.current
    val s = vm.settings
    val version by vm.trackers.store.version.collectAsStateWithLifecycle()
    val activeAction by vm.activeAction.collectAsStateWithLifecycle()
    val completedAction by vm.completedAction.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val bulkProgress by vm.bulkLinkProgress.collectAsStateWithLifecycle()
    val bulkReport by vm.bulkLinkReport.collectAsStateWithLifecycle()

    var editKey by remember { mutableStateOf<Pair<TrackService, Boolean>?>(null) }
    var signOutService by remember { mutableStateOf<TrackService?>(null) }
    var passwordService by remember { mutableStateOf<TrackService?>(null) }
    var missingKeyService by remember { mutableStateOf<TrackService?>(null) }
    var showGuide by rememberSaveable { mutableStateOf(false) }
    var showBulkLink by remember { mutableStateOf(false) }
    var showBulkUnlink by remember { mutableStateOf(false) }
    var showPushRatingsDialog by remember { mutableStateOf(false) }
    var keysExpanded by rememberSaveable { mutableStateOf(false) }

    val loggedInServices = remember(version) {
        TrackService.entries.filter { vm.trackers.tracker(it).loggedIn() }
    }

    fun copyText(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        vm.showMessage(R.string.set_track_copied, listOf(label))
    }

    // 1. Accounts
    PreferenceHeader(stringResource(R.string.set_track_accounts_header))
    SettingsCard {
        TrackService.entries.forEachIndexed { idx, service ->
            if (idx > 0) SheetRowDivider()
            val tracker = remember(version, service) { vm.trackers.tracker(service) }
            val signedIn = remember(version, service) { tracker.loggedIn() }
            val userName = remember(version, service) { tracker.userName() }
            val configured = remember(version, service) { tracker.configured() }
            val badgeText = when {
                signedIn && !userName.isNullOrBlank() -> userName
                signedIn -> stringResource(R.string.set_track_signed_in_anon)
                !configured -> stringResource(R.string.set_track_needs_key_badge)
                else -> stringResource(R.string.set_track_sign_in)
            }
            val subtitle = when {
                signedIn -> stringResource(R.string.set_track_tap_sign_out)
                tracker.passwordLogin -> stringResource(R.string.set_track_password_method)
                configured -> stringResource(R.string.set_track_oauth_method)
                else -> stringResource(R.string.set_track_needs_key_sum)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !busy) {
                        when {
                            signedIn -> signOutService = service
                            tracker.passwordLogin -> passwordService = service
                            !configured -> missingKeyService = service
                            else -> vm.startTrackerAuth(service) { Share.openUrl(context, it) }
                        }
                    }
                    .heightIn(min = 60.dp)
                    .padding(horizontal = Dimens.l, vertical = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .glassFinish(GlassFinishRole.Tool, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.TrackChanges,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (signedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(service.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = when {
                        signedIn -> MaterialTheme.colorScheme.primaryContainer
                        !configured -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = when {
                        signedIn -> MaterialTheme.colorScheme.onPrimaryContainer
                        !configured -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ) {
                    Text(
                        badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Icon(
                    ActionIcons.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    // 2. Setup Guide
    SettingsCard {
        PreferenceItem(
            title = stringResource(R.string.set_track_guide_title),
            summary = stringResource(R.string.set_track_guide_sum),
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            onClick = { showGuide = true },
        )
    }

    // 3. Sync & Behavior
    PreferenceHeader(stringResource(R.string.set_track_sync_header))
    SettingsCard {
        SwitchPref(vm, s.trackAutoUpdate, R.string.set_track_auto, R.string.set_track_auto_sum)
        SwitchPref(vm, s.trackSyncRatings, R.string.set_track_sync_ratings, R.string.set_track_sync_ratings_sum)
        SwitchPref(vm, s.trackAlignProgress, R.string.set_track_align, R.string.set_track_align_sum)
        SwitchPref(vm, s.trackReverseSync, R.string.set_track_reverse, R.string.set_track_reverse_sum)
        ChoicePref(
            vm,
            s.trackTitleLanguage,
            R.string.set_track_title_lang,
            listOf(
                TrackTitleLanguage.AUTO.name to stringResource(R.string.set_track_lang_auto),
                TrackTitleLanguage.ROMAJI.name to "Romaji",
                TrackTitleLanguage.ENGLISH.name to "English",
                TrackTitleLanguage.NATIVE.name to stringResource(R.string.set_track_lang_native),
                TrackTitleLanguage.RUSSIAN.name to "Русский",
            ),
        )
        val pushState = actionRowState(SettingsAction.PUSH_TRACKING, activeAction, completedAction)
        PreferenceItem(
            stringResource(R.string.set_track_push),
            stringResource(R.string.set_track_push_sum),
            enabled = pushState != ActionRowState.RUNNING,
            onClick = vm::pushTracking,
            icon = settingIcon(R.string.set_track_push),
            trailing = { ActionRowTrailing(pushState) },
        )
    }

    // 4. Bulk Tools (only when signed in to at least one tracker)
    if (loggedInServices.isNotEmpty()) {
        PreferenceHeader(stringResource(R.string.set_track_bulk_header))
        SettingsCard {
            PreferenceItem(
                stringResource(R.string.set_track_bulk_link),
                stringResource(R.string.set_track_bulk_link_sum),
                enabled = !busy,
                onClick = { showBulkLink = true },
                icon = Icons.Outlined.Link,
            )
            val ratingsState = actionRowState(SettingsAction.PUSH_RATINGS, activeAction, completedAction)
            PreferenceItem(
                stringResource(R.string.set_track_push_ratings),
                stringResource(R.string.set_track_push_ratings_sum),
                enabled = !busy && ratingsState != ActionRowState.RUNNING,
                onClick = { showPushRatingsDialog = true },
                icon = Icons.Outlined.StarOutline,
                trailing = { ActionRowTrailing(ratingsState) },
            )
            PreferenceItem(
                stringResource(R.string.set_track_bulk_unlink),
                stringResource(R.string.set_track_bulk_unlink_sum),
                enabled = !busy,
                onClick = { showBulkUnlink = true },
                icon = Icons.Outlined.LinkOff,
            )
        }
    }

    // 5. OAuth App Keys (grouped, collapsible, with one-tap copy Redirect URI & open developer portal)
    PreferenceHeader(stringResource(R.string.set_track_keys))
    SettingsCard {
        Column(Modifier.yomuAnimateContentSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { keysExpanded = !keysExpanded }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = Dimens.l, vertical = Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Icon(Icons.Outlined.Key, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.set_track_keys), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.set_track_keys_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpandChevronIcon(expanded = keysExpanded)
            }
            AnimatedVisibility(visible = keysExpanded) {
                Column(Modifier.padding(bottom = Dimens.s)) {
                    val oauthServices = remember { TrackService.entries.filterNot { vm.trackers.tracker(it).passwordLogin } }
                    oauthServices.forEachIndexed { idx, service ->
                        if (idx > 0) {
                            HorizontalDivider(
                                Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                            )
                        }
                        val tracker = remember(version, service) { vm.trackers.tracker(service) }
                        val ownId = remember(version, service) { vm.trackers.store.clientIdOverride(service) }
                        val ownSecret = remember(version, service) { vm.trackers.store.clientSecretOverride(service) }
                        val configured = remember(version, service) { tracker.configured() }

                        Column(
                            Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                        ) {
                            // Header row: aligned with inner box text on the left and copy GlassIconButtons on the right.
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = Dimens.m, end = Dimens.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                            ) {
                                Text(
                                    service.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = if (configured) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                                    contentColor = if (configured) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                ) {
                                    Text(
                                        when {
                                            ownId.isNotBlank() -> stringResource(R.string.set_track_key_custom)
                                            configured -> stringResource(R.string.set_track_key_builtin)
                                            else -> stringResource(R.string.set_not_set)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                                GlassIconButton(onClick = { Share.openUrl(context, service.developerUrl) }) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.OpenInNew,
                                        stringResource(R.string.set_track_open_dev_portal, service.displayName),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            // Redirect URI row with matching GlassIconButton aligned with header & Client ID.
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { copyText("Redirect URI", tracker.redirectUri) },
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = Dimens.touch)
                                        .padding(start = Dimens.m, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            stringResource(R.string.set_track_redirect_label),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            tracker.redirectUri,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    GlassIconButton(onClick = { copyText("Redirect URI", tracker.redirectUri) }) {
                                        Icon(
                                            Icons.Outlined.ContentCopy,
                                            contentDescription = stringResource(R.string.set_track_copy_redirect),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            // Client ID row: identical alignment & GlassIconButton, shows full ID without truncation.
                            if (ownId.isNotBlank()) {
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { editKey = service to false },
                                ) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = Dimens.touch)
                                            .padding(start = Dimens.m, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.xs),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                "Client ID",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                ownId,
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            )
                                        }
                                        GlassIconButton(onClick = { copyText("${service.displayName} Client ID", ownId) }) {
                                            Icon(
                                                Icons.Outlined.ContentCopy,
                                                contentDescription = stringResource(R.string.set_track_copy_client_id),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            // Action buttons on a single horizontal row
                            if (ownId.isBlank() || tracker.needsSecret) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (ownId.isBlank()) {
                                        YomuAssistChip(
                                            onClick = { editKey = service to false },
                                            label = { Text("Client ID", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            leadingIcon = { Icon(Icons.Outlined.Key, null, Modifier.size(16.dp)) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (tracker.needsSecret) {
                                        YomuAssistChip(
                                            onClick = { editKey = service to true },
                                            label = {
                                                Text(
                                                    if (ownSecret.isNotBlank()) stringResource(R.string.set_track_client_secret_set) else "Client Secret",
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            },
                                            leadingIcon = { Icon(Icons.Outlined.Password, null, Modifier.size(16.dp)) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialogs & Sheets

    if (showGuide) {
        TrackerSetupGuideSheet(
            vm = vm,
            version = version,
            onCopy = ::copyText,
            onOpenUrl = { Share.openUrl(context, it) },
            onEditKey = { service ->
                showGuide = false
                keysExpanded = true
                editKey = service to false
            },
            onDismiss = { showGuide = false },
        )
    }

    passwordService?.let { service ->
        var username by remember(service) { mutableStateOf("") }
        var password by remember(service) { mutableStateOf("") }
        fun dismiss() {
            username = ""
            password = ""
            passwordService = null
        }
        YomuDialog(
            onDismissRequest = { dismiss() },
            title = { Text(service.displayName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(stringResource(R.string.set_track_password_notice_service, service.displayName))
                    GlassTextField(
                        username,
                        { username = it },
                        label = { Text(stringResource(R.string.set_track_email)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    GlassTextField(
                        password,
                        { password = it },
                        label = { Text(stringResource(R.string.set_track_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                GlassButton(
                    accent = true,
                    enabled = username.isNotBlank() && password.isNotEmpty(),
                    onClick = {
                        vm.trackerPasswordLogin(service, username, password)
                        dismiss()
                    },
                ) { Text(stringResource(R.string.set_track_sign_in)) }
            },
            dismissButton = {
                val hide = LocalSheetDismiss.current ?: { dismiss() }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }

    signOutService?.let { service ->
        ConfirmDialog(
            stringResource(R.string.set_track_sign_out),
            stringResource(R.string.set_track_sign_out_confirm, service.displayName),
            stringResource(R.string.set_track_sign_out),
            onConfirm = { vm.trackerLogout(service) },
            onDismiss = { signOutService = null },
            destructive = true,
        )
    }

    missingKeyService?.let { service ->
        val tracker = vm.trackers.tracker(service)
        YomuDialog(
            onDismissRequest = { missingKeyService = null },
            title = { Text(service.displayName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(stringResource(R.string.set_track_no_key, service.displayName, tracker.redirectUri))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        YomuAssistChip(
                            onClick = { copyText("Redirect URI", tracker.redirectUri) },
                            label = { Text(stringResource(R.string.set_track_copy_redirect)) },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp)) },
                        )
                        YomuAssistChip(
                            onClick = { Share.openUrl(context, service.developerUrl) },
                            label = { Text(stringResource(R.string.set_track_open_site)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp)) },
                        )
                    }
                }
            },
            confirmButton = {
                GlassButton(
                    accent = true,
                    onClick = {
                        missingKeyService = null
                        keysExpanded = true
                        editKey = service to false
                    },
                ) {
                    Text(stringResource(R.string.set_track_enter_key))
                }
            },
            dismissButton = {
                val hide = LocalSheetDismiss.current ?: { missingKeyService = null }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }

    if (showBulkLink) {
        var selectedService by remember(loggedInServices) { mutableStateOf(loggedInServices.firstOrNull()) }
        var selectedScope by remember { mutableStateOf(BulkLinkScope.READ_AND_RATED) }
        YomuDialog(
            onDismissRequest = { showBulkLink = false },
            title = { Text(stringResource(R.string.set_track_bulk_link)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
                    Text(
                        stringResource(R.string.set_track_bulk_link_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (loggedInServices.size > 1) {
                        Text(stringResource(R.string.set_track_choose_service), style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                        ) {
                            loggedInServices.forEach { svc ->
                                YomuFilterChip(
                                    selected = selectedService == svc,
                                    onClick = { selectedService = svc },
                                    label = { Text(svc.displayName) },
                                )
                            }
                        }
                    }
                    Text(stringResource(R.string.set_track_bulk_scope_label), style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                    ) {
                        listOf(
                            BulkLinkScope.READ_AND_RATED to R.string.set_track_scope_read_rated,
                            BulkLinkScope.FAVORITES to R.string.set_track_scope_favorites,
                            BulkLinkScope.ALL to R.string.set_track_scope_all,
                        ).forEach { (scope, labelRes) ->
                            YomuFilterChip(
                                selected = selectedScope == scope,
                                onClick = { selectedScope = scope },
                                label = { Text(stringResource(labelRes)) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                GlassButton(
                    accent = true,
                    enabled = selectedService != null,
                    onClick = {
                        val svc = selectedService ?: return@GlassButton
                        showBulkLink = false
                        vm.bulkLinkTracker(svc, selectedScope)
                    },
                ) { Text(stringResource(R.string.set_track_bulk_start)) }
            },
            dismissButton = {
                YomuSecondaryButton(onClick = { showBulkLink = false }) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }

    bulkProgress?.let { progress ->
        BulkLinkProgressDialog(progress)
    }

    bulkReport?.let { report ->
        BulkLinkReportDialog(report, onDismiss = vm::dismissBulkLinkReport)
    }

    if (showPushRatingsDialog) {
        var overwrite by remember { mutableStateOf(false) }
        YomuDialog(
            onDismissRequest = { showPushRatingsDialog = false },
            title = { Text(stringResource(R.string.set_track_push_ratings)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(
                        stringResource(R.string.set_track_push_ratings_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PreferenceSwitch(
                        stringResource(R.string.set_track_push_ratings_overwrite),
                        overwrite,
                        { overwrite = it },
                    )
                }
            },
            confirmButton = {
                GlassButton(
                    accent = true,
                    onClick = {
                        showPushRatingsDialog = false
                        vm.pushLocalRatings(overwrite)
                    },
                ) { Text(stringResource(R.string.set_track_send_action)) }
            },
            dismissButton = {
                YomuSecondaryButton(onClick = { showPushRatingsDialog = false }) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }

    if (showBulkUnlink) {
        var removeRemote by remember { mutableStateOf(false) }
        YomuDialog(
            onDismissRequest = { showBulkUnlink = false },
            title = { Text(stringResource(R.string.set_track_bulk_unlink)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    PreferenceSwitch(stringResource(R.string.set_track_bulk_unlink_remote), removeRemote, { removeRemote = it })
                    loggedInServices.forEach { svc ->
                        PreferenceItem(svc.displayName, onClick = { showBulkUnlink = false; vm.bulkUnlinkTracker(svc, removeRemote) })
                    }
                }
            },
            confirmButton = { YomuTextButton(onClick = { showBulkUnlink = false }) { Text(stringResource(CoreR.string.cancel)) } },
        )
    }

    editKey?.let { (service, secret) ->
        val store = vm.trackers.store
        if (secret) {
            SecretInputDialog(
                stringResource(R.string.set_track_client_secret, service.displayName),
                store.clientSecretOverride(service),
                onConfirm = { v -> vm.setTrackerClient(service, store.clientIdOverride(service), v) { editKey = null } },
                onDismiss = { editKey = null },
            )
        } else {
            TextInputDialog(
                stringResource(R.string.set_track_client_id, service.displayName),
                store.clientIdOverride(service),
                onConfirm = { v -> vm.setTrackerClient(service, v, null) { editKey = null } },
                onDismiss = { editKey = null },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrackerSetupGuideSheet(
    vm: SettingsViewModel,
    version: Int,
    onCopy: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onEditKey: (TrackService) -> Unit,
    onDismiss: () -> Unit,
) {
    YomuSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.m),
        ) {
            SheetTitle(stringResource(R.string.set_track_guide_title))
            Text(
                stringResource(R.string.set_track_guide_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Dimens.l),
            )
            // OAuth services guide cards
            val oauthGuides = listOf(
                Triple(TrackService.SHIKIMORI, R.string.set_track_guide_shikimori_steps, true),
                Triple(TrackService.ANILIST, R.string.set_track_guide_anilist_steps, false),
                Triple(TrackService.MYANIMELIST, R.string.set_track_guide_mal_steps, false),
            )
            oauthGuides.forEach { (service, stepsRes, _) ->
                val tracker = remember(version, service) { vm.trackers.tracker(service) }
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.l),
                ) {
                    Column(
                        Modifier.padding(Dimens.m),
                        verticalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        Text(
                            service.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            stringResource(stepsRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCopy("Redirect URI", tracker.redirectUri) },
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 44.dp)
                                    .padding(horizontal = Dimens.m, vertical = Dimens.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    tracker.redirectUri,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.width(Dimens.xs))
                                Icon(
                                    Icons.Outlined.ContentCopy,
                                    stringResource(R.string.set_track_copy_redirect),
                                    Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                        ) {
                            YomuAssistChip(
                                onClick = { onCopy("Redirect URI", tracker.redirectUri) },
                                label = { Text(stringResource(R.string.set_track_copy_redirect)) },
                                leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp)) },
                            )
                            YomuAssistChip(
                                onClick = { onOpenUrl(service.developerUrl) },
                                label = { Text(stringResource(R.string.set_track_open_site)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(16.dp)) },
                            )
                            YomuAssistChip(
                                onClick = { onEditKey(service) },
                                label = { Text(stringResource(R.string.set_track_enter_key)) },
                                leadingIcon = { Icon(Icons.Outlined.Key, null, Modifier.size(16.dp)) },
                            )
                        }
                    }
                }
            }
            // Password services guide card (Kitsu & MangaUpdates)
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.055f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.l),
            ) {
                Column(
                    Modifier.padding(Dimens.m),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Text(
                        stringResource(R.string.set_track_guide_password_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.set_track_guide_password_steps),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // Tips for already-read/rated manga
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.l),
            ) {
                Column(
                    Modifier.padding(Dimens.m),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Text(
                        stringResource(R.string.set_track_guide_tips_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(R.string.set_track_guide_tips_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun BulkLinkProgressDialog(progress: BulkLinkProgress) {
    YomuDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.set_track_bulk_link)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                if (progress.total > 0) {
                    LinearProgressIndicator(
                        progress = { (progress.processed.toFloat() / progress.total.coerceAtLeast(1)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        stringResource(
                            R.string.set_track_bulk_progress_count,
                            progress.processed,
                            progress.total,
                            progress.linked,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (progress.currentTitle.isNotBlank()) {
                    Text(
                        progress.currentTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun BulkLinkReportDialog(report: BulkLinkReport, onDismiss: () -> Unit) {
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_track_bulk_report_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Text(
                    stringResource(
                        R.string.set_track_bulk_report_summary,
                        report.linked,
                        report.skipped,
                        report.failed,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (report.ambiguous.isNotEmpty()) {
                    Text(
                        stringResource(R.string.set_track_bulk_ambiguous_header),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    report.ambiguous.take(15).forEach { (_, title) ->
                        Text(
                            "• $title",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (report.ambiguous.size > 15) {
                        Text(
                            "+${report.ambiguous.size - 15}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            GlassButton(accent = true, onClick = onDismiss) {
                Text(stringResource(CoreR.string.ok))
            }
        },
    )
}
