package app.yomu.feature.settings

import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import app.yomu.core.ui.components.actionChevronPress
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Source
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.YomuCircularProgress
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.TimeFormat
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.LauncherIconImage
import app.yomu.core.ui.components.LocalLauncherIcons
import app.yomu.core.ui.components.LocalSheetDismiss
import app.yomu.core.ui.components.PreferenceHeader
import app.yomu.core.ui.components.YomuCard
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.errorMessage
import app.yomu.core.ui.components.glassAccent
import app.yomu.core.ui.components.glassAccentContentColor
import app.yomu.core.ui.components.glassCardPress
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.yomuAccentContainerColor
import app.yomu.core.ui.theme.yomuAccentContentColor
import kotlin.math.roundToInt
import app.yomu.core.ui.R as CoreR

/** Where the project lives: the author, the repository with its releases and issues. */
object ProjectLinks {
    const val AUTHOR = "Shinoame"
    const val AUTHOR_URL = "https://github.com/adxptived"
    const val REPO_URL = "https://github.com/adxptived/yomu"
    const val RELEASES_URL = "$REPO_URL/releases"
    const val ISSUES_URL = "$REPO_URL/issues/new/choose"
    const val LATEST_RELEASE_API = "https://api.github.com/repos/adxptived/yomu/releases/latest"
}

internal fun appVersion(context: Context): Pair<String, Long> = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else
        @Suppress("DEPRECATION")
        info.versionCode.toLong()
    (info.versionName ?: "—") to code
}.getOrDefault("—" to 0L)

