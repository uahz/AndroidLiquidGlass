package io.github.androidliquidglass.compose.components.tabbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.androidliquidglass.compose.a11y.isGlassReduceMotionEnabled
import io.github.androidliquidglass.compose.icons.GlassTabIconPair
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.compose.theme.LocalLiquidGlassTheme
import io.github.androidliquidglass.core.GlassLensGeometry
import io.github.androidliquidglass.core.GlassPressParams
import io.github.androidliquidglass.core.GlassRenderMode
import io.github.androidliquidglass.core.GlassTabIndicatorMath
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** One destination in [GlassFloatingTabBar]. */
@Stable
data class GlassTabItem(
    val key: String,
    val label: String,
    val icon: GlassTabIconPair,
    val contentDescription: String = label,
)

object GlassFloatingTabBarDefaults {
    val Height: Dp = 64.dp
    val HorizontalMargin: Dp = 20.dp
    val BottomMargin: Dp = 14.dp
    val MaxWidth: Dp = 430.dp
    val InnerPadding: Dp = 5.dp

    /** Test tag applied to the floating capsule itself. */
    const val CapsuleTestTag: String = "glass_floating_tab_bar"

    /** Test tag for an individual tab at [index]. */
    fun tabTestTag(index: Int): String = "glass_tab_$index"

    /**
     * Bottom content padding that lets scrollable page content extend *behind* the floating capsule
     * while still allowing the last item to scroll completely above it and the system gesture area.
     * No scrim or background band is drawn for this spacing.
     */
    fun listBottomPadding(
        bottomInset: Dp,
        bottomMargin: Dp = BottomMargin,
        barHeight: Dp = Height,
        extraSpacing: Dp = 16.dp,
    ): Dp = barHeight + bottomMargin + bottomInset + extraSpacing

    @Composable
    fun rememberListContentPadding(extraSpacing: Dp = 16.dp, barHeight: Dp = Height): PaddingValues {
        val density = LocalDensity.current
        val insetDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
        return PaddingValues(
            bottom = listBottomPadding(
                bottomInset = insetDp,
                barHeight = barHeight,
                extraSpacing = extraSpacing,
            ),
        )
    }
}

/** Holds continuous droplet position in slot units (0..lastIndex) for observation and tests. */
@Stable
class GlassFloatingTabBarState internal constructor(initialSlot: Float) {
    internal val indicatorPosition: Animatable<Float, AnimationVector1D> = Animatable(initialSlot)

    /** Continuous position of the selection lens in slot units (fractional while moving/dragging). */
    val indicatorPositionInSlots: Float
        get() = indicatorPosition.value

    /** True while the user is actively scrubbing the droplet with a horizontal drag gesture. */
    var isDraggingLens: Boolean by mutableStateOf(false)
        internal set

    internal var dragVelocityPxPerSecond: Float = 0f
    internal var dragSlotPosition: Float by mutableStateOf(initialSlot)

    /** Effective lens position in slot units (continuous; reads drag position while scrubbing). */
    val effectivePositionInSlots: Float
        get() = if (isDraggingLens) dragSlotPosition else indicatorPosition.value

    /** Last drawn lens center X in body-local px (non-snapshot diagnostic value, never triggers recomposition). */
    @Volatile
    var lastDrawnLensCenterXPx: Float = 0f
        internal set
}

@Composable
fun rememberGlassFloatingTabBarState(initialIndex: Int = 0): GlassFloatingTabBarState {
    return remember { GlassFloatingTabBarState(initialIndex.coerceAtLeast(0).toFloat()) }
}

/**
 * iOS 26-inspired independent floating capsule Tab Bar for Android 14+.
 *
 * Design guarantees:
 * - Independent floating capsule with visible start, end and bottom margins plus system navigation-bar
 *   / gesture inset padding. The outer layout is fully transparent and has NO clickable modifier, so
 *   taps outside the capsule pass straight through to underlying content. No `NavigationBar`,
 *   full-width plate, scrim or gradient band is ever drawn (including in low-power mode).
 * - Continuous sliding selection indicator rendered as a real optical lens *inside* the AGSL shader
 *   (`uLens*` uniforms): rim refraction, interior magnification, specular rim and thickness shadows.
 *   Velocity drives area-preserving droplet stretch; press/drag drives local lens bulge and sheen.
 * - Original outline/filled vector icons crossfade continuously with lens proximity.
 * - Supports tap, horizontal scrub-drag with haptics and release velocity, semantics (`Role.Tab`,
 *   selected state), font scaling height adaptation and reduce-motion (theme + system animator scale).
 *
 * Place inside `GlassBackdrop` content (typically `Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter)`).
 */
