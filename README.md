# AndroidLiquidGlass

> Language: **English** · [简体中文](README.zh-CN.md)

[![Android CI](https://github.com/uahz/AndroidLiquidGlass/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/uahz/AndroidLiquidGlass/actions/workflows/android-ci.yml)

Reusable **Liquid Glass** SDK for Android written in **Kotlin + Jetpack Compose + AGSL `RuntimeShader` + `RenderEffect` + `GraphicsLayer`**.

| Item | Value |
| --- | --- |
| Repository | [github.com/uahz/AndroidLiquidGlass](https://github.com/uahz/AndroidLiquidGlass) (public, MIT) |
| Version | `0.1.0-alpha01` (**alpha pre-release — NOT a stable release**) |
| Maven coordinates | `io.github.androidliquidglass:glass-core:0.1.0-alpha01`, `io.github.androidliquidglass:glass-compose:0.1.0-alpha01` (**not published online** — use `publishToMavenLocal` or source modules) |
| Minimum OS | **Android 14 (`minSdk = 34`)** across all 3 modules. **No Android 13 / API 33 branches** and no `SDK_INT` fallback paths |
| `compileSdk` / Demo `targetSdk` | `35` / `35` — chosen because build environment has Android SDK `android-35` + build-tools `35.0.0` installed; runtime floor stays Android 14 and all used APIs (`RuntimeShader`, `RenderEffect.createRuntimeShaderEffect` API 33+, `RenderEffect` chain API 29+, Compose `GraphicsLayer`) are present on API 34 |
| Toolchain | Gradle `8.10` (wrapper), AGP `8.7.3`, Kotlin `2.0.21`, Compose BOM `2024.12.01`, JDK `17` bytecode target (JDK 17/21 to build; CI uses Temurin 21) |
| License | **MIT** — see [LICENSE](LICENSE) (Copyright (c) 2026 uahz); `<licenses>` metadata is included in both Maven POMs |

---

## 1. Highlights and design guarantees

- **Real-time sampling, zero fake glass**: `GlassBackdrop` records its `backdrop` slot **once per frame** into a single shared `GraphicsLayer`. Every glass surface samples that layer through a local, shape-padded `GraphicsLayer` (`bounds + 2*padPx`) using `RenderEffect` blur chained with an AGSL `RuntimeShader` (`glass-core/src/main/assets/shaders/liquid_glass.agsl`). The shader implements rounded-rect SDF edge-normal refraction, droplet selection-lens magnification and rim refraction, chromatic dispersion, transmission saturation/brightness, adaptive tint by backdrop luminance, specular rim + press-driven sheen, inner shadows and soft outer shadows, and local finger-press bulge. **No static translucent PNGs, no pre-baked gradients, no GPU->CPU bitmap readbacks, and no full-screen offscreen layer per component.**
- **Highest priority: `GlassFloatingTabBar` — independent floating capsule**:
  - Independent capsule with visible **left/right** (`horizontalMargin = 20.dp`), **bottom** (`bottomMargin = 14.dp` + `WindowInsets.navigationBars` when `applyNavigationBarInset = true`) gaps and `maxWidth = 430.dp`.
  - **Forbidden patterns never used**: no Material `NavigationBar` / `BottomNavigationView` wrapper, no rounded full-width bar, and **no full-width plate, scrim, or gradient band** behind the capsule **in any mode — including `LowPowerBlur`**.
  - Page content can scroll behind the floating capsule (lists get bottom padding via `GlassFloatingTabBarDefaults.rememberListContentPadding()` so the last item can still scroll fully clear above it, without any scrim).
  - **Original vector icons**: `GlassTabIcons` ships 6 hand-authored `GlassTabIconPair`s (`Home`, `Explore`, `Layers`, `Search`, `Profile`, `Heart`) with outlined and filled variants that crossfade continuously with lens proximity. No Apple SF Symbols or proprietary assets.
  - **Continuous optical selection lens**: computed inside the same AGSL pass (`uLens*`), not a colored box. Slides continuously in slot units with spring physics, stretches by velocity with area-preserving droplet scaling (`GlassLensGeometry.dropletScale`), scrubs continuously with finger drag (`effectivePositionInSlots`) with haptic ticks, adds a local finger bulge via press uniforms, and projects velocity on release. Outside-capsule touches pass through to content underneath.
- **Strict non-silent degradation**:
  - Using `Modifier.liquidGlass` or any `Glass*` widget (including `GlassDialog`/`GlassSheet`/`GlassMenu`) without a `GlassBackdrop` ancestor throws **`MissingGlassBackdropException`**.
  - Putting `Modifier.liquidGlass` inside `GlassBackdrop`'s `backdrop` slot throws **`IllegalStateException`** with `"backdrop slot"` in the message (non-recursion guard).
  - Unsupported scenes (`SurfaceView` video/camera, cross-window dialogs, launcher wallpaper) are explicitly marked `NOT_SAMPLED` in `GlassSamplingScenario` and never faked with static refraction.
  - If AGSL fails to compile on a device, `GlassSurfaceRenderer` logs an explicit error to Logcat (`GlassSurfaceRenderer`), exposes `GlassBackdropState.shaderError` / `onShaderError`, and renders unblurred passthrough — never pretending to be Liquid Glass.
- **Honest render modes** (`GlassRenderMode.isFullLiquidGlass`):
  - `Full` -> `isFullLiquidGlass = true` (AGSL refraction + RenderEffect blur + dispersion + lighting).
  - `RefractionOnly` -> `isFullLiquidGlass = false` (AGSL refraction and lighting, no blur stage).
  - `LowPowerBlur` -> `isFullLiquidGlass = false` (RenderEffect blur + tint only, **no refraction**). **Explicit opt-in only**, never enabled automatically, and Demo Lab shows a prominent yellow `"NOT FULL LIQUID GLASS"` banner when active. Tab Bar still has zero full-width plate in this mode.
- **Same-window overlays**: `GlassDialog`, `GlassSheet`, and `GlassMenu` render inside `GlassBackdrop`'s in-window `GlassOverlayHost` **above all of `content`** (including the Tab Bar) in the **same Android window**, so they refract the real `backdrop` and support `BackHandler` without creating separate windows that cannot be sampled.

---

## 2. Showcase (real device `PixelCopy` captures)

Images below are 0.5x downscaled copies of real `PixelCopy` window captures taken on an Android 14 (API 34, 1080x2400, 420 dpi) x86_64 emulator. Full-resolution images and reproduction test methods are documented in [Goals, Showcase & iOS 26 Comparison Boundaries](docs/design-and-ios26-comparison.md).

### Independent floating capsule Tab Bar

| `Full` Liquid Glass mode | Explicit `LowPowerBlur` (still no plate) |
| --- | --- |
| ![Floating glass Tab Bar in Full mode](docs/images/tabbar_full_capsule.png) | ![Floating glass Tab Bar in LowPowerBlur mode](docs/images/tabbar_low_power_no_plate.png) |

Both modes show visible blue backdrop margins on the left, right, and bottom, and **no full-width plate, scrim, or gradient band**.

### Real AGSL refraction and same-window overlays

| Baseline stripes (no glass) | Glass refraction (edge SDF bending) | `GlassDialog` in same window |
| --- | --- | --- |
| ![Baseline stripes](docs/images/refraction_stripes_baseline.png) | ![Refraction on stripes](docs/images/refraction_stripes_glass.png) | ![GlassDialog](docs/images/glass_dialog_in_window.png) |

### Demo app (`:demo`)

| Showcase (light) | Showcase (dark) | Draggable glass capsule |
| --- | --- | --- |
| ![Demo light](docs/images/demo_showcase_light.png) | ![Demo dark](docs/images/demo_showcase_dark.png) | ![Draggable capsule](docs/images/demo_draggable_over_prism.png) |

| Controls & components | In-window `GlassSheet` | Lab `LowPowerBlur` honesty banner |
| --- | --- | --- |
| ![Controls](docs/images/demo_controls_top.png) | ![Sheet](docs/images/demo_glass_sheet.png) | ![Low power warning](docs/images/demo_lab_low_power_warning.png) |

Live performance telemetry panel (`JankStats`, `PSS`, active surfaces, backdrop size, CPU record time):
![Lab performance stats](docs/images/demo_lab_perf_stats.png)

---

## 3. Modules

| Module | Role | Key packages / contents |
| --- | --- | --- |
| `:glass-core` | Rendering core (`android.library`, no Compose UI runtime dependency beyond `ui-graphics`) | `shaders/liquid_glass.agsl`, `GlassSurfaceRenderer`, `GlassShaderContract`, `GlassRenderPadding`, `GlassRenderMode`, `GlassRenderParams`/`GlassLensParams`/`GlassPressParams`, pure math `GlassLensGeometry` & `GlassTabIndicatorMath` (JVM-testable), `GlassSamplingScenario`, `ViewSamplingInspector` (`io.github.androidliquidglass.core`) |
| `:glass-compose` | Compose runtime & widgets (`api(project(":glass-core"))`) | `LiquidGlassTheme` (`theme`), `GlassBackdrop`/`GlassBackdropState` (`backdrop`), `Modifier.liquidGlass` & `trackGlassPress` (`modifier`), `GlassFloatingTabBar` (`components.tabbar`), all `Glass*` components (`components`), `GlassTabIcons` (`icons`), `a11y` helpers (`a11y`) |
| `:demo` | Runnable demo app (`applicationId = io.github.androidliquidglass.demo`) | 3 switchable pages (`Showcase`, `Controls`, `Lab`) sharing one `GlassBackdrop` and continuous animated `DemoBackdropScene` (scrolling text, locally generated prism illustration `lg_prism_chart`, Canvas animation, light/dark contrast bands), `GlassTopBar` with theme toggle, `DraggableGlassCapsule` with touch drag + accessibility click preset cycling, all 11 `Glass*` components, `GlassDialog`/`GlassSheet`/`GlassMenu` overlays, Material debug sliders, mode/a11y/dark-theme switches, JankStats/PSS panel, View sampling report |

---

## 4. Differences from iOS 26 — honest comparison boundary

- **No iOS 26 reference screenshots or videos were supplied** for this task, and iOS 26 does not run in this environment. Therefore this repository **contains no side-by-side iOS 26 comparison screenshots, no similarity scores, and no claim of pixel-level equivalence**.
- **Reference material required for a rigorous comparison** (captured on matched display scale, orientation, font size, light/dark mode):
  - Lossless native-resolution PNG frames: floating tab bar over (a) pure light, (b) pure dark, (c) fine text/photo detail, (d) saturated multicolor art; tab 1/2/3 at rest and mid-transition; finger press-down and mid-drag offset states; top capsules and floating buttons; modal sheet, alert dialog, context menu; standard + Increase Contrast + Reduce Transparency accessibility modes.
  - 60/120 fps high-bitrate screen recordings: 0–0.5 s tab tap transition (spring damping/overshoot/settling time), 3-tab finger drag and slow intra-slot scrub (finger-to-lens lag, velocity-to-stretch curve), fast text/photo list scrolling behind tab bar (sampling latency in frames, refraction stability).
- **Known platform differences (factual, architectural)**:
  - iOS system materials composite in the WindowServer/render server with privileged cross-layer access; Android app shaders can only sample an app-owned `RenderNode`/`GraphicsLayer` (our `GlassBackdrop.backdrop` slot), never cross-window `SurfaceFlinger` layers, launcher wallpaper, or other windows.
  - iOS uses Apple's private material pipeline and SF Pro typography; AndroidLiquidGlass uses public AGSL `RuntimeShader` + SDF math + Compose `Text` with platform fonts — tunable approximation, not a reverse-engineered clone.
  - Android gestures/navigation insets vary by OEM and 3-button vs. gesture navigation; handled via `WindowInsets.navigationBars` rather than iOS `safeAreaInsets.bottom`.

Full comparison protocol and differences table: [English](docs/design-and-ios26-comparison.md) · [中文](docs/zh-CN/design-and-ios26-comparison.md).

---

## 5. Build and run from zero

### 5.1 Prerequisites

- JDK 17 or JDK 21 (`java -version`).
- Android SDK Platform `android-35` and Build-Tools `35.0.0` (AGP 8.7.3 / Gradle 8.10).
- An **Android 14+ (API 34+)** physical device (strongly recommended, hardware GPU) or an API 34+ emulator.

### 5.2 Build, test, install Demo

```bash
# 1) Clone / enter repo and point to your SDK (local.properties is git-ignored, never commit it)
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # or export ANDROID_HOME=/path/to/sdk

# 2) JVM unit tests + library/demo builds
./gradlew :glass-core:testDebugUnitTest :glass-compose:testDebugUnitTest \
          :glass-core:assembleRelease :glass-compose:assembleRelease \
          :demo:assembleDebug \
          :glass-compose:assembleDebugAndroidTest :demo:assembleDebugAndroidTest

# 3) Install & launch Demo on a connected Android 14+ device
adb install -r demo/build/outputs/apk/debug/demo-debug.apk
adb shell am start -n io.github.androidliquidglass.demo/.MainActivity
```

Demo controls to try:
- Bottom **`GlassFloatingTabBar`**: tap tabs or **drag the optical lens horizontally** across Showcase / Controls / Lab. Try swiping/dragging content so text and color bands pass **behind** the floating capsule with clean left/right/bottom gaps.
- **Showcase** page: drag the floating glass capsule anywhere on screen (or click it / use accessibility action to cycle presets) — it refracts and magnifies whatever prism art, text, or moving bands lie underneath.
- **Controls** page: exercise `GlassButton`, `GlassSwitch`, `GlassSlider`, `GlassTextField` (real IME input and `EditableText` semantics), clickable `GlassCard`, `GlassFloatingToolbar`, `GlassDialog`, `GlassSheet` (drag handle to dismiss or press Back), and `GlassMenu` (anchor-positioned, disabled items ignore touches).
- Top bar **Dark / Light** button switches theme globally. **Lab** page provides low-power mode toggle (with explicit NOT-full-glass warning), reduce motion, high contrast, material parameter sliders (refraction, blur, highlight, tint alpha, dispersion, adaptive contrast), live JankStats/PSS telemetry (`Refresh` / `Reset counters`), and the host View `SurfaceView`/`TextureView`/`WebView` inspection report.

### 5.3 Run instrumented tests on a connected API 34+ device/emulator

Run the two modules **sequentially** on a single device (never pass both `connectedDebugAndroidTest` tasks to one Gradle invocation while `org.gradle.parallel=true` — they would run concurrently on the same emulator, stealing window focus and corrupting touch/timing tests):

```bash
./gradlew :glass-compose:connectedDebugAndroidTest
./gradlew :demo:connectedDebugAndroidTest
```

Or run each class directly:

```bash
adb shell am instrument -w -r -e class io.github.androidliquidglass.compose.GlassFloatingTabBarInstrumentedTest \
  io.github.androidliquidglass.compose.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w -r -e class io.github.androidliquidglass.compose.GlassRefractionAndComponentsInstrumentedTest \
  io.github.androidliquidglass.compose.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w -r -e class io.github.androidliquidglass.demo.DemoAppInstrumentedTest \
  io.github.androidliquidglass.demo.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w -r -e class io.github.androidliquidglass.demo.DemoShowcaseEvidenceInstrumentedTest \
  io.github.androidliquidglass.demo.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w -r -e class io.github.androidliquidglass.demo.PerfWindowsInstrumentedTest \
  io.github.androidliquidglass.demo.test/androidx.test.runner.AndroidJUnitRunner
```

> Software-renderer emulator note: on TCG (`-accel off`) + SwiftShader (`swiftshader_indirect`) emulators, RenderThread frames can take 0.7–2.2 s per frame. Pixel tests in this repo synchronize `PixelCopy` with window `FrameMetrics` callbacks (`awaitFrameCompleted`, `captureWindowAfterFrames`) and pixel-condition polling (`captureWindowUntil`) so captures reflect **presented frames**, never unpresented stale buffers, and assertions are never weakened. Keep host CPU free (`./gradlew --stop` before `am instrument`, disable unrelated ANR dialogs with `settings put global hide_error_dialogs 1` on dedicated test emulators) to avoid focus theft by background ANR dialogs.

---

## 6. Consuming the SDK in your own project

### 6.1 Local Maven (verified workflow) or source modules

`0.1.0-alpha01` is **NOT published to Maven Central**. Choose one integration method:

**Option A — local Maven (`publishToMavenLocal`):**

```bash
# In this repo:
./gradlew :glass-core:publishToMavenLocal :glass-compose:publishToMavenLocal
```

In your consuming project's `settings.gradle.kts`:

```kotlin
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        mavenLocal() // required to resolve publishToMavenLocal artifacts
    }
}
rootProject.name = "MyGlassApp"
include(":app")
```

**Option B — source modules** in your `settings.gradle.kts`:

```kotlin
include(":glass-core", ":glass-compose")
project(":glass-core").projectDir = file("../AndroidLiquidGlass/glass-core")
project(":glass-compose").projectDir = file("../AndroidLiquidGlass/glass-compose")
```

In your app module's `build.gradle.kts`:

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.myglassapp"
    compileSdk = 35
    defaultConfig { minSdk = 34; targetSdk = 35 }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // Pick ONE of these (do not include both):
    implementation("io.github.androidliquidglass:glass-compose:0.1.0-alpha01") // local Maven
    // implementation(project(":glass-compose"))                               // source module

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
}
```

`glass-compose` declares `api(project(":glass-core"))` so `glass-core` comes in transitively. Full remote Maven Central release procedure (signing, Central Portal, namespace ownership; POM `<licenses>`/`<scm>`/`<developers>` are already configured for MIT / `uahz`) is documented in [Publishing](docs/publishing.md) — **no remote Maven Central release has been executed yet**.

---

## 7. Quick start API examples

### 7.1 Root wrapper and `GlassFloatingTabBar`

Every screen must wrap glass components in `LiquidGlassTheme` -> `GlassBackdrop`. Enable `enableEdgeToEdge()` in your Activity so backdrop content extends edge-to-edge behind floating bars.

```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { LiquidGlassScreen() }
    }
}

