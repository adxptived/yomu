package app.yomu.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.yomu.core.common.ScreenErrors
import app.yomu.core.datastore.SecretState
import app.yomu.core.ui.components.PreferenceItem
import app.yomu.data.backup.AppFolderOAuth
import app.yomu.data.backup.AppFolderProvider
import kotlinx.coroutines.launch

@Composable
internal fun AppFolderCredentialRow(oauth: AppFolderOAuth, provider: AppFolderProvider) {
    val context = LocalContext.current
    val state by oauth.secret(provider).secretState.collectAsStateWithLifecycle(SecretState.Empty)
    val scope = rememberCoroutineScope()
    val available = provider in oauth.available()
    PreferenceItem(
        stringResource(R.string.set_cloud_sign_in, provider.label),
        stringResource(when {
            !available -> R.string.set_cloud_unavailable
            state is SecretState.Available -> R.string.set_cloud_connected
            state == SecretState.Unavailable -> R.string.set_cloud_keystore
            else -> R.string.set_cloud_sign_in_hint
        }),
        enabled = available && state != SecretState.Unavailable,
        onClick = {
            scope.launch(ScreenErrors) {
                val url = oauth.start(provider)
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        },
    )
}
