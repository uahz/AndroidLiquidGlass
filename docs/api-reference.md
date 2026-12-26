# API Reference and Usage Examples

> Language: **English** · [简体中文](zh-CN/api-reference.md)

Package namespaces:

- Core (`:glass-core`): `io.github.androidliquidglass.core` (`GlassRenderMode`, `GlassMaterialSpec` render params, `GlassLensParams`, `GlassPressParams`, `GlassRenderParams`, `GlassShaderContract`, `GlassRenderPadding`, `GlassLensGeometry`, `GlassTabIndicatorMath`, `GlassSamplingScenario`, `SamplingSupportLevel`, `ViewSamplingInspector`, `GlassSurfaceRenderer`).
- Compose (`:glass-compose`, re-exposes core via `api(project(":glass-core"))`):
  - Theme: `io.github.androidliquidglass.compose.theme`
  - Sampling host: `io.github.androidliquidglass.compose.backdrop`
  - Modifier & press helpers: `io.github.androidliquidglass.compose.modifier`
  - Components: `io.github.androidliquidglass.compose.components` and `io.github.androidliquidglass.compose.components.tabbar`
  - Original icons: `io.github.androidliquidglass.compose.icons.GlassTabIcons`
  - Accessibility helpers: `io.github.androidliquidglass.compose.a11y`

Version `0.1.0-alpha01` (alpha pre-release; **not** stable).

---

## 1. Root APIs

### 1.1 `LiquidGlassTheme`

Provides `LiquidGlassThemeConfig` through `LocalLiquidGlassTheme` and wraps Material3 `MaterialTheme` with a harmonized `ColorScheme` (accent `primary`, readable `onSurface`/`onBackground`).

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

`GlassMaterialSpec` (defaults):

| Parameter | Default | Meaning |
| --- | --- | --- |
| `refraction: Dp` | `14.dp` | Peak edge refraction displacement |
| `lensDepth: Dp` | `22.dp` | Distance from rim over which lens bending decays |
| `blurRadius: Dp` | `6.dp` | Backdrop blur radius (`Full` uses RenderEffect blur when `>= 0.5` px) |
| `dispersion: Dp` | `1.1.dp` | Chromatic dispersion offset along refraction vector |
| `highlightIntensity: Float` | `0.9f` | Specular rim / sheen strength |
| `innerShadowIntensity: Float` | `0.55f` | Inner rim shadow strength |
| `outerShadowIntensity: Float` | `0.85f` | Outer soft shadow strength (drawn outside capsule) |
| `tint: Color` | `White` alpha `0.16f` | Straight RGB + base transmission alpha |
| `highlightColor: Color` | `Color.White` | Specular light color + intensity scale |
| `adaptiveContrast: Float` | `0.65f` | Luminance adaptation of tint alpha |
| `saturation: Float` | `1.16f` | Transmitted color saturation multiplier |
| `brightness: Float` | `0.015f` | Transmitted brightness lift |

Material-level methods and defaults helpers:

- `material.tuned(refraction = ..., lensDepth = ..., blurRadius = ..., dispersion = ..., highlightIntensity = ..., innerShadowIntensity = ..., outerShadowIntensity = ..., tint = ..., highlightColor = ..., adaptiveContrast = ..., saturation = ..., brightness = ...)`: copy with named overrides.
- `LiquidGlassThemeDefaults.material(darkTheme)` (light: `highlightIntensity = 0.95f`, `tint` white alpha `0.15f`; dark: `highlightIntensity = 0.78f`, `innerShadowIntensity = 0.45f`, `tint = Color(0xFF14161C)` alpha `0.22f`).
- `LiquidGlassThemeDefaults.contentColors(darkTheme)`:
  - `selectedAccent`: light `0xFF007AFF`, dark `0xFF64B5FF`
  - `unselectedContent`: light `0xFF2D3138`, dark `0xEBFFFFFF`
  - `primaryContent`: light `0xFF111418`, dark `0xFFF5F7FA`
  - `secondaryContent`: light `0xFF4B525B`, dark `0xB8FFFFFF`
  - `surfaceContentForBackdrop`, `backdropBaseColor` (light `0xFFF6F7F9`, dark `0xFF0F1117`)
- `LiquidGlassMotionSpec(selectionDampingRatio = 0.72f, selectionStiffness = 420f, pressDampingRatio = 0.62f, pressStiffness = 760f, reduceMotion = false)`.

`GlassRenderMode` (`glass-core`):

