package app.yomu.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.theme.isDarkScheme
import dev.chrisbanes.haze.HazeState

/** Whether incognito mode is currently active (provided at the app root). */
val LocalIncognito = compositionLocalOf { false }

@Immutable
internal data class IncognitoPalette(
    val rim: Color,
    val dockTint: Color,
    val indicatorTint: Color,
    val selectionFill: Color,
    val selectedInk: Color,
    val indicatorInk: Color,
)

@Composable
internal fun incognitoPalette(): IncognitoPalette {
    val colors = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val signal = if (dark) Color(0xFFFF6764) else Color(0xFFD42535)
    return IncognitoPalette(
        rim = signal,
        dockTint = signal.copy(alpha = 0.025f),
        indicatorTint = signal.copy(alpha = 0.05f),
        selectionFill = colors.glassSelection(),
        selectedInk = lerp(colors.onSurface, signal, if (dark) 0.32f else 0.56f),
        indicatorInk = colors.onSurface,
    )
}

/** Keep the exit control aligned with the right edge of the floating navigation bar. */
@Composable
fun IncognitoIndicator(
    onTurnOff: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
    translucentFallback: Boolean = false,
) {
    val hint = stringResource(R.string.incognito_banner)
    val name = stringResource(R.string.incognito_mode)
    val turnOff = stringResource(R.string.incognito_turn_off)
    val palette = incognitoPalette()
    val interaction = remember { MutableInteractionSource() }
    val haptic = rememberHaptic()
    val glassBackdrop = backdrop?.let { GlassBackdrop.Capture(it) }
        ?: if (translucentFallback) GlassBackdrop.AlreadyBlurred else GlassBackdrop.Solid
    val group = if (supportsGlassMaterial()) LocalGlassSurfaces.current else null
    val material = rememberGlassMaterial(group, glassBackdrop, palette.indicatorTint)
    Box(
        modifier.fillMaxWidth().padding(horizontal = Dimens.l).padding(bottom = Dimens.xs),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.widthIn(max = FloatingNavBarDefaults.maxWidth).fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Surface(
                modifier = Modifier.dockActionPull(interaction, material),
                shape = CircleShape,
                color = Color.Transparent,
                contentColor = palette.indicatorInk,
            ) {
                Box(
                    Modifier
                        .size(Dimens.touch)
                        .clickable(
                            interactionSource = interaction,
                            indication = if (LocalReduceMotion.current) LocalIndication.current else null,
                            role = Role.Button,
                            onClick = {
                                haptic.perform()
                                onTurnOff()
                            },
                        )
                        .semantics {
                            contentDescription = "$name, $turnOff"
                            stateDescription = hint
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.layout.Spacer(
                        Modifier
                            .matchParentSize()
                            .unjoinedGlass(material)
                            .glassFinish(
                                GlassFinishRole.Dock,
                                CircleShape,
                                glassBackdrop,
                                tintOverlay = palette.indicatorTint,
                                rimTint = palette.rim,
                            ),
                    )
                    PrivacyEye(palette)
                }
            }
        }
    }
}

/** Leave a gap in the eye behind the slash so the two strokes stay distinct over artwork. */
@Composable
private fun PrivacyEye(palette: IncognitoPalette) {
    Canvas(Modifier.size(24.dp)) {
        val unit = size.minDimension / 24f
        val eye = Path().apply {
            moveTo(unit * 2, unit * 12)
            cubicTo(unit * 7, unit * 3, unit * 17, unit * 3, unit * 22, unit * 12)
            cubicTo(unit * 17, unit * 21, unit * 7, unit * 21, unit * 2, unit * 12)
            close()
        }
        val gap = Path().apply {
            moveTo(-unit, 2 * unit)
            lineTo(22 * unit, 25 * unit)
            lineTo(25 * unit, 22 * unit)
            lineTo(2 * unit, -unit)
            close()
        }
        clipPath(gap, clipOp = ClipOp.Difference) {
            drawPath(eye, palette.indicatorInk, style = Stroke(1.9f * unit))
            drawCircle(palette.indicatorInk, 3.5f * unit)
        }
        drawLine(palette.rim, Offset(4 * unit, 4 * unit), Offset(20 * unit, 20 * unit), 2.4f * unit, StrokeCap.Round)
    }
}
