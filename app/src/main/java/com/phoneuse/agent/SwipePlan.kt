package com.phoneuse.agent

import com.phoneuse.model.InputItem
import com.phoneuse.model.ToolSpec
import com.phoneuse.screen.Bounds
import com.phoneuse.screen.CompressedScreen
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A bounded sequence selected by GPT on a visible surface. No inference about the
 * meaning of the labels or how to move. Untrusted UI text can only stop execution. */
@Serializable
internal data class SwipePlan(
    val region: List<Int>, val anchor: String, val moves: String, val stop: String,
) {
    companion object {
        const val NAME = "swipe_plan"
        val spec = ToolSpec(NAME,
            "Swipe a non-sensitive interactive area repeatedly. Check the area after each move. Stop when the exact target appears or the area changes unexpectedly.",
            schema(listOf("region", "anchor", "moves", "stop"), mapOf(
                "region" to arr(prop("integer", "Pixel coordinate"), "[left, top, right, bottom] enclosing all moving labels but no controls."),
                "anchor" to str("One exact stable text label outside the region in the same window."),
                "moves" to str("1 to 8 uppercase finger directions U D L R without spaces, chosen by you."),
                "stop" to str("Exact text whose appearance inside the region stops movement immediately."),
            )))
    }

    private data class Frame(val window: Int, val anchorBounds: Bounds, val labels: Map<Bounds, String>) {
        // CSS transforms can move edges by a few pixels while the text stays centered.
        // Match every label one-to-one at its old center. Never merge neighboring labels.
        fun agrees(other: Frame?): Boolean {
            if (other == null || labels.size != other.labels.size) return false
            fun matches(a: Frame, b: Frame) = a.labels.all { (bounds, label) ->
                b.labels.count { (now, value) -> label == value &&
                    kotlin.math.abs(bounds.centerX - now.centerX) <= 4 &&
                    kotlin.math.abs(bounds.centerY - now.centerY) <= 4 } == 1
            }
            return matches(this, other) && matches(other, this)
        }
    }

    private fun frame(s: CompressedScreen, box: Bounds): Frame? {
        if (s.captureBlocked || s.packageName == null || !Bounds(0, 0, s.displayWidth, s.displayHeight).contains(box)) return null
        val markers = s.elements.filter { (id, n) ->
            s.fullLabels[id] == anchor && !box.intersects(n.bounds) && n.visibleToUser && !n.covered && !n.password
        }.values.sortedBy { it.path.size }
        // A label and its accessibility wrapper are often exposed as two nodes.
        // Accept just one ancestry chain, never two independent copies.
        if (markers.zipWithNext().any { (parent, child) ->
            parent.windowId != child.windowId || parent.path.size >= child.path.size ||
                child.path.take(parent.path.size) != parent.path || !parent.bounds.contains(child.bounds)
        }) return null
        val marker = markers.firstOrNull() ?: return null
        val window = marker.windowId
        val location = marker.bounds
        val labels = mutableMapOf<Bounds, String>()
        for ((id, n) in s.elements) {
            if (!box.intersects(n.bounds)) continue
            if (n.windowId != window || n.editable || n.password || n.hasRange || n.checkable ||
                n.clickable || n.longClickable || n.covered || n.uncovered != null && !n.uncovered.contains(box)) return null
            if (!n.visibleToUser || n.scrollable || !box.containsPoint(n.bounds.centerX, n.bounds.centerY)) continue
            val label = s.fullLabels[id]?.takeIf { it.isNotBlank() } ?: continue
            if (labels.put(n.bounds, label)?.let { it != label } == true) return null
        }
        return if (labels.isEmpty()) null else Frame(window, location, labels)
    }

    suspend fun run(executor: ToolExecutor, steering: SteeringQueue, current: CompressedScreen?,
                    record: suspend (ActionFact) -> Unit): ToolResult {
        fun reject(why: String) = ToolResult("STOPPED: $why. Inspect before proceeding.", null, null, null, fact = ActionFact.Failed)
        if (current == null || region.size != 4 || moves.length !in 1..8 || moves.any { it !in "UDLR" } ||
            listOf(anchor, stop).any { it.isBlank() || it.length > 100 || it.any(Char::isISOControl) }) return reject("Invalid swipe plan")
        val box = Bounds(region[0], region[1], region[2], region[3])
        val session = executor.planSession()
        val initial = frame(current, box) ?: return reject("No guarded surface")
        if (box.right - box.left < 120 || box.bottom - box.top < 120 || executor.systemWindow(initial.window))
            return reject("Unsafe area")
        fun live(s: CompressedScreen) = !steering.pending() && executor.planScreen(s, session) &&
            s.packageName == current.packageName && s.displayWidth == current.displayWidth && s.displayHeight == current.displayHeight
        fun regionState(s: CompressedScreen) = frame(s, box)?.takeIf {
            it.window == initial.window && it.anchorBounds == initial.anchorBounds && s.packageName == current.packageName
        }
        var previous = initial
        var screen: CompressedScreen = current
        var result = ToolResult("", current, null, null, fact = ActionFact.Read)
        var sent = 0
        for (move in moves) {
            if (!live(screen) || stop in previous.labels.values) break
            val dx = (box.right - box.left) / 3 * when (move) { 'L' -> -1; 'R' -> 1; else -> 0 }
            val dy = (box.bottom - box.top) / 3 * when (move) { 'U' -> -1; 'D' -> 1; else -> 0 }
            val args = buildJsonObject {
                put("x1", box.centerX - dx); put("y1", box.centerY - dy)
                put("x2", box.centerX + dx); put("y2", box.centerY + dy)
                put("duration_ms", 135)
            }
            result = executor.executePlanned(InputItem.FunctionCall("series", "swipe", args.toString()), screen,
                check = { s -> initial.window.takeIf { live(s) && previous.agrees(regionState(s)) } },
                expected = { s -> live(s) && regionState(s)?.let { !previous.agrees(it) } == true }, record = record)
            if (result.fact !is ActionFact.Dispatched) return result.copy(output = "$sent prior swipes. " + result.output)
            sent++
            screen = result.screen ?: break
            if (!live(screen)) break
            val next = regionState(screen) ?: break
            if (previous.agrees(next)) break
            previous = next
            if (!executor.stablePlanResult(screen)) break
        }
        val last = previous
        if (result.screen != null && live(screen) && last.agrees(regionState(screen))) {
            executor.watchRegion(screen, listOf(box, initial.anchorBounds)) { candidate -> last.agrees(regionState(candidate)) }
        }
        return result.copy(output = "$sent of ${moves.length} swipes sent. Inspect current state before continuing.\n" +
            if (sent == 0) current.text else result.output)
    }
}
