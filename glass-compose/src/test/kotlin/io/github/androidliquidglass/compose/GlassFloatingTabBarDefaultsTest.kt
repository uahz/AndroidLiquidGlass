package io.github.androidliquidglass.compose

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.androidliquidglass.compose.components.tabbar.GlassFloatingTabBarDefaults
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LiquidGlassThemeDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassFloatingTabBarDefaultsTest {

    @Test
    fun floatingBarHasVisibleHorizontalAndBottomSpacing() {
        assertTrue(GlassFloatingTabBarDefaults.HorizontalMargin >= 16.dp)
        assertTrue(GlassFloatingTabBarDefaults.BottomMargin >= 8.dp)
        assertEquals("glass_floating_tab_bar", GlassFloatingTabBarDefaults.CapsuleTestTag)
        assertEquals("glass_tab_2", GlassFloatingTabBarDefaults.tabTestTag(2))
    }

    @Test
    fun listBottomPaddingClearsCapsuleBottomMarginAndGestureInset() {
        val inset = 24.dp
        val bottom = GlassFloatingTabBarDefaults.listBottomPadding(bottomInset = inset)
        assertTrue(bottom > GlassFloatingTabBarDefaults.Height + GlassFloatingTabBarDefaults.BottomMargin + inset)
    }

    @Test
    fun materialTunedOverridePreservesUnchangedFields() {
        val base = LiquidGlassThemeDefaults.material(darkTheme = false)
        val tuned = base.tuned(refraction = 24.dp, tint = Color.Blue.copy(alpha = 0.2f))
        assertEquals(24.dp, tuned.refraction)
        assertEquals(base.lensDepth, tuned.lensDepth)
        assertEquals(base.blurRadius, tuned.blurRadius)
        assertEquals(0.2f, tuned.tint.alpha, 0.001f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeRefractionRejected() {
        GlassMaterialSpec(refraction = (-1).dp)
    }
}
