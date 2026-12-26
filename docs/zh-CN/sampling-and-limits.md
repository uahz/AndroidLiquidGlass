# 背景采样能力、限制与严格契约

> 语言：**简体中文** · [English](../sampling-and-limits.md)

AndroidLiquidGlass 采样的是应用自身实时绘制出的真实背景像素，绝不拿静态半透明 PNG、预烘焙渐变或假折射冒充液态玻璃，也绝不会把不受支持的场景**静默降级**后仍声称是液态玻璃。本文说明采样原理、可采样与不可采样的边界，以及确切的失败行为。

---

## 1. 采样原理（RenderNode / `GraphicsLayer` + AGSL `RuntimeShader`）

### 1.1 单一共享背景录制层

`GlassBackdrop`（`glass-compose/.../backdrop/GlassBackdrop.kt`）在**同一个 Android 窗口**内叠放三层（`Box`）：

1. **`backdrop` 插槽**（`clipToBounds` 裁剪到边界，填满尺寸）：
   - 每帧绘制时**只录制一次**进单个共享 `GraphicsLayer`（`state.backdropLayer`，由 `rememberGraphicsLayer()` 创建）：先 `layer.record(size = size.toIntSize()) { drawContent() }`，再 `drawLayer(layer)` 上屏。
   - 在 `GlassBackdropState` 上发布诊断数据：`lastBackdropRecordNanos`（该录制+绘制代码块消耗的 CPU 纳秒数，**不是** GPU 执行耗时）、`backdropWidthPx`、`backdropHeightPx`、`backdropPositionInWindow` 与 `windowToBackdrop(windowOffset)`。
   - 向其子树提供 `LocalIsInsideGlassBackdropSlot = true`（供非递归保护判断）。
2. **`content` 插槽**（位于 `backdrop` 上方的 `Box(Modifier.fillMaxSize())`）：
   - 正常绘制，**绝不**录制进 `backdropLayer`。这从结构上杜绝了玻璃表面采样到自身或采样到 `content` 中其他玻璃控件的递归问题。
3. **浮层宿主**（`RenderGlassOverlays(state.overlayHostInternal)`，同一窗口内最顶层的 `Box`）：
   - 在**同一个 Android 窗口**内托管 `GlassDialog`、`GlassSheet`、`GlassMenu`，层级高于所有 `content`（包括 `GlassFloatingTabBar`）。因为它们留在同一窗口、同一 `GlassBackdrop` 树内，所以能对 `backdropLayer` 做真实折射采样，而不是另开 `android.app.Dialog` 或 `Popup` 窗口。

由此得出的重要结论——玻璃究竟折射什么：
- 玻璃表面始终采样其窗口位置后方（`positionInWindow - backdropPositionInWindow`，通过 `backdropState.backdropPositionInWindow` 换算）的 **`backdrop` 插槽像素**。
- 它**不会**采样 `content` 中位于其下方的同级控件（例如在 `content` 中放在 `GlassButton` 背后的不透明色块）。如果你希望玻璃折射一个滚动列表，请把该 `LazyColumn`/`Column` 放进 `backdrop = { ... }`，把玻璃控件（Tab Bar、浮动按钮、卡片）放在上方的 `content` 中。放在 `content` 并从浮动 TabBar 后方穿过的滚动页面不会被 TabBar 折射（除非列表放在 `backdrop`），但视觉上仍会从独立浮动胶囊后方穿过，留白干净、无底板和遮罩。（`:demo` 中可采样的滚动文字/插画/Canvas 场景放在 `backdrop` 中，在胶囊后方持续动画。）

### 1.2 每个表面独立的加边距局部层（绝不按组件分配全屏层）

每个 `Modifier.liquidGlass(...)` 表面（`LiquidGlassModifier.kt` + `GlassSurfaceRenderer.kt`）持有**一个**局部 `GraphicsLayer`（`rememberGraphicsLayer()`，`ownLayer`），尺寸为自身边界加对称留白：

