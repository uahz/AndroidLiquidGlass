# AndroidLiquidGlass

> 语言：**简体中文** · [English](README.md)

[![Android CI](https://github.com/uahz/AndroidLiquidGlass/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/uahz/AndroidLiquidGlass/actions/workflows/android-ci.yml)

基于 **Kotlin + Jetpack Compose + AGSL `RuntimeShader` + `RenderEffect` + `GraphicsLayer`** 实现的可复用 Android **液态玻璃（Liquid Glass）** 多模块 SDK。

| 项目 | 值 |
| --- | --- |
| 仓库地址 | [github.com/uahz/AndroidLiquidGlass](https://github.com/uahz/AndroidLiquidGlass)（公开仓库，MIT 许可证） |
| 版本 | `0.1.0-alpha01`（**alpha 预发布版——非稳定版**） |
| Maven 坐标 | `io.github.androidliquidglass:glass-core:0.1.0-alpha01`、`io.github.androidliquidglass:glass-compose:0.1.0-alpha01`（**尚未发布到线上仓库**——请用 `publishToMavenLocal` 或源码模块依赖） |
| 最低系统版本 | 全部 3 个模块统一 **`minSdk = 34`（Android 14+）**，**无 Android 13 / API 33 分支**，无 `SDK_INT` 回退路径 |
| `compileSdk` / Demo `targetSdk` | `35` / `35`——构建环境安装了 `android-35` 平台与 `35.0.0` build-tools，因此采用 `compileSdk = 35`；运行时最低版本仍为 Android 14，所有用到的 API（`RuntimeShader`、`RenderEffect.createRuntimeShaderEffect` API 33+、`RenderEffect` 链 API 29+、Compose `GraphicsLayer`）在 API 34 均已具备 |
| 构建工具链 | Gradle `8.10`（wrapper）、AGP `8.7.3`、Kotlin `2.0.21`、Compose BOM `2024.12.01`、字节码目标 JDK `17`（构建需 JDK 17/21，CI 用 Temurin 21） |
| 许可证 | **MIT**——见 [LICENSE](LICENSE)（Copyright (c) 2026 uahz）；两个 Maven POM 均已包含 `<licenses>` 元数据 |

---

## 1. 核心亮点与设计保证

- **实时背景采样，零假玻璃**：`GlassBackdrop` 每帧把 `backdrop` 插槽**只录制一次**进单个共享 `GraphicsLayer`。每个玻璃表面通过自身带边距的局部 `GraphicsLayer`（`bounds + 2*padPx`）配合 `RenderEffect` 模糊链与 AGSL `RuntimeShader`（`glass-core/src/main/assets/shaders/liquid_glass.agsl`）采样该层。着色器实现圆角矩形 SDF 边缘法线折射、液滴选择透镜内部放大与边缘折射、色散、透射饱和度/亮度、按背景亮度自适应的 tint、边缘镜面高光 + 按压驱动光泽、内外阴影，以及手指按压局部凸起。**不使用静态半透明 PNG、预烘焙渐变、GPU->CPU 位图回读，也不为每个组件分配全屏离屏层。**
- **最高优先级组件：`GlassFloatingTabBar`——独立浮动胶囊标签栏**：
  - 独立胶囊，具有清晰可见的**左右**（`horizontalMargin = 20.dp`）和**底部**（`bottomMargin = 14.dp` + `applyNavigationBarInset = true` 时的 `WindowInsets.navigationBars`）留白，宽度上限 `maxWidth = 430.dp`。
  - **绝不使用禁用形态**：不用 Material `NavigationBar`/`BottomNavigationView` 包装，不做圆角全宽栏，且**在任何模式下（包括 `LowPowerBlur`）胶囊背后都没有全宽底板、遮罩（scrim）或渐变色带**。
  - 页面内容可以从浮动胶囊后方滚动穿过（列表通过 `GlassFloatingTabBarDefaults.rememberListContentPadding()` 设置底部内边距，使最后一项仍能完整滚动到胶囊上方，无需遮罩或底板）。
  - **原创矢量图标**：`GlassTabIcons` 提供 6 组手工编写的 `GlassTabIconPair`（`Home`、`Explore`、`Layers`、`Search`、`Profile`、`Heart`），每组含描边与填充两种矢量路径，随透镜接近程度连续交叉淡入淡出。不含任何 Apple SF Symbols 或专有资产。
  - **连续光学选择透镜**：直接在同一趟 AGSL 着色器中计算（`uLens*`），不是简单色块。以槽位为单位通过弹簧连续滑动，按速度做保面积液滴拉伸（`GlassLensGeometry.dropletScale`），手指水平拖动时连续拨动（`effectivePositionInSlots`）并带触觉刻度反馈，按压处产生局部手指凸起（press uniforms），松手按投影速度决定落点。胶囊外部区域触摸可透传给下方内容。
- **严格不静默降级**：
  - 在没有 `GlassBackdrop` 祖先时使用 `Modifier.liquidGlass` 或任何 `Glass*` 组件（包括 `GlassDialog`/`GlassSheet`/`GlassMenu`），抛出 **`MissingGlassBackdropException`**。
  - 把 `Modifier.liquidGlass` 放进 `GlassBackdrop` 的 `backdrop` 插槽内，抛出消息含 `"backdrop slot"` 的 **`IllegalStateException`**（非递归采样保护）。
  - 不支持采样的场景（`SurfaceView` 视频/相机、跨窗口对话框、桌面壁纸）在 `GlassSamplingScenario` 中明确标为 `NOT_SAMPLED`，绝不用静态假折射冒充。
  - 若设备上 AGSL 编译失败，`GlassSurfaceRenderer` 会向 Logcat 打印明确错误日志（标签 `GlassSurfaceRenderer`），暴露 `GlassBackdropState.shaderError` / `onShaderError` 回调，并渲染未模糊的原样透传画面——绝不冒充液态玻璃。
- **诚实的渲染模式**（`GlassRenderMode.isFullLiquidGlass`）：
  - `Full` -> `isFullLiquidGlass = true`（AGSL 折射 + RenderEffect 模糊 + 色散 + 光照）。
  - `RefractionOnly` -> `isFullLiquidGlass = false`（AGSL 折射与光照，无背景模糊阶段）。
  - `LowPowerBlur` -> `isFullLiquidGlass = false`（仅 RenderEffect 模糊 + tint，**无折射**）。**仅限显式选择开启**，绝不自动切换；开启时 Demo Lab 显示醒目的黄色 `"NOT FULL LIQUID GLASS"` 警告横幅。该模式下 Tab Bar 依然**无全宽底板**。
- **同窗口浮层**：`GlassDialog`、`GlassSheet`、`GlassMenu` 在 `GlassBackdrop` 内部的 `GlassOverlayHost` 中渲染，位于所有 `content`（包括 Tab Bar）之上，处于**同一个 Android 窗口**内，因此能对真实 `backdrop` 做折射并支持 `BackHandler` 返回键关闭，不会另开无法采样的独立窗口。

---

## 2. 效果展示（真实设备 `PixelCopy` 抓屏）

以下图片均为在 Android 14（API 34，1080x2400，420 dpi）x86_64 模拟器上用 `PixelCopy` 真实抓屏后按 0.5x 等比缩小的副本。全分辨率原图与复现测试方法见 [目标、展示与 iOS 26 对比边界](docs/zh-CN/design-and-ios26-comparison.md)。

### 独立浮动胶囊 Tab Bar

| `Full` 完整液态玻璃模式 | 显式 `LowPowerBlur`（依然无底板） |
| --- | --- |
| ![Full 模式浮动玻璃 Tab Bar](docs/images/tabbar_full_capsule.png) | ![LowPowerBlur 模式浮动玻璃 Tab Bar](docs/images/tabbar_low_power_no_plate.png) |

两种模式下左、右、下均露出蓝色背景留白，且**没有任何全宽底板、遮罩或渐变色带**。

### 真实 AGSL 折射与同窗口浮层

| 基线条纹（无玻璃） | 玻璃折射（SDF 边缘法线弯曲） | 同窗口 `GlassDialog` |
| --- | --- | --- |
| ![基线条纹](docs/images/refraction_stripes_baseline.png) | ![条纹上的玻璃折射](docs/images/refraction_stripes_glass.png) | ![GlassDialog](docs/images/glass_dialog_in_window.png) |

### Demo 应用（`:demo`）

| Showcase（浅色主题） | Showcase（深色主题） | 可拖动玻璃胶囊 |
| --- | --- | --- |
| ![Demo 浅色](docs/images/demo_showcase_light.png) | ![Demo 深色](docs/images/demo_showcase_dark.png) | ![可拖动胶囊](docs/images/demo_draggable_over_prism.png) |

| Controls 组件页 | 同窗口 `GlassSheet` | Lab `LowPowerBlur` 诚实性警告横幅 |
| --- | --- | --- |
| ![Controls](docs/images/demo_controls_top.png) | ![GlassSheet](docs/images/demo_glass_sheet.png) | ![低功耗警告](docs/images/demo_lab_low_power_warning.png) |

实时性能遥测面板（`JankStats`、`PSS`、活动玻璃表面数、背景层尺寸、录制 CPU 耗时）：
![Lab 性能统计](docs/images/demo_lab_perf_stats.png)

---

## 3. 模块结构

| 模块 | 职责 | 主要包与内容 |
| --- | --- | --- |
| `:glass-core` | 渲染核心（`android.library`，除 `ui-graphics` 外不依赖 Compose UI 运行时） | `shaders/liquid_glass.agsl`、`GlassSurfaceRenderer`、`GlassShaderContract`、`GlassRenderPadding`、`GlassRenderMode`、`GlassRenderParams`/`GlassLensParams`/`GlassPressParams`、纯数学 `GlassLensGeometry` 与 `GlassTabIndicatorMath`（可在 JVM 单测）、`GlassSamplingScenario`、`ViewSamplingInspector`（包名 `io.github.androidliquidglass.core`） |
| `:glass-compose` | Compose 运行时与组件库（`api(project(":glass-core"))`） | `LiquidGlassTheme`（`theme`）、`GlassBackdrop`/`GlassBackdropState`（`backdrop`）、`Modifier.liquidGlass` 与 `trackGlassPress`（`modifier`）、`GlassFloatingTabBar`（`components.tabbar`）、全部 `Glass*` 组件（`components`）、`GlassTabIcons`（`icons`）、`a11y` 辅助函数 |
| `:demo` | 可运行演示 App（`applicationId = io.github.androidliquidglass.demo`） | 3 个可切换页面（`Showcase`、`Controls`、`Lab`）共享一个 `GlassBackdrop` 和持续动画的 `DemoBackdropScene`（滚动文字、本地生成棱镜插画 `lg_prism_chart`、Canvas 动画、明暗对比色带），带主题切换的 `GlassTopBar`，支持触摸拖动与无障碍点击预设切换的 `DraggableGlassCapsule`，全部 11 个 `Glass*` 组件，`GlassDialog`/`GlassSheet`/`GlassMenu` 浮层，材质调试滑块，模式/减少动态/高对比开关，JankStats/PSS 面板，View 树采样检测报告 |

---

## 4. 与 iOS 26 的差异与诚实对比边界

- **任务未提供任何 iOS 26 参考截图或录屏**，且本环境无法运行 iOS 26。因此本仓库**不包含任何与 iOS 26 的并排对比图、相似度分数或像素级一致的声明**。
- **进行严谨对比所需的参考素材**（需在相同显示缩放、方向、字号、浅/深色模式下采集）：
  - 原分辨率无损 PNG 静帧：浮动标签栏位于 (a) 纯浅色背景、(b) 纯深色背景、(c) 高频文字/照片细节、(d) 高饱和彩色背景上方；标签 1/2/3 静止态与切换中间帧；手指按压态与拖离偏移态；顶部浮动胶囊与浮动按钮；模态底部面板、警告对话框、上下文菜单；标准模式 + 增强对比度 + 降低透明度三种无障碍状态。
  - 60/120 fps 高码率录屏：0–0.5 秒标签点击切换（弹簧阻尼比、超调幅度、稳定时间）；跨 3 标签连续拖动与槽位内慢速拨动（手指到透镜的滞后偏移、速度与拉伸量曲线）；文字/照片列表在标签栏后方快速滚动（采样延迟帧数、折射稳定性）。
- **已知平台差异（事实与架构层面）**：
  - iOS 系统材质在 WindowServer/渲染服务内合成，拥有跨图层特权访问能力；Android 应用着色器只能采样应用自身的 `RenderNode`/`GraphicsLayer`（本库的 `GlassBackdrop.backdrop` 插槽），永远无法采样跨窗口 `SurfaceFlinger` 层、桌面壁纸或其他应用窗口。
  - iOS 使用 Apple 私有材质管线与 SF Pro 字体度量；本库使用公开 AGSL `RuntimeShader` + SDF 数学模型与平台字体的 Compose `Text`——参数透明可调的近似，而非逆向复刻。
  - Android 手势区/导航栏 inset 因 OEM 与三键/手势导航而异；本库通过 `WindowInsets.navigationBars` 处理，而非 iOS 的 `safeAreaInsets.bottom`。

完整对比采集规范与差异对照表：[中文](docs/zh-CN/design-and-ios26-comparison.md) · [English](docs/design-and-ios26-comparison.md)。

---

## 5. 从零构建与运行

### 5.1 环境要求

- JDK 17 或 JDK 21（`java -version`）。
- Android SDK Platform `android-35` 与 Build-Tools `35.0.0`（AGP 8.7.3 / Gradle 8.10）。
- **Android 14+（API 34+）** 真机（强烈建议，带硬件 GPU）或 API 34+ 模拟器。

### 5.2 构建、测试与安装 Demo

```bash
# 1) 进入仓库并指向你的 Android SDK（local.properties 已被 git 忽略，切勿提交）
echo "sdk.dir=$HOME/Android/Sdk" > local.properties   # 或 export ANDROID_HOME=/path/to/sdk

# 2) JVM 单元测试 + 库与 Demo 构建
./gradlew :glass-core:testDebugUnitTest :glass-compose:testDebugUnitTest \
          :glass-core:assembleRelease :glass-compose:assembleRelease \
          :demo:assembleDebug \
          :glass-compose:assembleDebugAndroidTest :demo:assembleDebugAndroidTest

# 3) 安装并启动 Demo 到已连接的 Android 14+ 设备
adb install -r demo/build/outputs/apk/debug/demo-debug.apk
adb shell am start -n io.github.androidliquidglass.demo/.MainActivity
```

Demo 中值得体验的操作：
- 底部 **`GlassFloatingTabBar`**：点按标签，或**按住光学透镜水平拖动**，在 Showcase / Controls / Lab 之间切换。滚动内容观察文字与色带从浮动胶囊**后方**穿过，且左、右、下留白干净。
- **Showcase** 页：随意拖动悬浮玻璃胶囊（或点击它/通过无障碍操作切换预设位置）——它会实时折射并放大下方的棱镜插画、文字或移动色带。
- **Controls** 页：体验 `GlassButton`、`GlassSwitch`、`GlassSlider`、`GlassTextField`（真实输入法输入与 `EditableText` 语义）、可点击 `GlassCard`、`GlassFloatingToolbar`、`GlassDialog`、`GlassSheet`（下拉手柄或按返回键关闭）与 `GlassMenu`（锚点定位，禁用项忽略触摸）。
- 顶栏 **Dark / Light** 按钮全局切换深/浅色主题。**Lab** 页提供低功耗开关（带显式非完整玻璃警告）、减少动态、高对比度、材质参数滑块（折射、模糊、高光、着色不透明度、色散、自适应对比）、实时 JankStats/PSS 遥测（`Refresh` / `Reset counters`），以及宿主 View 树的 `SurfaceView`/`TextureView`/`WebView` 检测报告。

### 5.3 在 API 34+ 真机或模拟器上运行仪器测试

在单台连接设备上请**串行**运行两个模块（不要在 `org.gradle.parallel=true` 时用一条 Gradle 命令同时传两个 `connectedDebugAndroidTest` 任务——它们会在同一台模拟器上并发执行、互相抢窗口焦点并干扰触摸与计时测试）：

```bash
./gradlew :glass-compose:connectedDebugAndroidTest
./gradlew :demo:connectedDebugAndroidTest
```

或直接逐个类执行：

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

> 软件渲染模拟器注意事项：在 TCG（`-accel off`）+ SwiftShader（`swiftshader_indirect`）模拟器上，RenderThread 单帧可达 0.7–2.2 秒。本仓库的像素测试通过窗口 `FrameMetrics` 回调（`awaitFrameCompleted`、`captureWindowAfterFrames`）同步 `PixelCopy`，并用像素条件轮询（`captureWindowUntil`）确保抓到的是**已上屏呈现**的新帧而非旧缓冲，绝不放宽原有数值断言。测试期间请保持宿主 CPU 空闲（运行 `am instrument` 前先 `./gradlew --stop`），专用测试模拟器可设置 `settings put global hide_error_dialogs 1` 防止后台无关应用 ANR 弹窗抢走窗口焦点。

---

## 6. 在你自己的项目中接入

### 6.1 本地 Maven 或源码模块

`0.1.0-alpha01` **尚未发布到 Maven Central**。请二选一：

**方案 A——本地 Maven（`publishToMavenLocal`）：**

```bash
# 在本仓库根目录执行：
./gradlew :glass-core:publishToMavenLocal :glass-compose:publishToMavenLocal
```

在消费方工程的 `settings.gradle.kts` 中：

```kotlin
pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        mavenLocal() // 解析 publishToMavenLocal 产物所必需
    }
}
rootProject.name = "MyGlassApp"
include(":app")
```

**方案 B——源码模块**（在消费方 `settings.gradle.kts` 中）：

```kotlin
include(":glass-core", ":glass-compose")
project(":glass-core").projectDir = file("../AndroidLiquidGlass/glass-core")
project(":glass-compose").projectDir = file("../AndroidLiquidGlass/glass-compose")
```

在消费方 app 模块的 `build.gradle.kts` 中：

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
    // 二选一（不要同时加）：
    implementation("io.github.androidliquidglass:glass-compose:0.1.0-alpha01") // 本地 Maven
    // implementation(project(":glass-compose"))                               // 源码模块

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
}
```

`glass-compose` 声明了 `api(project(":glass-core"))`，会自动传递引入 `glass-core`。完整的 Maven Central 远程发布步骤（签名、Central Portal、命名空间归属；POM `<licenses>`/`<scm>`/`<developers>` 已按 MIT 与 `uahz` 配好）见 [发布指南](docs/zh-CN/publishing.md)——**目前尚未执行任何远程 Maven 发布**。

---

## 7. 快速上手 API 示例

### 7.1 根容器与 `GlassFloatingTabBar`

所有玻璃页面必须用 `LiquidGlassTheme` -> `GlassBackdrop` 包裹。在 Activity 中调用 `enableEdgeToEdge()`，让背景内容延伸到浮动栏边缘之外。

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
        GlassTabItem("home", "首页", GlassTabIcons.Home, contentDescription = "首页标签"),
        GlassTabItem("explore", "发现", GlassTabIcons.Explore, contentDescription = "发现标签"),
        GlassTabItem("layers", "图层", GlassTabIcons.Layers, contentDescription = "图层标签"),
        GlassTabItem("search", "搜索", GlassTabIcons.Search, contentDescription = "搜索标签"),
    )
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }

    LiquidGlassTheme(darkTheme = isSystemInDarkTheme(), renderMode = GlassRenderMode.Full) {
        val theme = LocalLiquidGlassTheme.current
        GlassBackdrop(
            backdrop = {
                // 被采样的背景插槽：只能放非玻璃内容（严禁在 backdrop 内使用 liquidGlass！）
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
                            Text("卡片 #$index —— ${tabs[selectedIndex].label}", color = theme.colors.primaryContent)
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
                    selectedContentColor = theme.colors.selectedAccent, // 可选：用强调色给选中项着色
                )
            }
        }
    }
}
```

### 7.2 `Modifier.liquidGlass` 与单组件覆盖

所有组件都接受 `material: GlassMaterialSpec? = null` 和 `renderMode: GlassRenderMode? = null`；传 `null` 继承 `LocalLiquidGlassTheme`，传具体值则**只覆盖当前组件**。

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
    Text("自定义玻璃", color = theme.colors.primaryContent)
}

// 单组件覆盖：仅给一个非关键表面显式开启低功耗模糊（明确非完整液态玻璃）：
GlassButton(
    text = "低功耗按钮",
    onClick = {},
    renderMode = GlassRenderMode.LowPowerBlur, // 显式 opt-in，isFullLiquidGlass = false
)
```

### 7.3 其余组件与窗口内浮层

```kotlin
GlassTopBar(
    title = { Text("资料库", color = LocalLiquidGlassTheme.current.colors.primaryContent) },
    navigationIcon = { Icon(GlassTabIcons.Home.outlined, contentDescription = "首页") },
    actions = { GlassButton(text = "操作", onClick = {}) },
    modifier = Modifier.align(Alignment.TopCenter),
)

GlassFloatingToolbar(modifier = Modifier.align(Alignment.CenterEnd)) {
    GlassButton(text = "撤销", onClick = {})
    GlassButton(text = "重做", onClick = {})
}

GlassSwitch(checked = checked, onCheckedChange = { checked = it })
GlassSlider(value = progress, onValueChange = { progress = it }, valueRange = 0f..1f)
GlassTextField(
    value = query,
    onValueChange = { query = it },
    placeholder = "搜索...",
    accessibilityLabel = "搜索框",
    leadingIcon = { Icon(GlassTabIcons.Search.outlined, contentDescription = null) },
)

// 窗口内浮层：声明在 GlassBackdrop 的 content 或其子页面内，绝不另开独立窗口。
GlassDialog(
    visible = showDialog,
    onDismissRequest = { showDialog = false },
    title = "玻璃对话框",
    text = "在同一窗口内采样真实背景。",
    confirmText = "确定",
    onConfirm = { showDialog = false },
    dismissText = "取消",
)
GlassSheet(visible = showSheet, onDismissRequest = { showSheet = false }, title = "详情") {
    Text("下拉手柄或按返回键关闭")
}
GlassMenu(
    expanded = showMenu,
    onDismissRequest = { showMenu = false },
    anchorInWindow = anchorOffsetInWindow, // 例如按钮的 LayoutCoordinates.positionInWindow()
    items = listOf(
        GlassMenuItem("分享", onClick = { ... }),
        GlassMenuItem("删除（已禁用）", onClick = { ... }, enabled = false),
    ),
)
```

完整函数签名与参数说明：[API 参考 (中文)](docs/zh-CN/api-reference.md) · [API Reference (EN)](docs/api-reference.md)。

### 7.4 导航示例

**基于状态的标签切换（`:demo` 采用的模式）**——`backdrop` 保持单实例持续动画，`content` 页面按状态切换：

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

**Navigation Compose `NavHost`**——把 `NavHost` 与 `GlassFloatingTabBar` 一起放在 `content` 内（切勿把含 `liquidGlass` 的页面放进 `backdrop`），用 `currentBackStackEntryAsState()` 同步选中项，导航时传 `popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true`。完整 `NavHost` 代码片段见 [API 参考第 4 节](docs/zh-CN/api-reference.md#4-导航示例)。

### 7.5 Material 3 控件：主题可配置 vs. 显式替换为 `Glass*`

`LiquidGlassTheme` 内部协调了 Material3 `ColorScheme`（`primary` = 强调色，`onSurface`/`onBackground` = 玻璃可读文字色）。**纯颜色继承**类控件可通过主题自动适配；**绘制不透明底色的容器和独立窗口控件仅靠改主题颜色不可能变成真液态玻璃**，必须显式替换：

| Material 3 / View 控件 | 仅改主题色是否足够？ | 接入规则 |
| --- | --- | --- |
| `Text`（默认颜色）、`Icon`（默认 tint）、`Divider` | 可以（仅颜色适配，不折射） | 继承 `onSurface` / `LocalContentColor` / `outlineVariant`。放在高亮玻璃上时注意可读性。 |
| `Button`、`FilledTonalButton`、`ElevatedButton`、`OutlinedButton` | **不够——显式替换** | 用 `GlassButton`（`RowScope` 或 `text` 重载）。 |
| `FloatingActionButton` / `ExtendedFloatingActionButton` | **不够——显式替换** | 用 `GlassSurface(shape = CircleShape)` 或给自定义可点击容器加 `Modifier.liquidGlass(shape = CircleShape)`，或 `GlassButton`。 |
| `Card` / `ElevatedCard` / `OutlinedCard` | **不够——显式替换** | 用 `GlassCard`（可选 `onClick`）或 `GlassSurface`。 |
| `NavigationBar` / `BottomNavigationView` | **禁用模式** | 严禁给全宽底栏倒圆角冒充浮动胶囊。用 `GlassFloatingTabBar`。 |
| `TopAppBar` / `CenterAlignedTopAppBar` | **不够——显式替换** | 用 `GlassTopBar`（带状态栏 inset 的浮动胶囊）。 |
| `AlertDialog` / `DialogFragment` / `Popup` / `DropdownMenu` | **不够——独立窗口无法被采样** | 用 `GlassDialog`、`GlassMenu`（同一窗口 `GlassOverlayHost` 渲染）。 |
| `ModalBottomSheet` | **不够——显式替换** | 用 `GlassSheet`（同窗口、下拉关闭、`BackHandler`）。 |
| `TextField` / `OutlinedTextField` | **不够——显式替换** | 用 `GlassTextField`（玻璃容器 + 真实 Compose 文本输入）。 |
| `Switch` / `Slider` | **不够——显式替换** | 用 `GlassSwitch`（玻璃轨道 + 玻璃滑块）/ `GlassSlider`。 |

---

## 8. 背景采样支持矩阵与限制

采样只针对 `GlassBackdrop` 的 `backdrop` 插槽（`content` 绘制在其上方，不会被递归采样）。`content` 中的玻璃表面采样的是 `backdrop`，而**不是**其下方的同级前景 `content` 控件。若想让玻璃折射滚动列表，请把非玻璃 `LazyColumn` 放进 `backdrop`，把玻璃控件放进 `content`。

| `GlassSamplingScenario` | `SamplingSupportLevel` | 含义与接入建议 |
| --- | --- | --- |
| `ComposeContent` | `SAMPLED` | 放进 `backdrop` 插槽即可完整采样。 |
| `ScrollableLists` | `SAMPLED` | `backdrop` 内的 `LazyColumn` / `verticalScroll` 随滚动实时被采样；底部加 `rememberListContentPadding()` 内边距。 |
| `ImagesAndVectorArt` | `SAMPLED` | `backdrop` 中的 Compose `Image`、painter、矢量图可完整采样。 |
| `CanvasAndAnimations` | `SAMPLED` | `backdrop` 中的 Compose `Canvas` 与绘制动画在绘制失效时重录采样。 |
| `TextureViewContent` | `SAMPLED_WITH_LIMITS` | 通常可采样（绘制在应用窗口内）；视频/相机请用 TextureView 输出（`PlayerView` `texture_view`、CameraX `ImplementationMode.COMPATIBLE`）。GPU 合成开销较高，需在目标设备验证。 |
| `WebViewContent` | `SAMPLED_WITH_LIMITS` | 通过 `AndroidView` 放在 `backdrop` 中的 DOM/Canvas 通常可采样；内嵌硬件 `<video>` 叠加层使用独立 Surface，**不可**采样。 |
| `SurfaceViewVideoOrCamera` | `NOT_SAMPLED` | `SurfaceView`、默认 `VideoView`、CameraX `PERFORMANCE` 模式 PreviewView 穿透到独立 `SurfaceFlinger` 层。库**绝不伪造**其折射——改用 `TextureView` 或移开玻璃。 |
| `CrossWindowPopupOrSystemDialog` | `NOT_SAMPLED` | 系统 `Dialog`/`PopupWindow`/Compose `Popup`/输入法属于独立窗口。请用 `GlassDialog`/`GlassSheet`/`GlassMenu`（同窗口）。`WindowManager` blur-behind 只有**模糊**（`BLUR_ONLY`），不是折射。 |
| `AndroidWallpaperBehindWindow` | `NOT_SAMPLED` | 桌面壁纸在应用 RenderNode 树之外，无法通过 RenderNode 采样或折射。 |

在混合 View 层级中做运行时检查：

```kotlin
val report = ViewSamplingInspector.inspect(activity.window.decorView)
// report.surfaceViewCount（含 videoViewCount，只计一次）、textureViewCount、videoViewCount、webViewCount
// report.hasUncapturableSurface == (report.surfaceViewCount > 0)
```

详细规则、留白边距公式、AGSL 失败路径与浮层契约：[采样与限制 (中文)](docs/zh-CN/sampling-and-limits.md) · [Sampling & Limits (EN)](docs/sampling-and-limits.md)。

---

## 9. 性能配置与真实实测结果

### 9.1 可调参数

- **`GlassRenderMode`**：`Full`（模糊 + AGSL 着色器）开销最高；`RefractionOnly`（`isFullLiquidGlass = false`）保留真折射但去掉模糊阶段；`LowPowerBlur`（`isFullLiquidGlass = false`）去掉 AGSL 着色器阶段。**低功耗模式绝不自动开启**——必须由开发者或用户显式选择，且 Tab Bar 依然不画全宽底板。
- **材质参数**（`GlassMaterialSpec`，经 `LiquidGlassTheme(material = ...)` 或单组件 `material = ...` 传入）：降低 `blurRadius`（`Full` 中 `< 0.5 px` 时完全跳过模糊阶段）、`refraction`、`dispersion`（`<= 0.01 px` 时 AGSL 跳过额外的 R/B 色散采样）、`outerShadowIntensity` 可减少 GPU 开销。
- **活动玻璃表面数量**：每个挂载的 `liquidGlass` 表面拥有自己的加边距 `GraphicsLayer` 和 `RenderEffect` 链。建议同时可见的玻璃表面数量适度（例如 Tab Bar + 顶栏 + 1–3 张卡片）；懒加载长列表避免一次挂载大量玻璃项。
- **背景复杂度**：背景有动画时 `backdrop` 每帧重录一次。保持背景绘制指令轻量，并响应减少动态（`isGlassReduceMotionEnabled()`——开启时 Demo 背景动画减速/停止）。
- **避免透镜/按压动画引起每帧重组**：在 `lensProvider` / `pressProvider`（仅绘制阶段执行）中读取 `Animatable` 值。`GlassSurfaceRenderer` 复用 `RuntimeShader` 和 `RenderEffect` 实例并原地更新 uniform。

### 9.2 实测结果（附明确的非真机性能说明）

**A. 各渲染模式重置计数器后的干净 10 秒窗口**（`PerfWindowsInstrumentedTest.captureCleanResetCounterWindowsAcrossRenderModes`，`demo_perf_clean_windows.txt`，Lab 页，`reduceMotion = false` 背景动画开启，`animator_duration_scale = 1`）：

| 渲染模式 | 重置→读取墙钟时间 | 总帧数 | 卡顿帧数 | 最近 / 最差 UI 帧耗时 (ms) | PSS (MB) | Java 堆已用 (MB) | 活动玻璃表面数 | 最近背景录制 CPU (ms) |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `Full`（模糊 + AGSL） | 10.549 s | 2 | 1 (50.0%) | 461.15 / 461.15 | 79.3 | 5.4 | 23 | 47.648 |
| `RefractionOnly`（`isFullLiquidGlass = false`） | 10.540 s | 3 | 1 (33.3%) | 899.67 / 8565.87 | 76.5 | 5.0 | 22 | 48.980 |
| `LowPowerBlur`（`isFullLiquidGlass = false`，无 AGSL） | 10.568 s | 2 | 2 (100.0%) | 732.13 / 732.13 | 80.2 | 6.8 | 22 | 48.307 |
| **Android 14+ 真机硬件（任意模式）** | **UNMEASURED / 未测量** | **UNMEASURED** | **UNMEASURED** | **UNMEASURED** | **UNMEASURED** | **UNMEASURED** | — | **UNMEASURED** |

**B. 展示证据采集期间的 Lab 页累计会话**（`DemoShowcaseEvidenceInstrumentedTest`，`demo_perf_stats.txt`，监测器仅在 Lab 组合期间挂载、未重置计数器，JankStats `trackingAvailable = true`，背景层 `1080x2400 px`）：

| 场景 | 总帧数 | 卡顿帧数 | 最近 / 最差 UI 帧耗时 (ms) | PSS (MB) | Java 堆已用 (MB) | 活动玻璃表面数 | 最近背景录制 CPU (ms) | 真机 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `Full` 累计 Lab 访问（含材质滑块调节、模式切换、深色切换、浮层打开） | 143 | 45 (31.5%) | 23.61 / 4659.89 | 100.5 | 5.6 | 27 | 38.398 | **UNMEASURED / 未测量** |

为什么这些数字**不能**用来给各模式排快慢：
- `DemoBackdropScene` 在 `delay(40)` + `withFrameMillis` 循环里推进动画时间，只有**帧真正完成**才会前进。在 TCG + SwiftShader 上挂着 22–23 个玻璃表面持续跑背景动画时，单帧仅 UI 加 GPU 排空就要数秒（`logcat` 实测出现 `Davey! duration=10775ms/9093ms/8023ms`，`IssueDrawCommandsStart` 后 `GpuCompleted` 还要 3.6–3.9 秒，`Choreographer: Skipped 373/286/247/220 frames!`），因此 10 秒窗口内只完成了 **2–3 帧**，`50.0%` 与 `33.3%` 这种差别只是单帧噪声，不是模式间性能差异。
- 在计数器重置**之前**开始的在途帧可能在重置**之后**才完成（`RefractionOnly` 的 `Worst UI frame = 8565.87 ms` 就是重置前已在执行的帧）。活动玻璃数（23 vs 22）与累计值（27）不同，源于 `LazyColumn` 组合/预取与滚动位置改变了已挂载的玻璃项数量。
- “最近背景录制 CPU”只是 `GraphicsLayer.record` + `drawLayer` 提交的 CPU 耗时，**不包含** GPU 执行时间。完整方法学、原始文本与 `logcat` 摘录见：[性能与测试 (中文)](docs/zh-CN/performance-and-testing.md) · [Performance and Testing (EN)](docs/performance-and-testing.md)。

> **关键前提说明**：以上数字测自 **未开启 CPU 虚拟化加速（`-accel off`，TCG 纯软件模拟指令执行）+ SwiftShader 软件 GPU（`swiftshader_indirect`）** 的 x86_64 模拟器，4 个 guest 核共享 4 个宿主核，分辨率 1080x2400 @ 420 dpi，guest 内存 2560 MB。这里的 JankStats 帧耗时与卡顿率反映的是**纯软件光栅化/软件合成负载**，**不代表硬件 GPU 性能**。**Android 14+ 真机硬件性能在当前环境未测量（UNMEASURED / 未测量）**，对外做任何帧率宣传前必须在目标真机上另行实测。

---

## 10. 测试与 CI

### 10.1 测试套件

| 层级 | 套件 | 覆盖内容 |
| --- | --- | --- |
| JVM 单元测试（`src/test`，23 项） | `glass-core`（`GlassShaderContractTest` 4、`GlassLensGeometryTest` 4、`GlassRenderCorePolicyTest` 4、`GlassTabIndicatorMathTest` 7，共 19）+ `glass-compose`（`GlassFloatingTabBarDefaultsTest` 4） | AGSL 资产 uniform/元数契约、AGSL 无 C++ `f` 后缀字面量、预乘 alpha、`smoothstep` 边界、透镜 SDF/液滴数学、渲染核心采样策略、槽位/透镜约束数学、Tab Bar 默认内边距 |
| 仪器测试：`glass-compose`（`GlassFloatingTabBarInstrumentedTest`，4 项） | `PixelCopy` 像素断言：左右下留白、Full 与 LowPowerBlur 下无全宽底板/遮罩/色带；胶囊外触摸透传；点击与水平拖动连续移动透镜与语义更新；减少动态与 1.6 倍字体缩放 | 在 API 34+ 设备/模拟器运行 |
| 仪器测试：`glass-compose`（`GlassRefractionAndComponentsInstrumentedTest`，6 项） | 真机 AGSL 编译校验；条纹边缘折射 vs. 中心对齐 vs. `LowPowerBlur`；同窗口 `GlassDialog`/`GlassMenu`/`GlassSheet` 折射、禁用项忽略触摸、返回键关闭；缺少 backdrop 抛 `MissingGlassBackdropException`；`backdrop` 插槽防递归保护；`GlassSamplingScenario` 诚实性 | 在 API 34+ 设备/模拟器运行 |
| 仪器测试：`demo`（`DemoAppInstrumentedTest` 4 项；`DemoShowcaseEvidenceInstrumentedTest` 2 项；`PerfWindowsInstrumentedTest` 1 项） | 3 页切换与 TabBar 后方滚动；可拖动胶囊触摸 + 无障碍移动及新位置折射；控件与浮层交互；Lab 材质调试、低功耗诚实警告、深色主题、性能遥测、View 采样报告；生成展示截图与 `demo_perf_stats.txt`、`demo_sampling_report.txt`，以及 Full/RefractionOnly/LowPowerBlur 重置计数器后的干净 10 秒窗口（`demo_perf_clean_windows.txt`） | 在 API 34+ 设备/模拟器运行 |

最近一次本地验证的通过数、日志、模拟器配置与 CI 状态见：[性能与测试 (中文)](docs/zh-CN/performance-and-testing.md) · [Performance and Testing (EN)](docs/performance-and-testing.md)。

### 10.2 GitHub Actions

`.github/workflows/android-ci.yml` 定义了两个任务：
- `build-and-unit-test`（ubuntu-latest，JDK 21）：运行 JVM 单元测试，构建 `:glass-core`/`:glass-compose` release AAR 与 `:demo` debug APK，上传测试报告与 Demo APK 构件。
- `instrumented-tests-android-14`（依赖前一任务通过）：通过 `reactivecircus/android-emulator-runner@v2` 在 KVM 加速的 API 34 `google_apis` x86_64 模拟器上以 `swiftshader_indirect` 和 `disable-animations: true` 运行（注意：`animator_duration_scale = 0` 也会通过 `rememberSystemReduceMotion()` 触发系统减少动态分支），用**两次串行**的 `./gradlew` 调用（先 `:glass-compose:connectedDebugAndroidTest`，再 `:demo:connectedDebugAndroidTest`，避免 `org.gradle.parallel=true` 下两个模块在同一台模拟器并发跑测试），并上传 HTML + XML 测试报告。

CI 在推送到 `main`/`master`、发起 Pull Request 或手动触发（`workflow_dispatch`）时运行。已有一次真实的 GitHub 托管**串行**运行以 `conclusion = success` 完成：

- **已核实的串行运行（提交 `b0ee39e23375062ca13f937c1f1097abe039f4f9`）**：[`Android CI` run 51904094601](https://github.com/uahz/AndroidLiquidGlass/actions/runs/51904094601)——创建于 `2026-12-26T05:38:44Z`，完成于 `2026-12-26T05:54:49Z`（全程约 16 分 5 秒）。
  - `Build & JVM unit tests`（id `160474087962`）：`success`（`05:38:51Z` → `05:39:44Z`）。下载并解析 `TEST-*.xml`：**23/23 JVM 单元测试通过**（`glass-core` 19 项、`glass-compose` 4 项；0 失败、0 错误、0 跳过）。
  - `Instrumented tests (API 34 emulator)`（id `160474405929`）：`success`（`05:39:58Z` → `05:54:49Z`，已启用 KVM，`disable-animations: true`）。下载并解析 `TEST-*.xml`：**17/17 仪器测试通过**（`glass-compose` 10 项 JUnit 合计 `172.814 s`，`demo` 7 项 JUnit 合计 `547.324 s`；0 失败、0 错误、0 跳过）。
  - **由 job 日志证明严格不重叠**：`glass-compose` 于 `05:42:14`–`05:45:07` 运行（`BUILD SUCCESSFUL in 3m 28s`）；`demo` 直到 `05:45:17` 才开始，于 `05:54:24` 完成（`BUILD SUCCESSFUL in 9m 16s`）。
  - 公开 CI 徽章地址实测返回：`Android CI - passing`。
- **更早两次运行（如实保留历史）**：第 1 次（`51899912517`，提交 `8b88903...`）也报告 `success`（23/23 JVM、17/17 仪器），但因 `org.gradle.parallel=true` 两模块在同一台模拟器重叠执行；第 2 次（`51902028997`，提交 `f75967b...`）正是这种跨模块干扰导致 1 项 `hasWindowFocus()` 超时失败。随后改为串行执行并在第 3 次运行验证通过。完整记录见：[性能与测试 7.3 节](docs/zh-CN/performance-and-testing.md#73-已核实的-github-actions-ci-运行与并发问题修复)。

> 自引用说明：后续提交（包括记录第 3 次运行结果的文档提交本身）都会按自身 commit SHA 触发一次新的 CI 运行。上方徽章与 [Actions 页面](https://github.com/uahz/AndroidLiquidGlass/actions/workflows/android-ci.yml) 始终对应 `main` 上最新提交的运行状态。

---

## 11. 文档索引

- [从零开始、环境要求与 Material 集成 (中文)](docs/zh-CN/getting-started.md) · [English](docs/getting-started.md)
- [目标、展示与 iOS 26 对比边界 (中文)](docs/zh-CN/design-and-ios26-comparison.md) · [English](docs/design-and-ios26-comparison.md)
- [API 参考 (中文)](docs/zh-CN/api-reference.md) · [English](docs/api-reference.md)
- [背景采样与限制 (中文)](docs/zh-CN/sampling-and-limits.md) · [English](docs/sampling-and-limits.md)
- [发布指南与本地 Maven (中文)](docs/zh-CN/publishing.md) · [English](docs/publishing.md)
- [性能与测试 (中文)](docs/zh-CN/performance-and-testing.md) · [English](docs/performance-and-testing.md)

## 12. 许可证

本项目采用 **MIT License**——见 [LICENSE](LICENSE)（Copyright (c) 2026 uahz）。`glass-core` 与 `glass-compose` 的 POM 均已声明对应的 `<licenses>`（`MIT License`）、`<scm>` 与 `<developers>` 元数据。图标（`GlassTabIcons`）与 Demo 插画均为本项目原创，不包含 Apple 专有代码、SF Symbols 或资产。
