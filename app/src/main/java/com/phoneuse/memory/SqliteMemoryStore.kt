package com.phoneuse.memory

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.phoneuse.chat.ChatDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock

/** The SQL of [SqliteMemoryStore]; the FTS lookups are exercised on plain SQLite in the schema tests. */
object MemorySql {
    const val COLUMNS = "id, text, kind, confidence, created_at, updated_at, conversation_id, origin, date, due"

    /** Args: FTS MATCH expression, limit. */
    const val MATCHING =
        "SELECT $COLUMNS FROM memories WHERE id IN (SELECT docid FROM memories_fts WHERE memories_fts MATCH ?) " +
            "ORDER BY updated_at DESC, id DESC LIMIT ?"

    /** Args: limit. */
    const val RECENT = "SELECT $COLUMNS FROM memories ORDER BY updated_at DESC, id DESC LIMIT ?"

    /**
     * Substring matches for [termCount] terms, for Korean words inside compounds that the prefix-only FTS
     * misses ("생일선물" for "선물"). Args: one [likeArg] per term, then the limit.
     */
    fun substring(termCount: Int): String {
        require(termCount > 0)
        return "SELECT $COLUMNS FROM memories WHERE " +
            List(termCount) { "text LIKE ? ESCAPE '\\'" }.joinToString(" OR ") +
            " ORDER BY updated_at DESC, id DESC LIMIT ?"
    }

    /** `%term%` with LIKE's wildcards escaped (terms are letters and digits, so this is belt and braces). */
    fun likeArg(term: String): String =
        "%" + term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"

    /** How many rows each lookup may bring before ranking. */
    const val FETCH = 1000
}

/**
 * [MemoryStore] and [AppTipStore] on chat.db. The local search snapshot changes only on committed memory writes.
 */
class SqliteMemoryStore(private val db: ChatDb) : MemoryStore, AppTipStore, AppRouteStore {
    constructor(context: Context) : this(ChatDb.get(context))

    private val cache = db.memorySnapshots

    /** Once the editor loads the full snapshot it can also serve prompt lookups. */
    private fun index() = cache.index ?: MemoryIndex(read(MemorySql.RECENT, Int.MAX_VALUE.toString()))
        .also { cache.index = it; cache.confirmedKeys = null }

    // Widgets only need invalidation. The chat timeline needs IDs/text, never full records.
    val changes: Flow<Long> get() = cache.version

    fun references(): Flow<List<com.phoneuse.chat.MemoryRef>> = changes.map {
        db.readable.rawQuery("SELECT id,text FROM memories", null).use { c ->
            buildList { while (c.moveToNext()) add(com.phoneuse.chat.MemoryRef(c.getLong(0), c.getString(1))) }
        }
    }.flowOn(Dispatchers.IO)

    /** Only these kinds participate in birthday and due-date reminders. */
    suspend fun reminderMemories(): List<Memory> = withContext(Dispatchers.IO) {
        read("SELECT ${MemorySql.COLUMNS} FROM memories WHERE confidence='SURE' AND kind IN (?,?) " +
            "ORDER BY updated_at DESC,id DESC", MemoryKind.PERSON.name, MemoryKind.TODO.name)
    }

    override fun observe(): Flow<List<Memory>> = cache.version.map { observeOnce() }.flowOn(Dispatchers.IO)

    override suspend fun observeOnce(): List<Memory> = withContext(Dispatchers.IO) {
        cache.lock.withLock { index().snapshot() }
    }

    override suspend fun add(memory: NewMemory): AddResult {
        val text = MemoryStore.clean(memory.text)
        require(text.isNotEmpty()) { "empty memory" }
        MemorySecrets.check(listOfNotNull(memory.text, memory.date, memory.due).joinToString("\n"))
        return changeMemory { w, changed ->
            val now = System.currentTimeMillis()
            val same = w.rawQuery(
                "SELECT id, confidence, date, due FROM memories WHERE lower(text) = lower(?) LIMIT 1", arrayOf(text),
            ).use { c -> if (c.moveToFirst()) Triple(c.getLong(0), c.getString(1), c.getString(2) to c.getString(3)) else null }
            if (same != null) {
                // The stored kind stays (the user may have chosen it); only missing dates are filled.
                val (id, confidence, dates) = same
                if (confidence == Confidence.SURE.name && memory.confidence == Confidence.GUESS) return@changeMemory AddResult(id, false)
                changed += id
                val upgrading = confidence != Confidence.SURE.name && memory.confidence == Confidence.SURE
                w.update("memories", ContentValues().apply {
                    put("confidence", if (memory.confidence == Confidence.SURE) Confidence.SURE.name else confidence)
                    put("date", if (upgrading) memory.date else dates.first ?: memory.date)
                    put("due", if (upgrading) memory.due else dates.second ?: memory.due)
                    if (upgrading) {
                        put("conversation_id", memory.conversationId)
                        put("origin", memory.origin)
                    }
                    put("updated_at", now)
                }, "id = ?", arrayOf(id.toString()))
                AddResult(id, created = false)
            } else {
                val id = w.insertOrThrow("memories", null, ContentValues().apply {
                    put("text", text)
                    put("kind", memory.kind.name)
                    put("confidence", memory.confidence.name)
                    memory.conversationId?.let { put("conversation_id", it) }
                    memory.origin?.let { put("origin", it) }
                    memory.date?.let { put("date", it) }
                    memory.due?.let { put("due", it) }
                    put("created_at", now)
                    put("updated_at", now)
                })
                changed += id
                AddResult(id, created = true)
            }
        }
    }

