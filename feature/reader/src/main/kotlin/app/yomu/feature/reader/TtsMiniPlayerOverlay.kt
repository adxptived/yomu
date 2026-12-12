package app.yomu.feature.reader

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import app.yomu.core.ui.components.YomuFilterChip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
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
import app.yomu.core.ui.components.GlassFinishRole
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.glassFinish

/** Floating transport for an active reading queue, with a compact alternative that leaves the page visible. */
@Composable
fun TtsMiniPlayerOverlay(
    playing: Boolean,
    collapsed: Boolean,
    chapterTitle: String,
    progress: Pair<Int, Int>,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onStop: () -> Unit,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onSettings: () -> Unit,
    speed: Float,
    onSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (collapsed) {
        FloatingActionButton(
            onClick = onExpand,
            modifier = modifier.padding(12.dp).glassFinish(GlassFinishRole.Tool, CircleShape),
            shape = CircleShape,
            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
            containerColor = Color.Transparent,
            contentColor = if (playing) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        ) { Icon(Icons.Default.Headphones, stringResource(R.string.reader_tts)) }
        return
    }
    Surface(
        modifier.padding(horizontal = 12.dp, vertical = 6.dp).widthIn(max = 360.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.glassFinish(GlassFinishRole.Dock, MaterialTheme.shapes.extraLarge).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(chapterTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (progress.second > 0) {
                        Text(stringResource(R.string.tts_sentence_progress, progress.first, progress.second), style = MaterialTheme.typography.labelMedium)
                    }
                }
                GlassIconButton(onClick = onSettings) { Icon(Icons.Default.Headphones, stringResource(R.string.reader_tts)) }
                GlassIconButton(onClick = onCollapse) { Icon(Icons.Default.UnfoldLess, stringResource(R.string.tts_collapse)) }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { value ->
                    YomuFilterChip(selected = speed == value, onClick = { onSpeed(value) }, label = { Text("${value}x") })
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(onClick = onPrevious, enabled = progress.first > 1) {
                    Icon(Icons.Default.SkipPrevious, stringResource(R.string.tts_previous_sentence))
                }
                GlassIconButton(onClick = onPlayPause) {
                    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, stringResource(if (playing) R.string.tts_pause else R.string.tts_play))
                }
                GlassIconButton(onClick = onNext, enabled = progress.first in 1 until progress.second) {
                    Icon(Icons.Default.SkipNext, stringResource(R.string.tts_next_sentence))
                }
                GlassIconButton(onClick = onStop) { Icon(Icons.Default.Stop, stringResource(R.string.tts_stop)) }
            }
        }
    }
}
