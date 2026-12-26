package io.github.androidliquidglass.demo.pages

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.androidliquidglass.compose.components.GlassButton
import io.github.androidliquidglass.compose.components.GlassCard
import io.github.androidliquidglass.compose.components.GlassDialog
import io.github.androidliquidglass.compose.components.GlassFloatingToolbar
import io.github.androidliquidglass.compose.components.GlassMenu
import io.github.androidliquidglass.compose.components.GlassMenuItem
import io.github.androidliquidglass.compose.components.GlassSheet
import io.github.androidliquidglass.compose.components.GlassSlider
import io.github.androidliquidglass.compose.components.GlassSwitch
import io.github.androidliquidglass.compose.components.GlassTextField
import io.github.androidliquidglass.compose.components.tabbar.GlassFloatingTabBarDefaults
import io.github.androidliquidglass.compose.icons.GlassTabIcons
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import java.util.Locale

@Composable
fun ControlsPage(
    material: GlassMaterialSpec,
    modifier: Modifier = Modifier,
) {
    val theme = LocalLiquidGlassTheme.current
    val bottomPad = GlassFloatingTabBarDefaults.rememberListContentPadding(extraSpacing = 28.dp)

    var buttonClicks by remember { mutableIntStateOf(0) }
    var cardExpanded by remember { mutableStateOf(false) }
    var switchChecked by remember { mutableStateOf(true) }
    var materialSwitchChecked by remember { mutableStateOf(false) }
    var sliderValue by remember { mutableStateOf(0.42f) }
    var textValue by remember { mutableStateOf("") }

    var dialogVisible by remember { mutableStateOf(false) }
    var sheetVisible by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var menuAnchor by remember { mutableStateOf<Offset?>(null) }
    var lastAction by remember { mutableStateOf("None") }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("controls_list"),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 104.dp,
                bottom = bottomPad.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("GlassButton & FloatingToolbar", color = theme.colors.primaryContent, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(
                            text = "Primary",
                            onClick = { buttonClicks++ },
                            testTag = "glass_primary_button",
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        )
                        GlassButton(
                            text = "Tinted",
                            onClick = { buttonClicks += 5 },
                            testTag = "glass_tinted_button",
                            material = material.tuned(
                                tint = theme.colors.selectedAccent.copy(alpha = 0.32f),
                                refraction = material.refraction * 1.4f,
                            ),
                            contentColor = theme.colors.selectedAccent,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                    Text(
                        text = "Button click counter: $buttonClicks",
                        color = theme.colors.secondaryContent,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .testTag("button_click_counter"),
                    )
                    Spacer(Modifier.height(8.dp))
                    GlassFloatingToolbar {
                        ToolbarIcon(icon = GlassTabIcons.Heart.outlined, contentDescription = "Like action") {
                            buttonClicks += 2
                        }
                        ToolbarIcon(icon = GlassTabIcons.Search.outlined, contentDescription = "Search action") {
                            buttonClicks += 3
                        }
                        ToolbarIcon(icon = GlassTabIcons.Home.outlined, contentDescription = "Home action") {
                            buttonClicks = 0
                        }
                    }
                }
            }

            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("interactive_glass_card"),
                    onClick = { cardExpanded = !cardExpanded },
                ) {
                    Text("Interactive GlassCard", color = theme.colors.primaryContent, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        text = if (cardExpanded) {
                            "Expanded by tap. Press and hold to feel refraction bulge, sheen shift and droplet squash."
                        } else {
                            "Tap to expand, or press & hold to deform the glass material."
                        },
                        color = theme.colors.secondaryContent,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    if (cardExpanded) {
                        Text(
                            text = "额外详情：卡片本身也是真实的折射表面，背后是滚动的艺术图、动画光斑与移动文字。",
                            color = theme.colors.selectedAccent,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("GlassSwitch", color = theme.colors.primaryContent, fontWeight = FontWeight.SemiBold)
                        GlassSwitch(
                            checked = switchChecked,
                            onCheckedChange = { switchChecked = it },
                            modifier = Modifier.testTag("demo_switch"),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("GlassSlider", color = theme.colors.primaryContent, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = String.format(Locale.US, "%.2f", sliderValue),
                            color = theme.colors.selectedAccent,
                            modifier = Modifier.testTag("slider_value_text"),
                        )
                    }
                    GlassSlider(
                        value = sliderValue,
                        onValueChange = { sliderValue = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("demo_slider"),
                    )
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("GlassTextField", color = theme.colors.primaryContent, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.height(10.dp))
                    GlassTextField(
                        value = textValue,
                        onValueChange = { textValue = it },
                        placeholder = "输入文字测试玻璃输入框…",
                        accessibilityLabel = "Demo glass text input",
                        modifier = Modifier.testTag("demo_text_field"),
                    )
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("同窗口 Glass 浮层（支持真实折射）", color = theme.colors.primaryContent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        text = "Dialog、Sheet、Menu 不使用独立窗口，因此能采样并折射 GlassBackdrop。",
                        color = theme.colors.secondaryContent,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassButton(
                            text = "Dialog",
                            onClick = { dialogVisible = true },
                            testTag = "open_dialog_button",
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                        )
                        GlassButton(
                            text = "Sheet",
                            onClick = { sheetVisible = true },
                            testTag = "open_sheet_button",
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                        )
                        Box {
                            GlassButton(
                                text = "Menu",
                                onClick = { menuExpanded = !menuExpanded },
                                testTag = "open_menu_button",
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                            )
                        }
                    }
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.dp)
                            .onGloballyPositioned { coords ->
                                menuAnchor = Offset(coords.boundsInWindow().left, coords.boundsInWindow().bottom)
                            },
                    )
                    Text(
                        text = "Last overlay action: $lastAction",
                        color = theme.colors.secondaryContent,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .padding(top = 10.dp)
                            .testTag("last_overlay_action"),
                    )
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Material 3：主题可配 vs 必须显式替换", color = theme.colors.primaryContent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        text = "LiquidGlassTheme 提供协调的 MaterialTheme 配色。下方普通 Material Button / Switch 只继承配色，不会自动变成折射玻璃；需要液态玻璃请显式使用 GlassButton / GlassSwitch。",
                        color = theme.colors.secondaryContent,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Button(onClick = { materialSwitchChecked = !materialSwitchChecked }) {
                            Text("Material Button")
                        }
                        Switch(
                            checked = materialSwitchChecked,
                            onCheckedChange = { materialSwitchChecked = it },
                        )
                    }
                    Text(
                        text = MaterialTheme.colorScheme.primary.value.toString(),
                        fontSize = 10.sp,
                        color = Color.Transparent.copy(alpha = 0.01f),
                    )
                }
            }
        }

        GlassDialog(
            visible = dialogVisible,
            onDismissRequest = { dialogVisible = false },
            title = "GlassDialog",
            text = "同窗口叠加层渲染：正在折射背后的实时背景、动画和文字，而不是静态半透明色块。",
            confirmText = "Confirm",
            onConfirm = { lastAction = "DialogConfirmed" },
            dismissText = "Close",
        )

        GlassSheet(
            visible = sheetVisible,
            onDismissRequest = { sheetVisible = false },
            title = "GlassSheet",
        ) {
            Text(
                text = "向下拖动顶部把手可拉伸液滴边缘折射并关闭；未超过阈值会弹性回弹。",
                color = theme.colors.secondaryContent,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            Spacer(Modifier.height(16.dp))
            GlassButton(
                text = "Close sheet",
                onClick = { sheetVisible = false },
                testTag = "close_sheet_button",
            )
        }

        GlassMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            anchorInWindow = menuAnchor,
            items = listOf(
                GlassMenuItem(
                    label = "Refraction info",
                    onClick = { lastAction = "MenuAlpha" },
                    icon = GlassTabIcons.Layers.outlined,
                    testTag = "menu_item_alpha",
                ),
                GlassMenuItem(
                    label = "Adaptive tint",
                    onClick = { lastAction = "MenuBeta" },
                    icon = GlassTabIcons.Explore.outlined,
                    testTag = "menu_item_beta",
                ),
                GlassMenuItem(
                    label = "Disabled option",
                    onClick = { lastAction = "ShouldNotHappen" },
                    enabled = false,
                    testTag = "menu_item_disabled",
                ),
            ),
        )
    }
}

@Composable
private fun ToolbarIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val theme = LocalLiquidGlassTheme.current
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = theme.colors.primaryContent,
            modifier = Modifier.size(22.dp),
        )
    }
}
