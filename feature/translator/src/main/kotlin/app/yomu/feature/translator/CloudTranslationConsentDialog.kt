package app.yomu.feature.translator

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuCheckbox
import androidx.compose.material3.Text
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.YomuSecondaryButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import app.yomu.domain.translation.CloudConsentRequest
import app.yomu.domain.translation.TranslationPrivacy

@Composable
fun CloudTranslationConsentDialog(
    request: CloudConsentRequest,
    onApprove: (TranslationPrivacy) -> Unit,
    onDismiss: () -> Unit,
) {
    var links by remember(request) { mutableStateOf(true) }
    var numbers by remember(request) { mutableStateOf(false) }
    val privacy = TranslationPrivacy(links, numbers)
    val sample = remember(request, privacy) { request.sample(privacy) }
    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tr_consent_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(request.providerLabel)
                Text(request.endpoints.joinToString("\n"))
                Text(stringResource(
                    R.string.tr_consent_details,
                    request.sourceLang?.let { Languages.name(it) } ?: stringResource(R.string.tr_auto),
                    Languages.name(request.targetLang), request.segmentCount, request.characterCount,
                ))
                Text(stringResource(R.string.tr_consent_sample, sample))
                PrivacyChoice(links, { links = it }, stringResource(R.string.tr_consent_links))
                PrivacyChoice(numbers, { numbers = it }, stringResource(R.string.tr_consent_numbers))
            }
        },
        confirmButton = { GlassButton(accent = true, onClick = { onApprove(privacy) }) { Text(stringResource(R.string.tr_consent_approve)) } },
        dismissButton = { YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(R.string.tr_consent_decline)) } },
    )
}

@Composable
private fun PrivacyChoice(checked: Boolean, onChange: (Boolean) -> Unit, label: String) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        YomuCheckbox(checked, onCheckedChange = null)
        Text(label)
    }
}
