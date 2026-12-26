package io.github.androidliquidglass.compose.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.core.GlassRenderMode

/**
 * Liquid Glass text input built on foundation `BasicTextField` (no opaque Material TextField box).
 * Focus, cursor, selection handles, IME and accessibility text actions all use real text-field semantics.
 */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    accessibilityLabel: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    isError: Boolean = false,
    shape: Shape = RoundedCornerShape(20.dp),
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    textStyle: TextStyle = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal,
    ),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val theme = LocalLiquidGlassTheme.current
    val contentColor = textStyle.color.takeOrElse { theme.colors.primaryContent }
    val placeholderColor = theme.colors.secondaryContent.copy(alpha = 0.85f)
    val cursorColor = if (isError) Color(0xFFE53935) else theme.colors.selectedAccent
    val resolvedMaterial = material ?: run {
        val base = theme.material
        if (isError) base.tuned(tint = Color(0xFFFF5252).copy(alpha = 0.18f)) else base
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (accessibilityLabel != null) {
                    Modifier.semantics { contentDescription = accessibilityLabel }
                } else {
                    Modifier
                },
            )
            .liquidGlass(
                material = resolvedMaterial,
                shape = shape,
                renderMode = renderMode,
                alphaProvider = { if (enabled) 1f else 0.5f },
            )
            .padding(contentPadding),
        enabled = enabled,
        readOnly = readOnly,
        singleLine = singleLine,
        textStyle = textStyle.copy(color = contentColor),
        cursorBrush = SolidColor(cursorColor),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interactionSource,
        decorationBox = { innerTextField ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = if (leadingIcon != null) 10.dp else 0.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            color = placeholderColor,
                            fontSize = textStyle.fontSize,
                            fontWeight = textStyle.fontWeight,
                            maxLines = if (singleLine) 1 else Int.MAX_VALUE,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
                if (trailingIcon != null) {
                    trailingIcon()
                }
            }
        },
    )
}
