package com.phoneuse.skydive.overlay

/**
 * One pen. Skydive names a colour for every mark, and drawing each in its own made the screen look like a chart;
 * a person marking a screen uses one pen. Red is kept, because there it means "not this".
 */
internal object InkColors {
    /** Near-black ink, as a pen on paper; a white edge keeps it readable on dark screens. */
    const val PEN = 0xFF161719.toInt()
    const val RED = 0xFFF0383B.toInt()

    fun of(name: String): Int = if (name.trim().lowercase() in REDS) RED else PEN

    private val REDS = setOf("red", "#ff0000", "#f00")
}
