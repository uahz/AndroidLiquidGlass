package io.github.androidliquidglass.compose.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.androidliquidglass.compose.modifier.liquidGlass
import io.github.androidliquidglass.compose.theme.GlassMaterialSpec
import io.github.androidliquidglass.core.GlassRenderMode

/**
 * Independent floating capsule top bar (not an edge-to-edge opaque app bar). Scrollable page content
 * passes behind it and remains visible through refraction and blur.
 */
@Composable
fun GlassTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    material: GlassMaterialSpec? = null,
    renderMode: GlassRenderMode? = null,
    shape: Shape = CircleShape,
    horizontalMargin: Dp = 16.dp,
    topMargin: Dp = 10.dp,
    applyStatusBarInset: Boolean = true,
    testTag: String = "glass_top_bar",
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (applyStatusBarInset) {
                    Modifier.windowInsetsPadding(WindowInsets.statusBars)
                } else {
                    Modifier
                },
            )
            .padding(start = horizontalMargin, end = horizontalMargin, top = topMargin),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
                .liquidGlass(
                    material = material,
                    shape = shape,
                    renderMode = renderMode,
                )
                .heightIn(min = 58.dp)
                .semantics { paneTitle = "GlassTopBar" }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (navigationIcon != null) {
                navigationIcon()
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                title()
            }
            actions()
        }
    }
}
