package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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

/** A full-width sheet with a close action and a pinned footer. */
@Composable
fun ExpressiveDialog(
    visible: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    if (!visible) return
    YomuSheet(onDismiss = onDismissRequest) {
        Column(modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                GlassIconButton(onClick = onDismissRequest) { Icon(ActionIcons.Close, stringResource(R.string.close)) }
            }
            androidx.compose.foundation.layout.Box(Modifier.weight(1f, fill = false)) { content() }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), content = footer)
        }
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
        enter = if (reduce) EnterTransition.None else {
            fadeIn(YomuMotion.effectsTween(YomuMotion.CONTENT_ENTER_MS)) +
                scaleIn(YomuMotion.effectsTween(YomuMotion.MODAL_ENTER_MS), initialScale = 0.94f)
        },
        exit = if (reduce) ExitTransition.None else {
            fadeOut(YomuMotion.effectsTween(YomuMotion.CONTENT_EXIT_MS)) +
                scaleOut(YomuMotion.effectsTween(YomuMotion.COLLAPSE_MS), targetScale = 0.96f)
        },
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
                    GlassIconButton(onClick = onDismissRequest) {
                        Icon(ActionIcons.Close, stringResource(R.string.close))
                    }
                }
                content()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, content = footer)
            }
        }
    }
}

/** Run the pending action once the sheet has finished closing. */
@Composable
fun YomuAlertDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmButton: @Composable (requestClose: (action: (() -> Unit)?) -> Unit) -> Unit,
    dismissButton: (@Composable (requestClose: () -> Unit) -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    var closing by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    YomuDialog(
        onDismissRequest = {
            val action = pendingAction
            pendingAction = null
            action?.invoke()
            onDismiss()
        },
        title = { Text(title, modifier) },
        text = text,
        dismissButton = dismissButton?.let { button ->
            { button(checkNotNull(LocalSheetDismiss.current)) }
        },
        confirmButton = {
            val hide = checkNotNull(LocalSheetDismiss.current)
            confirmButton { action ->
                if (!closing) {
                    closing = true
                    pendingAction = action
                    hide()
                }
            }
        },
    )
}
