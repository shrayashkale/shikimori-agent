package com.phoneuse.ui.memory

import com.phoneuse.i18n.Lang
import com.phoneuse.memory.Confidence
import com.phoneuse.memory.Memory
import com.phoneuse.memory.MemoryKind
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class MemoryLabelsTest {
    private val before = Lang.korean
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 19)

    private fun at(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000

    private fun memory(
        id: Long,
        kind: MemoryKind = MemoryKind.ME,
        confidence: Confidence = Confidence.SURE,
        created: LocalDate = today,
        updated: LocalDate = created,
        conversationId: Long? = null,
        origin: String? = null,
        date: String? = null,
    ) = Memory(id, "m$id", kind, confidence, at(created), at(updated), conversationId, origin, date)

    @Before fun korean() {
        Lang.korean = true
    }

    @After fun restore() {
        Lang.korean = before
    }

    @Test fun daysReadAsTodayYesterdayOrADate() {
        assertEquals("오늘", MemoryLabels.day(at(today), today, zone))
        assertEquals("어제", MemoryLabels.day(at(today.minusDays(1)), today, zone))
        assertEquals("10.12", MemoryLabels.day(at(LocalDate.of(2026, 10, 12)), today, zone))
        assertEquals("2025.3.4", MemoryLabels.day(at(LocalDate.of(2025, 3, 4)), today, zone))
    }

    @Test fun subSaysWhereAndWhenAndWhenLastConfirmed() {
        assertEquals("직접 추가 · 오늘", MemoryLabels.sub(memory(1), today, zone))
        val fromChat = memory(2, created = LocalDate.of(2026, 10, 12), updated = today, conversationId = 7, origin = "엄마 생신", date = "11월 20일")
        assertEquals("11월 20일 · 대화에서 · 10.12 · 오늘 확인", MemoryLabels.sub(fromChat, today, zone))
        assertEquals("사람 · 대화에서 · 오늘", MemoryLabels.sub(memory(3, MemoryKind.PERSON, conversationId = 1), today, zone, withKind = true))
    }

    @Test fun sectionsPutGuessesFirstThenKindsInOrder() {
        val list = listOf(
            memory(1, MemoryKind.APP_TIP),
            memory(2, MemoryKind.PERSON, Confidence.GUESS),
            memory(3, MemoryKind.HABIT),
            memory(4, MemoryKind.ME),
            memory(5, MemoryKind.HABIT),
        )
        val sections = MemoryLabels.sections(list)
        assertEquals(listOf(MemorySection.CHECK, MemorySection.ME, MemorySection.HABIT, MemorySection.APP_TIP), sections.map { it.first })
        assertEquals(listOf(2L), sections[0].second.map { it.id })
        assertEquals(listOf(3L, 5L), sections[2].second.map { it.id })
    }
}
