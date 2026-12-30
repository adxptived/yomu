package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.common.AppError
import app.yomu.core.common.ErrorLog
import app.yomu.core.common.ErrorRedaction
import app.yomu.core.common.UiState
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun rememberStateEntrance(): Float {
    val reduce = LocalReduceMotion.current
    val progress = remember(reduce) { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(reduce) {
        if (reduce) progress.snapTo(1f)
        else progress.animateTo(1f, tween(YomuMotion.CONTENT_ENTER_MS, easing = YomuMotion.IconEase))
    }
    return progress.value
}

@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    icon: ImageVector = Icons.Outlined.Inbox,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    /** A second, quieter way out (empty library: find a book in the catalog next to importing one). */
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val enter = rememberStateEntrance()
    Column(
        modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = enter
                translationY = (1f - enter) * 8.dp.toPx()
            }
            .padding(Dimens.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(76.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(34.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(Dimens.l))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (message != null) {
            Spacer(Modifier.height(Dimens.s))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(Dimens.l))
            GlassButton(onClick = onAction) { Text(actionLabel) }
        }
        if (secondaryActionLabel != null && onSecondaryAction != null) {
            if (actionLabel == null) Spacer(Modifier.height(Dimens.l))
            YomuTextButton(onClick = onSecondaryAction) { Text(secondaryActionLabel) }
        }
    }
}

@Composable
fun errorMessage(error: Throwable): String = errorMessage(androidx.compose.ui.platform.LocalContext.current, error)

/** Global contextual error recovery handlers wired at the app navigation root. */
data class ErrorActionHandlers(
    val onOpenWebView: ((String) -> Unit)? = null,
    val onOpenNetworkSettings: (() -> Unit)? = null,
    val onOpenExtensions: (() -> Unit)? = null,
)

val LocalErrorActions = compositionLocalOf { ErrorActionHandlers() }

/** Human readable message for [error]; usable outside of composition. Raw technical messages are shortened. */
fun errorMessage(context: android.content.Context, error: Throwable): String = when (val e = AppError.from(error)) {
    is AppError.NoNetwork -> context.getString(R.string.error_no_network)
    is AppError.DnsFailure -> {
        val host = e.host ?: e.diagnostic?.effectiveHost
        if (!host.isNullOrBlank()) context.getString(R.string.error_dns, host)
        else context.getString(R.string.error_dns_generic)
    }
    is AppError.ConnectionBlocked -> {
        val host = e.host ?: e.diagnostic?.effectiveHost
        if (!host.isNullOrBlank()) context.getString(R.string.error_connection_blocked, host)
        else context.getString(R.string.error_connection_blocked_generic)
    }
    is AppError.SslError -> {
        val host = e.host ?: e.diagnostic?.effectiveHost
        if (!host.isNullOrBlank()) context.getString(R.string.error_ssl, host)
        else context.getString(R.string.error_ssl_generic)
    }
    is AppError.Timeout -> context.getString(R.string.error_timeout)
    is AppError.Http -> when (e.code) {
        401 -> context.getString(R.string.error_http_401, e.code)
        403 -> context.getString(R.string.error_http_403, e.code)
        404, 410 -> context.getString(R.string.error_http_404, e.code)
        429 -> e.retryAfterSec?.takeIf { it > 0 }?.let { context.getString(R.string.error_http_429_wait, it) }
            ?: context.getString(R.string.error_http_429)
        in 500..599 -> context.getString(R.string.error_http_5xx, e.code)
        else -> context.getString(R.string.error_http, e.code)
    }
    is AppError.NeedsWebView -> context.getString(R.string.error_webview)
    is AppError.BadData -> context.getString(R.string.error_bad_data)
    is AppError.CorruptedFile -> context.getString(R.string.error_corrupted)
    is AppError.BackupChanged -> context.getString(R.string.error_backup_changed)
    is AppError.ImportTooLarge -> when (e.kind) {
        AppError.ImportTooLarge.Kind.BYTES ->
            context.getString(R.string.error_import_too_large, android.text.format.Formatter.formatShortFileSize(context, e.limit))
        AppError.ImportTooLarge.Kind.ENTRIES -> context.getString(R.string.error_import_too_many, e.limit)
    }
    is AppError.UnsupportedFormat -> context.getString(R.string.error_unsupported, e.format)
    is AppError.NoPermission -> context.getString(R.string.error_permission)
    is AppError.SecretStorage -> context.getString(
        if (e.reason == AppError.SecretStorage.Reason.KEY_LOST) R.string.error_secret_lost else R.string.error_secret_unavailable,
    )
    is AppError.FileMissing -> context.getString(R.string.error_file_missing)
    is AppError.OfflineChapter -> context.getString(if (e.missing) R.string.error_offline_chapter_missing else R.string.error_offline_chapter_damaged)
    is AppError.NoSpace -> context.getString(R.string.error_no_space)
    is AppError.NotConfigured -> context.getString(R.string.error_not_configured, e.what)
    is AppError.Incompatible -> context.getString(R.string.error_incompatible)
    is AppError.AudioLink -> context.getString(
        when (e.reason) {
            AppError.AudioLink.Reason.NO_LINK -> R.string.error_audio_no_link
            AppError.AudioLink.Reason.NOTEBOOKLM -> R.string.error_audio_notebooklm
            AppError.AudioLink.Reason.YOUTUBE_BLOCKED -> R.string.error_audio_youtube
            AppError.AudioLink.Reason.UNSUPPORTED -> R.string.error_audio_unsupported
        },
    )
    is AppError.Unknown -> error.message?.takeIf { it.isNotBlank() }?.let(::shorten) ?: context.getString(R.string.error_generic)
}

