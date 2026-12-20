package app.yomu.core.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

// Clean ruby/crimson optical glass tokens that stay crisp without muddying into burgundy.
@Composable
internal fun incognitoPalette(): IncognitoPalette {
    val colors = MaterialTheme.colorScheme
    val ruby = Color(0xFFD62B46)
    return if (isDarkScheme()) {
        IncognitoPalette(
            rim = Color(0xFFE5536A),
            dockTint = ruby.copy(alpha = 0.045f),
            indicatorTint = ruby.copy(alpha = 0.14f),
            selectionFill = lerp(colors.surfaceContainerHigh, ruby, 0.19f),
            selectedInk = Color(0xFFF0A6B2),
            indicatorInk = Color(0xFFF4D0D7),
        )
    } else {
        IncognitoPalette(
            rim = Color(0xFFCC334D),
            dockTint = ruby.copy(alpha = 0.035f),
            indicatorTint = ruby.copy(alpha = 0.095f),
            selectionFill = lerp(colors.surfaceContainerHigh, ruby, 0.12f),
            selectedInk = Color(0xFFA82B42),
            indicatorInk = Color(0xFFB32942),
        )
    }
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
    Box(
        modifier.fillMaxWidth().padding(horizontal = Dimens.l).padding(bottom = Dimens.xs),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.widthIn(max = FloatingNavBarDefaults.maxWidth).fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Transparent,
                contentColor = palette.indicatorInk,
            ) {
                Box(
                    Modifier
                        .size(Dimens.touch)
                        .glassPress(interaction)
                        .glassFinish(
                            GlassFinishRole.Dock,
                            CircleShape,
                            backdrop?.let { GlassBackdrop.Capture(it) }
                                ?: if (translucentFallback) GlassBackdrop.AlreadyBlurred else GlassBackdrop.Solid,
                            tintOverlay = palette.indicatorTint,
                            rimTint = palette.rim,
                        )
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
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
                    Icon(
                        Icons.Outlined.VisibilityOff,
                        null,
                        Modifier.size(22.dp),
                        tint = palette.indicatorInk,
                    )
                }
            }
        }
    }
}
