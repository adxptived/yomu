package app.yomu.feature.catalog

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import app.yomu.core.common.Share
import app.yomu.core.network.NetworkClients
import app.yomu.core.ui.components.ExpressiveMenu
import app.yomu.core.ui.components.ExpressiveMenuItem
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.GlassTopBarBackground
import app.yomu.core.ui.components.RequireWebView
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.aboveNavBar
import app.yomu.core.ui.components.copyText
import app.yomu.core.ui.components.glassTopBarColors
import app.yomu.core.ui.theme.Dimens
import dev.chrisbanes.haze.rememberHazeState
import app.yomu.source.SourceNetwork
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import app.yomu.core.ui.R as CoreR

/**
 * Built-in browser used to pass Cloudflare-like checks and to log in to sites. Cookies are shared with
 * the app's HTTP client through [CookieManager], so requests work after the check is passed here.
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewScreen(url: String, onBack: () -> Unit) {
    val context = LocalContext.current
    // The site's hosts and paths are remembered without values, so "clear site data" can expire a nested-path cookie
    // the WebView set during this sign-in.
    val cookies = koinInject<NetworkClients>().cookieJar
    var title by remember { mutableStateOf(url) }
    var current by remember { mutableStateOf(url) }
    var progress by remember { mutableFloatStateOf(0f) }
    var canGoBack by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var longPressedLink by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val linkCopiedText = stringResource(R.string.webview_link_copied)
    // Not a Compose state: assigning the WebView must not recompose the screen.
    val webViewRef = remember { java.util.concurrent.atomic.AtomicReference<WebView?>(null) }

    BackHandler(enabled = canGoBack) { webViewRef.get()?.goBack() }

    val topBarBackdrop = rememberHazeState()
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            GlassTopBarBackground(topBarBackdrop) { Column {
                TopAppBar(
                    colors = glassTopBarColors(),
                    title = {
                        Column {
                            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            Text(current, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    navigationIcon = { GlassIconButton(onClick = onBack) { Icon(Icons.Filled.Close, stringResource(CoreR.string.close)) } },
                    actions = {
                        GlassIconButton(onClick = { webViewRef.get()?.reload() }) { Icon(Icons.Filled.Refresh, stringResource(R.string.webview_reload)) }
                        GlassIconButton(onClick = onBack) { Icon(Icons.Filled.Done, stringResource(CoreR.string.done)) }
                        GlassIconButton(onClick = { showMenu = true }) { Icon(Icons.Filled.MoreVert, stringResource(CoreR.string.more)) }
                        ExpressiveMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            items = listOf(
                                ExpressiveMenuItem(
                                    label = stringResource(R.string.webview_open_browser),
                                    icon = Icons.Filled.OpenInBrowser,
                                ) { Share.openUrl(context, current) },
                                ExpressiveMenuItem(
                                    label = stringResource(CoreR.string.share),
                                    icon = Icons.Filled.Share,
                                ) { Share.shareText(context, current) },
                            ),
                        )
                    },
                )
                if (progress in 0.01f..0.99f) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text(
                    stringResource(R.string.webview_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
                )
            } }
        },
    ) { padding ->
        // A web page cannot scroll under the pill: it ends above it, leaving the bar its room.
        val insets = Modifier.padding(padding.aboveNavBar())
        RequireWebView(insets) {
            AndroidView(
                modifier = insets.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.userAgentString = SourceNetwork.userAgent
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val scheme = request.url.scheme.orEmpty()
                                return scheme != "http" && scheme != "https"
                            }

                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                current = url
                                canGoBack = view.canGoBack()
                                cookies.visited(url)
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                current = url
                                canGoBack = view.canGoBack()
                                cookies.visited(url)
                                CookieManager.getInstance().flush()
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) {
                                progress = newProgress / 100f
                            }

                            override fun onReceivedTitle(view: WebView, t: String?) {
                                if (!t.isNullOrBlank()) title = t
                            }
                        }
                        setOnLongClickListener { view ->
                            val hit = (view as? WebView)?.hitTestResult
                            val link = hit?.extra?.trim()
                            val isAnchor = hit?.type == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                                hit?.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE ||
                                hit?.type == WebView.HitTestResult.ANCHOR_TYPE
                            if (isAnchor && link != null && (link.startsWith("http://") || link.startsWith("https://"))) {
                                longPressedLink = link
                                true
                            } else {
                                false
                            }
                        }
                        loadUrl(url, mapOf("User-Agent" to SourceNetwork.userAgent))
                        webViewRef.set(this)
                    }
                },
                onRelease = { view ->
                    if (webViewRef.compareAndSet(view, null)) {
                        runCatching { CookieManager.getInstance().flush() }
                        view.destroy()
                    }
                },
            )
        }
        longPressedLink?.let { link ->
            WebViewLinkActionsSheet(
                url = link,
                onOpenBrowser = { longPressedLink = null; Share.openUrl(context, link) },
                onCopy = {
                    longPressedLink = null
                    copyText(context, link)
                    scope.launch { snackbar.showSnackbar(linkCopiedText) }
                },
                onShare = { longPressedLink = null; Share.shareText(context, link) },
                onDismiss = { longPressedLink = null },
            )
        }
    }
}

@Composable
fun WebViewLinkActionsSheet(
    url: String,
    onOpenBrowser: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    YomuSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = Dimens.l),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Text(
                stringResource(R.string.webview_link_actions),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = Dimens.l),
            )
            Text(
                url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = Dimens.l, vertical = Dimens.xs),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.webview_open_browser)) },
                leadingContent = { Icon(Icons.Filled.OpenInBrowser, null) },
                modifier = Modifier.clickable(onClick = onOpenBrowser),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.webview_copy_link)) },
                leadingContent = { Icon(Icons.Filled.ContentCopy, null) },
                modifier = Modifier.clickable(onClick = onCopy),
            )
            ListItem(
                headlineContent = { Text(stringResource(R.string.webview_share_link)) },
                leadingContent = { Icon(Icons.Filled.Share, null) },
                modifier = Modifier.clickable(onClick = onShare),
            )
        }
    }
}
