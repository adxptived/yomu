package app.yomu.core.ui.components

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.withFrameNanos

val LocalReportLibraryFrame = compositionLocalOf { false }

/** The frame applying this composition must finish before reporting its outcome. */
@Composable
fun StartupFrame(outcome: String?) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    if (outcome == null || activity.fullyDrawnReporter.isFullyDrawnReported) return
    LaunchedEffect(activity, outcome) {
        withFrameNanos { }
        if (!activity.fullyDrawnReporter.isFullyDrawnReported) {
            app.yomu.core.common.traceSection("Yomu.ready." + outcome) { activity.reportFullyDrawn() }
        }
    }
}
