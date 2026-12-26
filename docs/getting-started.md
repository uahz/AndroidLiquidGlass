# Getting Started: Requirements, Build, Setup, and Material Integration

> Language: **English** · [简体中文](zh-CN/getting-started.md)

## 1. System and toolchain requirements

| Item | Value | Rationale |
| --- | --- | --- |
| `minSdk` (all 3 modules: `:glass-core`, `:glass-compose`, `:demo`) | **34** (Android 14+) | Hard requirement: Android 14+ only. The codebase intentionally contains **no Android 13 / API 33 fallback branches** and no `SDK_INT` split paths. `RuntimeShader` + `RenderEffect` hardware pipelines and Compose `GraphicsLayer` behavior are validated only on API 34+. |
| `compileSdk` | **35** | Chosen to match the installed Android SDK platform `android-35` and build-tools `35.0.0` in the build environment (both `android-34` and `android-35` are installed). Compiling against API 35 lets the project use the latest platform SDK stubs while the runtime floor stays Android 14 (`minSdk = 34`); all runtime rendering APIs used (`RuntimeShader` API 33+, `RenderEffect.createRuntimeShaderEffect` API 33+, `RenderEffect.createChainEffect` API 29+) exist on API 34. |
| Demo `targetSdk` / `versionName` | `35` / `0.1.0-alpha01` | Pre-release alpha coordinate — never label it stable. |
| Build tools | Gradle `8.10` (wrapper), AGP `8.7.3`, Kotlin `2.0.21`, Compose Compiler plugin `org.jetbrains.kotlin.plugin.compose` `2.0.21`, Compose BOM `2024.12.01` | Declared in `gradle/libs.versions.toml`. |
| JDK | JDK 17+ to compile (modules set `sourceCompatibility`/`targetCompatibility`/`jvmTarget` = `17`); JDK 21 Temurin used in CI | Verify with `java -version`. |
| Device / emulator | Android 14 (API 34) or higher, hardware GPU strongly recommended | `RuntimeShader` requires GPU hardware rendering. Emulators using TCG (`-accel off`) + SwiftShader (`swiftshader_indirect`) can render correct pixels but run in pure software and are **not** representative of device GPU speed. |

## 2. Build and run this repository from zero

1. **Install prerequisites**:
   - JDK 21 (or 17).
   - Android SDK Platform `android-35`, Build-Tools `35.0.0`, and Android SDK Platform-Tools (`adb`).
   - An Android 14+ device (USB debugging enabled) or an API 34+ emulator.
2. **Point the project to your SDK**: create `local.properties` in the repo root (this file is git-ignored and must never be committed):
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```
   Alternatively export `ANDROID_HOME=/path/to/Android/Sdk`.
3. **Build everything and run JVM unit tests**:
   ```bash
   ./gradlew :glass-core:testDebugUnitTest :glass-compose:testDebugUnitTest \
             :glass-compose:assembleDebug :glass-compose:assembleDebugAndroidTest \
             :demo:assembleDebug :demo:assembleDebugAndroidTest
   ```
4. **Install and launch the Demo app**:
   ```bash
   adb install -r demo/build/outputs/apk/debug/demo-debug.apk
   adb shell am start -n io.github.androidliquidglass.demo/.MainActivity
   ```
5. **Run instrumented tests on a connected API 34+ device/emulator** (sequentially — never combine both modules in one parallel Gradle invocation on a single device):
   ```bash
   ./gradlew :glass-compose:connectedDebugAndroidTest
   ./gradlew :demo:connectedDebugAndroidTest
   ```
   Because `gradle.properties` sets `org.gradle.parallel=true`, putting both tasks in one `./gradlew` command runs their tests concurrently on the same emulator (competing windows, stolen focus and touch interference). Use two separate invocations as above, or `--no-parallel`.
   Or run individual classes directly with `am instrument`:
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
   Note: `:glass-compose` instrumented tests are self-targeting (`targetPackage = io.github.androidliquidglass.compose.test`, using `androidx.activity.ComponentActivity`). On an emulator with software rendering or heavy background services, keep the CPU idle before/during test runs (stop Gradle daemons with `./gradlew --stop` if CPU is contended) and suppress system ANR dialog focus theft (`adb shell settings put global hide_error_dialogs 1` on test emulators) so ANR dialogs from unrelated background apps do not steal `hasWindowFocus()`.

## 3. Using the SDK in a consuming project

Maven coordinates (group / artifact / version):

- `io.github.androidliquidglass:glass-core:0.1.0-alpha01`
- `io.github.androidliquidglass:glass-compose:0.1.0-alpha01` (`api(project(":glass-core"))`, so depending on `glass-compose` transitively brings `glass-core`)

**Publication status**: version `0.1.0-alpha01` is **NOT published to Maven Central or Google Maven**. You must either:
- build/install it locally to `mavenLocal()` (`./gradlew publishToMavenLocal`, see [Publishing](publishing.md)), or
- include the modules directly as source in your Gradle build (`implementation(project(":glass-compose"))`).

### From-zero consuming app configuration

In your consuming project's `settings.gradle.kts`:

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
        mavenLocal() // needed when consuming via publishToMavenLocal; remove for pure source integration
    }
}
rootProject.name = "MyGlassApp"
include(":app")
```

In your app module's `build.gradle.kts` (using source modules or local Maven):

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
    // Option A: local Maven artifacts from ./gradlew publishToMavenLocal
    implementation("io.github.androidliquidglass:glass-compose:0.1.0-alpha01")

    // Option B: source modules in the same build (use one of A or B, not both):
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

Your app Activity must enable edge-to-edge (or handle insets explicitly) and place all glass UI under `LiquidGlassTheme` -> `GlassBackdrop`:

