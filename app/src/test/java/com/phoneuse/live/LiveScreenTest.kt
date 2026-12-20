package com.phoneuse.live

import com.phoneuse.agent.FakeDeviceController
import com.phoneuse.screen.Bounds
import com.phoneuse.screen.ScreenSnapshot
import com.phoneuse.screen.UiNode
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class LiveScreenTest {
    private val button = UiNode(1, listOf(1), "Button", "Next", null, null, null, Bounds(400, 900, 600, 1100), clickable = true)
    private val snapshot = ScreenSnapshot("demo", 1000, 2000, listOf(button))
    private val device = FakeDeviceController(listOf(snapshot))
    private val panel = LivePanel(true)
    private val screen = LiveScreen(device, panel, { true }, { false })
    private val tap = LiveCall("a", "tap", buildJsonObject { put("x", 500); put("y", 500) })

    @Test fun limitsAndArguments() {
        assertNull(tap.validate(false, 1000, 2000))
        assertNull(tap.copy(name = "open_uri").validate(true, 1000, 2000))
        assertNull(tap.copy(args = buildJsonObject { put("x", -1); put("y", 1001) }).validate(true, 1000, 2000))
        val type = LiveCall("b", "type_text", buildJsonObject {
            put("x", 1000); put("y", 0); put("text", "안녕"); put("submit", true); put("user_authorized", true)
        })
        val step = type.validate(true, 1080, 2400)!!
        assertEquals(Pixel(1079, 0), step.preview.start)
        assertEquals(setOf("x", "y", "text", "risk"), Json.parseToJsonElement(step.request!!.argumentsJson).jsonObject.keys)
    }

    @Test fun guideHighlightsWithoutActing() = runTest {
        val guide = LivePanel(false)
        val peer = LiveScreen(device, guide, { true }, { false })
        peer.frame {}
        peer.perform(tap)
        peer.perform(tap.copy(name = "point"))
        assertEquals(Pixel(500, 1000), guide.pointer.value)
        assertNull(guide.proposal.value)
        assertFalse(device.calls.any { it.startsWith("tap") })
    }

    @Test fun neverShareProtectedOrUnstableApps() = runTest {
        for (hidden in listOf(snapshot.copy(ownAppInFront = true), snapshot.copy(ownAppVisible = true), snapshot.copy(truncated = true),
            snapshot.copy(activeIsSystem = true), snapshot.copy(roots = listOf(button.copy(password = true))))) {
            device.snapshots[0] = hidden
            screen.frame { fail() }
        }
        device.snapshots[0] = snapshot
        device.screenshotResult = null
        screen.frame { fail() }
        assertTrue(screen.perform(tap).startsWith("Screen"))
    }

    @Test fun staleApprovalCannotAct() = runTest {
        screen.frame {}
        val action = async { screen.perform(tap) }
        val prompt = panel.proposal.filterNotNull().first()
        device.snapshots[0] = snapshot.copy(packageName = "other")
        prompt.decision.complete(true)
        assertTrue(action.await().startsWith("Screen"))
        assertNull(panel.proposal.value)
        assertFalse(device.calls.any { it.startsWith("tap") })
    }

    @Test fun interruptedApprovalCannotAct() = runTest {
        screen.frame {}
        val action = launch { screen.perform(tap) }
        val pending = panel.proposal.filterNotNull().first()
        action.cancelAndJoin()
        pending.decision.complete(true)
        assertNull(panel.proposal.value)
        assertFalse(device.calls.any { it.startsWith("tap") })
    }

    @Test fun oneApprovalOneActionThenRequireNewFrame() = runTest {
        screen.frame {}
        val action = async { screen.perform(tap) }
        panel.proposal.filterNotNull().first().decision.complete(true)
        assertTrue(action.await().startsWith("Dispatched"))
        assertTrue(screen.perform(tap).startsWith("Screen"))
        assertEquals(1, device.calls.count { it == "tap(500,1000)" })
    }

    @Test fun changingScreenDuringSafetyCheckBlocksDispatch() = runTest {
        screen.frame {}
        val action = async { screen.perform(tap) }
        val prompt = panel.proposal.filterNotNull().first()
        var reads = 0
        device.snapshotHook = { if (++reads > 1) snapshot.copy(packageName = "other") else snapshot }
        prompt.decision.complete(true)
        action.await()
        assertFalse(device.calls.any { it.startsWith("tap") })
    }

    @Test fun editingStopsCaptureAndExpiredApprovalNeverRuns() = runTest {
        panel.editing.value = true
        screen.frame { fail() }
        panel.editing.value = false
        screen.frame {}
        assertTrue(screen.perform(tap).startsWith("Declined"))
        assertNull(panel.proposal.value)
        assertFalse(device.calls.any { it.startsWith("tap") })
    }

    @Test fun ordinaryApprovalCannotOverrideRisk() = runTest {
        device.snapshots[0] = snapshot.copy(roots = listOf(button.copy(text = "결제하기")))
        screen.frame {}
        val pay = LiveCall("a", "tap", buildJsonObject { put("x", 500); put("y", 500); put("risk", "money") })
        val action = async { screen.perform(pay) }
        panel.proposal.filterNotNull().first().decision.complete(true)
        assertTrue(action.await().startsWith("Blocked"))
        assertFalse(device.calls.any { it.startsWith("tap") })
    }
}
