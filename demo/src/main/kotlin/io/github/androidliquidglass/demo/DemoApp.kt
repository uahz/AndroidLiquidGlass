package io.github.androidliquidglass.demo

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.androidliquidglass.compose.a11y.isGlassReduceMotionEnabled
import io.github.androidliquidglass.compose.backdrop.GlassBackdrop
import io.github.androidliquidglass.compose.backdrop.rememberGlassBackdropState
import io.github.androidliquidglass.compose.components.GlassSurface
import io.github.androidliquidglass.compose.components.GlassTopBar
import io.github.androidliquidglass.compose.components.GlassButton
import io.github.androidliquidglass.compose.components.tabbar.GlassFloatingTabBar
import io.github.androidliquidglass.compose.components.tabbar.GlassTabItem
import io.github.androidliquidglass.compose.components.tabbar.rememberGlassFloatingTabBarState
import io.github.androidliquidglass.compose.icons.GlassTabIcons
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LiquidGlassMotionSpec
import io.github.androidliquidglass.compose.theme.LiquidGlassTheme
import io.github.androidliquidglass.compose.theme.LiquidGlassThemeDefaults
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.core.GlassRenderMode
import io.github.androidliquidglass.demo.backdrop.DemoBackdropScene
import io.github.androidliquidglass.demo.pages.ControlsPage
import io.github.androidliquidglass.demo.pages.LabPage

/**
 * AndroidLiquidGlass Demo root.
 *
 * Architecture contract:
 * - `GlassBackdrop.backdrop` holds non-glass background content (scrolling text/images, Canvas
 *   animations, light/dark stripes) that is recorded once per frame into a shared GraphicsLayer.
 * - `GlassBackdrop.content` holds `GlassTopBar`, `DraggableGlassCapsule`, `GlassSurface` and
 *   `GlassFloatingTabBar` — all sampling that shared layer at their real window coordinates.
 */
@Composable
fun LiquidGlassDemoApp() {
    var selectedTab by remember { mutableIntStateOf(0) }
    var darkTheme by remember { mutableStateOf(false) }
    var material by remember { mutableStateOf<GlassMaterialSpec>(LiquidGlassThemeDefaults.material(darkTheme)) }
    var renderMode by remember { mutableStateOf(GlassRenderMode.Full) }
    var reduceMotion by remember { mutableStateOf(false) }
    var highContrast by remember { mutableStateOf(false) }

    fun changeDarkTheme(enabled: Boolean) {
        darkTheme = enabled
        material = LiquidGlassThemeDefaults.material(enabled)
    }

    LiquidGlassTheme(
        darkTheme = darkTheme,
        material = material,
        renderMode = renderMode,
        motion = LiquidGlassMotionSpec(reduceMotion = reduceMotion),
        highContrast = highContrast,
    ) {
        val backdropState = rememberGlassBackdropState()
        val tabBarState = rememberGlassFloatingTabBarState(initialIndex = 0)
        val effectiveReduceMotion = reduceMotion || isGlassReduceMotionEnabled()

        GlassBackdrop(
            state = backdropState,
            backdrop = {
                DemoBackdropScene(
                    selectedTab = selectedTab,
                    darkTheme = darkTheme,
                    reduceMotion = effectiveReduceMotion,
                )
            },
        ) {
            var rootSize by remember { mutableStateOf(IntSize.Zero) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { rootSize = it },
            ) {
                // Per-tab foreground content (glass surfaces sample `backdrop` live).
                when (selectedTab) {
                    0 -> ShowcaseOverlay(rootSize = rootSize)
                    1 -> ControlsPage(material = material)
                    2 -> LabPage(
                        material = material,
                        onMaterialChange = { material = it },
                        darkTheme = darkTheme,
                        onDarkThemeChange = ::changeDarkTheme,
                        renderMode = renderMode,
                        onRenderModeChange = { renderMode = it },
                        reduceMotion = reduceMotion,
                        onReduceMotionChange = { reduceMotion = it },
                        highContrast = highContrast,
                        onHighContrastChange = { highContrast = it },
                        backdropState = backdropState,
                    )
                }

                // Independent floating top bar capsule.
                GlassTopBar(
                    title = {
                        Text(
                            text = when (selectedTab) {
                                0 -> "AndroidLiquidGlass"
                                1 -> "Components"
                                else -> "Material Lab"
                            },
                            color = LocalLiquidGlassTheme.current.colors.primaryContent,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    actions = {
                        GlassButton(
                            text = if (darkTheme) "Light" else "Dark",
                            onClick = { changeDarkTheme(!darkTheme) },
                            testTag = "theme_toggle_button",
                            fontSize = 13.sp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        )
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                // Highest-priority floating capsule Tab Bar. Sits at bottom-center with visible
                // left/right/bottom margins + gesture inset; no full-width plate behind it.
                GlassFloatingTabBar(
                    items = tabItems,
                    selectedIndex = selectedTab,
                    onSelectedIndexChange = { selectedTab = it },
                    state = tabBarState,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun ShowcaseOverlay(rootSize: IntSize) {
    val theme = LocalLiquidGlassTheme.current
    GlassSurface(
        modifier = Modifier
            .offset(x = 20.dp, y = 122.dp)
            .testTag("showcase_glass_surface"),
        contentPadding = 10.dp,
    ) {
        Text(
            text = "GlassSurface 实时折射 · ${theme.material.refraction.value.toInt()}dp",
            color = theme.colors.primaryContent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
    DraggableGlassCapsule(parentSizeProvider = { rootSize })
}

private val tabItems = listOf(
    GlassTabItem(
        key = "showcase",
        label = "Showcase",
        icon = GlassTabIcons.Home,
        contentDescription = "Showcase tab",
    ),
    GlassTabItem(
        key = "controls",
        label = "Controls",
        icon = GlassTabIcons.Layers,
        contentDescription = "Controls tab",
    ),
    GlassTabItem(
        key = "lab",
        label = "Lab",
        icon = GlassTabIcons.Explore,
        contentDescription = "Lab tab",
    ),
)
