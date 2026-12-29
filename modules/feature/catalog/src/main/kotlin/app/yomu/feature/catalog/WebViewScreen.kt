package app.yomu.feature.catalog

import app.yomu.core.ui.components.MoreActionIcon
import app.yomu.core.ui.components.turnOnChange
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import app.yomu.core.ui.components.YomuProgressBar
import app.yomu.core.ui.components.YomuTextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import app.yomu.core.common.Share
import app.yomu.core.network.NetworkClients
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.ExpressiveMenu
import app.yomu.core.ui.components.ExpressiveMenuItem
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassEase
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.glassFieldPull
import app.yomu.core.ui.components.TopBarHeight
import app.yomu.core.ui.components.topBarRow
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.LocalNavBarInset
import app.yomu.core.ui.components.RequireWebView
import app.yomu.core.ui.components.SettingsGroup
import app.yomu.core.ui.components.SheetAction
import app.yomu.core.ui.components.SheetRowDivider
import app.yomu.core.ui.components.SheetTitle
import app.yomu.core.ui.components.WebViewLocaleFix
import app.yomu.core.ui.components.YomuSheet
import app.yomu.core.ui.components.YomuSnackbarHost
import app.yomu.core.ui.components.copyText
import app.yomu.core.ui.components.glassFinish
import app.yomu.core.ui.theme.Dimens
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
    val resources = LocalResources.current
    val incognito = LocalIncognito.current
    // The site's hosts and paths are remembered without values, so "clear site data" can expire a nested-path cookie
    // the WebView set during this sign-in.
    val cookies = koinInject<NetworkClients>().cookieJar
    val history = androidx.lifecycle.viewmodel.compose.viewModel<BrowserHistory>()
    val notices = remember { context.getSharedPreferences("browser_notices", android.content.Context.MODE_PRIVATE) }
    var explain by androidx.compose.runtime.saveable.rememberSaveable(incognito) {
        mutableStateOf(incognito && !notices.getBoolean("shared_cookies", false))
    }
    var clearHost by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var showAddress by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var renderer by remember { mutableStateOf(0) }
    val rendererError = stringResource(R.string.webview_renderer_error)
    val invalidAddress = stringResource(R.string.webview_invalid)
    val stopped = stringResource(R.string.webview_stopped)
    var current by remember { mutableStateOf(url) }
    var progress by remember { mutableFloatStateOf(0f) }
    var canGoBack by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var dockToolbar by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var toolbarHidden by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val reduceMotion = LocalReduceMotion.current
    var longPressedLink by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val linkCopiedText = stringResource(R.string.webview_link_copied)
    // Not a Compose state: assigning the WebView must not recompose the screen.
    val webViewRef = remember { java.util.concurrent.atomic.AtomicReference<WebView?>(null) }

    fun updateHistory(view: WebView) {
        canGoBack = view.canGoBack()
        canGoForward = view.canGoForward()
    }
    BackHandler(enabled = canGoBack && !showMenu && !showAddress && longPressedLink == null) {
        failure = null
        webViewRef.get()?.goBack()
    }
    val host = android.net.Uri.parse(current).host?.takeIf { it.isNotBlank() }
    if (explain) {
        app.yomu.core.ui.components.ConfirmDialog(
            title = stringResource(R.string.catalog_incognito_badge),
            text = stringResource(R.string.webview_incognito_notice),
            confirmLabel = stringResource(R.string.webview_site_cookies),
            onConfirm = { clearHost = host },
            onDismiss = {
                explain = false
                notices.edit().putBoolean("shared_cookies", true).apply()
            },
        )
    }
    clearHost?.let { target ->
        app.yomu.core.ui.components.ConfirmDialog(
            title = stringResource(R.string.webview_site_cookies),
            text = stringResource(R.string.webview_clear_confirm, target),
            confirmLabel = stringResource(CoreR.string.delete),
            destructive = true,
            onDismiss = { clearHost = null },
            onConfirm = {
                scope.launch {
                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { cookies.clearHost(target) }
                    }
                    val message = when (result.getOrNull()?.found) {
                        true -> R.string.webview_clear_done
                        false -> R.string.webview_clear_none
                        null -> R.string.webview_clear_failed
                    }
                    snackbar.showSnackbar(resources.getString(message, target))
                }
            },
        )
    }
    if (showAddress) {
        YomuSheet({ showAddress = false }) {
            Column(Modifier.padding(16.dp)) {
                Text(current)
                Text(stringResource(R.string.webview_hint))
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { YomuSnackbarHost(snackbar) },
    ) { scaffoldPadding ->
        Box(Modifier.fillMaxSize().padding(scaffoldPadding)) {
            // Draw the page behind the floating controls. Docking is an explicit option for
            // sites with a fixed header that would otherwise be covered by the address pill.
            val safeViewport = Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = if (toolbarHidden) 0.dp else TopBarHeight)
            val viewport = if (dockToolbar && !toolbarHidden) safeViewport else Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            RequireWebView(safeViewport) {
                Box(viewport.clipToBounds()) {
                    androidx.compose.runtime.key(renderer) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebViewLocaleFix.guardLocale(ctx) { WebView(ctx) }.apply {
                                    if (android.util.Log.isLoggable("YomuBrowser", android.util.Log.DEBUG)) {
                                        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> traceBrowser("layout") }
                                    }
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = !incognito
                                    settings.databaseEnabled = !incognito
                                    if (incognito) {
                                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                    }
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
                                            if (webViewRef.get() !== view) return
                                            failure = null
                                            view.traceBrowser("start")
                                            current = url
                                            updateHistory(view)
                                            if (!incognito) cookies.visited(url)
                                        }

                                        override fun onPageCommitVisible(view: WebView, url: String) {
                                            if (webViewRef.get() !== view) return
                                            visible = true
                                            view.traceBrowser("visible")
                                            if (android.util.Log.isLoggable("YomuBrowser", android.util.Log.DEBUG)) {
                                                view.postDelayed({
                                                    if (webViewRef.get() === view) view.traceBrowser("settled")
                                                }, 500L)
                                            }
                                        }

                                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                            if (webViewRef.get() !== view) return
                                            if (url != null && isWebAddress(url)) current = url
                                            updateHistory(view)
                                        }

                                        override fun onReceivedError(
                                            view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError,
                                        ) {
                                            if (request.isForMainFrame && webViewRef.get() === view) {
                                                failure = error.description.toString()
                                                current = request.url.toString()
                                            }
                                        }

                                        override fun onReceivedHttpError(
                                            view: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse,
                                        ) {
                                            if (request.isForMainFrame && webViewRef.get() === view && response.statusCode >= 500) {
                                                current = request.url.toString()
                                                failure = "HTTP ${response.statusCode}"
                                            }
                                        }

                                        override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                                            if (webViewRef.compareAndSet(view, null)) {
                                                history.saved = null
                                                failure = rendererError
                                                visible = false
                                                canGoBack = false
                                                canGoForward = false
                                                progress = 0f
                                                renderer++
                                            }
                                            return true
                                        }

                                        override fun onPageFinished(view: WebView, url: String) {
                                            if (webViewRef.get() !== view) return
                                            view.traceBrowser("finish")
                                            current = url
                                            updateHistory(view)
                                            if (!incognito) cookies.visited(url)
                                            CookieManager.getInstance().flush()
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                                            if (webViewRef.get() !== view) return
                                            view.traceBrowser("progress=$newProgress")
                                            progress = newProgress / 100f
                                        }

                                        override fun onReceivedTitle(view: WebView, t: String?) {
                                            if (webViewRef.get() === view && !t.isNullOrBlank()) title = t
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
                                    webViewRef.set(this)
                                    val snapshot = history.saved
                                    history.saved = null
                                    if (snapshot != null && restoreState(snapshot.state) != null) {
                                        updateHistory(this)
                                        val restoredIndex = copyBackForwardList().currentIndex
                                        postVisualStateCallback(0L, object : WebView.VisualStateCallback() {
                                            override fun onComplete(requestId: Long) {
                                                val restored = webViewRef.get() ?: return
                                                if (restored !== this@apply || restored.scrollY != 0 ||
                                                    restored.copyBackForwardList().currentIndex != restoredIndex
                                                ) return
                                                restored.scrollTo(snapshot.x, snapshot.y)
                                            }
                                        })
                                    } else if (failure == null && isWebAddress(url)) {
                                        loadUrl(url, mapOf("User-Agent" to SourceNetwork.userAgent))
                                    } else if (failure == null) {
                                        failure = invalidAddress
                                    }
                                }
                            },
                            onRelease = { view ->
                                if (webViewRef.compareAndSet(view, null)) {
                                    runCatching { CookieManager.getInstance().flush() }
                                    if (!incognito && failure == null) {
                                        val state = android.os.Bundle()
                                        if (view.saveState(state) != null) history.saved = BrowserHistory.Snapshot(state, view.scrollX, view.scrollY)
                                    }
                                }
                                view.traceBrowser("release")
                                view.destroy()
                            },
                        )
                    }
                    if (!visible || failure != null) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
                            contentAlignment = androidx.compose.ui.Alignment.Center) {
                            failure?.let { message ->
                                Column(Modifier.padding(16.dp)) {
                                    Text(current)
                                    Text(message, color = MaterialTheme.colorScheme.error)
                                    if (isWebAddress(current)) {
                                        YomuTextButton(onClick = {
                                            failure = null
                                            webViewRef.get()?.loadUrl(current)
                                        }) { Text(stringResource(R.string.webview_reload)) }
                                        YomuTextButton(onClick = { Share.openUrl(context, current) }) {
                                            Text(stringResource(R.string.webview_open_browser))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val toolbar = remember { MutableTransitionState(!toolbarHidden) }
            toolbar.targetState = !toolbarHidden
            AnimatedVisibility(
                visibleState = toolbar,
                enter = if (reduceMotion) EnterTransition.None else slideInVertically(tween(220, easing = GlassEase)) { -it } + fadeIn(tween(180, easing = GlassEase)),
                exit = if (reduceMotion) ExitTransition.None else slideOutVertically(tween(180, easing = GlassEase)) { -it } + fadeOut(tween(150, easing = GlassEase)),
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            ) {
                Box(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().topBarRow(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                    ) {
                        GlassIconButton(onClick = onBack) {
                            Icon(ActionIcons.Close, stringResource(CoreR.string.close))
                        }
                        val showTitle = title.isNotBlank() && title != host && LocalDensity.current.fontScale <= 1.15f
                        Column(
                            Modifier.weight(1f)
                                .height(Dimens.touch)
                                .glassFieldPull()
                                .glassFinish(GlassFinishRole.Tool, CircleShape, GlassBackdrop.AlreadyBlurred)
                                .clip(CircleShape)
                                .clickable { showAddress = true }
                                .padding(horizontal = Dimens.m),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (showTitle) {
                                Text(
                                    title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                host ?: current,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = if (showTitle) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
                                color = if (showTitle) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        BrowserLoadButton({ progress }) { stop ->
                            webViewRef.get()?.let { view ->
                                if (stop) {
                                    view.stopLoading()
                                    progress = 0f
                                    if (!visible) failure = stopped
                                } else {
                                    failure = null
                                    view.reload()
                                }
                            }
                        }
                        Box {
                            GlassIconButton(onClick = { showMenu = true }) {
                                MoreActionIcon(expanded = showMenu, contentDescription = stringResource(CoreR.string.more))
                            }
                            ExpressiveMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                items = buildList {
                                    add(
                                        ExpressiveMenuItem(
                                            label = stringResource(R.string.webview_hide_toolbar),
                                            icon = Icons.Filled.KeyboardArrowUp,
                                        ) { toolbarHidden = true },
                                    )
                                    add(
                                        ExpressiveMenuItem(
                                            label = stringResource(if (dockToolbar) R.string.webview_float else R.string.webview_dock),
                                            icon = Icons.Filled.VerticalAlignTop,
                                        ) { dockToolbar = !dockToolbar },
                                    )
                                    if (canGoBack) add(
                                        ExpressiveMenuItem(
                                            label = stringResource(R.string.webview_back),
                                            icon = ActionIcons.Back,
                                        ) { failure = null; webViewRef.get()?.goBack() },
                                    )
                                    if (canGoForward) add(
                                        ExpressiveMenuItem(
                                            label = stringResource(R.string.webview_forward),
                                            icon = ActionIcons.Forward,
                                        ) { failure = null; webViewRef.get()?.goForward() },
                                    )
                                    add(
                                        ExpressiveMenuItem(
                                            label = stringResource(R.string.webview_open_browser),
                                            icon = Icons.Filled.OpenInBrowser,
                                        ) { Share.openUrl(context, current) },
                                    )
                                    if (host != null) add(
                                        ExpressiveMenuItem(
                                            label = stringResource(R.string.webview_site_cookies),
                                            icon = ActionIcons.Delete,
                                        ) { clearHost = host },
                                    )
                                    if (!incognito) {
                                        add(
                                            ExpressiveMenuItem(
                                                label = stringResource(CoreR.string.share),
                                                icon = Icons.Filled.Share,
                                            ) { Share.shareText(context, current) },
                                        )
                                    }
                                },
                            )
                        }
                    }
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                        BrowserProgress { progress }
                    }
                }
            }
            AnimatedVisibility(
                visible = toolbarHidden && toolbar.isIdle,
                enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(180, easing = GlassEase)),
                exit = ExitTransition.None,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .padding(top = Dimens.xs),
            ) {
                GlassIconButton(
                    onClick = { toolbarHidden = false },
                    modifier = Modifier.glassFieldPull(),
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.webview_show_toolbar))
                }
            }
        }
        longPressedLink?.let { link ->
            WebViewLinkActionsSheet(
                url = link,
                onOpenBrowser = { longPressedLink = null; Share.openUrl(context, link) },
                onCopy = {
                    longPressedLink = null
                    copyText(context, link, sensitive = incognito)
                    scope.launch { snackbar.showSnackbar(linkCopiedText) }
                },
                onShare = if (incognito) null else ({ longPressedLink = null; Share.shareText(context, link) }),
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
    onShare: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    YomuSheet(onDismiss = onDismiss) {
        SheetTitle(stringResource(R.string.webview_link_actions), subtitle = url)
        SettingsGroup {
            SheetAction(Icons.Filled.OpenInBrowser, stringResource(R.string.webview_open_browser), onClick = onOpenBrowser)
            SheetRowDivider()
            SheetAction(Icons.Filled.ContentCopy, stringResource(R.string.webview_copy_link), onClick = onCopy)
            if (onShare != null) {
                SheetRowDivider()
                SheetAction(Icons.Filled.Share, stringResource(R.string.webview_share_link), onClick = onShare)
            }
        }
        Spacer(Modifier.height(Dimens.s))
    }
}

private fun WebView.traceBrowser(event: String) {
    if (!android.util.Log.isLoggable("YomuBrowser", android.util.Log.DEBUG)) return
    val location = IntArray(2)
    getLocationOnScreen(location)
    android.util.Log.d(
        "YomuBrowser",
        "id=${System.identityHashCode(this)} $event x=${location[0]} y=${location[1]} w=$width h=$height " +
            "scroll=$scrollY back=${canGoBack()} forward=${canGoForward()}",
    )
}

// Route-scoped memory only. Never retain a WebView or persist browsing state to a saved-state handle.
internal class BrowserHistory : androidx.lifecycle.ViewModel() {
    data class Snapshot(val state: android.os.Bundle, val x: Int, val y: Int)
    var saved: Snapshot? = null
}

private fun isWebAddress(address: String) = android.net.Uri.parse(address).let {
    it.scheme in setOf("http", "https") && !it.host.isNullOrBlank()
}

@Composable
private fun BrowserProgress(value: () -> Float) {
    Box(Modifier.fillMaxWidth().height(3.dp)) {
        if (value() in 0.01f..0.99f) {
            YomuProgressBar(progress = value(), modifier = Modifier.fillMaxSize(), height = 3.dp)
        }
    }
}

@Composable
private fun BrowserLoadButton(progress: () -> Float, onClick: (Boolean) -> Unit) {
    val loading = progress() in 0.01f..0.99f
    GlassIconButton(onClick = { onClick(loading) }) {
        Icon(
            if (loading) Icons.Outlined.Stop else ActionIcons.Refresh,
            stringResource(if (loading) R.string.webview_stop else R.string.webview_reload),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp).turnOnChange(loading, 90f, 180),
        )
    }
}
