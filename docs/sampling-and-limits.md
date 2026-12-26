# Background Sampling, Capability Matrix, and Limits

> Language: **English** · [简体中文](zh-CN/sampling-and-limits.md)

AndroidLiquidGlass samples real, live background pixels drawn by your app. It never substitutes static translucent PNGs, pre-baked gradients, or fake refraction, and it never silently downgrades an unsupported scene into something that claims to be Liquid Glass. This document specifies **how** sampling works, **what** can and cannot be sampled, and the exact failure behavior.

---

## 1. How sampling works (RenderNode / `GraphicsLayer` + AGSL `RuntimeShader`)

### 1.1 Single shared backdrop recording

`GlassBackdrop` (`glass-compose/.../backdrop/GlassBackdrop.kt`) lays out three stacked layers in one Android window (`Box`):

1. **`backdrop` slot** (`clipToBounds`, fills bounds):
   - Records its draw pass **once per frame** into a single shared `GraphicsLayer` (`state.backdropLayer`, created by `rememberGraphicsLayer()`): `layer.record(size = size.toIntSize()) { drawContent() }` followed by `drawLayer(layer)` on screen.
   - Publishes diagnostics on `GlassBackdropState`: `lastBackdropRecordNanos` (CPU nanoseconds spent in that record+draw block, **not** GPU execution time), `backdropWidthPx`, `backdropHeightPx`, `backdropPositionInWindow`, and `windowToBackdrop(windowOffset)`.
   - Provides `LocalIsInsideGlassBackdropSlot = true` to its subtree (used by the non-recursion guard).
2. **`content` slot** (`Box(Modifier.fillMaxSize())` above `backdrop`):
   - Drawn normally, **never** recorded into `backdropLayer`. This structurally prevents glass surfaces from sampling themselves or other glass in `content`.
3. **Overlay host** (`RenderGlassOverlays(state.overlayHostInternal)`, topmost `Box` in the same window):
   - Hosts `GlassDialog`, `GlassSheet`, and `GlassMenu` **inside the same Android window**, above all of `content` (including `GlassFloatingTabBar`). Because they stay in the same window and same `GlassBackdrop` tree, they sample `backdropLayer` with true refraction instead of creating a separate `android.app.Dialog` or `Popup` window.

Consequence — what a glass surface actually refracts:
- A glass surface always samples pixels in the **`backdrop` slot** behind its window position (`positionInWindow - backdropPositionInWindow`, converted via `backdropState.backdropPositionInWindow`).
- It does **not** sample sibling widgets in `content` that sit below it (e.g., an opaque `Box` placed in `content` behind a `GlassButton`). If you want glass to refract a scrolling list, place that `LazyColumn`/`Column` in `backdrop = { ... }`, and place glass surfaces (Tab Bar, floating buttons, cards) in `content` above it. Scrollable pages in `content` that pass *behind* the floating TabBar do not get refracted by the TabBar unless they are in `backdrop`; they still pass visually behind the floating capsule with clean margins and no plate/scrim. (In `:demo`, the sampled scrolling text/art/Canvas scene lives in `backdrop` and animates continuously behind the capsule.)

### 1.2 Per-surface padded local layer (never full-screen per component)

Each `Modifier.liquidGlass(...)` surface (`LiquidGlassModifier.kt` + `GlassSurfaceRenderer.kt`) owns **one** local `GraphicsLayer` (`rememberGraphicsLayer()`, `ownLayer`) sized to its own bounds plus symmetric padding:

```kotlin
// GlassRenderPadding.paddingPx(refractionPx, blurRadiusPx, density, renderMode)
val blurTerm = if (renderMode == GlassRenderMode.LowPowerBlur) blurRadiusPx.coerceAtLeast(1f) * 3f + 16f else blurRadiusPx * 2.5f
val refrTerm = if (renderMode == GlassRenderMode.LowPowerBlur) 0f else refractionPx * 1.9f + 20f
val shadowTerm = density * 24f
val padPx = ceil(maxOf(blurTerm, refrTerm, shadowTerm)).toInt().coerceAtLeast(24)
```

