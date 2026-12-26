package io.github.androidliquidglass.core

import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.VideoView

/** Summary of platform view surfaces inside the host View hierarchy that affect sampling. */
data class ViewSamplingReport(
    val surfaceViewCount: Int,
    val textureViewCount: Int,
    val videoViewCount: Int,
    val webViewCount: Int,
) {
    val hasUncapturableSurface: Boolean
        get() = surfaceViewCount > 0

    val summaryZh: String
        get() = buildString {
            append("SurfaceView=").append(surfaceViewCount)
            append("（不可采样）, TextureView=").append(textureViewCount)
            append("（通常可采样）, VideoView=").append(videoViewCount)
            append("（SurfaceView 子类，不可采样）, WebView=").append(webViewCount)
        }
}

/**
 * Inspects the host Android [View] tree to surface explicit non-samplable surfaces to developers.
 * Compose-only apps typically have only the root ComposeView (0 SurfaceViews).
 */
object ViewSamplingInspector {

    fun inspect(root: View): ViewSamplingReport {
        var surfaceViews = 0
        var textureViews = 0
        var videoViews = 0
        var webViews = 0

        fun walk(view: View) {
            when (view) {
                is VideoView -> {
                    // VideoView extends SurfaceView; count it once in videoViewCount and exclude double count.
                    videoViews++
                }
                is SurfaceView -> surfaceViews++
                is TextureView -> textureViews++
            }
            if (view is WebView) webViews++
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    walk(view.getChildAt(i))
                }
            }
        }
        walk(root)
        return ViewSamplingReport(
            surfaceViewCount = surfaceViews + videoViews,
            textureViewCount = textureViews,
            videoViewCount = videoViews,
            webViewCount = webViews,
        )
    }
}
