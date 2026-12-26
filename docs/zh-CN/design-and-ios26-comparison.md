# 项目目标、演示内容与 iOS 26 对比边界（诚实声明）

> 语言：**简体中文** · [English](../design-and-ios26-comparison.md)
> 版本状态：`0.1.0-alpha01`（预发布版本，**不是**正式稳定版）。

## 1. 项目目标

`AndroidLiquidGlass` 是一个用 Kotlin + Jetpack Compose + Gradle + AGSL 着色器实现的可复用 Android Liquid Glass 多模块 SDK：

- `:glass-core` —— 渲染核心：AGSL `RuntimeShader` 源码与 uniform 契约、缓存的 `RenderEffect` 链、按组件局部加边距的 `GraphicsLayer` 光栅化、纯数学的透镜与指示器几何计算、采样能力矩阵（`GlassSamplingScenario`）与 View 树 `SurfaceView`/`TextureView`/`WebView` 检查器。
- `:glass-compose` —— Compose 运行时与组件：`LiquidGlassTheme`、`GlassBackdrop`、`GlassSurface`、`Modifier.liquidGlass(...)`、最高优先级的 `GlassFloatingTabBar`，以及显式的 `Glass*` 组件族（`GlassButton`、`GlassTopBar`、`GlassCard`、`GlassDialog`、`GlassSheet`、`GlassMenu`、`GlassTextField`、`GlassSwitch`、`GlassSlider`、`GlassFloatingToolbar`）。
- `:demo` —— 可运行示例 App（`io.github.androidliquidglass.demo`）：三个可切换页面（Showcase、Controls、Material Lab）、底部悬浮胶囊 Tab Bar、可拖动玻璃胶囊、多元素动态背景、浅色/深色主题、无障碍/对比度/减少动态效果开关，以及真实的 JankStats/PSS 性能遥测。

明确的非目标与红线：

1. **拒绝假玻璃。** 不使用静态半透明图片、预烘焙渐变贴图或普通模糊冒充液态玻璃。`Full` 模式通过 AGSL `RuntimeShader` 对真实录制背景进行边缘法线折射、液滴透镜几何、色散、光照和自适应透射着色。
2. **不支持的场景绝不静默降级。** 对于无法采样的场景（如 `SurfaceView` 视频/相机、跨窗口系统对话框、窗口背后的壁纸），库不会悄悄换成假折射：`GlassSamplingScenario` 将它们标为 `NOT_SAMPLED`，`ViewSamplingInspector` 会报告视图树中的不可捕获 `SurfaceView`。
3. **模式诚实标识。** 只有 `GlassRenderMode.Full` 的 `isFullLiquidGlass = true`。`RefractionOnly` 和 `LowPowerBlur` 的 `isFullLiquidGlass = false`，绝不标为完整液态玻璃。`LowPowerBlur` **只能由开发者显式启用**，Demo Lab 中显示醒目的 `NOT FULL LIQUID GLASS` 警告，且绝不在标签栏背后绘制全宽底板。
4. **显式组合契约。** 在没有 `GlassBackdrop` 祖先的情况下使用 `Modifier.liquidGlass` 或玻璃组件会抛出 `MissingGlassBackdropException`；把 `Modifier.liquidGlass` 放进 `GlassBackdrop` 的 `backdrop` 槽位会抛出消息包含 `"backdrop slot"` 的 `IllegalStateException`（防递归采样保护）。

## 2. 最高优先级组件：`GlassFloatingTabBar`

`GlassFloatingTabBar` 是独立的悬浮胶囊标签栏（设计灵感来自 iOS 26 悬浮玻璃标签栏）：

