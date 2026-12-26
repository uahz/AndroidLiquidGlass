package io.github.androidliquidglass.demo

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.modifier.rememberGlassPressState
import io.github.androidliquidglass.compose.modifier.trackGlassPress
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import kotlin.math.roundToInt

/**
 * Foreground draggable glass capsule that refracts whatever part of `GlassBackdrop` is currently under it.
 * Reads position in placement (`offset { }`) and press in draw (`pressProvider`), so dragging never
 * recomposes the page. Accessibility double-tap cycles preset positions.
 */
@Composable
fun DraggableGlassCapsule(
    modifier: Modifier = Modifier,
    parentSizeProvider: () -> IntSize,
) {
    val density = LocalDensity.current
    val theme = LocalLiquidGlassTheme.current
    val pressState = rememberGlassPressState()

    val capsuleWidthPx = with(density) { 176.dp.toPx() }
    val capsuleHeightPx = with(density) { 64.dp.toPx() }

    var offsetX by remember { mutableFloatStateOf(24.dp.value * density.density) }
    var offsetY by remember { mutableFloatStateOf(250.dp.value * density.density) }

    Box(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .size(width = 176.dp, height = 64.dp)
            .testTag("draggable_glass_capsule")
            .semantics {
                contentDescription = "Draggable glass capsule"
                onClick(label = "Move glass capsule to next sample area") {
                    val parent = parentSizeProvider()
                    val presets = listOf(
                        Offset(20f * density.density, parent.height * 0.3f),
                        Offset(((parent.width - capsuleWidthPx) * 0.45f).coerceAtLeast(0f), parent.height * 0.45f),
                        Offset((parent.width - capsuleWidthPx).coerceAtLeast(0f), parent.height * 0.62f),
                    )
                    val next = presets
                        .map { p -> p to ((p.x - offsetX) * (p.x - offsetX) + (p.y - offsetY) * (p.y - offsetY)) }
                        .filter { it.second > 4f }
                        .minByOrNull { it.second }
                        ?.first
                        ?: presets[(presets.indexOfFirst { it.x == offsetX && it.y == offsetY } + 1) % presets.size]
                    offsetX = next.x
                    offsetY = next.y
                    true
                }
            }
            .trackGlassPress(state = pressState, enabled = true, motion = theme.motion)
            .liquidGlass(
                material = theme.material.tuned(
                    refraction = (theme.material.refraction.value * 1.35f).dp,
                ),
                pressProvider = { ctx -> pressState.params(ctx, radiusMultiplier = 1.1f) },
            )
            .pointerInput(capsuleWidthPx, capsuleHeightPx) {
                detectDragGestures(
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val parent = parentSizeProvider()
                        val maxX = (parent.width.toFloat() - capsuleWidthPx).coerceAtLeast(0f)
                        val minY = with(density) { 90.dp.toPx() }
                        val maxY = (parent.height.toFloat() - capsuleHeightPx - 110.dp.toPx()).coerceAtLeast(minY)
                        offsetX = (offsetX + dragAmount.x).coerceIn(0f, maxX)
                        offsetY = (offsetY + dragAmount.y).coerceIn(minY, maxY)
                    },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        val parent = parentSizeProvider()
                        val presets = listOf(
                            Offset(20f * density.density, parent.height * 0.3f),
                            Offset(((parent.width - capsuleWidthPx) * 0.45f).coerceAtLeast(0f), parent.height * 0.45f),
                            Offset((parent.width - capsuleWidthPx).coerceAtLeast(0f), parent.height * 0.62f),
                        )
                        val current = Offset(offsetX, offsetY)
                        var best = presets.first()
                        var bestDist = Float.MAX_VALUE
                        for (p in presets) {
                            val d = (p.x - current.x) * (p.x - current.x) + (p.y - current.y) * (p.y - current.y)
                            if (d < bestDist && d > 4f) {
                                bestDist = d
                                best = p
                            }
                        }
                        offsetX = best.x
                        offsetY = best.y
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Drag lens 拖动",
            color = theme.colors.primaryContent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
