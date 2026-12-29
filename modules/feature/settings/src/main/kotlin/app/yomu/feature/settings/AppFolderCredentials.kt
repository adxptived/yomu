package app.yomu.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.ScreenErrors
import app.yomu.core.ui.components.ConfirmDialog
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.theme.Dimens
import app.yomu.data.backup.AppFolderOAuth
import app.yomu.data.backup.AppFolderProvider
import app.yomu.data.backup.CloudAccountState
import app.yomu.data.backup.CloudAccountStatus
import kotlinx.coroutines.launch

@Composable
internal fun AppFolderCredentialRow(
    oauth: AppFolderOAuth,
    provider: AppFolderProvider,
    modifier: Modifier = Modifier,
    onChanged: () -> Unit = {},
) {
    CloudAccountCard(oauth = oauth, provider = provider, modifier = modifier, onChanged = onChanged)
}

@Composable
internal fun CloudAccountCard(
    oauth: AppFolderOAuth,
    provider: AppFolderProvider,
    modifier: Modifier = Modifier,
    onChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by oauth.observeStatus(provider).collectAsStateWithLifecycle(
        CloudAccountStatus(provider, CloudAccountState.SIGNED_OUT),
    )
    var confirmSignOut by remember { mutableStateOf(false) }

    LaunchedEffect(provider, status.state) {
        if (status.state == CloudAccountState.CONNECTED && status.profile == null) {
            runCatching { oauth.refreshProfile(provider) }
        }
    }

    fun launchSignIn() {
        scope.launch(ScreenErrors) {
            val url = oauth.start(provider)
            onChanged()
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.065f),
    ) {
        Column(Modifier.padding(Dimens.m), verticalArrangement = Arrangement.spacedBy(Dimens.s)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                val badgeContainer = when (status.state) {
                    CloudAccountState.REVOKED -> MaterialTheme.colorScheme.errorContainer
                    CloudAccountState.CONNECTED -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val badgeText = when (status.state) {
                    CloudAccountState.REVOKED -> MaterialTheme.colorScheme.onErrorContainer
                    CloudAccountState.CONNECTED -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val initial = (status.profile?.displayName?.firstOrNull() ?: provider.label.first()).uppercaseChar().toString()
                Surface(shape = CircleShape, color = badgeContainer, modifier = Modifier.size(40.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(initial, style = MaterialTheme.typography.titleMedium, color = badgeText)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(provider.label, style = MaterialTheme.typography.titleMedium)
                    val subtitle = when (status.state) {
                        CloudAccountState.CONNECTED -> {
                            val name = status.profile?.displayName?.trim().orEmpty()
                            val email = status.profile?.email?.trim().orEmpty()
                            when {
                                name.isNotEmpty() -> name
                                email.isNotEmpty() -> email
                                else -> stringResource(R.string.set_cloud_status_connected)
                            }
                        }
                        CloudAccountState.REVOKED -> stringResource(R.string.set_cloud_status_revoked)
                        CloudAccountState.KEYSTORE_LOCKED -> stringResource(R.string.set_cloud_keystore)
                        CloudAccountState.UNAVAILABLE -> stringResource(R.string.set_cloud_unavailable)
                        CloudAccountState.SIGNED_OUT -> stringResource(R.string.set_cloud_status_signed_out)
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (status.state == CloudAccountState.REVOKED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    val email = status.profile?.email?.trim().orEmpty()
                    val name = status.profile?.displayName?.trim().orEmpty()
                    if (status.state == CloudAccountState.CONNECTED && email.isNotEmpty() && name.isNotEmpty() && email != name) {
                        Text(email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                when (status.state) {
                    CloudAccountState.REVOKED -> {
                        GlassButton(accent = true, onClick = ::launchSignIn) {
                            Text(stringResource(R.string.set_cloud_sign_in_again))
                        }
                        YomuSecondaryButton(onClick = { confirmSignOut = true }) {
                            Text(stringResource(R.string.set_cloud_sign_out))
                        }
                    }
                    CloudAccountState.CONNECTED -> {
                        YomuSecondaryButton(onClick = ::launchSignIn) {
                            Text(stringResource(R.string.set_cloud_switch_account))
                        }
                        YomuSecondaryButton(onClick = { confirmSignOut = true }) {
                            Text(stringResource(R.string.set_cloud_sign_out))
                        }
                    }
                    CloudAccountState.SIGNED_OUT -> {
                        GlassButton(accent = true, onClick = ::launchSignIn) {
                            Text(stringResource(R.string.set_cloud_sign_in, provider.label))
                        }
                    }
                    CloudAccountState.KEYSTORE_LOCKED, CloudAccountState.UNAVAILABLE -> {
                        YomuSecondaryButton(onClick = {}, enabled = false) {
                            Text(stringResource(R.string.set_cloud_sign_in, provider.label))
                        }
                    }
                }
            }
        }
    }

    if (confirmSignOut) {
        ConfirmDialog(
            title = stringResource(R.string.set_cloud_sign_out),
            text = stringResource(R.string.set_cloud_sign_out_confirm, provider.label),
            confirmLabel = stringResource(R.string.set_cloud_sign_out),
            destructive = true,
            onConfirm = {
                scope.launch(ScreenErrors) {
                    oauth.signOut(provider)
                    onChanged()
                }
            },
            onDismiss = { confirmSignOut = false },
        )
    }
}
