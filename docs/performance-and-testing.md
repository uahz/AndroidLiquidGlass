# Performance Configuration and Real Testing Results

> Language: **English** · [简体中文](zh-CN/performance-and-testing.md)
> Version status: `0.1.0-alpha01` — pre-release alpha, **not** a stable release.

## 1. Read this first — no hardware GPU measurements are claimed

1. **Every number in this document is real and unedited**: it was emitted by `androidx.metrics:metrics-performance` (`JankStats`), `android.os.Debug.getPss()`, `Runtime` heap counters, `System.nanoTime()`, or JUnit's own timing, on the Android runtime described below. Nothing is extrapolated or fabricated.
2. **This environment has NO CPU virtualization acceleration and NO hardware GPU.** The emulator runs under **TCG** (`-accel off`, pure software x86_64 instruction emulation on the host) and **SwiftShader** (`-gpu swiftshader_indirect`, software graphics rendering). AGSL `RenderEffect` shaders and blur passes execute on **software rasterization**, not a hardware GPU.
3. **Consequently, frame durations, jank rates, and 2–3-frame-per-10-second idle throughput below reflect software emulation load and are orders of magnitude slower than an Android 14 phone with a real GPU.** They must **never** be used to claim frame rates, smoothness, or hardware performance of this library.
4. **Physical-device performance is UNMEASURED (未测量).** No physical Android 14+ phone/tablet was attached to this environment. No real-hardware JankStats, FPS, or hardware GPU frame-time results exist yet.
5. **GitHub Actions CI has a verified passing sequential run on GitHub-hosted runners.** Repository: [`https://github.com/uahz/AndroidLiquidGlass`](https://github.com/uahz/AndroidLiquidGlass) (public, MIT). **Run 3 (`51904094601`, commit `b0ee39e23375062ca13f937c1f1097abe039f4f9`) completed with `conclusion = success`** after switching to two sequential Gradle invocations: XML test reports downloaded and parsed show **23/23 JVM unit tests** and **17/17 instrumented tests** passed (0 failures/errors/skipped), with job logs proving zero module overlap. Earlier history: Run 1 (`51899912517`) passed while modules overlapped; Run 2 (`51902028997`) failed 1 test due to that cross-module interference. Full details in Section 7.3. Check the [Actions tab](https://github.com/uahz/AndroidLiquidGlass/actions/workflows/android-ci.yml) for the run matching the exact commit SHA you inspect.

---

## 2. Measurement environment (exact values recorded from device and host)

Recorded via `adb shell getprop`, `wm size`, `wm density`, `/proc/meminfo`, `settings get global animator_duration_scale`, and host process `cmdline` of `emulator-5554`:

| Parameter | Recorded value |
| --- | --- |
| Emulator serial / AVD name | `emulator-5554` / AVD `lg34` |
| QEMU launch flags (from running process cmdline) | `qemu-system-x86_64-headless -avd lg34 -no-window -no-audio -no-boot-anim -accel off -gpu swiftshader_indirect -memory 2560 -cores 4 -no-snapshot -no-snapshot-save -no-metrics` (plus original environment boot flags) |
| CPU acceleration | **`-accel off` — TCG software CPU emulation (KVM/HVF not active)** |
| Guest GPU backend | **`swiftshader_indirect` (SwiftShader software rendering)**; logcat tag `EGL_emulation` reports software emulation timing |
| Android version / SDK | Android 14 / API `34` (`ro.build.version.sdk=34`) |
| CPU ABI | `x86_64` (`ro.product.cpu.abi=x86_64`), hardware property `ro.hardware=ranchu`, `ro.kernel.qemu=1` |
| Resolution / density | `Physical size: 1080x2400`, `Physical density: 420` (density factor `2.625`) |
| Guest RAM | `-memory 2560` MB configured; `MemTotal: 2534120 kB` (~2.47 GiB); `MemAvailable` ~1.33 GiB at check time |
| CPU topology | 4 guest cores (`-cores 4`); host `nproc = 4` on `Intel(R) Xeon(R) Processor` (4 cores, 1 thread/core) |
| Host memory | `Mem: 7941 MB` total (~7.75 GiB), `Swap: 3071 MB` total (from host `free -m`) |
| Global `animator_duration_scale` | `1` (verified with `adb shell settings get global animator_duration_scale` before and after runs) |
| Demo reduce-motion switch at start of tests | `false` (`DemoApp` initial state), and system scale is `1` -> backdrop animation **enabled** |
| Host load during telemetry capture | Deliberately idle — no Gradle build, compilation, or `uiautomator dump` ran during measurement windows |

Emulator background noise present on this AVD (from `logcat`): system services retrying unavailable bindings (`AiAiSmartspaceService` not found warnings), `StatusBarIconController` pipeline callbacks, and `healthd` logs. We did not modify system partitions, disable system UI, or restart adbd during test runs.

---

## 3. Metric definitions and collection methodology (from source)

### 3.1 JankStats (`FrameMetricsMonitor.kt`)

- Dependency: `androidx.metrics:metrics-performance:1.0.0` (`demo/build.gradle.kts` -> `implementation(libs.androidx.metrics.performance)`).
- Attachment: `JankStats.createAndTrack(window) { frameData -> monitor?.record(frameData.frameDurationUiNanos, frameData.isJank) }`.
  - `Last UI frame` and `Worst UI frame` come from **`FrameData.frameDurationUiNanos`** (`durationUiNanos / 1_000_000f` ms). This is the **UI thread's** frame duration reported by JankStats — it does **not** include all RenderThread / software-GPU drain time (which is why logcat `OpenGLRenderer: Davey! duration=...` can report 7–11 seconds while `Last UI frame` is hundreds of milliseconds or a few seconds).
  - Jank count uses AndroidX's own `FrameData.isJank` boolean as delivered by `metrics-performance:1.0.0`. `Jank rate = jankFrames * 100f / totalFrames`.
- Counters (`totalFrames`, `jankFrames`, `lastFrameMs`, `worstFrameMs`) are `@Volatile` and reset by `resetCounters()`.
- **Lifecycle scope**: `rememberFrameMetricsMonitor()` is called inside `LabPage`. JankStats attaches when `LabPage` enters composition and stops (`isTrackingEnabled = false`) in `DisposableEffect.onDispose` when `LabPage` leaves composition. Since `DemoApp` switches tabs with `when (selectedTab)` (`DemoApp.kt`), switching away from Lab disposes `LabPage` and its monitor. So Lab telemetry covers **only time spent inside that Lab composition**, not Showcase/Controls.
- UI refresh loop: `LabPage` polls `monitor.snapshot()` every `1200 ms` via `LaunchedEffect(monitor, perfCardVisible)` on `Dispatchers.IO`, **only while** the `perf_card` LazyColumn item is visible (`derivedStateOf` on `listState.layoutInfo.visibleItemsInfo`). Moving `Debug.getPss()` off the main thread and gating by visibility prevents telemetry polling itself from causing main-thread jank or off-screen overhead.

### 3.2 Memory (`Debug.getPss()` and Java heap)

- PSS: `Debug.getPss() / 1024f` MB — process proportional set size at snapshot time (includes shared libraries' proportional pages, graphics buffers accounted to the process, and Java/native heap).
- Java heap used: `(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024f * 1024f)` MB — JVM heap in use only, not native or graphics memory. A low Java heap number (e.g. 5–7 MB) alongside ~80–100 MB PSS is expected because graphics layers, bitmaps, and RenderThread buffers dominate memory outside the Java heap.

### 3.3 Backdrop record CPU time (`GlassBackdrop.kt`)

- `lastBackdropRecordNanos` is measured with `System.nanoTime()` around:
  ```kotlin
  layer.record(size = size.toIntSize()) { this@drawWithContent.drawContent() }
  drawLayer(layer)
  ```
  inside the backdrop's `Modifier.drawWithContent`.
- **What it measures**: CPU-side display-list recording of the `backdrop` slot plus issuing `drawLayer` into the parent canvas.
- **What it does NOT measure**: RenderThread rasterization, `RenderEffect` blur execution, AGSL `RuntimeShader` fragment evaluation, or GPU completion. Those happen later on RenderThread/software GPU. Therefore `Last backdrop record CPU time = 38–49 ms` coexisting with `Davey!` multi-second frames is expected on TCG.

### 3.4 Active glass surfaces and backdrop size

- `Active glass surfaces` = `GlassBackdropState.activeGlassSurfaceCount`, an `AtomicInteger` tracking currently **mounted** `liquidGlass` surfaces sharing this backdrop. On Lab (`LazyColumn` with many `GlassCard`, `GlassButton`, `GlassSlider`, `GlassSwitch` surfaces), how many are mounted at once depends on scroll position and LazyColumn prefetch — that is why we observed `27` in one Lab scroll state and `22`–`23` at the bottom of the list near `perf_stats_text`.
- **This is intentionally a stress case**: 22–27 simultaneous glass surfaces on one screen is far above the recommended production budget of modest concurrent glass counts (see Section 6).
- `Backdrop layer` = `1080x2400 px` (the shared backdrop `GraphicsLayer` matches window pixel dimensions). Off-screen memory is still bounded **per glass surface** by each surface's own local padded layer (`GlassRenderPadding`), not a separate full-screen offscreen layer per glass component.

### 3.5 Why idle clean windows have only 2–3 JankStats frames in 10 s

`DemoBackdropScene.kt` drives its animation clock with a self-pacing loop:
```kotlin
while (isActive) {
    delay(40L)
    withFrameMillis { frameMs ->
        val now = frameMs * 1_000_000L
        if (now - lastNs >= 33_000_000L) {
            animSeconds = (frameMs / 1000f) % 600f
            lastNs = now
        }
    }
}
```
`animSeconds` is read in the draw phase (`Canvas` / `graphicsLayer` `translationX`), so there is no per-frame recomposition of the backdrop tree — good practice on hardware. However, `animSeconds` advances **inside `withFrameMillis`**, which only fires once a new Choreographer frame is produced. On this TCG + SwiftShader emulator, rendering the 1080x2400 backdrop plus 22–23 glass `RenderEffect` chains in software takes hundreds of milliseconds to several seconds per frame, so the loop only completes **2–3 frames in a 10 s idle window**.

Two additional JankStats timing facts explain the clean-window table:
1. **Straggler frames**: JankStats delivers `FrameData` when a frame finishes. A frame submitted *before* `Reset counters` (e.g., during mode switch or `performScrollToNode`) that finishes *after* reset lands inside the post-reset counters. That is why `RefractionOnly`'s reset window shows `Worst UI frame = 8565.87 ms` while `Last UI frame = 899.67 ms`.
2. **Tiny sample count**: with only 2–3 frames in a window, `Jank frames = 2 (100.0%)` vs `1 (50.0%)` has no statistical significance and cannot be used to rank `Full` vs `RefractionOnly` vs `LowPowerBlur`. We report them verbatim because they are what the device actually measured.

### 3.6 PixelCopy frame-synced capture helpers

Tests capture real window pixels via `PixelCopy` with frame-synchronization helpers in `TestPixelCapture.kt` and `DemoPixelCapture.kt` (`awaitFrameCompleted`, `captureWindowAfterFrames`, `captureWindowUntil`) so an assertion runs against a frame that has actually completed `PixelCopy`'s request — not a stale pre-invalidation frame. Assertions on pixel values (margins, no plate/band, refraction MAE, luminance drop in dark theme, stripe displacement) were **not** weakened; the helpers only synchronize *when* the frame is read. On TCG software rendering, `captureWindowUntil` polls repeatedly until the predicate holds or its timeout elapses, which is why tests that capture full-resolution windows take minutes.

---

## 4. Real measured performance telemetry (Lab page)

### 4.1 Clean post-reset 10 s windows (`PerfWindowsInstrumentedTest`)

- Test class: `demo/src/androidTest/kotlin/io/github/androidliquidglass/demo/PerfWindowsInstrumentedTest.kt`
- Method: `captureCleanResetCounterWindowsAcrossRenderModes`
- Procedure per window:
  1. Scroll `lab_list` to `perf_stats_text` (perf card stays in viewport), `composeRule.waitForIdle()`.
  2. `performClick()` on `lab_reset_perf_button` (calls `monitor.resetCounters()` + immediate snapshot) and `composeRule.waitForIdle()`.
  3. Record `startMs = SystemClock.elapsedRealtime()` on instrumentation thread; sleep `10_000 ms` (`SystemClock.sleep`) while app main thread animates freely; host machine stays idle (no Gradle/adb/uiautomator activity).
  4. `performClick()` on `lab_refresh_perf_button` (`snapshot = monitor.snapshot()` synchronously on main thread, including `Debug.getPss()`); record `endMs`.
  5. Read `perf_stats_text` semantics `Text` verbatim into `demo_perf_clean_windows.txt`. Test also asserts `GlassRenderMode.Full.isFullLiquidGlass == true`, `RefractionOnly`/`LowPowerBlur` `isFullLiquidGlass == false`, and that LowPowerBlur shows the `NOT FULL LIQUID GLASS` warning text.
- Run result: `Time: 197.613` s, `OK (1 test)` (wall `03:44:19` → `03:49:17` UTC on Dec 26 2026, `emulator-5554`, `animator_duration_scale = 1`).

Raw output (`demo_perf_clean_windows.txt`):

```text
Window = Full, wall clock reset-to-refresh = 10.549 s
JankStats trackingAvailable = true
Total frames = 2, Jank frames = 1 (50.0%)
Last UI frame = 461.15 ms, Worst UI frame = 461.15 ms
PSS = 79.3 MB, Java heap used = 5.4 MB
Active glass surfaces = 23
Backdrop layer = 1080x2400 px
Last backdrop record CPU time = 47.648 ms

Window = RefractionOnly, wall clock reset-to-refresh = 10.540 s
JankStats trackingAvailable = true
Total frames = 3, Jank frames = 1 (33.3%)
Last UI frame = 899.67 ms, Worst UI frame = 8565.87 ms
PSS = 76.5 MB, Java heap used = 5.0 MB
Active glass surfaces = 22
Backdrop layer = 1080x2400 px
Last backdrop record CPU time = 48.980 ms

Window = LowPowerBlur, wall clock reset-to-refresh = 10.568 s
JankStats trackingAvailable = true
Total frames = 2, Jank frames = 2 (100.0%)
Last UI frame = 732.13 ms, Worst UI frame = 732.13 ms
PSS = 80.2 MB, Java heap used = 6.8 MB
Active glass surfaces = 22
Backdrop layer = 1080x2400 px
Last backdrop record CPU time = 48.307 ms
```

Summary table (all numbers above measured on TCG `-accel off` + SwiftShader, **not hardware GPU**):

| Mode (Lab, ~22–23 mounted glass surfaces) | Wall window | JankStats frames | Jank frames (%) | Last / Worst UI frame (ms) | PSS (MB) | Java heap (MB) | Last backdrop record CPU (ms) |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `Full` (blur + AGSL) | 10.549 s | 2 | 1 (50.0%) | 461.15 / 461.15 | 79.3 | 5.4 | 47.648 |
| `RefractionOnly` (`isFullLiquidGlass = false`) | 10.540 s | 3 | 1 (33.3%) | 899.67 / 8565.87 | 76.5 | 5.0 | 48.980 |
| `LowPowerBlur` (`isFullLiquidGlass = false`, no AGSL) | 10.568 s | 2 | 2 (100.0%) | 732.13 / 732.13 | 80.2 | 6.8 | 48.307 |
| **Physical Android 14+ hardware device (any mode)** | **UNMEASURED / 未测量** | **UNMEASURED** | **UNMEASURED** | **UNMEASURED** | **UNMEASURED** | **UNMEASURED** | **UNMEASURED** |

Observed `logcat` context during Lab testing on this emulator (same Demo process, `pid 4672`, `10:28:36`–`10:28:57` UTC):
- `Choreographer: Skipped 373 frames!`, `Skipped 286 frames!`, `Skipped 247 frames!`, `Skipped 220 frames!`
- `OpenGLRenderer: Davey! duration=10775ms` / `9093ms` / `8023ms` / `7688ms` (`DrawStart` → `IssueDrawCommandsStart` was **0.28–0.59 s** across those four lines, while `IssueDrawCommandsStart` → `GpuCompleted` took **3.61–3.92 s** on SwiftShader software GPU — e.g. `IssueDrawCommandsStart=2555167238869` to `GpuCompleted=2559082813244` = **3.916 s** in the 10775 ms Davey frame). This directly demonstrates that RenderThread/software-GPU execution dominates frame completion time on TCG, which is why `frameDurationUiNanos` understates total frame latency.

### 4.2 Cumulative Lab-visit telemetry from `DemoShowcaseEvidenceInstrumentedTest`

Source: `demo_perf_stats.txt` and `demo_lab_perf_stats.png` written by `DemoShowcaseEvidenceInstrumentedTest.captureControlsOverlaysAndLabModesAndPerfTelemetry` (run Dec 25 2026 UTC).

In that test, `FrameMetricsMonitor` attached when Lab was first entered (`glass_tab_2` click), and was **not** reset before the 9 s sleep. The reported counters therefore accumulated across the whole Lab visit on that composition instance:
`Full` screenshot → toggle `LowPowerBlur` (`lab_low_power_switch` click + `render_mode_warning` scroll/capture) → click `lab_mode_full` to restore `Full` → `performScrollToNode(perf_stats_text)` → `Thread.sleep(9000)` on instrumentation thread (main thread continues running frames) → `waitForIdle()` → read `perf_stats_text` semantics (last refreshed by the 1200 ms polling loop) → `captureWindowAfterFrames(minFrames = 3)`.

Raw `demo_perf_stats.txt`:

```text
JankStats trackingAvailable = true
Total frames = 143, Jank frames = 45 (31.5%)
Last UI frame = 23.61 ms, Worst UI frame = 4659.89 ms
PSS = 100.5 MB, Java heap used = 5.6 MB
Active glass surfaces = 27
Backdrop layer = 1080x2400 px
Last backdrop record CPU time = 38.398 ms
```

`demo_sampling_report.txt` from the View inspector on the same page:

```text
SurfaceView=0（不可采样）, TextureView=0（通常可采样）, VideoView=0（SurfaceView 子类，不可采样）, WebView=0
hasUncapturableSurface = false
```
This matches expectations: the Demo renders via Compose `Canvas`/`Image`/text in its main window `RenderNode` hierarchy with no `SurfaceView`, `VideoView`, or `WebView` in the inspected tree (`WebView`/`TextureView` are `0` here; `SAMPLED_WITH_LIMITS` scenarios are covered by `GlassSamplingScenario` unit/instrumented tests, not by this particular tree).

### 4.3 Viewing the full-resolution screenshot of this telemetry

See [design-and-ios26-comparison.md Section 5.3](design-and-ios26-comparison.md) or `docs/images/demo_lab_perf_stats.png` — the image visibly shows the exact same strings (`Total frames = 143, Jank frames = 45 (31.5%)`, `Worst UI frame = 4659.89 ms`, `PSS = 100.5 MB`, `Active glass surfaces = 27`) rendered inside the real glass `GlassCard` on device.

### 4.4 How to reproduce these measurements yourself

On any Android 14+ device or emulator (to get hardware numbers, use a **physical device** with hardware acceleration):
```bash
# 1. Run the clean 10-second reset-counter windows for Full / RefractionOnly / LowPowerBlur:
./gradlew :demo:installDebug :demo:installDebugAndroidTest
adb shell am instrument -w -r \
  -e class io.github.androidliquidglass.demo.PerfWindowsInstrumentedTest \
  io.github.androidliquidglass.demo.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/io.github.androidliquidglass.demo/files/screenshots/demo_perf_clean_windows.txt .

# 2. Run the full showcase + perf telemetry evidence test (also writes demo_perf_stats.txt):
adb shell am instrument -w -r \
  -e class io.github.androidliquidglass.demo.DemoShowcaseEvidenceInstrumentedTest \
  io.github.androidliquidglass.demo.test/androidx.test.runner.AndroidJUnitRunner

# 3. Or manually: open Demo -> Lab tab -> scroll to "实时性能与帧指标" card ->
#    tap "Reset counters" -> interact/scroll for N seconds -> tap "Refresh" to read exact snapshot.
```

For meaningful hardware benchmarking on a physical phone, also reduce simultaneously mounted glass surfaces to a realistic app screen (e.g. floating Tab Bar + Top Bar + 1–3 visible cards = 3–6 surfaces, instead of Lab's 22–27) and test with `adb shell settings put global animator_duration_scale 1` (animations enabled, and not in battery-saver mode). Reset counters *after* scrolling has settled and a `waitForIdle()` has completed, and allow enough idle settle time after reset for in-flight frames to drain before starting your timed window.

---

## 5. Test results summary (real local runs)

### 5.1 JVM unit tests (`src/test`) — all passed

Command executed (from `/data/AndroidLiquidGlass`, Gradle JVM args constrained to avoid OOM alongside emulator):
```bash
./gradlew -Dorg.gradle.jvmargs="-Xmx1536m -XX:MaxMetaspaceSize=512m" \
  -Dkotlin.daemon.jvmargs="-Xmx1024m" --max-workers=2 \
  :glass-core:testDebugUnitTest :glass-compose:testDebugUnitTest \
  :glass-core:publishToMavenLocal :glass-compose:publishToMavenLocal
```
- Gradle result: `BUILD SUCCESSFUL in 25s`.
- JUnit XML files (`*/build/test-results/testDebugUnitTest/TEST-*.xml`) parsed for exact counts:

| Module | Test class | Tests | Failures | Errors | Skipped |
| --- | --- | --- | --- | --- | --- |
| `glass-core` | `GlassShaderContractTest` | 4 | 0 | 0 | 0 |
| `glass-core` | `GlassLensGeometryTest` | 4 | 0 | 0 | 0 |
| `glass-core` | `GlassRenderCorePolicyTest` (declared in `GlassLensGeometryTest.kt`) | 4 | 0 | 0 | 0 |
| `glass-core` | `GlassTabIndicatorMathTest` | 7 | 0 | 0 | 0 |
| `glass-compose` | `GlassFloatingTabBarDefaultsTest` | 4 | 0 | 0 | 0 |
| **Total** | **5 classes** | **23** | **0** | **0** | **0** |

`GlassShaderContractTest.shaderUsesAgslFloatLiteralsWithoutCppSuffix` (added as a regression guard) strips `//` comments from `liquid_glass.agsl` and asserts `Regex("""\d+\.\d+[fF]\b""")` matches nothing — guarding against AGSL's forbidden C++ `f` literal suffix (`0.12f`) that previously broke `RuntimeShader` compilation on device.

### 5.2 Instrumented tests — all passed on API 34 emulator

Before running `am instrument`, debug APKs were built and installed with `adb install -r -t`, and packages `io.github.androidliquidglass.compose.test`, `io.github.androidliquidglass.demo`, and `io.github.androidliquidglass.demo.test` were AOT-compiled with `adb shell cmd package compile -m speed -f <pkg>` so JIT/interpretation overhead would not distort UI test execution.

Classes run sequentially via `adb shell am instrument -w -r -e class <FQN> <testPkg>/androidx.test.runner.AndroidJUnitRunner` (Dec 25 2026 UTC, `animator_duration_scale = 1`):

| Suite (class FQN) | Test package | Tests | Result | JUnit `Time:` (s) | Wall span (UTC start → end) | Wall duration |
| --- | --- | --- | --- | --- | --- | --- |
| `io.github.androidliquidglass.compose.GlassFloatingTabBarInstrumentedTest` | `io.github.androidliquidglass.compose.test` | 4 | `OK (4 tests)` | 142.17 | `10:19:56` → `10:22:26` | 150 s |
| `io.github.androidliquidglass.compose.GlassRefractionAndComponentsInstrumentedTest` | `io.github.androidliquidglass.compose.test` | 6 | `OK (6 tests)` | 183.181 | `10:22:26` → `10:25:36` | 190 s |
| `io.github.androidliquidglass.demo.DemoAppInstrumentedTest` | `io.github.androidliquidglass.demo.test` | 4 | `OK (4 tests)` | 394.188 | `10:25:36` → `10:32:18` | 402 s |
| `io.github.androidliquidglass.demo.DemoShowcaseEvidenceInstrumentedTest` | `io.github.androidliquidglass.demo.test` | 2 | `OK (2 tests)` | 469.954 | `10:32:18` → `10:40:16` | 478 s |
| **Subtotal (functional + evidence suite)** | — | **16** | **16 passed, 0 failed** | **1189.493 s** | `10:19:56` → `10:40:16` | **1220 s (20 min 20 s)** |
| `io.github.androidliquidglass.demo.PerfWindowsInstrumentedTest` (clean-window benchmark added after the 4-class run) | `io.github.androidliquidglass.demo.test` | 1 | `OK (1 test)` | 197.613 | `03:44:19` → `03:49:17` (Dec 26 UTC) | 298 s |
| **Total across all 5 instrumented classes** | — | **17** | **17 passed, 0 failed** | **1387.106 s** | two sequential sessions, same emulator config | — |

Note on integrity of reporting:
- The 16 functional/evidence tests ran in a single sequential script (`10:19:56`–`10:40:16` UTC). The `PerfWindowsInstrumentedTest` class (1 test) was written afterward to collect non-cumulative reset windows and was built, installed, AOT-compiled (`cmd package compile -m speed -f` on both Demo packages), and run on its own. We ran each suite cleanly on its final code and report both groupings explicitly rather than implying all 17 ran inside one single `am instrument` invocation.
- Full method-by-method coverage is listed in [README Section 10.1](../README.md#10-testing-and-ci):
  - Tab Bar (4): pixel-verified margins and zero full-width plate/scrim/gradient band in `Full` and `LowPowerBlur`, touch pass-through outside capsule, tap + continuous horizontal drag lens + selection semantics, reduce motion + font scale 1.6.
  - Refraction & components (6): `bundledAgslShader_compilesCleanlyOnDevice`, edge refraction displacement vs. aligned center on stripes, `GlassDialog`/`GlassMenu`/`GlassSheet` same-window refraction/dismiss, `MissingGlassBackdropException` without `GlassBackdrop`, `IllegalStateException` (`"backdrop slot"`) inside `backdrop` slot, `GlassSamplingScenario` honesty across all 9 scenarios.
  - Demo app (4) + showcase evidence (2) + clean perf windows (1): 3-page switching & scroll behind floating Tab Bar, draggable capsule touch & a11y move with pixel refraction check, all controls & overlays, Lab material sliders/badges/low-power warning/dark theme/high contrast/reduce motion/sampling report, showcase PixelCopy evidence images and telemetry files, 3 clean 10 s mode windows.

### 5.3 Real bugs found and fixed during local verification

Documented transparently because they explain why tests and code look the way they do now:
1. **AGSL float literal suffix**: `liquid_glass.agsl` had `0.12f` (C++ HLSL-style suffix). AGSL's `RuntimeShader` compiler on Android 14 rejects `f` suffixes (`expected ';', but found 'f'`). Fixed to `0.12` and added a JVM regression test plus on-device `bundledAgslShader_compilesCleanlyOnDevice` check. Before the fix, `Full` glass silently rendered passthrough — making Tab Bar look nearly invisible on solid blue; after the fix, `tabbar_no_plate_Full.png` clearly shows the refractive glass capsule and optical lens.
2. **Shader error observability**: `GlassSurfaceRenderer.ensureShader()` now logs `Log.e("GlassSurfaceRenderer", "AGSL shader compilation failed; rendering passthrough fallback (NOT Liquid Glass)", t)` on compile failure, and exposes `backdropState.shaderError` (Demo Lab shows a red non-glass `AGSL Shader 编译/运行错误` banner instead of pretending glass is working). Passthrough on shader failure is explicitly labeled NOT Liquid Glass.
3. **Perf telemetry main-thread contention**: `FrameMetricsMonitor` counters were made `@Volatile`, and `LabPage`'s snapshot loop was moved to `Dispatchers.IO`, gated by `perfCardVisible` (only when the `perf_card` item is in `LazyColumn` viewport) with a 1200 ms period so `Debug.getPss()` polling does not contend the main thread or run off-screen.
4. **`PixelCopy` frame synchronization**: test screenshot capture helpers wait for Choreographer frame completion and `PixelCopy` callbacks (`awaitFrameCompleted`, `captureWindowAfterFrames`, `captureWindowUntil`) rather than arbitrary sleeps or stale bitmaps.
5. **Maven POM transitive coordinates**: `project.group` and `project.version` are now explicitly set from `POM_GROUP_ID`/`POM_VERSION` in both library `build.gradle.kts` files so `glass-compose`'s POM/`.module` declares `glass-core` with concrete `groupId`/`version` (verified XML + standalone consumer APK build — see [Publishing](publishing.md)).

### 5.4 Publish-to-local-Maven and consumer verification

- `:glass-core:publishToMavenLocal` and `:glass-compose:publishToMavenLocal` executed with `BUILD SUCCESSFUL`. Output in `~/.m2/repository/io/github/androidliquidglass/`:
  - `glass-core/0.1.0-alpha01/` — `.aar`, `-sources.jar`, `.pom`, `.module`.
  - `glass-compose/0.1.0-alpha01/` — `.aar`, `-sources.jar`, `.pom`, `.module`.
- Verified `glass-compose-0.1.0-alpha01.pom` contains `<groupId>io.github.androidliquidglass</groupId>`, `<artifactId>glass-core</artifactId>`, `<version>0.1.0-alpha01</version>` (no `unspecified`).
- Verified a **separate** consumer Android app project resolving from `mavenLocal()` builds `app-debug.apk` (`BUILD SUCCESSFUL`) with `LiquidGlassTheme`, `GlassBackdrop`, `Modifier.liquidGlass`, `GlassFloatingTabBar` and packages `assets/shaders/liquid_glass.agsl` inside the APK.

---

## 6. Performance tuning knobs (real parameters in the code)

1. **`GlassRenderMode`**:
   - `GlassRenderMode.Full` (`isFullLiquidGlass = true`): `RenderEffect` chain (`RenderEffect.createChainEffect(shaderEffect, blurEffect)` — blur applied first, then AGSL samples blurred input via child shader `"backdrop"`). Highest visual quality and highest GPU cost. Blur is enabled in `Full` when `blurRadius >= 0.5f` (`blurRadiusPx`).
   - `GlassRenderMode.RefractionOnly` (`isFullLiquidGlass = false`): skips blur pass, keeps AGSL refraction/lighting. Still real refraction, **not** full liquid glass (Demo Lab shows warning banner).
   - `GlassRenderMode.LowPowerBlur` (`isFullLiquidGlass = false`): uses `clipPath(shapePath)` + blur `RenderEffect` + `drawRect(tint)`, **no AGSL shader stage** and zero refraction. Must be **explicitly opted into** (never auto-selected); never draws a full-width plate behind `GlassFloatingTabBar`.
2. **`GlassMaterialSpec` parameters** (via `LiquidGlassTheme(material = ...)` or per-component `material = ...` override):
   - `blurRadius`: in `Full`, `< 0.5 px` skips the blur `RenderEffect` stage entirely (saves an extra offscreen blur pass per glass surface).
   - `refraction` and `lensDepth`: affect shader SDF normal/refraction math and lens interior; lowering does not remove pass count but reduces displacement artifacts on text.
   - `dispersion`: at `<= 0.01 px` AGSL skips the extra R/B chromatic-aberration taps (saves 2 `backdrop.eval(...)` texture fetches per pixel).
   - `outerShadowIntensity`: controls shadow term in `GlassRenderPadding` (`shadowTerm = density * 24` padding budget in renderer math) and shadow drawing.
3. **Concurrent mounted surface count (`Active glass surfaces`)**: every mounted `liquidGlass` surface owns a local padded `GraphicsLayer` + `RenderEffect` chain. Keep visible glass surfaces modest (Tab Bar + Top Bar + 1–3 cards). Avoid putting dozens of glass cards into a dense non-lazy screen — Lab's 22–27 surfaces demonstrate the heavy end of software-emulator load.
4. **Backdrop complexity and update rate**: `backdrop` is recorded into `backdropLayer` once per draw frame that invalidates it (`layer.record { drawContent() }` + `drawLayer`). Keep `backdrop` draw ops lightweight; use draw-phase `graphicsLayer`/`Canvas` reads of animation state (as `DemoBackdropScene` does) to avoid per-frame recomposition. On hardware devices, throttle non-essential ambient background motion or respect `isGlassReduceMotionEnabled()`.
5. **Render padding (`GlassRenderPadding.paddingPx`)**: per-surface layer padding expands capture bounds by `blurTerm` (`blurRadius*2.5` in `Full`/`RefractionOnly`, `max(1,blur)*3+16` in `LowPowerBlur`), `refrTerm` (`refraction*1.9+20` when refraction enabled; `0` in `LowPowerBlur`), and `shadowTerm` (`density*24`), minimum `24 px`. Lower blur/refraction reduces padded layer area (fewer pixels touched by blur and AGSL shader). Offscreen allocation stays bounded to the **local glass surface + padding**, never a full-screen offscreen buffer per glass component.
6. **Lens and press animations without per-frame recomposition**: read `Animatable` values inside `lensProvider` / `pressProvider` lambdas (evaluated during draw). `GlassSurfaceRenderer` reuses `RuntimeShader` and `RenderEffect` objects and updates uniforms in place rather than recompiling the shader per frame.

---

## 7. Reduce motion, `animator_duration_scale`, and CI behavior

### 7.1 How reduce motion is determined

`rememberSystemReduceMotion()` (`glass-compose/.../a11y/GlassAccessibility.kt`) initializes state with `ValueAnimator.getDurationScale() == 0f` and registers a `ValueAnimator.DurationScaleChangeListener` that updates `reduced = (scale == 0f)`. `isGlassReduceMotionEnabled()` returns `LocalLiquidGlassTheme.current.motion.reduceMotion || systemReduce`.

Consequences when system animator scale is `0`:
- Velocity stretch overshoot and bouncy spring overshoot are disabled or reduced; lens position settles without spring overshoot.
- In Demo, `effectiveReduceMotion = reduceMotion || isGlassReduceMotionEnabled()` becomes `true`, so `DemoBackdropScene` sets `animSeconds = 3.5f` and stops advancing ambient background animation (static crisp artwork/stripes still render and refract).

### 7.2 Local runs vs. GitHub Actions `disable-animations: true`

- **Local runs reported in this document** used `animator_duration_scale = 1` (verified via `adb shell settings get global animator_duration_scale` -> `1`), Demo `reduceMotion = false` — ambient animations were **active**.
- **`.github/workflows/android-ci.yml`** configures `reactivecircus/android-emulator-runner@v2` with `disable-animations: true`, which sets `animator_duration_scale = 0` on the CI emulator. This triggers `rememberSystemReduceMotion()` -> `true`, so:
  - Compose `Animatable` springs run at zero duration scale (snap/settle immediately, which generally makes `waitUntil` assertions on settled positions faster and less flaky).
  - Tab Bar drag assertions (`tapAndHorizontalDrag_...`) check `effectivePositionInSlots` *during* finger-down drag scrubbing, which is driven directly by pointer position rather than spring animation — designed to remain valid under reduce motion.
  - Backdrop ambient animation is paused under system reduce motion (`reduceMotion` accessibility contract is honored, which is itself required behavior). Tests that check pixel changes from refraction do so by moving glass to a new backdrop region (pixel MAE from relocation), not by requiring background animation — e.g., `draggableCapsule_...` and `captureShowcaseLightDarkAndDraggableCapsule` compare pixels at the relocated position.
- **Verified sequential GitHub Actions CI (Run 3, `51904094601`, commit `b0ee39e...`)**: ran on a GitHub-hosted KVM-enabled runner with `disable-animations: true` (`animator_duration_scale = 0`) and **passed all 17 instrumented tests** (plus 23/23 JVM tests), with the two modules strictly serialized. Earlier Run 1 passed 17/17 while overlapping and Run 2 passed 16/17 due to overlap (see Section 7.3). Test assertions were **not** weakened. Local JVM (23/23) and local TCG instrumented (17/17 on scale `1`, run per-class via separate `am instrument` invocations) results remain recorded separately above.

### 7.3 Verified GitHub Actions CI runs and concurrency fix

#### Run 1 — `51899912517` (passed, but overlapped modules on one emulator)

| Item | Real value |
| --- | --- |
| Repository | `https://github.com/uahz/AndroidLiquidGlass` (public, MIT) |
| Run | [`Android CI` run 51899912517](https://github.com/uahz/AndroidLiquidGlass/actions/runs/51899912517) (`event = push`, workflow `Android CI`, `.github/workflows/android-ci.yml`) |
| Commit SHA | `8b88903b6168dbf8643e1e5c4f3c70b230b0df87` |
| Run wall timestamps | created `2026-12-26T04:58:58Z`, completed/updated `2026-12-26T05:16:49Z` |
| Overall conclusion | `status = completed`, `conclusion = success` |
| Job 1: `Build & JVM unit tests` (id `160460748210`) | `success`, `2026-12-26T04:59:03Z` → `2026-12-26T05:01:20Z`; Gradle build + unit test step `04:59:07Z` → `05:00:58Z` |
| Job 2: `Instrumented tests (API 34 emulator)` (id `160461551468`) | `success`, `2026-12-26T05:01:37Z` → `2026-12-26T05:16:48Z`; connected-test step `05:01:45Z` → ~`05:16:30Z` |

Counts below were read by downloading the run's uploaded HTML report artifacts (`unit-test-reports` id `17893241486`, `connected-test-reports` id `17894440282`) via the GitHub API and parsing each report's `index.html` and per-class rows — not inferred from green badges:

| Suite (from artifact path) | Classes & counts | Total tests | Failures | Ignored / Skipped | Report duration |
| --- | --- | --- | --- | --- | --- |
| `glass-core` JVM (`testDebugUnitTest`) | `GlassLensGeometryTest` 4, `GlassRenderCorePolicyTest` 4, `GlassShaderContractTest` 4, `GlassTabIndicatorMathTest` 7 | 19 | 0 | 0 | 0.113 s |
| `glass-compose` JVM (`testDebugUnitTest`) | `GlassFloatingTabBarDefaultsTest` 4 | 4 | 0 | 0 | 0.029 s |
| `glass-compose` instrumented (`connectedDebugAndroidTest`) | `GlassFloatingTabBarInstrumentedTest` 4 (1m11.96s), `GlassRefractionAndComponentsInstrumentedTest` 6 (1m37.59s) | 10 | 0 | 0 | 2m49.55s |
| `demo` instrumented (`connectedDebugAndroidTest`) | `DemoAppInstrumentedTest` 4 (2m56.00s), `DemoShowcaseEvidenceInstrumentedTest` 2 (5m9.94s), `PerfWindowsInstrumentedTest` 1 (58.781s) | 7 | 0 | 0 | 9m4.72s |
| **Total in Run 1** | 4 JVM classes + 5 instrumented classes | **23 JVM + 17 instrumented** | **0** | **0** | — |

Artifacts uploaded on Run 1: `unit-test-reports` (16,684 bytes zip), `connected-test-reports` (15,696 bytes zip), `liquid-glass-demo-debug` (demo debug APK, 9,445,695 bytes zip size).

> **Important caveat on Run 1 timings**: its two instrumented tasks ran **concurrently** on `emulator-5554` (proven by log timestamps in Run 2's identical script structure), so the per-suite durations above are from overlapping executions and must **not** be cited as isolated benchmark timings. Its pass counts (23/23 JVM, 17/17 instrumented) are real reported results.

#### Run 2 — `51902028997` (failed 1 test — exposed CI parallel execution on one emulator)

| Item | Real value |
| --- | --- |
| Run | [`Android CI` run 51902028997](https://github.com/uahz/AndroidLiquidGlass/actions/runs/51902028997) (`event = push`) |
| Commit SHA | `f75967b5404e5a18173a194feb1b6d95c276ea8e` (docs recording Run 1 + adding XML test-result paths to artifacts; **zero** library/test code changes vs. Run 1) |
| Run wall timestamps | started jobs `2026-12-26T05:18:59Z`, completed `2026-12-26T05:35:22Z` (~16 min) |
| Overall conclusion | `status = completed`, `conclusion = failure` |
| Job 1: `Build & JVM unit tests` (id `160467487336`) | `success`, `05:18:59Z` → `05:19:45Z`. From uploaded XML reports: **23/23 passed**, 0 failures/errors/skipped (`glass-core` 19, `glass-compose` 4) |
| Job 2: `Instrumented tests (API 34 emulator)` (id `160467771537`) | `failure`, `05:20:03Z` → `05:34:51Z`; connected-test step failed `05:20:17Z` → `05:34:42Z`; test report upload step still `success` |

From the XML reports in artifact `connected-test-reports` (id `17895130584`, 513,205 bytes zip) and `unit-test-reports` (id `17893873046`, 22,693 bytes zip):

| Suite | Passed | Failed | Failure detail |
| --- | --- | --- | --- |
| JVM unit tests (4 XML files) | 23/23 | 0 | none |
| `glass-compose` instrumented (`GlassFloatingTabBarInstrumentedTest` 4 + `GlassRefractionAndComponentsInstrumentedTest` 6) | 9/10 | 1 | `GlassFloatingTabBarInstrumentedTest#tapAndHorizontalDrag_moveLensContinuously_andUpdateSelectionAndSemantics` (`time=16.384 s`): `androidx.compose.ui.test.ComposeTimeoutException: Condition still not satisfied after 15000 ms` at `GlassFloatingTabBarInstrumentedTest.kt:248` — `waitUntil { composeRule.activity.hasWindowFocus() }` |
| `demo` instrumented (3 classes: `DemoAppInstrumentedTest` 4, `DemoShowcaseEvidenceInstrumentedTest` 2, `PerfWindowsInstrumentedTest` 1) | 7/7 | 0 | none |

In that failed test, `performClick` on tab 2 (`selectedIndex == 2`) and the lens settle check (`abs(indicatorPositionInSlots - 2f) < 0.05f`) **both passed** before line 248 — semantics clicks and `Animatable` frames do not require OS window focus. Only the raw touch-injection pre-check (`hasWindowFocus()`) failed, while the very next test (`touchesOutsideCapsule_...`, 2.593 s, real touch clicks) passed.

#### Root cause (proven by CI job log timestamps, not speculation)

`gradle.properties` sets **`org.gradle.parallel=true`**, and the Run 1/Run 2 workflow used one command:
`./gradlew :glass-compose:connectedDebugAndroidTest :demo:connectedDebugAndroidTest --stacktrace`

Downloaded job `160467771537` log lines show both tasks running at the **same time** on the **same** `emulator-5554`:
- `:glass-compose:connectedDebugAndroidTest` started at `05:22:25` ("Starting 10 tests") and finished at `05:25:30` (`Finished 10 tests`).
- `:demo:connectedDebugAndroidTest` started at `05:22:43` — **while `glass-compose` was still running** — and its first test (`draggableCapsule_...`, 49.403 s) ran from ~`05:22:43` to ~`05:23:32`, overlapping `glass-compose` test 3 (`05:23:30`–`05:23:47`).

Both test apps were installing packages, launching activities, injecting touches and running `PixelCopy` simultaneously on one foreground screen. `demo`'s activities took the foreground and stole window focus from `glass-compose`'s activity during the `hasWindowFocus()` check — and similarly could perturb `PerfWindowsInstrumentedTest` or pixel captures in both modules. Run 1 simply got lucky with relative timing.

#### Fix applied (no test assertions weakened)

1. `.github/workflows/android-ci.yml` now runs **two separate sequential Gradle invocations** inside the emulator-runner `script` block:
   ```sh
   ./gradlew :glass-compose:connectedDebugAndroidTest --stacktrace
   ./gradlew :demo:connectedDebugAndroidTest --stacktrace
   ```
   Process-level separation guarantees the first suite completely finishes and releases `emulator-5554` before the second starts, regardless of `org.gradle.parallel=true`.
2. `README.md`, `README.zh-CN.md`, `docs/getting-started.md`, and `docs/zh-CN/getting-started.md` were corrected to instruct sequential execution (or `--no-parallel`) on a single device, and to list `PerfWindowsInstrumentedTest` in per-class `am instrument` commands.
3. Local functional results reported earlier in this document were already collected via separate per-class `am instrument` runs on an idle emulator (`animator_duration_scale = 1`), so they were never subject to cross-module overlap. Also note: CI runs with `animator_duration_scale = 0` and SwiftShader software GPU, so CI timing is never used for hardware performance claims.

---

#### Run 3 — `51904094601` (first sequential run after fix — passed, non-overlapping)

| Item | Real value |
| --- | --- |
| Run | [`Android CI` run 51904094601](https://github.com/uahz/AndroidLiquidGlass/actions/runs/51904094601) (`event = push`) |
| Commit SHA | `b0ee39e23375062ca13f937c1f1097abe039f4f9` (sequential CI script + docs update; no library or test code changes) |
| Run wall timestamps | created `2026-12-26T05:38:44Z`, completed/updated `2026-12-26T05:54:49Z` (~16 min 5 s total) |
| Overall conclusion | `status = completed`, `conclusion = success` |
| Job 1: `Build & JVM unit tests` (id `160474087962`) | `success`, `2026-12-26T05:38:51Z` → `2026-12-26T05:39:44Z` |
| Job 2: `Instrumented tests (API 34 emulator)` (id `160474405929`) | `success`, `2026-12-26T05:39:58Z` → `2026-12-26T05:54:49Z` |

Counts and times below come from downloading `unit-test-reports` (artifact id `17894837895`, 22,693-byte zip) and `connected-test-reports` (artifact id `17895142404`, 521,790-byte zip) and parsing every `TEST-*.xml` file (`testcase` `classname` and `time` attributes):

| Suite | Classes & summed testcase times (from XML) | Total tests | Failures | Errors | Skipped | XML suite time / Gradle wall |
| --- | --- | --- | --- | --- | --- | --- |
| `glass-core` JVM | `GlassLensGeometryTest` 4, `GlassRenderCorePolicyTest` 4, `GlassShaderContractTest` 4, `GlassTabIndicatorMathTest` 7 | 19 | 0 | 0 | 0 | XML suite sum ~0.14 s |
| `glass-compose` JVM | `GlassFloatingTabBarDefaultsTest` 4 | 4 | 0 | 0 | 0 | 0.031 s |
| `glass-compose` instrumented | `GlassFloatingTabBarInstrumentedTest` 4 (1m12.14s), `GlassRefractionAndComponentsInstrumentedTest` 6 (1m37.49s) | 10 | 0 | 0 | 0 | XML `172.814 s` / Gradle `BUILD SUCCESSFUL in 3m 28s` |
| `demo` instrumented | `DemoAppInstrumentedTest` 4 (2m57.79s), `DemoShowcaseEvidenceInstrumentedTest` 2 (5m9.86s), `PerfWindowsInstrumentedTest` 1 (58.478s) | 7 | 0 | 0 | 0 | XML `547.324 s` / Gradle `BUILD SUCCESSFUL in 9m 16s` |
| **Total in Run 3** | 4 JVM classes + 5 instrumented classes | **23 JVM + 17 instrumented** | **0** | **0** | **0** | — |

Strict non-overlap verified from downloaded job `160474405929` log timestamps:
- `:glass-compose:connectedDebugAndroidTest`: `05:42:14` `Starting 10 tests on emulator-5554 - 14` → `05:45:07` `Finished 10 tests` → `05:45:08` `BUILD SUCCESSFUL in 3m 28s`.
- `:demo:connectedDebugAndroidTest` started **after** `glass-compose` had completely finished and released the device: `05:45:17` `Starting 7 tests on emulator-5554 - 14` → `05:54:24` `Finished 7 tests` → `05:54:25` `BUILD SUCCESSFUL in 9m 16s`.

Other verified artifacts on Run 3: `liquid-glass-demo-debug` (artifact id `17895031542`, 9,445,694-byte zip). The public branch badge URL (`.../actions/workflows/android-ci.yml/badge.svg?branch=main`) was fetched without auth and contained `Android CI - passing`. CI instrumented timing above is recorded only as proof of execution on SwiftShader software GPU with `animator_duration_scale = 0`, never as a hardware performance benchmark.

---

## 8. Hardware benchmarking checklist before any public performance claim

Before stating any frame rate, jank percentage, or "smooth on device" claim for `0.1.0-alpha01`:
1. Use a physical Android 14+ phone with hardware GPU acceleration (`-accel` hardware native, not TCG), with battery saver off and `animator_duration_scale` = `1`.
2. Measure with `PerfWindowsInstrumentedTest` (after extending `FrameMetricsMonitor` scope if measuring non-Lab pages, or using Android Studio Profiler / Macrobenchmark `FrameTimingMetric` / `adb shell dumpsys gfxinfo <pkg> framestats`) and capture **hardware** RenderThread completion times, not just `frameDurationUiNanos`.
3. Test realistic surface budgets (e.g. 3–6 visible glass surfaces) separately from stress screens (20+ surfaces), in both light and dark themes and over high-frequency scrolling text/stripes.
4. Report P50 / P90 / P99 frame durations, jank %, and PSS across multiple runs (not single-run worst frame or tiny 2-frame windows), plus device model, SoC, GPU driver/Android build, thermal state, and refresh rate (60 Hz vs 120 Hz).
