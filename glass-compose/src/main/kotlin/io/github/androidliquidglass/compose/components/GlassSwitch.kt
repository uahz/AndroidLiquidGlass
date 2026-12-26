package io.github.androidliquidglass.compose.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.androidliquidglass.compose.a11y.isGlassReduceMotionEnabled
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.modifier.rememberGlassPressState
import io.github.androidliquidglass.compose.modifier.trackGlassPress
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.core.GlassRenderMode

/**
 * Glass track + refractive droplet thumb switch. Thumb position and press deformation animate in the
 * draw layer without per-frame layout. Includes `Role.Switch` and toggleable state semantics.
 */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    checkedTrackColor: Color = LocalLiquidGlassTheme.current.colors.selectedAccent,
    thumbMaterial: GlassMaterialSpec? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val theme = LocalLiquidGlassTheme.current
    val reduceMotion = isGlassReduceMotionEnabled()
    val pressState = rememberGlassPressState()

    val fraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(
            dampingRatio = if (reduceMotion) Spring.DampingRatioNoBouncy else 0.7f,
            stiffness = if (reduceMotion) 1600f else 600f,
        ),
        label = "glassSwitchThumb",
    )

    val travelPx = with(androidx.compose.ui.platform.LocalDensity.current) { 20.dp.toPx() }

    Box(
        modifier = modifier
            .width(52.dp)
            .height(32.dp)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { onCheckedChange?.invoke(it) },
            )
            .trackGlassPress(state = pressState, enabled = enabled, motion = theme.motion)
            .liquidGlass(
                material = material,
                shape = CircleShape,
                renderMode = renderMode,
                pressProvider = { ctx -> pressState.params(ctx, radiusMultiplier = 1.2f) },
                alphaProvider = { if (enabled) 1f else 0.45f },
            )
            .drawWithContent {
                drawRoundRect(
                    color = checkedTrackColor.copy(alpha = if (checked) 0.42f else 0.06f),
                    size = size,
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                )
                drawContent()
            }
            .padding(4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    translationX = fraction * travelPx
                    val s = 1f + 0.1f * pressState.pressAmount.value * (if (reduceMotion) 0f else 1f)
                    scaleX = s
                    scaleY = if (reduceMotion) 1f else (2f - s)
                }
                .liquidGlass(
                    material = thumbMaterial ?: (material ?: theme.material).tuned(
                        refraction = (material ?: theme.material).refraction * 1.15f,
                        tint = Color.White.copy(alpha = if (theme.isDark) 0.38f else 0.55f),
                        outerShadowIntensity = 1.0f,
                    ),
                    shape = CircleShape,
                    renderMode = renderMode,
                    pressProvider = { ctx -> pressState.params(ctx, radiusMultiplier = 1.6f) },
                ),
        )
    }
}