| Enum entry | `isFullLiquidGlass` | Rendering behavior |
| --- | --- | --- |
| `GlassRenderMode.Full` | `true` | AGSL refraction + RenderEffect backdrop blur + dispersion + rim specular/shadows + adaptive tint |
| `GlassRenderMode.RefractionOnly` | `false` | AGSL refraction and lighting **without** backdrop blur stage |
| `GlassRenderMode.LowPowerBlur` | `false` | RenderEffect blur + tint only (no `RuntimeShader`, no refraction). Explicit opt-in only, never automatic |

### 1.2 `GlassBackdrop` and `GlassBackdropState`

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

Contract (strict, never silently degraded):

1. Only `backdrop` slot content is recorded once per draw pass into a single shared `GraphicsLayer` (`state.backdropLayer`) and drawn to screen. `backdrop` is clipped to bounds.
2. `content` is drawn **above** `backdrop` in the same window and is **not** recorded into `backdropLayer` — glass in `content` samples the backdrop without recursively sampling itself. `content` is a plain `@Composable () -> Unit` (not `BoxScope`), so use an inner `Box(Modifier.fillMaxSize())` and `Modifier.align(...)` to position floating bars.
3. In-window overlays (`GlassDialog`, `GlassSheet`, `GlassMenu`) are hosted above `content` inside `GlassBackdrop` in the same Android window.
4. `Modifier.liquidGlass` without a `GlassBackdrop` ancestor throws `MissingGlassBackdropException` (subclass of `IllegalStateException`).
5. Putting `Modifier.liquidGlass` **inside** the `backdrop` slot throws `IllegalStateException` whose message mentions `backdrop slot` (non-recursion guard).

`GlassBackdropState` (created via `rememberGlassBackdropState()` or passed in):

- `lastBackdropRecordNanos: Long` (`@Volatile`, latest CPU nanoseconds spent recording backdrop display list into the shared layer)
- `backdropWidthPx: Int`, `backdropHeightPx: Int` (`@Volatile`)
- `activeGlassSurfaceCount: Int` (mounted `liquidGlass` surfaces sharing this backdrop)
- `shaderError: String?` (non-null if AGSL compile/runtime preflight failed; never silently labeled Liquid Glass)
- `windowToBackdrop(windowOffset: Offset): Offset`

### 1.3 `Modifier.liquidGlass(...)`

```kotlin
@Composable
fun Modifier.liquidGlass(
    material: GlassMaterialSpec? = null,           // null -> theme.material
    shape: Shape = CircleShape,
    renderMode: GlassRenderMode? = null,           // null -> theme.renderMode
    cornerRadius: Dp? = null,                      // overrides shape corner radius in shader SDF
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

- `lensProvider` and `pressProvider` run **in draw phase only**. Reading `Animatable.value` or gesture state inside them redraws glass without recomposition.
- Offscreen work is confined to a per-surface `GraphicsLayer` of `bounds + 2 * GlassRenderPadding.paddingPx(...)` (no full-screen offscreen layer per component, no GPU->CPU readbacks). `RuntimeShader` and the `RenderEffect` chain are cached per surface and updated via in-place uniforms.
- If AGSL compilation fails: renders unblurred passthrough backdrop (`renderEffect = null`), reports `onShaderError` / `GlassBackdropState.shaderError`, logs to Logcat (`GlassSurfaceRenderer`), and **never** claims to be Liquid Glass.

`GlassLensParams` and `GlassPressParams` (`io.github.androidliquidglass.core`):

```kotlin
data class GlassLensParams(
    val enabled: Boolean = false,
    val centerX: Float = 0f,       // unpadded body-local px
    val centerY: Float = 0f,
    val halfWidth: Float = 0f,
    val halfHeight: Float = 0f,
    val radius: Float = 0f,
    val boost: Float = 1f,
)

data class GlassPressParams(
    val x: Float = 0f,             // unpadded body-local px
    val y: Float = 0f,
    val radiusPx: Float = 80f,
    val amount: Float = 0f,        // 0..1
)
```

Built-in press tracking helpers (`io.github.androidliquidglass.compose.modifier`):

- `rememberGlassPressState(): GlassPressState`
- `Modifier.trackGlassPress(state: GlassPressState, enabled: Boolean = true, motion: LiquidGlassMotionSpec = LiquidGlassMotionSpec()): Modifier` — non-consuming initial-pass pointer tracking; draws press bulge and droplet squash without stealing clicks from `clickable` or scrollable parents.
- `GlassPressState.params(ctx, radiusMultiplier = 0.85f): GlassPressParams`, `GlassPressState.scale(): Float`.

Example — custom glass pill with press bulge and manual refraction override:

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

### 1.4 `GlassFloatingTabBar` (highest-priority independent floating capsule)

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

Model and state types:

```kotlin
@Stable
data class GlassTabItem(
    val key: String,
    val label: String,
    val icon: GlassTabIconPair,             // original outlined + filled vectors
    val contentDescription: String = label,
)

