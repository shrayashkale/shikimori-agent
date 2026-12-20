// Ported from freefall (https://github.com/colonelpanic8/freefall, 96edb63), MIT, Copyright (c) 2026 Ivan Malison.
// See app/src/main/java/com/phoneuse/skydive/LICENSE-freefall.
package com.phoneuse.skydive

import java.nio.ByteBuffer
import kotlin.math.abs

/** Row prefix sums of contrasting edges to place overlay labels over quiet screen regions. */
internal class ScreenDetail(
    private val display: SkydiveDisplay,
    luma: ByteBuffer,
    stride: Int,
) {
    private val columns = display.width / STEP
    private val rows = display.height / STEP
    private val edges = ShortArray((columns + 1) * rows)

    init {
        val above = IntArray(columns)
        for (row in 0 until rows) {
            var previous = 0
            var count = 0
            var offset = luma.position() + (row * STEP + STEP / 2) * stride + STEP / 2
            for (column in 0 until columns) {
                val value = luma.get(offset).toInt() and 255
                if ((column > 0 && abs(value - previous) >= CONTRAST) ||
                    (row > 0 && abs(value - above[column]) >= CONTRAST)
                ) {
                    count++
                }
                edges[row * (columns + 1) + column + 1] = count.toShort()
                above[column] = value
                previous = value
                offset += STEP
            }
        }
    }

    /** Bounds are in physical display pixels, with exclusive right and bottom edges. */
    fun count(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): Int {
        val d = display
        fun column(x: Int) = (d.videoX(x.coerceIn(0, d.screenWidth).toFloat()) / STEP).toInt().coerceIn(0, columns)
        fun row(y: Int) = (d.videoY(y.coerceIn(0, d.screenHeight).toFloat()) / STEP).toInt().coerceIn(0, rows)
        val x0 = column(left)
        val x1 = maxOf(x0, column(right) + if (right > left) 1 else 0).coerceAtMost(columns)
        val y0 = row(top)
        val y1 = maxOf(y0, row(bottom) + if (bottom > top) 1 else 0).coerceAtMost(rows)
        var total = 0
        for (row in y0 until y1) {
            val start = row * (columns + 1)
            total += edges[start + x1] - edges[start + x0]
        }
        return total
    }

    private companion object {
        const val STEP = 4
        const val CONTRAST = 32
    }
}
