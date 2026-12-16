package app.yomu.feature.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassIconButton
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSecondaryButton
import app.yomu.core.ui.components.motionSpec
import app.yomu.core.ui.components.rememberHaptic
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.R as CoreR

/** Five stars for the reader's own score; supports tapping or sliding across the star row. */
@Composable
fun RatingDialog(title: String, current: Int, onRate: (Int) -> Unit, onDismiss: () -> Unit) {
    var preview by remember(current) { mutableIntStateOf(current) }
    var scrubbing by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val latestOnRate by rememberUpdatedState(onRate)
    val shownRating = if (scrubbing) preview else current

    YomuDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.library_rating_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = Dimens.m)
                        .pointerInput(rtl) {
                            fun starAt(x: Float): Int {
                                val normalized = (if (rtl) size.width - x else x) / size.width.toFloat().coerceAtLeast(1f)
                                return (normalized * 5f).toInt().coerceIn(0, 4) + 1
                            }
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    scrubbing = true
                                    val star = starAt(offset.x)
                                    if (star != preview) {
                                        preview = star
                                        haptic.tick()
                                    }
                                },
                                onDragCancel = {
                                    preview = current
                                    scrubbing = false
                                },
                                onDragEnd = {
                                    val chosen = preview
                                    scrubbing = false
                                    if (chosen > 0) {
                                        haptic.perform()
                                        latestOnRate(chosen)
                                    }
                                },
                            ) { change, _ ->
                                change.consume()
                                val star = starAt(change.position.x)
                                if (star != preview) {
                                    preview = star
                                    haptic.tick()
                                }
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for (star in 1..5) {
                        val active = star <= shownRating
                        val scale by animateFloatAsState(
                            if (scrubbing && star == preview) 1.15f else 1f,
                            motionSpec(),
                            label = "rating-star-$star",
                        )
                        GlassIconButton(onClick = { onRate(star) }, modifier = Modifier.scale(scale)) {
                            Icon(
                                if (active) Icons.Filled.Star else Icons.Filled.StarOutline,
                                stringResource(R.string.library_rate_n, star),
                                Modifier.size(32.dp),
                                tint = if (active) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(CoreR.string.close)) } },
        dismissButton = if (current > 0) {
            { YomuSecondaryButton(onClick = { onRate(0) }) { Text(stringResource(R.string.library_rating_clear)) } }
        } else {
            null
        },
    )
}
