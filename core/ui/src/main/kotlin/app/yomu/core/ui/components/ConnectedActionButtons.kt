package app.yomu.core.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Places adjacent actions in one tactile group; children retain their own semantics. */
@Composable
fun ConnectedActionButtons(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier, content = content)
}
