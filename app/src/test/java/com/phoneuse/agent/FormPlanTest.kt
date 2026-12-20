package com.phoneuse.agent

import com.phoneuse.model.InputItem
import com.phoneuse.phone.PhoneOutcome
import com.phoneuse.screen.Bounds
import com.phoneuse.screen.ScreenSnapshot
import com.phoneuse.screen.UiNode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class FormPlanTest {
    private val url = "https://events.example/signup"
    private val plan = FormPlan("Browser", url, listOf(FormPlan.Entry("Badge", "Zen")), listOf("Workshop"), "Done")
    private val field = UiNode(7, listOf(1, 0), "android.widget.EditText", "", null, "Badge:", null,
        Bounds(20, 210, 330, 290), editable = true, clickable = true)
    private val choice = UiNode(7, listOf(1, 1), "android.widget.CheckBox", "Workshop", null, null, null,
        Bounds(20, 310, 330, 390), checkable = true, clickable = true)
    private fun screen(input: UiNode = field, option: UiNode = choice, address: String = url, extra: List<UiNode> = emptyList()): ScreenSnapshot {
        val bar = field.copy(path = listOf(0), text = address, hint = null, bounds = Bounds(10, 30, 640, 130))
        val doc = UiNode(7, listOf(1), "android.webkit.WebView", null, null, null, null,
            Bounds(0, 160, 720, 1200), children = listOf(input, option) + extra)
        val root = UiNode(7, emptyList(), "FrameLayout", null, null, null, null, Bounds(0, 0, 720, 1280),
            children = listOf(bar, doc))
        return ScreenSnapshot("test.browser", 720, 1280, listOf(root))
    }

    private suspend fun checkPlan(d: FakeDeviceController, source: String = "Open $url and enter Zen and select Workshop") : ToolResult {
        d.apps = listOf(AppInfo("test.browser", "Browser"))
        val live = object : DeviceController by d { override fun screenRevision() = 1L }
        return plan.run(ToolExecutor(live, FakeUserGate()), SteeringQueue(), null, source) {}
    }

    @Test fun finishesOnceOnlyAfterAllInputsMatchAndNeverSubmits() = runTest {
        val d = FakeDeviceController(listOf(screen()))
        d.snapshotHook = {
            screen(field.copy(text = if ("setText(Zen)" in d.calls) "Zen" else ""),
                choice.copy(checked = d.calls.any { it.startsWith("tap(") }))
        }
        val result = checkPlan(d)
        assertEquals(result.output, "Done", result.finishedSummary)
        assertEquals(1, d.calls.count { it == "setText(Zen)" })
        assertEquals(1, d.calls.count { it.startsWith("tap(") })
        assertFalse(d.calls.any { it.startsWith("imeEnter") })
    }

    @Test fun rejectsMissingConflictingAndPrivateInputsBeforeWriting() = runTest {
        for (bad in listOf(screen(field.copy(text = "existing")), screen(field.copy(password = true)),
            screen(option = choice.copy(checked = true)), screen(address = "https://another.example/"),
            screen(extra = listOf(choice.copy(path = listOf(1, 2)))),
            screen(option = choice.copy(className = "android.widget.Button")), screen().copy(truncated = true))) {
            val d = FakeDeviceController(listOf(bad))
            assertNull(checkPlan(d).finishedSummary)
            assertFalse(d.calls.any { it.startsWith("setText(") || it.startsWith("tap(") })
        }
        for (source in listOf("Open $url and select Workshop", "Enter Zen and select Workshop", "Open $url/bad and enter Zen Workshop", "Open $url and enter Zen")) {
            val d = FakeDeviceController(listOf(screen()))
            assertNull(checkPlan(d, source).finishedSummary)
            assertTrue(d.calls.isEmpty())
        }
    }

    @Test fun lateRedirectAndUnexpectedWriteCancelTheRemainingPlan() = runTest {
        val d = FakeDeviceController(listOf(screen(), screen(), screen(address = "elsewhere.example")))
        assertNull(checkPlan(d).finishedSummary)
        assertFalse(d.calls.any { it.startsWith("setText(") })
        for (after in listOf(screen(), screen(field.copy(text = "Zen"), choice.copy(checked = true)))) {
            val changed = FakeDeviceController(listOf(screen()))
            changed.snapshotHook = { if ("setText(Zen)" in changed.calls) after else it }
            assertNull(checkPlan(changed).finishedSummary)
            assertEquals(1, changed.calls.count { it == "setText(Zen)" })
            assertFalse(changed.calls.any { it.startsWith("tap(") })
        }
    }

    @Test fun receiptsRequireAnExplicitOptInAndNeverClaimVerifiedSuccess() {
        val call = InputItem.FunctionCall("a","set_timer","""{"seconds":420,"finish_with_receipt":"ko"}""")
        val result = ToolResult("untrusted", null, null, null, fact = ActionFact.Native(PhoneOutcome.timerRequested))
        val receipt = ActionReceipt.finish(call, result)
        assertFalse(receipt.finishedOk)
        assertTrue(receipt.finishedSummary!!.contains("7분"))
        assertFalse(receipt.finishedSummary.contains("untrusted"))
        assertNull(ActionReceipt.finish(call.copy(argumentsJson = """{"seconds":420}"""), result).finishedSummary)
        for (fact in listOf(ActionFact.Declined, ActionFact.Failed, ActionFact.Interrupted, ActionFact.Permission))
            assertNull(ActionReceipt.finish(call, result.copy(fact = fact)).finishedSummary)
    }
}
