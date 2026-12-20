package com.phoneuse.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The app's line icons (24×24, round caps and joins). Tint them with `Icon(tint = …)`. */
object PuIcons {
    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z"

    private fun rect(x: Float, y: Float, w: Float, h: Float, rx: Float) =
        "M${x + rx} ${y}h${w - 2 * rx}a$rx $rx 0 0 1 $rx ${rx}v${h - 2 * rx}a$rx $rx 0 0 1 ${-rx} ${rx}" +
            "h${-(w - 2 * rx)}a$rx $rx 0 0 1 ${-rx} ${-rx}v${-(h - 2 * rx)}a$rx $rx 0 0 1 $rx ${-rx}Z"

    private fun stroke(name: String, width: Float, vararg paths: String): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in paths) {
            b.addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    /** Filled shapes for the selected tab; overlapping subpaths cut holes. */
    private fun filled(name: String, vararg paths: String, width: Float = 1.9f, strokes: List<String> = emptyList()): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in paths) b.addPath(addPathNodes(d), fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd, stroke = SolidColor(Color.Black).takeIf { width > 0f }, strokeLineWidth = width, strokeLineJoin = StrokeJoin.Round)
        for (d in strokes) b.addPath(addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        return b.build()
    }

    private const val CHAT = "M12 4c-4.7 0-8.5 3.2-8.5 7.3 0 2.2 1.1 4.1 2.8 5.5l-.6 3.2 3.5-1.7c.9.2 1.8.3 2.8.3 4.7 0 8.5-3.2 8.5-7.3S16.700 4 12 4z"
    private const val SPARK = "M12 3.500c.7 4.600 3.900 7.800 8.500 8.500-4.600.7-7.800 3.900-8.500 8.500-.7-4.600-3.900-7.800-8.500-8.500 4.600-.7 7.800-3.900 8.500-8.500z"
    private const val PERSON = "M4.500 20c.6-3.600 3.700-5.800 7.500-5.800s6.900 2.200 7.500 5.800z"
    val Chat by lazy { stroke("chat", 1.9f, CHAT) }
    val ChatFilled by lazy { filled("chatFilled", CHAT) }
    /** Counter-clockwise arrow round a clock hand: past conversations. */
    val History by lazy { stroke("history", 1.9f, "M4.200 12a7.800 7.800 0 1 0 2.300-5.500L4 9", "M4 4.500V9h4.500", "M12 8v4.200l2.800 1.800") }
    /** Four corners round a dot: Skydive looking at the screen. */
    val Scan by lazy { stroke("scan", 1.9f, "M4 8.500V6.500a2.500 2.500 0 0 1 2.500-2.500h2", "M15.500 4h2a2.500 2.500 0 0 1 2.500 2.500v2", "M20 15.500v2a2.500 2.500 0 0 1-2.500 2.500h-2", "M8.500 20h-2A2.500 2.500 0 0 1 4 17.500v-2", circle(12f, 12f, 2.6f)) }
    val Clock by lazy { stroke("clock", 1.9f, circle(12f, 12f, 8.5f), "M12 7.300V12l3.200 2") }
    val ClockFilled by lazy { filled("clockFilled", circle(12f, 12f, 9.4f) + "M11 6.600h2v4.800l3.200 1.950-1.050 1.700-4.150-2.550z", width = 0f) }
    val Spark by lazy { stroke("spark", 1.9f, SPARK) }
    val SparkFilled by lazy { filled("sparkFilled", SPARK) }
    val Person by lazy { stroke("person", 1.9f, circle(12f, 8f, 4f), PERSON) }
    val PersonFilled by lazy { filled("personFilled", circle(12f, 8f, 4f), PERSON) }
    val Compose by lazy { stroke("compose", 2f, "M12 4.500H7a3 3 0 0 0-3 3V17a3 3 0 0 0 3 3h9.500a3 3 0 0 0 3-3v-5", "M18.800 3.700a1.700 1.700 0 0 1 2.400 2.400L13.500 13.800l-3.200.8.8-3.200z") }
    val Plug by lazy { stroke("plug", 1.9f, "M9 3v5M15 3v5M6.500 8h11v3.500a5.500 5.500 0 0 1-11 0zM12 17v4") }
    val Bell by lazy { stroke("bell", 1.9f, "M6 10a6 6 0 0 1 12 0c0 5 2 6.500 2 6.500H4S6 15 6 10zM10 19.700a2.200 2.200 0 0 0 4 0") }
    val Pin by lazy { stroke("pin", 1.9f, "M12 21s7-6.200 7-11.300A7 7 0 0 0 5 9.700C5 14.800 12 21 12 21z", circle(12f, 9.700f, 2.500f)) }
    val Cube by lazy { stroke("cube", 1.9f, "M12 3l8 4.500v9L12 21l-8-4.500v-9zM4 7.500l8 4.500 8-4.500M12 12v9") }
    val Chart by lazy { stroke("chart", 2f, "M5 20v-7M12 20V4M19 20v-10") }
    val Hand by lazy { stroke("hand", 1.9f, "M8 12V5.500a1.500 1.500 0 0 1 3 0V11M11 10.500V4a1.500 1.500 0 0 1 3 0v7M14 11V5.500a1.500 1.500 0 0 1 3 0V14c0 4-2.300 7-6 7-3 0-4.500-1.500-6-4.500l-1.600-3a1.500 1.500 0 0 1 2.600-1.500L8 14") }
    val Sun by lazy { stroke("sun", 1.9f, circle(12f, 12f, 4f), "M12 2.500v2M12 19.500v2M2.500 12h2M19.500 12h2M5.300 5.300l1.400 1.400M17.300 17.300l1.400 1.400M18.700 5.300l-1.400 1.400M6.700 17.300l-1.400 1.400") }
    val Info by lazy { stroke("info", 1.9f, circle(12f, 12f, 9f), "M12 11v5.500M12 7.700h.01") }
    val Globe by lazy { stroke("globe", 1.9f, circle(12f, 12f, 8.5f), "M3.500 12h17M12 3.500c5 4.800 5 12.200 0 17c-5-4.800-5-12.200 0-17z") }
    val Truck by lazy { stroke("truck", 1.9f, "M3 6.500h11v10H3zM14 10h4l3 3v3.500h-7z", circle(7f, 17.500f, 1.800f), circle(17f, 17.500f, 1.800f)) }
    val SwapVertical by lazy { stroke("swapVertical", 2f, "M8 4v16M8 4 4.500 7.500M8 4l3.500 3.500M16 20V4M16 20l-3.500-3.500M16 20l3.500-3.500") }

    val Menu by lazy { stroke("menu", 2f, "M4 8.5h16M4 15.500h10") }
    val Plus by lazy { stroke("plus", 2f, "M12 5v14M5 12h14") }
    val Lines by lazy { stroke("lines", 2.2f, "M4 6h16M4 12h10M4 18h7") }
    val ChevronDown by lazy { stroke("down", 2.2f, "m6 9 6 6 6-6") }
    val ChevronUp by lazy { stroke("up", 2f, "m6 15 6-6 6 6") }
    val ChevronRight by lazy { stroke("right", 2f, "m9 6 6 6-6 6") }
    val Back by lazy { stroke("back", 2.2f, "M19.500 12H5M11 5.500 4.500 12l6.500 6.500") }
    val Check by lazy { stroke("check", 2.2f, "m5 12 5 5 9-10") }
    /** An empty thin ring: something optional, not turned on. */
    val Ring by lazy { stroke("ring", 1.5f, circle(12f, 12f, 7.5f)) }
    val Alert by lazy { stroke("alert", 2.2f, "M12 7v6M12 17h.01") }
    val MicOff by lazy { stroke("micOff", 2f, "M3 3l18 18M9 5a3 3 0 0 1 6 1v5M9 9v2a3 3 0 0 0 4 2.8M5.5 11a6.5 6.5 0 0 0 11 4.7M18.5 11v1M12 18v3") }
    val Mic by lazy { stroke("mic", 2f, rect(9f, 3f, 6f, 11f, 3f), "M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21") }
    val Send by lazy { stroke("send", 2.4f, "M12 19V5M5.5 11.5 12 5l6.5 6.5") }
    val Step by lazy { stroke("step", 2f, "M5 12h14M13 6l6 6-6 6") }
    val Search by lazy { stroke("search", 2f, circle(11f, 11f, 6f), "m20 20-4-4") }
    val Route by lazy {
        stroke("route", 2.2f, circle(6f, 18f, 2.2f), circle(18f, 6f, 2.2f), "M8.2 18H15a3 3 0 0 0 0-6H9a3 3 0 0 1 0-6h6.8")
    }
    val Photo by lazy { stroke("photo", 2.2f, rect(3.5f, 4.5f, 17f, 15f, 2.5f), "m3.5 16 5-4.5 4 3.5 3-2.5 5 4") }
    val Calendar by lazy { stroke("calendar", 2.2f, rect(3.5f, 5f, 17f, 15f, 2.5f), "M3.5 10h17M8 3v4M16 3v4") }
    val Folder by lazy {
        stroke("folder", 2.2f, "M3.5 7.5a2 2 0 0 1 2-2h4l2 2.5h7a2 2 0 0 1 2 2v7.5a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z")
    }
    val Question by lazy {
        stroke("question", 1.9f, circle(12f, 12f, 9f), "M9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .9-1 1.6M12 17h.01")
    }
    val Lock by lazy { stroke("lock", 1.9f, rect(5f, 11f, 14f, 10f, 2f), "M8 11V7a4 4 0 0 1 8 0v4") }
    val Plane by lazy { stroke("plane", 1.9f, "M21 3 10 14M21 3l-7 18-4-7-7-4z") }
    val Trash by lazy {
        stroke("trash", 1.9f, "M4 7h16M10 11v6M14 11v6M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12M9 7V4h6v3")
    }
    val Card by lazy { stroke("card", 1.9f, rect(2.5f, 5f, 19f, 14f, 2.5f), "M2.5 10h19M6.5 15h4") }
    val Shield by lazy { stroke("shield", 1.9f, "M12 3 5 6v5c0 4.5 3 8.5 7 10 4-1.5 7-5.5 7-10V6z") }
    val Copy by lazy { stroke("copy", 2f, rect(9f, 9f, 11f, 11f, 2f), "M5 15V6a2 2 0 0 1 2-2h8") }
    val Phone by lazy {
        stroke("phone", 2.1f, "M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2z")
    }
    val Expand by lazy { stroke("expand", 2.2f, "M14 4h6v6M10 20H4v-6M20 4l-7 7M4 20l7-7") }
    val Close by lazy { stroke("close", 2.2f, "M6 6l12 12M18 6 6 18") }

    // Attach sheet (ChatPhoto board).
    val Camera by lazy { stroke("camera", 2.1f, "M4 8h3l2-3h6l2 3h3v11H4z", circle(12f, 13f, 3.5f)) }
    val Screen by lazy { stroke("screen", 2.1f, rect(6.5f, 2.5f, 11f, 19f, 2.5f), "M10.5 18.5h3") }
    val File by lazy { stroke("file", 2.1f, "M6 3h8l4 4v14H6z", "M14 3v4h4") }
    val Gear by lazy {
        stroke(
            "gear", 1.8f, circle(12f, 12f, 3f),
            "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21" +
                "a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 " +
                ".3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 " +
                "2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 " +
                "1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
        )
    }

    /** Filled lightning bolt (fast mode). */
    val Bolt by lazy {
        ImageVector.Builder("bolt", 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = addPathNodes("M13 2 4 14h7l-1 8 9-12h-7z"), fill = SolidColor(Color.Black))
            .build()
    }

    /** Filled "⋯" (more actions). */
    val More by lazy {
        ImageVector.Builder("more", 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = addPathNodes(circle(5f, 12f, 1.8f) + circle(12f, 12f, 1.8f) + circle(19f, 12f, 1.8f)), fill = SolidColor(Color.Black))
            .build()
    }
}
