# Goals, Showcase, and Honest Comparison Boundaries

> Language: **English** · [简体中文](zh-CN/design-and-ios26-comparison.md)
> Status: library version `0.1.0-alpha01` (pre-release, **not** a stable 1.0 release).

## 1. Project goals

`AndroidLiquidGlass` is a reusable multi-module Android Liquid Glass SDK written in Kotlin + Jetpack Compose + Gradle AGSL shaders:

- `:glass-core` — rendering core: `RuntimeShader` (AGSL) source and uniform contract, cached `RenderEffect` chain, per-surface padded `GraphicsLayer` rasterization, pure lens/indicator geometry math, sampling capability model (`GlassSamplingScenario`), and View-tree `SurfaceView`/`TextureView`/`WebView` inspector.
- `:glass-compose` — Compose runtime and widgets: `LiquidGlassTheme`, `GlassBackdrop`, `GlassSurface`, `Modifier.liquidGlass(...)`, `GlassFloatingTabBar`, and the explicit `Glass*` component family (`GlassButton`, `GlassTopBar`, `GlassCard`, `GlassDialog`, `GlassSheet`, `GlassMenu`, `GlassTextField`, `GlassSwitch`, `GlassSlider`, `GlassFloatingToolbar`).
- `:demo` — runnable demonstration app (`io.github.androidliquidglass.demo`) with three switchable pages (Showcase, Controls, Material Lab), floating capsule Tab Bar, draggable glass capsule, animated multi-element backdrop, light/dark themes, accessibility/contrast/reduce-motion controls, and real JankStats/PSS telemetry.

Non-goals and explicit boundaries:

1. **No fake glass.** No static translucent PNG, pre-baked gradient image, or plain blur pretending to be liquid glass. `Full` mode runs an AGSL `RuntimeShader` over the real recorded background with edge-normal refraction, droplet lens geometry, chromatic dispersion, lighting, and adaptive tint.
2. **No silent downgrade.** When the scene cannot be sampled (e.g. `SurfaceView` video/camera, cross-window system dialog, wallpaper behind window), the library never quietly swaps in fake refraction. `GlassSamplingScenario` marks those cases `NOT_SAMPLED`, and `ViewSamplingInspector` reports uncapturable `SurfaceView`s in the hierarchy.
3. **Honest modes.** `GlassRenderMode.Full` has `isFullLiquidGlass = true`. `RefractionOnly` and `LowPowerBlur` have `isFullLiquidGlass = false` and must never be labeled full liquid glass. `LowPowerBlur` is **explicit opt-in only**, shows an explicit `NOT FULL LIQUID GLASS` warning in Demo Lab, and never draws a full-width plate behind the tab bar.
4. **Explicit composition contracts.** Using `Modifier.liquidGlass` or a glass component without a `GlassBackdrop` ancestor throws `MissingGlassBackdropException`. Putting `Modifier.liquidGlass` inside `GlassBackdrop`'s `backdrop` slot throws `IllegalStateException` whose message contains `"backdrop slot"` (non-recursive sampling guard).

## 2. Highest-priority component: `GlassFloatingTabBar`

`GlassFloatingTabBar` is an independent, floating capsule tab bar inspired by iOS 26's floating glass tab bar:

- **Floating geometry**: default `HorizontalMargin = 20.dp`, `BottomMargin = 14.dp`, `Height = 64.dp`, `MaxWidth = 430.dp`, `InnerPadding = 5.dp`, plus `WindowInsets.navigationBars` bottom inset when `applyNavigationBarInset = true`. Left, right, and bottom background pixels remain visible around the capsule.
- **No full-width plate, scrim, gradient band, or `NavigationBar` wrapper**: the outer layout is transparent and non-clickable. Verified by instrumented pixel assertions both in `Full` and `LowPowerBlur` modes (`independentCapsule_hasMargins_noPlateOrScrimOrBand_inFullAndLowPowerModes`).
- **Original vector icons**: `GlassTabIcons` provides six original hand-authored `GlassTabIconPair` sets (`Home`, `Explore`, `Layers`, `Search`, `Profile`, `Heart`) — outlined and filled variants crossfaded by lens proximity. No Apple proprietary SF Symbols or assets are used.
- **Continuous optical selection lens**: the sliding lens is computed inside the same AGSL shader (`uLens*` uniforms), not a static colored box. It has its own rim refraction, interior magnification, specular rim, thickness shadow, and subtle body lift. Velocity stretches the droplet (`GlassLensGeometry.velocityStretch` + area-preserving `dropletScale`), horizontal drag scrubs the lens continuously (`effectivePositionInSlots`), press/drag adds a local finger bulge (`uPress*`), and release projects velocity to a target tab with spring physics and haptics.
- **Touch pass-through outside capsule**: because the outer bar container does not intercept touches, taps in the left/right/bottom margins pass through to content underneath (`touchesOutsideCapsule_passThroughWhileCapsuleClicksWork`).
- **Accessibility & font scaling**: each tab exposes `Role.Tab`, `selected` semantics, and `contentDescription`; capsule height grows with font scale; reduce motion disables velocity stretch overshoot and bouncy springs (`isGlassReduceMotionEnabled()` respects both theme `motion.reduceMotion` and system `animator_duration_scale == 0`).

