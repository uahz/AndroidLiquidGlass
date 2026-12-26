package io.github.androidliquidglass.core

/**
 * Pixel-space parameters consumed by the AGSL shader. Higher-level Dp/Color values are converted
 * in `glass-compose` so this class remains JVM-testable and density-explicit.
 */
data class GlassRenderParams(
    val refractionPx: Float,
    val lensDepthPx: Float,
    val dispersionPx: Float,
    val highlight: Float,
    val innerShadow: Float,
    val outerShadow: Float,
    val blurRadiusPx: Float,
    val tintRed: Float,
    val tintGreen: Float,
    val tintBlue: Float,
    val tintAlpha: Float,
    val highlightRed: Float = 1f,
    val highlightGreen: Float = 1f,
    val highlightBlue: Float = 1f,
    val highlightAlpha: Float = 1f,
    val adaptive: Float = 0.65f,
    val saturation: Float = 1.16f,
    val brightness: Float = 0.015f,
    val dim: Float = 0f,
    val alpha: Float = 1f,
) {
    init {
        require(refractionPx >= 0f) { "refractionPx must be >= 0" }
        require(lensDepthPx > 0f) { "lensDepthPx must be > 0" }
        require(dispersionPx >= 0f) { "dispersionPx must be >= 0" }
        require(blurRadiusPx >= 0f) { "blurRadiusPx must be >= 0" }
        require(alpha in 0f..1f) { "alpha must be in 0..1" }
        require(dim in 0f..1f) { "dim must be in 0..1" }
    }
}

/** Geometry of an optional secondary selection lens drawn in the same shader pass (e.g. tab pill). */
data class GlassLensParams(
    val enabled: Boolean = false,
    val centerX: Float = 0f,
    val centerY: Float = 0f,
    val halfWidth: Float = 0f,
    val halfHeight: Float = 0f,
    val radius: Float = 0f,
    val boost: Float = 1f,
) {
    companion object {
        val Disabled = GlassLensParams()
    }
}

/** Touch-driven local lens and lighting parameters in unpadded body-local pixel coordinates. */
data class GlassPressParams(
    val x: Float = 0f,
    val y: Float = 0f,
    val radiusPx: Float = 80f,
    val amount: Float = 0f,
) {
    companion object {
        val Idle = GlassPressParams()
    }
}
