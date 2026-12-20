package app.yomu.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens
import dev.chrisbanes.haze.HazeState

private val SnackbarShape = RoundedCornerShape(22.dp)

/** Floating glass snackbar host matching the app's glass dock and menus. */
@Composable
fun YomuSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
    surfaceModifier: Modifier = Modifier,
) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        YomuSnackbar(data, backdrop = backdrop, surfaceModifier = surfaceModifier)
    }
}

/** Floating dark/light glass snackbar card styled with [GlassFinishRole.Menu]. */
@Composable
fun YomuSnackbar(
    data: SnackbarData,
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
    surfaceModifier: Modifier = Modifier,
) {
    val finishBackdrop = backdrop?.let { GlassBackdrop.Capture(it) } ?: GlassBackdrop.Solid
    Surface(
        modifier = modifier
            .padding(horizontal = Dimens.l, vertical = Dimens.s)
            .widthIn(max = 520.dp)
            .fillMaxWidth(),
        shape = SnackbarShape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box(
            modifier = surfaceModifier
                .glassFinish(GlassFinishRole.Menu, SnackbarShape, finishBackdrop)
                .padding(horizontal = Dimens.l, vertical = Dimens.m),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.s),
            ) {
                Text(
                    text = data.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                data.visuals.actionLabel?.let { actionLabel ->
                    TextButton(
                        onClick = { data.performAction() },
                        contentPadding = PaddingValues(horizontal = Dimens.s, vertical = Dimens.xs),
                    ) {
                        Text(
                            text = actionLabel,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                if (data.visuals.withDismissAction) {
                    IconButton(onClick = { data.dismiss() }) {
                        Icon(
                            imageVector = ActionIcons.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
