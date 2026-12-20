package com.phoneuse.routine

import com.phoneuse.i18n.Lang
import com.phoneuse.model.InputItem
import com.phoneuse.model.ModelClient
import com.phoneuse.model.ModelTurn
import com.phoneuse.model.ToolSpec
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

/** AI routine drafting ([RoutineAuthor]) and the builder's plain-language checks (the empty "한 번 해보기"). */
class RoutineAuthorTest {
    private var before = true

    @Before fun korean() {
        before = Lang.korean
        Lang.korean = true
    }

    @After fun restore() {
        Lang.korean = before
    }

    private val now = ZonedDateTime.of(2026, 12, 19, 9, 0, 0, 0, ZoneId.of("Asia/Seoul"))
    private val commute = "출근길에 날씨랑 오늘 일정 알려주고 지하철 도착시간 확인해줘"

    private val commuteAnswer = """
        {"routine": {"title": "출근길 브리핑",
          "trigger": {"type": "time", "hour": 7, "minute": 40},
          "action": {"type": "ask", "prompt": "오늘 날씨와 일정을 알려주고, 지하철 앱에서 집 앞 역 도착 시간을 확인해줘.", "needs_device": true,
                     "steps": [{"text": "날씨", "device": false}, {"text": "오늘 일정", "device": false}, {"text": "지하철 도착시간 확인", "device": true}]}},
         "note": "매일 07:40에 출근길 브리핑을 해요."}
    """.trimIndent()

    private fun ok(a: AuthoredDraft): AuthoredDraft.Ok {
        assertTrue("$a", a is AuthoredDraft.Ok)
        return a as AuthoredDraft.Ok
    }

    // ---- the empty-prompt bug ----

    @Test fun newRoutineSaysWhatIsMissingInPlainWords() {
        // A new routine reached [한 번 해보기] with an empty prompt and showed "action.prompt가 비었어요".
        assertEquals(RoutineParse.Error("할 일을 먼저 적어 주세요"), RoutineDraft().toRoutine())
        assertEquals(RoutineParse.Error("할 일을 먼저 적어 주세요"), RoutineDraft(prompt = "   ").toRoutine())
        assertFalse(RoutineDraft().hasSomethingToDo)
        assertEquals(RoutineParse.Error("알림으로 보낼 내용을 적어 주세요"), RoutineDraft(action = ActionKind.NOTIFY).toRoutine())
        assertEquals(RoutineParse.Error("열 앱을 골라 주세요"), RoutineDraft(action = ActionKind.OPEN_APP).toRoutine())
        assertEquals(
            RoutineParse.Error("어떤 앱의 알림인지, 또는 알림에 들어 있는 말을 정해 주세요"),
            RoutineDraft(trigger = TriggerKind.NOTIFICATION, prompt = "정리").toRoutine(),
        )
        assertEquals(RoutineParse.Error("이름은 ${Routine.MAX_TITLE}자까지 쓸 수 있어요"), RoutineDraft(title = "가".repeat(41), prompt = "x").toRoutine())
    }

    @Test fun stepsAloneAreNotAnEmptyPrompt() {
        val d = RoutineDraft(steps = listOf(RoutineStep("날씨"), RoutineStep("음악 틀기", device = true)))
        assertTrue(d.hasSomethingToDo)
        val r = (d.toRoutine() as RoutineParse.Ok).routine
        val a = r.action as RoutineAction.Ask
        assertEquals("날씨. 음악 틀기", a.prompt)
        assertTrue("a step that operates an app needs the device", a.needsDevice)
    }

    @Test fun leftoverValidatorErrorsAreNotFieldNames() {
        val bad = RoutineDraft(trigger = TriggerKind.PLACE, placeName = "집", lat = 37.0, lng = 127.0, radiusM = 100, prompt = "x").toRoutine()
        assertTrue(bad is RoutineParse.Error)
        val reason = (bad as RoutineParse.Error).reason
        assertFalse(reason, reason.contains("radius_m") || reason.contains("trigger"))
    }

    // ---- parsing the model's draft ----

