package app.yomu.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.Share
import app.yomu.core.common.TimeFormat
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassTextField
import app.yomu.core.ui.components.LocalSheetDismiss
import app.yomu.core.ui.components.PreferenceHeader
import app.yomu.core.ui.components.TextInputDialog
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.navBarBottomPadding
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.audio.YouTubeAuth
import app.yomu.data.audio.YouTubeClient
import app.yomu.data.backup.GitHubSyncBackend
import app.yomu.data.backup.MihonExportResult
import app.yomu.data.backup.MihonExporter
import app.yomu.data.backup.SyncManager
import app.yomu.domain.model.QuickActions
import app.yomu.domain.model.QuickMenuStyle
import app.yomu.domain.model.RadialLabelStyle
import app.yomu.domain.model.ReaderBarAction
import app.yomu.domain.model.ReaderBarActions
import app.yomu.domain.tracking.TrackService
import app.yomu.feature.annotations.icon
import app.yomu.feature.annotations.label
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import app.yomu.core.ui.R as CoreR

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs))
}

internal enum class ActionRowState { IDLE, RUNNING, DONE }

internal fun actionRowState(
    action: SettingsAction,
    active: SettingsAction?,
    completed: SettingsAction?,
): ActionRowState = when {
    active == action -> ActionRowState.RUNNING
    completed == action -> ActionRowState.DONE
    else -> ActionRowState.IDLE
}

