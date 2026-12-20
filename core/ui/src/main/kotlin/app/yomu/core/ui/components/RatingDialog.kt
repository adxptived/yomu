package app.yomu.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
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
import app.yomu.core.ui.theme.Dimens
import app.yomu.core.ui.R as CoreR

/** Five stars for the reader's own score; supports tapping or sliding across the star row. */
@Composable
fun RatingDialog(title: String, current: Int, onRate: (Int) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        YomuCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Dimens.l),
                verticalArrangement = Arrangement.spacedBy(Dimens.m),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(CoreR.string.library_rating_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                RatingStars(current, onRate)
                if (current > 0) {
                    YomuSecondaryButton(onClick = { onRate(0) }) { Text(stringResource(CoreR.string.library_rating_clear)) }
                }
                YomuSecondaryButton(onClick = onDismiss) { Text(stringResource(CoreR.string.close)) }
            }
        }
    }
}

@Composable
fun RatingStars(current: Int, onRate: (Int) -> Unit, modifier: Modifier = Modifier) {
    var preview by remember(current) { mutableIntStateOf(current) }
    var scrubbing by remember { mutableStateOf(false) }
    val haptic = rememberHaptic()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val latestOnRate by rememberUpdatedState(onRate)
    val shownRating = if (scrubbing) preview else current

    Row(
        modifier.width(240.dp)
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
            IconButton(
                onClick = { onRate(if (current == star) 0 else star) },
                modifier = Modifier.weight(1f).height(Dimens.touch).scale(scale)
                    .semantics { selected = current == star },
            ) {
                Icon(
                    if (active) YomuStar else YomuStarOutline,
                    if (current == star) stringResource(CoreR.string.library_rating_clear)
                    else stringResource(CoreR.string.library_rate_n, star),
                    Modifier.size(26.dp),
                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
