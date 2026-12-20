package com.phoneuse.agent

import com.phoneuse.model.InputItem
import com.phoneuse.screen.CompressedScreen
import com.phoneuse.screen.CoordinateSpace
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

/**
 * Turns a run's actions into a route: a `batch` template the next run can replay in one step (see
 * docs/superpowers/specs/2026-12-08-app-routes-design.md). Elements are named by their visible label (`target`), a
 * tapped point by the element under it, with the app and view id it must have again; each step keeps its declared
 * risk, and only steps declared harmless are kept at all. Typed text becomes numbered slots (`{{1}}`), the route opens its app first, and anything that would make a
 * replay unsafe, store the user's words, or land somewhere else makes the whole run unrecordable.
 */
class RouteRecorder {
    /** A recorded route: [actions] are batch steps, [slots] how many typed texts they take, [outline] one line. */
    data class Recorded(val actions: JsonArray, val slots: Int, val outline: String)

    private val actions = ArrayList<JsonObject>()
    private val outline = ArrayList<String>()
    private val typed = ArrayList<String>()
    private var slots = 0
    private var broken = false

    /** The app the first recorded step acted in; the route opens it before anything else. */
    private var firstPackage: String? = null

    /** A control a step used: the replay acts only where all of it matches again, and never [inDialog]. */
    data class Control(val app: String?, val view: String?, val inDialog: Boolean) {
        companion object {
            fun of(screen: CompressedScreen, index: Int): Control {
                val node = screen.elements.getValue(index)
                val dialogButton = node.viewId?.startsWith("android:id/button") == true
                return Control(screen.packageName, node.viewId, dialogButton || node.windowId in screen.dialogWindows)
            }
        }
    }

    /** A loop happened: its detours are not a route. */
    fun loopSeen() {
        broken = true
    }

    /**
     * One call of the run: [before] is the screen it acted on, [output] its result, [named] what a batch's labels
     * turned out to be. [replayed]: the steps come from a saved route, already in a route's own form.
     */
    fun step(
        call: InputItem.FunctionCall, before: CompressedScreen?, output: String,
        named: Map<Int, Control> = emptyMap(), replayed: Boolean = false,
    ) {
        if (broken) return
        if (call.name in UNRECORDABLE) { broken = true; return }
        // Reading, data and phone tools (contacts, calendar, alarms, connectors) do not move the screen.
        if (call.name != "batch" && call.name !in RECORDED) return
        val args = runCatching { Json.parseToJsonElement(call.argumentsJson).jsonObject }.getOrNull() ?: run { broken = true; return }
        if (call.name == "batch") {
            val steps = args["actions"] as? JsonArray ?: run { broken = true; return }
            // A route template cannot express a guard. Never turn a conditional tap into an unconditional one.
            if (steps.any { it is JsonObject && "if_visible" in it }) { broken = true; return }
            // Only the steps that ran: a batch that stopped keeps the ones before the stop.
            val ran = output.substringBefore("\n\n# Screen").lines().count { STEP_OK.containsMatchIn(it) }
            for ((i, s) in steps.take(ran).withIndex()) {
                val obj = s as? JsonObject ?: run { broken = true; return }
                val tool = (obj["tool"] as? JsonPrimitive)?.content ?: run { broken = true; return }
                if (tool in UNRECORDABLE) { broken = true; return }
                if (tool !in RECORDED) continue
                // A batch's indices all refer to the screen it started on.
                add(tool, obj["args"] as? JsonObject ?: JsonObject(emptyMap()), before, named[i + 1], replayed)
                if (broken) return
            }
            return
        }
        if (FAILED.any { output.startsWith(it) } || output.startsWith("OK (no visible change)")) return
        add(call.name, args, before, null, replayed = false)
    }

