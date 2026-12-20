package com.phoneuse.skydive.bubble

/**
 * Where the bubble rests: in one corner of the screen, [x] and [y] away from its edges. The window is anchored there,
 * so it grows toward the middle and the orb keeps its place when something opens beside it. Pixels.
 */
internal data class OrbDock(val onRight: Boolean = true, val onBottom: Boolean = false, val x: Int = 0, val y: Int = 0) {
    fun dragged(dx: Int, dy: Int, width: Int, height: Int, screenWidth: Int, screenHeight: Int) = copy(
        x = (x + if (onRight) -dx else dx).coerceIn(0, (screenWidth - width).coerceAtLeast(0)),
        y = (y + if (onBottom) -dy else dy).coerceIn(0, (screenHeight - height).coerceAtLeast(0)),
    )

    /** The same place on the screen, measured from the nearest corner. The caller then brings [x] to 0. */
    fun dropped(width: Int, height: Int, screenWidth: Int, screenHeight: Int): OrbDock {
        val left = if (onRight) screenWidth - width - x else x
        val top = if (onBottom) screenHeight - height - y else y
        val right = left + width / 2 > screenWidth / 2
        val bottom = top + height / 2 > screenHeight / 2
        return OrbDock(
            right, bottom,
            x = (if (right) screenWidth - width - left else left).coerceAtLeast(0),
            y = (if (bottom) screenHeight - height - top else top).coerceAtLeast(0),
        )
    }

    /** The other half of the screen, off whatever it covers. */
    fun aside(screenHeight: Int) = copy(onBottom = !onBottom, y = screenHeight / 8)
}
