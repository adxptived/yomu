package app.yomu.core.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/** One capture for the entire toolbar, including the tabs and actions above it. */
@Composable
fun Modifier.barBackdrop(state: HazeState, dim: Boolean = LocalDimTopBars.current): Modifier =
    glassFinish(GlassFinishRole.TopBar, RectangleShape, GlassBackdrop.Capture(state, untinted = !dim))

/** Softens the page around the floating bar without drawing a solid strip outside the controls. */
@Composable
fun Modifier.navEdgeBackdrop(state: HazeState): Modifier {
    val background = MaterialTheme.colorScheme.background
    return hazeEffect(state) {
        backgroundColor = background
        blurRadius = 22.dp
        progressive = HazeProgressive.verticalGradient(startIntensity = 0f, endIntensity = 1f)
        tints = emptyList()
        fallbackTint = HazeTint(background.copy(alpha = 0.12f))
        noiseFactor = 0f
    }
}