    private fun add(tool: String, args: JsonObject, before: CompressedScreen?, resolved: Control?, replayed: Boolean) {
        if (tool in RiskDeclaration.JUDGED_TOOLS) {
            val declared = runCatching { RiskDeclaration.parse(args) }.getOrNull()
            if (declared == null || declared.category != null) { broken = true; return }
        }
        val kept = LinkedHashMap<String, JsonElement>()
        for ((k, v) in args) if (k !in DROPPED) kept[k] = v
        var named: String? = (args["target"] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }
        fun int(key: String) = (args[key] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
        var control = resolved
        var index = int("index")
        if (index == null && named == null && tool in setOf("tap", "long_press")) {
            val x = int("x")
            val y = int("y")
            if (x != null && y != null) index = before?.elementAtShown(x, y)
        }
        if (index != null && before != null && index in before.elements) control = control ?: Control.of(before, index)
        if (index != null && named == null) {
            named = labelOf(index, before) ?: run { broken = true; return }
        }
        if (named != null && !safeLabel(named)) { broken = true; return }
        kept.remove("index")
        if (named != null) {
            kept["target"] = JsonPrimitive(named)
            if (!replayed) {
                if (control == null || control.inDialog) { broken = true; return }
                kept[APP] = JsonPrimitive(control.app)
                control.view?.let { kept[VIEW] = JsonPrimitive(it) }
            }
        }
        if (tool in setOf("tap", "long_press")) { kept.remove("x"); kept.remove("y") }
        if (tool == "swipe" && !replayed) {
            // Shares of the display, so the swipe still fits another model's format or a screen of another size.
            val screen = before ?: run { broken = true; return }
            val saved = CoordinateSpace.normalized(screen)
            for (key in listOf("x1", "y1", "x2", "y2")) {
                val v = int(key) ?: run { broken = true; return }
                val share = runCatching {
                    if (key[0] == 'x') saved.xFromDisplay(screen.space?.xToDisplay(v) ?: v)
                    else saved.yFromDisplay(screen.space?.yToDisplay(v) ?: v)
                }.getOrNull() ?: run { broken = true; return }
                kept[key] = JsonPrimitive(share)
            }
        }
        if (tool in NAMED_TOOLS && named == null) { broken = true; return }
        if (firstPackage == null && before != null) firstPackage = before.packageName
        var slot: String? = null
        if (tool == "type_text") {
            (args["text"] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }?.let { typed += it }
            slots++
            slot = "{{$slots}}"
            kept["text"] = JsonPrimitive(slot)
        }
        actions += step(tool, JsonObject(kept))
        val what = when (tool) {
            "open_app" -> (args["name"] as? JsonPrimitive ?: args["package"] as? JsonPrimitive)?.content
            "scroll" -> (args["direction"] as? JsonPrimitive)?.content
            "press_key" -> (args["key"] as? JsonPrimitive)?.content
            else -> named
        }
        outline += listOfNotNull(tool, what, slot).joinToString(" ")
    }

    /**
     * The label to find element [index] of [before] by next time, or null when it should not be one: a field is
     * named by its hint, never by what is in it, and the label must be the only one like it on the screen.
     */
    private fun labelOf(index: Int, before: CompressedScreen?): String? {
        val screen = before ?: return null
        val node = screen.elements[index]
        val label = if (node?.editable == true) node.hint?.trim() else screen.fullLabels[index]?.trim()
        if (label.isNullOrEmpty()) return null
        // Unique as a replay compares labels (ToolExecutor.labelKey), not only as written (#63).
        val key = ToolExecutor.labelKey(label)
        if (screen.fullLabels.values.count { ToolExecutor.labelKey(it) == key } != 1) return null
        return label
    }

    /**
     * A label that is safe to keep and likely to be there again: short, without digits (counts, times, prices,
     * numbers), and not holding anything typed in this run (a search suggestion or a chat preview with it).
     */
    private fun safeLabel(label: String): Boolean {
        if (label.length > MAX_LABEL || label.any { it.isDigit() }) return false
        val lower = label.lowercase()
        return typed.none { it.length >= 2 && it.lowercase() in lower }
    }

    /** The route, or null when this run should not be replayed. */
    fun route(): Recorded? {
        if (broken || actions.size < MIN_STEPS || actions.size > MAX_STEPS) return null
        if (actions.all { (it["tool"] as JsonPrimitive).content == "open_app" }) return null
        // A route always starts in its own app, so it never replays in whatever app happens to be in front.
        val opens = (actions.first()["tool"] as JsonPrimitive).content == "open_app"
        val all = if (opens) actions.toList() else {
            val pkg = firstPackage ?: return null
            listOf(step("open_app", JsonObject(mapOf("package" to JsonPrimitive(pkg))))) + actions
        }
        val line = if (opens) outline else listOf("open_app ${firstPackage}") + outline
        return Recorded(JsonArray(all), slots, line.joinToString(" → "))
    }

    private fun step(tool: String, args: JsonObject) = buildJsonObject {
        put("tool", JsonPrimitive(tool))
        put("args", args)
    }

    companion object {
        const val MIN_STEPS = 2
        const val MAX_STEPS = 15
        private const val MAX_LABEL = 40

        /**
         * A run that used these is not replayed: the helper's own steps, two-finger gestures, a route already,
         * a choice the user made (ask_user, hand_to_user), or a link (it can carry a number, an address or a search).
         */
        private val UNRECORDABLE = setOf(
            "delegate", "run_route", "pinch", "rotate", "two_finger_swipe", "hand_to_user", "ask_user", "open_uri",
        )

        private val RECORDED = setOf("tap", "long_press", "type_text", "scroll", "swipe", "press_key", "open_app")
        private val NAMED_TOOLS = setOf("tap", "long_press", "type_text")
        private val DROPPED = RiskDeclaration.KEYS - RiskDeclaration.RISK

        /** A named step's app and view id, kept beside its label. */
        const val APP = "app"
        const val VIEW = "view"
        private val FAILED = listOf("ERROR", "CANCELLED", "NOT RUN", "STOPPED")
        private val STEP_OK = Regex("""^\d+\. [a-z_]+: OK""")
        private val SLOT = Regex("""\{\{(\d+)\}\}""")

        /**
         * [actions] with each `{{n}}` replaced by the n-th of [texts]; null when a slot has no text. Extra texts are
         * ignored.
         */
        fun fill(actions: JsonArray, texts: List<String>): JsonArray? {
            var missing = false
            fun fillValue(e: JsonElement): JsonElement = when {
                e is JsonPrimitive && e.isString -> {
                    val replaced = SLOT.replace(e.content) { m ->
                        texts.getOrNull(m.groupValues[1].toInt() - 1) ?: run { missing = true; "" }
                    }
                    JsonPrimitive(replaced)
                }
                e is JsonObject -> JsonObject(e.mapValues { fillValue(it.value) })
                e is JsonArray -> JsonArray(e.map { fillValue(it) })
                else -> e
            }
            val filled = buildJsonArray { actions.forEach { add(fillValue(it)) } }
            return if (missing) null else filled
        }
    }
}