```kotlin
// GlassRenderPadding.paddingPx(refractionPx, blurRadiusPx, density, renderMode)
val blurTerm = if (renderMode == GlassRenderMode.LowPowerBlur) blurRadiusPx.coerceAtLeast(1f) * 3f + 16f else blurRadiusPx * 2.5f
val refrTerm = if (renderMode == GlassRenderMode.LowPowerBlur) 0f else refractionPx * 1.9f + 20f
val shadowTerm = density * 24f
val padPx = ceil(maxOf(blurTerm, refrTerm, shadowTerm)).toInt().coerceAtLeast(24)
```

- 局部层像素尺寸 = `(widthPx + 2 * padPx, heightPx + 2 * padPx)`。
- 为什么需要留白：边缘折射会采样表面外沿之外的像素，模糊需要核函数边距，AGSL 外投影也绘制在本体 SDF 外部。留白可避免在层边界处截断采样或阴影。
- 录制步骤：`glassLayer.record(...)` 先画可选的 `backdropBaseColor` 底色矩形，再绘制 `drawLayer(backdropLayer)` 并按 `(padPx - positionInBackdropX, padPx - positionInBackdropY)` 平移，使共享背景上位于该组件正下方的切片精确落在组件本体坐标下。
- 上屏步骤：以 `-padPx` 平移绘制 `drawLayer(glassLayer)`，使加边距层的本体区域对齐 composable 的 `0..widthPx, 0..heightPx` 边界，随后 `drawContent()` 在该组件自身子内容上方绘制。
- **每个组件绝不分配全屏离屏层**，渲染路径中**绝不进行 GPU -> CPU 像素回读**（`GlassSurfaceRenderer` 从不使用位图 `setInputShader` 或 `PixelCopy`；`PixelCopy` 只存在于 androidTest 测试辅助代码中）。

### 1.3 渲染模式与 RenderEffect 链

`GlassRenderMode`（`glass-core`）：

| `GlassRenderMode` | `isFullLiquidGlass` | `GlassSurfaceRenderer.render` 中的管线 | 诚实性要求 |
| --- | --- | --- | --- |
| `Full` | `true` | 用 `backdropLayer` 录制带边距的 `ownLayer`。当 `blurRadiusPx >= 0.5f` 时使用 `RenderEffect.createChainEffect(shaderEffect, blurEffect)`（先对背景施加模糊，再由 AGSL `RuntimeShader` 通过子着色器 `"backdrop"` 采样模糊结果）；否则仅用 `shaderEffect`。 | 完整液态玻璃：SDF 边缘法线折射、液滴选择透镜、色散、边缘镜面高光/光泽、内外阴影、自适应 tint。 |
| `RefractionOnly` | `false` | 录制 `ownLayer`，仅施加 `RenderEffect.createRuntimeShaderEffect(shader, "backdrop")`（**无**模糊阶段）。 | **非**完整液态玻璃（缺少背景模糊阶段）。适合单独验证折射与降低模糊开销。 |
| `LowPowerBlur` | `false` | 录制 `ownLayer`，施加 `RenderEffect.createBlurEffect(blurPx, blurPx, CLAMP)`（`blurPx >= 0.5f`），**不使用 `RuntimeShader`**。`LiquidGlassModifier` 用 `clipPath(shapePath)` 裁剪后在其上绘制 `resolvedMaterial.tint`。 | **非**完整液态玻璃。仅限显式选择开启（传入 `renderMode = GlassRenderMode.LowPowerBlur` 或在 Demo Lab 开关切换），绝不自动启用。`GlassFloatingTabBar` 背后绝不绘制全宽底板/色带。 |

缓存与失效策略：
- `GlassShaderCodeLoader` 每进程只读取一次 `assets/shaders/liquid_glass.agsl`（`@Volatile` 缓存字符串）。
- 每个 `GlassSurfaceRenderer` 只创建一个 `RuntimeShader`，并按 `(mode, blurPx)` 缓存 Compose `RenderEffect`。每帧变化的参数（`tint`、`refraction`、`lens*`、`press*`、`alpha` 等）通过 `shader.setFloatUniform(...)` **原地更新**，不重新编译着色管线。
- `lensProvider`、`pressProvider`、`alphaProvider` 在 `drawWithContent` 内调用（仅绘制阶段）。在其中读取 `Animatable` 或手势状态只触发**重绘**，不触发重组或重新测量布局。
- 坐标：`positionInWindow` 由 `Modifier.onGloballyPositioned` 更新到 `mutableStateOf`（在 `drawWithContent` 内读取，移动位置只重绘不重组）。`cornerRadius` 优先取 `cornerRadius` 参数，否则取 `Outline.Rounded.topLeftCornerRadius.x`（`CircleShape` 解析为 `min(w, h)/2`；非圆角的 `Outline.Generic` 路径在本体 SDF 中回退为 `radius = 0f`，但 `LowPowerBlur` 仍按精确 `Path` 裁剪）。

