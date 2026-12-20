package com.phoneuse.skydive.overlay

import com.phoneuse.skydive.InkPoint
import kotlin.math.acos
import kotlin.math.hypot

/**
 * How a stroke turns at one of its points: the line stops at [enter], curves around [at] and goes on from [leave].
 * Where the three are the same the corner stays sharp.
 */
internal data class Turn(val enter: InkPoint, val at: InkPoint, val leave: InkPoint)

/** A stroke made ready to draw: hand-drawn curves are smooth, and the corners of boxes slightly round. */
internal data class StrokeOutline(val start: InkPoint, val turns: List<Turn>, val end: InkPoint, val closed: Boolean)

internal object InkGeometry {
    /** Gentler turns belong to a curve, sharper ones are corners. */
    private const val CURVE_DEGREES = 50.0

    /** Sharper still is an arrow head: rounding would blunt it. */
    private const val POINTED_DEGREES = 115.0

    fun outline(points: List<InkPoint>, cornerRadius: Float, minSize: Float): StrokeOutline {
        require(points.isNotEmpty())
        val line = points.filterIndexed { i, p -> i == 0 || p != points[i - 1] }
        if (line.size < 3) return StrokeOutline(line.first(), emptyList(), line.last(), closed = false)
        if (!isClosed(line, minSize)) {
            val turns = (1 until line.lastIndex).map { turn(line[it - 1], line[it], line[it + 1], cornerRadius) }
            return StrokeOutline(line.first(), turns, line.last(), closed = false)
        }
        // The last point only repeats the first one, give or take the hand that drew it.
        val ring = line.dropLast(1)
        val from = mid(ring.last(), ring.first())
        val turns = ring.indices.map { turn(ring[(it + ring.size - 1) % ring.size], ring[it], ring[(it + 1) % ring.size], cornerRadius) }
        return StrokeOutline(from, turns, from, closed = true)
    }

    /** A box or circle around something, not a line that happens to come back. */
    fun isClosed(points: List<InkPoint>, minSize: Float): Boolean {
        if (points.size < 4) return false
        val w = points.maxOf { it.x } - points.minOf { it.x }
        val h = points.maxOf { it.y } - points.minOf { it.y }
        return minOf(w, h) >= minSize && distance(points.first(), points.last()) <= hypot(w, h) * 0.12f
    }

    private fun turn(a: InkPoint, b: InkPoint, c: InkPoint, radius: Float): Turn {
        val before = distance(a, b)
        val after = distance(b, c)
        if (before == 0f || after == 0f) return Turn(b, b, b)
        val cos = ((b.x - a.x) * (c.x - b.x) + (b.y - a.y) * (c.y - b.y)) / (before * after)
        val degrees = Math.toDegrees(acos(cos.coerceIn(-1f, 1f).toDouble()))
        val reach = when {
            degrees > POINTED_DEGREES -> return Turn(b, b, b)
            degrees > CURVE_DEGREES -> radius
            else -> Float.MAX_VALUE
        }
        return Turn(toward(b, a, minOf(reach, before / 2) / before), b, toward(b, c, minOf(reach, after / 2) / after))
    }

    /** Half the opening of an arrow head. */
    private const val HEAD_DEGREES = 36.0

    /**
     * Skydive draws an arrow as a line and then its head: a short "^" (or one stroke per side) at the line's end.
     * What it draws is lopsided and seldom follows the line, so a head found at the end of [shaft] comes back as a
     * neat one, [wing] long on each side and pointing the way the line goes. Anything else is null and is drawn as it is.
     */
    fun arrowHead(shaft: List<InkPoint>, head: List<InkPoint>, wing: Float): List<InkPoint>? {
        val line = shaft.filterIndexed { i, p -> i == 0 || p != shaft[i - 1] }
        if (line.size < 2 || head.size !in 2..3) return null
        val end = line.last()
        val length = line.zipWithNext().sumOf { (a, b) -> distance(a, b).toDouble() }.toFloat()
        // The point of the head is the one nearest the line's end; for a "^" it is the middle one.
        val tip = if (head.size == 3) head[1] else head.minBy { distance(it, end) }
        val wings = head.filter { it !== tip }
        val reach = wings.maxOf { distance(it, tip) }
        if (reach == 0f || reach > length * 0.6f || distance(tip, end) > maxOf(reach, wing) * 0.9f) return null
        // The way the drawn line arrives: its last stretch, which the smoothing keeps straight. A stub at the very end
        // (a wobble of the hand) is looked past.
        val back = pointBack(line, maxOf(distance(line[line.lastIndex - 1], end), minOf(length / 4, wing)))
        val run = distance(back, end).takeIf { it > 0f } ?: return null
        val dx = (end.x - back.x) / run
        val dy = (end.y - back.y) / run
        fun side(sign: Int): InkPoint {
            val a = Math.toRadians(180.0 + sign * HEAD_DEGREES)
            val c = kotlin.math.cos(a).toFloat()
            val s = kotlin.math.sin(a).toFloat()
            return InkPoint(end.x + (dx * c - dy * s) * wing, end.y + (dx * s + dy * c) * wing)
        }
        if (head.size == 3) return listOf(side(1), end, side(-1))
        // One side only: keep it on the side it was drawn.
        val w = wings.single()
        val cross = dx * (w.y - tip.y) - dy * (w.x - tip.x)
        return listOf(end, side(if (cross < 0) 1 else -1))
    }

    /** The point [distance] back along [line] from its end. */
    private fun pointBack(line: List<InkPoint>, distance: Float): InkPoint {
        var left = distance
        for (i in line.lastIndex downTo 1) {
            val a = line[i - 1]
            val b = line[i]
            val d = distance(a, b)
            if (d >= left) return toward(b, a, left / d)
            left -= d
        }
        return line.first()
    }

    private fun toward(from: InkPoint, to: InkPoint, part: Float) = InkPoint(from.x + (to.x - from.x) * part, from.y + (to.y - from.y) * part)

    private fun mid(a: InkPoint, b: InkPoint) = toward(a, b, 0.5f)

    fun distance(a: InkPoint, b: InkPoint) = hypot(a.x - b.x, a.y - b.y)

    /** Whether an eraser [reach] wide on each side, moved along [points], passes over [box]. */
    fun sweeps(points: List<InkPoint>, reach: Float, box: Box): Boolean {
        fun over(p: InkPoint) = p.x >= box.left - reach && p.x <= box.right + reach && p.y >= box.top - reach && p.y <= box.bottom + reach
        if (points.size == 1) return over(points.first())
        return points.zipWithNext().any { (a, b) ->
            val steps = (distance(a, b) / reach.coerceAtLeast(1f)).toInt().coerceIn(1, 400)
            (0..steps).any { over(toward(a, b, it / steps.toFloat())) }
        }
    }
}

/** A rectangle in screen pixels (android.graphics.Rect does nothing in unit tests). */
internal data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top

    fun intersects(o: Box) = left < o.right && o.left < right && top < o.bottom && o.top < bottom

    fun contains(o: Box) = o.left >= left && o.right <= right && o.top >= top && o.bottom <= bottom

    fun contains(p: InkPoint) = p.x >= left && p.x <= right && p.y >= top && p.y <= bottom

    /** The point of this box nearest to [p]. */
    fun nearest(p: InkPoint) = InkPoint(p.x.coerceIn(left.toFloat(), right.toFloat()), p.y.coerceIn(top.toFloat(), bottom.toFloat()))
}
