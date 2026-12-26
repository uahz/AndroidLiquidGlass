# API 参考与用法示例

> 语言：**简体中文** · [English](../api-reference.md)

包命名空间：

- 核心层（`:glass-core`）：`io.github.androidliquidglass.core`（`GlassRenderMode`、`GlassMaterialSpec` 对应的渲染参数、`GlassLensParams`、`GlassPressParams`、`GlassRenderParams`、`GlassShaderContract`、`GlassRenderPadding`、`GlassLensGeometry`、`GlassTabIndicatorMath`、`GlassSamplingScenario`、`SamplingSupportLevel`、`ViewSamplingInspector`、`GlassSurfaceRenderer`）。
- Compose 层（`:glass-compose`，通过 `api(project(":glass-core"))` 传递导出核心层）：
  - 主题：`io.github.androidliquidglass.compose.theme`
  - 采样宿主：`io.github.androidliquidglass.compose.backdrop`
  - Modifier 与按压辅助：`io.github.androidliquidglass.compose.modifier`
  - 组件：`io.github.androidliquidglass.compose.components` 与 `io.github.androidliquidglass.compose.components.tabbar`
  - 原创图标：`io.github.androidliquidglass.compose.icons.GlassTabIcons`
  - 无障碍辅助：`io.github.androidliquidglass.compose.a11y`

版本 `0.1.0-alpha01`（alpha 预发布版，**非**稳定版）。

---

## 1. 根 API

### 1.1 `LiquidGlassTheme`

通过 `LocalLiquidGlassTheme` 提供 `LiquidGlassThemeConfig`，并以协调后的 Material3 `ColorScheme` 包裹 `MaterialTheme`（强调色 `primary`、可读的 `onSurface`/`onBackground`）。

```kotlin
@Composable
fun LiquidGlassTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    material: GlassMaterialSpec = LiquidGlassThemeDefaults.material(darkTheme),
    renderMode: GlassRenderMode = GlassRenderMode.Full,
    motion: LiquidGlassMotionSpec = LiquidGlassMotionSpec(),
    contentColors: LiquidGlassContentColors = LiquidGlassThemeDefaults.contentColors(darkTheme),
    highContrast: Boolean = false,
    content: @Composable () -> Unit,
)
```

`GlassMaterialSpec`（默认值）：

| 参数 | 默认值 | 含义 |
| --- | --- | --- |
| `refraction: Dp` | `14.dp` | 边缘峰值折射位移 |
| `lensDepth: Dp` | `22.dp` | 折射弯曲自边缘向内衰减的距离 |
| `blurRadius: Dp` | `6.dp` | 背景模糊半径（`Full` 模式在 `>= 0.5` px 时使用 RenderEffect 模糊） |
| `dispersion: Dp` | `1.1.dp` | 沿折射向量的色散偏移 |
| `highlightIntensity: Float` | `0.9f` | 边缘镜面高光/光泽强度 |
| `innerShadowIntensity: Float` | `0.55f` | 内边缘阴影强度 |
| `outerShadowIntensity: Float` | `0.85f` | 外部柔和投影强度（绘制在胶囊外部） |
| `tint: Color` | `White` alpha `0.16f` | 直通 RGB + 基础透射不透明度 |
| `highlightColor: Color` | `Color.White` | 镜面光颜色 + 强度缩放 |
| `adaptiveContrast: Float` | `0.65f` | 基于亮度的 tint alpha 自适应强度 |
| `saturation: Float` | `1.16f` | 透射色彩饱和度倍率 |
| `brightness: Float` | `0.015f` | 透射亮度提升 |

材质级方法与默认辅助函数：

- `material.tuned(refraction = ..., lensDepth = ..., blurRadius = ..., dispersion = ..., highlightIntensity = ..., innerShadowIntensity = ..., outerShadowIntensity = ..., tint = ..., highlightColor = ..., adaptiveContrast = ..., saturation = ..., brightness = ...)`：按命名参数覆盖的副本。
- `LiquidGlassThemeDefaults.material(darkTheme)`（浅色：`highlightIntensity = 0.95f`、`tint` 为 alpha `0.15f` 的白色；深色：`highlightIntensity = 0.78f`、`innerShadowIntensity = 0.45f`、`tint = Color(0xFF14161C)` alpha `0.22f`）。
- `LiquidGlassThemeDefaults.contentColors(darkTheme)`：
  - `selectedAccent`：浅色 `0xFF007AFF`，深色 `0xFF64B5FF`
  - `unselectedContent`：浅色 `0xFF2D3138`，深色 `0xEBFFFFFF`
  - `primaryContent`：浅色 `0xFF111418`，深色 `0xFFF5F7FA`
  - `secondaryContent`：浅色 `0xFF4B525B`，深色 `0xB8FFFFFF`
  - `surfaceContentForBackdrop`、`backdropBaseColor`（浅色 `0xFFF6F7F9`，深色 `0xFF0F1117`）
