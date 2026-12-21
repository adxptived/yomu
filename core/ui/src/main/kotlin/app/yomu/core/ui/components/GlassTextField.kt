package app.yomu.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.yomu.core.ui.R
import app.yomu.core.ui.theme.Dimens

/** Compact glass input field with floating labels tucked inside a rounded container (no border cutout notch). */
@OptIn(ExperimentalMaterial3Api::class)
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
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    readOnly: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scheme = MaterialTheme.colorScheme
    val invalid = stringResource(R.string.invalid_input)
    val fieldShape = RoundedCornerShape(18.dp)
    val borderColor by animateColorAsState(
        targetValue = when {
            isError -> scheme.error
            focused -> scheme.primary.copy(alpha = 0.72f)
            else -> scheme.onSurface.copy(alpha = 0.14f)
        },
        animationSpec = motionSpec(tween(180, easing = GlassEase)),
        label = "glass-field-border",
    )
    val containerFill = when {
        isError -> scheme.errorContainer.copy(alpha = 0.18f)
        focused -> scheme.onSurface.copy(alpha = 0.09f)
        else -> scheme.onSurface.copy(alpha = 0.06f)
    }
    val colors = TextFieldDefaults.colors(
        unfocusedContainerColor = Color.Transparent,
        focusedContainerColor = Color.Transparent,
        errorContainerColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        focusedLabelColor = scheme.primary,
        unfocusedLabelColor = scheme.onSurfaceVariant,
        errorLabelColor = scheme.error,
        cursorColor = if (isError) scheme.error else scheme.primary,
    )
    val fieldSize = remember { mutableStateOf(IntSize.Zero) }
    val (surface, joined) = modifier.controlPaint(null, containerFill, fieldShape, enabled = true, fieldSize = fieldSize)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = surface
            .semantics(mergeDescendants = true) { if (isError) error(invalid) }
            .defaultMinSize(minWidth = TextFieldDefaults.MinWidth, minHeight = if (label != null) 56.dp else Dimens.touch),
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
            TextFieldDefaults.DecorationBox(
                value = value,
                innerTextField = input,
                enabled = true,
                singleLine = singleLine,
                visualTransformation = visualTransformation,
                interactionSource = source,
                label = label,
                placeholder = placeholder,
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                supportingText = supportingText,
                isError = isError,
                colors = colors,
                shape = fieldShape,
                contentPadding = if (label != null) {
                    TextFieldDefaults.contentPaddingWithLabel(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
                } else {
                    PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                },
                container = {
                    val measured = Modifier.onSizeChanged { fieldSize.value = it }
                    Box(
                        if (joined) measured else measured.clip(fieldShape)
                            .background(containerFill)
                            .border(if (focused || isError) 1.5.dp else 1.dp, borderColor, fieldShape),
                    )
                },
            )
        },
    )
}
