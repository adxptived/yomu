package app.yomu.core.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import app.yomu.core.ui.theme.Dimens
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/** Keep the action floating and reserve its measured height inside the scrollable content. */
@Composable
fun FilterActionOverlay(
    modifier: Modifier,
    action: @Composable (HazeState) -> Unit,
    content: @Composable (bottomInset: Dp, backdrop: HazeState) -> Unit,
) {
    val backdrop = rememberHazeState()
    val density = LocalDensity.current
    var height by remember { mutableStateOf(Dimens.touch + Dimens.l) }
    Box(modifier.fillMaxWidth()) {
        content(height + Dimens.l, backdrop)
        Box(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { height = with(density) { it.height.toDp() } }
                .padding(start = Dimens.l, end = Dimens.l, top = Dimens.s),
        ) { action(backdrop) }
    }
}

@Composable
fun ColumnScope.FilterSheetBody(
    actionLabel: String,
    onAction: () -> Unit,
    scroll: ScrollState = rememberScrollState(),
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    FilterActionOverlay(
        modifier = Modifier.weight(1f, fill = false),
        action = { backdrop ->
            if (secondaryLabel != null && onSecondary != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.s),
                ) {
                    GlassButton(onClick = onSecondary, backdrop = backdrop, modifier = Modifier.weight(1f)) {
                        Text(secondaryLabel)
                    }
                    GlassButton(onClick = onAction, accent = true, backdrop = backdrop, modifier = Modifier.weight(1f)) {
                        Text(actionLabel)
                    }
                }
            } else {
                GlassButton(onClick = onAction, accent = true, backdrop = backdrop, modifier = Modifier.fillMaxWidth()) {
                    Text(actionLabel)
                }
            }
        },
    ) { bottom, backdrop ->
        Column(
            Modifier.fillMaxWidth().hazeSource(backdrop).verticalScroll(scroll).padding(bottom = bottom),
            content = content,
        )
    }
}