@Composable
fun LiquidGlassScreen() {
    val tabs = listOf(
        GlassTabItem("home", "Home", GlassTabIcons.Home, contentDescription = "Home tab"),
        GlassTabItem("explore", "Explore", GlassTabIcons.Explore, contentDescription = "Explore tab"),
        GlassTabItem("layers", "Layers", GlassTabIcons.Layers, contentDescription = "Layers tab"),
        GlassTabItem("search", "Search", GlassTabIcons.Search, contentDescription = "Search tab"),
    )
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }

    LiquidGlassTheme(darkTheme = isSystemInDarkTheme(), renderMode = GlassRenderMode.Full) {
        val theme = LocalLiquidGlassTheme.current
        GlassBackdrop(
            backdrop = {
                // Sampled background slot: non-glass content ONLY (no liquidGlass inside backdrop!).
                Image(
                    painter = painterResource(R.drawable.my_photo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = GlassFloatingTabBarDefaults.rememberListContentPadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(30) { index ->
                        GlassCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                            Text("Card #$index — tab ${tabs[selectedIndex].label}", color = theme.colors.primaryContent)
                        }
                    }
                }

                GlassFloatingTabBar(
                    items = tabs,
                    selectedIndex = selectedIndex,
                    onSelectedIndexChange = { selectedIndex = it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                    horizontalMargin = 20.dp,
                    bottomMargin = 14.dp,
                    maxWidth = 430.dp,
                    applyNavigationBarInset = true,
                    selectedContentColor = theme.colors.selectedAccent, // optional accent tint
                )
            }
        }
    }
}
```

### 7.2 `Modifier.liquidGlass` and per-component overrides

All components accept `material: GlassMaterialSpec? = null` and `renderMode: GlassRenderMode? = null`; `null` inherits `LocalLiquidGlassTheme`, non-null overrides **only that component**.

```kotlin
val theme = LocalLiquidGlassTheme.current
val customMaterial = theme.material.tuned(
    refraction = 20.dp,
    lensDepth = 26.dp,
    blurRadius = 10.dp,
    dispersion = 1.6.dp,
    highlightIntensity = 1.1f,
    tint = Color.White.copy(alpha = 0.2f),
)
val press = rememberGlassPressState()

