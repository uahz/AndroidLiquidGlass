package io.github.androidliquidglass.compose

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.center
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.androidliquidglass.compose.backdrop.GlassBackdrop
import io.github.androidliquidglass.compose.backdrop.MissingGlassBackdropException
import io.github.androidliquidglass.compose.components.GlassButton
import io.github.androidliquidglass.compose.components.GlassDialog
import io.github.androidliquidglass.compose.components.GlassMenu
import io.github.androidliquidglass.compose.components.GlassMenuItem
import io.github.androidliquidglass.compose.components.GlassSheet
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LiquidGlassTheme
import io.github.androidliquidglass.core.GlassRenderMode
import io.github.androidliquidglass.core.GlassSamplingScenario
import io.github.androidliquidglass.core.GlassShaderContract
import io.github.androidliquidglass.core.SamplingSupportLevel
import io.github.androidliquidglass.core.ViewSamplingInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlassRefractionAndComponentsInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val pureRefractMaterial = GlassMaterialSpec(
        refraction = 26.dp,
        lensDepth = 28.dp,
        blurRadius = 0.dp,
        dispersion = 0.dp,
        highlightIntensity = 0f,
        innerShadowIntensity = 0f,
        outerShadowIntensity = 0f,
        tint = Color.White.copy(alpha = 0f),
        adaptiveContrast = 0f,
        saturation = 1f,
        brightness = 0f,
    )

    @Test
    fun bundledAgslShader_compilesCleanlyOnDevice() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val code = context.assets.open(GlassShaderContract.SHADER_ASSET_PATH)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        // Throws IllegalArgumentException with SkSL compiler diagnostics on any AGSL syntax error.
        val shader = android.graphics.RuntimeShader(code)
        assertNotNull(shader)
    }

    @Test
    fun agslRefraction_displacesEdgeSamplesAndAlignsCenter_samplingRealBackdrop() {
        val material = pureRefractMaterial

        var stage by androidx.compose.runtime.mutableIntStateOf(0)
        composeRule.setContent {
            val (mode, showGlass) = when (stage) {
                0 -> Pair(null, false)
                1 -> Pair(GlassRenderMode.RefractionOnly, true)
                else -> Pair(GlassRenderMode.LowPowerBlur, true)
            }
            LiquidGlassTheme(renderMode = mode ?: GlassRenderMode.Full) {
                    GlassBackdrop(
                        backdrop = {
                            // Crisp deterministic black/white vertical stripes (no animations).
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stripeW = 18f
                                var x = 0f
                                var index = 0
                                while (x < size.width) {
                                    drawRect(
                                        color = if (index % 2 == 0) Color.Black else Color.White,
                                        topLeft = Offset(x, 0f),
                                        size = Size(stripeW + 0.2f, size.height),
                                    )
                                    x += stripeW
                                    index++
                                }
                            }
                        },
                    ) {
                    if (showGlass && mode != null) {
                        Box(
                            modifier = Modifier
                                .offset(x = 70.dp, y = 200.dp)
                                .size(width = 260.dp, height = 160.dp)
                                .testTag("refract_box")
                                .liquidGlass(
                                    material = material,
                                    shape = RoundedCornerShape(40.dp),
                                    renderMode = mode,
                                ),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        stage = 0
        composeRule.waitForIdle()
        val baseline = TestPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 3)
        TestPixelCapture.savePng(baseline, "baseline_stripes_no_glass")

        stage = 1
        composeRule.waitForIdle()
        val boxRect = composeRule.onNodeWithTag("refract_box").fetchSemanticsNode().boundsInWindow
        val left = boxRect.left.toInt()
        val top = boxRect.top.toInt()
        val right = boxRect.right.toInt()
        val bottom = boxRect.bottom.toInt()
        val centerX = ((left + right) / 2)
        val h = bottom - top

        // Wait until a frame whose left rim actually displaces stripes has been drawn on RenderThread
        // and presented (software-rendered emulators take >600ms per shader frame).
        val refrOnly = TestPixelCapture.captureWindowUntil(composeRule.activity, timeoutMs = 60_000) { bmp ->
            TestPixelCapture.meanAbsDiff(
                bmp, baseline,
                left + 6, top + h / 4, left + 56, top + 3 * h / 4,
            ) > 30.0
        }
        TestPixelCapture.savePng(refrOnly, "glass_refraction_only_stripes")

        // 1. Center strip: offset is ~0, so sampling is spatially aligned with backdrop underneath.
        val centerMae = TestPixelCapture.meanAbsDiff(
            refrOnly, baseline,
            centerX - 16, top + h / 4, centerX + 16, top + 3 * h / 4,
        )

        // 2. Left rim band: curved SDF lens bends light strongly (geometric displacement of stripes).
        val leftRimMae = TestPixelCapture.meanAbsDiff(
            refrOnly, baseline,
            left + 6, top + h / 4, left + 56, top + 3 * h / 4,
        )
        val rightRimMae = TestPixelCapture.meanAbsDiff(
            refrOnly, baseline,
            right - 56, top + h / 4, right - 6, top + 3 * h / 4,
        )
        val rimMae = (leftRimMae + rightRimMae) / 2.0

        stage = 2
        composeRule.waitForIdle()
        // Ensure LowPowerBlur frame (not stale RefractionOnly frame) has been presented.
        val lowPower = TestPixelCapture.captureWindowUntil(composeRule.activity, timeoutMs = 60_000) { bmp ->
            val leftRimDiff = TestPixelCapture.meanAbsDiff(
                bmp, baseline,
                left + 6, top + h / 4, left + 56, top + 3 * h / 4,
            )
            leftRimDiff < leftRimMae * 0.5
        }

        // 3. LowPowerBlur with the same pure material (alpha 0, blur forced to tiny 0.5px) must NOT
        //    produce refraction displacement comparable to shader refraction.
        val lowPowerLeftMae = TestPixelCapture.meanAbsDiff(
            lowPower, baseline,
            left + 6, top + h / 4, left + 56, top + 3 * h / 4,
        )

        assertTrue("Center sampling should align with backdrop (centerMae=$centerMae, rimMae=$rimMae)", centerMae < 12.0)
        assertTrue("Rim refraction must strongly displace crisp stripes (rimMae=$rimMae)", rimMae > 30.0)
        assertTrue("Rim displacement must far exceed center residual ($rimMae vs $centerMae)", rimMae > centerMae * 4.0)
        assertTrue(
            "LowPowerBlur must NOT refract like Full/RefractionOnly shader ($lowPowerLeftMae vs $leftRimMae)",
            leftRimMae > lowPowerLeftMae * 2.5 && !GlassRenderMode.LowPowerBlur.isFullLiquidGlass,
        )
        assertTrue(GlassRenderMode.Full.isFullLiquidGlass)
        assertTrue(!GlassRenderMode.RefractionOnly.isFullLiquidGlass)
    }

    @Test
    fun glassDialog_menu_sheet_renderInSameWindow_refractBackdrop_andDismiss() {
        var confirmCount = 0
        var menuAlphaCount = 0
        var disabledCount = 0
        var sheetDismissCount = 0

        var dialogState: androidx.compose.runtime.MutableState<Boolean>? = null
        var menuState: androidx.compose.runtime.MutableState<Boolean>? = null
        var sheetState: androidx.compose.runtime.MutableState<Boolean>? = null
        composeRule.setContent {
            val d = remember { mutableStateOf(false) }.also { dialogState = it }
            val m = remember { mutableStateOf(false) }.also { menuState = it }
            val s = remember { mutableStateOf(false) }.also { sheetState = it }
            LiquidGlassTheme {
                GlassBackdrop(
                    backdrop = {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width / 2f
                            val h = size.height / 2f
                            drawRect(Color(0xFFFF3B30), Offset(0f, 0f), Size(w, h))
                            drawRect(Color(0xFF00C7FF), Offset(w, 0f), Size(w, h))
                            drawRect(Color(0xFFFFCC00), Offset(0f, h), Size(w, h))
                            drawRect(Color(0xFF34C759), Offset(w, h), Size(w, h))
                        }
                    },
                ) {
                    Box(Modifier.fillMaxSize()) {
                        GlassDialog(
                            visible = d.value,
                            onDismissRequest = { d.value = false },
                            title = "Sample Dialog",
                            text = "In-window refraction overlay body",
                            confirmText = "OK",
                            onConfirm = { confirmCount++ },
                        )
                        GlassMenu(
                            expanded = m.value,
                            onDismissRequest = { m.value = false },
                            anchorInWindow = Offset(200f, 700f),
                            items = listOf(
                                GlassMenuItem("Alpha", onClick = { menuAlphaCount++ }, testTag = "menu_alpha"),
                                GlassMenuItem("Disabled", onClick = { disabledCount++ }, enabled = false, testTag = "menu_disabled"),
                            ),
                        )
                        GlassSheet(
                            visible = s.value,
                            onDismissRequest = {
                                sheetDismissCount++
                                s.value = false
                            },
                            title = "Sample Sheet",
                        ) {
                            GlassButton(text = "Sheet close", onClick = { s.value = false }, testTag = "sheet_inner_close")
                        }
                    }
                }
            }
        }

        // 1. Dialog in same window + confirm dismiss.
        composeRule.runOnUiThread { dialogState!!.value = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_dialog").assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Sample Dialog"))

        composeRule.waitForIdle()
        val shotDialog = TestPixelCapture.captureWindowAfterFrames(composeRule.activity, minFrames = 4)
        TestPixelCapture.savePng(shotDialog, "glass_dialog_in_window")
        val dialogBounds = composeRule.onNodeWithTag("glass_dialog").fetchSemanticsNode().boundsInWindow
        // Scrim outside dialog darkens backdrop, dialog glass interior must differ from scrim-covered area.
        val scrimRgb = TestPixelCapture.averageRgb(shotDialog, 8, 8, 40, 40)
        val dialogRgb = TestPixelCapture.averageRgb(
            shotDialog,
            (dialogBounds.left + 20).toInt(),
            (dialogBounds.top + 30).toInt(),
            (dialogBounds.right - 20).toInt(),
            (dialogBounds.top + 70).toInt(),
        )
        val diff = kotlin.math.abs(scrimRgb.first - dialogRgb.first) +
            kotlin.math.abs(scrimRgb.second - dialogRgb.second) +
            kotlin.math.abs(scrimRgb.third - dialogRgb.third)
        assertTrue("Dialog glass inside PixelCopy must be rendered (same window), diff=$diff scrim=$scrimRgb dialog=$dialogRgb", diff > 30)

        composeRule.onNodeWithTag("glass_dialog_confirm").performClick()
        composeRule.waitUntil(20_000L) { composeRule.onAllNodesWithTag("glass_dialog").fetchSemanticsNodes().isEmpty() }
        assertEquals(1, confirmCount)

        // 2. Menu item click + disabled item touch ignored.
        composeRule.runOnUiThread { menuState!!.value = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_disabled").performTouchInput {
            click(center)
        }
        composeRule.waitForIdle()
        assertEquals(0, disabledCount)
        assertEquals(true, menuState!!.value)

        composeRule.onNodeWithTag("menu_alpha").performClick()
        composeRule.waitUntil(20_000L) { composeRule.onAllNodesWithTag("glass_menu").fetchSemanticsNodes().isEmpty() }
        assertEquals(1, menuAlphaCount)
        assertFalse(menuState!!.value)

        // 3. Sheet opens and dismisses via system back handler (no separate window).
        composeRule.runOnUiThread { sheetState!!.value = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("glass_sheet").assertIsDisplayed()
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitUntil(20_000L) { composeRule.onAllNodesWithTag("glass_sheet").fetchSemanticsNodes().isEmpty() }
        assertEquals(1, sheetDismissCount)
        assertFalse(sheetState!!.value)
        assertNotNull(ViewSamplingInspector.inspect(composeRule.activity.window.decorView))
        assertTrue(GlassSamplingScenario.entries.size >= 8)
    }

    @Test
    fun liquidGlassWithoutBackdrop_throwsMissingGlassBackdropException() {
        val thrown = runIsolatedComposition {
            LiquidGlassTheme {
                Box(Modifier.liquidGlass())
            }
        }
        assertNotNull("Expected MissingGlassBackdropException, but composition did not throw", thrown)
        assertTrue(
            "Expected cause chain to contain MissingGlassBackdropException, got $thrown",
            generateSequence(thrown) { it.cause }.any { it is MissingGlassBackdropException },
        )
    }

    @Test
    fun liquidGlassInsideBackdropSlot_throwsNonRecursiveGuard() {
        val thrown = runIsolatedComposition {
            LiquidGlassTheme {
                GlassBackdrop(
                    backdrop = {
                        Box(Modifier.fillMaxSize().liquidGlass())
                    },
                ) {
                    Box(Modifier.fillMaxSize())
                }
            }
        }
        assertNotNull("Expected non-recursive guard exception, but composition did not throw", thrown)
        val chain = generateSequence(thrown) { it.cause }.toList()
        assertTrue(
            "Expected IllegalStateException about recursive sampling, got $chain",
            chain.any { it is IllegalStateException && it.message.orEmpty().contains("backdrop slot") },
        )
    }

    /**
     * Runs composition synchronously on an isolated [ControlledComposition] so expected guard
     * exceptions propagate directly to this call instead of escaping onto Android's main Looper.
     */
    private fun runIsolatedComposition(content: @androidx.compose.runtime.Composable () -> Unit): Throwable? {
        // Ensure an AndroidComposeView exists so we can borrow its real platform GraphicsContext.
        composeRule.setContent { Box(Modifier.size(1.dp)) }
        composeRule.waitForIdle()
        val decor = composeRule.activity.window.decorView
        val androidComposeView = findComposeViewByClassName(decor)
            ?: error("AndroidComposeView not found under decor view")
        val getter = androidComposeView.javaClass.getMethod("getGraphicsContext")
        getter.isAccessible = true
        val graphicsContext = getter.invoke(androidComposeView) as androidx.compose.ui.graphics.GraphicsContext

        val recomposer = androidx.compose.runtime.Recomposer(kotlin.coroutines.EmptyCoroutineContext)
        return try {
            val composition = androidx.compose.runtime.ControlledComposition(DummyApplier(), recomposer)
            try {
                val activity = composeRule.activity
                val config = android.content.res.Configuration(activity.resources.configuration)
                val dm = activity.resources.displayMetrics
                composition.composeContent {
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.ui.platform.LocalGraphicsContext provides graphicsContext,
                        androidx.compose.ui.platform.LocalContext provides activity,
                        androidx.compose.ui.platform.LocalView provides androidComposeView,
                        androidx.compose.ui.platform.LocalConfiguration provides config,
                        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                            dm.density,
                            config.fontScale,
                        ),
                        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
                    ) {
                        content()
                    }
                }
                composition.applyChanges()
                null
            } finally {
                composition.dispose()
            }
        } catch (t: Throwable) {
            t
        } finally {
            recomposer.close()
        }
    }

    private fun findComposeViewByClassName(view: android.view.View): android.view.View? {
        if (view.javaClass.name == "androidx.compose.ui.platform.AndroidComposeView") return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findComposeViewByClassName(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private class DummyApplier : androidx.compose.runtime.Applier<Any> {
        private val root = Any()
        override var current: Any = root
            private set

        override fun down(node: Any) {
            current = node
        }

        override fun up() {
            current = root
        }

        override fun insertTopDown(index: Int, instance: Any) = Unit
        override fun insertBottomUp(index: Int, instance: Any) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun clear() {
            current = root
        }
    }

    @Test
    fun unsupportedSamplingScenarios_neverClaimFullSampling() {
        assertEquals(SamplingSupportLevel.NOT_SAMPLED, GlassSamplingScenario.SurfaceViewVideoOrCamera.level)
        assertEquals(SamplingSupportLevel.NOT_SAMPLED, GlassSamplingScenario.CrossWindowPopupOrSystemDialog.level)
        assertEquals(SamplingSupportLevel.NOT_SAMPLED, GlassSamplingScenario.AndroidWallpaperBehindWindow.level)
        assertEquals(SamplingSupportLevel.SAMPLED, GlassSamplingScenario.ComposeContent.level)
        assertEquals(SamplingSupportLevel.SAMPLED_WITH_LIMITS, GlassSamplingScenario.TextureViewContent.level)
        assertTrue(GlassSamplingScenario.entries.all { it.integrationNote.isNotBlank() && it.summaryZh.isNotBlank() })

        val report = ViewSamplingInspector.inspect(composeRule.activity.window.decorView)
        assertTrue(!report.hasUncapturableSurface || report.surfaceViewCount > 0)
        assertTrue(report.summaryZh.contains("SurfaceView"))
    }
}