```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LiquidGlassTheme(darkTheme = isSystemInDarkTheme()) {
                GlassBackdrop(
                    backdrop = {
                        // Non-glass background to sample: images, gradients, lists, Canvas.
                        Image(
                            painter = painterResource(R.drawable.my_photo),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    },
                ) {
                    // Foreground: glass surfaces + scrolling lists + floating tab bar.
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

## 4. Material theme-configurable vs. explicit `Glass*` replacement

`LiquidGlassTheme` internally wraps Material3 `MaterialTheme` with a harmonized `ColorScheme` derived from `LiquidGlassContentColors`:
- `primary` = `contentColors.selectedAccent`, `onPrimary` = white/dark suitable content, `onBackground` / `onSurface` = `contentColors.primaryContent`.
- This means **color-only Material widgets and plain text/icons** that inherit `MaterialTheme.colorScheme` and `LocalContentColor` can adapt via theme without swapping the composable class.

However, **structural Material3 widgets that paint opaque surfaces or create separate Android windows CANNOT become real Liquid Glass by changing theme colors alone** — they must be explicitly replaced by `Glass*` widgets or `Modifier.liquidGlass` so they sample `GlassBackdrop`:

| Material 3 / Android View widget | Can theme colors alone make it Liquid Glass? | Replacement / integration rule |
| --- | --- | --- |
| `Text` (no hard-coded `color`) | **Yes (color adaptation only)** | Inherits `onBackground`/`onSurface` from `MaterialTheme`. Over bright/mixed backdrops prefer `color = LocalLiquidGlassTheme.current.colors.primaryContent` for guaranteed legibility. Does **not** sample backdrop. |
| `Icon` (default `tint`) | **Yes (color adaptation only)** | Inherits `LocalContentColor`. Glass look requires placing it inside `GlassSurface` or giving its container `Modifier.liquidGlass`. |
| `HorizontalDivider` / `VerticalDivider` | **Yes (color only)** | Uses `MaterialTheme.colorScheme.outlineVariant` by default. Not glass itself. |
| `Button`, `FilledTonalButton`, `OutlinedButton`, `ElevatedButton`, `TextButton` | **No — replace explicitly** | Replace with `GlassButton`. Material buttons fill `containerColor`; changing `colorScheme` only recolors that opaque fill and performs **zero** refraction. |
| `FloatingActionButton` / `ExtendedFloatingActionButton` | **No — replace explicitly** | Use `GlassButton` with custom `RowScope` content (icon + text), or `GlassSurface(shape = CircleShape)` / `Modifier.liquidGlass(shape = CircleShape)` on your own clickable container. |
| `Card`, `ElevatedCard`, `OutlinedCard` | **No — replace explicitly** | Replace with `GlassCard` (supports optional `onClick`), or `GlassSurface`. |
| `Surface` (as a glass container) / custom `Box` background | **No — wrap explicitly** | Use `GlassSurface` for prebuilt glass containers, or `Modifier.liquidGlass(shape = ...)` on your own layout inside `GlassBackdrop`'s `content` (or overlay) scope. |
| `NavigationBar` + `NavigationBarItem` / `BottomNavigationView` | **Forbidden pattern** | **Never** round `NavigationBar` / `BottomNavigationView` corners and call it a floating capsule. Replace with `GlassFloatingTabBar` (`horizontalMargin`, `bottomMargin`, `applyNavigationBarInset`). |
| `TopAppBar` / `CenterAlignedTopAppBar` / `MediumTopAppBar` | **No — replace explicitly** | Replace with `GlassTopBar` (independent floating top capsule with `horizontalMargin`, `topMargin`, `applyStatusBarInset`), or apply `Modifier.liquidGlass(shape = ...)` to a custom app bar layout. |
| `AlertDialog` / `BasicAlertDialog` / `android.app.Dialog` / `DialogFragment` | **No — separate window cannot be sampled** | Replace with `GlassDialog` (rendered in `GlassBackdrop`'s same-window overlay host so it truly refracts the background). |
| `ModalBottomSheet` / `ModalBottomSheetLayout` | **No — replace explicitly** | Replace with `GlassSheet` (same-window overlay host, drag-to-dismiss, `BackHandler`). |
| `DropdownMenu` / `Popup` / `PopupMenu` | **No — `Popup` creates another window/layer** | Replace with `GlassMenu` (`GlassMenuItem` list, `anchorInWindow` or alignment/offset, outside-click dismissal). |
| `TextField` / `OutlinedTextField` | **No — replace explicitly** | Replace with `GlassTextField` (glass container + real Compose text input semantics, `leadingIcon`/`trailingIcon`, `isError`). |
| `Switch` | **No — replace explicitly** | Replace with `GlassSwitch` (glass track and glass thumb material, press squash). |
| `Slider` | **No — replace explicitly** | Replace with `GlassSlider` (glass thumb and active track, drag/tap/semantics support). |
| Toolbars floating over content (custom `Row`) | **No — wrap explicitly** | Use `GlassFloatingToolbar` or `GlassButton` items inside it. |

### Coexistence rule for non-glass Material widgets inside `GlassBackdrop`

Plain Material3 `Text`, `Icon`, `LazyColumn`, `Column`, `Row`, `Box`, and `Spacer` work fine inside `GlassBackdrop` `content` — they simply draw on top without refracting. Non-glass Material buttons/cards placed in `content` will render as opaque colored blocks that block the background visually and will never refract it. Non-glass Material lists placed in `backdrop` slot **are sampled** (and must not use `liquidGlass` inside that slot — see the non-recursion guard in [Sampling & Limits](sampling-and-limits.md)).

## 5. Minimal complete screen example (from zero)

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
