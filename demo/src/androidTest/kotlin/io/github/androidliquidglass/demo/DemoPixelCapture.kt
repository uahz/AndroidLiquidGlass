package io.github.androidliquidglass.demo

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.PixelCopy
import android.view.Window
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

internal object DemoPixelCapture {

    fun captureWindow(activity: Activity): Bitmap {
        val decor = activity.window.decorView
        val w = decor.width
        val h = decor.height
        require(w > 0 && h > 0) { "Window decor not laid out ($w x $h)" }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val latch = CountDownLatch(1)
        val thread = HandlerThread("demo-pixelcopy").apply { start() }
        val handler = Handler(thread.looper)
        var result = -1
        PixelCopy.request(
            activity.window,
            bitmap,
            { res ->
                result = res
                latch.countDown()
            },
            handler,
        )
        val completed = latch.await(25, TimeUnit.SECONDS)
        thread.quitSafely()
        check(completed) { "PixelCopy timed out" }
        check(result == PixelCopy.SUCCESS) { "PixelCopy failed: $result" }
        return bitmap
    }

    /**
     * Waits until [minFrames] frames of [activity]'s window have completed GPU drawing on RenderThread
     * (reported via Window FrameMetrics callbacks), not just main-thread idle.
     */
    fun awaitFrameCompleted(activity: Activity, minFrames: Int = 2, timeoutMs: Long = 20_000): Boolean {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val count = AtomicInteger(0)
        val latch = CountDownLatch(minFrames)
        val listener = object : Window.OnFrameMetricsAvailableListener {
            override fun onFrameMetricsAvailable(
                window: Window,
                frameMetrics: FrameMetrics,
                dropCountSinceLastInvocation: Int,
            ) {
                if (count.incrementAndGet() >= minFrames) {
                    latch.countDown()
                }
            }
        }
        val mainHandler = Handler(Looper.getMainLooper())
        instrumentation.runOnMainSync {
            activity.window.addOnFrameMetricsAvailableListener(listener, mainHandler)
            activity.window.decorView.invalidate()
        }
        return try {
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        } finally {
            instrumentation.runOnMainSync {
                activity.window.removeOnFrameMetricsAvailableListener(listener)
            }
        }
    }

    fun captureWindowAfterFrames(activity: Activity, minFrames: Int = 3, timeoutMs: Long = 25_000): Bitmap {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        awaitFrameCompleted(activity, minFrames = minFrames, timeoutMs = timeoutMs)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        return captureWindow(activity)
    }

    /**
     * Repeatedly captures after RenderThread-completed frames until [condition] holds on real pixels
     * or [timeoutMs] expires. Original assertions still run on the returned bitmap.
     */
    fun captureWindowUntil(
        activity: Activity,
        timeoutMs: Long = 45_000,
        condition: (Bitmap) -> Boolean,
    ): Bitmap {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        awaitFrameCompleted(activity, minFrames = 2, timeoutMs = timeoutMs.coerceAtMost(20_000))
        var shot = captureWindow(activity)
        while (!condition(shot) && SystemClock.elapsedRealtime() < deadline) {
            awaitFrameCompleted(activity, minFrames = 1, timeoutMs = 8_000)
            shot = captureWindow(activity)
        }
        return shot
    }

    fun meanAbsDiff(a: Bitmap, b: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Double {
        val left = x0.coerceIn(0, a.width - 1)
        val top = y0.coerceIn(0, a.height - 1)
        val right = x1.coerceAtMost(a.width)
        val bottom = y1.coerceAtMost(a.height)
        var sum = 0.0
        var count = 0L
        for (y in top until bottom) {
            for (x in left until right) {
                val pa = a.getPixel(x, y)
                val pb = b.getPixel(x, y)
                sum += abs(android.graphics.Color.red(pa) - android.graphics.Color.red(pb))
                sum += abs(android.graphics.Color.green(pa) - android.graphics.Color.green(pb))
                sum += abs(android.graphics.Color.blue(pa) - android.graphics.Color.blue(pb))
                count += 3L
            }
        }
        return if (count == 0L) 0.0 else sum / count
    }

    fun averageRgb(bitmap: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Triple<Int, Int, Int> {
        val left = x0.coerceIn(0, bitmap.width - 1)
        val top = y0.coerceIn(0, bitmap.height - 1)
        val right = x1.coerceAtMost(bitmap.width)
        val bottom = y1.coerceAtMost(bitmap.height)
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0L
        for (y in top until bottom) {
            for (x in left until right) {
                val p = bitmap.getPixel(x, y)
                r += android.graphics.Color.red(p)
                g += android.graphics.Color.green(p)
                b += android.graphics.Color.blue(p)
                n++
            }
        }
        require(n > 0L) { "Empty sample rect ($x0,$y0)-($x1,$y1)" }
        return Triple((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }

    fun meanLuminance(bitmap: Bitmap): Double {
        var sum = 0.0
        var n = 0L
        for (y in 0 until bitmap.height step 8) {
            for (x in 0 until bitmap.width step 8) {
                val p = bitmap.getPixel(x, y)
                sum += 0.2126 * android.graphics.Color.red(p) +
                    0.7152 * android.graphics.Color.green(p) +
                    0.0722 * android.graphics.Color.blue(p)
                n++
            }
        }
        return if (n == 0L) 0.0 else sum / n
    }

    fun savePng(bitmap: Bitmap, name: String, activity: Activity): File {
        val dir = activity.getExternalFilesDir("screenshots") ?: activity.filesDir
        dir.mkdirs()
        val file = File(dir, if (name.endsWith(".png")) name else "$name.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
        }
        return file
    }
}
