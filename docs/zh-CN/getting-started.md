# 从零开始：环境要求、构建运行、接入与 Material 替换规则

> 语言：**简体中文** · [English](../getting-started.md)

## 1. 系统与工具链要求

| 项目 | 数值 | 原因说明 |
| --- | --- | --- |
| `minSdk`（`:glass-core`、`:glass-compose`、`:demo` 三个模块统一） | **34**（Android 14+） | 硬性约束：仅支持 Android 14 及以上。代码中刻意**不包含任何 Android 13 / API 33 回退分支**或 `SDK_INT` 分流逻辑。`RuntimeShader` + `RenderEffect` 硬件管线与 Compose `GraphicsLayer` 行为仅在 API 34+ 上验证。 |
| `compileSdk` | **35** | 为匹配构建环境中已安装的 Android SDK 平台 `android-35` 与 build-tools `35.0.0`（环境中同时装有 `android-34` 与 `android-35`）。使用 API 35 编译桩保证工程可直接在当前 SDK 环境构建，同时运行下限仍为 Android 14（`minSdk = 34`）：所有运行时渲染 API（`RuntimeShader` API 33+、`RenderEffect.createRuntimeShaderEffect` API 33+、`RenderEffect.createChainEffect` API 29+）在 API 34 上均已存在。 |
| Demo `targetSdk` / `versionName` | `35` / `0.1.0-alpha01` | 预发布 alpha 坐标——绝不称为稳定版。 |
| 构建工具 | Gradle `8.10`（wrapper）、AGP `8.7.3`、Kotlin `2.0.21`、Compose 编译器插件 `org.jetbrains.kotlin.plugin.compose` `2.0.21`、Compose BOM `2024.12.01` | 声明于 `gradle/libs.versions.toml`。 |
| JDK | 编译需 JDK 17+（模块 `sourceCompatibility`/`targetCompatibility`/`jvmTarget` 均为 `17`）；CI 使用 JDK 21 Temurin | 用 `java -version` 确认。 |
| 设备 / 模拟器 | Android 14（API 34）及以上，强烈建议使用硬件 GPU 真机 | `RuntimeShader` 依赖 GPU 硬件渲染。使用 TCG（`-accel off`）+ SwiftShader（`swiftshader_indirect`）的模拟器像素结果正确，但纯软件渲染速度**不能代表**真机 GPU 性能。 |

## 2. 从零构建并运行本仓库

1. **安装前置环境**：
   - JDK 21（或 17）。
   - Android SDK Platform `android-35`、Build-Tools `35.0.0` 与 Platform-Tools（`adb`）。
   - 一台 Android 14+ 真机（开启 USB 调试）或 API 34+ 模拟器。
2. **配置本地 SDK 路径**：在仓库根目录创建 `local.properties`（已被 `.gitignore` 忽略，严禁提交）：
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```
   或者设置环境变量 `export ANDROID_HOME=/path/to/Android/Sdk`。
3. **构建所有模块并运行 JVM 单元测试**：
   ```bash
   ./gradlew :glass-core:testDebugUnitTest :glass-compose:testDebugUnitTest \
             :glass-compose:assembleDebug :glass-compose:assembleDebugAndroidTest \
             :demo:assembleDebug :demo:assembleDebugAndroidTest
   ```
4. **安装并启动 Demo App**：
   ```bash
   adb install -r demo/build/outputs/apk/debug/demo-debug.apk
   adb shell am start -n io.github.androidliquidglass.demo/.MainActivity
   ```
5. **在连接的 API 34+ 设备/模拟器上运行仪器测试**（请串行执行——不要在单台设备上用一条并行 Gradle 命令同时跑两个模块）：
   ```bash
   ./gradlew :glass-compose:connectedDebugAndroidTest
   ./gradlew :demo:connectedDebugAndroidTest
   ```
   由于 `gradle.properties` 设置了 `org.gradle.parallel=true`，把两个任务写进同一条 `./gradlew` 会让两套测试在同一台模拟器上并发跑（互相抢窗口、抢焦点、干扰触摸）。请使用上面两条独立命令，或加 `--no-parallel`。
   也可以用 `am instrument` 单独运行某个测试类：
   ```bash
   adb shell am instrument -w -r \
     -e class io.github.androidliquidglass.compose.GlassFloatingTabBarInstrumentedTest \
     io.github.androidliquidglass.compose.test/androidx.test.runner.AndroidJUnitRunner

   adb shell am instrument -w -r \
     -e class io.github.androidliquidglass.compose.GlassRefractionAndComponentsInstrumentedTest \
     io.github.androidliquidglass.compose.test/androidx.test.runner.AndroidJUnitRunner

   adb shell am instrument -w -r \
     -e class io.github.androidliquidglass.demo.DemoAppInstrumentedTest \
     io.github.androidliquidglass.demo.test/androidx.test.runner.AndroidJUnitRunner

   adb shell am instrument -w -r \
     -e class io.github.androidliquidglass.demo.DemoShowcaseEvidenceInstrumentedTest \
     io.github.androidliquidglass.demo.test/androidx.test.runner.AndroidJUnitRunner
   ```
   注意事项：`:glass-compose` 的仪器测试 APK 为自目标包（`targetPackage = io.github.androidliquidglass.compose.test`，宿主 Activity 为 `androidx.activity.ComponentActivity`）。在纯软件渲染或后台服务较多的模拟器上，测试前请保持 CPU 空闲（若存在 CPU 争用，先执行 `./gradlew --stop` 停掉 Gradle 守护进程）；在专用测试模拟器上可设置 `adb shell settings put global hide_error_dialogs 1`，避免无关后台应用的 ANR 弹窗抢占测试 Activity 的窗口焦点（`hasWindowFocus()`）。

## 3. 在业务项目中接入 SDK

Maven 坐标（group / artifact / version）：

- `io.github.androidliquidglass:glass-core:0.1.0-alpha01`
- `io.github.androidliquidglass:glass-compose:0.1.0-alpha01`（其 `api(project(":glass-core"))` 依赖会自动传递引入 `glass-core`）

**发布状态声明**：`0.1.0-alpha01` **尚未发布到 Maven Central 或 Google Maven**。你可以选择以下任一方式接入：
- 在本地执行 `./gradlew publishToMavenLocal` 安装到本机 Maven 仓库（详见[发布指南](publishing.md)），或
- 将本仓库模块作为源码模块直接加入你的 Gradle 工程（`implementation(project(":glass-compose"))`）。

### 从零配置接入工程

消费方根目录 `settings.gradle.kts`：

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        mavenLocal() // 通过 publishToMavenLocal 接入时需要；纯源码模块接入可移除
    }
}
rootProject.name = "MyGlassApp"
include(":app")
```