- **悬浮几何**：默认 `HorizontalMargin = 20.dp`、`BottomMargin = 14.dp`、`Height = 64.dp`、`MaxWidth = 430.dp`、`InnerPadding = 5.dp`，并在 `applyNavigationBarInset = true`（默认）时叠加 `WindowInsets.navigationBars` 底部安全区。胶囊左、右、下方均露出背景像素。
- **禁止全宽底板、遮罩、渐变带或 `NavigationBar` 包装**：外层布局透明且不拦截点击。仪器测试 `independentCapsule_hasMargins_noPlateOrScrimOrBand_inFullAndLowPowerModes` 在 `Full` 与 `LowPowerBlur` 两种模式下都对胶囊外像素做了严格颜色断言。
- **原创矢量图标**：`GlassTabIcons` 提供六组原创手绘矢量 `GlassTabIconPair`（`Home`、`Explore`、`Layers`、`Search`、`Profile`、`Heart`），线性/填充两种图标随透镜距离连续交叉淡化。不使用 Apple 专有的 SF Symbols 或素材。
- **连续光学选中透镜**：滑动透镜由 AGSL 着色器内部计算（`uLens*` uniform），而不是静态色块。它具有独立的边缘折射、内部放大、镜面高光边缘、厚度阴影和轻微体积提亮。速度驱动液滴拉伸（`GlassLensGeometry.velocityStretch` 与面积守恒 `dropletScale`），横向拖动连续擦洗透镜位置（`effectivePositionInSlots`），按压/拖动引入局部手指凸起（`uPress*`），松手时根据速度投影目标页并配合弹簧物理与触觉反馈归位。
- **胶囊外触摸穿透**：外层容器不拦截触摸，左、右、下方留白处的点击会穿透到下方内容（`touchesOutsideCapsule_passThroughWhileCapsuleClicksWork` 已验证）。
- **无障碍与字体缩放**：每个标签暴露 `Role.Tab`、`selected` 语义与 `contentDescription`；高度随字体缩放因子增大；减少动态效果（主题 `motion.reduceMotion` 或系统 `animator_duration_scale == 0`）会关闭速度拉伸与弹性过冲（见 `isGlassReduceMotionEnabled()`）。

## 3. 演示内容与查看方式

Demo（`:demo` 的 `MainActivity`）围绕单个 `GlassBackdrop` 构建：

- `backdrop` 槽位（`DemoBackdropScene`）：本项目自绘的棱镜图卡（`R.drawable.lg_prism_chart`）、可滚动文本卡片、纯黑白与三原色对比条，以及受控节拍（约 25 fps）的 Canvas/draw 动画时钟。这里的所有内容每帧只被录制一次到共享的 `GraphicsLayer`。
- `content` 槽位：悬浮顶部胶囊 `GlassTopBar`（带 Dark/Light 切换按钮）、`GlassSurface` 状态胶囊、`DraggableGlassCapsule`（可拖动玻璃胶囊，无障碍点击动作可循环预设位置）、页面专属内容（Showcase 覆盖层、`ControlsPage`、`LabPage`），以及放在 `Box(Modifier.fillMaxSize())` 内 `Alignment.BottomCenter` 对齐的 `GlassFloatingTabBar`。
- 列表底部留白：滚动页面使用 `GlassFloatingTabBarDefaults.rememberListContentPadding()`（或 `listBottomPadding(...)`），让列表内容可以真实滚到悬浮胶囊背后，同时也能继续滚动脱离胶囊遮挡。

可复现的截图来源（由仪器测试在测试窗口上用 `PixelCopy` 生成，写入设备 `getExternalFilesDir("screenshots")`）：

| 测试类 | 输出到设备的文件 |
| --- | --- |
| `GlassFloatingTabBarInstrumentedTest` | `tabbar_no_plate_Full.png`、`tabbar_no_plate_LowPowerBlur.png` |
| `GlassRefractionAndComponentsInstrumentedTest` | `baseline_stripes_no_glass.png`、`glass_refraction_only_stripes.png`、`glass_dialog_in_window.png` |
| `DemoShowcaseEvidenceInstrumentedTest` | `demo_showcase_light.png`、`demo_showcase_dark.png`、`demo_draggable_over_prism.png`、`demo_controls_top.png`、`demo_glass_dialog.png`、`demo_glass_sheet.png`、`demo_glass_menu.png`、`demo_lab_full.png`、`demo_lab_low_power_warning.png`、`demo_lab_perf_stats.png`、`demo_perf_stats.txt`、`demo_sampling_report.txt` |

