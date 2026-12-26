package io.github.androidliquidglass.core

import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassLensGeometryTest {

    @Test
    fun capsuleSdfSignAndDistanceAreCorrect() {
        // Horizontal capsule halfWidth=60, halfHeight=20, radius=20
        assertEquals(-20f, GlassLensGeometry.roundedRectSdf(0f, 0f, 60f, 20f, 20f), 1e-4f)
        assertEquals(0f, GlassLensGeometry.roundedRectSdf(60f, 0f, 60f, 20f, 20f), 1e-4f)
        assertEquals(0f, GlassLensGeometry.roundedRectSdf(0f, 20f, 60f, 20f, 20f), 1e-4f)
        assertEquals(5f, GlassLensGeometry.roundedRectSdf(65f, 0f, 60f, 20f, 20f), 1e-4f)

        // 45-degree outside corner of square rounded box b=(10,10), r=2 -> corner center at (8,8)
        val dCorner = GlassLensGeometry.roundedRectSdf(11f, 11f, 10f, 10f, 2f)
        assertEquals(sqrt(2f) * 3f - 2f, dCorner, 1e-4f)
    }

    @Test
    fun dropletStretchConservesAreaAcrossRange() {
        for (stretch in listOf(-0.35f, -0.2f, 0f, 0.12f, 0.3f)) {
            val (sx, sy) = GlassLensGeometry.dropletScale(stretch)
            assertEquals(1f, sx * sy, 1e-5f)
            if (stretch > 0f) {
                assertTrue(sx > 1f)
                assertTrue(sy < 1f)
            }
        }
    }

    @Test
    fun velocityStretchIsSymmetricBoundedAndZeroAtRest() {
        assertEquals(0f, GlassLensGeometry.velocityStretch(0f), 1e-6f)
        val forward = GlassLensGeometry.velocityStretch(2000f)
        val backward = GlassLensGeometry.velocityStretch(-2000f)
        assertEquals(-forward, backward, 1e-6f)
        assertEquals(0.24f, GlassLensGeometry.velocityStretch(1_000_000f), 1e-6f)
        assertEquals(-0.24f, GlassLensGeometry.velocityStretch(-1_000_000f), 1e-6f)
    }

    @Test
    fun luminanceAndCornerClamping() {
        assertEquals(1f, GlassLensGeometry.relativeLuminance(1f, 1f, 1f), 1e-5f)
        assertEquals(0f, GlassLensGeometry.relativeLuminance(0f, 0f, 0f), 1e-5f)
        assertEquals(20f, GlassLensGeometry.clampCornerRadius(40f, 20f, 999f), 1e-5f)
    }
}

class GlassRenderCorePolicyTest {

    @Test
    fun onlyFullModeIsReportedAsFullLiquidGlass() {
        assertTrue(GlassRenderMode.Full.isFullLiquidGlass)
        assertFalse(GlassRenderMode.RefractionOnly.isFullLiquidGlass)
        assertFalse(GlassRenderMode.LowPowerBlur.isFullLiquidGlass)
    }

    @Test
    fun offscreenLayerIsBoundedToLocalGlassBoundsNotFullScreen() {
        // Tab bar 360dp x 64dp on a 1080x2400 screen at density 2.625.
        val density = 2.625f
        val pad = GlassRenderPadding.paddingPx(
            refractionPx = 14f * density,
            blurRadiusPx = 8f * density,
            density = density,
            renderMode = GlassRenderMode.Full,
        )
        val glassW = 360 * density + pad * 2
        val glassH = 64 * density + pad * 2
        val glassArea = glassW * glassH
        val screenArea = 1080f * 2400f
        assertTrue("Glass offscreen area must be small and local", glassArea / screenArea < 0.25f)
        assertTrue(pad >= 14f * density * 1.5f)
    }

    @Test
    fun invalidParamsAreRejectedEarly() {
        assertThrows(IllegalArgumentException::class.java) {
            GlassRenderParams(
                refractionPx = -1f, lensDepthPx = 10f, dispersionPx = 0f, highlight = 1f,
                innerShadow = 1f, outerShadow = 1f, blurRadiusPx = 4f,
                tintRed = 1f, tintGreen = 1f, tintBlue = 1f, tintAlpha = 0.1f,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            GlassRenderParams(
                refractionPx = 10f, lensDepthPx = 0f, dispersionPx = 0f, highlight = 1f,
                innerShadow = 1f, outerShadow = 1f, blurRadiusPx = 4f,
                tintRed = 1f, tintGreen = 1f, tintBlue = 1f, tintAlpha = 0.1f,
            )
        }
    }

    @Test
    fun unsupportedScenariosAreExplicitlyNotSampled() {
        assertEquals(
            SamplingSupportLevel.NOT_SAMPLED,
            GlassSamplingScenario.SurfaceViewVideoOrCamera.level,
        )
        assertEquals(
            SamplingSupportLevel.NOT_SAMPLED,
            GlassSamplingScenario.CrossWindowPopupOrSystemDialog.level,
        )
        assertEquals(SamplingSupportLevel.SAMPLED, GlassSamplingScenario.ComposeContent.level)
        assertEquals(SamplingSupportLevel.SAMPLED, GlassSamplingScenario.ScrollableLists.level)
    }
}