- `LiquidGlassMotionSpec(selectionDampingRatio = 0.72f, selectionStiffness = 420f, pressDampingRatio = 0.62f, pressStiffness = 760f, reduceMotion = false)`。

`GlassRenderMode`（`glass-core`）：

| 枚举值 | `isFullLiquidGlass` | 渲染行为 |
| --- | --- | --- |
| `GlassRenderMode.Full` | `true` | AGSL 折射 + RenderEffect 背景模糊 + 色散 + 边缘高光/阴影 + 自适应 tint |
| `GlassRenderMode.RefractionOnly` | `false` | 仅有 AGSL 折射与光照，**无**背景模糊阶段 |
| `GlassRenderMode.LowPowerBlur` | `false` | 仅 RenderEffect 模糊 + tint（无 `RuntimeShader`、无折射）。仅限显式选择开启，绝不自动降级 |

### 1.2 `GlassBackdrop` 与 `GlassBackdropState`

```kotlin
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    state: GlassBackdropState = rememberGlassBackdropState(),
    backdropModifier: Modifier = Modifier,
    backdrop: @Composable () -> Unit,
    content: @Composable () -> Unit,
)
```

契约（严格，绝不静默降级）：

1. 每次绘制仅将 `backdrop` 插槽内容录制一次到单个共享 `GraphicsLayer`（`state.backdropLayer`）并绘制到屏幕，`backdrop` 裁剪到自身边界。
2. `content` 在 `backdrop` **之上**同一窗口内绘制，**不会**被录制进 `backdropLayer`——因此玻璃控件采样背景时不会递归采样到自身。`content` 是普通 `@Composable () -> Unit`（不是 `BoxScope`），请使用内部 `Box(Modifier.fillMaxSize())` 配合 `Modifier.align(...)` 定位浮动栏。
3. 窗口内浮层（`GlassDialog`、`GlassSheet`、`GlassMenu`）托管在 `GlassBackdrop` 内、`content` 之上的同窗口浮层宿主中。
4. 在没有 `GlassBackdrop` 祖先时使用 `Modifier.liquidGlass` 会抛出 `MissingGlassBackdropException`（`IllegalStateException` 子类）。
5. 在 `backdrop` 插槽**内部**放置 `Modifier.liquidGlass` 会抛出 `IllegalStateException`，错误消息包含 `backdrop slot`（非递归采样保护）。

`GlassBackdropState`（通过 `rememberGlassBackdropState()` 创建或直接传入）：

- `lastBackdropRecordNanos: Long`（`@Volatile`，最近一次将背景显示列表录制进共享层的 CPU 纳秒数）
- `backdropWidthPx: Int`、`backdropHeightPx: Int`（`@Volatile`）
- `activeGlassSurfaceCount: Int`（共享该 backdrop 的当前已挂载 `liquidGlass` 表面数量）
- `shaderError: String?`（若 AGSL 编译/预检失败则非空；绝不静默冒充液态玻璃）
- `windowToBackdrop(windowOffset: Offset): Offset`

### 1.3 `Modifier.liquidGlass(...)`

```kotlin
@Composable
fun Modifier.liquidGlass(
    material: GlassMaterialSpec? = null,           // null -> theme.material
    shape: Shape = CircleShape,
    renderMode: GlassRenderMode? = null,           // null -> theme.renderMode
    cornerRadius: Dp? = null,                      // 覆盖着色器 SDF 中 shape 的圆角半径
    lensProvider: ((GlassDrawContext) -> GlassLensParams)? = null,
    pressProvider: ((GlassDrawContext) -> GlassPressParams)? = null,
    alphaProvider: () -> Float = { 1f },
    onShaderError: ((String?) -> Unit)? = null,
): Modifier

class GlassDrawContext(
    val widthPx: Int,
    val heightPx: Int,
    val density: Float,
)
```