@Composable
internal fun ActionRowTrailing(state: ActionRowState, showChevron: Boolean = true) {
    AnimatedContent(
        targetState = state,
        transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.8f)) },
        label = "action-row-trailing",
    ) { target ->
        when (target) {
            ActionRowState.RUNNING -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            ActionRowState.DONE -> Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            ActionRowState.IDLE -> if (showChevron) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// region Sync

@Composable
internal fun ColumnScope.SyncSection(vm: SettingsViewModel, onOpenProblems: () -> Unit) {
    val s = vm.settings
    val context = LocalContext.current
    val backend by s.syncBackend.state()
    val folder by s.syncFolder.state()
    val url by s.webdavUrl.state()
    val githubToken by s.githubToken.state()
    val githubRepo by s.githubRepo.state()
    val enabled by s.syncEnabled.state()
    val lastSync by s.lastSyncAt.state()
    val lastError by s.lastSyncError.state()
    val timeFormat by s.timeFormat.state()
    val webdav = backend == SyncManager.WEBDAV
    val github = backend == SyncManager.GITHUB
    val cloud = koinInject<app.yomu.data.backup.AppFolderOAuth>()
    val cloudProvider = app.yomu.data.backup.AppFolderProvider.entries.firstOrNull { it.name == backend }
    val cloudStatus = cloudProvider?.let {
        cloud.observeStatus(it).collectAsStateWithLifecycle(
            app.yomu.data.backup.CloudAccountStatus(it, app.yomu.data.backup.CloudAccountState.SIGNED_OUT),
        ).value
    }
    val configured = when {
        webdav -> url.isNotBlank()
        github -> githubToken.isNotBlank() && githubRepo.isNotBlank()
        cloudProvider != null -> cloudStatus?.state == app.yomu.data.backup.CloudAccountState.CONNECTED
        else -> folder.isNotBlank()
    }
    var createRepo by remember { mutableStateOf(false) }
    val folderPick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(vm::setSyncFolder) }

    val activeAction by vm.activeAction.collectAsStateWithLifecycle()
    val completedAction by vm.completedAction.collectAsStateWithLifecycle()
    Hint(stringResource(R.string.set_sync_hint))
    // B03: one guided path through backend → credentials → probe → categories → schedule → preview, plus a
    // recovery line that says what the last failure actually needs instead of a bare error string.
    SyncRecoveryBanner(vm)
    SettingsCard {
        PreferenceItem(
            stringResource(R.string.set_sync_wizard_open),
            stringResource(R.string.set_sync_wizard_open_sum),
            icon = ActionIcons.Adjust,
            onClick = { vm.openSyncWizard() },
        )
        PreferenceSwitch(stringResource(R.string.set_sync), enabled, { v -> vm.set(s.syncEnabled, v) { vm.rescheduleSync() } }, enabled = configured, icon = settingIcon(R.string.set_sync))
        val last = if (lastSync > 0) TimeFormat.formatDateTime(context, timeFormat, lastSync) else null
        val syncNowState = actionRowState(SettingsAction.SYNC_NOW, activeAction, completedAction)
        PreferenceItem(
            stringResource(R.string.set_sync_now),
            last?.let { stringResource(R.string.set_last_time, it) },
            enabled = configured && syncNowState != ActionRowState.RUNNING,
            onClick = vm::syncNow,
            icon = settingIcon(R.string.set_sync_now),
            trailing = { ActionRowTrailing(syncNowState) },
        )
    }
    val summary by vm.syncSummary.collectAsStateWithLifecycle()
    if (summary.hasRun) {
        Hint(
            when {
                summary.error != null -> stringResource(R.string.set_sync_summary_error, summary.error!!)
                summary.conflicts > 0 -> stringResource(R.string.set_sync_summary_partial, summary.conflicts)
                else -> stringResource(R.string.set_sync_summary_ok)
            },
        )
    }
    if (lastError.isNotBlank()) {
        PreferenceItem(
            stringResource(R.string.set_sync_problems),
            stringResource(R.string.set_sync_failed, lastError),
            icon = Icons.Outlined.ErrorOutline,
            onClick = onOpenProblems,
        )
    }

    PreferenceHeader(stringResource(R.string.set_sync_target))
    val cloudOptions = (cloud.available() + listOfNotNull(cloudProvider)).distinct().map { it.name to it.label }
    ChoicePref(
        vm, s.syncBackend, R.string.set_sync_method,
        listOf(
            SyncManager.FOLDER to stringResource(R.string.set_sync_target_folder),
            SyncManager.WEBDAV to stringResource(R.string.set_sync_target_webdav),
            SyncManager.GITHUB to stringResource(R.string.set_sync_target_github),
        ) + cloudOptions,
        after = { vm.rescheduleSync() },
    )
    if (webdav) {
        TextPref(vm, s.webdavUrl, R.string.set_webdav_url, summaryWhenEmpty = R.string.set_webdav_url_hint, icon = Icons.Outlined.CloudSync)
        TextPref(vm, s.webdavUser, R.string.set_webdav_user, icon = Icons.Outlined.Person)
        SecretPrefRow(vm, s.webdavPassword, R.string.set_webdav_password, summaryWhenEmpty = R.string.set_webdav_password_sum, icon = Icons.Outlined.Password)
    } else if (cloudProvider != null) {
        CloudAccountCard(
            oauth = cloud,
            provider = cloudProvider,
            modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
        )
    } else if (github) {
        Hint(stringResource(R.string.set_github_hint))
        GitHubCredentialRow(vm)
        TextPref(vm, s.githubRepo, R.string.set_github_repo, summaryWhenEmpty = R.string.set_github_repo_hint, icon = Icons.Outlined.CloudSync)
        PreferenceItem(
            stringResource(R.string.set_github_create),
            stringResource(R.string.set_github_create_sum),
            enabled = githubToken.isNotBlank(),
            onClick = { createRepo = true },
            icon = Icons.Outlined.CreateNewFolder,
        )
    } else {
        PreferenceItem(
            stringResource(R.string.set_sync_folder),
            folder.takeIf { it.isNotBlank() }?.let { android.net.Uri.decode(it.substringAfterLast("/tree/")) } ?: stringResource(R.string.set_not_set),
            onClick = { folderPick.launch(null) },
            icon = settingIcon(R.string.set_sync_folder),
        )
    }
    val checkState = actionRowState(SettingsAction.CHECK_SYNC, activeAction, completedAction)
    PreferenceItem(
        stringResource(R.string.set_sync_check),
        enabled = configured && checkState != ActionRowState.RUNNING,
        onClick = vm::checkSync,
        icon = settingIcon(R.string.set_sync_check),
        trailing = { ActionRowTrailing(checkState) },
    )
    if (createRepo) {
        TextInputDialog(
            title = stringResource(R.string.set_github_create),
            initial = GitHubSyncBackend.DEFAULT_REPOSITORY,
            label = stringResource(R.string.set_github_create_name),
            onConfirm = { name -> createRepo = false; vm.createGitHubRepository(name) },
            onDismiss = { createRepo = false },
        )
    }

    PreferenceHeader(stringResource(R.string.set_sync_when))
    SettingsCard {
        SwitchPref(vm, s.syncOnStart, R.string.set_sync_on_start)
        SwitchPref(vm, s.syncOnExit, R.string.set_sync_on_exit)
        ChoicePref(
            vm, s.syncIntervalHours, R.string.set_sync_interval,
            listOf(0, 1, 3, 6, 12, 24).map { h -> h to if (h <= 0) stringResource(R.string.set_off) else pluralStringResource(R.plurals.set_every_hours, h, h) },
            after = { vm.rescheduleSync() },
        )
        if (webdav || github || cloudProvider != null) {
            SwitchPref(vm, s.syncWifiOnly, R.string.set_sync_wifi_only, R.string.set_sync_wifi_only_sum, after = { vm.rescheduleSync() })
        }
    }

    PreferenceHeader(stringResource(R.string.set_sync_what))
    Hint(stringResource(R.string.set_sync_what_hint))
    SettingsCard {
        SwitchPref(vm, s.syncProgress, R.string.set_sync_progress, R.string.set_sync_progress_sum)
        SwitchPref(vm, s.syncAnnotations, R.string.set_sync_annotations, R.string.set_sync_annotations_sum)
        SwitchPref(vm, s.syncBookmarks, R.string.set_sync_bookmarks, R.string.set_sync_bookmarks_sum)
        SwitchPref(vm, s.syncWords, R.string.set_sync_words, R.string.set_sync_words_sum)
        SwitchPref(vm, s.syncGlossary, R.string.set_sync_glossary, R.string.set_sync_glossary_sum)
        SwitchPref(vm, s.syncCatalog, R.string.set_sync_catalog, R.string.set_sync_catalog_sum)
        SwitchPref(vm, s.syncTrackLinks, R.string.set_sync_track_links, R.string.set_sync_track_links_sum)
        SwitchPref(vm, s.syncBookFiles, R.string.set_sync_book_files, R.string.set_sync_book_files_sum)
        SwitchPref(vm, s.syncDeletions, R.string.set_sync_deletions, R.string.set_sync_deletions_sum)
    }

    // Audiobooks are listed separately because their parts do not all travel: a truthful list is better than a switch
    // that looks like it covers bookmarks and files when it does not.
    PreferenceHeader(stringResource(R.string.set_sync_audio))
    Hint(stringResource(R.string.set_sync_audio_hint))
    SettingsCard {
        PreferenceItem(stringResource(R.string.set_sync_audio_progress), stringResource(R.string.set_sync_audio_progress_sum), icon = Icons.Outlined.Headphones)
        PreferenceItem(stringResource(R.string.set_sync_audio_bookmarks), stringResource(R.string.set_sync_audio_bookmarks_sum), icon = ActionIcons.Bookmark)
        PreferenceItem(stringResource(R.string.set_sync_audio_player), stringResource(R.string.set_sync_audio_player_sum), icon = ActionIcons.Adjust)
        PreferenceItem(stringResource(R.string.set_sync_audio_files), stringResource(R.string.set_sync_audio_files_sum), icon = Icons.Outlined.CloudDownload)
    }
    if (webdav) {
        Hint(stringResource(R.string.set_sync_track_links_hint))
        Hint(stringResource(R.string.set_sync_webdav_etag_hint))
    } else if (github || cloudProvider != null) {
        Hint(stringResource(R.string.set_sync_track_links_hint))
    } else {
        Hint(stringResource(R.string.set_sync_track_links_hint))
        Hint(stringResource(R.string.set_sync_folder_warning))
    }

    Hint(stringResource(R.string.set_sync_all_devices))
    SyncWizardDialog(vm)
}

// endregion

// region YouTube

@Composable
internal fun ColumnScope.YouTubeSection(links: SettingsLinks) {
    var signedIn by remember { mutableStateOf(YouTubeAuth.isSignedIn()) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val youtube: YouTubeClient = koinInject()
    var accountName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(signedIn) {
        accountName = if (signedIn) runCatching { youtube.accountName() }.getOrNull() else null
    }
    // Coming back from the sign-in WebView: read the cookies again, without leaving the screen.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) signedIn = YouTubeAuth.isSignedIn()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    Hint(stringResource(R.string.set_youtube_hint))
    SettingsCard {
        PreferenceItem(
            stringResource(R.string.set_youtube_account),
            when {
                signedIn && !accountName.isNullOrBlank() -> stringResource(R.string.set_youtube_signed_in_as, accountName.orEmpty())
                signedIn -> stringResource(R.string.set_youtube_signed_in)
                else -> stringResource(R.string.set_youtube_signed_out)
            },
            icon = Icons.Outlined.Person,
        )
        if (signedIn) {
            PreferenceItem(
                stringResource(R.string.set_youtube_sign_out),
                stringResource(R.string.set_youtube_sign_out_sum),
                icon = Icons.AutoMirrored.Outlined.Logout,
                onClick = { confirmSignOut = true },
            )
        } else {
            PreferenceItem(
                stringResource(R.string.set_youtube_sign_in),
                stringResource(R.string.set_youtube_sign_in_sum),
                icon = Icons.AutoMirrored.Outlined.Login,
                onClick = links.onOpenYouTubeLogin,
            )
        }
    }
    Hint(stringResource(R.string.set_youtube_cookie_hint))

    if (confirmSignOut) {
        ConfirmDialog(
            stringResource(R.string.set_youtube_sign_out),
            stringResource(R.string.set_youtube_sign_out_confirm),
            stringResource(R.string.set_youtube_sign_out),
            onConfirm = { YouTubeAuth.signOut(); signedIn = false },
            onDismiss = { confirmSignOut = false },
            destructive = true,
        )
    }
}

// endregion

// region Tracking

@Composable
internal fun ColumnScope.TrackingSection(vm: SettingsViewModel) {
    val s = vm.settings
    val context = LocalContext.current
    // Recomposes after a sign-in (the browser comes back to TrackLoginActivity) or a sign-out.
    val version by vm.trackers.store.version.collectAsStateWithLifecycle()
    var signOut by remember { mutableStateOf<TrackService?>(null) }
    var noKey by remember { mutableStateOf<TrackService?>(null) }
    var editKey by remember { mutableStateOf<Pair<TrackService, Boolean>?>(null) }
    var passwordService by remember { mutableStateOf<TrackService?>(null) }

    Hint(stringResource(R.string.set_tracking_hint))
    SettingsCard {
        TrackService.entries.forEach { service ->
            val tracker = remember(version, service) { vm.trackers.tracker(service) }
            val loggedIn = remember(version, service) { tracker.loggedIn() }
            val user = remember(version, service) { tracker.userName() }
            PreferenceItem(
                service.displayName,
                when {
                    loggedIn && !user.isNullOrBlank() -> stringResource(R.string.set_track_signed_in, user)
                    loggedIn -> stringResource(R.string.set_track_signed_in_anon)
                    else -> stringResource(R.string.set_track_signed_out)
                },
                icon = if (loggedIn) Icons.AutoMirrored.Outlined.Logout else Icons.AutoMirrored.Outlined.Login,
                onClick = {
                    when {
                        loggedIn -> signOut = service
                        tracker.passwordLogin -> passwordService = service
                        !tracker.configured() -> noKey = service
                        else -> vm.startTrackerAuth(service) { Share.openUrl(context, it) }
                    }
                },
            )
        }
    }
    val activeAction by vm.activeAction.collectAsStateWithLifecycle()
    val completedAction by vm.completedAction.collectAsStateWithLifecycle()
    SettingsCard {
        SwitchPref(vm, s.trackAutoUpdate, R.string.set_track_auto, R.string.set_track_auto_sum)
        SwitchPref(vm, s.trackAlignProgress, R.string.set_track_align, R.string.set_track_align_sum)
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

    PreferenceHeader(stringResource(R.string.set_track_keys))
    Hint(stringResource(R.string.set_track_keys_hint))
    TrackService.entries.filterNot { vm.trackers.tracker(it).passwordLogin }.forEach { service ->
        val tracker = remember(version, service) { vm.trackers.tracker(service) }
        val own = remember(version, service) { vm.trackers.store.clientIdOverride(service) }
        PreferenceItem(
            stringResource(R.string.set_track_client_id, service.displayName),
            own.ifBlank { stringResource(if (tracker.configured()) R.string.set_track_key_builtin else R.string.set_not_set) },
            icon = Icons.Outlined.Key,
            onClick = { editKey = service to false },
        )
        if (tracker.needsSecret) {
            val ownSecret = remember(version, service) { vm.trackers.store.clientSecretOverride(service) }
            PreferenceItem(
                stringResource(R.string.set_track_client_secret, service.displayName),
                if (ownSecret.isNotBlank()) "•".repeat(12) else stringResource(if (tracker.configured()) R.string.set_track_key_builtin else R.string.set_not_set),
                icon = Icons.Outlined.Password,
                onClick = { editKey = service to true },
            )
        }
        Hint(stringResource(R.string.set_track_redirect, tracker.redirectUri))
    }

    passwordService?.let { service ->
        var username by remember(service) { mutableStateOf("") }
        var password by remember(service) { mutableStateOf("") }
        fun dismiss() { username = ""; password = ""; passwordService = null }
        YomuDialog(
            onDismissRequest = { dismiss() },
            title = { Text(service.displayName) },
            text = { Column {
                Text(stringResource(R.string.set_track_password_notice))
                GlassTextField(username, { username = it }, label = { Text(stringResource(R.string.set_track_email)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                GlassTextField(password, { password = it }, label = { Text(stringResource(R.string.set_track_password)) }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
            } },
            confirmButton = { GlassButton(accent = true, enabled = username.isNotBlank() && password.isNotEmpty(), onClick = { vm.trackerPasswordLogin(service, username, password); dismiss() }) { Text(stringResource(R.string.set_track_sign_in)) } },
            dismissButton = {
                val hide = LocalSheetDismiss.current ?: { dismiss() }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.cancel)) }
            },
        )
    }
    signOut?.let { service ->
        ConfirmDialog(
            stringResource(R.string.set_track_sign_out),
            stringResource(R.string.set_track_sign_out_confirm, service.displayName),
            stringResource(R.string.set_track_sign_out),
            onConfirm = { vm.trackerLogout(service) },
            onDismiss = { signOut = null },
            destructive = true,
        )
    }
    noKey?.let { service ->
        YomuDialog(
            onDismissRequest = { noKey = null },
            title = { Text(service.displayName) },
            text = { Text(stringResource(R.string.set_track_no_key, service.displayName, vm.trackers.tracker(service).redirectUri)) },
            confirmButton = { GlassButton(accent = true, onClick = { noKey = null; editKey = service to false }) { Text(stringResource(R.string.set_track_enter_key)) } },
            dismissButton = {
                val hide = LocalSheetDismiss.current ?: { noKey = null }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.cancel)) }
            },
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
                onConfirm = { v -> vm.setTrackerClient(service, v, null) },
                onDismiss = { editKey = null },
            )
        }
    }
}

