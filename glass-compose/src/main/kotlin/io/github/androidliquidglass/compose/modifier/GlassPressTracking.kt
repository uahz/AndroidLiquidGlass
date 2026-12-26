package io.github.androidliquidglass.compose.modifier

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import io.github.androidliquidglass.compose.theme.LiquidGlassMotionSpec
import io.github.androidliquidglass.core.GlassLensGeometry
import io.github.androidliquidglass.core.GlassPressParams

/** Shared draw-phase press state (optical bulge + local light + droplet squash) without recomposition per frame. */
@Stable
class GlassPressState internal constructor(
    val pressAmount: Animatable<Float, AnimationVector1D>,
) {
    var touchPosition: Offset = Offset.Unspecified

    fun params(ctx: GlassDrawContext, radiusMultiplier: Float = 0.85f): GlassPressParams {
        val p = touchPosition
        val hasPos = !p.x.isNaN()
        return GlassPressParams(
            x = if (hasPos) p.x else ctx.widthPx * 0.5f,
            y = if (hasPos) p.y else ctx.heightPx * 0.5f,
            radiusPx = minOf(ctx.widthPx, ctx.heightPx).toFloat().coerceAtLeast(24f) * radiusMultiplier,
            amount = pressAmount.value,
        )
    }

    fun scale(): Float = GlassLensGeometry.pressSquash(pressAmount.value)
}

@Composable
fun rememberGlassPressState(): GlassPressState {
    val anim = remember { Animatable(0f) }
    return remember(anim) { GlassPressState(anim) }
}

/**
 * Tracks touch position and press intensity without consuming pointer events (works with `clickable`
 * and scrollable parents). Reads `Animatable.value` only inside `graphicsLayer` / `pressProvider`.
 */
@Composable
fun Modifier.trackGlassPress(
    state: GlassPressState,
    enabled: Boolean = true,
    motion: LiquidGlassMotionSpec = LiquidGlassMotionSpec(),
): Modifier {
    var pressed by remember(state) { mutableStateOf(false) }

    LaunchedEffect(pressed, enabled, motion.reduceMotion) {
        state.pressAmount.animateTo(
            targetValue = if (enabled && pressed) 1f else 0f,
            animationSpec = spring(
                dampingRatio = if (motion.reduceMotion) Spring.DampingRatioNoBouncy else motion.pressDampingRatio,
                stiffness = if (motion.reduceMotion) 2000f else motion.pressStiffness,
            ),
        )
    }

    return this
        .graphicsLayer {
            val s = if (motion.reduceMotion) 1f else state.scale()
            scaleX = s
            scaleY = s
        }
        .pointerInput(enabled, state) {
            if (!enabled) return@pointerInput
            try {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    state.touchPosition = down.position
                    pressed = true
                    try {
                        var active = true
                        while (active) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed || change.isConsumed) {
                                active = false
                            } else {
                                state.touchPosition = change.position
                            }
                        }
                    } finally {
                        pressed = false
                    }
                }
            } finally {
                pressed = false
            }
        }
}