/** Actionable human-friendly hint telling the user how to resolve [e]. */
private fun errorHint(context: android.content.Context, e: AppError): String? = when (e) {
    is AppError.DnsFailure -> context.getString(R.string.error_hint_dns)
    is AppError.ConnectionBlocked -> context.getString(R.string.error_hint_blocked)
    is AppError.SslError -> context.getString(R.string.error_hint_ssl)
    is AppError.Timeout -> context.getString(R.string.error_hint_timeout)
    is AppError.NeedsWebView -> context.getString(R.string.error_hint_webview)
    is AppError.Http -> when (e.code) {
        401, 403 -> context.getString(R.string.error_hint_http_403)
        404, 410 -> context.getString(R.string.error_hint_http_404)
        429 -> context.getString(R.string.error_hint_http_429)
        in 500..599 -> context.getString(R.string.error_hint_http_5xx)
        else -> null
    }
    is AppError.BadData, is AppError.Incompatible -> context.getString(R.string.error_hint_bad_data)
    else -> null
}

private fun stageLabel(context: android.content.Context, stage: String?): String? = when (stage) {
    "catalog" -> context.getString(R.string.error_stage_catalog)
    "search" -> context.getString(R.string.error_stage_search)
    "details" -> context.getString(R.string.error_stage_details)
    "pages" -> context.getString(R.string.error_stage_pages)
    "content" -> context.getString(R.string.error_stage_content)
    "links" -> context.getString(R.string.error_stage_links)
    else -> stage?.takeIf { it.isNotBlank() }
}

/** Messages of unknown errors can be whole JSON or HTML fragments: keep the first line, at most [max] characters. */
private fun shorten(message: String, max: Int = 160): String {
    val line = message.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: message.trim()
    return if (line.length <= max) line else line.take(max - 1).trimEnd() + "…"
}

@Composable
private fun errorTitle(e: AppError): String = stringResource(
    when (e) {
        is AppError.NoNetwork -> R.string.error_title_network
        is AppError.DnsFailure -> R.string.error_title_dns
        is AppError.ConnectionBlocked -> R.string.error_title_blocked
        is AppError.SslError -> R.string.error_title_ssl
        is AppError.Timeout -> R.string.error_title_timeout
        is AppError.Http -> R.string.error_title_site
        is AppError.NeedsWebView -> R.string.error_title_check
        is AppError.BadData -> R.string.error_title_bad_data
        is AppError.CorruptedFile, is AppError.UnsupportedFormat, is AppError.NoPermission,
        is AppError.FileMissing, is AppError.OfflineChapter, is AppError.NoSpace,
        is AppError.BackupChanged, is AppError.ImportTooLarge -> R.string.error_title_file
        is AppError.NotConfigured -> R.string.error_title_setup
        is AppError.Incompatible -> R.string.error_title_incompatible
        is AppError.SecretStorage -> R.string.error_title_secret
        is AppError.AudioLink -> R.string.error_title_audio_link
        is AppError.Unknown -> R.string.error_generic
    },
)