// endregion

// region Long-press menus

@Composable
internal fun QuickActionsSection(vm: SettingsViewModel, onOpenSelection: () -> Unit, topInset: Dp = 0.dp) {
    val s = vm.settings
    val stored by s.pageActions.state()
    val actions = remember(stored) { QuickActions.normalize(stored) }
    fun move(i: Int, d: Int) = vm.update(s.pageActions) { list ->
        val l = QuickActions.normalize(list).toMutableList()
        val j = i + d
        if (j in l.indices) l.add(j, l.removeAt(i))
        l
    }
    val storedBar by s.readerBarActions.state()
    val bar = remember(storedBar) { ReaderBarActions.normalize(storedBar) }
    fun moveBar(i: Int, d: Int) = vm.update(s.readerBarActions) { list ->
        val l = ReaderBarActions.normalize(list).toMutableList()
        val j = i + d
        if (j in l.indices) l.add(j, l.removeAt(i))
        l
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = topInset, bottom = navBarBottomPadding(Dimens.xl))) {
        item(key = "radial-drag") {
            SwitchPref(vm, s.radialDrag, R.string.set_radial_drag, R.string.set_radial_drag_sum)
        }
        item(key = "radial-labels") {
            ChoicePref(
                vm, s.radialLabelStyle, R.string.set_radial_labels,
                listOf(
                    RadialLabelStyle.SHORT to stringResource(R.string.set_radial_labels_short),
                    RadialLabelStyle.ICONS_ONLY to stringResource(R.string.set_radial_labels_icons),
                    RadialLabelStyle.FULL to stringResource(R.string.set_radial_labels_full),
                ),
            )
        }
        item(key = "page-style") {
            ChoicePref(
                vm, s.pageMenuStyle, R.string.set_page_menu_style,
                listOf(
                    QuickMenuStyle.RADIAL to stringResource(R.string.set_style_radial),
                    QuickMenuStyle.LIST to stringResource(R.string.set_style_list),
                    QuickMenuStyle.OFF to stringResource(R.string.set_style_off),
                ),
            )
        }
        item(key = "text-style") {
            ChoicePref(
                vm, s.selectionMenuStyle, R.string.set_selection_menu_style,
                listOf(
                    QuickMenuStyle.BAR to stringResource(R.string.set_style_bar),
                    QuickMenuStyle.RADIAL to stringResource(R.string.set_style_radial),
                    QuickMenuStyle.LIST to stringResource(R.string.set_style_list),
                ),
            )
        }
        item(key = "text-actions") {
            PreferenceItem(stringResource(R.string.set_selection_actions), stringResource(R.string.set_text_actions_sum), onClick = onOpenSelection, icon = settingIcon(R.string.set_selection_actions))
        }
        item(key = "page-h") { PreferenceHeader(stringResource(R.string.set_page_actions)) }
        item(key = "page-hint") { Hint(stringResource(R.string.set_page_actions_hint)) }
        itemsIndexed(actions, key = { _, a -> a.action.name }) { i, a ->
            OrderedSetting(
                title = stringResource(a.action.label()),
                icon = a.action.icon(),
                index = i,
                lastIndex = actions.lastIndex,
                checked = a.enabled,
                onMove = { move(i, it) },
            ) { on ->
                vm.update(s.pageActions) { l ->
                    QuickActions.normalize(l).map { if (it.action == a.action) it.copy(enabled = on) else it }
                }
            }
        }
        item(key = "page-reset") {
            PreferenceItem(stringResource(R.string.set_page_actions_reset), onClick = { vm.set(s.pageActions, QuickActions.defaultPageActions) }, icon = Icons.Outlined.RestartAlt)
        }
        item(key = "bar-h") { PreferenceHeader(stringResource(R.string.set_reader_bar)) }
        item(key = "bar-hint") { Hint(stringResource(R.string.set_reader_bar_hint)) }
        itemsIndexed(bar, key = { _, a -> "bar-${a.action.name}" }) { i, a ->
            OrderedSetting(
                title = stringResource(a.action.barLabel()),
                icon = a.action.barIcon(),
                index = i,
                lastIndex = bar.lastIndex,
                checked = a.enabled,
                onMove = { moveBar(i, it) },
            ) { on ->
                vm.update(s.readerBarActions) { l ->
                    ReaderBarActions.normalize(l).map { if (it.action == a.action) it.copy(enabled = on) else it }
                }
            }
        }
        item(key = "bar-reset") {
            PreferenceItem(stringResource(R.string.set_reader_bar_reset), onClick = { vm.set(s.readerBarActions, ReaderBarActions.defaults) }, icon = Icons.Outlined.RestartAlt)
        }
    }
}