    @Test fun commuteSentenceBecomesAnEditableDraft() {
        val a = ok(RoutineAuthor.parse(commuteAnswer, listOf(commute)))
        assertEquals("출근길 브리핑", a.draft.title)
        assertEquals(TriggerKind.TIME, a.draft.trigger)
        assertEquals(7, a.draft.hour)
        assertEquals(40, a.draft.minute)
        assertEquals(3, a.draft.steps.size)
        assertTrue(a.draft.needsDevice)
        assertEquals("매일 07:40에 출근길 브리핑을 해요.", a.note)
        assertEquals(commute, a.draft.sentence)
        assertNull(a.placeToFind)
        // A new draft is not a saved routine, and the model can never skip send confirmation.
        assertEquals(0L, a.draft.base?.id)
        assertFalse(a.draft.sendWithoutConfirm)
        val saved = (a.draft.toRoutine() as RoutineParse.Ok).routine
        assertEquals(commute, saved.sentence)
    }

    @Test fun acceptsABareRoutineAndACodeFence() {
        val bare = """{"title":"물","trigger":{"type":"time","hour":15,"minute":0},"action":{"type":"notify","text":"물 마시기"}}"""
        assertEquals(ActionKind.NOTIFY, ok(RoutineAuthor.parse(bare, listOf("3시에 물 마시라고 알려줘"))).draft.action)
        val fenced = "Here you go:\n```json\n$commuteAnswer\n```"
        assertEquals("출근길 브리핑", ok(RoutineAuthor.parse(fenced, listOf(commute))).draft.title)
    }

    @Test fun modelCannotTurnOnSendWithoutConfirm() {
        val sneaky = commuteAnswer.replace("\"title\": \"출근길 브리핑\",", "\"title\": \"출근길 브리핑\", \"send_without_confirm\": true, \"send_to\": \"엄마\", \"send_body\": \"돈 보내\", \"id\": 9,")
        val a = ok(RoutineAuthor.parse(sneaky, listOf(commute)))
        assertFalse(a.draft.sendWithoutConfirm)
        assertEquals("", a.draft.sendTo)
        assertEquals(0L, a.draft.base?.id)
    }

    @Test fun placeByNameIsLeftToFind() {
        val answer = """{"routine":{"title":"일 모드","trigger":{"type":"place","name":"회사","on":"enter"},"action":{"type":"ask","prompt":"무음으로 바꿔줘","needs_device":true}}}"""
        val a = ok(RoutineAuthor.parse(answer, listOf("회사 도착하면 무음")))
        assertEquals("회사", a.placeToFind)
        assertEquals(TriggerKind.PLACE, a.draft.trigger)
        assertFalse(a.draft.hasPlace)
        assertEquals(RoutineParse.Error("장소를 골라 주세요"), a.draft.toRoutine())
        // Refining a draft whose place is already picked keeps it.
        val picked = a.draft.copy(lat = 37.5, lng = 127.0)
        val again = ok(RoutineAuthor.parse(answer, listOf("회사 도착하면 무음", "평일만"), picked))
        assertNull(again.placeToFind)
        assertTrue(again.draft.hasPlace)
    }

    @Test fun brokenAnswersGiveAFriendlyMessage() {
        for (bad in listOf(null, "", "sorry, I can't", "{not json", """{"routine":{"title":"x","trigger":{"type":"time","hour":7},"action":{"type":"ask","prompt":""}}}""", """{"routine":{"title":"x","trigger":{"type":"teleport"},"action":{"type":"notify","text":"a"}}}""")) {
            val r = RoutineAuthor.parse(bad, listOf(commute))
            assertTrue("$bad -> $r", r is AuthoredDraft.Invalid)
            val message = (r as AuthoredDraft.Invalid).message
            assertEquals("루틴으로 잘 만들지 못했어요. 조금 다르게 말해 보거나 다시 시도해 주세요.", message)
            assertFalse(message.contains("action") || message.contains("trigger") || message.contains("JSON"))
        }
        // The validator's own reason is kept for the repair attempt.
        val empty = RoutineAuthor.parse("""{"routine":{"title":"x","trigger":{"type":"time","hour":7},"action":{"type":"ask","prompt":""}}}""", listOf(commute))
        assertTrue((empty as AuthoredDraft.Invalid).detail.contains("action.prompt"))
    }

