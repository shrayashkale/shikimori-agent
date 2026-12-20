package com.phoneuse.memory

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class MemoryRetrievalTest {
    private fun row(id: Long, text: String, guess: Boolean = false) =
        Memory(id, text, MemoryKind.ME, if (guess) Confidence.GUESS else Confidence.SURE, id, id)

    @Test fun spacesComposedCharactersDatesAndExactBoundaries() {
        val rows = listOf(row(1,"한강 공원 산책"), row(2,"카페 Café"), row(3,"예약").copy(due="12월 25일"),
            row(4,"concert cartography 731"), row(5,"기념일").copy(date="3월 14일"), row(6,"생일선물"))
        for ((query, expected) in mapOf("한강공원" to 1L,"cafe\u0301" to 2L,"12월 25일" to 3L,
            "3월 14일" to 5L, "선물" to 6L)) {
            assertEquals(query, expected, MemoryRanker.top(query, rows).firstOrNull()?.memory?.id)
        }
        for (q in listOf("73","art","car","concerts","냉장고","")) assertTrue(q,MemoryRanker.top(q,rows).isEmpty())
    }

    @Test fun unconfirmedAndSensitiveRowsNeverCrowdOutConfirmedRecall() = runTest {
        val store = InMemoryMemoryStore()
        val id = store.add(NewMemory("Alpine route",MemoryKind.PLACE)).id
        repeat(1100) { store.add(NewMemory("Alpine route $it",MemoryKind.ME,Confidence.GUESS)) }
        assertEquals(listOf(id),store.confirmed("Alpine route",10).map { it.id })
        val secret = row(5,"Alpine PIN 123456")
        assertTrue(MemoryRanker.top("Alpine",listOf(secret,secret.copy(text="Alpine",due="PIN 123456"))).isEmpty())
    }

    @Test fun fullMatchSuppressesSingleTermNoiseAndPreservesTies() {
        val old = row(1,"오로라 모임 기록")
        val both = row(2,"모임 오로라 안건")
        val noisy = (3L..10002).map { row(it, "모임 $it") }
        val ranked = MemoryRanker.top("오로라 모임", noisy + both + old)
        assertEquals(listOf(1L,2L),ranked.map { it.memory.id })
        assertTrue(MemoryRanker.block(ranked).length < 100)
    }

    @Test fun randomizedNeedlesSurviveOldNewAndNoMatchDistractors() {
        val data = (1L..500).map { row(it,"route $it group") }
        val index = MemoryIndex(data)
        for (i in 1L..500) {
            val hits = index.matches("route $i", 4, confirmedOnly = true)
            assertEquals(i,hits.first().id)
        }
        assertEquals(emptyList<Memory>(),index.matches("unknown",10,confirmedOnly = true))
    }

    @Test fun incrementalChangesAlwaysMatchAFreshRebuild() {
        val index = MemoryIndex(emptyList())
        val reference = mutableMapOf<Long,Memory>()
        val rng = kotlin.random.Random(1935)
        repeat(1200) { tick ->
            val id = rng.nextLong(1,101)
            val value = if (rng.nextInt(5)==0) null else
                row(id, "group ${rng.nextInt(6)}", rng.nextBoolean()).copy(updatedAt=tick/3L)
            if (value == null) reference.remove(id) else reference[id] = value
            index.replace(id, value)
            val all = reference.values.sortedWith(compareByDescending<Memory> { it.updatedAt }.thenByDescending { it.id })
            assertEquals(all, index.snapshot())
            val query = "group ${rng.nextInt(6)}"
            assertEquals(MemoryIndex(all).matches(query,5,true), index.matches(query,5,true))
        }
    }

    @Test fun complementaryFactsSurviveWhileRedundantMatchesStayOut() {
        val rows = listOf(row(1,"엄마 생신 날짜"),row(2,"선물 예산"),row(3,"엄마 여행"),row(4,"엄마 산책"))
        assertEquals(listOf(1L,2L), MemoryRanker.top("엄마 생신 선물",rows).map { it.memory.id })
    }
}