### 1.4 AGSL 着色器契约与编写约束

- 资产路径：`GlassShaderContract.SHADER_ASSET_PATH = "shaders/liquid_glass.agsl"`（打包在 `glass-core` AAR assets 中，自动合并进接入方应用 assets）。
- 输入子着色器名称：`GlassShaderContract.INPUT_SHADER_NAME = "backdrop"`（`uniform shader backdrop;`，通过 `backdrop.eval(samplePos)` 采样）。
- 浮点 uniform 名称与元数在 `GlassShaderContract.floatUniformArities` 中声明（共 24 项：`uSize` 到 `uLensBoost`），由 JVM 单元测试 `GlassShaderContractTest` 与真机/模拟器测试 `bundledAgslShader_compilesCleanlyOnDevice` 双重校验。
- **AGSL 语法铁律**：AGSL 浮点字面量**不能**带 C++ 的 `f` 后缀。必须写 `0.12`，不能写 `0.12f`（Android 的 AGSL 编译器会抛 `IllegalArgumentException: error: ... expected ';', but found 'f'`）。JVM 测试 `GlassShaderContractTest.shaderUsesAgslFloatLiteralsWithoutCppSuffix` 会在 CI 中拦截此类错误。
- `main` 返回预乘 alpha 的 `half4`（`lit * a` 加上后方 `1 - a` 权重的预乘外投影）。
- `Full`/`RefractionOnly` 的边缘抗锯齿与外阴影由着色器负责（`coverage = 1 - smoothstep(-0.75, 0.75, d)` 和 `d > 0` 处的高斯 `shadowA`）；`LowPowerBlur` 使用 `clipPath(shapePath)`，因此模糊绝不会以矩形光晕形式溢出形状之外。

---

## 2. 背景采样能力矩阵（`GlassSamplingScenario`）

`GlassSamplingScenario`（`glass-core/.../GlassSamplingScenario.kt`）的每个枚举项暴露：
- `level: SamplingSupportLevel`——取值之一：`SAMPLED`、`SAMPLED_WITH_LIMITS`、`BLUR_ONLY`、`NOT_SAMPLED`。其中 `BLUR_ONLY` 在枚举中预留给跨窗口 `WindowManager` blur-behind（只模糊、**无**折射、**非**完整液态玻璃；下表 9 个场景中没有一项映射到 `BLUR_ONLY`）。
- `summaryZh: String`、`summaryEn: String`、`integrationNote: String`。