@Composable
fun GlassFloatingTabBar(
    items: List<GlassTabItem>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    state: GlassFloatingTabBarState = rememberGlassFloatingTabBarState(selectedIndex),
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    selectedContentColor: Color? = null,
    unselectedContentColor: Color? = null,
    showLabels: Boolean = true,
    height: Dp? = null,
    horizontalMargin: Dp = GlassFloatingTabBarDefaults.HorizontalMargin,
    bottomMargin: Dp = GlassFloatingTabBarDefaults.BottomMargin,
    maxWidth: Dp = GlassFloatingTabBarDefaults.MaxWidth,
    applyNavigationBarInset: Boolean = true,
) {
    if (items.isEmpty()) return
    val theme = LocalLiquidGlassTheme.current
    val reduceMotion = isGlassReduceMotionEnabled()
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val effectiveHeight = height ?: run {
        val extra = ((fontScale - 1f).coerceIn(0f, 0.75f)) * 14f
        val base = if (showLabels) GlassFloatingTabBarDefaults.Height else 56.dp
        base + extra.dp
    }

    val resolvedMode = renderMode ?: theme.renderMode
    val selectedColor = selectedContentColor
        ?: if (theme.highContrast) {
            if (theme.isDark) Color(0xFF8CC8FF) else Color(0xFF0040C8)
        } else {
            // High-contrast ink over clear refracted lens; pass selectedContentColor to tint with accent.
            theme.colors.primaryContent
        }
    val unselectedColor = unselectedContentColor
        ?: if (theme.highContrast) theme.colors.primaryContent else theme.colors.unselectedContent

    val safeSelectedIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val currentOnSelected by rememberUpdatedState(onSelectedIndexChange)
    val currentSelectedIndex by rememberUpdatedState(safeSelectedIndex)

    val innerPadding = GlassFloatingTabBarDefaults.InnerPadding
    val innerPaddingPx = with(density) { innerPadding.toPx() }

    val selectionSpec = spring<Float>(
        dampingRatio = if (reduceMotion) Spring.DampingRatioNoBouncy else theme.motion.selectionDampingRatio,
        stiffness = if (reduceMotion) 1400f else theme.motion.selectionStiffness,
        visibilityThreshold = 0.002f,
    )

    LaunchedEffect(safeSelectedIndex, items.size, reduceMotion) {
        if (!state.isDraggingLens && state.indicatorPosition.targetValue != safeSelectedIndex.toFloat()) {
            state.indicatorPosition.animateTo(safeSelectedIndex.toFloat(), selectionSpec)
        }
    }

    val pressAnim = remember { Animatable(0f) }
    val interactionSources = remember(items.map { it.key }) {
        List(items.size) { MutableInteractionSource() }
    }
    val pressedFlags = interactionSources.map { source ->
        source.collectIsPressedAsState()
    }
    val pressedIndex = pressedFlags.indexOfFirst { it.value }
    val anyPressed = pressedIndex >= 0

    LaunchedEffect(anyPressed, state.isDraggingLens, reduceMotion) {
        pressAnim.animateTo(
            targetValue = if (anyPressed || state.isDraggingLens) 1f else 0f,
            animationSpec = spring(
                dampingRatio = if (reduceMotion) Spring.DampingRatioNoBouncy else theme.motion.pressDampingRatio,
                stiffness = if (reduceMotion) 1800f else theme.motion.pressStiffness,
            ),
        )
    }

    fun selectFromTap(index: Int) {
        if (index !in items.indices) return
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        currentOnSelected(index)
        scope.launch {
            state.indicatorPosition.animateTo(index.toFloat(), selectionSpec)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (applyNavigationBarInset) {
                    Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                } else {
                    Modifier
                },
            )
            .padding(start = horizontalMargin, end = horizontalMargin, bottom = bottomMargin),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .height(effectiveHeight)
                .graphicsLayer {
                    val p = pressAnim.value
                    if (!reduceMotion) {
                        scaleX = 1f + 0.01f * p
                        scaleY = 1f - 0.02f * p
                    }
                }
                .testTag(GlassFloatingTabBarDefaults.CapsuleTestTag)
                .liquidGlass(
                    material = material,
                    shape = CircleShape,
                    renderMode = renderMode,
                    lensProvider = { ctx ->
                        val w = ctx.widthPx.toFloat()
                        val h = ctx.heightPx.toFloat()
                        val pos = state.effectivePositionInSlots
                        val slotW = GlassTabIndicatorMath.slotWidthPx(w, items.size, innerPaddingPx)
                        val centerX = GlassTabIndicatorMath.centerXForSlot(pos, w, items.size, innerPaddingPx)
                        state.lastDrawnLensCenterXPx = centerX
                        val stretch = if (reduceMotion) {
                            0f
                        } else {
                            val velocityPx = state.indicatorPosition.velocity * slotW + state.dragVelocityPxPerSecond
                            GlassLensGeometry.velocityStretch(velocityPx)
                        }
                        val halfH = (h * 0.5f - innerPaddingPx - 1f).coerceAtLeast(8f)
                        val baseHalfW = if (showLabels) {
                            (slotW * 0.45f).coerceAtMost(halfH * 2.1f)
                        } else {
                            minOf(slotW * 0.46f, halfH * 1.28f)
                        }
                        GlassTabIndicatorMath.selectionLens(
                            centerX = centerX,
                            centerY = h * 0.5f,
                            bodyWidthPx = w,
                            bodyHeightPx = h,
                            baseHalfWidth = baseHalfW,
                            baseHalfHeight = halfH,
                            stretch = stretch,
                            pressAmount = pressAnim.value,
                            boost = 1.2f,
                        )
                    },
                    pressProvider = { ctx ->
                        val w = ctx.widthPx.toFloat()
                        val pos = state.effectivePositionInSlots
                        val centerX = GlassTabIndicatorMath.centerXForSlot(pos, w, items.size, innerPaddingPx)
                        GlassPressParams(
                            x = centerX,
                            y = ctx.heightPx * 0.5f,
                            radiusPx = GlassTabIndicatorMath.slotWidthPx(w, items.size, innerPaddingPx) * 0.9f,
                            amount = pressAnim.value,
                        )
                    },
                )
                .drawWithContent {
                    if (resolvedMode == GlassRenderMode.LowPowerBlur) {
                        // Non-glass mode only: draw a plain material pill so selection stays legible.
                        val w = size.width
                        val slotW = GlassTabIndicatorMath.slotWidthPx(w, items.size, innerPaddingPx)
                        val cx = GlassTabIndicatorMath.centerXForSlot(state.effectivePositionInSlots, w, items.size, innerPaddingPx)
                        val halfH = (size.height * 0.5f - innerPaddingPx - 1f).coerceAtLeast(8f)
                        val halfW = slotW * 0.45f
                        drawRoundRect(
                            color = if (theme.isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.34f),
                            topLeft = Offset(cx - halfW, size.height * 0.5f - halfH),
                            size = androidx.compose.ui.geometry.Size(halfW * 2f, halfH * 2f),
                            cornerRadius = CornerRadius(halfH, halfH),
                        )
                    }
                    drawContent()
                }
                .semantics {
                    collectionInfo = CollectionInfo(rowCount = 1, columnCount = items.size)
                }
                .pointerInput(items.size, innerPaddingPx, reduceMotion, selectionSpec) {
                    val slotWidthPx = {
                        GlassTabIndicatorMath.slotWidthPx(
                            size.width.toFloat(),
                            items.size,
                            innerPaddingPx,
                        )
                    }
                    val velocityTracker = VelocityTracker()
                    var accumulatedPx = 0f
                    var startSlot = 0f
                    var lastHapticSlot = 0

                    detectHorizontalDragGestures(
                        onDragStart = {
                            velocityTracker.resetTracking()
                            accumulatedPx = 0f
                            startSlot = state.indicatorPosition.value.coerceIn(0f, items.lastIndex.toFloat())
                            state.dragSlotPosition = startSlot
                            lastHapticSlot = startSlot.roundToInt()
                            state.dragVelocityPxPerSecond = 0f
                            state.isDraggingLens = true
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                state.indicatorPosition.stop()
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            accumulatedPx += dragAmount
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            val maxSlot = items.lastIndex.coerceAtLeast(0).toFloat()
                            val target = (startSlot + accumulatedPx / slotWidthPx()).coerceIn(0f, maxSlot)
                            state.dragVelocityPxPerSecond = velocityTracker.calculateVelocity().x
                            state.dragSlotPosition = target
                            val nearest = target.roundToInt()
                            if (nearest != lastHapticSlot) {
                                lastHapticSlot = nearest
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            val maxIndex = items.lastIndex.coerceAtLeast(0)
                            val velocitySlots = if (reduceMotion) 0f else state.dragVelocityPxPerSecond / slotWidthPx()
                            val projected = (state.dragSlotPosition + velocitySlots * 0.09f).roundToInt()
                            val targetIndex = projected.coerceIn(0, maxIndex)
                            val releaseStart = state.dragSlotPosition
                            state.isDraggingLens = false
                            state.dragVelocityPxPerSecond = 0f
                            if (targetIndex != currentSelectedIndex) {
                                currentOnSelected(targetIndex)
                            }
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                state.indicatorPosition.snapTo(releaseStart)
                                state.indicatorPosition.animateTo(
                                    targetValue = targetIndex.toFloat(),
                                    animationSpec = selectionSpec,
                                    initialVelocity = velocitySlots.coerceIn(-36f, 36f),
                                )
                            }
                        },
                        onDragCancel = {
                            state.isDraggingLens = false
                            state.dragVelocityPxPerSecond = 0f
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                state.indicatorPosition.animateTo(currentSelectedIndex.toFloat(), selectionSpec)
                            }
                        },
                    )
                },
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val slotModifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .selectable(
                        selected = index == safeSelectedIndex,
                        interactionSource = interactionSources[index],
                        indication = null,
                        enabled = true,
                        role = Role.Tab,
                        onClick = { selectFromTap(index) },
                    )
                    .semantics {
                        contentDescription = item.contentDescription
                    }
                    .testTag(GlassFloatingTabBarDefaults.tabTestTag(index))

                Box(
                    modifier = slotModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    if (showLabels) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(28.dp)
                                    .fillMaxWidth(),
                            ) {
                                val baseIconSize = if (fontScale > 1.5f) 22.dp else 24.dp
                                Icon(
                                    imageVector = item.icon.outlined,
                                    contentDescription = null,
                                    tint = unselectedColor,
                                    modifier = Modifier
                                        .height(baseIconSize)
                                        .graphicsLayer {
                                            val dist = abs(state.effectivePositionInSlots - index)
                                            alpha = (dist.coerceIn(0f, 1f)) * 0.92f + 0.08f
                                        },
                                )
                                Icon(
                                    imageVector = item.icon.filled,
                                    contentDescription = null,
                                    tint = selectedColor,
                                    modifier = Modifier
                                        .height(baseIconSize)
                                        .graphicsLayer {
                                            val proximity = (1f - abs(state.effectivePositionInSlots - index)).coerceIn(0f, 1f)
                                            alpha = proximity
                                            val s = 0.92f + 0.08f * proximity
                                            scaleX = s
                                            scaleY = s
                                        },
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = item.label,
                                    color = unselectedColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Visible,
                                    softWrap = false,
                                    modifier = Modifier.graphicsLayer {
                                        alpha = (abs(state.effectivePositionInSlots - index).coerceIn(0f, 1f)) * 0.55f + 0.45f
                                    },
                                )
                                Text(
                                    text = item.label,
                                    color = selectedColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Visible,
                                    softWrap = false,
                                    modifier = Modifier.graphicsLayer {
                                        alpha = (1f - abs(state.effectivePositionInSlots - index)).coerceIn(0f, 1f)
                                    },
                                )
                            }
                        }
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = item.icon.outlined,
                                contentDescription = null,
                                tint = unselectedColor,
                                modifier = Modifier
                                    .height(24.dp)
                                    .graphicsLayer {
                                        alpha = abs(state.effectivePositionInSlots - index).coerceIn(0f, 1f)
                                    },
                            )
                            Icon(
                                imageVector = item.icon.filled,
                                contentDescription = null,
                                tint = selectedColor,
                                modifier = Modifier
                                    .height(26.dp)
                                    .graphicsLayer {
                                        alpha = (1f - abs(state.effectivePositionInSlots - index)).coerceIn(0f, 1f)
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}

