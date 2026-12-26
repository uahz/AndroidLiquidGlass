package io.github.androidliquidglass.compose.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.core.GlassLensParams
import io.github.androidliquidglass.core.GlassPressParams
import io.github.androidliquidglass.core.GlassRenderMode

/**
 * General-purpose glass container for custom layouts.
 * Must be placed inside [io.github.androidliquidglass.compose.backdrop.GlassBackdrop].
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    contentPadding: Dp = 16.dp,
    contentAlignment: Alignment = Alignment.TopStart,
    pressProvider: ((io.github.androidliquidglass.compose.modifier.GlassDrawContext) -> GlassPressParams)? = null,
    lensProvider: ((io.github.androidliquidglass.compose.modifier.GlassDrawContext) -> GlassLensParams)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .liquidGlass(
                material = material,
                shape = shape,
                renderMode = renderMode,
                pressProvider = pressProvider,
                lensProvider = lensProvider,
            )
            .padding(contentPadding),
        contentAlignment = contentAlignment,
        content = content,
    )
}
