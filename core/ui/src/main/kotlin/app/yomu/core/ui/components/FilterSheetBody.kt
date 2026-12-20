package app.yomu.core.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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

/** Keep the action floating and reserve its measured height inside the scrollable content. */
@Composable
fun FilterActionOverlay(
    modifier: Modifier,
    action: @Composable () -> Unit,
    content: @Composable (bottomInset: Dp) -> Unit,
) {
    val density = LocalDensity.current
    var height by remember { mutableStateOf(Dimens.touch + Dimens.l) }
    Box(modifier.fillMaxWidth()) {
        content(height + Dimens.s)
        Box(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { height = with(density) { it.height.toDp() } }
                .padding(horizontal = Dimens.l, vertical = Dimens.s),
        ) { action() }
    }
}

@Composable
fun ColumnScope.FilterSheetBody(
    actionLabel: String,
    onAction: () -> Unit,
    scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    FilterActionOverlay(
        modifier = Modifier.weight(1f, fill = false),
        action = {
            GlassButton(onClick = onAction, accent = true, modifier = Modifier.fillMaxWidth()) {
                Text(actionLabel)
            }
        },
    ) { bottom ->
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll).padding(bottom = bottom),
            content = content,
        )
    }
}
