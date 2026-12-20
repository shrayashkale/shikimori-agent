package com.phoneuse.routine

import com.phoneuse.i18n.Lang
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** "틀에서 시작하기": each template's minimum fields become a draft the builder can check, with no model call. */
class RoutineTemplatesTest {
    private var before = true

    @Before fun korean() {
        before = Lang.korean
        Lang.korean = true
    }

    @After fun restore() {
        Lang.korean = before
    }

    @Test fun timeTemplateMakesASavableTimeRoutine() {
        val fill = TemplateFill(hour = 23, minute = 0, days = RoutineDraft.WEEKDAYS, todo = "내일 일정 알려줘")
        assertNull(RoutineTemplates.missing(RoutineTemplate.AT_TIME, fill))
        val d = RoutineTemplates.draft(RoutineTemplate.AT_TIME, fill)
        assertEquals(TriggerKind.TIME, d.trigger)
        assertTrue(d.hasSomethingToDo)
        val r = (d.toRoutine() as RoutineParse.Ok).routine
        assertEquals(Trigger.Time(23, 0, RoutineDraft.WEEKDAYS), r.trigger)
        assertEquals("내일 일정 알려줘", (r.action as RoutineAction.Ask).prompt)
        assertEquals("내일 일정 알려줘", r.title)
        assertFalse(r.sendWithoutConfirm)
    }

    @Test fun badTimeAndEmptyTodoAreAskedFor() {
        assertNotNull(RoutineTemplates.missing(RoutineTemplate.AT_TIME, TemplateFill(hour = -1, minute = -1, todo = "x")))
        assertNotNull(RoutineTemplates.missing(RoutineTemplate.AT_TIME, TemplateFill(todo = "  ")))
        assertEquals(7 to 30, RoutineTemplates.parseClock("7:30"))
        assertNull(RoutineTemplates.parseClock("25:00"))
    }

    @Test fun placeTemplateLeavesThePlaceToLookUp() {
        val fill = TemplateFill(place = " 회사 ", todo = "무음으로 바꿔줘")
        assertNotNull(RoutineTemplates.missing(RoutineTemplate.ARRIVE, fill.copy(place = "")))
        val d = RoutineTemplates.draft(RoutineTemplate.ARRIVE, fill)
        assertEquals(TriggerKind.PLACE, d.trigger)
        assertEquals("회사", d.placeName)
        assertFalse(d.hasPlace)
        // Not savable until the builder finds or the user picks the place.
        assertTrue(d.toRoutine() is RoutineParse.Error)
    }

    @Test fun notificationTemplateUsesAnAppOrAKeyword() {
        val apps = listOf("카카오톡" to "com.kakao.talk", "쿠팡" to "com.coupang.mobile", "Gmail" to "com.google.android.gm")
        assertEquals("com.kakao.talk", RoutineTemplates.matchApp("카카오톡", apps))
        assertEquals("com.google.android.gm", RoutineTemplates.matchApp("gmail", apps))
        assertNull(RoutineTemplates.matchApp("택배", apps))

        val byApp = RoutineTemplates.draft(RoutineTemplate.NOTIFICATION, TemplateFill(notifPackage = "com.coupang.mobile", notifWords = "쿠팡", todo = "정리해줘"))
        assertEquals("com.coupang.mobile", byApp.notifPackage)
        assertEquals("", byApp.notifKeyword)
        val byWord = RoutineTemplates.draft(RoutineTemplate.NOTIFICATION, TemplateFill(notifWords = "택배", todo = "정리해줘"))
        assertEquals("택배", byWord.notifKeyword)
        assertEquals(Trigger.Notification(null, "택배"), (byWord.toRoutine() as RoutineParse.Ok).routine.trigger)
        assertNotNull(RoutineTemplates.missing(RoutineTemplate.NOTIFICATION, TemplateFill(todo = "정리해줘")))
    }

    @Test fun deviceTemplate() {
        val d = RoutineTemplates.draft(RoutineTemplate.DEVICE, TemplateFill(deviceKind = DeviceKind.HEADSET_PLUGGED, todo = "음악 틀어줘"))
        assertEquals(Trigger.Device(DeviceKind.HEADSET_PLUGGED), (d.toRoutine() as RoutineParse.Ok).routine.trigger)
    }

    @Test fun listSummaryAndFailures() {
        val r = Routine(title = "밤 브리핑", trigger = Trigger.Time(23, 0), action = RoutineAction.Ask("내일 일정 알려줘"))
        assertEquals("23:00 · 매일 → 내일 일정 알려줘", RoutineText.summary(r))
        assertTrue(RoutineText.failed("실행하지 않았어요: 사용량 한도"))
        assertTrue(RoutineText.failed("카카오톡 앱을 열지 못했어요"))
        assertTrue(RoutineText.failed("결과 없음"))
        assertFalse(RoutineText.failed("내일은 회의가 두 개 있어요"))
        assertFalse(RoutineText.failed(null))
    }
}
