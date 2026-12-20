package app.yomu.feature.library

import androidx.compose.runtime.Composable

@Composable
fun RatingDialog(title: String, current: Int, onRate: (Int) -> Unit, onDismiss: () -> Unit) =
    app.yomu.core.ui.components.RatingDialog(title, current, onRate, onDismiss)
