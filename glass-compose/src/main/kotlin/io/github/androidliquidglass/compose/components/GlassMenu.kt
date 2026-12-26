package io.github.androidliquidglass.compose.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.androidliquidglass.compose.a11y.isGlassReduceMotionEnabled
import io.github.androidliquidglass.compose.internal.GlassOverlayScaffold
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.core.GlassRenderMode
import kotlin.math.roundToInt

@androidx.compose.runtime.Immutable
data class GlassMenuItem(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val icon: ImageVector? = null,
    val testTag: String? = null,
)

/**
 * Floating Liquid Glass popup menu rendered in `GlassBackdrop`'s same-window overlay host.
 * Uses no `Popup` window so the glass panel refracts the live backdrop behind it.
 *
 * Pass [anchorInWindow] (e.g. `anchorBounds.bottomLeft` in window coordinates) to anchor relative to a
 * button; [alignment] selects which corner of the menu meets [anchorInWindow]. The menu is clamped
 * inside the screen with safe margins. Pass `null` to position by [alignment] on screen.
 */
@Composable
fun GlassMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<GlassMenuItem>,
    modifier: Modifier = Modifier,
    anchorInWindow: Offset? = null,
    alignment: Alignment = Alignment.TopStart,
    offset: DpOffset = DpOffset(0.dp, 8.dp),
    width: Dp = 236.dp,
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    shape: Shape = RoundedCornerShape(26.dp),
    dismissOnOutsideClick: Boolean = true,
    scrimColor: Color = Color.Transparent,
    dismissOnItemClick: Boolean = true,
) {
    val theme = LocalLiquidGlassTheme.current
    val reduceMotion = isGlassReduceMotionEnabled()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val offsetXpx = with(density) { offset.x.toPx() }
    val offsetYpx = with(density) { offset.y.toPx() }
    val screenMarginPx = with(density) { 12.dp.toPx().roundToInt() }

    GlassOverlayScaffold(
        visible = expanded,
        onDismissRequest = onDismissRequest,
        scrimColor = scrimColor,
        dismissOnScrimClick = dismissOnOutsideClick,
        scrimTestTag = "glass_menu_outside",
    ) { alphaProvider ->
        var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { overlayOrigin = it.positionInWindow() },
        ) {
            Column(
                modifier = modifier
                    .width(width)
                    .graphicsLayer {
                        alpha = alphaProvider()
                        val s = if (reduceMotion) 1f else (0.94f + 0.06f * alphaProvider())
                        scaleX = s
                        scaleY = s
                    }
                    .menuPosition(
                        overlayOriginProvider = { overlayOrigin },
                        anchorInWindow = anchorInWindow,
                        alignment = alignment,
                        offsetXpx = offsetXpx,
                        offsetYpx = offsetYpx,
                        marginPx = screenMarginPx,
                        layoutDirection = layoutDirection,
                    )
                    .semantics { paneTitle = "GlassMenu" }
                    .testTag("glass_menu")
                    .liquidGlass(
                        material = material ?: theme.material.tuned(
                            tint = theme.material.tint.copy(alpha = (theme.material.tint.alpha * 1.4f).coerceAtMost(0.5f)),
                            refraction = theme.material.refraction * 1.1f,
                        ),
                        shape = shape,
                        renderMode = renderMode,
                        alphaProvider = alphaProvider,
                    )
                    .padding(vertical = 8.dp, horizontal = 8.dp),
            ) {
                items.forEachIndexed { index, item ->
                    GlassMenuRow(
                        item = item,
                        index = index,
                        textColor = theme.colors.primaryContent,
                        accentColor = theme.colors.selectedAccent,
                        disabledColor = theme.colors.secondaryContent,
                        onItemSelected = {
                            if (dismissOnItemClick) onDismissRequest()
                            item.onClick()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassMenuRow(
    item: GlassMenuItem,
    index: Int,
    textColor: Color,
    accentColor: Color,
    disabledColor: Color,
    onItemSelected: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val contentColor = if (!item.enabled) disabledColor else textColor

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(item.testTag ?: "glass_menu_item_$index")
            .background(
                color = if (pressed) accentColor.copy(alpha = 0.14f) else Color.Transparent,
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = item.enabled,
                onClick = onItemSelected,
            )
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.icon != null) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = if (item.enabled) accentColor else disabledColor,
                modifier = Modifier
                    .size(20.dp)
                    .padding(end = 0.dp),
            )
            Box(modifier = Modifier.size(10.dp))
        }
        Text(
            text = item.label,
            color = contentColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun Modifier.menuPosition(
    overlayOriginProvider: () -> Offset,
    anchorInWindow: Offset?,
    alignment: Alignment,
    offsetXpx: Float,
    offsetYpx: Float,
    marginPx: Int,
    layoutDirection: LayoutDirection,
): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val pw = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
    val ph = if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height
    val w = placeable.width
    val h = placeable.height

    val rawX: Int
    val rawY: Int
    if (anchorInWindow != null) {
        val origin = overlayOriginProvider()
        val anchorX = (anchorInWindow.x - origin.x + offsetXpx).roundToInt()
        val anchorY = (anchorInWindow.y - origin.y + offsetYpx).roundToInt()
        val corner = alignment.align(IntSize(w, h), IntSize.Zero, layoutDirection)
        rawX = anchorX - corner.x
        rawY = anchorY - corner.y
    } else {
        val aligned = alignment.align(IntSize(w, h), IntSize(pw, ph), layoutDirection)
        rawX = aligned.x + offsetXpx.roundToInt()
        rawY = aligned.y + offsetYpx.roundToInt()
    }

    val x = rawX.coerceIn(marginPx, (pw - w - marginPx).coerceAtLeast(marginPx))
    val y = rawY.coerceIn(marginPx, (ph - h - marginPx).coerceAtLeast(marginPx))

    layout(pw, ph) {
        placeable.place(x, y)
    }
}
