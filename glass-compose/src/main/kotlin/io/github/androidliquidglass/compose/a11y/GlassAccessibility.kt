package io.github.androidliquidglass.compose.a11y

import android.animation.ValueAnimator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme

/**
 * Tracks system "Remove animations" / animator duration scale = 0 live across API 34+ devices.
 * Returns true when animations are disabled at system level.
 */
@Composable
fun rememberSystemReduceMotion(): Boolean {
    var reduced by remember { mutableStateOf(ValueAnimator.getDurationScale() == 0f) }
    DisposableEffect(Unit) {
        val listener = ValueAnimator.DurationScaleChangeListener { scale ->
            reduced = scale == 0f
        }
        ValueAnimator.registerDurationScaleChangeListener(listener)
        reduced = ValueAnimator.getDurationScale() == 0f
        onDispose {
            ValueAnimator.unregisterDurationScaleChangeListener(listener)
        }
    }
    return reduced
}

/** Combined reduce-motion flag from theme configuration and Android system animator settings. */
@Composable
fun isGlassReduceMotionEnabled(): Boolean {
    val themeReduce = LocalLiquidGlassTheme.current.motion.reduceMotion
    val systemReduce = rememberSystemReduceMotion()
    return themeReduce || systemReduce
}
