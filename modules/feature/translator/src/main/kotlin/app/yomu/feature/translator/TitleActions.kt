package app.yomu.feature.translator

import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Translate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.yomu.core.ui.R as UiR
import app.yomu.core.ui.components.LocalIncognito
import app.yomu.core.ui.components.RadialAction
import app.yomu.core.ui.components.RadialMenu
import app.yomu.core.ui.components.copyText
import app.yomu.core.ui.components.radialHost
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.components.rememberRadialWheelController
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun TitleActions(title: String, content: @Composable (Modifier) -> Unit) {
    val context = LocalContext.current
    val sensitive = LocalIncognito.current
    val haptic = rememberHaptic()
    val wheel = rememberRadialWheelController()
    var translating by rememberSaveable(title) { mutableStateOf(false) }
    val actions = listOf(
        RadialAction(Icons.Filled.ContentCopy, stringResource(UiR.string.copy)) {
            copyText(context, title, title, sensitive = sensitive)
        },
        RadialAction(Icons.Filled.Translate, stringResource(R.string.tr_translate_action)) {
            translating = true
        },
    )
    val label = actions.joinToString { it.label }
    content(
        Modifier.radialHost(wheel).combinedClickable(
            onClickLabel = label,
            onClick = { wheel.open(actions, title) },
            onLongClickLabel = label,
            onLongClick = {
                haptic.perform()
                wheel.open(actions, title)
            },
        ),
    )
    wheel.state?.let { RadialMenu(state = it, dragSelect = wheel.dragSelect, onDismiss = wheel::dismiss) }
    if (translating) {
        TranslationSheet(viewModel = koinViewModel(), text = title, onDismiss = { translating = false })
    }
}
