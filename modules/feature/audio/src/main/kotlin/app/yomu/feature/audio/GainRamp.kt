package app.yomu.feature.audio

import kotlinx.coroutines.delay

/** A slow metadata read may complete during playback. Ease the correction over 100 ms. */
internal suspend fun rampGain(
    from: Float,
    to: Float,
    current: () -> Boolean,
    apply: (Float) -> Unit,
): Boolean {
    val steps = if (from == to) 1 else 11
    for (step in 1..steps) {
        if (step > 1) delay(10)
        if (!current()) return false
        apply(if (step == steps) to else from + (to - from) * step / steps)
    }
    return true
}
