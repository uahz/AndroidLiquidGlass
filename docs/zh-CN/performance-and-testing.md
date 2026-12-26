# 性能配置与真实测试实测结果

> 语言：**简体中文** · [English](../performance-and-testing.md)
> 版本状态：`0.1.0-alpha01` —— 预发布 alpha 版，**不是**正式稳定版。

## 1. 必读前提——本文不声称任何硬件 GPU 性能指标

1. **本文所有数字均来自真实测量、未经修饰**：由 `androidx.metrics:metrics-performance`（`JankStats`）、`android.os.Debug.getPss()`、`Runtime` 内存计数器、`System.nanoTime()` 或 JUnit 计时在下述 Android 运行时中真实产生。没有任何外推或编造。
2. **当前环境没有 CPU 虚拟化加速，也没有硬件 GPU**：模拟器运行在 **TCG**（`-accel off`，宿主机纯软件模拟执行 x86_64 指令）与 **SwiftShader**（`-gpu swiftshader_indirect`，软件图形渲染）之上。AGSL `RenderEffect` 着色器与模糊阶段都在**软件光栅化**上执行，而不是硬件 GPU。
3. **因此下文中的帧耗时、卡顿率以及 10 秒空闲窗口仅 2–3 帧的吞吐，反映的是纯软件模拟负载，比真实带硬件 GPU 的 Android 14 手机慢几个数量级。** 绝不能拿这些数字宣传本库的帧率、流畅度或真机硬件性能。
4. **真机性能为未测量（UNMEASURED / 未测量）。** 当前环境未接入任何 Android 14+ 真机手机/平板，不存在任何真机 JankStats、FPS 或硬件 GPU 帧耗时实测数据。
5. **GitHub Actions CI 已有一次在 GitHub 托管 runner 上通过的串行运行。** 仓库地址：[`https://github.com/uahz/AndroidLiquidGlass`](https://github.com/uahz/AndroidLiquidGlass)（公开，MIT）。**第 3 次运行（`51904094601`，提交 `b0ee39e23375062ca13f937c1f1097abe039f4f9`）在改为两次串行 Gradle 调用后以 `conclusion = success` 完成**：下载并解析 XML 测试报告显示 **23/23 JVM 单元测试**与 **17/17 仪器测试**通过（0 失败/错误/跳过），且 job 日志证明两个模块零重叠。更早历史：第 1 次（`51899912517`）在模块重叠时侥幸通过；第 2 次（`51902028997`）因这种跨模块干扰失败 1 项。完整详情见 7.3 节。查看最新或特定提交的 CI 结果，请以 [Actions 页面](https://github.com/uahz/AndroidLiquidGlass/actions/workflows/android-ci.yml) 中对应 commit SHA 的运行记录为准。

---

## 2. 测量环境（设备与宿主机记录到的精确值）

通过 `adb shell getprop`、`wm size`、`wm density`、`/proc/meminfo`、`settings get global animator_duration_scale` 以及宿主进程 `cmdline` 读取记录：

| 参数 | 记录到的精确值 |
| --- | --- |
| 模拟器序列号 / AVD 名称 | `emulator-5554` / AVD `lg34` |
| QEMU 启动参数（运行进程 cmdline） | `qemu-system-x86_64-headless -avd lg34 -no-window -no-audio -no-boot-anim -accel off -gpu swiftshader_indirect -memory 2560 -cores 4 -no-snapshot -no-snapshot-save -no-metrics`（外加环境最初启动时的参数） |
| CPU 加速方式 | **`-accel off` —— TCG 纯软件 CPU 指令模拟（未启用 KVM/HVF）** |
| Guest GPU 后端 | **`swiftshader_indirect`（SwiftShader 软件渲染）**；logcat 中 `EGL_emulation` 输出软件模拟耗时统计 |
| Android 版本 / SDK | Android 14 / API `34`（`ro.build.version.sdk=34`） |
| CPU ABI | `x86_64`（`ro.product.cpu.abi=x86_64`），`ro.hardware=ranchu`，`ro.kernel.qemu=1` |
| 分辨率 / 屏幕密度 | `Physical size: 1080x2400`，`Physical density: 420`（density 倍率 `2.625`） |
| Guest 内存 | 配置 `-memory 2560` MB；`MemTotal: 2534120 kB`（约 2.47 GiB）；检查时 `MemAvailable` 约 1.33 GiB |
| CPU 拓扑 | 4 个 guest 核（`-cores 4`）；宿主机 `nproc = 4`，`Intel(R) Xeon(R) Processor`（4 物理核，每核 1 线程） |
| 宿主机内存 | `free -m` 显示 `Mem: 7941 MB`（约 7.75 GiB），`Swap: 3071 MB` |
| 全局 `animator_duration_scale` | `1`（运行前后均用 `adb shell settings get global animator_duration_scale` 核实） |
| 测试开始时 Demo 减少动态开关 | `false`（`DemoApp` 初始值），系统动画倍率为 `1` -> 背景动画处于**开启**状态 |
| 遥测采样期间的宿主机负载 | 刻意保持空闲——采样窗口内不运行任何 Gradle 构建、编译或 `uiautomator dump` |

该 AVD 存在的正常模拟器后台噪声（来自 `logcat`）：系统服务尝试绑定不存在的组件（如 `AiAiSmartspaceService` not found 警告）、`StatusBarIconController` 回调、`healthd` 电池日志等。测试期间我们未修改系统分区、未禁用系统 UI、未重启 adbd。

---

## 3. 指标定义与采集方法（严格对应源码）

### 3.1 JankStats（`FrameMetricsMonitor.kt`）

- 依赖：`androidx.metrics:metrics-performance:1.0.0`（`demo/build.gradle.kts` 中 `implementation(libs.androidx.metrics.performance)`）。
- 挂载方式：`JankStats.createAndTrack(window) { frameData -> monitor?.record(frameData.frameDurationUiNanos, frameData.isJank) }`。
  - `Last UI frame` 与 `Worst UI frame` 来自 **`FrameData.frameDurationUiNanos`**（`durationUiNanos / 1_000_000f` 毫秒）。这是 JankStats 报告的 **UI 线程段**帧耗时——**不包含**全部 RenderThread / 软件 GPU 排空耗时（因此 logcat 中 `OpenGLRenderer: Davey! duration=...` 可达 7–11 秒，而 `Last UI frame` 只有几百毫秒或数秒）。
  - 卡顿判定采用 `metrics-performance:1.0.0` 给出的 `FrameData.isJank` 布尔值，卡顿率 = `jankFrames * 100f / totalFrames`。
- 计数器（`totalFrames`、`jankFrames`、`lastFrameMs`、`worstFrameMs`）均为 `@Volatile`，由 `resetCounters()` 统一清零。
- **生命周期作用域**：`rememberFrameMetricsMonitor()` 只在 `LabPage` 内部调用。`LabPage` 进入组合时挂载 JankStats，离开组合时在 `DisposableEffect.onDispose` 中停止（`isTrackingEnabled = false`）。由于 `DemoApp` 通过 `when (selectedTab)`（`DemoApp.kt`）切换页面，切离 Lab 会销毁 `LabPage` 及其 monitor。因此 Lab 遥测**只统计当前那次 Lab 组合存活期间**的帧，不包含 Showcase 或 Controls 停留时间。
- UI 刷新循环：`LabPage` 通过 `LaunchedEffect(monitor, perfCardVisible)` 在 `Dispatchers.IO` 上每 `1200 ms` 调用一次 `monitor.snapshot()`，且**仅当** `perf_card` 这个 LazyColumn item 处于可见视口内（`derivedStateOf` 判断 `listState.layoutInfo.visibleItemsInfo`）时才轮询。把 `Debug.getPss()` 放到 IO 线程并按可见性门控，避免遥测轮询本身造成主线程卡顿或在离屏时白白消耗资源。

### 3.2 内存（`Debug.getPss()` 与 Java 堆）

- PSS：`Debug.getPss() / 1024f` MB —— 快照时刻进程的按比例分摊物理内存（含共享库分摊页、归属进程的图形缓冲区、Java/Native 堆）。
- Java 堆已用：`(Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024f * 1024f)` MB —— 仅 JVM 堆，不含 Native 或图形内存。Java 堆很低（例如 5–7 MB）而 PSS 约 80–100 MB 是正常现象，因为图层、位图和 RenderThread 缓冲区大头在 Java 堆之外。

### 3.3 背景层录制 CPU 时间（`GlassBackdrop.kt`）

- `lastBackdropRecordNanos` 用 `System.nanoTime()` 包围以下代码测得：
  ```kotlin
  layer.record(size = size.toIntSize()) { this@drawWithContent.drawContent() }
  drawLayer(layer)
  ```
  位于背景层的 `Modifier.drawWithContent` 中。
- **它测量什么**：`backdrop` 槽位的 CPU 端显示列表（display list）录制，加上向父画布发出 `drawLayer` 调用的时间。
- **它不测量什么**：RenderThread 光栅化、`RenderEffect` 模糊执行、AGSL `RuntimeShader` 片元求值或 GPU 完成时间。这些都在后续 RenderThread/软件 GPU 阶段发生。因此在 TCG 上 `Last backdrop record CPU time = 38–49 ms` 与数秒的 `Davey!` 帧同时出现是预期现象。

### 3.4 活动玻璃表面数与背景层尺寸

- `Active glass surfaces` = `GlassBackdropState.activeGlassSurfaceCount`（一个 `AtomicInteger`），统计共享该 backdrop 且当前**处于组合挂载状态**的 `liquidGlass` 表面数量。Lab 的 `LazyColumn` 内含大量 `GlassCard`、`GlassButton`、`GlassSlider`、`GlassSwitch` 玻璃表面，同时挂载多少取决于滚动位置与 LazyColumn 预组合（prefetch）——这就是为什么我们在一个滚动位置测到 `27`，在底部 `perf_stats_text` 附近测到 `22`–`23`。
- **这是刻意的压力场景**：同屏 22–27 个玻璃表面远高于我们建议的实际业务并发预算（见第 6 节）。
- `Backdrop layer` = `1080x2400 px`（共享背景 `GraphicsLayer` 与窗口像素尺寸一致）。每个玻璃组件自己的离屏内存仍由其**局部加边距图层**（`GlassRenderPadding`）约束，而不是每个组件各建一个全屏离屏层。

### 3.5 为什么干净 10 秒空闲窗口里 JankStats 只有 2–3 帧

`DemoBackdropScene.kt` 的动画时钟采用自节拍循环：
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
`animSeconds` 只在绘制阶段被读取（`Canvas` / `graphicsLayer` 的 `translationX`），因此不会每帧触发背景组件树重组——这在真机上是对的优化。但 `animSeconds` 在 **`withFrameMillis` 内部推进**，只有真正产出一个新的 Choreographer 帧才会回调一次。在这台 TCG + SwiftShader 模拟器上，用软件渲染 1080x2400 背景加 22–23 条玻璃 `RenderEffect` 链每帧需要几百毫秒到数秒，于是这个循环在 10 秒空闲窗口里只能完成 **2–3 帧**。

另外两点 JankStats 时序事实解释了下表中的极端数值：
1. **迟到帧（straggler）**：JankStats 在帧完成时才回调 `FrameData`。在 `Reset counters` **之前**提交（例如模式切换或 `performScrollToNode` 期间），却在清零**之后**才完成的帧，会被计入清零后的计数器。这就是 `RefractionOnly` 窗口里 `Worst UI frame = 8565.87 ms` 而 `Last UI frame = 899.67 ms` 的原因。
2. **样本量极小**：一个窗口只有 2–3 帧时，`Jank frames = 2 (100.0%)` 与 `1 (50.0%)` 的对比没有任何统计意义，**不能**用来断言 `Full`、`RefractionOnly`、`LowPowerBlur` 谁更快。我们原样如实列出，因为这正是设备实测产生的数字。

### 3.6 帧同步的 PixelCopy 抓屏辅助函数

测试通过 `TestPixelCapture.kt` 和 `DemoPixelCapture.kt` 中的帧同步辅助函数（`awaitFrameCompleted`、`captureWindowAfterFrames`、`captureWindowUntil`）调用 `PixelCopy` 抓取真实窗口像素，确保断言作用在一帧确实完成提交且 `PixelCopy` 回调返回之后——而不是失效前的旧画面。像素数值断言（左右下留白、无底板/色带、折射 MAE、深色模式亮度下降、条纹偏移）**均未放宽**；辅助函数只同步“何时读取该帧”。在 TCG 软件渲染下，`captureWindowUntil` 会反复抓帧直到谓词满足或超时，这也是包含全分辨率窗口抓屏的测试耗时数分钟的原因。

---

## 4. 真实实测性能遥测数据（Lab 页面）

### 4.1 重置计数器后的干净 10 秒窗口（`PerfWindowsInstrumentedTest`）

- 测试文件：`demo/src/androidTest/kotlin/io/github/androidliquidglass/demo/PerfWindowsInstrumentedTest.kt`
- 测试方法：`captureCleanResetCounterWindowsAcrossRenderModes`
- 每个窗口的执行步骤：
  1. 将 `lab_list` 滚动到 `perf_stats_text`（性能卡片保持在视口内），执行 `composeRule.waitForIdle()`。
  2. 对 `lab_reset_perf_button` 执行 `performClick()`（内部调用 `monitor.resetCounters()` 并立即刷新一次快照），再执行 `composeRule.waitForIdle()`。
  3. 在仪器测试线程记录 `startMs = SystemClock.elapsedRealtime()`；`SystemClock.sleep(10_000)` 睡眠 10 秒，让应用主线程自由运行帧；宿主机全程保持空闲（不运行任何 Gradle/adb/uiautomator 负载）。
  4. 对 `lab_refresh_perf_button` 执行 `performClick()`（在主线程同步执行 `snapshot = monitor.snapshot()`，含当时的 `Debug.getPss()`）；记录 `endMs`。
  5. 原样读取 `perf_stats_text` 语义的 `Text` 写入 `demo_perf_clean_windows.txt`。测试同时断言 `GlassRenderMode.Full.isFullLiquidGlass == true`、`RefractionOnly`/`LowPowerBlur` 的 `isFullLiquidGlass == false`，以及 LowPowerBlur 下确实显示 `NOT FULL LIQUID GLASS` 警告文本。
- 运行结果：`Time: 197.613` s，`OK (1 test)`（UTC 墙钟 `2026-12-26 03:44:19` → `03:49:17`，`emulator-5554`，`animator_duration_scale = 1`）。

原始输出（`demo_perf_clean_windows.txt`）：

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

汇总表（以上数字全部测自 TCG `-accel off` + SwiftShader 软件环境，**非硬件 GPU**）：

| 模式（Lab 页，挂载玻璃表面约 22–23 个） | 墙钟窗口 | JankStats 总帧数 | 卡顿帧（比例） | 最近 / 最差 UI 帧（ms） | PSS（MB） | Java 堆（MB） | 背景层录制 CPU（ms） |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `Full`（模糊 + AGSL） | 10.549 s | 2 | 1（50.0%） | 461.15 / 461.15 | 79.3 | 5.4 | 47.648 |
| `RefractionOnly`（`isFullLiquidGlass = false`） | 10.540 s | 3 | 1（33.3%） | 899.67 / 8565.87 | 76.5 | 5.0 | 48.980 |
| `LowPowerBlur`（`isFullLiquidGlass = false`，无 AGSL） | 10.568 s | 2 | 2（100.0%） | 732.13 / 732.13 | 80.2 | 6.8 | 48.307 |
| **Android 14+ 真机硬件设备（任意模式）** | **未测量（UNMEASURED）** | **未测量** | **未测量** | **未测量** | **未测量** | **未测量** | **未测量** |

Lab 测试期间同一模拟器上的 `logcat` 实测上下文（Demo 进程 `pid 4672`，UTC `10:28:36`–`10:28:57`）：
- `Choreographer: Skipped 373 frames!`、`Skipped 286 frames!`、`Skipped 247 frames!`、`Skipped 220 frames!`
- `OpenGLRenderer: Davey! duration=10775ms` / `9093ms` / `8023ms` / `7688ms`（这 4 条日志里 `DrawStart` → `IssueDrawCommandsStart` 仅 **0.28–0.59 s**，而 `IssueDrawCommandsStart` → `GpuCompleted` 在 SwiftShader 软件 GPU 上耗时 **3.61–3.92 s**——例如 `IssueDrawCommandsStart=2555167238869` 到 `GpuCompleted=2559082813244` 相差 **3.916 s**，出现在 `duration=10775ms` 那一帧中）。这直接证明在 TCG 上 RenderThread/软件 GPU 执行段主导了整帧完成时间，因此仅看 `frameDurationUiNanos` 会大幅低估端到端帧延迟。

### 4.2 `DemoShowcaseEvidenceInstrumentedTest` 的整次 Lab 访问累计遥测

来源：`DemoShowcaseEvidenceInstrumentedTest.captureControlsOverlaysAndLabModesAndPerfTelemetry` 写出的 `demo_perf_stats.txt` 与 `demo_lab_perf_stats.png`（运行于 UTC 2026-12-25）。

该测试中 `FrameMetricsMonitor` 在首次点击进入 Lab（点击 `glass_tab_2`）时挂载，在 9 秒睡眠前**没有**点击 `Reset counters`。因此统计的是该 `LabPage` 组合实例存活期间的整次 Lab 访问累计值：
截取 `Full` 截图 → 打开 `LowPowerBlur`（点击 `lab_low_power_switch`、滚动并截取 `render_mode_warning`）→ 点击 `lab_mode_full` 恢复 `Full` → `performScrollToNode(perf_stats_text)` → 仪器线程 `Thread.sleep(9000)`（应用主线程继续跑帧）→ `waitForIdle()` → 读取 `perf_stats_text` 语义（最后一次由 1200 ms 轮询循环刷新）→ `captureWindowAfterFrames(minFrames = 3)` 抓屏。

`demo_perf_stats.txt` 原文：

```text
JankStats trackingAvailable = true
Total frames = 143, Jank frames = 45 (31.5%)
Last UI frame = 23.61 ms, Worst UI frame = 4659.89 ms
PSS = 100.5 MB, Java heap used = 5.6 MB
Active glass surfaces = 27
Backdrop layer = 1080x2400 px
Last backdrop record CPU time = 38.398 ms
```

同一页面的 View 树采样检查报告（`demo_sampling_report.txt`）：

```text
SurfaceView=0（不可采样）, TextureView=0（通常可采样）, VideoView=0（SurfaceView 子类，不可采样）, WebView=0
hasUncapturableSurface = false
```
这与 Demo 结构完全一致：Demo 主窗口的 `RenderNode` 树内全部由 Compose `Canvas`/`Image`/文本渲染，没有 `SurfaceView`、`VideoView` 或 `WebView`（当前检测树中 `TextureView`/`WebView` 均为 `0`；`SAMPLED_WITH_LIMITS` 情形由 `GlassSamplingScenario` 相关单元测试和仪器测试覆盖，不靠这棵特定 View 树触发）。

### 4.3 遥测数值的截图佐证

见 [设计文档第 5.3 节](design-and-ios26-comparison.md) 或仓库内 `docs/images/demo_lab_perf_stats.png`——图中可以清楚看到完全相同的字符串（`Total frames = 143, Jank frames = 45 (31.5%)`、`Worst UI frame = 4659.89 ms`、`PSS = 100.5 MB`、`Active glass surfaces = 27`）绘制在设备上真实的玻璃 `GlassCard` 内。

### 4.4 如何自行复现测量

在任意 Android 14+ 设备或模拟器上执行（若要得到硬件 GPU 数据，请使用开启硬件加速的**真机**）：
```bash
# 1. 运行 Full / RefractionOnly / LowPowerBlur 重置计数器后的干净 10 秒窗口：
./gradlew :demo:installDebug :demo:installDebugAndroidTest
adb shell am instrument -w -r \
  -e class io.github.androidliquidglass.demo.PerfWindowsInstrumentedTest \
  io.github.androidliquidglass.demo.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/io.github.androidliquidglass.demo/files/screenshots/demo_perf_clean_windows.txt .

# 2. 运行完整 Showcase 证据与遥测测试（同时写出 demo_perf_stats.txt）：
adb shell am instrument -w -r \
  -e class io.github.androidliquidglass.demo.DemoShowcaseEvidenceInstrumentedTest \
  io.github.androidliquidglass.demo.test/androidx.test.runner.AndroidJUnitRunner

# 3. 或手动操作：打开 Demo -> Lab 标签 -> 滑到「实时性能与帧指标」卡片 ->
#    点「Reset counters」-> 交互/滚动 N 秒 -> 点「Refresh」立即读取精确快照。
```

若要在真机上获得有参考价值的基准数据，建议把同时挂载的玻璃表面降到真实业务量级（例如悬浮 Tab Bar + Top Bar + 1–3 张可见卡片 = 3–6 个表面，而不是 Lab 的 22–27 个），保持非省电模式且 `adb shell settings put global animator_duration_scale 1`（动画开启）。清零计数器应在滚动停止、`waitForIdle()` 完成后进行；若想严格排除迟到帧，可在清零后先静置片刻让在途帧排空再开始计时窗口（当前 `PerfWindowsInstrumentedTest` 保留 `waitForIdle()` 后即清零计时，因此如实记录了迟到帧的影响）。

---

## 5. 测试结果汇总（本地真实运行）

### 5.1 JVM 单元测试（`src/test`）——全部通过

实际执行命令（在 `/data/AndroidLiquidGlass` 下，限制 Gradle 内存以避免与模拟器并发 OOM）：
```bash
./gradlew -Dorg.gradle.jvmargs="-Xmx1536m -XX:MaxMetaspaceSize=512m" \
  -Dkotlin.daemon.jvmargs="-Xmx1024m" --max-workers=2 \
  :glass-core:testDebugUnitTest :glass-compose:testDebugUnitTest \
  :glass-core:publishToMavenLocal :glass-compose:publishToMavenLocal
```
- Gradle 结果：`BUILD SUCCESSFUL in 25s`。
- 直接解析 JUnit XML 文件（`*/build/test-results/testDebugUnitTest/TEST-*.xml`）得到的精确计数：

| 模块 | 测试类 | 测试数 | 失败 | 错误 | 跳过 |
| --- | --- | --- | --- | --- | --- |
| `glass-core` | `GlassShaderContractTest` | 4 | 0 | 0 | 0 |
| `glass-core` | `GlassLensGeometryTest` | 4 | 0 | 0 | 0 |
| `glass-core` | `GlassRenderCorePolicyTest`（声明于 `GlassLensGeometryTest.kt` 内） | 4 | 0 | 0 | 0 |
| `glass-core` | `GlassTabIndicatorMathTest` | 7 | 0 | 0 | 0 |
| `glass-compose` | `GlassFloatingTabBarDefaultsTest` | 4 | 0 | 0 | 0 |
| **合计** | **5 个测试类** | **23** | **0** | **0** | **0** |

新增的回归防护测试 `GlassShaderContractTest.shaderUsesAgslFloatLiteralsWithoutCppSuffix` 去掉 `liquid_glass.agsl` 中的 `//` 注释后，断言正则 `\d+\.\d+[fF]\b` 匹配不到任何内容——防止再次出现 AGSL 不支持的 C++ `f` 浮点后缀（如 `0.12f`）导致真机 `RuntimeShader` 编译失败。

### 5.2 仪器测试——在 API 34 模拟器上全部通过

运行 `am instrument` 前，已通过 `adb install -r -t` 安装 debug APK，并对包 `io.github.androidliquidglass.compose.test`、`io.github.androidliquidglass.demo`、`io.github.androidliquidglass.demo.test` 执行 `adb shell cmd package compile -m speed -f <pkg>` 进行 AOT 编译，减少解释/JIT 执行对 UI 测试的干扰。

按顺序通过 `adb shell am instrument -w -r -e class <FQN> <testPkg>/androidx.test.runner.AndroidJUnitRunner` 执行的类（UTC 2026-12-25，`animator_duration_scale = 1`）：

| 测试套件（类全名） | 测试包名 | 测试数 | 结果 | JUnit `Time:`（秒） | 墙钟区间（UTC 起 → 止） | 墙钟耗时 |
| --- | --- | --- | --- | --- | --- | --- |
| `io.github.androidliquidglass.compose.GlassFloatingTabBarInstrumentedTest` | `io.github.androidliquidglass.compose.test` | 4 | `OK (4 tests)` | 142.17 | `10:19:56` → `10:22:26` | 150 s |
| `io.github.androidliquidglass.compose.GlassRefractionAndComponentsInstrumentedTest` | `io.github.androidliquidglass.compose.test` | 6 | `OK (6 tests)` | 183.181 | `10:22:26` → `10:25:36` | 190 s |
| `io.github.androidliquidglass.demo.DemoAppInstrumentedTest` | `io.github.androidliquidglass.demo.test` | 4 | `OK (4 tests)` | 394.188 | `10:25:36` → `10:32:18` | 402 s |
| `io.github.androidliquidglass.demo.DemoShowcaseEvidenceInstrumentedTest` | `io.github.androidliquidglass.demo.test` | 2 | `OK (2 tests)` | 469.954 | `10:32:18` → `10:40:16` | 478 s |
| **小计（功能与证据套件）** | — | **16** | **通过 16，失败 0** | **1189.493 s** | `10:19:56` → `10:40:16` | **1220 s（20 分 20 秒）** |
| `io.github.androidliquidglass.demo.PerfWindowsInstrumentedTest`（4 类跑完后新增的干净窗口基准类） | `io.github.androidliquidglass.demo.test` | 1 | `OK (1 test)` | 197.613 | `03:44:19` → `03:49:17`（12-26 UTC） | 298 s |
| **全部 5 个仪器测试类总计** | — | **17** | **通过 17，失败 0** | **1387.106 s** | 同一模拟器配置下的两段顺序执行 | — |

关于报告诚实性的说明：
- 16 个功能/证据测试在单个顺序脚本中一次跑完（UTC `10:19:56`–`10:40:16`）。`PerfWindowsInstrumentedTest`（1 个测试）是之后才编写的，用于采集非累计的重置窗口数据；它单独编译、安装、AOT 编译（对两个 Demo 包执行 `cmd package compile -m speed -f`）后独立运行。每个套件都在其最终代码上跑通，这里明确区分两批运行，而不是让人误以为 17 个测试是在同一次 `am instrument` 调用里跑完的。
- 逐项覆盖说明见 [README 第 10.1 节](../../README.zh-CN.md)：
  - Tab Bar（4 项）：像素级验证留白及 `Full`/`LowPowerBlur` 下零全宽底板/遮罩/渐变带、胶囊外触摸穿透、点击与连续水平拖动透镜及选中语义、减少动态 + 1.6 倍字体缩放。
  - 折射与组件（6 项）：`bundledAgslShader_compilesCleanlyOnDevice` 真机着色器编译、条纹边缘位移折射 vs. 中心对齐、同窗口 `GlassDialog`/`GlassMenu`/`GlassSheet` 折射与关闭、无 `GlassBackdrop` 抛 `MissingGlassBackdropException`、`backdrop` 插槽内抛含 `"backdrop slot"` 的 `IllegalStateException`、9 种 `GlassSamplingScenario` 诚实性。
  - Demo（4 项）+ Showcase 证据（2 项）+ 干净性能窗口（1 项）：3 页切换与悬浮 Tab Bar 后方滚动、可拖动胶囊触摸与无障碍移动并校验像素折射、全部控件与浮层交互、Lab 材质滑条/徽章/低功耗警告/深色/高对比/减少动态/采样报告、PixelCopy 展示证据图与遥测文件、3 个干净的 10 秒模式窗口。

### 5.3 本地验证中发现并真实修复的问题

如实记录这些问题，以解释代码与测试当前的形态：
1. **AGSL 浮点后缀**：`liquid_glass.agsl` 原先写了 `0.12f`（C++ 风格后缀）。Android 14 的 AGSL `RuntimeShader` 编译器拒绝 `f` 后缀（`expected ';', but found 'f'`）。已改为 `0.12`，并补上 JVM 回归测试与设备端 `bundledAgslShader_compilesCleanlyOnDevice` 检查。修复前 `Full` 玻璃因编译失败退回直通绘制，导致 Tab Bar 在纯蓝背景上几乎看不见；修复后 `tabbar_no_plate_Full.png` 清晰呈现折射玻璃胶囊与光学选中透镜。
2. **着色器错误的可观测性**：`GlassSurfaceRenderer.ensureShader()` 在编译失败时打印 `Log.e("GlassSurfaceRenderer", "AGSL shader compilation failed; rendering passthrough fallback (NOT Liquid Glass)", t)`，并设置 `backdropState.shaderError`（Demo Lab 显示红色非玻璃横幅 `AGSL Shader 编译/运行错误`，绝不假装液态玻璃正常工作）。着色器失败时的直通回退被明确标识为非液态玻璃。
3. **遥测主线程争抢**：`FrameMetricsMonitor` 计数器改为 `@Volatile`；`LabPage` 的快照轮询移到 `Dispatchers.IO`，并按 `perfCardVisible` 门控（仅当 `perf_card` item 在 `LazyColumn` 可见视口内），周期 1200 ms，避免 `Debug.getPss()` 轮询抢占主线程或在离屏时运行。
4. **抓屏帧同步**：测试抓屏辅助函数等待 Choreographer 帧完成与 `PixelCopy` 回调（`awaitFrameCompleted`、`captureWindowAfterFrames`、`captureWindowUntil`），不再依赖固定 sleep 或过期 Bitmap。
5. **Maven POM 传递坐标**：在两个库的 `build.gradle.kts` 中显式设置 `project.group` 和 `project.version`（取自 `POM_GROUP_ID`/`POM_VERSION`），使 `glass-compose` 的 POM/`.module` 中声明具体的 `glass-core` `groupId`/`version`（已验证 XML 并用独立外部 App 工程打出 APK 实测通过——见[发布指南](publishing.md)）。

### 5.4 本地 Maven 发布与外部消费验证

- 实际执行 `:glass-core:publishToMavenLocal` 与 `:glass-compose:publishToMavenLocal`，结果 `BUILD SUCCESSFUL`。生成于 `~/.m2/repository/io/github/androidliquidglass/`：
  - `glass-core/0.1.0-alpha01/` —— `.aar`、`-sources.jar`、`.pom`、`.module`。
  - `glass-compose/0.1.0-alpha01/` —— `.aar`、`-sources.jar`、`.pom`、`.module`。
- 已核实 `glass-compose-0.1.0-alpha01.pom` 中包含 `<groupId>io.github.androidliquidglass</groupId>`、`<artifactId>glass-core</artifactId>`、`<version>0.1.0-alpha01</version>`（无 `unspecified`）。
- 已验证**完全独立的**外部消费方 Android App 工程从 `mavenLocal()` 解析依赖，`BUILD SUCCESSFUL` 编译出 `app-debug.apk`（其中调用了 `LiquidGlassTheme`、`GlassBackdrop`、`Modifier.liquidGlass`、`GlassFloatingTabBar`），且 APK 内包含 `assets/shaders/liquid_glass.agsl`。

---

## 6. 性能可调参数（代码中真实存在的旋钮）

1. **`GlassRenderMode`**：
   - `GlassRenderMode.Full`（`isFullLiquidGlass = true`）：`RenderEffect` 链（`RenderEffect.createChainEffect(shaderEffect, blurEffect)`——先执行模糊，再由 AGSL 通过子着色器 `"backdrop"` 采样模糊后的输入）。视觉最完整、GPU 开销最高；在 `Full` 中当 `blurRadius >= 0.5f` 时启用模糊。
   - `GlassRenderMode.RefractionOnly`（`isFullLiquidGlass = false`）：去掉模糊阶段，保留 AGSL 折射与光照。仍是真折射，但**不是**完整液态玻璃（Demo Lab 显示警告横幅）。
   - `GlassRenderMode.LowPowerBlur`（`isFullLiquidGlass = false`）：使用 `clipPath(shapePath)` + 模糊 `RenderEffect` + `drawRect(tint)`，**没有 AGSL 着色器阶段**、无折射。必须由开发者/用户**显式启用**（绝不自动切换）；在 `GlassFloatingTabBar` 背后绝不画全宽底板。
2. **`GlassMaterialSpec` 参数**（通过 `LiquidGlassTheme(material = ...)` 或单组件 `material = ...` 覆盖）：
   - `blurRadius`：在 `Full` 中 `< 0.5 px` 时完全跳过模糊 `RenderEffect` 阶段（省去每个玻璃表面的一次离屏模糊 pass）。
   - `refraction`、`lensDepth`：影响 SDF 法线/折射位移与透镜内部放大；调小不会减少 pass 数，但可降低文字边缘位移强度。
   - `dispersion`：`<= 0.01 px` 时 AGSL 跳过额外的 R/B 色散采样（每像素省去 2 次 `backdrop.eval(...)` 纹理采样）。
   - `outerShadowIntensity`：影响阴影绘制与渲染留白中的阴影预算。
3. **同时挂载的玻璃表面数量（`Active glass surfaces`）**：每个挂载的 `liquidGlass` 表面拥有自己的局部加边距 `GraphicsLayer` 与 `RenderEffect` 链。建议同屏可见玻璃表面保持适度（如 Tab Bar + Top Bar + 1–3 张卡片），避免在密集非懒加载页面里一次铺几十个玻璃卡片——Lab 的 22–27 个表面就是软件模拟器上的重型压力示例。
4. **背景复杂度与刷新率**：背景在每帧发生绘制失效时重录一次到 `backdropLayer`（`layer.record { drawContent() }` + `drawLayer`）。保持 `backdrop` 绘制指令轻量；像 `DemoBackdropScene` 那样在绘制阶段（`graphicsLayer`/`Canvas`）读取动画状态，避免每帧重组背景树。真机上可降低非必要的常驻环境动画频率或响应 `isGlassReduceMotionEnabled()`。
5. **渲染留白（`GlassRenderPadding.paddingPx`）**：每个表面的局部图层留白由模糊项（`Full`/`RefractionOnly` 为 `blurRadius*2.5`，`LowPowerBlur` 为 `max(1,blur)*3+16`）、折射项（启用折射时 `refraction*1.9+20`，`LowPowerBlur` 中为 `0`）与阴影项（`density*24`）取最大后向上取整得到，最小 `24 px`。降低模糊/折射能缩小加边距图层面积（模糊和 AGSL 需要处理的像素更少）。离屏内存始终只覆盖**局部玻璃表面 + 边距**，绝不为每个组件分配全屏离屏缓冲。
6. **透镜与按压动画避免每帧重组**：在 `lensProvider` / `pressProvider` lambda（绘制阶段求值）内读取 `Animatable` 值。`GlassSurfaceRenderer` 复用 `RuntimeShader` 和 `RenderEffect` 实例并原地更新 uniform，不逐帧重编译着色器。

---

## 7. 减少动态、`animator_duration_scale` 与 CI 行为

### 7.1 减少动态如何判定

`rememberSystemReduceMotion()`（`glass-compose/.../a11y/GlassAccessibility.kt`）用 `ValueAnimator.getDurationScale() == 0f` 初始化状态，并注册 `ValueAnimator.DurationScaleChangeListener` 监听 `scale == 0f` 变化。`isGlassReduceMotionEnabled()` 返回 `LocalLiquidGlassTheme.current.motion.reduceMotion || systemReduce`。

当系统动画倍率为 `0` 时：
- 关闭/减弱速度拉伸过冲与弹性过冲，透镜位置无弹性过冲地落定。
- 在 Demo 中，`effectiveReduceMotion = reduceMotion || isGlassReduceMotionEnabled()` 变为 `true`，`DemoBackdropScene` 将 `animSeconds` 固定为 `3.5f` 并停止推进环境背景动画（静态插画与条纹仍正常渲染和被折射）。

### 7.2 本地运行 vs. GitHub Actions 的 `disable-animations: true`

- **本文报告的本地运行**使用 `animator_duration_scale = 1`（`adb shell settings get global animator_duration_scale` 实测为 `1`）、Demo `reduceMotion = false`——环境背景动画处于**开启**状态。
- **`.github/workflows/android-ci.yml`** 中 `reactivecircus/android-emulator-runner@v2` 配置了 `disable-animations: true`，它会把 CI 模拟器的 `animator_duration_scale` 设为 `0`。这会触发 `rememberSystemReduceMotion()` -> `true`：
  - Compose `Animatable` 弹簧按零时长缩放（立即吸附/落定，一般会让 `waitUntil` 对稳定位置的断言更快、更不易抖动超时）。
  - Tab Bar 拖动断言（`tapAndHorizontalDrag_...`）检查的是手指按住拖动**过程中**的 `effectivePositionInSlots`，由指针位置直接驱动而非弹簧动画驱动——设计上在减少动态开启时依然成立。
  - 系统减少动态开启时背景环境动画暂停（这本身就是要遵守的无障碍契约）。检查折射像素变化的测试依靠把玻璃移到新背景区域（位置移动带来的 MAE 变化），而不是依赖背景动画——例如 `draggableCapsule_...` 和 `captureShowcaseLightDarkAndDraggableCapsule` 比较的是移动后新位置的像素。
- **已核实的串行 GitHub Actions CI（第 3 次运行 `51904094601`，提交 `b0ee39e...`）**：在 GitHub 托管的启用 KVM 的 runner 上以 `disable-animations: true`（`animator_duration_scale = 0`）执行，**全部 17 项仪器测试通过**（另有 23/23 JVM 单测通过），两个模块严格串行。更早的第 1 次在重叠时 17/17 通过、第 2 次因重叠 16/17 通过（见 7.3 节）。**没有放宽任何测试断言**。上文本地 JVM（23/23）与本地 TCG 仪器测试（`scale = 1`、通过逐类独立 `am instrument` 串行执行得到 17/17）结果不受影响，单独记录于上文。

### 7.3 已核实的 GitHub Actions CI 运行与并发问题修复

#### 第 1 次运行 —— `51899912517`（通过，但两个模块在同一台模拟器上重叠执行）

| 项目 | 真实值 |
| --- | --- |
| 仓库地址 | `https://github.com/uahz/AndroidLiquidGlass`（公开，MIT） |
| 运行记录 | [`Android CI` run 51899912517](https://github.com/uahz/AndroidLiquidGlass/actions/runs/51899912517)（`event = push`，工作流 `Android CI`，`.github/workflows/android-ci.yml`） |
| Commit SHA | `8b88903b6168dbf8643e1e5c4f3c70b230b0df87` |
| 运行墙钟时间 | 创建于 `2026-12-26T04:58:58Z`，完成/更新于 `2026-12-26T05:16:49Z` |
| 总体结论 | `status = completed`，`conclusion = success` |
| Job 1：`Build & JVM unit tests`（id `160460748210`） | `success`，`2026-12-26T04:59:03Z` → `2026-12-26T05:01:20Z`；Gradle 构建 + 单测步骤 `04:59:07Z` → `05:00:58Z` |
| Job 2：`Instrumented tests (API 34 emulator)`（id `160461551468`） | `success`，`2026-12-26T05:01:37Z` → `2026-12-26T05:16:48Z`；连接测试步骤 `05:01:45Z` → 约 `05:16:30Z` |

下表数字来自通过 GitHub API 实际下载本次运行的 HTML 测试报告构件（`unit-test-reports` id `17893241486`、`connected-test-reports` id `17894440282`）并解析其中的 `index.html` 与分类行，**不是**仅凭 job 绿灯推断：

| 测试套件（构件内路径） | 测试类与数量 | 总测试数 | 失败数 | 忽略 / 跳过 | 报告耗时 |
| --- | --- | --- | --- | --- | --- |
| `glass-core` JVM（`testDebugUnitTest`） | `GlassLensGeometryTest` 4、`GlassRenderCorePolicyTest` 4、`GlassShaderContractTest` 4、`GlassTabIndicatorMathTest` 7 | 19 | 0 | 0 | 0.113 s |
| `glass-compose` JVM（`testDebugUnitTest`） | `GlassFloatingTabBarDefaultsTest` 4 | 4 | 0 | 0 | 0.029 s |
| `glass-compose` 仪器测试（`connectedDebugAndroidTest`） | `GlassFloatingTabBarInstrumentedTest` 4（1m11.96s）、`GlassRefractionAndComponentsInstrumentedTest` 6（1m37.59s） | 10 | 0 | 0 | 2m49.55s |
| `demo` 仪器测试（`connectedDebugAndroidTest`） | `DemoAppInstrumentedTest` 4（2m56.00s）、`DemoShowcaseEvidenceInstrumentedTest` 2（5m9.94s）、`PerfWindowsInstrumentedTest` 1（58.781s） | 7 | 0 | 0 | 9m4.72s |
| **第 1 次运行合计** | 4 个 JVM 测试类 + 5 个仪器测试类 | **23 JVM + 17 仪器** | **0** | **0** | — |

第 1 次上传的构件：`unit-test-reports`（zip 16,684 字节）、`connected-test-reports`（zip 15,696 字节）、`liquid-glass-demo-debug`（Demo debug APK，zip 9,445,695 字节）。

> **第 1 次运行耗时数据的限制**：其两个模块的仪器任务在 `emulator-5554` 上**并发重叠执行**（与第 2 次相同的脚本结构，日志时间戳证实了重叠），因此上表中的套件耗时来自重叠执行，**不能**当作隔离基准耗时引用。其通过数（23/23 JVM、17/17 仪器）是真实上报结果。

#### 第 2 次运行 —— `51902028997`（失败 1 项——暴露了 CI 在单模拟器上并行执行模块测试的问题）

| 项目 | 真实值 |
| --- | --- |
| 运行记录 | [`Android CI` run 51902028997](https://github.com/uahz/AndroidLiquidGlass/actions/runs/51902028997)（`event = push`） |
| Commit SHA | `f75967b5404e5a18173a194feb1b6d95c276ea8e`（仅更新记录第 1 次结果的文档并把 XML 测试结果路径加入构件归档；相对第 1 次**没有任何**库或测试代码改动） |
| 运行墙钟时间 | Job 最早开始 `2026-12-26T05:18:59Z`，完成于 `2026-12-26T05:35:22Z`（约 16 分钟） |
| 总体结论 | `status = completed`，`conclusion = failure` |
| Job 1：`Build & JVM unit tests`（id `160467487336`） | `success`，`05:18:59Z` → `05:19:45Z`。下载的 XML 报告显示 **23/23 通过**，0 失败/错误/跳过（`glass-core` 19、`glass-compose` 4） |
| Job 2：`Instrumented tests (API 34 emulator)`（id `160467771537`） | `failure`，`05:20:03Z` → `05:34:51Z`；连接测试步骤 `05:20:17Z` → `05:34:42Z` 失败；测试报告上传步骤仍为 `success` |

数据来自构件 `connected-test-reports`（id `17895130584`，zip 513,205 字节）和 `unit-test-reports`（id `17893873046`，zip 22,693 字节）中的 XML 报告：

| 套件 | 通过数 | 失败数 | 失败详情 |
| --- | --- | --- | --- |
| JVM 单元测试（4 个 XML 文件） | 23/23 | 0 | 无 |
| `glass-compose` 仪器测试（`GlassFloatingTabBarInstrumentedTest` 4 项 + `GlassRefractionAndComponentsInstrumentedTest` 6 项） | 9/10 | 1 | `GlassFloatingTabBarInstrumentedTest#tapAndHorizontalDrag_moveLensContinuously_andUpdateSelectionAndSemantics`（`time=16.384 s`）：`androidx.compose.ui.test.ComposeTimeoutException: Condition still not satisfied after 15000 ms`，位于 `GlassFloatingTabBarInstrumentedTest.kt:248` —— `waitUntil { composeRule.activity.hasWindowFocus() }` |
| `demo` 仪器测试（3 个类：`DemoAppInstrumentedTest` 4、`DemoShowcaseEvidenceInstrumentedTest` 2、`PerfWindowsInstrumentedTest` 1） | 7/7 | 0 | 无 |

在该失败用例中，点击 tab 2（`selectedIndex == 2`）与透镜落定检查（`abs(indicatorPositionInSlots - 2f) < 0.05f`）都在第 248 行**之前就已通过**——语义点击与 `Animatable` 帧推进不需要操作系统窗口焦点。只有注入原始触摸事件前的预检（`hasWindowFocus()`）失败，而紧接着下一个测试（`touchesOutsideCapsule_...`，耗时 2.593 s，使用真实触摸点击）立即通过。

#### 根因（由 CI job 日志时间戳证实，非推测）

`gradle.properties` 中设置了 **`org.gradle.parallel=true`**，而第 1、2 次的 workflow 用的是单条命令：
`./gradlew :glass-compose:connectedDebugAndroidTest :demo:connectedDebugAndroidTest --stacktrace`

下载的 job `160467771537` 日志明确显示两个任务在**同一时刻**运行于**同一台** `emulator-5554` 上：
- `:glass-compose:connectedDebugAndroidTest` 于 `05:22:25` 开始（"Starting 10 tests"），`05:25:30` 才结束（`Finished 10 tests`）。
- `:demo:connectedDebugAndroidTest` 于 `05:22:43` 开始——**此时 `glass-compose` 还在运行中**——它的第 1 个测试（`draggableCapsule_...`，49.403 s）约在 `05:22:43` 到 `05:23:32` 间运行，正好覆盖 `glass-compose` 的第 3 个测试（`05:23:30`–`05:23:47`）。

两个测试 App 同时在同一块前台屏幕上安装包、启动 Activity、注入触摸、做 `PixelCopy`。`demo` 的 Activity 抢到了前台，在 `glass-compose` 检查 `hasWindowFocus()` 时把窗口焦点夺走——同理也会干扰两个模块的 `PerfWindowsInstrumentedTest` 计时或像素截图。第 1 次只是相对时序恰好错开而侥幸全过。

#### 已实施的修复（不放宽任何测试断言）

1. `.github/workflows/android-ci.yml` 在模拟器 runner 的 `script` 块中改为**两次独立串行的 Gradle 调用**：
   ```sh
   ./gradlew :glass-compose:connectedDebugAndroidTest --stacktrace
   ./gradlew :demo:connectedDebugAndroidTest --stacktrace
   ```
   进程级隔离保证第一套测试完全结束并释放 `emulator-5554` 后，第二套才开始，不受 `org.gradle.parallel=true` 影响。
2. `README.md`、`README.zh-CN.md`、`docs/getting-started.md`、`docs/zh-CN/getting-started.md` 已改为指导串行执行（或加 `--no-parallel`），并在逐类 `am instrument` 命令中补齐 `PerfWindowsInstrumentedTest`。
3. 本文上文报告的本地功能测试本来就通过逐类独立 `am instrument` 在空闲模拟器（`animator_duration_scale = 1`）上串行采集，从未存在跨模块重叠。另请注意：CI 使用 `animator_duration_scale = 0` 且是 SwiftShader 软件 GPU，CI 的耗时永远不用于硬件性能宣传。

---

#### 第 3 次运行 —— `51904094601`（修复后首次串行运行——通过且互不重叠）

| 项目 | 真实值 |
| --- | --- |
| 运行记录 | [`Android CI` run 51904094601](https://github.com/uahz/AndroidLiquidGlass/actions/runs/51904094601)（`event = push`） |
| Commit SHA | `b0ee39e23375062ca13f937c1f1097abe039f4f9`（串行 CI 脚本与文档改动；无库或测试代码改动） |
| 运行墙钟时间 | 创建于 `2026-12-26T05:38:44Z`，完成/更新于 `2026-12-26T05:54:49Z`（全程约 16 分 5 秒） |
| 总体结论 | `status = completed`，`conclusion = success` |
| Job 1：`Build & JVM unit tests`（id `160474087962`） | `success`，`2026-12-26T05:38:51Z` → `2026-12-26T05:39:44Z` |
| Job 2：`Instrumented tests (API 34 emulator)`（id `160474405929`） | `success`，`2026-12-26T05:39:58Z` → `2026-12-26T05:54:49Z` |

下表数量与耗时来自下载 `unit-test-reports`（构件 id `17894837895`，zip 22,693 字节）与 `connected-test-reports`（构件 id `17895142404`，zip 521,790 字节）并解析所有 `TEST-*.xml` 文件的 `testcase`（`classname` 与 `time` 属性）：

| 套件 | 测试类与 testcase 耗时合计（来自 XML） | 总测试数 | 失败 | 错误 | 跳过 | XML suite time / Gradle 墙钟 |
| --- | --- | --- | --- | --- | --- | --- |
| `glass-core` JVM | `GlassLensGeometryTest` 4、`GlassRenderCorePolicyTest` 4、`GlassShaderContractTest` 4、`GlassTabIndicatorMathTest` 7 | 19 | 0 | 0 | 0 | 各 XML `time` 属性之和约 0.14 s |
| `glass-compose` JVM | `GlassFloatingTabBarDefaultsTest` 4 | 4 | 0 | 0 | 0 | XML `time` 之和 0.031 s |
| `glass-compose` 仪器测试 | `GlassFloatingTabBarInstrumentedTest` 4（1m12.14s）、`GlassRefractionAndComponentsInstrumentedTest` 6（1m37.49s） | 10 | 0 | 0 | 0 | XML `172.814 s` / Gradle `BUILD SUCCESSFUL in 3m 28s` |
| `demo` 仪器测试 | `DemoAppInstrumentedTest` 4（2m57.79s）、`DemoShowcaseEvidenceInstrumentedTest` 2（5m9.86s）、`PerfWindowsInstrumentedTest` 1（58.478s） | 7 | 0 | 0 | 0 | XML `547.324 s` / Gradle `BUILD SUCCESSFUL in 9m 16s` |
| **第 3 次运行合计** | 4 个 JVM 测试类 + 5 个仪器测试类 | **23 JVM + 17 仪器** | **0** | **0** | **0** | — |

从下载的 job `160474405929` 日志时间戳核实**严格不重叠**：
- `:glass-compose:connectedDebugAndroidTest`：`05:42:14` `Starting 10 tests on emulator-5554 - 14` → `05:45:07` `Finished 10 tests` → `05:45:08` `BUILD SUCCESSFUL in 3m 28s`。
- `:demo:connectedDebugAndroidTest` 在 `glass-compose` **完全结束并释放设备之后**才开始：`05:45:17` `Starting 7 tests on emulator-5554 - 14` → `05:54:24` `Finished 7 tests` → `05:54:25` `BUILD SUCCESSFUL in 9m 16s`。

第 3 次其它已核实构件：`liquid-glass-demo-debug`（构件 id `17895031542`，zip 9,445,694 字节）。公开分支徽章地址（`.../actions/workflows/android-ci.yml/badge.svg?branch=main`）无鉴权请求返回内容含 `Android CI - passing`。CI 仪器测试耗时仅用于证明测试在 SwiftShader 软件 GPU + `animator_duration_scale = 0` 下真实执行完成，绝不作为硬件性能基准。

---

## 8. 对外做任何性能宣传前的真机基准检查清单

在对外宣称 `0.1.0-alpha01` 的任何帧率、卡顿率或“真机流畅”结论之前：
1. 使用带硬件 GPU 加速的真机 Android 14+ 手机（非 TCG 软件模拟），关闭省电模式，`animator_duration_scale` = `1`。
2. 使用 `PerfWindowsInstrumentedTest`（若要测非 Lab 页面需扩展 `FrameMetricsMonitor` 挂载位置，或结合 Android Studio Profiler / Macrobenchmark `FrameTimingMetric` / `adb shell dumpsys gfxinfo <pkg> framestats`），采集**硬件**端到端完成时间，而不只看 `frameDurationUiNanos`。
3. 分开测量合理表面预算（如同屏 3–6 个玻璃表面）与压力场景（20+ 个表面），覆盖浅色/深色主题与高频文字/条纹滚动。
4. 报告多次运行的 P50 / P90 / P99 帧耗时、卡顿率与 PSS（不要拿单次最差帧或 2 帧小样本宣传），并注明手机型号、SoC、GPU 驱动/Android 构建号、温度状态与屏幕刷新率（60 Hz vs 120 Hz）。
