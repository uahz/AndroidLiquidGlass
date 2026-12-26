package io.github.androidliquidglass.demo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.state.ToggleableState
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Captures PixelCopy evidence screenshots and live JankStats/PSS/backdrop telemetry from a real
 * running Demo window. Numbers come from the executing device/emulator and must be reported with
 * their environment caveats (e.g. x86_64 TCG software rendering vs physical GPU hardware).
 */
@RunWith(AndroidJUnit4::class)
class DemoShowcaseEvidenceInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun captureShowcaseLightDarkAndDraggableCapsule() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_tab_0").assertIsDisplayed()
        composeRule.onNodeWithTag("showcase_scroll_list").assertIsDisplayed()
        composeRule.waitForIdle()

        val lightShot = DemoPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 4)
        DemoPixelCapture.savePng(lightShot, "demo_showcase_light", composeRule.activity)
        val lightLum = DemoPixelCapture.meanLuminance(lightShot)

        // Draggable capsule over the prism artwork to show live refraction at a new position.
        val capsule = composeRule.onNodeWithTag("draggable_glass_capsule")
        val beforeCap = capsule.fetchSemanticsNode().boundsInWindow
        val beforeRaw = lightShot
        val prismBounds = composeRule.onNodeWithTag("showcase_prism_image").fetchSemanticsNode().boundsInWindow
        val dx = ((prismBounds.left + prismBounds.right) * 0.5f) - ((beforeCap.left + beforeCap.right) * 0.5f)
        val dy = ((prismBounds.top + prismBounds.bottom) * 0.5f) - ((beforeCap.top + beforeCap.bottom) * 0.5f)
        capsule.performTouchInput {
            swipe(center, Offset(center.x + dx, center.y + dy), durationMillis = 850)
        }
        composeRule.waitForIdle()

        val afterCap = capsule.fetchSemanticsNode().boundsInWindow
        val beforeDist = kotlin.math.abs(((beforeCap.top + beforeCap.bottom) * 0.5f) - (prismBounds.top + prismBounds.bottom) * 0.5f)
        val afterDist = kotlin.math.abs(((afterCap.top + afterCap.bottom) * 0.5f) - (prismBounds.top + prismBounds.bottom) * 0.5f)
        assertTrue("Capsule should move closer to prism vertically ($beforeDist -> $afterDist)", afterDist < beforeDist - 20f)
        val overPrismShot = DemoPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 4)
        DemoPixelCapture.savePng(overPrismShot, "demo_draggable_over_prism", composeRule.activity)
        val mae = DemoPixelCapture.meanAbsDiff(
            overPrismShot,
            beforeRaw,
            (afterCap.left + 20).toInt(),
            (afterCap.top + 20).toInt(),
            (afterCap.right - 20).toInt(),
            (afterCap.bottom - 20).toInt(),
        )
        assertTrue("Capsule over new backdrop must refract/modify pixels (MAE=$mae)", mae > 1.0)

        // Dark theme via top-bar capsule action.
        composeRule.onNodeWithTag("theme_toggle_button").performClick()
        composeRule.waitForIdle()
        val darkShot = DemoPixelCapture.captureWindowUntil(composeRule.activity, timeoutMs = 60_000) { bmp ->
            DemoPixelCapture.meanLuminance(bmp) < lightLum - 8.0
        }
        DemoPixelCapture.savePng(darkShot, "demo_showcase_dark", composeRule.activity)
        val darkLum = DemoPixelCapture.meanLuminance(darkShot)
        assertTrue("Dark showcase must be darker than light showcase ($darkLum vs $lightLum)", darkLum < lightLum - 8.0)
    }

    @Test
    fun captureControlsOverlaysAndLabModesAndPerfTelemetry() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("controls_list").assertIsDisplayed()
        DemoPixelCapture.savePng(
            DemoPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 4),
            "demo_controls_top",
            composeRule.activity,
        )

        // Dialog.
        composeRule.onNodeWithTag("controls_list").performScrollToNode(hasTestTag("open_dialog_button"))
        composeRule.onNodeWithTag("open_dialog_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_dialog").assertIsDisplayed()
        DemoPixelCapture.savePng(
            DemoPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 4),
            "demo_glass_dialog",
            composeRule.activity,
        )
        composeRule.onNodeWithTag("glass_dialog_confirm").performClick()
        composeRule.waitUntil(20_000L) { composeRule.onAllNodesWithTag("glass_dialog").fetchSemanticsNodes().isEmpty() }

        // Sheet.
        composeRule.onNodeWithTag("controls_list").performScrollToNode(hasTestTag("open_sheet_button"))
        composeRule.onNodeWithTag("open_sheet_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_sheet").assertIsDisplayed()
        DemoPixelCapture.savePng(
            DemoPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 4),
            "demo_glass_sheet",
            composeRule.activity,
        )
        composeRule.onNodeWithTag("close_sheet_button").performClick()
        composeRule.waitUntil(20_000L) { composeRule.onAllNodesWithTag("glass_sheet").fetchSemanticsNodes().isEmpty() }

        // Menu.
        composeRule.onNodeWithTag("controls_list").performScrollToNode(hasTestTag("open_menu_button"))
        composeRule.onNodeWithTag("open_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_menu").assertIsDisplayed()
        DemoPixelCapture.savePng(
            DemoPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 4),
            "demo_glass_menu",
            composeRule.activity,
        )
        composeRule.onNodeWithTag("menu_item_alpha").performClick()
        composeRule.waitUntil(20_000L) { composeRule.onAllNodesWithTag("glass_menu").fetchSemanticsNodes().isEmpty() }

        // Lab Full mode.
        composeRule.onNodeWithTag("glass_tab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_list").assertIsDisplayed()
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("render_mode_full_badge"))
        composeRule.waitForIdle()
        DemoPixelCapture.savePng(
            DemoPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 4),
            "demo_lab_full",
            composeRule.activity,
        )

        // Explicit LowPowerBlur honesty banner.
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_low_power_switch"))
        composeRule.onNodeWithTag("lab_low_power_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_low_power_switch").assert(
            SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.ToggleableState, ToggleableState.On),
        )
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("render_mode_warning"))
        composeRule.onNodeWithTag("render_mode_warning").assertIsDisplayed()
        composeRule.waitForIdle()
        val warnBounds = composeRule.onNodeWithTag("render_mode_warning").fetchSemanticsNode().boundsInWindow
        val lowPowerShot = DemoPixelCapture.captureWindowUntil(composeRule.activity, timeoutMs = 60_000) { bmp ->
            val wRgb = DemoPixelCapture.averageRgb(
                bmp,
                (warnBounds.left + 24).toInt(),
                (warnBounds.top + 8).toInt(),
                (warnBounds.right - 24).toInt(),
                (warnBounds.top + 18).toInt(),
            )
            wRgb.first > 210 && wRgb.second > 190
        }
        DemoPixelCapture.savePng(lowPowerShot, "demo_lab_low_power_warning", composeRule.activity)

        // Restore Full and collect real telemetry while visible.
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_mode_full"))
        composeRule.onNodeWithTag("lab_mode_full").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("perf_stats_text"))
        Thread.sleep(9000)
        composeRule.waitForIdle()

        val perfNode = composeRule.onNodeWithTag("perf_stats_text").fetchSemanticsNode()
        val perfText = perfNode.config[SemanticsProperties.Text].firstOrNull()?.text.orEmpty()
        assertTrue(perfText.contains("JankStats") && perfText.contains("PSS") && perfText.contains("Active glass surfaces"))
        composeRule.onNodeWithTag("perf_stats_text").assertIsDisplayed()
        DemoPixelCapture.savePng(
            DemoPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 3),
            "demo_lab_perf_stats",
            composeRule.activity,
        )
        saveText("demo_perf_stats.txt", perfText)

        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_view_sampling_report"))
        composeRule.waitForIdle()
        val reportText = composeRule.onNodeWithTag("lab_view_sampling_report").fetchSemanticsNode()
            .config[SemanticsProperties.Text].firstOrNull()?.text.orEmpty()
        assertTrue(reportText.contains("SurfaceView="))
        saveText("demo_sampling_report.txt", reportText)
    }

    private fun saveText(name: String, content: String) {
        val dir = composeRule.activity.getExternalFilesDir("screenshots") ?: composeRule.activity.filesDir
        dir.mkdirs()
        File(dir, name).writeText(content)
        android.util.Log.i("LiquidGlassEvidence", "=== $name ===\n$content")
    }
}