private fun errorIcon(e: AppError): ImageVector = when (e) {
    is AppError.NoNetwork -> Icons.Outlined.WifiOff
    is AppError.DnsFailure -> Icons.Outlined.Dns
    is AppError.ConnectionBlocked -> Icons.Outlined.CloudOff
    is AppError.SslError -> Icons.Outlined.GppMaybe
    is AppError.Timeout -> Icons.Outlined.HourglassEmpty
    is AppError.Http -> Icons.Outlined.Dns
    is AppError.NeedsWebView -> Icons.Outlined.GppMaybe
    is AppError.BadData -> Icons.Outlined.SyncProblem
    is AppError.CorruptedFile, is AppError.UnsupportedFormat, is AppError.FileMissing, is AppError.OfflineChapter,
    is AppError.BackupChanged, is AppError.ImportTooLarge -> Icons.AutoMirrored.Outlined.InsertDriveFile
    is AppError.NoPermission -> Icons.Outlined.Lock
    is AppError.SecretStorage -> Icons.Outlined.Lock
    is AppError.NoSpace -> Icons.Outlined.SdCard
    is AppError.NotConfigured -> Icons.Outlined.Settings
    is AppError.Incompatible -> Icons.Outlined.Extension
    is AppError.AudioLink -> Icons.Outlined.Link
    is AppError.Unknown -> Icons.Outlined.ErrorOutline
}

/** Technical text worth showing under "Details" (always shown for network, source and unexpected errors). */
private fun errorDetails(e: AppError, message: String): String? = when (e) {
    is AppError.NoSpace, is AppError.NotConfigured, is AppError.FileMissing, is AppError.OfflineChapter,
    is AppError.BackupChanged, is AppError.SecretStorage, is AppError.ImportTooLarge -> null
    else -> e.technicalDetails?.takeIf { it != message && it.length > 3 }
        ?: e.diagnostic?.let { d ->
            listOfNotNull(d.sourceName, d.stage, d.effectiveHost, d.httpCode?.let { "HTTP $it" })
                .joinToString(" · ")
                .takeIf { it.isNotBlank() }
        }
}

/** Structured, redacted diagnostic log for expandable error details on inline/source error cards. */
fun formatErrorLog(context: android.content.Context, error: Throwable): String {
    val e = AppError.from(error)
    val message = errorMessage(context, e)
    return buildDiagnosticDetails(error, e, errorDetails(e, message))
}

