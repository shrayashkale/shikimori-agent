package com.phoneuse.agent

import com.phoneuse.model.ToolSpec
import com.phoneuse.screen.CoordinateFormat
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/*
 * The screen tools' specs. Their logic is ToolExecutor's own screen module (it shares the executor's screen
 * state); delegate is run by AgentLoop's helper and is offered only while that helper works.
 */

private val index = prop("integer", "Element number shown as [n] on the screen.")

internal const val MAX_LINK_LABEL_LENGTH = 120

private val direction = enumProp("Scroll direction.", listOf("up", "down", "left", "right"))

private val batchActions = buildJsonObject {
    put("type", "array")
    put(
        "description",
        "Steps run in order. Allowed tools: tap, long_press, type_text, scroll, swipe, pinch, rotate, two_finger_swipe, press_key, " +
            "open_app, open_uri, wait. Use rotate or two_finger_swipe only as the first step, with coordinates and no args.target. " +
            "A step that names an element uses args.index (on the screen you saw) or " +
            "args.target, the element's visible label (button text, tab name, field hint). target works on screens " +
            "you have not seen yet: the step waits up to 3 s for the label to appear, so one batch can run through " +
            "several screens. Coordinates are points on the screen you saw: a tap stops if what was there has changed. " +
            "type_text by target requires a unique exact editable label. " +
            "Every step that needs risk carries it in its own args, like the single tool; without it nothing runs. " +
            "Stops where a target never appears, an index is gone or a step fails, and returns the screen there.",
    )
    putJsonObject("items") {
        put("type", "object")
        putJsonObject("properties") {
            putJsonObject("if_visible") {
                put("type", "string")
                put("description", "Only for tap by args.target. Both this screen label and the target must match uniquely and exactly or the batch stops.")
            }
            putJsonObject("tool") { put("type", "string") }
            putJsonObject("args") { put("type", "object") }
        }
        putJsonArray("required") {
            add(JsonPrimitive("tool"))
            add(JsonPrimitive("args"))
        }
    }
}

internal object ScreenToolSpecs {
    /** The tools for a model that names points in [format]; [images] false when it gets no screenshots. */
    fun all(format: CoordinateFormat, images: Boolean): List<ToolSpec> {
        val pixels = "in pixels of the latest ${if (images) "screenshot" else "screen"}"
        val (x, y) = when (format) {
            CoordinateFormat.IMAGE_PIXELS -> "X $pixels; 0 is its left edge." to "Y $pixels; 0 is its top edge."
            CoordinateFormat.NORMALIZED_1000 ->
                "X from 0 (left edge) to 1000 (right edge). Not pixels." to "Y from 0 (top edge) to 1000 (bottom edge). Not pixels."
        }
        val where = if (images) "the point x, y you see on the screenshot, or an element by index" else "an element by index, or a point x, y where no element fits"
        return specs(prop("integer", x), prop("integer", y), where)
    }

