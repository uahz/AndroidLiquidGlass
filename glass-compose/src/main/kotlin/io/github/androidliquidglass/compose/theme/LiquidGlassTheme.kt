package io.github.androidliquidglass.compose.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.androidliquidglass.core.GlassRenderMode

/** Developer-facing material parameters in Dp/Color; converted to px once inside the draw pass. */
@Immutable
data class GlassMaterialSpec(
    val refraction: Dp = 14.dp,
    val lensDepth: Dp = 22.dp,
    val blurRadius: Dp = 6.dp,
    val dispersion: Dp = 1.1.dp,
    val highlightIntensity: Float = 0.9f,
    val innerShadowIntensity: Float = 0.55f,
    val outerShadowIntensity: Float = 0.85f,
    /** Includes alpha: alpha is the base transmission tint opacity. */
    val tint: Color = Color.White.copy(alpha = 0.16f),
    /** Specular light color; alpha scales light brightness. */
    val highlightColor: Color = Color.White,
    /** Adapts tint opacity to sampled backdrop luminance (0..1). */
    val adaptiveContrast: Float = 0.65f,
    val saturation: Float = 1.16f,
    val brightness: Float = 0.015f,
) {
    init {
        require(refraction >= 0.dp) { "refraction must be >= 0.dp" }
        require(lensDepth > 0.dp) { "lensDepth must be > 0.dp" }
        require(blurRadius >= 0.dp) { "blurRadius must be >= 0.dp" }
        require(dispersion >= 0.dp) { "dispersion must be >= 0.dp" }
        require(adaptiveContrast in 0f..1f) { "adaptiveContrast must be in 0..1" }
    }

    /** Returns a copy for per-component material overrides. */
    fun tuned(
        refraction: Dp = this.refraction,
        lensDepth: Dp = this.lensDepth,
        blurRadius: Dp = this.blurRadius,
        dispersion: Dp = this.dispersion,
        highlightIntensity: Float = this.highlightIntensity,
        innerShadowIntensity: Float = this.innerShadowIntensity,
        outerShadowIntensity: Float = this.outerShadowIntensity,
        tint: Color = this.tint,
        highlightColor: Color = this.highlightColor,
        adaptiveContrast: Float = this.adaptiveContrast,
        saturation: Float = this.saturation,
        brightness: Float = this.brightness,
    ): GlassMaterialSpec = copy(
        refraction = refraction,
        lensDepth = lensDepth,
        blurRadius = blurRadius,
        dispersion = dispersion,
        highlightIntensity = highlightIntensity,
        innerShadowIntensity = innerShadowIntensity,
        outerShadowIntensity = outerShadowIntensity,
        tint = tint,
        highlightColor = highlightColor,
        adaptiveContrast = adaptiveContrast,
        saturation = saturation,
        brightness = brightness,
    )
}

@Immutable
data class LiquidGlassMotionSpec(
    val selectionDampingRatio: Float = 0.72f,
    val selectionStiffness: Float = 420f,
    val pressDampingRatio: Float = 0.62f,
    val pressStiffness: Float = 760f,
    /** Disables bouncy overshoot and continuous light motion when true or system reduce-motion is on. */
    val reduceMotion: Boolean = false,
)

@Immutable
data class LiquidGlassContentColors(
    val selectedAccent: Color,
    val unselectedContent: Color,
    val primaryContent: Color,
    val secondaryContent: Color,
    val surfaceContentForBackdrop: Color,
    val backdropBaseColor: Color,
)

object LiquidGlassThemeDefaults {

    fun material(darkTheme: Boolean): GlassMaterialSpec = if (darkTheme) {
        GlassMaterialSpec(
            refraction = 14.dp,
            lensDepth = 22.dp,
            blurRadius = 6.dp,
            dispersion = 1.1.dp,
            highlightIntensity = 0.78f,
            innerShadowIntensity = 0.45f,
            outerShadowIntensity = 0.9f,
            tint = Color(0xFF14161C).copy(alpha = 0.22f),
            highlightColor = Color(0xFFFFF7EE),
            adaptiveContrast = 0.6f,
            saturation = 1.2f,
            brightness = 0.01f,
        )
    } else {
        GlassMaterialSpec(
            refraction = 14.dp,
            lensDepth = 22.dp,
            blurRadius = 6.dp,
            dispersion = 1.1.dp,
            highlightIntensity = 0.95f,
            innerShadowIntensity = 0.5f,
            outerShadowIntensity = 0.85f,
            tint = Color(0xFFFFFFFF).copy(alpha = 0.15f),
            highlightColor = Color.White,
            adaptiveContrast = 0.65f,
            saturation = 1.16f,
            brightness = 0.018f,
        )
    }

