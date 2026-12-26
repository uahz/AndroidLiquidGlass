package io.github.androidliquidglass.compose.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.dialog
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
import io.github.androidliquidglass.core.GlassRenderMode

/**
 * Liquid Glass dialog rendered inside `GlassBackdrop`'s in-window overlay layer (same Android window).
 * Because it does NOT use an Android `Dialog` separate window, its AGSL glass surface samples and
 * refracts the live `GlassBackdrop` behind it with blur, dispersion and specular lighting.
 *
 * Also supports custom content and action rows via [content], [confirmButton] and [dismissButton].
 */
@Composable
fun GlassDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    text: String? = null,
    confirmText: String? = null,
    onConfirm: (() -> Unit)? = null,
    dismissText: String? = null,
    confirmButton: (@Composable () -> Unit)? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    shape: Shape = RoundedCornerShape(32.dp),
    maxWidth: Dp = 360.dp,
    dismissOnScrimClick: Boolean = true,
    scrimColor: Color = Color.Black.copy(alpha = 0.34f),
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val theme = LocalLiquidGlassTheme.current
    val reduceMotion = isGlassReduceMotionEnabled()
    val dialogMaterial = material ?: theme.material.tuned(
        tint = theme.material.tint.copy(alpha = (theme.material.tint.alpha * 1.35f).coerceAtMost(0.5f)),
        refraction = theme.material.refraction * 1.15f,
    )

    GlassOverlayScaffold(
        visible = visible,
        onDismissRequest = onDismissRequest,
        scrimColor = scrimColor,
        dismissOnScrimClick = dismissOnScrimClick,
        scrimTestTag = "glass_dialog_scrim",
    ) { alphaProvider ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = modifier
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = alphaProvider()
                        val s = if (reduceMotion) 1f else (0.92f + 0.08f * alphaProvider())
                        scaleX = s
                        scaleY = s
                    }
                    .semantics { dialog(); paneTitle = title ?: "GlassDialog" }
                    .testTag("glass_dialog")
                    .liquidGlass(
                        material = dialogMaterial,
                        shape = shape,
                        renderMode = renderMode,
                        alphaProvider = alphaProvider,
                    )
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(pass = PointerEventPass.Main).consume()
                        }
                    }
                    .padding(24.dp),
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        color = theme.colors.primaryContent,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
                if (text != null) {
                    Text(
                        text = text,
                        color = theme.colors.secondaryContent,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }
                content()

                val showDefaultButtons = confirmText != null || dismissText != null || confirmButton != null || dismissButton != null
                if (showDefaultButtons) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (dismissButton != null) {
                            dismissButton()
                        } else if (dismissText != null) {
                            GlassButton(text = dismissText, onClick = onDismissRequest)
                        }
                        if (confirmButton != null) {
                            confirmButton()
                        } else if (confirmText != null) {
                            GlassButton(
                                text = confirmText,
                                onClick = {
                                    onConfirm?.invoke()
                                    onDismissRequest()
                                },
                                modifier = Modifier.testTag("glass_dialog_confirm"),
                            )
                        }
                    }
                }
            }
        }
    }
}
