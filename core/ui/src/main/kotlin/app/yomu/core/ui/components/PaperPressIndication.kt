package app.yomu.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Paper-like compression measured in dp so wide controls do not move more than small icons. */
data class PaperPressIndication(val tint: Color, val reduceMotion: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): Modifier.Node = PressNode(interactionSource)

    private inner class PressNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
        private val progress = Animatable(0f)
        private val presses = mutableSetOf<PressInteraction.Press>()
        private val focuses = mutableSetOf<FocusInteraction.Focus>()

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collectLatest { interaction ->
                    when (interaction) {
                        is PressInteraction.Press -> presses.add(interaction)
                        is PressInteraction.Release -> presses.remove(interaction.press)
                        is PressInteraction.Cancel -> presses.remove(interaction.press)
                        is FocusInteraction.Focus -> focuses.add(interaction)
                        is FocusInteraction.Unfocus -> focuses.remove(interaction.focus)
                        else -> Unit
                    }
                    val target = if (presses.isNotEmpty()) 1f else if (focuses.isNotEmpty()) .55f else 0f
                    if (reduceMotion) progress.snapTo(target)
                    else progress.animateTo(target, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium))
                }
            }
        }

        override fun onDetach() {
            presses.clear()
            focuses.clear()
        }

        override fun ContentDrawScope.draw() {
            val value = progress.value
            val longestSide = size.maxDimension.coerceAtLeast(1f)
            val factor = if (reduceMotion) 1f else 1f - (1.dp.toPx() / longestSide).coerceAtMost(.04f) * value
            scale(factor) { this@draw.drawContent() }
            if (value > 0f) {
                drawRect(
                    Brush.linearGradient(
                        listOf(tint.copy(alpha = .18f * value), tint.copy(alpha = .05f * value), Color.Transparent),
                        end = Offset(size.width, size.height),
                    ),
                )
            }
        }
    }
}
