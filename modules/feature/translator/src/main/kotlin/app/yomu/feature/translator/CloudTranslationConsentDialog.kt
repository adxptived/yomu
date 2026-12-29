package app.yomu.feature.translator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.YomuCheckbox
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.YomuTextButton
import app.yomu.core.ui.theme.Dimens
import app.yomu.domain.translation.CloudConsentRequest
import app.yomu.domain.translation.TranslationPrivacy

@Composable
fun CloudTranslationConsentDialog(
    request: CloudConsentRequest,
    onApprove: (TranslationPrivacy) -> Unit,
    onDismiss: () -> Unit,
    onDownloadOffline: (() -> Unit)? = null,
) {
    var links by remember(request) { mutableStateOf(true) }
    var numbers by remember(request) { mutableStateOf(false) }
    val privacy = TranslationPrivacy(links, numbers)
    val sample = remember(request, privacy) { formatSample(request.sample(privacy)) }
    val segmentsText = pluralStringResource(R.plurals.tr_consent_segments, request.segmentCount, request.segmentCount)
    val charsText = pluralStringResource(R.plurals.tr_consent_chars, request.characterCount, request.characterCount)
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tr_consent_title)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(request.providerLabel, style = MaterialTheme.typography.titleSmall)
                    Text(
                        request.endpoints.joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(
                            R.string.tr_consent_details,
                            request.sourceLang?.let { Languages.name(it) } ?: stringResource(R.string.tr_auto),
                            Languages.name(request.targetLang),
                            segmentsText,
                            charsText,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                        Text(
                            stringResource(R.string.tr_consent_sample_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            sample,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column {
                    PrivacyChoice(links, { links = it }, stringResource(R.string.tr_consent_links))
                    PrivacyChoice(numbers, { numbers = it }, stringResource(R.string.tr_consent_numbers))
                }
                if (onDownloadOffline != null) {
                    YomuTextButton(onClick = { onDismiss(); onDownloadOffline() }) {
                        Text(stringResource(R.string.tr_consent_download_offline))
                    }
                }
            }
        },
        confirmButton = { GlassButton(accent = true, onClick = { onApprove(privacy) }) { Text(stringResource(R.string.tr_consent_approve)) } },
        dismissButton = { YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.tr_consent_decline)) } },
    )
}

private fun formatSample(raw: String): String {
    val clean = raw.replace(Regex("\\s+"), " ").trim()
    if (clean.length < 220) return clean
    val cut = clean.take(220)
    val lastSpace = cut.lastIndexOf(' ')
    return (if (lastSpace > 140) cut.substring(0, lastSpace) else cut).trimEnd(',', ';', ':', '-') + "…"
}

@Composable
private fun PrivacyChoice(checked: Boolean, onChange: (Boolean) -> Unit, label: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.m),
    ) {
        YomuCheckbox(checked, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
