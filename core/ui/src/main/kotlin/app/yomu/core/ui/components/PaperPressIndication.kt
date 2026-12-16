package app.yomu.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Paper-like compression measured in dp so wide controls do not move more than small icons. */
data class PaperPressIndication(val tint: Color, val reduceMotion: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): Modifier.Node = PressNode(interactionSource)

    private inner class PressNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private val pressProgress = Animatable(0f)
        private val stateProgress = Animatable(0f)
        private val presses = mutableSetOf<PressInteraction.Press>()
        private val focuses = mutableSetOf<FocusInteraction.Focus>()
        private val hovers = mutableSetOf<HoverInteraction.Enter>()

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect { interaction ->
                    when (interaction) {
                        is PressInteraction.Press -> presses.add(interaction)
                        is PressInteraction.Release -> presses.remove(interaction.press)
                        is PressInteraction.Cancel -> presses.remove(interaction.press)
                        is FocusInteraction.Focus -> focuses.add(interaction)
                        is FocusInteraction.Unfocus -> focuses.remove(interaction.focus)
                        is HoverInteraction.Enter -> hovers.add(interaction)
                        is HoverInteraction.Exit -> hovers.remove(interaction.enter)
                        else -> Unit
                    }
                    val pressTarget = if (presses.isNotEmpty()) 1f else 0f
                    val stateTarget = when {
                        presses.isNotEmpty() -> 1f
                        focuses.isNotEmpty() -> 0.55f
                        hovers.isNotEmpty() -> 0.38f
                        else -> 0f
                    }
                    launch {
                        if (reduceMotion) pressProgress.snapTo(pressTarget)
                        else pressProgress.animateTo(pressTarget, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
                    }
                    launch {
                        if (reduceMotion) stateProgress.snapTo(stateTarget)
                        else stateProgress.animateTo(stateTarget, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
                    }
                }
            }
        }

        override fun onDetach() {
            presses.clear()
            focuses.clear()
            hovers.clear()
        }

        override fun ContentDrawScope.draw() {
            val press = pressProgress.value
            val state = stateProgress.value
            val longestSide = size.maxDimension.coerceAtLeast(1f)
            val factor = if (reduceMotion || press <= 0f) 1f else 1f - (1.dp.toPx() / longestSide).coerceAtMost(.04f) * press
            if (factor != 1f) {
                scale(factor) { this@draw.drawContent() }
            } else {
                drawContent()
            }
            if (state > 0f) {
                drawRect(
                    Brush.verticalGradient(
                        listOf(
                            tint.copy(alpha = 0.13f * state),
                            tint.copy(alpha = 0.07f * state),
                            tint.copy(alpha = 0.10f * state),
                        ),
                    ),
                )
            }
        }
    }
}