Box(
    modifier = Modifier
        .size(200.dp, 64.dp)
        .trackGlassPress(press, motion = theme.motion)
        .liquidGlass(
            material = customMaterial,
            shape = RoundedCornerShape(32.dp),
            pressProvider = { ctx -> press.params(ctx) },
        )
        .clickable { /* ... */ },
    contentAlignment = Alignment.Center,
) {
    Text("Custom glass", color = theme.colors.primaryContent)
}

// Per-component override: low-power blur on ONE non-critical surface (explicitly NOT full liquid glass):
GlassButton(
    text = "Low power card button",
    onClick = {},
    renderMode = GlassRenderMode.LowPowerBlur, // opt-in, isFullLiquidGlass = false
)
```

### 7.3 Other components and in-window overlays

```kotlin
GlassTopBar(
    title = { Text("Library", color = LocalLiquidGlassTheme.current.colors.primaryContent) },
    navigationIcon = { Icon(GlassTabIcons.Home.outlined, contentDescription = "Home") },
    actions = { GlassButton(text = "Action", onClick = {}) },
    modifier = Modifier.align(Alignment.TopCenter),
)

GlassFloatingToolbar(modifier = Modifier.align(Alignment.CenterEnd)) {
    GlassButton(text = "Undo", onClick = {})
    GlassButton(text = "Redo", onClick = {})
}

