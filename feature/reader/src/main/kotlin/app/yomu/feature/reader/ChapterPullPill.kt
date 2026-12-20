package app.yomu.feature.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.ActionIcons
import app.yomu.core.ui.components.GlassBackdrop
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.glassFinish
import dev.chrisbanes.haze.HazeState

/** Continuous overscroll chapter pull indicator showing direction, progress, target chapter title and release readiness. */
data class ChapterPullState(
    val forward: Boolean,
    val progress: Float,
    val targetTitle: String? = null,
    val ready: Boolean = progress >= 1f,
)

private val ChapterPullShape = RoundedCornerShape(24.dp)

@Composable
fun ChapterPullPill(
    state: ChapterPullState,
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
    surfaceModifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val content = if (state.ready) scheme.onPrimaryContainer else scheme.onSurface
    val finishBackdrop = backdrop?.let { GlassBackdrop.Capture(it) } ?: GlassBackdrop.Solid
    val readyOverlay = if (state.ready) scheme.primaryContainer.copy(alpha = 0.72f) else Color.Transparent
    val readyBorder = if (state.ready) {
        Modifier.border(1.dp, scheme.primary.copy(alpha = 0.55f), ChapterPullShape)
    } else {
        Modifier
    }
    val labelRes = when {
        state.ready && state.forward -> R.string.reader_release_next_chapter
        state.ready && !state.forward -> R.string.reader_release_previous_chapter
        state.forward -> R.string.reader_next_chapter
        else -> R.string.reader_previous_chapter
    }
    Surface(
        shape = ChapterPullShape,
        color = Color.Transparent,
        contentColor = content,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier.widthIn(min = 200.dp, max = 320.dp),
    ) {
        Box(
            modifier = surfaceModifier
                .glassFinish(GlassFinishRole.Menu, ChapterPullShape, finishBackdrop)
                .background(readyOverlay)
                .then(readyBorder)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(if (state.forward) ActionIcons.Forward else ActionIcons.Back, null, tint = content)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(labelRes), style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        state.targetTitle?.takeIf { it.isNotBlank() }?.let { title ->
                            Text(title, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                LinearProgressIndicator(
                    progress = { state.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
