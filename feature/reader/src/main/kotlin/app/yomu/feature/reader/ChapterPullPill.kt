package app.yomu.feature.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Continuous overscroll chapter pull indicator showing direction, progress, target chapter title and release readiness. */
data class ChapterPullState(
    val forward: Boolean,
    val progress: Float,
    val targetTitle: String? = null,
    val ready: Boolean = progress >= 1f,
)

@Composable
fun ChapterPullPill(state: ChapterPullState, modifier: Modifier = Modifier) {
    val container = if (state.ready) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (state.ready) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val labelRes = when {
        state.ready && state.forward -> R.string.reader_release_next_chapter
        state.ready && !state.forward -> R.string.reader_release_previous_chapter
        state.forward -> R.string.reader_next_chapter
        else -> R.string.reader_previous_chapter
    }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = container,
        contentColor = content,
        tonalElevation = 6.dp,
        modifier = modifier.widthIn(min = 200.dp, max = 320.dp),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (state.forward) Icons.AutoMirrored.Filled.ArrowForward else Icons.AutoMirrored.Filled.ArrowBack, null)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(labelRes), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    state.targetTitle?.takeIf { it.isNotBlank() }?.let { title ->
                        Text(title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