private fun ReaderBarAction.barLabel(): Int = when (this) {
    ReaderBarAction.CHAPTERS -> R.string.set_bar_chapters
    ReaderBarAction.SEARCH -> R.string.set_bar_search
    ReaderBarAction.DISPLAY -> R.string.set_bar_display
    ReaderBarAction.BOOKMARK -> R.string.set_bar_bookmark
    ReaderBarAction.AUTOSCROLL -> R.string.set_bar_autoscroll
}

private fun ReaderBarAction.barIcon(): androidx.compose.ui.graphics.vector.ImageVector = when (this) {
    ReaderBarAction.CHAPTERS -> Icons.AutoMirrored.Filled.FormatListBulleted
    ReaderBarAction.SEARCH -> ActionIcons.Search
    ReaderBarAction.DISPLAY -> Icons.Default.Settings
    ReaderBarAction.BOOKMARK -> ActionIcons.Bookmark
    ReaderBarAction.AUTOSCROLL -> Icons.Default.SlowMotionVideo
}

// endregion

// region Mihon / Tachiyomi import

@Composable
internal fun MihonImportItem(vm: SettingsViewModel) {
    val open =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importMihon) }
    PreferenceItem(stringResource(R.string.set_mihon_import), stringResource(R.string.set_mihon_import_sum), onClick = { open.launch(arrayOf("*/*")) }, icon = settingIcon(R.string.set_mihon_import))
    val result by vm.mihonResult.collectAsStateWithLifecycle()
    result?.let { r ->
        YomuDialog(
            onDismissRequest = { vm.mihonResult.value = null },
            title = { Text(stringResource(R.string.set_mihon_done_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(stringResource(R.string.set_mihon_done_text, r.titles, r.newTitles, r.chapters, r.tabs, r.tracks))
                    if (r.missingSources.isNotEmpty()) {
                        Text(stringResource(R.string.set_mihon_missing, r.missingSources.size), style = MaterialTheme.typography.titleSmall)
                        Text(r.missingSources.take(30).joinToString("\n") { "• ${it.name} (${it.titles})" }, style = MaterialTheme.typography.bodySmall)
                        if (r.missingSources.size > 30) Text("…", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(stringResource(R.string.set_mihon_next), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (r.repos.isNotEmpty()) {
                        TextButton(onClick = { vm.addStores(r.repos) }) { Text(stringResource(R.string.set_mihon_add_stores, r.repos.size)) }
                    }
                }
            },
            confirmButton = { GlassButton(accent = true, onClick = { vm.mihonResult.value = null; vm.checkLibraryUpdates() }) { Text(stringResource(R.string.set_mihon_check_updates)) } },
            dismissButton = {
                val hide = LocalSheetDismiss.current ?: { vm.mihonResult.value = null }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.close)) }
            },
        )
    }
}