## 3. Showcase and where to see it

The Demo (`:demo`, `MainActivity`) is structured around one `GlassBackdrop`:

- `backdrop` slot (`DemoBackdropScene`): locally generated prism artwork (`R.drawable.lg_prism_chart`, drawn specifically for this project), scrolling text cards, pure black/white and primary color contrast strips, and a paced (~25 fps) Canvas/draw animation clock. Everything here is recorded once per frame into a single shared `GraphicsLayer`.
- `content` slot: `GlassTopBar` (floating top capsule with Dark/Light action), `GlassSurface` status pill, `DraggableGlassCapsule` (draggable glass lens with `onClick` accessibility preset cycling), page-specific content (`Showcase` overlay, `ControlsPage`, `LabPage`), and `GlassFloatingTabBar` aligned `BottomCenter` inside a `Box(Modifier.fillMaxSize())`.
- List bottom padding: scrollable pages use `GlassFloatingTabBarDefaults.rememberListContentPadding()` (or `listBottomPadding(...)`) so list items can scroll visibly behind the floating capsule and still be scrolled clear of it.

Reproducible screenshot sources (generated by instrumented tests via `PixelCopy` on the test window):

| Test class / method | Screenshots written to device `getExternalFilesDir("screenshots")` |
| --- | --- |
| `GlassFloatingTabBarInstrumentedTest` | `tabbar_no_plate_Full.png`, `tabbar_no_plate_LowPowerBlur.png` |
| `GlassRefractionAndComponentsInstrumentedTest` | `baseline_stripes_no_glass.png`, `glass_refraction_only_stripes.png`, `glass_dialog_in_window.png` |
| `DemoShowcaseEvidenceInstrumentedTest` | `demo_showcase_light.png`, `demo_showcase_dark.png`, `demo_draggable_over_prism.png`, `demo_controls_top.png`, `demo_glass_dialog.png`, `demo_glass_sheet.png`, `demo_glass_menu.png`, `demo_lab_full.png`, `demo_lab_low_power_warning.png`, `demo_lab_perf_stats.png`, `demo_perf_stats.txt`, `demo_sampling_report.txt` |

Pull them locally with:

```bash
adb pull /sdcard/Android/data/io.github.androidliquidglass.demo/files/screenshots ./demo-screenshots
adb pull /sdcard/Android/data/io.github.androidliquidglass.compose.test/files/screenshots ./lib-screenshots
```

Curated, downscaled (0.5x) copies of real `PixelCopy` captures from the API 34 emulator are also committed under `docs/images/` for direct viewing in these docs (see Section 5 for inline previews).

## 4. Differences from iOS 26 — honest comparison boundary

### 4.1 What we do NOT claim

- **No iOS 26 reference screenshots or screen recordings were supplied** with this task, and this environment does not run iOS 26. Consequently **we do not present any side-by-side comparison images, similarity percentages, or claims of pixel-level equivalence with iOS 26**.
- We do not copy Apple proprietary code, SF Symbols, private shaders, textures, or assets. All icons (`GlassTabIcons`), Demo artwork (`lg_prism_chart`), and AGSL shader code are original to this repository.

### 4.2 Reference material needed for a true comparison

To perform a rigorous comparison against iOS 26 on physical hardware, capture **both** of the following at matched display scale, orientation, light/dark mode, and content:

1. **Static reference frames (lossless PNG, native resolution, no JPEG recompression)**:
   - Home screen or app shell showing the floating capsule tab bar over: (a) pure light background, (b) pure dark background, (c) high-frequency text/photo detail, (d) saturated multicolor gradient/photo.
   - Tab bar mid-transition (lens sliding between tabs) and at rest on tab 1, tab 2, and tab 3 — needed to compare lens geometry, rim thickness, and interior magnification.
   - Press-down state on a tab (finger resting without release) and mid-drag state with finger offset from the lens.
   - Top floating bar / toolbar capsules and floating action buttons over bright and dark areas.
   - Modal sheet, alert dialog, and context menu over colorful content (to compare scrim opacity, glass thickness, and background separation).
   - Light mode + Dark mode + Increase Contrast ("增强对比度") + Reduce Transparency ("降低透明度") accessibility settings states.