@Composable
internal fun ColumnScope.AboutSection(vm: SettingsViewModel) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val (version, code) = remember { appVersion(context) }
    val skipped by vm.settings.skipUpdateVersion.state()
    var showLibraries by remember { mutableStateOf(false) }
    var reportKind by remember { mutableStateOf<app.yomu.core.ui.components.IssueReportKind?>(null) }
    val open: (String) -> Unit = { url -> runCatching { uri.openUri(url) } }

    AboutHeader(version, code)

    PreferenceHeader(stringResource(R.string.set_about_project))
    val timeFormat by vm.settings.timeFormat.state()
    SettingsCard {
        UpdateItem(vm.updates, version, timeFormat)
        SwitchPref(vm, vm.settings.updateAutoCheck, R.string.set_update_auto, R.string.set_update_auto_sum)
        SwitchPref(vm, vm.settings.autoDownloadAppUpdatesWifi, R.string.set_update_auto_wifi, R.string.set_update_auto_wifi_sum)
        if (skipped.isNotBlank()) {
            PreferenceItem(
                stringResource(R.string.set_update_skip_clear),
                stringResource(R.string.set_update_skipped, skipped),
                icon = Icons.Outlined.RestartAlt,
                onClick = vm.updates::clearSkippedVersion,
            )
        }
    }
    SettingsCard {
        PreferenceItem(stringResource(R.string.set_about_author), "${ProjectLinks.AUTHOR} · github.com/adxptived", icon = Icons.Outlined.Person, onClick = { open(ProjectLinks.AUTHOR_URL) })
        PreferenceItem(stringResource(R.string.set_about_source), "github.com/adxptived/yomu", icon = Icons.Outlined.Source, onClick = { open(ProjectLinks.REPO_URL) })
        PreferenceItem(stringResource(R.string.set_about_releases), stringResource(R.string.set_about_releases_sum), icon = Icons.Outlined.NewReleases, onClick = { open(ProjectLinks.RELEASES_URL) })
        PreferenceItem(stringResource(R.string.set_about_issues), stringResource(R.string.set_about_issues_sum), icon = Icons.Outlined.BugReport, onClick = { reportKind = app.yomu.core.ui.components.IssueReportKind.BUG })
        PreferenceItem(stringResource(CoreR.string.report_feature_title), stringResource(CoreR.string.report_feature_sum), icon = Icons.Outlined.NewReleases, onClick = { reportKind = app.yomu.core.ui.components.IssueReportKind.FEATURE })
    }
    reportKind?.let { kind ->
        app.yomu.core.ui.components.IssueReportDialog(kind = kind, onDismiss = { reportKind = null })
    }

    PreferenceHeader(stringResource(R.string.set_about_legal))
    SettingsCard {
        PreferenceItem(stringResource(R.string.set_license), "Apache License 2.0", icon = settingIcon(R.string.set_license))
        PreferenceItem(stringResource(R.string.set_privacy), stringResource(R.string.set_privacy_text), icon = settingIcon(R.string.set_privacy))
        PreferenceItem(stringResource(R.string.set_libraries), stringResource(R.string.set_libraries_sum), onClick = { showLibraries = true }, icon = settingIcon(R.string.set_libraries))
    }
    Text(stringResource(R.string.set_disclaimer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(Dimens.l))
    if (showLibraries) {
        YomuDialog(
            onDismissRequest = { showLibraries = false },
            title = { Text(stringResource(R.string.set_libraries)) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    LIBRARIES.forEach { (name, license) ->
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                        Text(license, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                val hide = LocalSheetDismiss.current ?: { showLibraries = false }
                YomuSecondaryButton(onClick = hide) { Text(stringResource(CoreR.string.close)) }
            },
        )
    }
}

/** "Check for updates": every step from the check to the installer, in one row. */
@Composable
private fun UpdateItem(updates: AppUpdates, version: String, timeFormat: String) {
    val context = LocalContext.current
    val state by updates.state.collectAsStateWithLifecycle()
    val u = state
    PreferenceItem(
        stringResource(R.string.set_check_updates),
        when (u) {
            UpdateState.Idle -> stringResource(R.string.set_update_idle)
            UpdateState.Checking -> stringResource(R.string.set_update_checking)
            is UpdateState.UpToDate -> stringResource(R.string.set_update_latest, u.version)
            is UpdateState.Available -> stringResource(R.string.set_update_available, u.release.version)
            is UpdateState.Downloading -> u.progress?.let { stringResource(R.string.set_update_downloading_percent, u.release.version, (it * 100).roundToInt()) }
                ?: stringResource(R.string.set_update_downloading, u.release.version)
            is UpdateState.ReadyToInstall -> stringResource(R.string.set_update_ready, u.release.version)
            UpdateState.NoReleases -> stringResource(R.string.set_update_none)
            is UpdateState.Failed -> {
                val base = when {
                    u.error is UpdateChecksumException -> stringResource(R.string.set_update_bad_checksum)
                    u.release != null && u.lastKnownAt == 0L -> stringResource(R.string.set_update_download_failed, errorMessage(u.error))
                    u.error is UpdateReleaseFormatException -> stringResource(R.string.set_update_bad_release, errorMessage(u.error))
                    u.error is UpdateCheckAccessException -> stringResource(
                        if (u.error.rateLimited) R.string.set_update_rate_limited else R.string.set_update_access_denied,
                    )
                    else -> stringResource(R.string.set_update_failed, errorMessage(u.error))
                }
                if (u.release != null && u.lastKnownAt > 0) {
                    base + " · " + stringResource(
                        R.string.set_update_known_available, u.release.version,
                    ) + " · " + stringResource(
                        R.string.set_update_last_known, TimeFormat.formatDateTime(context, timeFormat, u.lastKnownAt),
                    )
                } else {
                    base
                }
            }
        },
        icon = Icons.Outlined.SystemUpdate,
        onClick = {
            when (u) {
                UpdateState.Checking, is UpdateState.Downloading -> Unit
                is UpdateState.Available, is UpdateState.ReadyToInstall, is UpdateState.Failed -> updates.openDetails()
                else -> updates.check()
            }
        },
        trailing = when (u) {
            UpdateState.Checking -> ({ ExpressiveLoadingIndicator(Modifier.size(20.dp)) })
            is UpdateState.Downloading -> ({
                // The ring shows the progress; a tap on it cancels the download.
                GlassIconButton(onClick = updates::cancelDownload) {
                    Box(contentAlignment = Alignment.Center) {
                        val p = u.progress
                        if (p != null) YomuCircularProgress(progress = p, modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                        else ExpressiveLoadingIndicator(Modifier.size(28.dp))
                        Icon(ActionIcons.Close, stringResource(R.string.set_update_cancel), Modifier.size(14.dp))
                    }
                }
            })
            is UpdateState.ReadyToInstall -> ({
                YomuSecondaryButton(onClick = { updates.install(u.file) }) { Text(stringResource(R.string.set_update_install)) }
            })
            else -> null
        },
    )
}

/**
 * The release found by a check: its notes and "Download and install". Shown by [SettingsScreen] over any section, so the
 * card on the settings root can open it too, and by the app shell when the top-bar update badge is tapped.
 */
@Composable
fun UpdateDialog(release: ReleaseInfo, updates: AppUpdates) {
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val updateState by updates.state.collectAsStateWithLifecycle()
    val notes = remember(release.notes) { ReleaseNotes.blocks(release.notes) }
    val mustAllow = remember {
        Build.VERSION.SDK_INT >= 26 && runCatching { !context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    }
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerPadding = with(density) { headerHeightPx.toDp() }.coerceAtLeast(48.dp)

    YomuSheet(onDismiss = updates::dismissDialog) {
        Column(
            Modifier.fillMaxWidth().imePadding(),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            val h = size.height
                            if (h > 0f) {
                                val fadePx = 22.dp.toPx()
                                if (scrollState.canScrollBackward && headerHeightPx > 0) {
                                    val headerH = headerHeightPx.toFloat().coerceAtMost(h)
                                    val fadeEnd = (headerH + fadePx).coerceAtMost(h)
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0f to Color.Transparent,
                                                ((headerH * 0.72f) / fadeEnd).coerceIn(0f, 0.95f) to Color.Transparent,
                                                1f to Color.Black,
                                            ),
                                            startY = 0f,
                                            endY = fadeEnd,
                                        ),
                                        size = size.copy(height = fadeEnd),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                                if (scrollState.canScrollForward) {
                                    val startY = (h - fadePx).coerceAtLeast(0f)
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(Color.Black, Color.Transparent),
                                            startY = startY,
                                            endY = h,
                                        ),
                                        topLeft = androidx.compose.ui.geometry.Offset(0f, startY),
                                        size = size.copy(height = h - startY),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                            }
                        }
                        .verticalScroll(scrollState)
                        .padding(start = 20.dp, end = 20.dp, top = headerPadding + Dimens.s, bottom = Dimens.l),
                    verticalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    if (notes.isEmpty() && !release.metadataUnavailable) {
                        Text(stringResource(R.string.set_update_no_notes), style = MaterialTheme.typography.bodyMedium)
                    }
                    notes.forEach { block ->
                        when (block.kind) {
                            NoteBlock.Kind.HEADING -> Row(
                                modifier = Modifier.padding(top = Dimens.s),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
                            ) {
                                releaseHeadingIcon(block.text)?.let { icon ->
                                    Icon(
                                        icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(
                                    block.text,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            NoteBlock.Kind.BULLET -> Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                val sep = block.text.indexOf(" — ")
                                if (sep > 0) {
                                    Text(
                                        buildAnnotatedString {
                                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                                                append(block.text.substring(0, sep))
                                            }
                                            append(block.text.substring(sep))
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Text(
                                        block.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            NoteBlock.Kind.TEXT -> Text(block.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            NoteBlock.Kind.NOTE -> Box(
                                Modifier
                                    .fillMaxWidth()
                                    .glassFinish(GlassFinishRole.Search, MaterialTheme.shapes.medium),
                            ) {
                                Row(Modifier.fillMaxWidth().padding(Dimens.m), horizontalArrangement = Arrangement.spacedBy(Dimens.s)) {
                                    Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                    Text(block.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    val hints = buildList {
                        if (release.metadataUnavailable) add(stringResource(R.string.set_update_metadata_unavailable))
                        else if (release.apkUrl == null) add(stringResource(R.string.set_update_no_apk))
                        else {
                            if (release.apkSize > 0) add(stringResource(R.string.set_update_size, Formatter.formatShortFileSize(context, release.apkSize)))
                            if (updates.isDebugBuild) add(stringResource(R.string.set_update_debug_note))
                            if (mustAllow) add(stringResource(R.string.set_update_allow_note))
                        }
                    }
                    hints.forEach { hint ->
                        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Dimens.xs))
                    }
                    if (mustAllow && Build.VERSION.SDK_INT >= 26) {
                        YomuTextButton(
                            onClick = {
                                val intent = Intent(
                                    android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    android.net.Uri.parse("package:${context.packageName}"),
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier.padding(top = Dimens.xs),
                        ) {
                            Text(stringResource(R.string.set_update_open_install_settings))
                        }
                    }
                }
                // Transparent header overlaid on the already-blurred YomuSheet without adding an opaque Haze strip
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .onSizeChanged { if (it.height > 0) headerHeightPx = it.height }
                        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = Dimens.s, bottom = Dimens.m),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            stringResource(R.string.set_update_dialog_title, release.version),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (release.apkSize > 0) {
                            Box(
                                Modifier.glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    Formatter.formatShortFileSize(context, release.apkSize),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = Dimens.s, vertical = Dimens.xxs),
                                )
                            }
                        }
                        if (release.apkUrl != null) {
                            GlassIconButton(
                                onClick = { updates.dismissDialog(); runCatching { uri.openUri(release.pageUrl) } },
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = stringResource(R.string.set_update_page),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else if (updateState is UpdateState.Checking) {
                            ExpressiveLoadingIndicator(Modifier.size(20.dp))
                        } else {
                            GlassIconButton(
                                onClick = updates::refreshMetadata,
                            ) {
                                Icon(
                                    Icons.Outlined.RestartAlt,
                                    contentDescription = stringResource(CoreR.string.retry),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(Dimens.xs))
            val hide = LocalSheetDismiss.current ?: updates::dismissDialog
            val skipFull = stringResource(R.string.set_update_skip)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .glassFinish(GlassFinishRole.Tool, CircleShape),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(role = Role.Button, onClick = hide)
                            .padding(horizontal = Dimens.xs),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(R.string.set_later),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Box(
                        Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics { contentDescription = skipFull }
                            .clickable(role = Role.Button, onClick = { updates.skipVersion(release) })
                            .padding(horizontal = Dimens.xs),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(R.string.set_update_skip_short),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (release.apkUrl != null) {
                    GlassButton(
                        accent = true,
                        onClick = { updates.download(release) },
                        modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
                    ) {
                        Text(
                            stringResource(R.string.set_update_download),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    GlassButton(
                        accent = true,
                        onClick = { updates.dismissDialog(); runCatching { uri.openUri(release.pageUrl) } },
                        modifier = Modifier.weight(1.2f).heightIn(min = 48.dp),
                    ) {
                        Text(
                            stringResource(R.string.set_update_open_page),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun releaseHeadingIcon(heading: String): ImageVector? {
    val key = heading.trim().lowercase()
    return when {
        key.startsWith("added") || key.startsWith("new") || key.startsWith("добавлено") || key.startsWith("новое") -> Icons.Outlined.AutoAwesome
        key.startsWith("improved") || key.startsWith("changed") || key.startsWith("updated") || key.startsWith("улучшено") || key.startsWith("изменено") -> Icons.Outlined.Tune
        key.startsWith("fixed") || key.startsWith("bug") || key.startsWith("исправлено") -> Icons.Outlined.BugReport
        key.startsWith("removed") || key.startsWith("deprecated") || key.startsWith("удалено") -> Icons.Outlined.DeleteOutline
        key.startsWith("security") || key.startsWith("безопасность") -> Icons.Outlined.Shield
        key.startsWith("performance") || key.startsWith("speed") || key.startsWith("производительность") -> Icons.Outlined.Speed
        else -> null
    }
}

/** On top of the settings root while a newer version is out; [ready] says the APK is already downloaded. */
@Composable
internal fun UpdateCard(version: String, ready: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    YomuCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs + Dimens.xxs),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(colors.primary.copy(alpha = 0.14f), Color.Transparent))),
        ) {
            Row(
                Modifier.padding(horizontal = Dimens.l, vertical = Dimens.m),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                Box(
                    Modifier.size(40.dp).glassAccent(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.SystemUpdate, null, Modifier.size(20.dp), tint = glassAccentContentColor())
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(if (ready) R.string.set_update_card_ready_title else R.string.set_update_card_title, version),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    Text(
                        stringResource(if (ready) R.string.set_update_card_ready_text else R.string.set_update_card_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Icon(ActionIcons.ChevronRight, null, tint = colors.onSurfaceVariant)
            }
        }
    }
}

/**
 * The compact banner under the catalog search: "Yomu X.Y.Z is available", Update, and a cross that hides it for this
 * version only (the dot on Settings and "Check for updates" stay). A release that is only a tag still offers its page.
 */
@Composable
fun CatalogUpdateBanner(updates: AppUpdates, modifier: Modifier = Modifier) {
    val version by updates.available.collectAsStateWithLifecycle(null)
    val dismissed by updates.dismissedVersion.collectAsStateWithLifecycle(null)
    val state by updates.state.collectAsStateWithLifecycle()
    val dialog by updates.dialog.collectAsStateWithLifecycle()
    // The banner opens the same details as the settings: notes, the suitable action and "Skip this version".
    dialog?.let { release -> UpdateDialog(release, updates) }
    val shown = version?.takeIf { it != dismissed } ?: return
    val colors = MaterialTheme.colorScheme
    YomuCard(
        modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.xs),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(colors.primary.copy(alpha = 0.14f), Color.Transparent))),
        ) {
            Row(
                Modifier.padding(start = Dimens.m, end = Dimens.xs, top = Dimens.xs, bottom = Dimens.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Box(
                    Modifier.size(34.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.SystemUpdate, null, Modifier.size(18.dp), tint = colors.primary)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.set_update_card_title, shown),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                    Text(
                        stringResource(if (state is UpdateState.ReadyToInstall) R.string.set_update_card_ready_text else R.string.set_update_card_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                when (state) {
                    UpdateState.Checking -> ExpressiveLoadingIndicator(Modifier.size(20.dp))
                    else -> GlassButton(accent = true, onClick = updates::openDetails) {
                        Text(stringResource(R.string.set_update_banner_action))
                    }
                }
                GlassIconButton(onClick = { updates.dismissBanner(shown) }) {
                    Icon(
                        ActionIcons.Close, stringResource(R.string.set_update_banner_dismiss), Modifier.size(18.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * The app icon, name, version and author in a card: at the top of "About" and, with [onClick], as its entry on the
 * settings root.
 */
@Composable
internal fun AboutHeader(version: String, code: Long, onClick: (() -> Unit)? = null) {
    val context = LocalContext.current
    val launcher = LocalLauncherIcons.current
    val picked = launcher?.let { l ->
        val id by l.current.collectAsStateWithLifecycle()
        l.icons.firstOrNull { it.id == id }
    }
    val icon: ImageBitmap? = remember {
        if (launcher != null) null
        else runCatching { context.packageManager.getApplicationIcon(context.packageName).toBitmap(192, 192).asImageBitmap() }.getOrNull()
    }
    val modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.l, vertical = Dimens.s)
    val interaction = remember { MutableInteractionSource() }
    val content: @Composable () -> Unit = {
        Row(Modifier.padding(Dimens.l), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.l)) {
            if (picked != null) {
                LauncherIconImage(picked, Modifier.size(64.dp), RoundedCornerShape(18.dp))
            } else if (icon != null) {
                Image(icon, null, Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)))
            } else {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(yomuAccentContainerColor()), contentAlignment = Alignment.Center) {
                    Text("読", style = MaterialTheme.typography.headlineMedium, color = yomuAccentContentColor())
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xxs)) {
                Text("Yomu", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.set_about_version_line, version, code), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                if (onClick == null) Text(stringResource(R.string.set_about_tagline), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.set_about_by, ProjectLinks.AUTHOR), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onClick != null) Icon(ActionIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.actionChevronPress(interaction))
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            interactionSource = interaction,
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            modifier = modifier.glassCardPress(interaction),
        ) {
            val colors = MaterialTheme.colorScheme
            Box(Modifier.background(Brush.linearGradient(listOf(colors.primary.copy(alpha = 0.13f), colors.onSurface.copy(alpha = 0.04f))))) {
                content()
            }
        }
    } else {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) { content() }
    }
}