App 模块 `build.gradle.kts`（源码模块或本地 Maven 二选一）：

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.myglassapp"
    compileSdk = 35
    defaultConfig {
        minSdk = 34
        targetSdk = 35
    }
    buildFeatures {
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // 方式 A：./gradlew publishToMavenLocal 生成的本地 Maven 构件
    implementation("io.github.androidliquidglass:glass-compose:0.1.0-alpha01")

    // 方式 B：同一工程内的源码模块（与 A 二选一，不要同时添加）：
    // implementation(project(":glass-compose"))

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
}
```

Activity 建议开启 edge-to-edge（或自行处理 Insets），并将所有玻璃 UI 放在 `LiquidGlassTheme` -> `GlassBackdrop` 下：

```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LiquidGlassTheme(darkTheme = isSystemInDarkTheme()) {
                GlassBackdrop(
                    backdrop = {
                        // 被采样的非玻璃背景：图片、渐变、列表、Canvas 等
                        Image(
                            painter = painterResource(R.drawable.my_photo),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    },
                ) {
                    // 前景：玻璃组件 + 滚动列表 + 悬浮标签栏
                    Box(Modifier.fillMaxSize()) {
                        GlassFloatingTabBar(
                            items = myTabs,
                            selectedIndex = selectedTab,
                            onSelectedIndexChange = { selectedTab = it },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
    }
}
```

## 4. Material 可通过主题配置 vs. 必须显式替换的组件

`LiquidGlassTheme` 内部包装了 Material3 的 `MaterialTheme`，并根据 `LiquidGlassContentColors` 生成协调的 `ColorScheme`：
- `primary` = `contentColors.selectedAccent`，`onBackground` / `onSurface` = `contentColors.primaryContent`。
- 因此**纯颜色驱动的 Material 文本、图标、分割线**（未硬编码颜色、继承 `MaterialTheme.colorScheme` / `LocalContentColor`）可以通过主题自动配色。

但是，**绘制不透明容器底色或创建独立 Android 窗口的结构性 Material3 组件，仅靠修改主题颜色绝不可能变成真液态玻璃**——必须显式替换为 `Glass*` 组件或包裹 `Modifier.liquidGlass`，让它们采样 `GlassBackdrop`：

| Material 3 / Android View 组件 | 仅靠主题配色能否变成液态玻璃？ | 替换 / 集成规则 |
| --- | --- | --- |
| `Text`（未指定 `color`） | **可以（仅限颜色适配）** | 继承 `onBackground`/`onSurface`。在明亮/复杂背景玻璃上建议显式用 `color = LocalLiquidGlassTheme.current.colors.primaryContent` 保证可读性。本身不折射采样。 |
| `Icon`（默认 `tint`） | **可以（仅限颜色适配）** | 继承 `LocalContentColor`。要呈现玻璃质感，需放进 `GlassSurface` 或外层容器加 `Modifier.liquidGlass`。 |
| `HorizontalDivider` / `VerticalDivider` | **可以（仅限颜色）** | 默认使用 `MaterialTheme.colorScheme.outlineVariant`，本身不是玻璃。 |
| `Button`、`FilledTonalButton`、`OutlinedButton`、`ElevatedButton`、`TextButton` | **不行——必须显式替换** | 替换为 `GlassButton`。Material 按钮绘制 `containerColor` 实心填充，改 `colorScheme` 只会换那块实心底色，完全没有折射。 |
| `FloatingActionButton` / `ExtendedFloatingActionButton` | **不行——必须显式替换** | 使用 `GlassButton` 的 `RowScope` 内容槽放图标+文字，或用 `GlassSurface(shape = CircleShape)` / `Modifier.liquidGlass(shape = CircleShape)` 包裹自定义可点击容器。 |
| `Card`、`ElevatedCard`、`OutlinedCard` | **不行——必须显式替换** | 替换为 `GlassCard`（支持可选 `onClick`）或 `GlassSurface`。 |
| `Surface`（作为玻璃容器）/ 自定义背景 `Box` | **不行——必须显式包裹** | 使用 `GlassSurface`，或在 `GlassBackdrop` 的 `content`（或浮层）作用域内给自定义布局加 `Modifier.liquidGlass(shape = ...)`。 |
| `NavigationBar` + `NavigationBarItem` / `BottomNavigationView` | **明令禁止的伪悬浮方案** | **绝不允许**给 `NavigationBar` / `BottomNavigationView` 圆角化冒充悬浮胶囊。必须替换为 `GlassFloatingTabBar`（`horizontalMargin`、`bottomMargin`、`applyNavigationBarInset`）。 |
| `TopAppBar` / `CenterAlignedTopAppBar` / `MediumTopAppBar` | **不行——必须显式替换** | 替换为 `GlassTopBar`（独立顶部悬浮胶囊，支持 `horizontalMargin`、`topMargin`、`applyStatusBarInset`），或对自定义顶栏布局使用 `Modifier.liquidGlass(shape = ...)`。 |
| `AlertDialog` / `BasicAlertDialog` / `android.app.Dialog` / `DialogFragment` | **不行——独立窗口无法采样** | 替换为 `GlassDialog`（在 `GlassBackdrop` 同窗口浮层宿主内渲染，可真实折射背景）。 |
| `ModalBottomSheet` / `ModalBottomSheetLayout` | **不行——必须显式替换** | 替换为 `GlassSheet`（同窗口浮层宿主，支持下拉关闭与 `BackHandler`）。 |
| `DropdownMenu` / `Popup` / `PopupMenu` | **不行——`Popup` 会创建额外窗口/层** | 替换为 `GlassMenu`（`GlassMenuItem` 列表、支持 `anchorInWindow` 或对齐偏移、支持外部点击关闭）。 |
| `TextField` / `OutlinedTextField` | **不行——必须显式替换** | 替换为 `GlassTextField`（玻璃容器 + 真实 Compose 输入语义，支持 `leadingIcon`/`trailingIcon`、`isError`）。 |
| `Switch` | **不行——必须显式替换** | 替换为 `GlassSwitch`（玻璃轨道与玻璃滑块材质、按压形变）。 |
| `Slider` | **不行——必须显式替换** | 替换为 `GlassSlider`（玻璃滑块与进度轨道，支持拖动、点击和语义调节）。 |
| 悬浮工具栏（自定义 `Row`） | **不行——必须显式包裹** | 使用 `GlassFloatingToolbar` 并放入 `GlassButton` 等组件。 |

### 非玻璃 Material 组件与 `GlassBackdrop` 共存规则

普通 Material3 `Text`、`Icon`、`LazyColumn`、`Column`、`Row`、`Box`、`Spacer` 放在 `GlassBackdrop` 的 `content` 中完全正常——它们只是绘制在背景之上而不发生折射。放在 `content` 中的非玻璃 Material 按钮/卡片会渲染成不透明色块挡住背景且永不折射。放在 `backdrop` 槽位中的普通列表（不使用 `liquidGlass`）**会被正常采样**（但严禁在 `backdrop` 槽位内使用 `Modifier.liquidGlass`——防递归契约见[采样与限制](sampling-and-limits.md)）。

## 5. 最小可运行完整页面示例

```kotlin
@Composable
fun QuickStartScreen() {
    var selected by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        GlassTabItem("home", "Home", GlassTabIcons.Home, contentDescription = "Home tab"),
        GlassTabItem("explore", "Explore", GlassTabIcons.Explore, contentDescription = "Explore tab"),
        GlassTabItem("profile", "Profile", GlassTabIcons.Profile, contentDescription = "Profile tab"),
    )

    LiquidGlassTheme(darkTheme = false) {
        GlassBackdrop(
            backdrop = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = GlassFloatingTabBarDefaults.rememberListContentPadding(),
                ) {
                    items(24) { index ->
                        Text(
                            text = "Backdrop row #$index — sampled behind floating glass",
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                            fontSize = 18.sp,
                        )
                    }
                }
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                GlassFloatingTabBar(
                    items = tabs,
                    selectedIndex = selected,
                    onSelectedIndexChange = { selected = it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}
```
