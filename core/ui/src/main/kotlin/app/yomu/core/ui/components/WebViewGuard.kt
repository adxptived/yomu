package app.yomu.core.ui.components

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import android.webkit.CookieManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import androidx.core.os.LocaleListCompat
import app.yomu.core.common.Share
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import timber.log.Timber
import java.util.Locale

/**
 * Guards against Chromium/Android System WebView resetting app locales on first initialization
 * (when the WebView APK loads its own resource splits into the process).
 */
object WebViewLocaleFix {
    @Volatile
    private var fallbackLocales: LocaleListCompat = LocaleListCompat.getEmptyLocaleList()

    /** Optional direct hook set by the app module so R8 never touches reflection on AppCompatDelegate. */
    @Volatile
    var applicationLocalesProvider: (() -> LocaleListCompat)? = null

    private fun readApplicationLocales(): LocaleListCompat {
        applicationLocalesProvider?.invoke()?.let { return it }
        return runCatching {
            val cls = Class.forName("androidx.appcompat.app.AppCompatDelegate")
            cls.getMethod("getApplicationLocales").invoke(null) as? LocaleListCompat
        }.getOrNull() ?: LocaleListCompat.getEmptyLocaleList()
    }

    fun captureInitial(context: Context) {
        runCatching {
            if (readApplicationLocales().isEmpty && fallbackLocales.isEmpty) {
                val current = ConfigurationCompat.getLocales(context.resources.configuration)
                if (!current.isEmpty) {
                    fallbackLocales = current
                }
            }
        }
    }

    fun desiredLocales(): LocaleListCompat =
        readApplicationLocales().takeIf { !it.isEmpty } ?: fallbackLocales

    fun restoreIfReset(context: Context) {
        runCatching {
            val desired = desiredLocales()
            if (desired.isEmpty) return
            val desiredTags = desired.toLanguageTags()
            val primary = if (desired.size() > 0) desired[0] else null
            val current = ConfigurationCompat.getLocales(context.resources.configuration)
            val appResources = context.applicationContext?.resources
            val configDrifted = current.toLanguageTags() != desiredTags
            val appConfigDrifted = appResources != null &&
                appResources !== context.resources &&
                ConfigurationCompat.getLocales(appResources.configuration).toLanguageTags() != desiredTags
            val defaultDrifted = primary != null && Locale.getDefault().toLanguageTag() != primary.toLanguageTag()
            if (!configDrifted && !appConfigDrifted && !defaultDrifted) return

            val platformList = LocaleList.forLanguageTags(desiredTags)
            updateResourcesLocales(context.resources, platformList)
            if (appResources != null && appResources !== context.resources) {
                updateResourcesLocales(appResources, platformList)
            }
            primary?.let { Locale.setDefault(it) }
        }
    }

    inline fun <T> guardLocale(context: Context, block: () -> T): T {
        captureInitial(context)
        return try {
            block()
        } finally {
            restoreIfReset(context)
        }
    }

    @Suppress("DEPRECATION")
    private fun updateResourcesLocales(resources: Resources, locales: LocaleList) {
        val config = Configuration(resources.configuration)
        config.setLocales(locales)
        resources.updateConfiguration(config, resources.displayMetrics)
    }
}

/** Whether WebView can be used right now. */
object WebViewSupport {
    private const val PACKAGE = "com.google.android.webview"

    @Volatile
    private var cachedAvailable: Boolean? = null

    /**
     * Creating a WebView throws when Android System WebView is missing, disabled or in the middle of an update;
     * loading the cookie store needs the same provider and fails the same way, without creating a view.
     */
    fun isAvailable(context: Context, forceRecheck: Boolean = false): Boolean {
        if (!forceRecheck && cachedAvailable == true) return true
        return try {
            WebViewLocaleFix.guardLocale(context) { CookieManager.getInstance() }
            cachedAvailable = true
            true
        } catch (e: Throwable) {
            Timber.w(e, "WebView is not available")
            cachedAvailable = false
            false
        }
    }

    fun openStore(context: Context) {
        if (!Share.openUrl(context, "market://details?id=$PACKAGE")) Share.openUrl(context, "https://play.google.com/store/apps/details?id=$PACKAGE")
    }
}

/**
 * Shows [content] (a screen built on WebView) or, when WebView cannot be used on this device right now, an explanation
 * with a way to install it and to try again, instead of crashing the app.
 */
@Composable
fun RequireWebView(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var available by remember { mutableStateOf(WebViewSupport.isAvailable(context)) }
    if (available) {
        content()
        return
    }
    Column(
        modifier.fillMaxSize().padding(Dimens.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.Web, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
        Text(
            stringResource(R.string.webview_missing_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Dimens.l),
        )
        Text(
            stringResource(R.string.webview_missing),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Dimens.s),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.s), modifier = Modifier.padding(top = Dimens.l)) {
            YomuSecondaryButton(onClick = { available = WebViewSupport.isAvailable(context, forceRecheck = true) }) { Text(stringResource(R.string.retry)) }
            GlassButton(onClick = { WebViewSupport.openStore(context) }) { Text(stringResource(R.string.webview_missing_store)) }
        }
    }
}
