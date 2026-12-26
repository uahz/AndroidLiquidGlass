package io.github.androidliquidglass.core

/**
 * Rendering modes for Liquid Glass surfaces.
 *
 * Only [Full] is full Liquid Glass. Other modes are explicit developer choices and are always
 * reported with [isFullLiquidGlass] = false so an app never labels plain blur as Liquid Glass.
 */
enum class GlassRenderMode(
    val isFullLiquidGlass: Boolean,
    val labelEn: String,
    val labelZh: String,
) {
    /** Background blur + edge-normal refraction + chromatic dispersion + lens lighting. */
    Full(
        isFullLiquidGlass = true,
        labelEn = "Full Liquid Glass (refraction + blur + dispersion)",
        labelZh = "完整液态玻璃（折射 + 背景模糊 + 色散 + 光照）",
    ),

    /** Real AGSL refraction and lighting without the RenderEffect background blur stage. */
    RefractionOnly(
        isFullLiquidGlass = false,
        labelEn = "Refraction only (no backdrop blur; not full Liquid Glass)",
        labelZh = "仅折射（无背景模糊，非完整液态玻璃）",
    ),

    /**
     * Explicit low-power fallback: RenderEffect blur + tint only, zero shader refraction.
     * Never used automatically; must be selected by the developer.
     */
    LowPowerBlur(
        isFullLiquidGlass = false,
        labelEn = "Low-power blur only (NO refraction; not Liquid Glass)",
        labelZh = "低功耗普通模糊（无折射，不是液态玻璃）",
    ),
}
