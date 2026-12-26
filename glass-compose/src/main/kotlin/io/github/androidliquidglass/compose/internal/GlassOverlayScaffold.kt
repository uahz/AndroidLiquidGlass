package io.github.androidliquidglass.compose.internal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import io.github.androidliquidglass.compose.a11y.isGlassReduceMotionEnabled
import io.github.androidliquidglass.compose.backdrop.HostInGlassOverlay
import io.github.androidliquidglass.compose.backdrop.LocalGlassBackdropState
import io.github.androidliquidglass.compose.backdrop.requireGlassBackdropState

/**
 * In-window modal scaffold rendered inside `GlassBackdrop`'s topmost overlay layer (same Android window).
 * - Never creates a separate `Dialog`/`Popup` window, so glass surfaces inside can sample `backdropLayer`.
 * - Draws its own scrim (only while a modal is explicitly visible) and removes the overlay entry after exit.
 */
@Composable
internal fun GlassOverlayScaffold(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    scrimColor: Color,
    dismissOnScrimClick: Boolean,
    scrimTestTag: String,
    content: @Composable (alphaProvider: () -> Float) -> Unit,
) {
    requireGlassBackdropState(LocalGlassBackdropState.current, "GlassOverlayScaffold")
    val reduceMotion = isGlassReduceMotionEnabled()
    var rendered by remember { mutableStateOf(visible) }
    val alphaAnim = remember { Animatable(if (visible) 1f else 0f) }
    val overlayKey = remember { Any() }

    LaunchedEffect(visible, reduceMotion) {
        if (visible) {
            rendered = true
            alphaAnim.animateTo(1f, tween(durationMillis = if (reduceMotion) 0 else 220))
        } else if (rendered) {
            alphaAnim.animateTo(0f, tween(durationMillis = if (reduceMotion) 0 else 160))
            rendered = false
        }
    }

    HostInGlassOverlay(visible = rendered, key = overlayKey) {
        BackHandler(enabled = visible, onBack = onDismissRequest)
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = alphaAnim.value }
                    .background(scrimColor)
                    .testTag(scrimTestTag)
                    .then(
                        if (dismissOnScrimClick) {
                            Modifier.pointerInput(Unit) {
                                detectTapGestures(onTap = { onDismissRequest() })
                            }
                        } else {
                            Modifier
                        },
                    ),
            )
            content { alphaAnim.value }
        }
    }
}