- `lensProvider` 和 `pressProvider` **仅在绘制阶段**执行。在其中读取 `Animatable.value` 或手势状态只会触发玻璃重绘，不触发重组。
- 离屏工作被限制在每个表面独立的 `GraphicsLayer` 内，尺寸为 `bounds + 2 * GlassRenderPadding.paddingPx(...)`（每个组件绝不分配全屏离屏层，绝不进行 GPU->CPU 像素回读）。`RuntimeShader` 与 `RenderEffect` 链按表面缓存，通过原地更新 uniform 复用。
- 若 AGSL 编译失败：渲染未模糊的原样背景（`renderEffect = null`），上报 `onShaderError` / `GlassBackdropState.shaderError`，并输出到 Logcat（标签 `GlassSurfaceRenderer`），**绝不**声称自己是液态玻璃。

`GlassLensParams` 与 `GlassPressParams`（`io.github.androidliquidglass.core`）：

```kotlin
data class GlassLensParams(
    val enabled: Boolean = false,
    val centerX: Float = 0f,       // 未加 padding 的本体局部 px
    val centerY: Float = 0f,
    val halfWidth: Float = 0f,
    val halfHeight: Float = 0f,
    val radius: Float = 0f,
    val boost: Float = 1f,
)

data class GlassPressParams(
    val x: Float = 0f,             // 未加 padding 的本体局部 px
    val y: Float = 0f,
    val radiusPx: Float = 80f,
    val amount: Float = 0f,        // 0..1
)
```

内置按压追踪辅助函数（`io.github.androidliquidglass.compose.modifier`）：

- `rememberGlassPressState(): GlassPressState`
- `Modifier.trackGlassPress(state: GlassPressState, enabled: Boolean = true, motion: LiquidGlassMotionSpec = LiquidGlassMotionSpec()): Modifier`——在 Initial 阶段非消费式追踪指针；绘制按压凸起与液滴压扁效果，同时不抢占 `clickable` 或可滚动父容器的点击/滚动手势。
- `GlassPressState.params(ctx, radiusMultiplier = 0.85f): GlassPressParams`、`GlassPressState.scale(): Float`。

示例——带按压凸起与手动折射覆盖的自定义玻璃胶囊：

```kotlin
@Composable
fun CustomGlassPill(onClick: () -> Unit) {
    val pressState = rememberGlassPressState()
    val theme = LocalLiquidGlassTheme.current
    Box(
        modifier = Modifier
            .size(width = 220.dp, height = 56.dp)
            .trackGlassPress(pressState, motion = theme.motion)
            .liquidGlass(
                material = theme.material.tuned(refraction = 18.dp, blurRadius = 8.dp),
                shape = RoundedCornerShape(28.dp),
                pressProvider = { ctx -> pressState.params(ctx) },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("Press me", color = theme.colors.primaryContent, fontSize = 16.sp)
    }
}
```

### 1.4 `GlassFloatingTabBar`（最高优先级独立浮动胶囊标签栏）

```kotlin
@Composable
fun GlassFloatingTabBar(
    items: List<GlassTabItem>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    state: GlassFloatingTabBarState = rememberGlassFloatingTabBarState(selectedIndex),
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    selectedContentColor: Color? = null,
    unselectedContentColor: Color? = null,
    showLabels: Boolean = true,
    height: Dp? = null,
    horizontalMargin: Dp = GlassFloatingTabBarDefaults.HorizontalMargin, // 20.dp
    bottomMargin: Dp = GlassFloatingTabBarDefaults.BottomMargin,         // 14.dp
    maxWidth: Dp = GlassFloatingTabBarDefaults.MaxWidth,                 // 430.dp
    applyNavigationBarInset: Boolean = true,
)
```

模型与状态类型：

```kotlin
@Stable
data class GlassTabItem(
    val key: String,
    val label: String,
    val icon: GlassTabIconPair,             // 原创描边 + 填充矢量图
    val contentDescription: String = label,
)

data class GlassTabIconPair(
    val outlined: ImageVector,
    val filled: ImageVector,
)
```

`GlassTabIcons`（`io.github.androidliquidglass.compose.icons`）内置原创矢量图对：
`Home`、`Explore`、`Layers`、`Search`、`Profile`、`Heart`（每个都含手工编写的 `outlined` 与 `filled` `ImageVector` 路径；不含任何 Apple 资产，不使用 Material 底部导航容器）。

行为特性：

