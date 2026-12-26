package io.github.androidliquidglass.core

import android.content.Context
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil

/** Canonical AGSL uniform names and arities; checked against the `.agsl` asset by unit tests. */
object GlassShaderContract {
    const val SHADER_ASSET_PATH = "shaders/liquid_glass.agsl"
    const val INPUT_SHADER_NAME = "backdrop"

    val floatUniformArities: Map<String, Int> = linkedMapOf(
        "uSize" to 2,
        "uRadius" to 1,
        "uPad" to 1,
        "uRefraction" to 1,
        "uLensDepth" to 1,
        "uDispersion" to 1,
        "uHighlight" to 1,
        "uInnerShadow" to 1,
        "uOuterShadow" to 1,
        "uTint" to 4,
        "uHighlightColor" to 4,
        "uAdaptive" to 1,
        "uSaturation" to 1,
        "uBrightness" to 1,
        "uDim" to 1,
        "uAlpha" to 1,
        "uPressPos" to 2,
        "uPressRadius" to 1,
        "uPressAmount" to 1,
        "uLensEnabled" to 1,
        "uLensCenter" to 2,
        "uLensHalfSize" to 2,
        "uLensRadius" to 1,
        "uLensBoost" to 1,
    )
}

/** Computes offscreen padding so neither refraction samples nor outer shadow clip at layer bounds. */
object GlassRenderPadding {
    fun paddingPx(
        refractionPx: Float,
        blurRadiusPx: Float,
        density: Float,
        renderMode: GlassRenderMode,
    ): Int {
        val blurTerm = if (renderMode == GlassRenderMode.LowPowerBlur) {
            blurRadiusPx.coerceAtLeast(1f) * 3f + 16f
        } else {
            blurRadiusPx * 2.5f
        }
        val refrTerm = if (renderMode == GlassRenderMode.LowPowerBlur) 0f else refractionPx * 1.9f + 20f
        val shadowTerm = density * 24f
        return ceil(maxOf(blurTerm, refrTerm, shadowTerm)).toInt().coerceAtLeast(24)
    }
}

/** Loads the bundled AGSL program once per process and compiles per-surface RuntimeShader instances. */
object GlassShaderCodeLoader {
    @Volatile
    private var cachedCode: String? = null

    fun load(context: Context): String {
        cachedCode?.let { return it }
        return synchronized(this) {
            cachedCode ?: context.applicationContext.assets
                .open(GlassShaderContract.SHADER_ASSET_PATH)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
                .also { cachedCode = it }
        }
    }
}

/**
 * Per-glass-surface GPU renderer.
 *
 * - Records backdrop once per frame into a shared [GraphicsLayer] (owned by GlassBackdrop).
 * - Each surface only rasterizes a padded local [GraphicsLayer] of its own bounds (never full-screen
 *   per component), applying AGSL refraction through [android.graphics.RenderEffect].
 * - Never calls `setInputShader` with bitmaps and never performs GPU->CPU pixel copies.
 */