本地拉取命令：

```bash
adb pull /sdcard/Android/data/io.github.androidliquidglass.demo/files/screenshots ./demo-screenshots
adb pull /sdcard/Android/data/io.github.androidliquidglass.compose.test/files/screenshots ./lib-screenshots
```

`docs/images/` 目录下还收录了经本次 API 34 模拟器真实 `PixelCopy` 抓屏等比缩小（0.5x）后的精选图片，便于直接在文档和 README 中查看。

## 4. 与 iOS 26 的差异与对比边界

### 4.1 我们不声称什么

- **本任务未提供任何 iOS 26 参考截图或录屏**，当前构建环境也不运行 iOS 26。因此**我们不提供任何伪造的并排对比图、相似度百分比，也不声称与 iOS 26 达到像素级一致**。
- 不复制 Apple 专有代码、SF Symbols、私有着色器、纹理或素材。所有图标（`GlassTabIcons`）、Demo 插画（`lg_prism_chart`）和 AGSL 着色器代码均为本仓库原创。

### 4.2 做真正对比所需的参考资料清单

若要在真机上对 iOS 26 做严谨对比，需要在相同显示倍率、方向、浅色/深色模式与背景内容下采集以下两类资料：

1. **无损静态参考帧（原生分辨率 PNG，未经 JPEG 重压缩）**：
   - 主屏幕或应用框架中悬浮胶囊标签栏分别位于：(a) 纯白/浅色背景、(b) 纯黑/深色背景、(c) 高频文字/照片细节、(d) 高饱和多彩渐变/照片之上的画面。
   - 标签切换中间态（透镜位于两标签之间）与分别停在第 1、2、3 个标签的静止态 —— 用于对比透镜尺寸、边缘厚度与内部放大率。
   - 按住某个标签未松手的按压态，以及手指按住拖动偏离透镜中心的拖动中间态。
   - 顶部悬浮栏 / 工具栏胶囊、悬浮按钮在明亮与暗色背景上的画面。
   - 彩色内容之上的模态 Sheet、警告对话框与上下文菜单（对比遮罩浓度、玻璃厚度感与背景分离度）。
   - 浅色模式、深色模式，以及“增强对比度（Increase Contrast）”和“降低透明度（Reduce Transparency）”辅助功能开启时的状态。
2. **高帧率屏幕录制（60 fps 或 120 fps，高码率/ProRes，避免录屏压缩拖影）**：
   - 点击切换标签（0.0–0.5 秒全帧率）—— 用于拟合透镜弹簧阻尼比、过冲百分比与稳定时间。
   - 手指连续拖过 3 个标签并在单个槽位内慢速来回擦洗 —— 用于测量手指-透镜跟随偏移、液滴拉伸随速度变化曲线，以及松手速度投影距离。
   - 文字列表 / 彩色卡片在标签栏背后快速上下滚动 —— 用于评估实时采样延迟（折射内容与背景之间的帧滞后数）与折射稳定性。

录制条件备注：除非专门采集无障碍变体，否则请关闭 iPhone 的“减弱动态效果”和“降低透明度”；同时记录设备型号、iOS 构建号、显示缩放设置、字体大小设置和屏幕亮度。

### 4.3 已知的平台差异（架构层面事实）

即便采集了完全对齐的参考帧，Android 与 iOS 在以下结构上存在差异，因此不可能做到逐像素完全相同：