/**
 * The reverse of the Mihon import: Yomu's online library as a `.tachibk` file. Only titles with a source and an
 * address are written; local books and audiobooks are counted as skipped and stay in Yomu's own backup.
 */
@Composable
internal fun MihonExportItem() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exporter: MihonExporter = koinInject()
    var result by remember { mutableStateOf<MihonExportResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { exporter.export(it) } ?: error("Cannot write the file")
                }
            }.onSuccess { result = it }
                .onFailure { error = errorMessage(context, it) }
        }
    }
    PreferenceItem(
        stringResource(R.string.set_mihon_export),
        stringResource(R.string.set_mihon_export_sum),
        onClick = { create.launch(mihonExportName()) },
        icon = settingIcon(R.string.set_mihon_export),
    )
    result?.let { report ->
        YomuDialog(
            onDismissRequest = { result = null },
            title = { Text(stringResource(R.string.set_mihon_export_done_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(stringResource(R.string.set_mihon_export_done_text, report.titles, report.chapters, report.categories))
                    if (report.skipped > 0) {
                        Text(
                            stringResource(R.string.set_mihon_export_skipped, report.skipped),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!report.hasAnything) {
                        Text(stringResource(R.string.set_mihon_export_empty), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                val hide = LocalSheetDismiss.current ?: { result = null }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.close)) }
            },
        )
    }
    error?.let { message ->
        YomuDialog(
            onDismissRequest = { error = null },
            title = { Text(stringResource(R.string.set_mihon_export)) },
            text = { Text(message) },
            confirmButton = {
                val hide = LocalSheetDismiss.current ?: { error = null }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.close)) }
            },
        )
    }
}

