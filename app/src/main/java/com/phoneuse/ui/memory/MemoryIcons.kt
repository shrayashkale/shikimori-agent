package com.phoneuse.ui.memory

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Icons of the memory screen, drawn like [com.phoneuse.ui.theme.PuIcons] (24×24, 1.9 strokes, round caps and
 * joins). [Outline] and [Filled] are the memory tab: a bookmark (something kept) with a small spark in it (kept
 * by the assistant). In [Filled] the spark is cut out of the solid bookmark.
 */
object MemoryIcons {
    private const val W = 1.9f

    /** The bookmark: rounded top, a notch at the bottom. */
    private const val BOOKMARK =
        "M7.2 3.5h9.6a2.2 2.2 0 0 1 2.2 2.2v13.9a.9.9 0 0 1-1.42.73L12 16.6l-5.58 3.73A.9.9 0 0 1 5 19.6V5.7a2.2 2.2 0 0 1 2.2-2.2z"

    /** The same bookmark grown by half a stroke, so the filled tab icon has the outline's size. */
    private const val BOOKMARK_SOLID =
        "M7.2 2.55h9.6a3.15 3.15 0 0 1 3.15 3.15v13.9a1.85 1.85 0 0 1-2.9 1.52L12 17.75l-5.05 3.37A1.85 1.85 0 0 1 4.05 19.6V5.7a3.15 3.15 0 0 1 3.15-3.15z"

    /** A four-point spark centred at (12, 9.9) with radius [r]. */
    private fun spark(r: Float): String {
        val k = r * 0.16f
        val cx = 12f
        val cy = 9.9f
        return "M$cx ${cy - r}" +
            "C${cx + k} ${cy - k} ${cx + k} ${cy - k} ${cx + r} $cy" +
            "C${cx + k} ${cy + k} ${cx + k} ${cy + k} $cx ${cy + r}" +
            "C${cx - k} ${cy + k} ${cx - k} ${cy + k} ${cx - r} $cy" +
            "C${cx - k} ${cy - k} ${cx - k} ${cy - k} $cx ${cy - r}Z"
    }

    private fun stroke(name: String, vararg paths: String, fills: List<String> = emptyList()): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in paths) {
            b.addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = W,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        for (d in fills) b.addPath(addPathNodes(d), fill = SolidColor(Color.Black))
        return b.build()
    }

    /** The memory tab, not selected. */
    val Outline: ImageVector by lazy { stroke("memory", BOOKMARK, fills = listOf(spark(3.4f))) }

    /** The memory tab, selected: a solid bookmark with the spark cut out. */
    val Filled: ImageVector by lazy {
        ImageVector.Builder("memoryFilled", 24.dp, 24.dp, 24f, 24f)
            .addPath(addPathNodes(BOOKMARK_SOLID + spark(3.6f)), fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd)
            .build()
    }

    /** Two people: memories about other people. */
    val People: ImageVector by lazy {
        stroke(
            "people",
            "M6.2 8.6a3.3 3.3 0 1 0 6.6 0a3.3 3.3 0 1 0-6.6 0z",
            "M3.5 19.5c.5-3.1 3-5.1 6-5.1s5.5 2 6 5.1",
            "M15.4 5.4a3.2 3.2 0 0 1 0 6.3",
            "M17.7 14.6c1.6.6 2.6 2.2 2.8 4.9",
        )
    }

    /** Two arrows round a loop: habits and preferences. */
    val Repeat: ImageVector by lazy {
        stroke(
            "repeat",
            "M4 11.5V10a3.5 3.5 0 0 1 3.5-3.5H19",
            "M16 3.5l3 3-3 3",
            "M20 12.5V14a3.5 3.5 0 0 1-3.5 3.5H5",
            "M8 20.5l-3-3 3-3",
        )
    }
}