    fun contentColors(darkTheme: Boolean): LiquidGlassContentColors = if (darkTheme) {
        LiquidGlassContentColors(
            selectedAccent = Color(0xFF64B5FF),
            unselectedContent = Color(0xEBFFFFFF),
            primaryContent = Color(0xFFF5F7FA),
            secondaryContent = Color(0xB8FFFFFF),
            surfaceContentForBackdrop = Color(0xFFF5F7FA),
            backdropBaseColor = Color(0xFF0F1117),
        )
    } else {
        LiquidGlassContentColors(
            selectedAccent = Color(0xFF007AFF),
            unselectedContent = Color(0xFF2D3138),
            primaryContent = Color(0xFF111418),
            secondaryContent = Color(0xFF4B525B),
            surfaceContentForBackdrop = Color(0xFF111418),
            backdropBaseColor = Color(0xFFF6F7F9),
        )
    }

    fun config(
        darkTheme: Boolean,
        material: GlassMaterialSpec = material(darkTheme),
        renderMode: GlassRenderMode = GlassRenderMode.Full,
        motion: LiquidGlassMotionSpec = LiquidGlassMotionSpec(),
        contentColors: LiquidGlassContentColors = contentColors(darkTheme),
    ): LiquidGlassThemeConfig = LiquidGlassThemeConfig(
        isDark = darkTheme,
        material = material,
        renderMode = renderMode,
        motion = motion,
        colors = contentColors,
    )
}

@Immutable
data class LiquidGlassThemeConfig(
    val isDark: Boolean,
    val material: GlassMaterialSpec,
    val renderMode: GlassRenderMode,
    val motion: LiquidGlassMotionSpec,
    val colors: LiquidGlassContentColors,
    val highContrast: Boolean = false,
)

val LocalLiquidGlassTheme = compositionLocalOf<LiquidGlassThemeConfig> {
    LiquidGlassThemeDefaults.config(darkTheme = false)
}

/**
 * Root theme provider for AndroidLiquidGlass. Configure once at the app root, then override on any
 * individual component through its `material`, `renderMode` or `shape` parameters.
 *
 * Also supplies a harmonized Material3 color scheme for non-glass Material widgets. Note: a theme
 * cannot turn Material `NavigationBar` or third-party widgets into refractive Liquid Glass; use the
 * explicit `Glass*` components for glass rendering.
 */
@Composable
fun LiquidGlassTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    material: GlassMaterialSpec = LiquidGlassThemeDefaults.material(darkTheme),
    renderMode: GlassRenderMode = GlassRenderMode.Full,
    motion: LiquidGlassMotionSpec = LiquidGlassMotionSpec(),
    contentColors: LiquidGlassContentColors = LiquidGlassThemeDefaults.contentColors(darkTheme),
    highContrast: Boolean = false,
    content: @Composable () -> Unit,
) {
    val config = LiquidGlassThemeConfig(
        isDark = darkTheme,
        material = material,
        renderMode = renderMode,
        motion = motion,
        colors = contentColors,
        highContrast = highContrast,
    )
    val accent = contentColors.selectedAccent
    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = accent,
            background = contentColors.backdropBaseColor,
            surface = contentColors.backdropBaseColor,
            onPrimary = Color.White,
            onBackground = contentColors.primaryContent,
            onSurface = contentColors.primaryContent,
        )
    } else {
        lightColorScheme(
            primary = accent,
            background = contentColors.backdropBaseColor,
            surface = contentColors.backdropBaseColor,
            onPrimary = Color.White,
            onBackground = contentColors.primaryContent,
            onSurface = contentColors.primaryContent,
        )
    }
    CompositionLocalProvider(LocalLiquidGlassTheme provides config) {
        MaterialTheme(colorScheme = materialScheme, content = content)
    }
}