private fun mihonExportName(): String =
    "yomu_" + java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm", java.util.Locale.US).format(java.util.Date()) + ".tachibk"

@Composable
internal fun KotatsuImportItem(vm: SettingsViewModel) {
    val open =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importKotatsu) }
    PreferenceItem(
        stringResource(R.string.set_kotatsu_import),
        stringResource(R.string.set_kotatsu_import_sum),
        onClick = { open.launch(arrayOf("*/*")) },
        icon = settingIcon(R.string.set_kotatsu_import),
    )
    val result by vm.kotatsuResult.collectAsStateWithLifecycle()
    result?.let { r ->
        YomuDialog(
            onDismissRequest = { vm.kotatsuResult.value = null },
            title = { Text(stringResource(R.string.set_kotatsu_done_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(
                        stringResource(
                            R.string.set_kotatsu_done_text,
                            r.importedFavorites,
                            r.importedHistory,
                            r.importedBookmarks,
                            r.importedCategories,
                            r.importedTracks,
                        ),
                    )
                    if (r.skipped.isNotEmpty()) {
                        Text(stringResource(R.string.set_kotatsu_skipped, r.skipped.size), style = MaterialTheme.typography.titleSmall)
                        Text(r.skipped.take(30).joinToString("\n") { "• $it" }, style = MaterialTheme.typography.bodySmall)
                        if (r.skipped.size > 30) Text("…", style = MaterialTheme.typography.bodySmall)
                    }
                    if (r.skippedTrackers.isNotEmpty()) {
                        Text(
                            stringResource(R.string.set_kotatsu_skipped_trackers, r.skippedTrackers.size),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            r.skippedTrackers.take(20).joinToString("\n") { "• $it" },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                val hide = LocalSheetDismiss.current ?: { vm.kotatsuResult.value = null }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.close)) }
            },
        )
    }
}

