package app.yomu.core.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

val connectedLeadingShape: Shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp, topEnd = 6.dp, bottomEnd = 6.dp)
val connectedMiddleShape: Shape = RoundedCornerShape(6.dp)
val connectedTrailingShape: Shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 24.dp, bottomEnd = 24.dp)

/**
 * Animates a connected button segment's inner corners between compact (`6.dp`) and pill (`24.dp`)
 * when [active] toggles, using [YomuMotion.IconEase].
 */
@Composable
fun rememberConnectedSegmentShape(
    active: Boolean,
    isLeading: Boolean = false,
    isTrailing: Boolean = false,
): Shape {
    val inner by animateDpAsState(
        targetValue = if (active) 24.dp else 6.dp,
        animationSpec = motionSpec(tween(durationMillis = 320, easing = YomuMotion.IconEase)),
        label = "connected-segment-corner",
    )
    return RoundedCornerShape(
        topStart = if (isLeading) 24.dp else inner,
        bottomStart = if (isLeading) 24.dp else inner,
        topEnd = if (isTrailing) 24.dp else inner,
        bottomEnd = if (isTrailing) 24.dp else inner,
    )
}

/** Places adjacent actions in one tactile segmented group inside a shared [GlassSurfaceGroup]. */
@Composable
fun ConnectedActionButtons(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val group = remember { GlassSurfaceGroup() }
    CompositionLocalProvider(LocalGlassSurfaces provides group) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), content = content)
    }
}