- **绝不**使用 Material `NavigationBar`/`BottomNavigationView`。它是独立的浮动玻璃胶囊，具有可见的左右（`horizontalMargin`）与底部（`bottomMargin` + `applyNavigationBarInset = true` 时的 `WindowInsets.navigationBars`）间隙，宽度上限为 `maxWidth`。在任何模式下（包括 `LowPowerBlur`）胶囊背后都不绘制全宽底板、遮罩或渐变色带。
- 光学选择透镜以槽位为单位通过弹簧（`indicatorPosition` `Animatable`）连续滑动，按速度产生形变（`GlassLensGeometry.dropletScale` 保面积液滴拉伸）并按按压量变形（`GlassTabIndicatorMath.selectionLens` 将透镜约束在胶囊本体内）。水平拖动可连续拨动液滴并附带触觉反馈刻度，同时更新选中项。
- 原创图标随透镜接近程度在 `outlined` 与 `filled` 之间连续交叉淡入淡出。
- 默认 `selectedContentColor`（为 `null` 时）：`primaryContent`（在折射玻璃上保持高可读性；当 `highContrast = true` 时为 `0xFF8CC8FF` / `0xFF0040C8`）。若希望选中图标/文字染主题强调色，请显式传入 `selectedContentColor = theme.colors.selectedAccent`。
- 高度随字体缩放自适应（`showLabels = true` 时基础高度 `Height = 64.dp`，隐藏文字时 `56.dp`，另加字体缩放余量）。
- 无障碍语义：每个标签具有 `Role.Tab`、`selected` 状态、点击与标签语义、`contentDescription`，以及测试标签 `GlassFloatingTabBarDefaults.CapsuleTestTag`（`"glass_floating_tab_bar"`）和 `GlassFloatingTabBarDefaults.tabTestTag(index)`（`"glass_tab_$index"`）。

`GlassFloatingTabBarState`（`rememberGlassFloatingTabBarState(initialIndex = 0)`）：
- `indicatorPositionInSlots: Float`（连续小数槽位位置）
- `isDraggingLens: Boolean`
- `effectivePositionInSlots: Float`（拖动或动画期间的有效位置）
- `lastDrawnLensCenterXPx: Float`（诊断用：最近一次绘制的透镜中心在本体局部坐标中的 X 坐标 px）

`GlassFloatingTabBarDefaults`：
- `Height = 64.dp`、`HorizontalMargin = 20.dp`、`BottomMargin = 14.dp`、`MaxWidth = 430.dp`、`InnerPadding = 5.dp`
- `listBottomPadding(bottomInset: Dp, bottomMargin: Dp = BottomMargin, barHeight: Dp = Height, extraSpacing: Dp = 16.dp): Dp`
- `rememberListContentPadding(extraSpacing: Dp = 16.dp, barHeight: Dp = Height): PaddingValues`——包含导航栏 inset，使滚动内容视觉上从胶囊**后方**穿过，同时最后一项仍能完整滚动到胶囊上方（无需遮罩/底板）。

`GlassTabIndicatorMath`（`io.github.androidliquidglass.core`）提供纯数学辅助函数：`slotWidthPx`、`centerXForSlot`、`continuousSlotPosition`、`nearestIndex`、`selectionLens`。`GlassLensGeometry` 提供 `roundedRectSdf`、`velocityStretch`、`dropletScale`、`pressSquash`、`relativeLuminance`、`clampCornerRadius`。

---

## 2. 组件 API 与单组件覆盖

下列每个组件都接受 `material: GlassMaterialSpec? = null` 与 `renderMode: GlassRenderMode? = null`（以及 `shape`、颜色/内边距参数）。传入 `null` 继承 `LiquidGlassTheme`；传入具体值则**仅覆盖当前组件**。

