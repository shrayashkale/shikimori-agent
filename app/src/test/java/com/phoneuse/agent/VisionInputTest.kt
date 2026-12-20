package com.phoneuse.agent

import com.phoneuse.model.*
import com.phoneuse.screen.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class VisionInputTest {
    private val node = UiNode(3, listOf(0), "Button", "InvisibleToModel", null, null, null,
        Bounds(100, 100, 450, 180), clickable = true)
    private val page = ScreenSnapshot("demo", 720, 1280, listOf(node))

    @Test fun refusesInjectedIndexAndProtectedScreen() = runTest {
        val d = FakeDeviceController(listOf(page))
        val e = ToolExecutor(d, FakeUserGate(), visionOnly = true)
        val s = e.observe().screen
        e.execute(InputItem.FunctionCall("i","tap","""{"index":1}"""),s)
        e.execute(InputItem.FunctionCall("b","batch","""{"actions":[{"tool":"tap","args":{"index":1}}]}"""),s)
        d.screenshotResult = null
        val blocked = e.observe()
        assertTrue(blocked.screen!!.captureBlocked)
        assertFalse(blocked.output.contains("InvisibleToModel"))
        e.execute(InputItem.FunctionCall("p","tap","""{"x":220,"y":140}"""),blocked.screen)
        assertFalse(d.calls.any { it.startsWith("tap(") || it.startsWith("click(") })
    }
}
