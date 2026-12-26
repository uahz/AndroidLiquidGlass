package io.github.androidliquidglass.compose.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.modifier.rememberGlassPressState
import io.github.androidliquidglass.compose.modifier.trackGlassPress
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.core.GlassRenderMode
import kotlin.math.roundToInt

/**
 * Liquid Glass slider: refractive glass track and droplet thumb with press bulge and lighting.
 * Supports tap-to-position, drag scrubbing, discrete steps and accessibility progress actions.
 */
@Composable
fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    activeTrackColor: Color = LocalLiquidGlassTheme.current.colors.selectedAccent,
) {
    val theme = LocalLiquidGlassTheme.current
    val pressState = rememberGlassPressState()
    val density = LocalDensity.current
    val thumbSize = 28.dp
    val thumbSizePx = with(density) { thumbSize.toPx() }

    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentValue by rememberUpdatedState(value)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)

    fun quantize(raw: Float): Float {
        val clamped = raw.coerceIn(valueRange.start, valueRange.endInclusive)
        if (steps <= 0) return clamped
        val intervals = steps + 1
        val stepIndex = (((clamped - valueRange.start) / span) * intervals).roundToInt().coerceIn(0, intervals)
        return valueRange.start + span * (stepIndex.toFloat() / intervals)
    }

    val fraction = (((value - valueRange.start) / span).coerceIn(0f, 1f))

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.coerceIn(valueRange.start, valueRange.endInclusive),
                    range = valueRange,
                    steps = steps,
                )
                setProgress(action = { target ->
                    if (!enabled) return@setProgress false
                    currentOnChange(quantize(target))
                    currentOnFinished?.invoke()
                    true
                })
            }
            .pointerInput(enabled, valueRange, steps, trackWidthPx) {
                if (!enabled) return@pointerInput
                fun updateAt(x: Float) {
                    val usable = (size.width.toFloat() - thumbSizePx).coerceAtLeast(1f)
                    val local = (x - thumbSizePx * 0.5f).coerceIn(0f, usable)
                    val f = local / usable
                    currentOnChange(quantize(valueRange.start + f * span))
                }
                detectTapGestures(
                    onTap = { offset ->
                        updateAt(offset.x)
                        currentOnFinished?.invoke()
                    },
                )
            }
            .pointerInput(enabled, valueRange, steps, trackWidthPx) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = { currentOnFinished?.invoke() },
                    onDragCancel = { currentOnFinished?.invoke() },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val usable = (size.width.toFloat() - thumbSizePx).coerceAtLeast(1f)
                        val currentX = thumbSizePx * 0.5f + (((currentValue - valueRange.start) / span).coerceIn(0f, 1f)) * usable
                        val newX = (currentX + dragAmount).coerceIn(thumbSizePx * 0.5f, thumbSizePx * 0.5f + usable)
                        val f = (newX - thumbSizePx * 0.5f) / usable
                        currentOnChange(quantize(valueRange.start + f * span))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .liquidGlass(
                    material = material,
                    shape = CircleShape,
                    renderMode = renderMode,
                )
                .drawWithContent {
                    val activeW = (size.width - 12f).coerceAtLeast(0f) * fraction + 6f
                    drawRoundRect(
                        color = activeTrackColor.copy(alpha = if (enabled) 0.45f else 0.2f),
                        size = androidx.compose.ui.geometry.Size(activeW, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    )
                    drawContent()
                },
        )

        Box(
            modifier = Modifier
                .size(thumbSize)
                .graphicsLayer {
                    val usable = (trackWidthPx - thumbSizePx).coerceAtLeast(0f)
                    translationX = fraction * usable
                }
                .then(
                    if (enabled) {
                        Modifier.trackGlassPress(state = pressState, enabled = true, motion = theme.motion)
                    } else {
                        Modifier
                    },
                )
                .liquidGlass(
                    material = thumbMaterial(material, theme.isDark),
                    shape = CircleShape,
                    renderMode = renderMode,
                    pressProvider = { ctx -> pressState.params(ctx, radiusMultiplier = 1.5f) },
                    alphaProvider = { if (enabled) 1f else 0.45f },
                ),
        )
    }
}

private fun thumbMaterial(base: GlassMaterialSpec?, dark: Boolean): GlassMaterialSpec {
    val m = base ?: GlassMaterialSpec()
    return m.tuned(
        refraction = m.refraction * 1.15f,
        tint = Color.White.copy(alpha = if (dark) 0.38f else 0.55f),
        outerShadowIntensity = 1.0f,
    )
}
