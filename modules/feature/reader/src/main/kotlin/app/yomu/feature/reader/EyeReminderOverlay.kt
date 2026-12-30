package app.yomu.feature.reader

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.components.GlassButton
import app.yomu.core.ui.components.LocalReduceMotion
import app.yomu.core.ui.components.YomuDialog
import app.yomu.core.ui.components.YomuSecondaryButton

/**
 * Process-wide reading session clock for the eye-rest reminder.
 * Survives chapter transitions and resets automatically after 5 minutes away from the reader.
 */
object EyeReminderClock {
    private const val BREAK_RESET_MS = 5L * 60_000L
    private var accumulatedMs = 0L
    private var lastTickAtMs = 0L
    private var snoozeUntilMs = 0L

    @Synchronized
    fun onReaderActive(nowMs: Long = System.currentTimeMillis()) {
        if (lastTickAtMs > 0L && nowMs - lastTickAtMs >= BREAK_RESET_MS) {
            accumulatedMs = 0L
            snoozeUntilMs = 0L
        }
        lastTickAtMs = nowMs
    }

    @Synchronized
    fun tick(deltaMs: Long, nowMs: Long = System.currentTimeMillis()): Long {
        if (deltaMs > 0L) accumulatedMs += deltaMs
        lastTickAtMs = nowMs
        return accumulatedMs
    }

    @Synchronized
    fun isDue(intervalMinutes: Int, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (intervalMinutes <= 0) return false
        if (nowMs < snoozeUntilMs) return false
        return accumulatedMs >= intervalMinutes * 60_000L
    }

    @Synchronized
    fun markRested(nowMs: Long = System.currentTimeMillis()) {
        accumulatedMs = 0L
        snoozeUntilMs = 0L
        lastTickAtMs = nowMs
    }

    @Synchronized
    fun snooze(minutes: Int = 5, nowMs: Long = System.currentTimeMillis()) {
        snoozeUntilMs = nowMs + minutes * 60_000L
        lastTickAtMs = nowMs
    }

    @Synchronized
    fun resetForTest() {
        accumulatedMs = 0L
        lastTickAtMs = 0L
        snoozeUntilMs = 0L
    }
}

@Composable
internal fun EyeReminderOverlay(
    intervalMinutes: Int,
    onRested: () -> Unit,
    onSnooze: () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val pulse = if (reduce) {
        1f
    } else {
        val transition = rememberInfiniteTransition(label = "eye-reminder-pulse")
        val scale by transition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(1800, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eye-pulse-scale",
        )
        scale
    }

    YomuDialog(
        onDismissRequest = onSnooze,
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .graphicsLayer { scaleX = pulse; scaleY = pulse }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Visibility,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(26.dp),
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.eye_reminder_title),
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.eye_reminder_body, intervalMinutes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        },
        dismissButton = {
            YomuSecondaryButton(onClick = onSnooze) {
                Text(stringResource(R.string.eye_reminder_snooze))
            }
        },
        confirmButton = {
            GlassButton(accent = true, onClick = onRested) {
                Text(stringResource(R.string.eye_reminder_rested))
            }
        },
    )
}