| 组件 | 签名摘要与默认值 | 示例 |
| --- | --- | --- |
| `GlassSurface` | `(modifier = Modifier, shape = RoundedCornerShape(24.dp), material = null, renderMode = null, contentPadding: Dp = 16.dp, contentAlignment = Alignment.TopStart, pressProvider: ((GlassDrawContext) -> GlassPressParams)? = null, lensProvider: ((GlassDrawContext) -> GlassLensParams)? = null, content: @Composable BoxScope.() -> Unit)` | 见下文 |
| `GlassButton` | RowScope 重载：`(onClick, modifier = Modifier, enabled = true, shape = CircleShape, material = null, renderMode = null, contentColor = theme.colors.primaryContent, contentPadding = PaddingValues(horizontal = 22.dp, vertical = 13.dp), contentArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), interactionSource = remember { MutableInteractionSource() }, content: @Composable RowScope.() -> Unit)`。文本重载：`(text: String, onClick, modifier = Modifier, enabled = true, shape = CircleShape, material = null, renderMode = null, contentColor = theme.colors.primaryContent, fontSize: TextUnit = 16.sp, testTag: String? = null, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 11.dp))` | `GlassButton(text = "Apply", onClick = { ... })` 或 `GlassButton(onClick = { ... }) { Icon(...); Text("Share") }` |
| `GlassCard` | `(modifier = Modifier, onClick: (() -> Unit)? = null, enabled = true, shape = RoundedCornerShape(28.dp), material = null, renderMode = null, contentPadding = PaddingValues(20.dp), interactionSource = remember { MutableInteractionSource() }, content: @Composable ColumnScope.() -> Unit)` | `GlassCard(onClick = { ... }) { Text("Title") }` |
| `GlassTopBar` | `(title: @Composable () -> Unit, modifier = Modifier, navigationIcon: (@Composable () -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, material = null, renderMode = null, shape = CircleShape, horizontalMargin = 16.dp, topMargin = 10.dp, applyStatusBarInset = true, testTag = "glass_top_bar")` | 带边距与状态栏 inset 的浮动胶囊顶栏 |
| `GlassFloatingToolbar` | `(modifier = Modifier, material = null, renderMode = null, shape = CircleShape, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), content: @Composable RowScope.() -> Unit)` | 容纳 `GlassButton` 的工具栏胶囊 |
| `GlassDialog` | `(visible: Boolean, onDismissRequest: () -> Unit, modifier = Modifier, title: String? = null, text: String? = null, confirmText: String? = null, onConfirm: (() -> Unit)? = null, dismissText: String? = null, confirmButton: (@Composable () -> Unit)? = null, dismissButton: (@Composable () -> Unit)? = null, material = null, renderMode = null, shape = RoundedCornerShape(32.dp), maxWidth = 360.dp, dismissOnScrimClick = true, scrimColor = Color.Black.copy(alpha = 0.34f), content: @Composable ColumnScope.() -> Unit = {})` | 窗口内模态框（非 `android.app.Dialog`），`BackHandler`、遮罩点击、`PaneTitle`/`dialog()` 语义。标签：`glass_dialog`、`glass_dialog_confirm`、`glass_dialog_scrim` |
| `GlassSheet` | `(visible: Boolean, onDismissRequest: () -> Unit, modifier = Modifier, title: String? = null, material = null, renderMode = null, shape = RoundedCornerShape(32.dp), dismissOnScrimClick = true, scrimColor = Color.Black.copy(alpha = 0.28f), dismissThreshold = 110.dp, dismissAccessibilityLabel = "Dismiss sheet", content: @Composable ColumnScope.() -> Unit)` | 同窗口底部面板，下拉关闭（`dismissThreshold`），`BackHandler`，无障碍关闭动作。标签：`glass_sheet`、`glass_sheet_handle`、`glass_sheet_scrim` |
| `GlassMenu` | `(expanded: Boolean, onDismissRequest: () -> Unit, items: List<GlassMenuItem>, modifier = Modifier, anchorInWindow: Offset? = null, alignment = Alignment.TopStart, offset = DpOffset(0.dp, 8.dp), width = 236.dp, material = null, renderMode = null, shape = RoundedCornerShape(26.dp), dismissOnOutsideClick = true, scrimColor = Color.Transparent, dismissOnItemClick = true)` | 同窗口菜单，不使用 `Popup` 窗口。标签：`glass_menu`、`glass_menu_outside`，`paneTitle = "GlassMenu"` |
| `GlassTextField` | `(value: String, onValueChange: (String) -> Unit, modifier = Modifier, placeholder = "", accessibilityLabel: String? = null, enabled = true, readOnly = false, singleLine = true, isError = false, shape = RoundedCornerShape(20.dp), material = null, renderMode = null, leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null, keyboardOptions = KeyboardOptions.Default, keyboardActions = KeyboardActions.Default, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp), textStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal), interactionSource = remember { MutableInteractionSource() })` | 包裹 Compose `BasicTextField` 的玻璃容器，带真实 `EditableText` 语义 |
| `GlassSwitch` | `(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier = Modifier, enabled = true, material = null, renderMode = null, checkedTrackColor = theme.colors.selectedAccent, thumbMaterial: GlassMaterialSpec? = null, interactionSource = remember { MutableInteractionSource() })` | `ToggleableState` 开关语义；独立的玻璃轨道与玻璃滑块（`thumbMaterial` 可单独覆盖） |
| `GlassSlider` | `(value: Float, onValueChange: (Float) -> Unit, modifier = Modifier, valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0, enabled = true, onValueChangeFinished: (() -> Unit)? = null, material = null, renderMode = null, activeTrackColor = theme.colors.selectedAccent)` | 玻璃滑块 + 玻璃活动轨道，支持拖动/点按/`SetProgress` 语义 |

