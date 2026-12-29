package app.yomu.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.LayoutDirection
import app.yomu.core.ui.components.animateMotionFloat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuRadioButton
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.backup.SyncManager
import app.yomu.domain.sync.SyncCategory
import app.yomu.domain.sync.SyncFailure
import app.yomu.domain.sync.SyncStep
import app.yomu.domain.sync.SyncWizard
import app.yomu.domain.sync.classifySyncFailure
import app.yomu.core.ui.R as CoreR

/**
 * B03: the setup wizard is a real stepper over the pure [SyncWizard] state machine. Each step writes only the setting
 * it owns, PROBE calls the real connection check, and nothing is enabled before the confirmed preview is finished.
 */
@Composable
internal fun SyncWizardDialog(vm: SettingsViewModel) {
    val state by vm.syncWizard.collectAsStateWithLifecycle()
    val current = state ?: return
    val busy by vm.busy.collectAsStateWithLifecycle()
    val s = vm.settings
    val cloud = org.koin.compose.koinInject<app.yomu.data.backup.AppFolderOAuth>()

    YomuDialog(
        onDismissRequest = vm::closeSyncWizard,
        title = { Text(stringResource(R.string.set_sync_wizard_title)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Text(
                    stringResource(R.string.set_sync_wizard_progress, current.step.ordinal + 1, SyncStep.entries.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                val stepPosition = animateMotionFloat(current.step.ordinal.toFloat(), "sync-step")
                val ink = MaterialTheme.colorScheme.primary
                Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                    val count = SyncStep.entries.size
                    val gap = 14.dp.toPx()
                    fun x(index: Float) = center.x + (index - (count - 1) / 2f) * gap *
                        (if (layoutDirection == LayoutDirection.Rtl) -1f else 1f)
                    repeat(count) { drawCircle(ink.copy(alpha = .22f), 3.dp.toPx(), Offset(x(it.toFloat()), center.y)) }
                    val pos = stepPosition.value
                    val fraction = pos % 1f
                    val stretch = gap * fraction * (1f - fraction)
                    drawLine(ink, Offset(x(pos) - stretch, center.y), Offset(x(pos) + stretch, center.y),
                        strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
                }
                Text(stringResource(current.step.label()), style = MaterialTheme.typography.titleMedium)
                AnimatedContent(
                    targetState = current.step,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "sync-wizard-step",
                ) { step ->
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                        when (step) {
                            SyncStep.BACKEND -> {
                                Hint(stringResource(R.string.set_sync_wizard_backend_hint))
                                val currentCloud = app.yomu.data.backup.AppFolderProvider.entries.firstOrNull { it.name == current.backend }
                                val cloudOptions = (cloud.available() + listOfNotNull(currentCloud)).distinct().map { it.name to it.label }
                                val backendOptions = listOf(
                                    SyncManager.FOLDER to stringResource(R.string.set_sync_target_folder),
                                    SyncManager.WEBDAV to stringResource(R.string.set_sync_target_webdav),
                                    SyncManager.GITHUB to stringResource(R.string.set_sync_target_github),
                                ) + cloudOptions
                                val selectedBackend = current.backend ?: SyncManager.FOLDER
                                backendOptions.forEach { (value, label) ->
                                    WizardRadioRow(
                                        selected = selectedBackend == value,
                                        label = label,
                                        onClick = { vm.wizardSetBackend(value) },
                                    )
                                }
                            }
                            SyncStep.INPUT -> {
                                Hint(stringResource(R.string.set_sync_wizard_input_hint))
                                // Any credential edit drops a probe done with the old values. The "Details are
                                // entered" checkbox is unchecked by the state machine and stays the way to re-confirm.
                                val onCredentialChanged = { vm.wizardInputReady(false) }
                                when (current.backend) {
                                    SyncManager.WEBDAV -> {
                                        val webdavUrl by s.webdavUrl.state()
                                        val webdavUser by s.webdavUser.state()
                                        val webdavPassword by s.webdavPassword.state()
                                        var urlText by remember(webdavUrl) { mutableStateOf(webdavUrl) }
                                        var userText by remember(webdavUser) { mutableStateOf(webdavUser) }
                                        var passwordText by remember(webdavPassword) { mutableStateOf(webdavPassword) }
                                        GlassTextField(
                                            value = urlText,
                                            onValueChange = { urlText = it; vm.set(s.webdavUrl, it); onCredentialChanged() },
                                            label = { Text(stringResource(R.string.set_webdav_url)) },
                                            placeholder = { Text(stringResource(R.string.set_webdav_url_hint)) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        GlassTextField(
                                            value = userText,
                                            onValueChange = { userText = it; vm.set(s.webdavUser, it); onCredentialChanged() },
                                            label = { Text(stringResource(R.string.set_webdav_user)) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        GlassTextField(
                                            value = passwordText,
                                            onValueChange = { passwordText = it; vm.set(s.webdavPassword, it); onCredentialChanged() },
                                            label = { Text(stringResource(R.string.set_webdav_password)) },
                                            visualTransformation = PasswordVisualTransformation(),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    SyncManager.GITHUB -> {
                                        val githubToken by s.githubToken.state()
                                        val githubRepo by s.githubRepo.state()
                                        var tokenText by remember(githubToken) { mutableStateOf(githubToken) }
                                        var repoText by remember(githubRepo) { mutableStateOf(githubRepo) }
                                        GlassTextField(
                                            value = tokenText,
                                            onValueChange = { tokenText = it; vm.set(s.githubToken, it); onCredentialChanged() },
                                            label = { Text(stringResource(R.string.set_github_token)) },
                                            visualTransformation = PasswordVisualTransformation(),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        GlassTextField(
                                            value = repoText,
                                            onValueChange = { repoText = it; vm.set(s.githubRepo, it); onCredentialChanged() },
                                            label = { Text(stringResource(R.string.set_github_repo)) },
                                            placeholder = { Text(stringResource(R.string.set_github_repo_hint)) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    SyncManager.DROPBOX -> AppFolderCredentialRow(
                                        cloud,
                                        app.yomu.data.backup.AppFolderProvider.DROPBOX,
                                        onChanged = onCredentialChanged,
                                    )
                                    SyncManager.ONEDRIVE -> AppFolderCredentialRow(
                                        cloud,
                                        app.yomu.data.backup.AppFolderProvider.ONEDRIVE,
                                        onChanged = onCredentialChanged,
                                    )
                                    else -> {
                                        val folder by s.syncFolder.state()
                                        val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
                                            uri?.let {
                                                vm.setSyncFolder(it)
                                                onCredentialChanged()
                                            }
                                        }
                                        PreferenceItem(
                                            stringResource(R.string.set_sync_folder),
                                            folder.takeIf { it.isNotBlank() }?.let { android.net.Uri.decode(it.substringAfterLast("/tree/")) }
                                                ?: stringResource(R.string.set_not_set),
                                            Icons.Outlined.CloudSync,
                                            onClick = { pick.launch(null) },
                                        )
                                    }
                                }
                                WizardCheckRow(
                                    checked = current.inputReady,
                                    label = stringResource(R.string.set_sync_wizard_input_ready),
                                    onClick = { vm.wizardInputReady(!current.inputReady) },
                                )
                            }
                            SyncStep.PROBE -> {
                                Hint(stringResource(R.string.set_sync_wizard_probe_hint))
                                PreferenceItem(
                                    stringResource(R.string.set_sync_wizard_check),
                                    stringResource(R.string.set_sync_check),
                                    Icons.Outlined.CloudSync,
                                    enabled = !busy,
                                    onClick = vm::probeSyncWizard,
                                )
                                current.failure?.let { SyncRecoveryCard(it) }
                                if (current.probePassed) {
                                    Text(
                                        stringResource(R.string.set_sync_check_ok),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            SyncStep.CATEGORIES -> {
                                Hint(stringResource(R.string.set_sync_wizard_categories_hint))
                                SyncCategory.entries.forEach { category ->
                                    WizardCheckRow(
                                        checked = category in current.categories,
                                        label = stringResource(category.label()),
                                        onClick = { vm.wizardToggleCategory(category) },
                                    )
                                }
                            }
                            SyncStep.SCHEDULE -> {
                                Hint(stringResource(R.string.set_sync_wizard_schedule_hint))
                                listOf(0, 1, 3, 6, 12, 24).forEach { hours ->
                                    WizardRadioRow(
                                        selected = current.scheduleHours == hours,
                                        label = if (hours == 0) stringResource(R.string.set_off)
                                        else pluralStringResource(R.plurals.set_every_hours, hours, hours),
                                        onClick = { vm.wizardSchedule(hours) },
                                    )
                                }
                            }
                            SyncStep.PREVIEW -> {
                                val backend = when (current.backend) {
                                    SyncManager.WEBDAV -> stringResource(R.string.set_sync_target_webdav)
                                    SyncManager.GITHUB -> stringResource(R.string.set_sync_target_github)
                                    SyncManager.DROPBOX -> "Dropbox"
                                    SyncManager.ONEDRIVE -> "OneDrive"
                                    else -> stringResource(R.string.set_sync_target_folder)
                                }
                                val interval = if (current.scheduleHours == 0) stringResource(R.string.set_off)
                                else pluralStringResource(R.plurals.set_every_hours, current.scheduleHours, current.scheduleHours)
                                Text(
                                    stringResource(R.string.set_sync_wizard_preview, backend, current.categories.size, interval),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                WizardCheckRow(
                                    checked = current.previewConfirmed,
                                    label = stringResource(R.string.set_sync_wizard_preview_confirm),
                                    onClick = { vm.wizardConfirmPreview(!current.previewConfirmed) },
                                )
                            }
                            SyncStep.READY -> Text(
                                stringResource(R.string.set_sync_wizard_ready),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (current.step == SyncStep.READY) {
                GlassButton(accent = true, onClick = { vm.wizardFinish() }) { Text(stringResource(R.string.set_sync_wizard_finish)) }
            } else {
                GlassButton(
                    accent = true,
                    enabled = SyncWizard.canAdvance(current) && !busy,
                    onClick = vm::wizardAdvance,
                ) { Text(stringResource(R.string.set_sync_wizard_next)) }
            }
        },
        dismissButton = {
            YomuSecondaryButton(
                onClick = { if (current.step == SyncStep.BACKEND) vm.closeSyncWizard() else vm.wizardBack() },
            ) {
                Text(
                    if (current.step == SyncStep.BACKEND) stringResource(CoreR.string.cancel)
                    else stringResource(R.string.set_sync_wizard_back),
                )
            }
        },
    )
}

/** One status line plus the concrete recovery the last sync failure needs. */
@Composable
internal fun ColumnScope.SyncRecoveryBanner(vm: SettingsViewModel) {
    val summary by vm.syncSummary.collectAsStateWithLifecycle()
    val error = summary.error ?: return
    val kind = classifySyncFailure(error)
    val recovery = SyncWizard.recovery(kind)
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
    ) {
        Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Text(
                stringResource(R.string.set_sync_recovery_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                stringResource(kind.adviceLabel()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            YomuTextButton(onClick = { if (recovery.retryNow) vm.syncNow() else vm.openSyncWizard() }) {
                Text(
                    stringResource(if (recovery.retryNow) R.string.set_sync_recovery_retry else R.string.set_sync_recovery_open),
                )
            }
        }
    }
}

@Composable
private fun SyncRecoveryCard(failure: SyncFailure) {
    val recovery = SyncWizard.recovery(failure)
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
            Text(
                stringResource(R.string.set_sync_recovery_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                stringResource(failure.adviceLabel()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                stringResource(if (recovery.retryNow) R.string.set_sync_recovery_retry_hint else R.string.set_sync_recovery_user_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun WizardCheckRow(checked: Boolean, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        YomuCheckbox(checked = checked, onCheckedChange = null)
        Text(label, Modifier.padding(start = Dimens.s), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun WizardRadioRow(selected: Boolean, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        YomuRadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = Dimens.s), style = MaterialTheme.typography.bodyMedium)
    }
}

private fun SyncStep.label(): Int = when (this) {
    SyncStep.BACKEND -> R.string.set_sync_step_backend
    SyncStep.INPUT -> R.string.set_sync_step_input
    SyncStep.PROBE -> R.string.set_sync_step_probe
    SyncStep.CATEGORIES -> R.string.set_sync_step_categories
    SyncStep.SCHEDULE -> R.string.set_sync_step_schedule
    SyncStep.PREVIEW -> R.string.set_sync_step_preview
    SyncStep.READY -> R.string.set_sync_step_ready
}

private fun SyncCategory.label(): Int = when (this) {
    SyncCategory.PROGRESS -> R.string.set_sync_progress
    SyncCategory.CATALOG -> R.string.set_sync_catalog
    SyncCategory.ANNOTATIONS -> R.string.set_sync_annotations
    SyncCategory.BOOKMARKS -> R.string.set_sync_bookmarks
    SyncCategory.WORDS -> R.string.set_sync_words
    SyncCategory.FILES -> R.string.set_sync_book_files
    SyncCategory.GLOSSARY -> R.string.set_sync_glossary
}

private fun SyncFailure.adviceLabel(): Int = when (this) {
    SyncFailure.AUTH -> R.string.set_sync_recovery_auth
    SyncFailure.NETWORK -> R.string.set_sync_recovery_network
    SyncFailure.STORAGE -> R.string.set_sync_recovery_storage
    SyncFailure.BATTERY -> R.string.set_sync_recovery_battery
    SyncFailure.OTHER -> R.string.set_sync_recovery_other
}
