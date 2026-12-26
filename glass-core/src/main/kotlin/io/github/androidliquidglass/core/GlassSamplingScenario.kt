package io.github.androidliquidglass.core

/** Support level for sampling a specific kind of content through Liquid Glass. */
enum class SamplingSupportLevel {
    /** Sampled in real time with full refraction and blur. */
    SAMPLED,

    /** Sampled, but with platform or rendering caveats documented per scenario. */
    SAMPLED_WITH_LIMITS,

    /** Cross-window blur only (`WindowManager` blur-behind); NO refraction and not full Liquid Glass. */
    BLUR_ONLY,

    /** Cannot be sampled by the app's RenderNode backdrop layer. Never silently downgraded. */
    NOT_SAMPLED,
}

/**
 * Explicit capability matrix for background sampling. UI and diagnostics surfaces must consult
 * these levels instead of pretending unsupported scenarios produce refraction.
 */
enum class GlassSamplingScenario(
    val level: SamplingSupportLevel,
    val summaryZh: String,
    val summaryEn: String,
    val integrationNote: String,
) {
    ComposeContent(
        SamplingSupportLevel.SAMPLED,
        "可完整采样",
        "Fully sampled",
        "Place Compose content in GlassBackdrop's backdrop slot; overlays belong in content.",
    ),
    ScrollableLists(
        SamplingSupportLevel.SAMPLED,
        "可完整采样（随滚动实时更新）",
        "Fully sampled (updates during scroll)",
        "Use LazyColumn/Column verticalScroll inside backdrop; give lists bottom contentPadding equal to tab bar height + bottom margin + safe inset.",
    ),
    ImagesAndVectorArt(
        SamplingSupportLevel.SAMPLED,
        "可完整采样",
        "Fully sampled",
        "Compose Image / painterResource / vector drawables inside backdrop are recorded into the shared GraphicsLayer.",
    ),
    CanvasAndAnimations(
        SamplingSupportLevel.SAMPLED,
        "可完整采样",
        "Fully sampled",
        "Compose Canvas and infinite/finite draw animations inside backdrop re-record on draw invalidation.",
    ),
    TextureViewContent(
        SamplingSupportLevel.SAMPLED_WITH_LIMITS,
        "通常可采样（TextureView 绘制在应用窗口内）",
        "Usually sampled (drawn inside app window)",
        "For video/camera use TextureView-based output (e.g. Media3 PlayerView texture_view, CameraX ImplementationMode.COMPATIBLE); expect extra GPU composition cost.",
    ),
    WebViewContent(
        SamplingSupportLevel.SAMPLED_WITH_LIMITS,
        "网页 DOM/Canvas 通常可采样；内嵌 SurfaceView 视频不可采样",
        "DOM/canvas generally sampled; embedded SurfaceView video is not",
        "Standard WebView renders into the view display list, but hardware video overlays inside it use separate Surfaces.",
    ),
    SurfaceViewVideoOrCamera(
        SamplingSupportLevel.NOT_SAMPLED,
        "不可采样（独立 Surface 层，不在应用 RenderNode 中）",
        "Not sampled (separate SurfaceFlinger layer)",
        "SurfaceView, default VideoView, and CameraX PERFORMANCE PreviewView punch through the window. Switch to TextureView or place glass outside the SurfaceView area; library will not fake refraction.",
    ),
    CrossWindowPopupOrSystemDialog(
        SamplingSupportLevel.NOT_SAMPLED,
        "跨窗口背景不可采样（系统 Dialog/Popup 位于独立窗口）",
        "Underlying window not sampled (separate window)",
        "Use GlassDialog, GlassSheet and GlassMenu from this library: they render in GlassBackdrop's in-window overlay host and sample the real backdrop. For system Dialog windows use WindowManager blur-behind which is blur-only (not refraction).",
    ),
    AndroidWallpaperBehindWindow(
        SamplingSupportLevel.NOT_SAMPLED,
        "壁纸不可通过 RenderNode 采样",
        "Wallpaper behind app window not sampled via RenderNode",
        "App RenderNodes never contain the launcher wallpaper; WindowManager blur-behind only provides blur, not refraction.",
    ),
}