| 维度 | iOS 26（UIKit / SwiftUI 系统材质） | AndroidLiquidGlass（Android 14+，API 34+） |
| --- | --- | --- |
| 采样原语 | 系统在 `UIScreen`/`CALayer` 渲染服务中托管背景材质合成，拥有跨层特权访问 | 应用进程内 `RenderNode` / `GraphicsLayer` 录制**显式 `GlassBackdrop` 的 `backdrop` 槽位**到共享 `GraphicsLayer`；无合成器全局表面特权 |
| 跨窗口与系统表面 | 系统材质可通过 WindowServer 采样其他窗口/系统服务背景 | 应用着色器无法采样另一个 Android 窗口（`Dialog`、`PopupWindow`、输入法窗口）、启动器壁纸，或独立 `SurfaceFlinger` 层（`SurfaceView` 视频/相机穿透层） |
| 着色管线 | Apple 私有/合成器材质管线（内部实现未公开） | 公开的 Android `RuntimeShader`（AGSL），通过 `RenderEffect` 与 `createBlurEffect` 串联；基于圆角矩形 SDF 的法线近似（`sdRoundBox`、`sdfNormal`） |
| 折射光学模型 | 按材质厚度与 vibrancy 调校的专有物理/美术模型 | 显式可调参数（`refraction`、`lensDepth`、`dispersion`、`blurRadius`、`highlightIntensity`、`innerShadowIntensity`、`adaptiveContrast`、`tint`）及公开公式；默认观感是近似而非逆向复刻 |
| 窗口与浮层模型 | `UIWindow` scene、系统 `UIViewController` 材质转场 | 窗口内浮层宿主（`GlassDialog`/`GlassSheet`/`GlassMenu` 在 `GlassBackdrop` 所在同一 Android 窗口内绘制），因此无需新窗口也能保持真折射采样 |
| 底部安全区 / 手势区 | Home Indicator 安全区（`safeAreaInsets.bottom`） | Android 手势条 / 三键导航区（`WindowInsets.navigationBars`），各 OEM 差异大；`applyNavigationBarInset` 处理导航栏 inset，手势排除区因设备而异 |
| 字体与触觉反馈 | SF Pro 字体度量、`UISelectionFeedbackGenerator` / Core Haptics | Compose `Text` 使用的平台 Roboto/系统字体度量、Compose `HapticFeedback` —— 度量与触感纹理不同 |
| 性能基础 | Apple Silicon GPU 与统一内存架构、硬件加速 | 取决于 Android 设备 GPU/SoC 与厂商驱动；纯软件渲染模拟器（SwiftShader / TCG）慢数倍到数十倍，绝不能用来推断真机 GPU 帧率 |

## 5. 仓库内视觉证据索引

`docs/images/` 中收录了在 API 34 x86_64 模拟器上从 1080x2400 全分辨率 `PixelCopy` 窗口抓屏等比缩小（0.5x）的图片，均来自全部通过的验证运行。这里**只有 Android 实测抓屏**——本任务未提供 iOS 26 参考帧，因此绝不把这些图伪造成与 iOS 26 的并排对比图。

抓屏说明：
- 库测试运行在裸的 `androidx.activity.ComponentActivity` 宿主窗口中，其默认系统 ActionBar 显示在顶部（标题 `androidx.activity.ComponentActivity`）；这是真实 Android 窗口外框，不是 Tab Bar 绘制的。`PixelCopy` 原样抓取整个窗口，未做裁剪。
- Demo 抓屏来自 `:demo`（`io.github.androidliquidglass.demo`），展示其自身的 `GlassTopBar`、前景玻璃组件与悬浮 `GlassFloatingTabBar`。

### 5.1 悬浮胶囊 Tab Bar——`Full` 与显式 `LowPowerBlur` 对比（均无全宽底板）

| `Full`（AGSL 折射 + 光学透镜） | `LowPowerBlur`（显式启用，无底板） |
| --- | --- |
| ![Full 模式浮动玻璃 Tab Bar](../images/tabbar_full_capsule.png) | ![LowPowerBlur 模式浮动玻璃 Tab Bar](../images/tabbar_low_power_no_plate.png) |

- `tabbar_full_capsule.png` —— `Full` 模式下纯蓝背景上的 `GlassFloatingTabBar`：左、右、下留白清晰可见，无全宽底板/遮罩/渐变带；第 0 个标签上有镜面边缘高光与光学选中透镜（选中项为填充 Home 图标，未选中项为线性图标）。
- `tabbar_low_power_no_plate.png` —— 显式 `LowPowerBlur` 模式下的同一标签栏：普通磨砂模糊+着色胶囊、朴素药丸指示器，胶囊外依然**零**全宽底板或色带。