| 场景（`GlassSamplingScenario.*`） | `level` | 中文说明（`summaryZh`） | 集成注意（`integrationNote` 要点） |
| --- | --- | --- | --- |
| `ComposeContent` | `SAMPLED` | 可完整采样 | 把 Compose 内容放在 `GlassBackdrop` 的 `backdrop` 插槽；浮层放在 `content`。 |
| `ScrollableLists` | `SAMPLED` | 可完整采样（随滚动实时更新） | 在 `backdrop` 中使用 `LazyColumn` 或 `Column(Modifier.verticalScroll(...))`；列表底部 `contentPadding` 设为标签栏高度 + 底部边距 + 安全区 inset（可用 `GlassFloatingTabBarDefaults.rememberListContentPadding()`）。`backdrop` 中的列表内部禁止放 `liquidGlass`。 |
| `ImagesAndVectorArt` | `SAMPLED` | 可完整采样 | `backdrop` 内的 Compose `Image` / `painterResource` / 矢量 drawable 会录制进共享 `GraphicsLayer`。 |
| `CanvasAndAnimations` | `SAMPLED` | 可完整采样 | `backdrop` 内的 Compose `Canvas` 与有限/无限绘制动画会在绘制失效时重新录制。大面积全屏动画每帧仍有显示列表重录 + GPU 采样开销。 |
| `TextureViewContent` | `SAMPLED_WITH_LIMITS` | 通常可采样（TextureView 绘制在应用窗口内） | 视频/相机请用基于 TextureView 的输出（Media3 `PlayerView` 的 `surface_type = texture_view`、CameraX `ImplementationMode.COMPATIBLE`）。TextureView 缓冲需合成进窗口层树，GPU 合成开销更高，且库无法保证视频源零丢帧，请在目标 OEM 真机验证。 |
| `WebViewContent` | `SAMPLED_WITH_LIMITS` | 网页 DOM/Canvas 通常可采样；内嵌 SurfaceView 视频不可采样 | 标准 WebView 渲染进视图显示列表，通过 `AndroidView` 放在 `backdrop` 中通常可被捕获；但内部 HTML5 `<video>` 硬件叠加层或基于 `SurfaceView` 的插件使用独立 `Surface` 层，**不可**被捕获。 |
| `SurfaceViewVideoOrCamera` | `NOT_SAMPLED` | 不可采样（独立 Surface 层，不在应用 RenderNode 中） | `SurfaceView`、默认 `VideoView`（继承 `SurfaceView`）以及默认 `PERFORMANCE` 模式的 CameraX `PreviewView` 会穿透窗口到独立 `SurfaceFlinger` 层。应用 `RenderNode` 录制到的只是穿透孔/透明底色。请改用 `TextureView`（`COMPATIBLE`）或把玻璃放在 `SurfaceView` 区域之外；库**绝不伪造**视频折射。 |
| `CrossWindowPopupOrSystemDialog` | `NOT_SAMPLED` | 跨窗口背景不可采样（系统 Dialog/Popup 位于独立窗口） | `android.app.Dialog`、`DialogFragment`、`PopupWindow`、Compose `Dialog`/`Popup`（创建独立窗口/层）以及输入法（IME）窗口都无法被本窗口 `RenderNode` 采样。请使用本库的 `GlassDialog`、`GlassSheet`、`GlassMenu`——它们在 `GlassBackdrop` 窗口内浮层宿主中渲染，采样真实 `backdrop`。系统 Dialog 窗口若用 `WindowManager` blur-behind（`FLAG_BLUR_BEHIND`），只能得到跨窗口**模糊**（`BLUR_ONLY`），**不是**折射，也**不是**完整液态玻璃。 |
| `AndroidWallpaperBehindWindow` | `NOT_SAMPLED` | 壁纸不可通过 RenderNode 采样 | 应用 `RenderNode` 绝不包含应用窗口背后的桌面壁纸（即使窗口背景设为半透明）。`WindowManager` blur-behind 或 `WallpaperManager` 静态位图都无法对合成器壁纸做实时 RenderEffect 折射采样。不要宣称支持壁纸折射。 |

未单列枚举行的其他边界：
- **前景 `content` 中的其他控件**：`content` 中的玻璃只采样 `backdrop`，不采样其下方同级 `content` 节点（见 1.1 节）。视觉背景应放进 `backdrop`。
- **应用窗口之外的系统 UI**（状态栏图标、导航栏按键、通知栏、系统权限弹窗）：在应用窗口 RenderNode 之外，永不可采样。`GlassTopBar` / `GlassFloatingTabBar` 通过 status/navigation bar inset 避开它们，而不绘制全宽底板。
- **受保护（`FLAG_SECURE` / DRM `PROTECTED`）视频表面**：受保护视频层被排除在截屏和采样之外；带安全缓冲的 TextureView 也受平台安全规则限制。

### 检查 View 层级（`ViewSamplingInspector`）

在 Compose 与传统 Android View 混合的项目中，把玻璃放到 `AndroidView` 上方之前，先检查是否存在不可采样的 `SurfaceView`：

