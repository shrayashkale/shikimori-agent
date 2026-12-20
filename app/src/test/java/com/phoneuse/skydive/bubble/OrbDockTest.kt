package com.phoneuse.skydive.bubble

import org.junit.Assert.assertEquals
import org.junit.Test

class OrbDockTest {
    private val w = 1000
    private val h = 2000

    @Test
    fun `dragging follows the finger from every corner`() {
        for (right in listOf(true, false)) for (bottom in listOf(true, false)) {
            val from = OrbDock(right, bottom, 300, 300)
            val to = from.dragged(50, 70, 100, 100, w, h)
            assertEquals(left(from) + 50, left(to))
            assertEquals(top(from) + 70, top(to))
        }
    }

    @Test
    fun `dropping changes the corner but not the place`() {
        val at = OrbDock(onRight = true, onBottom = false, x = 800, y = 1500)
        val dropped = at.dropped(100, 100, w, h)
        assertEquals(OrbDock(onRight = false, onBottom = true, x = 100, y = 400), dropped)
        assertEquals(left(at), left(dropped))
        assertEquals(top(at), top(dropped))
    }

    @Test
    fun `it stays on the screen`() = assertEquals(OrbDock(x = 0, y = 1900), OrbDock().dragged(500, 9000, 100, 100, w, h))

    private fun left(d: OrbDock) = if (d.onRight) w - 100 - d.x else d.x
    private fun top(d: OrbDock) = if (d.onBottom) h - 100 - d.y else d.y
}
