package com.markvoronin.immichswipe.feature.common

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces
import com.markvoronin.immichswipe.ui.theme.pressed
import com.markvoronin.immichswipe.ui.theme.tileShape

/**
 * An outlined text field, or one sunk into the page in the neumorphic style, where the label stays inside it. An
 * [errorMessage] marks the field as wrong, and is shown below it unless [showErrorMessage] is off.
 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    label: String? = null,
    placeholder: String? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    errorMessage: String? = null,
    showErrorMessage: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    shape: Shape = tileShape(OutlinedTextFieldDefaults.shape)
) {
    val labelText: @Composable (() -> Unit)? = label?.let { { Text(it) } }
    val placeholderText: @Composable (() -> Unit)? = placeholder?.let { { Text(it) } }
    val supportingText: @Composable (() -> Unit)? = errorMessage?.takeIf { showErrorMessage }?.let { { Text(it) } }

    if (!hasOwnSurfaces()) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            enabled = enabled,
            readOnly = readOnly,
            label = labelText,
            placeholder = placeholderText,
            trailingIcon = trailingIcon,
            supportingText = supportingText,
            isError = errorMessage != null,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            shape = shape
        )
        return
    }

    ReliefTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = if (errorMessage == null) modifier else modifier.semantics { error(errorMessage) },
        enabled = enabled,
        readOnly = readOnly,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        shape = shape,
        isError = errorMessage != null,
        label = labelText,
        placeholder = placeholderText,
        trailingIcon = trailingIcon,
        supportingText = supportingText
    )
}

/** Material's filled field, wired the same way, with a sunken surface for a container. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReliefTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    readOnly: Boolean,
    visualTransformation: VisualTransformation,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    singleLine: Boolean,
    minLines: Int,
    maxLines: Int,
    shape: Shape,
    isError: Boolean,
    label: @Composable (() -> Unit)?,
    placeholder: @Composable (() -> Unit)?,
    trailingIcon: @Composable (() -> Unit)?,
    supportingText: @Composable (() -> Unit)?
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val colors = TextFieldDefaults.colors()
    CompositionLocalProvider(LocalTextSelectionColors provides colors.textSelectionColors) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.defaultMinSize(TextFieldDefaults.MinWidth, TextFieldDefaults.MinHeight),
            enabled = enabled,
            readOnly = readOnly,
            textStyle = LocalTextStyle.current.copy(color = scheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f)),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            interactionSource = interactionSource,
            cursorBrush = SolidColor(if (isError) scheme.error else scheme.primary),
            decorationBox = { innerTextField ->
                TextFieldDefaults.DecorationBox(
                    value = value,
                    innerTextField = innerTextField,
                    enabled = enabled,
                    singleLine = singleLine,
                    visualTransformation = visualTransformation,
                    interactionSource = interactionSource,
                    isError = isError,
                    label = label,
                    placeholder = placeholder,
                    trailingIcon = trailingIcon,
                    supportingText = supportingText,
                    colors = colors,
                    container = { Box(Modifier.pressed(shape, ReliefDepth.MEDIUM)) }
                )
            }
        )
    }
}
