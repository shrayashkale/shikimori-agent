package com.phoneuse.agent

import com.phoneuse.model.*
import com.phoneuse.phone.ControlsTool
import com.phoneuse.phone.FakeControls
import com.phoneuse.phone.VolumeStream
import com.phoneuse.risk.RiskCategory
import com.phoneuse.screen.Bounds
import com.phoneuse.screen.ScreenSnapshot
import com.phoneuse.screen.UiNode
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ModelPlansTest {
    private val controls = FakeControls()
    private val steering = SteeringQueue()
    private val phone = PhoneAccess(null, null, null, controls = ControlsTool(controls))
    private val app = "org.example.planner"
    private val icon = AppInfo(app, "Notebook")
    private val plan = """{"app":"Notebook","taps":[{"target":"Paper"},{"target":"Linen","checked":true}],"summary":"Linen selected"}"""
    private fun page(vararg names: String, state: Boolean? = null, pkg: String = app) =
        ScreenSnapshot(pkg, 1080, 1920, names.mapIndexed { i, label ->
            UiNode(1, listOf(i), "Button", label, null, null, null, Bounds(20, 100*i, 500, 90+100*i),
                clickable = true, checkable = state != null, checked = state == true)
        })
    private val first = page("Paper")
    private val second = page("Linen", state = false)
    private val done = page("Linen", state = true)
    private fun device(vararg screens: ScreenSnapshot) = FakeDeviceController(screens.toList()).apply { apps = listOf(icon) }
    private fun FakeDeviceController.taps() = calls.count { it.startsWith("tap(") }
    private fun executor(d: DeviceController, gate: UserGate = FakeUserGate()) = ToolExecutor(d, gate, phone = phone)
    private suspend fun run(d: DeviceController, json: String = plan, gate: UserGate = FakeUserGate(), tool: String = ModelPlans.UI) =
        ModelPlans(executor(d, gate), steering).run(InputItem.FunctionCall("id", tool, json), null) {}
    private suspend fun native(json: String) = run(device(first), json, tool = ModelPlans.DEVICE)

    private class Script(val name: String, val args: String) : ModelClient {
        val inputs = mutableListOf<List<InputItem>>()
        override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>, onTextDelta: (String) -> Unit): ModelTurn {
            inputs.add(input.toList())
            check(tools.any { it.name == name })
            return if (inputs.size == 1) ModelTurn(null, listOf(InputItem.FunctionCall("id", name, args)), null)
                else ModelTurn("replanned", emptyList(), null)
        }
    }

    @Test fun modelDecidesEvenForPreviouslyRecognizedWording() = runTest {
        val m = Script("device_plan", """{"reply":"Charge {battery.percent}%"}""")
        val events = AgentLoop(m, executor(device(first)), steering, enablePlans = true)
            .run(emptyList(), "Set media volume to 60%", false).toList()
        assertEquals(1, m.inputs.size)
        assertTrue(controls.changes.isEmpty())
        assertEquals("Charge 82%", (events.last() as AgentEvent.Finished).summary)
    }

    @Test fun oneTurnCompletesPreviouslyUnknownAppAndLabels() = runTest {
        val m = Script("ui_plan", plan)
        val d = device(first, first, second, second, done, done)
        val events = AgentLoop(m, executor(d), steering, enablePlans = true).run(emptyList(), "Use a linen background", false).toList()
        assertEquals(1, m.inputs.size)
        assertEquals(2, d.taps())
        assertEquals("Linen selected", (events.last() as AgentEvent.Finished).summary)
    }

    @Test fun missingTargetReturnsActualScreenToModelAndSkipsSuffix() = runTest {
        val m = Script("ui_plan", plan)
        val d = device(first, first, page("Unexpected dialog"))
        val events = AgentLoop(m, executor(d), steering, enablePlans = true).run(emptyList(), "Use a linen background", false).toList()
        assertEquals(1, d.taps())
        assertEquals(2, m.inputs.size)
        val output = m.inputs.last().filterIsInstance<InputItem.FunctionOutput>().single().output
        assertTrue(output.contains("Unexpected dialog") && output.contains("1 taps dispatched"))
        assertEquals("replanned", (events.last() as AgentEvent.Finished).summary)
    }

    @Test fun revealDoesNotTouchAnIdenticallyNamedLinkOnAnotherPage() = runTest {
        val doc = UiNode(1, listOf(1), "android.webkit.WebView", "Page", null, null, null,
            Bounds(0, 100, 1080, 1920), scrollable = true, children = listOf(
                UiNode(1, listOf(1, 0), "Button", "Read", null, null, null,
                    Bounds(10, 150, 400, 230), clickable = true)))
        val address = UiNode(1, listOf(0), "EditText", "other.example", null, null, null,
            Bounds(0, 0, 1080, 90), editable = true)
        val d = device(ScreenSnapshot(app, 1080, 1920, listOf(address, doc)))
        val result = run(d, """{"app":"$app","uri":"https://library.example/","taps":[{"target":"Read","reveal":true}]}""")
        assertTrue(d.calls.any { it.startsWith("openUri(") })
        assertFalse(d.calls.any { it.startsWith("scroll(") })
        assertEquals(0, d.taps())
        assertNull(result.finishedSummary)
    }

    @Test fun revealLimitsScrollingAndRechecksTheAddressOnEachAttempt() = runTest {
        fun web(host: String) = ScreenSnapshot(app, 1080, 1920, listOf(
            UiNode(1, listOf(0), "EditText", host, null, null, null, Bounds(0, 0, 1080, 90), editable = true),
            UiNode(1, listOf(1), "android.webkit.WebView", "Page", null, null, null,
                Bounds(0, 100, 1080, 1920), scrollable = true, moreAfter = true)))
        val page = web("library.example")
        for (changed in listOf(true, false)) {
            val d = device(page)
            d.snapshotHook = {
                if (changed && d.calls.any { it.startsWith("scroll(") }) web("other.example") else page
            }
            val result = run(d, """{"app":"$app","uri":"https://library.example/","taps":[{"target":"Read","reveal":true}]}""")
            assertEquals(result.output, if (changed) 1 else 2, d.calls.count { it.startsWith("scroll(") })
            assertEquals(0, d.taps())
            assertNull(result.finishedSummary)
        }
    }

    @Test fun aLinkThatMovesOffscreenBeforeDispatchCanBeRevealedOnTheSamePageOnly() = runTest {
        val address = UiNode(1, listOf(0), "EditText", "library.example", null, null, null,
            Bounds(0, 0, 1080, 90), editable = true)
        val link = UiNode(1, listOf(1, 0), "Button", "Read", null, null, null,
            Bounds(10, 150, 400, 230), clickable = true)
        val web = UiNode(1, listOf(1), "android.webkit.WebView", "Page", null, null, null,
            Bounds(0, 100, 1080, 1920), scrollable = true, moreAfter = true)
        fun view(doc: UiNode) = ScreenSnapshot(app, 1080, 1920, listOf(address, doc))
        val initial = view(web.copy(children = listOf(link)))
        val moved = view(web)
        val json = """{"app":"$app","uri":"https://library.example/","taps":[{"target":"Read","reveal":true}]}"""
        val d = device(initial, moved, moved, initial, initial, moved)
        val result = run(d, json)
        assertEquals(result.output, 1, d.calls.count { it.startsWith("scroll(") })
        assertEquals(result.output, 1, d.taps())
        assertNull(result.finishedSummary)

        val replaced = device(initial, view(web.copy(path = listOf(2))))
        run(replaced, json)
        assertFalse(replaced.calls.any { it.startsWith("scroll(") })
        assertEquals(0, replaced.taps())
    }

    @Test fun headingMustBeUniqueVisibleAndAgreeWithTheNewDocument() = runTest {
        val address = UiNode(1, listOf(0), "EditText", "library.example", null, null, null,
            Bounds(0, 0, 1080, 90), editable = true)
        val link = UiNode(1, listOf(1, 0), "Button", "Read", null, null, null,
            Bounds(10, 150, 400, 230), clickable = true)
        val heading = link.copy(className = "TextView", text = "Catalogue", clickable = false, heading = true)
        val web = UiNode(1, listOf(1), "android.webkit.WebView", "Page", null, null, null,
            Bounds(0, 100, 1080, 1920), scrollable = true, children = listOf(link))
        val start = ScreenSnapshot(app, 1080, 1920, listOf(address, web))
        val json = """{"app":"$app","uri":"https://library.example/","taps":[{"target":"Read","reveal":true}],"read_heading":true}"""
        val wrapped = heading.copy(text = null, children = listOf(heading.copy(path = listOf(1, 0, 0), heading = false)))
        for (children in listOf(listOf(heading), listOf(wrapped), listOf(heading.copy(text = "Another page")),
            listOf(heading.copy(heading = false)), listOf(heading.copy(clickable = true)),
            listOf(heading, heading.copy(path = listOf(1, 1))))) {
            val end = start.copy(roots = listOf(address.copy(text = "library.example/books"),
                web.copy(text = "Catalogue", children = children)))
            val d = device(start)
            var pending = 0
            d.snapshotHook = {
                if (d.taps() == 0) start else if (++pending < 6) start.copy(
                    roots = listOf(address, web.copy(children = listOf(link.copy(focused = true)))))
                else end
            }
            val live = object : DeviceController by d { override fun screenRevision() = 1L }
            val result = run(live, json)
            assertEquals(1, d.taps())
            assertEquals(result.output, if (children == listOf(heading) || children == listOf(wrapped)) "Catalogue" else null, result.finishedSummary)
        }
    }

    @Test fun aReboundCheckableControlUsesOneNodeActionWithIndependentConfirmation() = runTest {
        val d = device(second)
        var clicks = 0
        var confirmations = 0
        val live = object : DeviceController by d {
            override fun screenRevision() = 1L
            override suspend fun snapshot() = if (clicks == 0) second else done
            override suspend fun confirmationSnapshot(): ScreenSnapshot {
                confirmations++
                return snapshot()
            }
            override suspend fun clickMenu(node: UiNode): Boolean {
                assertEquals("Linen", node.text)
                clicks++
                return true
            }
        }
        val result = run(live, """{"app":"Notebook","taps":[{"target":"Linen","checked":true}],"summary":"Selected"}""")
        assertEquals(result.output, "Selected", result.finishedSummary)
        assertTrue(confirmations >= 2)
        assertEquals(1, clicks)
        assertEquals(0, d.taps())
    }

    @Test fun checkedStateIsIdempotentAndReverified() = runTest {
        val d = device(first, first, done)
        assertEquals("Linen selected", run(d).finishedSummary)
        assertEquals(1, d.taps())
        val stale = device(first, first, done, second)
        assertNull(run(stale).finishedSummary)
        assertEquals(1, stale.taps())
    }

    @Test fun unchangedAfterWriteNeverRetries() = runTest {
        val d = device(first, first, second)
        assertNull(run(d).finishedSummary)
        assertEquals(2, d.taps())
    }

    @Test fun aPreexistingButtonCannotProveNavigationToAnotherScreen() = runTest {
        val both = page("Paper", "Linen")
        val args = """{"app":"Notebook","taps":[{"target":"Paper"},{"target":"Linen"}],"visible":"Ready","summary":"Done"}"""
        for (after in listOf(both, page("Paper", "Linen", "Clock"))) {
            val d = device(both, both, after)
            val result = run(d, args)
            assertNull(result.finishedSummary)
            assertEquals(1, d.taps())
            assertTrue(result.output.contains("STOPPED"))
        }
    }

    @Test fun onlyAnExplicitStateCanSelectTheUniqueSwitchInItsOwnRow() = runTest {
        fun pref(on: Boolean, path: List<Int> = listOf(1, 0), window: Int = 1): ScreenSnapshot {
            val toggle = page("Print", state = on).roots.single().copy(
                className = "android.widget.Switch", windowId = window, path = path, bounds = Bounds(400, 10, 480, 70))
            return page("Print").copy(roots = listOf(page("Print").roots.single().copy(
                className = "android.widget.LinearLayout", path = listOf(1), children = listOf(toggle))))
        }
        val args = """{"app":"Notebook","taps":[{"target":"Print","checked":true,"risk":"change","effect":"Enable print"}],"summary":"Enabled"}"""
        val d = device(pref(false), pref(false), pref(true), pref(true))
        assertEquals("Enabled", run(d, args).finishedSummary)
        assertEquals(1, d.taps())
        for (other in listOf(pref(false, listOf(2, 0)), pref(false, window = 2))) {
            val bad = device(other)
            assertNull(run(bad, args).finishedSummary)
            assertEquals(0, bad.taps())
        }
    }

    @Test fun aNameSharedByAButtonAndASwitchIsAmbiguous() = runTest {
        val mixed = page("Paper", "Paper")
        val d = device(mixed.copy(roots = listOf(mixed.roots[0], mixed.roots[1].copy(checkable = true))))
        assertNull(run(d).finishedSummary)
        assertEquals(0, d.taps())
    }

    @Test fun aNewGuardCanDistinguishARepeatedTargetOnTheNextScreen() = runTest {
        val source = page("Paper", "More")
        val destination = page("Library", "More")
        val args = """{"app":"Notebook","taps":[{"target":"Paper"},{"target":"More","if_visible":"Library"}],"visible":"Styles","summary":"Done"}"""
        val d = device(source, source, destination, destination, page("Styles"))
        assertEquals("Done", run(d, args).finishedSummary)
        assertEquals(2, d.taps())
        val oldGuard = page("Paper", "Library", "More")
        val stale = device(oldGuard, oldGuard, destination)
        assertNull(run(stale, args).finishedSummary)
        assertEquals(1, stale.taps())
    }

    @Test fun overlongPlanAndInvalidLaterTargetFailBeforeLaunching() = runTest {
        val tooMany = List(9) { """{"target":"Paper"}""" }.joinToString(",")
        for (steps in listOf(tooMany, """{"target":"Paper"},{"target":""}""")) {
            val d = device(first)
            val result = run(d, """{"app":"Notebook","taps":[$steps]}""")
            assertTrue(result.output.startsWith("STOPPED"))
            assertTrue(d.calls.isEmpty())
        }
    }

    @Test fun wrongPackageDuplicateStaleSystemOrProtectedNeverTapped() = runTest {
        for (s in listOf(page("Paper", pkg = "other"), page("Paper", "Paper"), page("Paper plus"),
            first.copy(truncated = true), first.copy(systemWindowIds = setOf(1)), first.copy(activeIsSystem = true))) {
            for (d in listOf(device(s), device(first, s))) {
                assertNull(run(d).finishedSummary)
                assertEquals(0, d.taps())
            }
        }
        val d = device(first).apply { screenshotResult = null }
        assertNull(run(d).finishedSummary)
        assertEquals(0, d.taps())
    }

    @Test fun ambiguousAppOrMalformedPlanRejectedUpFront() = runTest {
        val d = device(first).apply { apps = listOf(icon, AppInfo("another", icon.label)) }
        assertNull(run(d).finishedSummary)
        assertFalse(d.calls.any { it.startsWith("launchApp") })
        for (args in listOf(plan.replace("true", "42"), plan.replace("checked", "unexpected"),
            plan.replace("Linen", ""), plan.replace("checked", "x"))) {
            val bad = device(first)
            assertNull(run(bad, args).finishedSummary)
            assertTrue(bad.calls.isEmpty())
        }
    }

    @Test fun aPlanCannotCarryADeclaredDeletion() = runTest {
        // Plans only navigate and change settings; a step the model declares as anything else is refused whole.
        val question = plan.replace("Paper", "Delete permanently\",\"risk\":\"delete")
        val d = device(page("Delete permanently"))
        val gate = FakeUserGate()
        run(d, question, gate)
        assertEquals(0, gate.confirms.size)
        assertEquals(0, d.taps())
    }

    @Test fun measuredValuesAreInsertedAfterAllRequestedChanges() = runTest {
        val reply = native("""{"set_volume":{"media":50,"alarm":43},"reply":"{volume.media}% {volume.alarm}% {do_not_disturb|on|off}"}""")
        assertEquals("53% 43% off", reply.finishedSummary)
        assertEquals(2, controls.changes.size)
    }

    @Test fun invalidOrMissingBindingsAndMissingStatusCauseNoWrites() = runTest {
        for (body in listOf("no binding", "{volume.media", "{volume.media} {not_a_field}", "{volume.media|on|off}")) {
            assertNull(native("""{"set_volume":{"media":70},"reply":"$body"}""").finishedSummary)
        }
        controls.broken = setOf("volume")
        assertNull(native("""{"set_volume":{"media":70},"reply":"{volume.media}"}""").finishedSummary)
        assertTrue(controls.changes.isEmpty())
    }

    @Test fun radioRowsNeedASelectedDescendantNotMerelyVisibleText() = runTest {
        fun radio(selected: Boolean): ScreenSnapshot {
            val choice = page("Saffron")
            val row = choice.roots.single()
            val indicator = row.copy(path = listOf(0, 0), className = "android.widget.RadioButton",
                text = null, clickable = false, checkable = true, checked = selected)
            return choice.copy(roots = listOf(row.copy(children = listOf(indicator))))
        }
        val args = """{"app":"Notebook","taps":[{"target":"Saffron"}],"visible":"Saffron","summary":"Colour set"}"""
        val d = device(radio(false), radio(false), radio(true))
        assertEquals("Colour set", run(d, args).finishedSummary)
        assertEquals(1, d.taps())
        val unchanged = device(radio(false))
        assertNull(run(unchanged, args).finishedSummary)
        assertEquals(1, unchanged.taps())
        val unknownSwitch = device(page("Saffron", state = false))
        assertNull(run(unknownSwitch, args).finishedSummary)
        assertEquals(0, unknownSwitch.taps())
    }

    @Test fun labelOnOneBranchCountsAsOneWitnessButSeparateMatchesDoNot() = runTest {
        val word = page("Overview").roots.single().copy(clickable = false)
        val view = first.copy(roots = listOf(word.copy(children = listOf(word.copy(path = listOf(0, 0))))))
        val json = """{"app":"Notebook","taps":[{"target":"Paper"}],"visible":"Overview","summary":"Viewing"}"""
        assertEquals("Viewing", run(device(first, first, view), json).finishedSummary)
        assertNull(run(device(first, first, page("Overview", "Overview")), json).finishedSummary)
        assertNull(run(device(page("Paper", "Overview")), json).finishedSummary)
    }

    @Test fun aTransientMatchCannotAdvanceAnEventDrivenPlan() = runTest {
        val fake = device(first, page("Unexpected prompt"))
        val live = object : DeviceController by fake {
            override fun screenRevision() = 1L
        }
        assertNull(run(live).finishedSummary)
        assertEquals(0, fake.taps())
    }

    @Test fun eventDrivenPlanStillRequiresCapturePermission() = runTest {
        val fake = device(first).apply { screenshotResult = null }
        val live = object : DeviceController by fake {
            override fun screenRevision() = 1L
        }
        assertNull(run(live).finishedSummary)
        assertEquals(0, fake.taps())
        assertTrue("screenshot()" in fake.calls)
    }

    @Test fun partialDeviceWriteStopsWithoutDispatchingRemainingActions() = runTest {
        controls.min[VolumeStream.MEDIA] = 8
        val r = native("""{"set_volume":{"media":10,"alarm":43},"reply":"{volume.media}% {volume.alarm}%"}""")
        assertNull(r.finishedSummary)
        assertEquals(listOf("media=2"), controls.changes)
        assertEquals(8, controls.levels[VolumeStream.MEDIA])
    }

    @Test fun invalidGuardDoesNotTapOnALookalikeScreen() = runTest {
        val args = plan.replace(""""target":"Paper"""", """"target":"Paper","if_visible":"Library"""")
        val d = device(page("Paper", "Library"), page("Paper", "Trash"))
        assertNull(run(d, args).finishedSummary)
        assertEquals(0, d.taps())
    }

    @Test fun noSideEffectsWhenPlanIsMixedWithOtherCalls() = runTest {
        val m = object : ModelClient {
            var turns = 0
            override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>, onTextDelta: (String) -> Unit): ModelTurn {
                return if (++turns == 1) ModelTurn(null, listOf(
                    InputItem.FunctionCall("a", ModelPlans.UI, plan), InputItem.FunctionCall("b", "finish", """{"summary":"premature"}""")
                ), null) else ModelTurn("replanned", emptyList(), null)
            }
        }
        val d = device(first)
        val events = AgentLoop(m, executor(d), steering, enablePlans = true).run(emptyList(), "New paper", false).toList()
        assertTrue(d.calls.isEmpty())
        assertEquals("replanned", (events.last() as AgentEvent.Finished).summary)
    }

    @Test fun openingAloneNeverFinishesAnActionInsideAnApp() = runTest {
        val m = Script("ui_plan", """{"app":"Notebook","summary":"Opened Notebook"}""")
        val d = device(first)
        val events = AgentLoop(m, executor(d), steering, enablePlans = true).run(emptyList(), "Archive notes", false).toList()
        assertEquals(2, m.inputs.size)
        assertTrue(m.inputs.last().filterIsInstance<InputItem.FunctionOutput>().single().output.contains("Paper"))
        assertEquals("replanned", (events.last() as AgentEvent.Finished).summary)
    }

    @Test fun explicitPartialNavigationReturnsTheNewScreenInsteadOfFinishing() = runTest {
        val d = device(first, first, second)
        val result = run(d, """{"app":"Notebook","taps":[{"target":"Paper"}]}""")
        assertNull(result.finishedSummary)
        assertTrue(result.output.contains("Linen"))
        assertEquals(1, d.taps())
    }

    private val fork = """{"app":"Notebook","routes":[[{"target":"Paper"},{"target":"Linen","checked":true}],[{"target":"Ink"},{"target":"Black","checked":true}]],"summary":"Selected"}"""

    @Test fun committedRouteDependsOnLiveScreenAndSupportsSharedPrefix() = runTest {
        for ((menu, choice) in listOf("Paper" to "Linen", "Ink" to "Black")) {
            val branch = page(menu)
            val off = page(choice, state = false)
            val on = page(choice, state = true)
            val d = device(branch, branch, off, off, on, on)
            val result = run(d, fork)
            assertEquals(result.output, "Selected", result.finishedSummary)
            assertEquals(2, d.taps())

            val root = page("Styles")
            val nested = device(root, root, branch, branch, off, off, on, on)
            val prefixed = fork.replace(""""routes"""", """"taps":[{"target":"Styles"}],"routes"""")
            assertEquals("Selected", run(nested, prefixed).finishedSummary)
            assertEquals(3, nested.taps())
        }
    }

    @Test fun ambiguousMissingOrChangedRouteNeverTaps() = runTest {
        for (s in listOf(page("Ink", "Paper"), page("Paper", "Paper"), page("Nothing"),
            first.copy(truncated = true), first.copy(activeIsSystem = true), page("Paper", pkg = "other"))) {
            val d = device(s)
            assertNull(run(d, fork).finishedSummary)
            assertEquals(0, d.taps())
        }
        for (fresh in listOf(page("Ink"), page("Paper", "Ink"))) {
            val d = device(first, fresh)
            assertNull(run(d, fork).finishedSummary)
            assertEquals(0, d.taps())
        }
    }

    @Test fun routeNeverBacktracksOrReplaysAnUnverifiedWrite() = runTest {
        val wrong = device(first, first, page("Ink"))
        assertNull(run(wrong, fork).finishedSummary)
        assertEquals(1, wrong.taps())
        val unchanged = device(first, first, second, second, second)
        assertNull(run(unchanged, fork).finishedSummary)
        assertEquals(2, unchanged.taps())
    }

    @Test fun invalidUnchosenRouteOrUnsafePrefixStopsBeforeOpening() = runTest {
        for (bad in listOf(fork.replace("Black", ""), fork.replace("Ink", "Paper"),
            fork.replace(""""routes"""", """"taps":[{"target":"A","checked":true}],"routes""""),
            fork.replace(""""Black","checked":true""", """"Black""""),
            fork.replace(""""Ink"""", """"Ink","reveal":true"""),
            fork.replace("[{\"target\":\"Ink\"}", "[] , [{\"target\":\"Ink\"}"))) {
            val d = device(first)
            assertNull(run(d, bad).finishedSummary)
            assertTrue(d.calls.toString(), d.calls.isEmpty())
        }
    }

    @Test fun aVisibleOptionBeforeTheForkCannotProveSuccessfulNavigation() = runTest {
        val root = page("Styles", "Paper")
        val d = device(root, root, first, first, second, second, done)
        val result = run(d, fork.replace(""""routes"""", """"taps":[{"target":"Styles"}],"routes""""))
        assertNull(result.finishedSummary)
        assertEquals(1, d.taps())
    }

    @Test fun forkRefusesADeclaredDeletionAndCannotContinueAfterSteering() = runTest {
        val question = fork.replace("Paper", "Delete permanently\",\"risk\":\"delete")
        val d = device(page("Delete permanently"))
        val gate = FakeUserGate()
        run(d, question, gate)
        assertEquals(0, gate.confirms.size)
        assertEquals(0, d.taps())
        val d2 = device(first, first, second).apply {
            snapshotHook = { snapshot ->
                if (snapshot == second) steering.post("stop")
                snapshot
            }
        }
        assertNull(run(d2, fork).finishedSummary)
        assertEquals(1, d2.taps())
    }

    @Test fun singleStepBranchChecksActualStateEvenWhenAlreadySelected() = runTest {
        val json = """{"app":"Notebook","routes":[[{"target":"Linen","checked":true}],[{"target":"Ink","checked":true}]],"summary":"Selected"}"""
        val same = device(done, done)
        assertEquals("Selected", run(same, json).finishedSummary)
        assertEquals(0, same.taps())
        for (changed in listOf(second, page("Linen", "Ink", state = true))) {
            val stale = device(done, changed)
            assertNull(run(stale, json).finishedSummary)
            assertEquals(0, stale.taps())
        }
    }

    private fun listPage(label: String, more: Boolean, window: Int = 1): ScreenSnapshot {
        val item = page(label).roots.single().copy(path = listOf(0, 0), windowId = window)
        val list = item.copy(className = "androidx.recyclerview.widget.RecyclerView", path = listOf(0),
            text = null, clickable = false, scrollable = true, moreAfter = more,
            bounds = Bounds(0, 0, 1080, 1920), children = listOf(item))
        return first.copy(roots = listOf(list))
    }

    @Test fun searchContinuesWithinTheOriginalList() = runTest {
        val start = listPage("Other", true)
        val found = listPage("Paper", false)
        val d = device(start, start, found, found, second, second, done, done)
        val result = run(d)
        assertEquals(result.output + d.calls, "Linen selected", result.finishedSummary)
        assertEquals(1, d.calls.count { it == "scroll(node,down)" })
        assertEquals(2, d.taps())
    }

    @Test fun neverFollowAResultInAnotherWindowOrAboveTheList() = runTest {
        val start = listPage("Other", true)
        val end = listPage("Other", false)
        val above = end.copy(roots = end.roots + first.roots.single().copy(path = listOf(1)))
        for (next in listOf(listPage("Paper", false, 2), above, start, end)) {
            val d = device(start, start, next)
            assertNull(run(d).finishedSummary)
            assertEquals(0, d.taps())
            assertTrue(d.calls.count { it.startsWith("scroll(") } in 1..3)
        }
    }

    private val action = "android.settings.SOUND_SETTINGS"
    private var opened = 0
    private fun panelDevice(d: DeviceController) = object : DeviceController by d {
        override suspend fun panelPackage(action: String) = app
        override suspend fun openPanel(action: String, pkg: String): Boolean {
            opened++
            return true
        }
    }

    @Test fun committedPanelOnlyOpensOnceAndWaitsForFinalPlan() = runTest {
        val d = device(first, first, second, second, done, done)
        val plans = ModelPlans(executor(panelDevice(d)), steering)
        assertTrue(plans.start(StreamedLaunch("id", action, true)))
        assertEquals(1, opened)
        assertEquals(0, d.taps())
        val args = plan.replace("\"app\":\"Notebook\"", "\"panel\":\"$action\"")
        val result = plans.run(InputItem.FunctionCall("id", ModelPlans.UI, args), null) {}
        assertEquals(result.output, "Linen selected", result.finishedSummary)
        assertEquals(1, opened)
        assertEquals(2, d.taps())
    }

    @Test fun changedStreamedPanelNeverAuthorizesTaps() = runTest {
        val d = device(first)
        val plans = ModelPlans(executor(panelDevice(d)), steering)
        assertTrue(plans.start(StreamedLaunch("id", action, true)))
        val args = plan.replace("\"app\":\"Notebook\"", "\"panel\":\"android.settings.SETTINGS\"")
        assertNull(plans.run(InputItem.FunctionCall("id", ModelPlans.UI, args), null) {}.finishedSummary)
        assertEquals(0, d.taps())
        assertEquals(1, opened)
    }

    private val nested = """{"panel":"$action","taps":[{"target":"Paper","inside":"Linen","checked":true,"risk":"change","effect":"Set Linen"}],"summary":"Done"}"""
    private fun child(label: String, control: String): ScreenSnapshot {
        val nodes = page(label, control).roots
        return first.copy(roots = listOf(nodes[0].copy(clickable = false), nodes[1].copy(checkable = true)))
    }

    @Test fun unverifiedSubpageDoesNotWriteOrGoBack() = runTest {
        val d = device(first, first, first, child("Different", "Linen"))
        assertNull(run(panelDevice(d), nested).finishedSummary)
        assertEquals(1, d.taps())
        assertFalse("globalAction(BACK)" in d.calls)
    }

    @Test fun missingInnerControlReturnsOnlyFromConfirmedSubpage() = runTest {
        val inside = child("Paper", "Other")
        val d = device(first, first, first, inside, inside, first)
        val result = run(panelDevice(d), nested)
        assertNull(result.finishedSummary)
        assertEquals(1, d.taps())
        assertEquals(result.output + d.calls, 1, d.calls.count { it == "globalAction(BACK)" })
    }

    @Test fun nestedPanelChecksTheChildBeforeChangingIt() = runTest {
        val inside = child("Paper", "Linen")
        val after = inside.copy(roots = inside.roots.map { if (it.checkable) it.copy(checked = true) else it })
        val d = device(first, first, first, inside, inside, after, after)
        val result = run(panelDevice(d), nested)
        assertEquals(result.output + d.calls, "Done", result.finishedSummary)
        assertEquals(2, d.taps())
    }

    @Test fun searchHasASharedThreeScrollBudget() = runTest {
        val pages = listOf("One", "Two", "Three", "Four", "Paper").map { listPage(it, true) }
        val d = device(*pages.flatMap { listOf(it, it) }.toTypedArray())
        assertNull(run(d).finishedSummary)
        assertEquals(3, d.calls.count { it == "scroll(node,down)" })
        assertEquals(0, d.taps())
    }

    @Test fun searchRejectsCompetingListsInputAndEmbeddedPages() = runTest {
        val start = listPage("Other", true)
        val list = start.roots.single()
        val other = list.copy(path = listOf(1))
        for (s in listOf(start.copy(roots = listOf(list, other)),
            start.copy(roots = listOf(list.copy(className = "android.webkit.WebView"))),
            start.copy(roots = listOf(list, first.roots.single().copy(path = listOf(1), text = "Name", editable = true))),
            start.copy(truncated = true))) {
            val d = device(s)
            assertNull(run(d).finishedSummary)
            assertFalse(d.calls.any { it.startsWith("scroll(") })
            assertEquals(0, d.taps())
        }
    }

    @Test fun verifiedStructureUsesObservedLabelsAndExcludesCurrentState() = runTest {
        val start = listPage("Other", true)
        val found = listPage("Paper", false)
        val d = device(start, start, found, found, second, second, done, done)
        val exec = executor(d).apply { trail = NavigationTrail() }
        val args = plan.replace("\"app\"", "\"launch\"").replace("\"Paper\"", "\"Foil\",\"alternatives\":[\"Paper\"]")
        val result = ModelPlans(exec, steering).run(InputItem.FunctionCall("id", ModelPlans.UI, args), null) {}
        assertEquals("Linen selected", result.finishedSummary)
        val path = checkNotNull(exec.trail?.result())
        assertEquals(listOf("Paper", "Linen"), path.targets)
        assertEquals(listOf(1, 0), path.scrolls)
        assertTrue(path.control)
        assertFalse(path.encoded().contains("checked"))
    }

    private fun viewport(label: String, above: Boolean, below: Boolean, clock: String = "12"): ScreenSnapshot {
        val list = listPage(label, below).roots.single().copy(moreBefore = above)
        val status = first.roots.single().copy(path = listOf(1), text = clock, clickable = false)
        return first.copy(roots = listOf(list, status))
    }

    @Test fun restoredListFollowsTheOnlyAvailableDirectionWithoutAnotherModelTurn() = runTest {
        val end = viewport("Bottom", true, false)
        val mid = viewport("Middle", true, true)
        val top = viewport("Paper", false, true)
        val d = device(end, end, mid, mid, top, top, second, second, done, done)
        val m = Script("ui_plan", plan)
        val events = AgentLoop(m, executor(d), steering, enablePlans = true).run(emptyList(), "Choose the texture", false).toList()
        assertEquals("Linen selected", (events.last() as AgentEvent.Finished).summary)
        assertEquals(1, m.inputs.size)
        assertEquals(listOf("scroll(node,up)", "scroll(node,up)"), d.calls.filter { it.startsWith("scroll(") })
    }

    @Test fun middleStartCanReverseOnceAtTheEdgeWithoutLooping() = runTest {
        val middle = viewport("Middle", true, true)
        val bottom = viewport("Last", true, false)
        val found = viewport("Paper", false, true)
        val d = device(middle, middle, bottom, bottom, middle, middle, found, found, second, second, done, done)
        assertEquals("Linen selected", run(d).finishedSummary)
        assertEquals(listOf("scroll(node,down)", "scroll(node,up)", "scroll(node,up)"),
            d.calls.filter { it.startsWith("scroll(") })
    }

    @Test fun onlyViewportChangesAdvanceThePlan() = runTest {
        val a = viewport("Same", false, true)
        val b = viewport("Same", false, true, "13")
        val d = device(a, a, b, b, viewport("Paper", false, false))
        assertNull(run(d).finishedSummary)
        assertEquals(1, d.calls.count { it.startsWith("scroll(") })
        assertEquals(0, d.taps())
    }

    @Test fun aViewportCycleStopsBeforeAnotherDispatch() = runTest {
        val a = viewport("First", false, true)
        val b = viewport("Second", false, true)
        val d = device(a, a, b, b, a, a)
        assertNull(run(d).finishedSummary)
        assertEquals(2, d.calls.count { it.startsWith("scroll(") })
    }

    @Test fun predictTheSharedPrefixBeforeSelectingARoute() = runTest {
        val start = listPage("Other", true)
        val found = listPage("Styles", false)
        val prefixed = fork.replace("\"routes\"", "\"taps\":[{\"target\":\"Styles\"}],\"routes\"")
        val d = device(start, start, found, found, first, first, second, second, done, done)
        assertEquals("Selected", run(d, prefixed).finishedSummary)
        assertEquals(3, d.taps())
        val unresolved = device(start)
        assertNull(run(unresolved, fork).finishedSummary)
        assertFalse(unresolved.calls.any { it.startsWith("scroll(") })
    }

    @Test fun anUnchangedParentListCannotStandInForThePredictedChild() = runTest {
        val parent = viewport("Paper", false, true)
        val stale = viewport("Paper", false, true, "13")
        val d = device(parent, parent, stale, stale, second)
        assertNull(run(d).finishedSummary)
        assertEquals(1, d.taps())
        assertFalse(d.calls.any { it.startsWith("scroll(") })
    }

    @Test fun recoverResizedMenuOnlyBeforeAnyTapAndWithStableIdentity() = runTest {
        val start = first.copy(roots = listOf(first.roots.single().copy(viewId = "row")))
        val resized = start.copy(roots = listOf(start.roots.single().copy(bounds = Bounds(20, 0, 560, 90))))
        val d = device(start, resized, resized, resized, second, second, done, done)
        assertEquals("Linen selected", run(d).finishedSummary)
        assertEquals(2, d.taps())
        for (changed in listOf(resized.roots.single().copy(viewId = "another"),
            resized.roots.single().copy(windowId = 3), resized.roots.single().copy(path = listOf(5)))) {
            val wrong = device(start, resized.copy(roots = listOf(changed)))
            assertNull(run(wrong).finishedSummary)
            assertEquals(0, wrong.taps())
        }
    }

    @Test fun movingIntermediateFramesAreNotAStableMenuMismatch() = runTest {
        val d = device(first)
        var transitions = 0
        d.snapshotHook = {
            when (d.taps()) {
                0 -> first
                1 -> if (++transitions < 9) page("Intermediate $transitions") else second
                else -> done
            }
        }
        val live = object : DeviceController by d { override fun screenRevision() = 1L }
        assertEquals("Linen selected", run(live).finishedSummary)
        assertEquals(2, d.taps())
    }

    @Test fun matchingCheckedLabelInReplacementWindowCannotVerifyAWrite() = runTest {
        val dialog = done.copy(roots = listOf(done.roots.single().copy(windowId = 7)))
        val d = device(first, first, second, second, dialog)
        assertNull(run(d).finishedSummary)
        assertEquals(2, d.taps())
    }

    @Test fun replacementControlBeforeDispatchIsNotThePredictedTarget() = runTest {
        val start = second.copy(roots = listOf(second.roots.single().copy(viewId = "setting-a")))
        val other = second.copy(roots = listOf(second.roots.single().copy(viewId = "setting-b")))
        val d = device(first, first, start, other, done)
        assertNull(run(d).finishedSummary)
        assertEquals(1, d.taps())
    }

    @Test fun noRetryWhenAControlWasResizedOrLayoutChangesAgain() = runTest {
        fun ScreenSnapshot.resized(width: Int) = copy(roots = listOf(roots.single().copy(
            viewId = "choice", bounds = Bounds(20, 0, width, 90))))
        val d = device(first, first, second.resized(400), second.resized(600))
        assertNull(run(d).finishedSummary)
        assertEquals(1, d.taps())
        val moved = device(first.resized(400), first.resized(600), first.resized(401))
        assertNull(run(moved).finishedSummary)
        assertEquals(0, moved.taps())
    }

    @Test fun aReusedListUnderAnotherHeadingOrBehindADialogCannotAdvance() = runTest {
        fun inSection(title: String, row: String, more: Boolean): ScreenSnapshot {
            val list = listPage(row, more)
            val heading = page(title).roots.single().copy(path = listOf(1), clickable = false, heading = true)
            return list.copy(roots = list.roots + heading)
        }
        val start = inSection("Favorites", "Other", true)
        val found = inSection("Favorites", "Paper", false)
        val dialog = first.roots.single().copy(text = "Dialog", windowId = 42)
        for (changed in listOf(inSection("Nearby", "Paper", false), found.copy(roots = found.roots + dialog))) {
            val d = device(start, start, changed, changed, second, second, done, done)
            assertNull(run(d).finishedSummary)
            assertEquals(0, d.taps())
        }
    }

    private val correction = """{"retarget":"Linen"}"""
    private val missed = plan.replace("\"target\":\"Linen\"", "\"target\":\"Flax\"")
    private fun request(json: String) = InputItem.FunctionCall("plan", ModelPlans.UI, json)

    @Test fun gptCanCorrectOnlyTheMissingFinalTitleWithoutReplayingNavigation() = runTest {
        val d = device(first)
        d.snapshotHook = { when (d.taps()) { 0 -> first; 1 -> second; else -> done } }
        val plans = ModelPlans(executor(d), steering)
        val stop = plans.run(request(missed), null) {}
        assertTrue(stop.output, stop.output.contains("retarget"))
        assertEquals(1, d.taps())
        val finish = plans.run(request(correction), stop.screen) {}
        assertEquals(finish.output, "Linen selected", finish.finishedSummary)
        assertEquals(2, d.taps())
        assertEquals(1, d.calls.count { it.startsWith("launchApp(") })
        assertNull(plans.run(request(correction), stop.screen) {}.finishedSummary)
        assertEquals(2, d.taps())
    }

    @Test fun neverGrantACorrectionToAmbiguousOrChangedControls() = runTest {
        for (unexpected in listOf(page("Flax", "Flax", state = false), page("Linen", "Linen", state = false),
                page("Flax"), page("Linen"), page("Other", state = false))) {
            val d = device(first)
            d.snapshotHook = { if (d.taps() == 0) first else unexpected }
            val plans = ModelPlans(executor(d), steering)
            val stop = plans.run(request(missed), null) {}
            assertNull(plans.run(request(correction), stop.screen) {}.finishedSummary)
            assertEquals(1, d.taps())
        }
    }

    @Test fun retargetCannotChangePlanOrSurviveADifferentTree() = runTest {
        for (extra in listOf(",\"summary\":\"forged\"", ",\"taps\":[]", ",\"resume\":true", "")) {
            val d = device(first)
            var moved = false
            d.snapshotHook = { if (d.taps() == 0) first else if (moved) page("Linen", "Cotton", state = false) else second }
            val plans = ModelPlans(executor(d), steering)
            val stop = plans.run(request(missed), null) {}
            assertTrue(stop.output.contains("retarget"))
            moved = extra.isEmpty()
            val result = plans.run(request(correction.dropLast(1) + extra + "}"), stop.screen) {}
            assertNull(result.finishedSummary)
            assertEquals(1, d.taps())
        }
    }

    @Test fun correctionIsUnavailableIfAWriteWasAlreadyDispatched() = runTest {
        val d = device(first)
        d.snapshotHook = { if (d.taps() == 0) first else second }
        val plans = ModelPlans(executor(d), steering)
        val stop = plans.run(request(plan), null) {}
        assertEquals(2, d.taps())
        assertFalse(stop.output.contains("retarget"))
        assertNull(plans.run(request(correction), stop.screen) {}.finishedSummary)
        assertEquals(2, d.taps())
    }

    private suspend fun streamedScreen(changed: Boolean, cold: Boolean = false) {
        val d = device(first)
        var complete = false
        var confirmed = false
        var waited = false
        d.snapshotHook = {
            when {
                changed && complete -> page("Replacement")
                d.taps() == 0 -> first
                d.taps() == 1 -> second
                else -> done
            }
        }
        val live = object : DeviceController by d {
            private var ready = !cold
            override fun screenRevision(): Long {
                if (!ready) {
                    ready = true
                    return 0L
                }
                return 17L
            }
            override suspend fun confirmationSnapshot(): ScreenSnapshot {
                if (complete && d.taps() == 0) confirmed = true
                return d.snapshot()
            }
            override suspend fun awaitScreenChange(since: Long, maxMs: Long) {
                if (complete && d.taps() == 0) waited = true
                kotlinx.coroutines.delay(maxMs)
            }
        }
        val model = object : ModelClient {
            override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>,
                                      onTextDelta: (String) -> Unit): ModelTurn {
                if (complete) return ModelTurn("stopped", emptyList(), null)
                checkNotNull(kotlinx.coroutines.currentCoroutineContext()[LaunchObserver]).accept(StreamedLaunch("plan", "Notebook"))
                kotlinx.coroutines.delay(600)
                assertTrue(d.calls.contains("snapshot()"))
                assertEquals(0, d.taps())
                assertFalse(d.calls.contains("screenshot()"))
                complete = true
                return ModelTurn(null, listOf(request(plan.replace("\"app\"", "\"launch\""))), null)
            }
        }
        val events = AgentLoop(model, executor(live), steering, enablePlans = true)
            .run(emptyList(), "Change the background", false).toList()
        assertTrue(confirmed)
        if (changed) {
            assertEquals(0, d.taps())
            assertTrue(waited)
        } else {
            assertEquals("Linen selected", (events.last() as AgentEvent.Finished).summary)
            assertEquals(2, d.taps())
            assertFalse(waited)
        }
    }

    @Test fun launchCanProduceTheFirstAccessibilityEventOfAFreshService() = runTest {
        streamedScreen(changed = false, cold = true)
    }

    @Test fun launchStabilityWaitOverlapsModelButStillRequiresAnIndependentFrame() = runTest {
        streamedScreen(false)
    }

    @Test fun aSilentChangeAfterPrefetchDiscardsTheFirstFrame() = runTest {
        streamedScreen(true)
    }

    @Test fun correctionHonoursGuardAndCurrentSession() = runTest {
        for (case in listOf("guard", "overlay", "steering", "interrupted", "capture", "web")) {
            val d = device(first)
            var session = 0
            val live = object : DeviceController by d { override fun interruptions() = session }
            val screen = when (case) {
                "overlay" -> second.copy(roots = second.roots + first.roots.single().copy(windowId = 5))
                "web" -> second.copy(roots = second.roots + first.roots.single().copy(className = "android.webkit.WebView"))
                else -> second
            }
            d.snapshotHook = { if (d.taps() == 0) first else screen }
            val queue = SteeringQueue()
            val plans = ModelPlans(executor(live), queue)
            val args = if (case == "guard") missed.replace("\"checked\"", "\"if_visible\":\"Other\",\"checked\"") else missed
            val stop = plans.run(request(args), null) {}
            when (case) {
                "steering" -> queue.post("Stop")
                "interrupted" -> session++
                "capture" -> d.screenshotResult = null
                else -> assertFalse(case, stop.output.contains("retarget"))
            }
            val result = plans.run(request(correction), stop.screen) {}
            assertNull(case, result.finishedSummary)
            assertEquals(case, 1, d.taps())
        }
    }

    @Test fun cannotSubstituteAliasesToChangeAnAppChoice() = runTest {
        val d = device(first, first, second, second, done, done)
        val aliases = missed.replace("\"checked\"", "\"alternatives\":[\"Linen\"],\"checked\"")
        val stop = run(d, aliases)
        assertNull(stop.finishedSummary)
        assertEquals(0, d.taps())
        assertFalse(stop.output.contains("retarget"))
    }

    @Test fun temporaryServiceLossWhileSamplingDoesNotAbortTheValidatedPlan() = runTest {
        val d = device(first, first, second, second, done, done)
        var available = false
        val live = object : DeviceController by d {
            override fun screenRevision(): Long = if (available) 0 else throw ServiceUnavailableException()
        }
        val plans = ModelPlans(executor(live), steering)
        assertTrue(plans.start(StreamedLaunch("plan", "Notebook")))
        plans.prefetchLaunch()
        available = true
        val result = plans.run(request(plan.replace("\"app\"", "\"launch\"")), null) {}
        assertEquals(result.output, "Linen selected", result.finishedSummary)
        assertEquals(2, d.taps())
    }

    @Test fun alreadySelectedCorrectionVerifiesWithoutATap() = runTest {
        val d = device(first)
        d.snapshotHook = { if (d.taps() == 0) first else done }
        val plans = ModelPlans(executor(d), steering)
        val stop = plans.run(request(missed), null) {}
        val result = plans.run(request(correction), stop.screen) {}
        assertEquals(result.output, "Linen selected", result.finishedSummary)
        assertEquals(1, d.taps())
    }
}
