package com.phoneuse.memory

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer

class SemanticRecallTest {
    private fun row(id: Long, text: String) = Memory(id, text, MemoryKind.ME, Confidence.SURE, id, id)
    private val query = SemanticQuery(listOf("alpha", "beta")) { term ->
        when (term) {
            "alpha" -> listOf(Related("delta", 220), Related("lima", 130))
            "beta" -> listOf(Related("echo", 172), Related("delta", 222))
            else -> emptyList()
        }
    }

    @Test fun twoIndependentMatchesBeatOneButNeverAnExactMatch() {
        val first = row(1, "delta echo")
        assertEquals(first, query.best(listOf(row(2, "delta"), first), 1))
        assertNull(query.best(listOf(first), 2))
        assertNull(query.best(listOf(row(2, "delta")), 1))
        assertNull(query.best(listOf(row(2, "lima")), 0))
        assertNull(query.best(listOf(row(2, "deltas")), 0))
    }

    @Test fun ambiguitySecretsAndGuessesStayOut() {
        val fact = row(1, "delta echo")
        assertNull(query.best(listOf(fact.copy(confidence=Confidence.GUESS),fact.copy(due="PIN 123456")), 0))
        assertNull(query.best(listOf(fact,row(2,"delta echo again")), 0))
        assertEquals(fact, query.best(listOf(fact), 0))
    }

    @Test fun aTranslatedModifierNeedsIndependentSupport() {
        val query = SemanticQuery(listOf("alpha","beta")) {
            listOf(Related(if (it=="alpha") "가나다" else "마바사", 255))
        }
        assertNull(query.best(listOf(row(1,"마바사")), 0))
        assertEquals(2L, query.best(listOf(row(2,"가나다 마바사")), 0)?.id)
    }

    @Test fun singleWordTranslationIsNotTreatedAsAnUnsupportedModifier() {
        val query = SemanticQuery(listOf("alpha")) {
            listOf(Related("가나다",255), Related("나다라",253), Related("다라마",248))
        }
        assertEquals(3L, query.best(listOf(row(3,"다라마")), 0)?.id)
    }

    @Test fun compactProjectionTracksFullIndexAcrossWritesAndUnsafeBatches() {
        val full = MemoryIndex(emptyList())
        val lean = RecallKeys(arrayListOf())
        val rng = kotlin.random.Random(431)
        repeat(500) { i ->
            val id = rng.nextLong(1, 100)
            val item = when(rng.nextInt(5)) {
                0 -> null
                1 -> row(id,"sample").copy(confidence=Confidence.GUESS)
                2 -> row(id,"sample").copy(date="PIN 123456")
                else -> row(id,"sample ${i%5}").copy(updatedAt=i/4L)
            }
            lean.replace(id,item)
            full.replace(id,item)
            val q = listOf("sample","sample 3","","sample 1","nope")[i%5]
            assertEquals(full.matches(q,3,true), lean.matches(q,3) { ids ->
                full.snapshot().filter { it.id in ids }.reversed()
            })
        }
    }

    @Test fun graphLookupVerifiesTheWordAndReadsBothLanguages() {
        val graph = RelatedGraph(ByteBuffer.wrap(File("src/main/assets/related.bin").readBytes()))
        assertTrue(graph.neighbors("qzxxh").isEmpty())
        for (word in listOf("computer","컴퓨터")) {
            assertTrue(graph.neighbors(word).any { it.word.first() in '가'..'힣' })
            assertTrue(graph.neighbors(word).any { it.word.first() in 'a'..'z' })
        }
    }
}