@Composable
internal fun KotatsuExportItem(vm: SettingsViewModel) {
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(vm::exportKotatsu)
    }
    PreferenceItem(
        stringResource(R.string.set_kotatsu_export),
        stringResource(R.string.set_kotatsu_export_sum),
        onClick = { create.launch(kotatsuExportName()) },
        icon = settingIcon(R.string.set_kotatsu_export),
    )
    val result by vm.kotatsuExportResult.collectAsStateWithLifecycle()
    result?.let { report ->
        YomuDialog(
            onDismissRequest = { vm.kotatsuExportResult.value = null },
            title = { Text(stringResource(R.string.set_kotatsu_export_done_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
                    Text(
                        stringResource(
                            R.string.set_kotatsu_export_done_text,
                            report.favorites,
                            report.history,
                            report.bookmarks,
                            report.categories,
                        ),
                    )
                    if (report.skippedLocal > 0) {
                        Text(
                            stringResource(R.string.set_kotatsu_export_skipped, report.skippedLocal),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!report.hasAnything) {
                        Text(stringResource(R.string.set_kotatsu_export_empty), color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                val hide = LocalSheetDismiss.current ?: { vm.kotatsuExportResult.value = null }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.close)) }
            },
        )
    }
}

private fun kotatsuExportName(): String =
    "yomu_" + java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm", java.util.Locale.US).format(java.util.Date()) + ".bk.zip"

// endregion