```kotlin
object ViewSamplingInspector {
    fun inspect(root: View): ViewSamplingReport
}

data class ViewSamplingReport(
    val surfaceViewCount: Int,   // 非 VideoView 的 SurfaceView 数 + videoViewCount（VideoView 属于 SurfaceView）
    val textureViewCount: Int,   // TextureView 实例数
    val videoViewCount: Int,     // VideoView 实例数（单独统计，并计入一次 surfaceViewCount）
    val webViewCount: Int,       // WebView 实例数
) {
    val hasUncapturableSurface: Boolean get() = surfaceViewCount > 0
    val summaryZh: String               // 例如 "SurfaceView=1（不可采样）, TextureView=0（通常可采样）, VideoView=0（SurfaceView 子类，不可采样）, WebView=0"
}
```

在 Compose 中调用：

```kotlin
val view = LocalView.current
val report = remember(view) { ViewSamplingInspector.inspect(view) }
if (report.hasUncapturableSurface) {
    // 存在 SurfaceView/VideoView：玻璃不会折射它们。改用 TextureView 或移开玻璃位置。
}
```

注意：遍历在调用线程同步执行（请在主线程视图 attach 后调用，或传入指定容器 `View`）。它是按视图类型做结构检查，无法知道某个 `WebView` 当前是否正在播放 HTML `<video>` 叠加视频。纯 Compose 应用通常报告 `SurfaceView=0, TextureView=0, VideoView=0, WebView=0`（Demo 的 Lab 页实时显示该报告）。

---

## 3. 不静默降级的严格契约

AndroidLiquidGlass 宁可**抛异常或显式上报错误**，也不画假玻璃：

### 3.1 缺少 `GlassBackdrop` -> `MissingGlassBackdropException`

- `Modifier.liquidGlass` 在组合阶段调用 `requireGlassBackdropState(LocalGlassBackdropState.current, "Modifier.liquidGlass")`。如果没有 `GlassBackdrop` 祖先，立即抛出 `MissingGlassBackdropException`（`IllegalStateException` 子类），消息为：
  `"Modifier.liquidGlass requires a GlassBackdrop ancestor to sample real background content. Wrap your screen root with GlassBackdrop(backdrop = { ... }) { ... }. AndroidLiquidGlass never silently falls back to a static translucent rectangle."`
- 所有基于 `liquidGlass` 的 `Glass*` 容器/控件（`GlassSurface`、`GlassButton`、`GlassTopBar`、`GlassCard`、`GlassFloatingTabBar`、`GlassTextField`、`GlassSwitch`、`GlassSlider`、`GlassFloatingToolbar`）都继承这一约束。
- `GlassDialog`、`GlassSheet`、`GlassMenu` 经由 `GlassOverlayScaffold` -> `requireGlassBackdropState(...)` 检查，在 `GlassBackdrop` 之外同样抛出 `MissingGlassBackdropException`。
- 已由仪器测试 `liquidGlassWithoutBackdrop_throwsMissingGlassBackdropException` 验证。

### 3.2 在 `backdrop` 插槽内使用 `liquidGlass` -> `IllegalStateException`（含 `"backdrop slot"`）

- `GlassBackdrop` 在 `backdrop` 插槽内将 `LocalIsInsideGlassBackdropSlot` 设为 `true`。
- 若在此处组合 `Modifier.liquidGlass`，立即抛出 `IllegalStateException`，消息包含 `"backdrop slot"`：
  `"liquidGlass components cannot be placed inside GlassBackdrop's backdrop slot: that slot is recorded into the shared sampling layer and nesting glass there would recursively sample a layer currently being recorded. Place glass surfaces in GlassBackdrop's content slot (or use GlassDialog/GlassSheet/GlassMenu in the in-window overlay host)."`
- 原因：正在录制某个层的同时又把它作为纹理采样自身属于未定义的递归采样，会产生反馈伪影。把玻璃移到 `content` 或浮层宿主即可干净解决。
- 已由 `GlassRefractionAndComponentsInstrumentedTest` 中的 `liquidGlassInsideBackdropSlot_throwsNonRecursiveGuard` 测试用例验证。

### 3.3 不受支持的场景（`NOT_SAMPLED` / `SAMPLED_WITH_LIMITS`）

