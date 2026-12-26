package io.github.androidliquidglass.compose.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.androidliquidglass.compose.a11y.isGlassReduceMotionEnabled
import io.github.androidliquidglass.compose.internal.GlassOverlayScaffold
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.core.GlassPressParams
import io.github.androidliquidglass.core.GlassRenderMode
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating Liquid Glass bottom sheet hosted in the same window overlay layer.
 * Supports drag-to-dismiss with real-time optical bulge/refraction at the drag handle, spring settle,
 * accessible dismiss action on the handle, scrim tap and Back handling.
 */
@Composable
fun GlassSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    shape: Shape = RoundedCornerShape(32.dp),
    dismissOnScrimClick: Boolean = true,
    scrimColor: Color = Color.Black.copy(alpha = 0.28f),
    dismissThreshold: Dp = 110.dp,
    dismissAccessibilityLabel: String = "Dismiss sheet",
    content: @Composable ColumnScope.() -> Unit,
) {
    val theme = LocalLiquidGlassTheme.current
    val reduceMotion = isGlassReduceMotionEnabled()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thresholdPx = with(density) { dismissThreshold.toPx() }
    val dragOffset = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) dragOffset.snapTo(0f)
    }

    GlassOverlayScaffold(
        visible = visible,
        onDismissRequest = onDismissRequest,
        scrimColor = scrimColor,
        dismissOnScrimClick = dismissOnScrimClick,
        scrimTestTag = "glass_sheet_scrim",
    ) { alphaProvider ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = alphaProvider()
                        val pull = (abs(dragOffset.value) / thresholdPx).coerceIn(0f, 1f)
                        translationY = dragOffset.value.coerceAtLeast(-48f)
                        if (!reduceMotion) {
                            scaleX = 1f - 0.025f * pull
                            scaleY = 1f + 0.02f * pull
                        }
                    }
                    .semantics { dialog(); paneTitle = title ?: "GlassSheet" }
                    .testTag("glass_sheet")
                    .liquidGlass(
                        material = material ?: theme.material.tuned(
                            tint = theme.material.tint.copy(alpha = (theme.material.tint.alpha * 1.3f).coerceAtMost(0.48f)),
                        ),
                        shape = shape,
                        renderMode = renderMode,
                        pressProvider = { ctx ->
                            GlassPressParams(
                                x = ctx.widthPx * 0.5f,
                                y = ctx.heightPx * 0.08f,
                                radiusPx = ctx.widthPx * 0.36f,
                                amount = (abs(dragOffset.value) / thresholdPx).coerceIn(0f, 1.2f),
                            )
                        },
                    )
                    .padding(bottom = 24.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .testTag("glass_sheet_handle")
                        .semantics {
                            contentDescription = dismissAccessibilityLabel
                            onClick(label = dismissAccessibilityLabel) {
                                onDismissRequest()
                                true
                            }
                        }
                        .pointerInput(thresholdPx, reduceMotion) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    val shouldDismiss = dragOffset.value > thresholdPx
                                    if (shouldDismiss) {
                                        onDismissRequest()
                                    } else {
                                        scope.launch {
                                            dragOffset.animateTo(
                                                0f,
                                                spring(
                                                    dampingRatio = if (reduceMotion) Spring.DampingRatioNoBouncy else Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMediumLow,
                                                ),
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch { dragOffset.animateTo(0f) }
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    val next = dragOffset.value + dragAmount
                                    val damped = if (next < 0f) next * 0.25f else next
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) { dragOffset.snapTo(damped.coerceIn(-80f, thresholdPx * 2.5f)) }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(theme.colors.secondaryContent.copy(alpha = 0.55f)),
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                ) {
                    if (title != null) {
                        Text(
                            text = title,
                            color = theme.colors.primaryContent,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                    content()
                }
            }
        }
    }
}