### 5.2 AGSL 边缘折射与同窗口浮层

| 条纹基线（无玻璃） | 条纹上方的 `RefractionOnly` 玻璃 | 同窗口 `GlassDialog` |
| --- | --- | --- |
| ![基线条纹](../images/refraction_stripes_baseline.png) | ![条纹上的玻璃折射](../images/refraction_stripes_glass.png) | ![GlassDialog](../images/glass_dialog_in_window.png) |

- `refraction_stripes_baseline.png` 对比 `refraction_stripes_glass.png` —— 黑白竖条基线 vs. `RefractionOnly` 圆角玻璃：圆角与边缘处条纹强烈弯曲（SDF 边缘法线 + 折射位移），内部中心区域条纹保持笔直对齐。
- `glass_dialog_in_window.png` —— 在 `GlassBackdrop` 浮层宿主（同一窗口）内绘制的 `GlassDialog`，对红/青/黄/绿四象限进行折射采样，带边缘高光与内部玻璃 `GlassButton`（`OK`）。

### 5.3 Demo 应用实测画面

| Showcase 浅色 | Showcase 深色 | 可拖动透镜位于图卡上 |
| --- | --- | --- |
| ![Demo 浅色](../images/demo_showcase_light.png) | ![Demo 深色](../images/demo_showcase_dark.png) | ![可拖动胶囊](../images/demo_draggable_over_prism.png) |

- `demo_showcase_light.png`、`demo_showcase_dark.png` —— Demo Showcase 浅色与深色主题：带 Dark/Light 按钮的 `GlassTopBar` 胶囊、`GlassSurface` 状态胶囊、`DraggableGlassCapsule`、选中 Showcase 的光学透镜 `GlassFloatingTabBar`，以及可见延伸到胶囊背后与两侧留白处的滚动卡片。
- `demo_draggable_over_prism.png` —— 可拖动玻璃胶囊移动到棱镜/色条区域上方，透镜对彩虹色条与棋盘格产生实时折射。

| Controls 页面 | 同窗口 `GlassSheet` | 低功耗非液态玻璃警告 |
| --- | --- | --- |
| ![Controls](../images/demo_controls_top.png) | ![Sheet](../images/demo_glass_sheet.png) | ![低功耗警告](../images/demo_lab_low_power_warning.png) |

- `demo_controls_top.png` —— Controls 页（`GlassButton`、`GlassFloatingToolbar` 心形/搜索/主页图标、可点击 `GlassCard`、`GlassSwitch`、`GlassSlider`、`GlassTextField`、浮层按钮，Tab Bar 选中 `Controls`）。
- `demo_glass_sheet.png` —— 在 `GlassBackdrop` 同窗口浮层宿主中渲染的 `GlassSheet`，半透明面板折射下方 Controls 卡片，带拖拽把手。
- `demo_lab_low_power_warning.png` —— Lab 页选中 `低功耗模糊` 且开关打开：非玻璃材质的黄色警告横幅 `非完整液态玻璃 · NOT FULL LIQUID GLASS`，明确标注 `Low-power blur only (NO refraction; not Liquid Glass)`，Tab Bar 选中 `Lab` 且依然没有全宽底板。

`demo_lab_perf_stats.png` —— Lab 性能卡片显示真实 `JankStats` / `Debug.getPss()` 遥测（`Total frames = 143, Jank frames = 45 (31.5%)`、`Worst UI frame = 4659.89 ms`、`PSS = 100.5 MB`、`Active glass surfaces = 27`），下方附有应用内的 TCG 非硬件说明文字与 View 采样报告（`SurfaceView=0`、`hasUncapturableSurface = false`）：

![Lab 性能统计](../images/demo_lab_perf_stats.png)

对这些具体数字的解读（TCG 软件模拟、为何卡顿率与最差帧如此之高、为何真机性能**未测量**）见[性能与测试](performance-and-testing.md)。
