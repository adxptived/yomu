package app.yomu.feature.reader.epub

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import app.yomu.core.ui.components.RequireWebView
import app.yomu.core.ui.components.WebViewLocaleFix

/** Hosts the WebView of [controller]; the first chapter is opened by the caller after [onAttached]. */
@Composable
fun EpubReaderView(
    controller: EpubController,
    modifier: Modifier = Modifier,
    overlay: @Composable () -> Unit = {},
    onAttached: () -> Unit,
) {
    RequireWebView(modifier) {
        androidx.compose.runtime.key(controller.webViewGeneration) {
            AndroidView(
                factory = { ctx -> WebViewLocaleFix.guardLocale(ctx) { EpubWebView(ctx) }.also { controller.attach(it); onAttached() } },
                onRelease = { controller.detach(it) },
                modifier = modifier.fillMaxSize(),
            )
        }
        overlay()
    }
}
