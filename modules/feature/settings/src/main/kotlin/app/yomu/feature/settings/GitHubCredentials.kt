package app.yomu.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import app.yomu.core.ui.components.ExpressiveLoadingIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.yomu.core.network.NetworkClients
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.data.backup.GitHubDeviceAuth
import app.yomu.data.backup.GitHubDeviceCode
import app.yomu.data.backup.GitHubOAuthConfig
import kotlinx.coroutines.CancellationException
import org.koin.compose.koinInject
import app.yomu.core.ui.R as CoreR

@Composable
internal fun GitHubCredentialRow(vm: SettingsViewModel, onChanged: () -> Unit = {}) {
    val config = koinInject<GitHubOAuthConfig>()
    if (!config.deviceFlowAvailable) {
        SecretPrefRow(vm, vm.settings.githubToken, R.string.set_github_token, summaryWhenEmpty = R.string.set_github_token_sum, onChanged = onChanged)
        return
    }

    val context = LocalContext.current
    val clients = koinInject<NetworkClients>()
    val token by vm.settings.githubToken.state()
    var open by remember { mutableStateOf(false) }
    PreferenceItem(
        stringResource(R.string.set_github_sign_in),
        stringResource(if (token.isBlank()) R.string.set_github_sign_in_hint else R.string.set_github_signed_in),
        onClick = { open = true },
    )
    if (!open) return

    var code by remember { mutableStateOf<GitHubDeviceCode?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(config.clientId) {
        val auth = GitHubDeviceAuth(clients.client)
        try {
            val device = auth.requestDeviceCode(config.clientId)
            code = device
            val accessToken = auth.pollToken(config.clientId, device)
            vm.settings.githubToken.set(accessToken)
            onChanged()
            open = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    YomuDialog(
        onDismissRequest = { open = false },
        equalActions = !failed && code != null,
        title = { Text(stringResource(R.string.set_github_sign_in)) },
        text = {
            when {
                failed -> Text(stringResource(R.string.set_github_device_failed))
                code == null -> ExpressiveLoadingIndicator()
                else -> Column {
                    Text(stringResource(R.string.set_github_device_code, code!!.userCode))
                    Text("https://github.com/login/device")
                }
            }
        },
        confirmButton = {
            if (!failed && code != null) {
                GlassButton(accent = true, onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/login/device"))) }
                }) { Text(stringResource(R.string.set_github_open_device_page)) }
            }
        },
        dismissButton = { YomuSecondaryButton(onClick = { open = false }) { Text(stringResource(CoreR.string.cancel)) } },
    )
}