`GlassMenuItem`：

```kotlin
data class GlassMenuItem(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,    // 禁用行忽略触摸并暴露 disabled 语义
    val icon: ImageVector? = null,
    val testTag: String? = null,
)
```

`GlassDialog`、`GlassSheet`、`GlassMenu` 的重要浮层规则：

- 三者均调用 `GlassOverlayScaffold`，后者调用 `requireGlassBackdropState(...)`——因此它们**必须组合在 `GlassBackdrop` 树内**（例如其 `content` 插槽中），否则抛出 `MissingGlassBackdropException`。
- 它们绘制在 `GlassBackdrop` 最顶层的 `GlassOverlayHost` 层中——**位于所有 `content`（包括 `GlassFloatingTabBar` 与 `GlassTopBar`）之上**，且在**同一个 Android 窗口**内，因此能折射采样 `backdrop` 且绝不跨窗口。
- 它们的遮罩（scrim）只在该模态框可见时绘制，绝不是常驻底部色带。
- `GlassMenu` 通过 `anchorInWindow`（窗口坐标，例如按钮的 `LayoutCoordinates.positionInWindow()`）定位，`alignment` 决定菜单的哪个角与锚点对齐，`offset` 以 `Dp` 偏移，并带 `12.dp` 屏幕边缘钳制。当 `anchorInWindow == null` 时，按屏幕 `alignment` + `offset` 定位。

### 组件示例（放在 `GlassBackdrop` 的 `content` 插槽内）

```kotlin
// 1) Surface + Card + Button，单组件材质覆盖
val strongLens = LocalLiquidGlassTheme.current.material.tuned(
    refraction = 22.dp,
    blurRadius = 10.dp,
    dispersion = 1.8.dp,
    tint = Color.White.copy(alpha = 0.22f),
)
GlassSurface(
    shape = RoundedCornerShape(28.dp),
    material = strongLens,               // 只覆盖这一个表面
    modifier = Modifier.fillMaxWidth(),
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Glass surface", color = LocalLiquidGlassTheme.current.colors.primaryContent)
        GlassButton(text = "Open dialog", onClick = { showDialog = true }, testTag = "open_dialog")
        GlassButton(
            onClick = { showMenu = true },
            modifier = Modifier.onGloballyPositioned { menuAnchor = it.positionInWindow() },
        ) {
            Icon(GlassTabIcons.Layers.outlined, contentDescription = null)
            Text("Menu")
        }
    }
}

// 2) 顶栏 + 浮动工具栏
GlassTopBar(
    title = { Text("Library", color = LocalLiquidGlassTheme.current.colors.primaryContent) },
    navigationIcon = { Icon(GlassTabIcons.Home.outlined, contentDescription = "Home") },
    actions = {
        GlassButton(text = "Action", onClick = { ... }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp))
    },
    modifier = Modifier.align(Alignment.TopCenter),
)
GlassFloatingToolbar(modifier = Modifier.align(Alignment.CenterEnd)) {
    GlassButton(text = "One", onClick = { ... })
    GlassButton(text = "Two", onClick = { ... })
}

// 3) 控件与文本输入
var checked by remember { mutableStateOf(true) }
GlassSwitch(checked = checked, onCheckedChange = { checked = it }, modifier = Modifier.testTag("demo_switch"))

var sliderValue by remember { mutableStateOf(0.4f) }
GlassSlider(value = sliderValue, onValueChange = { sliderValue = it }, valueRange = 0f..1f)

var query by remember { mutableStateOf("") }
GlassTextField(
    value = query,
    onValueChange = { query = it },
    placeholder = "Search",
    accessibilityLabel = "Search field",
    leadingIcon = { Icon(GlassTabIcons.Search.outlined, contentDescription = null) },
    modifier = Modifier.fillMaxWidth(),
)

// 4) Dialog、Sheet、Menu（同窗口浮层，位于 GlassBackdrop content 内）
GlassDialog(
    visible = showDialog,
    onDismissRequest = { showDialog = false },
    title = "Glass Dialog",
    text = "This dialog samples the real backdrop in the same window.",
    confirmText = "OK",
    onConfirm = { showDialog = false },
    dismissText = "Cancel",
    dismissButton = { GlassButton(text = "Cancel", onClick = { showDialog = false }) },
)
// 注意：若 confirmText 非空，内置确认按钮标签为 "glass_dialog_confirm"；
// 若传入自定义 confirmButton/dismissButton，请在内部自行放置 GlassButton。

GlassSheet(
    visible = showSheet,
    onDismissRequest = { showSheet = false },
    title = "Details",
) {
    Text("Drag handle down or press back to dismiss")
    GlassButton(text = "Close", onClick = { showSheet = false })
}

GlassMenu(
    expanded = showMenu,
    onDismissRequest = { showMenu = false },
    anchorInWindow = menuAnchor,   // 窗口坐标系 Offset?（null -> 屏幕对齐方式定位）
    alignment = Alignment.TopStart,
    items = listOf(
        GlassMenuItem("Alpha", onClick = { /* ... */ }, testTag = "menu_item_alpha"),
        GlassMenuItem("Disabled", onClick = { /* 不会触发 */ }, enabled = false, testTag = "menu_disabled"),
        GlassMenuItem("Delete", icon = GlassTabIcons.Heart.outlined, onClick = { /* ... */ }),
    ),
)
```

