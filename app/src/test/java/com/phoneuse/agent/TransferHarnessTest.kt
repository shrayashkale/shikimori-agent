package com.phoneuse.agent

import com.phoneuse.model.InputItem
import org.junit.Assert.*
import org.junit.Test

class TransferHarnessTest {
    private val harness = TransferHarness()
    private val edit = """{"tool":"type_text","args":{"index":1,"text":"A-004"}}"""
    private val apply = """{"tool":"tap","args":{"target":"Apply"}}"""
    private val next = """{"tool":"tap","args":{"target":"Next"}}"""
    private fun batch(vararg steps: String) =
        InputItem.FunctionCall("id", "batch", """{"actions":[${steps.joinToString(",")}]}""")
    private fun result(sent: Int, total: Int) = ToolResult("untrusted", null, null, null,
        fact = ActionFact.Batch(sent, total, ActionFact.TargetMissing, true))

    @Test fun correctedSuffixCannotResubmitTheSameEditAndTap() {
        val first = batch(edit, apply, next)
        val note = harness.record(first, result(2, 3))
        assertFalse(note.contains("A-004"))
        assertNotNull(harness.refusal(batch(edit, apply, next.replace("Next", "More"))))
        assertNull(harness.refusal(batch(next)))
        harness.instructionChanged()
        assertNull(harness.refusal(first))
    }

    @Test fun aLaunchAloneDoesNotBlockACorrectedRoute() {
        val launch = """{"tool":"open_app","args":{"name":"Uno"}}"""
        harness.record(batch(launch, apply), result(1, 2))
        assertNull(harness.refusal(batch(launch, next)))
    }

    @Test fun bareToolOutputCannotInventProgress() {
        val first = batch(edit, apply)
        harness.record(first, ToolResult("1/2 dispatched", null, null, null))
        assertNull(harness.refusal(first))
        harness.record(first, result(0, 2))
        assertNull(harness.refusal(first))
    }
}