data class GlassTabIconPair(
    val outlined: ImageVector,
    val filled: ImageVector,
)
```

Built-in original vector pairs in `GlassTabIcons` (`io.github.androidliquidglass.compose.icons`):
`Home`, `Explore`, `Layers`, `Search`, `Profile`, `Heart` (each has hand-authored `outlined` and `filled` `ImageVector` paths; no Apple assets, no Material bottom-nav container).

Behavior:

- **Never** uses Material `NavigationBar`/`BottomNavigationView`. It is an independent floating glass capsule with visible left/right (`horizontalMargin`) and bottom (`bottomMargin` + `WindowInsets.navigationBars` when `applyNavigationBarInset = true`) gaps, capped by `maxWidth`. No full-width plate, scrim, or gradient band is drawn behind it in any mode (including `LowPowerBlur`).
- Optical selection lens slides continuously in slot units with a spring (`indicatorPosition` `Animatable`), deforms by velocity (area-preserving droplet stretch via `GlassLensGeometry.dropletScale`) and press amount (`GlassTabIndicatorMath.selectionLens` clamps lens inside capsule body). Horizontal drag scrubs the droplet continuously with haptic ticks and updates selection.
- Original icons crossfade between `outlined` and `filled` continuously with lens proximity.
- Default `selectedContentColor` (when `null`): `primaryContent` (high legibility over refracted glass; `0xFF8CC8FF` / `0xFF0040C8` when `highContrast = true`). Pass `selectedContentColor = theme.colors.selectedAccent` explicitly if you want accent-tinted selected icon/label.
- Height adapts to font scale (`Height = 64.dp` base when `showLabels = true`, `56.dp` when labels hidden, plus font-scale allowance).
- Semantics: each tab has `Role.Tab`, `selected` state, click + tab semantics, `contentDescription`, and test tags `GlassFloatingTabBarDefaults.CapsuleTestTag` (`"glass_floating_tab_bar"`) and `GlassFloatingTabBarDefaults.tabTestTag(index)` (`"glass_tab_$index"`).

`GlassFloatingTabBarState` (`rememberGlassFloatingTabBarState(initialIndex = 0)`):
- `indicatorPositionInSlots: Float` (continuous fractional slot position)
- `isDraggingLens: Boolean`
- `effectivePositionInSlots: Float` (during drag or animation)
- `lastDrawnLensCenterXPx: Float` (diagnostic: last drawn lens center in body-local px)

`GlassFloatingTabBarDefaults`:
- `Height = 64.dp`, `HorizontalMargin = 20.dp`, `BottomMargin = 14.dp`, `MaxWidth = 430.dp`, `InnerPadding = 5.dp`
- `listBottomPadding(bottomInset: Dp, bottomMargin: Dp = BottomMargin, barHeight: Dp = Height, extraSpacing: Dp = 16.dp): Dp`
- `rememberListContentPadding(extraSpacing: Dp = 16.dp, barHeight: Dp = Height): PaddingValues` — includes navigation-bar inset so scrolling content passes **behind** the capsule visually yet the last item can scroll completely above it (no scrim/plate needed).

`GlassTabIndicatorMath` (`io.github.androidliquidglass.core`) exposes pure math helpers: `slotWidthPx`, `centerXForSlot`, `continuousSlotPosition`, `nearestIndex`, `selectionLens`. `GlassLensGeometry` exposes `roundedRectSdf`, `velocityStretch`, `dropletScale`, `pressSquash`, `relativeLuminance`, `clampCornerRadius`.

---

## 2. Component APIs and per-component overrides

Every component below accepts `material: GlassMaterialSpec? = null` and `renderMode: GlassRenderMode? = null` (plus `shape` and colors/padding). Passing `null` inherits from `LiquidGlassTheme`; passing a value overrides **only that component**.

| Component | Signature summary & defaults | Example |
| --- | --- | --- |
| `GlassSurface` | `(modifier = Modifier, shape = RoundedCornerShape(24.dp), material = null, renderMode = null, contentPadding: Dp = 16.dp, contentAlignment = Alignment.TopStart, pressProvider: ((GlassDrawContext) -> GlassPressParams)? = null, lensProvider: ((GlassDrawContext) -> GlassLensParams)? = null, content: @Composable BoxScope.() -> Unit)` | See below |
| `GlassButton` | RowScope overload: `(onClick, modifier = Modifier, enabled = true, shape = CircleShape, material = null, renderMode = null, contentColor = theme.colors.primaryContent, contentPadding = PaddingValues(horizontal = 22.dp, vertical = 13.dp), contentArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), interactionSource = remember { MutableInteractionSource() }, content: @Composable RowScope.() -> Unit)`. Text overload: `(text: String, onClick, modifier = Modifier, enabled = true, shape = CircleShape, material = null, renderMode = null, contentColor = theme.colors.primaryContent, fontSize: TextUnit = 16.sp, testTag: String? = null, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 11.dp))` | `GlassButton(text = "Apply", onClick = { ... })` or `GlassButton(onClick = { ... }) { Icon(...); Text("Share") }` |
| `GlassCard` | `(modifier = Modifier, onClick: (() -> Unit)? = null, enabled = true, shape = RoundedCornerShape(28.dp), material = null, renderMode = null, contentPadding = PaddingValues(20.dp), interactionSource = remember { MutableInteractionSource() }, content: @Composable ColumnScope.() -> Unit)` | `GlassCard(onClick = { ... }) { Text("Title") }` |
| `GlassTopBar` | `(title: @Composable () -> Unit, modifier = Modifier, navigationIcon: (@Composable () -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, material = null, renderMode = null, shape = CircleShape, horizontalMargin = 16.dp, topMargin = 10.dp, applyStatusBarInset = true, testTag = "glass_top_bar")` | Floating capsule top bar with margins and status-bar inset |
| `GlassFloatingToolbar` | `(modifier = Modifier, material = null, renderMode = null, shape = CircleShape, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), content: @Composable RowScope.() -> Unit)` | Toolbar capsule holding `GlassButton`s |
| `GlassDialog` | `(visible: Boolean, onDismissRequest: () -> Unit, modifier = Modifier, title: String? = null, text: String? = null, confirmText: String? = null, onConfirm: (() -> Unit)? = null, dismissText: String? = null, confirmButton: (@Composable () -> Unit)? = null, dismissButton: (@Composable () -> Unit)? = null, material = null, renderMode = null, shape = RoundedCornerShape(32.dp), maxWidth = 360.dp, dismissOnScrimClick = true, scrimColor = Color.Black.copy(alpha = 0.34f), content: @Composable ColumnScope.() -> Unit = {})` | In-window modal (no `android.app.Dialog`), `BackHandler`, scrim click, `PaneTitle`/`dialog()` semantics. Tags: `glass_dialog`, `glass_dialog_confirm`, `glass_dialog_scrim` |
| `GlassSheet` | `(visible: Boolean, onDismissRequest: () -> Unit, modifier = Modifier, title: String? = null, material = null, renderMode = null, shape = RoundedCornerShape(32.dp), dismissOnScrimClick = true, scrimColor = Color.Black.copy(alpha = 0.28f), dismissThreshold = 110.dp, dismissAccessibilityLabel = "Dismiss sheet", content: @Composable ColumnScope.() -> Unit)` | Bottom sheet in same window, drag-to-dismiss (`dismissThreshold`), `BackHandler`, a11y dismiss action. Tags: `glass_sheet`, `glass_sheet_handle`, `glass_sheet_scrim` |
| `GlassMenu` | `(expanded: Boolean, onDismissRequest: () -> Unit, items: List<GlassMenuItem>, modifier = Modifier, anchorInWindow: Offset? = null, alignment = Alignment.TopStart, offset = DpOffset(0.dp, 8.dp), width = 236.dp, material = null, renderMode = null, shape = RoundedCornerShape(26.dp), dismissOnOutsideClick = true, scrimColor = Color.Transparent, dismissOnItemClick = true)` | Same-window menu, no `Popup` window. Tags: `glass_menu`, `glass_menu_outside`, `paneTitle = "GlassMenu"` |
| `GlassTextField` | `(value: String, onValueChange: (String) -> Unit, modifier = Modifier, placeholder = "", accessibilityLabel: String? = null, enabled = true, readOnly = false, singleLine = true, isError = false, shape = RoundedCornerShape(20.dp), material = null, renderMode = null, leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null, keyboardOptions = KeyboardOptions.Default, keyboardActions = KeyboardActions.Default, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp), textStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal), interactionSource = remember { MutableInteractionSource() })` | Glass container around Compose `BasicTextField` with real `EditableText` semantics |
| `GlassSwitch` | `(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier = Modifier, enabled = true, material = null, renderMode = null, checkedTrackColor = theme.colors.selectedAccent, thumbMaterial: GlassMaterialSpec? = null, interactionSource = remember { MutableInteractionSource() })` | `ToggleableState` switch semantics; separate glass track and glass thumb (`thumbMaterial` override) |
| `GlassSlider` | `(value: Float, onValueChange: (Float) -> Unit, modifier = Modifier, valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0, enabled = true, onValueChangeFinished: (() -> Unit)? = null, material = null, renderMode = null, activeTrackColor = theme.colors.selectedAccent)` | Glass thumb + active track, drag/tap/`SetProgress` semantics |

`GlassMenuItem`:

```kotlin
data class GlassMenuItem(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,    // disabled rows ignore touch and expose disabled semantics
    val icon: ImageVector? = null,
    val testTag: String? = null,
)
```

Important overlay rules for `GlassDialog`, `GlassSheet`, `GlassMenu`:

- All three call `GlassOverlayScaffold`, which calls `requireGlassBackdropState(...)` — **they must be composed inside a `GlassBackdrop` tree** (e.g., in its `content` slot) or they throw `MissingGlassBackdropException`.
- They render inside `GlassBackdrop`'s topmost `GlassOverlayHost` layer — **above all of `content`** (including `GlassFloatingTabBar` and `GlassTopBar`) in the **same Android window**, so they refract `backdrop` and never cross windows.
- Their scrim is drawn only while that modal is visible; it is not a permanent bottom band.
- `GlassMenu` positions by `anchorInWindow` (window coordinates, e.g. from a button's `LayoutCoordinates.positionInWindow()` + bounds) with `alignment` choosing which menu corner meets the anchor, `offset` shifting in `Dp`, and `12.dp` screen-edge clamping. When `anchorInWindow == null`, it positions on screen by `alignment` + `offset`.

### Component examples (put inside `GlassBackdrop`'s `content` slot)

```kotlin
// 1) Surface + Card + Button with per-component material override
val strongLens = LocalLiquidGlassTheme.current.material.tuned(
    refraction = 22.dp,
    blurRadius = 10.dp,
    dispersion = 1.8.dp,
    tint = Color.White.copy(alpha = 0.22f),
)
GlassSurface(
    shape = RoundedCornerShape(28.dp),
    material = strongLens,               // override only this surface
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

// 2) Top bar + floating toolbar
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

// 3) Controls and text input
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

// 4) Dialog, Sheet, Menu (same-window overlays, inside GlassBackdrop content)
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
// Note: if confirmText is non-null, default confirm button tag is "glass_dialog_confirm";
// if you pass custom confirmButton/dismissButton composables, supply your own GlassButton inside.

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
    anchorInWindow = menuAnchor,   // Offset? in window coordinates (null -> screen alignment)
    alignment = Alignment.TopStart,
    items = listOf(
        GlassMenuItem("Alpha", onClick = { /* ... */ }, testTag = "menu_item_alpha"),
        GlassMenuItem("Disabled", onClick = { /* never called */ }, enabled = false, testTag = "menu_disabled"),
        GlassMenuItem("Delete", icon = GlassTabIcons.Heart.outlined, onClick = { /* ... */ }),
    ),
)
```

(When passing a custom `confirmButton`/`dismissButton` to `GlassDialog`, the default text-button row is replaced; pass `confirmText`/`onConfirm` for the built-in `GlassButton` tagged `glass_dialog_confirm`.)

---

## 3. Complete screen with scrolling behind floating Tab Bar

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
                // Non-glass content to sample: put scrolling lists or artwork here to sample them.
                // Do NOT place Modifier.liquidGlass inside this slot (non-recursion guard).
                Image(
                    painter = painterResource(R.drawable.backdrop_art),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                // Foreground list: NOT recorded into backdrop, draws above backdrop, behind TabBar z-order.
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

Note on sampling vs. foreground lists: items drawn in `content` draw **above** the shared backdrop, so a `liquidGlass` card samples `backdrop` (the background artwork/lists in `backdrop` slot), **not** sibling foreground `content` cards. If you want glass to refract a scrolling list, put that scrolling `LazyColumn` inside `backdrop = { ... }` (and leave `liquidGlass` components out of that slot). This is the platform RenderNode sampling boundary, documented in [Sampling & Limits](sampling-and-limits.md).

---

## 4. Navigation examples

### 4.1 State-based tab navigation (pattern used by `:demo`)

`:demo` (`LiquidGlassDemoApp`) uses `selectedTab` state with `GlassFloatingTabBar` and swaps foreground pages in `GlassBackdrop`'s `content` while `GlassBackdrop.backdrop` stays single-instance and animates continuously:

```kotlin
var selectedTab by rememberSaveable { mutableIntStateOf(0) }
val tabs = listOf(
    GlassTabItem("home", "Showcase", GlassTabIcons.Home),
    GlassTabItem("controls", "Controls", GlassTabIcons.Layers),
    GlassTabItem("lab", "Lab", GlassTabIcons.Search),
)