（向 `GlassDialog` 传入自定义 `confirmButton`/`dismissButton` 会替换默认文本按钮行；传入 `confirmText`/`onConfirm` 则使用内置带 `glass_dialog_confirm` 标签的 `GlassButton`。）

---

## 3. 内容在浮动 Tab Bar 后方滚动的完整页面

```kotlin
@Composable
fun LiquidGlassScreen() {
    val items = listOf(
        GlassTabItem("home", "Home", GlassTabIcons.Home),
        GlassTabItem("explore", "Explore", GlassTabIcons.Explore),
        GlassTabItem("layers", "Layers", GlassTabIcons.Layers),
        GlassTabItem("search", "Search", GlassTabIcons.Search),
    )
    var selectedIndex by remember { mutableIntStateOf(0) }

    LiquidGlassTheme(darkTheme = isSystemInDarkTheme(), renderMode = GlassRenderMode.Full) {
        val theme = LocalLiquidGlassTheme.current
        GlassBackdrop(
            backdrop = {
                // 被采样的非玻璃内容：把滚动列表或插画放在这里以便被采样。
                // 切勿在此插槽内放置 Modifier.liquidGlass（非递归保护会抛异常）。
                Image(
                    painter = painterResource(R.drawable.backdrop_art),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                // 前景列表：不录制进 backdrop，绘制在 backdrop 之上、TabBar 之下（Z 序）。
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = GlassFloatingTabBarDefaults.rememberListContentPadding(
                        extraSpacing = 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(30) { index ->
                        GlassCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                            Text(
                                "Card #$index (page ${items[selectedIndex].label})",
                                color = theme.colors.primaryContent,
                            )
                        }
                    }
                }

                GlassFloatingTabBar(
                    items = items,
                    selectedIndex = selectedIndex,
                    onSelectedIndexChange = { selectedIndex = it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}
```

关于采样与前景列表的说明：绘制在 `content` 中的项目位于共享 `backdrop` **之上**，因此 `liquidGlass` 卡片采样的是 `backdrop`（`backdrop` 插槽中的背景插画/列表），而**不是**同级的前景 `content` 卡片。如果你希望玻璃折射一个滚动列表，请把该 `LazyColumn` 放进 `backdrop = { ... }`（且该插槽内不放任何 `liquidGlass` 组件）。这是平台 RenderNode 采样边界，详见[采样能力与边界](sampling-and-limits.md)。

---

## 4. 导航示例

### 4.1 基于状态的标签导航（`:demo` 采用的模式）

`:demo`（`LiquidGlassDemoApp`）使用 `selectedTab` 状态配合 `GlassFloatingTabBar` 切换 `GlassBackdrop` `content` 中的前景页面，同时 `GlassBackdrop.backdrop` 保持单实例并持续动画：

```kotlin
var selectedTab by rememberSaveable { mutableIntStateOf(0) }
val tabs = listOf(
    GlassTabItem("home", "Showcase", GlassTabIcons.Home),
    GlassTabItem("controls", "Controls", GlassTabIcons.Layers),
    GlassTabItem("lab", "Lab", GlassTabIcons.Search),
)

LiquidGlassTheme {
    GlassBackdrop(
        backdrop = { SharedAnimatedBackdrop(selectedTab = selectedTab) }, // 跨标签切换保持存活
    ) {
        Box(Modifier.fillMaxSize()) {
            when (tabs[selectedTab.coerceIn(0, tabs.lastIndex)].key) {
                "home" -> ShowcasePage(modifier = Modifier.fillMaxSize())
                "controls" -> ControlsPage(modifier = Modifier.fillMaxSize())
                "lab" -> LabPage(modifier = Modifier.fillMaxSize())
            }
            GlassFloatingTabBar(
                items = tabs,
                selectedIndex = selectedTab,
                onSelectedIndexChange = { selectedTab = it },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
```

