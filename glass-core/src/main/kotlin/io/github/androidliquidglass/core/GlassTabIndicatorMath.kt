package io.github.androidliquidglass.core

import kotlin.math.roundToInt

/** Pure slot geometry and droplet lens math for the floating tab bar selection indicator. */
object GlassTabIndicatorMath {

    fun slotWidthPx(containerWidthPx: Float, itemCount: Int, innerPaddingPx: Float): Float {
        if (itemCount <= 0) return containerWidthPx
        val usable = (containerWidthPx - innerPaddingPx * 2f).coerceAtLeast(1f)
        return usable / itemCount
    }

    /** Center X (in container-local px) of a tab slot for a continuous [positionInSlots] value. */
    fun centerXForSlot(
        positionInSlots: Float,
        containerWidthPx: Float,
        itemCount: Int,
        innerPaddingPx: Float,
    ): Float {
        val slot = slotWidthPx(containerWidthPx, itemCount, innerPaddingPx)
        val maxSlot = (itemCount - 1).coerceAtLeast(0).toFloat()
        return innerPaddingPx + (positionInSlots.coerceIn(0f, maxSlot) + 0.5f) * slot
    }

    /** Maps a continuous slot position (may be fractional during scrubbing) to slot units. */
    fun continuousSlotPosition(
        pointerX: Float,
        containerWidthPx: Float,
        itemCount: Int,
        innerPaddingPx: Float,
    ): Float {
        if (itemCount <= 1) return 0f
        val slot = slotWidthPx(containerWidthPx, itemCount, innerPaddingPx)
        val raw = (pointerX - innerPaddingPx) / slot - 0.5f
        return raw.coerceIn(0f, (itemCount - 1).toFloat())
    }

    fun nearestIndex(pointerX: Float, containerWidthPx: Float, itemCount: Int, innerPaddingPx: Float): Int {
        if (itemCount <= 1) return 0
        val continuous = continuousSlotPosition(pointerX, containerWidthPx, itemCount, innerPaddingPx)
        return continuous.roundToInt().coerceIn(0, itemCount - 1)
    }

    /**
     * Builds selection lens uniforms including area-preserving droplet stretch and press thickening,
     * clamped so the lens never protrudes outside the parent capsule body.
     */
    fun selectionLens(
        centerX: Float,
        centerY: Float,
        bodyWidthPx: Float,
        bodyHeightPx: Float,
        baseHalfWidth: Float,
        baseHalfHeight: Float,
        stretch: Float,
        pressAmount: Float,
        boost: Float = 1.15f,
    ): GlassLensParams {
        val (sx, sy) = GlassLensGeometry.dropletScale(stretch)
        val pressWiden = 1f + 0.06f * pressAmount
        val pressFlatten = 1f - 0.04f * pressAmount
        val halfW = (baseHalfWidth * sx * pressWiden).coerceAtMost((bodyWidthPx * 0.5f - 2f).coerceAtLeast(1f))
        val halfH = (baseHalfHeight * sy * pressFlatten).coerceAtMost((bodyHeightPx * 0.5f - 2f).coerceAtLeast(1f))
        val clampedCenterX = centerX.coerceIn(halfW + 2f, (bodyWidthPx - halfW - 2f).coerceAtLeast(halfW + 2f))
        return GlassLensParams(
            enabled = true,
            centerX = clampedCenterX,
            centerY = centerY,
            halfWidth = halfW,
            halfHeight = halfH,
            radius = halfH,
            boost = boost + pressAmount * 0.25f + kotlin.math.abs(stretch) * 0.8f,
        )
    }
}
