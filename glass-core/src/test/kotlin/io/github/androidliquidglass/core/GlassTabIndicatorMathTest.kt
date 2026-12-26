package io.github.androidliquidglass.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTabIndicatorMathTest {

    @Test
    fun slotWidthDividesUsableWidthAfterInnerPadding() {
        val slot = GlassTabIndicatorMath.slotWidthPx(containerWidthPx = 320f, itemCount = 4, innerPaddingPx = 10f)
        assertEquals(75f, slot, 0.001f)
    }

    @Test
    fun centerForSlotIsCenteredAtSlotMidpoints() {
        val c0 = GlassTabIndicatorMath.centerXForSlot(0f, 320f, 4, 10f)
        val c3 = GlassTabIndicatorMath.centerXForSlot(3f, 320f, 4, 10f)
        assertEquals(10f + 0.5f * 75f, c0, 0.001f)
        assertEquals(10f + 3.5f * 75f, c3, 0.001f)
        val half = GlassTabIndicatorMath.centerXForSlot(0.5f, 320f, 4, 10f)
        assertEquals((c0 + GlassTabIndicatorMath.centerXForSlot(1f, 320f, 4, 10f)) * 0.5f, half, 0.001f)
    }

    @Test
    fun continuousSlotAndNearestIndexRoundTrip() {
        for (index in 0 until 5) {
            val cx = GlassTabIndicatorMath.centerXForSlot(index.toFloat(), 400f, 5, 12f)
            val continuous = GlassTabIndicatorMath.continuousSlotPosition(cx, 400f, 5, 12f)
            assertEquals(index.toFloat(), continuous, 0.0001f)
            assertEquals(index, GlassTabIndicatorMath.nearestIndex(cx, 400f, 5, 12f))
        }
    }

    @Test
    fun continuousSlotClampsAtEnds() {
        assertEquals(0f, GlassTabIndicatorMath.continuousSlotPosition(-500f, 320f, 4, 10f), 0.0001f)
        assertEquals(3f, GlassTabIndicatorMath.continuousSlotPosition(2000f, 320f, 4, 10f), 0.0001f)
        assertEquals(0f, GlassTabIndicatorMath.continuousSlotPosition(10f, 320f, 1, 10f), 0.0001f)
    }

    @Test
    fun selectionLensStaysInsideCapsuleAndEnablesLens() {
        val lens = GlassTabIndicatorMath.selectionLens(
            centerX = 2f, // deliberately outside to test clamping
            centerY = 32f,
            bodyWidthPx = 300f,
            bodyHeightPx = 64f,
            baseHalfWidth = 32f,
            baseHalfHeight = 26f,
            stretch = 0.35f,
            pressAmount = 1f,
        )
        assertTrue(lens.enabled)
        assertTrue(lens.halfWidth > 0f)
        assertTrue(lens.halfHeight > 0f)
        assertTrue(lens.centerX - lens.halfWidth >= 0f)
        assertTrue(lens.centerX + lens.halfWidth <= 300f)
        assertTrue(lens.radius <= minOf(lens.halfWidth, lens.halfHeight) + 0.01f)
        assertTrue(lens.boost > 1f)
    }

    @Test
    fun velocityStretchIsBoundedAndSigned() {
        assertTrue(GlassLensGeometry.velocityStretch(3000f) > 0f)
        assertTrue(GlassLensGeometry.velocityStretch(-3000f) < 0f)
        assertEquals(GlassLensGeometry.velocityStretch(50_000f), 0.24f, 0.0001f)
        assertEquals(GlassLensGeometry.velocityStretch(-50_000f), -0.24f, 0.0001f)
    }

    @Test
    fun renderModesClearlyFlagFullGlassVsNonGlass() {
        assertTrue(GlassRenderMode.Full.isFullLiquidGlass)
        assertFalse(GlassRenderMode.RefractionOnly.isFullLiquidGlass)
        assertFalse(GlassRenderMode.LowPowerBlur.isFullLiquidGlass)
        assertTrue(GlassRenderMode.LowPowerBlur.labelZh.contains("不是液态玻璃"))
        assertTrue(GlassRenderMode.LowPowerBlur.labelEn.contains("NO refraction"))
    }
}
