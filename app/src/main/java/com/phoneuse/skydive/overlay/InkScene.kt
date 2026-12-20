package com.phoneuse.skydive.overlay

import com.phoneuse.skydive.InkPoint
import com.phoneuse.skydive.SkydiveDisplay
import com.phoneuse.skydive.SkydiveInk

/** One thing on the drawing layer, in screen pixels. Drawn in order of [id], because an eraser only clears what came before. */
internal sealed interface InkItem {
    val id: Long

    data class Stroke(override val id: Long, val points: List<InkPoint>, val width: Float, val color: Int, val erase: Boolean = false) : InkItem

    /** Words about one spot: at [anchor], or in the middle of the shape that is drawn around them ([within]). */
    data class Callout(override val id: Long, val anchor: InkPoint, val text: String, val color: Int, val within: Box? = null) : InkItem
}

/** What Skydive has drawn since the last clear. */
internal data class InkScene(val items: List<InkItem> = emptyList(), private val nextId: Long = 0) {
    val strokes get() = items.filterIsInstance<InkItem.Stroke>()
    val callouts get() = items.filterIsInstance<InkItem.Callout>()
    val isEmpty get() = items.isEmpty()

    /**
     * This scene with [mark] on it. [boxes] are where the callouts ended up on the screen, which is what an eraser
     * has to hit. [minWidth] keeps thin pens visible.
     */
    fun add(mark: SkydiveInk.Mark, display: SkydiveDisplay, minWidth: Float, boxes: Map<Long, Box> = emptyMap()): InkScene {
        val sx = display.scaleX
        val points = mark.points.map { InkPoint(display.screenX(it.x), display.screenY(it.y)) }
        val color = InkColors.of(mark.color)
        if (mark.label != null) {
            val at = points.first()
            val within = strokes.lastOrNull { !it.erase && InkGeometry.isClosed(it.points, minWidth * 8) && box(it.points).contains(at) }?.let { box(it.points) }
            // Writing at the same spot again replaces what was there.
            return with(items.filterNot { it is InkItem.Callout && it.anchor == at }, InkItem.Callout(nextId, at, mark.label, color, within))
        }
        val width = (mark.size * sx).coerceAtLeast(minWidth)
        val shaft = (items.lastOrNull() as? InkItem.Stroke)?.takeUnless { it.erase || mark.erase || InkGeometry.isClosed(it.points, minWidth * 8) }
        val drawn = shaft?.let { InkGeometry.arrowHead(it.points, points, maxOf(minWidth * HEAD_WINGS, width * 6f)) } ?: points
        val kept = if (mark.erase) {
            items.filterNot { it is InkItem.Callout && InkGeometry.sweeps(points, width / 2, boxes[it.id] ?: around(it.anchor)) }
        } else {
            items
        }
        // An eraser over nothing needs no layer of its own.
        if (mark.erase && kept.none { it is InkItem.Stroke }) return copy(items = kept)
        return with(kept, InkItem.Stroke(nextId, drawn, width, color, mark.erase))
    }

    private fun with(items: List<InkItem>, item: InkItem) = InkScene(items + item, nextId + 1)

    /** Ids go on, so a drawing made after a clear never takes over the animation of an old one. */
    fun cleared() = InkScene(nextId = nextId)

    private fun around(p: InkPoint) = Box(p.x.toInt(), p.y.toInt(), p.x.toInt() + 1, p.y.toInt() + 1)

    companion object {
        /** An arrow head's sides, in thinnest pens: about 24 dp. */
        private const val HEAD_WINGS = 8f

        fun box(points: List<InkPoint>) =
            Box(points.minOf { it.x }.toInt(), points.minOf { it.y }.toInt(), points.maxOf { it.x }.toInt(), points.maxOf { it.y }.toInt())
    }
}
