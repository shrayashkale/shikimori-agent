package com.phoneuse.skydive.overlay

import com.phoneuse.skydive.InkPoint
import com.phoneuse.skydive.SkydiveDisplay
import com.phoneuse.skydive.SkydiveInk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InkTest {
    private val display = SkydiveDisplay(500, 1000, 1000, 2000)
    private val room = Box(0, 0, 1000, 2000)
    private fun points(vararg p: Pair<Int, Int>) = p.map { (x, y) -> InkPoint(x.toFloat(), y.toFloat()) }
    private fun mark(vararg p: Pair<Int, Int>, label: String? = null, erase: Boolean = false, size: Float = 4f) =
        SkydiveInk.Mark(points(*p), size, "primary", label, erase)

    private val square = arrayOf(100 to 100, 300 to 100, 300 to 300, 100 to 300, 100 to 100)

    @Test
    fun `a box closes and keeps straight sides with round corners`() {
        val o = InkGeometry.outline(points(*square), 10f, 20f)
        assertTrue(o.closed)
        assertEquals(4, o.turns.size)
        val corner = o.turns.first { it.at == InkPoint(300f, 100f) }
        assertEquals(InkPoint(290f, 100f), corner.enter)
        assertEquals(InkPoint(300f, 110f), corner.leave)
    }

    @Test
    fun `an arrow head stays sharp and open`() {
        val o = InkGeometry.outline(points(90 to 130, 100 to 100, 110 to 130), 10f, 20f)
        assertFalse(o.closed)
        assertEquals(o.turns.single().enter, o.turns.single().leave)
    }

    @Test
    fun `a lopsided head at the end of a line becomes a neat one along the line`() {
        // The offline check's arrow: a line going up and to the left, then a head that leans the wrong way.
        val scene = InkScene()
            .add(mark(330 to 730, 260 to 670, 220 to 570), display, 3f)
            .add(mark(198 to 598, 220 to 570, 248 to 592), display, 3f)
        val head = scene.strokes.last().points
        val tip = InkPoint(440f, 1140f)
        assertEquals(tip, head[1])
        val left = InkGeometry.distance(head[0], tip)
        val right = InkGeometry.distance(head[2], tip)
        assertEquals(left, right, 0.01f)
        // Both sides fall back from the tip, mirrored about the way the line arrives (down-right to up-left).
        val shaft = scene.strokes.first().points
        val dx = shaft[2].x - shaft[1].x
        val dy = shaft[2].y - shaft[1].y
        fun along(p: InkPoint) = (p.x - tip.x) * dx + (p.y - tip.y) * dy
        assertTrue(along(head[0]) < 0 && along(head[2]) < 0)
        assertEquals(along(head[0]), along(head[2]), 1f)
    }

    @Test
    fun `a stroke away from a line's end, or after a box, is drawn as it is`() {
        val far = InkScene().add(mark(0 to 500, 100 to 400), display, 3f).add(mark(300 to 330, 320 to 300, 340 to 330), display, 3f)
        assertEquals(points(600 to 660, 640 to 600, 680 to 660), far.strokes.last().points)
        val afterBox = InkScene().add(mark(*square), display, 3f).add(mark(90 to 115, 100 to 100, 110 to 115), display, 3f)
        assertEquals(points(180 to 230, 200 to 200, 220 to 230), afterBox.strokes.last().points)
    }

    @Test
    fun `marks on a turned screen land where the screen is in the video`() {
        val turned = SkydiveDisplay(500, 1000, 1000, 2000).fitting(2000, 1000)
        val scene = InkScene().add(mark(250 to 500, 0 to 375), turned, 3f)
        assertEquals(points(1000 to 500, 0 to 0), scene.strokes.single().points)
    }

    @Test
    fun `a dot and a repeated point can be drawn`() {
        assertTrue(InkGeometry.outline(points(5 to 5), 10f, 20f).turns.isEmpty())
        assertTrue(InkGeometry.outline(points(5 to 5, 5 to 5, 9 to 9), 10f, 20f).turns.isEmpty())
    }

    @Test
    fun `marks are scaled to the screen and thin pens stay visible`() {
        val stroke = InkScene().add(mark(10 to 20, 30 to 40, size = 1f), display, 9f).strokes.single()
        assertEquals(points(20 to 40, 60 to 80), stroke.points)
        assertEquals(9f, stroke.width)
    }

    @Test
    fun `words inside a box belong to it and the same spot is rewritten`() {
        val scene = InkScene().add(mark(*square), display, 3f).add(mark(200 to 200, label = "하나"), display, 3f).add(mark(200 to 200, label = "둘"), display, 3f)
        assertEquals("둘", scene.callouts.single().text)
        assertEquals(Box(200, 200, 600, 600), scene.callouts.single().within)
    }

    @Test
    fun `the eraser takes the words it passes over and leaves the others`() {
        val scene = InkScene().add(mark(100 to 100, label = "지울 것"), display, 3f).add(mark(400 to 900, label = "남는 것"), display, 3f)
        val first = scene.callouts.first()
        val erased = scene.add(mark(50 to 300, 250 to 300, erase = true, size = 20f), display, 3f, mapOf(first.id to Box(200, 580, 400, 640)))
        assertEquals(listOf("남는 것"), erased.callouts.map { it.text })
        assertTrue(erased.strokes.isEmpty())
    }

    @Test
    fun `ids never repeat after a clear`() {
        val scene = InkScene().add(mark(1 to 1, 2 to 2), display, 3f)
        assertTrue(scene.cleared().add(mark(1 to 1, 2 to 2), display, 3f).items.single().id > scene.items.single().id)
    }

    @Test
    fun `a callout sits beside its spot, off what is taken and inside the screen`() {
        val anchor = InkPoint(500f, 1000f)
        val above = CalloutPlacement.place(anchor, 200, 60, 40, room, emptyList())
        assertEquals(Box(400, 900, 600, 960), above)
        val next = CalloutPlacement.place(anchor, 200, 60, 40, room, listOf(above))
        assertFalse(next.intersects(above))
        val corner = CalloutPlacement.place(InkPoint(0f, 0f), 200, 60, 40, room, emptyList())
        assertTrue(room.contains(corner))
        assertFalse(corner.contains(InkPoint(0f, 0f)))
    }

    @Test
    fun `a callout prefers a quiet part of the app`() {
        val busy = Box(300, 800, 700, 990)
        val at = CalloutPlacement.place(InkPoint(500f, 1000f), 200, 60, 40, room, emptyList()) { if (it.intersects(busy)) 5_000 else 0 }
        assertFalse(at.intersects(busy))
    }

    @Test
    fun `a callout on the edge of a shape stays out of the shape`() {
        val shape = points(300 to 1000, 700 to 1000, 700 to 1200, 300 to 1200, 300 to 1000)
        val at = CalloutPlacement.place(InkPoint(600f, 1000f), 200, 60, 40, room, emptyList(), drawn = listOf(shape)) { if (it.top < 1000) 50 else 0 }
        assertFalse(at.intersects(InkScene.box(shape)))
    }

    @Test
    fun `words that fit go into the middle of their shape`() =
        assertEquals(Box(400, 470, 600, 530), CalloutPlacement.place(InkPoint(350f, 450f), 200, 60, 40, room, emptyList(), within = Box(300, 400, 700, 600)))

    @Test
    fun `every mark is drawn with one pen, and red stays red`() {
        assertEquals(InkColors.PEN, InkColors.of("#102030"))
        assertEquals(InkColors.PEN, InkColors.of("green"))
        assertEquals(InkColors.PEN, InkColors.of("chartreuse"))
        assertEquals(InkColors.RED, InkColors.of(" Red "))
    }
}
