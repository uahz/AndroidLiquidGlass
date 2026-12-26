package io.github.androidliquidglass.compose.modifier

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import io.github.androidliquidglass.compose.backdrop.LocalGlassBackdropState
import io.github.androidliquidglass.compose.backdrop.LocalIsInsideGlassBackdropSlot
import io.github.androidliquidglass.compose.backdrop.requireGlassBackdropState
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.core.GlassLensParams
import io.github.androidliquidglass.core.GlassPressParams
import io.github.androidliquidglass.core.GlassRenderMode
import io.github.androidliquidglass.core.GlassRenderParams
import io.github.androidliquidglass.core.GlassSurfaceRenderer

/** Snapshot of the unpadded glass body geometry passed to lens and press providers in draw phase. */
class GlassDrawContext(
    val widthPx: Int,
    val heightPx: Int,
    val density: Float,
)

internal fun GlassMaterialSpec.toRenderParams(density: Float, alpha: Float = 1f): GlassRenderParams {
    val d = density
    return GlassRenderParams(
        refractionPx = refraction.value * d,
        lensDepthPx = lensDepth.value * d,
        dispersionPx = dispersion.value * d,
        highlight = highlightIntensity,
        innerShadow = innerShadowIntensity,
        outerShadow = outerShadowIntensity,
        blurRadiusPx = blurRadius.value * d,
        tintRed = tint.red,
        tintGreen = tint.green,
        tintBlue = tint.blue,
        tintAlpha = tint.alpha,
        highlightRed = highlightColor.red,
        highlightGreen = highlightColor.green,
        highlightBlue = highlightColor.blue,
        highlightAlpha = highlightColor.alpha,
        adaptive = adaptiveContrast,
        saturation = saturation,
        brightness = brightness,
        alpha = alpha.coerceIn(0f, 1f),
    )
}

private fun resolveRadiusPx(
    shape: Shape,
    widthPx: Int,
    heightPx: Int,
    layoutDirection: androidx.compose.ui.unit.LayoutDirection,
    density: androidx.compose.ui.unit.Density,
): Float {
    return when (val outline = shape.createOutline(
        size = Size(widthPx.toFloat(), heightPx.toFloat()),
        layoutDirection = layoutDirection,
        density = density,
    )) {
        is Outline.Rectangle -> 0f
        is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
        is Outline.Generic -> 0f
    }
}

/**
 * Draws real-time Liquid Glass behind a composable.
 *
 * The modifier draws an AGSL-refracted and blurred sample of the nearest [GlassBackdrop]'s backdrop
 * layer in a local offscreen layer sized to `this` component's bounds plus a small shadow/refraction
 * margin. It then draws the composable's own content on top.
 *
 * - [lensProvider] and [pressProvider] are invoked ONLY during the draw pass; reading `Animatable`
 *   or gesture state inside them redraws the glass without triggering recomposition.
 * - Requires a `GlassBackdrop` ancestor. Without one it throws [io.github.androidliquidglass.compose.backdrop.MissingGlassBackdropException]
 *   rather than silently drawing a fake translucent background.
 * - LowPowerBlur mode is blur-only (`isFullLiquidGlass == false`) and draws material tint over a
 *   RenderEffect blur without refraction.
 */