private fun buildDiagnosticDetails(error: Throwable, appError: AppError, details: String?): String = ErrorRedaction.redact(
    buildString {
        val now = Instant.now()
        val local = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z", Locale.US)
            .withZone(ZoneId.systemDefault())
            .format(now)
        val diag = appError.diagnostic
        if (diag?.sourceName != null) appendLine("Source: ${diag.sourceName}")
        if (diag?.stage != null) appendLine("Operation: ${diag.stage}")
        if (diag?.effectiveHost != null) appendLine("Host: ${diag.effectiveHost}")
        if (diag?.url != null) appendLine("URL: ${diag.url}")
        if (diag?.httpCode != null) appendLine("HTTP: ${diag.httpCode}")
        if (diag?.durationMs != null) appendLine("Elapsed: ${diag.durationMs} ms")
        if (diag?.extensionPkg != null) appendLine("Extension: ${diag.extensionPkg}")
        AppError.networkSummaryProvider?.invoke()?.takeIf { it.isNotBlank() }?.let { appendLine("Network: $it") }
        ErrorLog.currentVersion()?.let { appendLine("Version: $it") }
        appendLine("Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
        appendLine("Time: $local (${now})")
        ErrorLog.currentScreen()?.let { appendLine("Screen: $it") }
        appendLine("Stage: ${ErrorLog.currentStage().code}")
        if (!details.isNullOrBlank()) appendLine("Details: $details")
        appendLine("Exception: ${error::class.java.name}${error.message?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}")
        var cause = error.cause
        val seen = mutableSetOf<Throwable>(error)
        while (cause != null && seen.add(cause)) {
            appendLine("Caused by: ${cause::class.java.name}${cause.message?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}")
            cause = cause.cause
        }
        val frames = error.stackTrace.take(6)
        if (frames.isNotEmpty()) {
            appendLine("Stack:")
            frames.forEach { appendLine("  at $it") }
        }
    }.trimEnd(),
)

/**
 * Full screen error: an icon, a short title, diagnostic context metadata, a plain explanation,
 * a primary retry action, and a unified grouped card for recovery hints, actions, reporting and details.
 */
@Composable
fun ErrorState(
    error: Throwable,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    retryLabel: String? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val globalActions = LocalErrorActions.current
    val e = remember(error) { AppError.from(error) }
    val message = errorMessage(context, e)
    val hint = remember(e, context) { errorHint(context, e) }
    val genericMessage = stringResource(R.string.error_generic)
    val details = remember(e, message) { errorDetails(e, message) }
    val richDetails = remember(error, e, details) { if (details != null) buildDiagnosticDetails(error, e, details) else null }
    val diag = e.diagnostic
    val badges = remember(diag, e, context) {
        buildList {
            diag?.sourceName?.takeIf { it.isNotBlank() }?.let(::add)
            stageLabel(context, diag?.stage)?.let(::add)
            diag?.effectiveHost?.let(::add)
            val code = (e as? AppError.Http)?.code ?: diag?.httpCode
            if (code != null) add("HTTP $code")
            diag?.durationMs?.takeIf { it >= 500L }?.let { ms ->
                add(if (ms >= 1000L) String.format(Locale.US, "%.1fs", ms / 1000f) else "${ms}ms")
            }
        }
    }
    // Contextual recovery button when the caller did not already provide a specific secondary action.
    val webViewUrl = (e as? AppError.NeedsWebView)?.url
        ?: (e as? AppError.Http)?.takeIf { it.code in setOf(401, 403, 503) }?.let { it.url ?: diag?.url }
        ?: (e as? AppError.DnsFailure)?.let { diag?.url }
    val resolvedSecondaryLabel: String?
    val resolvedOnSecondary: (() -> Unit)?
    if (secondaryLabel != null && onSecondary != null) {
        resolvedSecondaryLabel = secondaryLabel
        resolvedOnSecondary = onSecondary
    } else if (webViewUrl != null && globalActions.onOpenWebView != null) {
        resolvedSecondaryLabel = stringResource(R.string.open_webview)
        resolvedOnSecondary = { globalActions.onOpenWebView.invoke(webViewUrl) }
    } else if ((e is AppError.DnsFailure || e is AppError.ConnectionBlocked || e is AppError.SslError || e is AppError.Timeout) &&
        globalActions.onOpenNetworkSettings != null
    ) {
        resolvedSecondaryLabel = stringResource(R.string.error_action_network)
        resolvedOnSecondary = globalActions.onOpenNetworkSettings
    } else if ((e is AppError.Incompatible || e is AppError.BadData) && globalActions.onOpenExtensions != null) {
        resolvedSecondaryLabel = stringResource(R.string.error_action_extensions)
        resolvedOnSecondary = globalActions.onOpenExtensions
    } else {
        resolvedSecondaryLabel = null
        resolvedOnSecondary = null
    }
    val extraNetworkAction = (e is AppError.DnsFailure || e is AppError.ConnectionBlocked || e is AppError.SslError) &&
        globalActions.onOpenNetworkSettings != null &&
        resolvedOnSecondary !== globalActions.onOpenNetworkSettings
    // When caller passed a generic Back action (e.g. ReaderScreen), keep contextual WebView/Extensions recovery available.
    val extraWebViewAction = webViewUrl != null && globalActions.onOpenWebView != null &&
        secondaryLabel != null && onSecondary != null && resolvedSecondaryLabel != stringResource(R.string.open_webview)
    val extraExtensionsAction = (e is AppError.Incompatible || e is AppError.BadData) && globalActions.onOpenExtensions != null &&
        secondaryLabel != null && onSecondary != null && resolvedSecondaryLabel != stringResource(R.string.error_action_extensions)
    val isSourceError = !diag?.sourceName.isNullOrBlank() || e is AppError.Http || e is AppError.NeedsWebView ||
        e is AppError.Incompatible || e is AppError.BadData

    var expanded by rememberSaveable { mutableStateOf(false) }
    var showReportDialog by rememberSaveable { mutableStateOf(false) }
    if (showReportDialog) {
        IssueReportDialog(
            kind = if (isSourceError) IssueReportKind.BROKEN_SOURCE else IssueReportKind.BUG,
            onDismiss = { showReportDialog = false },
            diagnosticDetails = richDetails ?: buildDiagnosticDetails(error, e, details),
            sourceName = diag?.sourceName,
        )
    }
    val scroll = rememberScrollState()
    val enter = rememberStateEntrance()
    BoxWithConstraints(modifier.fillMaxSize()) {
        // On a screen of its own the error fills the height and scrolls when it does not fit. As a row of a list (the
        // error of a title page) the height is unbounded and the list scrolls: a scrolling column in there crashed the
        // app ("Vertically scrollable component was measured with an infinity maximum height constraints").
        val fill = if (constraints.hasBoundedHeight) Modifier.heightIn(min = maxHeight).verticalScroll(scroll) else Modifier
        Column(
            Modifier
                .fillMaxWidth()
                .then(fill)
                .graphicsLayer {
                    alpha = enter
                    translationY = (1f - enter) * 8.dp.toPx()
                }
                .padding(Dimens.xl),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val scheme = MaterialTheme.colorScheme
            val contentWidth = Modifier.widthIn(max = 420.dp).fillMaxWidth()

            // Compact, calm error header with Liquid Glass icon badge
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .glassFinish(
                        role = GlassFinishRole.Tool,
                        shape = CircleShape,
                        tintOverlay = scheme.error.copy(alpha = 0.16f),
                        rimTint = scheme.error.copy(alpha = 0.34f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(errorIcon(e), contentDescription = null, modifier = Modifier.size(26.dp), tint = scheme.error)
            }
            Spacer(Modifier.height(Dimens.m))
            Text(
                errorTitle(e),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                textAlign = TextAlign.Center,
            )
            if (e !is AppError.Unknown || message != genericMessage) {
                Spacer(Modifier.height(Dimens.xs))
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 360.dp),
                )
            }
            if (badges.isNotEmpty()) {
                Spacer(Modifier.height(Dimens.xs))
                Text(
                    text = badges.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 360.dp),
                )
            }

            // Primary action — single thumb-friendly button
            if (onRetry != null) {
                Spacer(Modifier.height(Dimens.l))
                GlassButton(
                    onClick = onRetry,
                    accent = true,
                    modifier = contentWidth.heightIn(min = Dimens.touch),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = retryLabel ?: stringResource(R.string.retry),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Unified grouped card for hint, recovery actions, report, and technical details
            val secondaryActions = buildList<Triple<ImageVector, String, () -> Unit>> {
                if (resolvedSecondaryLabel != null && resolvedOnSecondary != null) {
                    val icon = when (resolvedOnSecondary) {
                        globalActions.onOpenNetworkSettings -> Icons.Outlined.Settings
                        globalActions.onOpenExtensions -> Icons.Outlined.Extension
                        else -> if (webViewUrl != null && secondaryLabel == null) Icons.Outlined.Public else Icons.Outlined.Link
                    }
                    add(Triple(icon, resolvedSecondaryLabel, resolvedOnSecondary))
                }
                if (extraNetworkAction) {
                    val openNet = globalActions.onOpenNetworkSettings
                    if (openNet != null) {
                        add(Triple(Icons.Outlined.Settings, stringResource(R.string.error_action_network), openNet))
                    }
                }
                if (extraWebViewAction && webViewUrl != null) {
                    val openWeb = globalActions.onOpenWebView
                    if (openWeb != null) {
                        add(Triple(Icons.Outlined.Public, stringResource(R.string.open_webview)) { openWeb(webViewUrl) })
                    }
                }
                if (extraExtensionsAction) {
                    val openExt = globalActions.onOpenExtensions
                    if (openExt != null) {
                        add(Triple(Icons.Outlined.Extension, stringResource(R.string.error_action_extensions), openExt))
                    }
                }
            }

            Spacer(Modifier.height(Dimens.m))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = scheme.surfaceContainerLow,
                modifier = contentWidth,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    var needsDivider = false

                    if (hint != null) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.m, vertical = Dimens.m),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .glassFinish(
                                        role = GlassFinishRole.Tool,
                                        shape = CircleShape,
                                        tintOverlay = scheme.primary.copy(alpha = 0.12f),
                                        rimTint = scheme.primary.copy(alpha = 0.28f),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f).padding(top = 2.dp),
                            )
                        }
                        needsDivider = true
                    }

                    secondaryActions.forEach { (icon, label, action) ->
                        if (needsDivider) ErrorGroupDivider()
                        ErrorActionRow(
                            icon = icon,
                            label = label,
                            onClick = action,
                        )
                        needsDivider = true
                    }

                    if (needsDivider) ErrorGroupDivider()
                    ErrorActionRow(
                        icon = Icons.Outlined.Flag,
                        label = stringResource(if (isSourceError) R.string.report_broken_source else R.string.report_problem),
                        onClick = { showReportDialog = true },
                    )

                    if (details != null) {
                        ErrorGroupDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.Button) { expanded = !expanded }
                                .padding(start = Dimens.m, end = Dimens.s, top = Dimens.xs, bottom = Dimens.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.m),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .glassFinish(GlassFinishRole.Tool, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.Code,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.error_details),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (expanded) {
                                CopyActionButton(text = richDetails ?: details)
                            }
                            Box(
                                modifier = Modifier.padding(end = Dimens.xs),
                                contentAlignment = Alignment.Center,
                            ) {
                                ExpandChevronIcon(
                                    expanded = expanded,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        val reduce = LocalReduceMotion.current
                        val metaRows = remember(diag, e) {
                            buildList<Pair<String, String>> {
                                diag?.sourceName?.takeIf { it.isNotBlank() }?.let { add("Source" to it) }
                                diag?.stage?.takeIf { it.isNotBlank() }?.let { add("Stage" to it) }
                                diag?.effectiveHost?.takeIf { it.isNotBlank() }?.let { add("Host" to it) }
                                val code = (e as? AppError.Http)?.code ?: diag?.httpCode
                                if (code != null) add("HTTP" to code.toString())
                                diag?.durationMs?.let { add("Elapsed" to "${it} ms") }
                                AppError.networkSummaryProvider?.invoke()?.takeIf { it.isNotBlank() }?.let {
                                    add("Network" to it)
                                }
                                val appVer = ErrorLog.currentVersion()
                                val env = listOfNotNull(
                                    appVer?.let { "Yomu $it" },
                                    "Android ${android.os.Build.VERSION.RELEASE}",
                                ).joinToString(" · ")
                                if (env.isNotBlank()) add("Env" to env)
                            }
                        }
                        val causeLine = remember(error, diag, details) {
                            val urlLine = diag?.url?.takeIf { it.isNotBlank() }
                            val excLine = "${error::class.java.simpleName}${error.message?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}"
                            listOfNotNull(urlLine, excLine.takeIf { it.isNotBlank() } ?: details)
                                .joinToString("\n")
                                .let(ErrorRedaction::redact)
                        }
                        AnimatedVisibility(
                            visible = expanded,
                            enter = if (reduce) {
                                EnterTransition.None
                            } else {
                                expandVertically(tween(YomuMotion.EXPAND_MS, easing = GlassEase), expandFrom = Alignment.Top) +
                                    fadeIn(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase))
                            },
                            exit = if (reduce) {
                                ExitTransition.None
                            } else {
                                shrinkVertically(tween(YomuMotion.COLLAPSE_MS, easing = GlassEase), shrinkTowards = Alignment.Top) +
                                    fadeOut(tween(YomuMotion.CONTENT_EXIT_MS, easing = GlassEase))
                            },
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = scheme.background.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = Dimens.m, end = Dimens.m, bottom = Dimens.m),
                            ) {
                                SelectionContainer {
                                    Column(
                                        modifier = Modifier.padding(Dimens.m),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        metaRows.forEach { (key, value) ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                Text(
                                                    text = key,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                                                    modifier = Modifier.width(64.dp),
                                                )
                                                Text(
                                                    text = value,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = scheme.onSurface.copy(alpha = 0.90f),
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                        if (causeLine.isNotBlank()) {
                                            if (metaRows.isNotEmpty()) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(vertical = 2.dp),
                                                    color = scheme.outlineVariant.copy(alpha = 0.22f),
                                                )
                                            }
                                            Text(
                                                text = causeLine,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = scheme.onSurfaceVariant,
                                                maxLines = 5,
                                                overflow = TextOverflow.Ellipsis,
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
    }
}

@Composable
private fun ErrorActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = rememberHaptic()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button) {
                haptic.perform()
                onClick()
            }
            .padding(horizontal = Dimens.m, vertical = Dimens.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .glassFinish(GlassFinishRole.Tool, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = scheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = ActionIcons.ChevronRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun ErrorGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = Dimens.m),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
    )
}

/** Copies [text] to the clipboard and confirms it on Android versions without the system clipboard toast. */
fun copyText(
    context: android.content.Context,
    text: String,
    label: String = "Yomu",
    sensitive: Boolean = false,
) {
    if (!app.yomu.core.common.Share.copyToClipboard(context, label, text, sensitive)) return
    if (android.os.Build.VERSION.SDK_INT < 33) {
        android.widget.Toast.makeText(context, R.string.copied, android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** Compact action button that copies [text], triggers a confirm haptic, and morphs to a confirmation state. */
@Composable
fun CopyActionButton(
    text: String,
    modifier: Modifier = Modifier,
    label: String = "Yomu",
    sensitive: Boolean = false,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = rememberHaptic()
    val reduce = LocalReduceMotion.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1500L)
            copied = false
        }
    }
    YomuTextButton(
        onClick = {
            copyText(context, text, label, sensitive)
            haptic.confirm()
            copied = true
        },
        modifier = modifier,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CopyCheckIcon(copied = copied, modifier = Modifier.size(16.dp))
            Text(
                stringResource(if (copied) R.string.copied else R.string.copy),
                modifier = Modifier.padding(start = Dimens.xs),
            )
        }
    }
}

