package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R

/**
 * Animated modal dialog shell for Yomu: keeps the dialog window mounted during enter and exit transitions so
 * scale + fade motion plays smoothly in both directions unless reduced motion is active.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveDialog(
    visible: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val transition = remember { MutableTransitionState(false) }
    LaunchedEffect(visible) { transition.targetState = visible }
    val reduce = LocalReduceMotion.current
    if (!visible && !transition.currentState && !transition.targetState) return

    BasicAlertDialog(onDismissRequest = onDismissRequest, modifier = modifier) {
        ExpressiveDialogCard(
            visibleState = transition,
            reduce = reduce,
            title = title,
            onDismissRequest = onDismissRequest,
            footer = footer,
            content = content,
        )
    }
}

/** Inline animated card form of [ExpressiveDialog]. */
@Composable
fun ExpressiveDialogCard(
    visible: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val transition = remember { MutableTransitionState(!visible) }
    LaunchedEffect(visible) { transition.targetState = visible }
    ExpressiveDialogCard(
        visibleState = transition,
        reduce = LocalReduceMotion.current,
        title = title,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        footer = footer,
        content = content,
    )
}

@Composable
private fun ExpressiveDialogCard(
    visibleState: MutableTransitionState<Boolean>,
    reduce: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visibleState = visibleState,
        enter = if (reduce) EnterTransition.None else fadeIn(tween(180)) + scaleIn(YomuMotion.fastSpatialSpring(), initialScale = 0.90f),
        exit = if (reduce) ExitTransition.None else fadeOut(tween(130)) + scaleOut(tween(130), targetScale = 0.92f),
        modifier = modifier,
    ) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        ) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismissRequest) {
                        Icon(Icons.Default.Close, stringResource(R.string.close))
                    }
                }
                content()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, content = footer)
            }
        }
    }
}

/**
 * Drop-in animated dialog host for call sites that toggle visibility with `if (open) { ... }`. Plays an enter
 * scale+fade on mount and an exit scale+fade before calling [onDismiss] and any pending confirmation action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YomuAlertDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmButton: @Composable (requestClose: (action: (() -> Unit)?) -> Unit) -> Unit,
    dismissButton: (@Composable (requestClose: () -> Unit) -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    val reduce = LocalReduceMotion.current
    val transition = remember { MutableTransitionState(false) }
    var closing by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(Unit) { transition.targetState = true }
    LaunchedEffect(closing, transition.isIdle, transition.currentState) {
        if (closing && transition.isIdle && !transition.currentState) {
            val action = pendingAction
            pendingAction = null
            action?.invoke()
            onDismiss()
        }
    }

    val requestClose: ((() -> Unit)?) -> Unit = { action ->
        if (!closing) {
            if (reduce) {
                action?.invoke()
                onDismiss()
            } else {
                pendingAction = action
                closing = true
                transition.targetState = false
            }
        }
    }

    BasicAlertDialog(onDismissRequest = { requestClose(null) }, modifier = modifier) {
        AnimatedVisibility(
            visibleState = transition,
            enter = if (reduce) EnterTransition.None else fadeIn(tween(180)) + scaleIn(YomuMotion.fastSpatialSpring(), initialScale = 0.91f),
            exit = if (reduce) ExitTransition.None else fadeOut(tween(130)) + scaleOut(tween(130), targetScale = 0.93f),
        ) {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                border = yomuCardBorder(alpha = 0.45f),
            ) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    text?.invoke()
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        dismissButton?.invoke { requestClose(null) }
                        confirmButton(requestClose)
                    }
                }
            }
        }
    }
}
