package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.border
import androidx.compose.ui.unit.dp

/** Collection-card selection treatment: restrained compression, accent frame and a semantic check mark. */
@Composable
fun SelectionPress(selected: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scale by animateFloatAsState(if (selected && !LocalReduceMotion.current) .93f else 1f, motionSpec(), label = "selection-scale")
    val color by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, motionSpec(), label = "selection-color")
    Box(
        modifier.scale(scale).border(BorderStroke(if (selected) 2.dp else 0.dp, color), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.TopEnd,
    ) {
        Box(Modifier.fillMaxSize()) { content() }
        if (selected) Icon(Icons.Default.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
    }
}