/** Compact glass icon button that copies [text], triggers a confirm haptic, and morphs from copy to check. */
@Composable
fun CopyIconButton(
    text: String,
    modifier: Modifier = Modifier,
    label: String = "Yomu",
    sensitive: Boolean = false,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptic = rememberHaptic()
    val reduce = LocalReduceMotion.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1500L)
            copied = false
        }
    }
    val fallbackDescription = stringResource(if (copied) R.string.copied else R.string.copy)
    GlassIconButton(
        onClick = {
            copyText(context, text, label, sensitive)
            haptic.confirm()
            copied = true
        },
        modifier = modifier,
        enabled = enabled,
    ) {
        CopyCheckIcon(
            copied = copied,
            contentDescription = contentDescription ?: fallbackDescription,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Copies [text] to the clipboard with [label] and shows a fallback confirmation toast on pre-Android 13 devices.
 * When [sensitive] is true, marks the clip as sensitive.
 */
fun copyToClipboard(
    context: android.content.Context,
    label: String,
    text: String,
    sensitive: Boolean = false,
) = copyText(context = context, text = text, label = label, sensitive = sensitive)

private val LocalShimmer = compositionLocalOf<State<Float>?> { null }

@Composable
private fun shimmerPhase(): State<Float> = rememberInfiniteTransition(label = "shimmer").animateFloat(
    0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "sweep",
)

/** All placeholders in a screen share a clock, including items entering a lazy viewport. */
@Composable
fun SkeletonGroup(content: @Composable () -> Unit) {
    val phase = if (!repeatingMotionEnabled()) null else LocalShimmer.current ?: shimmerPhase()
    CompositionLocalProvider(LocalShimmer provides phase, content = content)
}

@Composable
fun SkeletonBox(modifier: Modifier, base: Color = MaterialTheme.colorScheme.surfaceVariant) {
    val clipped = modifier.clip(MaterialTheme.shapes.small)
    if (!repeatingMotionEnabled()) {
        Box(clipped.background(base.copy(alpha = base.alpha * 0.72f)))
        return
    }
    val phase = LocalShimmer.current ?: shimmerPhase()
    Box(
        clipped.drawWithCache {
            // Cache the shader and move it under the clip. Only drawing observes the frame clock.
            val width = size.width.coerceAtLeast(1f)
            val brush = Brush.horizontalGradient(
                listOf(base, base.copy(alpha = base.alpha * 0.55f), base),
                endX = width,
            )
            val bounds = Size(width * 3f, size.height)
            onDrawBehind {
                translate(left = width * (2f * phase.value - 1f)) {
                    drawRect(brush, topLeft = Offset(-width, 0f), size = bounds)
                }
            }
        },
    )
}

@Composable
fun SkeletonGrid(modifier: Modifier = Modifier, count: Int = 12) = SkeletonGroup {
    LazyVerticalGrid(GridCells.Adaptive(Dimens.gridMin), modifier.fillMaxSize(), contentPadding = PaddingValues(Dimens.s), userScrollEnabled = false) {
        items(count) {
            Column(Modifier.padding(Dimens.xs)) {
                SkeletonBox(Modifier.fillMaxWidth().aspectRatio(2f / 3f))
                SkeletonBox(Modifier.padding(top = 6.dp).fillMaxWidth(0.9f).height(12.dp))
                SkeletonBox(Modifier.padding(top = 4.dp).fillMaxWidth(0.6f).height(10.dp))
            }
        }
    }
}

@Composable
fun SkeletonList(modifier: Modifier = Modifier, count: Int = 8) = SkeletonGroup {
    Column(modifier.fillMaxWidth().padding(Dimens.l), verticalArrangement = Arrangement.spacedBy(Dimens.m)) {
        repeat(count) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.m), verticalAlignment = Alignment.CenterVertically) {
                SkeletonBox(Modifier.width(44.dp).height(60.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBox(Modifier.fillMaxWidth(0.8f).height(14.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.5f).height(10.dp))
                }
            }
        }
    }
}