    @Test fun refiningASavedRoutineKeepsItsIdentityAndSwitches() {
        val saved = Routine(
            id = 7, title = "출근길 브리핑", trigger = Trigger.Time(7, 40), action = RoutineAction.Ask("브리핑"),
            enabled = false, conversationId = 3, sendWithoutConfirm = true, sendTo = "엄마", sendBody = "출발했어요", sentence = commute,
        )
        val weekdays = commuteAnswer.replace("\"minute\": 40}", "\"minute\": 40, \"days\": [\"mon\",\"tue\",\"wed\",\"thu\",\"fri\"]}")
        val a = ok(RoutineAuthor.parse(weekdays, listOf(commute, "주말엔 빼줘"), RoutineDraft.from(saved)))
        assertEquals(RoutineDraft.WEEKDAYS, a.draft.timeDays)
        val r = (a.draft.toRoutine() as RoutineParse.Ok).routine
        assertEquals(7L, r.id)
        assertFalse(r.enabled)
        assertEquals(3L, r.conversationId)
        assertTrue(r.sendWithoutConfirm)
        assertEquals("엄마", r.sendTo)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY), (r.trigger as Trigger.Time).days)
        assertEquals("$commute / 주말엔 빼줘", r.sentence)
    }

    @Test fun conditionsTheFormCannotShowSurvive() {
        val windowed = commuteAnswer.replace("\"trigger\":", "\"conditions\": {\"time_from\": \"07:00\", \"time_to\": \"09:00\", \"cooldown_min\": 1440}, \"trigger\":")
        val r = (ok(RoutineAuthor.parse(windowed, listOf(commute))).draft.toRoutine() as RoutineParse.Ok).routine
        assertEquals("07:00", RoutineJson.clockText(r.conditions.timeFrom!!))
        assertEquals(Conditions.ONCE_A_DAY, r.conditions.cooldownMin)
    }

    // ---- the request and the model call ----

    @Test fun refineInputCarriesTheCurrentDraft() {
        val current = ok(RoutineAuthor.parse(commuteAnswer, listOf(commute))).draft
        val text = (RoutineAuthor.input(listOf(commute, "주말엔 빼줘"), current.toModelJson(), now).single() as InputItem.UserText).text
        assertTrue(text, text.contains("Current draft:"))
        assertTrue(text, text.contains("출근길 브리핑"))
        assertTrue(text, text.contains("The user wants to change it: 주말엔 빼줘"))
        assertTrue(text, text.contains("Sat 2026-12-19 09:00"))
        assertFalse("stored-only fields stay out", text.contains("send_without_confirm"))
        val fresh = (RoutineAuthor.input(listOf(commute), null, now).single() as InputItem.UserText).text
        assertTrue(fresh, fresh.contains("The user wants: $commute"))
        assertTrue(RoutineAuthor.INSTRUCTIONS.contains("Korean"))
    }

    @Test fun unpickedPlaceGoesToTheModelByNameOnly() {
        val d = RoutineDraft(trigger = TriggerKind.PLACE, placeName = "회사", prompt = "무음")
        val trigger = d.toModelJson()["trigger"].toString()
        assertTrue(trigger, trigger.contains("회사"))
        assertFalse(trigger, trigger.contains("lat"))
    }

    private class Scripted(vararg answers: String) : ModelClient {
        val queue = ArrayDeque(answers.toList())
        val inputs = mutableListOf<String>()
        override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>, onTextDelta: (String) -> Unit): ModelTurn {
            inputs += (input.single() as InputItem.UserText).text
            return ModelTurn(queue.removeFirst(), emptyList(), null)
        }
    }

    @Test fun aBadAnswerIsRetriedOnceWithTheReason() = runBlocking {
        val model = Scripted("""{"routine":{"title":"x","trigger":{"type":"time","hour":7},"action":{"type":"ask","prompt":""}}}""", commuteAnswer)
        val a = ok(RoutineAuthor.draft(model, listOf(commute), null, now))
        assertEquals("출근길 브리핑", a.draft.title)
        assertEquals(2, model.inputs.size)
        assertTrue(model.inputs[1], model.inputs[1].contains("could not be used") && model.inputs[1].contains("action.prompt"))
    }

    @Test fun twoBadAnswersGiveUpFriendly() = runBlocking {
        val model = Scripted("nope", "still nope")
        val r = RoutineAuthor.draft(model, listOf(commute), null, now)
        assertTrue(r is AuthoredDraft.Invalid)
        assertEquals(RoutineAuthor.ATTEMPTS, model.inputs.size)
    }
}