LiquidGlassTheme {
    GlassBackdrop(
        backdrop = { SharedAnimatedBackdrop(selectedTab = selectedTab) }, // kept alive across tab switches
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

Because `GlassDialog`/`GlassSheet`/`GlassMenu` lift themselves into `GlassBackdrop`'s `GlassOverlayHost` (via `CompositionLocal`), a dialog declared inside `ControlsPage` still renders **above** `GlassFloatingTabBar` and samples `backdrop` correctly, and system Back is handled by its internal `BackHandler`.

### 4.2 Navigation Compose `NavHost` with `GlassFloatingTabBar`

The SDK does not depend on `androidx.navigation` and never hard-codes routes. With Navigation Compose:

- Keep `NavHost` (non-glass screens, or screens containing `GlassBackdrop` per destination) inside `content`.
- If `GlassBackdrop` wraps the whole app root, keep `GlassFloatingTabBar` outside `NavHost` in `content`, sync `selectedIndex` with `NavController.currentBackStackEntryAsState()`, and navigate with `launchSingleTop = true` / `restoreState = true` / `saveState = true`.
- Never wrap `NavHost` inside `backdrop` while also putting glass destinations inside it if those destinations use `liquidGlass` — that would violate the non-recursion guard. Instead: put non-glass background media in `backdrop`, and put `NavHost` + glass screens in `content` (screens containing `GlassSurface`/`GlassCard` still sample `backdrop`). Alternatively, each destination owns its own `GlassBackdrop` and omits the global TabBar when full-screen detail is desired.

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
(`NavHost` and `rememberNavController` come from `androidx.navigation:navigation-compose`, which the consuming app adds itself.)

---

## 5. Accessibility, reduce motion, font scale, high contrast

- `rememberSystemReduceMotion(): Boolean` (`io.github.androidliquidglass.compose.a11y`): live composable check of system animator duration scale (`ValueAnimator.getDurationScale() == 0f`).
- `isGlassReduceMotionEnabled(): Boolean`: `LocalLiquidGlassTheme.current.motion.reduceMotion || rememberSystemReduceMotion()`.
- When reduce motion is active: TabBar lens spring overshoot is disabled (snappy non-bouncy settle), `GlassDialog`/`GlassSheet`/`GlassMenu` fade durations become `0ms`, press squash and optical bulge animations are suppressed, and Demo backdrop continuous motion slows/stops according to the same flag.
- Font scaling: `GlassFloatingTabBar` adds height allowance from `LocalDensity.current.fontScale`; labels wrap/ellipsize via Compose `Text`. Tested with font scale `1.6` in `GlassFloatingTabBarInstrumentedTest`.
- `highContrast = true` in `LiquidGlassTheme`: strengthens material contrast (higher refraction/inner shadow/tint contrast adjustments in theme) and uses darker/brighter selected ink (`0xFF0040C8` light / `0xFF8CC8FF` dark). Check `LocalLiquidGlassTheme.current.highContrast` in custom content.
- Semantics built into components: `Role.Tab` + `selected` + `contentDescription` on tabs, `ToggleableState` on `GlassSwitch`, `SetProgress` on `GlassSlider`, `EditableText`/`SetText` on `GlassTextField` (via underlying Compose text field), `dialog()` + `paneTitle` on `GlassDialog`/`GlassSheet`, `paneTitle` on `GlassMenu`, a11y `onClick` dismiss action on sheet handle.
