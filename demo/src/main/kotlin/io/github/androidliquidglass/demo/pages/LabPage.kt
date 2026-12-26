package io.github.androidliquidglass.demo.pages

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.androidliquidglass.compose.backdrop.GlassBackdropState
import io.github.androidliquidglass.compose.components.GlassButton
import io.github.androidliquidglass.compose.components.GlassCard
import io.github.androidliquidglass.compose.components.GlassSlider
import io.github.androidliquidglass.compose.components.GlassSwitch
import io.github.androidliquidglass.compose.components.tabbar.GlassFloatingTabBarDefaults
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LiquidGlassThemeDefaults
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.core.GlassRenderMode
import io.github.androidliquidglass.core.GlassSamplingScenario
import io.github.androidliquidglass.core.SamplingSupportLevel
import io.github.androidliquidglass.core.ViewSamplingInspector
import io.github.androidliquidglass.demo.metrics.FrameMetricsSnapshot
import io.github.androidliquidglass.demo.metrics.rememberFrameMetricsMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun LabPage(
    material: GlassMaterialSpec,
    onMaterialChange: (GlassMaterialSpec) -> Unit,
    darkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    renderMode: GlassRenderMode,
    onRenderModeChange: (GlassRenderMode) -> Unit,
    reduceMotion: Boolean,
    onReduceMotionChange: (Boolean) -> Unit,
    highContrast: Boolean,
    onHighContrastChange: (Boolean) -> Unit,
    backdropState: GlassBackdropState,
    modifier: Modifier = Modifier,
) {
    val theme = LocalLiquidGlassTheme.current
    val context = LocalContext.current
    val localView = LocalView.current
    val bottomPad = GlassFloatingTabBarDefaults.rememberListContentPadding(extraSpacing = 28.dp)

    val monitor = rememberFrameMetricsMonitor()
    val listState = rememberLazyListState()
    val perfCardVisible by remember {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.key == "perf_card" } }
    }
    var snapshot by remember { mutableStateOf(monitor.snapshot()) }
    LaunchedEffect(monitor, perfCardVisible) {
        if (!perfCardVisible) return@LaunchedEffect
        while (isActive) {
            val next = withContext(Dispatchers.IO) { monitor.snapshot() }
            snapshot = next
            delay(1200L)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("lab_list"),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 104.dp,
            bottom = bottomPad.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Explicit non-silent mode status: non-glass banner (never a glass card that hides the warning).
        item(key = "mode_banner") {
            when {
                renderMode != GlassRenderMode.Full -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFFFF0C2), RoundedCornerShape(18.dp))
                            .testTag("render_mode_warning")
                            .padding(16.dp),
                    ) {
                        Text(
                            text = "非完整液态玻璃 · NOT FULL LIQUID GLASS",
                            color = Color(0xFF5C3B00),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                        Text(
                            text = "${renderMode.labelZh}\n${renderMode.labelEn}",
                            color = Color(0xFF4A2E00),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF123B2A), RoundedCornerShape(16.dp))
                            .testTag("render_mode_full_badge")
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = "当前模式：${GlassRenderMode.Full.labelZh} (isFullLiquidGlass = ${GlassRenderMode.Full.isFullLiquidGlass})",
                            color = Color(0xFFB9F6CA),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        val shaderError = backdropState.shaderError
        if (shaderError != null) {
            item(key = "shader_error") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFFCDD2), RoundedCornerShape(16.dp))
                        .testTag("shader_error_banner")
                        .padding(14.dp),
                ) {
                    Text("AGSL Shader 编译/运行错误（未静默降级）", color = Color(0xFF7F0000), fontWeight = FontWeight.Bold)
                    Text(shaderError, color = Color(0xFF7F0000), fontSize = 12.sp)
                }
            }
        }

        item(key = "mode_buttons") {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("渲染模式切换", color = theme.colors.primaryContent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeButton(
                        label = "完整液态",
                        selected = renderMode == GlassRenderMode.Full,
                        onClick = { onRenderModeChange(GlassRenderMode.Full) },
                        testTag = "lab_mode_full",
                    )
                    ModeButton(
                        label = "仅折射",
                        selected = renderMode == GlassRenderMode.RefractionOnly,
                        onClick = { onRenderModeChange(GlassRenderMode.RefractionOnly) },
                        testTag = "lab_mode_refraction",
                    )
                    ModeButton(
                        label = "低功耗模糊",
                        selected = renderMode == GlassRenderMode.LowPowerBlur,
                        onClick = { onRenderModeChange(GlassRenderMode.LowPowerBlur) },
                        testTag = "lab_mode_lowpower",
                    )
                }
                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "低功耗模式（显式启用）",
                    subtitle = "普通 RenderEffect 模糊 + 纯色着色，无折射，不是液态玻璃。\nLow-power blur only — NOT Liquid Glass. Tab bar still has no full-width plate.",
                    checked = renderMode == GlassRenderMode.LowPowerBlur,
                    onCheckedChange = { checked ->
                        onRenderModeChange(if (checked) GlassRenderMode.LowPowerBlur else GlassRenderMode.Full)
                    },
                    testTag = "lab_low_power_switch",
                )
            }
        }

        item(key = "theme_and_a11y") {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("外观与无障碍", color = theme.colors.primaryContent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(10.dp))
                SwitchRow(
                    title = "深色主题 Dark theme",
                    subtitle = "切换折射材质底色、内容颜色与 Material3 配色",
                    checked = darkTheme,
                    onCheckedChange = onDarkThemeChange,
                    testTag = "lab_dark_switch",
                )
                Spacer(Modifier.height(10.dp))
                SwitchRow(
                    title = "减少动态效果 Reduce motion",
                    subtitle = "关闭弹性过冲、Tab 拖动拉伸与背景连续动画（系统 animator scale=0 也会触发）",
                    checked = reduceMotion,
                    onCheckedChange = onReduceMotionChange,
                    testTag = "lab_reduce_motion_switch",
                )
                Spacer(Modifier.height(10.dp))
                SwitchRow(
                    title = "高对比度 High contrast",
                    subtitle = "增强 Tab 选中/未选中颜色对比度",
                    checked = highContrast,
                    onCheckedChange = onHighContrastChange,
                    testTag = "lab_high_contrast_switch",
                )
            }
        }

        item(key = "material_sliders") {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("材质调试面板 Material Lab", color = theme.colors.primaryContent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    GlassButton(
                        text = "Reset",
                        onClick = {
                            onMaterialChange(LiquidGlassThemeDefaults.material(darkTheme))
                            onRenderModeChange(GlassRenderMode.Full)
                        },
                        testTag = "lab_reset_material",
                        fontSize = 13.sp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))

                LabSlider(
                    label = "折射强度 Refraction",
                    value = material.refraction.value,
                    range = 0f..40f,
                    unit = "dp",
                    onChange = { onMaterialChange(material.tuned(refraction = it.dpValue())) },
                    sliderTag = "lab_refraction_slider",
                    valueTag = "lab_refraction_value",
                )
                LabSlider(
                    label = "背景模糊 Blur",
                    value = material.blurRadius.value,
                    range = 0f..24f,
                    unit = "dp",
                    onChange = { onMaterialChange(material.tuned(blurRadius = it.dpValue())) },
                    sliderTag = "lab_blur_slider",
                )
                LabSlider(
                    label = "高光强度 Highlight",
                    value = material.highlightIntensity,
                    range = 0f..2f,
                    unit = "",
                    onChange = { onMaterialChange(material.tuned(highlightIntensity = it)) },
                    sliderTag = "lab_highlight_slider",
                )
                LabSlider(
                    label = "着色不透明度 Tint alpha",
                    value = material.tint.alpha,
                    range = 0f..0.6f,
                    unit = "",
                    onChange = { onMaterialChange(material.tuned(tint = material.tint.copy(alpha = it))) },
                    sliderTag = "lab_tint_slider",
                )
                LabSlider(
                    label = "色散 Chromatic dispersion",
                    value = material.dispersion.value,
                    range = 0f..5f,
                    unit = "dp",
                    onChange = { onMaterialChange(material.tuned(dispersion = it.dpValue())) },
                    sliderTag = "lab_dispersion_slider",
                )
                LabSlider(
                    label = "自适应对比 Adaptive contrast",
                    value = material.adaptiveContrast,
                    range = 0f..1f,
                    unit = "",
                    onChange = { onMaterialChange(material.tuned(adaptiveContrast = it)) },
                    sliderTag = "lab_adaptive_slider",
                )
            }
        }

        item(key = "perf_card") {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("实时性能与帧指标（真实测量）", color = theme.colors.primaryContent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = formatPerfSnapshot(snapshot, backdropState),
                    color = theme.colors.primaryContent,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.testTag("perf_stats_text"),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "注意：JankStats 与 PSS 来自当前运行设备。在 x86_64 TCG 软件模拟器上测得的帧耗时/卡顿率仅反映模拟器软件光栅化负载，绝不代表真机 GPU 性能。真机数据需在实际 Android 14+ 硬件上另行测量。",
                    color = theme.colors.secondaryContent,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(
                        text = "Refresh",
                        onClick = { snapshot = monitor.snapshot() },
                        testTag = "lab_refresh_perf_button",
                        fontSize = 13.sp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                    )
                    GlassButton(
                        text = "Reset counters",
                        onClick = {
                            monitor.resetCounters()
                            snapshot = monitor.snapshot()
                        },
                        testTag = "lab_reset_perf_button",
                        fontSize = 13.sp,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }

        item(key = "view_sampling") {
            val report = remember(localView) {
                val root = findActivityWindowDecorView(context) ?: localView
                ViewSamplingInspector.inspect(root)
            }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("宿主 View 树采样检测", color = theme.colors.primaryContent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = report.summaryZh + "\nhasUncapturableSurface = ${report.hasUncapturableSurface}",
                    color = theme.colors.primaryContent,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.testTag("lab_view_sampling_report"),
                )
            }
        }

        items(
            count = GlassSamplingScenario.entries.size,
            key = { index -> "scenario_" + GlassSamplingScenario.entries[index].name },
        ) { index ->
            val scenario = GlassSamplingScenario.entries[index]
            val levelColor = when (scenario.level) {
                SamplingSupportLevel.SAMPLED -> Color(0xFF1B5E20)
                SamplingSupportLevel.SAMPLED_WITH_LIMITS -> Color(0xFF8D5300)
                SamplingSupportLevel.BLUR_ONLY -> Color(0xFF4E342E)
                SamplingSupportLevel.NOT_SAMPLED -> Color(0xFFB71C1C)
            }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = scenario.name,
                        color = theme.colors.primaryContent,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = scenario.level.name,
                        color = levelColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .background(levelColor.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = "${scenario.summaryZh} · ${scenario.summaryEn}",
                    color = theme.colors.primaryContent,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(
                    text = "不支持的场景绝不静默降级为假玻璃：${scenario.integrationNote}",
                    color = theme.colors.secondaryContent,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun ModeButton(label: String, selected: Boolean, onClick: () -> Unit, testTag: String) {
    val theme = LocalLiquidGlassTheme.current
    if (selected) {
        Button(
            onClick = onClick,
            modifier = Modifier.testTag(testTag),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) { Text(label, fontSize = 12.sp) }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.testTag(testTag),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = theme.colors.primaryContent),
        ) { Text(label, fontSize = 12.sp) }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    val theme = LocalLiquidGlassTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = theme.colors.primaryContent, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(subtitle, color = theme.colors.secondaryContent, fontSize = 11.sp, lineHeight = 15.sp)
        }
        GlassSwitch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(testTag))
    }
}

