package io.github.androidliquidglass.demo.backdrop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.androidliquidglass.compose.components.tabbar.GlassFloatingTabBarDefaults
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.demo.R
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.sin

/**
 * Non-glass scene placed in [io.github.androidliquidglass.compose.backdrop.GlassBackdrop]'s backdrop slot.
 * Contains scrolling text, images, real-time Canvas animation, moving marquee text and pure light/dark
 * bands. Every pixel here is recorded once per frame into the shared `backdropLayer` and refracted by
 * all glass surfaces floating above it.
 *
 * IMPORTANT: never place `liquidGlass` components inside this scene (the library throws if you do).
 */
@Composable
fun DemoBackdropScene(
    selectedTab: Int,
    darkTheme: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val theme = LocalLiquidGlassTheme.current
    val cardBg = if (darkTheme) Color(0xF2141824) else Color(0xF5F8FAFE)
    val textMain = if (darkTheme) Color(0xFFF5F7FA) else Color(0xFF10151F)
    val textSub = if (darkTheme) Color(0xC8FFFFFF) else Color(0xCC2A3444)

    // Paced draw-phase clock (~25 fps, yielding via delay between frames so main thread and
    // instrumentation clocks get idle windows). No per-frame recomposition: read only in draw.
    var animSeconds by remember { mutableFloatStateOf(3.5f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            animSeconds = 3.5f
        } else {
            var lastNs = 0L
            while (isActive) {
                kotlinx.coroutines.delay(40L)
                androidx.compose.runtime.withFrameMillis { frameMs ->
                    val now = frameMs * 1_000_000L
                    if (now - lastNs >= 33_000_000L) {
                        animSeconds = (frameMs / 1000f) % 600f
                        lastNs = now
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(theme.colors.backdropBaseColor)
            .testTag("demo_backdrop_root"),
    ) {
        // 1. Original locally-generated artwork image covering full backdrop.
        Image(
            painter = painterResource(R.drawable.lg_aurora_art),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = if (darkTheme) 0.78f else 0.92f,
            modifier = Modifier.fillMaxSize(),
        )

        // 2. Real-time animated Canvas orbs, waves and crisp light/dark diagonal bands.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val t = animSeconds
            val orbs = listOf(
                Triple(Offset(w * (0.3f + 0.2f * sin(t * 0.7f)), h * 0.24f + 60f * cos(t * 0.5f)), w * 0.28f, Color(0x55FF3D9A)),
                Triple(Offset(w * (0.7f + 0.2f * cos(t * 0.6f)), h * 0.55f + 90f * sin(t * 0.8f)), w * 0.32f, Color(0x5500E5FF)),
                Triple(Offset(w * (0.45f + 0.25f * sin(t * 0.4f)), h * 0.82f + 60f * cos(t * 0.9f)), w * 0.3f, Color(0x66FFC400)),
            )
            for ((center, radius, color) in orbs) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color, Color.Transparent),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            }
            // Moving crisp white/dark stripes in the middle of the viewport (great refraction cues).
            val stripeY = h * 0.36f
            val stripeCount = 22
            val stripeW = w / stripeCount
            val phase = ((t * 28f) % (stripeW * 2f))
            for (i in -2..stripeCount * 2) {
                val x = i * stripeW + phase
                drawRect(
                    color = if (i % 2 == 0) Color.White else Color(0xFF0B0E18),
                    topLeft = Offset(x, stripeY),
                    size = androidx.compose.ui.geometry.Size(stripeW + 0.5f, 44.dp.toPx()),
                )
            }
        }

        // 3. Tab-specific non-glass content.
        if (selectedTab == 0) {
            val listState = rememberLazyListState()
            val listBottom = GlassFloatingTabBarDefaults.rememberListContentPadding(extraSpacing = 32.dp)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("showcase_scroll_list"),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 108.dp,
                    bottom = listBottom.calculateBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(cardBg)
                            .padding(20.dp),
                    ) {
                        Text(
                            text = "液态玻璃 · Liquid Glass",
                            color = textMain,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "向下滚动：文字、图片、黑白条纹正实时滚动到悬浮胶囊下方并被折射。",
                            color = textSub,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Text(
                            text = "AGSL RuntimeShader + RenderEffect + GraphicsLayer · Android 14 (API 34+)",
                            color = textSub,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }

                item {
                    Image(
                        painter = painterResource(R.drawable.lg_prism_chart),
                        contentDescription = "Prism refraction test chart",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .testTag("showcase_prism_image"),
                    )
                }

                // Pure black / pure white / primary color contrast band.
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(88.dp)
                            .clip(RoundedCornerShape(22.dp)),
                    ) {
                        Box(Modifier.weight(1f).fillMaxSize().background(Color.Black))
                        Box(Modifier.weight(1f).fillMaxSize().background(Color.White))
                        Box(Modifier.weight(1f).fillMaxSize().background(Color(0xFFFF2D55)))
                        Box(Modifier.weight(1f).fillMaxSize().background(Color(0xFF00C7FF)))
                        Box(Modifier.weight(1f).fillMaxSize().background(Color(0xFFFFCC00)))
                    }
                }

                itemsIndexed(showcaseParagraphs) { index, paragraph ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (index % 3 == 2) Color(0xEEFFFFFF) else cardBg)
                            .padding(20.dp),
                    ) {
                        Text(
                            text = "采样样本 #${index + 1} · ABCDEFG 0123456789",
                            color = if (index % 3 == 2) Color(0xFF10151F) else textMain,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = paragraph,
                            color = if (index % 3 == 2) Color(0xFF333A48) else textSub,
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }

                item {
                    Image(
                        painter = painterResource(R.drawable.lg_aurora_art),
                        contentDescription = "Aurora artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(28.dp)),
                    )
                }
            }
        } else {
            // Non-scroll-list pages: keep vivid moving text marquee and light/dark bands in backdrop
            // so every glass component and the floating tab bar refract live content.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 150.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                MovingMarqueeText(text = "AGSL LIQUID GLASS · 实时折射采样 · 0123456789 ABCDEF · ", secondsProvider = { animSeconds }, darkTheme = darkTheme)
                MovingMarqueeText(text = "CONTRAST BANDS 黑白明暗区域 · REFRACTION 色散高光 · ", secondsProvider = { -animSeconds * 0.8f }, darkTheme = darkTheme, reverseColor = true)
            }
        }
    }
}

