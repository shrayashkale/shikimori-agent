package com.phoneuse.routine

import com.phoneuse.chat.Conversation
import com.phoneuse.i18n.Lang
import com.phoneuse.memory.Confidence
import com.phoneuse.memory.Memory
import com.phoneuse.memory.MemoryKind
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
import java.time.ZoneId
import java.time.ZonedDateTime

/** "맞춤 추천": what is sent, how the answer is checked, and that one tap is one call. */
class RoutineSuggesterTest {
    private var before = true

    @Before fun korean() {
        before = Lang.korean
        Lang.korean = true
    }

    @After fun restore() {
        Lang.korean = before
    }

    private val now = ZonedDateTime.of(2026, 12, 20, 9, 0, 0, 0, ZoneId.of("Asia/Seoul"))

    private fun mem(id: Long, text: String, kind: MemoryKind, confidence: Confidence = Confidence.SURE) =
        Memory(id, text, kind, confidence, createdAt = id, updatedAt = id)

    private val answer = """
        {"suggestions": [
          {"routine": {"title": "아침 브리핑", "trigger": {"type": "time", "hour": 7, "minute": 30, "days": ["mon","tue","wed","thu","fri"]},
                       "action": {"type": "ask", "prompt": "오늘 날씨와 일정을 알려줘", "needs_device": false,
                                  "steps": [{"text": "날씨", "device": false}, {"text": "일정", "device": false}]}},
           "why": "평일 아침 출근하시니까"},
          {"routine": {"title": "회사 도착 무음", "trigger": {"type": "place", "name": "회사", "on": "enter"},
                       "action": {"type": "ask", "prompt": "휴대폰을 무음으로 바꿔줘", "needs_device": true, "steps": []}},
           "why": "회사에서 조용히"},
          {"routine": {"title": "", "trigger": {"type": "time", "hour": 99}, "action": {"type": "ask", "prompt": ""}}},
          {"routine": {"title": "밤 브리핑", "trigger": {"type": "time", "hour": 23, "minute": 0},
                       "action": {"type": "ask", "prompt": "내일 일정 알려줘"}}},
          {"routine": {"title": "충전 알림", "trigger": {"type": "device", "kind": "charger"},
                       "action": {"type": "ask", "prompt": "오늘 할 일 정리해줘"}}}
        ]}
    """.trimIndent()

    @Test fun signalsKeepOnlySafeMemoriesAndChatTitles() {
        val memories = listOf(
            mem(1, "출근은 지하철 2호선", MemoryKind.HABIT),
            mem(2, "엄마 전화번호 010-1234-5678", MemoryKind.PERSON),
            mem(3, "회사는 강남역 근처", MemoryKind.PLACE),
            mem(4, "아마 고양이를 키움", MemoryKind.ME, Confidence.GUESS),
            mem(5, "카톡은 길게 눌러 답장", MemoryKind.APP_TIP),
        )
        val routines = listOf(Routine(title = "밤 브리핑", trigger = Trigger.Time(23, 0), action = RoutineAction.Ask("내일 일정")))
        val chats = listOf(Conversation(1, "주말 여행 계획", 10), Conversation(2, "루틴 · 밤 브리핑", 20), Conversation(3, "운동 루틴 추천", 30))

        val s = RoutineSuggester.signals(memories, memoryOn = true, routines = routines, conversations = chats)
        assertEquals(listOf("회사는 강남역 근처", "출근은 지하철 2호선"), s.memories)
        assertEquals(listOf("밤 브리핑 · 23:00 · 매일"), s.routines)
        assertEquals(listOf("운동 루틴 추천", "주말 여행 계획"), s.topics)

        val off = RoutineSuggester.signals(memories, memoryOn = false, routines = routines, conversations = chats)
        assertTrue(off.memories.isEmpty())
    }

    @Test fun inputCarriesOnlyTheTrimmedSignals() {
        val long = "가".repeat(500)
        val text = (RoutineSuggester.input(SuggestSignals(memories = listOf(long, " 출근은   지하철 "), topics = List(20) { "주제 $it" }), now).single() as InputItem.UserText).text
        assertTrue(text, text.contains("- 출근은 지하철\n"))
        assertTrue(text.contains("가".repeat(RoutineSuggester.MAX_LINE)))
        assertFalse(text.contains("가".repeat(RoutineSuggester.MAX_LINE + 1)))
        assertTrue(text.contains("주제 7"))
        assertFalse(text.contains("주제 8"))
        assertTrue((RoutineSuggester.input(SuggestSignals(), now).single() as InputItem.UserText).text.contains("Nothing is known"))
    }

    @Test fun parseKeepsThreeValidNewOnes() {
        val list = RoutineSuggester.parse(answer, existingTitles = listOf("밤 브리핑"))
        assertEquals(listOf("아침 브리핑", "회사 도착 무음", "충전 알림"), list.map { it.title })
        assertEquals("평일 아침 출근하시니까", list[0].why)
        assertEquals("회사", list[1].placeToFind)
        assertFalse(list[1].draft.hasPlace)
        assertNull(list[2].why)
        // The first one is ready to save as it is; the user still reviews it in the builder.
        assertTrue(list[0].draft.toRoutine() is RoutineParse.Ok)
        assertTrue(RoutineSuggester.parse("not json").isEmpty())
        assertTrue(RoutineSuggester.parse("""{"suggestions": "x"}""").isEmpty())
    }

    @Test fun oneTapIsOneCall() = runBlocking {
        var calls = 0
        val instructions: String
        val model = object : ModelClient {
            override suspend fun next(instructions: String, input: List<InputItem>, tools: List<ToolSpec>, onTextDelta: (String) -> Unit): ModelTurn {
                calls++
                return ModelTurn("not json", emptyList(), null)
            }
        }
        assertTrue(RoutineSuggester.suggest(model, SuggestSignals(), emptyList(), now).isEmpty())
        assertEquals(1, calls)
        instructions = RoutineSuggester.INSTRUCTIONS
        assertTrue(instructions.contains("Korean"))
        assertTrue(instructions.contains("\"suggestions\""))
    }

    @Test fun sharedShapeKeepsAuthorPromptIndented() {
        val lines = RoutineAuthor.INSTRUCTIONS.lines()
        // trimIndent still works: the prose starts at column 0 and the shape sits inside the JSON.
        assertTrue(lines.first().startsWith("You design"))
        assertTrue(lines.any { it.startsWith("{\"routine\": {") })
        assertTrue(lines.any { it.startsWith("   \"title\"") })
        assertTrue(lines.any { it.startsWith("Write title, prompt, steps and note") })
    }
}