/** Renders the four canonical states of a screen with smooth state-kind transitions. */
@Composable
fun <T> StateContent(
    state: UiState<T>,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    loading: @Composable () -> Unit = { SkeletonList(modifier) },
    empty: @Composable () -> Unit = { EmptyState(stringResource(R.string.empty_generic), modifier) },
    content: @Composable (T) -> Unit,
) {
    val reduce = LocalReduceMotion.current
    if (reduce) {
        when (state) {
            UiState.Loading -> loading()
            UiState.Empty -> empty()
            is UiState.Error -> ErrorState(state.error, modifier, onRetry)
            is UiState.Data -> content(state.value)
        }
    } else {
        AnimatedContent(
            targetState = state,
            contentKey = { it::class },
            transitionSpec = {
                fadeIn(tween(YomuMotion.CONTENT_ENTER_MS, easing = GlassEase)) togetherWith
                    fadeOut(tween(YomuMotion.CONTENT_EXIT_MS, easing = GlassEase))
            },
            label = "state-content",
        ) { current ->
            when (current) {
                UiState.Loading -> loading()
                UiState.Empty -> empty()
                is UiState.Error -> ErrorState(current.error, modifier, onRetry)
                is UiState.Data -> content(current.value)
            }
        }
    }
}

val Transparent = Color.Transparent
