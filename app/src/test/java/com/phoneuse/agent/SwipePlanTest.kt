package com.phoneuse.agent

import com.phoneuse.model.*
import com.phoneuse.screen.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SwipePlanTest {
    private fun frame(text: String, pkg: String = "app", button: Boolean = false, x: Int = 180) =
        ScreenSnapshot(pkg, 900, 1600, listOf(
            UiNode(4, listOf(0), "TextView", "Stage", null, null, null, Bounds(10, 10, 250, 90)),
            UiNode(4, listOf(1), "TextView", text, null, null, null, Bounds(x, 400, x + 90, 490), clickable = button),
        ))
    private val plan = SwipePlan(listOf(100, 200, 800, 1100), "Stage", "LURD", "done")
    private suspend fun execute(d: FakeDeviceController, sequence: SwipePlan = plan): ToolResult {
        val device = object : DeviceController by d {
            override fun screenRevision() = 1L
        }
        val executor = ToolExecutor(device, FakeUserGate())
        return sequence.run(executor, SteeringQueue(), executor.observe().screen) {}
    }
    @Test fun stopsOnGoalAndRechecksEachStep() = runTest {
        val a = frame("A")
        val b = frame("B")
        val goal = frame("done")
        val d = FakeDeviceController(listOf(a,a,b,b,b,goal,goal))
        val result = execute(d)
        assertEquals(result.output, 2, d.calls.count { it.startsWith("swipe(") })
        assertNull(result.finishedSummary)
        assertTrue(result.output.contains("done"))
    }
    @Test fun smallAnimationJitterDoesNotInvalidateAnUnchangedLabel() = runTest {
        val d = FakeDeviceController(listOf(frame("A"), frame("A", x = 184), frame("done"), frame("done")))
        execute(d)
        assertEquals(1, d.calls.count { it.startsWith("swipe(") })
    }
    @Test fun unexpectedChangeBeforeDispatchNeverSwipes() = runTest {
        for (next in listOf(frame("A", "other"), frame("A", button = true), frame("A", x = 350),
            frame("B"), frame("A", x = 185), frame("A").copy(truncated = true), frame("done"))) {
            val d = FakeDeviceController(listOf(frame("A"), next))
            execute(d)
            assertFalse(d.calls.any { it.startsWith("swipe(") })
        }
    }
    @Test fun invalidProposalAndAlreadyCompleteCannotMove() = runTest {
        for (p in listOf(plan.copy(anchor="gone"), plan.copy(stop="A"), plan.copy(moves="LZ"),
            plan.copy(moves="R".repeat(9)), plan.copy(region=listOf(0, 0, 1000, 600)))) {
            val d = FakeDeviceController(listOf(frame("A")))
            execute(d, p)
            assertFalse(d.calls.any { it.startsWith("swipe(") })
        }
    }
    @Test fun firstDecisionUsesOrdinaryToolsWithoutLookupRoundTrip() = runTest {
        var turns = 0
        val main = object : ModelClient {
            override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>, onTextDelta: (String) -> Unit): ModelTurn {
                turns++
                assertTrue(tools.any { it.name == LookupPlanner.NAME })
                assertTrue(tools.any { it.name == SwipePlan.NAME })
                return ModelTurn("hello", emptyList(), null)
            }
        }
        val d = FakeDeviceController(listOf(frame("A")))
        val events = AgentLoop(main, ToolExecutor(d,FakeUserGate()), SteeringQueue(), enablePlans=true, lookupModel=main)
            .run(emptyList(), "An arbitrary request", false).toList()
        assertEquals(1, turns)
        assertEquals("hello", (events.last() as AgentEvent.Finished).summary)
        assertTrue(d.calls.isEmpty())
    }
}