    override suspend fun get(id: Long): Memory? = withContext(Dispatchers.IO) {
        db.readable.rawQuery("SELECT ${MemorySql.COLUMNS} FROM memories WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) memory(c) else null
        }
    }

    override suspend fun update(id: Long, text: String, kind: MemoryKind): Boolean {
        val clean = MemoryStore.clean(text)
        if (clean.isEmpty()) return false
        MemorySecrets.check(text)
        return changeMemory { w, changed ->
            val exists = w.rawQuery("SELECT 1 FROM memories WHERE id = ?", arrayOf(id.toString())).use { it.moveToFirst() }
            if (!exists) return@changeMemory false
            val other = w.rawQuery(
                "SELECT id FROM memories WHERE lower(text) = lower(?) AND id != ? LIMIT 1", arrayOf(clean, id.toString()),
            ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
            // An edit is the user's word: it confirms the memory. Editing into another memory's text merges them.
            val values = ContentValues().apply {
                put("kind", kind.name)
                put("confidence", Confidence.SURE.name)
                put("updated_at", System.currentTimeMillis())
            }
            changed += id
            if (other != null) {
                changed += other
                w.delete("memories", "id = ?", arrayOf(id.toString()))
                w.update("memories", values, "id = ?", arrayOf(other.toString()))
            } else {
                values.put("text", clean)
                w.update("memories", values, "id = ?", arrayOf(id.toString()))
            }
            true
        }
    }

    override suspend fun confirm(id: Long): Boolean = changeMemory { w, changed ->
        changed += id
        w.update("memories", ContentValues().apply { put("confidence", Confidence.SURE.name) }, "id = ?", arrayOf(id.toString())) > 0
    }

    override suspend fun delete(id: Long): Boolean = changeMemory { w, changed ->
        changed += id
        w.delete("memories", "id = ?", arrayOf(id.toString())) > 0
    }

    // Search alone does not need origins, timestamps of creation or any unconfirmed rows.
    // Opening the editor replaces this compact projection with the full shared snapshot.
    private fun lexical(query: String, limit: Int): List<Memory> {
        cache.index?.let { return it.matches(query, limit, true) }
        val keys = cache.confirmedKeys ?: db.readable.rawQuery(
            "SELECT id,updated_at,text,date,due FROM memories WHERE confidence='SURE' ORDER BY updated_at DESC,id DESC",
            null,
        ).use { c ->
            val rows = ArrayList<RecallKeys.Entry>(c.count)
            while (c.moveToNext()) {
                rows.add(RecallKeys.Entry(c.getLong(0), c.getLong(1),
                    MemoryMatch.key(c.getString(2), c.getString(3), c.getString(4))))
            }
            RecallKeys(rows).also { cache.confirmedKeys = it }
        }
        return keys.matches(query, limit) { ids ->
            val placeholders = ids.joinToString(",") { "?" }
            read("SELECT ${MemorySql.COLUMNS} FROM memories WHERE id IN ($placeholders)",
                *ids.map { it.toString() }.toTypedArray())
        }
    }

    private fun related(query: String, terms: List<String>, hits: Int, kind: MemoryKind? = null): Memory? {
        // Never broaden structured numbers or a complete literal match.
        if (hits >= terms.size || terms.any { term -> term.any(Char::isDigit) }) return null
        val graph = db.memoryGraph ?: return null
        val raw = MemoryText.words(query)
        val expansion = SemanticQuery(terms, { cache.confirmedKeys?.possible(it) != false }) { term ->
            val exact = graph.neighbors(term)
            if (exact.isNotEmpty()) exact else {
                // A final Hangul syllable can be part of the noun rather than a particle.
                raw.firstOrNull { it != term && it.startsWith(term) }?.let(graph::neighbors).orEmpty()
            }
        }
        if (expansion.fts.isEmpty()) return null
        val filter = if (kind == null) "" else " AND kind=?"
        val rows = read("SELECT ${MemorySql.COLUMNS} FROM memories WHERE confidence='SURE' AND id IN " +
            "(SELECT docid FROM memories_fts WHERE memories_fts MATCH ?)$filter ORDER BY updated_at DESC,id DESC LIMIT 128",
            *listOfNotNull(expansion.fts, kind?.name).toTypedArray())
        return expansion.best(rows, hits)
    }

    override suspend fun confirmed(query: String, limit: Int) = lookup(query, limit, true, null)

    override suspend fun search(query: String, limit: Int, kind: MemoryKind?) = lookup(query, limit, false, kind)

    private suspend fun lookup(query: String, limit: Int, confirmedOnly: Boolean, kind: MemoryKind?): List<Memory> =
        withContext(Dispatchers.IO) {
            if (limit <= 0) return@withContext emptyList()
            cache.lock.withLock {
                val terms = MemoryText.terms(query).take(MemoryText.MAX_TERMS)
                val literal = if (confirmedOnly) lexical(query, limit)
                    else index().matches(if (terms.isEmpty()) "" else query, limit, false, kind)
                val hits = literal.firstOrNull()?.let { MemoryRanker.score(it, terms) / 2 } ?: 0
                val extra = related(query, terms, hits, kind) ?: return@withLock literal
                (listOf(extra) + literal.filterNot { it.id == extra.id }).take(limit)
            }
        }

    override suspend fun promptMatches(query: String): List<MemoryRanker.Scored> = withContext(Dispatchers.IO) {
        val terms = MemoryText.terms(query).take(MemoryText.MAX_TERMS)
        if (terms.isEmpty()) return@withContext emptyList()
        cache.lock.withLock {
            val literal = MemoryRanker.top(query, lexical(query, 36))
            val hits = (literal.firstOrNull()?.score ?: 0) / 2
            val extra = related(query, terms, hits) ?: return@withLock literal
            val others = literal.filterNot { it.memory.id == extra.id }
            // Keep the existing budget and never evict a literal result to add an inference.
            if (others.size >= MemoryRanker.MAX_LINES) return@withLock literal
            val merged = listOf(MemoryRanker.Scored(extra, hits * 2 + 1)) + others
            if (MemoryRanker.block(merged).length <= MemoryRanker.MAX_CHARS) merged else literal
        }
    }

    override suspend fun candidates(query: String, limit: Int): List<Memory> =
        withContext(Dispatchers.IO) {
            cache.lock.withLock { index().matches(query, limit, false) }
        }

    /** Read back at most two changed rows inside the transaction (an edit can merge).
     * Publish only after commit. A rollback leaves the previous index intact. */
    private suspend fun <T> changeMemory(
        clear: Boolean = false,
        block: (SQLiteDatabase, MutableSet<Long>) -> T,
    ): T = withContext(Dispatchers.IO) {
        cache.lock.withLock {
            val ids = mutableSetOf<Long>()
            val updates = mutableMapOf<Long, Memory?>()
            val result = transaction { w ->
                block(w, ids).also {
                    if (!clear && (cache.index != null || cache.confirmedKeys != null)) for (id in ids) {
                        updates[id] = w.rawQuery("SELECT ${MemorySql.COLUMNS} FROM memories WHERE id = ?",
                            arrayOf(id.toString())).use { c -> if (c.moveToFirst()) memory(c) else null }
                    }
                }
            }
            if (clear) {
                cache.index = null
                cache.confirmedKeys = null
            } else for ((id, value) in updates) {
                cache.index?.replace(id, value)
                cache.confirmedKeys?.replace(id, value)
            }
            if (clear || ids.isNotEmpty()) cache.version.update { it + 1 }
            result
        }
    }

    // ---- app tips ---------------------------------------------------------------------------------

    override suspend fun add(packageName: String, task: String, steps: String): Long = write { w ->
        val t = MemoryStore.clean(task).take(AppTipStore.MAX_TASK)
        w.delete("app_tips", "package = ? AND lower(task) = lower(?)", arrayOf(packageName, t))
        val id = w.insertOrThrow("app_tips", null, ContentValues().apply {
            put("package", packageName)
            put("task", t)
            put("steps", steps.take(AppTipStore.MAX_STEPS))
            put("created_at", System.currentTimeMillis())
        })
        w.execSQL(
            "DELETE FROM app_tips WHERE package = ? AND id NOT IN " +
                "(SELECT id FROM app_tips WHERE package = ? ORDER BY created_at DESC, id DESC LIMIT ${AppTipStore.PER_APP})",
            arrayOf(packageName, packageName),
        )
        id
    }

    override suspend fun recentNavigation(): List<NavigationPath> = withContext(Dispatchers.IO) {
        db.readable.rawQuery(
            "SELECT package, steps FROM app_tips WHERE task LIKE ? ORDER BY created_at DESC, id DESC LIMIT 6",
            arrayOf(NavigationPath.PREFIX + "%"),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) NavigationPath.decode(cursor.getString(0), cursor.getString(1))?.let { add(it) }
            }
        }
    }

    override suspend fun top(packageName: String, query: String, n: Int): List<AppTip> = withContext(Dispatchers.IO) {
        val all = db.readable.rawQuery(
            "SELECT id, package, task, steps, created_at FROM app_tips WHERE package = ?", arrayOf(packageName),
        ).use { c -> buildList { while (c.moveToNext()) add(AppTip(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4))) } }
        AppTips.rank(query, all.filterNot { it.task.startsWith(NavigationPath.PREFIX) }, n)
    }

    override suspend fun count(): Int = withContext(Dispatchers.IO) {
        db.readable.rawQuery("SELECT COUNT(*) FROM app_tips", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
    }

    /** Clears memories only; app tips have [deleteAllTips]. */
    override suspend fun deleteAll() {
        changeMemory(clear = true) { w, _ -> w.delete("memories", null, null) }
    }

    /** App tips and the routes learned with them: both are what the app learned about working in apps. */
    override suspend fun deleteAllTips() {
        write { w ->
            w.delete("app_tips", null, null)
            w.delete("app_routes", null, null)
        }
    }

    // ---- app routes -------------------------------------------------------------------------------

    override suspend fun addRoute(task: String, actions: String, slots: Int, outline: String): Long = write { w ->
        val t = MemoryStore.clean(task).take(AppRouteStore.MAX_TASK)
        w.delete("app_routes", "lower(task) = lower(?)", arrayOf(t))
        val id = w.insertOrThrow("app_routes", null, ContentValues().apply {
            put("task", t)
            put("actions", actions)
            put("slots", slots)
            put("outline", outline.take(AppRouteStore.MAX_OUTLINE))
            put("created_at", System.currentTimeMillis())
        })
        // The ones saved or replayed longest ago go first (a replay moves created_at up, see routeResult).
        w.execSQL(
            "DELETE FROM app_routes WHERE id NOT IN " +
                "(SELECT id FROM app_routes ORDER BY created_at DESC, id DESC LIMIT ${AppRouteStore.MAX_ROUTES})",
        )
        id
    }

    override suspend fun topRoutes(query: String, n: Int): List<AppRoute> = withContext(Dispatchers.IO) {
        AppRoutes.rank(query, readRoutes(null), n)
    }

    override suspend fun route(id: Long): AppRoute? = withContext(Dispatchers.IO) { readRoutes(id).firstOrNull() }

    override suspend fun routeResult(id: Long, ok: Boolean) {
        write { w ->
            if (ok) {
                w.execSQL(
                    "UPDATE app_routes SET uses = uses + 1, fails = 0, created_at = ? WHERE id = ?",
                    arrayOf<Any>(System.currentTimeMillis(), id),
                )
            } else {
                w.execSQL("UPDATE app_routes SET fails = fails + 1 WHERE id = ?", arrayOf<Any>(id))
                w.delete("app_routes", "id = ? AND fails >= ?", arrayOf(id.toString(), AppRouteStore.MAX_FAILS.toString()))
            }
        }
    }

    private fun readRoutes(id: Long?): List<AppRoute> = db.readable.rawQuery(
        "SELECT id, task, actions, slots, outline, uses, fails, created_at FROM app_routes" + if (id != null) " WHERE id = ?" else "",
        if (id != null) arrayOf(id.toString()) else null,
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(AppRoute(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3), c.getString(4), c.getInt(5), c.getInt(6), c.getLong(7)))
            }
        }
    }

    // ---- helpers ----------------------------------------------------------------------------------

    private fun read(sql: String, vararg args: String): List<Memory> =
        db.readable.rawQuery(sql, args).use { c -> buildList { while (c.moveToNext()) add(memory(c)) } }

    private fun memory(c: Cursor) = Memory(
        id = c.getLong(0),
        text = c.getString(1),
        kind = MemoryKind.entries.firstOrNull { it.name == c.getString(2) } ?: MemoryKind.ME,
        confidence = Confidence.entries.firstOrNull { it.name == c.getString(3) } ?: Confidence.GUESS,
        createdAt = c.getLong(4),
        updatedAt = c.getLong(5),
        conversationId = if (c.isNull(6)) null else c.getLong(6),
        origin = c.getString(7),
        date = c.getString(8),
        due = c.getString(9),
    )

    private suspend fun <T> write(block: (SQLiteDatabase) -> T): T =
        withContext(Dispatchers.IO) { transaction(block) }

    private fun <T> transaction(block: (SQLiteDatabase) -> T): T {
        val w = db.writable
        w.beginTransaction()
        val result = try {
            block(w).also { w.setTransactionSuccessful() }
        } finally {
            w.endTransaction()
        }
        return result
    }
}
