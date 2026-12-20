package com.phoneuse.chat

import android.content.Context
import com.phoneuse.memory.MemoryText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A past conversation that mentions what was searched for; [at] is the matching message's local time. */
data class ConversationHit(val conversationId: Long, val title: String, val snippet: String, val at: String)

/** Full-text search over stored messages (search_conversations). */
fun interface ConversationSearch {
    /** At most [limit] conversations, one best hit each. Exclude the active topic unless explicitly scoped below. */
    suspend fun search(query: String, limit: Int, excludeConversation: Long?): List<ConversationHit>

    /** Scope is issued by history assembly, never by a model-supplied tool argument. */
    fun includingEarlier(topic: Long, through: Long): ConversationSearch = this
}

/** The SQL behind [SqliteConversationSearch], and turning its rows into hits; testable on plain SQLite. */
object ConversationSearchSql {
    data class Plan(val sql: String, val args: Array<String>, val terms: List<String>)

    /** Count distinct matching terms before limiting. Rank IDs first so long bodies do not
     * enter the sort and a single busy topic cannot crowd out the rest of the archive. */
    fun ranked(query: String, current: Long?, through: Long?, limit: Int): Plan? {
        val terms = MemoryText.terms(query).take(MemoryText.MAX_TERMS)
        if (terms.isEmpty() || limit <= 0) return null
        val union = terms.joinToString(" UNION ALL ") { "SELECT docid FROM messages_fts WHERE messages_fts MATCH ?" }
        val sql = """
            WITH matches AS (SELECT docid, COUNT(*) AS score FROM ($union) GROUP BY docid),
            ranked AS (
                SELECT m.id, m.conversation_id, m.created_at, score,
                       ROW_NUMBER() OVER (PARTITION BY m.conversation_id ORDER BY score DESC, m.created_at DESC, m.id DESC) AS position
                FROM matches JOIN messages m ON m.id = matches.docid
                WHERE m.conversation_id != ? OR m.id <= ?
            )
            SELECT r.conversation_id, c.title, m.text, r.created_at
            FROM ranked r JOIN conversations c ON c.id = r.conversation_id JOIN messages m ON m.id = r.id
            WHERE r.position = 1 ORDER BY r.score DESC, r.created_at DESC, r.id DESC LIMIT ?
        """.trimIndent()
        val args = terms.map { "$it*" } + listOf((current ?: -1L).toString(), (through ?: -1L).toString(), limit.toString())
        return Plan(sql, args.toTypedArray(), terms)
    }

    data class Row(val conversationId: Long, val title: String, val text: String, val createdAt: Long)

    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun hits(rows: List<Row>, terms: List<String>, limit: Int, zone: ZoneId = ZoneId.systemDefault()): List<ConversationHit> =
        rows.distinctBy { it.conversationId }.take(limit).map {
            ConversationHit(
                it.conversationId,
                it.title,
                Snippets.around(it.text, terms),
                TIME.format(Instant.ofEpochMilli(it.createdAt).atZone(zone)),
            )
        }
}

object Snippets {
    /** About [max] characters of [text] around the first of [terms] it contains, "…" marking cut ends. */
    fun around(text: String, terms: List<String>, max: Int = 80): String {
        val t = text.replace(Regex("\\s+"), " ").trim()
        if (t.length <= max) return t
        val lower = t.lowercase()
        val at = terms.mapNotNull { term -> lower.indexOf(term).takeIf { it >= 0 } }.minOrNull() ?: 0
        val start = (at - max / 3).coerceIn(0, t.length - max)
        val end = start + max
        return (if (start > 0) "…" else "") + t.substring(start, end).trim() + (if (end < t.length) "…" else "")
    }
}

/** [ConversationSearch] on chat.db's `messages_fts`. */
class SqliteConversationSearch(private val db: ChatDb) : ConversationSearch {
    constructor(context: Context) : this(ChatDb.get(context))

    override fun includingEarlier(topic: Long, through: Long) = ConversationSearch { query, limit, excluded ->
        find(query, limit, excluded, through.takeIf { topic == excluded })
    }

    override suspend fun search(query: String, limit: Int, excludeConversation: Long?) =
        find(query, limit, excludeConversation, null)

    private suspend fun find(query: String, limit: Int, excluded: Long?, through: Long?): List<ConversationHit> {
        val plan = ConversationSearchSql.ranked(query, excluded, through, limit) ?: return emptyList()
        val rows = withContext(Dispatchers.IO) {
            db.readable.rawQuery(plan.sql, plan.args).use { c ->
                buildList {
                    while (c.moveToNext()) add(ConversationSearchSql.Row(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)))
                }
            }
        }
        return ConversationSearchSql.hits(rows, plan.terms, limit)
    }
}
