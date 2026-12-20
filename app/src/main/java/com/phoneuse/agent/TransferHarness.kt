package com.phoneuse.agent

import com.phoneuse.model.InputItem
import com.phoneuse.screen.CompressedScreen
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Run-local evidence only. The model chooses apps and actions. We keep observed destinations
 * and the cursor of a stopped sequence, never a recipe inferred from the user's words.
 */
internal class TransferHarness {
    private val trail = ArrayDeque<String>()
    private var stopped: Checkpoint? = null
    private class Checkpoint(val actions: JsonArray, val dispatched: Int) {
        val note: String get() = "$dispatched/${actions.size} dispatched. Inspect the effect before continuing " +
            "at step ${dispatched + 1}. Never repeat a write or retry a declined action."
    }

    fun observed(item: InputItem, screen: CompressedScreen): InputItem {
        val pkg = screen.packageName
        if (pkg.isNullOrBlank() || screen.captureBlocked || trail.lastOrNull() == pkg) return item
        val resumed = pkg in trail
        trail.addLast(pkg)
        if (trail.size > 6) trail.removeFirst()
        if (trail.size < 2 || item !is InputItem.FunctionOutput) return item
        val arrival = if (resumed) "resumed app, verify the current page" else "new app"
        val note = "Observed apps ($arrival): " + trail.joinToString(" -> ")
        return item.copy(output = ScreenJournal.withNote(item.output, note))
    }

    // Never parse a tool result or UI label as a command. Only the model's original arguments
    // and the executor's typed dispatch count can establish a checkpoint.
    private fun actions(call: InputItem.FunctionCall): JsonArray? {
        if (call.name != "batch") return null
        return try {
            (Json.parseToJsonElement(call.argumentsJson) as? JsonObject)?.get("actions") as? JsonArray
        } catch (_: IllegalArgumentException) { null }
    }

    fun instructionChanged() { stopped = null }

    fun refusal(call: InputItem.FunctionCall): String? {
        val checkpoint = stopped ?: return null
        val proposal = actions(call) ?: return null
        val prefix = checkpoint.actions.take(checkpoint.dispatched)
        // A corrected destination may legitimately share a launch. Once a tap or edit
        // has been sent, changing a later step cannot make repeating that prefix safe.
        val repeat = proposal.take(checkpoint.dispatched) == prefix && prefix.any {
            val tool = ((it as? JsonObject)?.get("tool") as? JsonPrimitive)?.content
            tool == "type_text" || tool == "tap" || tool == "long_press"
        }
        if (!repeat && proposal != checkpoint.actions) return null
        return "NOT RUN: this would replay a partially dispatched batch. " + checkpoint.note
    }

    fun record(call: InputItem.FunctionCall, result: ToolResult): String {
        val batch = result.fact as? ActionFact.Batch ?: return result.output
        if (batch.sent == batch.total) {
            stopped = null
            return result.output
        }
        if (batch.sent <= 0) return result.output
        val proposed = actions(call)?.takeIf { it.size == batch.total } ?: return result.output
        val cursor = Checkpoint(proposed, batch.sent)
        stopped = cursor
        return ScreenJournal.withNote(result.output, cursor.note)
    }
}