2. **Screen recordings (60 fps or 120 fps, ProRes/high-bitrate, without iOS's screen-recording compression smearing)**:
   - Tab tap switch (0.0–0.5 s at full frame rate) — to extract spring damping ratio, overshoot percentage, and settling time of the selection lens.
   - Continuous finger drag across 3 tabs and slow scrub inside one slot — to measure finger-to-lens tracking offset, droplet stretch vs. velocity curve, and release projection velocity.
   - Fast vertical scrolling of text list / colorful cards behind the tab bar — to judge real-time sampling latency (number of frames lag between content and refracted image inside glass) and refraction stability.

Recording protocol notes: disable "Reduce Motion" and "Reduce Transparency" on the iPhone unless intentionally capturing accessibility variants; record device model, iOS build number, display zoom setting, font size setting, and brightness.

### 4.3 Known platform differences (architecture-level, factual)

Even after matched reference frames are captured, Android and iOS differ structurally in ways that prevent bit-identical output:

| Area | iOS 26 (UIKit / SwiftUI system materials) | AndroidLiquidGlass on Android 14+ (API 34+) |
| --- | --- | --- |
| Sampling primitive | System-managed backdrop view/material compositing in `UIScreen`/`CALayer` render server with privileged cross-layer access | App-process `RenderNode` / `GraphicsLayer` recording of **one explicit `GlassBackdrop` backdrop slot** into a shared `GraphicsLayer`; no privileged compositor-wide surface access |
| Cross-window & system surfaces | System materials can sample content rendered by system services and other windows via WindowServer | App shader cannot sample another Android window (`Dialog`, `PopupWindow`, IME window), the launcher wallpaper, or separate `SurfaceFlinger` layers (`SurfaceView` video/camera punch-through) |
| Shader pipeline | Apple's private/compositor material pipeline (undocumented internals) | Public Android `RuntimeShader` (AGSL) inside `RenderEffect` chained after `RenderEffect.createBlurEffect`; SDF-based rounded-rect normal approximation (`sdRoundBox`, `sdfNormal`) |
| Refraction optics | Proprietary physical/artistic model tuned per material thickness and vibrancy | Explicit tunable parameters (`refraction`, `lensDepth`, `dispersion`, `blurRadius`, `highlightIntensity`, `innerShadowIntensity`, `adaptiveContrast`, `tint`) with documented formulas; default look is an approximation, not a reverse-engineered clone |
| Window & overlay model | `UIWindow` scenes, system `UIViewController` presentations with material blur | In-window overlay host (`GlassDialog`/`GlassSheet`/`GlassMenu` render in the same Android window inside `GlassBackdrop`) so refraction sampling still works without a separate window |
| System bottom inset / gesture area | Home indicator safe area (`safeAreaInsets.bottom`) | Android gesture bar / 3-button navigation insets (`WindowInsets.navigationBars`), highly device/OEM-specific; `applyNavigationBarInset` handles navigation bar inset, gesture exclusion areas are device-dependent |
| Typography & haptics | SF Pro font metrics, `UISelectionFeedbackGenerator` / Core Haptics | Platform Roboto / system font metrics via Compose `Text`, Compose `HapticFeedback` — metrics and haptic textures differ |
| Performance envelope | Apple Silicon GPUs with unified memory and hardware acceleration | Depends on Android device GPU/SoC and vendor driver; software-rendered emulators (SwiftShader / TCG) are many times slower and must never be used to judge real GPU frame rate |

## 5. Visual evidence captured in this repository

Curated images (0.5x downscaled from full-resolution 1080x2400 `PixelCopy` window captures on the API 34 x86_64 emulator, from the verified all-green run) are stored in `docs/images/`. These are **Android captures only** — no iOS 26 reference frames were supplied, so nothing here is presented as an iOS 26 side-by-side comparison.

Capture notes:
- The library tests run inside a bare `androidx.activity.ComponentActivity` host window whose default system ActionBar is visible at the top (`androidx.activity.ComponentActivity`); that chrome is the real Android window frame, not drawn by our Tab Bar. `PixelCopy` captures the whole window un-cropped.
- Demo captures come from `:demo` (`io.github.androidliquidglass.demo`) with its own `GlassTopBar`, foreground glass, and floating `GlassFloatingTabBar`.

### 5.1 Floating capsule Tab Bar — `Full` vs. explicit `LowPowerBlur` (zero full-width plate)

| `Full` (AGSL refraction + optical lens) | `LowPowerBlur` (explicit opt-in, no plate) |
| --- | --- |
| ![Floating glass Tab Bar in Full mode](images/tabbar_full_capsule.png) | ![Floating glass Tab Bar in LowPowerBlur mode](images/tabbar_low_power_no_plate.png) |

- `tabbar_full_capsule.png` — `GlassFloatingTabBar` in `Full` mode over a solid blue backdrop: visible left/right/bottom margins, no full-width plate/scrim/gradient band, specular rim highlight and optical selection lens on tab 0 (filled home icon on selected tab, outlined icons on unselected tabs).
- `tabbar_low_power_no_plate.png` — same tab bar in explicit `LowPowerBlur` mode: plain frosted blur + tint capsule, neutral pill indicator, still **zero** full-width plate or band behind it.

### 5.2 AGSL edge refraction and in-window overlays

| Baseline stripes (no glass) | `RefractionOnly` glass over stripes | `GlassDialog` in same window |
| --- | --- | --- |
| ![Baseline stripes](images/refraction_stripes_baseline.png) | ![Refraction on stripes](images/refraction_stripes_glass.png) | ![GlassDialog](images/glass_dialog_in_window.png) |

- `refraction_stripes_baseline.png` vs. `refraction_stripes_glass.png` — baseline black/white stripes vs. `RefractionOnly` glass rounded-rect: strong stripe bending at the rounded corners/edges (SDF edge normals + refraction displacement) while interior center stripes remain straight and aligned.
- `glass_dialog_in_window.png` — `GlassDialog` rendered inside `GlassBackdrop`'s overlay host in the same window, sampling red/cyan/yellow/green quadrants with rim refraction, specular edge highlight, and an inner glass `GlassButton` (`OK`).

### 5.3 Demo app evidence

| Showcase light | Showcase dark | Draggable lens over prism chart |
| --- | --- | --- |
| ![Demo light](images/demo_showcase_light.png) | ![Demo dark](images/demo_showcase_dark.png) | ![Draggable capsule](images/demo_draggable_over_prism.png) |

- `demo_showcase_light.png`, `demo_showcase_dark.png` — Demo Showcase in light and dark themes: `GlassTopBar` capsule with Dark/Light pill action, `GlassSurface` status pill, `DraggableGlassCapsule`, `GlassFloatingTabBar` with optical lens on Showcase, and scroll cards visibly continuing behind the capsule and outside its margins.
- `demo_draggable_over_prism.png` — draggable glass capsule moved over the prism/chart region, refracting rainbow stripes and checkerboard cells through its lens.

| Controls page | `GlassSheet` (in-window) | `LowPowerBlur` warning banner |
| --- | --- | --- |
| ![Controls](images/demo_controls_top.png) | ![Sheet](images/demo_glass_sheet.png) | ![Low power warning](images/demo_lab_low_power_warning.png) |

- `demo_controls_top.png` — Controls page (`GlassButton`, `GlassFloatingToolbar` with heart/search/home icons, interactive `GlassCard`, `GlassSwitch`, `GlassSlider`, `GlassTextField`, overlay buttons, floating Tab Bar with `Controls` selected).
- `demo_glass_sheet.png` — `GlassSheet` rendered in-window inside `GlassBackdrop`'s overlay host, refracting the Controls cards behind its translucent body and drag handle.
- `demo_lab_low_power_warning.png` — Lab page with `低功耗模糊` selected and switch ON: yellow non-glass warning banner `非完整液态玻璃 · NOT FULL LIQUID GLASS` explicitly stating `Low-power blur only (NO refraction; not Liquid Glass)`, and the Tab Bar on `Lab` still floating without a full-width plate.

`demo_lab_perf_stats.png` — Lab performance card showing real `JankStats` / `Debug.getPss()` telemetry (`Total frames = 143, Jank frames = 45 (31.5%)`, `Worst UI frame = 4659.89 ms`, `PSS = 100.5 MB`, `Active glass surfaces = 27`) together with the in-app TCG non-hardware caveat text and the View sampling report (`SurfaceView=0`, `hasUncapturableSurface = false`):

![Lab performance stats](images/demo_lab_perf_stats.png)

Interpretation of these exact numbers (TCG software emulation, why jank/worst-frame are huge on this emulator, and why physical-device performance is **UNMEASURED / 未测量**) is in [Performance and Testing](performance-and-testing.md).
