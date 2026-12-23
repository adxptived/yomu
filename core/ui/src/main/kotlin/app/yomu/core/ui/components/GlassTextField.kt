package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.isDarkScheme

/**
 * Slim Liquid Glass input field matching [SearchField]'s sleek capsule proportions (`42 dp` single-line pill,
 * `18 dp` rounded multiline container), soft glass reflection rim, subtle animated focus ring,
 * crisp caption label above the field, and optional animated clear button.
 */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    readOnly: Boolean = false,
    onClear: (() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val focusRequester = remember { FocusRequester() }
    val focused by source.collectIsFocusedAsState()
    val scheme = MaterialTheme.colorScheme
    val dark = isDarkScheme()
    val invalid = stringResource(R.string.invalid_input)
    val multiline = !singleLine || minLines > 1
    val fieldShape = if (multiline) RoundedCornerShape(18.dp) else CircleShape
    val containerFill by animateColorAsState(
        targetValue = when {
            isError -> scheme.errorContainer.copy(alpha = 0.22f)
            focused -> scheme.onSurface.copy(alpha = if (dark) 0.125f else 0.085f)
            else -> scheme.onSurface.copy(alpha = if (dark) 0.08f else 0.055f)
        },
        animationSpec = motionSpec(tween(220, easing = YomuMotion.IconEase)),
        label = "glass-field-fill",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isError -> scheme.error.copy(alpha = 0.80f)
            focused -> scheme.primary.copy(alpha = 0.58f)
            else -> Color.Transparent
        },
        animationSpec = motionSpec(tween(220, easing = YomuMotion.IconEase)),
        label = "glass-field-border",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (focused || isError) 1.25.dp else 0.dp,
        animationSpec = motionSpec(tween(220, easing = YomuMotion.IconEase)),
        label = "glass-field-border-width",
    )
    val labelColor by animateColorAsState(
        targetValue = when {
            isError -> scheme.error
            focused -> scheme.primary
            else -> scheme.onSurfaceVariant.copy(alpha = 0.85f)
        },
        animationSpec = motionSpec(tween(200, easing = YomuMotion.IconEase)),
        label = "glass-field-label",
    )
    val clearProgress by animateFloatAsState(
        targetValue = if (onClear != null && value.isNotEmpty() && !readOnly) 1f else 0f,
        animationSpec = motionSpec(tween(360, easing = YomuMotion.IconEase)),
        label = "glass-field-clear",
    )
    val resolvedTrailing: (@Composable () -> Unit)? = trailingIcon ?: if (onClear != null) {
        {
            if (clearProgress > 0.01f) {
                val clearInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .graphicsLayer {
                            alpha = clearProgress
                            scaleX = clearProgress
                            scaleY = clearProgress
                            rotationZ = (1f - clearProgress) * -90f
                        }
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = clearInteraction,
                            indication = glassIndication(),
                            role = Role.Button,
                            onClick = onClear,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        ActionIcons.Close,
                        contentDescription = stringResource(R.string.clear),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    } else null

    val fieldSize = remember { mutableStateOf(IntSize.Zero) }
    val (surface, joined) = Modifier.controlPaint(null, containerFill, fieldShape, enabled = true, fieldSize = fieldSize)
    Column(
        modifier = modifier.semantics { if (isError) error(invalid) },
    ) {
        if (label != null) {
            Box(
                Modifier
                    .padding(start = 10.dp, bottom = 4.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { focusRequester.requestFocus() },
            ) {
                CompositionLocalProvider(LocalContentColor provides labelColor) {
                    ProvideTextStyle(MaterialTheme.typography.labelMedium) {
                        label()
                    }
                }
            }
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = surface
                .fillMaxWidth()
                .focusRequester(focusRequester),
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            readOnly = readOnly,
            interactionSource = source,
            textStyle = textStyle.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(if (isError) scheme.error else scheme.primary),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            decorationBox = { input ->
                val measured = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = if (multiline) 72.dp else 42.dp)
                    .onSizeChanged { fieldSize.value = it }
                val shell = if (joined) {
                    measured
                } else {
                    measured
                        .clip(fieldShape)
                        .background(containerFill)
                        .glassReflection(GlassFinishRole.Search, fieldShape, dark)
                        .then(
                            if (borderWidth > 0.dp && borderColor.alpha > 0.01f) {
                                Modifier.border(borderWidth, borderColor, fieldShape)
                            } else {
                                Modifier
                            },
                        )
                }
                Row(
                    modifier = shell.padding(
                        start = if (leadingIcon != null) 12.dp else 16.dp,
                        end = if (resolvedTrailing != null) 6.dp else 16.dp,
                        top = if (multiline) 10.dp else 6.dp,
                        bottom = if (multiline) 10.dp else 6.dp,
                    ),
                    verticalAlignment = if (multiline) Alignment.Top else Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (leadingIcon != null) {
                        CompositionLocalProvider(LocalContentColor provides scheme.onSurfaceVariant) {
                            Box(contentAlignment = Alignment.Center) { leadingIcon() }
                        }
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = if (multiline) Alignment.TopStart else Alignment.CenterStart,
                    ) {
                        if (value.isEmpty() && placeholder != null) {
                            CompositionLocalProvider(LocalContentColor provides scheme.onSurfaceVariant.copy(alpha = 0.72f)) {
                                ProvideTextStyle(textStyle) { placeholder() }
                            }
                        }
                        input()
                    }
                    if (resolvedTrailing != null) {
                        CompositionLocalProvider(LocalContentColor provides scheme.onSurfaceVariant) {
                            Box(contentAlignment = Alignment.Center) { resolvedTrailing() }
                        }
                    }
                }
            },
        )
        if (supportingText != null) {
            Box(Modifier.padding(start = 10.dp, top = 4.dp)) {
                CompositionLocalProvider(
                    LocalContentColor provides if (isError) scheme.error else scheme.onSurfaceVariant,
                ) {
                    ProvideTextStyle(MaterialTheme.typography.bodySmall) {
                        supportingText()
                    }
                }
            }
        }
    }
}
