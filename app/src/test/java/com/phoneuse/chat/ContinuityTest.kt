package com.phoneuse.chat

import java.sql.DriverManager
import org.junit.Assert.*
import org.junit.Test

class ContinuityTest {
    @Test fun onlyOmittedHistoryCanBeSearchedInsideCurrentTopic() {
        fun msg(id: Long) = ChatMessage(id, 1, MessageRole.USER, "row$id", emptyList(), id)
        val rows = (5L downTo 1L).asSequence().map(::msg)
        val window = HistoryBuilder.window(rows, maxChars=8)
        assertEquals(2,window.items.size)
        assertEquals(3L,window.lastOmittedId)
        assertNull(HistoryBuilder.window(rows, maxChars=20).lastOmittedId)
        assertEquals(5L,HistoryBuilder.window(rows,maxChars=2).lastOmittedId)
    }

    @Test fun crowdedArchiveKeepsBestPerTopicAndNeverLeaksVisibleRows() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            db.createStatement().use { s ->
                ChatDbSchema.create.forEach { s.execute(it) }
                s.execute("INSERT INTO conversations(id,title,updated_at) VALUES (1,'A',1),(2,'B',1),(3,'C',1)")
                s.execute("INSERT INTO messages(conversation_id,role,text,steps_json,created_at) VALUES(1,'USER','orbit ledger old','[]',1),(2,'USER','prism ledger','[]',2),(1,'USER','orbit ledger visible','[]',3)")
                repeat(300) { s.execute("INSERT INTO messages(conversation_id,role,text,steps_json,created_at) VALUES(3,'USER','ledger','[]',4)") }
            }
            fun hits(q: String, cutoff: Long?) : List<String> {
                val plan = ConversationSearchSql.ranked(q, 1L, cutoff, 5) ?: return emptyList()
                return db.prepareStatement(plan.sql).use { p ->
                    plan.args.forEachIndexed { i,a -> p.setString(i+1,a) }
                    p.executeQuery().use { r -> buildList { while(r.next()) add(r.getString(3)) } }
                }
            }
            assertEquals("prism ledger",hits("prism ledger",null).first())
            assertEquals("orbit ledger old",hits("orbit ledger",1).first())
            assertTrue(hits("orbit",null).isEmpty())
            assertTrue(hits("visible",1).isEmpty())
            assertEquals(3,hits("ledger",1).size)
            db.createStatement().use { it.execute("DELETE FROM messages WHERE id = 1") }
            assertTrue(hits("orbit",1).isEmpty())
        }
    }
}
