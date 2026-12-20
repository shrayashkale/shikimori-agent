package com.phoneuse.agent

import com.phoneuse.memory.AppRouteStore
import com.phoneuse.memory.InMemoryAppRouteStore
import com.phoneuse.memory.NavigationPath
import com.phoneuse.model.*
import com.phoneuse.screen.Bounds
import com.phoneuse.screen.ScreenSnapshot
import com.phoneuse.screen.TreeCompressor
import com.phoneuse.screen.UiNode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class NavigationExecutionTest {
    private val pkg = "org.example.index"
    private val plan = """{"launch":"Library","taps":[{"target":"Stats"}],"read_number":"Visits","summary":"{value} visits"}"""
    private fun row(text: String, i: Int, click: Boolean = false) =
        UiNode(3, listOf(i), if (click) "Button" else "TextView", text, null, null, null,
            Bounds(2, 100*i, 400, 90+100*i), clickable = click)
    private fun page(vararg nodes: UiNode) = ScreenSnapshot(pkg, 1080, 1920, nodes.toList())
    private val home = page(row("Home", 0), row("Stats", 1, true))
    private fun stats(value: String = "472") = page(row("Stats", 0), row("Visits: $value", 1))
    private fun phone(vararg screens: ScreenSnapshot) = FakeDeviceController(screens.toList()).apply {
        apps = listOf(AppInfo(pkg, "Library"))
    }
    private fun screen(s: ScreenSnapshot) = TreeCompressor.compress(s)

    @Test fun streamedLaunchPrecedesCompletionAndDoesNotDuplicateOrTapEarly() = runTest {
        val d = phone(home, home, stats(), stats())
        val model = object : ModelClient {
            override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>, onTextDelta: (String) -> Unit): ModelTurn {
                checkNotNull(kotlinx.coroutines.currentCoroutineContext()[LaunchObserver]).accept(StreamedLaunch("c", "Library"))
                delay(50)
                assertEquals(listOf("launchApp($pkg)"), d.calls.filter { it.startsWith("launchApp") })
                assertFalse(d.calls.any { it.startsWith("tap(") })
                return ModelTurn(null, listOf(InputItem.FunctionCall("c", "ui_plan", plan)), null)
            }
        }
        val events = AgentLoop(model, ToolExecutor(d, FakeUserGate()), SteeringQueue(), enablePlans = true,
            appTips = { null }, routes = InMemoryAppRouteStore()).run(emptyList(), "A request", false).toList()
        assertEquals(events.toString(), 1, d.calls.count { it.startsWith("launchApp") })
        assertEquals(1, events.filterIsInstance<AgentEvent.DeviceUse>().size)
        assertEquals("472 visits", (events.last() as AgentEvent.Finished).summary)
        val path = events.filterIsInstance<AgentEvent.DeviceTaskDone>().single().navigation!!
        assertEquals(NavigationPath(pkg, "Library", listOf("Stats"), "Visits"), path)
        assertFalse(path.encoded().contains("472"))
    }

    @Test fun aDifferentFinalPlanOrSteeringCannotUseTheEarlyLaunch() = runTest {
        for (change in listOf("steer", "different", "malformed")) {
            val d = phone(home)
            val queue = SteeringQueue()
            val runner = ModelPlans(ToolExecutor(d, FakeUserGate()), queue)
            assertTrue(runner.start(StreamedLaunch("c", "Library")))
            if (change == "steer") queue.post("stop")
            val args = when (change) {
                "different" -> plan.replace("Library", "Other")
                "malformed" -> plan.dropLast(1)
                else -> plan
            }
            val r = runner.run(InputItem.FunctionCall("c", "ui_plan", args), null) {}
            assertNull(r.finishedSummary)
            assertFalse(d.calls.any { it.startsWith("tap(") })
        }
    }

    @Test fun noEarlyLaunchForAmbiguousIconsOrPendingCorrection() = runTest {
        val d = phone(home)
        val q = SteeringQueue()
        val runner = ModelPlans(ToolExecutor(d, FakeUserGate()), q)
        d.apps = d.apps + AppInfo("other", "Library")
        assertFalse(runner.start(StreamedLaunch("id", "Library")))
        d.apps = d.apps.take(1)
        q.post("wait")
        assertFalse(runner.start(StreamedLaunch("id", "Library")))
        assertFalse(d.calls.any { it.startsWith("launchApp") })
    }

    @Test fun scalarMustBeUniqueProtectedAndStable() = runTest {
        val field = row("Visits: 472", 1)
        for (bad in listOf(stats("unavailable"), stats("471"), page(field.copy(password = true)),
            page(field, row("Visits: 472", 2)), page(field.copy(editable = true)), page(field.copy(covered = true)),
            stats().copy(systemWindowIds = setOf(3)), stats().copy(truncated = true))) {
            val d = phone(home, home, stats(), bad)
            val r = ModelPlans(ToolExecutor(d, FakeUserGate()), SteeringQueue())
                .run(InputItem.FunctionCall("call", "ui_plan", plan), null) {}
            assertNull(r.finishedSummary)
        }
    }

    @Test fun resumeUsesOnlyOneExactLiveAlternative() = runTest {
        val args = plan.replace(""""launch":"Library"""", """"resume":true""")
            .replace(""""target":"Stats"""", """"target":"Overview","alternatives":["Stats","Data"]""")
        val d = phone(home, home, home, stats(), stats())
        val executor = ToolExecutor(d, FakeUserGate())
        val result = ModelPlans(executor, SteeringQueue())
            .run(InputItem.FunctionCall("id", "ui_plan", args), executor.observe().screen) {}
        assertEquals(result.output, "472 visits", result.finishedSummary)
        assertEquals(1, d.calls.count { it.startsWith("tap(") })
        assertFalse(d.calls.any { it.startsWith("launchApp") })
    }

    @Test fun multipleMatchesSubstringsAndStatefulAlternativesCannotAdvance() = runTest {
        val args = plan.replace(""""target":"Stats"""", """"target":"Overview","alternatives":["Stats"]""")
        for (s in listOf(page(row("Overview", 0, true), row("Stats", 1, true)),
            page(row("More Stats", 0, true)), page(row("Stats", 0, true).copy(checkable = true)))) {
            val d = phone(s, s, stats(), stats())
            val result = ModelPlans(ToolExecutor(d, FakeUserGate()), SteeringQueue())
                .run(InputItem.FunctionCall("id", "ui_plan", args), null) {}
            assertNull(result.finishedSummary)
            assertFalse(d.calls.any { it.startsWith("tap(") })
        }
    }

    @Test fun canResumeOnlyFromAnObservedApp() = runTest {
        val d = phone(home)
        val r = ModelPlans(ToolExecutor(d, FakeUserGate()), SteeringQueue()).run(
            InputItem.FunctionCall("id", "ui_plan", plan.replace(""""launch":"Library"""", """"resume":true""")), null) {}
        assertNull(r.finishedSummary)
        assertTrue(d.calls.isEmpty())
    }

    @Test fun pathIsOnlyUntrustedContextAndTheModelChoosesWhatToDo() = runTest {
        val path = NavigationPath(pkg, "Library", listOf("Stats"))
        val store = object : AppRouteStore by InMemoryAppRouteStore() {
            override suspend fun recentNavigation() = listOf(path)
        }
        val d = phone(home)
        val model = object : ModelClient {
            override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>, onTextDelta: (String) -> Unit): ModelTurn {
                assertFalse(instructions.contains(pkg))
                assertTrue(input.filterIsInstance<InputItem.UserText>().first().text.contains(path.encoded()))
                return ModelTurn("No action", emptyList(), null)
            }
        }
        AgentLoop(model, ToolExecutor(d, FakeUserGate()), SteeringQueue(), enablePlans = true,
            appTips = { null }, routes = store).run(emptyList(), "unrelated", false).toList()
        assertTrue(d.calls.isEmpty())
    }

    @Test fun savedHintCannotClickARenamedOrAmbiguousMenuEvenIfTheModelReplaysIt() = runTest {
        val path = NavigationPath(pkg, "Library", listOf("Stats"), "Visits")
        for (memory in listOf(false, true)) {
            val store = object : AppRouteStore by InMemoryAppRouteStore() {
                override suspend fun recentNavigation() = if (memory) listOf(path) else emptyList()
            }
            for (changed in listOf(page(row("Overview", 0, true)),
                page(row("Stats", 0, true), row("Stats", 1, true)))) {
                val d = phone(changed)
                var turns = 0
                val model = object : ModelClient {
                    override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>,
                                              onTextDelta: (String) -> Unit): ModelTurn {
                        if (++turns > 1) return ModelTurn("replan", emptyList(), null)
                        assertEquals(memory, input.filterIsInstance<InputItem.UserText>().any { path.encoded() in it.text })
                        return ModelTurn(null, listOf(InputItem.FunctionCall("p", "ui_plan", plan)), null)
                    }
                }
                val events = AgentLoop(model, ToolExecutor(d, FakeUserGate()), SteeringQueue(), enablePlans = true,
                    appTips = { null }, routes = store).run(emptyList(), "Read visits", false).toList()
                assertEquals("replan", (events.last() as AgentEvent.Finished).summary)
                assertTrue(d.calls.any { it.startsWith("launchApp(") })
                assertFalse(d.calls.any { it.startsWith("tap(") || it.startsWith("click(") })
            }
        }
    }

    @Test fun noOpsAndAnimationDoNotPolluteThePath() {
        val trail = NavigationTrail()
        val first = screen(home)
        val moved = screen(page(row("Home", 0), row("Stats", 1, true).copy(bounds = Bounds(2, 110, 400, 200))))
        trail.opened(first, "Library")
        trail.tap(first, 2, first, true)
        assertNull(trail.result())
        trail.tap(moved, 2, screen(stats()), true)
        assertEquals(listOf("Stats"), trail.result()!!.targets)
    }

    @Test fun linksWritesSensitiveLabelsAndCrossAppTransitionsAreExcluded() {
        for (target in listOf("Record 2026", "Private@address", "Input\ntext", "Stats")) {
            val trail = NavigationTrail()
            val s = screen(page(row(target, 0, true)))
            trail.opened(s, "Library")
            trail.tap(s, 1, screen(page(row(target, 0))), target != "Stats")
            assertNull(trail.result())
        }
        val trail = NavigationTrail()
        trail.opened(screen(home), "Library")
        trail.tap(screen(home), 2, screen(stats().copy(packageName = "other")), true)
        assertNull(trail.result())
        assertNull(NavigationPath.decode(pkg, NavigationPath("other", "Library", listOf("Stats")).encoded()))
    }

    private class Draft(vararg val replies: String) : ModelClient {
        // The primary model now selects the first tool. Only follow-ups use the smaller client.
        var initial: Draft? = null
        var turns = 0
        var closed = false
        val seen = mutableListOf<List<InputItem>>()
        override fun endRun() { closed = true }
        override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>, onTextDelta: (String) -> Unit): ModelTurn {
            if (tools.any { it.name == LookupPlanner.NAME }) initial?.let { draft ->
                val proposal = draft.next(instructions, input, tools, onTextDelta)
                val args = proposal.calls.singleOrNull()?.argumentsJson ?: "invalid"
                return ModelTurn(null, listOf(InputItem.FunctionCall("lookup", LookupPlanner.NAME, args)), null)
            }
            seen += input
            val result = replies[turns++]
            return if (result.startsWith("{")) ModelTurn(null, listOf(InputItem.FunctionCall("id$turns", "ui_plan", result)), null)
                else ModelTurn(result, emptyList(), null)
        }
    }

    private val lookup = """{"launch":"Library","path":["Stats"],"fields":["Attendance","Visits"],"reply":"{value} visits"}"""
    private suspend fun runLookup(d: FakeDeviceController, draft: Draft, main: Draft, history: List<InputItem> = emptyList()) =
        AgentLoop(main.apply { initial = draft }, ToolExecutor(d, FakeUserGate()), SteeringQueue(), enablePlans = true, lookupModel = draft)
            .run(history, "A request", false).toList().filterIsInstance<AgentEvent.Finished>().single().summary

    @Test fun compactLookupNeedsFreshEvidenceForAlternativeCaption() = runTest {
        val d = phone(home, home, stats(), stats())
        val draft = Draft(lookup)
        val main = Draft()
        assertEquals("472 visits", runLookup(d, draft, main))
        assertEquals(0, main.turns)
        assertEquals(1, draft.turns)
        assertTrue(main.closed && draft.closed)
    }

    @Test fun compactLookupHasNoAuthorityToEmitTextOrSupplyUncheckedTools() = runTest {
        for (output in listOf("An unverified answer", lookup.replace("{value}", "123"),
            lookup.dropLast(1) + ""","uri":"https://example.org"}""",
            lookup.dropLast(1) + ""","risk":"change"}""", lookup.replace("Visits", "Bad\u0001label"))) {
            val d = phone(home)
            val main = Draft("Delegated")
            assertEquals(output, "Delegated", runLookup(d, Draft(output), main))
            assertTrue(d.calls.isEmpty())
            assertEquals(InputItem.UserText("A request"), main.seen.single().first())
            assertTrue(main.seen.single().none { it is InputItem.AssistantText })
        }
    }

    @Test fun compactLookupWillNotActOnAWriteOrControl() = runTest {
        // A word on the row decides nothing (the model judges risk); what the control is still does.
        for (s in listOf(page(row("Stats", 0, true).copy(checkable = true)),
            page(row("Stats", 0, true).copy(password = true)), page(row("Stats", 0, true).copy(editable = true)))) {
            val d = phone(s)
            val args = lookup.replace("Stats", s.roots.first().text!!)
            assertEquals("Review", runLookup(d, Draft(args, "pass"), Draft("Review")))
            assertFalse(d.calls.any { it.startsWith("tap(") })
        }
    }

    @Test fun compactPlannerCanRecoverFromAnUnknownMenuWithoutReceivingScreenValues() = runTest {
        val start = page(row("Confidential 234567", 0), row("Stats", 1, true))
        val d = phone(start, start, start, stats(), stats())
        val draft = Draft("""{"launch":"Library"}""", lookup.replace(""""launch":"Library",""", ""))
        assertEquals("472 visits", runLookup(d, draft, Draft()))
        val second = draft.seen.last().filterIsInstance<InputItem.UserText>().last().text
        assertTrue(second.contains("Stats"))
        assertFalse(second.contains("234567"))
        assertEquals(1, d.calls.count { it.startsWith("launchApp") })
    }

    @Test fun compactPlannerNeverInterceptsAnOngoingConversation() = runTest {
        val draft = Draft()
        assertEquals("Full", runLookup(phone(home), draft, Draft("Full"), listOf(InputItem.AssistantText("Earlier"))))
        assertEquals(0, draft.turns)
    }

    @Test fun followUpCanChooseMenusButCannotChangeTheAnswerContract() = runTest {
        val d = phone(home, home, home, stats(), stats()).apply { clickWorks = true }
        val launch = lookup.replace(""""path":["Stats"],""", "")
        val draft = Draft(launch, """{"path":["Stats"]}""")
        assertEquals("472 visits", runLookup(d, draft, Draft()))
        assertEquals(listOf("click(Stats)"), d.calls.filter { it.startsWith("click(") || it.startsWith("tap(") })

        val rejected = phone(home)
        val tampered = Draft(launch, """{"path":["Stats"],"fields":["Balance"],"reply":"{value}"}""")
        assertEquals("Review", runLookup(rejected, tampered, Draft("Review")))
        assertFalse(rejected.calls.any { it.startsWith("tap(") })
    }

    @Test fun redirectedAppDoesNotGetASecondMenuTurn() = runTest {
        val d = phone(home.copy(packageName = "other"))
        val draft = Draft("""{"launch":"Library"}""")
        assertEquals("Review", runLookup(d, draft, Draft("Review")))
        assertEquals(1, draft.turns)
        assertFalse(d.calls.any { it.startsWith("tap(") })
    }

    @Test fun numericCaptionMissMustNeverReturnAnUnrelatedValue() = runTest {
        val page = page(row("Stats", 0), row("Capacity: 547", 1))
        val d = phone(home, home, page, page)
        val main = Draft("Review")
        assertEquals("Review", runLookup(d, Draft(lookup), main))
        assertTrue(main.seen.single().filterIsInstance<InputItem.FunctionOutput>().any { it.output.contains("Capacity") })
    }

    @Test fun unexpectedCaptionNeedsExplicitGptAgreementAndFreshIdenticalDeviceEvidence() = runTest {
        val terminal = page(row("Stats", 0), row("Footfall: 809", 1))
        for (scenario in listOf("agree", "decline", "changed", "otherLabel", "crossApp", "blocked")) {
            val last = when (scenario) {
                "changed" -> page(row("Stats", 0), row("Footfall: 810", 1))
                "crossApp" -> terminal.copy(packageName = "other")
                else -> terminal
            }
            val d = phone(home, home, home, terminal, terminal, last)
            val device = object : DeviceController by d {
                override fun screenRevision() = 1L
                var checks = 0
                override suspend fun canCaptureScreen() = ++checks < 3 || scenario != "blocked"
            }
            val answer = when (scenario) {
                "decline" -> "pass"
                "otherLabel" -> """{"caption":"Other"}"""
                else -> """{"caption":"Footfall"}"""
            }
            val draft = Draft(lookup, answer)
            val main = Draft("Review")
            val events = AgentLoop(main.apply { initial = draft }, ToolExecutor(device, FakeUserGate()), SteeringQueue(), enablePlans = true, lookupModel = draft)
                .run(emptyList(), "How many visitors?", false).toList()
            val question = draft.seen.last().filterIsInstance<InputItem.UserText>().last().text
            assertTrue(question, question.contains("Footfall"))
            assertFalse(question.contains("809"))
            assertEquals(scenario, if (scenario == "agree") "809 visits" else "Review",
                (events.last() as AgentEvent.Finished).summary)
            assertEquals(1, d.calls.count { it.startsWith("tap(") })
        }
    }

    @Test fun structureMergesOnlyCommonPrefixesAndValidatesScrollDepth() {
        val path = NavigationPath(pkg, "Library", listOf("Art", "Blue"), scrolls = listOf(1, 0), control = true)
        val second = path.copy(targets = listOf("Art", "Green"))
        val other = path.copy(panel = "android.settings.SETTINGS")
        val note = checkNotNull(NavigationPath.note(listOf(path, second, other)))
        assertEquals(2, Regex("Art").findAll(note).count())
        assertEquals(2, Regex("scrollDown").findAll(note).count())
        assertTrue("Green" in note && "Blue" in note && "checkable" in note)
        assertNull(NavigationPath.decode(pkg, path.copy(scrolls = listOf(2)).encoded()))
        assertNull(NavigationPath.decode(pkg, path.copy(scrolls = listOf(0, 4)).encoded()))
        assertNull(NavigationPath.decode(pkg, path.copy(panel = "https://example.org").encoded()))
        assertNull(NavigationPath.decode(pkg, path.copy(targets = listOf("Art", "1234")).encoded()))
    }
}
