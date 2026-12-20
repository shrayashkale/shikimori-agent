package com.phoneuse.skydive.overlay

import com.phoneuse.skydive.InkPoint
import kotlin.math.abs
import kotlin.math.roundToInt

/** Finds the place for a callout: beside the spot it is about, never on it, over a quiet part of the app. */
internal object CalloutPlacement {
    /**
     * @param room the part of the screen a callout may use
     * @param taken what it must not cover: other callouts and the bubble
     * @param drawn the lines on the screen: words should not hide what they are about
     * @param busyness how much detail the app shows in a box; 0 is an even surface
     */
    fun place(anchor: InkPoint, width: Int, height: Int, gap: Int, room: Box, taken: List<Box>, within: Box? = null, drawn: List<List<InkPoint>> = emptyList(), busyness: (Box) -> Int = { 0 }): Box {
        if (within != null && width <= within.width && height <= within.height) {
            return at((within.left + within.right - width) / 2, (within.top + within.bottom - height) / 2, width, height, room)
        }
        val x = anchor.x.roundToInt()
        val y = anchor.y.roundToInt()
        val middle = x - width / 2
        val starts = buildList {
            for (far in 1..6) {
                val d = gap * far
                // Above first: a finger or the keyboard is usually below.
                add(middle to y - d - height)
                add(middle to y + d)
                add(x + d to y - height / 2)
                add(x - d - width to y - height / 2)
            }
        }.map { (l, t) -> at(l, t, width, height, room) }
        fun hides(line: List<InkPoint>, box: Box) = InkGeometry.sweeps(line, gap / 4f, box) || InkGeometry.isClosed(line, gap.toFloat()) && InkScene.box(line).intersects(box)

        // The line from the spot to the words should not cross the shape either.
        fun crosses(line: List<InkPoint>, box: Box): Boolean {
            val to = box.nearest(anchor)
            return InkGeometry.isClosed(line, gap.toFloat()) && InkScene.box(line).contains(InkPoint((anchor.x + to.x) / 2, (anchor.y + to.y) / 2))
        }
        val area = (width * height / 1000).coerceAtLeast(1)
        return starts.withIndex().minBy { (i, box) ->
            val covers = taken.count(box::intersects) * 1_000_000
            val over = (if (box.contains(anchor)) 100_000 else 0) + drawn.count { hides(it, box) } * 400 + drawn.count { crosses(it, box) } * 200
            val far = abs(box.left + width / 2 - x) / gap + abs(box.top + height / 2 - y) / gap
            covers + over + busyness(box) * 10 / area + far * 8 + i
        }.value
    }

    private fun at(left: Int, top: Int, width: Int, height: Int, room: Box): Box {
        val l = left.coerceIn(room.left, maxOf(room.left, room.right - width))
        val t = top.coerceIn(room.top, maxOf(room.top, room.bottom - height))
        return Box(l, t, l + width, t + height)
    }
}