- Local layer pixel size = `(widthPx + 2 * padPx, heightPx + 2 * padPx)`.
- Why padding is needed: edge refraction samples outside the surface rim, blur needs kernel margin, and the AGSL outer drop shadow is drawn outside the body SDF. Padding prevents sampling or shadow clipping at layer bounds.
- Recording step: `glassLayer.record(...)` draws an optional `backdropBaseColor` base rect, then `drawLayer(backdropLayer)` translated by `(padPx - positionInBackdropX, padPx - positionInBackdropY)`, so the slice of the shared backdrop under this component lands exactly under the component's body coordinates.
- Draw step: `drawLayer(glassLayer)` with translation `-padPx` so the padded layer's body region aligns with the composable's `0..widthPx, 0..heightPx` bounds, then `drawContent()` draws the composable's own children on top.
- **No full-screen offscreen layer per component** and **no GPU -> CPU pixel readback** in the rendering path (`GlassSurfaceRenderer` never uses `setInputShader` bitmaps or `PixelCopy`; `PixelCopy` exists only in androidTest helpers).

### 1.3 Render modes and RenderEffect chain

`GlassRenderMode` (`glass-core`):

| `GlassRenderMode` | `isFullLiquidGlass` | Pipeline in `GlassSurfaceRenderer.render` | Honesty requirement |
| --- | --- | --- | --- |
| `Full` | `true` | Records padded `ownLayer` from `backdropLayer`. Chains `RenderEffect.createChainEffect(shaderEffect, blurEffect)` (blur applied first, then AGSL `RuntimeShader` samples it via child shader `"backdrop"`) when `blurRadiusPx >= 0.5f`; otherwise `shaderEffect` alone. | Full Liquid Glass: edge-normal SDF refraction, droplet selection lens, dispersion, specular rim/sheen, inner/outer shadows, adaptive tint. |
| `RefractionOnly` | `false` | Records padded `ownLayer` from `backdropLayer`, applies `RenderEffect.createRuntimeShaderEffect(shader, "backdrop")` only (**no** blur stage). | **Not** full liquid glass (lacks backdrop blur stage). Useful for isolating refraction and lower blur cost. |
| `LowPowerBlur` | `false` | Records padded `ownLayer`, applies `RenderEffect.createBlurEffect(blurPx, blurPx, CLAMP)` (`blurPx >= 0.5f`), **no `RuntimeShader`**. `LiquidGlassModifier` wraps the draw in `clipPath(shapePath)` and draws `resolvedMaterial.tint` on top. | **Not** full liquid glass. Explicit opt-in only (`renderMode = GlassRenderMode.LowPowerBlur` or Demo Lab toggle). Never selected automatically. Never draws a full-width plate/band behind `GlassFloatingTabBar`. |

Caching and invalidation:
- `GlassShaderCodeLoader` loads `assets/shaders/liquid_glass.agsl` once per process (`@Volatile` cached string).
- Each `GlassSurfaceRenderer` creates one `RuntimeShader` and caches its Compose `RenderEffect` keyed by `(mode, blurPx)`. Per-frame parameter changes (`tint`, `refraction`, `lens*`, `press*`, `alpha`, etc.) are applied via `shader.setFloatUniform(...)` **in place**, without recompiling shader pipelines.
- `lensProvider`, `pressProvider`, and `alphaProvider` are invoked inside `drawWithContent` (draw phase only). Reading `Animatable` or gesture state there invalidates **draw only**, not composition or layout.
- Coordinates: `positionInWindow` is tracked via `Modifier.onGloballyPositioned` (`mutableStateOf` read inside `drawWithContent`, so position changes redraw without recomposing). `cornerRadius` comes from `cornerRadius` override or `Outline.Rounded.topLeftCornerRadius.x` (`CircleShape` resolves to `min(w, h)/2`; generic non-rounded `Outline.Generic` paths fall back to SDF `radius = 0f` in the body SDF, though `LowPowerBlur` still clips to the exact `Path`).

### 1.4 AGSL shader contract and authoring constraints