@Composable
private fun LabSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    onChange: (Float) -> Unit,
    sliderTag: String,
    valueTag: String? = null,
) {
    val theme = LocalLiquidGlassTheme.current
    Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = theme.colors.primaryContent, fontSize = 13.sp)
            Text(
                text = String.format(Locale.US, "%.2f%s", value, if (unit.isEmpty()) "" else " $unit"),
                color = theme.colors.selectedAccent,
                fontSize = 12.sp,
                modifier = if (valueTag != null) Modifier.testTag(valueTag) else Modifier,
            )
        }
        GlassSlider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.testTag(sliderTag),
        )
    }
}

private fun Float.dpValue() = androidx.compose.ui.unit.Dp(this)

private fun formatPerfSnapshot(s: FrameMetricsSnapshot, backdrop: GlassBackdropState): String {
    val recordMs = backdrop.lastBackdropRecordNanos / 1_000_000f
    return buildString {
        append("JankStats trackingAvailable = ${s.trackingAvailable}\n")
        append("Total frames = ${s.totalFrames}, Jank frames = ${s.jankFrames} (${String.format(Locale.US, "%.1f", s.jankRatePercent)}%)\n")
        append(String.format(Locale.US, "Last UI frame = %.2f ms, Worst UI frame = %.2f ms\n", s.lastFrameDurationMs, s.worstFrameDurationMs))
        append(String.format(Locale.US, "PSS = %.1f MB, Java heap used = %.1f MB\n", s.pssMb, s.javaHeapUsedMb))
        append("Active glass surfaces = ${backdrop.activeGlassSurfaceCount}\n")
        append("Backdrop layer = ${backdrop.backdropWidthPx}x${backdrop.backdropHeightPx} px\n")
        append(String.format(Locale.US, "Last backdrop record CPU time = %.3f ms", recordMs))
    }
}

private tailrec fun findActivityWindowDecorView(context: Context): android.view.View? = when (context) {
    is android.app.Activity -> context.window.decorView
    is ContextWrapper -> findActivityWindowDecorView(context.baseContext)
    else -> null
}
