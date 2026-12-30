package app.yomu.core.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.common.ErrorLog
import app.yomu.core.common.ErrorRedaction
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import java.net.URLEncoder

enum class IssueReportKind {
    BUG,
    BROKEN_SOURCE,
    FEATURE,
}

private const val GITHUB_ISSUES_NEW = "https://github.com/adxptived/yomu/issues/new"

internal fun buildIssueReportBody(
    kind: IssueReportKind,
    description: String,
    appVersion: String,
    includeDeviceInfo: Boolean,
    includeLog: Boolean,
    diagnosticDetails: String?,
    sourceName: String?,
    latestLogExcerpt: String?,
): String = ErrorRedaction.redact(
    buildString {
        val header = when (kind) {
            IssueReportKind.BUG -> "### Bug report"
            IssueReportKind.BROKEN_SOURCE -> "### Broken source report"
            IssueReportKind.FEATURE -> "### Feature request"
        }
        appendLine(header)
        if (!sourceName.isNullOrBlank()) {
            appendLine("**Source:** $sourceName")
        }
        if (description.isNotBlank()) {
            appendLine()
            appendLine(description.trim())
        }
        appendLine()
        appendLine("### Environment")
        appendLine("- App: Yomu $appVersion")
        if (includeDeviceInfo) {
            appendLine("- Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("- Device: ${Build.MANUFACTURER} ${Build.MODEL}")
        }
        if (!diagnosticDetails.isNullOrBlank() && kind != IssueReportKind.FEATURE) {
            appendLine()
            appendLine("### Diagnostic details")
            appendLine("```")
            appendLine(diagnosticDetails.trim())
            appendLine("```")
        }
        if (includeLog && !latestLogExcerpt.isNullOrBlank()) {
            appendLine()
            appendLine("### Anonymized log")
            appendLine("```")
            appendLine(latestLogExcerpt.trim())
            appendLine("```")
        }
    }.trimEnd(),
)

private fun readLatestAnonymizedLog(): String? = runCatching {
    val latest = ErrorLog.entries().firstOrNull() ?: return null
    val raw = latest.readText()
    ErrorRedaction.redact(raw).takeLast(1800)
}.getOrNull()

private fun resolveAppVersion(context: Context): String = ErrorLog.currentVersion()
    ?: runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    ?: "unknown"

/**
 * Interactive report form with auto-filled app/Android/device info, optional anonymized log attachment,
 * and live full-text preview before copying, sharing, or opening GitHub Issues.
 */
@Composable
fun IssueReportDialog(
    kind: IssueReportKind,
    onDismiss: () -> Unit,
    diagnosticDetails: String? = null,
    sourceName: String? = null,
) {
    val context = LocalContext.current
    val appVersion = remember(context) { resolveAppVersion(context) }
    val latestLog by produceState<String?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { readLatestAnonymizedLog() }
    }
    var description by rememberSaveable(kind) { mutableStateOf("") }
    var includeDeviceInfo by rememberSaveable(kind) { mutableStateOf(kind != IssueReportKind.FEATURE) }
    var includeLog by rememberSaveable(kind) { mutableStateOf(kind != IssueReportKind.FEATURE) }

    val previewText = remember(kind, description, appVersion, includeDeviceInfo, includeLog, diagnosticDetails, sourceName, latestLog) {
        buildIssueReportBody(
            kind = kind,
            description = description,
            appVersion = appVersion,
            includeDeviceInfo = includeDeviceInfo,
            includeLog = includeLog,
            diagnosticDetails = diagnosticDetails,
            sourceName = sourceName,
            latestLogExcerpt = latestLog,
        )
    }

    val titleRes = when (kind) {
        IssueReportKind.BUG -> R.string.report_bug_title
        IssueReportKind.BROKEN_SOURCE -> R.string.report_source_title
        IssueReportKind.FEATURE -> R.string.report_feature_title
    }
    val hintRes = when (kind) {
        IssueReportKind.BUG -> R.string.report_bug_hint
        IssueReportKind.BROKEN_SOURCE -> R.string.report_source_hint
        IssueReportKind.FEATURE -> R.string.report_feature_hint
    }

    YomuSheet(onDismiss = onDismiss) {
        val hide = LocalSheetDismiss.current ?: onDismiss
        val scheme = MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth().imePadding()) {
            SheetTitle(
                text = stringResource(titleRes),
                subtitle = sourceName?.takeIf { it.isNotBlank() },
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.l, vertical = Dimens.xs),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
            ) {
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    placeholder = {
                        Text(
                            stringResource(hintRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = scheme.onSurface.copy(alpha = 0.06f),
                        unfocusedContainerColor = scheme.onSurface.copy(alpha = 0.045f),
                        focusedBorderColor = scheme.primary.copy(alpha = 0.7f),
                        unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.onSurface.copy(alpha = 0.055f),
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable(role = Role.Switch) { includeDeviceInfo = !includeDeviceInfo }
                                .padding(horizontal = Dimens.m, vertical = Dimens.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                        ) {
                            Text(
                                stringResource(R.string.report_include_device, Build.VERSION.RELEASE, Build.MODEL),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            YomuSwitch(
                                checked = includeDeviceInfo,
                                onCheckedChange = { includeDeviceInfo = it },
                            )
                        }
                        if (kind != IssueReportKind.FEATURE) {
                            SheetRowDivider()
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable(enabled = latestLog != null, role = Role.Switch) { includeLog = !includeLog }
                                    .padding(horizontal = Dimens.m, vertical = Dimens.xs),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                            ) {
                                Text(
                                    stringResource(if (latestLog != null) R.string.report_include_log else R.string.report_no_log),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (latestLog != null) scheme.onSurface else scheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                YomuSwitch(
                                    checked = includeLog && latestLog != null,
                                    onCheckedChange = { if (latestLog != null) includeLog = it },
                                    enabled = latestLog != null,
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.onSurface.copy(alpha = 0.055f),
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(bottom = Dimens.m)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = Dimens.m, end = Dimens.xs, top = Dimens.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                stringResource(R.string.report_preview_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurfaceVariant,
                            )
                            CopyActionButton(text = previewText)
                        }
                        SelectionContainer {
                            Text(
                                previewText,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 180.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = Dimens.m),
                            )
                        }
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = Dimens.l, end = Dimens.l, top = Dimens.m),
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                YomuSecondaryButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, previewText)
                        }
                        runCatching { context.startActivity(Intent.createChooser(shareIntent, null)) }
                    },
                    modifier = Modifier.weight(0.85f).heightIn(min = Dimens.touch),
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.share),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                GlassButton(
                    accent = true,
                    onClick = {
                        val issueTitle = when (kind) {
                            IssueReportKind.BUG -> "[Bug] " + description.lineSequence().firstOrNull()?.take(60).orEmpty()
                            IssueReportKind.BROKEN_SOURCE -> "[Source] ${sourceName ?: "Broken source"}"
                            IssueReportKind.FEATURE -> "[Feature] " + description.lineSequence().firstOrNull()?.take(60).orEmpty()
                        }.trim()
                        val label = when (kind) {
                            IssueReportKind.BUG -> "bug"
                            IssueReportKind.BROKEN_SOURCE -> "source"
                            IssueReportKind.FEATURE -> "enhancement"
                        }
                        val url = "$GITHUB_ISSUES_NEW?title=${URLEncoder.encode(issueTitle, "UTF-8")}" +
                            "&labels=${URLEncoder.encode(label, "UTF-8")}" +
                            "&body=${URLEncoder.encode(previewText.take(1400), "UTF-8")}"
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        hide()
                    },
                    modifier = Modifier.weight(1.35f).heightIn(min = Dimens.touch),
                ) {
                    Text(
                        stringResource(R.string.report_send_github),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
