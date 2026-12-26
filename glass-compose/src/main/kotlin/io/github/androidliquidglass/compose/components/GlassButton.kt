package io.github.androidliquidglass.compose.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.modifier.rememberGlassPressState
import io.github.androidliquidglass.compose.modifier.trackGlassPress
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.core.GlassRenderMode

/**
 * Liquid Glass button with real backdrop sampling, press-driven refraction bulge, sheen and squash.
 * Requires a `GlassBackdrop` ancestor (throws [io.github.androidliquidglass.compose.backdrop.MissingGlassBackdropException] otherwise).
 */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    contentColor: Color = LocalLiquidGlassTheme.current.colors.primaryContent,
    contentPadding: PaddingValues = PaddingValues(horizontal = 22.dp, vertical = 13.dp),
    contentArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit,
) {
    val theme = LocalLiquidGlassTheme.current
    val pressState = rememberGlassPressState()
    val currentEnabled by rememberUpdatedState(enabled)

    Row(
        modifier = modifier
            .trackGlassPress(
                state = pressState,
                enabled = enabled,
                motion = theme.motion,
            )
            .liquidGlass(
                material = material,
                shape = shape,
                renderMode = renderMode,
                pressProvider = { ctx -> pressState.params(ctx) },
                alphaProvider = { if (currentEnabled) 1f else 0.42f },
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(contentPadding),
        horizontalArrangement = contentArrangement,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Text convenience overload of [GlassButton]. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    contentColor: Color = LocalLiquidGlassTheme.current.colors.primaryContent,
    fontSize: TextUnit = 16.sp,
    testTag: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
) {
    GlassButton(
        onClick = onClick,
        modifier = modifier.then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        enabled = enabled,
        shape = shape,
        material = material,
        renderMode = renderMode,
        contentColor = contentColor,
        contentPadding = contentPadding,
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