    private fun specs(coordX: JsonObject, coordY: JsonObject, where: String): List<ToolSpec> = listOf(
        ToolSpec(
            "tap",
            "Tap $where.",
            schema(
                props = mapOf("x" to coordX, "y" to coordY, "index" to index) + RiskDeclaration.props(),
            ),
        ),
        ToolSpec(
            "long_press",
            "Long-press $where.",
            schema(props = mapOf("x" to coordX, "y" to coordY, "index" to index) + RiskDeclaration.props()),
        ),
        ToolSpec(
            "type_text",
            "Type text into an editable element. Set submit to press the keyboard action key afterwards.",
            schema(
                required = listOf("index", "text"),
                props = mapOf(
                    "index" to index,
                    "text" to prop("string", "Text to enter."),
                    "submit" to prop("boolean", "Press Enter/Search after typing."),
                ) + RiskDeclaration.props(),
            ),
        ),
        ToolSpec(
            "scroll",
            "Scroll a scrollable element by index, or the screen center if no index is given.",
            schema(required = listOf("direction"), props = mapOf("index" to index, "direction" to direction)),
        ),
        ToolSpec(
            "swipe",
            "Swipe between two points. Start away from the screen edges: an edge start is the system back/home " +
                "gesture, so starts near an edge are moved inward. Prefer scroll for lists.",
            schema(
                required = listOf("x1", "y1", "x2", "y2"),
                props = mapOf(
                    "x1" to coordX, "y1" to coordY,
                    "x2" to coordX, "y2" to coordY,
                    "duration_ms" to prop("integer", "Swipe duration in milliseconds (default 300)."),
                ) + RiskDeclaration.props(),
            ),
        ),
        ToolSpec(
            "pinch",
            "Two-finger pinch centered on a point: zoom in (fingers spread) or out (fingers close) on a map, photo, " +
                "document or game board. Repeat it to zoom further.",
            schema(
                required = listOf("x", "y", "zoom"),
                props = mapOf(
                    "x" to coordX, "y" to coordY,
                    "zoom" to enumProp("in makes things bigger, out smaller.", listOf("in", "out")),
                ),
            ),
        ),
        ToolSpec(
            "rotate",
            "Turn a selected sticker or a map by twisting two fingers around (x, y). They start to the left and right of the pivot. " +
                "Choose a smaller spread_px to fit both fingers on a narrow target. Near an edge the pivot or spread may change. " +
                "The result reports the actual pivot and finger starts. Check the resulting screen before adjusting.",
            schema(
                required = listOf("x", "y", "direction", "degrees"),
                props = mapOf(
                    "x" to coordX, "y" to coordY,
                    "direction" to enumProp("Turn as viewed on screen.", listOf("clockwise", "counterclockwise")),
                    "degrees" to prop("integer", "Amount of rotation, from 1 to 180 degrees."),
                    "spread_px" to prop("integer", "Optional positive distance between finger starts, in the units of x. Defaults to about a third of the short screen side, also the maximum."),
                ) + RiskDeclaration.props(),
            ),
        ),
        ToolSpec(
            "two_finger_swipe",
            "Move two fingers side by side in the same direction, keeping their spacing. The midpoint travels from (x1, y1) to (x2, y2). " +
                "Use it to pan a drawing canvas or tilt a 3D map when the app supports it. " +
                "Aim away from edges because both contacts can shift inward. Check the resulting screen.",
            schema(
                required = listOf("x1", "y1", "x2", "y2"),
                props = mapOf(
                    "x1" to coordX, "y1" to coordY, "x2" to coordX, "y2" to coordY,
                    "duration_ms" to prop("integer", "Duration in milliseconds, from 1 to 10000 (default 300)."),
                ) + RiskDeclaration.props(),
            ),
        ),
        ToolSpec(
            "press_key",
            "Press a system key.",
            schema(
                required = listOf("key"),
                props = mapOf(
                    "key" to enumProp(
                        "System key.",
                        listOf("back", "home", "recents", "notifications", "quick_settings"),
                    ),
                ),
            ),
        ),
        ToolSpec(
            "open_app",
            "Switch apps by package or a unique app label. Resume a visited app with fresh=false, including the app on the initial screen.",
            schema(
                props = mapOf(
                    "package" to prop("string", "Package name."),
                    "name" to prop("string", "App label or part of it."),
                    "fresh" to prop("boolean", "Start the app over at its start screen instead of where it was last left."),
                ),
            ),
        ),
        ToolSpec(
            "open_uri",
            "Open a URI: a web or app link (https:, tel:, geo:, ...), an intent: deep link " +
                "(intent://...#Intent;...;end), or a bare Settings action such as android.settings.DISPLAY_SETTINGS.",
            schema(
                required = listOf("uri"),
                props = mapOf(
                    "uri" to prop("string", "URI, intent: URI, or android.settings.* action name."),
                    "label" to prop("string", "Optional short action label for the chat in the user's language, up to $MAX_LINK_LABEL_LENGTH characters. " +
                        "Describe what you intend to do, for example ‘Find the train timetable’. Omit the URI and any claimed outcome."),
                ),
            ),
        ),
        ToolSpec(
            "list_apps",
            "List installed apps, optionally filtered by label or package.",
            schema(props = mapOf("query" to prop("string", "Case-insensitive filter."))),
        ),
        ToolSpec(
            "screenshot",
            "Capture a screenshot together with the current screen elements.",
            schema(),
        ),
        ToolSpec(
            "wait",
            "Wait before looking at the screen again.",
            schema(required = listOf("ms"), props = mapOf("ms" to prop("integer", "Milliseconds, at most 5000."))),
        ),
        ToolSpec(
            "batch",
            "Run several steps, across several screens, in one call. Every call you save is seconds saved.",
            schema(required = listOf("actions"), props = mapOf("actions" to batchActions)),
        ),
        ToolSpec(
            "delegate",
            "Hand one mechanical, bounded piece of work in the open app to a fast helper model, e.g. scroll the " +
                "whole result list and collect each item's name and price, page through reviews, or repeat a tap. " +
                "The helper acts through the same safety checks, reports back with the screen it ended on, and you " +
                "keep every decision: what to pick, what to answer. Do not delegate judgement, sending or paying.",
            schema(
                required = listOf("task"),
                props = mapOf(
                    "task" to prop("string", "Exactly what to do and what to collect, in one or two sentences."),
                    "done_when" to prop("string", "When to stop, e.g. 'the list ends' or '30 items collected'."),
                    "max_steps" to prop("integer", "Helper model calls allowed (default 15, at most 30)."),
                ),
            ),
        ),
        ToolSpec(
            "get_screen",
            "Look at the phone's current screen (element tree), optionally with a screenshot. Call it when you need the phone state.",
            schema(props = mapOf("screenshot" to prop("boolean", "Also capture a screenshot."))),
        ),
    )
}