@Composable
fun Modifier.liquidGlass(
    material: GlassMaterialSpec? = null,
    shape: Shape = androidx.compose.foundation.shape.CircleShape,
    renderMode: GlassRenderMode? = null,
    cornerRadius: Dp? = null,
    lensProvider: ((GlassDrawContext) -> GlassLensParams)? = null,
    pressProvider: ((GlassDrawContext) -> GlassPressParams)? = null,
    alphaProvider: () -> Float = { 1f },
    onShaderError: ((String?) -> Unit)? = null,
): Modifier {
    val backdropState = requireGlassBackdropState(LocalGlassBackdropState.current, "Modifier.liquidGlass")
    if (LocalIsInsideGlassBackdropSlot.current) {
        throw IllegalStateException(
            "liquidGlass components cannot be placed inside GlassBackdrop's backdrop slot: that slot " +
                "is recorded into the shared sampling layer and nesting glass there would recursively " +
                "sample a layer currently being recorded. Place glass surfaces in GlassBackdrop's " +
                "content slot (or use GlassDialog/GlassSheet/GlassMenu in the in-window overlay host).",
        )
    }
    val theme = LocalLiquidGlassTheme.current
    val resolvedMaterial = material ?: theme.material
    val resolvedMode = renderMode ?: theme.renderMode
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val densityObj = androidx.compose.ui.platform.LocalDensity.current

    val ownLayer = rememberGraphicsLayer()
    val renderer = remember(ownLayer, context.applicationContext) {
        GlassSurfaceRenderer(context, ownLayer)
    }

    var positionInWindow by remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(backdropState) {
        backdropState.registerSurface()
        onDispose { backdropState.unregisterSurface() }
    }

    LaunchedEffect(renderer, resolvedMode) {
        if (resolvedMode != GlassRenderMode.LowPowerBlur) {
            val error = renderer.preflightShader()
            backdropState.onShaderError(error)
            onShaderError?.invoke(error)
        }
    }

    return this
        .onGloballyPositioned { coordinates ->
            positionInWindow = coordinates.positionInWindow()
        }
        .drawWithContent {
            val w = size.width.toInt()
            val h = size.height.toInt()
            if (w > 0 && h > 0) {
                val pxDensity = density
                val radiusPx = cornerRadius?.let { with(this) { it.toPx() } }
                    ?: resolveRadiusPx(shape, w, h, layoutDirection, densityObj)
                val drawCtx = GlassDrawContext(w, h, pxDensity)
                val params = resolvedMaterial.toRenderParams(
                    density = pxDensity,
                    alpha = alphaProvider(),
                )
                val lens = lensProvider?.invoke(drawCtx) ?: GlassLensParams.Disabled
                val press = pressProvider?.invoke(drawCtx) ?: GlassPressParams.Idle
                val backdropOrigin = backdropState.backdropPositionInWindow

                if (resolvedMode == GlassRenderMode.LowPowerBlur) {
                    // Blur-only path renders a padded offscreen layer; clip it strictly to the glass
                    // shape so blur never bleeds outside the component as a rectangular halo.
                    val outline = shape.createOutline(
                        size = Size(w.toFloat(), h.toFloat()),
                        layoutDirection = layoutDirection,
                        density = densityObj,
                    )
                    val shapePath = Path().apply {
                        when (outline) {
                            is Outline.Rounded -> addRoundRect(outline.roundRect)
                            is Outline.Rectangle -> addRect(outline.rect)
                            is Outline.Generic -> addPath(outline.path, Offset.Zero)
                        }
                    }
                    clipPath(shapePath) {
                        renderer.render(
                            scope = this,
                            backdropLayer = backdropState.backdropLayer,
                            widthPx = w,
                            heightPx = h,
                            radiusPx = radiusPx,
                            positionInBackdropX = positionInWindow.x - backdropOrigin.x,
                            positionInBackdropY = positionInWindow.y - backdropOrigin.y,
                            params = params,
                            mode = resolvedMode,
                            lens = lens,
                            press = press,
                            baseColor = backdropState.backdropBaseColor,
                        )
                        drawRect(color = resolvedMaterial.tint, size = size)
                    }
                } else {
                    renderer.render(
                        scope = this,
                        backdropLayer = backdropState.backdropLayer,
                        widthPx = w,
                        heightPx = h,
                        radiusPx = radiusPx,
                        positionInBackdropX = positionInWindow.x - backdropOrigin.x,
                        positionInBackdropY = positionInWindow.y - backdropOrigin.y,
                        params = params,
                        mode = resolvedMode,
                        lens = lens,
                        press = press,
                        baseColor = backdropState.backdropBaseColor,
                    )
                }
            }
            drawContent()
        }
}
