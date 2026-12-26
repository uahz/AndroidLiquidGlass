package io.github.androidliquidglass.compose.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Original vector icon pair (outline for unselected, filled for selected). No Apple assets used. */
data class GlassTabIconPair(
    val outlined: ImageVector,
    val filled: ImageVector,
)

/**
 * Original, geometrically simple 24x24 icons drawn with consistent 1.8dp rounded strokes and clean
 * filled counterparts. Designed from basic geometric primitives (lines, circles, rounded rects).
 */
object GlassTabIcons {

    private const val STROKE = 1.8f

    private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()

    private fun ImageVector.Builder.strokePath(data: String, width: Float = STROKE) {
        addPath(
            pathData = addPathNodes(data),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }

    private fun ImageVector.Builder.fillPath(data: String, evenOdd: Boolean = false) {
        addPath(
            pathData = addPathNodes(data),
            fill = SolidColor(Color.Black),
            pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
        )
    }

    val Home: GlassTabIconPair by lazy {
        GlassTabIconPair(
            outlined = icon("LgHomeOutline") {
                strokePath("M3.4 10.6 L12 3.4 L20.6 10.6")
                strokePath("M5.6 8.8 V19.2 C5.6 20.2 6.3 20.8 7.2 20.8 H16.8 C17.7 20.8 18.4 20.2 18.4 19.2 V8.8")
                strokePath("M9.8 20.8 V14.8 H14.2 V20.8")
            },
            filled = icon("LgHomeFilled") {
                fillPath(
                    "M11.3 3.1 C11.7 2.8 12.3 2.8 12.7 3.1 L20.8 9.8 C21.1 10.1 21.2 10.5 21.2 10.9 V19.5 C21.2 20.6 20.4 21.4 19.3 21.4 H4.7 C3.6 21.4 2.8 20.6 2.8 19.5 V10.9 C2.8 10.5 2.9 10.1 3.2 9.8 Z " +
                        "M9.8 21.4 V14.6 H14.2 V21.4 Z",
                    evenOdd = true,
                )
            },
        )
    }

    val Explore: GlassTabIconPair by lazy {
        GlassTabIconPair(
            outlined = icon("LgExploreOutline") {
                strokePath("M12 3.3 A8.7 8.7 0 1 0 12 20.7 A8.7 8.7 0 1 0 12 3.3 Z")
                strokePath("M15.7 8.3 L13.6 13.6 L8.3 15.7 L10.4 10.4 Z")
            },
            filled = icon("LgExploreFilled") {
                fillPath(
                    "M12 3.1 A8.9 8.9 0 1 1 11.99 3.1 Z " +
                        "M16.1 7.9 L13.8 13.8 L7.9 16.1 L10.2 10.2 Z",
                    evenOdd = true,
                )
            },
        )
    }

    val Layers: GlassTabIconPair by lazy {
        GlassTabIconPair(
            outlined = icon("LgLayersOutline") {
                strokePath("M4.8 3.6 H9.2 C10 3.6 10.6 4.2 10.6 5 V9.2 C10.6 10 10 10.6 9.2 10.6 H4.8 C4 10.6 3.4 10 3.4 9.2 V5 C3.4 4.2 4 3.6 4.8 3.6 Z")
                strokePath("M14.8 3.6 H19.2 C20 3.6 20.6 4.2 20.6 5 V9.2 C20.6 10 20 10.6 19.2 10.6 H14.8 C14 10.6 13.4 10 13.4 9.2 V5 C13.4 4.2 14 3.6 14.8 3.6 Z")
                strokePath("M4.8 13.4 H9.2 C10 13.4 10.6 14 10.6 14.8 V19 C10.6 19.8 10 20.4 9.2 20.4 H4.8 C4 20.4 3.4 19.8 3.4 19 V14.8 C3.4 14 4 13.4 4.8 13.4 Z")
                strokePath("M14.8 13.4 H19.2 C20 13.4 20.6 14 20.6 14.8 V19 C20.6 19.8 20 20.4 19.2 20.4 H14.8 C14 20.4 13.4 19.8 13.4 19 V14.8 C13.4 14 14 13.4 14.8 13.4 Z")
            },
            filled = icon("LgLayersFilled") {
                fillPath("M4.8 3.4 H9.4 C10.3 3.4 11 4.1 11 5 V9.4 C11 10.3 10.3 11 9.4 11 H4.8 C3.9 11 3.2 10.3 3.2 9.4 V5 C3.2 4.1 3.9 3.4 4.8 3.4 Z")
                fillPath("M14.6 3.4 H19.2 C20.1 3.4 20.8 4.1 20.8 5 V9.4 C20.8 10.3 20.1 11 19.2 11 H14.6 C13.7 11 13 10.3 13 9.4 V5 C13 4.1 13.7 3.4 14.6 3.4 Z")
                fillPath("M4.8 13 H9.4 C10.3 13 11 13.7 11 14.6 V19 C11 19.9 10.3 20.6 9.4 20.6 H4.8 C3.9 20.6 3.2 19.9 3.2 19 V14.6 C3.2 13.7 3.9 13 4.8 13 Z")
                fillPath("M14.6 13 H19.2 C20.1 13 20.8 13.7 20.8 14.6 V19 C20.8 19.9 20.1 20.6 19.2 20.6 H14.6 C13.7 20.6 13 19.9 13 19 V14.6 C13 13.7 13.7 13 14.6 13 Z")
            },
        )
    }

    val Search: GlassTabIconPair by lazy {
        GlassTabIconPair(
            outlined = icon("LgSearchOutline") {
                strokePath("M10.6 4.1 A6.5 6.5 0 1 0 10.6 17.1 A6.5 6.5 0 1 0 10.6 4.1 Z")
                strokePath("M15.6 15.6 L20.1 20.1")
            },
            filled = icon("LgSearchFilled") {
                fillPath(
                    "M10.6 3.4 A7.2 7.2 0 1 1 10.59 3.4 Z M10.6 5.6 A5 5 0 1 0 10.6 15.6 A5 5 0 1 0 10.6 5.6 Z",
                    evenOdd = true,
                )
                strokePath("M15.6 15.6 L20.2 20.2", width = 2.9f)
            },
        )
    }

    val Profile: GlassTabIconPair by lazy {
        GlassTabIconPair(
            outlined = icon("LgProfileOutline") {
                strokePath("M12 3.9 A3.9 3.9 0 1 0 12 11.7 A3.9 3.9 0 1 0 12 3.9 Z")
                strokePath("M4.4 20.4 C4.4 16 7.7 13.8 12 13.8 C16.3 13.8 19.6 16 19.6 20.4")
            },
            filled = icon("LgProfileFilled") {
                fillPath("M12 3.6 A4.15 4.15 0 1 1 11.99 3.6 Z")
                fillPath("M12 12.9 C7.3 12.9 3.8 15.4 3.8 20.1 C3.8 20.9 4.4 21.4 5.2 21.4 H18.8 C19.6 21.4 20.2 20.9 20.2 20.1 C20.2 15.4 16.7 12.9 12 12.9 Z")
            },
        )
    }

    val Heart: GlassTabIconPair by lazy {
        GlassTabIconPair(
            outlined = icon("LgHeartOutline") {
                strokePath("M12 20.2 L4.6 13.1 C2.1 10.7 2.8 6.5 6 5.2 C8.2 4.3 10.5 5.2 12 7 C13.5 5.2 15.8 4.3 18 5.2 C21.2 6.5 21.9 10.7 19.4 13.1 Z")
            },
            filled = icon("LgHeartFilled") {
                fillPath("M12 20.4 L4.4 13 C1.7 10.3 2.6 5.8 6.2 4.4 C8.6 3.5 10.8 4.5 12 6.2 C13.2 4.5 15.4 3.5 17.8 4.4 C21.4 5.8 22.3 10.3 19.6 13 Z")
            },
        )
    }
}
