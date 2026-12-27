package app.yomu.core.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle

/**
 * Rolling numeric counter with tabular figures (`380 ms`, [YomuMotion.IconEase]).
 * Respects [LocalReduceMotion] for instant transitions.
 */
@Composable
fun AnimatedCounter(
    count: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = LocalContentColor.current,
    prefix: String = "",
    suffix: String = "",
) {
    val reduce = LocalReduceMotion.current
    val tabularStyle = style.copy(fontFeatureSettings = "tnum")
    val fullText = "$prefix$count$suffix"
    Row(modifier = modifier.clearAndSetSemantics { text = AnnotatedString(fullText) }) {
        if (prefix.isNotEmpty()) Text(prefix, style = tabularStyle, color = color, maxLines = 1)
        val text = count.toString()
        AnimatedContent(
            targetState = count,
            transitionSpec = {
                if (reduce) {
                    (EnterTransition.None togetherWith ExitTransition.None).using(null)
                } else {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInVertically(tween(YomuMotion.COUNTER_MS, easing = YomuMotion.IconEase)) { it * dir / 2 } +
                        fadeIn(tween(YomuMotion.COUNTER_MS / 2, easing = YomuMotion.IconEase))) togetherWith
                        (slideOutVertically(tween(YomuMotion.COUNTER_MS, easing = YomuMotion.IconEase)) { -it * dir / 2 } +
                            fadeOut(tween(YomuMotion.COUNTER_MS / 2, easing = YomuMotion.IconEase)))
                }
            },
            label = "animated-counter",
        ) { value ->
            Text(value.toString(), style = tabularStyle, color = color, maxLines = 1)
        }
        if (suffix.isNotEmpty()) Text(suffix, style = tabularStyle, color = color, maxLines = 1)
    }
}

/**
 * Renders a localized string containing [count] (e.g. `"3 selected"` or `"Выбрано 3"`) while rolling
 * only the numeric digits via [AnimatedCounter].
 */
@Composable
fun AnimatedCountLabel(
    count: Int,
    formatted: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = LocalContentColor.current,
) {
    val needle = count.toString()
    val idx = formatted.indexOf(needle)
    if (idx < 0) {
        Text(formatted, modifier = modifier, style = style, color = color, maxLines = 1)
    } else {
        AnimatedCounter(
            count = count,
            modifier = modifier,
            style = style,
            color = color,
            prefix = formatted.substring(0, idx),
            suffix = formatted.substring(idx + needle.length),
        )
    }
}