- 库**不会**检测跨窗口对话框或壁纸后偷偷换成假静态渐变；它只是物理上无法从本窗口 `RenderNode` 子树之外录制像素。接入方有责任查阅 `GlassSamplingScenario` 与 `ViewSamplingInspector`，只把玻璃放在可采样的内容上方。Demo 的 Lab 页明确列出了全部 9 个场景及其支持级别。

### 3.4 AGSL 着色器编译失败（显式回退，绝不静默冒充）

`GlassSurfaceRenderer.ensureShader()` 对 `RuntimeShader(...)` 构造包裹了 `try/catch (t: Throwable)`：

1. 向 Logcat 输出明确错误日志：
   - 标签（Tag）：`GlassSurfaceRenderer`
   - 消息：`"AGSL shader compilation failed; rendering passthrough fallback (NOT Liquid Glass)"`（附完整异常栈）。
2. 缓存 `initFailure`，避免每帧重复抛异常/重复编译。
3. 以 `glassLayer.renderEffect = null` 渲染局部 `ownLayer`——即**未模糊的原样透传**（passthrough）显示 `backdropLayer` 切片（不加假 tint、不加假渐变、不加假模糊来伪装 `Full`）。
4. 通过以下途径上报错误字符串：
   - `Modifier.liquidGlass(onShaderError = { message -> ... })`
   - `GlassBackdropState.shaderError`（`mutableStateOf`，失败后非空）——诊断面板可直接读取展示。

`LowPowerBlur` 完全不触碰 `RuntimeShader`（当 `resolvedMode == LowPowerBlur` 时跳过 `LaunchedEffect` 预检），因此在设备着色器编译器异常时仍可用，同时它的 `isFullLiquidGlass` 明确为 `false`。

---

## 4. 低功耗模式与 Tab Bar 无底板保证

- `LowPowerBlur` **仅限显式选择开启**：
  - 全局：`LiquidGlassTheme(renderMode = GlassRenderMode.LowPowerBlur)`——SDK 绝不自动切换。
  - 单组件：`GlassButton(renderMode = GlassRenderMode.LowPowerBlur, ...)` 或 `Modifier.liquidGlass(renderMode = GlassRenderMode.LowPowerBlur)`。
  - 在 Demo Lab 中开启低功耗开关会显示显眼的黄色警告横幅（`render_mode_warning`，标有 `"NOT FULL LIQUID GLASS"` 字样），确保截图与演示绝不把模糊包装成液态玻璃。
- **任何模式下（`Full`、`RefractionOnly`、`LowPowerBlur`）Tab Bar 都不绘制全宽底板、遮罩或渐变色带**。其外层布局透明，只绘制胶囊本体（宽度上限 `maxWidth`，左右内缩 `horizontalMargin`，底部留出 `bottomMargin` + `navigationBars` 底部 inset）。在 `LowPowerBlur` 中选中指示器是朴素的中性白/深色药丸（浅色为 `Color.White.copy(alpha = 0.34f)`），**不**伪造光学液滴。这一点由 `GlassFloatingTabBarInstrumentedTest.independentCapsule_hasMargins_noPlateOrScrimOrBand_inFullAndLowPowerModes` 的像素断言保证。

---

## 5. 平台边界小结（为什么 Android 14+ 上存在这些限制）

- Android 公开的 `RenderEffect.createRuntimeShaderEffect` 与 `RenderNode`/`GraphicsLayer` 只能录制**一个视图层级**的绘制操作，无法访问 SurfaceFlinger 跨窗口合成输出、其他应用窗口、桌面壁纸、输入法窗口或硬件合成的 `Surface` 层（`SurfaceView` 视频/相机）。
- 通过把对话框、底部面板、菜单托管在同一窗口内的 `GlassOverlayHost` 中，AndroidLiquidGlass 把这些 UI 形态带进了**可采样的 RenderNode 树内**。
- 通过用 `TextureView`（CameraX `ImplementationMode.COMPATIBLE`、Media3 `texture_view`）替代 `SurfaceView`，视频与相机画面会绘制进应用窗口层树从而可被采样——代价是上述额外的合成开销。
