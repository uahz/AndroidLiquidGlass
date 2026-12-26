package io.github.androidliquidglass.compose

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.androidliquidglass.compose.a11y.isGlassReduceMotionEnabled
import io.github.androidliquidglass.compose.backdrop.GlassBackdrop
import io.github.androidliquidglass.compose.components.tabbar.GlassFloatingTabBar
import io.github.androidliquidglass.compose.components.tabbar.GlassFloatingTabBarDefaults
import io.github.androidliquidglass.compose.components.tabbar.GlassFloatingTabBarState
import io.github.androidliquidglass.compose.components.tabbar.GlassTabItem
import io.github.androidliquidglass.compose.components.tabbar.rememberGlassFloatingTabBarState
import io.github.androidliquidglass.compose.icons.GlassTabIcons
import io.github.androidliquidglass.compose.theme.LiquidGlassMotionSpec
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.compose.theme.LiquidGlassTheme
import io.github.androidliquidglass.core.GlassRenderMode
import io.github.androidliquidglass.core.GlassTabIndicatorMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class GlassFloatingTabBarInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val items = listOf(
        GlassTabItem("a", "Alpha", GlassTabIcons.Home),
        GlassTabItem("b", "Beta", GlassTabIcons.Layers),
        GlassTabItem("c", "Gamma", GlassTabIcons.Explore),
    )

    @Test
    fun independentCapsule_hasMargins_noPlateOrScrimOrBand_inFullAndLowPowerModes() {
        val blue = Color(0xFF2B5CFF)
        val expectedR = 0x2B
        val expectedG = 0x5C
        val expectedB = 0xFF

        var currentMode by mutableStateOf(GlassRenderMode.Full)
        composeRule.setContent {
            LiquidGlassTheme(renderMode = currentMode) {
                TabBarScene(blue = blue, mode = currentMode, disableOuterShadow = true)
            }
        }
        for (mode in listOf(GlassRenderMode.Full, GlassRenderMode.LowPowerBlur)) {
            currentMode = mode
            composeRule.waitForIdle()

            val density = composeRule.activity.resources.displayMetrics.density
            val capsuleNode = composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.CapsuleTestTag)
            capsuleNode.assertExists()
            val rect = capsuleNode.fetchSemanticsNode().boundsInWindow
            val bitmap = TestPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 4, timeoutMs = 30_000)
            TestPixelCapture.savePng(bitmap, "tabbar_no_plate_${mode.name}")
            val decorW = bitmap.width
            val decorH = bitmap.height
            val blueRect = composeRule.onNodeWithTag("backdrop_blue").fetchSemanticsNode().boundsInWindow
            val blueLeftPx = blueRect.left.toInt().coerceIn(0, decorW - 2)
            val blueRightPx = blueRect.right.toInt().coerceIn(blueLeftPx + 1, decorW)

            // Strictly narrower than backdrop with visible left/right/bottom margins on backdrop blue.
            val minMarginPx = 16f * density
            assertTrue("[$mode] Capsule must not be full width: ${rect.width} vs ${blueRect.width}", rect.width < blueRect.width - 2 * minMarginPx)
            assertTrue("[$mode] Left margin too small: ${rect.left - blueRect.left}", rect.left - blueRect.left >= minMarginPx)
            assertTrue("[$mode] Right margin too small: ${blueRect.right - rect.right}", blueRect.right - rect.right >= minMarginPx)
            assertTrue("[$mode] Bottom margin missing on backdrop: bottomGap=${blueRect.bottom - rect.bottom}", blueRect.bottom - rect.bottom >= 10f * density)

            val cxLeftMargin = ((blueRect.left + rect.left) * 0.5f).toInt().coerceIn(blueLeftPx, blueRightPx - 1)
            val cxRightMargin = ((rect.right + blueRect.right) * 0.5f).toInt().coerceIn(blueLeftPx, blueRightPx - 1)
            val yMid = (rect.top + rect.height * 0.5f).toInt().coerceIn(0, decorH - 1)
            // Sample inside the blue backdrop below the capsule (never in system nav-bar decor below blueRect.bottom).
            val belowY = ((rect.bottom + blueRect.bottom) * 0.5f).toInt().coerceIn(0, decorH - 1)

            for ((label, x, y) in listOf(
                Triple("left margin", cxLeftMargin, yMid),
                Triple("right margin", cxRightMargin, yMid),
                Triple("below capsule", decorW / 2, belowY),
            )) {
                val px = bitmap.getPixel(x, y)
                val r = android.graphics.Color.red(px)
                val g = android.graphics.Color.green(px)
                val b = android.graphics.Color.blue(px)
                assertTrue(
                    "[$mode] $label at ($x,$y) must be untouched backdrop blue (no plate/scrim/gradient), got ($r,$g,$b)",
                    abs(r - expectedR) <= 4 && abs(g - expectedG) <= 4 && abs(b - expectedB) <= 4,
                )
            }

            // Capsule body itself must render real glass/blur pixels (never silently drop or passthrough).
            val bodySampleX = (rect.left + rect.width * 0.12f).toInt()
            val bodySampleY = (rect.top + 12f * density).toInt()
            val bodyPx = bitmap.getPixel(bodySampleX, bodySampleY)
            val bodyDiff = abs(android.graphics.Color.red(bodyPx) - expectedR) +
                abs(android.graphics.Color.green(bodyPx) - expectedG) +
                abs(android.graphics.Color.blue(bodyPx) - expectedB)
            assertTrue("[$mode] Glass capsule body must render over backdrop (diff=$bodyDiff)", bodyDiff > 12)

            // Full backdrop-width rows above and below the capsule must have zero full-width scrim/band.
            val aboveY = (rect.top - 12f).coerceAtLeast(blueRect.top + 4f).toInt().coerceIn(0, decorH - 1)
            val belowBandY = belowY
            for (y in intArrayOf(aboveY, belowBandY)) {
                for (x in blueLeftPx until blueRightPx step 13) {
                    val px = bitmap.getPixel(x, y)
                    val r = android.graphics.Color.red(px)
                    val g = android.graphics.Color.green(px)
                    val b = android.graphics.Color.blue(px)
                    assertTrue(
                        "[$mode] Full-width band detected on row $y at x=$x: ($r,$g,$b)",
                        abs(r - expectedR) <= 4 && abs(g - expectedG) <= 4 && abs(b - expectedB) <= 4,
                    )
                }
            }
        }
    }

    @Test
    fun touchesOutsideCapsule_passThroughWhileCapsuleClicksWork() {
        var outsideTaps = 0
        var selectedIndex = 0

        composeRule.setContent {
            var sel by remember { mutableIntStateOf(0) }
            LiquidGlassTheme {
                TabBarScene(
                    blue = Color(0xFF2B5CFF),
                    mode = GlassRenderMode.Full,
                    selectedIndex = sel,
                    onSelected = {
                        sel = it
                        selectedIndex = it
                    },
                    onOutsideTap = { outsideTaps++ },
                )
            }
        }
        composeRule.waitForIdle()

        val capsuleBounds = composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.CapsuleTestTag).fetchSemanticsNode().boundsInWindow
        val decorH = composeRule.activity.window.decorView.height.toFloat()
        val decorW = composeRule.activity.window.decorView.width.toFloat()

        val under = composeRule.onNodeWithTag("outside_touch_target")
        val underBounds = under.fetchSemanticsNode().boundsInWindow

        val leftMarginX = ((underBounds.left + capsuleBounds.left) * 0.5f).coerceAtLeast(underBounds.left + 4f)
        var expectedOutside = 0
        if (leftMarginX < capsuleBounds.left - 2f) {
            val localX = leftMarginX - underBounds.left
            val localY = (capsuleBounds.top + capsuleBounds.height * 0.5f) - underBounds.top
            under.performTouchInput { click(Offset(localX, localY)) }
            composeRule.waitForIdle()
            expectedOutside++
            assertEquals("Tap in left margin must pass through to content below capsule", expectedOutside, outsideTaps)
            assertEquals(0, selectedIndex)
        }

        val bottomGapPx = underBounds.bottom - capsuleBounds.bottom
        val topGapPx = capsuleBounds.top - underBounds.top
        val targetY = when {
            bottomGapPx >= 20f -> capsuleBounds.bottom + bottomGapPx * 0.5f
            else -> capsuleBounds.top - (topGapPx * 0.25f).coerceAtLeast(8f)
        }.coerceIn(underBounds.top + 4f, underBounds.bottom - 4f)
        val targetX = ((capsuleBounds.left + capsuleBounds.right) * 0.5f).coerceIn(underBounds.left + 4f, underBounds.right - 4f)
        under.performTouchInput { click(Offset(targetX - underBounds.left, targetY - underBounds.top)) }
        composeRule.waitForIdle()
        expectedOutside++
        assertEquals("Tap outside capsule vertically must pass through", expectedOutside, outsideTaps)

        composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.tabTestTag(2)).performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(15_000L) { selectedIndex == 2 }
        assertEquals(expectedOutside, outsideTaps)
    }

    @Test
    fun tapAndHorizontalDrag_moveLensContinuously_andUpdateSelectionAndSemantics() {
        var selectedIndex = 0
        lateinit var tabState: GlassFloatingTabBarState

        composeRule.setContent {
            var sel by remember { mutableIntStateOf(0) }
            LiquidGlassTheme {
                GlassBackdrop(
                    backdrop = { Box(Modifier.fillMaxSize().background(Color(0xFF3A6CE0))) },
                ) {
                    Box(Modifier.fillMaxSize()) {
                        GlassFloatingTabBar(
                            items = items,
                            selectedIndex = sel,
                            onSelectedIndexChange = {
                                sel = it
                                selectedIndex = it
                            },
                            state = rememberGlassFloatingTabBarState(0).also { tabState = it },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.tabTestTag(0))
            .assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.tabTestTag(1)).assertIsNotSelected()

        composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.tabTestTag(2)).performClick()
        composeRule.waitForIdle()
        assertEquals(2, selectedIndex)
        composeRule.waitUntil(25_000L) { abs(tabState.indicatorPositionInSlots - 2f) < 0.05f }

        composeRule.waitUntil(15_000L) { composeRule.activity.hasWindowFocus() }
        composeRule.waitForIdle()
        val capBounds = composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.CapsuleTestTag).fetchSemanticsNode().boundsInWindow
        val decorLoc = IntArray(2)
        composeRule.activity.window.decorView.getLocationOnScreen(decorLoc)
        val w = capBounds.width
        val innerPx = 5f * composeRule.activity.resources.displayMetrics.density
        val startLocalX = GlassTabIndicatorMath.centerXForSlot(2f, w, 3, innerPx)
        val targetLocalX = GlassTabIndicatorMath.centerXForSlot(1.18f, w, 3, innerPx)
        val yScreen = decorLoc[1] + capBounds.top + capBounds.height / 2f
        val startXScreen = decorLoc[0] + capBounds.left + startLocalX
        val targetXScreen = decorLoc[0] + capBounds.left + targetLocalX

        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val downTime = android.os.SystemClock.uptimeMillis()
        fun sendTouch(action: Int, x: Float, eventTime: Long) {
            val ev = android.view.MotionEvent.obtain(downTime, eventTime, action, x, yScreen, 0)
            ev.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
            instrumentation.uiAutomation.injectInputEvent(ev, true)
            ev.recycle()
        }

        sendTouch(android.view.MotionEvent.ACTION_DOWN, startXScreen, downTime)
        var eventTime = downTime
        try {
            val steps = 12
            for (i in 1..steps) {
                val x = startXScreen + (targetXScreen - startXScreen) * (i.toFloat() / steps)
                eventTime += 32L
                sendTouch(android.view.MotionEvent.ACTION_MOVE, x, eventTime)
                android.os.SystemClock.sleep(32L)
            }
            // Hold finger stationary briefly so release velocity settles to ~0 for a deterministic drop slot.
            repeat(4) {
                eventTime += 32L
                sendTouch(android.view.MotionEvent.ACTION_MOVE, targetXScreen, eventTime)
                android.os.SystemClock.sleep(32L)
            }

            assertTrue("Lens must report dragging state while finger down", tabState.isDraggingLens)
            val midPos = tabState.effectivePositionInSlots
            assertTrue("Expected continuous fractional lens position near 1.18, got $midPos", midPos in 0.95f..1.5f)
            assertTrue("Lens position must be fractional (not snapped to integer) during scrub: $midPos", abs(midPos - midPos.roundToInt()) > 0.03f)
            assertTrue("Drawn lens center must be recorded", tabState.lastDrawnLensCenterXPx > 0f)
        } finally {
            eventTime += 32L
            sendTouch(android.view.MotionEvent.ACTION_UP, targetXScreen, eventTime)
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(25_000L) { selectedIndex == 1 }
        composeRule.waitUntil(25_000L) { !tabState.isDraggingLens && abs(tabState.indicatorPositionInSlots - 1f) < 0.05f }
        composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.tabTestTag(1)).assertIsSelected()
        composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.tabTestTag(2)).assertIsNotSelected()
    }

    @Test
    fun reduceMotionAndLargeFontScale_areRespected() {
        var reduceMotionReported = false
        var useLargeFont by mutableStateOf(false)

        composeRule.setContent {
            if (!useLargeFont) {
                LiquidGlassTheme(motion = LiquidGlassMotionSpec(reduceMotion = true)) {
                    reduceMotionReported = isGlassReduceMotionEnabled()
                    GlassBackdrop(
                        backdrop = { Box(Modifier.fillMaxSize().background(Color(0xFF2244AA))) },
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            GlassFloatingTabBar(
                                items = items,
                                selectedIndex = 0,
                                onSelectedIndexChange = {},
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                }
            } else {
                val baseDensity = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density = baseDensity.density, fontScale = 1.6f),
                ) {
                    LiquidGlassTheme {
                        GlassBackdrop(
                            backdrop = { Box(Modifier.fillMaxSize().background(Color(0xFF2244AA))) },
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                GlassFloatingTabBar(
                                    items = items,
                                    selectedIndex = 0,
                                    onSelectedIndexChange = {},
                                    modifier = Modifier.align(Alignment.BottomCenter),
                                )
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val normalHeightPx = composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.CapsuleTestTag).fetchSemanticsNode().boundsInRoot.height
        assertTrue("Theme reduceMotion should enable reduce motion", reduceMotionReported)
        assertTrue(normalHeightPx > 0f)

        useLargeFont = true
        composeRule.waitForIdle()
        val largeFontHeightPx = composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.CapsuleTestTag).fetchSemanticsNode().boundsInRoot.height
        assertTrue("Font scale 1.6 must expand tab bar height ($largeFontHeightPx vs $normalHeightPx)", largeFontHeightPx > normalHeightPx + 4f)
    }

    @Composable
    private fun TabBarScene(
        blue: Color,
        mode: GlassRenderMode,
        selectedIndex: Int = 0,
        onSelected: (Int) -> Unit = {},
        onOutsideTap: (() -> Unit)? = null,
        disableOuterShadow: Boolean = false,
    ) {
        var internalSel by remember { mutableIntStateOf(selectedIndex) }
        GlassBackdrop(
            backdrop = { Box(Modifier.fillMaxSize().background(blue).testTag("backdrop_blue")) },
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("outside_touch_target")
                        .then(
                            if (onOutsideTap != null) {
                                Modifier.clickable { onOutsideTap() }
                            } else {
                                Modifier
                            },
                        ),
                )
                GlassFloatingTabBar(
                    items = items,
                    selectedIndex = if (onOutsideTap != null) internalSel else selectedIndex,
                    onSelectedIndexChange = {
                        internalSel = it
                        onSelected(it)
                    },
                    renderMode = mode,
                    material = if (disableOuterShadow) {
                        LocalLiquidGlassTheme.current.material.tuned(outerShadowIntensity = 0f)
                    } else {
                        null
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}
