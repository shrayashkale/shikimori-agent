package com.phoneuse.routine

import com.phoneuse.i18n.Lang
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Saving twice, the builder's time box, the locked-phone default, the geofence initial report and the full wipe. */
class RoutineReviewFixesTest {
    @get:Rule val tmp = TemporaryFolder()
    private var before = true

    @Before fun korean() {
        before = Lang.korean
        Lang.korean = true
    }

    @After fun restore() {
        Lang.korean = before
    }

    private fun card(key: String) = Routine(title = "아침", trigger = Trigger.Time(8, 0), action = RoutineAction.Notify("x"), cardKey = key)

    @Test fun savingTheSameCardTwiceKeepsOneRoutine() {
        val store = RoutineStore(tmp.root.resolve("routines.json"))
        val first = store.save(card("card-1"))
        val again = store.save(card("card-1"))
        assertEquals(first, again)
        assertEquals(1, store.all().size)
        // Another card, and an edit of the stored one, still save.
        store.save(card("card-2"))
        store.save(first.copy(title = "고친 아침"))
        assertEquals(listOf("고친 아침", "아침"), store.all().map { it.title })
    }

    @Test fun timeBoxAcceptsCommonWaysToWriteATime() {
        assertEquals(7 to 30, RoutineDraft.parseTime("7:30"))
        assertEquals(7 to 30, RoutineDraft.parseTime("07:30"))
        assertEquals(7 to 0, RoutineDraft.parseTime("7시"))
        assertEquals(7 to 30, RoutineDraft.parseTime("7시 30분"))
        assertEquals(19 to 5, RoutineDraft.parseTime(" 19시5분 "))
        assertNull(RoutineDraft.parseTime("25:00"))
        assertNull(RoutineDraft.parseTime("아침"))
    }

    @Test fun aTimeBoxThatIsNotATimeIsFlaggedInsteadOfKeepingTheOldTime() {
        val d = RoutineDraft(prompt = "날씨 알려줘", hour = 8, minute = 0)
        val bad = d.withTimeText("7ㅅ")
        assertEquals("시간을 07:30처럼 적어 주세요", bad.missing())
        assertTrue(bad.toRoutine() is RoutineParse.Error)
        val good = bad.withTimeText("7시 30분")
        assertNull(good.missing())
        assertEquals(Trigger.Time(7, 30), (good.toRoutine() as RoutineParse.Ok).routine.trigger)
        // Another trigger does not look at the time box.
        assertNull(bad.copy(trigger = TriggerKind.DEVICE).missing())
    }

    @Test fun newAndTemplateAskRoutinesWaitForAnUnlockByDefault() {
        assertTrue(RoutineDraft().needsDevice)
        val d = RoutineTemplates.draft(RoutineTemplate.DEVICE, TemplateFill(todo = "음악 틀어줘"))
        val a = (d.toRoutine() as RoutineParse.Ok).routine.action as RoutineAction.Ask
        assertTrue(a.needsDevice)
        // Turned off in the builder, it stays off.
        val off = (d.copy(needsDevice = false).toRoutine() as RoutineParse.Ok).routine.action as RoutineAction.Ask
        assertFalse(off.needsDevice)
    }

    @Test fun theInitialReportWindowOutlastsGeofenceResponsiveness() {
        assertTrue(RoutinePlan.INITIAL_REPORT_MS > RoutinePlan.FENCE_RESPONSIVENESS_MS)
        val at = 1_000_000L
        // Play services may deliver the "already inside" report up to the responsiveness late, and then some.
        assertTrue(RoutinePlan.initialReport(PlaceEdge.ENTER, at + RoutinePlan.FENCE_RESPONSIVENESS_MS + 30_000, at))
        assertFalse(RoutinePlan.initialReport(PlaceEdge.ENTER, at + RoutinePlan.INITIAL_REPORT_MS, at))
        assertFalse(RoutinePlan.initialReport(PlaceEdge.EXIT, at + 1_000, at))
        assertFalse(RoutinePlan.initialReport(PlaceEdge.ENTER, at, null))
    }

    @Test fun brokenCopiesAreDeletedByTheWipe() {
        val file = tmp.root.resolve("routines.json")
        file.writeText("{not json")
        val store = RoutineStore(file) { 1234 }
        tmp.root.resolve("routines.broken-99.json").writeText("old")
        val other = tmp.root.resolve("notes.json").apply { writeText("keep") }
        assertTrue(store.deleteBrokenCopies())
        assertNull(store.brokenAside)
        assertEquals(listOf("notes.json"), tmp.root.list()!!.filter { it.endsWith(".json") && it != "routines.json" })
        assertEquals("keep", other.readText())
    }
}
