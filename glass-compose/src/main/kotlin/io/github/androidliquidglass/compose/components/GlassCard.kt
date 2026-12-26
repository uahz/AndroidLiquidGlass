package io.github.androidliquidglass.compose.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.modifier.rememberGlassPressState
import io.github.androidliquidglass.compose.modifier.trackGlassPress
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.core.GlassRenderMode

/** Liquid Glass card container; optional [onClick] enables interactive press deformation and click semantics. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(28.dp),
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = LocalLiquidGlassTheme.current
    val pressState = rememberGlassPressState()
    val currentEnabled by rememberUpdatedState(enabled)

    val baseModifier = if (onClick != null) {
        modifier.trackGlassPress(state = pressState, enabled = enabled, motion = theme.motion)
    } else {
        modifier
    }

    val pressMod = if (onClick != null) {
        Modifier.liquidGlass(
            material = material,
            shape = shape,
            renderMode = renderMode,
            pressProvider = { ctx -> pressState.params(ctx) },
            alphaProvider = { if (currentEnabled) 1f else 0.45f },
        )
    } else {
        Modifier.liquidGlass(material = material, shape = shape, renderMode = renderMode)
    }

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
    } else {
        Modifier
    }

    Column(
        modifier = baseModifier
            .then(pressMod)
            .then(clickMod)
            .padding(contentPadding),
        content = content,
    )
}