@Composable
private fun MovingMarqueeText(
    text: String,
    secondsProvider: () -> Float,
    darkTheme: Boolean,
    reverseColor: Boolean = false,
) {
    val bg = if (reverseColor) Color(0xEE10141E) else Color(0xF4FFFFFF)
    val fg = if (reverseColor) Color(0xFFFFFFFF) else Color(0xFF10151F)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .background(bg),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text.repeat(6),
            color = fg,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.graphicsLayer {
                val shift = ((secondsProvider() * 70f) % 520f + 520f) % 520f
                translationX = -shift
            },
        )
    }
}

private val showcaseParagraphs = listOf(
    "悬浮 Tab Bar 本身没有全宽底板、遮罩或渐变底条；只有中间的玻璃胶囊在采样背景层，左右和底部均留出可见间距并避让手势区域。",
    "折射并非简单模糊：AGSL 依据圆角矩形 SDF 法线计算边缘折射偏移，并叠加色散、镜面高光、内阴影与自适应对比度。",
    "你可以按住下方胶囊并水平拖动它：选中透镜是一个真实参与折射与光照计算的光学液滴，速度会拉伸它（面积守恒），松手后弹性回落。",
    "拖动前景中的玻璃胶囊在不同背景上移动，可以验证采样坐标与背景完全对齐：黑白斜线、文字边缘和彩色圆环会在玻璃边缘弯曲。",
    "对话框、底部表单与菜单默认使用同窗口的 GlassOverlayHost 渲染，因此也能折射真实背景；系统跨窗口 Dialog/Popup 无法采样应用 RenderNode，文档中明确说明。",
    "SurfaceView、系统默认 VideoView 和壁纸不在应用窗口的 RenderNode 内，无法通过 RenderNode 采样；本 SDK 绝不会在不被支持的场景悄悄伪造液态玻璃。",
    "减少动态效果开启时（主题设置或系统 animator duration scale = 0），弹性过冲和连续动画会停用，同时保留材质与层级关系。",
)