GlassSwitch(checked = checked, onCheckedChange = { checked = it })
GlassSlider(value = progress, onValueChange = { progress = it }, valueRange = 0f..1f)
GlassTextField(
    value = query,
    onValueChange = { query = it },
    placeholder = "Search...",
    accessibilityLabel = "Search",
    leadingIcon = { Icon(GlassTabIcons.Search.outlined, contentDescription = null) },
)

// In-window overlays: declare inside GlassBackdrop's content (or any descendant page). Never separate windows.
GlassDialog(
    visible = showDialog,
    onDismissRequest = { showDialog = false },
    title = "Glass Dialog",
    text = "Samples the real backdrop in the same window.",
    confirmText = "OK",
    onConfirm = { showDialog = false },
    dismissText = "Cancel",
)
GlassSheet(visible = showSheet, onDismissRequest = { showSheet = false }, title = "Details") {
    Text("Drag handle down or press Back to dismiss")
}
GlassMenu(
    expanded = showMenu,
    onDismissRequest = { showMenu = false },
    anchorInWindow = anchorOffsetInWindow, // e.g. button LayoutCoordinates.positionInWindow()
    items = listOf(
        GlassMenuItem("Share", onClick = { ... }),
        GlassMenuItem("Delete (disabled)", onClick = { ... }, enabled = false),
    ),
)
```

Full signatures and parameters: [API Reference (EN)](docs/api-reference.md) · [API 参考 (中文)](docs/zh-CN/api-reference.md).

### 7.4 Navigation examples

**State-based tabs (as used in `:demo`)** — keep `backdrop` single-instance and switch `content` pages:

```kotlin
var page by rememberSaveable { mutableStateOf("home") }
LiquidGlassTheme {
    GlassBackdrop(backdrop = { SharedAnimatedBackdrop(page) }) {
        Box(Modifier.fillMaxSize()) {
            when (page) {
                "home" -> HomePage()
                "explore" -> ExplorePage()
                "profile" -> ProfilePage()
            }
            GlassFloatingTabBar(
                items = items,
                selectedIndex = items.indexOfFirst { it.key == page },
                onSelectedIndexChange = { page = items[it].key },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
```

**Navigation Compose `NavHost`** — keep `NavHost` + `GlassFloatingTabBar` inside `content` (never put `liquidGlass` screens inside `backdrop`), sync selection via `currentBackStackEntryAsState()` and navigate with `popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true`. Full `NavHost` code snippet in [API Reference Section 4](docs/api-reference.md#4-navigation-examples).

### 7.5 Material 3 widgets: theme-configurable vs. explicit `Glass*` replacement

`LiquidGlassTheme` harmonizes Material3 `ColorScheme` (`primary` = accent, `onSurface`/`onBackground` = glass content ink). **Color-only** inheritance adapts via theme; **opaque container surfaces and separate windows cannot become glass via theme colors alone** and must be replaced explicitly:

| Material 3 / View widget | Theme colors alone enough? | Integration rule |
| --- | --- | --- |
| `Text` (default color), `Icon` (default tint), `Divider` | Yes (color only, not refracting) | Inherits `onSurface` / `LocalContentColor` / `outlineVariant`. Put over bright glass only if legible. |
| `Button`, `FilledTonalButton`, `ElevatedButton`, `OutlinedButton` | **No — replace** | Use `GlassButton` (`RowScope` or `text` overload). |
| `FloatingActionButton` / `ExtendedFloatingActionButton` | **No — replace** | `GlassSurface(shape = CircleShape)` or `Modifier.liquidGlass(shape = CircleShape)` with clickable container / `GlassButton`. |
| `Card` / `ElevatedCard` / `OutlinedCard` | **No — replace** | `GlassCard` (optional `onClick`) or `GlassSurface`. |
| `NavigationBar` / `BottomNavigationView` | **Forbidden pattern** | Never round a full-width bar into a capsule. Use `GlassFloatingTabBar`. |
| `TopAppBar` / `CenterAlignedTopAppBar` | **No — replace** | `GlassTopBar` (floating capsule with status-bar inset). |
| `AlertDialog` / `DialogFragment` / `Popup` / `DropdownMenu` | **No — separate window cannot be sampled** | `GlassDialog`, `GlassMenu` (same-window `GlassOverlayHost`). |
| `ModalBottomSheet` | **No — replace** | `GlassSheet` (same-window, drag-to-dismiss, BackHandler). |
| `TextField` / `OutlinedTextField` | **No — replace** | `GlassTextField` (glass container + real Compose text input). |
| `Switch` / `Slider` | **No — replace** | `GlassSwitch` (glass track + glass thumb) / `GlassSlider`. |

---

## 8. Background sampling support and limits

Sampling is performed on `GlassBackdrop`'s `backdrop` slot only (`content` is drawn above it and never recursively sampled). Glass surfaces in `content` sample `backdrop` — **not** sibling foreground `content` items underneath them. To refract a scrolling list, place the non-glass `LazyColumn` in `backdrop` and glass widgets in `content`.

| `GlassSamplingScenario` | `SamplingSupportLevel` | Meaning / how to integrate |
| --- | --- | --- |
| `ComposeContent` | `SAMPLED` | Fully sampled when placed in `backdrop` slot. |
| `ScrollableLists` | `SAMPLED` | `LazyColumn` / `verticalScroll` inside `backdrop` sampled live during scroll; add `rememberListContentPadding()` bottom padding. |
| `ImagesAndVectorArt` | `SAMPLED` | Compose `Image`, painters, vectors in `backdrop` sampled. |
| `CanvasAndAnimations` | `SAMPLED` | Compose `Canvas` and draw-phase animations in `backdrop` re-record on draw invalidation. |
| `TextureViewContent` | `SAMPLED_WITH_LIMITS` | Usually sampled (drawn in app window); use TextureView-based video/camera (`PlayerView` `texture_view`, CameraX `ImplementationMode.COMPATIBLE`). Extra GPU composition cost; verify on target devices. |
| `WebViewContent` | `SAMPLED_WITH_LIMITS` | DOM/canvas generally sampled via `AndroidView` in `backdrop`; embedded hardware `<video>` overlays use separate Surfaces and are **not** sampled. |
| `SurfaceViewVideoOrCamera` | `NOT_SAMPLED` | `SurfaceView`, default `VideoView`, CameraX `PERFORMANCE` PreviewView punch through to separate `SurfaceFlinger` layers. Library **never fakes** refraction — switch to `TextureView` or move glass away. |
| `CrossWindowPopupOrSystemDialog` | `NOT_SAMPLED` | System `Dialog`/`PopupWindow`/Compose `Popup`/IME are separate windows. Use `GlassDialog`/`GlassSheet`/`GlassMenu` (same window). `WindowManager` blur-behind is **blur only** (`BLUR_ONLY`), not refraction. |
| `AndroidWallpaperBehindWindow` | `NOT_SAMPLED` | Launcher wallpaper is outside app RenderNode tree; cannot be sampled or refracted via RenderNode. |

Check mixed View hierarchies at runtime:

```kotlin
val report = ViewSamplingInspector.inspect(activity.window.decorView)
// report.surfaceViewCount (includes videoViewCount once), textureViewCount, videoViewCount, webViewCount
// report.hasUncapturableSurface == (report.surfaceViewCount > 0)
```

Detailed rules, padding math, AGSL failure path, and overlay contracts: [Sampling & Limits (EN)](docs/sampling-and-limits.md) · [采样与限制 (中文)](docs/zh-CN/sampling-and-limits.md).

---

## 9. Performance configuration and real measured results

### 9.1 Tuning knobs

- **`GlassRenderMode`**: `Full` (blur + AGSL pass) is heaviest; `RefractionOnly` (`isFullLiquidGlass = false`) removes the blur pass while keeping true refraction; `LowPowerBlur` (`isFullLiquidGlass = false`) removes the AGSL pass. **Low-power mode is never selected automatically** — the developer or user must opt in explicitly, and Tab Bar still draws no full-width plate.
- **Material parameters** (`GlassMaterialSpec` via `LiquidGlassTheme(material = ...)` or per-component `material = ...`): lower `blurRadius` (`< 0.5 px` skips blur stage entirely in `Full`), `refraction`, `dispersion` (`<= 0.01 px` skips extra R/B chromatic taps in AGSL), and `outerShadowIntensity` to reduce GPU work.
- **Active glass surface count**: each mounted `liquidGlass` surface has its own padded `GraphicsLayer` + `RenderEffect` chain. Keep simultaneously visible glass surfaces modest (e.g., Tab Bar + Top Bar + 1–3 cards); lazy lists should avoid mounting hundreds of glass items at once.
- **Backdrop complexity**: `backdrop` is re-recorded once per draw frame when animated. Keep backdrop draw ops efficient and honor reduce motion (`isGlassReduceMotionEnabled()` — stops/slows Demo background animation when enabled).
- **No per-frame recomposition from lens/press animation**: read `Animatable` values inside `lensProvider` / `pressProvider` (draw phase only). `GlassSurfaceRenderer` reuses `RuntimeShader` and `RenderEffect` instances and updates uniforms in place.

### 9.2 Measured results (with explicit non-hardware caveats)

**A. Clean post-reset 10 s windows per render mode** (`PerfWindowsInstrumentedTest.captureCleanResetCounterWindowsAcrossRenderModes`, `demo_perf_clean_windows.txt`, Lab page, `reduceMotion = false`, backdrop animations on, `animator_duration_scale = 1`):

| Render mode | Reset→refresh wall time | Total frames | Jank frames | Last / Worst UI frame (ms) | PSS (MB) | Java heap (MB) | Active glass surfaces | Last backdrop record CPU (ms) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `Full` (blur + AGSL) | 10.549 s | 2 | 1 (50.0%) | 461.15 / 461.15 | 79.3 | 5.4 | 23 | 47.648 |
| `RefractionOnly` (`isFullLiquidGlass = false`) | 10.540 s | 3 | 1 (33.3%) | 899.67 / 8565.87 | 76.5 | 5.0 | 22 | 48.980 |
| `LowPowerBlur` (`isFullLiquidGlass = false`, no AGSL) | 10.568 s | 2 | 2 (100.0%) | 732.13 / 732.13 | 80.2 | 6.8 | 22 | 48.307 |
| **Physical Android 14+ hardware device (any mode)** | **UNMEASURED / 未测量** | **UNMEASURED** | **UNMEASURED** | **UNMEASURED** | **UNMEASURED** | **UNMEASURED** | — | **UNMEASURED** |

**B. Cumulative Lab visit during showcase evidence capture** (`DemoShowcaseEvidenceInstrumentedTest`, `demo_perf_stats.txt`, monitor attached only while Lab is composed, no counter reset, JankStats `trackingAvailable = true`, backdrop `1080x2400 px`):

| Scenario | Total frames | Jank frames | Last / Worst UI frame (ms) | PSS (MB) | Java heap (MB) | Active glass surfaces | Last backdrop record CPU (ms) | Physical device |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `Full` cumulative Lab visit (material sliders, mode switches, dark toggle, overlays) | 143 | 45 (31.5%) | 23.61 / 4659.89 | 100.5 | 5.6 | 27 | 38.398 | **UNMEASURED / 未测量** |

Why these numbers cannot rank modes against each other on this machine:
- `DemoBackdropScene` advances animation time inside a `delay(40)` + `withFrameMillis` loop that ticks **only when a frame completes**. Under TCG + SwiftShader with 22–23 glass surfaces and continuous backdrop animation, a single frame can take seconds of UI + GPU drain (`logcat` observed `Davey! duration=10775ms/9093ms/8023ms` with `GpuCompleted` 3.6–3.9 s after `IssueDrawCommandsStart` and `Choreographer: Skipped 373/286/247/220 frames!`), so only **2–3 frames complete in a 10 s window** and percentages like `50.0%` vs `33.3%` are single-frame noise, not mode comparisons.
- Frames started **before** counter reset can complete **after** reset (`Worst UI frame = 8565.87 ms` in `RefractionOnly` is a straggler frame that was already in flight). Active glass count (23 vs 22) and cumulative count (27) differ because `LazyColumn` composition/prefetch and scroll position change how many glass items are mounted.
- `Last backdrop record CPU` is CPU time for `GraphicsLayer.record` + `drawLayer` dispatch only — **not** GPU execution time. Full methodology, raw files and `logcat` excerpts: [Performance and Testing (EN)](docs/performance-and-testing.md) · [性能与测试 (中文)](docs/zh-CN/performance-and-testing.md).

> **Critical caveat**: the numbers above were measured on an x86_64 emulator running without CPU virtualization acceleration (`-accel off`, TCG software emulation) with SwiftShader software GPU (`swiftshader_indirect`), 4 guest CPU cores sharing 4 host cores, 1080x2400 @ 420 dpi, guest RAM 2560 MB. JankStats frame durations and jank percentages there reflect **pure software rasterization/composition**, **not hardware GPU performance**. **Physical Android 14+ hardware performance is UNMEASURED (未测量)** in this environment and must be benchmarked on target devices before making any frame-rate claims.

---

## 10. Testing and CI

### 10.1 Test suites

| Layer | Suite | Coverage |
| --- | --- | --- |
| JVM unit tests (`src/test`, 23 tests) | `glass-core` (`GlassShaderContractTest` 4, `GlassLensGeometryTest` 4, `GlassRenderCorePolicyTest` 4, `GlassTabIndicatorMathTest` 7 = 19) + `glass-compose` (`GlassFloatingTabBarDefaultsTest` 4) | AGSL asset uniform/arity contract, no C++ `f` suffix literals in AGSL, premultiplied alpha, `smoothstep` bounds, lens SDF/droplet math, render-core sampling policy, slot/lens clamping math, Tab Bar default paddings |
| Instrumented: `glass-compose` (`GlassFloatingTabBarInstrumentedTest`, 4 tests) | Pixel `PixelCopy` checks for margins & zero full-width plate/scrim/band in `Full` and `LowPowerBlur`; touch pass-through outside capsule; tap + horizontal drag continuous lens & semantics; reduce motion + font scale 1.6 | Runs on API 34+ device/emulator |
| Instrumented: `glass-compose` (`GlassRefractionAndComponentsInstrumentedTest`, 6 tests) | On-device AGSL compile; stripe edge refraction vs. aligned center vs. `LowPowerBlur`; in-window `GlassDialog`/`GlassMenu`/`GlassSheet` refraction, disabled item touch, back dismiss; missing-backdrop `MissingGlassBackdropException`; `backdrop` slot guard; `GlassSamplingScenario` honesty | Runs on API 34+ device/emulator |
| Instrumented: `demo` (`DemoAppInstrumentedTest` 4 tests; `DemoShowcaseEvidenceInstrumentedTest` 2 tests; `PerfWindowsInstrumentedTest` 1 test) | 3-page switching & scrolling behind TabBar; draggable capsule touch + a11y relocation & refraction; controls & overlays; Lab material debug, low-power honesty banner, dark theme, perf telemetry, View sampling report; writes showcase screenshots + `demo_perf_stats.txt` + `demo_sampling_report.txt`, plus clean reset-counter 10 s windows for Full/RefractionOnly/LowPowerBlur (`demo_perf_clean_windows.txt`) | Runs on API 34+ device/emulator |

Latest locally verified run counts, logs, emulator settings, and CI status: [Performance and Testing (EN)](docs/performance-and-testing.md) · [性能与测试 (中文)](docs/zh-CN/performance-and-testing.md).

### 10.2 GitHub Actions

`.github/workflows/android-ci.yml` defines:
- `build-and-unit-test` (ubuntu-latest, JDK 21): runs JVM unit tests, builds `:glass-core`/`:glass-compose` release AARs and `:demo` debug APK, uploads test reports and demo APK artifacts.
- `instrumented-tests-android-14` (needs unit tests): KVM-enabled API 34 `google_apis` x86_64 emulator via `reactivecircus/android-emulator-runner@v2` with `swiftshader_indirect` and `disable-animations: true` (note: `animator_duration_scale = 0` also triggers system reduce-motion path via `rememberSystemReduceMotion()`), running **two sequential** `./gradlew` invocations (`:glass-compose:connectedDebugAndroidTest` then `:demo:connectedDebugAndroidTest`, so the two modules never run tests concurrently on the same emulator despite `org.gradle.parallel=true`) and uploading HTML + XML test reports.

CI runs on pushes to `main`/`master`, pull requests, and manual dispatch (`workflow_dispatch`). A real GitHub-hosted **sequential** run has completed with `conclusion = success`:

- **Verified sequential run (commit `b0ee39e23375062ca13f937c1f1097abe039f4f9`)**: [`Android CI` run 51904094601](https://github.com/uahz/AndroidLiquidGlass/actions/runs/51904094601) — created `2026-12-26T05:38:44Z`, completed `2026-12-26T05:54:49Z` (~16 min 5 s total).
  - `Build & JVM unit tests` (id `160474087962`): `success` (`05:38:51Z` → `05:39:44Z`). Downloaded `TEST-*.xml` files parsed: **23/23 JVM unit tests passed** (`glass-core` 19, `glass-compose` 4; 0 failures, 0 errors, 0 skipped).
  - `Instrumented tests (API 34 emulator)` (id `160474405929`): `success` (`05:39:58Z` → `05:54:49Z`, KVM enabled, `disable-animations: true`). Downloaded `TEST-*.xml` files parsed: **17/17 instrumented tests passed** (`glass-compose` 10 tests in `172.814 s`, `demo` 7 tests in `547.324 s`; 0 failures, 0 errors, 0 skipped).
  - **Proven non-overlap from job logs**: `glass-compose` ran `05:42:14`–`05:45:07` (`BUILD SUCCESSFUL in 3m 28s`); `demo` started only at `05:45:17` and finished `05:54:24` (`BUILD SUCCESSFUL in 9m 16s`).
  - Public CI badge endpoint checked: `Android CI - passing`.
- **Earlier runs (honest history)**: Run 1 (`51899912517`, commit `8b88903...`) also reported `success` (23/23 JVM, 17/17 instrumented), but its two modules overlapped on one emulator due to `org.gradle.parallel=true`; Run 2 (`51902028997`, commit `f75967b...`) failed 1 test (`hasWindowFocus()` timeout) from that cross-module interference. Sequential execution was then applied and verified in Run 3. Full records: [Performance and Testing, Section 7.3](docs/performance-and-testing.md#73-verified-github-actions-ci-runs-and-concurrency-fix).

> Self-reference note: later commits (including the docs commit that records Run 3 above) trigger a new CI run for their own commit SHA. The badge above and the [Actions tab](https://github.com/uahz/AndroidLiquidGlass/actions/workflows/android-ci.yml) always show the run for the latest commit on `main`.

---

## 11. Documentation map

- [Getting Started, Requirements & Material Integration (EN)](docs/getting-started.md) · [中文](docs/zh-CN/getting-started.md)
- [Goals, Showcase & iOS 26 Comparison Boundaries (EN)](docs/design-and-ios26-comparison.md) · [中文](docs/zh-CN/design-and-ios26-comparison.md)
- [API Reference (EN)](docs/api-reference.md) · [中文](docs/zh-CN/api-reference.md)
- [Background Sampling & Limits (EN)](docs/sampling-and-limits.md) · [中文](docs/zh-CN/sampling-and-limits.md)
- [Publishing & Local Maven (EN)](docs/publishing.md) · [中文](docs/zh-CN/publishing.md)
- [Performance and Testing (EN)](docs/performance-and-testing.md) · [中文](docs/zh-CN/performance-and-testing.md)

## 12. License

This project is licensed under the **MIT License** — see [LICENSE](LICENSE) (Copyright (c) 2026 uahz). Both `glass-core` and `glass-compose` POMs declare `<licenses>` (`MIT License`), `<scm>`, and `<developers>` accordingly. Icons (`GlassTabIcons`) and Demo artwork are original to this project; no Apple proprietary code, SF Symbols, or assets are included.