class GlassSurfaceRenderer(
    context: Context,
    private val glassLayer: GraphicsLayer,
) {
    private val appContext = context.applicationContext
    private var shaderInstance: RuntimeShader? = null
    private var initFailure: Throwable? = null

    private var cachedComposeEffect: androidx.compose.ui.graphics.RenderEffect? = null
    private var cachedEffectMode: GlassRenderMode? = null
    private var cachedEffectBlurPx: Float = -1f

    val shaderErrorMessage: String?
        get() {
            ensureShader()
            val failure = initFailure ?: return null
            return failure.message ?: "${failure.javaClass.simpleName} (shader compilation failed)"
        }

    val isShaderAvailable: Boolean
        get() = ensureShader() != null

    /** Compiles the AGSL program once if needed and returns a non-null error message on failure. */
    fun preflightShader(): String? {
        ensureShader()
        return shaderErrorMessage
    }

    private fun ensureShader(): RuntimeShader? {
        initFailure?.let { return null }
        shaderInstance?.let { return it }
        return try {
            RuntimeShader(GlassShaderCodeLoader.load(appContext)).also { shaderInstance = it }
        } catch (t: Throwable) {
            android.util.Log.e(
                "GlassSurfaceRenderer",
                "AGSL shader compilation failed; rendering passthrough fallback (NOT Liquid Glass)",
                t,
            )
            initFailure = t
            null
        }
    }

    fun render(
        scope: DrawScope,
        backdropLayer: GraphicsLayer,
        widthPx: Int,
        heightPx: Int,
        radiusPx: Float,
        positionInBackdropX: Float,
        positionInBackdropY: Float,
        params: GlassRenderParams,
        mode: GlassRenderMode,
        lens: GlassLensParams = GlassLensParams.Disabled,
        press: GlassPressParams = GlassPressParams.Idle,
        baseColor: Color? = null,
    ) {
        if (widthPx <= 0 || heightPx <= 0 || backdropLayer.isReleased || glassLayer.isReleased) {
            return
        }
        val density = scope.density
        val padPx = GlassRenderPadding.paddingPx(
            refractionPx = params.refractionPx,
            blurRadiusPx = params.blurRadiusPx,
            density = density,
            renderMode = mode,
        )
        val paddedWidth = widthPx + padPx * 2
        val paddedHeight = heightPx + padPx * 2
        val paddedSize = IntSize(paddedWidth, paddedHeight)

        glassLayer.topLeft = IntOffset.Zero

        when (mode) {
            GlassRenderMode.LowPowerBlur -> {
                // Explicit blur-only path: no RuntimeShader and no refraction whatsoever.
                glassLayer.record(
                    density = scope,
                    layoutDirection = scope.layoutDirection,
                    size = paddedSize,
                ) {
                    withTransform({
                        translate(left = padPx - positionInBackdropX, top = padPx - positionInBackdropY)
                    }) {
                        drawLayer(backdropLayer)
                    }
                }
                val blurPx = params.blurRadiusPx.coerceAtLeast(0.5f)
                val effect = obtainCachedEffect(mode, blurPx) {
                    android.graphics.RenderEffect
                        .createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                        .asComposeRenderEffect()
                }
                glassLayer.renderEffect = effect
            }

            GlassRenderMode.Full, GlassRenderMode.RefractionOnly -> {
                val shader = ensureShader()
                if (shader == null) {
                    // Explicit failure path: do NOT silently pretend blur-only is Liquid Glass.
                    // Caller can inspect shaderErrorMessage; render transparent unblurred backdrop region.
                    glassLayer.renderEffect = null
                    glassLayer.record(
                        density = scope,
                        layoutDirection = scope.layoutDirection,
                        size = paddedSize,
                    ) {
                        withTransform({
                            translate(left = padPx - positionInBackdropX, top = padPx - positionInBackdropY)
                        }) {
                            drawLayer(backdropLayer)
                        }
                    }
                } else {
                    applyUniforms(
                        shader = shader,
                        params = params,
                        padPx = padPx,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        radiusPx = radiusPx,
                        lens = lens,
                        press = press,
                    )
                    glassLayer.record(
                        density = scope,
                        layoutDirection = scope.layoutDirection,
                        size = paddedSize,
                    ) {
                        if (baseColor != null) {
                            drawRect(
                                color = baseColor,
                                topLeft = Offset.Zero,
                                size = Size(paddedWidth.toFloat(), paddedHeight.toFloat()),
                            )
                        }
                        withTransform({
                            translate(left = padPx - positionInBackdropX, top = padPx - positionInBackdropY)
                        }) {
                            drawLayer(backdropLayer)
                        }
                    }

                    // Reuse the RenderEffect chain and RuntimeShader instance across frames: uniforms
                    // are updated in-place above, avoiding per-frame shader pipeline recompilation.
                    val useBlur = mode == GlassRenderMode.Full && params.blurRadiusPx >= 0.5f
                    val effect = obtainCachedEffect(mode, if (useBlur) params.blurRadiusPx else 0f) {
                        val shaderEffect = android.graphics.RenderEffect.createRuntimeShaderEffect(
                            shader,
                            GlassShaderContract.INPUT_SHADER_NAME,
                        )
                        val androidEffect = if (useBlur) {
                            val blurEffect = android.graphics.RenderEffect.createBlurEffect(
                                params.blurRadiusPx,
                                params.blurRadiusPx,
                                Shader.TileMode.CLAMP,
                            )
                            android.graphics.RenderEffect.createChainEffect(shaderEffect, blurEffect)
                        } else {
                            shaderEffect
                        }
                        androidEffect.asComposeRenderEffect()
                    }
                    glassLayer.renderEffect = effect
                }
            }
        }

        scope.withTransform({
            translate(left = -padPx.toFloat(), top = -padPx.toFloat())
        }) {
            drawLayer(glassLayer)
        }
    }

    private fun obtainCachedEffect(
        mode: GlassRenderMode,
        blurPx: Float,
        factory: () -> androidx.compose.ui.graphics.RenderEffect,
    ): androidx.compose.ui.graphics.RenderEffect {
        val cached = cachedComposeEffect
        if (cached != null && cachedEffectMode == mode && cachedEffectBlurPx == blurPx) {
            return cached
        }
        return factory().also {
            cachedComposeEffect = it
            cachedEffectMode = mode
            cachedEffectBlurPx = blurPx
        }
    }

    private fun applyUniforms(
        shader: RuntimeShader,
        params: GlassRenderParams,
        padPx: Int,
        widthPx: Int,
        heightPx: Int,
        radiusPx: Float,
        lens: GlassLensParams,
        press: GlassPressParams,
    ) {
        shader.setFloatUniform("uSize", widthPx.toFloat(), heightPx.toFloat())
        shader.setFloatUniform("uRadius", radiusPx)
        shader.setFloatUniform("uPad", padPx.toFloat())
        shader.setFloatUniform("uRefraction", params.refractionPx)
        shader.setFloatUniform("uLensDepth", params.lensDepthPx)
        shader.setFloatUniform("uDispersion", params.dispersionPx)
        shader.setFloatUniform("uHighlight", params.highlight)
        shader.setFloatUniform("uInnerShadow", params.innerShadow)
        shader.setFloatUniform("uOuterShadow", params.outerShadow)
        shader.setFloatUniform("uTint", params.tintRed, params.tintGreen, params.tintBlue, params.tintAlpha)
        shader.setFloatUniform(
            "uHighlightColor",
            params.highlightRed,
            params.highlightGreen,
            params.highlightBlue,
            params.highlightAlpha,
        )
        shader.setFloatUniform("uAdaptive", params.adaptive)
        shader.setFloatUniform("uSaturation", params.saturation)
        shader.setFloatUniform("uBrightness", params.brightness)
        shader.setFloatUniform("uDim", params.dim)
        shader.setFloatUniform("uAlpha", params.alpha)
        shader.setFloatUniform("uPressPos", press.x, press.y)
        shader.setFloatUniform("uPressRadius", press.radiusPx)
        shader.setFloatUniform("uPressAmount", press.amount)
        shader.setFloatUniform("uLensEnabled", if (lens.enabled) 1f else 0f)
        shader.setFloatUniform("uLensCenter", lens.centerX, lens.centerY)
        shader.setFloatUniform("uLensHalfSize", lens.halfWidth, lens.halfHeight)
        shader.setFloatUniform("uLensRadius", lens.radius)
        shader.setFloatUniform("uLensBoost", lens.boost)
    }
}