因为 `GlassDialog`/`GlassSheet`/`GlassMenu` 会通过 `CompositionLocal` 把自身提升到 `GlassBackdrop` 的 `GlassOverlayHost` 中，所以声明在 `ControlsPage` 内部的对话框依然会绘制在 `GlassFloatingTabBar` **之上**，正确采样 `backdrop`，并由内部 `BackHandler` 处理系统返回键。

### 4.2 Navigation Compose `NavHost` 配合 `GlassFloatingTabBar`

SDK 不依赖 `androidx.navigation`，也不硬编码任何路由。使用 Navigation Compose 时：

- 将 `NavHost`（非玻璃页面，或每个目标页面各自持有 `GlassBackdrop` 的页面）放在 `content` 中。
- 如果 `GlassBackdrop` 包裹整个应用根部，请将 `GlassFloatingTabBar` 放在 `NavHost` 之外的 `content` 内，通过 `NavController.currentBackStackEntryAsState()` 同步 `selectedIndex`，并使用 `launchSingleTop = true` / `restoreState = true` / `saveState = true` 导航。
- 切勿将 `NavHost` 包进 `backdrop`、同时又在其中放置使用 `liquidGlass` 的目标页面——这会违反非递归保护。正确做法：把非玻璃背景媒体放进 `backdrop`，把 `NavHost` 与玻璃页面放进 `content`（含 `GlassSurface`/`GlassCard` 的页面依然采样 `backdrop`）。或者每个目标页面拥有自己的 `GlassBackdrop`，并在全屏详情页隐藏全局 TabBar。

```kotlin
val navController = rememberNavController()
val backStack by navController.currentBackStackEntryAsState()
val currentRoute = backStack?.destination?.route ?: "home"

LiquidGlassTheme {
    GlassBackdrop(backdrop = { SharedBackdropArt() }) {
        Box(Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = "home",
                modifier = Modifier.fillMaxSize(),
            ) {
                composable("home") { HomeRouteContent() }
                composable("explore") { ExploreRouteContent() }
                composable("profile") { ProfileRouteContent() }
            }
            GlassFloatingTabBar(
                items = items,
                selectedIndex = items.indexOfFirst { it.key == currentRoute }.coerceAtLeast(0),
                onSelectedIndexChange = { index ->
                    navController.navigate(items[index].key) {
                        popUpTo("home") { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
```

（`NavHost` 与 `rememberNavController` 来自 `androidx.navigation:navigation-compose`，需由接入方应用自行添加依赖。）

---

## 5. 无障碍、减少动态、字体缩放、高对比度

- `rememberSystemReduceMotion(): Boolean`（`io.github.androidliquidglass.compose.a11y`）：实时检查系统动画时长缩放（`ValueAnimator.getDurationScale() == 0f`）的可组合函数。
- `isGlassReduceMotionEnabled(): Boolean`：`LocalLiquidGlassTheme.current.motion.reduceMotion || rememberSystemReduceMotion()`。
- 开启减少动态时：TabBar 透镜弹簧禁用超调（利落无弹跳归位），`GlassDialog`/`GlassSheet`/`GlassMenu` 淡入淡出时长变为 `0ms`，按压形变与光学凸起动画被抑制，Demo 背景的持续运动也按同一标志减速/停止。
- 字体缩放：`GlassFloatingTabBar` 根据 `LocalDensity.current.fontScale` 增加高度余量；标签文本通过 Compose `Text` 自动换行/省略。已在 `GlassFloatingTabBarInstrumentedTest` 中以字体缩放 `1.6` 验证。
- `LiquidGlassTheme` 中 `highContrast = true`：增强材质对比（调整主题中的折射/内阴影/tint 对比）并采用更深/更亮的选中文本色（浅色 `0xFF0040C8` / 深色 `0xFF8CC8FF`）。自定义内容可读取 `LocalLiquidGlassTheme.current.highContrast`。
- 组件内置语义：标签上的 `Role.Tab` + `selected` + `contentDescription`，`GlassSwitch` 上的 `ToggleableState`，`GlassSlider` 上的 `SetProgress`，`GlassTextField` 上的 `EditableText`/`SetText`（经由底层 Compose 文本框），`GlassDialog`/`GlassSheet` 上的 `dialog()` + `paneTitle`，`GlassMenu` 上的 `paneTitle`，以及面板手柄上的无障碍 `onClick` 关闭动作。
