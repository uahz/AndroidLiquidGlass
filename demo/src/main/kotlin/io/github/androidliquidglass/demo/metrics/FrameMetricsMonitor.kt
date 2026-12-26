package io.github.androidliquidglass.demo.metrics

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Debug
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.metrics.performance.JankStats

data class FrameMetricsSnapshot(
    val trackingAvailable: Boolean,
    val totalFrames: Long,
    val jankFrames: Long,
    val lastFrameDurationMs: Float,
    val worstFrameDurationMs: Float,
    val pssMb: Float,
    val javaHeapUsedMb: Float,
) {
    val jankRatePercent: Float
        get() = if (totalFrames > 0) (jankFrames * 100f / totalFrames) else 0f
}

/** Wraps AndroidX [JankStats] for real frame timing/jank observation on API 34+. */
class FrameMetricsMonitor private constructor(
    private val jankStats: JankStats?,
) {
    @Volatile
    private var totalFrames: Long = 0L
    @Volatile
    private var jankFrames: Long = 0L
    @Volatile
    private var lastFrameMs: Float = 0f
    @Volatile
    private var worstFrameMs: Float = 0f

    constructor() : this(null)

    fun resetCounters() {
        totalFrames = 0L
        jankFrames = 0L
        lastFrameMs = 0f
        worstFrameMs = 0f
    }

    internal fun record(durationUiNanos: Long, isJank: Boolean) {
        totalFrames++
        if (isJank) jankFrames++
        val ms = durationUiNanos / 1_000_000f
        lastFrameMs = ms
        if (ms > worstFrameMs) worstFrameMs = ms
    }

    fun snapshot(): FrameMetricsSnapshot {
        val pssKb = Debug.getPss()
        val rt = Runtime.getRuntime()
        val heapMb = (rt.totalMemory() - rt.freeMemory()) / (1024f * 1024f)
        return FrameMetricsSnapshot(
            trackingAvailable = jankStats != null,
            totalFrames = totalFrames,
            jankFrames = jankFrames,
            lastFrameDurationMs = lastFrameMs,
            worstFrameDurationMs = worstFrameMs,
            pssMb = pssKb / 1024f,
            javaHeapUsedMb = heapMb,
        )
    }

    internal fun stop() {
        jankStats?.isTrackingEnabled = false
    }

    companion object {
        fun attach(window: Window?): FrameMetricsMonitor {
            if (window == null) return FrameMetricsMonitor(null)
            var monitor: FrameMetricsMonitor? = null
            val stats = JankStats.createAndTrack(window) { frameData ->
                monitor?.record(frameData.frameDurationUiNanos, frameData.isJank)
            }
            monitor = FrameMetricsMonitor(stats)
            return monitor
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun rememberFrameMetricsMonitor(): FrameMetricsMonitor {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val monitor = remember(activity) { FrameMetricsMonitor.attach(activity?.window) }
    DisposableEffect(monitor) {
        onDispose { monitor.stop() }
    }
    return monitor
}
