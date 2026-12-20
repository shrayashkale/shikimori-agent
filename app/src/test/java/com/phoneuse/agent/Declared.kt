package com.phoneuse.agent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * [args] as a model that keeps the rules would send them: a judged step that says no risk is declared "none", inside a
 * batch too. For tests about something else; those about the declaration write it out or call the executor raw.
 */
fun declared(tool: String, args: String): String {
    val json = runCatching { Json.parseToJsonElement(args) as JsonObject }.getOrNull() ?: return args
    return declared(tool, json).toString()
}

private fun declared(tool: String, args: JsonObject): JsonObject = when {
    tool in RiskDeclaration.JUDGED_TOOLS && RiskDeclaration.RISK !in args -> JsonObject(args + (RiskDeclaration.RISK to JsonPrimitive("none")))
    tool == "batch" && args["actions"] is JsonArray -> JsonObject(args + ("actions" to JsonArray((args["actions"] as JsonArray).map(::declaredStep))))
    else -> args
}

private fun declaredStep(step: JsonElement): JsonElement {
    val tool = ((step as? JsonObject)?.get("tool") as? JsonPrimitive)?.content ?: return step
    val args = step["args"] as? JsonObject ?: JsonObject(emptyMap())
    return if (tool in RiskDeclaration.JUDGED_TOOLS) JsonObject(step + ("args" to declared(tool, args))) else step
}

/** A route's steps, as RouteRecorder saves them, each judged one declared "none". */
fun declaredActions(actions: String): JsonArray = JsonArray((Json.parseToJsonElement(actions) as JsonArray).map(::declaredStep))
