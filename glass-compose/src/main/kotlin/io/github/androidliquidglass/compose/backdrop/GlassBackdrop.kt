package io.github.androidliquidglass.compose.backdrop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.toIntSize
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import java.util.concurrent.atomic.AtomicInteger

/** Explicit integration error when a glass component is used without a sampling backdrop. */
class MissingGlassBackdropException(message: String) : IllegalStateException(message)

/**
 * Shared state for a [GlassBackdrop]. Holds the single shared recorded background [GraphicsLayer]
 * plus runtime diagnostics. Obtain via [rememberGlassBackdropState].
 */
class GlassBackdropState internal constructor(
    internal val backdropLayer: GraphicsLayer,
    baseColor: Color,
) {
    internal val overlayHostInternal: GlassOverlayHost = GlassOverlayHost()

    /** Position of backdrop root in window pixels; read in draw phase so movement only redraws. */
    internal var backdropPositionInWindow by mutableStateOf(Offset.Zero)

    internal var backdropBaseColor: Color = baseColor

    /** Latest CPU time spent recording backdrop display lists into the shared layer (nanoseconds). */
    @Volatile
    var lastBackdropRecordNanos: Long = 0L
        internal set

    /** Width of recorded backdrop in pixels. */
    @Volatile
    var backdropWidthPx: Int = 0
        internal set

    /** Height of recorded backdrop in pixels. */
    @Volatile
    var backdropHeightPx: Int = 0
        internal set

    private val activeSurfaceCounter = AtomicInteger(0)

    /** Number of currently mounted `liquidGlass` surfaces sharing this backdrop. */
    val activeGlassSurfaceCount: Int
        get() = activeSurfaceCounter.get()

    /** Non-null when an AGSL compile or runtime sampling failure occurred (never silent). */
    var shaderError by mutableStateOf<String?>(null)
        internal set

    internal fun registerSurface() {
        activeSurfaceCounter.incrementAndGet()
    }

    internal fun unregisterSurface() {
        activeSurfaceCounter.decrementAndGet()
    }

    internal fun onShaderError(message: String?) {
        if (message != null && shaderError != message) {
            shaderError = message
        }
    }

    /** Converts a window-space position into backdrop-layer pixel coordinates. */
    fun windowToBackdrop(windowOffset: Offset): Offset =
        windowOffset - backdropPositionInWindow
}

@Composable
fun rememberGlassBackdropState(): GlassBackdropState {
    val layer = rememberGraphicsLayer()
    val baseColor = LocalLiquidGlassTheme.current.colors.backdropBaseColor
    val state = remember(layer) { GlassBackdropState(layer, baseColor) }
    state.backdropBaseColor = baseColor
    return state
}

/**
 * Root background sampling and hosting layer for Liquid Glass.
 *
 * - [backdrop] is recorded once per frame into one shared [GraphicsLayer] and drawn to screen.
 *   Only content placed here is sampled by glass surfaces.
 * - [content] holds foreground UI including `GlassFloatingTabBar`, buttons and cards. It is never
 *   recorded into the backdrop layer, which prevents recursive self-sampling by construction.
 * - In-window dialogs, sheets and menus render in an overlay layer above [content] in the same
 *   window and still sample [backdrop] with true refraction.
 */
@Composable
fun GlassBackdrop(
    modifier: Modifier = Modifier,
    state: GlassBackdropState = rememberGlassBackdropState(),
    backdropModifier: Modifier = Modifier,
    backdrop: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val theme = LocalLiquidGlassTheme.current
    state.backdropBaseColor = theme.colors.backdropBaseColor

    CompositionLocalProvider(
        LocalGlassBackdropState provides state,
        LocalGlassOverlayHost provides state.overlayHostInternal,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = backdropModifier
                    .fillMaxSize()
                    .clipToBounds()
                    .onGloballyPositioned { coordinates ->
                        state.backdropPositionInWindow = coordinates.positionInWindow()
                        state.backdropWidthPx = coordinates.size.width
                        state.backdropHeightPx = coordinates.size.height
                    }
                    .drawWithContent {
                        val startNs = System.nanoTime()
                        val layer = state.backdropLayer
                        if (!layer.isReleased) {
                            layer.record(size = size.toIntSize()) {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(layer)
                            state.lastBackdropRecordNanos = System.nanoTime() - startNs
                        } else {
                            this@drawWithContent.drawContent()
                        }
                    },
            ) {
                CompositionLocalProvider(LocalIsInsideGlassBackdropSlot provides true) {
                    backdrop()
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                content()
            }

            Box(modifier = Modifier.fillMaxSize()) {
                RenderGlassOverlays(state.overlayHostInternal)
            }
        }
    }
}

internal val LocalGlassBackdropState = compositionLocalOf<GlassBackdropState?> { null }

internal val LocalIsInsideGlassBackdropSlot = compositionLocalOf { false }

internal fun requireGlassBackdropState(
    state: GlassBackdropState?,
    apiName: String,
): GlassBackdropState {
    return state ?: throw MissingGlassBackdropException(
        "$apiName requires a GlassBackdrop ancestor to sample real background content. " +
            "Wrap your screen root with GlassBackdrop(backdrop = { ... }) { ... }. " +
            "AndroidLiquidGlass never silently falls back to a static translucent rectangle.",
    )
}
