package com.phoneuse.agent

import com.phoneuse.model.InputItem
import com.phoneuse.model.ToolSpec
import com.phoneuse.phone.AlarmTool
import kotlinx.serialization.json.*

/** An explicit request from the model to end a standalone operation on a typed
 * platform receipt. Failed, denied, ambiguous and multi-action calls stay in the normal loop. */
internal object ActionReceipt {
    private const val KEY = "finish_with_receipt"

    fun offer(tool: ToolSpec): ToolSpec {
        if (tool.name != "set_timer") return tool
        val properties = tool.parameters.getValue("properties").jsonObject
        val option = enumProp("For a standalone request only. Return a device-generated receipt in this language without another turn. Omit if any other work or verification is needed.", listOf("ko", "en"))
        return tool.copy(parameters = JsonObject(tool.parameters + ("properties" to JsonObject(properties + (KEY to option)))))
    }

    fun finish(call: InputItem.FunctionCall, result: ToolResult): ToolResult {
        if (call.name != "set_timer" || result.card != null || result.fact !is ActionFact.Native ||
            result.fact.uncertain == null || result.finishedSummary != null) return result
        val args = runCatching { Json.parseToJsonElement(call.argumentsJson).jsonObject }.getOrNull() ?: return result
        val seconds = (args["seconds"] as? JsonPrimitive)?.intOrNull?.takeIf { it in 1..AlarmTool.MAX_TIMER_SECONDS } ?: return result
        val receipt = when ((args[KEY] as? JsonPrimitive)?.content) {
            "ko" -> "시계 앱에 ${AlarmTool.duration(seconds, true)} 타이머 시작을 요청했습니다. 실제 시작 여부는 확인하지 못했습니다."
            "en" -> "I asked the clock app to start a ${AlarmTool.duration(seconds, false)} timer. I couldn't verify that it started."
            else -> return result
        }
        return result.copy(finishedSummary = receipt, finishedOk = false)
    }
}
