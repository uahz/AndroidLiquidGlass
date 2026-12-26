package io.github.androidliquidglass.demo

import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.androidliquidglass.core.GlassRenderMode
import java.io.File
import java.util.Locale
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Records clean, post-reset 10-second JankStats/PSS telemetry windows on Lab for Full,
 * RefractionOnly, and LowPowerBlur using Compose test tags (no coordinate guessing).
 *
 * All numbers are real device/emulator measurements and must be reported together with
 * the runtime environment (e.g. x86_64 TCG + SwiftShader software GPU != hardware GPU).
 */
@RunWith(AndroidJUnit4::class)
class PerfWindowsInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun captureCleanResetCounterWindowsAcrossRenderModes() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_tab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_list").assertExists()

        // 1. Full mode (default, the only isFullLiquidGlass = true mode).
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_mode_full"))
        composeRule.onNodeWithTag("lab_mode_full").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("render_mode_full_badge").assertExists()
        assertTrue(GlassRenderMode.Full.isFullLiquidGlass)
        val fullWindow = runResetWindow("Full")

        // 2. RefractionOnly mode (real refraction, no blur pass; NOT full liquid glass).
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_mode_refraction"))
        composeRule.onNodeWithTag("lab_mode_refraction").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("render_mode_warning").assertExists()
        assertFalse(GlassRenderMode.RefractionOnly.isFullLiquidGlass)
        val refractionWindow = runResetWindow("RefractionOnly")

        // 3. LowPowerBlur mode (explicit low-power opt-in; NOT liquid glass, honest warning).
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_mode_lowpower"))
        composeRule.onNodeWithTag("lab_mode_lowpower").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("render_mode_warning").assertExists()
        composeRule.onNodeWithText("NOT FULL LIQUID GLASS", substring = true).assertExists()
        assertFalse(GlassRenderMode.LowPowerBlur.isFullLiquidGlass)
        val lowPowerWindow = runResetWindow("LowPowerBlur")

        // Restore Full mode so subsequent manual runs see default liquid glass.
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("lab_mode_full"))
        composeRule.onNodeWithTag("lab_mode_full").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("render_mode_full_badge").assertExists()

        val content = buildString {
            append("Environment note: real measurements on current Android runtime; report with TCG/SwiftShader caveats.\n\n")
            append(fullWindow.first).append('\n').append(fullWindow.second).append("\n\n")
            append(refractionWindow.first).append('\n').append(refractionWindow.second).append("\n\n")
            append(lowPowerWindow.first).append('\n').append(lowPowerWindow.second).append('\n')
        }
        val dir = composeRule.activity.getExternalFilesDir("screenshots") ?: composeRule.activity.filesDir
        dir.mkdirs()
        File(dir, "demo_perf_clean_windows.txt").writeText(content)
        android.util.Log.i("LiquidGlassPerfWindows", "=== demo_perf_clean_windows.txt ===\n$content")
    }

    private fun runResetWindow(label: String): Pair<String, String> {
        composeRule.onNodeWithTag("lab_list").performScrollToNode(hasTestTag("perf_stats_text"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lab_reset_perf_button").performClick()
        composeRule.waitForIdle()
        val startMs = SystemClock.elapsedRealtime()
        SystemClock.sleep(10_000L)
        composeRule.onNodeWithTag("lab_refresh_perf_button").performClick()
        val endMs = SystemClock.elapsedRealtime()
        composeRule.waitForIdle()

        val textNode = composeRule.onNodeWithTag("perf_stats_text").fetchSemanticsNode()
        val perfText = textNode.config[SemanticsProperties.Text].firstOrNull()?.text.orEmpty()
        assertTrue("Expected perf telemetry text for $label, got '$perfText'", perfText.contains("JankStats") && perfText.contains("PSS"))
        val header = String.format(
            Locale.US,
            "Window = %s, wall clock reset-to-refresh = %.3f s",
            label,
            (endMs - startMs) / 1000.0,
        )
        return header to perfText
    }
}