- Asset path: `GlassShaderContract.SHADER_ASSET_PATH = "shaders/liquid_glass.agsl"` (packaged in `glass-core` AAR assets and merged into consuming app assets).
- Child input shader name: `GlassShaderContract.INPUT_SHADER_NAME = "backdrop"` (`uniform shader backdrop;` sampled via `backdrop.eval(samplePos)`).
- Float uniform names and arities are declared in `GlassShaderContract.floatUniformArities` (24 entries: `uSize`..`uLensBoost`) and verified by JVM unit test `GlassShaderContractTest` and on-device `bundledAgslShader_compilesCleanlyOnDevice`.
- **AGSL syntax rule**: AGSL float literals must **not** carry C++ `f` suffixes. Write `0.12`, never `0.12f` (Android's AGSL compiler throws `IllegalArgumentException: error: ... expected ';', but found 'f'`). `GlassShaderContractTest.shaderUsesAgslFloatLiteralsWithoutCppSuffix` enforces this on the JVM.
- `main` returns premultiplied `half4` (`lit * a` plus premultiplied outer shadow behind `1 - a`).
- `GlassRenderPadding` vs `LowPowerBlur` clipping: `Full`/`RefractionOnly` antialiasing and outer shadow come from the shader (`coverage = 1 - smoothstep(-0.75, 0.75, d)` and Gaussian `shadowA` outside `d > 0`); `LowPowerBlur` uses `clipPath(shapePath)` so the blur never bleeds outside the shape as a rectangular halo.

---

## 2. Sampling capability matrix (`GlassSamplingScenario`)

Every entry of `GlassSamplingScenario` (`glass-core/.../GlassSamplingScenario.kt`) exposes:
- `level: SamplingSupportLevel` — one of `SAMPLED`, `SAMPLED_WITH_LIMITS`, `BLUR_ONLY`, `NOT_SAMPLED` (`BLUR_ONLY` is defined on the enum for cross-window `WindowManager` blur-behind, which provides blur but **no** refraction and is **not** full liquid glass; none of the 9 scenarios below maps to `BLUR_ONLY`).
- `summaryZh: String`, `summaryEn: String`, `integrationNote: String`.

| Scenario (`GlassSamplingScenario.*`) | `level` | Meaning (`summaryEn` / 中文) | Integration note & practical rule |
| --- | --- | --- | --- |
| `ComposeContent` | `SAMPLED` | Fully sampled / 可完整采样 | Place Compose content in `GlassBackdrop`'s `backdrop` slot; overlays belong in `content`. |
| `ScrollableLists` | `SAMPLED` | Fully sampled (updates during scroll) / 可完整采样（随滚动实时更新） | Use `LazyColumn` or `Column(Modifier.verticalScroll(...))` inside `backdrop`; give lists bottom `contentPadding` = tab bar height + bottom margin + safe inset (`GlassFloatingTabBarDefaults.rememberListContentPadding()`). Lists in `backdrop` must not contain `liquidGlass`. |
| `ImagesAndVectorArt` | `SAMPLED` | Fully sampled / 可完整采样 | Compose `Image` / `painterResource` / vector drawables inside `backdrop` are recorded into the shared `GraphicsLayer`. |
| `CanvasAndAnimations` | `SAMPLED` | Fully sampled / 可完整采样 | Compose `Canvas` and finite/infinite draw animations inside `backdrop` re-record on draw invalidation. Heavy full-screen animations still cost display-list re-record + GPU sampling each frame. |
| `TextureViewContent` | `SAMPLED_WITH_LIMITS` | Usually sampled (drawn inside app window) / 通常可采样（TextureView 绘制在应用窗口内） | For video/camera use TextureView-based output (Media3 `PlayerView` `surface_type = texture_view`, CameraX `ImplementationMode.COMPATIBLE`). TextureView buffers must be composited into the window's layer tree — expect extra GPU composition cost and verify on target OEM devices; library cannot guarantee zero dropped frames of the producer. |
| `WebViewContent` | `SAMPLED_WITH_LIMITS` | DOM/canvas generally sampled; embedded SurfaceView video is not / 网页 DOM/Canvas 通常可采样；内嵌 SurfaceView 视频不可采样 | Standard WebView renders into the view display list and is captured when placed in `backdrop` via `AndroidView`, but HTML5 `<video>` hardware overlays or `SurfaceView` plugins inside WebView use separate `Surface` layers and are **not** captured. |
| `SurfaceViewVideoOrCamera` | `NOT_SAMPLED` | Not sampled (separate SurfaceFlinger layer) / 不可采样（独立 Surface 层，不在应用 RenderNode 中） | `SurfaceView`, default `VideoView` (`VideoView` extends `SurfaceView`), and CameraX `PreviewView` in default `PERFORMANCE` mode punch through to a separate `SurfaceFlinger` layer. App `RenderNode` recording contains only the punch-through hole/transparent background. Switch to `TextureView` (`COMPATIBLE`) or position glass outside the `SurfaceView` area; the library **never fakes** refraction of video. |
| `CrossWindowPopupOrSystemDialog` | `NOT_SAMPLED` | Underlying window not sampled (separate window) / 跨窗口背景不可采样（系统 Dialog/Popup 位于独立窗口） | `android.app.Dialog`, `DialogFragment`, `PopupWindow`, Compose `Dialog`/`Popup` (which create separate windows/layers), and IME windows cannot be sampled by this window's `RenderNode`. Use this library's `GlassDialog`, `GlassSheet`, `GlassMenu` — they render in `GlassBackdrop`'s in-window overlay host and sample the real `backdrop`. For system dialog windows, `WindowManager` blur-behind (`FLAG_BLUR_BEHIND`) provides cross-window **blur only** (`BLUR_ONLY`), **not** refraction and **not** full Liquid Glass. |
| `AndroidWallpaperBehindWindow` | `NOT_SAMPLED` | Wallpaper behind app window not sampled via RenderNode / 壁纸不可通过 RenderNode 采样 | App `RenderNode`s never contain the launcher wallpaper behind the app window (even with translucent window backgrounds). `WindowManager` blur-behind or `WallpaperManager` drawable bitmaps do not give live RenderEffect refraction sampling of the compositor wallpaper. Do not claim wallpaper refraction. |

Additional non-sampled / boundary cases not separate enum rows:
- **Other foreground `content` widgets**: glass in `content` samples `backdrop` only, not sibling `content` nodes below it (see Section 1.1). Put the visual background in `backdrop`.
- **System UI outside the app window** (status bar content, navigation bar buttons, notification shade, permission dialogs): outside app window RenderNode; never sampled. `GlassTopBar` / `GlassFloatingTabBar` apply status/navigation bar insets to float cleanly beside them without drawing full-width plates.
- **Hardware bitmaps / protected (`FLAG_SECURE` / DRM `PROTECTED`) video surfaces**: protected video layers are excluded from screenshots and cannot be sampled by app shaders; TextureView with secure surfaces is subject to platform secure-buffer rules.

### Inspecting View hierarchies (`ViewSamplingInspector`)

In mixed Compose + Android View apps, check for uncapturable `SurfaceView`s before placing glass over an `AndroidView`:

```kotlin
object ViewSamplingInspector {
    fun inspect(root: View): ViewSamplingReport
}

data class ViewSamplingReport(
    val surfaceViewCount: Int,   // non-VideoView SurfaceViews + videoViewCount (VideoView is a SurfaceView)
    val textureViewCount: Int,   // TextureView instances
    val videoViewCount: Int,     // VideoView instances (counted here and included once in surfaceViewCount)
    val webViewCount: Int,       // WebView instances
) {
    val hasUncapturableSurface: Boolean get() = surfaceViewCount > 0
    val summaryZh: String               // e.g. "SurfaceView=1（不可采样）, TextureView=0（通常可采样）, VideoView=0（SurfaceView 子类，不可采样）, WebView=0"
}
```

Usage in Compose:

```kotlin
val view = LocalView.current
val report = remember(view) { ViewSamplingInspector.inspect(view) }
if (report.hasUncapturableSurface) {
    // SurfaceView/VideoView present: glass will NOT refract them. Switch to TextureView or move glass away.
}
```

Notes: traversal is synchronous on the calling thread (call on main thread after view attach, or pass a specific container `View`). It inspects view types structurally — it cannot know whether a `WebView` currently displays an HTML `<video>` overlay. Pure Compose apps typically report `SurfaceView=0, TextureView=0, VideoView=0, WebView=0` (the Demo's Lab page displays this live report).

---

## 3. Non-silent failure and strict integration contracts

AndroidLiquidGlass **throws or surfaces an explicit error** rather than drawing fake glass:

### 3.1 Missing `GlassBackdrop` -> `MissingGlassBackdropException`

- `Modifier.liquidGlass` calls `requireGlassBackdropState(LocalGlassBackdropState.current, "Modifier.liquidGlass")` during composition. If there is no `GlassBackdrop` ancestor, it throws `MissingGlassBackdropException` (`IllegalStateException` subclass) with message:
  `"Modifier.liquidGlass requires a GlassBackdrop ancestor to sample real background content. Wrap your screen root with GlassBackdrop(backdrop = { ... }) { ... }. AndroidLiquidGlass never silently falls back to a static translucent rectangle."`
- Every `Glass*` container/control built on `liquidGlass` (`GlassSurface`, `GlassButton`, `GlassTopBar`, `GlassCard`, `GlassFloatingTabBar`, `GlassTextField`, `GlassSwitch`, `GlassSlider`, `GlassFloatingToolbar`) inherits this requirement.
- `GlassDialog`, `GlassSheet`, `GlassMenu` call `GlassOverlayScaffold` -> `requireGlassBackdropState(...)` so they also throw `MissingGlassBackdropException` outside `GlassBackdrop`.
- Verified by instrumented test `liquidGlassWithoutBackdrop_throwsMissingGlassBackdropException`.

### 3.2 `liquidGlass` inside `backdrop` slot -> `IllegalStateException` (`"backdrop slot"`)

- `GlassBackdrop` sets `LocalIsInsideGlassBackdropSlot = true` inside its `backdrop` slot.
- If `Modifier.liquidGlass` is composed there, it immediately throws `IllegalStateException` with message containing `"backdrop slot"`:
  `"liquidGlass components cannot be placed inside GlassBackdrop's backdrop slot: that slot is recorded into the shared sampling layer and nesting glass there would recursively sample a layer currently being recorded. Place glass surfaces in GlassBackdrop's content slot (or use GlassDialog/GlassSheet/GlassMenu in the in-window overlay host)."`
- Why: recording a layer into itself while sampling from it is undefined/recursive and produces feedback artifacts. Moving glass into `content` or the overlay host solves it cleanly.
- Verified by instrumented test `liquidGlassInsideBackdropSlot_throwsNonRecursiveGuard` in `GlassRefractionAndComponentsInstrumentedTest`.

### 3.3 Unsupported scene (`NOT_SAMPLED` / `SAMPLED_WITH_LIMITS`)

- The library **does not** detect cross-window dialogs or wallpaper and swap in a fake static gradient; it simply cannot record pixels outside its `RenderNode` subtree. It is the integrator's responsibility to consult `GlassSamplingScenario` and `ViewSamplingInspector` (and place glass only over sampled content). The Demo Lab page lists all 9 scenarios and their levels explicitly.

### 3.4 AGSL shader compilation failure (explicit fallback, never silent)

`GlassSurfaceRenderer.ensureShader()` wraps `RuntimeShader(...)` creation in `try/catch (t: Throwable)`:

1. Logs a visible error to Logcat:
   - Tag: `GlassSurfaceRenderer`
   - Message: `"AGSL shader compilation failed; rendering passthrough fallback (NOT Liquid Glass)"` (plus full stack trace).
2. Caches `initFailure` so it does not repeatedly throw/recompile per frame.
3. Renders the local `ownLayer` with `glassLayer.renderEffect = null` — i.e. **unblurred passthrough** of the `backdropLayer` slice (no fake tint, no fake gradient, no fake blur pretending to be `Full`).
4. Reports the error string via:
   - `Modifier.liquidGlass(onShaderError = { message -> ... })`
   - `GlassBackdropState.shaderError` (`mutableStateOf`, non-null once failed) — visible to diagnostics UI.

`LowPowerBlur` never touches `RuntimeShader` (`LaunchedEffect` preflight is skipped when `resolvedMode == LowPowerBlur`), so it remains usable if a device's shader compiler is broken, while reporting `isFullLiquidGlass = false`.

---

## 4. Low-power mode and Tab Bar no-plate guarantee

- `LowPowerBlur` is **explicit opt-in only**:
  - Globally: `LiquidGlassTheme(renderMode = GlassRenderMode.LowPowerBlur)` — never done automatically by the SDK.
  - Per component: `GlassButton(renderMode = GlassRenderMode.LowPowerBlur, ...)` or `Modifier.liquidGlass(renderMode = GlassRenderMode.LowPowerBlur)`.
  - In Demo Lab, toggling low power displays an explicit yellow warning banner (`render_mode_warning`, `"NOT FULL LIQUID GLASS"` label) so screenshots and demos never misrepresent blur as liquid glass.
- **Tab Bar never draws a full-width plate, scrim, or gradient band** in any mode (`Full`, `RefractionOnly`, `LowPowerBlur`). Its outer layout is transparent; only the capsule body itself (up to `maxWidth`, inset by `horizontalMargin` left/right and `bottomMargin` + `navigationBars` bottom inset) is drawn. In `LowPowerBlur` the selection indicator is a neutral white/dark pill (`Color.White.copy(alpha = 0.34f)` light equivalent), **not** a fake optical droplet. This is asserted by pixel checks in `GlassFloatingTabBarInstrumentedTest.independentCapsule_hasMargins_noPlateOrScrimOrBand_inFullAndLowPowerModes`.

---

## 5. Platform boundary summary (why these limits exist on Android 14+)

- Android's public `RenderEffect.createRuntimeShaderEffect` and `RenderNode`/`GraphicsLayer` record draw operations of one view hierarchy. They do not grant access to SurfaceFlinger's cross-window composition output, other apps' windows, launcher wallpaper, IME windows, or hardware-composed `Surface` layers (`SurfaceView` video/camera).
- By hosting dialogs, sheets, and menus in `GlassOverlayHost` inside the same window, AndroidLiquidGlass brings those UI patterns *into* the samplable RenderNode tree.
- By choosing `TextureView` (`ImplementationMode.COMPATIBLE` in CameraX, `texture_view` in Media3) instead of `SurfaceView`, video and camera frames are drawn into the app's window layer tree and become samplable — at the cost of extra composition work documented above.
