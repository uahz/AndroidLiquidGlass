package io.github.androidliquidglass.core

/**
 * Pure geometry and liquid deformation helpers. Kept free of Android UI types so every formula
 * is directly unit-testable on the JVM.
 */
object GlassLensGeometry {

    /**
     * Signed distance to a rounded rectangle centered at the origin. Negative inside, positive outside.
     * Corners are exact circles for [radius] in `0..min(halfWidth, halfHeight)`.
     */
    fun roundedRectSdf(x: Float, y: Float, halfWidth: Float, halfHeight: Float, radius: Float): Float {
        val r = radius.coerceIn(0f, minOf(halfWidth, halfHeight))
        val qx = kotlin.math.abs(x) - halfWidth + r
        val qy = kotlin.math.abs(y) - halfHeight + r
        val outside = kotlin.math.hypot(maxOf(qx, 0f), maxOf(qy, 0f))
        val inside = minOf(maxOf(qx, qy), 0f)
        return outside + inside - r
    }

    /**
     * Area-preserving stretch from horizontal velocity: `scaleX * scaleY == 1`.
     * Models an incompressible liquid droplet stretching along its motion axis.
     */
    fun velocityStretch(velocityPxPerSecond: Float, maxStretch: Float = 0.24f): Float {
        val normalized = (velocityPxPerSecond / 5200f).coerceIn(-1.5f, 1.5f)
        return (normalized * maxStretch).coerceIn(-maxStretch, maxStretch)
    }

    /** Returns `(scaleX, scaleY)` preserving 2D area for a horizontal droplet stretch. */
    fun dropletScale(stretch: Float): Pair<Float, Float> {
        val safe = stretch.coerceIn(-0.3f, 0.35f)
        val sx = (1f + safe).coerceAtLeast(0.5f)
        val sy = 1f / sx
        return sx to sy
    }

    /** Press squash factor for a surface; bounded so touch targets remain usable. */
    fun pressSquash(pressAmount: Float): Float = 1f - 0.045f * pressAmount.coerceIn(0f, 1f)

    /** Relative luminance (sRGB weights) used by adaptive contrast helpers and tests. */
    fun relativeLuminance(r: Float, g: Float, b: Float): Float =
        0.2126f * r.coerceIn(0f, 1f) + 0.7152f * g.coerceIn(0f, 1f) + 0.0722f * b.coerceIn(0f, 1f)

    /** Clamps a rounded-rect half-size so its radius never exceeds half of a side. */
    fun clampCornerRadius(halfWidth: Float, halfHeight: Float, radius: Float): Float =
        radius.coerceIn(0f, minOf(halfWidth, halfHeight).coerceAtLeast(0f))
}
