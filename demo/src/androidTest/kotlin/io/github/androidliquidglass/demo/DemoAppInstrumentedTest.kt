package io.github.androidliquidglass.demo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.center
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.androidliquidglass.compose.components.tabbar.GlassFloatingTabBarDefaults
import io.github.androidliquidglass.core.GlassRenderMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class DemoAppInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun threePages_switchAndScroll_andTabBarIsFloatingCapsule() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_tab_0").assertIsSelected()
        composeRule.onNodeWithTag("showcase_scroll_list").assertIsDisplayed()
        composeRule.onNodeWithTag("draggable_glass_capsule").assertExists()
        composeRule.onNodeWithTag("glass_top_bar").assertExists()

        val cap = composeRule.onNodeWithTag(GlassFloatingTabBarDefaults.CapsuleTestTag).fetchSemanticsNode().boundsInWindow
        val decorW = composeRule.activity.window.decorView.width
        val decorH = composeRule.activity.window.decorView.height
        val density = composeRule.activity.resources.displayMetrics.density
        assertTrue(cap.left >= 16f * density)
        assertTrue(decorW - cap.right >= 16f * density)
        assertTrue(decorH - cap.bottom >= 10f * density)

        // Scroll showcase list so content passes behind floating capsule.
        composeRule.onNodeWithTag("showcase_prism_image").assertIsDisplayed()
        composeRule.onNodeWithTag("showcase_scroll_list").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("showcase_prism_image").assertDoesNotExist()

        // Switch through all three pages.
        composeRule.onNodeWithTag("glass_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_tab_1").assertIsSelected()
        composeRule.onNodeWithTag("glass_tab_0").assertIsNotSelected()
        composeRule.onNodeWithTag("controls_list").assertIsDisplayed()
        composeRule.onNodeWithTag("lab_list").assertDoesNotExist()

        composeRule.onNodeWithTag("glass_tab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_tab_2").assertIsSelected()
        composeRule.onNodeWithTag("lab_list").assertIsDisplayed()
        composeRule.onNodeWithTag("controls_list").assertDoesNotExist()

        composeRule.onNodeWithTag("glass_tab_0").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("showcase_scroll_list").assertIsDisplayed()
        composeRule.onNodeWithTag("lab_list").assertDoesNotExist()
    }

    @Test
    fun draggableCapsule_dragAndA11yMove_relocatesAndRefractsNewRegion() {
        composeRule.waitForIdle()
        val capsule = composeRule.onNodeWithTag("draggable_glass_capsule")
        capsule.assertIsDisplayed()
        val beforeBounds = capsule.fetchSemanticsNode().boundsInWindow
        val beforeShot = DemoPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 3)

        // Drag far down-right so new interior does not overlap old capsule interior.
        val dx = (beforeBounds.width * 1.25f).coerceAtMost(360f)
        val dy = (beforeBounds.height * 4.2f).coerceAtMost(340f)
        capsule.performTouchInput {
            swipe(
                start = center,
                end = Offset(center.x + dx, center.y + dy),
                durationMillis = 700,
            )
        }
        composeRule.waitForIdle()

        val afterBounds = capsule.fetchSemanticsNode().boundsInWindow
        assertTrue(
            "Capsule should move with drag: before=$beforeBounds after=$afterBounds",
            afterBounds.left > beforeBounds.left + 40f && afterBounds.top > beforeBounds.top + 60f,
        )

        val x0 = (afterBounds.left + afterBounds.width * 0.15f).toInt()
        val x1 = (afterBounds.right - afterBounds.width * 0.15f).toInt()
        val y0 = (afterBounds.top + afterBounds.height * 0.2f).toInt()
        val y1 = (afterBounds.bottom - afterBounds.height * 0.2f).toInt()
        val afterShot = DemoPixelCapture.captureWindowUntil(composeRule.activity, timeoutMs = 60_000) { bmp ->
            DemoPixelCapture.meanAbsDiff(bmp, beforeShot, x0, y0, x1, y1) > 1.5
        }
        val glassVsRawMae = DemoPixelCapture.meanAbsDiff(afterShot, beforeShot, x0, y0, x1, y1)
        assertTrue("Glass at new position must modify/refract underlying backdrop (MAE=$glassVsRawMae)", glassVsRawMae > 1.5)

        // Accessibility click action moves capsule to another preset position.
        capsule.performClick()
        composeRule.waitForIdle()
        val a11yBounds = capsule.fetchSemanticsNode().boundsInWindow
        val movedByA11y = abs(a11yBounds.left - afterBounds.left) > 10f || abs(a11yBounds.top - afterBounds.top) > 10f
        assertTrue("A11y click action should relocate capsule ($a11yBounds vs $afterBounds)", movedByA11y)
    }

    @Test
    fun controlsPage_buttonsSwitchSliderTextFieldCardAndOverlays() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("controls_list").assertIsDisplayed()

        composeRule.onNodeWithTag("glass_primary_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Button click counter: 1", substring = true).assertExists()

        val switchNode = composeRule.onNodeWithTag("demo_switch")
        switchNode.assert(SemanticsMatcherToggle(ToggleableState.On))
        switchNode.performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("demo_switch").assert(SemanticsMatcherToggle(ToggleableState.Off))

        val beforeSliderText = composeRule.onNodeWithTag("slider_value_text").fetchSemanticsNode()
            .config[SemanticsProperties.Text].firstOrNull()?.text.orEmpty()
        composeRule.onNodeWithTag("demo_slider").performTouchInput {
            click(Offset(width * 0.85f, height / 2f))
        }
        composeRule.waitForIdle()
        val afterSliderText = composeRule.onNodeWithTag("slider_value_text").fetchSemanticsNode()
            .config[SemanticsProperties.Text].firstOrNull()?.text.orEmpty()
        assertNotEquals("Slider touch should change value text", beforeSliderText, afterSliderText)

        composeRule.onNodeWithTag("demo_text_field").performTextInput("GlassOK")
        composeRule.waitForIdle()
        val editable = composeRule.onNodeWithTag("demo_text_field").fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text
        assertTrue("TextField semantics must contain typed text, got '$editable'", editable.contains("GlassOK"))

        composeRule.onNodeWithTag("interactive_glass_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Expanded by tap", substring = true).assertExists()

        // Dialog
        composeRule.onNodeWithTag("controls_list").performScrollToNode(hasTestTag("open_dialog_button"))
        composeRule.onNodeWithTag("open_dialog_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("glass_dialog_confirm").performClick()
        composeRule.waitUntil(20_000L) { composeRule.onAllNodesWithTag("glass_dialog").fetchSemanticsNodes().isEmpty() }
        composeRule.onNodeWithText("DialogConfirmed", substring = true).assertExists()

        // Sheet
        composeRule.onNodeWithTag("controls_list").performScrollToNode(hasTestTag("open_sheet_button"))
        composeRule.onNodeWithTag("open_sheet_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("close_sheet_button").performClick()
        composeRule.waitUntil(20_000L) { composeRule.onAllNodesWithTag("glass_sheet").fetchSemanticsNodes().isEmpty() }

        // Menu
        composeRule.onNodeWithTag("controls_list").performScrollToNode(hasTestTag("open_menu_button"))
        composeRule.onNodeWithTag("open_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_item_alpha").performClick()
        composeRule.waitUntil(20_000L) { composeRule.onAllNodesWithTag("glass_menu").fetchSemanticsNodes().isEmpty() }
        composeRule.onNodeWithText("MenuAlpha", substring = true).assertExists()
    }

    @Test
    fun labPage_materialDebug_lowPowerHonesty_darkThemePerfAndSamplingInfo() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_tab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_list").assertIsDisplayed()
        composeRule.onNodeWithTag("render_mode_full_badge").assertExists()
        assertTrue(GlassRenderMode.Full.isFullLiquidGlass)

        // Enable explicit low-power switch -> warning banner must state NOT Liquid Glass.
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_low_power_switch"))
        composeRule.onNodeWithTag("lab_low_power_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("render_mode_warning"))
        composeRule.onNodeWithTag("render_mode_warning").assertIsDisplayed()
        composeRule.onNodeWithText("NOT FULL LIQUID GLASS", substring = true).assertExists()
        assertFalse(GlassRenderMode.LowPowerBlur.isFullLiquidGlass)

        // Restore Full via mode button.
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_mode_full"))
        composeRule.onNodeWithTag("lab_mode_full").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("render_mode_full_badge"))
        composeRule.onNodeWithTag("render_mode_full_badge").assertIsDisplayed()

        // Material refraction slider changes value; reset restores default.
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_refraction_slider"))
        val beforeRefr = composeRule.onNodeWithTag("lab_refraction_value").fetchSemanticsNode()
            .config[SemanticsProperties.Text].firstOrNull()?.text.orEmpty()
        composeRule.onNodeWithTag("lab_refraction_slider").performSemanticsAction(SemanticsActions.SetProgress) { action ->
            action.invoke(33f)
        }
        composeRule.waitForIdle()
        val afterRefr = composeRule.onNodeWithTag("lab_refraction_value").fetchSemanticsNode()
            .config[SemanticsProperties.Text].firstOrNull()?.text.orEmpty()
        assertNotEquals("Refraction slider SetProgress must update material value", beforeRefr, afterRefr)
        assertTrue(afterRefr.contains("33"))

        // Other debug sliders respond to SetProgress semantics.
        for ((tag, value) in listOf(
            "lab_blur_slider" to 12f,
            "lab_highlight_slider" to 1.4f,
            "lab_tint_slider" to 0.3f,
            "lab_dispersion_slider" to 2.5f,
            "lab_adaptive_slider" to 0.4f,
        )) {
            composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.SetProgress) { action ->
                action.invoke(value)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_reset_material"))
        composeRule.onNodeWithTag("lab_reset_material").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_refraction_value"))
        val resetRefr = composeRule.onNodeWithTag("lab_refraction_value").fetchSemanticsNode()
            .config[SemanticsProperties.Text].firstOrNull()?.text.orEmpty()
        assertEquals("14.00 dp", resetRefr)

        // Dark theme reduces overall rendered luminance measurably on window pixels.
        composeRule.waitForIdle()
        val lightShot = DemoPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 3)
        val lightLum = DemoPixelCapture.meanLuminance(lightShot)
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_dark_switch"))
        composeRule.onNodeWithTag("lab_dark_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_dark_switch").assert(SemanticsMatcherToggle(ToggleableState.On))
        val darkShot = DemoPixelCapture.captureWindowUntil(composeRule.activity, timeoutMs = 60_000) { bmp ->
            DemoPixelCapture.meanLuminance(bmp) < lightLum - 8.0
        }
        val darkLum = DemoPixelCapture.meanLuminance(darkShot)
        assertTrue("Dark theme must darken rendered pixels (light=$lightLum dark=$darkLum)", darkLum < lightLum - 8.0)

        // Reduce motion and high contrast switches toggle state.
        composeRule.onNodeWithTag("lab_reduce_motion_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_reduce_motion_switch").assert(SemanticsMatcherToggle(ToggleableState.On))
        composeRule.onNodeWithTag("lab_high_contrast_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_high_contrast_switch").assert(SemanticsMatcherToggle(ToggleableState.On))

        // Performance and sampling capability cards exist with real values.
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("perf_stats_text"))
        val perfText = composeRule.onNodeWithTag("perf_stats_text").fetchSemanticsNode()
            .config[SemanticsProperties.Text].firstOrNull()?.text.orEmpty()
        assertTrue(perfText.contains("JankStats") && perfText.contains("PSS") && perfText.contains("Active glass surfaces"))

        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_view_sampling_report"))
        val reportText = composeRule.onNodeWithTag("lab_view_sampling_report").fetchSemanticsNode()
            .config[SemanticsProperties.Text].firstOrNull()?.text.orEmpty()
        assertTrue(reportText.contains("SurfaceView="))
    }

    private fun SemanticsMatcherToggle(expected: ToggleableState) =
        androidx.compose.ui.test.SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, expected)
}
